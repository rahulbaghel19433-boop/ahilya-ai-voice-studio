package com.ahilya.studio.script

import com.ahilya.studio.core.model.EmotionCategory

object EmotionClassifier {

    private val emotionKeywords: Map<EmotionCategory, List<String>> = mapOf(
        EmotionCategory.HAPPY to listOf(
            "खुश", "खुशी", "हँसी", "मुस्कान", "उत्सव", "त्योहार", "जीत", "सफल", "बधाई", "मजा",
            "आनंद", "प्रसन्न", "शाबाश", "happy", "joy", "smile", "celebrate", "congratulations", "wonderful", "awesome"
        ),
        EmotionCategory.SAD to listOf(
            "दुख", "दुःख", "उदास", "आंसू", "आँसू", "रोना", "रोया", "दर्द", "खोया", "अलविदा",
            "तन्हा", "अकेला", "गम", "शोक", "मर", "sad", "tears", "cry", "pain", "grief", "lonely", "sorry"
        ),
        EmotionCategory.ANGRY to listOf(
            "गुस्सा", "क्रोध", "नफरत", "धिक्कार", "चुप", "बकवास", "धोखा", "विरोध", "तबाह", "जंग",
            "खून", "ललकार", "angry", "furious", "rage", "hate", "betrayal", "stop", "enough"
        ),
        EmotionCategory.FEAR to listOf(
            "डर", "भय", "खौफ", "काँप", "भयानक", "साया", "भूत", "अंधेरा", "चीख", "खतरा",
            "सहम", "fear", "scared", "terror", "horror", "scream", "danger", "shadow", "darkness"
        ),
        EmotionCategory.SUSPENSE to listOf(
            "अचानक", "रहस्य", "राज", "राज़", "सन्नाटा", "क्या हुआ", "दरवाजा", "आहट", "तभी",
            "पीछे", "चुपचाप", "षड्यंत्र", "suddenly", "mystery", "secret", "silence", "footsteps", "who was"
        ),
        EmotionCategory.MOTIVATIONAL to listOf(
            "सफलता", "मेहनत", "हिम्मत", "लक्ष्य", "सपना", "सपने", "जीतोगे", "उठो", "बढ़ो", "शक्ति",
            "हौसला", "संघर्ष", "इतिहास", "impossible", "success", "dream", "focus", "courage", "believe", "achieve"
        ),
        EmotionCategory.PATRIOTIC to listOf(
            "भारत", "हिंदुस्तान", "तिरंगा", "देश", "मातृभूमि", "सैनिक", "शहीद", "आज़ादी", "जय हिंद",
            "वंदे मातरम", "गौरव", "राष्ट्र", "संविधान", "india", "nation", "motherland", "soldier", "freedom"
        ),
        EmotionCategory.EMOTIONAL to listOf(
            "माँ", "पिता", "दिल", "प्यार", "प्रेम", "याद", "रिश्ता", "ममता", "भावुक", "एहसास",
            "वादा", "आशीर्वाद", "heart", "love", "mother", "father", "memory", "promise", "tears of joy"
        ),
        EmotionCategory.SERIOUS to listOf(
            "चेतावनी", "गंभीर", "कानून", "सत्य", "निर्णय", "रिपोर्ट", "जरूरी", "ध्यान", "तथ्य",
            "संकट", "warning", "serious", "important", "truth", "decision", "critical", "evidence"
        ),
        EmotionCategory.DOCUMENTARY_NARRATION to listOf(
            "साल", "शताब्दी", "इतिहास", "वैज्ञानिक", "अध्ययन", "खोज", "दुनिया", "धरती", "ब्रह्मांड",
            "आंकड़े", "सभ्यता", "century", "history", "research", "scientist", "planet", "civilization", "according to"
        ),
        EmotionCategory.STORYTELLING to listOf(
            "एक बार", "बहुत समय पहले", "गाँव", "राजा", "रानी", "कहानी", "जंगल", "यात्रा", "मुसाफिर",
            "once upon", "village", "story", "king", "journey", "long ago"
        ),
        EmotionCategory.WHISPERING to listOf(
            "धीरे", "चुपके", "फुसफुसा", "किसी को मत", "आहिस्ता", "कान में", "सन्नाटे में",
            "whisper", "quietly", "shh", "softly", "don't tell"
        ),
    )

    fun classify(
        sentence: String,
        fallbackEmotion: EmotionCategory,
        autoDetectEnabled: Boolean,
    ): EmotionCategory {
        if (!autoDetectEnabled) return fallbackEmotion

        val lower = sentence.lowercase()
        val scores = mutableMapOf<EmotionCategory, Int>()

        for ((emotion, keywords) in emotionKeywords) {
            var score = 0
            for (kw in keywords) {
                if (lower.contains(kw)) score += 2
            }
            if (score > 0) scores[emotion] = score
        }

        // Punctuation cues
        if (sentence.contains('!')) {
            scores[EmotionCategory.ANGRY] = (scores[EmotionCategory.ANGRY] ?: 0) + 1
            scores[EmotionCategory.MOTIVATIONAL] = (scores[EmotionCategory.MOTIVATIONAL] ?: 0) + 1
            scores[EmotionCategory.HAPPY] = (scores[EmotionCategory.HAPPY] ?: 0) + 1
        }
        if (sentence.contains("...") || sentence.contains("…")) {
            scores[EmotionCategory.SUSPENSE] = (scores[EmotionCategory.SUSPENSE] ?: 0) + 2
            scores[EmotionCategory.EMOTIONAL] = (scores[EmotionCategory.EMOTIONAL] ?: 0) + 1
        }

        val best = scores.maxByOrNull { it.value }
        return if (best != null && best.value >= 2) best.key else fallbackEmotion
    }
}
