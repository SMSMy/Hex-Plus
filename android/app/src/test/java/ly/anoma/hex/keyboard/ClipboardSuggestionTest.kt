package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardSuggestionTest {
    private val now = 10_000_000L

    @Test fun freshnessRequiresPositiveTimestampNewerThanDismissedAndWithinTwoMinutes() {
        assertTrue(LiveClipRules.isFresh(now - 5_000L, now, dismissedAt = 0L))
        assertTrue(LiveClipRules.isFresh(now, now, dismissedAt = 0L))
        assertTrue(LiveClipRules.isFresh(now - LiveClipRules.FRESH_MS + 1L, now, dismissedAt = 0L))
        assertFalse(LiveClipRules.isFresh(now - LiveClipRules.FRESH_MS, now, dismissedAt = 0L))
        assertFalse(LiveClipRules.isFresh(now + 1L, now, dismissedAt = 0L))
        assertFalse(LiveClipRules.isFresh(0L, now, dismissedAt = 0L))
        assertFalse(LiveClipRules.isFresh(now - 5_000L, now, dismissedAt = now - 5_000L))
    }

    @Test fun classifiesTextImageAndBlocksPrivacyFlags() {
        val text = LiveClipRules.classifyClip(
            mimeTypes = listOf("text/plain"),
            text = "5344",
            hasUri = false,
            sensitive = false,
            own = false,
            secureField = false,
            noLearning = false,
        )
        assertEquals(ClipKind.Text("5344"), text)

        val image = LiveClipRules.classifyClip(
            mimeTypes = listOf("image/png"),
            text = null,
            hasUri = true,
            sensitive = false,
            own = false,
            secureField = false,
            noLearning = false,
        )
        assertEquals(ClipKind.Image("image/png"), image)

        // Image without content URI is ignored, and privacy flags block both text and image.
        assertEquals(
            ClipKind.None,
            LiveClipRules.classifyClip(listOf("image/png"), null, hasUri = false, sensitive = false,
                own = false, secureField = false, noLearning = false),
        )
        assertEquals(
            ClipKind.None,
            LiveClipRules.classifyClip(listOf("text/plain"), "secret", hasUri = false, sensitive = true,
                own = false, secureField = false, noLearning = false),
        )
        assertEquals(
            ClipKind.None,
            LiveClipRules.classifyClip(listOf("text/plain"), "secret", hasUri = false, sensitive = false,
                own = true, secureField = false, noLearning = false),
        )
        assertEquals(
            ClipKind.None,
            LiveClipRules.classifyClip(listOf("text/plain"), "secret", hasUri = false, sensitive = false,
                own = false, secureField = true, noLearning = false),
        )
        assertEquals(
            ClipKind.None,
            LiveClipRules.classifyClip(listOf("text/plain"), "secret", hasUri = false, sensitive = false,
                own = false, secureField = false, noLearning = true),
        )
        assertEquals(
            ClipKind.None,
            LiveClipRules.classifyClip(listOf("text/plain"), "   ", hasUri = false, sensitive = false,
                own = false, secureField = false, noLearning = false),
        )
    }

    @Test fun editorMimeAcceptanceChecksWildcardsAndExactMatch() {
        assertTrue(LiveClipRules.editorAcceptsMime(listOf("image/*"), "image/png"))
        assertTrue(LiveClipRules.editorAcceptsMime(listOf("image/png"), "image/png"))
        assertTrue(LiveClipRules.editorAcceptsMime(listOf("*/*"), "image/jpeg"))
        assertFalse(LiveClipRules.editorAcceptsMime(listOf("text/plain"), "image/png"))
        assertFalse(LiveClipRules.editorAcceptsMime(emptyList(), "image/png"))
    }

    @Test fun chipLabelAndPasteTextExtractOtpWhenEnabled() {
        assertEquals("482913", LiveClipRules.chipLabel("رمز التحقق: ٤٨٢٩١٣", extractOtp = true))
        assertEquals("482913", LiveClipRules.pasteText("رمز التحقق: ٤٨٢٩١٣", extractOtp = true))
        assertEquals("5344", LiveClipRules.chipLabel("5344", extractOtp = true))
        assertEquals("5344", LiveClipRules.pasteText("5344", extractOtp = true))
        assertEquals("hello world", LiveClipRules.chipLabel("hello world\nsecond", extractOtp = true))
        assertEquals("hello world\nsecond", LiveClipRules.pasteText("hello world\nsecond", extractOtp = true))
        assertEquals("hello world", LiveClipRules.pasteText("hello world", extractOtp = false))
        assertNull(LiveClipRules.firstImageMime(listOf("text/plain")))
        assertEquals("image/webp", LiveClipRules.firstImageMime(listOf("text/plain", "image/webp")))
    }

    @Test fun thumbnailSampleSizeKeepsPowerOfTwoAndMinimumSide() {
        assertEquals(1, LiveClipRules.sampleSize(200, 200, 256))
        assertEquals(2, LiveClipRules.sampleSize(1000, 1000, 256))
        assertEquals(8, LiveClipRules.sampleSize(4000, 3000, 256))
        assertEquals(1, LiveClipRules.sampleSize(0, 0, 256))
    }
}
