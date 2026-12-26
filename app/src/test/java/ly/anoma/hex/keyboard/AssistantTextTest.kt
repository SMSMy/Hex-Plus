package ly.anoma.hex.keyboard

import android.view.inputmethod.EditorInfo
import ly.anoma.hex.speech.Spoken
import ly.anoma.hex.typing.KeyGrid
import ly.anoma.hex.typing.KeyPoint
import ly.anoma.hex.typing.SpatialDecoder
import ly.anoma.hex.typing.TypingPreferences
import ly.anoma.hex.typing.TypingModel
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantTextTest {
    @Test fun readFieldHandlesSelectionExtractedSurroundingAndTruncation() {
        val selected = AssistantText.readField(
            secure = false, learnsTyping = true, keyEventEditor = false,
            selectedText = "selected words", extractedText = { null },
            beforeCursor = { null }, afterCursor = { null },
        )
        assertEquals(FieldReadMode.Selection, selected.mode)
        assertEquals("selected words", selected.sentInput)
        assertFalse(selected.truncated)
        assertTrue(selected.canReplace)

        val extracted = AssistantText.readField(
            secure = false, learnsTyping = true, keyEventEditor = false,
            selectedText = null, extractedText = { "full field" },
            beforeCursor = { null }, afterCursor = { null },
        )
        assertEquals(FieldReadMode.Extracted, extracted.mode)
        assertEquals("full field", extracted.sentInput)
        assertTrue(extracted.canReplace)

        val surrounding = AssistantText.readField(
            secure = false, learnsTyping = true, keyEventEditor = false,
            selectedText = null, extractedText = { null },
            beforeCursor = { n -> "hello ".take(n) }, afterCursor = { n -> "world".take(n) },
        )
        assertEquals(FieldReadMode.Surrounding, surrounding.mode)
        assertEquals("hello world", surrounding.sentInput)
        assertEquals(6, surrounding.beforeLen)
        assertEquals(5, surrounding.afterLen)
        assertTrue(surrounding.canReplace)

        val truncated = AssistantText.readField(
            secure = false, learnsTyping = true, keyEventEditor = false,
            selectedText = null, extractedText = { "a".repeat(4_001) },
            beforeCursor = { "" }, afterCursor = { "" },
        )
        assertEquals(4_000, truncated.sentInput.length)
        assertTrue(truncated.truncated)
        assertFalse(truncated.canReplace)

        // Security & unlearnable fields never read text.
        for ((sec, learn, keyEv) in listOf(
            Triple(true, true, false), Triple(false, false, false), Triple(false, true, true),
        )) {
            var readCalled = false
            val blocked = AssistantText.readField(sec, learn, keyEv, null,
                extractedText = { readCalled = true; "secret" }, beforeCursor = { readCalled = true; "" }, afterCursor = { readCalled = true; "" })
            assertEquals(FieldReadMode.Unavailable, blocked.mode)
            assertFalse(blocked.canReplace)
            assertFalse("Must not read host field when blocked", readCalled)
        }
    }

    @Test fun verifyMatchDetectsChangesOrCursorDrift() {
        val sel = FieldSnapshot(FieldReadMode.Selection, "hello", "hello", false, true)
        assertTrue(AssistantText.verifyMatch(sel, "hello", { null }, { null }, { null }))
        assertFalse(AssistantText.verifyMatch(sel, "Hello", { null }, { null }, { null }))

        val ext = FieldSnapshot(FieldReadMode.Extracted, "abc", "abc", false, true)
        assertTrue(AssistantText.verifyMatch(ext, null, { "abc" }, { null }, { null }))
        assertFalse(AssistantText.verifyMatch(ext, null, { "abcd" }, { null }, { null }))

        val sur = FieldSnapshot(FieldReadMode.Surrounding, "hello world", "hello world", false, true, beforeLen = 6, afterLen = 5)
        assertTrue(AssistantText.verifyMatch(sur, null, { null }, { "hello " }, { "world" }))
        assertFalse(AssistantText.verifyMatch(sur, null, { null }, { "hello" }, { "world" }))
        assertFalse(AssistantText.verifyMatch(sur, null, { null }, { "hello " }, { "world!" }))
    }

    @Test fun latestClipboardPrefersNewestTimestampOverPinnedFirst() {
        val items = listOf(
            CopiedText("pinned old", copiedAt = 100L, pinned = true),
            CopiedText("newest copy", copiedAt = 500L, pinned = false),
            CopiedText("middle", copiedAt = 300L, pinned = false),
        )
        assertEquals("newest copy", AssistantText.latestClipboardText(items))
        assertNull(AssistantText.latestClipboardText(emptyList()))
        assertNull(AssistantText.latestClipboardText(listOf(CopiedText("  ", copiedAt = 10L))))
        // Image entries store internal cache filenames in `text` and must never be returned as clipboard text.
        val withNewerImage = listOf(
            CopiedText("clip_1735000000_abcd.jpg", copiedAt = 900L, imagePath = "clip_1735000000_abcd.jpg", mimeType = "image/jpeg"),
            CopiedText("real text", copiedAt = 500L),
        )
        assertEquals("real text", AssistantText.latestClipboardText(withNewerImage))
        assertNull(
            AssistantText.latestClipboardText(
                listOf(CopiedText("clip_1.png", copiedAt = 100L, imagePath = "clip_1.png", mimeType = "image/png"))
            )
        )
    }

    @Test fun safeClipTextAppliesClipboardRulesAndCapsLength() {
        assertEquals("code", AssistantText.safeClipText("code", isTextMime = true, sensitive = false, secureField = false, noLearning = false))
        assertNull(AssistantText.safeClipText("secret", isTextMime = true, sensitive = true, secureField = false, noLearning = false))
        assertNull(AssistantText.safeClipText("img", isTextMime = false, sensitive = false, secureField = false, noLearning = false))
        assertNull(AssistantText.safeClipText("pw", isTextMime = true, sensitive = false, secureField = true, noLearning = false))
        assertNull(AssistantText.safeClipText("nl", isTextMime = true, sensitive = false, secureField = false, noLearning = true))
        assertNull(AssistantText.safeClipText("x".repeat(ClipboardRules.MAX_LENGTH + 1), isTextMime = true, sensitive = false, secureField = false, noLearning = false))
        assertEquals(4_000, AssistantText.safeClipText("y".repeat(5_000), isTextMime = true, sensitive = false, secureField = false, noLearning = false)?.length)
    }

    @Test fun canShowStripButtonHonorsAllGuards() {
        assertTrue(AssistantText.canShowStripButton(true, false, true, false, true, false, false, true))
        assertFalse(AssistantText.canShowStripButton(false, false, true, false, true, false, false, true))
        assertFalse(AssistantText.canShowStripButton(true, true, true, false, true, false, false, true))
        assertFalse(AssistantText.canShowStripButton(true, false, false, false, true, false, false, true))
        assertFalse(AssistantText.canShowStripButton(true, false, true, true, true, false, false, true))
        assertFalse(AssistantText.canShowStripButton(true, false, true, false, false, false, false, true))
        assertFalse(AssistantText.canShowStripButton(true, false, true, false, true, true, false, true))
        assertFalse(AssistantText.canShowStripButton(true, false, true, false, true, false, true, true))
        assertFalse(AssistantText.canShowStripButton(true, false, true, false, true, false, false, false))
    }

    @Test fun assistantQueryTypesDeletesCapsAndSubmits() {
        var latest = ""
        var submitted: String? = null
        val q = AssistantQuery(changed = { latest = it }, submit = { submitted = it })
        q.type("م");
        q.type("ر");
        q.type("ح");
        q.type(" ");
        q.type("b");
        assertEquals("مرح b", latest)
        q.delete()
        assertEquals("مرح ", latest)
        q.delete()
        assertEquals("مرح", latest)
        q.insertText("  سطر أول\nسطر ثانٍ  ")
        assertEquals("مرح سطر أول سطر ثانٍ", latest)
        q.clear()
        assertEquals("", latest)
        q.insertText("   ")
        assertEquals("", latest)
        q.insertText("مرح")
        q.enter()
        assertEquals("مرح", submitted)

        val blank = AssistantQuery(changed = {}, submit = { submitted = "SHOULD_NOT" })
        blank.type("   ")
        blank.enter()
        assertEquals("مرح", submitted)

        val capped = AssistantQuery(changed = {}, submit = { submitted = "CAPPED" })
        capped.type("a".repeat(700))
        assertEquals(AssistantQuery.MAX, capped.text.length)
        capped.type("\n")
        assertEquals("CAPPED", submitted)
    }

    @Test fun resolveClipboardTextPrefersSafePrimaryClipAndFallsBackRespectingPrivacy() {
        val history = listOf(CopiedText("from history", copiedAt = 500L))
        assertEquals(
            "live clip",
            AssistantText.resolveClipboardText(
                primaryText = "live clip", primaryIsText = true, primarySensitive = false,
                historyEnabled = true, historyItems = { history }, secureField = false, noLearning = false,
            ),
        )
        assertEquals(
            "from history",
            AssistantText.resolveClipboardText(
                primaryText = null, primaryIsText = false, primarySensitive = false,
                historyEnabled = true, historyItems = { history }, secureField = false, noLearning = false,
            ),
        )
        assertNull(
            AssistantText.resolveClipboardText(
                primaryText = "secret", primaryIsText = true, primarySensitive = true,
                historyEnabled = true, historyItems = { history }, secureField = false, noLearning = false,
            ),
        )
        assertNull(
            AssistantText.resolveClipboardText(
                primaryText = "live clip", primaryIsText = true, primarySensitive = false,
                historyEnabled = true, historyItems = { history }, secureField = true, noLearning = false,
            ),
        )
        assertNull(
            AssistantText.resolveClipboardText(
                primaryText = "live clip", primaryIsText = true, primarySensitive = false,
                historyEnabled = true, historyItems = { history }, secureField = false, noLearning = true,
            ),
        )
    }

    @Test fun keyboardEngineRoutesKeysToAssistantQueryWithoutTouchingField() {
        val target = TestTarget()
        var submitted: String? = null
        val q = AssistantQuery(changed = {}, submit = { submitted = it })
        val engine = KeyboardEngine(
            target = target,
            feedback = preferences(),
            layoutLanguage = { Spoken.English },
            typingLanguage = { "en" },
            loadDecoder = { lang -> SpatialDecoder(TypingModel.file(File("src/main/assets/typing/$lang.hextm"), lang)) },
        )
        val info = EditorInfo().apply { inputType = android.text.InputType.TYPE_CLASS_TEXT }
        engine.startInput(info)
        engine.configureTyping()
        engine.askAssistant(q)
        assertFalse(engine.swipes)

        val grid = KeyGrid(mapOf('a' to KeyPoint(10.0, 10.0)), 40.0, 56.0)
        engine.letter("a", 10.0, 10.0, grid)
        engine.type("1")
        engine.space()
        engine.quote('\'')
        engine.delete()
        engine.enter()
        assertEquals("a1 ", q.text)
        assertEquals("a1", submitted)
        assertEquals("", target.committed)

        engine.askAssistant(null)
        assertTrue(engine.swipes)
        engine.type("x")
        assertEquals("x", target.committed)
    }

    @Test fun buildArabicPredictorReceivesLearnedDisplaySpellings() {
        val learned = ly.anoma.hex.typing.ArabicLearnedStore.Data(
            words = mapOf("اوركسترا" to 3),
            bigrams = emptyMap(),
            displays = mapOf("اوركسترا" to "أوركسترا"),
        )
        val predictor = buildArabicPredictor(
            base = emptyList(),
            phrases = emptyList(),
            dialects = emptyList(),
            imported = emptyList(),
            personal = emptyList(),
            learned = learned,
        )
        assertEquals("أوركسترا", predictor.completions("او", limit = 3).first())
        // Without the display map the normalized spelling is shown; passing learned.displays is required for the rich spelling.
        val withoutDisplays = buildArabicPredictor(
            base = emptyList(), phrases = emptyList(), dialects = emptyList(), imported = emptyList(),
            personal = emptyList(), learned = learned.copy(displays = emptyMap()),
        )
        assertEquals("اوركسترا", withoutDisplays.completions("او", limit = 3).first())
        // Practice/incognito gating helper used by HexKeyboard.
        assertFalse(allowAiForField(secure = false, learnsTyping = false))
        assertFalse(allowAiForField(secure = true, learnsTyping = true))
        assertTrue(allowAiForField(secure = false, learnsTyping = true))
    }

    private fun preferences(): TypingPreferences = TypingPreferences(FakePrefs())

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

    private class TestTarget : KeyboardTextTarget {
        var committed = ""
        override val connected = true
        override fun before(length: Int): String? = committed.takeLast(length)
        override fun after(length: Int): String? = ""
        override fun selected(): String? = null
        override fun capsMode(mask: Int): Int = 0
        override fun commit(text: String): Boolean { committed += text; return true }
        override fun deleteBefore(length: Int): Boolean { committed = committed.dropLast(length); return true }
        override fun deleteCodePointsBefore(count: Int): Boolean = deleteBefore(count)
        override fun beginBatch() {}
        override fun endBatch() {}
        override fun setSelection(start: Int, end: Int): Boolean = true
        override fun performEditorAction(id: Int): Boolean = true
        override fun defaultEditorAction(): Boolean = true
        override fun sendKey(code: Int) {}
    }
}
