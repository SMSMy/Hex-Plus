package ly.anoma.hex.speech

import android.text.InputType
import android.view.inputmethod.EditorInfo
import java.io.File
import ly.anoma.hex.keyboard.KeyboardEngine
import ly.anoma.hex.keyboard.KeyboardTextTarget
import ly.anoma.hex.typing.SpatialDecoder
import ly.anoma.hex.typing.TypingModel
import ly.anoma.hex.typing.TypingPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PolishPatchTest {
    private val base = InstalledDictation(
        field = 7,
        requestId = 42L,
        editSeq = 3,
        rawBody = "hello wrld",
        insertedText = " hello wrld",
        beforeSnapshot = "Hi",
        afterSnapshot = "",
        standalone = false,
        language = "en",
        signed = false,
        signatureText = "",
        signatureSameLine = false,
        heard = "hello world",
        learn = true,
    )

    @Test fun decideAllowsOnlyUnmodifiedFieldAndSequence() {
        assertEquals(PatchDecision.Replace, PolishPatch.decide(base, 7, 42L, 3, false, false, " hello wrld", ""))
        assertTrue(PatchDecision.Replace != PatchDecision.KeepRaw)

        assertEquals(PatchDecision.KeepRaw, PolishPatch.decide(null, 7, 42L, 3, false, false, " hello wrld", ""))
        assertEquals(PatchDecision.KeepRaw, PolishPatch.decide(base, 8, 42L, 3, false, false, " hello wrld", ""))
        assertEquals(PatchDecision.KeepRaw, PolishPatch.decide(base, 7, 99L, 3, false, false, " hello wrld", ""))
        assertEquals(PatchDecision.KeepRaw, PolishPatch.decide(base, 7, 42L, 4, false, false, " hello wrld", ""))
        assertEquals(PatchDecision.KeepRaw, PolishPatch.decide(base, 7, 42L, 3, true, false, " hello wrld", ""))
        assertEquals(PatchDecision.KeepRaw, PolishPatch.decide(base, 7, 42L, 3, false, true, " hello wrld", ""))
        assertEquals(PatchDecision.KeepRaw, PolishPatch.decide(base, 7, 42L, 3, false, false, " hello wrld!", ""))
        assertEquals(PatchDecision.KeepRaw, PolishPatch.decide(base, 7, 42L, 3, false, false, " hello wrld", "drift"))
        assertEquals(PatchDecision.KeepRaw, PolishPatch.decide(base.copy(afterSnapshot = " next"), 7, 42L, 3, false, false, " hello wrld", ""))
        assertEquals(PatchDecision.Replace, PolishPatch.decide(base.copy(afterSnapshot = " next"), 7, 42L, 3, false, false, " hello wrld", " nex"))
        assertEquals(PatchDecision.Replace, PolishPatch.decide(base.copy(afterSnapshot = " nex"), 7, 42L, 3, false, false, " hello wrld", " next"))
        assertEquals(PatchDecision.KeepRaw, PolishPatch.decide(base.copy(insertedText = ""), 7, 42L, 3, false, false, "", ""))
    }

    private class Field(var text: String = "", var cursor: Int = 0) : KeyboardTextTarget {
        override val connected = true
        override fun before(length: Int) = text.substring(maxOf(0, cursor - length), cursor)
        override fun after(length: Int) = text.substring(cursor, minOf(text.length, cursor + length))
        override fun selected() = if (cursor >= 0 && cursor <= text.length) "" else null
        override fun capsMode(mask: Int) = 0
        override fun commit(text: String): Boolean = insert(text)
        override fun deleteBefore(length: Int): Boolean = delete(minOf(length, cursor))
        override fun deleteCodePointsBefore(count: Int): Boolean = delete(minOf(count, cursor))
        override fun beginBatch() {}
        override fun endBatch() {}
        override fun setSelection(start: Int, end: Int): Boolean = setCursor(start)
        override fun performEditorAction(id: Int): Boolean = true
        override fun defaultEditorAction(): Boolean = true
        override fun sendKey(code: Int) {}

        fun insert(text: String): Boolean {
            this.text = this.text.substring(0, cursor) + text + this.text.substring(cursor)
            cursor += text.length
            return true
        }

        fun delete(count: Int): Boolean {
            text = text.substring(0, cursor - count) + text.substring(cursor)
            cursor -= count
            return true
        }

        fun setCursor(at: Int): Boolean { cursor = at.coerceIn(0, text.length); return true }
    }

    private class FakePrefs : android.content.SharedPreferences {
        private val map = HashMap<String, Any?>()
        override fun getAll(): MutableMap<String, *> = map
        override fun getString(key: String, defValue: String?): String? = (map[key] as? String) ?: defValue
        override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? = defValues
        override fun getInt(key: String, defValue: Int): Int = (map[key] as? Int) ?: defValue
        override fun getLong(key: String, defValue: Long): Long = (map[key] as? Long) ?: defValue
        override fun getFloat(key: String, defValue: Float): Float = (map[key] as? Float) ?: defValue
        override fun getBoolean(key: String, defValue: Boolean): Boolean = (map[key] as? Boolean) ?: defValue
        override fun contains(key: String): Boolean = map.containsKey(key)
        override fun edit(): android.content.SharedPreferences.Editor = object : android.content.SharedPreferences.Editor {
            private val changes = HashMap<String, Any?>()
            private var clear = false
            override fun putString(key: String, value: String?): android.content.SharedPreferences.Editor { changes[key] = value; return this }
            override fun putStringSet(key: String, values: MutableSet<String>?): android.content.SharedPreferences.Editor = this
            override fun putInt(key: String, value: Int): android.content.SharedPreferences.Editor { changes[key] = value; return this }
            override fun putLong(key: String, value: Long): android.content.SharedPreferences.Editor { changes[key] = value; return this }
            override fun putFloat(key: String, value: Float): android.content.SharedPreferences.Editor { changes[key] = value; return this }
            override fun putBoolean(key: String, value: Boolean): android.content.SharedPreferences.Editor { changes[key] = value; return this }
            override fun remove(key: String): android.content.SharedPreferences.Editor { changes[key] = null; return this }
            override fun clear(): android.content.SharedPreferences.Editor { clear = true; return this }
            override fun commit(): Boolean { apply(); return true }
            override fun apply() {
                if (clear) map.clear()
                for ((k, v) in changes) if (v == null) map.remove(k) else map[k] = v
            }
        }
        override fun registerOnSharedPreferenceChangeListener(l: android.content.SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(l: android.content.SharedPreferences.OnSharedPreferenceChangeListener?) {}
    }

    private fun prefs() = TypingPreferences(FakePrefs())

    private fun engine(
        target: KeyboardTextTarget,
        feedback: TypingPreferences = prefs(),
        onEdit: (DictationEdit) -> Unit = {},
    ): KeyboardEngine = KeyboardEngine(
        target = target,
        feedback = feedback,
        layoutLanguage = { Spoken.English },
        typingLanguage = { "en" },
        loadDecoder = { lang -> SpatialDecoder(TypingModel.file(File("src/main/assets/typing/$lang.hextm"), lang)) },
        clock = { 1_000L },
        learned = onEdit,
    )

    @Test fun replaceDictationAppliesPolishedTextAndUndoRemovesEntireResult() {
        val target = Field("Hello", 5)
        val eng = engine(target)
        val info = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }
        eng.startInput(info)
        eng.configureTyping()

        val installed = eng.insertDictation("World", "en", heard = "hello world", learn = true, field = 1, requestId = 9L)
        assertEquals(" world", installed?.insertedText)
        assertEquals("Hello world", target.text)

        assertTrue(eng.replaceDictation(1, 9L, "World."))
        assertEquals("Hello world.", target.text)
        // Second attempt with same requestId is ignored once consumed.
        assertFalse(eng.replaceDictation(1, 9L, "World!"))

        eng.undoDictation()
        assertEquals("Hello", target.text)
    }

    @Test fun arabicLeadingSpaceAndReplacePatchingWork() {
        val target = Field("", 0)
        val eng = engine(target)
        eng.startInput(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT })
        eng.configureTyping()

        val raw = "هذه جمله عربيه"
        val installed = eng.insertDictation(raw, "ar", heard = raw, field = 2, requestId = 15L)
        assertEquals(raw, installed?.insertedText)
        assertEquals(raw, target.text)

        assertTrue(eng.replaceDictation(2, 15L, "هذه جملة عربية."))
        assertEquals("هذه جملة عربية.", target.text)
        eng.undoDictation()
        assertEquals("", target.text)
    }

    @Test fun signedDictationKeepsSignatureWhenPatched() {
        val target = Field("", 0)
        val eng = engine(target)
        eng.startInput(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT })
        eng.configureTyping()

        val signedRaw = Signature.append("hello wrld", "Sent from Hex", enabled = true, sameLine = false)!!
        val installed = eng.insertDictation(
            text = signedRaw, language = "en", signature = true, heard = "hello world", field = 3, requestId = 21L,
            rawBody = "hello wrld", signatureText = "Sent from Hex", signatureSameLine = false,
        )
        assertTrue(installed != null && installed.signed)
        assertTrue(target.text.contains("hello wrld"))
        assertTrue(target.text.contains("Sent from Hex"))

        assertTrue(eng.replaceDictation(3, 21L, "Hello, world."))
        assertTrue(target.text.contains("Hello, world."))
        assertTrue(target.text.contains("Sent from Hex"))
        assertFalse(target.text.contains("hello wrld"))
    }

    @Test fun synchronousSelectionCallbacksDuringReplaceProduceNoFalseDictationEdit() {
        class NotifyingField(var text: String = "", var cursor: Int = 0) : KeyboardTextTarget {
            var onEdit: (() -> Unit)? = null
            override val connected = true
            override fun before(length: Int) = text.substring(maxOf(0, cursor - length), cursor)
            override fun after(length: Int) = text.substring(cursor, minOf(text.length, cursor + length))
            override fun selected() = ""
            override fun capsMode(mask: Int) = 0
            override fun commit(text: String): Boolean {
                val base = cursor
                this.text = this.text.substring(0, base) + text + this.text.substring(base)
                cursor = base + text.length
                onEdit?.invoke()
                return true
            }
            override fun deleteBefore(length: Int): Boolean {
                val n = minOf(length, cursor)
                text = text.substring(0, cursor - n) + text.substring(cursor)
                cursor -= n
                onEdit?.invoke()
                return true
            }
            override fun deleteCodePointsBefore(count: Int): Boolean = deleteBefore(minOf(count, cursor))
            override fun beginBatch() {}
            override fun endBatch() {}
            override fun setSelection(start: Int, end: Int): Boolean { cursor = start.coerceIn(0, text.length); return true }
            override fun performEditorAction(id: Int) = true
            override fun defaultEditorAction() = true
            override fun sendKey(code: Int) {}
        }

        val target = NotifyingField()
        val emitted = ArrayList<DictationEdit>()
        lateinit var eng: KeyboardEngine
        target.onEdit = { eng.updateSelection(target.cursor, target.cursor, target.cursor, target.cursor) }
        eng = engine(target, onEdit = { emitted += it })

        eng.startInput(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT })
        eng.configureTyping()

        eng.insertDictation("hello wrld", "en", heard = "hello world", learn = true, field = 4, requestId = 33L)
        assertTrue(eng.replaceDictation(4, 33L, "Hello, world."))
        assertEquals("Hello, world.", target.text)
        assertEquals("OpenCode polish replacement must not record any user edit", emptyList<DictationEdit>(), emitted)
    }

    @Test fun replaceIsRejectedAfterUserEditOrUndoAndWorksWithoutKnownCaret() {
        val target = Field("", 0)
        val eng = engine(target)
        eng.startInput(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT })
        eng.configureTyping()

        eng.insertDictation("hello wrld", "en", field = 5, requestId = 50L)
        eng.type("!")
        assertFalse("User edit invalidates pending polish", eng.replaceDictation(5, 50L, "Hello, world."))
        assertEquals("hello wrld!", target.text)

        // Works when selStart/selEnd were -1 (unknown caret editor) as EditorInfo(-1, -1) reports.
        val unknown = Field("", 0)
        val eng2 = engine(unknown)
        eng2.startInput(EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT
            initialSelStart = -1
            initialSelEnd = -1
        })
        eng2.configureTyping()
        eng2.insertDictation("hello wrld", "en", field = 6, requestId = 60L)
        assertTrue(eng2.replaceDictation(6, 60L, "Hello, world."))
        assertEquals("Hello, world.", unknown.text) // commit went in at cursor 0 without raising error
    }

    @Test fun trackerDiscardSuppressesFalseEditForProgrammaticRewriteAndStillTracksUserEdits() {
        val field = Field("", 0)
        val emitted = ArrayList<DictationEdit>()
        var now = 1_000L
        val tracker = ly.anoma.hex.keyboard.DictationTracker(field, { now }, { emitted += it })

        field.insert(" hello wrld")
        tracker.inserted("hello world", " hello wrld", "", "")
        // Simulate user typing on raw text would have been reported unless discarded first; discard clears raw tracking.
        tracker.discard()
        field.deleteBefore(13)
        field.insert(" Hello, world.")
        tracker.observe()
        now += 61_000L
        tracker.observe()
        assertTrue("discard must suppress any edit from the raw→polished replacement", emitted.isEmpty())

        // Subsequent tracked dictation on polished text still detects real user edits.
        val beforeSecond = field.before(32)
        field.insert(" meet at cloud nine")
        tracker.inserted("meet at cloud nine", " meet at cloud nine", beforeSecond, "")
        val pos = field.text.indexOf("cloud")
        field.setCursor(pos + 5)
        field.deleteBefore(5)
        field.insert("claude")
        tracker.observe()
        now += 61_000L
        tracker.observe()
        assertEquals(listOf(DictationOutcome.Edited), emitted.map { it.outcome })
    }
}
