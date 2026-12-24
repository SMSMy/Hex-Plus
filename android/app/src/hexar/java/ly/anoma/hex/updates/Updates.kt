package ly.anoma.hex.updates

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings as AndroidSettings
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import ly.anoma.hex.Card
import ly.anoma.hex.Entry
import ly.anoma.hex.Label
import ly.anoma.hex.MainActivity
import ly.anoma.hex.R
import ly.anoma.hex.Rule
import ly.anoma.hex.Toggle

/** Hex+'s in-app GitHub Releases updater: checks `latest.json` over HTTPS, downloads the verified APK directly
 * (SHA-256 checked), and hands it to Android's native package installer without opening a browser or release page.
 * Also exposes a compact update pill in the keyboard strip so users can update right from the keyboard. */
internal object Updates {
    enum class Problem { Connection, Server, Verify }

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object Current : State
        data class CheckFailed(val problem: Problem) : State
        data class Available(val release: Release) : State
        data class Downloading(val release: Release, val percent: Int) : State
        data class ReadyToInstall(val release: Release, val apkFile: File) : State
        data class DownloadFailed(val release: Release, val problem: Problem) : State
    }

    data class KeyboardBadge(
        val releaseCode: Long,
        val label: String,
        val downloading: Boolean,
        val readyToInstall: Boolean,
    )

    private val flow = MutableStateFlow<State>(State.Idle)
    val state = flow.asStateFlow()
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "Hex+ updates") }
    private val main = Handler(Looper.getMainLooper())
    private const val HOUR = 3_600_000L
    private const val DAY = 24 * HOUR
    private var loaded = false
    private var checking = false
    private var checkedThisRun = false
    private val cancelled = AtomicBoolean(false)
    private var downloading = false
    /** Keyboard callback delivering the compact update pill state (or null). */
    private var keyboardBadge: ((KeyboardBadge?) -> Unit)? = null

    private fun prefs(c: Context) = c.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private fun automatic(c: Context) = prefs(c).getBoolean("automatic", true)
    private fun installed(c: Context) = c.packageManager.getPackageInfo(c.packageName, 0)

    private fun cacheDir(c: Context): File = File(c.applicationContext.cacheDir, "updates").apply { if (!isDirectory) mkdirs() }
    private fun apkFile(c: Context, release: Release): File = File(cacheDir(c), "Hex-Plus-${release.version}.apk")
    private fun dismissedBadge(c: Context): Long = prefs(c).getLong("badgeDismissed", 0L)

    private fun badgeFor(c: Context, s: State): KeyboardBadge? = when (s) {
        is State.Available -> {
            if (dismissedBadge(c) >= s.release.code) null
            else KeyboardBadge(s.release.code, c.getString(R.string.keyboard_update_chip), downloading = false, readyToInstall = false)
        }
        is State.Downloading -> KeyboardBadge(
            s.release.code, "${s.percent}%", downloading = true, readyToInstall = false,
        )
        is State.ReadyToInstall -> KeyboardBadge(
            s.release.code, c.getString(R.string.keyboard_update_install), downloading = false, readyToInstall = true,
        )
        is State.DownloadFailed -> null
        else -> null
    }

    private fun pushBadge(c: Context, s: State = flow.value) {
        val badge = badgeFor(c, s)
        main.post { keyboardBadge?.invoke(badge) }
    }

    @Synchronized private fun load(c: Context) {
        if (loaded) return
        loaded = true
        val saved = prefs(c).getString("release", null)?.let { Release.parse(it, c.getString(R.string.update_channel)) }
        if (saved != null && saved.code > installed(c).longVersionCode) {
            val apk = apkFile(c, saved)
            flow.value = if (Channel.hasVerifiedApk(apk, saved)) State.ReadyToInstall(saved, apk) else State.Available(saved)
        } else {
            prefs(c).edit().remove("release").apply()
        }
    }

    fun appOpened(context: Context) {
        val c = context.applicationContext
        load(c)
        if (automatic(c) && (!checkedThisRun || System.currentTimeMillis() - prefs(c).getLong("checked", 0) > HOUR)) {
            check(c, false)
        }
    }

    fun keyboardShown(context: Context, secure: Boolean, onBadge: (KeyboardBadge?) -> Unit) {
        if (secure) {
            keyboardBadge = null
            onBadge(null)
            return
        }
        val c = context.applicationContext
        load(c)
        keyboardBadge = onBadge
        onBadge(badgeFor(c, flow.value))
        if (automatic(c) && System.currentTimeMillis() - prefs(c).getLong("checked", 0) >= DAY) {
            check(c, false)
        }
    }

    fun keyboardHidden() {
        keyboardBadge = null
    }

    fun dismissKeyboardBadge(context: Context, releaseCode: Long) {
        val c = context.applicationContext
        prefs(c).edit().putLong("badgeDismissed", maxOf(dismissedBadge(c), releaseCode)).apply()
        pushBadge(c)
    }

    fun checkNow(context: Context) = check(context.applicationContext, true)

    private fun check(c: Context, manual: Boolean) {
        if (downloading) return
        synchronized(this) {
            if (checking) return
            checking = true
        }
        if (manual) flow.value = State.Checking
        worker.execute {
            val outcome = try { Result.success(Channel.latest(c)) } catch (e: Channel.Failure) { Result.failure(e) }
            prefs(c).edit().putLong("checked", System.currentTimeMillis()).apply()
            main.post {
                checking = false; checkedThisRun = true
                val r = outcome.getOrNull()
                val next = when {
                    r != null && r.code > installed(c).longVersionCode && r.minSdk <= Build.VERSION.SDK_INT -> {
                        prefs(c).edit().putString("release", r.json()).apply()
                        val apk = apkFile(c, r)
                        if (Channel.hasVerifiedApk(apk, r)) State.ReadyToInstall(r, apk) else State.Available(r)
                    }
                    r != null -> {
                        prefs(c).edit().remove("release").apply()
                        State.Current
                    }
                    manual || flow.value == State.Checking ->
                        State.CheckFailed((outcome.exceptionOrNull() as? Channel.Failure)?.problem ?: Problem.Connection)
                    else -> flow.value
                }
                flow.value = next
                pushBadge(c, next)
            }
        }
    }

    /** Starts in-app APK download (if needed), verifies SHA-256, and launches Android's native installer directly. */
    fun downloadAndInstall(context: Context) {
        val c = context.applicationContext
        val s = flow.value
        when (s) {
            is State.ReadyToInstall -> install(c, s.apkFile)
            is State.Downloading -> Unit
            is State.Available -> startDownload(c, s.release)
            is State.DownloadFailed -> startDownload(c, s.release)
            else -> {
                val r = (s as? State.ReadyToInstall)?.release ?: return
                startDownload(c, r)
            }
        }
    }

    fun installIfReadyOrFallback(context: Context) {
        val c = context.applicationContext
        val s = flow.value
        if (s is State.ReadyToInstall) install(c, s.apkFile)
        else downloadAndInstall(c)
    }

    private fun startDownload(c: Context, release: Release) {
        if (downloading) return
        downloading = true
        cancelled.set(false)
        flow.value = State.Downloading(release, 0)
        pushBadge(c)
        worker.execute {
            val target = apkFile(c, release)
            val outcome = try {
                Channel.download(release, target, cancelled = { cancelled.get() }) { pct ->
                    main.post {
                        if (!cancelled.get() && downloading) {
                            val next = State.Downloading(release, pct)
                            flow.value = next
                            pushBadge(c, next)
                        }
                    }
                }
                Result.success(target)
            } catch (e: Channel.Failure) {
                Result.failure(e)
            }
            main.post {
                downloading = false
                if (cancelled.get()) {
                    val back = State.Available(release)
                    flow.value = back
                    pushBadge(c, back)
                    return@post
                }
                outcome.onSuccess { apk ->
                    val next = State.ReadyToInstall(release, apk)
                    flow.value = next
                    pushBadge(c, next)
                    install(c, apk)
                }.onFailure { err ->
                    val problem = (err as? Channel.Failure)?.problem ?: Problem.Connection
                    val next = State.DownloadFailed(release, problem)
                    flow.value = next
                    pushBadge(c, next)
                }
            }
        }
    }

    fun cancelDownload() {
        cancelled.set(true)
    }

    private fun install(c: Context, apkFile: File) {
        if (!apkFile.isFile) { startDownload(c, (flow.value as? State.ReadyToInstall)?.release ?: return); return }
        if (!c.packageManager.canRequestPackageInstalls()) {
            val perm = Intent(AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { c.startActivity(perm) }
            return
        }
        val uri = runCatching { FileProvider.getUriForFile(c, "${c.packageName}.words", apkFile) }.getOrNull() ?: return
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { c.startActivity(intent) }
            .onFailure {
                val fallback = Intent(Intent.ACTION_VIEW, Uri.parse((flow.value as? State.ReadyToInstall)?.release?.url ?: return@onFailure))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { c.startActivity(fallback) }
            }
    }

    fun openHome(context: Context) {
        context.startActivity(Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
    }

    @Composable fun HomeCard() {
        val c = LocalContext.current
        val s = state.collectAsState().value
        when (s) {
            is State.Available -> UpdateReadyCard(c, s.release)
            is State.Downloading -> DownloadingCard(c, s)
            is State.ReadyToInstall -> ReadyToInstallCard(c, s)
            is State.DownloadFailed -> DownloadFailedCard(c, s)
            else -> Unit
        }
    }

    @Composable private fun UpdateReadyCard(c: Context, r: Release) {
        val canInstall = remember(r.code) { c.packageManager.canRequestPackageInstalls() }
        Card {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label(stringResource(R.string.updates_available, r.version, r.code), weight = FontWeight.SemiBold, lines = 2)
                Label(listOfNotNull(Formatter.formatShortFileSize(c, r.size), date(r.date)).joinToString(" · "), muted = true, size = 14)
                r.notes.forEach { Label(it, size = 14, lines = 4) }
                Spacer(Modifier.height(4.dp))
                Primary(stringResource(R.string.updates_download_install)) { downloadAndInstall(c) }
                Label(stringResource(R.string.updates_keyboard_note), muted = true, size = 13, lines = 4)
                if (!canInstall) {
                    Label(stringResource(R.string.updates_permission_note), muted = true, size = 13, lines = 4)
                }
            }
        }
    }

    @Composable private fun DownloadingCard(c: Context, s: State.Downloading) {
        Card {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Label(stringResource(R.string.updates_downloading, s.release.version, s.percent), weight = FontWeight.SemiBold, lines = 2)
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(colorResource(R.color.rule))) {
                    Box(Modifier.fillMaxWidth(s.percent.coerceIn(0, 100) / 100f).fillMaxHeight()
                        .clip(RoundedCornerShape(3.dp)).background(colorResource(R.color.toggle_on)))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    PrimaryCompact(stringResource(R.string.ai_cancel), compact = true) { cancelDownload() }
                }
            }
        }
    }

    @Composable private fun ReadyToInstallCard(c: Context, s: State.ReadyToInstall) {
        val canInstall = remember(s.release.code) { c.packageManager.canRequestPackageInstalls() }
        Card {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label(stringResource(R.string.updates_ready_detail, s.release.version), weight = FontWeight.SemiBold, lines = 2)
                Label(stringResource(R.string.updates_keyboard_note), muted = true, size = 13, lines = 4)
                if (!canInstall) {
                    Label(stringResource(R.string.updates_permission_note), muted = true, size = 14, lines = 4)
                }
                Spacer(Modifier.height(4.dp))
                Primary(stringResource(R.string.updates_install_now)) { install(c, s.apkFile) }
            }
        }
    }

    @Composable private fun DownloadFailedCard(c: Context, s: State.DownloadFailed) {
        Card {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label(stringResource(
                    if (s.problem == Problem.Verify) R.string.updates_verify_failed else R.string.updates_download_failed
                ), weight = FontWeight.Medium, lines = 4)
                Spacer(Modifier.height(4.dp))
                Primary(stringResource(R.string.model_try_again)) { downloadAndInstall(c) }
            }
        }
    }

    @Composable fun SettingsCard() {
        val c = LocalContext.current
        val s = state.collectAsState().value
        var auto by remember { mutableStateOf(automatic(c)) }
        val info = remember { installed(c) }
        Card {
            Toggle(stringResource(R.string.updates_auto), stringResource(R.string.updates_auto_detail), auto) {
                auto = it; prefs(c).edit().putBoolean("automatic", it).apply()
            }
            Rule()
            Entry(
                stringResource(R.string.updates_check_now),
                stringResource(R.string.updates_installed, info.versionName.orEmpty(), info.longVersionCode),
                when (s) {
                    State.Checking -> stringResource(R.string.updates_checking)
                    State.Current -> stringResource(R.string.updates_current)
                    is State.CheckFailed -> stringResource(R.string.updates_check_failed)
                    is State.Available, is State.Downloading, is State.ReadyToInstall -> stringResource(R.string.updates_ready)
                    State.Idle, is State.DownloadFailed -> ""
                },
                { checkNow(c) },
            )
        }
    }

    private fun date(iso: String) = runCatching {
        LocalDate.parse(iso.take(10)).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    }.getOrNull()

    @Composable private fun Primary(text: String, onClick: () -> Unit) {
        Box(
            Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp))
                .background(colorResource(R.color.ink)).clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Label(text, inverted = true, weight = FontWeight.SemiBold)
        }
    }

    @Composable private fun PrimaryCompact(text: String, compact: Boolean, onClick: () -> Unit) {
        Box(
            Modifier.height(40.dp).clip(RoundedCornerShape(10.dp))
                .background(colorResource(R.color.ink)).clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Label(text, inverted = true, weight = FontWeight.Medium, size = 14)
        }
    }
}
