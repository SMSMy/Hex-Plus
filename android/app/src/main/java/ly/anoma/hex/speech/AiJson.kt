package ly.anoma.hex.speech

import java.util.Locale
import ly.anoma.hex.words.Json
import ly.anoma.hex.words.StrictJson

/** Pure Kotlin/JVM JSON reader/writer over [StrictJson] so C1 tests and [OpenCodeClient] never depend on
 * `org.json` (unavailable in JVM unit tests without Robolectric). */
internal object AiJson {
    fun parseObject(text: String, maxDepth: Int = 32): Json.Obj? =
        runCatching { StrictJson.parse(text, maxDepth) as? Json.Obj }.getOrNull()

    fun parseArray(text: String, maxDepth: Int = 32): Json.Arr? =
        runCatching { StrictJson.parse(text, maxDepth) as? Json.Arr }.getOrNull()

    fun encode(value: Json): String = StringBuilder().also { append(it, value) }.toString()

    fun obj(vararg pairs: Pair<String, Json>): Json.Obj = Json.Obj(LinkedHashMap<String, Json>().apply {
        for ((k, v) in pairs) put(k, v)
    })

    fun arr(items: List<Json>): Json.Arr = Json.Arr(items)

    fun str(value: String): Json = Json.Str(value)

    private fun append(sb: StringBuilder, value: Json) {
        when (value) {
            is Json.Obj -> {
                sb.append('{')
                var first = true
                for ((k, v) in value.members) {
                    if (!first) sb.append(',')
                    first = false
                    appendString(sb, k); sb.append(':'); append(sb, v)
                }
                sb.append('}')
            }
            is Json.Arr -> {
                sb.append('[')
                for ((i, item) in value.items.withIndex()) {
                    if (i > 0) sb.append(',')
                    append(sb, item)
                }
                sb.append(']')
            }
            is Json.Str -> appendString(sb, value.value)
            is Json.Num -> sb.append(value.text)
            is Json.Bool -> sb.append(if (value.value) "true" else "false")
            Json.Null -> sb.append("null")
        }
    }

    private fun appendString(sb: StringBuilder, s: String) {
        sb.append('"')
        for (c in s) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (c < ' ') sb.append(String.format(Locale.ROOT, "\\u%04x", c.code)) else sb.append(c)
            }
        }
        sb.append('"')
    }
}

internal fun Json.Obj.str(key: String): String? = (members[key] as? Json.Str)?.value
internal fun Json.Obj.obj(key: String): Json.Obj? = members[key] as? Json.Obj
internal fun Json.Obj.arr(key: String): List<Json>? = (members[key] as? Json.Arr)?.items
internal fun Json.Obj.long(key: String): Long? =
    (members[key] as? Json.Num)?.text?.let { it.toLongOrNull() ?: it.toDoubleOrNull()?.toLong() }
internal fun Json.Obj.has(key: String): Boolean = key in members
