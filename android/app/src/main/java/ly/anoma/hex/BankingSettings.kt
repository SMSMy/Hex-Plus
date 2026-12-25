package ly.anoma.hex

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import ly.anoma.hex.keyboard.BankSwitch
import ly.anoma.hex.keyboard.BankSwitchRules
import ly.anoma.hex.keyboard.LaunchableApp
import ly.anoma.hex.keyboard.TargetIme
import ly.anoma.hex.typing.TypingPreferences

/** Settings › Keyboard › Banking apps: pick banking apps that switch to the phone's keyboard on open, pick the target
 * keyboard, and pin a "Safe Open" home-screen shortcut for each selected app. */
@Composable
internal fun BankingSettingsPage(
    typing: TypingPreferences,
    revision: Int,
    askNotificationPermission: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var apps by remember { mutableStateOf<List<LaunchableApp>>(emptyList()) }
    var imes by remember { mutableStateOf<List<TargetIme>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var showAll by remember { mutableStateOf(false) }
    var showLimit by remember { mutableIntStateOf(80) }
    var canPin by remember { mutableStateOf(false) }
    var notificationsAllowed by remember { mutableStateOf(false) }
    val selected = remember(revision) { typing.bankSwitchApps }
    val targetIme = remember(revision) { typing.bankTargetIme }

    DisposableEffect(lifecycleOwner) {
        val refresh = {
            apps = BankSwitch.launchableApps(context)
            imes = BankSwitch.availableTargetImes(context, context.packageName)
            canPin = BankSwitch.canPinShortcuts(context)
            notificationsAllowed = BankSwitch.notificationsEnabled(context)
        }
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) refresh() }
        lifecycleOwner.lifecycle.addObserver(observer)
        refresh()
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val currentIme = imes.firstOrNull { it.id == targetIme } ?: imes.firstOrNull()
    val q = query.trim()
    val filteredByQuery = remember(apps, q) {
        if (q.isEmpty()) emptyList()
        else apps.filter { it.label.lowercase().contains(q.lowercase()) || it.packageName.lowercase().contains(q.lowercase()) }
    }
    val shownApps = remember(apps, selected, showAll, q) {
        when {
            q.isNotEmpty() -> filteredByQuery
            showAll -> apps
            else -> {
                val likely = apps.filter { BankSwitchRules.isLikelyBank(it.label, it.packageName) }
                val chosen = apps.filter { it.packageName in selected }
                (chosen + likely).distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Label(stringResource(R.string.banking_intro), muted = true, size = 14, lines = Int.MAX_VALUE,
            mod = Modifier.padding(horizontal = 4.dp))

        if (!notificationsAllowed) {
            Card {
                Entry(
                    title = stringResource(R.string.banking_notifications_title),
                    note = stringResource(R.string.banking_notifications_note),
                    value = stringResource(R.string.banking_allow_action),
                    action = {
                        val needsRuntime = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        if (needsRuntime) askNotificationPermission()
                        else {
                            val nm = context.getSystemService(NotificationManager::class.java)
                            if (nm != null && !nm.areNotificationsEnabled()) {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                                }
                            }
                        }
                    },
                    titleLines = 2,
                    noteLines = 4,
                )
            }
        }

        Card {
            if (imes.isEmpty()) {
                Entry(
                    title = stringResource(R.string.banking_target_title),
                    note = stringResource(R.string.banking_no_other_ime),
                    value = stringResource(R.string.banking_enable_ime_action),
                    action = { runCatching { context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) } },
                    titleLines = 2,
                    noteLines = 3,
                )
            } else {
                Entry(
                    title = stringResource(R.string.banking_target_title),
                    note = currentIme?.label,
                    value = stringResource(R.string.banking_change_action),
                    action = { context.startActivity(Intent(context, TargetImePickerActivity::class.java)) },
                    titleLines = 2,
                )
            }
        }

        Card {
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                textStyle = TextStyle(color = colorResource(R.color.ink), fontFamily = inter, fontSize = 15.sp),
                cursorBrush = SolidColor(colorResource(R.color.ink)),
                decorationBox = { field ->
                    Box {
                        if (query.isEmpty()) Label(stringResource(R.string.banking_search_hint), muted = true, size = 14)
                        field()
                    }
                },
            )
            if (q.isNotEmpty() && filteredByQuery.isEmpty()) {
                Rule()
                Entry(
                    title = stringResource(R.string.banking_no_matching_app),
                    note = stringResource(R.string.banking_no_matching_app_detail),
                    action = {
                        val pkg = q.filter { !it.isWhitespace() && it != '/' }
                        if (pkg.isNotEmpty() && pkg != context.packageName && pkg.any { it.isLetter() || it == '.' }) {
                            typing.bankSwitchApps = selected + pkg
                            query = ""
                        }
                    },
                    noteLines = 2,
                )
            }
        }

        if (shownApps.isNotEmpty()) {
            val visibleApps = if (showAll && q.isEmpty()) shownApps.take(showLimit) else shownApps
            Card {
                visibleApps.forEachIndexed { index, app ->
                    if (index != 0) Rule()
                    val chosen = app.packageName in selected
                    BankAppRow(
                        app = app,
                        checked = chosen,
                        canPin = canPin,
                        onToggle = {
                            typing.bankSwitchApps = if (chosen) selected - app.packageName else selected + app.packageName
                        },
                        onPin = {
                            if (!BankSwitch.pinSafeOpenShortcut(context, app.packageName, app.label)) {
                                Toast.makeText(context, R.string.banking_pin_unavailable, Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
                if (q.isEmpty() && showAll && visibleApps.size < shownApps.size) {
                    Rule()
                    Entry(
                        title = stringResource(R.string.banking_show_more_apps, shownApps.size - visibleApps.size),
                        action = { showLimit += 80 },
                    )
                }
                if (q.isEmpty() && !showAll) {
                    Rule()
                    Entry(
                        title = stringResource(R.string.banking_show_all_apps),
                        action = { showAll = true; showLimit = 80 },
                    )
                } else if (q.isEmpty() && showAll) {
                    Rule()
                    Entry(
                        title = stringResource(R.string.banking_show_suggested_only),
                        action = { showAll = false },
                    )
                }
            }
        }

        // Selected package names not currently launchable (e.g. temporarily disabled) stay removable.
        val missing = remember(apps, selected) { selected.filter { pkg -> apps.none { it.packageName == pkg } }.sorted() }
        if (missing.isNotEmpty() && q.isEmpty()) {
            Card {
                missing.forEachIndexed { index, pkg ->
                    if (index != 0) Rule()
                    BankAppRow(
                        app = LaunchableApp(pkg, BankSwitch.appLabel(context, pkg)),
                        checked = true,
                        canPin = canPin,
                        onToggle = { typing.bankSwitchApps = selected - pkg },
                        onPin = {
                            if (!BankSwitch.pinSafeOpenShortcut(context, pkg, BankSwitch.appLabel(context, pkg))) {
                                Toast.makeText(context, R.string.banking_pin_unavailable, Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
            }
        }

        Label(stringResource(R.string.banking_footer), muted = true, size = 13, lines = Int.MAX_VALUE,
            mod = Modifier.padding(horizontal = 4.dp))
    }
}

@Composable
private fun BankAppRow(
    app: LaunchableApp,
    checked: Boolean,
    canPin: Boolean,
    onToggle: () -> Unit,
    onPin: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox, onValueChange = { onToggle() })
                .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Label(app.label, weight = FontWeight.Medium, lines = 2)
                Label(app.packageName, muted = true, size = 12, lines = 1)
            }
            Checkbox(checked = checked, onCheckedChange = { onToggle() })
        }
        if (checked && canPin) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    Label(stringResource(R.string.banking_safe_open_note), muted = true, size = 13, lines = 2)
                }
                Action(stringResource(R.string.banking_pin_shortcut), onPin)
            }
        }
    }
}

/** Picker listing every enabled non-Hex, non-voice keyboard so the user chooses which keyboard banks switch to. */
class TargetImePickerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HexTheme {
                val context = LocalContext.current
                val typing = remember { TypingPreferences(context) }
                val lifecycleOwner = LocalLifecycleOwner.current
                var imes by remember { mutableStateOf(BankSwitch.availableTargetImes(context, context.packageName)) }
                var saved by remember { mutableStateOf(typing.bankTargetIme) }
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            imes = BankSwitch.availableTargetImes(context, context.packageName)
                            saved = typing.bankTargetIme
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }
                val current = imes.firstOrNull { it.id == saved } ?: imes.firstOrNull()
                Surface(Modifier.fillMaxSize().background(colorResource(R.color.page))) {
                    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(44.dp).clickable(role = Role.Button) { finish() },
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Image(
                                    painterResource(R.drawable.ic_back),
                                    stringResource(R.string.back),
                                    Modifier.size(24.dp),
                                    colorFilter = ColorFilter.tint(colorResource(R.color.ink)),
                                )
                            }
                            Box(Modifier.weight(1f)) {
                                Label(stringResource(R.string.banking_target_title), size = 22, weight = FontWeight.SemiBold, lines = 2)
                            }
                        }
                        LazyColumn(
                            Modifier.widthIn(max = 520.dp).fillMaxWidth().align(Alignment.CenterHorizontally)
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            item {
                                Label(stringResource(R.string.banking_target_explainer), muted = true, size = 14, lines = Int.MAX_VALUE)
                            }
                            item {
                                Card {
                                    if (imes.isEmpty()) {
                                        Entry(
                                            title = stringResource(R.string.banking_no_other_ime),
                                            value = stringResource(R.string.banking_enable_ime_action),
                                            action = { runCatching { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) } },
                                            noteLines = 3,
                                        )
                                    } else {
                                        imes.forEachIndexed { i, ime ->
                                            if (i != 0) Rule()
                                            Entry(
                                                title = ime.label,
                                                note = if (ime.system) stringResource(R.string.banking_ime_system) else ime.packageName,
                                                value = if (ime.id == current?.id) "✓" else "",
                                                action = {
                                                    typing.bankTargetIme = ime.id
                                                    saved = ime.id
                                                },
                                            )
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
