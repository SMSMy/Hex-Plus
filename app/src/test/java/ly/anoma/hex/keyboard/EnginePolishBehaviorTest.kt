package ly.anoma.hex.keyboard

import android.content.SharedPreferences
import android.text.InputType
import android.view.inputmethod.EditorInfo
import ly.anoma.hex.speech.Spoken
import ly.anoma.hex.typing.ArabicPredictor
import ly.anoma.hex.typing.Suggestion
import ly.anoma.hex.typing.TypingPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnginePolishBehaviorTest {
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

    private class FakeEditor(initial: String = "", cursor: Int = initial.length) : KeyboardTextTarget {
        val text = StringBuilder(initial)
        var caret = cursor
        override val connected = true
        override fun before(length: Int): String = text.substring(0, caret).takeLast(length)
        override fun after(length: Int): String = text.substring(caret, minOf(text.length, caret + length))
        override fun selected(): String = ""
        override fun capsMode(mask: Int): Int = 0
        override fun commit(value: String): Boolean {
            text.replace(caret, caret, value)
            caret += value.length
            return true
        }
        override fun deleteBefore(length: Int): Boolean {
            val lo = (caret - length).coerceAtLeast(0)
            text.delete(lo, caret)
            caret = lo
            return true
        }
        override fun deleteCodePointsBefore(count: Int): Boolean = deleteBefore(count)
        override fun beginBatch() {}
        override fun endBatch() {}
        override fun setSelection(start: Int, end: Int): Boolean {
            caret = start.coerceIn(0, text.length)
            return true
        }
        override fun performEditorAction(id: Int) = false
        override fun defaultEditorAction() = false
        override fun sendKey(code: Int) {}
    }

    private class RecordingSurface : KeyboardSurface {
        var lastStrip: List<Suggestion> = emptyList()
        var strips = 0
        override fun showPage(page: KeyboardPage) {}
        override fun shown(slots: List<Suggestion?>) { strips++; lastStrip = slots.filterNotNull() }
        override fun suggestions(slots: List<Suggestion>) { strips++; lastStrip = slots }
        override fun undoDictation(shown: Boolean) {}
    }

    private fun harness(initial: String, cursor: Int = initial.length): Triple<KeyboardEngine, FakeEditor, RecordingSurface> {
        val prefs = TypingPreferences(MemoryPrefs()).apply {
            predictiveText = true
            arabicLearnWords = true
            keyboardTools = false
            marksKeepSpace = false
        }
        val predictor = ArabicPredictor(
            baseDict = listOf("السلام" to 250, "عليكم" to 240, "مرحبا" to 230, "في" to 220, "من" to 210),
            phrases = listOf(listOf("السلام", "عليكم")),
        )
        val editor = FakeEditor(initial, cursor)
        val surface = RecordingSurface()
        val engine = KeyboardEngine(
            target = editor,
            feedback = prefs,
            layoutLanguage = { Spoken.Arabic },
            typingLanguage = { null },
            loadDecoder = { error("Arabic literal layout must not load spatial decoder") },
            clock = { 1_000L },
            main = null,
            arabicPredictor = { predictor },
            learnArabic = { _, _ -> },
        )
        engine.surface = surface
        val info = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            initialSelStart = cursor
            initialSelEnd = cursor
        }
        engine.startInput(info)
        engine.configureTyping()
        return Triple(engine, editor, surface)
    }

    @Test fun pickArabicSuggestionWithHoldsTrueShowsNextWordsNotCompletionAgain() {
        // Text after the cursor starts with a space (" ذيل"), so a pick holds its separator (holds = true).
        val (engine, editor, surface) = harness("نص  ذيل", cursor = 3)
        surface.lastStrip = emptyList()

        engine.pickSuggestion("السلام")
        assertEquals("نص السلام ذيل", editor.text.toString())
        // After holding the separator, the strip must show next-word predictions (Kind.Next), not completions.
        assertTrue(
            "Expected next-word suggestions after holding pick, got ${surface.lastStrip}",
            surface.lastStrip.isNotEmpty() && surface.lastStrip.all { it.kind == Suggestion.Kind.Next },
        )

        // Second pick replaces the partial word before the cursor while holding the separator again.
        surface.lastStrip = emptyList()
        engine.pickSuggestion("عليكم")
        assertEquals("نص عليكم ذيل", editor.text.toString())
        assertTrue(
            "Expected next-word suggestions after second held pick, got ${surface.lastStrip}",
            surface.lastStrip.isNotEmpty() && surface.lastStrip.all { it.kind == Suggestion.Kind.Next },
        )
        // And the strip must not re-offer completions of the picked word itself (Kind.Word).
        assertTrue(
            "Picked word completions leaked back: ${surface.lastStrip}",
            surface.lastStrip.none { it.kind == Suggestion.Kind.Word },
        )
    }

    @Test fun configureTypingRefreshesArabicStripOnlyOnce() {
        val (engine, _, surface) = harness("")
        surface.strips = 0
        engine.configureTyping()
        assertEquals("configureTyping must not call showArabicSuggestions twice", 1, surface.strips)
    }
}
