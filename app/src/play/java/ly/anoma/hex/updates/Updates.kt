package ly.anoma.hex.updates

import android.content.Context
import androidx.compose.runtime.Composable
import ly.anoma.hex.keyboard.StripNotice

/** Play builds (debug and release) have no update system: Google Play updates them, and Play forbids an app
 * updating itself any other way. Hex Preview's updater is in src/preview. These do nothing and are inlined
 * where they are called, so not even this object reaches the Play build's code. */
@Suppress("NOTHING_TO_INLINE", "UNUSED_PARAMETER")
internal object Updates {
    data class MenuInfo(
        val version: String,
        val label: String,
        val downloading: Boolean,
        val readyToInstall: Boolean,
    )
    inline fun appOpened(context: Context) = Unit
    inline fun resumePendingInstall(context: Context) = Unit
    inline fun menuInfo(context: Context): MenuInfo? = null
    inline fun keyboardShown(context: Context, secure: Boolean, show: (StripNotice?) -> Unit) = Unit
    @Composable inline fun HomeCard() = Unit
    @Composable inline fun SettingsCard() = Unit
}
