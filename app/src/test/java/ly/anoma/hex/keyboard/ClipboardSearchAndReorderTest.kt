package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardSearchAndReorderTest {
    @Test fun movePinnedReordersPinnedItemsAndRespectsBounds() {
        val items = listOf(
            CopiedText("first", 30, pinned = true),
            CopiedText("second", 20, pinned = true),
            CopiedText("third", 10, pinned = true),
            CopiedText("recent", 40, pinned = false),
        )
        val movedDown = ClipboardRules.movePinned(items, "first", isImage = false, up = false)
        assertEquals(listOf("second", "first", "third", "recent"), movedDown.map { it.text })

        val movedUp = ClipboardRules.movePinned(movedDown, "third", isImage = false, up = true)
        assertEquals(listOf("second", "third", "first", "recent"), movedUp.map { it.text })

        // Bounds no-op
        assertEquals(movedUp.map { it.text }, ClipboardRules.movePinned(movedUp, "second", isImage = false, up = true).map { it.text })
        assertEquals(movedUp.map { it.text }, ClipboardRules.movePinned(movedUp, "first", isImage = false, up = false).map { it.text })
    }

    @Test fun pinningAfterReorderPreservesExplicitOrderAndUnpinClearsPinOrder() {
        val items = listOf(
            CopiedText("a", 30, pinned = true),
            CopiedText("b", 20, pinned = true),
        )
        val reordered = ClipboardRules.movePinned(items, "a", isImage = false, up = false)
        assertEquals(listOf("b", "a"), reordered.map { it.text })

        // Pinning a new item after an explicit reorder places it at the top of pinned while preserving b before a.
        val pinnedNew = ClipboardRules.pin(reordered + CopiedText("c", 40), "c", true)
        assertEquals(listOf("c", "b", "a"), pinnedNew.filter { it.pinned }.map { it.text })

        // Unpinning clears pinOrder so stale orders do not linger.
        val unpinned = ClipboardRules.pin(pinnedNew, "b", false)
        val b = unpinned.first { it.text == "b" }
        assertEquals(null, b.pinOrder)
    }

    @Test fun searchMatchesEnglishAndNormalizedArabicAndNeverExposesHiddenOrImages() {
        val items = listOf(
            CopiedText("Hello World", 50),
            CopiedText("أحمد علي", 40),
            CopiedText("مدرسة في الحي", 30),
            CopiedText("secret 482913", 20, hidden = true),
            CopiedText("img.jpg", 10, pinned = false, imagePath = "img.jpg", mimeType = "image/jpeg"),
        )
        assertEquals(items, ClipboardRules.search(items, "   "))

        val en = ClipboardRules.search(items, "hello")
        assertEquals(listOf("Hello World"), en.map { it.text })

        val arNorm1 = ClipboardRules.search(items, "احمد")
        assertEquals(listOf("أحمد علي"), arNorm1.map { it.text })

        val arNorm2 = ClipboardRules.search(items, "مدرسه")
        assertEquals(listOf("مدرسة في الحي"), arNorm2.map { it.text })

        // Hidden items and images must never appear in non-blank search results.
        assertTrue(ClipboardRules.search(items, "secret").isEmpty())
        assertTrue(ClipboardRules.search(items, "482913").isEmpty())
        assertTrue(ClipboardRules.search(items, "img").isEmpty())
    }
}
