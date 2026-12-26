package ly.anoma.hex.keyboard

/** Pure JVM in-memory quick Undo Delete state: stores deleted text for 10 seconds only. Never persisted, never for
 * password/secure fields. Consecutive held word-deletes within a short burst coalesce into one entry. */
internal class UndoDeleteState(private val ttlMs: Long = TTL_MS) {
    private var text: String = ""
    private var at: Long = Long.MIN_VALUE
    private var lastDeleteAt: Long = Long.MIN_VALUE

    fun record(deleted: String?, now: Long, secure: Boolean) {
        if (secure || deleted.isNullOrEmpty()) return
        text = deleted
        at = now
        lastDeleteAt = now
    }

    /** Coalesces a word deleted while holding Delete: prepends to an active burst within [BURST_MS]. */
    fun recordHeldWord(deleted: String?, now: Long, secure: Boolean) {
        if (secure || deleted.isNullOrEmpty()) return
        val continuing = text.isNotEmpty() && now - lastDeleteAt in 0..BURST_MS
        text = if (continuing) deleted + text else deleted
        at = now
        lastDeleteAt = now
    }

    /** Returns the saved text if still within [ttlMs] of the last delete, else null. */
    fun current(now: Long): String? {
        if (text.isEmpty()) return null
        val elapsed = now - at
        if (elapsed !in 0..ttlMs) {
            clear()
            return null
        }
        return text
    }

    val hasRecord: Boolean get() = text.isNotEmpty()

    fun clear() {
        text = ""
        at = Long.MIN_VALUE
        lastDeleteAt = Long.MIN_VALUE
    }

    companion object {
        const val TTL_MS = 10_000L
        const val BURST_MS = 700L
    }
}
