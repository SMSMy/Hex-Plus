package ly.anoma.hex

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ly.anoma.hex.keyboard.ClipboardHistory
import ly.anoma.hex.keyboard.ClipboardRetention
import ly.anoma.hex.keyboard.ClipboardWidgetProvider
import ly.anoma.hex.keyboard.ScreenshotClipboardRules
import ly.anoma.hex.keyboard.ScreenshotWatcher
import ly.anoma.hex.keyboard.ShareToClipboard
import ly.anoma.hex.typing.TypingPreferences

/** Settings › Keyboard › Clipboard: enable/disable history, permanent (Samsung-style) vs temporary (SwiftKey/Gboard 1h,
 * 24h, 7d) retention, image clipboard, screenshots via SAF, instant copied pill, OTP codes, secret expiry & link cleaning. */
@Composable
internal fun ClipboardSettingsPage(
    typing: TypingPreferences,
    revision: Int,
    pickScreenshotsFolder: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val history = remember(revision) { typing.clipboardHistory }
    val retention = remember(revision) { typing.clipboardRetention }
    val images = remember(revision) { typing.clipboardImages }
    val screenshots = remember(revision) { typing.clipboardScreenshots }
    val screenshotsUri = remember(revision) { typing.clipboardScreenshotsUri }
    val expireSensitive = remember(revision) { typing.clipboardExpireSensitive }
    val offerCopied = remember(revision) { typing.offerCopied }
    val otp = remember(revision) { typing.otpFromClipboard }
    val cleanLinks = remember(revision) { typing.smartPasteCleanLinks }
    val shareToClip = remember(revision) { typing.shareToClipboard }
    val hasReadGrant = remember(screenshotsUri) {
        ScreenshotWatcher.hasPersistedReadGrant(context, screenshotsUri)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card {
            Toggle(
                title = stringResource(R.string.clipboard_history),
                note = stringResource(R.string.clipboard_history_on_detail),
                on = history,
                noteLines = Int.MAX_VALUE,
                titleLines = 2,
            ) {
                typing.clipboardHistory = it
                if (it) ClipboardHistory.begin(context) else ClipboardHistory.deleteAll(context)
            }
            Rule()
            Toggle(
                title = stringResource(R.string.clipboard_images),
                note = stringResource(R.string.clipboard_images_detail),
                on = history && images,
                enabled = history,
                noteLines = Int.MAX_VALUE,
                titleLines = 2,
            ) {
                typing.clipboardImages = it
            }
            Rule()
            Toggle(
                title = stringResource(R.string.clipboard_screenshots_title),
                note = stringResource(
                    if (hasReadGrant) R.string.clipboard_screenshots_detail_ready
                    else R.string.clipboard_screenshots_detail
                ),
                on = history && images && screenshots && hasReadGrant,
                enabled = history && images,
                noteLines = Int.MAX_VALUE,
                titleLines = 2,
            ) { want ->
                if (want) {
                    if (hasReadGrant) {
                        typing.clipboardScreenshots = true
                    } else if (pickScreenshotsFolder != null) {
                        pickScreenshotsFolder()
                    }
                } else {
                    typing.clipboardScreenshots = false
                }
            }
            if (hasReadGrant && screenshotsUri.isNotBlank()) {
                Rule()
                Entry(
                    title = stringResource(R.string.clipboard_screenshots_folder_title),
                    note = ScreenshotClipboardRules.folderDisplayName(screenshotsUri),
                    value = stringResource(R.string.clipboard_screenshots_change),
                    action = { pickScreenshotsFolder?.invoke() },
                )
                Rule()
                Entry(
                    title = stringResource(R.string.clipboard_screenshots_revoke_title),
                    note = stringResource(R.string.clipboard_screenshots_revoke_detail),
                    value = "",
                    action = {
                        ScreenshotWatcher.releasePersistedReadGrant(context, screenshotsUri)
                        typing.clipboardScreenshots = false
                        typing.clipboardScreenshotsUri = ""
                        ScreenshotWatcher.clearState(context)
                    },
                )
            }
            Rule()
            Toggle(
                title = stringResource(R.string.clipboard_expire_sensitive_title),
                note = stringResource(R.string.clipboard_expire_sensitive_detail),
                on = history && expireSensitive,
                enabled = history,
                noteLines = Int.MAX_VALUE,
                titleLines = 2,
            ) {
                typing.clipboardExpireSensitive = it
            }
            Rule()
            Toggle(
                title = stringResource(R.string.offer_copied),
                note = stringResource(R.string.offer_copied_detail),
                on = offerCopied,
                noteLines = Int.MAX_VALUE,
                titleLines = 2,
            ) {
                typing.offerCopied = it
            }
            Rule()
            Toggle(
                title = stringResource(R.string.otp_from_clipboard),
                note = stringResource(R.string.otp_from_clipboard_detail),
                on = otp,
                noteLines = Int.MAX_VALUE,
                titleLines = 2,
            ) {
                typing.otpFromClipboard = it
            }
            Rule()
            Toggle(
                title = stringResource(R.string.smart_paste_clean_links),
                note = stringResource(R.string.smart_paste_clean_links_detail),
                on = cleanLinks,
                noteLines = Int.MAX_VALUE,
                titleLines = 2,
            ) {
                typing.smartPasteCleanLinks = it
            }
            Rule()
            Toggle(
                title = stringResource(R.string.share_to_clipboard_title),
                note = stringResource(R.string.share_to_clipboard_detail),
                on = history && shareToClip,
                enabled = history,
                noteLines = Int.MAX_VALUE,
                titleLines = 2,
            ) {
                typing.shareToClipboard = it
                ShareToClipboard.setEnabled(context, it && history)
            }
        }

        Label(
            stringResource(R.string.clipboard_encrypted_note),
            muted = true,
            size = 13,
            lines = Int.MAX_VALUE,
            mod = Modifier.padding(horizontal = 16.dp),
        )

        Label(
            stringResource(R.string.clipboard_retention_title),
            muted = true,
            size = 14,
            mod = Modifier.padding(start = 16.dp),
        )
        Card {
            ClipboardRetention.entries.forEachIndexed { index, mode ->
                if (index != 0) Rule()
                val titleRes = when (mode) {
                    ClipboardRetention.Permanent -> R.string.clipboard_retention_permanent
                    ClipboardRetention.Temporary -> R.string.clipboard_retention_temporary
                    ClipboardRetention.Day -> R.string.clipboard_retention_day
                    ClipboardRetention.Week -> R.string.clipboard_retention_week
                }
                val detailRes = when (mode) {
                    ClipboardRetention.Permanent -> R.string.clipboard_retention_permanent_detail
                    ClipboardRetention.Temporary -> R.string.clipboard_retention_temporary_detail
                    ClipboardRetention.Day -> R.string.clipboard_retention_day_detail
                    ClipboardRetention.Week -> R.string.clipboard_retention_week_detail
                }
                Entry(
                    title = stringResource(titleRes),
                    note = stringResource(detailRes),
                    value = if (mode == retention) "✓" else "",
                    action = if (history) ({ typing.clipboardRetention = mode }) else null,
                    titleLines = 2,
                    noteLines = Int.MAX_VALUE,
                )
            }
        }

        val widgetManager = remember(context) { AppWidgetManager.getInstance(context) }
        val canPinWidget = remember(widgetManager) {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && widgetManager?.isRequestPinAppWidgetSupported == true
        }
        Card {
            Entry(
                title = stringResource(R.string.clipboard_widget_pin_title),
                note = stringResource(
                    if (history) R.string.clipboard_widget_pin_detail else R.string.clipboard_widget_needs_history
                ),
                value = "",
                action = if (history && canPinWidget) ({
                    widgetManager?.requestPinAppWidget(
                        ComponentName(context, ClipboardWidgetProvider::class.java),
                        null,
                        null,
                    )
                    Unit
                }) else null,
                titleLines = 2,
                noteLines = Int.MAX_VALUE,
            )
        }
    }
}
