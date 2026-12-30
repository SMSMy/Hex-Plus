package ly.anoma.hex.keyboard

import ly.anoma.hex.speech.AiJson
import ly.anoma.hex.speech.arr
import ly.anoma.hex.speech.obj
import ly.anoma.hex.speech.str
import ly.anoma.hex.words.Json

/** The 9 cards of the 3×3 Services Hub, in user-customizable order. */
internal enum class ServiceCardId(val id: String) {
    WritingAssistant("writing_assistant"),
    Clipboard("clipboard"),
    FixLayout("fix_layout"),
    CopyAll("copy_all"),
    CutAll("cut_all"),
    DeleteAll("delete_all"),
    DictationOptions("dictation_options"),
    KeyboardSettings("keyboard_settings"),
    HideKeyboard("hide_keyboard"),
    PhoneKeyboard("phone_keyboard"),
    Incognito("incognito");

    companion object {
        fun of(id: String?): ServiceCardId? = entries.firstOrNull { it.id == id }
    }
}

/** A user-configured quick text/mark key shown in the idle strip (QuickKeys mode) and Services Hub. */
internal data class QuickKey(val label: String, val text: String)

/** Pure-JVM config logic for Services Hub card ordering and up to 4 customizable quick keys. */
internal object ServicesHubConfig {
    const val MAX_QUICK_KEYS = 4
    const val MAX_LABEL_LEN = 12
    const val MAX_TEXT_LEN = 80

    val DEFAULT_ORDER: List<ServiceCardId> = ServiceCardId.entries.toList()

    val PRESET_QUICK_KEYS: List<QuickKey> = listOf(
        QuickKey("،", "، "),
        QuickKey("؟", "؟ "),
        QuickKey("؛", "؛ "),
        QuickKey("@", "@"),
        QuickKey("#", "#"),
        QuickKey("—", "—"),
        QuickKey("...", "..."),
        QuickKey("✅", "✅"),
    )

    fun decodeOrder(raw: String?): List<ServiceCardId> {
        val seen = LinkedHashSet<ServiceCardId>()
        raw?.split(',')?.forEach { token ->
            ServiceCardId.of(token.trim())?.let { seen += it }
        }
        for (id in DEFAULT_ORDER) seen += id
        return seen.toList()
    }

    fun encodeOrder(order: List<ServiceCardId>): String =
        decodeOrder(order.joinToString(",") { it.id }).joinToString(",") { it.id }

    fun move(order: List<ServiceCardId>, id: ServiceCardId, up: Boolean): List<ServiceCardId> {
        val base = decodeOrder(order.joinToString(",") { it.id }).toMutableList()
        val i = base.indexOf(id)
        if (i < 0) return base
        val j = if (up) i - 1 else i + 1
        if (j !in base.indices) return base
        val tmp = base[i]; base[i] = base[j]; base[j] = tmp
        return base
    }

    fun sanitizeQuickKey(label: String, text: String): QuickKey? {
        val strippedText = text.filterNot { it < ' ' || it == '\u007F' }
        val core = strippedText.trim()
        if (core.isEmpty()) return null
        val cleanText = (if (strippedText.endsWith(' ')) "$core " else core).take(MAX_TEXT_LEN)
        val rawLabel = label.filterNot { it < ' ' || it == '\u007F' }.trim()
        val cleanLabel = (if (rawLabel.isNotEmpty()) rawLabel else core).take(MAX_LABEL_LEN)
        if (cleanLabel.isEmpty()) return null
        return QuickKey(cleanLabel, cleanText)
    }

    fun encodeQuickKeys(keys: List<QuickKey>): String = AiJson.encode(
        AiJson.arr(keys.take(MAX_QUICK_KEYS).map { k ->
            AiJson.obj("label" to AiJson.str(k.label), "text" to AiJson.str(k.text))
        })
    )

    fun decodeQuickKeys(raw: String?): List<QuickKey> {
        if (raw.isNullOrBlank()) return emptyList()
        val arr = runCatching { AiJson.parseArray(raw) }.getOrNull() ?: return emptyList()
        val out = ArrayList<QuickKey>(MAX_QUICK_KEYS)
        for (node in arr.items) {
            val obj = node as? Json.Obj ?: continue
            val label = obj.str("label").orEmpty()
            val text = obj.str("text").orEmpty()
            sanitizeQuickKey(label, text)?.let { out += it }
            if (out.size >= MAX_QUICK_KEYS) break
        }
        return out
    }
}
