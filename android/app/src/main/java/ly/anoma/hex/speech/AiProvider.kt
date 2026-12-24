package ly.anoma.hex.speech

/** Wire protocol used by an AI provider. */
internal enum class AiWireFormat {
    /** OpenAI-compatible `/chat/completions` + `/models` (OpenCode, OpenAI, OpenRouter, DeepSeek, Groq, Custom). */
    OpenAiCompat,
    /** Google Generative Language API `/models/{id}:generateContent` + `/models`. */
    Gemini,
    /** Anthropic Messages API `/messages` + `/models`. */
    Anthropic,
}

/** Supported AI providers for dictation polish and the keyboard writing assistant. */
internal enum class AiProvider(
    val id: String,
    val wire: AiWireFormat,
    val baseUrl: String,
    val modelsUrl: String,
    val defaultModel: String,
    val supportsWarmHead: Boolean,
    val supportsReasoningEffort: Boolean,
) {
    OpenCode(
        id = "opencode",
        wire = AiWireFormat.OpenAiCompat,
        baseUrl = "https://opencode.ai/inference/openai/v1",
        modelsUrl = "https://opencode.ai/inference/v1/models",
        defaultModel = "deepseek-v4.1-flash",
        supportsWarmHead = true,
        supportsReasoningEffort = true,
    ),
    OpenCodeGo(
        id = "opencode_go",
        wire = AiWireFormat.OpenAiCompat,
        baseUrl = "https://opencode.ai/inference/go/openai/v1",
        modelsUrl = "https://opencode.ai/inference/go/v1/models",
        defaultModel = "deepseek-v4.1-flash",
        supportsWarmHead = true,
        supportsReasoningEffort = true,
    ),
    Gemini(
        id = "gemini",
        wire = AiWireFormat.Gemini,
        baseUrl = "https://generativelanguage.googleapis.com/v1beta",
        modelsUrl = "https://generativelanguage.googleapis.com/v1beta/models",
        defaultModel = "gemini-2.5-flash",
        supportsWarmHead = false,
        supportsReasoningEffort = false,
    ),
    OpenAi(
        id = "openai",
        wire = AiWireFormat.OpenAiCompat,
        baseUrl = "https://api.openai.com/v1",
        modelsUrl = "https://api.openai.com/v1/models",
        defaultModel = "gpt-4o-mini",
        supportsWarmHead = false,
        supportsReasoningEffort = true,
    ),
    Anthropic(
        id = "anthropic",
        wire = AiWireFormat.Anthropic,
        baseUrl = "https://api.anthropic.com/v1",
        modelsUrl = "https://api.anthropic.com/v1/models",
        defaultModel = "claude-haiku-4-5",
        supportsWarmHead = false,
        supportsReasoningEffort = false,
    ),
    OpenRouter(
        id = "openrouter",
        wire = AiWireFormat.OpenAiCompat,
        baseUrl = "https://openrouter.ai/api/v1",
        modelsUrl = "https://openrouter.ai/api/v1/models",
        defaultModel = "deepseek/deepseek-chat-v3-0324",
        supportsWarmHead = false,
        supportsReasoningEffort = true,
    ),
    DeepSeek(
        id = "deepseek",
        wire = AiWireFormat.OpenAiCompat,
        baseUrl = "https://api.deepseek.com/v1",
        modelsUrl = "https://api.deepseek.com/v1/models",
        defaultModel = "deepseek-chat",
        supportsWarmHead = false,
        supportsReasoningEffort = false,
    ),
    Groq(
        id = "groq",
        wire = AiWireFormat.OpenAiCompat,
        baseUrl = "https://api.groq.com/openai/v1",
        modelsUrl = "https://api.groq.com/openai/v1/models",
        defaultModel = "llama-3.3-70b-versatile",
        supportsWarmHead = false,
        supportsReasoningEffort = false,
    ),
    Custom(
        id = "custom",
        wire = AiWireFormat.OpenAiCompat,
        baseUrl = "",
        modelsUrl = "",
        defaultModel = "",
        supportsWarmHead = false,
        supportsReasoningEffort = true,
    );

    val isOpenCode get() = this == OpenCode || this == OpenCodeGo

    companion object {
        fun of(id: String?): AiProvider = entries.firstOrNull { it.id == id } ?: OpenCode

        /** Validates a custom HTTPS OpenAI-compatible base URL, rejecting non-HTTPS schemes or whitespace. */
        fun normalizeCustomBaseUrl(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null
            val lower = trimmed.lowercase()
            if (!lower.startsWith("https://")) return null
            val withoutTrailing = trimmed.trimEnd('/')
            val base = withoutTrailing.removeSuffix("/chat/completions").trimEnd('/')
            if (!base.startsWith("https://", ignoreCase = true) || base.length <= "https://".length) return null
            return base
        }

        private val NON_CHAT_MARKERS = listOf(
            "embedding", "whisper", "tts-", "dall-e", "moderation", "realtime", "transcribe", "sora", "babbage", "davinci",
        )

        /** Filters out obvious non-chat models when listing OpenAI-compatible endpoints. */
        fun isChatModelId(id: String): Boolean {
            val lower = id.trim().lowercase()
            if (lower.isEmpty()) return false
            return NON_CHAT_MARKERS.none { lower.contains(it) }
        }
    }
}
