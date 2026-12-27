package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShizukuReturnRulesTest {
    @Test fun parsesTopResumedPackageAcrossAndroidVersions() {
        val android14 = """
            ACTIVITY MANAGER ACTIVITIES (dumpsys activity activities)
              Display #0 (activities from top to bottom):
                mResumedActivity: ActivityRecord{abc123 u0 com.alrajhibank.app/com.alrajhi.MainActivity t12}
                  topResumedActivity=ActivityRecord{def456 u0 com.alrajhibank.app/.main.MainActivity t12}
        """.trimIndent()
        assertEquals("com.alrajhibank.app", ShizukuReturnRules.parseTopResumedPackage(android14))

        val android15 = """
            ACTIVITY MANAGER ACTIVITIES
              topResumedActivity=ActivityRecord{12345 u0 com.samsung.android.notes/com.samsung.android.app.notes.MainActivity t42}
        """.trimIndent()
        assertEquals("com.samsung.android.notes", ShizukuReturnRules.parseTopResumedPackage(android15))

        val fallback = "  mResumedActivity: ActivityRecord{1 u0 ly.anoma.hex.plus/ly.anoma.hex.MainActivity}"
        assertEquals("ly.anoma.hex.plus", ShizukuReturnRules.parseTopResumedPackage(fallback))

        val focusedApp = "  mCurrentFocus=Window{1 u0 com.android.settings/.Settings}\n  mFocusedApp=ActivityRecord{2 u0 com.alrajhiretailapp/.MainActivity t9}"
        assertEquals("com.alrajhiretailapp", ShizukuReturnRules.parseTopResumedPackage(focusedApp))

        assertNull(ShizukuReturnRules.parseTopResumedPackage(""))
        assertNull(ShizukuReturnRules.parseTopResumedPackage("No activities"))
    }

    @Test fun shouldRestoreHexOnlyAfterLeavingSelectedBank() {
        val banks = setOf("com.alrajhibank.app", "com.alinma.bank")
        // Always ignore empty, own package, system UI / android, and selected banking apps.
        assertFalse(ShizukuReturnRules.shouldRestoreHex("com.alrajhibank.app", null, banks, "ly.anoma.hex.plus", true, 5000))
        assertFalse(ShizukuReturnRules.shouldRestoreHex("com.alrajhibank.app", "", banks, "ly.anoma.hex.plus", true, 5000))
        assertFalse(ShizukuReturnRules.shouldRestoreHex("com.alrajhibank.app", "ly.anoma.hex.plus", banks, "ly.anoma.hex.plus", true, 5000))
        assertFalse(ShizukuReturnRules.shouldRestoreHex("com.alrajhibank.app", "com.google.android.permissioncontroller", banks, "ly.anoma.hex.plus", true, 5000))
        assertFalse(ShizukuReturnRules.shouldRestoreHex("com.alrajhibank.app", "com.google.android.gms", banks, "ly.anoma.hex.plus", true, 5000))
        assertFalse(ShizukuReturnRules.shouldRestoreHex("com.alrajhibank.app", "com.samsung.android.samsungpass", banks, "ly.anoma.hex.plus", true, 5000))
        assertFalse(ShizukuReturnRules.shouldRestoreHex("com.alrajhibank.app", "com.samsung.android.authfw", banks, "ly.anoma.hex.plus", true, 5000))
        assertFalse(ShizukuReturnRules.shouldRestoreHex("com.alrajhibank.app", "com.google.android.apps.credentialmanager", banks, "ly.anoma.hex.plus", true, 5000))
        assertFalse(ShizukuReturnRules.shouldRestoreHex("com.alrajhibank.app", "com.android.systemui", banks, "ly.anoma.hex.plus", true, 5000))
        assertFalse(ShizukuReturnRules.shouldRestoreHex("com.alrajhibank.app", "com.samsung.android.biometrics.app.setting", banks, "ly.anoma.hex.plus", true, 5000))
        assertFalse(ShizukuReturnRules.shouldRestoreHex("com.alrajhibank.app", "com.android.permissioncontroller", banks, "ly.anoma.hex.plus", true, 5000))
        assertFalse(ShizukuReturnRules.shouldRestoreHex("com.alrajhibank.app", "android", banks, "ly.anoma.hex.plus", true, 5000))
        assertFalse(ShizukuReturnRules.shouldRestoreHex("com.alrajhibank.app", "com.alinma.bank", banks, "ly.anoma.hex.plus", true, 5000))

        // Leaving to a non-bank app restores immediately once bank was seen.
        assertTrue(ShizukuReturnRules.shouldRestoreHex("com.alrajhibank.app", "com.whatsapp", banks, "ly.anoma.hex.plus", seenBank = true, elapsedMs = 600))
        // Before ever seeing the bank, waits for the grace period so cold launch doesn't bounce early.
        assertFalse(ShizukuReturnRules.shouldRestoreHex("com.alrajhibank.app", "com.sec.android.app.launcher", banks, "ly.anoma.hex.plus", seenBank = false, elapsedMs = 400))
        assertFalse(ShizukuReturnRules.shouldRestoreHex("com.alrajhibank.app", "com.whatsapp", banks, "ly.anoma.hex.plus", seenBank = false, elapsedMs = 3_000))
        assertTrue(ShizukuReturnRules.shouldRestoreHex("com.alrajhibank.app", "com.sec.android.app.launcher", banks, "ly.anoma.hex.plus", seenBank = true, elapsedMs = 600))
        assertTrue(ShizukuReturnRules.shouldRestoreHex("com.alrajhibank.app", "com.whatsapp", banks, "ly.anoma.hex.plus", seenBank = false, elapsedMs = 8_500))
    }

    @Test fun watcherWaitsForNonHexHandoffBeforeStoppingOnHexDefault() {
        assertFalse(ShizukuReturnRules.shouldStopWatchingOnHexDefault(sawNonHex = false, elapsedMs = 500))
        assertFalse(ShizukuReturnRules.shouldStopWatchingOnHexDefault(sawNonHex = false, elapsedMs = 4_999))
        assertTrue(ShizukuReturnRules.shouldStopWatchingOnHexDefault(sawNonHex = false, elapsedMs = 5_000))
        assertTrue(ShizukuReturnRules.shouldStopWatchingOnHexDefault(sawNonHex = true, elapsedMs = 500))
    }

    @Test fun validatesImeIdAgainstShellInjection() {
        assertTrue(ShizukuReturnRules.isValidImeId("ly.anoma.hex.plus/ly.anoma.hex.keyboard.HexKeyboard"))
        assertTrue(ShizukuReturnRules.isValidImeId("com.samsung.android.honeyboard/.service.HoneyBoardService"))
        assertFalse(ShizukuReturnRules.isValidImeId(""))
        assertFalse(ShizukuReturnRules.isValidImeId("ly.anoma.hex.plus/ly.anoma.hex.keyboard.HexKeyboard; rm -rf /"))
        assertFalse(ShizukuReturnRules.isValidImeId("ly.anoma.hex.plus/ly.anoma.hex.keyboard.HexKeyboard && id"))
        assertFalse(ShizukuReturnRules.isValidImeId("com.bad ime/Service"))
        assertFalse(ShizukuReturnRules.isValidImeId("no-slash"))
    }

    @Test fun requiresConsecutiveOutsidePollsBeforeRestoring() {
        val banks = setOf("com.alrajhiretailapp")
        val self = "ly.anoma.hex.plus"
        val bank = "com.alrajhiretailapp"
        // Transient system overlays (permission prompt, biometric/auth dialogs) never increment outside counter.
        var outside = 2
        outside = ShizukuReturnRules.nextOutsideCount(bank, "com.google.android.permissioncontroller", banks, self, true, 500, outside)
        assertEquals(2, outside)
        outside = ShizukuReturnRules.nextOutsideCount(bank, "com.samsung.android.biometrics.app.setting", banks, self, true, 600, outside)
        assertEquals(2, outside)
        // Returning to bank resets outside counter.
        outside = ShizukuReturnRules.nextOutsideCount(bank, bank, banks, self, true, 700, outside)
        assertEquals(0, outside)
        // A single or pair of transient unknown overlays does not trigger restore yet.
        outside = ShizukuReturnRules.nextOutsideCount(bank, "com.unknown.overlay", banks, self, true, 800, outside)
        assertEquals(1, outside)
        assertFalse(ShizukuReturnRules.shouldRestoreHex(bank, "com.unknown.overlay", banks, self, true, 800, consecutiveOutside = outside))
        outside = ShizukuReturnRules.nextOutsideCount(bank, "com.unknown.overlay", banks, self, true, 850, outside)
        assertEquals(2, outside)
        assertFalse(ShizukuReturnRules.shouldRestoreHex(bank, "com.unknown.overlay", banks, self, true, 850, consecutiveOutside = outside))
        // 3 consecutive polls in Launcher (a real exit) reaches EXIT_CONFIRM_POLLS and triggers restore.
        outside = 0
        for (i in 1..ShizukuReturnRules.EXIT_CONFIRM_POLLS) {
            outside = ShizukuReturnRules.nextOutsideCount(bank, "com.sec.android.app.launcher", banks, self, true, 1000L + i * 350L, outside)
            assertEquals(i, outside)
            assertEquals(i >= ShizukuReturnRules.EXIT_CONFIRM_POLLS, ShizukuReturnRules.shouldRestoreHex(bank, "com.sec.android.app.launcher", banks, self, true, 1000L + i * 350L, consecutiveOutside = outside))
        }
    }

    @Test fun effectiveEnabledRequiresBothPreferenceAndShizukuReady() {
        assertTrue(ShizukuReturnRules.effectiveEnabled(prefEnabled = true, statusReady = true))
        assertFalse(ShizukuReturnRules.effectiveEnabled(prefEnabled = true, statusReady = false))
        assertFalse(ShizukuReturnRules.effectiveEnabled(prefEnabled = false, statusReady = true))
        assertFalse(ShizukuReturnRules.effectiveEnabled(prefEnabled = false, statusReady = false))
    }
}
