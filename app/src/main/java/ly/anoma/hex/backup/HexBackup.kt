package ly.anoma.hex.backup

import android.content.Context
import android.content.SharedPreferences
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import ly.anoma.hex.speech.AiJson
import ly.anoma.hex.speech.WordReplacements
import ly.anoma.hex.speech.arr
import ly.anoma.hex.speech.long
import ly.anoma.hex.speech.obj
import ly.anoma.hex.speech.str
import ly.anoma.hex.typing.ArabicLearnedStore
import ly.anoma.hex.words.Json

/** Decrypted backup content (pure JVM). Strictly excludes API keys, custom URLs, clipboard history/images,
 * AI style examples, and banking app lists. */
internal data class BackupPayload(
    val createdAt: String,
    val appVersion: String,
    val buildCode: Int,
    val typing: Map<String, String>,
    val speech: Map<String, String>,
    val ai: Map<String, String>,
    val arabicLearned: ArabicLearnedStore.Data,
) {
    private fun String.unprefixedString(): String = if (startsWith("s:")) substring(2) else this

    val summary: BackupSummary
        get() = BackupSummary(
            createdAt = createdAt,
            appVersion = appVersion,
            buildCode = buildCode,
            typingCount = typing.size,
            speechCount = speech.size,
            aiCount = ai.size,
            vocabularyCount = speech["vocabularyTerms"]?.unprefixedString()?.split('\n')?.count { it.isNotBlank() } ?: 0,
            replacementsCount = speech["wordReplacements"]?.unprefixedString()?.let { raw ->
                runCatching { WordReplacements.decode(raw).size }.getOrDefault(0)
            } ?: 0,
            arabicWordsCount = arabicLearned.words.size,
            arabicBigramsCount = arabicLearned.bigrams.values.sumOf { it.size },
        )
}

internal data class BackupSummary(
    val createdAt: String,
    val appVersion: String,
    val buildCode: Int,
    val typingCount: Int,
    val speechCount: Int,
    val aiCount: Int,
    val vocabularyCount: Int,
    val replacementsCount: Int,
    val arabicWordsCount: Int,
    val arabicBigramsCount: Int,
)

internal sealed interface BackupOpenResult {
    data class Success(val payload: BackupPayload) : BackupOpenResult
    data object InvalidFormat : BackupOpenResult
    data object UnsupportedVersion : BackupOpenResult
    data object WrongPassphrase : BackupOpenResult
    data object TooLarge : BackupOpenResult
}

/** Pure-JVM encrypted `.hexbackup` codec: HXB1 + version + salt(16) + iv(12) + GZIP+AES-256-GCM. */
internal object HexBackup {
    private val MAGIC = byteArrayOf('H'.code.toByte(), 'X'.code.toByte(), 'B'.code.toByte(), '1'.code.toByte())
    private const val FORMAT_VERSION: Byte = 1
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val TAG_BITS = 128
    private const val HEADER_LEN = 4 + 1 + SALT_LEN + IV_LEN

    const val DEFAULT_ITERATIONS = 210_000
    const val MIN_PASSPHRASE_LENGTH = 6
    const val MAX_FILE_BYTES = 5 * 1024 * 1024
    const val MAX_JSON_BYTES = 10 * 1024 * 1024

    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val random = SecureRandom()

    fun generatePassphrase(): String {
        fun block(): String = buildString(4) {
            repeat(4) { append(ALPHABET[random.nextInt(ALPHABET.length)]) }
        }
        return "${block()}-${block()}-${block()}-${block()}"
    }

    fun suggestedFileName(nowMs: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date(nowMs))
        return "hex-plus-backup-$stamp.hexbackup"
    }

    fun formatIsoUtc(nowMs: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(nowMs))

    private fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val raw = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(raw, "AES")
    }

    fun seal(payload: BackupPayload, passphrase: String, iterations: Int = DEFAULT_ITERATIONS): ByteArray {
        require(passphrase.length >= MIN_PASSPHRASE_LENGTH) { "Passphrase too short" }
        require(iterations >= 1) { "Invalid iterations" }
        val json = encodePayload(payload).toByteArray(Charsets.UTF_8)
        val gz = ByteArrayOutputStream()
        GZIPOutputStream(gz).use { it.write(json) }
        val compressed = gz.toByteArray()
        val salt = ByteArray(SALT_LEN).also(random::nextBytes)
        val iv = ByteArray(IV_LEN).also(random::nextBytes)
        val header = ByteArray(4 + 1 + SALT_LEN)
        MAGIC.copyInto(header, 0)
        header[4] = FORMAT_VERSION
        salt.copyInto(header, 5)
        val key = deriveKey(passphrase, salt, iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(header)
        val ciphertext = cipher.doFinal(compressed)
        val out = ByteArrayOutputStream(header.size + IV_LEN + ciphertext.size)
        out.write(header)
        out.write(iv)
        out.write(ciphertext)
        return out.toByteArray()
    }

    fun open(bytes: ByteArray, passphrase: String, iterations: Int = DEFAULT_ITERATIONS): BackupOpenResult {
        if (passphrase.length < MIN_PASSPHRASE_LENGTH) return BackupOpenResult.WrongPassphrase
        if (bytes.size > MAX_FILE_BYTES) return BackupOpenResult.TooLarge
        if (bytes.size < HEADER_LEN + 16) return BackupOpenResult.InvalidFormat
        for (i in 0..3) if (bytes[i] != MAGIC[i]) return BackupOpenResult.InvalidFormat
        val ver = bytes[4].toInt() and 0xFF
        if (ver != FORMAT_VERSION.toInt()) return BackupOpenResult.UnsupportedVersion
        val header = bytes.copyOfRange(0, 5 + SALT_LEN)
        val salt = bytes.copyOfRange(5, 5 + SALT_LEN)
        val iv = bytes.copyOfRange(5 + SALT_LEN, HEADER_LEN)
        val ciphertext = bytes.copyOfRange(HEADER_LEN, bytes.size)
        val key = deriveKey(passphrase, salt, iterations)
        val compressed = try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(header)
            cipher.doFinal(ciphertext)
        } catch (_: Exception) {
            return BackupOpenResult.WrongPassphrase
        }
        val jsonBytes = try {
            val out = ByteArrayOutputStream()
            GZIPInputStream(ByteArrayInputStream(compressed)).use { input ->
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > MAX_JSON_BYTES) return BackupOpenResult.TooLarge
                    out.write(buf, 0, n)
                }
            }
            out.toByteArray()
        } catch (_: Exception) {
            return BackupOpenResult.InvalidFormat
        }
        val payload = decodePayload(String(jsonBytes, Charsets.UTF_8)) ?: return BackupOpenResult.InvalidFormat
        return BackupOpenResult.Success(payload)
    }

    internal fun encodePayload(payload: BackupPayload): String = AiJson.encode(
        AiJson.obj(
            "format" to AiJson.str("hex-plus-backup"),
            "createdAt" to AiJson.str(payload.createdAt),
            "appVersion" to AiJson.str(payload.appVersion),
            "buildCode" to Json.Num(payload.buildCode.toString()),
            "typing" to encodeStringMap(payload.typing),
            "speech" to encodeStringMap(payload.speech),
            "ai" to encodeStringMap(payload.ai),
            "arabicLearned" to AiJson.obj(
                "words" to encodeIntMap(payload.arabicLearned.words),
                "bigrams" to Json.Obj(LinkedHashMap<String, Json>().apply {
                    for ((k, v) in payload.arabicLearned.bigrams) put(k, encodeIntMap(v))
                }),
                "displays" to encodeStringMap(payload.arabicLearned.displays),
            ),
        )
    )

    internal fun decodePayload(text: String): BackupPayload? = runCatching {
        val root = AiJson.parseObject(text) ?: return null
        if (root.str("format") != "hex-plus-backup") return null
        val learned = root.obj("arabicLearned")?.let { obj ->
            val words = decodeIntMap(obj.obj("words"))
            val bigrams = LinkedHashMap<String, Map<String, Int>>()
            obj.obj("bigrams")?.members?.forEach { (k, v) ->
                (v as? Json.Obj)?.let { bigrams[k] = decodeIntMap(it) }
            }
            val displays = decodeStringMap(obj.obj("displays"))
            ArabicLearnedStore.Data(words, bigrams, displays)
        } ?: ArabicLearnedStore.Data(emptyMap(), emptyMap())
        BackupPayload(
            createdAt = root.str("createdAt").orEmpty(),
            appVersion = root.str("appVersion").orEmpty().take(32),
            buildCode = root.long("buildCode")?.toInt() ?: 0,
            typing = sanitizeMap(decodeStringMap(root.obj("typing")), HexBackupStore.ALLOWED_TYPING_KEYS),
            speech = sanitizeMap(decodeStringMap(root.obj("speech")), HexBackupStore.ALLOWED_SPEECH_KEYS),
            ai = sanitizeMap(decodeStringMap(root.obj("ai")), HexBackupStore.ALLOWED_AI_KEYS),
            arabicLearned = learned,
        )
    }.getOrNull()

    private fun encodeStringMap(map: Map<String, String>): Json.Obj =
        Json.Obj(LinkedHashMap<String, Json>().apply {
            for ((k, v) in map) put(k, Json.Str(v))
        })

    private fun decodeStringMap(obj: Json.Obj?): Map<String, String> {
        if (obj == null) return emptyMap()
        val out = LinkedHashMap<String, String>()
        for ((k, v) in obj.members) if (v is Json.Str) out[k] = v.value
        return out
    }

    private fun encodeIntMap(map: Map<String, Int>): Json.Obj =
        Json.Obj(LinkedHashMap<String, Json>().apply {
            for ((k, v) in map) put(k, Json.Num(v.toString()))
        })

    private fun decodeIntMap(obj: Json.Obj?): Map<String, Int> {
        if (obj == null) return emptyMap()
        val out = LinkedHashMap<String, Int>()
        for ((k, v) in obj.members) {
            val n = when (v) {
                is Json.Num -> v.text.toIntOrNull()
                is Json.Str -> v.value.toIntOrNull()
                else -> null
            }
            if (n != null && n > 0) out[k] = n
        }
        return out
    }

    /** Strictly keeps only allowlisted non-secret keys so an untrusted backup file can never smuggle secrets in. */
    private fun sanitizeMap(map: Map<String, String>, allowed: Set<String>): Map<String, String> =
        map.filterKeys { it in allowed }
}

/** Android-side whitelisted collection & restore of non-secret Hex+ preferences. */
internal object HexBackupStore {
    internal val ALLOWED_TYPING_KEYS: Set<String> = setOf(
        "layout", "arabicStyle", "arabicHarakatKey", "arabicKeyHints", "arabicLatinDigits", "arabicHamzaFix",
        "numberRow", "predictiveText", "arabicLearnWords", "keyColor", "keyCornerStyle", "keyShadow",
        "keyboardFont", "keyTextScale", "idleBarMode", "keyboardBottomSpace", "servicesHubOrder", "quickBarKeys",
        "selectionTools", "translateLongPressEnter", "translateTarget", "appProfiles", "inlineCalculator",
        "smartPasteCleanLinks", "coachTips", "spaceSlide", "spaceSwipeVertical", "holdSpace", "globeKey", "hexKeyLeft",
        "autoSpacePunctuation", "quickPeriod", "enterTrimsTrailingSpace",
        "keyboardHeight", "holdDelay", "autoCapitalize", "autocorrect", "spatial", "swipe", "popups", "haptics",
        "clipboardExpireSensitive",
    )
    internal val ALLOWED_SPEECH_KEYS: Set<String> = setOf(
        "style", "spoken", "clean", "translation", "lowercase", "endWithPeriod", "formatLists",
        "spokenPunctuation", "customVocabulary", "vocabularyTerms", "wordReplacements",
    )
    internal val ALLOWED_AI_KEYS: Set<String> = setOf("about", "autoCheck", "learn", "tools")

    private val TYPING_KEYS = ALLOWED_TYPING_KEYS.toList()
    private val SPEECH_KEYS = ALLOWED_SPEECH_KEYS.toList()
    private val AI_KEYS = ALLOWED_AI_KEYS.toList()

    fun capture(context: Context, appVersion: String, buildCode: Int, nowMs: Long = System.currentTimeMillis()): BackupPayload {
        val app = context.applicationContext
        return BackupPayload(
            createdAt = HexBackup.formatIsoUtc(nowMs),
            appVersion = appVersion,
            buildCode = buildCode,
            typing = dump(app.getSharedPreferences("typing", Context.MODE_PRIVATE), TYPING_KEYS),
            speech = dump(app.getSharedPreferences("speech", Context.MODE_PRIVATE), SPEECH_KEYS),
            ai = dump(app.getSharedPreferences("ai", Context.MODE_PRIVATE), AI_KEYS),
            arabicLearned = ArabicLearnedStore.read(app),
        )
    }

    fun restore(context: Context, payload: BackupPayload) {
        val app = context.applicationContext
        restoreInto(app.getSharedPreferences("typing", Context.MODE_PRIVATE), payload.typing, TYPING_KEYS)
        restoreInto(app.getSharedPreferences("speech", Context.MODE_PRIVATE), payload.speech, SPEECH_KEYS)
        restoreInto(app.getSharedPreferences("ai", Context.MODE_PRIVATE), payload.ai, AI_KEYS)
        ArabicLearnedStore.replaceAll(app, payload.arabicLearned)
    }

    private fun dump(prefs: SharedPreferences, keys: List<String>): Map<String, String> {
        val all = prefs.all
        val out = LinkedHashMap<String, String>()
        for (k in keys) {
            val v = all[k] ?: continue
            val encoded = when (v) {
                is Boolean -> "b:${if (v) "1" else "0"}"
                is Int -> "i:$v"
                is Long -> "l:$v"
                is Float -> "f:$v"
                is String -> "s:$v"
                is Set<*> -> "set:" + v.mapNotNull { it?.toString() }.sorted().joinToString("\u0001")
                else -> continue
            }
            out[k] = encoded
        }
        return out
    }

    private fun restoreInto(prefs: SharedPreferences, values: Map<String, String>, keys: List<String>) {
        val edit = prefs.edit()
        for (k in keys) {
            val raw = values[k] ?: continue
            val colon = raw.indexOf(':')
            if (colon <= 0) continue
            val tag = raw.substring(0, colon)
            val body = raw.substring(colon + 1)
            when (tag) {
                "b" -> edit.putBoolean(k, body == "1")
                "i" -> body.toIntOrNull()?.let { edit.putInt(k, it) }
                "l" -> body.toLongOrNull()?.let { edit.putLong(k, it) }
                "f" -> body.toFloatOrNull()?.let { edit.putFloat(k, it) }
                "s" -> edit.putString(k, body)
                "set" -> edit.putStringSet(k, if (body.isEmpty()) emptySet() else body.split("\u0001").toSet())
            }
        }
        edit.apply()
    }
}
