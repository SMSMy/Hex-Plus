package ly.anoma.hex.speech

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AiProviderClientTest {
    private val logs = CopyOnWriteArrayList<String>()
    private val previousSink = aiDiagSink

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

    private class TestServer(private val handler: (String, Map<String, String>, String) -> Pair<Int, String>) : AutoCloseable {
        private val socket = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
        private val pool = Executors.newCachedThreadPool { Thread(it, "test-ai-http").apply { isDaemon = true } }
        @Volatile private var running = true
        val headers = CopyOnWriteArrayList<Map<String, String>>()
        val count = AtomicInteger(0)
        val url = "http://127.0.0.1:${socket.localPort}"

        init {
            pool.execute {
                while (running) {
                    val client = try { socket.accept() } catch (_: Exception) { break }
                    pool.execute { serve(client) }
                }
            }
        }

        private fun serve(client: Socket) {
            client.use { s ->
                s.soTimeout = 5_000
                val input = BufferedInputStream(s.getInputStream())
                val output = s.getOutputStream()
                while (running && !s.isClosed) {
                    val requestLine = readLine(input) ?: break
                    val parts = requestLine.split(' ')
                    if (parts.size < 2) break
                    val hdrs = LinkedHashMap<String, String>()
                    while (true) {
                        val line = readLine(input) ?: break
                        if (line.isEmpty()) break
                        val idx = line.indexOf(':')
                        if (idx > 0) hdrs[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                    }
                    val length = hdrs["content-length"]?.toIntOrNull() ?: 0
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
                    headers += hdrs
                    val (code, response) = handler(requestLine, hdrs, body)
                    val bytes = response.toByteArray(Charsets.UTF_8)
                    val head = "HTTP/1.1 $code OK\r\n" +
                        "Content-Type: application/json; charset=utf-8\r\n" +
                        "Content-Length: ${bytes.size}\r\n" +
                        "Connection: keep-alive\r\n\r\n"
                    output.write(head.toByteArray(Charsets.US_ASCII))
                    output.write(bytes)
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

    private fun baseOptions(provider: AiProvider, server: TestServer, key: String = "SECRET_KEY_123") =
        AiOptions(
            apiKey = key,
            baseUrl = if (provider == AiProvider.Gemini) server.url else server.url,
            modelsUrl = "${server.url}/models",
            model = provider.defaultModel,
            instruction = "",
            sessionId = "sess-1",
            provider = provider,
        )

    @Test fun normalizeCustomBaseUrlRequiresHttpsAndStripsSuffixes() {
        assertEquals("https://api.example.com/v1", AiProvider.normalizeCustomBaseUrl("https://api.example.com/v1/"))
        assertEquals("https://api.example.com/v1", AiProvider.normalizeCustomBaseUrl("https://api.example.com/v1/chat/completions"))
        assertEquals("https://api.example.com", AiProvider.normalizeCustomBaseUrl("https://api.example.com/"))
        // Self-hosted HTTPS hosts are intentionally allowed.
        assertEquals("https://localhost:8443/v1", AiProvider.normalizeCustomBaseUrl("https://localhost:8443/v1/"))
        assertEquals("https://192.168.1.10:8080/v1", AiProvider.normalizeCustomBaseUrl("https://192.168.1.10:8080/v1/"))
        assertNull(AiProvider.normalizeCustomBaseUrl(""))
        assertNull(AiProvider.normalizeCustomBaseUrl("http://api.example.com/v1"))
        assertNull(AiProvider.normalizeCustomBaseUrl("https://api.example.com /v1"))
        assertNull(AiProvider.normalizeCustomBaseUrl("https://"))
        assertNull(AiProvider.normalizeCustomBaseUrl("https:///v1"))
        assertNull(AiProvider.normalizeCustomBaseUrl("https://?x=1"))
        assertNull(AiProvider.normalizeCustomBaseUrl("https://user:pass@api.example.com/v1"))
        assertNull(AiProvider.normalizeCustomBaseUrl("https://api.example.com/v1?x=1"))
        assertNull(AiProvider.normalizeCustomBaseUrl("https://api.example.com/v1#frag"))
        assertNull(AiProvider.normalizeCustomBaseUrl("https://api.example.com/v1?"))
        assertNull(AiProvider.normalizeCustomBaseUrl("https://api.example.com:99999/v1"))
        assertNull(AiProvider.normalizeCustomBaseUrl("https://api.example.com:0/v1"))
    }

    @Test fun isChatModelIdFiltersEmbeddingsAndNonChatModels() {
        assertTrue(AiProvider.isChatModelId("gpt-4o-mini"))
        assertTrue(AiProvider.isChatModelId("deepseek-chat"))
        assertTrue(AiProvider.isChatModelId("llama-3.3-70b-versatile"))
        assertFalse(AiProvider.isChatModelId("text-embedding-3-small"))
        assertFalse(AiProvider.isChatModelId("whisper-1"))
        assertFalse(AiProvider.isChatModelId("tts-1"))
        assertFalse(AiProvider.isChatModelId("dall-e-3"))
        assertFalse(AiProvider.isChatModelId(""))
    }

    @Test fun geminiUsesHeaderKeyThinkingBudgetZeroFallbackAndModelList() {
        val firstBody = CopyOnWriteArrayList<String>()
        TestServer { line, _, body ->
            if (line.startsWith("GET")) {
                200 to """{"models":[{"name":"models/gemini-2.5-flash","displayName":"Gemini 2.5 Flash","supportedGenerationMethods":["generateContent"]},{"name":"models/gemini-embedding-001","displayName":"Embed","supportedGenerationMethods":["embedContent"]}]}"""
            } else {
                firstBody += body
                if (body.contains("thinkingBudget")) {
                    400 to """{"error":{"code":400,"status":"INVALID_ARGUMENT"}}"""
                } else {
                    200 to """{"candidates":[{"content":{"parts":[{"text":"مرحباً "},{"text":"بالعالم"}]}}],"usageMetadata":{"promptTokenCount":15,"candidatesTokenCount":8}}"""
                }
            }
        }.use { server ->
            val opts = baseOptions(AiProvider.Gemini, server, key = "AIzaGEMINI_SECRET")
            val res = OpenCodeClient.complete(opts, "sys", "user text")
            assertTrue(res is AiCallResult.Success)
            val ok = res as AiCallResult.Success
            assertEquals("مرحباً بالعالم", ok.text)
            assertEquals(15L, ok.tokensIn)
            assertEquals(8L, ok.tokensOut)
            assertEquals(2, server.count.get())
            assertTrue(server.headers.all { it["x-goog-api-key"] == "AIzaGEMINI_SECRET" })
            assertTrue(server.headers.none { it.containsKey("authorization") })
            assertTrue(logs.none { it.contains("AIzaGEMINI_SECRET") || it.contains("user text") })

            val models = OpenCodeClient.fetchModels(opts).getOrThrow()
            assertEquals(listOf("gemini-2.5-flash"), models.map { it.id })
        }
    }

    @Test fun anthropicUsesApiKeyAndVersionHeadersAndParsesContentBlocks() {
        TestServer { line, _, _ ->
            if (line.startsWith("GET")) {
                200 to """{"data":[{"id":"claude-haiku-4-5","display_name":"Claude Haiku 4.5"}]}"""
            } else {
                200 to """{"content":[{"type":"text","text":"Clean reply"}],"usage":{"input_tokens":11,"output_tokens":6}}"""
            }
        }.use { server ->
            val opts = baseOptions(AiProvider.Anthropic, server, key = "sk-ant-SECRET")
            val res = OpenCodeClient.complete(opts, "sys", "hi")
            assertTrue(res is AiCallResult.Success)
            assertEquals("Clean reply", (res as AiCallResult.Success).text)
            assertEquals(11L, res.tokensIn)
            assertEquals(6L, res.tokensOut)
            assertTrue(server.headers.all { it["x-api-key"] == "sk-ant-SECRET" && it["anthropic-version"] == "2023-06-01" })
            assertTrue(logs.none { it.contains("sk-ant-SECRET") })

            val models = OpenCodeClient.fetchModels(opts).getOrThrow()
            assertEquals(listOf("claude-haiku-4-5"), models.map { it.id })
        }
    }

    @Test fun openAiCompatibleProvidersUseBearerWithoutOpenCodeSessionAndSkipWarmUp() {
        TestServer { line, _, _ ->
            if (line.startsWith("GET")) {
                200 to """{"data":[{"id":"gpt-4o-mini"},{"id":"text-embedding-3-small"}]}"""
            } else {
                200 to """{"choices":[{"message":{"content":"Hello"}}],"usage":{"prompt_tokens":4,"completion_tokens":2}}"""
            }
        }.use { server ->
            val opts = baseOptions(AiProvider.OpenAi, server, key = "sk-OPENAI_SECRET")
            assertFalse(OpenCodeClient.warm(opts))
            assertEquals(0, server.count.get())

            val res = OpenCodeClient.complete(opts, "sys", "hi")
            assertTrue(res is AiCallResult.Success)
            assertEquals("Hello", (res as AiCallResult.Success).text)
            assertTrue(server.headers.all { it["authorization"] == "Bearer sk-OPENAI_SECRET" && !it.containsKey("x-opencode-session") })

            val models = OpenCodeClient.fetchModels(opts).getOrThrow()
            assertEquals(listOf("gpt-4o-mini"), models.map { it.id })
            assertTrue(logs.none { it.contains("sk-OPENAI_SECRET") })
        }
    }

    @Test fun safeErrorTagRejectsGeminiAndAnthropicKeyPrefixes() {
        assertNull(OpenCodeClient.safeErrorTag("""{"error":{"code":"AIzaSecretKeyHere"}}"""))
        assertNull(OpenCodeClient.safeErrorTag("""{"error":{"type":"sk-ant-oat01-secret"}}"""))
        assertEquals("invalid_api_key", OpenCodeClient.safeErrorTag("""{"error":{"code":"invalid_api_key"}}"""))
    }
}
