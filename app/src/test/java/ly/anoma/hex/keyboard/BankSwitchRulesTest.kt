package ly.anoma.hex.keyboard

import android.content.SharedPreferences
import ly.anoma.hex.typing.TypingPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BankSwitchRulesTest {
    private class MemoryPrefs : SharedPreferences {
        private val map = HashMap<String, Any?>()
        override fun getAll(): MutableMap<String, *> = HashMap(map)
        override fun getString(key: String?, defValue: String?): String? = map[key] as? String ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (map[key] as? Set<String>)?.toMutableSet() ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = map[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = map[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = map[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = map[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = map.containsKey(key)
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val edits = HashMap<String, Any?>()
            private val removals = HashSet<String>()
            private var clearAll = false
            override fun putString(key: String?, value: String?) = apply { if (key != null) edits[key] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = apply { if (key != null) edits[key] = values?.toSet() }
            override fun putInt(key: String?, value: Int) = apply { if (key != null) edits[key] = value }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) edits[key] = value }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) edits[key] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) edits[key] = value }
            override fun remove(key: String?) = apply { if (key != null) removals += key }
            override fun clear() = apply { clearAll = true }
            override fun commit(): Boolean { apply(); return true }
            override fun apply() {
                if (clearAll) map.clear()
                removals.forEach(map::remove)
                map.putAll(edits)
            }
        }
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    }

    @Test fun detectsLikelyBankingAppsByLabelOrPackage() {
        assertTrue(BankSwitchRules.isLikelyBank("مصرف الراجحي", "com.alrajhiretailapp"))
        assertTrue(BankSwitchRules.isLikelyBank("urpay", "com.urpay.consumer"))
        assertTrue(BankSwitchRules.isLikelyBank("stc pay", "com.stc.pay"))
        assertFalse(BankSwitchRules.isLikelyBank("WhatsApp", "com.whatsapp"))
        assertFalse(BankSwitchRules.isLikelyBank("Chrome", "com.android.chrome"))
    }

    @Test fun rejectsFalsePositiveBankMatches() {
        assertFalse(BankSwitchRules.isLikelyBank("Orbit Now", "com.madarat.orbit"))
        assertFalse(BankSwitchRules.isLikelyBank("mySTC", "com.stc.mystc"))
        assertFalse(BankSwitchRules.isLikelyBank("Autoplay", "com.media.autoplay"))
        assertFalse(BankSwitchRules.isLikelyBank("Istanbul Guide", "com.istanbul.map"))
        assertFalse(BankSwitchRules.isLikelyBank("الويدجت العربي", "com.ayman.widget"))
        assertFalse(BankSwitchRules.isLikelyBank("موسم الرياض", "sa.riyadhseason.app"))
    }

    @Test fun detectsRegionalBanksByCatalogAndTokens() {
        assertTrue(BankSwitchRules.isLikelyBank("alrajhi bank", "com.alrajhiretailapp"))
        assertTrue(BankSwitchRules.isLikelyBank("urpay", "com.urpay.consumer"))
        assertTrue(BankSwitchRules.isLikelyBank("stc bank", "sa.com.stcbank"))
        assertTrue(BankSwitchRules.isLikelyBank("SNB Mobile", "com.alahli.mobile"))
        assertTrue(BankSwitchRules.isLikelyBank("Alinma", "com.alinma.mobile"))
        assertTrue(BankSwitchRules.isLikelyBank("D360 Bank", "sa.d360.app"))
        assertTrue(BankSwitchRules.isLikelyBank("barq", "sa.barq.app"))
        assertTrue(BankSwitchRules.isLikelyBank("Tamara", "com.tamara.app"))
        assertTrue(BankSwitchRules.isLikelyBank("Tabby", "com.tabby.app"))
        assertTrue(BankSwitchRules.isLikelyBank("mada Pay", "com.madapay.app"))
    }

    @Test fun bilingualSearchMatchesArabicAndEnglishQueries() {
        assertTrue(BankSwitchRules.matchesQuery("alrajhi bank", "com.alrajhiretailapp", "الراجحي"))
        assertTrue(BankSwitchRules.matchesQuery("alrajhi bank", "com.alrajhiretailapp", "مصرف الراجحي"))
        assertTrue(BankSwitchRules.matchesQuery("alrajhi bank", "com.alrajhiretailapp", "راجحي"))
        assertTrue(BankSwitchRules.matchesQuery("urpay", "com.urpay.consumer", "يورباي"))
        assertTrue(BankSwitchRules.matchesQuery("SNB Mobile", "com.alahli.mobile", "الاهلي"))
        assertTrue(BankSwitchRules.matchesQuery("SNB Mobile", "com.alahli.mobile", "الأهلي"))
        assertTrue(BankSwitchRules.matchesQuery("SNB Mobile", "com.alahli.mobile", "snb"))
        assertTrue(BankSwitchRules.matchesQuery("anb mobile", "com.anb.mobile", "العربي"))
        assertFalse(BankSwitchRules.matchesQuery("WhatsApp", "com.whatsapp", "الراجحي"))
    }

    @Test fun validManualPackageNameRejectsArabicAndInvalidSyntax() {
        assertEquals("com.alrajhiretailapp", BankSwitchRules.validManualPackageName("com.alrajhiretailapp", "ly.anoma.hex.plus"))
        assertEquals("com.urpay.consumer", BankSwitchRules.validManualPackageName("  com.urpay.consumer  ", "ly.anoma.hex.plus"))
        assertNull(BankSwitchRules.validManualPackageName("الراجحي", "ly.anoma.hex.plus"))
        assertNull(BankSwitchRules.validManualPackageName("alrajhi", "ly.anoma.hex.plus"))
        assertNull(BankSwitchRules.validManualPackageName("com.bad..pkg", "ly.anoma.hex.plus"))
        assertNull(BankSwitchRules.validManualPackageName("ly.anoma.hex.plus", "ly.anoma.hex.plus"))
        assertNull(BankSwitchRules.validManualPackageName("", "ly.anoma.hex.plus"))
    }

    @Test fun pinnedSafeOpenPackagesExtractsOnlySafeOpenIds() {
        val pinned = listOf(
            "safe_open_com.alrajhiretailapp",
            "other_shortcut",
            "safe_open_com.urpay.consumer",
            "safe_open_",
        )
        assertEquals(setOf("com.alrajhiretailapp", "com.urpay.consumer"), BankSwitchRules.pinnedSafeOpenPackages(pinned))
    }

    @Test fun shortShortcutLabelRespectsMaxLength() {
        assertEquals("urpay (آمن)", BankSwitchRules.shortShortcutLabel("urpay", "(آمن)", maxChars = 18))
        assertEquals("alrajhi bank", BankSwitchRules.shortShortcutLabel("alrajhi bank", "(فتح آمن)", maxChars = 18))
    }

    @Test fun safeOpenOutcomeNeverOpensBankWhileHexIsStillDefault() {
        assertEquals(SafeOpenOutcome.AbortNotSwitched, BankSwitchRules.decideSafeOpenOutcome(hexStillDefault = true))
        assertEquals(SafeOpenOutcome.OpenBank, BankSwitchRules.decideSafeOpenOutcome(hexStillDefault = false))
    }

    @Test fun autoSwitchOnlyTriggersForSelectedNonSelfPackagesWithCooldown() {
        val selected = setOf("com.alrajhiretailapp", "com.urpay.consumer")
        // Self package is never auto-switched away from.
        assertFalse(BankSwitchRules.shouldAutoSwitch("ly.anoma.hex.plus", "ly.anoma.hex.plus", selected, 1000L, null, 0L))
        // Unselected package is ignored.
        assertFalse(BankSwitchRules.shouldAutoSwitch("com.whatsapp", "ly.anoma.hex.plus", selected, 1000L, null, 0L))
        // Selected package switches on first entry.
        assertTrue(BankSwitchRules.shouldAutoSwitch("com.alrajhiretailapp", "ly.anoma.hex.plus", selected, 1000L, null, 0L))
        // Same package within 3 seconds is throttled to avoid loops after switching back.
        assertFalse(BankSwitchRules.shouldAutoSwitch("com.alrajhiretailapp", "ly.anoma.hex.plus", selected, 2500L, "com.alrajhiretailapp", 1000L))
        // After the 3-second cooldown it retries.
        assertTrue(BankSwitchRules.shouldAutoSwitch("com.alrajhiretailapp", "ly.anoma.hex.plus", selected, 4001L, "com.alrajhiretailapp", 1000L))
        // Switching directly to another selected bank is allowed immediately.
        assertTrue(BankSwitchRules.shouldAutoSwitch("com.urpay.consumer", "ly.anoma.hex.plus", selected, 1500L, "com.alrajhiretailapp", 1000L))
        // Empty package never triggers.
        assertFalse(BankSwitchRules.shouldAutoSwitch(null, "ly.anoma.hex.plus", selected, 1000L, null, 0L))
    }

    @Test fun targetExclusionSkipsSelfSvoiceAndVoiceOnlyImes() {
        assertTrue(BankSwitchRules.shouldExcludeTarget("ly.anoma.hex.plus", "ly.anoma.hex.plus", emptyList()))
        assertTrue(BankSwitchRules.shouldExcludeTarget("ly.anoma.hex.plus", "com.samsung.android.svoiceime", emptyList()))
        assertTrue(BankSwitchRules.shouldExcludeTarget("ly.anoma.hex.plus", "com.voice.ime", listOf("voice", "voice")))
        assertFalse(BankSwitchRules.shouldExcludeTarget("ly.anoma.hex.plus", "com.samsung.android.honeyboard", listOf("keyboard")))
        assertFalse(BankSwitchRules.shouldExcludeTarget("ly.anoma.hex.plus", "com.google.android.inputmethod.latin", emptyList()))
        assertFalse(BankSwitchRules.shouldExcludeTarget("ly.anoma.hex.plus", "com.mixed.ime", listOf("voice", "keyboard")))
    }

    @Test fun chooseTargetIdPrefersSavedWhenPresent() {
        val ids = listOf("com.samsung.android.honeyboard/.service.HoneyBoardService", "com.touchtype.swiftkey/com.touchtype.KeyboardService")
        assertEquals(ids[1], BankSwitchRules.chooseTargetId(ids, ids[1]))
        assertEquals(ids[0], BankSwitchRules.chooseTargetId(ids, "missing/id"))
        assertEquals(ids[0], BankSwitchRules.chooseTargetId(ids, ""))
        assertNull(BankSwitchRules.chooseTargetId(emptyList(), ids[0]))
    }

    @Test fun disabledSafeOpenShortcutIdsOnlyReturnsDisabledSafeOpenShortcuts() {
        val pinned = listOf(
            "safe_open_com.alrajhiretailapp" to false,
            "safe_open_com.urpay.consumer" to true,
            "return_to_hex_ime" to false,
            "other_shortcut" to false,
        )
        assertEquals(listOf("safe_open_com.alrajhiretailapp", "return_to_hex_ime"), BankSwitchRules.disabledSafeOpenShortcutIds(pinned))
    }

    @Test fun isReturnShortcutPinnedDetectsReturnShortcutId() {
        assertTrue(BankSwitchRules.isReturnShortcutPinned(listOf("safe_open_com.alrajhiretailapp", "return_to_hex_ime")))
        assertFalse(BankSwitchRules.isReturnShortcutPinned(listOf("safe_open_com.alrajhiretailapp", "other_shortcut")))
        assertFalse(BankSwitchRules.isReturnShortcutPinned(emptyList()))
    }

    @Test fun safeOpenPackageRejectsBlankSelfAndInvalidCharacters() {
        assertEquals("com.alrajhiretailapp", BankSwitchRules.safeOpenPackage("com.alrajhiretailapp", "ly.anoma.hex.plus"))
        assertNull(BankSwitchRules.safeOpenPackage(null, "ly.anoma.hex.plus"))
        assertNull(BankSwitchRules.safeOpenPackage("   ", "ly.anoma.hex.plus"))
        assertNull(BankSwitchRules.safeOpenPackage("ly.anoma.hex.plus", "ly.anoma.hex.plus"))
        assertNull(BankSwitchRules.safeOpenPackage("com.bad package", "ly.anoma.hex.plus"))
        assertNull(BankSwitchRules.safeOpenPackage("com/bad", "ly.anoma.hex.plus"))
    }

    @Test fun bankSwitchPreferencesPersistAppsAndTargetIme() {
        val prefs = TypingPreferences(MemoryPrefs())
        assertTrue(prefs.bankSwitchApps.isEmpty())
        assertEquals("", prefs.bankTargetIme)
        prefs.bankSwitchApps = setOf("com.alrajhiretailapp", "com.urpay.consumer")
        prefs.bankTargetIme = "com.samsung.android.honeyboard/.service.HoneyBoardService"
        assertEquals(setOf("com.alrajhiretailapp", "com.urpay.consumer"), prefs.bankSwitchApps)
        assertEquals("com.samsung.android.honeyboard/.service.HoneyBoardService", prefs.bankTargetIme)
    }
}
