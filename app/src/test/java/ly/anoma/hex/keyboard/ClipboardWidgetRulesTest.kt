package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardWidgetRulesTest {
    private fun textCopied(text: String, at: Long, pinned: Boolean = false, hidden: Boolean = false) =
        CopiedText(text = text, copiedAt = at, pinned = pinned, hidden = hidden)

    private fun imageCopied(path: String, at: Long, pinned: Boolean = false) =
        CopiedText(text = "[Image]", copiedAt = at, pinned = pinned, imagePath = path, mimeType = "image/jpeg")

    @Test fun excludesHiddenImagesAndBlankAndCapsAtFiveKeepingPinnedFirst() {
        val items = listOf(
            imageCopied("clip_1.png", 10, pinned = true),
            textCopied("PINNED", 9, pinned = true),
            textCopied("SECRET HIDDEN", 8, hidden = true),
            textCopied("   ", 7),
            textCopied("A", 6),
            textCopied("B", 5),
            textCopied("C", 4),
            textCopied("D", 3),
            textCopied("E", 2),
        )
        val visible = ClipboardWidgetRules.visibleItems(items, enabled = true)
        assertEquals(5, visible.size)
        assertEquals(listOf("PINNED", "A", "B", "C", "D"), visible.map { it.text })
        assertTrue(visible.none { it.hidden || it.isImage })
    }

    @Test fun disabledHistoryShowsNoWidgetItems() {
        val items = listOf(textCopied("one", 1))
        assertTrue(ClipboardWidgetRules.visibleItems(items, enabled = false).isEmpty())
    }
}
