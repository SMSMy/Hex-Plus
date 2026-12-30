package ly.anoma.hex.keyboard

/** Actions available in the instant Selection Toolbar above the strip when field text is selected. */
internal enum class SelectionAction {
    FixLayout, Fix, Translate, Assistant, Copy, Cut, Paste, Clipboard,
}

/** Pure-JVM rules for the Selection Toolbar and long-press Enter translation. */
internal object SelectionRules {
    /** Currently available selection actions.
     * In secure (password) fields: ONLY Paste (if clipboard is available) and Clipboard (if history is kept on)
     * are offered — never AI, Copy, Cut, or local transforms. */
    fun actions(
        enabled: Boolean,
        hasSelection: Boolean,
        secure: Boolean,
        learnsTyping: Boolean,
        keyEventEditor: Boolean,
        assistantReady: Boolean,
        hasClipboard: Boolean,
        clipboardHistory: Boolean,
    ): List<SelectionAction> {
        if (!enabled || !hasSelection || keyEventEditor) return emptyList()
        if (secure) {
            val out = ArrayList<SelectionAction>(2)
            if (hasClipboard) out += SelectionAction.Paste
            if (clipboardHistory) out += SelectionAction.Clipboard
            return out
        }
        val out = ArrayList<SelectionAction>(8)
        out += SelectionAction.FixLayout
        if (assistantReady && learnsTyping) {
            out += SelectionAction.Fix
            out += SelectionAction.Translate
            out += SelectionAction.Assistant
        }
        out += SelectionAction.Copy
        out += SelectionAction.Cut
        if (hasClipboard) out += SelectionAction.Paste
        if (clipboardHistory) out += SelectionAction.Clipboard
        return out
    }
}

/** Pure-JVM rules for long-press Enter AI translation and its subtle corner hint icon. */
internal object EnterTranslateRules {
    fun isAvailable(
        enabled: Boolean,
        assistantReady: Boolean,
        secure: Boolean,
        learnsTyping: Boolean,
        keyEventEditor: Boolean,
        queryActive: Boolean,
    ): Boolean = enabled && assistantReady && !secure && learnsTyping && !keyEventEditor && !queryActive
}
