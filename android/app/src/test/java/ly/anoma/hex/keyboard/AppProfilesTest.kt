package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppProfilesTest {
    @Test fun tracksOnlyEligibleAppsAndNormalizesLanguage() {
        assertTrue(AppProfileRules.shouldTrack("com.whatsapp", "ly.anoma.hex.plus", emptySet(), secure = false, learnsTyping = true))
        assertFalse(AppProfileRules.shouldTrack("ly.anoma.hex.plus", "ly.anoma.hex.plus", emptySet(), false, true))
        assertFalse(AppProfileRules.shouldTrack("com.bank", "ly.anoma.hex.plus", setOf("com.bank"), false, true))
        assertFalse(AppProfileRules.shouldTrack("com.whatsapp", "ly.anoma.hex.plus", emptySet(), secure = true, learnsTyping = true))
        assertFalse(AppProfileRules.shouldTrack("com.whatsapp", "ly.anoma.hex.plus", emptySet(), secure = false, learnsTyping = false))
        assertFalse(AppProfileRules.shouldTrack("", "ly.anoma.hex.plus", emptySet(), false, true))
        assertEquals("ar", AppProfileRules.normalizeLanguage("AR"))
        assertEquals("en", AppProfileRules.normalizeLanguage("en"))
        assertNull(AppProfileRules.normalizeLanguage("fr"))
    }

    @Test fun lruCapsAt40AndMovesRecentToFront() {
        var list = emptyList<AppProfile>()
        for (i in 0 until 45) {
            list = AppProfileRules.record(list, "app.$i", if (i % 2 == 0) "ar" else "en", now = i.toLong())
        }
        assertEquals(AppProfileRules.MAX_PROFILES, list.size)
        assertEquals("app.44", list.first().packageName)
        assertNull(AppProfileRules.lookup(list, "app.0"))
        assertEquals("app.5", list.last().packageName)
        // Re-recording an existing app moves it to the front.
        list = AppProfileRules.record(list, "app.5", "en", now = 100L)
        assertEquals("app.5", list.first().packageName)
        assertEquals("en", list.first().language)
    }

    @Test fun encodeDecodeRoundTrips() {
        val profiles = listOf(
            AppProfile("com.example.app", "ar", 2_000L),
            AppProfile("com.other.chat", "en", 1_000L),
        )
        val encoded = AppProfileRules.encode(profiles)
        val decoded = AppProfileRules.decode(encoded)
        assertEquals(profiles, decoded)
        assertTrue(AppProfileRules.decode(null).isEmpty())
        assertTrue(AppProfileRules.decode("invalid").isEmpty())
    }
}
