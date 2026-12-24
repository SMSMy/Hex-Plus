package ly.anoma.hex.speech

import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiExamplesTest {
    @Test fun addIgnoresNonLearnStyleTools() {
        val existing = listOf(AiExample("fix", "helo", "hello"))
        for (id in listOf("translate", "tashkeel", "summarize", "explain")) {
            val tool = AiToolCatalog.byId(id)!!
            assertFalse(tool.learnStyle)
            assertEquals(existing, AiExamples.add(existing, tool, "input", "output"))
            assertEquals(emptyList<AiExample>(), AiExamples.forTool(listOf(AiExample(id, "in", "out")), tool))
        }
    }

    @Test fun addCapsTotalTwelveAndCharsAt240AndDeduplicates() {
        val fix = AiToolCatalog.byId("fix")!!
        var list = emptyList<AiExample>()
        for (i in 1..14) list = AiExamples.add(list, fix, "in$i".padEnd(300, 'x'), "out$i".padEnd(300, 'y'))
        assertEquals(AiExamples.MAX_TOTAL, list.size)
        assertEquals("in3".padEnd(240, 'x'), list.first().input)
        assertEquals(240, list.first().output.length)
        // Duplicate moves to newest without growing.
        val dup = AiExamples.add(list, fix, list.last().input, list.last().output)
        assertEquals(AiExamples.MAX_TOTAL, dup.size)
        assertEquals(list.last(), dup.last())
    }

    @Test fun forToolReturnsLastThreeAndRoundTripsThroughJson() {
        val fix = AiToolCatalog.byId("fix")!!
        val rephrase = AiToolCatalog.byId("rephrase")!!
        var list = emptyList<AiExample>()
        for (i in 1..5) list = AiExamples.add(list, fix, "a$i", "b$i")
        list = AiExamples.add(list, rephrase, "r1", "r2")
        val kept = AiExamples.forTool(list, fix)
        assertEquals(listOf("a3", "a4", "a5"), kept.map { it.input })
        val decoded = AiExamples.decode(AiExamples.encode(list))
        assertEquals(list, decoded)
        assertEquals(emptyList<AiExample>(), AiExamples.decode("not json"))
        assertEquals(emptyList<AiExample>(), AiExamples.decode(null))
    }

    @Test fun asyncFileStoreCoalescesWritesAndOrdersDeleteAfterWrite() {
        val dir = Files.createTempDirectory("hex-ai-store").toFile()
        try {
            val file = File(dir, "ai-examples.json")
            val started = CountDownLatch(1)
            val release = CountDownLatch(1)
            val done = CountDownLatch(1)
            val executor = Executors.newSingleThreadExecutor { Thread(it, "test-ai-store").apply { isDaemon = true } }
            val written = ArrayList<Int>()
            val store = AiAsyncFileStore<Int>(
                executor = executor,
                write = { f, value ->
                    if (value == 1) { started.countDown(); release.await(2, TimeUnit.SECONDS) }
                    written += value
                    f.writeText(value.toString())
                },
                remove = { f -> f.delete(); done.countDown() },
            )
            store.save(file, 1)
            assertTrue(started.await(2, TimeUnit.SECONDS))
            // Queue writes 2, 3 then delete while 1 is running: pending actions coalesce so only the latest runs.
            store.save(file, 2)
            store.save(file, 3)
            store.delete(file)
            release.countDown()
            assertTrue(done.await(2, TimeUnit.SECONDS))
            executor.shutdown()
            assertTrue(executor.awaitTermination(2, TimeUnit.SECONDS))
            assertEquals(listOf(1), written)
            assertFalse(file.exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
