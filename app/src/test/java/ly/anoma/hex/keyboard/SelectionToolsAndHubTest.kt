package ly.anoma.hex.keyboard

import ly.anoma.hex.speech.AiPrompts
import ly.anoma.hex.typing.TypingPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionToolsAndHubTest {
    @Test fun selectionBarOffersFullToolsInNormalFieldsAndOnlyPasteClipboardInSecure() {
        val normal = SelectionRules.actions(
            enabled = true, hasSelection = true, secure = false, learnsTyping = true,
            keyEventEditor = false, assistantReady = true, hasClipboard = true, clipboardHistory = true,
        )
        assertEquals(
            listOf(
                SelectionAction.FixLayout, SelectionAction.Fix, SelectionAction.Translate, SelectionAction.Assistant,
                SelectionAction.Copy, SelectionAction.Cut, SelectionAction.Paste, SelectionAction.Clipboard,
            ),
            normal,
        )
        val secure = SelectionRules.actions(
            enabled = true, hasSelection = true, secure = true, learnsTyping = true,
            keyEventEditor = false, assistantReady = true, hasClipboard = true, clipboardHistory = true,
        )
        assertEquals(listOf(SelectionAction.Paste, SelectionAction.Clipboard), secure)
        assertTrue(SelectionRules.actions(
            enabled = true, hasSelection = true, secure = true, learnsTyping = false,
            keyEventEditor = false, assistantReady = true, hasClipboard = false, clipboardHistory = false,
        ).isEmpty())
        // No selection, off, or keyEventEditor -> empty.
        assertTrue(SelectionRules.actions(true, false, false, true, false, true, true, true).isEmpty())
        assertTrue(SelectionRules.actions(false, true, false, true, false, true, true, true).isEmpty())
        assertTrue(SelectionRules.actions(true, true, false, true, true, true, true, true).isEmpty())
    }

    @Test fun enterTranslateAvailabilityRules() {
        assertTrue(EnterTranslateRules.isAvailable(true, true, false, true, false, false))
        assertFalse(EnterTranslateRules.isAvailable(false, true, false, true, false, false))
        assertFalse(EnterTranslateRules.isAvailable(true, false, false, true, false, false))
        assertFalse(EnterTranslateRules.isAvailable(true, true, true, true, false, false))
        assertFalse(EnterTranslateRules.isAvailable(true, true, false, false, false, false))
        assertFalse(EnterTranslateRules.isAvailable(true, true, false, true, true, false))
        assertFalse(EnterTranslateRules.isAvailable(true, true, false, true, false, true))
    }

    @Test fun translationTargetResolution() {
        assertEquals("English", AiPrompts.resolveTranslationTarget(TranslateTarget.Auto, "مرحبا كيف حالك", "ar"))
        assertEquals("Arabic", AiPrompts.resolveTranslationTarget(TranslateTarget.Auto, "Hello how are you", "en"))
        assertEquals("English", AiPrompts.resolveTranslationTarget(TranslateTarget.English, "مرحبا", "ar"))
        assertEquals("Arabic", AiPrompts.resolveTranslationTarget(TranslateTarget.Arabic, "Hello", "en"))
    }

    @Test fun servicesHubOrderAndQuickKeysCodecAndLimits() {
        assertEquals(ServicesHubConfig.DEFAULT_ORDER, ServicesHubConfig.decodeOrder(null))
        assertTrue(ServiceCardId.PhoneKeyboard in ServicesHubConfig.DEFAULT_ORDER)
        assertTrue(ServiceCardId.Incognito in ServicesHubConfig.DEFAULT_ORDER)
        val originalIdx = ServicesHubConfig.DEFAULT_ORDER.indexOf(ServiceCardId.HideKeyboard)
        val moved = ServicesHubConfig.move(ServicesHubConfig.DEFAULT_ORDER, ServiceCardId.HideKeyboard, up = true)
        assertEquals(ServiceCardId.HideKeyboard, moved[originalIdx - 1])
        val encodedOrder = ServicesHubConfig.encodeOrder(moved)
        assertEquals(moved, ServicesHubConfig.decodeOrder(encodedOrder))

        val keys = List(5) { QuickKey("K$it", "val$it") }
        val encodedKeys = ServicesHubConfig.encodeQuickKeys(keys)
        val decoded = ServicesHubConfig.decodeQuickKeys(encodedKeys)
        assertEquals(ServicesHubConfig.MAX_QUICK_KEYS, decoded.size)
        assertEquals("K0", decoded.first().label)
        assertEquals("val0", decoded.first().text)

        assertEquals("abc", ServicesHubConfig.sanitizeQuickKey("", "  abc  ")?.label)
        assertEquals(null, ServicesHubConfig.sanitizeQuickKey("x", "   "))
        assertEquals(12, ServicesHubConfig.sanitizeQuickKey("a".repeat(20), "hello")?.label?.length)
    }

    @Test fun idleBarModeIncludesQuickKeysAndTranslateTargetPreferencePersists() {
        assertEquals(IdleBarMode.QuickKeys, IdleBarMode.of("quick_keys"))
        val prefs = TypingPreferences(TestMemoryPrefs())
        assertTrue(prefs.selectionTools)
        assertTrue(prefs.translateLongPressEnter)
        assertEquals(TranslateTarget.Auto, prefs.translateTarget)
        prefs.translateTarget = TranslateTarget.Arabic
        assertEquals(TranslateTarget.Arabic, prefs.translateTarget)
        prefs.quickBarKeys = listOf(QuickKey("؟", "؟ "))
        assertEquals(listOf(QuickKey("؟", "؟ ")), prefs.quickBarKeys)
    }
}
