package ly.anoma.hex.speech

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import ly.anoma.hex.words.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class OpenCodeClientTest {
    private val logs = CopyOnWriteArrayList<String>()
    private val previousSink = aiDiagSink
    private val ai = AiOptions(
        apiKey = "oc_sk_SECRET_999",
        baseUrl = "http://127.0.0.1:1",
        modelsUrl = "http://127.0.0.1:1/models",
        model = "deepseek-v4.1-flash",
        instruction = "",
        sessionId = "sess-1",
    )

    @Before
    fun captureLogs() {
        logs.clear()
        OpenCodeClient.resetWarmState()
        aiDiagSink = { logs.add(it) }
    }

    @After
    fun restoreLogs() {
        aiDiagSink = previousSink
    }

    private class TestServer(handler: (String, Map<String, String>, String) -> Pair<Int, String>) : AutoCloseable {
        private val socket = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
        private val pool = Executors.newCachedThreadPool { Thread(it, "test-http").apply { isDaemon = true } }
        @Volatile private var running = true
        val requests = CopyOnWriteArrayList<String>()
        val count = AtomicInteger(0)
        val url = "http://127.0.0.1:${socket.localPort}"

        init {
            pool.execute {
                while (running) {
                    val client = try { socket.accept() } catch (_: Exception) { break }
                    pool.execute { serve(client, handler) }
                }
            }
        }

        private fun serve(client: Socket, handler: (String, Map<String, String>, String) -> Pair<Int, String>) {
            client.use { s ->
                s.soTimeout = 5_000
                val input = BufferedInputStream(s.getInputStream())
                val output = s.getOutputStream()
                while (running && !s.isClosed) {
                    val requestLine = readLine(input) ?: break
                    val parts = requestLine.split(' ')
                    if (parts.size < 2) break
                    val headers = LinkedHashMap<String, String>()
                    while (true) {
                        val line = readLine(input) ?: break
                        if (line.isEmpty()) break
                        val idx = line.indexOf(':')
                        if (idx > 0) headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                    }
                    val length = headers["content-length"]?.toIntOrNull() ?: 0
                    val body = if (length > 0) {
                        val buf = ByteArray(length)
                        var read = 0
                        while (read < length) {
                            val n = input.read(buf, read, length - read)
                            if (n < 0) break
                            read += n
                        }
                        String(buf, 0, read, Charsets.UTF_8)
                    } else ""
                    count.incrementAndGet()
                    requests += parts[0]
                    val (code, response) = handler(requestLine, headers, body)
                    val bytes = response.toByteArray(Charsets.UTF_8)
                    val isHead = parts[0] == "HEAD"
                    val head = "HTTP/1.1 $code OK\r\n" +
                        "Content-Type: application/json; charset=utf-8\r\n" +
                        "Content-Length: ${bytes.size}\r\n" +
                        "Connection: keep-alive\r\n\r\n"
                    output.write(head.toByteArray(Charsets.US_ASCII))
                    if (!isHead) output.write(bytes)
                    output.flush()
                }
            }
        }

        private fun readLine(input: BufferedInputStream): String? {
            val out = ByteArrayOutputStream()
            while (true) {
                val b = input.read()
                if (b < 0) return if (out.size() == 0) null else out.toString(Charsets.UTF_8.name())
                if (b == '\n'.code) return out.toString(Charsets.UTF_8.name()).trimEnd('\r')
                out.write(b)
            }
        }

        override fun close() {
            running = false
            runCatching { socket.close() }
            pool.shutdownNow()
        }
    }

    private fun replyJson(content: String, tokensIn: Int = 12, tokensOut: Int = 7): String =
        """{"choices":[{"message":{"role":"assistant","content":${AiJson.encode(Json.Str(content))}}}],"usage":{"prompt_tokens":$tokensIn,"completion_tokens":$tokensOut}}"""

    @Test fun completeSendsNoReasoningEffortFallbackAndExtractsUsageAndCleanReply() {
        TestServer { _, headers, body ->
            if (body.contains("\"reasoning_effort\":\"none\"")) {
                400 to """{"error":{"type":"invalid_request_error","message":"reasoning_effort unsupported"}}"""
            } else {
                200 to replyJson("\"Hello from OpenCode.\"", 21, 9)
            }
        }.use { server ->
            val opts = ai.copy(baseUrl = server.url)
            val result = OpenCodeClient.complete(opts, "sys", "PRIVATE_USER_TEXT")
            assertTrue(result is AiCallResult.Success)
            val ok = result as AiCallResult.Success
            assertEquals("Hello from OpenCode.", ok.text)
            assertEquals(21L, ok.tokensIn)
            assertEquals(9L, ok.tokensOut)
            assertEquals(2, server.count.get())
            assertEquals(2, server.requests.count { it == "POST" })
            // Ensure secret / input / raw body never appear in logs.
            assertTrue(logs.none { it.contains("oc_sk_SECRET_999") || it.contains("PRIVATE_USER_TEXT") || it.contains("unsupported") })
        }
    }

    @Test fun logsNeverLeakApiKeyUserTextOrRawBodyOnErrors() {
        TestServer { _, _, _ ->
            401 to """{"error":{"type":"invalid_api_key","code":"oc_sk_SECRET_999","message":"PRIVATE_USER_TEXT raw secret body"}}"""
        }.use { server ->
            val opts = ai.copy(baseUrl = server.url)
            val result = OpenCodeClient.complete(opts, "sys", "PRIVATE_USER_TEXT")
            assertTrue(result is AiCallResult.Failure)
            assertEquals(AiErrorKind.Auth, (result as AiCallResult.Failure).kind)
            assertEquals(401, result.httpCode)
            val joined = logs.joinToString("\n")
            assertFalse(joined.contains("oc_sk_SECRET_999"))
            assertFalse(joined.contains("PRIVATE_USER_TEXT"))
            assertFalse(joined.contains("raw secret body"))
            assertTrue(joined.contains("HTTP 401 (invalid_api_key)"))
        }
    }

    @Test fun controlledRetryOn5xxRespectsRetryBusyFlagAndNeverRetries429Or401() {
        val calls = AtomicInteger(0)
        TestServer { _, _, _ ->
            if (calls.incrementAndGet() == 1) 503 to """{"error":{"type":"overloaded"}}"""
            else 200 to replyJson("Recovered")
        }.use { server ->
            val opts = ai.copy(baseUrl = server.url)
            val result = OpenCodeClient.complete(opts, "sys", "hi", retryDelayMs = 10L, maxTotalMs = 5_000L)
            assertTrue(result is AiCallResult.Success)
            assertEquals("Recovered", (result as AiCallResult.Success).text)
            assertEquals(2, server.count.get())
        }

        val alwaysBusy = AtomicInteger(0)
        TestServer { _, _, _ ->
            alwaysBusy.incrementAndGet()
            503 to """{"error":{"type":"overloaded"}}"""
        }.use { server ->
            val opts = ai.copy(baseUrl = server.url)
            val result = OpenCodeClient.complete(opts, "sys", "hi", retryDelayMs = 10L, maxTotalMs = 5_000L)
            assertTrue(result is AiCallResult.Failure)
            assertEquals(AiErrorKind.ServerBusy, (result as AiCallResult.Failure).kind)
            assertEquals(2, server.count.get())
        }

        val noRetry = AtomicInteger(0)
        TestServer { _, _, _ ->
            noRetry.incrementAndGet()
            503 to """{"error":{"type":"overloaded"}}"""
        }.use { server ->
            val opts = ai.copy(baseUrl = server.url)
            val result = OpenCodeClient.complete(opts, "sys", "hi", retryBusy = false, retryDelayMs = 10L)
            assertTrue(result is AiCallResult.Failure)
            assertEquals(AiErrorKind.ServerBusy, (result as AiCallResult.Failure).kind)
            assertEquals(1, server.count.get())
        }

        val rateLimited = AtomicInteger(0)
        TestServer { _, _, _ ->
            rateLimited.incrementAndGet()
            429 to """{"error":{"type":"rate_limit"}}"""
        }.use { server ->
            val opts = ai.copy(baseUrl = server.url)
            val result = OpenCodeClient.complete(opts, "sys", "hi", retryDelayMs = 10L, maxTotalMs = 5_000L)
            assertTrue(result is AiCallResult.Failure)
            assertEquals(AiErrorKind.RateLimit, (result as AiCallResult.Failure).kind)
            assertEquals(1, server.count.get())
        }
    }

    @Test fun cancelTokenIsolatesConcurrentRequests() {
        val slowEntered = CountDownLatch(1)
        val releaseSlow = CountDownLatch(1)
        TestServer { _, _, body ->
            if (body.contains("SLOW_REQUEST")) {
                slowEntered.countDown()
                releaseSlow.await(4, TimeUnit.SECONDS)
                200 to replyJson("slow")
            } else {
                200 to replyJson("fast")
            }
        }.use { server ->
            val opts = ai.copy(baseUrl = server.url)
            val slowToken = CancelToken()
            val pool = Executors.newFixedThreadPool(2)
            try {
                val slowFuture = pool.submit<AiCallResult> {
                    OpenCodeClient.complete(opts, "sys", "SLOW_REQUEST", slowToken, retryBusy = false)
                }
                assertTrue(slowEntered.await(2, TimeUnit.SECONDS))
                val fast = OpenCodeClient.complete(opts, "sys", "FAST_REQUEST", CancelToken(), retryBusy = false)
                assertTrue(fast is AiCallResult.Success)
                assertEquals("fast", (fast as AiCallResult.Success).text)
                slowToken.cancel()
                val slow = slowFuture.get(2, TimeUnit.SECONDS)
                assertTrue(slow is AiCallResult.Failure)
                assertEquals(AiErrorKind.Cancelled, (slow as AiCallResult.Failure).kind)
            } finally {
                releaseSlow.countDown()
                pool.shutdownNow()
            }
        }
    }

    @Test fun cancelDuringRetryBackoffReturnsImmediatelyWithoutSecondRequest() {
        val firstHit = CountDownLatch(1)
        TestServer { _, _, _ ->
            firstHit.countDown()
            503 to """{"error":{"type":"overloaded"}}"""
        }.use { server ->
            val opts = ai.copy(baseUrl = server.url)
            val token = CancelToken()
            val pool = Executors.newSingleThreadExecutor()
            try {
                val future = pool.submit<AiCallResult> {
                    OpenCodeClient.complete(opts, "sys", "hi", token, retryBusy = true, retryDelayMs = 5_000L, maxTotalMs = 20_000L)
                }
                assertTrue(firstHit.await(2, TimeUnit.SECONDS))
                Thread.sleep(60)
                val cancelAt = System.nanoTime()
                token.cancel()
                val result = future.get(2, TimeUnit.SECONDS)
                val elapsedMs = (System.nanoTime() - cancelAt) / 1_000_000L
                assertTrue(result is AiCallResult.Failure)
                assertEquals(AiErrorKind.Cancelled, (result as AiCallResult.Failure).kind)
                assertTrue("Cancelled retry took ${elapsedMs}ms", elapsedMs < 1_000L)
                assertEquals(1, server.count.get())
            } finally {
                pool.shutdownNow()
            }
        }
    }

    @Test fun polishBackwardCompatibilityAndFetchModels() {
        TestServer { line, _, _ ->
            when {
                line.startsWith("GET") -> 200 to
                    """{"data":[{"id":"z-model","name":"Z","api":{"chat-completions":{}}},{"id":"a-model","recommended_api":"chat-completions"},{"id":"embed","name":"Embed"}]}"""
                else -> 200 to replyJson("Polished transcript")
            }
        }.use { server ->
            val opts = ai.copy(baseUrl = server.url, modelsUrl = "${server.url}/models")
            assertEquals("Polished transcript", OpenCodeClient.polish("raw text", opts, "ar"))
            val models = OpenCodeClient.fetchModels(opts).getOrThrow()
            assertEquals(listOf("a-model", "z-model"), models.map { it.id })

            // Failure keeps original text unchanged and logs nothing sensitive.
            val deadOpts = ai.copy(baseUrl = "http://127.0.0.1:1")
            assertEquals("original", OpenCodeClient.polish("original", deadOpts, "en"))
            assertTrue(logs.none { it.contains("oc_sk_SECRET_999") || it.contains("original") })
        }
    }

    @Test fun warmSendsHeadWithoutAuthEnforces30sCooldownAndSkipsAfterRecentSuccess() {
        val sawAuth = CopyOnWriteArrayList<String>()
        TestServer { line, headers, _ ->
            if (line.startsWith("HEAD")) {
                headers["authorization"]?.let { sawAuth.add(it) }
                200 to ""
            } else {
                200 to replyJson("ok")
            }
        }.use { server ->
            val opts = ai.copy(baseUrl = server.url, modelsUrl = "${server.url}/models")
            assertTrue(OpenCodeClient.warm(opts, now = 100_000L))
            assertEquals(1, server.count.get())
            assertTrue("HEAD warm-up must not send API key", sawAuth.isEmpty())

            // Within 30s cooldown: skipped with no request.
            assertFalse(OpenCodeClient.warm(opts, now = 110_000L))
            assertEquals(1, server.count.get())

            // After 30s cooldown: warm sends again.
            assertTrue(OpenCodeClient.warm(opts, now = 130_000L))
            assertEquals(2, server.count.get())

            // A recent successful completion also satisfies the 30s cooldown for warm-up.
            val done = OpenCodeClient.complete(opts, "sys", "hi", retryBusy = false)
            assertTrue(done is AiCallResult.Success)
            val countAfterComplete = server.count.get()
            val nowAfterComplete = System.nanoTime() / 1_000_000L
            assertFalse(OpenCodeClient.warm(opts, now = nowAfterComplete))
            assertEquals(countAfterComplete, server.count.get())
        }
    }

    @Test fun warmRespectsCancelTokenAndLogsNoSecrets() {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        TestServer { line, _, _ ->
            if (line.startsWith("HEAD")) {
                started.countDown()
                release.await(4, TimeUnit.SECONDS)
                200 to ""
            } else {
                200 to replyJson("ok")
            }
        }.use { server ->
            val opts = ai.copy(baseUrl = server.url, modelsUrl = "${server.url}/models")
            val preCancelled = CancelToken().apply { cancel() }
            assertFalse(OpenCodeClient.warm(opts, preCancelled))
            assertEquals(0, server.count.get())

            val token = CancelToken()
            val pool = Executors.newSingleThreadExecutor()
            try {
                val future = pool.submit<Boolean> { OpenCodeClient.warm(opts, token) }
                assertTrue(started.await(2, TimeUnit.SECONDS))
                token.cancel()
                val result = future.get(2, TimeUnit.SECONDS)
                assertFalse(result)
                assertTrue(logs.none { it.contains("oc_sk_SECRET_999") })
            } finally {
                release.countDown()
                pool.shutdownNow()
            }
        }
    }
}
