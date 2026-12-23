package ly.anoma.hex.speech

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import ly.anoma.hex.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** One chat-completions model from OpenCode's model list. */
internal data class AiModel(val id: String, val name: String)

/** Options captured when a dictation starts: polish through OpenCode with these. */
internal data class AiOptions(
    val apiKey: String,
    val baseUrl: String,
    val modelsUrl: String,
    val model: String,
    val instruction: String,
    val sessionId: String,
)

/** Labs › OpenCode AI preferences. The API key is encrypted with an Android Keystore AES/GCM key. */
internal class AiPreferences(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("ai", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(value) { prefs.edit().putBoolean("enabled", value).apply() }

    var useGo: Boolean
        get() = prefs.getBoolean("useGo", false)
        set(value) { prefs.edit().putBoolean("useGo", value).apply() }

    var model: String
        get() = prefs.getString("model", null).orEmpty()
        set(value) { prefs.edit().putString("model", value.trim()).apply() }

    var instruction: String
        get() = prefs.getString("instruction", null).orEmpty()
        set(value) { prefs.edit().putString("instruction", value).apply() }

    val baseUrl: String get() = if (useGo) GO_BASE_URL else BASE_URL
    val modelsUrl: String get() = if (useGo) GO_MODELS_URL else MODELS_URL
    val hasKey: Boolean get() = !prefs.getString("apiKey", null).isNullOrBlank()

    /** Encrypts and stores the key; false when the Keystore could not encrypt it. */
    fun saveKey(value: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return false
        val stored = SecretStore.encrypt(trimmed) ?: return false
        return prefs.edit().putString("apiKey", stored).commit()
    }

    fun clearKey() { prefs.edit().remove("apiKey").apply() }

    private val sessionId: String
        get() = prefs.getString("sessionId", null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString("sessionId", it).apply()
        }

    /** Options for a polish request; null unless the key is readable. Model may be blank for model fetching. */
    fun requestOptions(): AiOptions? {
        val key = prefs.getString("apiKey", null)?.let { SecretStore.decrypt(it) }?.takeIf { it.isNotBlank() } ?: return null
        return AiOptions(key, baseUrl, modelsUrl, model.trim(), instruction.trim(), sessionId)
    }

    /** Options for a dictation: null when the lab is off, key missing/unreadable, or no model selected. */
    fun polishOptions(): AiOptions? = if (!enabled) null else requestOptions()?.takeIf { it.model.isNotBlank() }

    companion object {
        const val BASE_URL = "https://opencode.ai/inference/openai/v1"
        const val GO_BASE_URL = "https://opencode.ai/inference/go/openai/v1"
        const val MODELS_URL = "https://opencode.ai/inference/v1/models"
        const val GO_MODELS_URL = "https://opencode.ai/inference/go/v1/models"
    }
}

/** AES/GCM key stored in Android Keystore; only the encrypted blob lives in SharedPreferences. */
private object SecretStore {
    private const val KEYSTORE = "AndroidKeyStore"
    private const val ALIAS = "hex_ar_open_code_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    fun encrypt(plain: String): String? = runCatching {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val body = Base64.encodeToString(cipher.doFinal(plain.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        "$iv:$body"
    }.onFailure { Log.w("HexOpenCode", "key encrypt failed: ${it.javaClass.simpleName}") }.getOrNull()

    fun decrypt(stored: String): String? = runCatching {
        val parts = stored.split(":", limit = 2)
        if (parts.size != 2) null else {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)))
            String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8)
        }
    }.onFailure { Log.w("HexOpenCode", "key decrypt failed: ${it.javaClass.simpleName}") }.getOrNull()
}

/** Minimal HTTPS client for OpenCode's OpenAI-compatible chat-completions inference API. */
internal object OpenCodeClient {
    private const val TAG = "HexOpenCode"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 25_000

    /** Returns the polished text, or [text] unchanged when anything fails (offline, bad key, timeout, bad JSON). */
    fun polish(text: String, ai: AiOptions, language: String): String {
        if (text.isBlank()) return text
        return try {
            val messages = JSONArray()
                .put(JSONObject().put("role", "system").put("content", systemPrompt(language, ai.instruction)))
                .put(JSONObject().put("role", "user").put("content", text))
            val body = JSONObject().put("model", ai.model).put("messages", messages).put("stream", false)
            val raw = request("${ai.baseUrl}/chat/completions", "POST", ai, body.toString()) ?: return text
            parseChatContent(raw)?.takeIf { it.isNotBlank() } ?: text
        } catch (e: Exception) {
            Log.w(TAG, "polish failed: ${e.javaClass.simpleName}")
            text
        }
    }

    /** Fetches chat-completions models for the selected OpenCode endpoint. */
    fun fetchModels(ai: AiOptions): Result<List<AiModel>> = runCatching {
        val raw = request(ai.modelsUrl, "GET", ai, null) ?: throw IOException("OpenCode request failed")
        val data = JSONObject(raw).optJSONArray("data") ?: throw IOException("OpenCode models missing")
        val out = ArrayList<AiModel>()
        for (i in 0 until data.length()) {
            val obj = data.optJSONObject(i) ?: continue
            val id = obj.optString("id").trim()
            if (id.isEmpty()) continue
            val api = obj.optJSONObject("api")
            val recommended = obj.optString("recommended_api")
            val chat = recommended == "chat-completions" || (api != null && api.has("chat-completions"))
            if (!chat) continue
            val name = obj.optString("name").trim().ifEmpty { id }
            out.add(AiModel(id, name))
        }
        out.sortedWith(compareBy({ it.name.lowercase() }, { it.id }))
    }

    private fun systemPrompt(language: String, instruction: String): String {
        val target = if (language.substringBefore('-').substringBefore('_').lowercase() == "ar") "Arabic" else "English"
        val base = "You are a dictation post-processor. Rewrite the user's transcript in $target. " +
            "Fix punctuation, capitalization (in English), speech-recognition errors, filler words and repetitions. " +
            "Keep the original meaning, tone, names and technical terms. Return only the final text with no explanations, quotes or markdown."
        return if (instruction.isBlank()) base else "$base Additional instruction: $instruction"
    }

    private fun parseChatContent(raw: String): String? {
        val choices = JSONObject(raw).optJSONArray("choices") ?: return null
        val first = choices.optJSONObject(0) ?: return null
        return when (val content = first.optJSONObject("message")?.opt("content")) {
            is String -> content.trim()
            is JSONArray -> buildString {
                for (i in 0 until content.length()) {
                    val part = content.optJSONObject(i) ?: continue
                    val text = part.optString("text").ifEmpty { part.optString("content") }
                    if (text.isNotEmpty()) append(text)
                }
            }.trim()
            else -> first.optString("text").trim().takeIf { it.isNotEmpty() }
        }
    }

    private fun request(url: String, method: String, ai: AiOptions, body: String?): String? {
        var connection: HttpURLConnection? = null
        try {
            connection = URL(url).openConnection() as HttpURLConnection
            connection.requestMethod = method
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.setRequestProperty("Authorization", "Bearer ${ai.apiKey}")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "HexAR-Android/${BuildConfig.VERSION_NAME}")
            connection.setRequestProperty("x-opencode-session", ai.sessionId)
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                Log.w(TAG, "HTTP $code: ${response.take(180)}")
                return null
            }
            return response
        } catch (e: Exception) {
            Log.w(TAG, "request failed: ${e.javaClass.simpleName}")
            return null
        } finally {
            connection?.disconnect()
        }
    }
}
