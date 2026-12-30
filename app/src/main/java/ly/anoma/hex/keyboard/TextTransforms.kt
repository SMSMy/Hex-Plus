package ly.anoma.hex.keyboard

import ly.anoma.hex.speech.AiPrompts

/** Pure-JVM local text transforms offered inside the instant Selection Strip (100% local, zero AI). */
internal enum class TextTransformKind {
    FixLayout,
    DigitsToArabic,
    DigitsToLatin,
    UpperCase,
    LowerCase,
    Capitalize,
    StripDiacritics,
    StripTatweel,
    NormalizeSpaces,
}

internal object TextTransforms {
    private val DIACRITICS = Regex("[\\u064B-\\u065F\\u0670]")
    private val TATWEEL = '\u0640'
    private val SPACES = Regex("[ \\t\\u00A0]+")
    private val BASMALA_RAW = Regex("[\\s\\u064B-\\u065F\\u0670]+")

    /** Conservatively detects Quranic text (ornate markers, waqf/tajweed marks, Alef Wasla, Dagger Alif,
     * or Basmala) so StripDiacritics never strips sacred Quranic diacritics. */
    fun looksQuranic(text: String): Boolean {
        if (AiPrompts.hasQuranMarkers(text)) return true
        if (text.any { it == '\u0671' || it == '\u0670' || it in '\u06E1'..'\u06E8' || it in '\u06EA'..'\u06ED' }) return true
        val bare = BASMALA_RAW.replace(text, "")
        return "بسماللهالرحمنالرحيم" in bare
    }

    fun apply(text: String, kind: TextTransformKind, arabicStyle: ArabicLayoutStyle = ArabicLayoutStyle.Default): String? {
        if (text.isEmpty()) return null
        val converted = when (kind) {
            TextTransformKind.FixLayout -> FixLayout.convert(text, arabicStyle)?.text
            TextTransformKind.DigitsToArabic -> toEasternArabicDigits(text)
            TextTransformKind.DigitsToLatin -> toLatinDigits(text)
            TextTransformKind.UpperCase -> text.uppercase()
            TextTransformKind.LowerCase -> text.lowercase()
            TextTransformKind.Capitalize -> text.split(' ').joinToString(" ") { token ->
                token.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
            TextTransformKind.StripDiacritics -> {
                // Quran verse protection: never strip diacritics from Quranic text or verses.
                if (looksQuranic(text)) null
                else DIACRITICS.replace(text, "")
            }
            TextTransformKind.StripTatweel -> text.replace(TATWEEL.toString(), "")
            TextTransformKind.NormalizeSpaces -> SPACES.replace(text.trim().replace("\r\n", "\n"), " ")
                .lines().joinToString("\n") { line -> line.trim().replace(Regex(" +"), " ") }
                .trim()
        } ?: return null
        return converted.takeIf { it != text }
    }

    fun availableFor(
        text: String?,
        secure: Boolean,
        keyEventEditor: Boolean,
        arabicStyle: ArabicLayoutStyle = ArabicLayoutStyle.Default,
        maxTransforms: Int = 4,
    ): List<TextTransformKind> {
        if (secure || keyEventEditor || text.isNullOrEmpty()) return emptyList()
        val candidates = listOf(
            TextTransformKind.FixLayout,
            TextTransformKind.DigitsToArabic,
            TextTransformKind.DigitsToLatin,
            TextTransformKind.UpperCase,
            TextTransformKind.LowerCase,
            TextTransformKind.Capitalize,
            TextTransformKind.StripDiacritics,
            TextTransformKind.StripTatweel,
            TextTransformKind.NormalizeSpaces,
        )
        val out = ArrayList<TextTransformKind>(maxTransforms)
        for (kind in candidates) {
            if (apply(text, kind, arabicStyle) != null) {
                out += kind
                if (out.size >= maxTransforms) break
            }
        }
        return out
    }

    fun toEasternArabicDigits(text: String): String = buildString(text.length) {
        for (ch in text) append(if (ch in '0'..'9') ('٠'.code + (ch.code - '0'.code)).toChar() else ch)
    }

    fun toLatinDigits(text: String): String = buildString(text.length) {
        for (ch in text) {
            when (ch) {
                in '٠'..'٩' -> append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> append(('0'.code + (ch.code - '۰'.code)).toChar())
                else -> append(ch)
            }
        }
    }
}
