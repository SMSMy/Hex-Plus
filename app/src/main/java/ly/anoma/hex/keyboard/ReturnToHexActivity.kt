package ly.anoma.hex.keyboard

import android.app.Activity
import android.content.Intent
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager

/** Opened from the "Back to Hex+" notification: brings up Android's keyboard picker so returning to Hex+ is one tap.
 * Falls back to Android's keyboard settings when the picker cannot be shown. */
class ReturnToHexActivity : Activity() {
    companion object {
        const val EXTRA_ALLOW_WHEN_HEX = "allow_when_hex"
    }

    private val handler = Handler(Looper.getMainLooper())
    private var pickerRequested = false
    private var leftForPicker = false
    private var observerRegistered = false
    private var allowWhenHex = false

    private val imeObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            val isHex = BankSwitch.isHexDefault(this@ReturnToHexActivity)
            if (allowWhenHex) {
                if (isHex) BankSwitch.cancelReturnNotification(this@ReturnToHexActivity)
                finishQuietly()
            } else if (isHex) {
                BankSwitch.cancelReturnNotification(this@ReturnToHexActivity)
                finishQuietly()
            }
        }
    }

    private val openPicker = Runnable {
        if (isFinishing || pickerRequested || !hasWindowFocus()) return@Runnable
        pickerRequested = true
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
        finishQuietly()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
        allowWhenHex = intent?.getBooleanExtra(EXTRA_ALLOW_WHEN_HEX, false) == true
        if (!allowWhenHex && BankSwitch.isHexDefault(this)) {
            BankSwitch.cancelReturnNotification(this)
            finishQuietly()
            return
        }
        window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        runCatching {
            contentResolver.registerContentObserver(
                Settings.Secure.getUriFor(Settings.Secure.DEFAULT_INPUT_METHOD),
                false,
                imeObserver,
            )
            observerRegistered = true
        }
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
            handler.postDelayed({
                if (!isFinishing) {
                    if (BankSwitch.isHexDefault(this)) BankSwitch.cancelReturnNotification(this)
                    finishQuietly()
                }
            }, 150L)
            return
        }
        if (!pickerRequested) decor?.postDelayed(openPicker, 180L)
    }

    private fun finishQuietly() {
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        window?.decorView?.removeCallbacks(openPicker)
        window?.decorView?.removeCallbacks(fallbackToSettings)
        if (observerRegistered) {
            runCatching { contentResolver.unregisterContentObserver(imeObserver) }
            observerRegistered = false
        }
        super.onDestroy()
    }
}
