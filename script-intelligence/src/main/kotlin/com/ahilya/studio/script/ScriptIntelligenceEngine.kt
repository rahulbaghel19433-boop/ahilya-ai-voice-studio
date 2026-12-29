package com.ahilya.studio.script

import com.ahilya.studio.core.model.EmotionCategory
import com.ahilya.studio.core.model.PronunciationRule
import com.ahilya.studio.core.model.ScriptSegmentPlan
import com.ahilya.studio.core.model.StudioLanguage
import com.ahilya.studio.core.model.VoiceControlSettings
import com.ahilya.studio.core.model.VoiceProfile
import com.ahilya.studio.core.util.DurationEstimator

data class ScriptAnalysisResult(
    val segments: List<ScriptSegmentPlan>,
    val paragraphCount: Int,
    val wordCount: Int,
    val characterCount: Int,
    val estimatedDurationSeconds: Int,
    val dominantEmotion: EmotionCategory,
    val detectedLanguages: Set<StudioLanguage>,
    val detectedSpeakers: List<String>,
    val hasPersoArabicUrduWarning: Boolean,
)

class ScriptIntelligenceEngine {

    companion object {
        private const val MAX_SEGMENT_CHARS = 220
        private val sentenceBoundaryRegex = Regex("""(?<=[।॥.!?])\s+|\n+""")
        private val speakerPrefixRegex = Regex("""^\s*\[([^\[\]:\n]{1,32})]\s*:\s*(.+)$""")
        private val plainSpeakerPrefixRegex = Regex("""^\s*([A-Za-z\u0900-\u097F][A-Za-z0-9_\u0900-\u097F ]{0,22}):\s+(.+)$""")
        private val pauseTagRegex = Regex(
            """\[(?:pause|विराम)\s+(\d+(?:\.\d+)?)\s*(ms|s)?]|<break\s+time=["'](\d+(?:\.\d+)?)\s*(ms|s)?["']\s*/?>""",
            RegexOption.IGNORE_CASE,
        )
        private val emotionHintRegex = Regex("""\[emotion\s*:\s*([a-z_ ]+)]""", RegexOption.IGNORE_CASE)

        // Common Hindi & English abbreviations whose trailing period should NOT break a sentence
        private val protectedAbbreviations = listOf(
            "कि.मी.", "से.मी.", "मि.मी.", "डॉ.", "प्रो.", "स्व.", "पं.",
            "Dr.", "Mr.", "Mrs.", "Ms.", "Prof.", "etc.", "vs.", "St.", "Sr.", "Jr.",
        )
        private const val DOT_PLACEHOLDER = "\uE000"

        private val hindiMaleCast = listOf("hm_omega_deep", "hm_psi_clear", "hm_omega_powerful", "hm_psi_young")
        private val hindiFemaleCast = listOf("hf_alpha_natural", "hf_beta_soft", "hf_alpha_mature", "hf_beta_emotional")
        private val englishMaleCast = listOf("am_adam", "am_michael", "bm_george", "am_puck")
        private val englishFemaleCast = listOf("af_heart", "af_bella", "bf_emma", "af_nicole")
    }

    fun analyzeScript(
        rawScript: String,
        primaryLanguage: StudioLanguage,
        selectedVoice: VoiceProfile,
        defaultEmotion: EmotionCategory,
        voiceControls: VoiceControlSettings,
        userPronunciationRules: List<PronunciationRule>,
        autoDetectEmotionPerSegment: Boolean,
        speakerVoiceMap: Map<String, String> = emptyMap(),
    ): ScriptAnalysisResult {
        val cleanedScript = rawScript.replace("\r\n", "\n").trim()
        if (cleanedScript.isEmpty()) {
            return ScriptAnalysisResult(
                segments = emptyList(),
                paragraphCount = 0,
                wordCount = 0,
                characterCount = 0,
                estimatedDurationSeconds = 0,
                dominantEmotion = defaultEmotion,
                detectedLanguages = emptySet(),
                detectedSpeakers = emptyList(),
                hasPersoArabicUrduWarning = false,
            )
        }

        val paragraphs = cleanedScript
            .split(Regex("""\n\s*\n+"""))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        data class RawChunk(
            val paragraphIndex: Int,
            val isParagraphEnd: Boolean,
            val text: String,
            val speakerTag: String?,
            var explicitPauseMs: Int?,
            var explicitEmotion: EmotionCategory?,
        )

        val rawChunks = mutableListOf<RawChunk>()
        val speakersOrdered = LinkedHashSet<String>()

        paragraphs.forEachIndexed { pIdx, paragraph ->
            // Process line-by-line so multi-speaker dialogue blocks separated by single newlines work cleanly
            val lines = paragraph.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
            var activeSpeaker: String? = null

            lines.forEachIndexed { lineIdx, line ->
                var lineBody = line
                val bracketMatch = speakerPrefixRegex.matchEntire(lineBody)
                if (bracketMatch != null) {
                    activeSpeaker = bracketMatch.groupValues[1].trim()
                    lineBody = bracketMatch.groupValues[2].trim()
                    speakersOrdered.add(activeSpeaker!!)
                } else {
                    val plainMatch = plainSpeakerPrefixRegex.matchEntire(lineBody)
                    if (plainMatch != null && !lineBody.startsWith("http", ignoreCase = true)) {
                        val candidate = plainMatch.groupValues[1].trim()
                        if (candidate.split(' ').size <= 2) {
                            activeSpeaker = candidate
                            lineBody = plainMatch.groupValues[2].trim()
                            speakersOrdered.add(activeSpeaker!!)
                        }
                    }
                }

                val sentences = splitLineIntoBoundedSegments(lineBody)
                val isLastLineInParagraph = lineIdx == lines.lastIndex

                sentences.forEachIndexed { sIdx, sentence ->
                    var segText = sentence
                    var explicitEmotion: EmotionCategory? = null
                    segText = emotionHintRegex.replace(segText) { m ->
                        val tag = m.groupValues[1].trim().replace(' ', '_').uppercase()
                        explicitEmotion = EmotionCategory.entries.firstOrNull {
                            it.name == tag || it.displayName.equals(m.groupValues[1].trim(), ignoreCase = true)
                        }
                        ""
                    }.trim()

                    var explicitPause: Int? = null
                    segText = pauseTagRegex.replace(segText) { m ->
                        val numStr = m.groupValues[1].ifBlank { m.groupValues[3] }
                        val unit = m.groupValues[2].ifBlank { m.groupValues[4] }.lowercase()
                        val valFloat = numStr.toFloatOrNull()
                        if (valFloat != null) {
                            explicitPause = if (unit == "ms") valFloat.toInt() else (valFloat * 1000f).toInt()
                        }
                        ""
                    }.trim()

                    if (segText.isEmpty()) {
                        // Trailing [pause 1.5s] or [emotion:...] on the same line after punctuation belongs to the previous chunk
                        if (rawChunks.isNotEmpty()) {
                            val prev = rawChunks.last()
                            if (explicitPause != null) prev.explicitPauseMs = explicitPause
                            if (explicitEmotion != null) prev.explicitEmotion = explicitEmotion
                        }
                    } else {
                        val isParagraphEnd = isLastLineInParagraph && (sIdx == sentences.lastIndex)
                        rawChunks.add(
                            RawChunk(
                                paragraphIndex = pIdx,
                                isParagraphEnd = isParagraphEnd,
                                text = segText,
                                speakerTag = activeSpeaker,
                                explicitPauseMs = explicitPause,
                                explicitEmotion = explicitEmotion,
                            )
                        )
                    }
                }
            }
        }

        val segments = ArrayList<ScriptSegmentPlan>(rawChunks.size)
        val detectedLangs = LinkedHashSet<StudioLanguage>()
        var hasUrduArabic = false
        val emotionCounts = mutableMapOf<EmotionCategory, Int>()

        val safeControls = voiceControls.clamped()
        val autoSpeakerVoiceCache = mutableMapOf<String, String>()

        for (i in rawChunks.indices) {
            val chunk = rawChunks[i]
            val lang = TextAndPronunciationNormalizer.detectSegmentLanguage(chunk.text, primaryLanguage)
            detectedLangs.add(lang)
            if (lang == StudioLanguage.URDU && chunk.text.any { it in '\u0600'..'\u06FF' }) {
                hasUrduArabic = true
            }

            val emotion = chunk.explicitEmotion ?: EmotionClassifier.classify(
                sentence = chunk.text,
                fallbackEmotion = defaultEmotion,
                autoDetectEnabled = autoDetectEmotionPerSegment,
            )
            emotionCounts[emotion] = (emotionCounts[emotion] ?: 0) + 1

            val normalized = TextAndPronunciationNormalizer.normalizeForSynthesis(
                rawSegment = chunk.text,
                detectedLanguage = lang,
                userRules = userPronunciationRules,
            )

            val prevTail = if (i > 0) rawChunks[i - 1].text.takeLast(45) else ""
            val nextHead = if (i < rawChunks.lastIndex) rawChunks[i + 1].text.take(45) else ""

            val assignedVoiceId = chunk.speakerTag?.let { spk ->
                speakerVoiceMap[spk] ?: autoSpeakerVoiceCache.getOrPut(spk) {
                    pickVoiceForSpeaker(spk, lang, selectedVoice, autoSpeakerVoiceCache.size)
                }
            }

            val effectiveSpeed = (safeControls.speed *
                selectedVoice.defaultSpeedOffset *
                emotion.defaultRateMultiplier).coerceIn(0.5f, 2.0f)

            val effectivePitch = (safeControls.pitchSemitones +
                selectedVoice.defaultPitchOffsetSemitones +
                emotion.defaultPitchSemitones).coerceIn(-6.0f, 6.0f)

            val basePause = chunk.explicitPauseMs ?: if (chunk.isParagraphEnd) {
                safeControls.paragraphGapMs
            } else {
                safeControls.sentenceGapMs
            }
            val effectivePause = if (chunk.explicitPauseMs != null) {
                basePause.coerceIn(60, 6000)
            } else {
                (basePause * emotion.sentencePauseMultiplier).toInt().coerceIn(60, 4500)
            }

            segments.add(
                ScriptSegmentPlan(
                    index = i,
                    paragraphIndex = chunk.paragraphIndex,
                    rawText = chunk.text,
                    normalizedText = normalized,
                    detectedLanguage = lang,
                    emotion = emotion,
                    effectiveSpeed = effectiveSpeed,
                    effectivePitchSemitones = effectivePitch,
                    postPauseMs = effectivePause,
                    warmthDb = selectedVoice.defaultWarmthDb + emotion.warmthBoostDb,
                    energyGainDb = safeControls.volumeGainDb + emotion.energyGainDb,
                    previousContextTail = prevTail,
                    nextContextHead = nextHead,
                    speakerTag = chunk.speakerTag,
                    assignedVoiceProfileId = assignedVoiceId,
                )
            )
        }

        val dominant = emotionCounts.maxByOrNull { it.value }?.key ?: defaultEmotion
        val wordCount = DurationEstimator.countWords(cleanedScript)
        val estimatedSeconds = DurationEstimator.estimateDurationSeconds(cleanedScript, safeControls.speed)

        return ScriptAnalysisResult(
            segments = segments,
            paragraphCount = paragraphs.size,
            wordCount = wordCount,
            characterCount = cleanedScript.length,
            estimatedDurationSeconds = estimatedSeconds,
            dominantEmotion = dominant,
            detectedLanguages = detectedLangs,
            detectedSpeakers = speakersOrdered.toList(),
            hasPersoArabicUrduWarning = hasUrduArabic,
        )
    }

    private fun pickVoiceForSpeaker(
        speaker: String,
        lang: StudioLanguage,
        defaultVoice: VoiceProfile,
        index: Int,
    ): String {
        val lower = speaker.lowercase()
        val isNarrator = lower.contains("narrator") || lower.contains("सूत्रधार") || lower.contains("host")
        if (isNarrator) return defaultVoice.id

        val femaleHints = listOf("ahilya", "kavya", "meera", "ananya", "nandini", "sia", "rani", "woman", "girl", "female", "माँ", "अहिल्या", "मीरा", "काव्या", "सीता")
        val maleHints = listOf("aarav", "vikram", "rohan", "devendra", "veer", "kabir", "raja", "man", "boy", "male", "आरव", "विक्रम", "रोहन", "राजा", "पिता")

        val isFemale = femaleHints.any { lower.contains(it) }
        val isMale = maleHints.any { lower.contains(it) }

        val isEnglish = lang == StudioLanguage.ENGLISH
        return when {
            isFemale -> if (isEnglish) englishFemaleCast[index % englishFemaleCast.size] else hindiFemaleCast[index % hindiFemaleCast.size]
            isMale -> if (isEnglish) englishMaleCast[index % englishMaleCast.size] else hindiMaleCast[index % hindiMaleCast.size]
            else -> {
                val pool = if (isEnglish) (englishFemaleCast + englishMaleCast) else (hindiFemaleCast + hindiMaleCast)
                pool[index % pool.size]
            }
        }
    }

    private fun splitLineIntoBoundedSegments(line: String): List<String> {
        var masked = line
        for (abbr in protectedAbbreviations) {
            if (masked.contains(abbr)) {
                masked = masked.replace(abbr, abbr.replace(".", DOT_PLACEHOLDER))
            }
        }

        val sentences = masked
            .split(sentenceBoundaryRegex)
            .map { it.replace(DOT_PLACEHOLDER, ".").trim() }
            .filter { it.isNotEmpty() }

        val bounded = mutableListOf<String>()
        for (sentence in sentences) {
            if (sentence.length <= MAX_SEGMENT_CHARS) {
                bounded.add(sentence)
            } else {
                val clauses = sentence.split(Regex("""(?<=[,;:])\s+"""))
                val current = StringBuilder()
                for (clause in clauses) {
                    if (clause.length > MAX_SEGMENT_CHARS) {
                        if (current.isNotEmpty()) {
                            bounded.add(current.toString().trim())
                            current.clear()
                        }
                        bounded.addAll(splitByWords(clause))
                    } else if (current.length + clause.length + 1 > MAX_SEGMENT_CHARS) {
                        if (current.isNotEmpty()) {
                            bounded.add(current.toString().trim())
                            current.clear()
                        }
                        current.append(clause)
                    } else {
                        if (current.isNotEmpty()) current.append(' ')
                        current.append(clause)
                    }
                }
                if (current.isNotEmpty()) {
                    bounded.add(current.toString().trim())
                }
            }
        }
        return bounded
    }

    private fun splitByWords(text: String): List<String> {
        val words = text.split(Regex("""\s+"""))
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        for (word in words) {
            if (sb.length + word.length + 1 > MAX_SEGMENT_CHARS && sb.isNotEmpty()) {
                out.add(sb.toString().trim())
                sb.clear()
            }
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(word)
        }
        if (sb.isNotEmpty()) out.add(sb.toString().trim())
        return out
    }
}
