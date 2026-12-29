package com.ahilya.studio.script

/**
 * Normalizes Devanagari/Arabic numerals, Indian currency, dates, times, and percentages
 * into natural spoken Hindi (or English when the surrounding context is purely Latin).
 *
 * Particularly important for Kokoro-82M because the model's front-end notes that
 * very large Hindi numbers (>= 1,000,000) can otherwise be misread as years.
 */
object HindiNumberNormalizer {
    private val devanagariDigits = mapOf(
        '०' to '0', '१' to '1', '२' to '2', '३' to '3', '४' to '4',
        '५' to '5', '६' to '6', '७' to '7', '८' to '8', '९' to '9',
    )

    private val hindiUnits0To99 = arrayOf(
        "शून्य", "एक", "दो", "तीन", "चार", "पाँच", "छह", "सात", "आठ", "नौ",
        "दस", "ग्यारह", "बारह", "तेरह", "चौदह", "पंद्रह", "सोलह", "सत्रह", "अठारह", "उन्नीस",
        "बीस", "इक्कीस", "बाईस", "तेईस", "चौबीस", "पच्चीस", "छब्बीस", "सत्ताईस", "अट्ठाईस", "उनतीस",
        "तीस", "इकतीस", "बत्तीस", "तैंतीस", "चौंतीस", "पैंतीस", "छत्तीस", "सैंतीस", "अड़तीस", "उनतालीस",
        "चालीस", "इकतालीस", "बयालीस", "तैंतालीस", "चवालीस", "पैंतालीस", "छियालीस", "सैंतालीस", "अड़तालीस", "उनचास",
        "पचास", "इक्यावन", "बावन", "तिरेपन", "चौवन", "पचपन", "छप्पन", "सत्तावन", "अट्ठावन", "उनसठ",
        "साठ", "इकसठ", "बासठ", "तिरेसठ", "चौंसठ", "पैंसठ", "छियासठ", "सड़सठ", "अड़सठ", "उनहत्तर",
        "सत्तर", "इकहत्तर", "बहत्तर", "तिहत्तर", "चौहत्तर", "पचहत्तर", "छिहत्तर", "सतहत्तर", "अठहत्तर", "उनासी",
        "अस्सी", "इक्यासी", "बयासी", "तिरासी", "चौरासी", "पचासी", "छियासी", "सत्तासी", "अट्ठासी", "नवासी",
        "नब्बे", "इक्यानवे", "बानवे", "तिरानवे", "चौरानवे", "पचानवे", "छियानवे", "सत्तानवे", "अट्ठानवे", "निन्यानवे",
    )

    private val hindiMonths = mapOf(
        1 to "जनवरी", 2 to "फरवरी", 3 to "मार्च", 4 to "अप्रैल",
        5 to "मई", 6 to "जून", 7 to "जुलाई", 8 to "अगस्त",
        9 to "सितंबर", 10 to "अक्टूबर", 11 to "नवंबर", 12 to "दिसंबर",
    )

    private val dateRegex = Regex("""\b([0-3]?\d)[/-]([01]?\d)[/-](\d{2,4})\b""")
    private val timeRegex = Regex("""\b([01]?\d|2[0-3]):([0-5]\d)\b""")
    private val rupeeRegex = Regex("""(?:₹|Rs\.?|INR)\s*([0-9०-९,]+(?:\.[0-9०-९]+)?)""")
    private val dollarRegex = Regex("""\$\s*([0-9,]+(?:\.[0-9]+)?)""")
    private val percentRegex = Regex("""([0-9०-९,]+(?:\.[0-9०-९]+)?)\s*%""")
    private val decimalOrIntRegex = Regex("""(?<![\w/.-])([0-9०-९,]+(?:\.[0-9०-९]+)?)(?![\w/.-])""")

    fun normalizeDevanagariDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(devanagariDigits[ch] ?: ch)
        }
        return sb.toString()
    }

    fun normalizeAll(text: String, preferHindi: Boolean): String {
        var out = normalizeDevanagariDigits(text)

        if (!preferHindi) {
            // Keep English numbers clean, expand currency/percent for clear English TTS reading
            out = rupeeRegex.replace(out) { m -> "${m.groupValues[1].replace(",", "")} rupees" }
            out = percentRegex.replace(out) { m -> "${m.groupValues[1].replace(",", "")} percent" }
            return out
        }

        // 1. Dates: 28/12/2026 -> अट्ठाईस दिसंबर दो हजार छब्बीस
        out = dateRegex.replace(out) { m ->
            val day = m.groupValues[1].toIntOrNull()
            val month = m.groupValues[2].toIntOrNull()
            val yearRaw = m.groupValues[3].toIntOrNull()
            if (day != null && day in 1..31 && month != null && month in 1..12 && yearRaw != null) {
                val fullYear = if (yearRaw < 100) 2000 + yearRaw else yearRaw
                "${integerToHindiWords(day.toLong())} ${hindiMonths[month]} ${integerToHindiWords(fullYear.toLong())}"
            } else {
                m.value
            }
        }

        // 2. Time: 09:30 -> नौ बजकर तीस मिनट
        out = timeRegex.replace(out) { m ->
            val hour = m.groupValues[1].toIntOrNull() ?: return@replace m.value
            val min = m.groupValues[2].toIntOrNull() ?: return@replace m.value
            if (min == 0) {
                "${integerToHindiWords(hour.toLong())} बजे"
            } else {
                "${integerToHindiWords(hour.toLong())} बजकर ${integerToHindiWords(min.toLong())} मिनट"
            }
        }

        // 3. Currency: ₹1,500 -> एक हजार पाँच सौ रुपये
        out = rupeeRegex.replace(out) { m ->
            val clean = m.groupValues[1].replace(",", "")
            "${numberStringToHindiWords(clean)} रुपये"
        }

        out = dollarRegex.replace(out) { m ->
            val clean = m.groupValues[1].replace(",", "")
            "${numberStringToHindiWords(clean)} डॉलर"
        }

        // 4. Percentages: 45% -> पैंतालीस प्रतिशत
        out = percentRegex.replace(out) { m ->
            val clean = m.groupValues[1].replace(",", "")
            "${numberStringToHindiWords(clean)} प्रतिशत"
        }

        // 5. Standalone integers & decimals
        out = decimalOrIntRegex.replace(out) { m ->
            val raw = m.groupValues[1].replace(",", "")
            if (raw.isEmpty() || raw.count { it == '.' } > 1) {
                m.value
            } else {
                numberStringToHindiWords(raw)
            }
        }

        return out
    }

    fun numberStringToHindiWords(raw: String): String {
        val parts = raw.split('.')
        val intPart = parts[0].toLongOrNull() ?: return raw
        val intWords = integerToHindiWords(intPart)
        if (parts.size == 1) return intWords
        val decDigits = parts[1].mapNotNull { ch ->
            ch.digitToIntOrNull()?.let { hindiUnits0To99[it] }
        }.joinToString(" ")
        return if (decDigits.isBlank()) intWords else "$intWords दशमलव $decDigits"
    }

    fun integerToHindiWords(number: Long): String {
        if (number == 0L) return hindiUnits0To99[0]
        if (number < 0L) return "माइनस ${integerToHindiWords(-number)}"
        if (number > 9_999_999_999L) {
            return number.toString().map { hindiUnits0To99[it.digitToInt()] }.joinToString(" ")
        }

        var n = number
        val parts = mutableListOf<String>()

        val arab = n / 1_000_000_000L
        if (arab > 0) {
            parts.add("${integerToHindiWords(arab)} अरब")
            n %= 1_000_000_000L
        }

        val crore = n / 10_000_000L
        if (crore > 0) {
            parts.add("${integerToHindiWords(crore)} करोड़")
            n %= 10_000_000L
        }

        val lakh = n / 100_000L
        if (lakh > 0) {
            parts.add("${integerToHindiWords(lakh)} लाख")
            n %= 100_000L
        }

        val thousand = n / 1_000L
        if (thousand > 0) {
            parts.add("${integerToHindiWords(thousand)} हजार")
            n %= 1_000L
        }

        val hundred = n / 100L
        if (hundred > 0) {
            parts.add("${hindiUnits0To99[hundred.toInt()]} सौ")
            n %= 100L
        }

        if (n > 0) {
            parts.add(hindiUnits0To99[n.toInt()])
        }

        return parts.joinToString(" ")
    }
}
