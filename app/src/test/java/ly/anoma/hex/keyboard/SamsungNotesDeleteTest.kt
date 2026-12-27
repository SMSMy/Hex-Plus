package ly.anoma.hex.keyboard

import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import ly.anoma.hex.speech.Spoken
import ly.anoma.hex.typing.KeyGrid
import ly.anoma.hex.typing.KeyPoint
import ly.anoma.hex.typing.KeyRect
import ly.anoma.hex.typing.SpatialDecoder
import ly.anoma.hex.typing.TouchPlane
import ly.anoma.hex.typing.TypingModel
import ly.anoma.hex.typing.TypingPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regression coverage for Samsung Notes SPen Composer crash on Backspace/Delete.
 * Samsung Notes throws IndexOutOfBoundsException in SpenAccessibilityDelegate when mutated via
 * deleteSurroundingText(InCodePoints); routing Delete through KeyEvent.KEYCODE_DEL avoids it. */
class SamsungNotesDeleteTest {
    private class RecordingEditor(initial: String = "", selStart: Int = initial.length, selEnd: Int = initial.length) : KeyboardTextTarget {
        val text = StringBuilder(initial)
        var cursorStart = selStart
        var cursorEnd = selEnd
        val sentKeys = ArrayList<Int>()
        var deleteBeforeCalls = 0
        var deleteCodePointCalls = 0
        var commitCalls = 0
        override val connected = true
        override fun before(length: Int): String = text.substring(0, cursorStart).takeLast(length)
        override fun after(length: Int): String = text.substring(cursorEnd, minOf(text.length, cursorEnd + length))
        override fun selected(): String = if (cursorStart == cursorEnd) "" else text.substring(minOf(cursorStart, cursorEnd), maxOf(cursorStart, cursorEnd))
        override fun capsMode(mask: Int): Int = mask
        override fun commit(text: String): Boolean {
            commitCalls++
            val lo = minOf(cursorStart, cursorEnd); val hi = maxOf(cursorStart, cursorEnd)
            this.text.replace(lo, hi, text); cursorStart = lo + text.length; cursorEnd = cursorStart
            return true
        }
        override fun deleteBefore(length: Int): Boolean {
            deleteBeforeCalls++
            val lo = (cursorStart - length).coerceAtLeast(0)
            text.delete(lo, cursorStart); cursorStart = lo; cursorEnd = lo
            return true
        }
        override fun deleteCodePointsBefore(count: Int): Boolean {
            deleteCodePointCalls++
            var idx = cursorStart
            repeat(count) { if (idx > 0) idx = Character.offsetByCodePoints(text, idx, -1) }
            text.delete(idx, cursorStart); cursorStart = idx; cursorEnd = idx
            return true
        }
        override fun beginBatch() {}
        override fun endBatch() {}
        override fun setSelection(start: Int, end: Int): Boolean { cursorStart = start; cursorEnd = end; return true }
        override fun performEditorAction(id: Int) = true
        override fun defaultEditorAction() = true
        override fun sendKey(code: Int) { sentKeys += code }
    }

    private fun verifyDeleteRouting(packageName: String, expectKeyEvent: Boolean) {
        val editor = RecordingEditor("Hello world")
        val prefs = TypingPreferences(TestMemoryPrefs()).apply { deleteWords = true }
        val engine = KeyboardEngine(
            target = editor,
            feedback = prefs,
            layoutLanguage = { Spoken.English },
            typingLanguage = { "en" },
            loadDecoder = { SpatialDecoder(TypingModel.file(java.io.File("src/main/assets/typing/en.hextm"), "en")) },
            clock = { 1_000L },
            main = null,
        )
        val info = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            initialSelStart = editor.cursorStart
            initialSelEnd = editor.cursorEnd
            this.packageName = packageName
        }
        engine.startInput(info)
        engine.configureTyping()

        // Hold-to-delete-word must return -1 (fall back to repeated single KEYCODE_DEL) for Samsung Notes.
        val wordRes = engine.deleteWord()
        if (expectKeyEvent) {
            assertEquals(-1, wordRes)
            assertEquals(0, editor.deleteBeforeCalls)
        }

        // Single char delete: routes via KEYCODE_DEL only, never deleteSurroundingText(InCodePoints).
        engine.delete()
        // Selection delete: routes via KEYCODE_DEL (or commitText("") on normal apps).
        editor.cursorStart = 0; editor.cursorEnd = 5
        engine.updateSelection(0, 0, 0, 5)
        engine.delete()

        if (expectKeyEvent) {
            assertEquals("Backspace must use KEYCODE_DEL", 2, editor.sentKeys.size)
            assertTrue(editor.sentKeys.all { it == KeyEvent.KEYCODE_DEL })
            assertEquals("Must not call deleteCodePointsBefore", 0, editor.deleteCodePointCalls)
            assertEquals("Must not call deleteBefore", 0, editor.deleteBeforeCalls)
            assertEquals("Must not commitText(\"\") on selection", 0, editor.commitCalls)
        } else {
            assertTrue("Normal apps must not force KEYCODE_DEL", editor.sentKeys.isEmpty())
            assertEquals(1, editor.deleteCodePointCalls)
            assertEquals(1, editor.commitCalls)
        }
    }

    @Test fun editorQuirksTargetsSamsungNotesOnly() {
        assertTrue(EditorQuirks.prefersKeyEventDelete("com.samsung.android.app.notes"))
        assertFalse(EditorQuirks.prefersKeyEventDelete("com.google.android.keep"))
        assertFalse(EditorQuirks.prefersKeyEventDelete("com.example.notes"))
        assertFalse(EditorQuirks.prefersKeyEventDelete(""))
        assertFalse(EditorQuirks.prefersKeyEventDelete(null))
    }

    @Test fun samsungNotesRoutesAllDeletesThroughKeycodeDel() {
        verifyDeleteRouting("com.samsung.android.app.notes", expectKeyEvent = true)
    }

    @Test fun regularAppsKeepStandardDeleteAndWordDelete() {
        verifyDeleteRouting("com.example.normal", expectKeyEvent = false)
    }
}
