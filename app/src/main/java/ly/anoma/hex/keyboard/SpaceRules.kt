package ly.anoma.hex.keyboard

/** Where spaces go, as Gboard puts them (black box, Pixel 8 emulator, API 36), and iPhone Hex where
 * Gboard differs for the worse. */
internal object SpaceRules {
    /** Two spaces this close together after a word become ". " (Gboard: 0.87 s did, 1.07 s didn't). */
    const val DOUBLE_SPACE_MS = 950L

    /** Marks that take the space a picked suggestion typed ("Hello" picked, then "," gives "Hello,"). */
    const val CLAUSE_MARKS = ",.!?;:)\u060C\u061B\u061F"

    /** What goes against the word before rather than after a space a pick held (iPhone Hex's joiners).
     * The closing typographic quote and apostrophe (Labs › Keyboard › Smart quotes) join as their
     * straight forms do; the opening forms never do, so a long-pressed “ keeps the space before it. */
    const val JOINERS = ",.!?;:)]}'-/\"»…’”\u060C\u061B\u061F}"

    /** Core punctuation marks that take smart auto-space (ASCII SwiftKey default + Arabic pack).
     * Deliberately omits ASCII `:` and `;` so timestamps (`10:30`), URLs, and code stay untouched. */
    const val AUTO_SPACE_MARKS = ".,!?}])\u060C\u061B\u061F"

    /** Marks excluded from quick-period (both ASCII and Arabic punctuation, plus whitespace). */
    private const val PERIOD_EXCLUDED = ".\u3002!?\n\t,:;-\u060C\u061B\u061F"

    /** Result of smart auto-space punctuation evaluation for a single mark. */
    data class AutoSpaceEdit(
        val deleteBefore: Int,
        val textToInsert: String,
        val addedTrailingSpace: Boolean,
    )

    fun isAutoSpaceMark(ch: Char): Boolean = ch in AUTO_SPACE_MARKS

    /** Only a single ASCII space or ZWSP is swallowed before a punctuation mark; never NBSP, Tab, or wide spaces. */
    fun isAutoSpaceBeforeRemovable(ch: Char): Boolean = ch == ' ' || ch == '\u200B'

    /** Whether text after the cursor already begins with a horizontal space (avoids double spaces like `مرحبا| عالم` + `.`). */
    fun hasHorizontalSpaceAfter(after: String?): Boolean =
        after?.firstOrNull()?.let { it == ' ' || it == '\u00A0' || it == '\u200B' } == true

    /** Smart auto-space edit for [mark]: deletes 1 trailing space/ZWSP if present (unless selection replaces it),
     * inserts [mark], and appends a space unless [after] already starts with horizontal space. */
    fun autoSpacePunctuationEdit(
        enabled: Boolean,
        exactField: Boolean,
        mark: Char,
        before: String,
        after: String?,
        hasSelection: Boolean,
    ): AutoSpaceEdit? {
        if (!enabled || exactField || !isAutoSpaceMark(mark)) return null
        val deleteBefore = if (!hasSelection && before.isNotEmpty() && isAutoSpaceBeforeRemovable(before.last())) 1 else 0
        val addSpace = !hasHorizontalSpaceAfter(after)
        val textToInsert = if (addSpace) "$mark " else mark.toString()
        return AutoSpaceEdit(deleteBefore, textToInsert, addSpace)
    }

    /** Whether [mark], typed right after a picked suggestion's space, takes that space: a clause mark anywhere, and
     * in a URL field any joiner too ("github" picked, then "." or "/" gives "github." or "github/"). */
    fun takesPickedSpace(mark: Char, url: Boolean) = mark in CLAUSE_MARKS || (url && mark in JOINERS)

    /** Whether [mark], taking a picked suggestion's space, puts it back after itself with Labs › Keyboard › Space after
     * punctuation on ("here" picked, then "," gives "here, "): a clause mark outside a URL field, which keeps joining. */
    fun movesPickedSpace(mark: Char, url: Boolean) = !url && mark in CLAUSE_MARKS

    /** How much text before the cursor Labs › Keyboard › Closing quotes take the space reads for its paragraph. */
    const val QUOTE_LOOKBACK = 1000

    /** Whether a closing double quote typed after [before] takes the one space that ends it (Labs › Keyboard ›
     * Closing quotes take the space, #3001): a quote is open in the paragraph before that space, an odd number
     * of " or more “ than ”. The space must follow something other than whitespace or the opening quote itself,
     * so `say " "` and a run of spaces stay as typed. The paragraph is what [before] holds after its last line
     * break, so one longer than [QUOTE_LOOKBACK] is counted from where the read starts. */
    fun closingQuoteTakesSpace(before: String): Boolean {
        if (before.length < 2 || before.last() != ' ') return false
        val last = before[before.length - 2]
        if (last.isWhitespace() || last == '"' || last == '“') return false
        val paragraph = before.substring(before.lastIndexOf('\n') + 1, before.length - 1)
        return paragraph.count { it == '"' } % 2 == 1 || paragraph.count { it == '“' } > paragraph.count { it == '”' }
    }

    /** Whether ". " may replace the space that ends [before]: it follows a letter or digit (skipping trailing
     * combining diacritics/harakat such as U+064B on vocalized Arabic) and never follows punctuation or whitespace. */
    fun periodFits(before: String): Boolean {
        if (before.length < 2 || before.last() != ' ') return false
        var idx = before.length - 2
        while (idx >= 0 && Character.getType(before[idx]) == Character.NON_SPACING_MARK.toInt()) idx--
        if (idx < 0) return false
        val ch = before[idx]
        return !ch.isWhitespace() && ch !in PERIOD_EXCLUDED && ch.isLetterOrDigit()
    }

    /** Replacement for the single trailing space when a quick double-space period fires. */
    fun quickPeriodReplacement(autoSpacePunctuation: Boolean, after: String?): String =
        if (autoSpacePunctuation && !hasHorizontalSpaceAfter(after)) ". " else "."

    /** Characters Enter trims when strictly at end-of-text (SwiftKey's space-like set).
     * Deliberately excludes Tab, U+2009, U+2007, U+202F, U+2002, U+2003, U+3000, U+200C (ZWNJ), and U+FEFF (BOM). */
    fun isEnterTrimSpace(ch: Char): Boolean =
        ch == ' ' || ch == '\u00A0' || ch == '\u200B' || ch == '\u0F0B' || ch == '\u0F0C'

    /** Whether Enter (LineBreak) trims one trailing space before inserting `\n`: independent of Policies 1 & 2,
     * requires confirmed end-of-text (`after == ""`) and no active selection. */
    fun shouldTrimTrailingSpaceOnEnter(enabled: Boolean, before: String, after: String?, hasSelection: Boolean): Boolean {
        if (!enabled || hasSelection || after != "") return false
        val prev = before.lastOrNull() ?: return false
        return isEnterTrimSpace(prev)
    }

    /** Whether the text after the cursor already separates the word before it from what follows: a
     * space (not a line break) or a closing mark. A picked word then holds its space (iPhone Hex
     * #2214): Gboard steps over the space instead, and a word typed next joins the one after it. */
    fun separates(after: String?): Boolean {
        val first = after?.firstOrNull() ?: return false
        if (first.isWhitespace()) return first != '\n'
        return first in ".,!?;:)]}\"'»…’”\u060C\u061B\u061F"
    }
}
