package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UndoDeleteTest {
    @Test fun recordsAndRestoresWithinTtlAndExpiresAfter() {
        val state = UndoDeleteState()
        state.record("hello", now = 1_000L, secure = false)
        assertEquals("hello", state.current(1_000L))
        assertEquals("hello", state.current(1_000L + UndoDeleteState.TTL_MS))
        assertNull(state.current(1_000L + UndoDeleteState.TTL_MS + 1))
    }

    @Test fun ignoresSecureFieldsAndCoalescesHeldWordDeletes() {
        val state = UndoDeleteState()
        state.record("secret", now = 100L, secure = true)
        assertNull(state.current(100L))

        state.recordHeldWord("world", now = 100L, secure = false)
        state.recordHeldWord("hello ", now = 300L, secure = false)
        assertEquals("hello world", state.current(300L))

        // Separate burst resets the saved text.
        state.recordHeldWord("again", now = 2_000L, secure = false)
        assertEquals("again", state.current(2_000L))
    }
}
