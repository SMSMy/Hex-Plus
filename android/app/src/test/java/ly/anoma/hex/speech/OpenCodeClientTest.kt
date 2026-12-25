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

    @Test fun responseSizeCapRejectsOversizedBodyWithoutLoggingIt() {
        val bigPayload = "x".repeat(OpenCodeClient.MAX_RESPONSE_BYTES + 1024)
        TestServer { _, _, _ ->
            200 to bigPayload
        }.use { server ->
            val opts = ai.copy(baseUrl = server.url)
            val result = OpenCodeClient.complete(opts, "sys", "hi", retryBusy = false)
            assertTrue(result is AiCallResult.Failure)
            assertEquals(AiErrorKind.Network, (result as AiCallResult.Failure).kind)
            assertTrue(logs.none { it.contains("xxxxx") })
        }
    }

    @Test fun responseSizeCapEnforcedDuringStreamingWithoutContentLength() {
        val streamSocket = java.net.ServerSocket(0, 10, java.net.InetAddress.getLoopbackAddress())
        val executor = Executors.newSingleThreadExecutor()
        try {
            executor.execute {
                runCatching {
                    streamSocket.accept().use { s ->
                        s.soTimeout = 5_000
                        val input = BufferedInputStream(s.getInputStream())
                        // Drain request headers and body so client cleanly reads the response.
                        var contentLen = 0
                        while (true) {
                            val line = readHttpLine(input) ?: break
                            if (line.isEmpty()) break
                            if (line.lowercase().startsWith("content-length:")) {
                                contentLen = line.substringAfter(':').trim().toIntOrNull() ?: 0
                            }
                        }
                        if (contentLen > 0) input.readNBytes(contentLen)
                        val out = s.getOutputStream()
                        out.write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
                        val chunk = ByteArray(16_384) { 'a'.code.toByte() }
                        var sent = 0
                        while (sent < OpenCodeClient.MAX_RESPONSE_BYTES + 65_536) {
                            out.write(chunk)
                            sent += chunk.size
                        }
                        out.flush()
                    }
                }
            }
            val opts = ai.copy(baseUrl = "http://127.0.0.1:${streamSocket.localPort}")
            val result = OpenCodeClient.complete(opts, "sys", "hi", retryBusy = false)
            assertTrue(result is AiCallResult.Failure)
            assertEquals(AiErrorKind.Network, (result as AiCallResult.Failure).kind)
            assertTrue(logs.none { it.contains("aaaaa") })
        } finally {
            runCatching { streamSocket.close() }
            executor.shutdownNow()
        }
    }

    @Test fun redirectsAreBlockedAndNeverForwardCredentialsToTarget() {
        TestServer { _, _, _ ->
            200 to replyJson("SHOULD_NOT_REACH")
        }.use { target ->
            val redirectSocket = java.net.ServerSocket(0, 10, java.net.InetAddress.getLoopbackAddress())
            val executor = Executors.newSingleThreadExecutor()
            try {
                executor.execute {
                    runCatching {
                        redirectSocket.accept().use { s ->
                            s.soTimeout = 5_000
                            val input = BufferedInputStream(s.getInputStream())
                            var contentLen = 0
                            while (true) {
                                val line = readHttpLine(input) ?: break
                                if (line.isEmpty()) break
                                if (line.lowercase().startsWith("content-length:")) {
                                    contentLen = line.substringAfter(':').trim().toIntOrNull() ?: 0
                                }
                            }
                            if (contentLen > 0) input.readNBytes(contentLen)
                            val out = s.getOutputStream()
                            val head = "HTTP/1.1 302 Found\r\n" +
                                "Location: ${target.url}/chat/completions\r\n" +
                                "Content-Length: 0\r\n" +
                                "Connection: close\r\n\r\n"
                            out.write(head.toByteArray(Charsets.US_ASCII))
                            out.flush()
                        }
                    }
                }
                val opts = ai.copy(baseUrl = "http://127.0.0.1:${redirectSocket.localPort}")
                val result = OpenCodeClient.complete(opts, "sys", "hi", retryBusy = false)
                assertTrue(result is AiCallResult.Failure)
                assertEquals(AiErrorKind.BadRequest, (result as AiCallResult.Failure).kind)
                assertEquals(302, result.httpCode)
                assertEquals(0, target.count.get())
            } finally {
                runCatching { redirectSocket.close() }
                executor.shutdownNow()
            }
        }
    }

    private fun readHttpLine(input: BufferedInputStream): String? {
        val out = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0) return if (out.size() == 0) null else out.toString(Charsets.UTF_8.name())
            if (b == '\n'.code) return out.toString(Charsets.UTF_8.name()).trimEnd('\r')
            out.write(b)
        }
    }

    @Test fun cancelTokenDisconnectsAsyncAndPreventsDoubleDisconnect() {
        val disconnectEntered = CountDownLatch(1)
        val releaseDisconnect = CountDownLatch(1)
        val disconnectCount = AtomicInteger(0)
        val conn = object : java.net.HttpURLConnection(java.net.URL("http://127.0.0.1:1")) {
            override fun connect() {}
            override fun usingProxy(): Boolean = false
            override fun disconnect() {
                disconnectCount.incrementAndGet()
                disconnectEntered.countDown()
                releaseDisconnect.await(2, TimeUnit.SECONDS)
            }
        }
        val token = CancelToken()
        assertTrue(token.attach(conn))
        val started = System.nanoTime()
        token.cancel()
        val elapsedMs = (System.nanoTime() - started) / 1_000_000L
        assertTrue("cancel() must not block caller thread (${elapsedMs}ms)", elapsedMs < 200L)
        assertFalse(token.detach(conn))
        assertTrue(disconnectEntered.await(2, TimeUnit.SECONDS))
        releaseDisconnect.countDown()
        assertEquals(1, disconnectCount.get())
    }

    @Test fun reasoningFallbackSkipsSecondRequestWhenTotalBudgetExhausted() {
        TestServer { _, _, _ ->
            Thread.sleep(150)
            400 to """{"error":{"type":"invalid_request_error"}}"""
        }.use { server ->
            val opts = ai.copy(baseUrl = server.url)
            val result = OpenCodeClient.complete(opts, "sys", "hi", retryBusy = false, maxTotalMs = 80L)
            assertTrue(result is AiCallResult.Failure)
            assertEquals(AiErrorKind.BadRequest, (result as AiCallResult.Failure).kind)
            assertEquals(1, server.count.get())
        }
    }

    @Test fun aiOptionsToStringRedactsApiKeyAndInstruction() {
        val opts = ai.copy(instruction = "PRIVATE_STYLE_NOTE")
        val printed = opts.toString()
        assertFalse(printed.contains("oc_sk_SECRET_999"))
        assertFalse(printed.contains("PRIVATE_STYLE_NOTE"))
        assertTrue(printed.contains("<redacted>"))
    }

    @Test fun legacyOpenCodeKeyAndModelMigrateOnceAndNeverLeakToOpenCodeGo() {
        val prefs = FakeAiPrefs().apply {
            edit()
                .putString("apiKey", "ENC_LEGACY_KEY")
                .putString("model", "legacy-model")
                .apply()
        }
        val aiPrefs = AiPreferences(prefs, encrypt = { "ENC_$it" }, decrypt = { it.removePrefix("ENC_") })
        assertEquals(AiProvider.OpenCode, aiPrefs.provider)
        assertTrue(aiPrefs.hasKeyFor(AiProvider.OpenCode))
        assertFalse(aiPrefs.hasKeyFor(AiProvider.OpenCodeGo))
        assertEquals("legacy-model", aiPrefs.model)
        assertFalse(prefs.contains("apiKey"))
        assertFalse(prefs.contains("model"))

        // Switch to Go: must not see OpenCode's key or model.
        aiPrefs.provider = AiProvider.OpenCodeGo
        assertFalse(aiPrefs.hasKeyFor(AiProvider.OpenCodeGo))
        assertEquals(AiProvider.OpenCodeGo.defaultModel, aiPrefs.model)

        // Save Go key & clear Go key: OpenCode's key stays untouched.
        assertTrue(aiPrefs.saveKey("GO_SECRET"))
        assertEquals("GO_SECRET", aiPrefs.requestOptions()?.apiKey)
        aiPrefs.clearKey()
        assertFalse(aiPrefs.hasKeyFor(AiProvider.OpenCodeGo))
        aiPrefs.provider = AiProvider.OpenCode
        assertEquals("LEGACY_KEY", aiPrefs.requestOptions()?.apiKey)
        assertEquals("legacy-model", aiPrefs.model)
    }

    @Test fun legacyUseGoMigratesToOpenCodeGoOnly() {
        val prefs = FakeAiPrefs().apply {
            edit()
                .putBoolean("useGo", true)
                .putString("apiKey", "ENC_GO_LEGACY")
                .putString("model", "go-legacy-model")
                .apply()
        }
        val aiPrefs = AiPreferences(prefs, encrypt = { "ENC_$it" }, decrypt = { it.removePrefix("ENC_") })
        assertEquals(AiProvider.OpenCodeGo, aiPrefs.provider)
        assertTrue(aiPrefs.hasKeyFor(AiProvider.OpenCodeGo))
        assertFalse(aiPrefs.hasKeyFor(AiProvider.OpenCode))
        assertEquals("go-legacy-model", aiPrefs.model)
    }

    @Test fun concurrentRecordUsageDoesNotDropIncrements() {
        val prefs = FakeAiPrefs()
        val aiPrefs = AiPreferences(prefs, encrypt = { it }, decrypt = { it })
        val threads = 4
        val perThread = 50
        val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(threads)
        try {
            val futures = (1..threads).map {
                pool.submit {
                    start.await()
                    repeat(perThread) { aiPrefs.recordUsage(10L, 5L, "2026-12") }
                }
            }
            start.countDown()
            futures.forEach { it.get(5, TimeUnit.SECONDS) }
            val usage = aiPrefs.usage("2026-12")
            assertEquals(threads * perThread, usage.requests)
            assertEquals((threads * perThread * 10).toLong(), usage.tokensIn)
            assertEquals((threads * perThread * 5).toLong(), usage.tokensOut)
        } finally {
            pool.shutdownNow()
        }
    }

    @Test fun separateAiPreferencesInstancesShareLocksAndRecordConcurrentUsageSafely() {
        val prefs = FakeAiPrefs()
        val a = AiPreferences(prefs, encrypt = { it }, decrypt = { it })
        val b = AiPreferences(prefs, encrypt = { it }, decrypt = { it })
        // The locks live on AiPreferences' companion, so every instance over SharedPreferences("ai") shares them.
        // Deterministic check: recordUsage must block while another thread holds AiPreferences.usageLock.
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val holder = Thread {
            synchronized(AiPreferences.usageLock) {
                entered.countDown()
                release.await(2, TimeUnit.SECONDS)
            }
        }.also { it.start() }
        val pool = Executors.newFixedThreadPool(4)
        try {
            assertTrue(entered.await(2, TimeUnit.SECONDS))
            val blocked = pool.submit {
                a.recordUsage(1L, 1L, "2026-12")
            }
            Thread.sleep(80)
            assertFalse("recordUsage must wait for the shared companion usageLock", blocked.isDone)
            release.countDown()
            blocked.get(2, TimeUnit.SECONDS)
            holder.join(2_000)

            // Concurrent usage increments across distinct AiPreferences instances sharing the same prefs.
            val start = CountDownLatch(1)
            val futures = listOf(
                pool.submit { start.await(); repeat(40) { a.recordUsage(7L, 3L, "2026-12") } },
                pool.submit { start.await(); repeat(40) { b.recordUsage(7L, 3L, "2026-12") } },
                pool.submit { start.await(); repeat(40) { a.recordUsage(2L, 1L, "2026-12") } },
                pool.submit { start.await(); repeat(40) { b.recordUsage(2L, 1L, "2026-12") } },
            )
            start.countDown()
            futures.forEach { it.get(5, TimeUnit.SECONDS) }
            val usage = a.usage("2026-12")
            assertEquals(161, usage.requests) // 1 from the blocking check + 160 concurrent increments.
            assertEquals(1L + 80L * 7 + 80L * 2, usage.tokensIn)
            assertEquals(1L + 80L * 3 + 80L * 1, usage.tokensOut)
        } finally {
            release.countDown()
            runCatching { holder.join(2_000) }
            pool.shutdownNow()
        }
    }

    @Test fun migrationLockIsSharedAcrossAiPreferencesInstances() {
        val prefs = FakeAiPrefs().apply {
            edit().putString("apiKey", "ENC_LEGACY").putString("model", "legacy-model").apply()
        }
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val holder = Thread {
            synchronized(AiPreferences.migrationLock) {
                entered.countDown()
                release.await(2, TimeUnit.SECONDS)
            }
        }.also { it.start() }
        val pool = Executors.newSingleThreadExecutor()
        try {
            assertTrue(entered.await(2, TimeUnit.SECONDS))
            val created = pool.submit<AiPreferences> {
                AiPreferences(prefs, encrypt = { "ENC_$it" }, decrypt = { it.removePrefix("ENC_") })
            }
            Thread.sleep(80)
            assertFalse("AiPreferences init must wait for the shared companion migrationLock", created.isDone)
            release.countDown()
            val ai = created.get(2, TimeUnit.SECONDS)
            holder.join(2_000)
            assertEquals(AiProvider.OpenCode, ai.provider)
            assertEquals("LEGACY", ai.requestOptions()?.apiKey)
            assertEquals("legacy-model", ai.model)
        } finally {
            release.countDown()
            runCatching { holder.join(2_000) }
            pool.shutdownNow()
        }
    }

    @Test fun aiPolishOptionsRespectAllowAiAndDisabledSwitches() {
        val prefs = FakeAiPrefs()
        val ai = AiPreferences(prefs, encrypt = { "ENC_$it" }, decrypt = { it.removePrefix("ENC_") })
        ai.enabled = true
        assertTrue(ai.saveKey("oc_sk_TEST_SECRET"))
        assertTrue(ai.polishOptions() != null)
        // When allowAi=false (password / no-learning incognito field) no AI options leak through.
        assertEquals(null, gatedPolishOptions(false) { ai.polishOptions() })
        assertEquals(null, gatedPolishOptions(aiAllowed(secure = true, learnsTyping = true)) { ai.polishOptions() })
        assertEquals(null, gatedPolishOptions(aiAllowed(secure = false, learnsTyping = false)) { ai.polishOptions() })
        assertEquals(null, gatedPolishOptions(aiAllowed(secure = true, learnsTyping = false)) { ai.polishOptions() })
        assertTrue(gatedPolishOptions(aiAllowed(secure = false, learnsTyping = true)) { ai.polishOptions() } != null)

        // SpeechPreferences.options(..., allowAi=false) must strip AI even when AI polish is enabled and configured.
        val speech = SpeechPreferences(
            context = null,
            prefs = FakeAiPrefs(),
            typing = FakeAiPrefs(),
            languagesProvider = { listOf("en") },
            aiProvider = { ai },
        )
        assertTrue(speech.options(null, allowAi = true).ai != null)
        assertEquals(null, speech.options(null, allowAi = false).ai)
        // No-learning/incognito field must never send AI polish options directly or through applied polish.
        assertEquals(null, speech.options(null, allowAi = aiAllowed(secure = false, learnsTyping = false)).ai)
        assertEquals(null, speech.options(null, allowAi = aiAllowed(secure = true, learnsTyping = true)).ai)
    }

    @Test fun polishArabicPromptPreservesDialectAndRepairsAsrWithoutWordForWord() {
        var capturedBody = ""
        TestServer { _, _, body ->
            capturedBody = body
            200 to replyJson("من الملاحظ أن العربية أصبحت سيئة جدًا في التقاطها.")
        }.use { server ->
            val opts = ai.copy(baseUrl = server.url)
            val polished = OpenCodeClient.polish("من الملاحظ أن العربية. أصبح سيئا", opts, "ar")
            assertEquals("من الملاحظ أن العربية أصبحت سيئة جدًا في التقاطها.", polished)
            val root = AiJson.parseObject(capturedBody)!!
            val messages = root.arr("messages")!!
            val system = (messages.first() as Json.Obj).str("content")!!
            assertTrue(system.contains("CRITICAL — ARABIC DIALECT DETECTION & PRESERVATION"))
            assertTrue(system.contains("speech-recognition"))
            assertTrue(system.contains("spurious mid-sentence periods"))
            assertTrue(system.contains("grammar"))
            assertFalse("Arabic prompt must not restrict polish to word-for-word transcription", system.contains("word for word"))
        }
    }

    private class FakeAiPrefs : android.content.SharedPreferences {
        private val map = HashMap<String, Any?>()
        @Synchronized override fun getAll(): MutableMap<String, *> = HashMap(map)
        @Synchronized override fun getString(key: String, defValue: String?): String? = (map[key] as? String) ?: defValue
        @Synchronized override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? = defValues
        @Synchronized override fun getInt(key: String, defValue: Int): Int = (map[key] as? Int) ?: defValue
        @Synchronized override fun getLong(key: String, defValue: Long): Long = (map[key] as? Long) ?: defValue
        @Synchronized override fun getFloat(key: String, defValue: Float): Float = (map[key] as? Float) ?: defValue
        @Synchronized override fun getBoolean(key: String, defValue: Boolean): Boolean = (map[key] as? Boolean) ?: defValue
        @Synchronized override fun contains(key: String): Boolean = map.containsKey(key)
        override fun edit(): android.content.SharedPreferences.Editor = object : android.content.SharedPreferences.Editor {
            private val changes = HashMap<String, Any?>()
            private var clear = false
            override fun putString(key: String, value: String?) = apply { changes[key] = value }
            override fun putStringSet(key: String, values: MutableSet<String>?) = this
            override fun putInt(key: String, value: Int) = apply { changes[key] = value }
            override fun putLong(key: String, value: Long) = apply { changes[key] = value }
            override fun putFloat(key: String, value: Float) = apply { changes[key] = value }
            override fun putBoolean(key: String, value: Boolean) = apply { changes[key] = value }
            override fun remove(key: String) = apply { changes[key] = null }
            override fun clear() = apply { clear = true }
            override fun commit(): Boolean { apply(); return true }
            override fun apply() {
                synchronized(this@FakeAiPrefs) {
                    if (clear) map.clear()
                    for ((k, v) in changes) if (v == null) map.remove(k) else map[k] = v
                }
            }
        }
        override fun registerOnSharedPreferenceChangeListener(l: android.content.SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(l: android.content.SharedPreferences.OnSharedPreferenceChangeListener?) {}
    }
}
