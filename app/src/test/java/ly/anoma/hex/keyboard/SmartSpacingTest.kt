package ly.anoma.hex.keyboard

import android.content.SharedPreferences
import android.text.InputType
import android.view.inputmethod.EditorInfo
import java.io.File
import ly.anoma.hex.speech.Spoken
import ly.anoma.hex.typing.KeyGrid
import ly.anoma.hex.typing.SpatialDecoder
import ly.anoma.hex.typing.Suggestion
import ly.anoma.hex.typing.TypingModel
import ly.anoma.hex.typing.TypingPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** End-to-end and unit tests for the 3 independent SwiftKey-style Smart Spacing policies:
 * 1) Auto-space punctuation, 2) Quick period on double-space, 3) Enter trailing-space trim. */
class SmartSpacingTest {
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

    private class FakeEditor(
        initial: String = "",
        selStart: Int = initial.length,
        selEnd: Int = initial.length,
        var afterUnknown: Boolean = false,
    ) : KeyboardTextTarget {
        val text = StringBuilder(initial)
        var cursorStart = selStart
        var cursorEnd = selEnd
        override val connected = true
        override fun before(length: Int): String = text.substring(0, cursorStart).takeLast(length)
        override fun after(length: Int): String? =
            if (afterUnknown) null else text.substring(cursorEnd, minOf(text.length, cursorEnd + length))
        override fun selected(): String =
            if (cursorStart == cursorEnd) "" else text.substring(minOf(cursorStart, cursorEnd), maxOf(cursorStart, cursorEnd))
        override fun capsMode(mask: Int): Int = 0
        override fun commit(text: String): Boolean {
            val lo = minOf(cursorStart, cursorEnd)
            val hi = maxOf(cursorStart, cursorEnd)
            this.text.replace(lo, hi, text)
            cursorStart = lo + text.length
            cursorEnd = cursorStart
            return true
        }
        override fun deleteBefore(length: Int): Boolean {
            val lo = (cursorStart - length).coerceAtLeast(0)
            text.delete(lo, cursorStart)
            cursorStart = lo
            cursorEnd = lo
            return true
        }
        override fun deleteCodePointsBefore(count: Int): Boolean = deleteBefore(count)
        override fun beginBatch() {}
        override fun endBatch() {}
        override fun setSelection(start: Int, end: Int): Boolean {
            cursorStart = start.coerceIn(0, text.length)
            cursorEnd = end.coerceIn(0, text.length)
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

    private companion object {
        val enModel: TypingModel by lazy {
            TypingModel.file(File("src/main/assets/typing/en.hextm"), "en")
        }
    }

    private class Harness(
        initial: String = "",
        selStart: Int = initial.length,
        selEnd: Int = initial.length,
        val lang: Spoken = Spoken.Arabic,
        inputType: Int = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
        afterUnknown: Boolean = false,
        configurePrefs: TypingPreferences.() -> Unit = {},
    ) {
        val prefs = TypingPreferences(MemoryPrefs()).apply(configurePrefs)
        val editor = FakeEditor(initial, selStart, selEnd, afterUnknown)
        val surface = RecordingSurface()
        var now = 1_000L
        val engine = KeyboardEngine(
            target = editor,
            feedback = prefs,
            layoutLanguage = { lang },
            typingLanguage = { if (lang == Spoken.Arabic) null else lang.layoutCode },
            loadDecoder = { SpatialDecoder(enModel) },
            clock = { now },
            main = null,
        ).also {
            it.surface = surface
            val info = EditorInfo().apply {
                this.inputType = inputType
                initialSelStart = selStart
                initialSelEnd = selEnd
            }
            it.startInput(info)
            it.configureTyping()
        }

        fun type(str: String) {
            for (ch in str) engine.type(ch.toString())
        }

        private val grid: KeyGrid by lazy {
            val rows = KeyboardLetters.rows("en")
            val cols = rows.maxOf { it.length }
            val centres = LinkedHashMap<Char, ly.anoma.hex.typing.KeyPoint>()
            val caps = ArrayList<ly.anoma.hex.typing.KeyRect>()
            val cells = ArrayList<ly.anoma.hex.typing.KeyRect>()
            val rowIdx = ArrayList<Int>()
            val keys = ArrayList<Char>()
            for ((r, line) in rows.withIndex()) {
                for ((i, c) in line.withIndex()) {
                    if (!c.isLetter()) continue
                    val cx = ((cols - line.length) / 2.0 + i + 0.5) * 40.0
                    val cy = (r + 0.5) * 56.0
                    centres[c] = ly.anoma.hex.typing.KeyPoint(cx, cy)
                    keys += c
                    caps += ly.anoma.hex.typing.KeyRect(cx - 17.0, cy - 24.0, cx + 17.0, cy + 24.0)
                    cells += ly.anoma.hex.typing.KeyRect(cx - 20.0, cy - 28.0, cx + 20.0, cy + 28.0)
                    rowIdx += r
                }
            }
            val plane = ly.anoma.hex.typing.TouchPlane("38|portrait|", keys.toCharArray(), caps.toTypedArray(), cells.toTypedArray(), rowIdx.toIntArray(), 40.0, 56.0)
            KeyGrid(centres, 40.0, 56.0, ly.anoma.hex.typing.KeyRect(64.0, 212.0, 304.0, 257.0), plane)
        }

        fun tap(word: String) {
            for (ch in word) {
                val lower = ch.lowercaseChar()
                val p = grid.centres.getValue(lower)
                val s = if (engine.uppercase) ch.uppercaseChar().toString() else ch.toString()
                engine.letter(s, p.x, p.y, grid)
                now += 80
            }
        }
    }

    // --- Pure SpaceRules tests ---

    @Test fun spaceRulesPoliciesExposeIndependentPureHelpers() {
        for (ch in ".,!?)]}\u060C\u061B\u061F") {
            assertTrue("$ch should be auto-space mark", SpaceRules.isAutoSpaceMark(ch))
        }
        assertFalse(SpaceRules.isAutoSpaceMark(':'))
        assertFalse(SpaceRules.isAutoSpaceMark(';'))
        assertTrue(SpaceRules.isAutoSpaceBeforeRemovable(' '))
        assertTrue(SpaceRules.isAutoSpaceBeforeRemovable('\u200B'))
        assertFalse(SpaceRules.isAutoSpaceBeforeRemovable('\u00A0'))
        assertFalse(SpaceRules.isAutoSpaceBeforeRemovable('\t'))

        // periodFits skips combining non-spacing marks (Arabic harakat) and rejects Arabic + Latin punctuation.
        assertTrue(SpaceRules.periodFits("Hi "))
        assertTrue(SpaceRules.periodFits("مرحبا "))
        assertTrue(SpaceRules.periodFits("مرحباً "))
        assertFalse(SpaceRules.periodFits("مرحبا، "))
        assertFalse(SpaceRules.periodFits("مرحبا؛ "))
        assertFalse(SpaceRules.periodFits("مرحبا؟ "))
        assertFalse(SpaceRules.periodFits("Hi. "))
        assertFalse(SpaceRules.periodFits("Hi! "))
        assertFalse(SpaceRules.periodFits("Hi? "))
        assertFalse(SpaceRules.periodFits("Hi, "))
        assertFalse(SpaceRules.periodFits("Hi; "))
        assertFalse(SpaceRules.periodFits("Hi: "))
        assertFalse(SpaceRules.periodFits("Hi- "))
        assertFalse(SpaceRules.periodFits("Hi  "))
        assertFalse(SpaceRules.periodFits(" "))
        assertFalse(SpaceRules.periodFits("\u064B "))

        // Enter trim helper requires confirmed empty after-text and no selection.
        assertTrue(SpaceRules.shouldTrimTrailingSpaceOnEnter(true, "مرحبا ", "", false))
        assertFalse(SpaceRules.shouldTrimTrailingSpaceOnEnter(true, "مرحبا ", null, false))
        assertFalse(SpaceRules.shouldTrimTrailingSpaceOnEnter(true, "مرحبا ", "x", false))
        assertFalse(SpaceRules.shouldTrimTrailingSpaceOnEnter(true, "مرحبا ", "", true))
        assertFalse(SpaceRules.shouldTrimTrailingSpaceOnEnter(false, "مرحبا ", "", false))
    }

    // --- Policy 1: Auto-space after punctuation ---

    @Test fun policy1AutoSpacePunctuationArabicTableAndWhitespaceGuards() {
        fun runCase(initial: String, mark: Char, cursor: Int = initial.length, selEnd: Int = cursor): String {
            val h = Harness(initial = initial, selStart = cursor, selEnd = selEnd)
            h.engine.type(mark.toString())
            return h.editor.text.toString()
        }

        // Core Arabic table
        assertEquals("مرحبا. ", runCase("مرحبا ", '.'))
        assertEquals("مرحبا. ", runCase("مرحبا", '.'))
        assertEquals("مرحبا . ", runCase("مرحبا  ", '.'))
        assertEquals("مرحبا.. ", runCase("مرحبا. ", '.'))
        assertEquals(". ", runCase(" ", '.'))

        for (mark in listOf('!', '،', '؟', '؛', ')', ']', '}')) {
            assertEquals("مرحبا$mark ", runCase("مرحبا ", mark))
        }

        // ZWSP is removable like ASCII space; NBSP, Tab, and wide spaces are preserved.
        assertEquals("مرحبا. ", runCase("مرحبا\u200B", '.'))
        for (preserved in listOf('\u00A0', '\t', '\u2002', '\u2003', '\u2009', '\u3000')) {
            assertEquals("مرحبا$preserved. ", runCase("مرحبا$preserved", '.'))
        }

        // Mid-text after space: removes space, inserts mark + space before following word.
        assertEquals("مرحبا. عالم", runCase("مرحبا  عالم", '.', cursor = 6))
        // Mid-text BEFORE space: does NOT add a double space (fixes SwiftKey bug).
        val midBefore = Harness(initial = "مرحبا عالم", selStart = 5, selEnd = 5)
        midBefore.engine.type(".")
        assertEquals("مرحبا. عالم", midBefore.editor.text.toString())
        assertEquals(6, midBefore.editor.cursorStart)
        // Mid-text after space (before="مرحبا ", after="عالم"): cursor lands at 7 ("مرحبا. |عالم").
        val midAfter = Harness(initial = "مرحبا عالم", selStart = 6, selEnd = 6)
        midAfter.engine.type(".")
        assertEquals("مرحبا. عالم", midAfter.editor.text.toString())
        assertEquals(7, midAfter.editor.cursorStart)

        // Selection: selected space replaced by mark + space; whole selected string replaced cleanly.
        assertEquals("مرحبا. عالم", runCase("مرحبا عالم", '.', cursor = 5, selEnd = 6))
        assertEquals(". ", runCase(" ", '.', cursor = 0, selEnd = 1))
    }

    @Test fun policy1AutoSpaceSkippedForExactUrlFieldsAsciiColonSemiAndWhenOff() {
        // Excluded ASCII : and ; stay untouched
        val colon = Harness("10")
        colon.engine.type(":")
        assertEquals("10:", colon.editor.text.toString())
        val semi = Harness("code")
        semi.engine.type(";")
        assertEquals("code;", semi.editor.text.toString())

        // URL / exact field untouched
        val url = Harness(
            initial = "github",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI,
        )
        url.engine.type(".")
        assertEquals("github.", url.editor.text.toString())

        // Auto-space OFF falls back to legacy behavior (no deletion, no trailing space added)
        val off1 = Harness(initial = "مرحبا ", configurePrefs = { autoSpacePunctuation = false })
        off1.engine.type(".")
        assertEquals("مرحبا .", off1.editor.text.toString())

        val off2 = Harness(initial = "مرحبا", configurePrefs = { autoSpacePunctuation = false })
        off2.engine.type(".")
        assertEquals("مرحبا.", off2.editor.text.toString())
    }

    @Test fun policy1AutoSpaceWorksWithAutocorrectAndArabicFixUndo() {
        // English autocorrect + Backspace undo with autoSpacePunctuation = true
        val en = Harness(initial = "say ", lang = Spoken.English)
        en.tap("teh")
        en.engine.type(".")
        assertEquals("say the. ", en.editor.text.toString())
        assertTrue(en.engine.canUndoAutocorrection)
        en.engine.delete()
        assertEquals("say teh", en.editor.text.toString())

        // Arabic light fix + Backspace undo with autoSpacePunctuation = true
        val ar = Harness(
            initial = "انا",
            lang = Spoken.Arabic,
            configurePrefs = { arabicHamzaFix = true },
        )
        ar.engine.type("،")
        assertEquals("أنا، ", ar.editor.text.toString())
        assertTrue(ar.engine.canUndoAutocorrection)
        ar.engine.delete()
        assertEquals("انا", ar.editor.text.toString())
    }

    // --- Policy 2: Quick period on double-space ---

    @Test fun policy2QuickPeriodRespectsAutoSpaceExclusionSetAndMidText() {
        // Auto-space ON -> ". "
        val on = Harness(initial = "مرحبا")
        on.engine.space()
        on.now += 150
        on.engine.space()
        assertEquals("مرحبا. ", on.editor.text.toString())

        // Auto-space OFF -> "." without trailing space
        val off = Harness(initial = "مرحبا", configurePrefs = { autoSpacePunctuation = false })
        off.engine.space()
        off.now += 150
        off.engine.space()
        assertEquals("مرحبا.", off.editor.text.toString())

        // Mid-text before existing space -> no duplicate space
        val mid = Harness(initial = "مرحبا عالم", selStart = 5, selEnd = 5)
        mid.engine.space()
        mid.now += 150
        mid.engine.space()
        assertEquals("مرحبا. عالم", mid.editor.text.toString())

        // Existing trailing space before double-tap -> adds two spaces, never a period
        val preSpaced = Harness(initial = "مرحبا ")
        preSpaced.engine.space()
        preSpaced.now += 150
        preSpaced.engine.space()
        assertEquals("مرحبا   ", preSpaced.editor.text.toString())

        // Vocalized Arabic word ending in diacritic (U+064B) still triggers quick period
        val vocalized = Harness(initial = "مرحب\u0627\u064B")
        vocalized.engine.space()
        vocalized.now += 150
        vocalized.engine.space()
        assertEquals("مرحب\u0627\u064B. ", vocalized.editor.text.toString())

        // Excluded Arabic and Latin punctuation/newline never trigger quick period (fixes SwiftKey bug)
        for (prefix in listOf("مرحبا،", "مرحبا؛", "مرحبا؟", "Hi.", "Hi!", "Hi?", "Hi,", "Hi\n")) {
            val h = Harness(initial = prefix, lang = Spoken.English)
            h.engine.space()
            h.now += 150
            h.engine.space()
            assertEquals("$prefix  ", h.editor.text.toString())
        }
    }

    @Test fun policy2QuickPeriodCanBeDisabledIndependentlyAndRespectsTiming() {
        val disabled = Harness(initial = "مرحبا", configurePrefs = { quickPeriod = false })
        disabled.engine.space()
        disabled.now += 150
        disabled.engine.space()
        assertEquals("مرحبا  ", disabled.editor.text.toString())

        val slow = Harness(initial = "مرحبا")
        slow.engine.space()
        slow.now += SpaceRules.DOUBLE_SPACE_MS + 50
        slow.engine.space()
        assertEquals("مرحبا  ", slow.editor.text.toString())
    }

    // --- Policy 3: Enter trailing-space trim ---

    @Test fun policy3EnterTrimsOnlyAtConfirmedEndOfTextAndSpecificSpaces() {
        fun runEnter(initial: String, cursor: Int = initial.length, selEnd: Int = cursor, afterUnknown: Boolean = false): String {
            val h = Harness(initial = initial, selStart = cursor, selEnd = selEnd, afterUnknown = afterUnknown)
            h.engine.enter()
            return h.editor.text.toString()
        }

        assertEquals("مرحبا\n", runEnter("مرحبا "))
        assertEquals("مرحبا \n", runEnter("مرحبا  "))
        assertEquals("مرحبا\n", runEnter("مرحبا"))
        assertEquals("سطر أول \nسطر ثان\n", runEnter("سطر أول \nسطر ثان "))

        // Trimmed spaces at end: NBSP, ZWSP, U+0F0B, U+0F0C
        for (sp in listOf('\u00A0', '\u200B', '\u0F0B', '\u0F0C')) {
            assertEquals("مرحبا\n", runEnter("مرحبا$sp"))
        }

        // Mid-text cursor does not trim
        assertEquals("مرحبا \nعالم", runEnter("مرحبا عالم", cursor = 6))
        assertEquals("مرحبا \n\n", runEnter("مرحبا \n", cursor = 6))
        assertEquals("مرحبا \n عالم", runEnter("مرحبا  عالم", cursor = 6))

        // Non-empty selection replaced by newline without extra deletion
        assertEquals("مرحبا \n", runEnter("مرحبا عالم", cursor = 6, selEnd = 10))

        // Excluded characters are never trimmed
        for (ch in listOf('\t', '\u2009', '\u2007', '\u202F', '\u2002', '\u2003', '\u3000', '\u200C', '\uFEFF')) {
            assertEquals("مرحبا$ch\n", runEnter("مرحبا$ch"))
        }

        // Unknown after-cursor (null) never trims
        assertEquals("مرحبا \n", runEnter("مرحبا ", afterUnknown = true))
    }

    @Test fun policy3EnterTrimIsIndependentOfAutoSpaceAndQuickPeriod() {
        // Both Policy 1 & 2 OFF, Policy 3 ON -> Enter still trims
        val otherOff = Harness(
            initial = "مرحبا ",
            configurePrefs = {
                autoSpacePunctuation = false
                quickPeriod = false
                enterTrimsTrailingSpace = true
            },
        )
        otherOff.engine.enter()
        assertEquals("مرحبا\n", otherOff.editor.text.toString())

        // Both Policy 1 & 2 ON, Policy 3 OFF -> Enter does not trim
        val enterOff = Harness(
            initial = "مرحبا ",
            configurePrefs = {
                autoSpacePunctuation = true
                quickPeriod = true
                enterTrimsTrailingSpace = false
            },
        )
        enterOff.engine.enter()
        assertEquals("مرحبا \n", enterOff.editor.text.toString())
    }

    @Test fun enterRoutesClipboardAddQueryDoneWithoutTouchingHostField() {
        val h = Harness(initial = "keep ")
        var submitted = false
        val q = ClipboardAddQuery(changed = {}, done = { submitted = true })
        h.engine.askClipboardAdd(q)
        h.engine.enter()
        assertTrue(submitted)
        assertEquals("keep ", h.editor.text.toString())
    }
}
