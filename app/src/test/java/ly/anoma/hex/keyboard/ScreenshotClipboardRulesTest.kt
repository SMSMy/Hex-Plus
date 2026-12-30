package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenshotClipboardRulesTest {
    @Test fun shouldScanRequiresSafTreeGrantEnabledFlagsAnd3SecondThrottle() {
        val now = 100_000L
        assertTrue(ScreenshotClipboardRules.shouldScan(
            enabled = true, hasTreeUri = true, clipboardHistory = true, clipboardImages = true,
            secure = false, learnsTyping = true, incognito = false, nowMs = now, lastScanMs = 0L,
        ))
        // SAF tree grant required (no READ_MEDIA_IMAGES fallback).
        assertFalse(ScreenshotClipboardRules.shouldScan(true, false, true, true, false, true, false, now, 0L))
        // Off by default / prerequisites.
        assertFalse(ScreenshotClipboardRules.shouldScan(false, true, true, true, false, true, false, now, 0L))
        assertFalse(ScreenshotClipboardRules.shouldScan(true, true, false, true, false, true, false, now, 0L))
        assertFalse(ScreenshotClipboardRules.shouldScan(true, true, true, false, false, true, false, now, 0L))
        // Privacy blocks.
        assertFalse(ScreenshotClipboardRules.shouldScan(true, true, true, true, true, true, false, now, 0L))
        assertFalse(ScreenshotClipboardRules.shouldScan(true, true, true, true, false, false, false, now, 0L))
        assertFalse(ScreenshotClipboardRules.shouldScan(true, true, true, true, false, true, true, now, 0L))
        // 3-second throttle.
        assertFalse(ScreenshotClipboardRules.shouldScan(true, true, true, true, false, true, false, now, now - 2_999L))
        assertTrue(ScreenshotClipboardRules.shouldScan(true, true, true, true, false, true, false, now, now - 3_000L))
    }

    @Test fun ignoresTemporaryTrashedAndNonImageFiles() {
        assertTrue(ScreenshotClipboardRules.isScreenshotImage("Screenshot_20261231_001122.png", "image/png"))
        assertTrue(ScreenshotClipboardRules.isScreenshotImage("photo.jpg", null))
        assertFalse(ScreenshotClipboardRules.isScreenshotImage(".pending-1234.png", "image/png"))
        assertFalse(ScreenshotClipboardRules.isScreenshotImage(".trashed-1234.jpg", "image/jpeg"))
        assertFalse(ScreenshotClipboardRules.isScreenshotImage(".nomedia", null))
        assertFalse(ScreenshotClipboardRules.isScreenshotImage("document.pdf", "application/pdf"))
        assertFalse(ScreenshotClipboardRules.isScreenshotImage("", "image/png"))
    }

    @Test fun selectsOnlyNewRecentCandidatesWithinWindowAndCapsAtTwo() {
        val now = 1_000_000L
        val enabledAt = now - 60_000L
        val files = listOf(
            ScreenshotCandidate("id_old", "Screenshot_old.png", "image/png", now - ScreenshotClipboardRules.RECENT_WINDOW_MS - 60_000L),
            ScreenshotCandidate("id_before_enable", "Screenshot_before.png", "image/png", enabledAt - 60_000L),
            ScreenshotCandidate("id_seen", "Screenshot_seen.png", "image/png", now - 5_000L),
            ScreenshotCandidate("id_1", "Screenshot_1.png", "image/png", now - 10_000L),
            ScreenshotCandidate("id_2", "Screenshot_2.png", "image/png", now - 2_000L),
            ScreenshotCandidate("id_3", "Screenshot_3.png", "image/png", now - 1_000L),
            ScreenshotCandidate("id_pending", ".pending.png", "image/png", now - 500L),
        )
        val selected = ScreenshotClipboardRules.selectNewCandidates(files, setOf("id_seen"), enabledAt, now)
        assertEquals(listOf("id_3", "id_2"), selected.map { it.id })
        assertEquals("image/png", selected.first().mimeType)
    }

    @Test fun extractsCleanFolderDisplayNameWithoutAuthorityLeak() {
        assertEquals(
            "Pictures/Screenshots",
            ScreenshotClipboardRules.folderDisplayName("content://com.android.externalstorage.documents/tree/primary%3APictures%2FScreenshots"),
        )
        assertEquals(
            "Screenshots",
            ScreenshotClipboardRules.folderDisplayName("content://com.android.providers.media.documents/tree/primary%3AScreenshots"),
        )
        assertEquals("", ScreenshotClipboardRules.folderDisplayName(""))
    }

    @Test fun perItem24hExpiryRemovesUnpinnedAfterDeadlineAndPinClearsExpiry() {
        val now = 10_000_000L
        val expires = now + ScreenshotClipboardRules.SCREENSHOT_TTL_MS
        var items = ClipboardRules.addImage(emptyList(), "shot_1.jpg", "image/jpeg", now - 1000L, expiresAt = expires)
        items = ClipboardRules.add(items, "4532015112830366", now - 1000L, expiresAt = expires)

        // Still kept right before expiry, even under Permanent lifetime (null).
        assertEquals(2, ClipboardRules.current(items, expires - 1L, lifetimeMs = null).size)
        assertEquals(expires, ClipboardRules.nextExpiry(items, expires - 1L, lifetimeMs = null))

        // Both expire right at deadline when unpinned.
        assertTrue(ClipboardRules.current(items, expires, lifetimeMs = null).isEmpty())
        assertNull(ClipboardRules.nextExpiry(items, expires, lifetimeMs = null))

        // Pinning clears per-item expiry so pinned screenshot/text stay permanently.
        val pinnedImg = ClipboardRules.pinImage(items, "shot_1.jpg", on = true)
        assertNull(pinnedImg.first { it.imagePath == "shot_1.jpg" }.expiresAt)
        assertEquals(1, ClipboardRules.current(pinnedImg, expires + 10_000L, lifetimeMs = null).size)
        assertNull(pinnedImg.first { it.imagePath == "shot_1.jpg" }.expiresAt)
    }
}
