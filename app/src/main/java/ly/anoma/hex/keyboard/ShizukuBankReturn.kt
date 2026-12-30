package ly.anoma.hex.keyboard

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Binder
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.system.exitProcess
import ly.anoma.hex.BuildConfig
import ly.anoma.hex.diagnostics.Diagnostics
import rikka.shizuku.Shizuku

/** Pure-JVM rules for Shizuku-based instant banking-app return to Hex+ IME. */
internal object ShizukuReturnRules {
    private val RESULT_LINE = Regex(
        """(?:topResumedActivity|mResumedActivity|ResumedActivity|mFocusedActivity|mFocusedApp)[=:][^\n]*?\s([a-zA-Z][a-zA-Z0-9_]*(?:\.[a-zA-Z][a-zA-Z0-9_]*)+)/""",
    )
    private val FOCUS_APP_LINE = Regex(
        """mFocusedApp=[^\n]*?\s([a-zA-Z][a-zA-Z0-9_]*(?:\.[a-zA-Z][a-zA-Z0-9_]*)+)/""",
    )
    private val FALLBACK_COMPONENT = Regex("""([a-zA-Z][a-zA-Z0-9_]*(?:\.[a-zA-Z][a-zA-Z0-9_]*)+)/[a-zA-Z0-9_.$]+""")
    private val VALID_IME_ID = Regex("""^[a-zA-Z0-9_.]+/[a-zA-Z0-9_.]+$""")
    private val INT_TOKEN = Regex("""\b(\d+)\b""")
    private val FOREGROUND_HOSTING_TYPES = setOf(
        "activelaunch",
        "activity",
        "top-activity",
        "next-top-activity",
        "pre-top-activity",
    )
    private val SYSTEM_PACKAGES = setOf(
        "android",
        "com.android.systemui",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.intentresolver",
        "com.android.credentialmanager",
        "com.google.android.apps.credentialmanager",
        "com.google.android.gms",
        "com.samsung.android.biometrics.app.setting",
        "com.samsung.android.authfw",
        "com.samsung.android.samsungpass",
        "com.samsung.android.samsungpassautofill",
        "com.samsung.android.knox.containercore",
        "sa.gov.nic.myid",
        "com.samsung.android.app.aodservice",
        "com.samsung.android.keyguard",
    )
    const val EXIT_CONFIRM_POLLS = 3

    sealed interface BankEvent {
        data class BankForeground(val packageName: String) : BankEvent
        data class ScreenWake(val awake: Boolean) : BankEvent
    }

    fun parseTopResumedPackage(dumpsysOutput: String): String? {
        // Prefer mFocusedApp fast line when present (e.g. dumpsys window displays output).
        for (line in dumpsysOutput.lineSequence()) {
            if ("mFocusedApp" !in line) continue
            val m = RESULT_LINE.find(line) ?: FOCUS_APP_LINE.find(line) ?: continue
            return m.groupValues[1]
        }
        for (line in dumpsysOutput.lineSequence()) {
            if ("ResumedActivity" !in line && "topResumedActivity" !in line) continue
            val m = RESULT_LINE.find(line) ?: continue
            return m.groupValues[1]
        }
        for (line in dumpsysOutput.lineSequence()) {
            if ("ResumedActivity" !in line) continue
            val m = FALLBACK_COMPONENT.find(line) ?: continue
            return m.groupValues[1]
        }
        return null
    }

    /** Parses `dumpsys power` wakefulness lines: false when screen is asleep/dozing/off. */
    fun parseWakefulnessAwake(dumpsysPowerOutput: String): Boolean {
        for (line in dumpsysPowerOutput.lineSequence()) {
            val trimmed = line.trim()
            if ("mWakefulness=Asleep" in trimmed || "mWakefulness=Dozing" in trimmed || "mWakefulness=0" in trimmed) {
                return false
            }
            if (trimmed.contains("Display Power: state=OFF")) return false
        }
        return true
    }

    /** Parses one `logcat -b events -v tag` line for proactive banking-app launch detection.
     * Ignores background services, broadcasts, content providers and cold process restarts. */
    fun parseLaunchEvent(line: String, selectedBanks: Set<String>): BankEvent? {
        if (selectedBanks.isEmpty()) return null
        if ("screen_toggled" in line) {
            val tail = line.substringAfter("screen_toggled")
            val state = INT_TOKEN.findAll(tail).lastOrNull()?.groupValues?.getOrNull(1)?.toIntOrNull() ?: return null
            return when (state) {
                0 -> BankEvent.ScreenWake(awake = false)
                1, 2 -> BankEvent.ScreenWake(awake = true)
                else -> null
            }
        }
        if ("am_proc_start" in line) {
            val open = line.indexOf('[')
            val close = line.lastIndexOf(']')
            if (open < 0 || close <= open) return null
            val parts = line.substring(open + 1, close).split(',')
            val procName = parts.getOrNull(3)?.trim().orEmpty()
            val hostingType = parts.getOrNull(4)?.trim()?.lowercase(Locale.ROOT).orEmpty()
            if (':' in procName || procName !in selectedBanks) return null
            if (hostingType !in FOREGROUND_HOSTING_TYPES) return null
            return BankEvent.BankForeground(procName)
        }
        for (tag in listOf("wm_create_activity", "wm_resume_activity", "wm_restart_activity", "wm_new_intent")) {
            if (tag !in line) continue
            val open = line.indexOf('[', line.indexOf(tag))
            val close = if (open >= 0) line.lastIndexOf(']') else -1
            if (open >= 0 && close > open) {
                val parts = line.substring(open + 1, close).split(',')
                val direct = parts.getOrNull(3)?.substringBefore('/')?.trim()
                if (direct != null && direct in selectedBanks && '/' in (parts.getOrNull(3) ?: "")) {
                    return BankEvent.BankForeground(direct)
                }
                for (part in parts) {
                    if ('/' !in part) continue
                    val pkg = part.trim().substringBefore('/')
                    if (pkg in selectedBanks) return BankEvent.BankForeground(pkg)
                }
            }
            return null
        }
        return null
    }

    /** Whether Hex+ should be restored now: once the bank has been entered (`seenBank`) or after the cold-launch
     * grace period, as soon as the foreground package leaves the selected banking apps for enough consecutive polls
     * while the screen is awake. */
    fun shouldRestoreHex(
        activeBank: String,
        currentTop: String?,
        selectedBanks: Set<String>,
        selfPackage: String,
        seenBank: Boolean,
        elapsedMs: Long,
        graceMs: Long = 8_000L,
        consecutiveOutside: Int = EXIT_CONFIRM_POLLS,
        confirmPolls: Int = EXIT_CONFIRM_POLLS,
        screenAwake: Boolean = true,
    ): Boolean {
        if (!screenAwake) return false
        if (currentTop.isNullOrBlank()) return false
        if (currentTop == selfPackage || currentTop in SYSTEM_PACKAGES) return false
        if (currentTop == activeBank || currentTop in selectedBanks) return false
        if (consecutiveOutside < confirmPolls) return false
        return seenBank || elapsedMs >= graceMs
    }

    /** Counts consecutive non-system polls outside the banking apps so transient overlays (permission prompts,
     * biometric/auth dialogs, background handoffs) never trigger a premature return to Hex+. */
    fun nextOutsideCount(
        activeBank: String,
        currentTop: String?,
        selectedBanks: Set<String>,
        selfPackage: String,
        seenBank: Boolean,
        elapsedMs: Long,
        previousOutside: Int,
        graceMs: Long = 8_000L,
        screenAwake: Boolean = true,
    ): Int {
        if (!screenAwake) return previousOutside
        if (currentTop.isNullOrBlank()) return previousOutside
        if (currentTop == activeBank || currentTop in selectedBanks) return 0
        if (currentTop == selfPackage || currentTop in SYSTEM_PACKAGES) return previousOutside
        return if (seenBank || elapsedMs >= graceMs) previousOutside + 1 else 0
    }

    /** Only stop the watcher on "Hex is default" after we actually observed another IME (or handoff timed out),
     * avoiding the race where an async switchInputMethod has not yet written Settings.Secure. */
    fun shouldStopWatchingOnHexDefault(sawNonHex: Boolean, elapsedMs: Long, handoffGraceMs: Long = 5_000L): Boolean =
        sawNonHex || elapsedMs >= handoffGraceMs

    /** Toggle may only appear/operate as enabled when Shizuku is genuinely running and authorized. */
    fun effectiveEnabled(prefEnabled: Boolean, statusReady: Boolean): Boolean = prefEnabled && statusReady

    fun isValidImeId(imeId: String): Boolean = VALID_IME_ID.matches(imeId)
}

/** Privileged shell user-service executed inside Shizuku's process.
 * Provides an event-driven `logcat -b events` guard that switches IME proactively at bank launch (T+0ms, before
 * anti-tamper checks run without ever receiving window focus), plus fast top-activity inspection and instant return
 * to Hex+ when leaving the bank. */
class ShizukuImeBridge : Binder() {
    companion object {
        const val DESCRIPTOR = "ly.anoma.hex.keyboard.ShizukuImeBridge"
        const val CODE_PING = 1
        const val CODE_TOP_PACKAGE = 2
        const val CODE_SET_IME = 3
        const val CODE_START_WATCH = 4
        const val CODE_STOP_WATCH = 5
        const val CODE_ARM_GUARD = 6
        const val CODE_DISARM_GUARD = 7
        private const val POLL_MS = 350L
        private const val MAX_WATCH_MS = 15 * 60 * 1000L
        private const val IDLE_EXIT_MS = 30_000L
        private const val PROACTIVE_SWITCH_COOLDOWN_MS = 1_500L
    }

    private val watchGeneration = AtomicLong(0L)
    @Volatile private var lastActivityAt = System.currentTimeMillis()
    private val watchExecutor = Executors.newSingleThreadExecutor {
        Thread(it, "Hex Shizuku Watcher").apply { isDaemon = true }
    }
    private val guardExecutor = Executors.newSingleThreadExecutor {
        Thread(it, "Hex Shizuku Guard").apply { isDaemon = true }
    }

    @Volatile private var guardArmed = false
    @Volatile private var guardTargetIme = ""
    @Volatile private var guardBanks: Set<String> = emptySet()
    @Volatile private var guardSelfPkg = ""
    @Volatile private var guardHexIme = ""
    @Volatile private var screenAwake = true
    @Volatile private var lastProactiveSwitchAt = 0L
    @Volatile private var guardProcess: Process? = null
    private val guardGeneration = AtomicLong(0L)

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        lastActivityAt = System.currentTimeMillis()
        return when (code) {
            CODE_PING -> {
                data.enforceInterface(DESCRIPTOR)
                reply?.writeNoException()
                reply?.writeString("ok")
                true
            }
            CODE_TOP_PACKAGE -> {
                data.enforceInterface(DESCRIPTOR)
                reply?.writeNoException()
                reply?.writeString(queryTopPackageInternal() ?: "")
                true
            }
            CODE_SET_IME -> {
                data.enforceInterface(DESCRIPTOR)
                val imeId = data.readString().orEmpty()
                val ok = setImeInternal(imeId)
                reply?.writeNoException()
                reply?.writeInt(if (ok) 1 else 0)
                true
            }
            CODE_START_WATCH -> {
                data.enforceInterface(DESCRIPTOR)
                val bankPackage = data.readString().orEmpty()
                val selectedBanks = data.createStringArrayList()?.toSet() ?: emptySet()
                val selfPackage = data.readString().orEmpty()
                val hexImeId = data.readString().orEmpty()
                val ok = bankPackage.isNotBlank() && selfPackage.isNotBlank() &&
                    ShizukuReturnRules.isValidImeId(hexImeId)
                if (ok) {
                    startWatchInternal(bankPackage, selectedBanks, selfPackage, hexImeId)
                }
                reply?.writeNoException()
                reply?.writeInt(if (ok) 1 else 0)
                true
            }
            CODE_STOP_WATCH -> {
                data.enforceInterface(DESCRIPTOR)
                val stoppedGen = watchGeneration.incrementAndGet()
                watchExecutor.execute {
                    val idleDeadline = System.currentTimeMillis() + IDLE_EXIT_MS
                    while (!guardArmed && watchGeneration.get() == stoppedGen && System.currentTimeMillis() < idleDeadline) {
                        Thread.sleep(100L)
                    }
                    if (!guardArmed && watchGeneration.get() == stoppedGen &&
                        System.currentTimeMillis() - lastActivityAt >= IDLE_EXIT_MS - 100L
                    ) {
                        exitProcess(0)
                    }
                }
                reply?.writeNoException()
                reply?.writeInt(1)
                true
            }
            CODE_ARM_GUARD -> {
                data.enforceInterface(DESCRIPTOR)
                val targetImeId = data.readString().orEmpty()
                val selectedBanks = data.createStringArrayList()?.toSet() ?: emptySet()
                val selfPackage = data.readString().orEmpty()
                val hexImeId = data.readString().orEmpty()
                val ok = ShizukuReturnRules.isValidImeId(targetImeId) &&
                    ShizukuReturnRules.isValidImeId(hexImeId) &&
                    selfPackage.isNotBlank() && selectedBanks.isNotEmpty()
                if (ok) {
                    armGuardInternal(targetImeId, selectedBanks, selfPackage, hexImeId)
                }
                reply?.writeNoException()
                reply?.writeInt(if (ok) 1 else 0)
                true
            }
            CODE_DISARM_GUARD -> {
                data.enforceInterface(DESCRIPTOR)
                disarmGuardInternal()
                reply?.writeNoException()
                reply?.writeInt(1)
                true
            }
            else -> super.onTransact(code, data, reply, flags)
        }
    }

    private fun armGuardInternal(
        targetImeId: String,
        selectedBanks: Set<String>,
        selfPackage: String,
        hexImeId: String,
    ) {
        guardTargetIme = targetImeId
        guardBanks = selectedBanks
        guardSelfPkg = selfPackage
        guardHexIme = hexImeId
        guardArmed = true
        val gen = guardGeneration.incrementAndGet()
        runCatching { guardProcess?.destroyForcibly() }
        guardProcess = null
        guardExecutor.execute { runGuardLoop(gen) }
    }

    private fun disarmGuardInternal() {
        guardArmed = false
        guardGeneration.incrementAndGet()
        val proc = guardProcess
        guardProcess = null
        runCatching { proc?.destroyForcibly() }
    }

    private fun runGuardLoop(gen: Long) {
        while (guardArmed && guardGeneration.get() == gen) {
            val proc = runCatching {
                ProcessBuilder(
                    "/system/bin/logcat", "-b", "events", "-T", "1", "-v", "tag",
                    "am_proc_start:I", "wm_create_activity:I", "wm_resume_activity:I",
                    "wm_restart_activity:I", "wm_new_intent:I", "screen_toggled:I", "*:S",
                ).redirectErrorStream(true).start()
            }.getOrNull()
            if (proc == null) {
                Thread.sleep(1_000L)
                continue
            }
            guardProcess = proc
            try {
                proc.inputStream.bufferedReader().use { reader ->
                    while (guardArmed && guardGeneration.get() == gen) {
                        val line = reader.readLine() ?: break
                        when (val ev = ShizukuReturnRules.parseLaunchEvent(line, guardBanks)) {
                            is ShizukuReturnRules.BankEvent.ScreenWake -> screenAwake = ev.awake
                            is ShizukuReturnRules.BankEvent.BankForeground -> handleBankForeground(ev.packageName)
                            null -> Unit
                        }
                    }
                }
            } catch (_: Throwable) {
                // Retry if still armed.
            } finally {
                if (guardProcess === proc) guardProcess = null
                runCatching { proc.destroyForcibly() }
            }
            if (guardArmed && guardGeneration.get() == gen) {
                for (i in 0 until 10) {
                    if (!guardArmed || guardGeneration.get() != gen) break
                    Thread.sleep(100L)
                }
            }
        }
    }

    private fun handleBankForeground(bankPkg: String) {
        if (!guardArmed) return
        val target = guardTargetIme
        val banks = guardBanks
        val selfPkg = guardSelfPkg
        val hexIme = guardHexIme
        val now = System.currentTimeMillis()
        if (now - lastProactiveSwitchAt >= PROACTIVE_SWITCH_COOLDOWN_MS || readDefaultImeInternal() == hexIme) {
            lastProactiveSwitchAt = now
            setImeInternal(target)
        }
        startWatchInternal(bankPkg, banks, selfPkg, hexIme)
    }

    private fun queryTopPackageInternal(): String? =
        runCommandFirstPackage(arrayOf("/system/bin/dumpsys", "window", "displays"), "mFocusedApp")
            ?: runCommandFirstPackage(arrayOf("/system/bin/dumpsys", "activity", "activities"), "ResumedActivity")

    private fun readDefaultImeInternal(): String? {
        val output = runCommandOutput(
            arrayOf("/system/bin/settings", "get", "secure", "default_input_method"),
            2_000L,
        ) ?: return null
        return output.trim().takeIf { it.isNotEmpty() && it != "null" }
    }

    private fun isScreenAwakeInternal(): Boolean {
        if (!screenAwake) return false
        val line = runCommandFirstLine(arrayOf("/system/bin/dumpsys", "power"), "mWakefulness=")
        return if (line != null) ShizukuReturnRules.parseWakefulnessAwake(line) else screenAwake
    }

    private fun setImeInternal(imeId: String): Boolean {
        if (!ShizukuReturnRules.isValidImeId(imeId)) return false
        // Prefer modern cmd input_method (fast, no shell pipeline); fallback to ime script if needed.
        return runCommandOk(arrayOf("/system/bin/cmd", "input_method", "ime", "set", imeId)) ||
            runCommandOk(arrayOf("/system/bin/ime", "set", imeId))
    }

    private fun startWatchInternal(
        bankPackage: String,
        selectedBanks: Set<String>,
        selfPackage: String,
        hexImeId: String,
    ) {
        val myGen = watchGeneration.incrementAndGet()
        watchExecutor.execute {
            val startedAt = System.currentTimeMillis()
            var seenBank = false
            var outsidePolls = 0
            val initialIme = readDefaultImeInternal()
            var sawNonHex = !initialIme.isNullOrBlank() && initialIme != hexImeId
            try {
                while (watchGeneration.get() == myGen && System.currentTimeMillis() - startedAt < MAX_WATCH_MS) {
                    val currentIme = readDefaultImeInternal()
                    val isHex = currentIme == hexImeId
                    val elapsed = System.currentTimeMillis() - startedAt
                    if (!currentIme.isNullOrBlank() && !isHex) sawNonHex = true
                    if (isHex && ShizukuReturnRules.shouldStopWatchingOnHexDefault(sawNonHex, elapsed)) break
                    val top = queryTopPackageInternal()
                    if (top == bankPackage || (top != null && top in selectedBanks)) seenBank = true
                    val nowElapsed = System.currentTimeMillis() - startedAt
                    val awakeNow = if (screenAwake && outsidePolls >= ShizukuReturnRules.EXIT_CONFIRM_POLLS - 1) {
                        isScreenAwakeInternal()
                    } else {
                        screenAwake
                    }
                    outsidePolls = ShizukuReturnRules.nextOutsideCount(
                        bankPackage,
                        top,
                        selectedBanks,
                        selfPackage,
                        seenBank,
                        nowElapsed,
                        outsidePolls,
                        screenAwake = awakeNow,
                    )
                    if (ShizukuReturnRules.shouldRestoreHex(
                            bankPackage,
                            top,
                            selectedBanks,
                            selfPackage,
                            seenBank,
                            nowElapsed,
                            consecutiveOutside = outsidePolls,
                            screenAwake = awakeNow,
                        )
                    ) {
                        setImeInternal(hexImeId)
                        Thread.sleep(150L)
                        if (readDefaultImeInternal() != hexImeId) setImeInternal(hexImeId)
                        break
                    }
                    Thread.sleep(POLL_MS)
                }
            } catch (_: Throwable) {
                // Best-effort watcher inside privileged shell daemon.
            } finally {
                if (!guardArmed && watchGeneration.get() == myGen) {
                    val idleDeadline = System.currentTimeMillis() + IDLE_EXIT_MS
                    while (!guardArmed && watchGeneration.get() == myGen && System.currentTimeMillis() < idleDeadline) {
                        Thread.sleep(100L)
                    }
                    if (!guardArmed && watchGeneration.get() == myGen &&
                        System.currentTimeMillis() - lastActivityAt >= IDLE_EXIT_MS - 100L
                    ) {
                        exitProcess(0)
                    }
                }
            }
        }
    }

    private fun runCommandFirstLine(args: Array<String>, stopNeedle: String): String? {
        val process = runCatching {
            ProcessBuilder(*args).redirectErrorStream(true).start()
        }.getOrNull() ?: return null
        return try {
            val reader = process.inputStream.bufferedReader()
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
            while (System.nanoTime() < deadline) {
                val line = reader.readLine() ?: break
                if (stopNeedle in line) {
                    process.destroyForcibly()
                    return line
                }
            }
            process.destroyForcibly()
            null
        } catch (_: Throwable) {
            runCatching { process.destroyForcibly() }
            null
        }
    }

    private fun runCommandFirstPackage(args: Array<String>, stopNeedle: String): String? {
        val process = runCatching {
            ProcessBuilder(*args).redirectErrorStream(true).start()
        }.getOrNull() ?: return null
        return try {
            val reader = process.inputStream.bufferedReader()
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
            val collected = StringBuilder()
            while (System.nanoTime() < deadline) {
                val line = reader.readLine() ?: break
                if (stopNeedle in line) {
                    val direct = ShizukuReturnRules.parseTopResumedPackage(line)
                    if (direct != null) {
                        process.destroyForcibly()
                        return direct
                    }
                }
                if (collected.length < 4096) collected.append(line).append('\n')
            }
            if (!process.waitFor(500, TimeUnit.MILLISECONDS)) process.destroyForcibly()
            ShizukuReturnRules.parseTopResumedPackage(collected.toString())
        } catch (_: Throwable) {
            runCatching { process.destroyForcibly() }
            null
        }
    }

    private fun runCommandOutput(args: Array<String>, timeoutMs: Long): String? {
        val process = runCatching {
            ProcessBuilder(*args).redirectErrorStream(true).start()
        }.getOrNull() ?: return null
        return try {
            val out = process.inputStream.bufferedReader().use { it.readText() }
            val finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                process.destroyForcibly()
                null
            } else {
                out
            }
        } catch (_: Throwable) {
            runCatching { process.destroyForcibly() }
            null
        }
    }

    private fun runCommandOk(args: Array<String>): Boolean {
        val process = runCatching {
            ProcessBuilder(*args).redirectErrorStream(true).start()
        }.getOrNull() ?: return false
        return try {
            val out = process.inputStream.bufferedReader().use { it.readText() }
            val finished = process.waitFor(3, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                false
            } else {
                process.exitValue() == 0 && !out.contains("Unknown", ignoreCase = true)
            }
        } catch (_: Throwable) {
            runCatching { process.destroyForcibly() }
            false
        }
    }
}

/** Optional Shizuku-backed watcher that switches IME proactively at bank launch and restores Hex+ the instant the
 * user leaves a banking app. */
internal object ShizukuBankManager {
    enum class Status { NotInstalled, NotRunning, PermissionRequired, Ready }

    private const val PREFS = "shizuku_bank"
    private const val KEY_REQUESTED = "requested"
    private const val BRIDGE_REVISION = 3

    @Volatile private var bridge: IBinder? = null
    @Volatile private var bound = false
    @Volatile private var activeArgs: Shizuku.UserServiceArgs? = null
    @Volatile private var appContext: Context? = null
    private val listenerRegistered = AtomicBoolean(false)
    private val executor = Executors.newSingleThreadExecutor { Thread(it, "Hex Shizuku Bank").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            bridge = service
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            bridge = null
            bound = false
        }
    }

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == 4201 && grantResult == PackageManager.PERMISSION_GRANTED) {
            appContext?.let(::requestConnect)
        }
    }

    fun isPackageInstalled(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
        true
    }.getOrDefault(false)

    fun status(context: Context): Status {
        if (!isPackageInstalled(context)) return Status.NotInstalled
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!alive) return Status.NotRunning
        return try {
            if (Shizuku.isPreV11()) {
                if (context.checkSelfPermission(rikka.shizuku.ShizukuProvider.PERMISSION) == PackageManager.PERMISSION_GRANTED) {
                    Status.Ready
                } else {
                    Status.PermissionRequired
                }
            } else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                Status.Ready
            } else {
                Status.PermissionRequired
            }
        } catch (_: Throwable) {
            Status.NotRunning
        }
    }

    fun openShizukuApp(context: Context): Boolean = runCatching {
        val launch = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api") ?: return false
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launch)
        true
    }.getOrDefault(false)

    /** Registers Shizuku's permission callback and requests authorization if needed. Returns true if granted or dialog shown. */
    fun requestPermission(context: Context, requestCode: Int = 4201): Boolean {
        val app = context.applicationContext
        appContext = app
        return runCatching {
            if (listenerRegistered.compareAndSet(false, true)) {
                Shizuku.addRequestPermissionResultListener(permissionListener)
            }
            when (status(app)) {
                Status.Ready -> { requestConnect(app); true }
                Status.PermissionRequired -> {
                    if (Shizuku.isPreV11()) false
                    else { Shizuku.requestPermission(requestCode); true }
                }
                else -> false
            }
        }.getOrDefault(false)
    }

    @Synchronized
    private fun requestConnect(app: Context) {
        val existing = bridge
        if (existing != null && existing.isBinderAlive) return
        if (bound) unbindBridge()
        bridge = null
        bound = false
        if (status(app) != Status.Ready) return
        runCatching {
            val args = Shizuku.UserServiceArgs(ComponentName(app.packageName, ShizukuImeBridge::class.java.name))
                .processNameSuffix("shizuku")
                .version(BuildConfig.VERSION_CODE * 100 + BRIDGE_REVISION)
                .daemon(true)
                .debuggable(BuildConfig.DEBUG)
            activeArgs = args
            Shizuku.bindUserService(args, connection)
            bound = true
        }
    }

    @Synchronized
    private fun unbindBridge() {
        val args = activeArgs
        bridge = null
        bound = false
        activeArgs = null
        if (args != null) {
            runCatching { Shizuku.unbindUserService(args, connection, true) }
        }
    }

    /** Waits for the live Shizuku user-service binder, binding it on demand if not yet connected. */
    private fun awaitBridge(app: Context, timeoutMs: Long = 2_800L): IBinder? {
        val current = bridge
        if (current != null && current.isBinderAlive) return current
        if (status(app) != Status.Ready) return null
        requestConnect(app)
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val b = bridge
            if (b != null && b.isBinderAlive) return b
            Thread.sleep(25L)
        }
        return null
    }

    /** Fast one-shot IME switch via Shizuku user-service (retries once if Settings.Secure hasn't updated yet). */
    fun switchImeAsync(context: Context, targetImeId: String, onDone: ((Boolean) -> Unit)? = null) {
        val app = context.applicationContext
        appContext = app
        executor.execute {
            val t0 = SystemClock_elapsed()
            var ok = false
            runCatching {
                val b = awaitBridge(app, 2_800L)
                if (b != null && ShizukuReturnRules.isValidImeId(targetImeId)) {
                    ok = setIme(b, targetImeId)
                    if (ok && !isImeSelected(app, targetImeId)) {
                        Thread.sleep(100L)
                        setIme(b, targetImeId)
                    }
                    ok = ok && isImeSelected(app, targetImeId)
                }
            }
            Diagnostics.recordBankEvent(if (ok) "shizuku_switch_ok" else "shizuku_switch_fail", SystemClock_elapsed() - t0)
            val result = ok
            if (onDone != null) main.post { onDone(result) }
        }
    }

    private fun isImeSelected(app: Context, targetImeId: String): Boolean {
        val current = android.provider.Settings.Secure.getString(app.contentResolver, android.provider.Settings.Secure.DEFAULT_INPUT_METHOD)
        return current == targetImeId
    }

    /** Fast one-shot IME switch followed immediately by the shell-side watcher that restores Hex+ on bank exit. */
    fun switchAndWatchAsync(
        context: Context,
        targetImeId: String,
        bankPackage: String,
        selectedBanks: Set<String>,
        onDone: ((Boolean) -> Unit)? = null,
    ) = ensureBankSwitchAndWatch(context, targetImeId, bankPackage, selectedBanks, alreadySwitchedByIme = false, onDone = onDone)

    /** Ensures the target IME is selected (skipping duplicate `cmd ime set` if `BankSwitch.switchToIme` already flipped
     * Settings.Secure) and starts the shell-side return watcher before the app leaves foreground. */
    fun ensureBankSwitchAndWatch(
        context: Context,
        targetImeId: String,
        bankPackage: String,
        selectedBanks: Set<String>,
        alreadySwitchedByIme: Boolean,
        onDone: ((Boolean) -> Unit)? = null,
    ) {
        val app = context.applicationContext
        appContext = app
        val hexImeId = "${app.packageName}/ly.anoma.hex.keyboard.HexKeyboard"
        executor.execute {
            val t0 = SystemClock_elapsed()
            var ok = alreadySwitchedByIme && isImeSelected(app, targetImeId)
            runCatching {
                val b = awaitBridge(app, 2_800L)
                if (b != null && ShizukuReturnRules.isValidImeId(targetImeId)) {
                    if (!isImeSelected(app, targetImeId)) {
                        var switched = setIme(b, targetImeId)
                        if (switched && !isImeSelected(app, targetImeId)) {
                            Thread.sleep(100L)
                            switched = setIme(b, targetImeId)
                        }
                        ok = switched && isImeSelected(app, targetImeId)
                    } else {
                        ok = true
                    }
                    if (ok || !BankSwitch.isHexDefault(app)) {
                        startWatch(b, bankPackage, selectedBanks, app.packageName, hexImeId)
                    }
                }
            }
            Diagnostics.recordBankEvent(if (ok) "bank_switch_watch_ok" else "bank_switch_watch_fail", SystemClock_elapsed() - t0)
            val result = ok
            if (onDone != null) main.post { onDone(result) }
        }
    }

    /** Connects and starts the in-shell watcher; restores Hex+ IME automatically on first exit from a banking app. */
    fun startWatchingAfterBankSwitch(context: Context, bankPackage: String, selectedBanks: Set<String>) {
        val app = context.applicationContext
        appContext = app
        val pref = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!pref.getBoolean(KEY_REQUESTED, false)) {
            pref.edit().putBoolean(KEY_REQUESTED, true).apply()
            if (status(app) == Status.PermissionRequired) requestPermission(app)
        }
        if (status(app) != Status.Ready) return
        val hexImeId = "${app.packageName}/ly.anoma.hex.keyboard.HexKeyboard"
        executor.execute {
            runCatching {
                val b = awaitBridge(app, 2_800L) ?: return@execute
                startWatch(b, bankPackage, selectedBanks, app.packageName, hexImeId)
            }
        }
    }

    /** Arms the privileged event-driven guard that switches to [targetImeId] at T+0ms when any selected bank launches. */
    fun armProactiveGuard(context: Context, targetImeId: String, selectedBanks: Set<String>) {
        val app = context.applicationContext
        appContext = app
        if (selectedBanks.isEmpty() || !ShizukuReturnRules.isValidImeId(targetImeId) || status(app) != Status.Ready) {
            disarmProactiveGuard()
            return
        }
        val hexImeId = "${app.packageName}/ly.anoma.hex.keyboard.HexKeyboard"
        executor.execute {
            val t0 = SystemClock_elapsed()
            var ok = false
            runCatching {
                val b = awaitBridge(app, 2_800L)
                if (b != null) {
                    ok = armGuard(b, targetImeId, selectedBanks, app.packageName, hexImeId)
                }
            }
            Diagnostics.recordBankEvent(if (ok) "guard_armed" else "guard_arm_fail", SystemClock_elapsed() - t0)
        }
    }

    fun disarmProactiveGuard() {
        executor.execute {
            runCatching {
                val b = bridge
                if (b != null && b.isBinderAlive) disarmGuard(b)
            }
            Diagnostics.recordBankEvent("guard_disarmed")
        }
    }

    fun stopWatching() {
        executor.execute {
            runCatching {
                val b = bridge
                if (b != null && b.isBinderAlive) {
                    disarmGuard(b)
                    stopWatch(b)
                }
            }
            synchronized(this@ShizukuBankManager) { unbindBridge() }
            Diagnostics.recordBankEvent("shizuku_stopped")
        }
    }

    private fun startWatch(
        binder: IBinder,
        bankPackage: String,
        selectedBanks: Set<String>,
        selfPackage: String,
        hexImeId: String,
    ): Boolean = runCatching {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(ShizukuImeBridge.DESCRIPTOR)
            data.writeString(bankPackage)
            data.writeStringList(selectedBanks.toList())
            data.writeString(selfPackage)
            data.writeString(hexImeId)
            binder.transact(ShizukuImeBridge.CODE_START_WATCH, data, reply, 0)
            reply.readException()
            reply.readInt() != 0
        } finally {
            reply.recycle()
            data.recycle()
        }
    }.getOrDefault(false)

    private fun stopWatch(binder: IBinder): Boolean = runCatching {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(ShizukuImeBridge.DESCRIPTOR)
            binder.transact(ShizukuImeBridge.CODE_STOP_WATCH, data, reply, 0)
            reply.readException()
            reply.readInt() != 0
        } finally {
            reply.recycle()
            data.recycle()
        }
    }.getOrDefault(false)

    private fun armGuard(
        binder: IBinder,
        targetImeId: String,
        selectedBanks: Set<String>,
        selfPackage: String,
        hexImeId: String,
    ): Boolean = runCatching {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(ShizukuImeBridge.DESCRIPTOR)
            data.writeString(targetImeId)
            data.writeStringList(selectedBanks.toList())
            data.writeString(selfPackage)
            data.writeString(hexImeId)
            binder.transact(ShizukuImeBridge.CODE_ARM_GUARD, data, reply, 0)
            reply.readException()
            reply.readInt() != 0
        } finally {
            reply.recycle()
            data.recycle()
        }
    }.getOrDefault(false)

    private fun disarmGuard(binder: IBinder): Boolean = runCatching {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(ShizukuImeBridge.DESCRIPTOR)
            binder.transact(ShizukuImeBridge.CODE_DISARM_GUARD, data, reply, 0)
            reply.readException()
            reply.readInt() != 0
        } finally {
            reply.recycle()
            data.recycle()
        }
    }.getOrDefault(false)

    private fun queryTopPackage(binder: IBinder): String? = runCatching {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(ShizukuImeBridge.DESCRIPTOR)
            binder.transact(ShizukuImeBridge.CODE_TOP_PACKAGE, data, reply, 0)
            reply.readException()
            reply.readString()
        } finally {
            reply.recycle()
            data.recycle()
        }
    }.getOrNull()

    private fun setIme(binder: IBinder, imeId: String): Boolean = runCatching {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(ShizukuImeBridge.DESCRIPTOR)
            data.writeString(imeId)
            binder.transact(ShizukuImeBridge.CODE_SET_IME, data, reply, 0)
            reply.readException()
            reply.readInt() != 0
        } finally {
            reply.recycle()
            data.recycle()
        }
    }.getOrDefault(false)

    private fun SystemClock_elapsed(): Long = android.os.SystemClock.elapsedRealtime()
}
