package ly.anoma.hex.keyboard

/** Average luminance component per slot for a given strip frame (pure JVM, no Android dependencies). */
internal enum class StripSlot {
    SpokenNote,
    HighNotice,
    Calc,
    UndoDelete,
    UndoDictation,
    SelectionBar,
    InlineAutofill,
    AutoCheck,
    Otp,
    LiveClip,
    FreshClip,
    Suggestions,
    Numbers,
    QuickKeys,
    Tools,
    ClipboardKeys,
    SecureClip,
    LowNotice,
    Hint,
    None,
}

internal data class StripPriorityInput(
    val idle: Boolean,
    val choosing: Boolean,
    val compact: Boolean,
    val secure: Boolean,
    val spoken: Boolean,
    val highNoticed: Boolean,
    val hasCalc: Boolean,
    val undoingDelete: Boolean,
    val undoingDictation: Boolean,
    val hasSelectionBar: Boolean,
    val hasInlineAutofill: Boolean,
    val hasAutoCheck: Boolean,
    val hasFreshOtp: Boolean,
    val liveClipAgeMs: Long?,
    val hasFreshCopy: Boolean = false,
    val hasSuggestions: Boolean,
    val composingWord: Boolean,
    val fieldEmptyBeforeCursor: Boolean,
    val keyboardToolsEnabled: Boolean,
    val toolsBetweenWords: Boolean,
    val toolsPinned: Boolean,
    val hasQuickKeys: Boolean,
    val hasClipboardKeys: Boolean,
    val hasClipboardHistory: Boolean,
    val hasClipboard: Boolean,
    val hasLowNotice: Boolean,
    val mode: IdleBarMode,
    val pageHasDedicatedDigits: Boolean,
    val pageIsPad: Boolean,
    val pageIsSymbols: Boolean,
    val incognito: Boolean = false,
    val numericLiveClipMaxAgeMs: Long = StripPriorityRules.NUMERIC_LIVE_CLIP_MS,
    val normalLiveClipMaxAgeMs: Long = 120_000L,
)

internal data class StripPriorityDecision(
    val primary: StripSlot,
    val collapseForNoBar: Boolean,
    val showNumbers: Boolean,
    val showSuggestions: Boolean,
    val showQuickKeys: Boolean,
    val showTools: Boolean,
    val showToolsToggle: Boolean,
    val showClipboardKeys: Boolean,
    val showSecureClip: Boolean,
    val showLowNotice: Boolean,
)

/** Pure-JVM priority engine for the idle top strip:
 * - Immediate urgent chips (spoken note, high notice, calc, undo delete/dictation, selection toolbar, inline autofill, auto-check, OTP)
 *   always take precedence above all idle strip modes including NumbersPinned and NoBar.
 * - In requested idle-bar modes numbers never show on dedicated number rows, pads, or symbol/more pages.
 * - Silent interference from lab tools/clipboard keys and overly long live-copy pills is resolved explicitly by mode.
 */
internal object StripPriorityRules {
    const val NUMERIC_LIVE_CLIP_MS = 15_000L

    fun canShowNumbers(input: StripPriorityInput): Boolean =
        input.idle && !input.choosing && !input.compact && !input.secure &&
            !input.pageHasDedicatedDigits && !input.pageIsPad && !input.pageIsSymbols

    fun liveClipAllowed(input: StripPriorityInput, maxAgeMs: Long): Boolean {
        val age = input.liveClipAgeMs ?: return false
        return age in 0..maxAgeMs
    }

    fun decide(input: StripPriorityInput): StripPriorityDecision {
        val baseInactive = StripPriorityDecision(
            primary = StripSlot.SpokenNote,
            collapseForNoBar = false,
            showNumbers = false,
            showSuggestions = false,
            showQuickKeys = false,
            showTools = false,
            showToolsToggle = false,
            showClipboardKeys = false,
            showSecureClip = false,
            showLowNotice = false,
        )
        // Recording or choosing (menu/services) owns the strip area (keep Hint visible so titles/shape header show).
        if (!input.idle || input.choosing) {
            val slot = if (!input.idle) StripSlot.SpokenNote else StripSlot.Hint
            return baseInactive.copy(primary = slot)
        }

        // 1. Urgent slots — always win over every user mode including NumbersPinned and NoBar.
        if (input.spoken) return baseInactive.copy(primary = StripSlot.SpokenNote)
        if (input.highNoticed) return baseInactive.copy(primary = StripSlot.HighNotice)
        if (input.hasCalc) return baseInactive.copy(primary = StripSlot.Calc)
        if (input.undoingDelete) return baseInactive.copy(primary = StripSlot.UndoDelete)
        if (input.undoingDictation) return baseInactive.copy(primary = StripSlot.UndoDictation)
        if (input.hasSelectionBar) return baseInactive.copy(primary = StripSlot.SelectionBar)
        if (input.hasInlineAutofill) return baseInactive.copy(primary = StripSlot.InlineAutofill)
        if (input.hasAutoCheck) return baseInactive.copy(primary = StripSlot.AutoCheck)
        if (input.hasFreshOtp) return baseInactive.copy(primary = StripSlot.Otp)

        // Secure fields: only secure paste/history and incognito badge (never shown in secure).
        if (input.secure) {
            val secClip = !input.compact && (input.hasClipboard || input.hasClipboardHistory)
            return baseInactive.copy(
                primary = if (secClip) StripSlot.SecureClip else StripSlot.Hint,
                showSecureClip = secClip,
            )
        }

        // 2. Mode-specific behavior.
        val numsAvailable = canShowNumbers(input)
        val numericLiveAge = input.numericLiveClipMaxAgeMs.coerceAtMost(input.normalLiveClipMaxAgeMs)
        val liveInNumbers = liveClipAllowed(input, numericLiveAge)
        val liveInNormal = liveClipAllowed(input, input.normalLiveClipMaxAgeMs)
        val canToolsEnabled = !input.compact && input.keyboardToolsEnabled
        val hasAnyClipKeys = !input.compact && input.hasClipboardKeys && (input.hasClipboard || input.hasClipboardHistory)
        val hasAnyQuickKeys = !input.compact && input.hasQuickKeys

        return when (input.mode) {
            IdleBarMode.NumbersPinned -> {
                // Numbers stay pinned whenever available, taking priority over suggestions, live clip, and silent tool/clip rows.
                if (numsAvailable) {
                    baseInactive.copy(
                        primary = StripSlot.Numbers,
                        showNumbers = true,
                        collapseForNoBar = false,
                    )
                } else {
                    normalPriority(
                        input, baseInactive, numbersShown = false,
                        liveInNormal = liveInNormal,
                        canToolsEnabled = canToolsEnabled,
                        hasAnyClipKeys = hasAnyClipKeys,
                        hasAnyQuickKeys = hasAnyQuickKeys,
                        allowIdleQuickKeys = false,
                    )
                }
            }

            IdleBarMode.NumbersBetweenWords -> {
                // Numbers between words: while composing a word show suggestions; after space/punctuation (not composing),
                // numbers reclaim the strip even when next-word predictions exist. Silent lab tools/clipboard keys do not
                // silently block Numbers (unless the user explicitly pinned the tools toggle).
                if (numsAvailable) {
                    val toggle = input.toolsBetweenWords && canToolsEnabled
                    if (input.composingWord && input.hasSuggestions) {
                        if (toggle && input.toolsPinned) {
                            baseInactive.copy(
                                primary = StripSlot.Tools,
                                showTools = true,
                                showToolsToggle = true,
                            )
                        } else {
                            baseInactive.copy(
                                primary = StripSlot.Suggestions,
                                showSuggestions = true,
                                showToolsToggle = toggle,
                            )
                        }
                    } else if (!input.composingWord && liveInNumbers) {
                        baseInactive.copy(primary = StripSlot.LiveClip)
                    } else {
                        baseInactive.copy(primary = StripSlot.Numbers, showNumbers = true)
                    }
                } else {
                    normalPriority(
                        input, baseInactive, numbersShown = false,
                        liveInNormal = liveInNormal,
                        canToolsEnabled = canToolsEnabled,
                        hasAnyClipKeys = hasAnyClipKeys,
                        hasAnyQuickKeys = hasAnyQuickKeys,
                        allowIdleQuickKeys = false,
                    )
                }
            }

            IdleBarMode.NumbersIdleOnly -> {
                // Numbers only when field is empty before cursor (and no active word/offered predictions yet);
                // after typing/space, next-word predictions take over.
                if (numsAvailable && input.fieldEmptyBeforeCursor && !input.composingWord && !input.hasSuggestions) {
                    if (liveInNumbers) baseInactive.copy(primary = StripSlot.LiveClip)
                    else baseInactive.copy(primary = StripSlot.Numbers, showNumbers = true)
                } else {
                    normalPriority(
                        input, baseInactive, numbersShown = false,
                        liveInNormal = liveInNormal,
                        canToolsEnabled = canToolsEnabled,
                        hasAnyClipKeys = hasAnyClipKeys,
                        hasAnyQuickKeys = hasAnyQuickKeys,
                        allowIdleQuickKeys = false,
                    )
                }
            }

            IdleBarMode.QuickKeys -> {
                if (input.hasSuggestions) {
                    baseInactive.copy(primary = StripSlot.Suggestions, showSuggestions = true)
                } else if (liveInNormal) {
                    baseInactive.copy(primary = StripSlot.LiveClip)
                } else if (input.hasFreshCopy) {
                    baseInactive.copy(primary = StripSlot.FreshClip)
                } else if (hasAnyQuickKeys) {
                    baseInactive.copy(primary = StripSlot.QuickKeys, showQuickKeys = true)
                } else {
                    normalPriority(
                        input, baseInactive, numbersShown = false,
                        liveInNormal = false,
                        canToolsEnabled = canToolsEnabled,
                        hasAnyClipKeys = hasAnyClipKeys,
                        hasAnyQuickKeys = false,
                        allowIdleQuickKeys = false,
                    )
                }
            }

            IdleBarMode.Tools -> {
                if (input.hasSuggestions) {
                    val toggle = input.toolsBetweenWords && !input.compact
                    if (toggle && input.toolsPinned) {
                        baseInactive.copy(primary = StripSlot.Tools, showTools = true, showToolsToggle = true)
                    } else {
                        baseInactive.copy(
                            primary = StripSlot.Suggestions,
                            showSuggestions = true,
                            showToolsToggle = toggle,
                        )
                    }
                } else if (liveInNormal) {
                    baseInactive.copy(primary = StripSlot.LiveClip)
                } else if (input.hasFreshCopy) {
                    baseInactive.copy(primary = StripSlot.FreshClip)
                } else if (!input.compact) {
                    baseInactive.copy(primary = StripSlot.Tools, showTools = true)
                } else {
                    baseInactive.copy(primary = StripSlot.Hint)
                }
            }

            IdleBarMode.Suggestions -> {
                normalPriority(
                    input, baseInactive, numbersShown = false,
                    liveInNormal = liveInNormal,
                    canToolsEnabled = canToolsEnabled,
                    hasAnyClipKeys = hasAnyClipKeys,
                    hasAnyQuickKeys = hasAnyQuickKeys,
                    allowIdleQuickKeys = true,
                )
            }

            IdleBarMode.NoBar -> {
                // Full collapse for maximum vertical room; urgent slots above already returned early.
                // Incognito badge keeps the strip visible so the user sees privacy mode is active.
                if (input.incognito) {
                    baseInactive.copy(primary = StripSlot.Hint, collapseForNoBar = false)
                } else if (liveInNormal) {
                    baseInactive.copy(primary = StripSlot.LiveClip, collapseForNoBar = false)
                } else if (input.hasFreshCopy) {
                    baseInactive.copy(primary = StripSlot.FreshClip, collapseForNoBar = false)
                } else {
                    baseInactive.copy(primary = StripSlot.None, collapseForNoBar = !input.compact)
                }
            }
        }
    }

    private fun normalPriority(
        input: StripPriorityInput,
        base: StripPriorityDecision,
        numbersShown: Boolean,
        liveInNormal: Boolean,
        canToolsEnabled: Boolean,
        hasAnyClipKeys: Boolean,
        hasAnyQuickKeys: Boolean,
        allowIdleQuickKeys: Boolean,
    ): StripPriorityDecision {
        if (input.hasSuggestions) {
            val toggle = input.toolsBetweenWords && canToolsEnabled && !input.compact
            if (toggle && input.toolsPinned) {
                return base.copy(primary = StripSlot.Tools, showTools = true, showToolsToggle = true)
            }
            return base.copy(
                primary = StripSlot.Suggestions,
                showSuggestions = true,
                showToolsToggle = toggle,
            )
        }
        if (liveInNormal) return base.copy(primary = StripSlot.LiveClip)
        if (input.hasFreshCopy) return base.copy(primary = StripSlot.FreshClip)

        val includeTools = canToolsEnabled
        val includeClipKeys = hasAnyClipKeys
        val includeQuickKeys = allowIdleQuickKeys && hasAnyQuickKeys

        return when {
            includeTools -> base.copy(primary = StripSlot.Tools, showTools = true)
            includeClipKeys -> base.copy(primary = StripSlot.ClipboardKeys, showClipboardKeys = true)
            includeQuickKeys -> base.copy(primary = StripSlot.QuickKeys, showQuickKeys = true)
            input.hasLowNotice -> base.copy(primary = StripSlot.LowNotice, showLowNotice = true)
            else -> base.copy(primary = StripSlot.Hint)
        }
    }
}
