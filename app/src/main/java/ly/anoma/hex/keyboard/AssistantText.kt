package ly.anoma.hex.keyboard

/** How text was read from the editor for the writing assistant. */
internal enum class FieldReadMode { Selection, Extracted, Surrounding, Unavailable }

/** Result of applying an assistant output to the editor. */
internal enum class ApplyOutcome { Applied, Changed, Unavailable }

/** Snapshot of the editor text captured before a request, with enough lengths to verify it hasn't changed. */
internal data class FieldSnapshot(
    val mode: FieldReadMode,
    val text: String,
    val sentInput: String,
    val truncated: Boolean,
    val canReplace: Boolean,
    val beforeLen: Int = 0,
    val afterLen: Int = 0,
)

/** «اكتب لي» query typed via visible keys above the request bar (modelled on [EmojiQuery]); never touches the field. */
internal class AssistantQuery(private val changed: (String) -> Unit, private val submit: (String) -> Unit) {
    var text = ""
        private set

    fun type(value: String) {
        if ('\n' in value) { enter(); return }
        text = (text + value).take(MAX); changed(text)
    }

    /** Inserts dictated or pasted text into the request bar without submitting on newlines. */
    fun insertText(value: String) {
        val clean = value.replace(Regex("[\\r\\n]+"), " ").trim()
        if (clean.isEmpty()) return
        val sep = if (text.isNotEmpty() && !text.last().isWhitespace()) " " else ""
        text = (text + sep + clean).take(MAX); changed(text)
    }

    fun clear() {
        if (text.isEmpty()) return
        text = ""; changed(text)
    }

    fun delete() {
        if (text.isEmpty()) return
        text = text.dropLast(DeleteSlide.lastCharacter(text)); changed(text)
    }

    fun enter() {
        val q = text.trim()
        if (q.isNotEmpty()) submit(q)
    }

    companion object { const val MAX = 500 }
}

/** Pure JVM helpers for reading, verifying, applying, and previewing assistant text. */
internal object AssistantText {
    const val MAX_INPUT_CHARS = 4_000

    fun readField(
        secure: Boolean,
        learnsTyping: Boolean,
        keyEventEditor: Boolean,
        selectedText: CharSequence?,
        extractedText: () -> CharSequence?,
        beforeCursor: (Int) -> CharSequence?,
        afterCursor: (Int) -> CharSequence?,
    ): FieldSnapshot {
        if (secure || !learnsTyping || keyEventEditor) {
            return FieldSnapshot(FieldReadMode.Unavailable, "", "", truncated = false, canReplace = false)
        }
        if (!selectedText.isNullOrEmpty()) {
            val s = selectedText.toString()
            val truncated = s.length > MAX_INPUT_CHARS
            return FieldSnapshot(FieldReadMode.Selection, s, s.take(MAX_INPUT_CHARS), truncated, canReplace = !truncated)
        }
        val extracted = extractedText()?.toString()
        if (extracted != null) {
            val truncated = extracted.length > MAX_INPUT_CHARS
            return FieldSnapshot(FieldReadMode.Extracted, extracted, extracted.take(MAX_INPUT_CHARS), truncated,
                canReplace = !truncated && extracted.isNotEmpty())
        }
        val before = beforeCursor(MAX_INPUT_CHARS + 1)?.toString().orEmpty()
        val after = afterCursor(MAX_INPUT_CHARS + 1)?.toString().orEmpty()
        val reachedEdges = before.length <= MAX_INPUT_CHARS && after.length <= MAX_INPUT_CHARS
        val full = before + after
        val truncated = !reachedEdges || full.length > MAX_INPUT_CHARS
        return FieldSnapshot(FieldReadMode.Surrounding, full, full.take(MAX_INPUT_CHARS), truncated,
            canReplace = !truncated && full.isNotEmpty(), beforeLen = before.length, afterLen = after.length)
    }

    fun verifyMatch(
        snapshot: FieldSnapshot,
        selectedNow: CharSequence?,
        extractedNow: () -> CharSequence?,
        beforeNow: (Int) -> CharSequence?,
        afterNow: (Int) -> CharSequence?,
    ): Boolean {
        if (!snapshot.canReplace || snapshot.sentInput.isEmpty()) return false
        return when (snapshot.mode) {
            FieldReadMode.Selection -> selectedNow?.toString() == snapshot.sentInput
            FieldReadMode.Extracted -> extractedNow()?.toString() == snapshot.sentInput
            FieldReadMode.Surrounding -> {
                val b = beforeNow(snapshot.beforeLen + 1)?.toString() ?: return false
                val a = afterNow(snapshot.afterLen + 1)?.toString() ?: return false
                b.length == snapshot.beforeLen && a.length == snapshot.afterLen && (b + a) == snapshot.sentInput
            }
            FieldReadMode.Unavailable -> false
        }
    }

    /** Picks the newest text clipboard entry (skips images and never uses `.first()`, which puts pinned items first). */
    fun latestClipboardText(items: List<CopiedText>): String? =
        items.filter { !it.isImage }.maxByOrNull { it.copiedAt }?.text?.takeIf { it.isNotBlank() }

    /** Applies [ClipboardRules.keeps] to a direct clipboard read and caps at [MAX_INPUT_CHARS]. */
    fun safeClipText(
        text: CharSequence?,
        isTextMime: Boolean,
        sensitive: Boolean,
        secureField: Boolean,
        noLearning: Boolean,
    ): String? {
        val raw = text?.toString()
        if (!ClipboardRules.keeps(raw, isText = isTextMime, sensitive = sensitive, own = false,
                secureField = secureField, noLearning = noLearning)) return null
        return raw!!.take(MAX_INPUT_CHARS)
    }

    fun preview(text: String, maxChars: Int = 80): String {
        val collapsed = text.trim().replace(Regex("\\s+"), " ")
        return if (collapsed.length <= maxChars) collapsed else collapsed.take(maxChars - 1).trimEnd() + "…"
    }

    fun canShowStripButton(
        assistantReady: Boolean,
        secure: Boolean,
        learnsTyping: Boolean,
        compact: Boolean,
        idle: Boolean,
        choosing: Boolean,
        recording: Boolean,
        clipKeysEmpty: Boolean,
    ): Boolean = assistantReady && !secure && learnsTyping && !compact && idle && !choosing && !recording && clipKeysEmpty

    /** Resolves clipboard text for «اكتب لي»: prefers a safe live primary clip (so copying inside «اكتب لي» pastes
     * immediately) and falls back to the newest text entry in Clipboard history when enabled. Sensitive clips and
     * secure/no-learning fields always yield null and never fall back to history. */
    fun resolveClipboardText(
        primaryText: CharSequence?,
        primaryIsText: Boolean,
        primarySensitive: Boolean,
        historyEnabled: Boolean,
        historyItems: () -> List<CopiedText>,
        secureField: Boolean,
        noLearning: Boolean,
    ): String? {
        if (secureField || noLearning || primarySensitive) return null
        safeClipText(primaryText, isTextMime = primaryIsText, sensitive = false, secureField = false, noLearning = false)
            ?.let { return it }
        if (!historyEnabled) return null
        return latestClipboardText(historyItems())?.take(MAX_INPUT_CHARS)
    }
}
