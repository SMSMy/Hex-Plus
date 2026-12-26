package ly.anoma.hex

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ly.anoma.hex.speech.AiCallResult
import ly.anoma.hex.speech.AiErrorKind
import ly.anoma.hex.speech.AiPreferences
import ly.anoma.hex.speech.AiPrompts
import ly.anoma.hex.speech.AiToolCatalog
import ly.anoma.hex.speech.CancelToken
import ly.anoma.hex.speech.OpenCodeClient

/** Toggles the two `ACTION_PROCESS_TEXT` activity aliases (Fix & Translate) in Android's text selection menu. */
internal object ProcessTextMenu {
    private val ALIASES = listOf("ProcessTextFix", "ProcessTextTranslate")

    private fun component(context: Context, alias: String) =
        ComponentName(context.packageName, "ly.anoma.hex.$alias")

    fun enabled(context: Context): Boolean = ALIASES.any { alias ->
        context.packageManager.getComponentEnabledSetting(component(context, alias)) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    }

    fun setEnabled(context: Context, on: Boolean) {
        for (alias in ALIASES) {
            runCatching {
                context.packageManager.setComponentEnabledSetting(
                    component(context, alias),
                    if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }
}

/** Handles Android's `ACTION_PROCESS_TEXT` selection menu (Fix / Translate via OpenCode).
 * Registered behind opt-in aliases disabled by default in the manifest. */
class ProcessTextActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val input = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty()
        val readOnly = intent.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, false)
        val alias = runCatching { componentName.className.substringAfterLast('.') }.getOrDefault("ProcessTextFix")
        val isTranslate = alias == "ProcessTextTranslate"
        if (input.isBlank()) {
            finish()
            return
        }
        setResult(RESULT_CANCELED)

        setContent {
            HexTheme {
                ProcessTextSheet(
                    input = input,
                    readOnly = readOnly,
                    isTranslate = isTranslate,
                    onApply = { resultText ->
                        setResult(
                            RESULT_OK,
                            Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, resultText),
                        )
                        finish()
                    },
                    onCancel = { finish() },
                )
            }
        }
    }
}

@Composable
private fun ProcessTextSheet(
    input: String,
    readOnly: Boolean,
    isTranslate: Boolean,
    onApply: (String) -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ai = remember { AiPreferences(context) }
    var processing by remember { mutableStateOf(true) }
    var result by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    val token = remember { CancelToken() }

    DisposableEffect(Unit) { onDispose { token.cancel() } }

    LaunchedEffect(input, isTranslate) {
        processing = true; errorText = null; result = null
        val options = withContext(Dispatchers.IO) { ai.requestOptions() }?.takeIf { it.model.isNotBlank() }
        if (options == null) {
            processing = false
            errorText = context.getString(AiErrorKind.NotConfigured.messageRes)
            return@LaunchedEffect
        }
        val toolId = if (isTranslate) "translate" else "fix"
        val tool = AiToolCatalog.byId(toolId, ai.tools)
        val config = ai.tools
        val targetLang = if (isTranslate) "English (if Arabic) or Arabic (if English)" else "English"
        val prompt = if (tool != null) AiToolCatalog.promptFor(tool, config, targetLang)
            else if (isTranslate) AiPrompts.translationPrompt(targetLang) else "Correct spelling, punctuation and clear grammar only."
        val system = AiPrompts.systemPrompt(prompt, ly.anoma.hex.speech.AiToolSource.Field)
        val res = withContext(Dispatchers.IO) {
            OpenCodeClient.complete(
                ai = options,
                system = system,
                user = input,
                token = token,
                retryBusy = true,
                readTimeoutMs = 20_000,
                maxTotalMs = 35_000,
            )
        }
        if (token.isCancelled) return@LaunchedEffect
        processing = false
        when (res) {
            is AiCallResult.Success -> {
                withContext(Dispatchers.IO) { ai.recordUsage(res.tokensIn, res.tokensOut) }
                result = res.text.trim()
            }
            is AiCallResult.Failure -> {
                if (res.kind != AiErrorKind.Cancelled) errorText = context.getString(res.kind.messageRes)
            }
        }
    }

    Surface(Modifier.fillMaxSize().background(colorResource(R.color.page))) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(if (isTranslate) R.string.process_text_translate_title else R.string.process_text_fix_title),
                color = colorResource(R.color.ink),
                fontWeight = FontWeight.SemiBold,
                fontSize = 20.sp,
            )
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(colorResource(R.color.sheet)).padding(12.dp),
                ) {
                    Text(input, color = colorResource(R.color.quiet), fontSize = 14.sp)
                }
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(colorResource(R.color.sheet))
                        .border(1.dp, if (result != null) colorResource(R.color.toggle_on) else colorResource(R.color.rule), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                ) {
                    when {
                        processing -> Text(
                            stringResource(R.string.process_text_working),
                            color = colorResource(R.color.ink), fontSize = 15.sp,
                        )
                        errorText != null -> Text(
                            errorText!!,
                            color = colorResource(R.color.quiet), fontSize = 14.sp,
                        )
                        result != null -> Text(
                            result!!,
                            color = colorResource(R.color.ink), fontSize = 16.sp,
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(12.dp))
                        .background(colorResource(R.color.sheet))
                        .clickable(role = Role.Button, onClick = { token.cancel(); onCancel() }),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.ai_cancel), color = colorResource(R.color.ink), fontWeight = FontWeight.Medium)
                }
                val current = result
                if (current != null) {
                    Box(
                        Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(12.dp))
                            .background(colorResource(R.color.modifier))
                            .clickable(role = Role.Button) {
                                val cm = context.getSystemService(ClipboardManager::class.java)
                                cm?.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.app_name), current))
                                onCancel()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(stringResource(R.string.home_copy), color = colorResource(R.color.ink), fontWeight = FontWeight.Medium)
                    }
                    if (!readOnly) {
                        Box(
                            Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(12.dp))
                                .background(colorResource(R.color.ink))
                                .clickable(role = Role.Button) { onApply(current) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(stringResource(R.string.process_text_replace), color = colorResource(R.color.page), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
