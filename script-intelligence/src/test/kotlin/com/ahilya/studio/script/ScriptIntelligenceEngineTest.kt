package com.ahilya.studio.script

import com.ahilya.studio.core.model.EmotionCategory
import com.ahilya.studio.core.model.PronunciationRule
import com.ahilya.studio.core.model.StudioLanguage
import com.ahilya.studio.core.model.VoiceControlSettings
import com.ahilya.studio.core.model.VoiceGender
import com.ahilya.studio.core.model.VoiceProfile
import com.ahilya.studio.core.model.WordAlignmentMark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScriptIntelligenceEngineTest {

    private val engine = ScriptIntelligenceEngine()
    private val hindiVoice = VoiceProfile(
        id = "hf_alpha_natural",
        kokoroVoiceId = "hf_alpha",
        displayName = "Alpha",
        studioCategory = "Natural Female",
        gender = VoiceGender.FEMALE,
        language = StudioLanguage.HINDI,
        bcp47Locale = "hi",
        styleDescription = "Test",
        samplePreviewPhrase = "नमस्ते",
    )

    @Test
    fun `normalizes Hindi numbers dates currency and abbreviations`() {
        val text = "डॉ. शर्मा ने 28/12/2026 को ₹1500 में AI किताब खरीदी और 45% छूट मिली।"
        val result = engine.analyzeScript(
            rawScript = text,
            primaryLanguage = StudioLanguage.HINDI,
            selectedVoice = hindiVoice,
            defaultEmotion = EmotionCategory.STORYTELLING,
            voiceControls = VoiceControlSettings(),
            userPronunciationRules = emptyList(),
            autoDetectEmotionPerSegment = true,
        )
        assertEquals(1, result.segments.size)
        val norm = result.segments[0].normalizedText
        assertTrue(norm.contains("डॉक्टर"))
        assertTrue(norm.contains("अट्ठाईस दिसंबर दो हजार छब्बीस"))
        assertTrue(norm.contains("एक हजार पाँच सौ रुपये"))
        assertTrue(norm.contains("ए आई"))
        assertTrue(norm.contains("पैंतालीस प्रतिशत"))
    }

    @Test
    fun `handles long 10000+ word script into bounded segments with context`() {
        val sentence = "यह एक लंबी हिंदी कहानी है जिसमें भारत की संस्कृति और AI तकनीक का संगम है। "
        val hugeScript = buildString {
            repeat(800) { idx ->
                append(sentence)
                if ((idx + 1) % 8 == 0) append("\n\n")
            }
        }
        val result = engine.analyzeScript(
            rawScript = hugeScript,
            primaryLanguage = StudioLanguage.HINDI,
            selectedVoice = hindiVoice,
            defaultEmotion = EmotionCategory.STORYTELLING,
            voiceControls = VoiceControlSettings(),
            userPronunciationRules = listOf(
                PronunciationRule(sourceWord = "संस्कृति", phoneticReplacement = "सन्स्क्रिति")
            ),
            autoDetectEmotionPerSegment = true,
        )
        assertTrue(result.wordCount >= 10_000)
        assertTrue(result.segments.all { it.rawText.length <= 240 })
        assertTrue(result.segments[1].previousContextTail.isNotEmpty())
        assertTrue(result.segments[0].nextContextHead.isNotEmpty())
        assertTrue(result.segments[0].normalizedText.contains("सन्स्क्रिति"))
    }

    @Test
    fun `parses multi-speaker dialogue cast, explicit pauses, and emotion tags`() {
        val dialogue = """
            [Narrator]: रात का समय था। [pause 1.5s]
            [Aarav]: यह आवाज़ कहाँ से आई? [emotion:suspense]
            [Ahilya]: सावधान रहो आरव!
        """.trimIndent()
        val result = engine.analyzeScript(
            rawScript = dialogue,
            primaryLanguage = StudioLanguage.HINDI,
            selectedVoice = hindiVoice,
            defaultEmotion = EmotionCategory.STORYTELLING,
            voiceControls = VoiceControlSettings(),
            userPronunciationRules = emptyList(),
            autoDetectEmotionPerSegment = true,
        )
        assertEquals(3, result.segments.size)
        assertEquals(listOf("Narrator", "Aarav", "Ahilya"), result.detectedSpeakers)
        assertEquals(1500, result.segments[0].postPauseMs)
        assertEquals(EmotionCategory.SUSPENSE, result.segments[1].emotion)
        assertNotEquals(result.segments[1].assignedVoiceProfileId, result.segments[2].assignedVoiceProfileId)
    }

    @Test
    fun `formats word timestamps into valid SRT and VTT captions`() {
        val words = listOf(
            WordAlignmentMark("नमस्ते", 0, 6, 0.0f, 0.45f, 0),
            WordAlignmentMark("दोस्तों", 7, 14, 0.46f, 0.95f, 0),
            WordAlignmentMark("स्वागत", 15, 21, 1.00f, 1.45f, 0),
        )
        val srt = SubtitleFormatter.toSrt(words, maxWordsPerCue = 2)
        assertTrue(srt.contains("00:00:00,000 --> 00:00:00,950"))
        assertTrue(srt.contains("नमस्ते दोस्तों"))
        val vtt = SubtitleFormatter.toVtt(words, maxWordsPerCue = 2)
        assertTrue(vtt.startsWith("WEBVTT"))
        assertTrue(vtt.contains("00:00:00.000 --> 00:00:00.950"))
    }
}
