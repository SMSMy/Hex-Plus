package ly.anoma.hex.keyboard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IncognitoRulesTest {
    @Test fun incognitoPausesLearningClipboardScreenshotsAppProfilesAndAi() {
        assertTrue(IncognitoRules.effectiveLearnsTyping(fieldLearns = true, incognito = false))
        assertFalse(IncognitoRules.effectiveLearnsTyping(fieldLearns = true, incognito = true))
        assertFalse(IncognitoRules.effectiveLearnsTyping(fieldLearns = false, incognito = false))

        assertTrue(IncognitoRules.allowsClipboardSave(historyEnabled = true, incognito = false))
        assertFalse(IncognitoRules.allowsClipboardSave(historyEnabled = true, incognito = true))
        assertFalse(IncognitoRules.allowsClipboardSave(historyEnabled = false, incognito = false))

        assertTrue(IncognitoRules.allowsScreenshots(screenshotsEnabled = true, incognito = false))
        assertFalse(IncognitoRules.allowsScreenshots(screenshotsEnabled = true, incognito = true))
        assertFalse(IncognitoRules.allowsScreenshots(screenshotsEnabled = false, incognito = false))

        assertTrue(IncognitoRules.allowsAppProfiles(profilesEnabled = true, incognito = false))
        assertFalse(IncognitoRules.allowsAppProfiles(profilesEnabled = true, incognito = true))
        assertFalse(IncognitoRules.allowsAppProfiles(profilesEnabled = false, incognito = false))

        assertTrue(IncognitoRules.allowsAi(fieldAiAllowed = true, incognito = false))
        assertFalse(IncognitoRules.allowsAi(fieldAiAllowed = true, incognito = true))
        assertFalse(IncognitoRules.allowsAi(fieldAiAllowed = false, incognito = false))
    }

    @Test fun stripBadgeHiddenInSecureChoosingCompactOrNonIdleStates() {
        assertTrue(IncognitoRules.showStripBadge(incognito = true, secure = false, idle = true, choosing = false, compact = false))
        assertFalse(IncognitoRules.showStripBadge(incognito = false, secure = false, idle = true, choosing = false, compact = false))
        assertFalse(IncognitoRules.showStripBadge(incognito = true, secure = true, idle = true, choosing = false, compact = false))
        assertFalse(IncognitoRules.showStripBadge(incognito = true, secure = false, idle = true, choosing = true, compact = false))
        assertFalse(IncognitoRules.showStripBadge(incognito = true, secure = false, idle = true, choosing = false, compact = true))
        assertFalse(IncognitoRules.showStripBadge(incognito = true, secure = false, idle = false, choosing = false, compact = false))
    }
}
