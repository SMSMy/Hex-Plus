package ly.anoma.hex.keyboard

import android.content.Context
import android.content.SharedPreferences

/** Per-app typing language profile (Arabic/English only). Never stores typed text. */
internal data class AppProfile(
    val packageName: String,
    val language: String,
    val updatedAt: Long,
)

/** Pure JVM rules for LRU app-language profiles (limit 40). */
internal object AppProfileRules {
    const val MAX_PROFILES = 40
    val ALLOWED_LANGUAGES = setOf("ar", "en")

    fun shouldTrack(
        packageName: String?,
        ownPackage: String?,
        bankApps: Set<String>,
        secure: Boolean,
        learnsTyping: Boolean,
    ): Boolean {
        if (packageName.isNullOrBlank()) return false
        if (packageName == ownPackage) return false
        if (packageName in bankApps) return false
        if (secure || !learnsTyping) return false
        return true
    }

    fun normalizeLanguage(language: String?): String? =
        language?.trim()?.lowercase()?.takeIf { it in ALLOWED_LANGUAGES }

    fun lookup(profiles: List<AppProfile>, packageName: String): AppProfile? =
        profiles.firstOrNull { it.packageName == packageName }

    /** Records [packageName]'s language, moving it to most-recent position and enforcing [MAX_PROFILES]. */
    fun record(
        profiles: List<AppProfile>,
        packageName: String,
        language: String,
        now: Long,
        max: Int = MAX_PROFILES,
    ): List<AppProfile> {
        val cleanLang = normalizeLanguage(language) ?: return profiles
        if (packageName.isBlank()) return profiles
        val updated = AppProfile(packageName, cleanLang, now)
        val others = profiles.filterNot { it.packageName == packageName }.sortedByDescending { it.updatedAt }
        return (listOf(updated) + others).take(max.coerceAtLeast(1))
    }

    fun encode(profiles: List<AppProfile>): String = buildString {
        append('[')
        profiles.forEachIndexed { index, p ->
            if (index > 0) append(',')
            append('{')
            append("\"pkg\":\"").append(escape(p.packageName)).append("\",")
            append("\"lang\":\"").append(escape(p.language)).append("\",")
            append("\"at\":").append(p.updatedAt)
            append('}')
        }
        append(']')
    }

    fun decode(raw: String?): List<AppProfile> {
        if (raw.isNullOrBlank()) return emptyList()
        val out = ArrayList<AppProfile>()
        var i = 0
        val n = raw.length
        while (i < n) {
            val objStart = raw.indexOf('{', i)
            if (objStart < 0) break
            val objEnd = raw.indexOf('}', objStart)
            if (objEnd < 0) break
            val body = raw.substring(objStart + 1, objEnd)
            val fields = parseFields(body)
            val pkg = fields["pkg"]?.takeIf { it.isNotBlank() }
            val lang = normalizeLanguage(fields["lang"])
            val at = fields["at"]?.toLongOrNull() ?: 0L
            if (pkg != null && lang != null) out += AppProfile(pkg, lang, at)
            i = objEnd + 1
        }
        return out.sortedByDescending { it.updatedAt }.take(MAX_PROFILES)
    }

    private fun escape(s: String): String = buildString(s.length) {
        for (c in s) when (c) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            else -> append(c)
        }
    }

    private fun parseFields(body: String): Map<String, String> {
        val map = HashMap<String, String>()
        var i = 0
        val n = body.length
        while (i < n) {
            val keyStart = body.indexOf('"', i)
            if (keyStart < 0) break
            val keyEnd = body.indexOf('"', keyStart + 1)
            if (keyEnd < 0) break
            val key = body.substring(keyStart + 1, keyEnd)
            val colon = body.indexOf(':', keyEnd + 1)
            if (colon < 0) break
            var pos = colon + 1
            while (pos < n && body[pos].isWhitespace()) pos++
            if (pos >= n) break
            if (body[pos] == '"') {
                val sb = StringBuilder()
                pos++
                while (pos < n) {
                    val c = body[pos]
                    if (c == '\\' && pos + 1 < n) {
                        sb.append(body[pos + 1]); pos += 2
                    } else if (c == '"') {
                        pos++; break
                    } else {
                        sb.append(c); pos++
                    }
                }
                map[key] = sb.toString()
                i = pos
            } else {
                val start = pos
                while (pos < n && body[pos] != ',' && body[pos] != '}') pos++
                map[key] = body.substring(start, pos).trim()
                i = pos
            }
        }
        return map
    }
}

/** Stores per-app Arabic/English typing language profiles in SharedPreferences("app_profiles"). */
internal object AppProfiles {
    const val PREFS = "app_profiles"
    private const val KEY = "profiles"
    private var cached: List<AppProfile>? = null

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun list(context: Context): List<AppProfile> {
        cached?.let { return it }
        val loaded = AppProfileRules.decode(prefs(context).getString(KEY, null))
        cached = loaded
        return loaded
    }

    @Synchronized
    fun getLanguage(context: Context, packageName: String?): String? {
        if (packageName.isNullOrBlank()) return null
        return AppProfileRules.lookup(list(context), packageName)?.language
    }

    @Synchronized
    fun saveLanguage(
        context: Context,
        packageName: String?,
        language: String?,
        now: Long = System.currentTimeMillis(),
    ) {
        if (packageName.isNullOrBlank()) return
        val lang = AppProfileRules.normalizeLanguage(language) ?: return
        val next = AppProfileRules.record(list(context), packageName, lang, now)
        cached = next
        prefs(context).edit().putString(KEY, AppProfileRules.encode(next)).apply()
    }

    @Synchronized
    fun count(context: Context): Int = list(context).size

    @Synchronized
    fun clear(context: Context) {
        cached = emptyList()
        prefs(context).edit().remove(KEY).apply()
    }
}
