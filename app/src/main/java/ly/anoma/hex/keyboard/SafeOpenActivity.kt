package ly.anoma.hex.keyboard

import android.app.Activity
import android.content.Intent
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.Toast
import ly.anoma.hex.R
import ly.anoma.hex.diagnostics.Diagnostics
import ly.anoma.hex.typing.TypingPreferences

/** Opens a selected banking app with the phone's keyboard already active, for banks that refuse third-party IMEs even
 * when auto-switch did not get a chance to run. Launched from the pinned "Safe Open" home-screen shortcut. */
class SafeOpenActivity : Activity() {
    companion object {
        const val EXTRA_APP = "app"
        private const val COLD_WAKE_TIMEOUT_MS = 1_200L
        private const val SWITCH_CONFIRM_MS = 1_500L
        private const val PICKER_TIMEOUT_MS = 12_000L
        private const val SWITCH_SETTLE_SHIZUKU_MS = 350L
        private const val SWITCH_SETTLE_IME_MS = 350L
    }

    private enum class Phase { Idle, ColdWake, Switching, Picker, Done }

    private val handler = Handler(Looper.getMainLooper())
    private var phase = Phase.Idle
    private var targetPackage = ""
    private var targetImeId = ""
    private var wakeEdit: EditText? = null
    private var pendingPickerOnFocus = false
    private var lostFocusForPicker = false
    private var observerRegistered = false
    private var cancelWakeListener: (() -> Unit)? = null

    private val imeObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            if (phase != Phase.Done && !BankSwitch.isHexDefault(this@SafeOpenActivity)) {
                onSwitchedAndOpen()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
        window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)

        val pkg = BankSwitchRules.safeOpenPackage(intent?.getStringExtra(EXTRA_APP), packageName)
        if (pkg == null || packageManager.getLaunchIntentForPackage(pkg) == null) {
            if (pkg != null) Toast.makeText(this, R.string.banking_app_not_installed, Toast.LENGTH_SHORT).show()
            finishQuietly()
            return
        }
        targetPackage = pkg

        val typing = TypingPreferences(this)
        if (!BankSwitch.isHexDefault(this)) {
            if (typing.bankShizukuReturn) {
                ShizukuBankManager.startWatchingAfterBankSwitch(this, targetPackage, typing.bankSwitchApps)
            }
            openTargetAndFinish()
            return
        }

        val target = BankSwitch.findTargetIme(this, packageName, typing.bankTargetIme)
        if (target == null) {
            Toast.makeText(this, R.string.banking_no_target_ime, Toast.LENGTH_LONG).show()
            finishQuietly()
            return
        }
        targetImeId = target.id

        val shizukuReady = typing.bankShizukuReturn && ShizukuBankManager.status(this) == ShizukuBankManager.Status.Ready
        if (shizukuReady) {
            phase = Phase.Switching
            Diagnostics.recordBankEvent("safe_open_shizuku_start")
            var settled = false
            val fallback = Runnable {
                if (phase == Phase.Switching && !isFinishing && !settled) {
                    settled = true
                    Diagnostics.recordBankEvent("safe_open_shizuku_timeout")
                    registerImeObserver()
                    val live = BankSwitch.liveImeIfReady()
                    if (live != null) beginSilentSwitch(live) else beginColdWake()
                }
            }
            handler.postDelayed(fallback, 3_200L)
            ShizukuBankManager.switchAndWatchAsync(this, targetImeId, targetPackage, typing.bankSwitchApps) { ok ->
                if (phase != Phase.Switching || isFinishing || settled) return@switchAndWatchAsync
                settled = true
                handler.removeCallbacks(fallback)
                if (ok || !BankSwitch.isHexDefault(this)) {
                    onSwitchedAndOpen(watcherAlreadyStarted = true)
                } else {
                    registerImeObserver()
                    val live = BankSwitch.liveImeIfReady()
                    if (live != null) beginSilentSwitch(live) else beginColdWake()
                }
            }
            return
        }

        registerImeObserver()
        val live = BankSwitch.liveImeIfReady()
        if (live != null) {
            beginSilentSwitch(live)
        } else {
            beginColdWake()
        }
    }

    private fun registerImeObserver() {
        if (observerRegistered) return
        runCatching {
            contentResolver.registerContentObserver(
                Settings.Secure.getUriFor(Settings.Secure.DEFAULT_INPUT_METHOD),
                false,
                imeObserver,
            )
            observerRegistered = true
        }
    }

    private fun beginColdWake() {
        phase = Phase.ColdWake
        val edit = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT
            showSoftInputOnFocus = false
            isFocusable = true
            isFocusableInTouchMode = true
            alpha = 0f
            layoutParams = ViewGroup.LayoutParams(1, 1)
        }
        wakeEdit = edit
        setContentView(edit)
        edit.requestFocus()

        cancelWakeListener = BankSwitch.awaitLiveIme { live ->
            if (phase == Phase.ColdWake && !isFinishing) {
                handler.removeCallbacksAndMessages(null)
                beginSilentSwitch(live)
            }
        }
        handler.postDelayed({
            if (phase == Phase.ColdWake && !isFinishing) {
                cancelWakeListener?.invoke()
                cancelWakeListener = null
                beginPickerFallback()
            }
        }, COLD_WAKE_TIMEOUT_MS)
    }

    private fun beginSilentSwitch(live: HexKeyboard) {
        if (phase == Phase.Done || isFinishing) return
        phase = Phase.Switching
        if (!BankSwitch.switchToIme(live, targetImeId)) {
            beginPickerFallback()
            return
        }
        if (!BankSwitch.isHexDefault(this)) {
            onSwitchedAndOpen()
            return
        }
        val confirmChecks = longArrayOf(150L, 450L, SWITCH_CONFIRM_MS)
        confirmChecks.forEach { delay ->
            handler.postDelayed({
                if (phase == Phase.Switching && !isFinishing && !BankSwitch.isHexDefault(this)) {
                    onSwitchedAndOpen()
                } else if (delay == SWITCH_CONFIRM_MS && phase == Phase.Switching && !isFinishing) {
                    beginPickerFallback()
                }
            }, delay)
        }
    }

    private fun beginPickerFallback() {
        if (phase == Phase.Done || phase == Phase.Picker || isFinishing) return
        handler.removeCallbacksAndMessages(null)
        phase = Phase.Picker
        lostFocusForPicker = false
        if (wakeEdit == null) {
            val focus = View(this).apply { isFocusableInTouchMode = true }
            setContentView(focus)
            focus.requestFocus()
        }
        if (hasWindowFocus()) {
            handler.postDelayed({ showPickerNow() }, 80L)
        } else {
            pendingPickerOnFocus = true
        }
        handler.postDelayed({
            if (phase == Phase.Picker && !isFinishing) {
                when (BankSwitchRules.decideSafeOpenOutcome(BankSwitch.isHexDefault(this))) {
                    SafeOpenOutcome.OpenBank -> onSwitchedAndOpen()
                    SafeOpenOutcome.AbortNotSwitched -> abortNotSwitched()
                }
            }
        }, PICKER_TIMEOUT_MS)
    }

    private fun showPickerNow() {
        if (phase != Phase.Picker || isFinishing) return
        Toast.makeText(this, R.string.banking_pick_keyboard_toast, Toast.LENGTH_SHORT).show()
        val shown = runCatching {
            getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
            true
        }.getOrDefault(false)
        if (!shown) abortNotSwitched()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (isFinishing || phase == Phase.Done) return
        if (hasFocus && phase == Phase.ColdWake) {
            wakeEdit?.let { edit ->
                edit.requestFocus()
                runCatching { getSystemService(InputMethodManager::class.java)?.restartInput(edit) }
            }
            return
        }
        if (phase != Phase.Picker) return
        if (hasFocus && pendingPickerOnFocus) {
            pendingPickerOnFocus = false
            handler.postDelayed({ showPickerNow() }, 80L)
            return
        }
        if (!hasFocus) {
            lostFocusForPicker = true
        } else if (lostFocusForPicker) {
            if (!BankSwitch.isHexDefault(this)) {
                onSwitchedAndOpen()
            } else {
                handler.postDelayed({
                    if (phase == Phase.Picker && !isFinishing) {
                        when (BankSwitchRules.decideSafeOpenOutcome(BankSwitch.isHexDefault(this))) {
                            SafeOpenOutcome.OpenBank -> onSwitchedAndOpen()
                            SafeOpenOutcome.AbortNotSwitched -> abortNotSwitched()
                        }
                    }
                }, 150L)
            }
        }
    }

    private fun onSwitchedAndOpen(watcherAlreadyStarted: Boolean = false) {
        if (phase == Phase.Done || isFinishing) return
        phase = Phase.Done
        Diagnostics.recordBankEvent("safe_open_switched")
        handler.removeCallbacksAndMessages(null)
        BankSwitch.notifyBackToHex(this, BankSwitch.appLabel(this, targetPackage))
        val typing = TypingPreferences(this)
        if (!watcherAlreadyStarted && typing.bankShizukuReturn) {
            ShizukuBankManager.startWatchingAfterBankSwitch(this, targetPackage, typing.bankSwitchApps)
        }
        handler.postDelayed(
            { if (!isFinishing) openTargetAndFinish() },
            if (watcherAlreadyStarted) SWITCH_SETTLE_SHIZUKU_MS else SWITCH_SETTLE_IME_MS,
        )
    }

    private fun abortNotSwitched() {
        if (phase == Phase.Done || isFinishing) return
        phase = Phase.Done
        handler.removeCallbacksAndMessages(null)
        Toast.makeText(this, R.string.banking_safe_open_aborted, Toast.LENGTH_LONG).show()
        finishQuietly()
    }

    private fun openTargetAndFinish() {
        val launch = packageManager.getLaunchIntentForPackage(targetPackage)
        if (launch == null) {
            Toast.makeText(this, R.string.banking_app_not_installed, Toast.LENGTH_SHORT).show()
        } else {
            runCatching { startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    private fun finishQuietly() {
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    override fun onDestroy() {
        phase = Phase.Done
        handler.removeCallbacksAndMessages(null)
        cancelWakeListener?.invoke()
        cancelWakeListener = null
        if (observerRegistered) {
            runCatching { contentResolver.unregisterContentObserver(imeObserver) }
            observerRegistered = false
        }
        super.onDestroy()
    }
}
