package ly.anoma.hex.speech

import java.util.Locale

/** The result of cleaning a raw Whisper transcript and formatting it for insertion. [cleaned] keeps null for a
 * failed decode (never coerced to ""), [stripped] is true when a hallucination phrase was removed, and [formatted]
 * is the visible text passed into OpenCode polish and insertion. */
internal data class CleanedTranscript(val cleaned: String?, val stripped: Boolean, val formatted: String?)

/** Cleans a raw transcript after Whisper decode and before [SpokenText.format], keeping null (decode failure)
 * distinct from "" (nothing left after stripping hallucinations). [MicCapture] passes [CleanedTranscript.cleaned]
 * to DictationTracker so stripped phrases never reach style learning. */
internal fun prepareTranscript(raw: String?, options: SpeechOptions): CleanedTranscript {
    val cleaned = raw?.let(SpeechHallucinations::clean)
    val stripped = raw != null && raw.isNotBlank() && cleaned != raw
    val formatted = cleaned?.let { SpokenText.format(it, options) }
    return CleanedTranscript(cleaned, stripped, formatted)
}

/** Removes known Whisper hallucination phrases from silence, noise or transcript edges without deleting real
 * speech. Pure Kotlin/JVM (no Android dependencies), safe for unit tests under any default locale. */
internal object SpeechHallucinations {
    private const val SENTENCE_ENDERS = ".!?؟…"
    private const val CLOSING_AFTER_END = "\"'»”’)]"
    private const val EDGE_PUNCTUATION = ".!?؟،,؛;:…\"'«»“”‘’()[]-–—"

    // Patterns match against normalized text: Arabic diacritics/tatweel removed, ا/أ/إ/آ/ٱ unified, ة->ه, ى->ي,
    // lowercased with Locale.ROOT. Note "على" normalizes to "علي" via ى->ي, so the pattern uses "علي".
    private val patterns = listOf(
        Regex("""ترجمه\s+نانسي\s+قنقر"""),
        Regex("""اشتركوا?\s+في\s+القناه"""),
        Regex("""شكرا\s+(?:لكم\s+)?علي\s+المشاهده"""),
        Regex("""thanks?\s+(?:you\s+)?for\s+watching"""),
        Regex("""subtitles\s+by\b(?:\s+the)?\s+amara(?:\.org)?(?:\s+community)?"""),
        Regex("""please\s+subscribe"""),
    )

    private enum class Kind { Hallucination, PunctuationOnly, Real }

    private class Span(val start: Int, val end: Int)

    /** Returns [raw] with standalone leading/trailing Whisper hallucination phrases stripped, or "" when nothing
     * but hallucinations (and punctuation) remain. Never mutates the remaining user text or strips mid-sentence
     * occurrences inside real speech. */
    fun clean(raw: String): String {
        if (raw.isBlank()) return ""
        val segments = splitSegments(raw)
        if (segments.isEmpty()) return ""
        val kinds = ArrayList<Kind>(segments.size)
        for (span in segments) {
            val slice = raw.substring(span.start, span.end)
            kinds += when {
                isHallucination(slice) -> Kind.Hallucination
                slice.none(Char::isLetterOrDigit) -> Kind.PunctuationOnly
                else -> Kind.Real
            }
        }
        val firstReal = kinds.indexOfFirst { it == Kind.Real }
        if (firstReal < 0) {
            return if (kinds.any { it == Kind.Hallucination }) "" else raw
        }
        val lastReal = kinds.indexOfLast { it == Kind.Real }
        val trimLeading = (0 until firstReal).any { kinds[it] == Kind.Hallucination }
        val trimTrailing = (lastReal + 1 until segments.size).any { kinds[it] == Kind.Hallucination }
        if (!trimLeading && !trimTrailing) return raw
        val keepStart = if (trimLeading) segments[firstReal].start else 0
        val keepEnd = if (trimTrailing) segments[lastReal].end else raw.length
        val kept = raw.substring(keepStart, keepEnd).trim()
        return if (kept.any(Char::isLetterOrDigit)) kept else ""
    }

    internal fun normalizeForMatch(text: String): String {
        val sb = StringBuilder(text.length)
        for (c in text) {
            if (c in '\u064B'..'\u065F' || c == '\u0670' || c == '\u0640') continue
            val mapped = when (c) {
                'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                'ة' -> 'ه'
                'ى' -> 'ي'
                else -> c
            }
            if (mapped.isWhitespace()) {
                if (sb.isNotEmpty() && sb[sb.length - 1] != ' ') sb.append(' ')
            } else {
                sb.append(mapped)
            }
        }
        return sb.toString().lowercase(Locale.ROOT).trim { it.isWhitespace() || it in EDGE_PUNCTUATION }
    }

    private fun isHallucination(segment: String): Boolean {
        val normalized = normalizeForMatch(segment)
        if (normalized.isEmpty()) return false
        // Iterative match over one or more chained hallucination phrases separated only by whitespace/punctuation.
        var index = 0
        while (index < normalized.length) {
            val match = patterns.firstNotNullOfOrNull { it.matchAt(normalized, index) } ?: return false
            index = match.range.last + 1
            if (index < normalized.length) {
                val sepStart = index
                while (index < normalized.length &&
                    (normalized[index].isWhitespace() || normalized[index] in EDGE_PUNCTUATION)) {
                    index++
                }
                if (index == sepStart) return false
            }
        }
        return true
    }

    private fun splitSegments(raw: String): List<Span> {
        val spans = ArrayList<Span>()
        val n = raw.length
        var i = 0
        while (i < n) {
            while (i < n && raw[i].isWhitespace()) i++
            if (i >= n) break
            val start = i
            var end = i
            while (i < n && raw[i] != '\n' && raw[i] != '\r') {
                if (raw[i] in SENTENCE_ENDERS) {
                    var after = i + 1
                    while (after < n && raw[after] in SENTENCE_ENDERS) after++
                    while (after < n && raw[after] in CLOSING_AFTER_END) after++
                    if (after == n || raw[after].isWhitespace()) {
                        end = after
                        i = after
                        break
                    } else {
                        i = after
                        end = i
                        continue
                    }
                }
                i++
                end = i
            }
            if (i < n && (raw[i] == '\n' || raw[i] == '\r')) i++
            var trimmedEnd = end
            while (trimmedEnd > start && raw[trimmedEnd - 1].isWhitespace()) trimmedEnd--
            if (trimmedEnd > start) spans += Span(start, trimmedEnd)
        }
        return spans
    }
}
