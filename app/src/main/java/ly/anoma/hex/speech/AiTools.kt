package ly.anoma.hex.speech

import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import ly.anoma.hex.R
import ly.anoma.hex.words.Json

internal enum class AiToolSource { Field, Clipboard, Request }

internal data class AiTool(
    val id: String,
    val labelRes: Int,
    val prompt: String,
    val source: AiToolSource,
    val replacesField: Boolean,
    val builtIn: Boolean,
    val learnStyle: Boolean,
    val customName: String? = null,
)

internal data class CustomAiTool(val id: String, val name: String, val prompt: String) {
    fun toTool() = AiTool(id, 0, prompt, AiToolSource.Field, replacesField = true, builtIn = false,
        learnStyle = true, customName = name)
}

internal data class AiToolConfig(
    val hidden: Set<String> = emptySet(),
    val prompts: Map<String, String> = emptyMap(),
    val custom: List<CustomAiTool> = emptyList(),
) {
    companion object {
        val EMPTY = AiToolConfig()
        fun encode(config: AiToolConfig): String = AiJson.encode(AiJson.obj(
            "hidden" to AiJson.arr(config.hidden.sorted().map(AiJson::str)),
            "prompts" to Json.Obj(LinkedHashMap<String, Json>().apply {
                for ((k, v) in config.prompts) put(k, Json.Str(v))
            }),
            "custom" to AiJson.arr(config.custom.map { c ->
                AiJson.obj("id" to AiJson.str(c.id), "name" to AiJson.str(c.name), "prompt" to AiJson.str(c.prompt))
            }),
        ))

        fun decode(raw: String?): AiToolConfig {
            if (raw.isNullOrBlank()) return EMPTY
            val root = AiJson.parseObject(raw) ?: return EMPTY
            val hidden = root.arr("hidden")?.mapNotNull { (it as? Json.Str)?.value }?.toSet().orEmpty()
            val prompts = LinkedHashMap<String, String>()
            root.obj("prompts")?.members?.forEach { (k, v) ->
                if (v is Json.Str && v.value.isNotBlank()) prompts[k] = AiPrompts.truncateSafe(v.value, AiToolCatalog.MAX_PROMPT_LENGTH)
            }
            val custom = ArrayList<CustomAiTool>()
            root.arr("custom")?.forEach { node ->
                val obj = node as? Json.Obj ?: return@forEach
                val id = obj.str("id")?.trim().orEmpty()
                val name = obj.str("name")?.trim().orEmpty()
                val prompt = obj.str("prompt")?.trim().orEmpty()
                if (id.isNotEmpty() && name.isNotEmpty() && prompt.isNotEmpty() && custom.size < AiToolCatalog.MAX_CUSTOM_TOOLS &&
                    name.length <= AiToolCatalog.MAX_NAME_LENGTH && prompt.length <= AiToolCatalog.MAX_PROMPT_LENGTH) {
                    custom += CustomAiTool(id, name, prompt)
                }
            }
            return AiToolConfig(hidden, prompts, custom)
        }
    }
}

internal object AiToolCatalog {
    const val MAX_CUSTOM_TOOLS = 20
    const val MAX_NAME_LENGTH = 40
    const val MAX_PROMPT_LENGTH = 2000
    const val MAX_ABOUT_LENGTH = 500

    val builtIn: List<AiTool> = listOf(
        AiTool("fix", R.string.ai_tool_fix,
            "Correct only spelling, punctuation and clear grammar mistakes in the user's text. Detect its exact language and Arabic dialect (Saudi/Gulf, Egyptian, Levantine, Iraqi, Yemeni, Sudanese, Maghrebi, or fusha) and KEEP that exact dialect — never translate colloquial words (like ابغى, وش, عشان, عايز, بدي, مو, هيك) into Modern Standard Arabic (fusha). Keep meaning and tone; change nothing else.",
            AiToolSource.Field, replacesField = true, builtIn = true, learnStyle = true),
        AiTool("rephrase", R.string.ai_tool_rephrase,
            "Rewrite the user's text so it sounds clearer and more natural while strictly keeping its exact language, Arabic dialect (Saudi/Gulf, Egyptian, Levantine, Iraqi, Yemeni, Sudanese, Maghrebi, or fusha), meaning and tone. If it is in a dialect, NEVER turn it into Modern Standard Arabic (fusha) or stiff bookish phrasing; improve it within that same spoken dialect.",
            AiToolSource.Field, replacesField = true, builtIn = true, learnStyle = true),
        AiTool("formal", R.string.ai_tool_formal,
            "Rewrite the user's text in a polite, natural formal tone, keeping its language and meaning. For Arabic, use crisp, natural modern Arabic (never stiff or archaic translationese).",
            AiToolSource.Field, replacesField = true, builtIn = true, learnStyle = true),
        AiTool("friendly", R.string.ai_tool_friendly,
            "Rewrite the user's text in a warm, friendly, natural tone, strictly keeping its exact language and Arabic dialect (never convert dialect into fusha) and meaning.",
            AiToolSource.Field, replacesField = true, builtIn = true, learnStyle = true),
        AiTool("shorten", R.string.ai_tool_shorten,
            "Make the user's text shorter and to the point, keeping its exact language, Arabic dialect (never convert dialect into fusha) and meaning.",
            AiToolSource.Field, replacesField = true, builtIn = true, learnStyle = true),
        AiTool("expand", R.string.ai_tool_expand,
            "Expand the user's text a little with natural detail, strictly keeping its exact language, Arabic dialect (never convert dialect into fusha) and tone.",
            AiToolSource.Field, replacesField = true, builtIn = true, learnStyle = true),
        AiTool("translate", R.string.ai_tool_translate,
            AiPrompts.translationPrompt(AiPrompts.TARGET_PLACEHOLDER),
            AiToolSource.Field, replacesField = true, builtIn = true, learnStyle = false),
        AiTool("tashkeel", R.string.ai_tool_tashkeel,
            "Add full Arabic diacritics (tashkeel) to the user's text, changing no letter and no word.",
            AiToolSource.Field, replacesField = true, builtIn = true, learnStyle = false),
        AiTool("fusha", R.string.ai_tool_fusha,
            "Rewrite the user's text in fluent, natural Modern Standard Arabic (fusha), keeping its exact meaning. Avoid stiff, archaic or literal phrasing. If it isn't Arabic, only correct it.",
            AiToolSource.Field, replacesField = true, builtIn = true, learnStyle = true),
        AiTool("dialect", R.string.ai_tool_dialect,
            "Rewrite the user's text in natural, authentic spoken Arabic: match the user's dialect if given below, otherwise use a warm, widely understood Saudi/Gulf or everyday conversational Arabic that sounds written by a native speaker. Keep its meaning and avoid mixing dialects.",
            AiToolSource.Field, replacesField = true, builtIn = true, learnStyle = true),
        AiTool("emoji", R.string.ai_tool_emoji,
            "Add a few fitting emoji to the user's text, keeping every word as it is.",
            AiToolSource.Field, replacesField = true, builtIn = true, learnStyle = true),
        AiTool("caption", R.string.ai_tool_caption,
            "The user's text is an idea for a social media post. Write a short, catchy caption for it in the exact same language and Arabic dialect (never convert dialect into fusha), then one line of 5 to 8 relevant hashtags.",
            AiToolSource.Field, replacesField = true, builtIn = true, learnStyle = true),
        AiTool("reply", R.string.ai_tool_reply,
            "The user's text is a message they received. Write one short, natural reply to it, matching the exact language and Arabic dialect of the message (if Gulf/Saudi reply naturally in Gulf/Saudi, Egyptian in Egyptian, Levantine in Levantine; never turn dialect into stiff fusha).",
            AiToolSource.Clipboard, replacesField = false, builtIn = true, learnStyle = true),
        AiTool("summarize", R.string.ai_tool_summarize,
            "Summarize the user's text in one or two short sentences, in its language.",
            AiToolSource.Clipboard, replacesField = false, builtIn = true, learnStyle = false),
        AiTool("explain", R.string.ai_tool_explain,
            "Explain the user's text simply and briefly, in its language, as to a friend.",
            AiToolSource.Clipboard, replacesField = false, builtIn = true, learnStyle = false),
        AiTool("write", R.string.ai_tool_write,
            "The user's text is a request: write what they ask for (a message, a reply, a post…), ready to send, matching the exact language and Arabic dialect of the request (unless they ask for formal/fusha). Never convert a dialect request into stiff Modern Standard Arabic.",
            AiToolSource.Request, replacesField = false, builtIn = true, learnStyle = true),
    )

    fun all(config: AiToolConfig): List<AiTool> = builtIn + config.custom.map { it.toTool() }

    fun visible(config: AiToolConfig): List<AiTool> = all(config).filter { it.id !in config.hidden }

    fun byId(id: String, config: AiToolConfig = AiToolConfig.EMPTY): AiTool? =
        all(config).firstOrNull { it.id == id }

    fun promptFor(tool: AiTool, config: AiToolConfig, targetLanguage: String = "English"): String {
        val base = if (tool.builtIn) config.prompts[tool.id]?.takeIf { it.isNotBlank() } ?: tool.prompt else tool.prompt
        return if (tool.id == "translate") base.replace(AiPrompts.TARGET_PLACEHOLDER, targetLanguage) else base
    }

    fun isValidCustom(
        name: String,
        prompt: String,
        existing: List<CustomAiTool>,
        editingId: String? = null,
        existingBuiltInNames: Set<String> = emptySet(),
    ): Boolean {
        val cleanName = name.trim()
        val cleanPrompt = prompt.trim()
        if (cleanName.isEmpty() || cleanName.length > MAX_NAME_LENGTH) return false
        if (cleanPrompt.isEmpty() || cleanPrompt.length > MAX_PROMPT_LENGTH) return false
        val others = existing.filter { it.id != editingId }
        if (editingId == null && others.size >= MAX_CUSTOM_TOOLS) return false
        val lower = cleanName.lowercase(Locale.ROOT)
        if (lower in existingBuiltInNames) return false
        if (others.any { it.name.trim().lowercase(Locale.ROOT) == lower }) return false
        return true
    }
}

internal data class AiExample(val tool: String, val input: String, val output: String)

internal object AiExamples {
    const val MAX_TOTAL = 12
    const val MAX_FOR_TOOL = 3
    const val MAX_CHARS = 240

    fun add(existing: List<AiExample>, tool: AiTool, input: String, output: String): List<AiExample> {
        if (!tool.learnStyle) return existing
        val inp = AiPrompts.truncateSafe(input.trim(), MAX_CHARS)
        val out = AiPrompts.truncateSafe(output.trim(), MAX_CHARS)
        if (inp.isEmpty() || out.isEmpty()) return existing
        val next = existing.filterNot { it.tool == tool.id && it.input == inp && it.output == out } +
            AiExample(tool.id, inp, out)
        return next.takeLast(MAX_TOTAL)
    }

    fun forTool(examples: List<AiExample>, tool: AiTool): List<AiExample> {
        if (!tool.learnStyle) return emptyList()
        return examples.filter { it.tool == tool.id }.takeLast(MAX_FOR_TOOL)
    }

    fun encode(examples: List<AiExample>): String = AiJson.encode(AiJson.obj(
        "examples" to AiJson.arr(examples.takeLast(MAX_TOTAL).map { ex ->
            AiJson.obj(
                "tool" to AiJson.str(AiPrompts.truncateSafe(ex.tool, 40)),
                "input" to AiJson.str(AiPrompts.truncateSafe(ex.input, MAX_CHARS)),
                "output" to AiJson.str(AiPrompts.truncateSafe(ex.output, MAX_CHARS)),
            )
        }),
    ))

    fun decode(raw: String?): List<AiExample> {
        if (raw.isNullOrBlank()) return emptyList()
        val root = AiJson.parseObject(raw) ?: return emptyList()
        val list = root.arr("examples") ?: return emptyList()
        val out = ArrayList<AiExample>()
        for (node in list) {
            val obj = node as? Json.Obj ?: continue
            val tool = obj.str("tool")?.trim().orEmpty()
            val inp = AiPrompts.truncateSafe(obj.str("input")?.trim().orEmpty(), MAX_CHARS)
            val outp = AiPrompts.truncateSafe(obj.str("output")?.trim().orEmpty(), MAX_CHARS)
            if (tool.isNotEmpty() && inp.isNotEmpty() && outp.isNotEmpty()) out += AiExample(tool, inp, outp)
            if (out.size >= MAX_TOTAL) break
        }
        return out
    }
}

/** Coalescing write/delete queue on a single background executor (same pattern as ClipboardPersistence),
 * keeping AtomicFile fsync off the main thread. */
internal class AiAsyncFileStore<T>(
    private val executor: Executor,
    private val write: (File, T) -> Unit,
    private val remove: (File) -> Unit = { AtomicFile(it).delete() },
) {
    private sealed interface Action<out T> {
        val file: File
        data class Write<T>(override val file: File, val snapshot: T) : Action<T>
        data class Delete(override val file: File) : Action<Nothing>
    }

    private val lock = Any()
    private var pending: Action<T>? = null
    private var running = false

    fun save(file: File, snapshot: T) = enqueue(Action.Write(file, snapshot))
    fun delete(file: File) = enqueue(Action.Delete(file))

    private fun enqueue(action: Action<T>) {
        val start: Boolean
        synchronized(lock) {
            pending = action
            start = !running
            if (start) running = true
        }
        if (start) executor.execute(::drain)
    }

    private fun drain() {
        try {
            while (true) {
                val next = synchronized(lock) {
                    val a = pending ?: run { running = false; return }
                    pending = null
                    a
                }
                runCatching {
                    when (next) {
                        is Action.Write -> write(next.file, next.snapshot)
                        is Action.Delete -> remove(next.file)
                    }
                }
            }
        } catch (t: Throwable) {
            synchronized(lock) { running = false }
            throw t
        }
    }
}

/** Persisted style examples in `noBackupFilesDir/ai-examples.json` (excluded from backup/transfer). */
internal object AiExamplesFile {
    private const val FILE = "ai-examples.json"
    private var loaded: List<AiExample>? = null
    private val persistence = AiAsyncFileStore<List<AiExample>>(
        executor = Executors.newSingleThreadExecutor { Thread(it, "Hex AI examples").apply { isDaemon = true } },
        write = ::writeFile,
    )

    private fun targetFile(context: Context): File = File(context.applicationContext.noBackupFilesDir, FILE)

    @Synchronized fun list(context: Context): List<AiExample> =
        loaded ?: readFile(context).also { loaded = it }

    @Synchronized fun forTool(context: Context, tool: AiTool): List<AiExample> =
        AiExamples.forTool(list(context), tool)

    @Synchronized fun add(context: Context, tool: AiTool, input: String, output: String) {
        val next = AiExamples.add(list(context), tool, input, output)
        if (next === loaded) return
        loaded = next
        persistence.save(targetFile(context), next)
    }

    @Synchronized fun clear(context: Context) {
        loaded = emptyList()
        persistence.delete(targetFile(context))
    }

    @Synchronized fun count(context: Context): Int = list(context).size

    private fun readFile(context: Context): List<AiExample> = runCatching {
        AiExamples.decode(String(AtomicFile(targetFile(context)).readFully(), Charsets.UTF_8))
    }.getOrDefault(emptyList())

    private fun writeFile(target: File, examples: List<AiExample>) {
        val bytes = AiExamples.encode(examples).toByteArray(Charsets.UTF_8)
        val f = AtomicFile(target)
        runCatching {
            val out = f.startWrite()
            try { out.write(bytes); f.finishWrite(out) } catch (t: Throwable) { f.failWrite(out); throw t }
        }
    }
}

internal data class AiUsage(val month: String, val requests: Int, val tokensIn: Long, val tokensOut: Long)

internal object AiUsageStore {
    fun currentMonth(clock: () -> LocalDate = { LocalDate.now() }): String {
        val d = clock()
        return String.format(Locale.ROOT, "%04d-%02d", d.year, d.monthValue)
    }

    fun normalize(stored: AiUsage, month: String): AiUsage =
        if (stored.month == month) AiUsage(
            month,
            stored.requests.coerceAtLeast(0),
            stored.tokensIn.coerceAtLeast(0L),
            stored.tokensOut.coerceAtLeast(0L),
        ) else AiUsage(month, 0, 0L, 0L)

    fun record(stored: AiUsage, month: String, tokensIn: Long, tokensOut: Long): AiUsage {
        val base = normalize(stored, month)
        return AiUsage(month, base.requests + 1, base.tokensIn + tokensIn.coerceAtLeast(0L),
            base.tokensOut + tokensOut.coerceAtLeast(0L))
    }

    fun reset(month: String): AiUsage = AiUsage(month, 0, 0L, 0L)
}

internal enum class AiErrorKind(val messageRes: Int) {
    BadRequest(R.string.ai_error_bad_request),
    Auth(R.string.ai_error_auth),
    NotFound(R.string.ai_error_not_found),
    RateLimit(R.string.ai_error_rate_limit),
    ServerBusy(R.string.ai_error_server_busy),
    Network(R.string.ai_error_network),
    Timeout(R.string.ai_error_timeout),
    EmptyReply(R.string.ai_error_empty_reply),
    NotConfigured(R.string.ai_error_not_configured),
    Cancelled(R.string.ai_error_cancelled),
}

internal sealed class AiCallResult {
    data class Success(val text: String, val tokensIn: Long, val tokensOut: Long, val ms: Long) : AiCallResult()
    data class Failure(val kind: AiErrorKind, val httpCode: Int = 0) : AiCallResult()
}
