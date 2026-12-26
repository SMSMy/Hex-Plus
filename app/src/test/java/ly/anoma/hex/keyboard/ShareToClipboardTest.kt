package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareToClipboardTest {
    @Test fun extractsAndCleansSharedText() {
        val raw = "  https://example.com/post?id=5&utm_source=instagram&fbclid=xyz  "
        assertEquals(raw, ShareToClipboard.extractSharedText(raw, null))
        assertNull(ShareToClipboard.extractSharedText(null, null))
        assertNull(ShareToClipboard.extractSharedText("  ", null))
        assertEquals("Subject", ShareToClipboard.extractSharedText(null, "Subject"))
        assertEquals("https://example.com/post?id=5", ShareToClipboard.prepareSaveText(raw, cleanLinks = true))
        assertEquals(raw.trim(), ShareToClipboard.prepareSaveText(raw, cleanLinks = false))
        assertTrue(ShareToClipboard.typeLabelRes(ClipContentType.Url) != 0)
    }
}
