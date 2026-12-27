package ly.anoma.hex.keyboard

import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import ly.anoma.hex.R
import ly.anoma.hex.typing.TypingPreferences

/** Quick Settings tile helper and service that returns the user to Hex+ keyboard without requiring Shizuku. */
internal object ReturnToHexTile {
    private fun tile(context: Context) = ComponentName(context, ReturnToHexTileService::class.java)

    fun requestAdd(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        return runCatching {
            val sbm = context.getSystemService(StatusBarManager::class.java) ?: return false
            sbm.requestAddTileService(
                tile(context),
                context.getString(R.string.banking_tile_label),
                Icon.createWithResource(context, R.drawable.ic_hex_plus_icon),
                context.mainExecutor,
            ) {}
            true
        }.getOrDefault(false)
    }
}

class ReturnToHexTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        val hexActive = BankSwitch.isHexDefault(this)
        qsTile?.run {
            state = if (hexActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = getString(R.string.banking_tile_label)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                subtitle = getString(if (hexActive) R.string.banking_tile_active else R.string.banking_tile_tap_return)
            }
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun(::handleTap) else handleTap()
    }

    private fun handleTap() {
        if (!BankSwitch.isHexDefault(this)) {
            val typing = TypingPreferences(this)
            if (typing.bankShizukuReturn && ShizukuBankManager.status(this) == ShizukuBankManager.Status.Ready) {
                val hexImeId = "$packageName/ly.anoma.hex.keyboard.HexKeyboard"
                ShizukuBankManager.switchImeAsync(this, hexImeId) { ok ->
                    if (ok) {
                        BankSwitch.cancelReturnNotification(this)
                        onStartListening()
                    } else {
                        openPicker()
                    }
                }
                return
            }
        }
        openPicker()
    }

    private fun openPicker() {
        val intent = Intent(this, ReturnToHexActivity::class.java)
            .putExtra(ReturnToHexActivity.EXTRA_ALLOW_WHEN_HEX, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(
                    this,
                    1,
                    intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
