package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardRetentionAndImagesTest {
    private val hour = 60 * 60 * 1000L
    private val day = 24 * hour
    private val week = 7 * day

    @Test fun retentionLifetimesMatchSamsungPermanentAndSwiftKeyGboardTemporary() {
        assertNull(ClipboardRetention.Permanent.lifetimeMs)
        assertEquals(hour, ClipboardRetention.Temporary.lifetimeMs)
        assertEquals(day, ClipboardRetention.Day.lifetimeMs)
        assertEquals(week, ClipboardRetention.Week.lifetimeMs)
        assertEquals(ClipboardRetention.Permanent, ClipboardRetention.of(null))
        assertEquals(ClipboardRetention.Permanent, ClipboardRetention.of("unknown"))
        assertEquals(ClipboardRetention.Temporary, ClipboardRetention.of("temporary"))
    }

    @Test fun permanentModeNeverExpiresUnpinnedItemsByAgeAndHasNoTimer() {
        val old = listOf(CopiedText("old copy", copiedAt = 100L))
        val now = 100L + 365 * day
        assertEquals(listOf("old copy"), ClipboardRules.current(old, now, ClipboardRetention.Permanent.lifetimeMs).map { it.text })
        assertNull(ClipboardRules.nextExpiry(old, now, ClipboardRetention.Permanent.lifetimeMs))
    }

    @Test fun timedModesExpireUnpinnedItemsAtTheirDeadline() {
        val items = listOf(CopiedText("text", 1_000L), CopiedText("pinned", 1_000L, pinned = true))
        // Temporary 1h
        assertEquals(2, ClipboardRules.current(items, 1_000L + hour - 1, ClipboardRetention.Temporary.lifetimeMs).size)
        assertEquals(listOf("pinned"), ClipboardRules.current(items, 1_000L + hour, ClipboardRetention.Temporary.lifetimeMs).map { it.text })
        assertEquals(1_000L + hour, ClipboardRules.nextExpiry(items, 1_000L, ClipboardRetention.Temporary.lifetimeMs))
        // Day 24h
        assertEquals(2, ClipboardRules.current(items, 1_000L + day - 1, ClipboardRetention.Day.lifetimeMs).size)
        assertEquals(listOf("pinned"), ClipboardRules.current(items, 1_000L + day, ClipboardRetention.Day.lifetimeMs).map { it.text })
        // Week 7d
        assertEquals(2, ClipboardRules.current(items, 1_000L + week - 1, ClipboardRetention.Week.lifetimeMs).size)
        assertEquals(listOf("pinned"), ClipboardRules.current(items, 1_000L + week, ClipboardRetention.Week.lifetimeMs).map { it.text })
    }

    @Test fun imageRulesKeepValidNonSensitiveImagesAndTrackOrphans() {
        assertTrue(ClipboardRules.keepsImage("image/png", hasUri = true, sensitive = false, own = false, secureField = false, noLearning = false))
        assertFalse(ClipboardRules.keepsImage(null, hasUri = true, sensitive = false, own = false, secureField = false, noLearning = false))
        assertFalse(ClipboardRules.keepsImage("text/plain", hasUri = true, sensitive = false, own = false, secureField = false, noLearning = false))
        assertFalse(ClipboardRules.keepsImage("image/png", hasUri = false, sensitive = false, own = false, secureField = false, noLearning = false))
        assertFalse(ClipboardRules.keepsImage("image/png", hasUri = true, sensitive = true, own = false, secureField = false, noLearning = false))
        assertFalse(ClipboardRules.keepsImage("image/png", hasUri = true, sensitive = false, own = true, secureField = false, noLearning = false))
        assertFalse(ClipboardRules.keepsImage("image/png", hasUri = true, sensitive = false, own = false, secureField = true, noLearning = false))
        assertFalse(ClipboardRules.keepsImage("image/png", hasUri = true, sensitive = false, own = false, secureField = false, noLearning = true))

        val before = listOf(CopiedText("img1.png", 10, imagePath = "img1.png", mimeType = "image/png"),
            CopiedText("img2.png", 20, imagePath = "img2.png", mimeType = "image/png"),
            CopiedText("hello", 30))
        val after = listOf(CopiedText("img2.png", 20, pinned = true, imagePath = "img2.png", mimeType = "image/png"),
            CopiedText("hello", 30))
        assertEquals(listOf("img1.png"), ClipboardRules.orphanedImages(before, after))
        val added = ClipboardRules.addImage(after, "img3.jpg", "image/jpeg", 40)
        // Pinned items stay first; the newly added unpinned image follows right after.
        assertEquals("img2.png", added.first().imagePath)
        val img3 = added.first { it.imagePath == "img3.jpg" }
        assertTrue(img3.isImage)
        assertEquals("image/jpeg", img3.mimeType)
    }

    @Test fun imageEntriesNeverInterfereWithTextCopyChipOrOtp() {
        val items = listOf(
            CopiedText("img.png", 2_000, imagePath = "img.png", mimeType = "image/png"),
            CopiedText("رمز التحقق: 482913", 1_000),
        )
        val freshText = JustCopied.fresh(items, now = 3_000, offered = 0)
        assertNotNull(freshText)
        assertEquals("رمز التحقق: 482913", freshText!!.text)
        val freshOtp = OtpCode.fresh(items, now = 3_000, dismissed = 0)
        assertNotNull(freshOtp)
        assertEquals("482913", freshOtp!!.code)
    }

    @Test fun imageMimeResolvesFromResolverWhenClipDescriptionOmitsImageType() {
        // Samsung Gallery/Screenshot often lists text/uri-list or text/plain in ClipDescription while resolver reports image/png.
        assertEquals("image/png", LiveClipRules.resolveImageMime(listOf("text/uri-list", "text/plain"), "image/png"))
        assertEquals("image/jpeg", LiveClipRules.resolveImageMime(listOf("image/jpeg", "image/png"), null))
        assertNull(LiveClipRules.resolveImageMime(listOf("text/plain"), "text/plain"))
        val kind = LiveClipRules.classifyClip(
            mimeTypes = listOf("text/plain"),
            text = null,
            hasUri = true,
            sensitive = false,
            own = false,
            secureField = false,
            noLearning = false,
            resolverMime = "image/png",
        )
        assertEquals(ClipKind.Image("image/png"), kind)
    }
}
