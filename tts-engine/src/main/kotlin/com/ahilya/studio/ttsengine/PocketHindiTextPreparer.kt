package com.ahilya.studio.ttsengine

data class PocketClause(
    val devanagariText: String,
    val postPauseMs: Int,
)

/**
 * Prepares normalized Hindi/mixed scripts cleanly for Pocket TTS Hindi (`tokenizer.model`),
 * whose SentencePiece BPE vocabulary strictly covers Devanagari (`U+0900..U+097F`) without
 * punctuation, digits, or Latin symbols. Splits on punctuation into timed silence pauses and
 * phonetically maps digits & common English terms into spoken Devanagari so zero `<unk>` tokens occur.
 */
object PocketHindiTextPreparer {

    private val commonEnglishWords = mapOf(
        "ai" to "ए आई",
        "studio" to "स्टूडियो",
        "voice" to "वॉइस",
        "ahilya" to "अहिल्या",
        "hello" to "हेलो",
        "hi" to "हाय",
        "welcome" to "वेलकम",
        "story" to "स्टोरी",
        "audio" to "ऑडियो",
        "video" to "वीडियो",
        "offline" to "ऑफलाइन",
        "online" to "ऑनलाइन",
        "free" to "फ्री",
        "clone" to "क्लोन",
        "cloning" to "क्लोनिंग",
        "model" to "मॉडल",
        "hindi" to "हिंदी",
        "english" to "इंग्लिश",
        "app" to "ऐप",
        "mobile" to "मोबाइल",
        "phone" to "फ़ोन",
        "record" to "रिकॉर्ड",
        "recording" to "रिकॉर्डिंग",
        "natural" to "नेचुरल",
        "real" to "रियल",
        "best" to "बेस्ट",
        "good" to "गुड",
        "morning" to "मॉर्निंग",
        "evening" to "ईवनिंग",
        "night" to "नाइट",
        "thank" to "थैंक",
        "thanks" to "थैंक्स",
        "you" to "यू",
        "please" to "प्लीज",
        "ok" to "ओके",
        "okay" to "ओके",
        "yes" to "यस",
        "no" to "नो",
        "subscribe" to "सब्सक्राइब",
        "like" to "लाइक",
        "share" to "शेयर",
        "channel" to "चैनल",
        "youtube" to "यूट्यूब",
        "reels" to "रील्स",
        "shorts" to "शॉर्ट्स",
        "podcast" to "पॉडकास्ट",
        "episode" to "एपिसोड",
        "part" to "पार्ट",
        "chapter" to "चैप्टर",
        "download" to "डाउनलोड",
        "export" to "एक्सपोर्ट",
        "save" to "सेव",
    )

    private val hindiDigits = mapOf(
        '0' to "शून्य", '1' to "एक", '2' to "दो", '3' to "तीन", '4' to "चार",
        '5' to "पांच", '6' to "छह", '7' to "सात", '8' to "आठ", '9' to "नौ",
        '०' to "शून्य", '१' to "एक", '२' to "दो", '३' to "तीन", '४' to "चार",
        '५' to "पांच", '६' to "छह", '७' to "सात", '८' to "आठ", '९' to "नौ",
    )

    private val letterNames = mapOf(
        'a' to "ए", 'b' to "बी", 'c' to "सी", 'd' to "डी", 'e' to "ई",
        'f' to "एफ", 'g' to "जी", 'h' to "एच", 'i' to "आई", 'j' to "जे",
        'k' to "के", 'l' to "एल", 'm' to "एम", 'n' to "एन", 'o' to "ओ",
        'p' to "पी", 'q' to "क्यू", 'r' to "आर", 's' to "एस", 't' to "टी",
        'u' to "यू", 'v' to "वी", 'w' to "डब्ल्यू", 'x' to "एक्स", 'y' to "वाई", 'z' to "जेड",
    )

    fun splitToClauses(text: String, sentenceGapMs: Int, commaGapMs: Int = 180): List<PocketClause> {
        if (text.isBlank()) return emptyList()
        val result = ArrayList<PocketClause>()
        val rawSegments = Regex("([^।.!?\\n,;:\\-—]+)(?:([।.!?\\n])|([,;:\\-—]))?")
            .findAll(text)
            .toList()

        for (match in rawSegments) {
            val rawChunk = match.groupValues[1].trim()
            if (rawChunk.isEmpty()) continue
            val isSentenceStop = match.groupValues[2].isNotEmpty()
            val pause = if (isSentenceStop) sentenceGapMs.coerceIn(120, 1500) else commaGapMs.coerceIn(80, 600)

            val devanagariWords = toPureDevanagari(rawChunk)
                .split(Regex("\\s+"))
                .filter { it.isNotBlank() }

            if (devanagariWords.isEmpty()) continue

            // Cap clauses at 11 words so Pocket TTS EOS logit triggers accurately without cutoff
            val maxWords = 11
            var i = 0
            while (i < devanagariWords.size) {
                val end = (i + maxWords).coerceAtMost(devanagariWords.size)
                val slice = devanagariWords.subList(i, end).joinToString(" ")
                val slicePause = if (end == devanagariWords.size) pause else 120
                result.add(PocketClause(slice, slicePause))
                i = end
            }
        }
        return result
    }

    fun toPureDevanagari(input: String): String {
        val sb = StringBuilder()
        val tokens = input.split(Regex("\\s+"))
        for (tok in tokens) {
            val cleaned = tok.trim { ch ->
                ch !in '\u0900'..'\u097F' && !ch.isLetterOrDigit()
            }
            if (cleaned.isEmpty()) continue

            val hasLatin = cleaned.any { it in 'A'..'Z' || it in 'a'..'z' }
            val hasDigit = cleaned.any { it.isDigit() || it in '०'..'९' }

            when {
                !hasLatin && !hasDigit -> {
                    appendDevanagariOnly(cleaned, sb)
                }
                hasLatin -> {
                    val lower = cleaned.lowercase().filter { it in 'a'..'z' }
                    val mapped = commonEnglishWords[lower] ?: transliterateLatinWord(lower)
                    if (mapped.isNotBlank()) {
                        if (sb.isNotEmpty()) sb.append(' ')
                        sb.append(mapped)
                    }
                }
                else -> {
                    for (ch in cleaned) {
                        val word = hindiDigits[ch]
                        if (word != null) {
                            if (sb.isNotEmpty()) sb.append(' ')
                            sb.append(word)
                        }
                    }
                }
            }
        }
        return sb.toString().trim()
    }

    private fun appendDevanagariOnly(token: String, sb: StringBuilder) {
        val filtered = buildString {
            for (ch in token) {
                if (ch in '\u0900'..'\u097F' && ch != '।' && ch != '॥') {
                    append(ch)
                }
            }
        }
        if (filtered.isNotBlank()) {
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(filtered)
        }
    }

    private fun transliterateLatinWord(lower: String): String {
        if (lower.isEmpty()) return ""
        if (lower.length <= 3 && lower.all { it !in "aeiou" }) {
            return lower.mapNotNull { letterNames[it] }.joinToString(" ")
        }
        val sb = StringBuilder()
        var i = 0
        var first = true
        while (i < lower.length) {
            val rest = lower.substring(i)
            val two = if (rest.length >= 2) rest.substring(0, 2) else ""
            when {
                two == "sh" -> { sb.append("श"); i += 2 }
                two == "ch" -> { sb.append("च"); i += 2 }
                two == "th" -> { sb.append("थ"); i += 2 }
                two == "ph" -> { sb.append("फ"); i += 2 }
                two == "kh" -> { sb.append("ख"); i += 2 }
                two == "gh" -> { sb.append("घ"); i += 2 }
                two == "bh" -> { sb.append("भ"); i += 2 }
                two == "dh" -> { sb.append("ध"); i += 2 }
                two == "aa" -> { sb.append(if (first) "आ" else "ा"); i += 2 }
                two == "ee" -> { sb.append(if (first) "ई" else "ी"); i += 2 }
                two == "oo" -> { sb.append(if (first) "ऊ" else "ू"); i += 2 }
                two == "ai" -> { sb.append(if (first) "ऐ" else "ै"); i += 2 }
                two == "au" -> { sb.append(if (first) "औ" else "ौ"); i += 2 }
                else -> {
                    val c = lower[i]
                    val piece = when (c) {
                        'a' -> if (first) "अ" else ""
                        'e' -> if (first) "ए" else "े"
                        'i' -> if (first) "इ" else "ि"
                        'o' -> if (first) "ओ" else "ो"
                        'u' -> if (first) "उ" else "ु"
                        'b' -> "ब"; 'c' -> "क"; 'd' -> "ड"; 'f' -> "फ"; 'g' -> "ग"
                        'h' -> "ह"; 'j' -> "ज"; 'k' -> "क"; 'l' -> "ल"; 'm' -> "म"
                        'n' -> "न"; 'p' -> "प"; 'q' -> "क"; 'r' -> "र"; 's' -> "स"
                        't' -> "ट"; 'v', 'w' -> "व"; 'x' -> "क्स"; 'y' -> "य"; 'z' -> "ज़"
                        else -> ""
                    }
                    sb.append(piece)
                    i += 1
                }
            }
            first = false
        }
        return sb.toString()
    }
}
