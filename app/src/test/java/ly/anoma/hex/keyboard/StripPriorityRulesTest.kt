package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StripPriorityRulesTest {
    private fun baseInput(
        idle: Boolean = true,
        choosing: Boolean = false,
        compact: Boolean = false,
        secure: Boolean = false,
        spoken: Boolean = false,
        highNoticed: Boolean = false,
        hasCalc: Boolean = false,
        undoingDelete: Boolean = false,
        undoingDictation: Boolean = false,
        hasSelectionBar: Boolean = false,
        hasInlineAutofill: Boolean = false,
        hasAutoCheck: Boolean = false,
        hasFreshOtp: Boolean = false,
        liveClipAgeMs: Long? = null,
        hasFreshCopy: Boolean = false,
        hasSuggestions: Boolean = false,
        composingWord: Boolean = false,
        fieldEmptyBeforeCursor: Boolean = true,
        keyboardToolsEnabled: Boolean = false,
        toolsBetweenWords: Boolean = false,
        toolsPinned: Boolean = false,
        hasQuickKeys: Boolean = false,
        hasClipboardKeys: Boolean = false,
        hasClipboardHistory: Boolean = false,
        hasClipboard: Boolean = false,
        hasLowNotice: Boolean = false,
        mode: IdleBarMode = IdleBarMode.NumbersBetweenWords,
        pageHasDedicatedDigits: Boolean = false,
        pageIsPad: Boolean = false,
        pageIsSymbols: Boolean = false,
        incognito: Boolean = false,
    ) = StripPriorityInput(
        idle = idle,
        choosing = choosing,
        compact = compact,
        secure = secure,
        spoken = spoken,
        highNoticed = highNoticed,
        hasCalc = hasCalc,
        undoingDelete = undoingDelete,
        undoingDictation = undoingDictation,
        hasSelectionBar = hasSelectionBar,
        hasInlineAutofill = hasInlineAutofill,
        hasAutoCheck = hasAutoCheck,
        hasFreshOtp = hasFreshOtp,
        liveClipAgeMs = liveClipAgeMs,
        hasFreshCopy = hasFreshCopy,
        hasSuggestions = hasSuggestions,
        composingWord = composingWord,
        fieldEmptyBeforeCursor = fieldEmptyBeforeCursor,
        keyboardToolsEnabled = keyboardToolsEnabled,
        toolsBetweenWords = toolsBetweenWords,
        toolsPinned = toolsPinned,
        hasQuickKeys = hasQuickKeys,
        hasClipboardKeys = hasClipboardKeys,
        hasClipboardHistory = hasClipboardHistory,
        hasClipboard = hasClipboard,
        hasLowNotice = hasLowNotice,
        mode = mode,
        pageHasDedicatedDigits = pageHasDedicatedDigits,
        pageIsPad = pageIsPad,
        pageIsSymbols = pageIsSymbols,
        incognito = incognito,
    )

    @Test fun urgentChipsBeatPinnedNumbersAndNoBar() {
        for (mode in listOf(IdleBarMode.NumbersPinned, IdleBarMode.NumbersBetweenWords, IdleBarMode.NoBar)) {
            val base = baseInput(mode = mode)
            assertEquals(StripSlot.SpokenNote, StripPriorityRules.decide(base.copy(spoken = true)).primary)
            assertEquals(StripSlot.HighNotice, StripPriorityRules.decide(base.copy(highNoticed = true)).primary)
            assertEquals(StripSlot.Calc, StripPriorityRules.decide(base.copy(hasCalc = true)).primary)
            assertEquals(StripSlot.UndoDelete, StripPriorityRules.decide(base.copy(undoingDelete = true)).primary)
            assertEquals(StripSlot.UndoDictation, StripPriorityRules.decide(base.copy(undoingDictation = true)).primary)
            assertEquals(StripSlot.SelectionBar, StripPriorityRules.decide(base.copy(hasSelectionBar = true)).primary)
            assertEquals(StripSlot.InlineAutofill, StripPriorityRules.decide(base.copy(hasInlineAutofill = true)).primary)
            assertEquals(StripSlot.AutoCheck, StripPriorityRules.decide(base.copy(hasAutoCheck = true)).primary)
            val otp = StripPriorityRules.decide(base.copy(hasFreshOtp = true))
            assertEquals(StripSlot.Otp, otp.primary)
            assertFalse(otp.collapseForNoBar)
        }
    }

    @Test fun numbersBetweenWordsShowsSuggestionsWhileComposingAndReclaimsAfterSpace() {
        // Composing word with suggestions and lab tools ON does not block suggestions.
        val composing = StripPriorityRules.decide(baseInput(
            mode = IdleBarMode.NumbersBetweenWords,
            composingWord = true,
            hasSuggestions = true,
            keyboardToolsEnabled = true,
            hasClipboardKeys = true,
            hasClipboardHistory = true,
        ))
        assertEquals(StripSlot.Suggestions, composing.primary)
        assertTrue(composing.showSuggestions)
        assertFalse(composing.showNumbers)

        // After space (not composing) even with next-word suggestions + lab tools + clipboard keys ON, numbers win.
        val afterSpace = StripPriorityRules.decide(baseInput(
            mode = IdleBarMode.NumbersBetweenWords,
            composingWord = false,
            hasSuggestions = true,
            keyboardToolsEnabled = true,
            hasClipboardKeys = true,
            hasClipboardHistory = true,
        ))
        assertEquals(StripSlot.Numbers, afterSpace.primary)
        assertTrue(afterSpace.showNumbers)
        assertFalse(afterSpace.showSuggestions)
        assertFalse(afterSpace.showTools)
        assertFalse(afterSpace.showClipboardKeys)

        // User explicitly pinned Tools toggle while composing -> tools visible with toggle.
        val pinnedTools = StripPriorityRules.decide(baseInput(
            mode = IdleBarMode.NumbersBetweenWords,
            composingWord = true,
            hasSuggestions = true,
            keyboardToolsEnabled = true,
            toolsBetweenWords = true,
            toolsPinned = true,
        ))
        assertEquals(StripSlot.Tools, pinnedTools.primary)
        assertTrue(pinnedTools.showTools)
        assertTrue(pinnedTools.showToolsToggle)
    }

    @Test fun numbersHiddenOnDedicatedDigitsPadSymbolsAndSecureFields() {
        for (mode in IdleBarMode.entries.filter { it.isNumbersMode }) {
            val digitsRow = StripPriorityRules.decide(baseInput(mode = mode, pageHasDedicatedDigits = true))
            assertFalse("mode=$mode", digitsRow.showNumbers)
            assertFalse("mode=$mode", digitsRow.primary == StripSlot.Numbers)

            val pad = StripPriorityRules.decide(baseInput(mode = mode, pageIsPad = true))
            assertFalse(pad.showNumbers)

            val symbols = StripPriorityRules.decide(baseInput(mode = mode, pageIsSymbols = true))
            assertFalse(symbols.showNumbers)
        }
        val secure = StripPriorityRules.decide(baseInput(mode = IdleBarMode.NumbersPinned, secure = true, hasClipboard = true))
        assertFalse(secure.showNumbers)
        assertEquals(StripSlot.SecureClip, secure.primary)
        assertTrue(secure.showSecureClip)
    }

    @Test fun numbersIdleOnlyOnlyShowsNumbersWhenFieldEmptyAndNoSuggestions() {
        val empty = StripPriorityRules.decide(baseInput(mode = IdleBarMode.NumbersIdleOnly, fieldEmptyBeforeCursor = true))
        assertEquals(StripSlot.Numbers, empty.primary)
        assertTrue(empty.showNumbers)

        val nonEmpty = StripPriorityRules.decide(baseInput(mode = IdleBarMode.NumbersIdleOnly, fieldEmptyBeforeCursor = false))
        assertEquals(StripSlot.Hint, nonEmpty.primary)
        assertFalse(nonEmpty.showNumbers)

        val nextWords = StripPriorityRules.decide(baseInput(mode = IdleBarMode.NumbersIdleOnly, fieldEmptyBeforeCursor = true, hasSuggestions = true))
        assertEquals(StripSlot.Suggestions, nextWords.primary)
        assertFalse(nextWords.showNumbers)
    }

    @Test fun liveClipUses15sCapInNumericModesAnd2mInNormalModes() {
        val shortAge = StripPriorityRules.decide(baseInput(mode = IdleBarMode.NumbersBetweenWords, liveClipAgeMs = 10_000L))
        assertEquals(StripSlot.LiveClip, shortAge.primary)

        val longAgeNumeric = StripPriorityRules.decide(baseInput(mode = IdleBarMode.NumbersBetweenWords, liveClipAgeMs = 30_000L))
        assertEquals(StripSlot.Numbers, longAgeNumeric.primary)
        assertTrue(longAgeNumeric.showNumbers)

        val longAgeNormal = StripPriorityRules.decide(baseInput(mode = IdleBarMode.Suggestions, liveClipAgeMs = 30_000L))
        assertEquals(StripSlot.LiveClip, longAgeNormal.primary)

        val expiredNormal = StripPriorityRules.decide(baseInput(mode = IdleBarMode.Suggestions, liveClipAgeMs = 130_000L))
        assertEquals(StripSlot.Hint, expiredNormal.primary)
    }

    @Test fun noBarCollapsesUnlessIncognitoOrUrgentOrFreshClip() {
        val idle = StripPriorityRules.decide(baseInput(mode = IdleBarMode.NoBar))
        assertEquals(StripSlot.None, idle.primary)
        assertTrue(idle.collapseForNoBar)

        val incognito = StripPriorityRules.decide(baseInput(mode = IdleBarMode.NoBar, incognito = true))
        assertEquals(StripSlot.Hint, incognito.primary)
        assertFalse(incognito.collapseForNoBar)

        val urgent = StripPriorityRules.decide(baseInput(mode = IdleBarMode.NoBar, hasCalc = true))
        assertEquals(StripSlot.Calc, urgent.primary)
        assertFalse(urgent.collapseForNoBar)

        val compact = StripPriorityRules.decide(baseInput(mode = IdleBarMode.NoBar, compact = true))
        assertFalse(compact.collapseForNoBar)
    }

    @Test fun choosingAndRecordingNeverCollapseStrip() {
        val choosing = StripPriorityRules.decide(baseInput(mode = IdleBarMode.NoBar, choosing = true))
        assertEquals(StripSlot.Hint, choosing.primary)
        assertFalse(choosing.collapseForNoBar)

        val recording = StripPriorityRules.decide(baseInput(mode = IdleBarMode.NoBar, idle = false))
        assertEquals(StripSlot.SpokenNote, recording.primary)
        assertFalse(recording.collapseForNoBar)
    }

    @Test fun toolsAndQuickKeysModesWorkWithLegacyNumbersAlias() {
        assertEquals(IdleBarMode.NumbersBetweenWords, IdleBarMode.of("numbers"))

        val tools = StripPriorityRules.decide(baseInput(mode = IdleBarMode.Tools, keyboardToolsEnabled = false))
        assertEquals(StripSlot.Tools, tools.primary)
        assertTrue(tools.showTools)

        val quick = StripPriorityRules.decide(baseInput(mode = IdleBarMode.QuickKeys, hasQuickKeys = true))
        assertEquals(StripSlot.QuickKeys, quick.primary)
        assertTrue(quick.showQuickKeys)
    }
}
