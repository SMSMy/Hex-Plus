package ly.anoma.hex.keyboard

/** Rollover, as Gboard's (real two-finger touches on a Pixel 8 emulator, API 36): a key that types as
 * it lifts types at once when another key goes down while it is still held, so overlapping taps type
 * in the order the fingers went down ("a" down, "s" down, "s" up, "a" up types "as"; space, comma
 * and delete likewise). Keys that act as they go down (shift, ?123) only make the held key type.
 * Holds up to two pending lift-typing keys without committing the first when the second goes down,
 * allowing a two-finger shape gesture to cancel both cleanly with [cancel] / [clear] and zero leaked letters. */
internal class Rollover {
    private var k0: Any? = null
    private var c0: (() -> Unit)? = null
    private var k1: Any? = null
    private var c1: (() -> Unit)? = null

    /** [key] went down: the key still held types now; [typeNow] types [key] early if another goes down. */
    fun down(key: Any, typeNow: (() -> Unit)? = null) {
        if (k0 === key) { c0 = typeNow; return }
        if (k1 === key) { c1 = typeNow; return }
        if (typeNow == null) {
            flush()
            k0 = key; c0 = null
            return
        }
        if (k0 == null || c0 == null) {
            k0 = key; c0 = typeNow
            return
        }
        if (k1 == null) {
            k1 = key; c1 = typeNow
            return
        }
        // Third overlapping lift-typing key: commit the oldest and shift the queue.
        val oldest = c0
        k0 = k1; c0 = c1
        k1 = key; c1 = typeNow
        oldest?.invoke()
    }

    /** [key] lifted: true when it types now, false when a later key already made it type. */
    fun up(key: Any): Boolean {
        if (k0 === key) {
            val had1 = k1 != null
            if (had1) {
                k0 = k1; c0 = c1
                k1 = null; c1 = null
            } else {
                k0 = null; c0 = null
            }
            return true
        }
        if (k1 === key) {
            val earlier = c0
            k0 = null; c0 = null
            k1 = null; c1 = null
            earlier?.invoke()
            return true
        }
        return false
    }

    /** [key] was cancelled (touch cancel, dictation/long-action takeover, or two-finger gesture intercept):
     * removes it without committing any other pending key. Returns true if [key] was held. */
    fun cancel(key: Any): Boolean {
        if (k0 === key) {
            if (k1 != null) {
                k0 = k1; c0 = c1
                k1 = null; c1 = null
            } else {
                k0 = null; c0 = null
            }
            return true
        }
        if (k1 === key) {
            k1 = null; c1 = null
            return true
        }
        return false
    }

    /** Commits and clears any held keys before an out-of-plane action (such as a strip tap). */
    fun flush() {
        val f0 = c0; val f1 = c1
        val h0 = k0 != null; val h1 = k1 != null
        k0 = null; c0 = null
        k1 = null; c1 = null
        if (h0) f0?.invoke()
        if (h1) f1?.invoke()
    }

    fun clear() { k0 = null; c0 = null; k1 = null; c1 = null }
}
