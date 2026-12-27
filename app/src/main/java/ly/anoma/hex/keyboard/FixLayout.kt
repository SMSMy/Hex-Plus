package ly.anoma.hex.keyboard

import ly.anoma.hex.speech.Spoken

internal data class FixLayoutResult(
    val text: String,
    val targetLanguage: Spoken,
)

/** Converts text typed on the wrong keyboard layout (Arabic <-> English QWERTY), dynamically built from
 * [KeyboardLetters.rows] for all 5 ready-made Arabic layouts. Pure JVM-testable. */
internal object FixLayout {
    private val QWERTY_ROWS = listOf("qwertyuiop[]", "asdfghjkl;'", "zxcvbnm,./")

    internal data class Tables(
        val arToEn: Map<Char, Char>,
        val enToAr: Map<Char, Char>,
    )

    private val tablesByStyle: Map<ArabicLayoutStyle, Tables> = ArabicLayoutStyle.entries.associateWith { style ->
        val arabicRows = KeyboardLetters.rows(arabicLayoutCode(style))
        val arToEn = HashMap<Char, Char>()
        val enToAr = HashMap<Char, Char>()
        for (rowIdx in 0..2) {
            val arLine = arabicRows.getOrNull(rowIdx).orEmpty()
            val enLine = QWERTY_ROWS[rowIdx]
            val count = minOf(arLine.length, enLine.length)
            for (i in 0 until count) {
                val ar = arLine[i]
                val en = enLine[i]
                arToEn.putIfAbsent(ar, en)
                enToAr.putIfAbsent(en, ar)
            }
        }
        // Common hamza seats share the alef key position.
        val alefKey = arabicRows.getOrNull(1)?.getOrNull(4) ?: 'ا'
        val alefEn = QWERTY_ROWS[1][4]
        for (variant in listOf('أ', 'إ', 'آ', 'ٱ')) {
            arToEn.putIfAbsent(variant, alefEn)
            enToAr.putIfAbsent(alefEn, alefKey)
        }
        // Arabic punctuation mapped to standard Latin punctuation.
        arToEn['،'] = ','
        arToEn['؛'] = ';'
        arToEn['؟'] = '?'
        Tables(arToEn, enToAr)
    }

    private fun arabicLayoutCode(style: ArabicLayoutStyle): String = when (style) {
        ArabicLayoutStyle.Default -> KeyboardLetters.ARABIC_DEFAULT
        ArabicLayoutStyle.Iphone -> "ar"
        ArabicLayoutStyle.Microsoft -> KeyboardLetters.ARABIC_MICROSOFT
        ArabicLayoutStyle.Pc -> KeyboardLetters.ARABIC_PC
        ArabicLayoutStyle.Arabic2 -> KeyboardLetters.ARABIC_2
        ArabicLayoutStyle.Classic -> KeyboardLetters.ARABIC_CLASSIC
        ArabicLayoutStyle.FullPc -> KeyboardLetters.ARABIC_FULL_PC
    }

    fun tables(style: ArabicLayoutStyle): Tables = tablesByStyle.getValue(style)

    /** Auto-detects whether [text] was typed in Arabic on an English keyboard or vice versa, and converts it. */
    fun convert(text: String, style: ArabicLayoutStyle): FixLayoutResult? {
        if (text.isBlank()) return null
        val t = tables(style)
        var arabicCount = 0
        var latinCount = 0
        for (c in text) {
            if (c in '\u0600'..'\u06FF' || c in '\u0750'..'\u077F' || c in '\uFB50'..'\uFDFF' || c in '\uFE70'..'\uFEFF') {
                arabicCount++
            } else if (c in 'a'..'z' || c in 'A'..'Z') {
                latinCount++
            }
        }
        val toEnglish = arabicCount > 0 && arabicCount >= latinCount
        val sb = StringBuilder(text.length)
        var converted = 0
        if (toEnglish) {
            for (c in text) {
                val mapped = t.arToEn[c]
                if (mapped != null) {
                    sb.append(mapped); converted++
                } else {
                    sb.append(c)
                }
            }
            if (converted == 0) return null
            return FixLayoutResult(sb.toString(), Spoken.English)
        } else {
            for (c in text) {
                val mapped = t.enToAr[c.lowercaseChar()]
                if (mapped != null) {
                    sb.append(mapped); converted++
                } else {
                    sb.append(c)
                }
            }
            if (converted == 0) return null
            return FixLayoutResult(sb.toString(), Spoken.Arabic)
        }
    }

    /** Extracts the trailing word/token before the cursor (used when no text is selected). */
    fun extractTrailingToken(before: String): String? {
        val trimmed = before.trimEnd()
        if (trimmed.isEmpty()) return null
        var i = trimmed.length - 1
        while (i >= 0 && !trimmed[i].isWhitespace()) i--
        return trimmed.substring(i + 1).takeIf { it.isNotEmpty() }
    }
}
