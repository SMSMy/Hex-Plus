package ly.anoma.hex

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ly.anoma.hex.backup.BackupOpenResult
import ly.anoma.hex.backup.BackupPayload
import ly.anoma.hex.backup.BackupSummary
import ly.anoma.hex.backup.HexBackup
import ly.anoma.hex.backup.HexBackupStore
import ly.anoma.hex.keyboard.hexClip

/** Settings › Privacy › Local encrypted `.hexbackup` export & restore. */
@Composable
internal fun BackupSettingsPage(
    onRestored: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ink = colorResource(R.color.ink)

    var passphrase by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var restorePassphrase by remember { mutableStateOf("") }
    var pickedBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pickedName by remember { mutableStateOf("") }
    var previewPayload by remember { mutableStateOf<BackupPayload?>(null) }
    var restoring by remember { mutableStateOf(false) }
    var confirmRestore by remember { mutableStateOf(false) }

    val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val pass = passphrase
        busy = true
        statusText = null
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val payload = HexBackupStore.capture(
                        context = context,
                        appVersion = BuildConfig.VERSION_NAME,
                        buildCode = BuildConfig.VERSION_CODE,
                    )
                    val bytes = HexBackup.seal(payload, pass)
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(bytes)
                        it.flush()
                    } ?: error("Cannot open output file")
                    bytes.size
                }
            }
            busy = false
            statusText = outcome.fold(
                onSuccess = { size -> context.getString(R.string.backup_export_ok, size) },
                onFailure = { err -> context.getString(R.string.backup_export_failed, err.message.orEmpty()) },
            )
        }
    }

    val openDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        statusText = null
        previewPayload = null
        confirmRestore = false
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val out = ByteArrayOutputStream()
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val buf = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > HexBackup.MAX_FILE_BYTES) return@use null
                            out.write(buf, 0, n)
                        }
                    } ?: return@runCatching null
                    out.toByteArray()
                }.getOrNull()
            }
            busy = false
            if (loaded == null) {
                statusText = context.getString(R.string.backup_file_invalid)
            } else {
                pickedBytes = loaded
                pickedName = uri.lastPathSegment.orEmpty()
                statusText = context.getString(R.string.backup_file_loaded, loaded.size)
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Label(stringResource(R.string.backup_included_title), weight = FontWeight.Medium)
                Label(stringResource(R.string.backup_included_body), size = 13, muted = true, lines = Int.MAX_VALUE)
                Label(stringResource(R.string.backup_excluded_title), weight = FontWeight.Medium)
                Label(stringResource(R.string.backup_excluded_body), size = 13, muted = true, lines = Int.MAX_VALUE)
            }
        }

        Label(
            stringResource(R.string.backup_export_section),
            muted = true,
            size = 14,
            mod = Modifier.padding(start = 16.dp),
        )
        Card {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Label(stringResource(R.string.backup_passphrase_label), weight = FontWeight.Medium)
                Label(stringResource(R.string.backup_passphrase_hint), size = 13, muted = true, lines = Int.MAX_VALUE)
                BasicTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    singleLine = true,
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 16.sp),
                    cursorBrush = SolidColor(ink),
                    decorationBox = { field ->
                        Box { if (passphrase.isEmpty()) Label(stringResource(R.string.backup_passphrase_placeholder), muted = true); field() }
                    },
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (passphrase.isNotEmpty()) {
                        Action(stringResource(if (visible) R.string.backup_hide else R.string.backup_show)) { visible = !visible }
                    }
                    Action(stringResource(R.string.backup_generate_key)) {
                        passphrase = HexBackup.generatePassphrase()
                        visible = true
                    }
                    if (passphrase.isNotEmpty()) {
                        Action(stringResource(R.string.backup_copy_key)) {
                            val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                            val clip = hexClip(context.getString(R.string.app_name), passphrase).apply {
                                description.extras = android.os.PersistableBundle().apply {
                                    putBoolean(ly.anoma.hex.keyboard.ClipboardRules.OWN, true)
                                    putBoolean("android.content.extra.IS_SENSITIVE", true)
                                }
                            }
                            cm?.setPrimaryClip(clip)
                            Toast.makeText(context, R.string.backup_key_copied, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Action(stringResource(R.string.backup_export_action)) {
                        if (passphrase.length < HexBackup.MIN_PASSPHRASE_LENGTH) {
                            statusText = context.getString(R.string.backup_passphrase_short, HexBackup.MIN_PASSPHRASE_LENGTH)
                        } else if (!busy) {
                            createDoc.launch(HexBackup.suggestedFileName())
                        }
                    }
                }
            }
        }

        Label(
            stringResource(R.string.backup_restore_section),
            muted = true,
            size = 14,
            mod = Modifier.padding(start = 16.dp),
        )
        Card {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Label(stringResource(R.string.backup_restore_detail), size = 13, muted = true, lines = Int.MAX_VALUE)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Action(stringResource(R.string.backup_pick_file)) {
                        if (!busy) openDoc.launch(arrayOf("*/*"))
                    }
                }
                if (pickedBytes != null) {
                    Label(
                        stringResource(R.string.backup_picked_file, pickedName, pickedBytes!!.size),
                        size = 13,
                        muted = true,
                        lines = 2,
                    )
                    BasicTextField(
                        value = restorePassphrase,
                        onValueChange = { restorePassphrase = it },
                        singleLine = true,
                        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 16.sp),
                        cursorBrush = SolidColor(ink),
                        decorationBox = { field ->
                            Box { if (restorePassphrase.isEmpty()) Label(stringResource(R.string.backup_restore_pass_hint), muted = true); field() }
                        },
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Action(stringResource(R.string.backup_decrypt_preview)) {
                            val bytes = pickedBytes ?: return@Action
                            val pass = restorePassphrase
                            busy = true
                            confirmRestore = false
                            scope.launch {
                                val result = withContext(Dispatchers.IO) { HexBackup.open(bytes, pass) }
                                busy = false
                                when (result) {
                                    is BackupOpenResult.Success -> {
                                        previewPayload = result.payload
                                        statusText = null
                                    }
                                    BackupOpenResult.InvalidFormat -> {
                                        previewPayload = null
                                        statusText = context.getString(R.string.backup_err_invalid)
                                    }
                                    BackupOpenResult.UnsupportedVersion -> {
                                        previewPayload = null
                                        statusText = context.getString(R.string.backup_err_version)
                                    }
                                    BackupOpenResult.WrongPassphrase -> {
                                        previewPayload = null
                                        statusText = context.getString(R.string.backup_err_passphrase)
                                    }
                                    BackupOpenResult.TooLarge -> {
                                        previewPayload = null
                                        statusText = context.getString(R.string.backup_err_too_large)
                                    }
                                }
                            }
                        }
                    }
                }
                previewPayload?.let { payload ->
                    BackupPreviewCard(payload.summary)
                    if (confirmRestore) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Action(stringResource(R.string.ai_cancel)) { confirmRestore = false }
                            Action(stringResource(R.string.backup_confirm_action)) {
                                if (!restoring) {
                                    restoring = true
                                    scope.launch {
                                        withContext(Dispatchers.IO) { HexBackupStore.restore(context, payload) }
                                        restoring = false
                                        confirmRestore = false
                                        statusText = context.getString(R.string.backup_restore_ok)
                                        onRestored()
                                    }
                                }
                            }
                        }
                    } else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Action(stringResource(R.string.backup_restore_action)) { confirmRestore = true }
                        }
                    }
                }
                statusText?.let { msg ->
                    Label(msg, size = 13, muted = true, lines = Int.MAX_VALUE)
                }
            }
        }
    }
}

@Composable
private fun BackupPreviewCard(summary: BackupSummary) {
    Column(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Label(
            stringResource(R.string.backup_preview_version, summary.appVersion.ifBlank { "Hex+" }, summary.buildCode),
            weight = FontWeight.Medium,
            size = 14,
        )
        Label(
            stringResource(R.string.backup_preview_counts, summary.typingCount, summary.speechCount, summary.aiCount),
            size = 13,
            muted = true,
            lines = 2,
        )
        Label(
            stringResource(
                R.string.backup_preview_learned,
                summary.vocabularyCount,
                summary.replacementsCount,
                summary.arabicWordsCount,
                summary.arabicBigramsCount,
            ),
            size = 13,
            muted = true,
            lines = 2,
        )
    }
}
