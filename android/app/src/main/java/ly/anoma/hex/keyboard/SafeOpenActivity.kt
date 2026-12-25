package ly.anoma.hex.keyboard

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import ly.anoma.hex.R
import ly.anoma.hex.typing.TypingPreferences

/** Opens a selected banking app with the phone's keyboard already active, for banks that refuse third-party IMEs even
 * when auto-switch did not get a chance to run. Launched from the pinned "Safe Open" home-screen shortcut. */
class SafeOpenActivity : Activity() {
    companion object {
        const val EXTRA_APP = "app"
        private const val WAIT_MS = 2_500L
        private const val POLL_MS = 50L
    }

    private val handler = Handler(Looper.getMainLooper())
    private var targetPackage: String = ""
    private var startedAt = 0L
    private var showingPicker = false
    private var lostFocusForPicker = false

    private val poll = Runnable { checkSwitched() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
        val pkg = BankSwitchRules.safeOpenPackage(intent?.getStringExtra(EXTRA_APP), packageName)
        if (pkg == null || packageManager.getLaunchIntentForPackage(pkg) == null) {
            if (pkg != null) Toast.makeText(this, R.string.banking_app_not_installed, Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        targetPackage = pkg
        startedAt = SystemClock.uptimeMillis()
        if (!BankSwitch.isHexDefault(this)) {
            openTarget()
            return
        }
        val prefs = TypingPreferences(this)
        val target = BankSwitch.findTargetIme(this, packageName, prefs.bankTargetIme)
        val switched = target != null && switchUsingLiveIme(target.id)
        if (switched) {
            BankSwitch.notifyBackToHex(this)
            handler.postDelayed(poll, POLL_MS)
        } else {
            showPickerFallback()
        }
    }

    private fun switchUsingLiveIme(id: String): Boolean {
        val live = activeHexKeyboard
        if (live != null && BankSwitch.switchToIme(live, id)) return true
        // Fallback using this activity's own IMM token when the IME service isn't bound in this process.
        val imm = getSystemService(InputMethodManager::class.java) ?: return false
        val token = window?.decorView?.windowToken ?: return false
        @Suppress("DEPRECATION")
        return runCatching { imm.setInputMethod(token, id); true }.getOrDefault(false)
    }

    private fun checkSwitched() {
        if (isFinishing) return
        if (!BankSwitch.isHexDefault(this)) {
            openTarget()
            return
        }
        if (SystemClock.uptimeMillis() - startedAt < WAIT_MS) {
            handler.postDelayed(poll, POLL_MS)
        } else {
            showPickerFallback()
        }
    }

    private fun showPickerFallback() {
        if (isFinishing) return
        showingPicker = true
        runCatching { getSystemService(InputMethodManager::class.java)?.showInputMethodPicker() }
        // If the picker never takes focus, open the bank anyway after a grace period.
        handler.postDelayed({ if (!isFinishing) openTarget() }, 8_000L)
    }

    private fun openTarget() {
        if (isFinishing) return
        handler.removeCallbacksAndMessages(null)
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

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!showingPicker) return
        if (!hasFocus) {
            lostFocusForPicker = true
        } else if (lostFocusForPicker) {
            openTarget()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
