package ly.anoma.hex.speech

import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream
import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Delete download while a transfer runs: a download asked for at once starts, and the stopped transfer, still unwinding,
 * never touches the new one's part file or state. No network: the transfers are their start, file access and end. */
class ModelStoreTest {
    private val store = ModelStore.english
    private fun part(dir: File) = File(dir, store.fileName.substringBeforeLast('.') + ".part")

    @Test fun aDownloadAskedForRightAfterADeleteStartsAndTheStoppedOneLeavesItsFileAlone() {
        val dir = createTempDirectory().toFile()
        val part = part(dir)
        val old = store.begin()
        store.owned(old) { part.writeBytes(byteArrayOf(9, 9)) }
        assertTrue(store.downloading)
        store.deleteIn(dir)
        assertFalse("a delete frees the store at once", store.downloading)
        assertFalse(part.exists())
        val new = store.begin()
        store.owned(new) { part.writeBytes(byteArrayOf(1, 2, 3)) }
        // The stopped transfer can't delete, truncate or write the new one's part file.
        assertThrows(ModelStore.Deleted::class.java) { store.owned(old) { part.delete() } }
        assertThrows(ModelStore.Deleted::class.java) { store.owned(old) { FileOutputStream(part, false).close() } }
        assertEquals(3L, part.length())
        // Its end leaves the new download's file and state alone; the new one's own end frees the store.
        assertTrue(store.endedStopped(old, dir))
        assertTrue(part.exists())
        assertTrue(store.downloading)
        assertFalse(store.endedStopped(new, dir))
        assertFalse(store.downloading)
        store.deleteIn(dir)
    }

    @Test fun aStoppedTransferWithNothingAfterItClearsWhatItWroteLast() {
        val dir = createTempDirectory().toFile()
        val part = part(dir)
        val old = store.begin()
        store.deleteIn(dir)
        part.writeBytes(byteArrayOf(1)) // a last write already under way when the delete came
        assertTrue(store.endedStopped(old, dir))
        assertFalse(part.exists())
        assertEquals(ModelStore.State.Available, store.state.value)
        assertFalse(store.downloading)
    }

    @Test fun tinyAsrGzipStoreMetadataAndHappyPathUnpack() {
        assertEquals("tinyasr", ModelStore.tinyAsrVad.fileName.substringBefore('-'))
        assertEquals(2, ModelStore.tinyAsrVad.megabytes)
        assertTrue(ModelStore.tinyAsrVad.fileName.endsWith(".onnx"))
        assertTrue(ModelStore.tinyAsrAr.wifiFirst)
        assertTrue(ModelStore.tinyAsrAr.fileName.endsWith(".tzf"))
        assertTrue(ModelStore.tinyAsrEn.fileName.endsWith(".tzf"))
        assertTrue(ModelStore.tinyAsrLid.fileName.endsWith(".bin"))

        val raw = "hello tinyasr gzip payload content".toByteArray()
        val rawSha = MessageDigest.getInstance("SHA-256").digest(raw).joinToString("") { "%02x".format(it) }
        val gzBytes = java.io.ByteArrayOutputStream().also { out ->
            GZIPOutputStream(out).use { it.write(raw) }
        }.toByteArray()
        val gzSha = MessageDigest.getInstance("SHA-256").digest(gzBytes).joinToString("") { "%02x".format(it) }

        val gzipStore = ModelStore.forGzipTest("gzip-test", raw.size.toLong(), rawSha, gzBytes.size.toLong(), gzSha, "bin")
        val dir = createTempDirectory("gzip-unpack").toFile()
        try {
            val part = File(dir, "gzip-test-$gzSha.part")
            part.writeBytes(gzBytes)
            val mine = gzipStore.begin()
            assertTrue(gzipStore.unpackGzipIn(dir, part, mine))
            assertFalse(part.exists())
            val installed = gzipStore.installedIn(dir)
            assertNotNull(installed)
            assertEquals(raw.toList(), installed!!.readBytes().toList())
            assertEquals(installed, gzipStore.verifiedIn(dir))
            gzipStore.deleteIn(dir)
            assertNull(gzipStore.installedIn(dir))
        } finally {
            gzipStore.deleteIn(dir)
            dir.deleteRecursively()
        }
    }

    @Test fun tinyAsrGzipStoreRejectsCorruptOrMismatchedHashAndCleansUp() {
        val raw = "expected bytes".toByteArray()
        val rawSha = MessageDigest.getInstance("SHA-256").digest(raw).joinToString("") { "%02x".format(it) }
        val gzBytes = java.io.ByteArrayOutputStream().also { out ->
            GZIPOutputStream(out).use { it.write(raw) }
        }.toByteArray()
        val gzSha = MessageDigest.getInstance("SHA-256").digest(gzBytes).joinToString("") { "%02x".format(it) }

        val badHashStore = ModelStore.forGzipTest(
            "gzip-bad", raw.size.toLong(), "0".repeat(64), gzBytes.size.toLong(), gzSha, "bin",
        )
        val dir = createTempDirectory("gzip-bad").toFile()
        try {
            val part = File(dir, "gzip-bad-$gzSha.part")
            part.writeBytes(gzBytes)
            val mine = badHashStore.begin()
            assertFalse(badHashStore.unpackGzipIn(dir, part, mine))
            assertNull(badHashStore.installedIn(dir))
            assertFalse(File(dir, "gzip-bad-${"0".repeat(64)}.unpacked").exists())
            badHashStore.deleteIn(dir)
        } finally {
            badHashStore.deleteIn(dir)
            dir.deleteRecursively()
        }
    }
}
