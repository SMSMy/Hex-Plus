package ly.anoma.hex

import ly.anoma.hex.keyboard.TranslateTarget
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ly.anoma.hex.speech.AiCallResult
import ly.anoma.hex.speech.AiErrorKind
import ly.anoma.hex.speech.AiExamplesFile
import ly.anoma.hex.speech.AiModel
import ly.anoma.hex.speech.AiPreferences
import ly.anoma.hex.speech.AiProvider
import ly.anoma.hex.speech.AiPrompts
import ly.anoma.hex.speech.AiToolCatalog
import ly.anoma.hex.speech.AiToolConfig
import ly.anoma.hex.speech.AiToolSource
import ly.anoma.hex.speech.CancelToken
import ly.anoma.hex.speech.CustomAiTool
import ly.anoma.hex.speech.OpenCodeClient

private fun formatInt(value: Long): String = NumberFormat.getIntegerInstance().format(value)

private fun AiToolSource.labelRes(): Int = when (this) {
    AiToolSource.Field -> R.string.ai_tool_source_field
    AiToolSource.Clipboard -> R.string.ai_tool_source_clipboard
    AiToolSource.Request -> R.string.ai_tool_source_request
}

internal val AiProvider.labelRes: Int
    get() = when (this) {
        AiProvider.OpenCode -> R.string.ai_provider_opencode
        AiProvider.OpenCodeGo -> R.string.ai_provider_opencode_go
        AiProvider.Gemini -> R.string.ai_provider_gemini
        AiProvider.OpenAi -> R.string.ai_provider_openai
        AiProvider.Anthropic -> R.string.ai_provider_anthropic
        AiProvider.OpenRouter -> R.string.ai_provider_openrouter
        AiProvider.DeepSeek -> R.string.ai_provider_deepseek
        AiProvider.Groq -> R.string.ai_provider_groq
        AiProvider.Custom -> R.string.ai_provider_custom
    }

private val AiProvider.detailRes: Int
    get() = when (this) {
        AiProvider.OpenCode -> R.string.ai_provider_opencode_detail
        AiProvider.OpenCodeGo -> R.string.ai_provider_opencode_go_detail
        AiProvider.Gemini -> R.string.ai_provider_gemini_detail
        AiProvider.OpenAi -> R.string.ai_provider_openai_detail
        AiProvider.Anthropic -> R.string.ai_provider_anthropic_detail
        AiProvider.OpenRouter -> R.string.ai_provider_openrouter_detail
        AiProvider.DeepSeek -> R.string.ai_provider_deepseek_detail
        AiProvider.Groq -> R.string.ai_provider_groq_detail
        AiProvider.Custom -> R.string.ai_provider_custom_detail
    }

private fun TranslateTarget.labelRes(): Int = when (this) {
    TranslateTarget.Auto -> R.string.translate_target_auto
    TranslateTarget.English -> R.string.translate_target_english
    TranslateTarget.Arabic -> R.string.translate_target_arabic
}

private val AiProvider.keyHint: String
    get() = when (this) {
        AiProvider.OpenCode, AiProvider.OpenCodeGo -> "oc_sk_..."
        AiProvider.Gemini -> "AIza..."
        AiProvider.Anthropic -> "sk-ant-..."
        AiProvider.OpenAi -> "sk-..."
        AiProvider.OpenRouter -> "sk-or-..."
        AiProvider.DeepSeek -> "sk-..."
        AiProvider.Groq -> "gsk_..."
        AiProvider.Custom -> "sk-..."
    }

/** Settings › AI: dictation polish, multi-provider endpoint, writing assistant, auto-check, style learning, usage & test. */
@Composable
internal fun AiSettingsPage(
    ai: AiPreferences,
    revision: Int,
    openProviders: () -> Unit,
    openModels: () -> Unit,
    openTools: () -> Unit,
    openSettingsAgent: () -> Unit,
    typing: ly.anoma.hex.typing.TypingPreferences? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val enabled = remember(revision) { ai.enabled }
    val provider = remember(revision) { ai.provider }
    val model = remember(revision) { ai.model }
    val hasKey = remember(revision) { ai.hasKey }
    val customBaseUrl = remember(revision) { ai.customBaseUrl }
    val assistant = remember(revision) { ai.assistant }
    val autoCheck = remember(revision) { ai.autoCheck }
    val learn = remember(revision) { ai.learn }
    val processText = remember(revision) { ai.processText }
    val config = remember(revision) { ai.tools }
    val usage = remember(revision) { ai.usage() }
    val visibleTools = remember(revision, config) { AiToolCatalog.visible(config).size }
    val totalTools = remember(revision, config) { AiToolCatalog.all(config).size }

    var keyDraft by remember { mutableStateOf("") }
    var customUrlDraft by remember(provider, revision) { mutableStateOf(ai.customBaseUrl) }
    var customUrlInvalid by remember { mutableStateOf(false) }
    var instructionDraft by remember { mutableStateOf(ai.instruction) }
    var aboutDraft by remember { mutableStateOf(ai.about) }
    var examplesCount by remember { mutableIntStateOf(0) }
    var confirmingClearExamples by remember { mutableStateOf(false) }
    var confirmingResetUsage by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testMessage by remember { mutableStateOf<String?>(null) }
    var testToken by remember { mutableStateOf<CancelToken?>(null) }

    LaunchedEffect(revision) {
        examplesCount = withContext(Dispatchers.IO) { AiExamplesFile.count(context) }
    }
    DisposableEffect(Unit) {
        onDispose { testToken?.cancel() }
    }

    val ink = colorResource(R.color.ink)

    // --- Natural-language settings assistant ---
    val agentState = HexSettingsAdapter.settingsAgentState(
        aiEnabled = enabled,
        aiAssistant = assistant,
        hasKey = hasKey,
        hasBaseUrl = ai.baseUrl.isNotBlank(),
        model = model,
    )
    SettingsAgentHeroCard(
        state = agentState,
        providerLabel = stringResource(provider.labelRes),
        highlighted = remember(revision) { ai.highlightSettingsAgent },
        onClick = openSettingsAgent,
    )

    // --- Dictation polish & selected provider ---
    Card {
        Toggle(stringResource(R.string.ai_enable), stringResource(R.string.ai_enable_detail), enabled, noteLines = Int.MAX_VALUE,
            titleLines = 2) {
            ai.enabled = it
        }
        Rule()
        Entry(
            title = stringResource(R.string.ai_provider),
            note = stringResource(provider.detailRes),
            value = stringResource(provider.labelRes),
            action = openProviders,
            titleLines = 1,
            noteLines = 2,
        )
        Rule()
        Entry(stringResource(R.string.ai_model), model.ifBlank { stringResource(R.string.ai_model_none_selected) },
            value = stringResource(R.string.ai_model_choose), action = openModels, titleLines = 2)
    }
    if (provider == AiProvider.Custom) {
        Card {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Label(stringResource(R.string.ai_custom_url), weight = FontWeight.Medium)
                Label(stringResource(R.string.ai_custom_url_detail), size = 13, muted = true, lines = Int.MAX_VALUE)
                Spacer(Modifier.height(8.dp))
                BasicTextField(
                    value = customUrlDraft,
                    onValueChange = { customUrlDraft = it; customUrlInvalid = false },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 16.sp),
                    cursorBrush = SolidColor(ink),
                    decorationBox = { field ->
                        Box {
                            if (customUrlDraft.isEmpty()) Label("https://", muted = true)
                            field()
                        }
                    },
                )
                if (customUrlInvalid) {
                    Spacer(Modifier.height(4.dp))
                    Label(stringResource(R.string.ai_custom_url_invalid), size = 13, muted = true, lines = 2)
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Action(stringResource(R.string.ai_model_manual_save)) {
                        val clean = AiProvider.normalizeCustomBaseUrl(customUrlDraft)
                        if (clean == null) {
                            customUrlInvalid = true
                        } else {
                            ai.customBaseUrl = clean
                            customUrlDraft = clean
                            customUrlInvalid = false
                        }
                    }
                }
            }
        }
    }
    // --- API key ---
    Card {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Label(stringResource(R.string.ai_key) + " · " + stringResource(provider.labelRes), weight = FontWeight.Medium)
            Label(stringResource(if (hasKey) R.string.ai_key_saved else R.string.ai_key_missing),
                size = 13, muted = true, lines = Int.MAX_VALUE)
            Spacer(Modifier.height(8.dp))
            BasicTextField(value = keyDraft, onValueChange = { keyDraft = it }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 16.sp),
                cursorBrush = SolidColor(ink), decorationBox = { field ->
                    Box {
                        if (keyDraft.isEmpty()) Label(provider.keyHint, muted = true)
                        field()
                    }
                })
            if (provider == AiProvider.Custom && customBaseUrl.isBlank() && hasKey) {
                Spacer(Modifier.height(4.dp))
                Label(stringResource(R.string.ai_custom_url_missing), size = 13, muted = true, lines = 2)
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (hasKey) Action(stringResource(R.string.ai_key_clear)) { ai.clearKey(); keyDraft = "" }
                Action(stringResource(R.string.ai_key_save)) {
                    if (keyDraft.isNotBlank() && ai.saveKey(keyDraft)) keyDraft = ""
                }
            }
        }
    }
    // --- Skill instruction ---
    Card {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Label(stringResource(R.string.ai_instruction), weight = FontWeight.Medium)
            Label(stringResource(R.string.ai_instruction_detail), size = 13, muted = true, lines = Int.MAX_VALUE)
            Spacer(Modifier.height(6.dp))
            BasicTextField(value = instructionDraft, onValueChange = { instructionDraft = it; ai.instruction = it },
                maxLines = 4, modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 16.sp),
                cursorBrush = SolidColor(ink), decorationBox = { field ->
                    Box { if (instructionDraft.isEmpty()) Label(stringResource(R.string.ai_instruction_hint), muted = true); field() }
                })
        }
    }

    // --- Writing assistant, auto-check, style learning, about ---
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(stringResource(R.string.ai_assistant_section), muted = true, size = 14,
            mod = Modifier.padding(start = 16.dp))
        Card {
            Toggle(stringResource(R.string.ai_assistant_enable), stringResource(R.string.ai_assistant_enable_detail),
                assistant, noteLines = Int.MAX_VALUE, titleLines = 2) {
                ai.assistant = it
            }
            Rule()
            Entry(
                stringResource(R.string.ai_tools_title),
                stringResource(R.string.ai_tools_summary, formatInt(visibleTools.toLong()), formatInt(totalTools.toLong())),
                action = openTools,
                titleLines = 2,
            )
            Rule()
            Toggle(
                stringResource(R.string.ai_autocheck_enable),
                stringResource(if (assistant) R.string.ai_autocheck_enable_detail else R.string.ai_autocheck_needs_assistant),
                autoCheck && assistant,
                enabled = assistant,
                noteLines = Int.MAX_VALUE,
                titleLines = 2,
            ) {
                ai.autoCheck = it
            }
            Rule()
            Toggle(stringResource(R.string.ai_learn_enable), stringResource(R.string.ai_learn_enable_detail),
                learn, noteLines = Int.MAX_VALUE, titleLines = 2) {
                ai.learn = it
            }
            Rule()
            Toggle(stringResource(R.string.process_text_toggle_title), stringResource(R.string.process_text_toggle_detail),
                processText, noteLines = Int.MAX_VALUE, titleLines = 2) {
                ai.processText = it
                ProcessTextMenu.setEnabled(context, it)
            }
            if (typing != null) {
                val longPressTranslate = remember(revision) { typing.translateLongPressEnter }
                val translateTarget = remember(revision) { typing.translateTarget }
                Rule()
                Toggle(
                    title = stringResource(R.string.keyboard_enter_translate_title),
                    note = stringResource(R.string.keyboard_enter_translate_detail),
                    on = longPressTranslate,
                    noteLines = Int.MAX_VALUE,
                    titleLines = 2,
                ) {
                    typing.translateLongPressEnter = it
                }
                Rule()
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Label(stringResource(R.string.translate_target_title), weight = FontWeight.Medium)
                    Label(stringResource(R.string.translate_target_detail), size = 13, muted = true, lines = Int.MAX_VALUE)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TranslateTarget.entries.forEach { target ->
                            SegmentChip(
                                text = stringResource(target.labelRes()),
                                active = target == translateTarget,
                                mod = Modifier.weight(1f),
                                onClick = { typing.translateTarget = target },
                            )
                        }
                    }
                }
            }
            Rule()
            if (confirmingClearExamples) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Label(stringResource(R.string.ai_examples_clear_confirm), size = 14, lines = 2)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Action(stringResource(R.string.ai_cancel)) { confirmingClearExamples = false }
                        Action(stringResource(R.string.ai_examples_clear_action)) {
                            scope.launch {
                                withContext(Dispatchers.IO) { AiExamplesFile.clear(context) }
                                examplesCount = 0
                                confirmingClearExamples = false
                            }
                        }
                    }
                }
            } else {
                Entry(
                    stringResource(R.string.ai_examples_clear),
                    note = stringResource(R.string.ai_examples_count, formatInt(examplesCount.toLong())),
                    value = "",
                    action = if (examplesCount > 0) ({ confirmingClearExamples = true }) else null,
                    titleLines = 2,
                )
            }
            Rule()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Label(stringResource(R.string.ai_about), weight = FontWeight.Medium)
                Label(stringResource(R.string.ai_about_detail), size = 13, muted = true, lines = Int.MAX_VALUE)
                Spacer(Modifier.height(6.dp))
                BasicTextField(
                    value = aboutDraft,
                    onValueChange = { raw ->
                        if (raw.length <= AiToolCatalog.MAX_ABOUT_LENGTH) {
                            aboutDraft = raw
                            ai.about = raw
                        }
                    },
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 16.sp),
                    cursorBrush = SolidColor(ink),
                    decorationBox = { field ->
                        Box {
                            if (aboutDraft.isEmpty()) Label(stringResource(R.string.ai_about_hint), muted = true)
                            field()
                        }
                    },
                )
                Spacer(Modifier.height(4.dp))
                Label(
                    stringResource(
                        R.string.ai_about_counter,
                        formatInt(aboutDraft.length.toLong()),
                        formatInt(AiToolCatalog.MAX_ABOUT_LENGTH.toLong()),
                    ),
                    size = 12,
                    muted = true,
                    mod = Modifier.align(Alignment.End),
                )
            }
        }
    }

    // --- Monthly usage ---
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(stringResource(R.string.ai_usage_section), muted = true, size = 14,
            mod = Modifier.padding(start = 16.dp))
        Card {
            Entry(
                stringResource(R.string.ai_usage_month, usage.month),
                note = stringResource(
                    R.string.ai_usage_detail,
                    formatInt(usage.requests.toLong()),
                    formatInt(usage.tokensIn),
                    formatInt(usage.tokensOut),
                ),
                value = "",
                action = null,
                titleLines = 2,
                noteLines = Int.MAX_VALUE,
            )
            Rule()
            if (confirmingResetUsage) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Label(stringResource(R.string.ai_usage_reset_confirm), size = 14, lines = 2)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Action(stringResource(R.string.ai_cancel)) { confirmingResetUsage = false }
                        Action(stringResource(R.string.ai_usage_reset_action)) {
                            ai.resetUsage()
                            confirmingResetUsage = false
                        }
                    }
                }
            } else {
                val hasUsage = usage.requests > 0 || usage.tokensIn > 0L || usage.tokensOut > 0L
                Entry(
                    stringResource(R.string.ai_usage_reset),
                    value = "",
                    action = if (hasUsage) ({ confirmingResetUsage = true }) else null,
                )
            }
        }
    }

    // --- Connection test ---
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(stringResource(R.string.ai_test_section), muted = true, size = 14,
            mod = Modifier.padding(start = 16.dp))
        Card {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Label(stringResource(R.string.ai_test_button), weight = FontWeight.Medium)
                Label(stringResource(R.string.ai_test_detail), size = 13, muted = true, lines = Int.MAX_VALUE)
                testMessage?.let { msg ->
                    Spacer(Modifier.height(6.dp))
                    Label(msg, size = 14, lines = Int.MAX_VALUE)
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (testing) {
                        Action(stringResource(R.string.ai_cancel)) {
                            testToken?.cancel()
                            testToken = null
                            testing = false
                            testMessage = context.getString(R.string.ai_error_cancelled)
                        }
                    }
                    Action(stringResource(if (testing) R.string.ai_test_running else R.string.ai_test_button)) {
                        if (!testing) {
                            testToken?.cancel()
                            val token = CancelToken()
                            testToken = token
                            testing = true
                            testMessage = null
                            scope.launch {
                                val options = withContext(Dispatchers.IO) { ai.requestOptions() }
                                if (options == null || options.model.isBlank()) {
                                    testing = false; testToken = null
                                    testMessage = context.getString(AiErrorKind.NotConfigured.messageRes)
                                    return@launch
                                }
                                val config = ai.tools
                                val fix = AiToolCatalog.byId("fix", config) ?: AiToolCatalog.builtIn.first()
                                val system = AiPrompts.systemPrompt(AiToolCatalog.promptFor(fix, config), fix.source)
                                val result = withContext(Dispatchers.IO) {
                                    OpenCodeClient.complete(
                                        ai = options,
                                        system = system,
                                        user = "Helo, how are yuo today?",
                                        token = token,
                                        retryBusy = false,
                                    )
                                }
                                if (token.isCancelled) return@launch
                                testing = false
                                testToken = null
                                when (result) {
                                    is AiCallResult.Success -> {
                                        withContext(Dispatchers.IO) { ai.recordUsage(result.tokensIn, result.tokensOut) }
                                        testMessage = context.getString(
                                            R.string.ai_test_ok,
                                            options.model,
                                            formatInt(result.ms),
                                        )
                                    }
                                    is AiCallResult.Failure -> {
                                        if (result.kind != AiErrorKind.Cancelled) {
                                            testMessage = context.getString(result.kind.messageRes)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Labs › OpenCode AI › Assistant tools: show/hide, edit prompts, and manage custom tools. */
@Composable
internal fun AiToolsPage(ai: AiPreferences, revision: Int) {
    val context = LocalContext.current
    val config = remember(revision) { ai.tools }
    val ink = colorResource(R.color.ink)
    val builtInNames = remember(context) {
        AiToolCatalog.builtIn.map { context.getString(it.labelRes).trim().lowercase(Locale.ROOT) }.toSet()
    }

    var editingBuiltInId by remember { mutableStateOf<String?>(null) }
    var promptDraft by remember { mutableStateOf("") }
    var promptError by remember { mutableStateOf(false) }

    var addingCustom by remember { mutableStateOf(false) }
    var editingCustomId by remember { mutableStateOf<String?>(null) }
    var deletingCustomId by remember { mutableStateOf<String?>(null) }
    var customNameDraft by remember { mutableStateOf("") }
    var customPromptDraft by remember { mutableStateOf("") }
    var customInvalid by remember { mutableStateOf(false) }
    var confirmingReset by remember { mutableStateOf(false) }

    // Custom tools section
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(stringResource(R.string.ai_tools_custom_section), muted = true, size = 14,
            mod = Modifier.padding(start = 16.dp))
        Card {
            if (config.custom.isNotEmpty()) {
                config.custom.forEachIndexed { index, custom ->
                    if (index != 0) Rule()
                    val visible = custom.id !in config.hidden
                    Toggle(
                        custom.name,
                        custom.prompt,
                        visible,
                        noteLines = 1,
                        titleLines = 1,
                    ) { on ->
                        val nextHidden = if (on) config.hidden - custom.id else config.hidden + custom.id
                        ai.tools = config.copy(hidden = nextHidden)
                    }
                    if (editingCustomId == custom.id) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                            BasicTextField(
                                value = customNameDraft,
                                onValueChange = {
                                    if (it.length <= AiToolCatalog.MAX_NAME_LENGTH) {
                                        customNameDraft = it
                                        customInvalid = false
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 16.sp),
                                cursorBrush = SolidColor(ink),
                                decorationBox = { field ->
                                    Box {
                                        if (customNameDraft.isEmpty()) Label(stringResource(R.string.ai_tool_custom_name_hint), muted = true)
                                        field()
                                    }
                                },
                            )
                            Spacer(Modifier.height(6.dp))
                            BasicTextField(
                                value = customPromptDraft,
                                onValueChange = {
                                    if (it.length <= AiToolCatalog.MAX_PROMPT_LENGTH) {
                                        customPromptDraft = it
                                        customInvalid = false
                                    }
                                },
                                maxLines = 4,
                                modifier = Modifier.fillMaxWidth(),
                                textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 15.sp),
                                cursorBrush = SolidColor(ink),
                                decorationBox = { field ->
                                    Box {
                                        if (customPromptDraft.isEmpty()) Label(stringResource(R.string.ai_tool_custom_prompt_hint), muted = true)
                                        field()
                                    }
                                },
                            )
                            if (customInvalid) {
                                Spacer(Modifier.height(4.dp))
                                Label(stringResource(R.string.ai_tool_custom_invalid), size = 13, muted = true, lines = 2)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                Action(stringResource(R.string.ai_cancel)) {
                                    editingCustomId = null; customInvalid = false
                                }
                                Action(stringResource(R.string.ai_tool_save)) {
                                    if (!AiToolCatalog.isValidCustom(
                                            customNameDraft,
                                            customPromptDraft,
                                            config.custom,
                                            editingId = custom.id,
                                            existingBuiltInNames = builtInNames,
                                        )
                                    ) {
                                        customInvalid = true
                                    } else {
                                        val updated = config.custom.map { item ->
                                            if (item.id == custom.id) {
                                                item.copy(name = customNameDraft.trim(), prompt = customPromptDraft.trim())
                                            } else item
                                        }
                                        ai.tools = config.copy(custom = updated)
                                        editingCustomId = null; customInvalid = false
                                    }
                                }
                            }
                        }
                    } else if (deletingCustomId == custom.id) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Label(
                                stringResource(R.string.ai_tool_delete_confirm, custom.name),
                                size = 14,
                                lines = 2,
                                mod = Modifier.weight(1f),
                            )
                            Action(stringResource(R.string.ai_cancel)) { deletingCustomId = null }
                            Action(stringResource(R.string.ai_tool_delete)) {
                                val nextHidden = config.hidden - custom.id
                                ai.tools = config.copy(
                                    custom = config.custom.filterNot { it.id == custom.id },
                                    hidden = nextHidden,
                                )
                                deletingCustomId = null
                            }
                        }
                    } else {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            Action(stringResource(R.string.ai_tool_edit)) {
                                deletingCustomId = null
                                addingCustom = false
                                editingCustomId = custom.id
                                customNameDraft = custom.name
                                customPromptDraft = custom.prompt
                                customInvalid = false
                            }
                            Action(stringResource(R.string.ai_tool_delete)) {
                                editingCustomId = null
                                deletingCustomId = custom.id
                            }
                        }
                    }
                }
            }
            Rule()
            if (addingCustom) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                    BasicTextField(
                        value = customNameDraft,
                        onValueChange = {
                            if (it.length <= AiToolCatalog.MAX_NAME_LENGTH) {
                                customNameDraft = it
                                customInvalid = false
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 16.sp),
                        cursorBrush = SolidColor(ink),
                        decorationBox = { field ->
                            Box {
                                if (customNameDraft.isEmpty()) Label(stringResource(R.string.ai_tool_custom_name_hint), muted = true)
                                field()
                            }
                        },
                    )
                    Spacer(Modifier.height(6.dp))
                    BasicTextField(
                        value = customPromptDraft,
                        onValueChange = {
                            if (it.length <= AiToolCatalog.MAX_PROMPT_LENGTH) {
                                customPromptDraft = it
                                customInvalid = false
                            }
                        },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 15.sp),
                        cursorBrush = SolidColor(ink),
                        decorationBox = { field ->
                            Box {
                                if (customPromptDraft.isEmpty()) Label(stringResource(R.string.ai_tool_custom_prompt_hint), muted = true)
                                field()
                            }
                        },
                    )
                    if (customInvalid) {
                        Spacer(Modifier.height(4.dp))
                        Label(stringResource(R.string.ai_tool_custom_invalid), size = 13, muted = true, lines = 2)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Action(stringResource(R.string.ai_cancel)) {
                            addingCustom = false; customInvalid = false
                        }
                        Action(stringResource(R.string.ai_tool_save)) {
                            if (!AiToolCatalog.isValidCustom(
                                    customNameDraft,
                                    customPromptDraft,
                                    config.custom,
                                    editingId = null,
                                    existingBuiltInNames = builtInNames,
                                )
                            ) {
                                customInvalid = true
                            } else {
                                val id = "custom_" + UUID.randomUUID().toString().take(8)
                                val item = CustomAiTool(id, customNameDraft.trim(), customPromptDraft.trim())
                                ai.tools = config.copy(custom = config.custom + item)
                                addingCustom = false; customInvalid = false
                            }
                        }
                    }
                }
            } else if (config.custom.size >= AiToolCatalog.MAX_CUSTOM_TOOLS) {
                Entry(
                    stringResource(R.string.ai_tool_custom_limit, formatInt(AiToolCatalog.MAX_CUSTOM_TOOLS.toLong())),
                    value = "",
                    action = null,
                    titleLines = 2,
                )
            } else {
                Entry(
                    stringResource(R.string.ai_tool_add_custom),
                    value = "",
                    action = {
                        editingCustomId = null; deletingCustomId = null
                        customNameDraft = ""; customPromptDraft = ""; customInvalid = false
                        addingCustom = true
                    },
                )
            }
        }
    }

    // Built-in tools section
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(stringResource(R.string.ai_tools_builtin_section), muted = true, size = 14,
            mod = Modifier.padding(start = 16.dp))
        Card {
            AiToolCatalog.builtIn.forEachIndexed { index, tool ->
                if (index != 0) Rule()
                val visible = tool.id !in config.hidden
                val overridden = !config.prompts[tool.id].isNullOrBlank()
                val sourceLabel = stringResource(tool.source.labelRes())
                val note = if (overridden) sourceLabel + " · " + stringResource(R.string.ai_tool_prompt_edited) else sourceLabel
                Toggle(
                    stringResource(tool.labelRes),
                    note,
                    visible,
                    noteLines = 1,
                    titleLines = 1,
                ) { on ->
                    val nextHidden = if (on) config.hidden - tool.id else config.hidden + tool.id
                    ai.tools = config.copy(hidden = nextHidden)
                }
                if (editingBuiltInId == tool.id) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        BasicTextField(
                            value = promptDraft,
                            onValueChange = {
                                if (it.length <= AiToolCatalog.MAX_PROMPT_LENGTH) {
                                    promptDraft = it
                                    promptError = false
                                }
                            },
                            maxLines = 6,
                            modifier = Modifier.fillMaxWidth(),
                            textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 15.sp),
                            cursorBrush = SolidColor(ink),
                        )
                        if (tool.id == "translate") {
                            Spacer(Modifier.height(4.dp))
                            Label(stringResource(R.string.ai_tool_translate_hint), size = 12, muted = true, lines = 2)
                        }
                        if (promptError) {
                            Spacer(Modifier.height(4.dp))
                            Label(stringResource(R.string.ai_tool_custom_invalid), size = 13, muted = true, lines = 2)
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Action(stringResource(R.string.ai_tool_restore_prompt)) {
                                ai.tools = config.copy(prompts = config.prompts - tool.id)
                                editingBuiltInId = null; promptError = false
                            }
                            Spacer(Modifier.weight(1f))
                            Action(stringResource(R.string.ai_cancel)) { editingBuiltInId = null; promptError = false }
                            Action(stringResource(R.string.ai_tool_save)) {
                                val clean = promptDraft.trim()
                                if (clean.isEmpty()) {
                                    promptError = true
                                } else {
                                    val nextPrompts = if (clean == tool.prompt) config.prompts - tool.id
                                    else config.prompts + (tool.id to clean)
                                    ai.tools = config.copy(prompts = nextPrompts)
                                    editingBuiltInId = null; promptError = false
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Action(stringResource(R.string.ai_tool_edit_prompt)) {
                            addingCustom = false; editingCustomId = null
                            editingBuiltInId = tool.id
                            promptDraft = config.prompts[tool.id] ?: tool.prompt
                            promptError = false
                        }
                    }
                }
            }
        }
    }

    // Restore defaults
    Card {
        if (confirmingReset) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                Label(stringResource(R.string.ai_tools_reset_confirm), size = 14, lines = 3)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Action(stringResource(R.string.ai_cancel)) { confirmingReset = false }
                    Action(stringResource(R.string.ai_tools_reset_action)) {
                        ai.tools = AiToolConfig.EMPTY
                        editingBuiltInId = null; editingCustomId = null; addingCustom = false; deletingCustomId = null
                        confirmingReset = false
                    }
                }
            }
        } else {
            Entry(
                stringResource(R.string.ai_tools_reset_all),
                value = "",
                action = if (config != AiToolConfig.EMPTY) ({ confirmingReset = true }) else null,
                titleLines = 2,
            )
        }
    }
}

/** Lists all supported AI providers; switching preserves each provider's encrypted key and model. */
@Composable
internal fun AiProvidersPage(ai: AiPreferences, revision: Int, onPick: () -> Unit) {
    val selected = remember(revision) { ai.provider }
    val keyFlags = remember(revision) { AiProvider.entries.associateWith { ai.hasKeyFor(it) } }
    Card {
        AiProvider.entries.forEachIndexed { index, provider ->
            if (index != 0) Rule()
            val note = stringResource(provider.detailRes) +
                if (keyFlags[provider] == true) " · " + stringResource(R.string.ai_provider_saved_key) else ""
            Entry(
                title = stringResource(provider.labelRes),
                note = note,
                value = if (provider == selected) "✓" else "",
                action = { ai.provider = provider; onPick() },
                titleLines = 1,
                noteLines = 3,
            )
        }
    }
}

/** Fetches chat-completions models for the selected AI provider and lets the user pick or type one. */
@Composable
internal fun AiModelsPage(ai: AiPreferences, revision: Int, onPick: () -> Unit) {
    val selected = remember(revision) { ai.model }
    val provider = remember(revision) { ai.provider }
    var draft by remember(selected, provider) { mutableStateOf(selected) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var models by remember { mutableStateOf<List<AiModel>>(emptyList()) }
    var token by remember { mutableStateOf<CancelToken?>(null) }
    val ink = colorResource(R.color.ink)
    DisposableEffect(Unit) {
        onDispose { token?.cancel() }
    }
    LaunchedEffect(revision) {
        token?.cancel()
        loading = true; failed = false
        val t = CancelToken()
        token = t
        val options = withContext(Dispatchers.IO) { ai.requestOptions() }
        if (options == null) {
            failed = true; loading = false
        } else {
            val result = withContext(Dispatchers.IO) { OpenCodeClient.fetchModels(options, t) }
            if (token !== t || t.isCancelled) return@LaunchedEffect
            result.onSuccess { models = it; loading = false }.onFailure { failed = true; loading = false }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Label(stringResource(R.string.ai_model_manual), weight = FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 16.sp),
                    cursorBrush = SolidColor(ink),
                    decorationBox = { field ->
                        Box {
                            if (draft.isEmpty()) Label(stringResource(R.string.ai_model_manual_hint), muted = true)
                            field()
                        }
                    },
                )
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Action(stringResource(R.string.ai_model_manual_save)) {
                        val clean = draft.trim()
                        if (clean.isNotEmpty()) {
                            ai.model = clean
                            onPick()
                        }
                    }
                }
            }
        }
        when {
            loading -> Card { Entry(stringResource(R.string.ai_model_loading)) }
            failed -> Card { Entry(stringResource(if (provider == AiProvider.Custom && ai.baseUrl.isBlank()) R.string.ai_custom_url_missing else R.string.ai_model_failed), titleLines = 3) }
            models.isEmpty() -> Card { Entry(stringResource(R.string.ai_model_none), titleLines = 2) }
            else -> Card {
                models.forEachIndexed { index, model ->
                    if (index != 0) Rule()
                    Entry(model.name, note = model.id.takeIf { it != model.name }, value = if (model.id == selected) "✓" else "",
                        action = { ai.model = model.id; onPick() }, titleLines = 2)
                }
            }
        }
    }
}
