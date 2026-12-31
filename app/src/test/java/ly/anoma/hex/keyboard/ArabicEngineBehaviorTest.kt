package ly.anoma.hex.keyboard

import android.content.SharedPreferences
import android.text.InputType
import android.view.inputmethod.EditorInfo
import ly.anoma.hex.speech.Spoken
import ly.anoma.hex.typing.ArabicPredictor
import ly.anoma.hex.typing.Suggestion
import ly.anoma.hex.typing.TypingPreferences
import ly.anoma.hex.typing.TypingWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArabicEngineBehaviorTest {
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

    private class FakeEditor(initial: String = "") : KeyboardTextTarget {
        val text = StringBuilder(initial)
        var caret = initial.length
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
        override fun showPage(page: KeyboardPage) {}
        override fun shown(slots: List<Suggestion?>) { lastStrip = slots.filterNotNull() }
        override fun suggestions(slots: List<Suggestion>) { lastStrip = slots }
        override fun undoDictation(shown: Boolean) {}
    }

    private fun harness(
        initial: String = "",
        learned: MutableList<Pair<String, String?>> = ArrayList(),
        predictor: ArabicPredictor = ArabicPredictor(
            baseDict = listOf("السلام" to 250, "عليكم" to 240, "مرحبا" to 230, "كيف" to 220, "إن" to 210, "شاء" to 200, "الله" to 255),
            phrases = listOf(listOf("السلام", "عليكم"), listOf("إن", "شاء", "الله")),
        ),
    ): Triple<KeyboardEngine, FakeEditor, RecordingSurface> {
        val prefs = TypingPreferences(MemoryPrefs()).apply {
            predictiveText = true
            arabicLearnWords = true
            keyboardTools = false
            marksKeepSpace = false
        }
        val editor = FakeEditor(initial)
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
            learnArabic = { w, prev -> learned += w to prev },
        )
        engine.surface = surface
        val info = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            initialSelStart = initial.length
            initialSelEnd = initial.length
        }
        engine.startInput(info)
        engine.configureTyping()
        return Triple(engine, editor, surface)
    }

    @Test fun arabicPunctuationWorksWithSpaceRulesAndTypingWord() {
        for (mark in listOf('،', '؛', '؟')) {
            assertTrue("$mark in takesPickedSpace(url=false)", SpaceRules.takesPickedSpace(mark, url = false))
            assertTrue("$mark in takesPickedSpace(url=true)", SpaceRules.takesPickedSpace(mark, url = true))
            assertTrue("$mark in movesPickedSpace(url=false)", SpaceRules.movesPickedSpace(mark, url = false))
            assertFalse("$mark in movesPickedSpace(url=true)", SpaceRules.movesPickedSpace(mark, url = true))
            assertTrue("$mark in separates", SpaceRules.separates("$mark نص"))
            assertTrue("$mark in endsWord", TypingWord.endsWord(mark))
        }
        assertTrue(TypingWord.startsSentence("كيف؟ "))
        assertFalse(TypingWord.startsSentence("مرحبا، "))
        assertFalse(TypingWord.startsSentence("مرحبا؛ "))
    }

    @Test fun pickArabicSuggestionAddsSeparatorSpaceAfterClosingPunctuationAndTakesSpaceBeforeArabicComma() {
        for (punct in listOf("؟", ".", "،")) {
            val (engine, editor, _) = harness(initial = "كيف$punct")
            engine.pickSuggestion("السلام")
            assertEquals("كيف$punct السلام ", editor.text.toString())
        }

        val (engine, editor, _) = harness(initial = "")
        engine.pickSuggestion("مرحبا")
        assertEquals("مرحبا ", editor.text.toString())
        engine.type("،")
        assertEquals("مرحبا، ", editor.text.toString())

        // With auto-space off, the legacy no-trailing-space behavior is preserved.
        val prefsOff = TypingPreferences(MemoryPrefs()).apply {
            predictiveText = true
            arabicLearnWords = true
            keyboardTools = false
            marksKeepSpace = false
            autoSpacePunctuation = false
        }
        val offEd = FakeEditor("")
        val offEng = KeyboardEngine(
            target = offEd,
            feedback = prefsOff,
            layoutLanguage = { Spoken.Arabic },
            typingLanguage = { null },
            loadDecoder = { error("Arabic literal layout must not load spatial decoder") },
            clock = { 1_000L },
            main = null,
            arabicPredictor = { ArabicPredictor(baseDict = emptyList(), phrases = emptyList()) },
        ).also {
            it.startInput(EditorInfo().apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                initialSelStart = 0
                initialSelEnd = 0
            })
            it.configureTyping()
        }
        offEng.pickSuggestion("مرحبا")
        assertEquals("مرحبا ", offEd.text.toString())
        offEng.type("،")
        assertEquals("مرحبا،", offEd.text.toString())
    }

    @Test fun showArabicSuggestionsSuppressesStartersAfterNonArabicText() {
        val (english, _, englishSurface) = harness(initial = "hello ")
        english.predictiveTextChanged()
        assertTrue("Expected no Arabic starters after English, got ${englishSurface.lastStrip}", englishSurface.lastStrip.isEmpty())

        val (digits, _, digitsSurface) = harness(initial = "123 ")
        digits.predictiveTextChanged()
        assertTrue("Expected no Arabic starters after digits, got ${digitsSurface.lastStrip}", digitsSurface.lastStrip.isEmpty())

        val (comma, _, commaSurface) = harness(initial = "مرحبا، ")
        comma.predictiveTextChanged()
        assertTrue("Expected no Arabic starters after Arabic comma, got ${commaSurface.lastStrip}", commaSurface.lastStrip.isEmpty())

        val (question, _, questionSurface) = harness(initial = "كيف؟ ")
        question.predictiveTextChanged()
        assertTrue("Expected Arabic starters after ؟, got ${questionSurface.lastStrip}", questionSurface.lastStrip.isNotEmpty())
    }

    @Test fun enterLineBreakRefreshesArabicStripAndSpaceLearnsWordBeforePunctuation() {
        val learned = ArrayList<Pair<String, String?>>()
        val (engine, editor, surface) = harness(initial = "مرحبا،", learned = learned)
        engine.space()
        assertEquals("مرحبا، ", editor.text.toString())
        assertEquals(listOf("مرحبا" to null), learned)

        val (phraseEngine, _, _) = harness(initial = "إن شاء،", learned = learned)
        phraseEngine.space()
        assertEquals("شاء" to "إن", learned.last())

        surface.lastStrip = emptyList()
        engine.enter()
        assertTrue("Expected Arabic strip refreshed after Enter newline", surface.lastStrip.isNotEmpty())
    }

    @Test fun cursorSlideClearsPendingPolish() {
        val (engine, editor, _) = harness(initial = "")
        val installed = engine.insertDictation(
            text = "مرحبا",
            language = "ar",
            field = 1,
            requestId = 42L,
            rawBody = "مرحبا",
        )
        assertEquals("مرحبا", editor.text.toString())
        assertTrue(installed != null)
        engine.cursorSlide()
        assertFalse(engine.replaceDictation(field = 1, requestId = 42L, polishedBody = "مرحباً"))
        assertEquals("مرحبا", editor.text.toString())
    }

    @Test fun arabicSpaceNeverAutoReplacesRawTypedLetters() {
        val (engine, editor, _) = harness(initial = "")
        for (c in "مرحبا") engine.type(c.toString())
        engine.space()
        assertEquals("مرحبا ", editor.text.toString())
    }
}
