package ly.anoma.hex.keyboard

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager

/** Opened from the "Back to Hex+" notification: brings up Android's keyboard picker so returning to Hex+ is one tap.
 * Falls back to Android's keyboard settings when the picker cannot be shown. */
class ReturnToHexActivity : Activity() {
    private var pickerRequested = false
    private var leftForPicker = false

    private val openPicker = Runnable {
        if (isFinishing || pickerRequested || !hasWindowFocus()) return@Runnable
        pickerRequested = true
        BankSwitch.cancelReturnNotification(this)
        val imm = getSystemService(InputMethodManager::class.java)
        val shown = runCatching {
            imm?.showInputMethodPicker()
            true
        }.getOrDefault(false)
        if (shown) {
            window?.decorView?.postDelayed(fallbackToSettings, 1_400L)
        } else {
            fallbackToSettings.run()
        }
    }

    private val fallbackToSettings = Runnable {
        if (isFinishing || leftForPicker) return@Runnable
        runCatching { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
        window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        BankSwitch.cancelReturnNotification(this)
        val focus = View(this).apply { isFocusableInTouchMode = true }
        setContentView(focus)
        focus.requestFocus()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (isFinishing) return
        val decor = window?.decorView
        if (!hasFocus) {
            if (pickerRequested) {
                leftForPicker = true
                decor?.removeCallbacks(fallbackToSettings)
            }
            return
        }
        if (leftForPicker) {
            finish()
            return
        }
        if (!pickerRequested) decor?.postDelayed(openPicker, 180L)
    }

    override fun onDestroy() {
        window?.decorView?.removeCallbacks(openPicker)
        window?.decorView?.removeCallbacks(fallbackToSettings)
        super.onDestroy()
    }
}
