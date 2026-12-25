package ly.anoma.hex.keyboard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Restores pinned Safe Open shortcuts disabled by an app update without needing RECEIVE_BOOT_COMPLETED. */
class SafeOpenShortcutsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            BankSwitch.restorePinnedShortcuts(context)
        }
    }
}
