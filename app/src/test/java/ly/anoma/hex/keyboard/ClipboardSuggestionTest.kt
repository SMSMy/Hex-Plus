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

    @Test fun thumbnailSampleSizeKeepsPowerOfTwoAndBoundsLongSide() {
        assertEquals(1, LiveClipRules.sampleSize(200, 200, 256))
        assertEquals(2, LiveClipRules.sampleSize(1000, 1000, 256))
        assertEquals(8, LiveClipRules.sampleSize(4000, 3000, 256))
        assertEquals(1, LiveClipRules.sampleSize(0, 0, 256))
        // Tall scrolling screenshot (1080x12000) samples down by max dimension so it never decodes a huge bitmap.
        assertEquals(32, LiveClipRules.sampleSize(1080, 12000, 256))
    }

    @Test fun liveImageSlotPreservesLocalPathOnSameKeyAndInvalidatesOnNewTimestampOrClear() {
        val slot = LiveImageSlot<String, String>()
        val first = slot.select("content://img/1", 100L)
        assertTrue(first.needsDecode)
        assertNull(first.localPath)
        assertTrue(slot.complete(first.generation, "content://img/1", 100L, "bmp1", "clip_100.jpg"))
        assertEquals("bmp1", slot.thumbnailFor("content://img/1", 100L))

        // Re-entering for the same (uri, copiedAt) preserves localPath and avoids re-decoding.
        val repeat = slot.select("content://img/1", 100L)
        assertFalse(repeat.needsDecode)
        assertEquals("clip_100.jpg", repeat.localPath)
        assertEquals("bmp1", repeat.thumb)

        // Same URI with a newer timestamp invalidates old thumbnail and localPath.
        val reused = slot.select("content://img/1", 200L)
        assertTrue(reused.needsDecode)
        assertNull(reused.localPath)
        assertNull(slot.thumbnailFor("content://img/1", 100L))
        // Stale completion from previous generation is rejected.
        assertFalse(slot.complete(first.generation, "content://img/1", 100L, "stale", "stale.jpg"))

        // Clear invalidates in-flight completion for the new generation.
        slot.clear()
        assertFalse(slot.complete(reused.generation, "content://img/1", 200L, "bmp2", "clip_200.jpg"))
        assertNull(slot.thumbnailFor("content://img/1", 200L))
    }

    @Test fun stripButtonVisibilityExcludesChipsNoticesToolsAndClipKeys() {
        assertTrue(
            showUpdateButton(
                hasBadge = true, idle = true, choosing = false, compact = false, secure = false,
                showSuggestions = false, chips = false, undo = false, noted = false, autoCheck = false,
                live = false, fresh = false, freshOtp = false, toolsEmpty = true, clipKeysEmpty = true,
            )
        )
        assertFalse(
            showUpdateButton(
                hasBadge = true, idle = true, choosing = false, compact = false, secure = false,
                showSuggestions = false, chips = false, undo = false, noted = false, autoCheck = false,
                live = false, fresh = false, freshOtp = false, toolsEmpty = false, clipKeysEmpty = true,
            )
        )
        assertFalse(
            showUpdateButton(
                hasBadge = true, idle = true, choosing = false, compact = false, secure = false,
                showSuggestions = false, chips = false, undo = false, noted = false, autoCheck = false,
                live = false, fresh = false, freshOtp = false, toolsEmpty = true, clipKeysEmpty = false,
            )
        )
        assertTrue(
            showUpdateButton(
                hasBadge = true, idle = true, choosing = false, compact = false, secure = false,
                showSuggestions = true, chips = false, undo = false, noted = false, autoCheck = false,
                live = false, fresh = false, freshOtp = false, toolsEmpty = true, clipKeysEmpty = true,
            )
        )
        assertFalse(
            showUpdateButton(
                hasBadge = true, idle = true, choosing = false, compact = false, secure = true,
                showSuggestions = true, chips = false, undo = false, noted = false, autoCheck = false,
                live = false, fresh = false, freshOtp = false, toolsEmpty = true, clipKeysEmpty = true,
            )
        )
        assertFalse(
            showUpdateButton(
                hasBadge = false, idle = true, choosing = false, compact = false, secure = false,
                showSuggestions = false, chips = false, undo = false, noted = false, autoCheck = false,
                live = false, fresh = false, freshOtp = false, toolsEmpty = true, clipKeysEmpty = true,
            )
        )
        assertFalse(showUpdateBadgeText(showSuggestions = true, downloading = false, readyToInstall = false))
        assertTrue(showUpdateBadgeText(showSuggestions = false, downloading = false, readyToInstall = false))
        assertTrue(showUpdateBadgeText(showSuggestions = true, downloading = true, readyToInstall = false))
        assertTrue(showUpdateDot(hasBadge = true, idle = true, choosing = false, secure = false))
        assertFalse(showUpdateDot(hasBadge = true, idle = true, choosing = false, secure = true))
        assertFalse(showUpdateDot(hasBadge = true, idle = false, choosing = false, secure = false))
        assertEquals(UpdatePulseMode.Off, updatePulseMode(active = false, animatorsEnabled = true))
        assertEquals(UpdatePulseMode.Off, updatePulseMode(active = false, animatorsEnabled = false))
        assertEquals(UpdatePulseMode.Animated, updatePulseMode(active = true, animatorsEnabled = true))
        assertEquals(UpdatePulseMode.Static, updatePulseMode(active = true, animatorsEnabled = false))
        assertTrue(showHexAura(idle = true, choosing = false, secure = false))
        assertFalse(showHexAura(idle = false, choosing = false, secure = false))
        assertFalse(showHexAura(idle = true, choosing = true, secure = false))
        assertFalse(showHexAura(idle = true, choosing = false, secure = true))
        val (s1, e1) = hexAuraSegmentBounds(0.93f, 0.34f)
        assertEquals(0.59f, s1, 0.001f)
        assertEquals(0.93f, e1, 0.001f)
        val (s2, e2) = hexAuraSegmentBounds(0f, 0.34f)
        assertEquals(0.66f, s2, 0.001f)
        assertEquals(0f, e2, 0.001f)

        assertTrue(
            showAssistantButton(
                assistantReady = true, secure = false, learnsTyping = true, compact = false,
                idle = true, choosing = false, recording = false, clipKeysEmpty = true,
                autoCheck = false, freshOtp = false, live = false, chips = false, noted = false,
            )
        )
        assertFalse(
            showAssistantButton(
                assistantReady = true, secure = false, learnsTyping = true, compact = false,
                idle = true, choosing = false, recording = false, clipKeysEmpty = true,
                autoCheck = false, freshOtp = false, live = false, chips = true, noted = false,
            )
        )
        assertFalse(
            showAssistantButton(
                assistantReady = true, secure = false, learnsTyping = true, compact = false,
                idle = true, choosing = false, recording = false, clipKeysEmpty = true,
                autoCheck = false, freshOtp = false, live = false, chips = false, noted = true,
            )
        )
        // Incognito / no-learning fields must never show the AI assistant button.
        assertFalse(
            showAssistantButton(
                assistantReady = true, secure = false, learnsTyping = false, compact = false,
                idle = true, choosing = false, recording = false, clipKeysEmpty = true,
                autoCheck = false, freshOtp = false, live = false, chips = false, noted = false,
            )
        )
    }
}
