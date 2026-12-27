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
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.system.exitProcess
import ly.anoma.hex.BuildConfig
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
    )
    const val EXIT_CONFIRM_POLLS = 3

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

    /** Whether Hex+ should be restored now: once the bank has been entered (`seenBank`) or after the cold-launch
     * grace period, as soon as the foreground package leaves the selected banking apps for enough consecutive polls. */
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
    ): Boolean {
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
    ): Int {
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
 * Provides fast read-only top-activity inspection and `cmd input_method ime set <id>` via binder transactions. */
class ShizukuImeBridge : Binder() {
    companion object {
        const val DESCRIPTOR = "ly.anoma.hex.keyboard.ShizukuImeBridge"
        const val CODE_PING = 1
        const val CODE_TOP_PACKAGE = 2
        const val CODE_SET_IME = 3
        const val CODE_START_WATCH = 4
        const val CODE_STOP_WATCH = 5
        private const val POLL_MS = 350L
        private const val MAX_WATCH_MS = 15 * 60 * 1000L
        private const val IDLE_EXIT_MS = 2_000L
    }

    private val watchGeneration = AtomicLong(0L)
    @Volatile private var lastActivityAt = System.currentTimeMillis()
    private val watchExecutor = Executors.newSingleThreadExecutor {
        Thread(it, "Hex Shizuku Watcher").apply { isDaemon = true }
    }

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
                    while (watchGeneration.get() == stoppedGen && System.currentTimeMillis() < idleDeadline) {
                        Thread.sleep(100L)
                    }
                    if (watchGeneration.get() == stoppedGen &&
                        System.currentTimeMillis() - lastActivityAt >= IDLE_EXIT_MS - 100L
                    ) {
                        exitProcess(0)
                    }
                }
                reply?.writeNoException()
                reply?.writeInt(1)
                true
            }
            else -> super.onTransact(code, data, reply, flags)
        }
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
                    outsidePolls = ShizukuReturnRules.nextOutsideCount(
                        bankPackage,
                        top,
                        selectedBanks,
                        selfPackage,
                        seenBank,
                        nowElapsed,
                        outsidePolls,
                    )
                    if (ShizukuReturnRules.shouldRestoreHex(
                            bankPackage,
                            top,
                            selectedBanks,
                            selfPackage,
                            seenBank,
                            nowElapsed,
                            consecutiveOutside = outsidePolls,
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
                if (watchGeneration.get() == myGen) {
                    val idleDeadline = System.currentTimeMillis() + IDLE_EXIT_MS
                    while (watchGeneration.get() == myGen && System.currentTimeMillis() < idleDeadline) {
                        Thread.sleep(100L)
                    }
                    if (watchGeneration.get() == myGen &&
                        System.currentTimeMillis() - lastActivityAt >= IDLE_EXIT_MS - 100L
                    ) {
                        exitProcess(0)
                    }
                }
            }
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

/** Optional Shizuku-backed watcher that restores Hex+ automatically the instant the user leaves a banking app. */
internal object ShizukuBankManager {
    enum class Status { NotInstalled, NotRunning, PermissionRequired, Ready }

    private const val PREFS = "shizuku_bank"
    private const val KEY_REQUESTED = "requested"
    private const val BRIDGE_REVISION = 2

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
    private fun awaitBridge(app: Context, timeoutMs: Long = 1_500L): IBinder? {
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
            var ok = false
            runCatching {
                val b = awaitBridge(app, 1_500L)
                if (b != null && ShizukuReturnRules.isValidImeId(targetImeId)) {
                    ok = setIme(b, targetImeId)
                    if (ok && !isImeSelected(app, targetImeId)) {
                        Thread.sleep(100L)
                        setIme(b, targetImeId)
                    }
                    ok = ok && isImeSelected(app, targetImeId)
                }
            }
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
    ) {
        val app = context.applicationContext
        appContext = app
        val hexImeId = "${app.packageName}/ly.anoma.hex.keyboard.HexKeyboard"
        executor.execute {
            var ok = false
            runCatching {
                val b = awaitBridge(app, 1_500L)
                if (b != null && ShizukuReturnRules.isValidImeId(targetImeId)) {
                    var switched = setIme(b, targetImeId)
                    if (switched && !isImeSelected(app, targetImeId)) {
                        Thread.sleep(100L)
                        switched = setIme(b, targetImeId)
                    }
                    ok = switched && isImeSelected(app, targetImeId)
                    if (ok || !BankSwitch.isHexDefault(app)) {
                        startWatch(b, bankPackage, selectedBanks, app.packageName, hexImeId)
                    }
                }
            }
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
                val b = awaitBridge(app, 2_000L) ?: return@execute
                startWatch(b, bankPackage, selectedBanks, app.packageName, hexImeId)
            }
        }
    }

    fun stopWatching() {
        executor.execute {
            runCatching {
                val b = bridge
                if (b != null && b.isBinderAlive) stopWatch(b)
            }
            synchronized(this@ShizukuBankManager) { unbindBridge() }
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
}
