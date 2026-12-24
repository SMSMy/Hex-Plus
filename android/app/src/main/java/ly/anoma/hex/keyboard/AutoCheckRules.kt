package ly.anoma.hex.keyboard

import ly.anoma.hex.speech.AiPrompts
import java.text.Normalizer

/** One end-of-line slice with leading/trailing whitespace preserved so replacement never alters spacing. */
internal data class LineSlice(
    val raw: String,
    val leading: String,
    val core: String,
    val trailing: String,
)

/** Pure JVM rules for auto-checking the line ending at the cursor. */
internal object AutoCheckRules {
    const val IDLE_DELAY_MS = 2_000L
    const val COOLDOWN_MS = 10_000L
    const val READ_TIMEOUT_MS = 8_000
    const val MAX_LINE_CHARS = 800
    const val MIN_CHARS = 12
    const val MIN_WORDS = 3

    /** Extracts the current line ending at the cursor when no non-newline text follows it. */
    fun extractEndLine(before: String, afterFirst: Char?, maxChars: Int = MAX_LINE_CHARS): LineSlice? {
        if (afterFirst != null && afterFirst != '\n' && afterFirst != '\r') return null
        val lineStart = maxOf(before.lastIndexOf('\n'), before.lastIndexOf('\r')) + 1
        val raw = before.substring(lineStart)
        if (raw.isEmpty() || raw.length > maxChars) return null
        val firstNonWs = raw.indexOfFirst { !it.isWhitespace() }
        if (firstNonWs < 0) return null
        val lastNonWs = raw.indexOfLast { !it.isWhitespace() }
        return LineSlice(
            raw = raw,
            leading = raw.substring(0, firstNonWs),
            core = raw.substring(firstNonWs, lastNonWs + 1),
            trailing = raw.substring(lastNonWs + 1),
        )
    }

    fun wordCount(text: String): Int {
        var count = 0
        var inWord = false
        var hasAlnum = false
        for (c in text) {
            if (c.isWhitespace()) {
                if (inWord && hasAlnum) count++
                inWord = false
                hasAlnum = false
            } else {
                inWord = true
                if (c.isLetterOrDigit()) hasAlnum = true
            }
        }
        if (inWord && hasAlnum) count++
        return count
    }

    fun shouldCheck(
        core: String,
        lastCheckedCore: String?,
        dismissedCore: String?,
        lastCheckAt: Long?,
        now: Long,
        cooldownMs: Long = COOLDOWN_MS,
    ): Boolean {
        if (core.length < MIN_CHARS) return false
        if (!core.any { it.isLetter() }) return false
        if (wordCount(core) < MIN_WORDS) return false
        if (AiPrompts.hasQuranMarkers(core)) return false
        if (core == lastCheckedCore) return false
        if (core == dismissedCore) return false
        if (lastCheckAt != null && (now - lastCheckAt) < cooldownMs) return false
        return true
    }

    fun isMeaningfulChange(originalCore: String, suggested: String): Boolean {
        val trimmed = suggested.trim()
        if (trimmed.isEmpty() || '\n' in trimmed || '\r' in trimmed) return false
        return normalizeForCompare(originalCore) != normalizeForCompare(trimmed)
    }

    fun matchesAtEnd(beforeWithBoundary: String?, afterFirst: Char?, expectedRaw: String): Boolean {
        if (afterFirst != null && afterFirst != '\n' && afterFirst != '\r') return false
        val b = beforeWithBoundary ?: return false
        if (b == expectedRaw) return true
        return b.length == expectedRaw.length + 1 &&
            (b[0] == '\n' || b[0] == '\r') &&
            b.regionMatches(1, expectedRaw, 0, expectedRaw.length)
    }

    fun replacement(slice: LineSlice, suggestion: String): String =
        slice.leading + suggestion.trim() + slice.trailing

    private fun normalizeForCompare(text: String): String {
        val sb = StringBuilder(text.length)
        for (c in text) {
            if (c == '\u200B' || c == '\uFEFF') continue
            sb.append(c)
        }
        return Normalizer.normalize(sb.toString().trim(), Normalizer.Form.NFC)
    }
}
