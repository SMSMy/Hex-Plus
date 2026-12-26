package ly.anoma.hex.updates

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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.concurrent.Executors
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

    data class MenuInfo(
        val version: String,
        val label: String,
        val downloading: Boolean,
        val readyToInstall: Boolean,
    )

    private val flow = MutableStateFlow<State>(State.Idle)
    val state = flow.asStateFlow()
    private val checkFeedbackFlow = MutableStateFlow(UpdateLogic.CheckFeedback.None)
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "Hex+ updates") }
    private val main = Handler(Looper.getMainLooper())
    private const val HOUR = 3_600_000L
    private const val DAY = 24 * HOUR
    @Volatile private var loaded = false
    @Volatile private var checking = false
    @Volatile private var manualPending = false
    @Volatile private var checkedThisRun = false
    @Volatile private var downloading = false
    @Volatile private var activeCancel: DownloadCancel? = null
    @Volatile private var downloadId = 0L
    @Volatile private var loadVerifyGen = 0L
    @Volatile private var pendingInstallAfterPermission: Long? = null
    @Volatile private var appContext: Context? = null
    /** Keyboard callback delivering the compact update pill state (or null). */
    private var keyboardBadge: ((KeyboardBadge?) -> Unit)? = null

    private fun prefs(c: Context) = c.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private fun automatic(c: Context) = prefs(c).getBoolean("automatic", true)
    private fun installed(c: Context) = c.packageManager.getPackageInfo(c.packageName, 0)

    private fun cacheDir(c: Context): File = File(c.applicationContext.cacheDir, "updates").apply { if (!isDirectory) mkdirs() }
    private fun apkFile(c: Context, release: Release): File {
        require(isSafeReleaseVersion(release.version)) { "Invalid release version" }
        val dir = cacheDir(c)
        val file = File(dir, "Hex-Plus-${release.version}.apk")
        require(isContainedIn(file, dir)) { "APK path escapes updates cache" }
        return file
    }
    private fun dismissedBadge(c: Context): Long = prefs(c).getLong("badgeDismissed", 0L)

    private fun badgeFor(c: Context, s: State): KeyboardBadge? = UpdateLogic.badgeFor(
        s = s,
        dismissedCode = dismissedBadge(c),
        updateLabel = c.getString(R.string.keyboard_update_chip),
        installLabel = c.getString(R.string.keyboard_update_install),
    )

    private fun pushBadge(c: Context, s: State = flow.value) {
        val badge = badgeFor(c, s)
        main.post { keyboardBadge?.invoke(badge) }
    }

    @Synchronized private fun load(c: Context) {
        appContext = c.applicationContext
        if (loaded) return
        loaded = true
        val saved = prefs(c).getString("release", null)?.let { Release.parse(it, c.getString(R.string.update_channel)) }
        if (saved != null && saved.code > installed(c).longVersionCode && saved.minSdk <= Build.VERSION.SDK_INT) {
            flow.value = State.Available(saved)
            val gen = ++loadVerifyGen
            worker.execute {
                runCatching {
                    val dir = cacheDir(c)
                    val apk = apkFile(c, saved)
                    val verified = Channel.hasVerifiedApk(apk, saved)
                    if (!verified && apk.isFile) apk.delete()
                    Channel.cleanCacheDir(dir, keep = if (verified) apk else null)
                    verified to apk
                }.onSuccess { (verified, apk) ->
                    if (verified) {
                        main.post {
                            val cur = flow.value
                            if (gen == loadVerifyGen && !downloading && cur is State.Available && cur.release == saved) {
                                val next = State.ReadyToInstall(saved, apk)
                                flow.value = next
                                pushBadge(c, next)
                            }
                        }
                    }
                }
            }
        } else {
            prefs(c).edit().remove("release").apply()
            worker.execute {
                runCatching { Channel.cleanCacheDir(cacheDir(c), keep = null) }
            }
        }
    }

    fun menuInfo(c: Context): MenuInfo? {
        val ctx = c.applicationContext
        load(ctx)
        return when (val s = flow.value) {
            is State.Available -> MenuInfo(s.release.version, ctx.getString(R.string.keyboard_update_chip), downloading = false, readyToInstall = false)
            is State.Downloading -> MenuInfo(s.release.version, "${s.percent}%", downloading = true, readyToInstall = false)
            is State.ReadyToInstall -> MenuInfo(s.release.version, ctx.getString(R.string.keyboard_update_install), downloading = false, readyToInstall = true)
            is State.DownloadFailed -> MenuInfo(s.release.version, ctx.getString(R.string.model_try_again), downloading = false, readyToInstall = false)
            else -> null
        }
    }

    fun resumePendingInstall(context: Context) {
        val c = context.applicationContext
        val pendingCode = pendingInstallAfterPermission ?: return
        val canInstall = c.packageManager.canRequestPackageInstalls()
        val cur = flow.value
        if (UpdateLogic.shouldResumePendingInstall(pendingCode, canInstall, cur)) {
            pendingInstallAfterPermission = null
            val ready = cur as State.ReadyToInstall
            install(c, ready.release, ready.apkFile)
        } else if (cur !is State.ReadyToInstall || cur.release.code != pendingCode) {
            pendingInstallAfterPermission = null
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

    fun dismissKeyboardBadge(context: Context) {
        val code = UpdateLogic.releaseCodeOf(flow.value) ?: return
        dismissKeyboardBadge(context, code)
    }

    fun dismissKeyboardBadge(context: Context, releaseCode: Long) {
        val c = context.applicationContext
        prefs(c).edit().putLong("badgeDismissed", maxOf(dismissedBadge(c), releaseCode)).apply()
        pushBadge(c)
    }

    fun checkNow(context: Context) = check(context.applicationContext, true)

    private fun check(c: Context, manual: Boolean) {
        appContext = c.applicationContext
        if (downloading || flow.value is State.Downloading) return
        synchronized(this) {
            if (checking) {
                if (manual) {
                    manualPending = true
                    val (nextState, nextFeedback) = UpdateLogic.onCheckStarted(flow.value, checkFeedbackFlow.value, manual = true)
                    flow.value = nextState
                    checkFeedbackFlow.value = nextFeedback
                }
                return
            }
            checking = true
            manualPending = manual
        }
        val (startState, startFeedback) = UpdateLogic.onCheckStarted(flow.value, checkFeedbackFlow.value, manual)
        flow.value = startState
        checkFeedbackFlow.value = startFeedback
        try {
            worker.execute {
                val outcome = try {
                    val r = Channel.latest(c)
                    val compatible = r.code > installed(c).longVersionCode && r.minSdk <= Build.VERSION.SDK_INT
                    val verifiedApk = if (compatible) {
                        val dir = cacheDir(c)
                        val apk = apkFile(c, r)
                        val verified = Channel.hasVerifiedApk(apk, r)
                        if (!verified && apk.isFile) apk.delete()
                        Channel.cleanCacheDir(dir, keep = if (verified) apk else null)
                        if (verified) apk else null
                    } else {
                        Channel.cleanCacheDir(cacheDir(c), keep = null)
                        null
                    }
                    UpdateLogic.CheckOutcome(
                        release = r,
                        compatible = compatible,
                        verifiedApk = verifiedApk,
                    )
                } catch (e: Channel.Failure) {
                    UpdateLogic.CheckOutcome(
                        release = null,
                        compatible = false,
                        verifiedApk = null,
                        failureProblem = e.problem,
                    )
                } catch (e: Exception) {
                    UpdateLogic.CheckOutcome(
                        release = null,
                        compatible = false,
                        verifiedApk = null,
                        failureProblem = Problem.Connection,
                    )
                }
                runCatching { prefs(c).edit().putLong("checked", System.currentTimeMillis()).apply() }
                main.post {
                    val effectiveManual = synchronized(this) {
                        val m = manualPending
                        checking = false
                        manualPending = false
                        checkedThisRun = true
                        m
                    }
                    val transition = UpdateLogic.onCheckCompleted(
                        current = flow.value,
                        downloading = downloading,
                        manual = effectiveManual,
                        outcome = outcome,
                    )
                    if (transition.ignore) return@post
                    transition.saveRelease?.let { prefs(c).edit().putString("release", it.json()).apply() }
                    if (transition.clearReleasePref) prefs(c).edit().remove("release").apply()
                    flow.value = transition.state
                    checkFeedbackFlow.value = transition.feedback
                    pushBadge(c, transition.state)
                }
            }
        } catch (e: Exception) {
            synchronized(this) {
                checking = false
                manualPending = false
            }
            val transition = UpdateLogic.onCheckCompleted(
                current = flow.value,
                downloading = downloading,
                manual = manual,
                outcome = UpdateLogic.CheckOutcome(
                    release = null,
                    compatible = false,
                    verifiedApk = null,
                    failureProblem = Problem.Connection,
                ),
            )
            if (!transition.ignore) {
                flow.value = transition.state
                checkFeedbackFlow.value = transition.feedback
            }
        }
    }

    /** Starts in-app APK download (if needed), verifies SHA-256, and launches Android's native installer directly. */
    fun downloadAndInstall(context: Context) {
        val c = context.applicationContext
        val s = flow.value
        when (s) {
            is State.ReadyToInstall -> install(c, s.release, s.apkFile)
            is State.Downloading -> Unit
            is State.Available -> startDownload(c, s.release)
            is State.DownloadFailed -> startDownload(c, s.release)
            else -> return
        }
    }

    fun installIfReadyOrFallback(context: Context) {
        val c = context.applicationContext
        val s = flow.value
        if (s is State.ReadyToInstall) install(c, s.release, s.apkFile)
        else downloadAndInstall(c)
    }

    private fun startDownload(c: Context, release: Release) {
        appContext = c.applicationContext
        if (downloading) return
        val handle = DownloadCancel()
        val id = ++downloadId
        activeCancel = handle
        downloading = true
        checkFeedbackFlow.value = UpdateLogic.CheckFeedback.None
        flow.value = State.Downloading(release, 0)
        pushBadge(c)
        try {
            worker.execute {
                val outcome = try {
                    if (handle.isCancelled()) {
                        Result.failure(Channel.Failure(Problem.Connection))
                    } else {
                        val dir = cacheDir(c)
                        val target = apkFile(c, release)
                        if (Channel.hasVerifiedApk(target, release)) {
                            Result.success(target)
                        } else {
                            Channel.download(
                                release = release,
                                target = target,
                                cancelled = { handle.isCancelled() },
                                onProgress = { pct ->
                                    main.post {
                                        if (id == downloadId && !handle.isCancelled() && downloading) {
                                            val next = State.Downloading(release, pct)
                                            flow.value = next
                                            pushBadge(c, next)
                                        }
                                    }
                                },
                                cancelHandle = handle,
                                cacheRoot = dir,
                            )
                            Result.success(target)
                        }
                    }
                } catch (e: Channel.Failure) {
                    Result.failure(e)
                } catch (e: Exception) {
                    Result.failure(Channel.Failure(Problem.Connection))
                }
                main.post {
                    if (id != downloadId || handle.isCancelled()) {
                        return@post
                    }
                    activeCancel = null
                    downloading = false
                    outcome.onSuccess { apk ->
                        val next = State.ReadyToInstall(release, apk)
                        flow.value = next
                        pushBadge(c, next)
                        install(c, release, apk)
                    }.onFailure { err ->
                        val problem = (err as? Channel.Failure)?.problem ?: Problem.Connection
                        val next = State.DownloadFailed(release, problem)
                        flow.value = next
                        pushBadge(c, next)
                    }
                }
            }
        } catch (e: Exception) {
            if (id == downloadId) {
                activeCancel = null
                downloading = false
                val next = State.DownloadFailed(release, Problem.Connection)
                flow.value = next
                pushBadge(c, next)
            }
        }
    }

    fun cancelDownload() {
        val release = (flow.value as? State.Downloading)?.release
        downloadId++
        val handle = activeCancel
        activeCancel = null
        downloading = false
        pendingInstallAfterPermission = null
        handle?.cancel()
        if (release != null) {
            val back = State.Available(release)
            flow.value = back
            val c = appContext
            if (c != null) pushBadge(c, back) else main.post { keyboardBadge?.invoke(null) }
        }
    }

    private fun install(c: Context, release: Release, apkFile: File) {
        if (!apkFile.isFile || !runCatching { isContainedIn(apkFile, cacheDir(c)) }.getOrDefault(false)) {
            startDownload(c, release)
            return
        }
        val canRequestInstall = c.packageManager.canRequestPackageInstalls()
        if (!canRequestInstall) {
            pendingInstallAfterPermission = release.code
            val perm = Intent(AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { c.startActivity(perm) }
            return
        }
        pendingInstallAfterPermission = null
        val uri = runCatching { FileProvider.getUriForFile(c, "${c.packageName}.words", apkFile) }.getOrNull()
        val plan = UpdateLogic.installPlan(
            canRequestInstall = canRequestInstall,
            packageUriAvailable = uri != null,
        )
        when (plan) {
            UpdateLogic.InstallPlan.InstallPackage -> {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (!runCatching { c.startActivity(intent) }.isSuccess) {
                    markInstallFailed(c, release, apkFile)
                }
            }
            UpdateLogic.InstallPlan.RequestInstallerPermission -> Unit
            UpdateLogic.InstallPlan.FailInstall -> markInstallFailed(c, release, apkFile)
        }
    }

    private fun markInstallFailed(c: Context, release: Release, apkFile: File) {
        runCatching { if (apkFile.isFile) apkFile.delete() }
        val next = State.DownloadFailed(release, Problem.Server)
        flow.value = next
        pushBadge(c, next)
    }

    fun openHome(context: Context) {
        context.startActivity(Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
    }

    @Composable private fun rememberCanInstall(c: Context, key: Long): Boolean {
        var canInstall by remember(key) { mutableStateOf(c.packageManager.canRequestPackageInstalls()) }
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        DisposableEffect(lifecycle, key) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    canInstall = c.packageManager.canRequestPackageInstalls()
                }
            }
            lifecycle.addObserver(observer)
            onDispose { lifecycle.removeObserver(observer) }
        }
        return canInstall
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
        val canInstall = rememberCanInstall(c, r.code)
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
        val canInstall = rememberCanInstall(c, s.release.code)
        Card {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label(stringResource(R.string.updates_ready_detail, s.release.version), weight = FontWeight.SemiBold, lines = 2)
                Label(stringResource(R.string.updates_keyboard_note), muted = true, size = 13, lines = 4)
                if (!canInstall) {
                    Label(stringResource(R.string.updates_permission_note), muted = true, size = 14, lines = 4)
                }
                Spacer(Modifier.height(4.dp))
                Primary(stringResource(R.string.updates_install_now)) { install(c, s.release, s.apkFile) }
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
        val fb = checkFeedbackFlow.collectAsState().value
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
                when {
                    fb == UpdateLogic.CheckFeedback.Checking -> stringResource(R.string.updates_checking)
                    fb == UpdateLogic.CheckFeedback.Failed -> stringResource(R.string.updates_check_failed)
                    else -> when (s) {
                        State.Checking -> stringResource(R.string.updates_checking)
                        State.Current -> stringResource(R.string.updates_current)
                        is State.CheckFailed -> stringResource(R.string.updates_check_failed)
                        is State.Available, is State.Downloading, is State.ReadyToInstall -> stringResource(R.string.updates_ready)
                        State.Idle, is State.DownloadFailed -> ""
                    }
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

/** Pure state-transition and badge helpers shared by [Updates] and JVM unit tests. */
internal object UpdateLogic {
    enum class CheckFeedback {
        None,
        Checking,
        Failed,
    }

    data class CheckOutcome(
        val release: Release?,
        val compatible: Boolean,
        val verifiedApk: File?,
        val failureProblem: Updates.Problem? = null,
    )

    data class Transition(
        val state: Updates.State,
        val feedback: CheckFeedback,
        val saveRelease: Release? = null,
        val clearReleasePref: Boolean = false,
        val ignore: Boolean = false,
    )

    fun isProtectedFromCheckFailure(state: Updates.State): Boolean =
        state is Updates.State.Available ||
            state is Updates.State.Downloading ||
            state is Updates.State.ReadyToInstall ||
            state is Updates.State.DownloadFailed

    fun onCheckStarted(
        current: Updates.State,
        currentFeedback: CheckFeedback,
        manual: Boolean,
    ): Pair<Updates.State, CheckFeedback> {
        if (!manual) return current to currentFeedback
        return if (isProtectedFromCheckFailure(current)) {
            current to CheckFeedback.Checking
        } else {
            Updates.State.Checking to CheckFeedback.None
        }
    }

    fun onCheckCompleted(
        current: Updates.State,
        downloading: Boolean,
        manual: Boolean,
        outcome: CheckOutcome,
    ): Transition {
        if (downloading || current is Updates.State.Downloading) {
            return Transition(current, CheckFeedback.None, ignore = true)
        }
        val r = outcome.release
        if (r != null) {
            if (outcome.compatible) {
                if (current is Updates.State.ReadyToInstall &&
                    current.release.code == r.code &&
                    current.release.sha256 == r.sha256 &&
                    current.release.size == r.size
                ) {
                    return Transition(current, CheckFeedback.None, saveRelease = r)
                }
                val next = if (outcome.verifiedApk != null) {
                    Updates.State.ReadyToInstall(r, outcome.verifiedApk)
                } else {
                    Updates.State.Available(r)
                }
                return Transition(next, CheckFeedback.None, saveRelease = r)
            }
            return Transition(Updates.State.Current, CheckFeedback.None, clearReleasePref = true)
        }
        return when {
            isProtectedFromCheckFailure(current) ->
                Transition(current, if (manual) CheckFeedback.Failed else CheckFeedback.None)
            manual || current == Updates.State.Checking ->
                Transition(Updates.State.CheckFailed(outcome.failureProblem ?: Updates.Problem.Connection), CheckFeedback.None)
            else ->
                Transition(current, CheckFeedback.None)
        }
    }

    fun releaseCodeOf(s: Updates.State): Long? = when (s) {
        is Updates.State.Available -> s.release.code
        is Updates.State.Downloading -> s.release.code
        is Updates.State.ReadyToInstall -> s.release.code
        is Updates.State.DownloadFailed -> s.release.code
        else -> null
    }

    /** Pure decision for handing a verified APK to Android's native package installer. Never opens a browser or
     * any external release page: when the package URI or installer launch fails, callers surface a local failure. */
    enum class InstallPlan {
        RequestInstallerPermission,
        InstallPackage,
        FailInstall,
    }

    fun installPlan(canRequestInstall: Boolean, packageUriAvailable: Boolean): InstallPlan = when {
        !canRequestInstall -> InstallPlan.RequestInstallerPermission
        packageUriAvailable -> InstallPlan.InstallPackage
        else -> InstallPlan.FailInstall
    }

    fun shouldResumePendingInstall(
        pendingCode: Long?,
        canRequestInstall: Boolean,
        currentState: Updates.State,
    ): Boolean = pendingCode != null &&
        canRequestInstall &&
        currentState is Updates.State.ReadyToInstall &&
        currentState.release.code == pendingCode

    fun badgeFor(
        s: Updates.State,
        dismissedCode: Long,
        updateLabel: String,
        installLabel: String,
    ): Updates.KeyboardBadge? = when (s) {
        is Updates.State.Available ->
            if (dismissedCode >= s.release.code) null
            else Updates.KeyboardBadge(s.release.code, updateLabel, downloading = false, readyToInstall = false)
        is Updates.State.Downloading ->
            if (dismissedCode >= s.release.code) null
            else Updates.KeyboardBadge(s.release.code, "${s.percent}%", downloading = true, readyToInstall = false)
        is Updates.State.ReadyToInstall ->
            if (dismissedCode >= s.release.code) null
            else Updates.KeyboardBadge(s.release.code, installLabel, downloading = false, readyToInstall = true)
        else -> null
    }
}
