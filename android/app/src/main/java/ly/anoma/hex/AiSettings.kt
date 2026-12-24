package ly.anoma.hex

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ly.anoma.hex.speech.AiModel
import ly.anoma.hex.speech.AiPreferences
import ly.anoma.hex.speech.OpenCodeClient

/** Labs › OpenCode AI: enable polish, choose OpenCode / Go, save the encrypted API key, model and skill instruction. */
@Composable
internal fun AiSettingsPage(ai: AiPreferences, revision: Int, openModels: () -> Unit) {
    val enabled = remember(revision) { ai.enabled }
    val useGo = remember(revision) { ai.useGo }
    val model = remember(revision) { ai.model }
    val hasKey = remember(revision) { ai.hasKey }
    var keyDraft by remember { mutableStateOf("") }
    var instructionDraft by remember { mutableStateOf(ai.instruction) }
    val ink = colorResource(R.color.ink)

    Card {
        Toggle(stringResource(R.string.ai_enable), stringResource(R.string.ai_enable_detail), enabled, noteLines = Int.MAX_VALUE,
            titleLines = 2) {
            ai.enabled = it
        }
        Rule()
        Toggle(stringResource(R.string.ai_go), stringResource(R.string.ai_go_detail), useGo, noteLines = Int.MAX_VALUE,
            titleLines = 2) {
            ai.useGo = it
        }
        Rule()
        Entry(stringResource(R.string.ai_model), model.ifBlank { stringResource(R.string.ai_model_none_selected) },
            value = stringResource(R.string.ai_model_choose), action = openModels, titleLines = 2)
    }
    Card {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Label(stringResource(R.string.ai_key), weight = FontWeight.Medium)
            Label(stringResource(if (hasKey) R.string.ai_key_saved else R.string.ai_key_missing),
                size = 13, muted = true, lines = Int.MAX_VALUE)
            Spacer(Modifier.height(8.dp))
            BasicTextField(value = keyDraft, onValueChange = { keyDraft = it }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 16.sp),
                cursorBrush = SolidColor(ink), decorationBox = { field ->
                    Box { if (keyDraft.isEmpty()) Label(stringResource(R.string.ai_key_hint), muted = true); field() }
                })
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (hasKey) Action(stringResource(R.string.ai_key_clear)) { ai.clearKey(); keyDraft = "" }
                Action(stringResource(R.string.ai_key_save)) {
                    if (keyDraft.isNotBlank() && ai.saveKey(keyDraft)) keyDraft = ""
                }
            }
        }
    }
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
}

/** Fetches chat-completions models for the selected OpenCode endpoint and lets the user pick one. */
@Composable
internal fun AiModelsPage(ai: AiPreferences, revision: Int, onPick: () -> Unit) {
    val selected = remember(revision) { ai.model }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var models by remember { mutableStateOf<List<AiModel>>(emptyList()) }
    LaunchedEffect(ai.useGo, ai.hasKey) {
        loading = true; failed = false
        val options = ai.requestOptions()
        if (options == null) {
            failed = true; loading = false
        } else {
            val result = withContext(Dispatchers.IO) { OpenCodeClient.fetchModels(options) }
            result.onSuccess { models = it; loading = false }.onFailure { failed = true; loading = false }
        }
    }
    when {
        loading -> Card { Entry(stringResource(R.string.ai_model_loading)) }
        failed -> Card { Entry(stringResource(R.string.ai_model_failed), titleLines = 3) }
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
