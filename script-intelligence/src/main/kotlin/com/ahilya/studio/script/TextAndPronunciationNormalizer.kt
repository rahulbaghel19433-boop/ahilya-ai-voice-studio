package com.ahilya.studio.script

import com.ahilya.studio.core.model.PronunciationRule
import com.ahilya.studio.core.model.StudioLanguage

object TextAndPronunciationNormalizer {

    val builtInRules: List<PronunciationRule> = listOf(
        PronunciationRule(sourceWord = "डॉ.", phoneticReplacement = "डॉक्टर", languageCode = "hi", isBuiltIn = true),
        PronunciationRule(sourceWord = "प्रो.", phoneticReplacement = "प्रोफेसर", languageCode = "hi", isBuiltIn = true),
        PronunciationRule(sourceWord = "कि.मी.", phoneticReplacement = "किलोमीटर", languageCode = "hi", isBuiltIn = true),
        PronunciationRule(sourceWord = "से.मी.", phoneticReplacement = "सेंटीमीटर", languageCode = "hi", isBuiltIn = true),
        PronunciationRule(sourceWord = "मि.मी.", phoneticReplacement = "मिलीमीटर", languageCode = "hi", isBuiltIn = true),
        PronunciationRule(sourceWord = "स्व.", phoneticReplacement = "स्वर्गीय", languageCode = "hi", isBuiltIn = true),
        PronunciationRule(sourceWord = "पं.", phoneticReplacement = "पंडित", languageCode = "hi", isBuiltIn = true),
        PronunciationRule(sourceWord = "इत्यादि", phoneticReplacement = "इत्यादि", languageCode = "hi", isBuiltIn = true),
        PronunciationRule(sourceWord = "AI", phoneticReplacement = "ए आई", languageCode = "hi", isBuiltIn = true),
        PronunciationRule(sourceWord = "API", phoneticReplacement = "ए पी आई", languageCode = "hi", isBuiltIn = true),
        PronunciationRule(sourceWord = "ISRO", phoneticReplacement = "इसरो", languageCode = "hi", isBuiltIn = true),
        PronunciationRule(sourceWord = "NASA", phoneticReplacement = "नासा", languageCode = "hi", isBuiltIn = true),
        PronunciationRule(sourceWord = "Dr.", phoneticReplacement = "Doctor", languageCode = "en", isBuiltIn = true),
        PronunciationRule(sourceWord = "Mr.", phoneticReplacement = "Mister", languageCode = "en", isBuiltIn = true),
        PronunciationRule(sourceWord = "Mrs.", phoneticReplacement = "Missus", languageCode = "en", isBuiltIn = true),
        PronunciationRule(sourceWord = "etc.", phoneticReplacement = "etcetera", languageCode = "en", isBuiltIn = true),
        PronunciationRule(sourceWord = "vs.", phoneticReplacement = "versus", languageCode = "en", isBuiltIn = true),
        // Common tricky Sanskrit/Hindi conjuncts and loanwords for cleaner Kokoro G2P
        PronunciationRule(sourceWord = "हृदय", phoneticReplacement = "ह्रिदय", languageCode = "hi", isBuiltIn = true),
        PronunciationRule(sourceWord = "कृपया", phoneticReplacement = "क्रिपया", languageCode = "hi", isBuiltIn = true),
        PronunciationRule(sourceWord = "ऋषि", phoneticReplacement = "रिषि", languageCode = "hi", isBuiltIn = true),
        PronunciationRule(sourceWord = "ज्ञान", phoneticReplacement = "ग्यान", languageCode = "hi", isBuiltIn = true),
        PronunciationRule(sourceWord = "अहिल्या", phoneticReplacement = "अहिल्या", languageCode = "hi", isBuiltIn = true),
    )

    fun detectSegmentLanguage(text: String, projectPrimary: StudioLanguage): StudioLanguage {
        var devanagariCount = 0
        var latinCount = 0
        var arabicCount = 0
        var marathiSpecificCount = 0

        for (ch in text) {
            when (ch) {
                'ळ', 'ऱ' -> {
                    devanagariCount++
                    marathiSpecificCount++
                }
                in '\u0900'..'\u097F' -> devanagariCount++
                in 'a'..'z', in 'A'..'Z' -> latinCount++
                in '\u0600'..'\u06FF' -> arabicCount++
            }
        }

        return when {
            arabicCount > devanagariCount && arabicCount > latinCount -> StudioLanguage.URDU
            marathiSpecificCount > 0 || (projectPrimary == StudioLanguage.MARATHI && devanagariCount > 0) ->
                StudioLanguage.MARATHI
            devanagariCount > 0 && latinCount == 0 -> StudioLanguage.HINDI
            latinCount > 0 && devanagariCount == 0 -> StudioLanguage.ENGLISH
            devanagariCount >= latinCount -> StudioLanguage.HINDI
            else -> projectPrimary
        }
    }

    fun normalizeForSynthesis(
        rawSegment: String,
        detectedLanguage: StudioLanguage,
        userRules: List<PronunciationRule>,
    ): String {
        var text = rawSegment
            .replace("\u200B", "")
            .replace("\u200C", "")
            .replace("\u200D", "")
            .replace("“", "\"")
            .replace("”", "\"")
            .replace("‘", "'")
            .replace("’", "'")
            .replace("—", ", ")
            .replace("–", ", ")
            .replace("।", ".")
            .replace("॥", ".")
            .replace(Regex("""\s+"""), " ")
            .trim()

        // Marathi retroflex 'ळ' has no glyph in standard Hindi Kokoro G2P; map to 'ल' so it doesn't drop silently.
        if (detectedLanguage == StudioLanguage.MARATHI || text.contains('ळ')) {
            text = text.replace('ळ', 'ल').replace('ऱ', 'र')
        }

        // Apply custom user pronunciation rules first (higher priority), then built-in rules
        val orderedRules = userRules.sortedByDescending { it.sourceWord.length } +
            builtInRules.sortedByDescending { it.sourceWord.length }

        val preferHindi = detectedLanguage != StudioLanguage.ENGLISH
        for (rule in orderedRules) {
            if (rule.sourceWord.isBlank()) continue
            val isAsciiWord = rule.sourceWord.all { it.code < 128 && (it.isLetterOrDigit() || it == '.') }
            text = if (isAsciiWord) {
                val escaped = Regex.escape(rule.sourceWord)
                val pattern = if (rule.sourceWord.endsWith(".")) {
                    Regex("(?<![A-Za-z0-9])$escaped", RegexOption.IGNORE_CASE)
                } else {
                    Regex("\\b$escaped\\b", RegexOption.IGNORE_CASE)
                }
                pattern.replace(text, Regex.escapeReplacement(rule.phoneticReplacement))
            } else {
                text.replace(rule.sourceWord, rule.phoneticReplacement)
            }
        }

        text = HindiNumberNormalizer.normalizeAll(text, preferHindi = preferHindi)

        // Ensure trailing sentence termination for clean acoustic end-of-utterance decay
        if (text.isNotEmpty() && text.last() !in charArrayOf('.', '!', '?', ',', ';', ':')) {
            text += "."
        }
        return text
    }
}
