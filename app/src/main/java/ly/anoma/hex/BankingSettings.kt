package ly.anoma.hex

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ly.anoma.hex.keyboard.BankSwitch
import ly.anoma.hex.keyboard.BankSwitchRules
import ly.anoma.hex.keyboard.LaunchableApp
import ly.anoma.hex.keyboard.ReturnToHexActivity
import ly.anoma.hex.keyboard.ReturnToHexTile
import ly.anoma.hex.keyboard.ShizukuBankManager
import ly.anoma.hex.keyboard.ShizukuReturnRules
import ly.anoma.hex.keyboard.TargetIme
import ly.anoma.hex.typing.TypingPreferences

/** Settings › Keyboard › Banking apps: pick banking apps that switch to the phone's keyboard on open, pick the target
 * keyboard, and pin a "Safe Open" home-screen shortcut for each selected app. */
@Composable
internal fun BankingSettingsPage(
    typing: TypingPreferences,
    revision: Int,
    notificationRevision: Int = 0,
    askNotificationPermission: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var apps by remember { mutableStateOf<List<LaunchableApp>>(emptyList()) }
    var imes by remember { mutableStateOf<List<TargetIme>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var showAll by remember { mutableStateOf(false) }
    var showLimit by remember { mutableIntStateOf(80) }
    var canPin by remember { mutableStateOf(false) }
    var notificationsAllowed by remember { mutableStateOf(false) }
    var pinnedPackages by remember { mutableStateOf<Set<String>>(emptySet()) }
    var hexIsDefault by remember { mutableStateOf(true) }
    var returnShortcutPinned by remember { mutableStateOf(false) }
    var loadingApps by remember { mutableStateOf(true) }
    var refreshTick by remember { mutableIntStateOf(0) }
    val selected = remember(revision) { typing.bankSwitchApps }
    val targetIme = remember(revision) { typing.bankTargetIme }
    val shizukuReturn = remember(revision) { typing.bankShizukuReturn }
    var pendingEnableShizuku by remember { mutableStateOf(false) }
    val shizukuStatus = remember(refreshTick, revision) { ShizukuBankManager.status(context) }
    LaunchedEffect(shizukuReturn, selected, targetIme, shizukuStatus) {
        if (shizukuReturn && selected.isNotEmpty() && shizukuStatus == ShizukuBankManager.Status.Ready) {
            val resolved = BankSwitch.findTargetIme(context, context.packageName, targetIme)
            if (resolved != null) {
                ShizukuBankManager.armProactiveGuard(context, resolved.id, selected)
            }
        } else {
            ShizukuBankManager.disarmProactiveGuard()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) refreshTick++ }
        lifecycleOwner.lifecycle.addObserver(observer)
        val binderListener = rikka.shizuku.Shizuku.OnBinderReceivedListener { refreshTick++ }
        val deadListener = rikka.shizuku.Shizuku.OnBinderDeadListener { refreshTick++ }
        val permListener = rikka.shizuku.Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == 4201) {
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    if (pendingEnableShizuku) typing.bankShizukuReturn = true
                } else if (pendingEnableShizuku) {
                    typing.bankShizukuReturn = false
                    Toast.makeText(context, R.string.banking_shizuku_permission_denied, Toast.LENGTH_SHORT).show()
                }
                pendingEnableShizuku = false
                refreshTick++
            }
        }
        runCatching { rikka.shizuku.Shizuku.addBinderReceivedListenerSticky(binderListener) }
        runCatching { rikka.shizuku.Shizuku.addBinderDeadListener(deadListener) }
        runCatching { rikka.shizuku.Shizuku.addRequestPermissionResultListener(permListener) }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { rikka.shizuku.Shizuku.removeBinderReceivedListener(binderListener) }
            runCatching { rikka.shizuku.Shizuku.removeBinderDeadListener(deadListener) }
            runCatching { rikka.shizuku.Shizuku.removeRequestPermissionResultListener(permListener) }
        }
    }

    LaunchedEffect(refreshTick, notificationRevision) {
        val loaded = withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            runCatching { BankSwitch.restorePinnedShortcuts(appContext) }
            LoadedBankingData(
                apps = BankSwitch.launchableApps(appContext),
                imes = BankSwitch.availableTargetImes(appContext, appContext.packageName),
                canPin = BankSwitch.canPinShortcuts(appContext),
                notificationsAllowed = BankSwitch.notificationsEnabled(appContext),
                pinnedPackages = BankSwitch.pinnedSafeOpenPackages(appContext),
                hexIsDefault = BankSwitch.isHexDefault(appContext),
                returnShortcutPinned = BankSwitch.isReturnShortcutPinned(appContext),
            )
        }
        apps = loaded.apps
        imes = loaded.imes
        canPin = loaded.canPin
        notificationsAllowed = loaded.notificationsAllowed
        pinnedPackages = loaded.pinnedPackages
        hexIsDefault = loaded.hexIsDefault
        returnShortcutPinned = loaded.returnShortcutPinned
        loadingApps = false
    }

    val currentIme = imes.firstOrNull { it.id == targetIme } ?: imes.firstOrNull()
    val accent = colorResource(R.color.agent_accent)
    val q = query.trim()
    val filteredByQuery = remember(apps, q) {
        if (q.isEmpty()) emptyList()
        else apps.filter { BankSwitchRules.matchesQuery(it.label, it.packageName, q) }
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

    val refreshPinned: () -> Unit = {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val appContext = context.applicationContext
                BankSwitch.pinnedSafeOpenPackages(appContext) to BankSwitch.isReturnShortcutPinned(appContext)
            }
            pinnedPackages = loaded.first
            returnShortcutPinned = loaded.second
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!hexIsDefault) {
            val accent = colorResource(R.color.agent_accent)
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colorResource(R.color.agent_card_bg))
                    .border(1.5.dp, colorResource(R.color.agent_card_border), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Label(stringResource(R.string.banking_return_now_title), weight = FontWeight.SemiBold, size = 15, lines = 2)
                Label(stringResource(R.string.banking_return_now_detail), size = 13, muted = true, lines = 2)
                Box(
                    Modifier.fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent)
                        .clickable(role = Role.Button) {
                            context.startActivity(
                                Intent(context, ReturnToHexActivity::class.java)
                                    .putExtra(ReturnToHexActivity.EXTRA_ALLOW_WHEN_HEX, true),
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Label(stringResource(R.string.banking_return_now_action), inverted = true, weight = FontWeight.SemiBold, size = 14)
                }
            }
        }
        Label(stringResource(R.string.banking_intro), muted = true, size = 14, lines = Int.MAX_VALUE,
            mod = Modifier.padding(horizontal = 4.dp))
        Card {
            Entry(
                title = stringResource(R.string.banking_types_hint_title),
                note = stringResource(R.string.banking_types_hint_detail),
                value = "",
                action = null,
                titleLines = 2,
                noteLines = 5,
            )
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

        Label(stringResource(R.string.banking_quick_return_section), muted = true, size = 13,
            mod = Modifier.padding(horizontal = 4.dp))
        Card {
            Entry(
                title = stringResource(R.string.banking_notifications_title),
                note = stringResource(if (notificationsAllowed) R.string.banking_notifications_ready else R.string.banking_notifications_note),
                value = if (notificationsAllowed) "✓" else stringResource(R.string.banking_allow_action),
                action = if (notificationsAllowed) null else ({ askNotificationPermission(true) }),
                titleLines = 2,
                noteLines = 4,
            )
            Rule()
            Entry(
                title = stringResource(R.string.banking_tile_row_title),
                note = stringResource(R.string.banking_tile_row_detail),
                value = stringResource(R.string.banking_tile_add_action),
                action = {
                    if (!ReturnToHexTile.requestAdd(context)) {
                        Toast.makeText(context, R.string.banking_tile_manual_hint, Toast.LENGTH_LONG).show()
                    }
                },
                titleLines = 2,
                noteLines = 4,
            )
            if (canPin) {
                Rule()
                Entry(
                    title = stringResource(R.string.banking_return_shortcut_title),
                    note = stringResource(R.string.banking_return_shortcut_detail),
                    value = stringResource(if (returnShortcutPinned) R.string.banking_shortcut_pinned else R.string.banking_pin_shortcut),
                    action = {
                        if (!BankSwitch.pinReturnToHexShortcut(context)) {
                            Toast.makeText(context, R.string.banking_pin_unavailable, Toast.LENGTH_SHORT).show()
                        } else {
                            refreshPinned()
                            if (returnShortcutPinned) {
                                Toast.makeText(context, R.string.banking_shortcut_updated, Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    titleLines = 2,
                    noteLines = 3,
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
            if (loadingApps && apps.isEmpty()) {
                Rule()
                Entry(
                    title = stringResource(R.string.banking_loading_apps),
                    action = null,
                )
            } else if (q.isNotEmpty() && filteredByQuery.isEmpty()) {
                Rule()
                val manualPkg = BankSwitchRules.validManualPackageName(q, context.packageName)
                if (manualPkg != null) {
                    Entry(
                        title = stringResource(R.string.banking_no_matching_app),
                        note = stringResource(R.string.banking_no_matching_app_detail),
                        action = {
                            typing.bankSwitchApps = selected + manualPkg
                            query = ""
                        },
                        noteLines = 2,
                    )
                } else {
                    Entry(
                        title = stringResource(R.string.banking_no_matching_app_hint),
                        action = null,
                        titleLines = 3,
                    )
                }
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
                        pinned = app.packageName in pinnedPackages,
                        onToggle = {
                            val adding = !chosen
                            typing.bankSwitchApps = if (adding) selected + app.packageName else selected - app.packageName
                            if (adding && selected.isEmpty() && !notificationsAllowed) {
                                askNotificationPermission(false)
                            }
                        },
                        onPin = {
                            if (!BankSwitch.pinOrUpdateSafeOpenShortcut(context, app.packageName, app.label)) {
                                Toast.makeText(context, R.string.banking_pin_unavailable, Toast.LENGTH_SHORT).show()
                            } else {
                                refreshPinned()
                                if (app.packageName in pinnedPackages) {
                                    Toast.makeText(context, R.string.banking_shortcut_updated, Toast.LENGTH_SHORT).show()
                                }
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
                        pinned = pkg in pinnedPackages,
                        onToggle = { typing.bankSwitchApps = selected - pkg },
                        onPin = {
                            if (!BankSwitch.pinOrUpdateSafeOpenShortcut(context, pkg, BankSwitch.appLabel(context, pkg))) {
                                Toast.makeText(context, R.string.banking_pin_unavailable, Toast.LENGTH_SHORT).show()
                            } else {
                                refreshPinned()
                            }
                        },
                    )
                }
            }
        }

        Label(stringResource(R.string.banking_advanced_section), muted = true, size = 13,
            mod = Modifier.padding(horizontal = 4.dp))
        Card {
            val statusLabel = stringResource(when (shizukuStatus) {
                ShizukuBankManager.Status.NotInstalled -> R.string.banking_shizuku_status_not_installed
                ShizukuBankManager.Status.NotRunning -> R.string.banking_shizuku_status_not_running
                ShizukuBankManager.Status.PermissionRequired -> R.string.banking_shizuku_status_permission
                ShizukuBankManager.Status.Ready -> R.string.banking_shizuku_status_ready
            })
            val effectiveShizukuOn = ShizukuReturnRules.effectiveEnabled(
                prefEnabled = shizukuReturn,
                statusReady = shizukuStatus == ShizukuBankManager.Status.Ready,
            )
            if (shizukuStatus == ShizukuBankManager.Status.PermissionRequired) {
                Entry(
                    title = stringResource(R.string.banking_shizuku_permission_title),
                    note = statusLabel,
                    value = stringResource(R.string.banking_shizuku_grant_action),
                    action = {
                        pendingEnableShizuku = true
                        if (!ShizukuBankManager.requestPermission(context)) {
                            ShizukuBankManager.openShizukuApp(context)
                            Toast.makeText(context, R.string.banking_shizuku_start_first, Toast.LENGTH_SHORT).show()
                        }
                    },
                    titleLines = 2,
                    noteLines = 2,
                )
                Rule()
            } else if (shizukuStatus == ShizukuBankManager.Status.NotRunning) {
                Entry(
                    title = stringResource(R.string.banking_shizuku_open_title),
                    note = statusLabel,
                    value = stringResource(R.string.banking_shizuku_open_action),
                    action = { ShizukuBankManager.openShizukuApp(context) },
                    titleLines = 2,
                    noteLines = 2,
                )
                Rule()
            }
            Toggle(
                title = stringResource(R.string.banking_shizuku_return_title),
                note = if (shizukuStatus == ShizukuBankManager.Status.NotInstalled)
                    stringResource(R.string.banking_shizuku_return_optional_detail)
                else
                    stringResource(R.string.banking_shizuku_return_detail, statusLabel),
                on = effectiveShizukuOn,
                titleLines = 3,
                noteLines = 5,
            ) { wantOn ->
                if (!wantOn) {
                    pendingEnableShizuku = false
                    typing.bankShizukuReturn = false
                    ShizukuBankManager.stopWatching()
                } else {
                    when (ShizukuBankManager.status(context)) {
                        ShizukuBankManager.Status.Ready -> typing.bankShizukuReturn = true
                        ShizukuBankManager.Status.PermissionRequired -> {
                            pendingEnableShizuku = true
                            refreshTick++
                            if (!ShizukuBankManager.requestPermission(context)) {
                                Toast.makeText(context, R.string.banking_shizuku_start_first, Toast.LENGTH_SHORT).show()
                            }
                        }
                        ShizukuBankManager.Status.NotRunning -> {
                            typing.bankShizukuReturn = false
                            refreshTick++
                            Toast.makeText(context, R.string.banking_shizuku_start_first, Toast.LENGTH_SHORT).show()
                        }
                        ShizukuBankManager.Status.NotInstalled -> {
                            typing.bankShizukuReturn = false
                            refreshTick++
                            Toast.makeText(context, R.string.banking_shizuku_install_first, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }

        Label(stringResource(R.string.banking_footer), muted = true, size = 13, lines = Int.MAX_VALUE,
            mod = Modifier.padding(horizontal = 4.dp))
    }
}

private data class LoadedBankingData(
    val apps: List<LaunchableApp>,
    val imes: List<TargetIme>,
    val canPin: Boolean,
    val notificationsAllowed: Boolean,
    val pinnedPackages: Set<String>,
    val hexIsDefault: Boolean,
    val returnShortcutPinned: Boolean,
)

@Composable
private fun BankAppRow(
    app: LaunchableApp,
    checked: Boolean,
    canPin: Boolean,
    pinned: Boolean,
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
                Label(app.packageName, muted = true, size = 12, lines = 1, direction = TextDirection.Ltr)
            }
            Checkbox(checked = checked, onCheckedChange = { onToggle() })
        }
        if (checked && canPin) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.weight(1f)) {
                    Label(
                        stringResource(if (pinned) R.string.banking_shortcut_pinned else R.string.banking_safe_open_note),
                        muted = true, size = 13, lines = 2,
                    )
                }
                if (!pinned) {
                    val accent = colorResource(R.color.agent_accent)
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(accent)
                            .clickable(role = Role.Button, onClick = onPin)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Label(
                            stringResource(R.string.banking_pin_safe_open_action),
                            inverted = true,
                            weight = FontWeight.SemiBold,
                            size = 13,
                        )
                    }
                } else {
                    Action(stringResource(R.string.banking_shortcut_update), onPin)
                }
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
                                            val system = ime.system
                                            Entry(
                                                title = ime.label,
                                                note = if (system) stringResource(R.string.banking_ime_system) else ime.packageName,
                                                noteDirection = if (system) null else TextDirection.Ltr,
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
