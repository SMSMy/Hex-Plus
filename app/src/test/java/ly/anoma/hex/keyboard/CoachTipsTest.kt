package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoachTipsTest {
    @Test fun requiresMinOpensAndRespectsDisabledSecureCompactAndCooldown() {
        val day = CoachRules.COOLDOWN_MS
        val now = 10 * day
        // Disabled / secure / compact / too few opens
        assertNull(CoachRules.pickNext(false, false, false, 5, 0L, now, emptyMap()))
        assertNull(CoachRules.pickNext(true, true, false, 5, 0L, now, emptyMap()))
        assertNull(CoachRules.pickNext(true, false, true, 5, 0L, now, emptyMap()))
        assertNull(CoachRules.pickNext(true, false, false, 2, 0L, now, emptyMap()))

        // Eligible at 3 opens
        assertEquals(CoachTip.SpaceLanguage, CoachRules.pickNext(true, false, false, 3, 0L, now, emptyMap()))

        // Cooldown blocks within 24h, allows after 24h
        assertNull(CoachRules.pickNext(true, false, false, 5, now - 1000L, now, emptyMap()))
        assertEquals(CoachTip.SpaceLanguage, CoachRules.pickNext(true, false, false, 5, now - day, now, emptyMap()))
    }

    @Test fun capsAtThreeImpressionsAndStopsForeverOnUsedOrDismissed() {
        val now = 50_000_000L
        val blocked = mapOf(CoachTip.SpaceLanguage to CoachTipState(shownCount = CoachRules.MAX_IMPRESSIONS))
        assertEquals(CoachTip.SpaceCursor, CoachRules.pickNext(true, false, false, 5, 0L, now, blocked))

        val used = mapOf(CoachTip.SpaceLanguage to CoachTipState(shownCount = 1, used = true))
        assertEquals(CoachTip.SpaceCursor, CoachRules.pickNext(true, false, false, 5, 0L, now, used))

        val dismissed = mapOf(CoachTip.SpaceLanguage to CoachTipState(shownCount = 1, dismissed = true))
        assertEquals(CoachTip.SpaceCursor, CoachRules.pickNext(true, false, false, 5, 0L, now, dismissed))

        val allDone = CoachTip.entries.associateWith { CoachTipState(shownCount = 1, used = true) }
        assertNull(CoachRules.pickNext(true, false, false, 5, 0L, now, allDone))
    }
}
