package ly.anoma.hex

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ly.anoma.hex.keyboard.AppProfiles
import ly.anoma.hex.keyboard.ArabicLayoutStyle
import ly.anoma.hex.keyboard.KeyboardShape
import ly.anoma.hex.keyboard.ShizukuBankManager
import ly.anoma.hex.keyboard.TranslateTarget
import ly.anoma.hex.keyboard.ClipboardHistory
import ly.anoma.hex.keyboard.ClipboardRetention
import ly.anoma.hex.keyboard.HoldDelay
import ly.anoma.hex.keyboard.HoldSpace
import ly.anoma.hex.keyboard.IdleBarMode
import ly.anoma.hex.keyboard.KeyColor
import ly.anoma.hex.keyboard.KeyCornerStyle
import ly.anoma.hex.keyboard.KeyTextScale
import ly.anoma.hex.keyboard.KeyboardBottomSpace
import ly.anoma.hex.keyboard.KeyboardFont
import ly.anoma.hex.keyboard.KeyboardHeight
import ly.anoma.hex.keyboard.ScreenshotWatcher
import ly.anoma.hex.keyboard.ShareToClipboard
import ly.anoma.hex.keyboard.SpaceSlide
import ly.anoma.hex.speech.AiCallResult
import ly.anoma.hex.speech.AiErrorKind
import ly.anoma.hex.speech.AiPreferences
import ly.anoma.hex.speech.AiSettingsAgent
import ly.anoma.hex.speech.CancelToken
import ly.anoma.hex.speech.DictationLanguage
import ly.anoma.hex.speech.OpenCodeClient
import ly.anoma.hex.speech.SettingChange
import ly.anoma.hex.speech.SettingId
import ly.anoma.hex.speech.SettingValue
import ly.anoma.hex.speech.SettingsPlanResult
import ly.anoma.hex.speech.SettingsPlanStatus
import ly.anoma.hex.speech.SettingsTurn
import ly.anoma.hex.speech.Spoken
import ly.anoma.hex.speech.SpeechEngine
import ly.anoma.hex.speech.SpeechPreferences
import ly.anoma.hex.speech.Style
import ly.anoma.hex.typing.TypingPreferences

/** Detailed readiness state for the Settings Assistant so the UI tells the user the exact missing step. */
internal enum class SettingsAgentState {
    MissingUrl,
    MissingKey,
    MissingModel,
    AiSwitchesOff,
    Ready,
}

/** Applies validated, whitelisted [SettingChange]s to Hex AR preferences and provides 1-tap undo. */
internal object HexSettingsAdapter {
    private val CLIPBOARD_BACKUP_DIR_NAME = ClipboardHistory.UNDO_BACKUP_DIR_NAME

    data class AppliedReceipt(
        val changes: List<SettingChange>,
        val previousCustomHeight: Boolean,
        val previousKeyColors: Boolean,
        val previousKeyColor: KeyColor,
        val clipboardBackupDir: File? = null,
    )

    fun snapshot(
        speech: SpeechPreferences,
        typing: TypingPreferences,
        ai: AiPreferences,
    ): Map<SettingId, SettingValue> {
        val layout = typing.layout
        val dictation = speech.language
        val color = typing.drawnKeyColor.key
        return mapOf(
            SettingId.ArabicKeyHints to SettingValue.Bool(typing.arabicKeyHints),
            SettingId.LetterSymbols to SettingValue.Bool(typing.letterSymbols),
            SettingId.ArabicStyle to SettingValue.Choice(typing.arabicStyle.key),
            SettingId.ArabicHarakatKey to SettingValue.Bool(typing.arabicHarakatKey),
            SettingId.ArabicLatinDigits to SettingValue.Bool(typing.arabicLatinDigits),
            SettingId.KeyboardShape to SettingValue.Choice(typing.keyboardShape.key),
            SettingId.ShapeGestures to SettingValue.Bool(typing.shapeGestures),
            SettingId.NumberRow to SettingValue.Bool(typing.numberRow),
            SettingId.KeyboardLayout to SettingValue.Choice(
                when (layout) {
                    Spoken.Arabic -> "ar"
                    Spoken.English -> "en"
                    else -> "auto"
                }
            ),
            SettingId.ArabicHamzaFix to SettingValue.Bool(typing.arabicHamzaFix),
            SettingId.SelectionTools to SettingValue.Bool(typing.selectionTools),
            SettingId.TranslateLongPressEnter to SettingValue.Bool(typing.translateLongPressEnter),
            SettingId.TranslateTarget to SettingValue.Choice(typing.translateTarget.key),
            SettingId.KeyboardHeight to SettingValue.Choice(typing.height.key),
            SettingId.SpaceSlide to SettingValue.Choice(typing.spaceSlide.key),
            SettingId.SpaceSwipeVertical to SettingValue.Bool(typing.spaceSwipeVertical),
            SettingId.AutoSpacePunctuation to SettingValue.Bool(typing.autoSpacePunctuation),
            SettingId.QuickPeriod to SettingValue.Bool(typing.quickPeriod),
            SettingId.EnterTrimsTrailingSpace to SettingValue.Bool(typing.enterTrimsTrailingSpace),
            SettingId.HoldSpace to SettingValue.Choice(typing.holdSpace.key),
            SettingId.GlobeKey to SettingValue.Bool(typing.globeKey),
            SettingId.Autocorrect to SettingValue.Bool(typing.autocorrect),
            SettingId.AutoCapitalize to SettingValue.Bool(typing.autoCapitalize),
            SettingId.SwipeTyping to SettingValue.Bool(typing.swipe),
            SettingId.Popups to SettingValue.Bool(typing.popups),
            SettingId.Haptics to SettingValue.Bool(typing.haptics),
            SettingId.SilentKeys to SettingValue.Bool(typing.silentKeys),
            SettingId.KeyColor to SettingValue.Choice(color),
            SettingId.KeyCornerStyle to SettingValue.Choice(typing.keyCornerStyle.key),
            SettingId.KeyShadow to SettingValue.Bool(typing.keyShadow),
            SettingId.KeyboardFont to SettingValue.Choice(typing.keyboardFont.key),
            SettingId.KeyTextScale to SettingValue.Choice(typing.keyTextScale.key),
            SettingId.IdleBarMode to SettingValue.Choice(typing.idleBarMode.key),
            SettingId.KeyboardBottomSpace to SettingValue.Choice(typing.keyboardBottomSpace.key),
            SettingId.AppProfiles to SettingValue.Bool(typing.appProfiles),
            SettingId.BankShizukuReturn to SettingValue.Bool(typing.bankShizukuReturn),
            SettingId.InlineCalculator to SettingValue.Bool(typing.inlineCalculator),
            SettingId.SmartPasteCleanLinks to SettingValue.Bool(typing.smartPasteCleanLinks),
            SettingId.ShareToClipboard to SettingValue.Bool(typing.shareToClipboard),
            SettingId.ProcessText to SettingValue.Bool(ai.processText),
            SettingId.CoachTips to SettingValue.Bool(typing.coachTips),
            SettingId.HoldDelay to SettingValue.Choice(typing.holdDelay.key),
            SettingId.HexKeyLeft to SettingValue.Bool(typing.hexKeyLeft),
            SettingId.LocalCurrency to SettingValue.Bool(typing.localCurrency),
            SettingId.SmartQuotes to SettingValue.Bool(typing.smartQuotes),
            SettingId.DeleteWords to SettingValue.Bool(typing.deleteWords),
            SettingId.PredictiveText to SettingValue.Bool(typing.predictiveText),
            SettingId.TestKeyboardOnHome to SettingValue.Bool(typing.testKeyboardOnHome),
            SettingId.OfferCopied to SettingValue.Bool(typing.offerCopied),
            SettingId.ClipboardHistory to SettingValue.Bool(typing.clipboardHistory),
            SettingId.ClipboardRetention to SettingValue.Choice(typing.clipboardRetention.key),
            SettingId.ClipboardImages to SettingValue.Bool(typing.clipboardImages),
            SettingId.ClipboardScreenshots to SettingValue.Bool(typing.clipboardScreenshots && typing.clipboardScreenshotsUri.isNotBlank()),
            SettingId.ClipboardExpireSensitive to SettingValue.Bool(typing.clipboardExpireSensitive),
            SettingId.OtpFromClipboard to SettingValue.Bool(typing.otpFromClipboard),
            SettingId.KeyboardTools to SettingValue.Bool(typing.keyboardTools),
            SettingId.ClipboardKeys to SettingValue.Bool(typing.clipboardKeys),
            SettingId.EmojiSuggestions to SettingValue.Bool(typing.emojiSuggestions),
            SettingId.EmojiSearch to SettingValue.Bool(typing.emojiSearch),
            SettingId.DictationLanguage to SettingValue.Choice(dictation?.code ?: "auto"),
            SettingId.SpeechEngine to SettingValue.Choice(speech.speechEngine.key),
            SettingId.TranslateSpeech to SettingValue.Bool(speech.translation),
            SettingId.DictationStyle to SettingValue.Choice(speech.style.name.lowercase(Locale.ROOT)),
            SettingId.CleanSpeech to SettingValue.Bool(speech.clean),
            SettingId.LowercaseDictation to SettingValue.Bool(speech.lowercase),
            SettingId.EndWithPeriod to SettingValue.Bool(speech.endWithPeriod),
            SettingId.FormatLists to SettingValue.Bool(speech.formatLists),
            SettingId.SpokenPunctuation to SettingValue.Bool(speech.spokenPunctuation),
            SettingId.DictationSounds to SettingValue.Bool(speech.dictationSounds),
            SettingId.AiPolish to SettingValue.Bool(ai.enabled),
            SettingId.AiAssistant to SettingValue.Bool(ai.assistant),
            SettingId.AiAutoCheck to SettingValue.Bool(ai.autoCheck),
            SettingId.AiLearn to SettingValue.Bool(ai.learn),
        )
    }

    fun apply(
        context: Context,
        changes: List<SettingChange>,
        speech: SpeechPreferences,
        typing: TypingPreferences,
        ai: AiPreferences,
    ): AppliedReceipt {
        val allowed = ArrayList<SettingChange>(changes.size)
        val shizukuStatus = if (changes.any { it.id == SettingId.BankShizukuReturn && it.to == SettingValue.Bool(true) }) {
            ShizukuBankManager.status(context)
        } else null
        for (change in changes) {
            if (change.id == SettingId.BankShizukuReturn && change.to == SettingValue.Bool(true) && shizukuStatus != ShizukuBankManager.Status.Ready) {
                when (shizukuStatus) {
                    ShizukuBankManager.Status.PermissionRequired -> {
                        ShizukuBankManager.requestPermission(context)
                        Toast.makeText(context, R.string.banking_shizuku_permission_title, Toast.LENGTH_LONG).show()
                    }
                    ShizukuBankManager.Status.NotRunning ->
                        Toast.makeText(context, R.string.banking_shizuku_start_first, Toast.LENGTH_LONG).show()
                    ShizukuBankManager.Status.NotInstalled ->
                        Toast.makeText(context, R.string.banking_shizuku_install_first, Toast.LENGTH_LONG).show()
                    else -> Unit
                }
                continue
            }
            allowed.add(change)
        }
        val disablingClipboard = allowed.any {
            it.id == SettingId.ClipboardHistory &&
                it.from == SettingValue.Bool(true) &&
                it.to == SettingValue.Bool(false)
        }
        val backupDir = if (disablingClipboard) {
            val dir = File(context.applicationContext.noBackupFilesDir, CLIPBOARD_BACKUP_DIR_NAME)
            if (runCatching { ClipboardHistory.snapshotForUndo(context, dir) }.getOrDefault(false)) dir else null
        } else null
        val receipt = AppliedReceipt(allowed, typing.customHeight, typing.keyColors, typing.keyColor, backupDir)
        applyValues(context, allowed.map { it.id to it.to }, speech, typing, ai,
            preserveClipboardBackup = backupDir != null)
        return receipt
    }

    fun undo(
        context: Context,
        receipt: AppliedReceipt,
        speech: SpeechPreferences,
        typing: TypingPreferences,
        ai: AiPreferences,
    ) {
        val restoreDir = receipt.clipboardBackupDir?.takeIf {
            receipt.changes.any { change ->
                change.id == SettingId.ClipboardHistory &&
                    change.from == SettingValue.Bool(true) &&
                    change.to == SettingValue.Bool(false)
            }
        }
        applyValues(context, receipt.changes.map { it.id to it.from }, speech, typing, ai, restoreClipboardDir = restoreDir)
        if (receipt.changes.any { it.id == SettingId.KeyboardHeight }) {
            typing.customHeight = receipt.previousCustomHeight
        }
        if (receipt.changes.any { it.id == SettingId.KeyColor }) {
            typing.keyColors = receipt.previousKeyColors
            typing.keyColor = receipt.previousKeyColor
        }
    }

    fun discardBackup(receipt: AppliedReceipt?) {
        val dir = receipt?.clipboardBackupDir ?: return
        runCatching { ClipboardHistory.discardUndoBackup(dir) }
    }

    fun settingsAgentState(
        aiEnabled: Boolean,
        aiAssistant: Boolean,
        hasKey: Boolean,
        hasBaseUrl: Boolean,
        model: String,
    ): SettingsAgentState = when {
        !hasBaseUrl -> SettingsAgentState.MissingUrl
        !hasKey -> SettingsAgentState.MissingKey
        model.isBlank() -> SettingsAgentState.MissingModel
        !(aiEnabled || aiAssistant) -> SettingsAgentState.AiSwitchesOff
        else -> SettingsAgentState.Ready
    }

    /** Whether the natural-language Settings Assistant may send requests: it uses the same selected provider/key/model
     * as the AI features and requires at least one AI switch (dictation polish or writing assistant) to be on. */
    fun settingsAssistantReady(
        aiEnabled: Boolean,
        aiAssistant: Boolean,
        hasKey: Boolean,
        hasBaseUrl: Boolean,
        model: String,
    ): Boolean = settingsAgentState(aiEnabled, aiAssistant, hasKey, hasBaseUrl, model) == SettingsAgentState.Ready

    private fun applyValues(
        context: Context,
        pairs: List<Pair<SettingId, SettingValue>>,
        speech: SpeechPreferences,
        typing: TypingPreferences,
        ai: AiPreferences,
        restoreClipboardDir: File? = null,
        preserveClipboardBackup: Boolean = false,
    ) {
        for ((id, value) in pairs) {
            when (id) {
                SettingId.ArabicKeyHints -> (value as? SettingValue.Bool)?.let { typing.arabicKeyHints = it.value }
                SettingId.LetterSymbols -> (value as? SettingValue.Bool)?.let { typing.letterSymbols = it.value }
                SettingId.ArabicStyle -> (value as? SettingValue.Choice)?.let { typing.arabicStyle = ArabicLayoutStyle.of(it.value) }
                SettingId.ArabicHarakatKey -> (value as? SettingValue.Bool)?.let { typing.arabicHarakatKey = it.value }
                SettingId.ArabicLatinDigits -> (value as? SettingValue.Bool)?.let { typing.arabicLatinDigits = it.value }
                SettingId.KeyboardShape -> (value as? SettingValue.Choice)?.let { typing.keyboardShape = KeyboardShape.of(it.value) }
                SettingId.ShapeGestures -> (value as? SettingValue.Bool)?.let { typing.shapeGestures = it.value }
                SettingId.NumberRow -> (value as? SettingValue.Bool)?.let { typing.numberRow = it.value }
                SettingId.KeyboardLayout -> (value as? SettingValue.Choice)?.let { v ->
                    typing.layout = when (v.value) {
                        "ar" -> Spoken.Arabic
                        "en" -> Spoken.English
                        else -> null
                    }
                }
                SettingId.KeyboardHeight -> (value as? SettingValue.Choice)?.let { v ->
                    typing.height = KeyboardHeight.entries.firstOrNull { it.key == v.value } ?: KeyboardHeight.Normal
                    typing.customHeight = false
                }
                SettingId.SpaceSlide -> (value as? SettingValue.Choice)?.let { typing.spaceSlide = SpaceSlide.of(it.value) }
                SettingId.SpaceSwipeVertical -> (value as? SettingValue.Bool)?.let { typing.spaceSwipeVertical = it.value }
                SettingId.AutoSpacePunctuation -> (value as? SettingValue.Bool)?.let { typing.autoSpacePunctuation = it.value }
                SettingId.QuickPeriod -> (value as? SettingValue.Bool)?.let { typing.quickPeriod = it.value }
                SettingId.EnterTrimsTrailingSpace -> (value as? SettingValue.Bool)?.let { typing.enterTrimsTrailingSpace = it.value }
                SettingId.HoldSpace -> (value as? SettingValue.Choice)?.let { typing.holdSpace = HoldSpace.of(it.value) }
                SettingId.GlobeKey -> (value as? SettingValue.Bool)?.let { typing.globeKey = it.value }
                SettingId.Autocorrect -> (value as? SettingValue.Bool)?.let { typing.autocorrect = it.value }
                SettingId.AutoCapitalize -> (value as? SettingValue.Bool)?.let { typing.autoCapitalize = it.value }
                SettingId.SwipeTyping -> (value as? SettingValue.Bool)?.let { typing.swipe = it.value }
                SettingId.Popups -> (value as? SettingValue.Bool)?.let { typing.popups = it.value }
                SettingId.Haptics -> (value as? SettingValue.Bool)?.let { typing.haptics = it.value }
                SettingId.SilentKeys -> (value as? SettingValue.Bool)?.let { typing.silentKeys = it.value }
                SettingId.KeyColor -> (value as? SettingValue.Choice)?.let { v ->
                    val color = KeyColor.of(v.value)
                    if (color == KeyColor.Automatic) {
                        typing.keyColors = false
                        typing.keyColor = KeyColor.Automatic
                    } else {
                        typing.keyColors = true
                        typing.keyColor = color
                    }
                }
                SettingId.KeyCornerStyle -> (value as? SettingValue.Choice)?.let { typing.keyCornerStyle = KeyCornerStyle.of(it.value) }
                SettingId.KeyShadow -> (value as? SettingValue.Bool)?.let { typing.keyShadow = it.value }
                SettingId.KeyboardFont -> (value as? SettingValue.Choice)?.let { typing.keyboardFont = KeyboardFont.of(it.value) }
                SettingId.KeyTextScale -> (value as? SettingValue.Choice)?.let { typing.keyTextScale = KeyTextScale.of(it.value) }
                SettingId.IdleBarMode -> (value as? SettingValue.Choice)?.let { typing.idleBarMode = IdleBarMode.of(it.value) }
                SettingId.KeyboardBottomSpace -> (value as? SettingValue.Choice)?.let { typing.keyboardBottomSpace = KeyboardBottomSpace.of(it.value) }
                SettingId.AppProfiles -> (value as? SettingValue.Bool)?.let { typing.appProfiles = it.value }
                SettingId.BankShizukuReturn -> (value as? SettingValue.Bool)?.let { v ->
                    if (!v.value) {
                        typing.bankShizukuReturn = false
                        ShizukuBankManager.stopWatching()
                    } else {
                        when (ShizukuBankManager.status(context)) {
                            ShizukuBankManager.Status.Ready -> typing.bankShizukuReturn = true
                            ShizukuBankManager.Status.PermissionRequired -> {
                                typing.bankShizukuReturn = false
                                ShizukuBankManager.requestPermission(context)
                            }
                            else -> typing.bankShizukuReturn = false
                        }
                    }
                }
                SettingId.InlineCalculator -> (value as? SettingValue.Bool)?.let { typing.inlineCalculator = it.value }
                SettingId.SmartPasteCleanLinks -> (value as? SettingValue.Bool)?.let { typing.smartPasteCleanLinks = it.value }
                SettingId.ShareToClipboard -> (value as? SettingValue.Bool)?.let { v ->
                    typing.shareToClipboard = v.value
                    ShareToClipboard.setEnabled(context, v.value)
                }
                SettingId.ProcessText -> (value as? SettingValue.Bool)?.let { v ->
                    ai.processText = v.value
                    ProcessTextMenu.setEnabled(context, v.value)
                }
                SettingId.CoachTips -> (value as? SettingValue.Bool)?.let { typing.coachTips = it.value }
                SettingId.SelectionTools -> (value as? SettingValue.Bool)?.let { typing.selectionTools = it.value }
                SettingId.TranslateLongPressEnter -> (value as? SettingValue.Bool)?.let { typing.translateLongPressEnter = it.value }
                SettingId.TranslateTarget -> (value as? SettingValue.Choice)?.let { typing.translateTarget = TranslateTarget.of(it.value) }
                SettingId.ArabicHamzaFix -> (value as? SettingValue.Bool)?.let { typing.arabicHamzaFix = it.value }
                SettingId.HoldDelay -> (value as? SettingValue.Choice)?.let { v ->
                    typing.holdDelay = HoldDelay.entries.firstOrNull { it.key == v.value } ?: HoldDelay.Default
                }
                SettingId.HexKeyLeft -> (value as? SettingValue.Bool)?.let { typing.hexKeyLeft = it.value }
                SettingId.LocalCurrency -> (value as? SettingValue.Bool)?.let { typing.localCurrency = it.value }
                SettingId.SmartQuotes -> (value as? SettingValue.Bool)?.let { typing.smartQuotes = it.value }
                SettingId.DeleteWords -> (value as? SettingValue.Bool)?.let { typing.deleteWords = it.value }
                SettingId.PredictiveText -> (value as? SettingValue.Bool)?.let { typing.predictiveText = it.value }
                SettingId.TestKeyboardOnHome -> (value as? SettingValue.Bool)?.let { typing.testKeyboardOnHome = it.value }
                SettingId.OfferCopied -> (value as? SettingValue.Bool)?.let { typing.offerCopied = it.value }
                SettingId.ClipboardHistory -> (value as? SettingValue.Bool)?.let { v ->
                    typing.clipboardHistory = v.value
                    if (v.value) {
                        val restored = restoreClipboardDir != null &&
                            runCatching { ClipboardHistory.restoreFromUndo(context, restoreClipboardDir) }.getOrDefault(false)
                        if (!restored) ClipboardHistory.begin(context)
                    } else {
                        ClipboardHistory.deleteAll(context, preserveUndoBackup = preserveClipboardBackup)
                    }
                }
                SettingId.ClipboardRetention -> (value as? SettingValue.Choice)?.let {
                    typing.clipboardRetention = ClipboardRetention.of(it.value)
                }
                SettingId.ClipboardImages -> (value as? SettingValue.Bool)?.let { typing.clipboardImages = it.value }
                SettingId.ClipboardScreenshots -> (value as? SettingValue.Bool)?.let { v ->
                    if (!v.value) {
                        typing.clipboardScreenshots = false
                    } else if (ScreenshotWatcher.hasPersistedReadGrant(context, typing.clipboardScreenshotsUri)) {
                        typing.clipboardScreenshots = true
                    } else {
                        typing.clipboardScreenshots = false
                        Toast.makeText(context, R.string.clipboard_screenshots_pick_folder_first, Toast.LENGTH_LONG).show()
                    }
                }
                SettingId.ClipboardExpireSensitive -> (value as? SettingValue.Bool)?.let { typing.clipboardExpireSensitive = it.value }
                SettingId.OtpFromClipboard -> (value as? SettingValue.Bool)?.let { typing.otpFromClipboard = it.value }
                SettingId.KeyboardTools -> (value as? SettingValue.Bool)?.let { typing.keyboardTools = it.value }
                SettingId.ClipboardKeys -> (value as? SettingValue.Bool)?.let { typing.clipboardKeys = it.value }
                SettingId.EmojiSuggestions -> (value as? SettingValue.Bool)?.let { typing.emojiSuggestions = it.value }
                SettingId.EmojiSearch -> (value as? SettingValue.Bool)?.let { typing.emojiSearch = it.value }
                SettingId.DictationLanguage -> (value as? SettingValue.Choice)?.let { v ->
                    speech.language = when (v.value) {
                        "ar" -> DictationLanguage.Arabic
                        "en" -> DictationLanguage.English
                        else -> null
                    }
                }
                SettingId.SpeechEngine -> (value as? SettingValue.Choice)?.let { speech.speechEngine = SpeechEngine.of(it.value) }
                SettingId.TranslateSpeech -> (value as? SettingValue.Bool)?.let { speech.translation = it.value }
                SettingId.DictationStyle -> (value as? SettingValue.Choice)?.let { v ->
                    speech.style = Style.entries.firstOrNull { it.name.equals(v.value, ignoreCase = true) } ?: Style.Polished
                }
                SettingId.CleanSpeech -> (value as? SettingValue.Bool)?.let { speech.clean = it.value }
                SettingId.LowercaseDictation -> (value as? SettingValue.Bool)?.let { speech.lowercase = it.value }
                SettingId.EndWithPeriod -> (value as? SettingValue.Bool)?.let { speech.endWithPeriod = it.value }
                SettingId.FormatLists -> (value as? SettingValue.Bool)?.let { speech.formatLists = it.value }
                SettingId.SpokenPunctuation -> (value as? SettingValue.Bool)?.let { speech.spokenPunctuation = it.value }
                SettingId.DictationSounds -> (value as? SettingValue.Bool)?.let { speech.dictationSounds = it.value }
                SettingId.AiPolish -> (value as? SettingValue.Bool)?.let { ai.enabled = it.value }
                SettingId.AiAssistant -> (value as? SettingValue.Bool)?.let { ai.assistant = it.value }
                SettingId.AiAutoCheck -> (value as? SettingValue.Bool)?.let { ai.autoCheck = it.value }
                SettingId.AiLearn -> (value as? SettingValue.Bool)?.let { ai.learn = it.value }
            }
        }
    }

    fun titleRes(id: SettingId): Int = when (id) {
        SettingId.ArabicKeyHints -> R.string.settings_arabic_key_hints
        SettingId.LetterSymbols -> R.string.letter_symbols
        SettingId.ArabicStyle -> R.string.settings_arabic_layout
        SettingId.ArabicHarakatKey -> R.string.settings_arabic_harakat_key
        SettingId.ArabicLatinDigits -> R.string.settings_arabic_latin_digits
        SettingId.KeyboardShape -> R.string.settings_keyboard_shape
        SettingId.ShapeGestures -> R.string.settings_shape_gestures
        SettingId.NumberRow -> R.string.number_row
        SettingId.KeyboardLayout -> R.string.settings_keyboard_layout
        SettingId.KeyboardHeight -> R.string.settings_keyboard_height
        SettingId.SpaceSlide -> R.string.settings_space_slide
        SettingId.SpaceSwipeVertical -> R.string.space_swipe_vertical_title
        SettingId.AutoSpacePunctuation -> R.string.settings_auto_space_punctuation
        SettingId.QuickPeriod -> R.string.settings_quick_period
        SettingId.EnterTrimsTrailingSpace -> R.string.settings_enter_trims_trailing_space
        SettingId.HoldSpace -> R.string.hold_space
        SettingId.GlobeKey -> R.string.settings_globe_key
        SettingId.Autocorrect -> R.string.settings_autocorrect
        SettingId.AutoCapitalize -> R.string.settings_auto_capitalisation
        SettingId.SwipeTyping -> R.string.settings_swipe
        SettingId.Popups -> R.string.settings_popups
        SettingId.Haptics -> R.string.settings_haptics
        SettingId.SilentKeys -> R.string.silent_keys
        SettingId.KeyColor -> R.string.key_color
        SettingId.KeyCornerStyle -> R.string.key_corner_title
        SettingId.KeyShadow -> R.string.key_shadow_title
        SettingId.KeyboardFont -> R.string.keyboard_font_title
        SettingId.KeyTextScale -> R.string.key_text_scale_title
        SettingId.IdleBarMode -> R.string.idle_bar_title
        SettingId.KeyboardBottomSpace -> R.string.bottom_space_title
        SettingId.AppProfiles -> R.string.app_profiles_title
        SettingId.BankShizukuReturn -> R.string.banking_shizuku_return_title
        SettingId.InlineCalculator -> R.string.inline_calculator_title
        SettingId.SmartPasteCleanLinks -> R.string.smart_paste_clean_links
        SettingId.ShareToClipboard -> R.string.share_to_clipboard_title
        SettingId.ProcessText -> R.string.process_text_toggle_title
        SettingId.CoachTips -> R.string.coach_tips_title
        SettingId.SelectionTools -> R.string.selection_tools_title
        SettingId.TranslateLongPressEnter -> R.string.keyboard_enter_translate_title
        SettingId.TranslateTarget -> R.string.translate_target_title
        SettingId.ArabicHamzaFix -> R.string.settings_arabic_hamza_fix
        SettingId.HoldDelay -> R.string.hold_delay
        SettingId.HexKeyLeft -> R.string.hex_key_left
        SettingId.LocalCurrency -> R.string.local_currency
        SettingId.SmartQuotes -> R.string.smart_quotes
        SettingId.DeleteWords -> R.string.delete_words
        SettingId.PredictiveText -> R.string.predictive_text
        SettingId.TestKeyboardOnHome -> R.string.test_keyboard_on_home
        SettingId.OfferCopied -> R.string.offer_copied
        SettingId.ClipboardHistory -> R.string.clipboard_history
        SettingId.ClipboardRetention -> R.string.clipboard_retention_title
        SettingId.ClipboardImages -> R.string.clipboard_images
        SettingId.ClipboardScreenshots -> R.string.clipboard_screenshots_title
        SettingId.ClipboardExpireSensitive -> R.string.clipboard_expire_sensitive_title
        SettingId.OtpFromClipboard -> R.string.otp_from_clipboard
        SettingId.KeyboardTools -> R.string.keyboard_tools
        SettingId.ClipboardKeys -> R.string.clipboard_keys
        SettingId.EmojiSuggestions -> R.string.emoji_suggestions
        SettingId.EmojiSearch -> R.string.emoji_search
        SettingId.DictationLanguage -> R.string.settings_dictation_language
        SettingId.SpeechEngine -> R.string.settings_dictation_engine
        SettingId.TranslateSpeech -> R.string.settings_translate
        SettingId.DictationStyle -> R.string.settings_style
        SettingId.CleanSpeech -> R.string.settings_clean
        SettingId.LowercaseDictation -> R.string.dictation_lowercase
        SettingId.EndWithPeriod -> R.string.dictation_end_with_period
        SettingId.FormatLists -> R.string.dictation_format_lists
        SettingId.SpokenPunctuation -> R.string.dictation_spoken_punctuation
        SettingId.DictationSounds -> R.string.dictation_sounds
        SettingId.AiPolish -> R.string.ai_enable
        SettingId.AiAssistant -> R.string.ai_assistant_enable
        SettingId.AiAutoCheck -> R.string.ai_autocheck_enable
        SettingId.AiLearn -> R.string.ai_learn_enable
    }

    fun formatValue(context: Context, id: SettingId, value: SettingValue): String = when (value) {
        is SettingValue.Bool -> context.getString(
            if (value.value) R.string.ai_settings_agent_on else R.string.ai_settings_agent_off
        )
        is SettingValue.Choice -> when (id) {
            SettingId.ArabicStyle -> context.getString(ArabicLayoutStyle.of(value.value).label)
            SettingId.KeyboardShape -> context.getString(KeyboardShape.of(value.value).label)
            SettingId.SpeechEngine -> context.getString(SpeechEngine.of(value.value).label)
            SettingId.KeyboardHeight -> context.getString((KeyboardHeight.entries.firstOrNull { it.key == value.value } ?: KeyboardHeight.Normal).label)
            SettingId.SpaceSlide -> context.getString(SpaceSlide.of(value.value).label)
            SettingId.HoldSpace -> context.getString(HoldSpace.of(value.value).label)
            SettingId.KeyColor -> context.getString(KeyColor.of(value.value).label)
            SettingId.KeyCornerStyle -> context.getString(KeyCornerStyle.of(value.value).label)
            SettingId.KeyboardFont -> context.getString(KeyboardFont.of(value.value).label)
            SettingId.KeyTextScale -> context.getString(KeyTextScale.of(value.value).label)
            SettingId.IdleBarMode -> context.getString(IdleBarMode.of(value.value).label)
            SettingId.TranslateTarget -> context.getString(
                when (TranslateTarget.of(value.value)) {
                    TranslateTarget.Auto -> R.string.translate_target_auto
                    TranslateTarget.English -> R.string.translate_target_english
                    TranslateTarget.Arabic -> R.string.translate_target_arabic
                }
            )
            SettingId.KeyboardBottomSpace -> context.getString(KeyboardBottomSpace.of(value.value).label)
            SettingId.HoldDelay -> context.getString((HoldDelay.entries.firstOrNull { it.key == value.value } ?: HoldDelay.Default).label)
            SettingId.KeyboardLayout -> when (value.value) {
                "ar" -> Spoken.Arabic.label
                "en" -> Spoken.English.label
                else -> context.getString(R.string.settings_automatic)
            }
            SettingId.DictationLanguage -> when (value.value) {
                "ar" -> DictationLanguage.Arabic.label
                "en" -> DictationLanguage.English.label
                else -> context.getString(R.string.settings_automatic)
            }
            SettingId.DictationStyle -> context.getString(
                when (value.value) {
                    "casual" -> Style.Casual.label
                    "notes" -> Style.Notes.label
                    "verbatim" -> Style.Verbatim.label
                    else -> Style.Polished.label
                }
            )
            SettingId.ClipboardRetention -> context.getString(
                when (ClipboardRetention.of(value.value)) {
                    ClipboardRetention.Permanent -> R.string.clipboard_retention_permanent_short
                    ClipboardRetention.Temporary -> R.string.clipboard_retention_temporary_short
                    ClipboardRetention.Day -> R.string.clipboard_retention_day_short
                    ClipboardRetention.Week -> R.string.clipboard_retention_week_short
                }
            )
            else -> value.value
        }
    }
}

/** Settings › Natural-language AI Assistant to view and change Hex AR settings with preview-before-apply and 1-tap Undo. */
@Composable
internal fun AiSettingsAssistantPage(
    speech: SpeechPreferences,
    typing: TypingPreferences,
    ai: AiPreferences,
    revision: Int,
    openAiSettings: () -> Unit,
    openProviders: () -> Unit = openAiSettings,
    openModels: () -> Unit = openAiSettings,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val provider = remember(revision) { ai.provider }
    val model = remember(revision) { ai.model }
    val hasKey = remember(revision) { ai.hasKey }
    val hasBaseUrl = remember(revision) { ai.baseUrl.isNotBlank() }
    val aiEnabled = remember(revision) { ai.enabled }
    val aiAssistant = remember(revision) { ai.assistant }
    val highlightCard = remember(revision) { ai.highlightSettingsAgent }
    val agentState = HexSettingsAdapter.settingsAgentState(aiEnabled, aiAssistant, hasKey, hasBaseUrl, model)
    val ready = agentState == SettingsAgentState.Ready

    var request by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var lastPlan by remember { mutableStateOf<SettingsPlanResult?>(null) }
    var lastErrorRes by remember { mutableStateOf<Int?>(null) }
    var lastRequest by remember { mutableStateOf("") }
    var token by remember { mutableStateOf<CancelToken?>(null) }
    var receipt by remember { mutableStateOf<HexSettingsAdapter.AppliedReceipt?>(null) }
    var undone by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf<List<SettingsTurn>>(emptyList()) }

    DisposableEffect(Unit) {
        onDispose {
            token?.cancel()
            // Never leave clipboard-undo-backup on disk when leaving the page without an active undo path.
            HexSettingsAdapter.discardBackup(receipt)
        }
    }

    val ink = colorResource(R.color.ink)

    fun runAnalyze(text: String, resetHistory: Boolean = false) {
        val trimmed = text.trim().take(AiSettingsAgent.MAX_REQUEST_CHARS)
        if (trimmed.isEmpty() || !ready || sending) return
        token?.cancel()
        val t = CancelToken()
        token = t
        lastRequest = trimmed
        sending = true
        lastPlan = null; lastErrorRes = null; undone = false
        val prior = if (resetHistory) emptyList() else history
        scope.launch {
            val options = withContext(Dispatchers.IO) { ai.requestOptions() }
            if (options == null || !(ai.enabled || ai.assistant)) {
                sending = false; token = null
                lastErrorRes = AiErrorKind.NotConfigured.messageRes
                return@launch
            }
            val snapshot = HexSettingsAdapter.snapshot(speech, typing, ai)
            val system = AiSettingsAgent.systemPrompt(snapshot)
            val user = AiSettingsAgent.userPrompt(trimmed, prior)
            val result = withContext(Dispatchers.IO) {
                OpenCodeClient.complete(
                    ai = options,
                    system = system,
                    user = user,
                    token = t,
                    retryBusy = true,
                    readTimeoutMs = OpenCodeClient.SETTINGS_AGENT_READ_TIMEOUT_MS,
                    maxTotalMs = OpenCodeClient.SETTINGS_AGENT_MAX_TOTAL_MS,
                    connectTimeoutMs = OpenCodeClient.SETTINGS_AGENT_CONNECT_TIMEOUT_MS,
                )
            }
            if (t.isCancelled) return@launch
            sending = false
            token = null
            when (result) {
                is AiCallResult.Success -> {
                    withContext(Dispatchers.IO) { ai.recordUsage(result.tokensIn, result.tokensOut) }
                    val freshSnapshot = HexSettingsAdapter.snapshot(speech, typing, ai)
                    val parsed = AiSettingsAgent.parsePlan(result.text, freshSnapshot, customHeightActive = typing.customHeight)
                    lastPlan = parsed
                    if (parsed is SettingsPlanResult.Valid) {
                        when (parsed.status) {
                            SettingsPlanStatus.Clarify, SettingsPlanStatus.Ready -> {
                                history = (prior + SettingsTurn(trimmed, parsed.reply)).takeLast(4)
                                if (parsed.status == SettingsPlanStatus.Clarify) request = ""
                            }
                            SettingsPlanStatus.AlreadySet, SettingsPlanStatus.Unsupported -> history = emptyList()
                        }
                    }
                }
                is AiCallResult.Failure -> {
                    if (result.kind != AiErrorKind.Cancelled) {
                        lastErrorRes = result.kind.messageRes
                    }
                }
            }
        }
    }
    val awaitingClarify = (lastPlan as? SettingsPlanResult.Valid)?.status == SettingsPlanStatus.Clarify

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (agentState) {
            SettingsAgentState.AiSwitchesOff -> {
                val accent = colorResource(R.color.agent_accent)
                Column(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colorResource(R.color.agent_card_bg))
                        .border(1.dp, colorResource(R.color.agent_card_border), RoundedCornerShape(14.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Image(
                            painterResource(R.drawable.ic_sparkles),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(accent),
                        )
                        Label(
                            stringResource(R.string.ai_settings_agent_switches_off_title),
                            weight = FontWeight.SemiBold,
                            lines = 2,
                        )
                    }
                    Label(
                        stringResource(
                            R.string.ai_settings_agent_switches_off_detail,
                            stringResource(provider.labelRes),
                            model,
                        ),
                        muted = true,
                        size = 14,
                        lines = Int.MAX_VALUE,
                    )
                    Spacer(Modifier.height(2.dp))
                    Box(
                        Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(12.dp))
                            .background(accent)
                            .clickable(role = Role.Button) { ai.assistant = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Label(
                            stringResource(R.string.ai_settings_agent_enable_and_start),
                            inverted = true,
                            weight = FontWeight.SemiBold,
                            size = 15,
                        )
                    }
                }
                Card {
                    Toggle(
                        stringResource(R.string.ai_assistant_enable),
                        stringResource(R.string.ai_settings_agent_toggle_assistant_note),
                        aiAssistant,
                        noteLines = 2,
                    ) { ai.assistant = it }
                    Rule()
                    Toggle(
                        stringResource(R.string.ai_enable),
                        stringResource(R.string.ai_settings_agent_toggle_polish_note),
                        aiEnabled,
                        noteLines = 2,
                    ) { ai.enabled = it }
                }
            }
            SettingsAgentState.MissingUrl -> {
                Card {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Label(stringResource(R.string.ai_settings_agent_missing_url), size = 14, lines = Int.MAX_VALUE)
                        Spacer(Modifier.height(4.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Action(stringResource(R.string.ai_settings_agent_open_providers), openProviders)
                        }
                    }
                }
            }
            SettingsAgentState.MissingKey -> {
                Card {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Label(stringResource(R.string.ai_settings_agent_missing_key, stringResource(provider.labelRes)), size = 14, lines = Int.MAX_VALUE)
                        Spacer(Modifier.height(4.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Action(stringResource(R.string.ai_settings_agent_open_ai), openAiSettings)
                        }
                    }
                }
            }
            SettingsAgentState.MissingModel -> {
                Card {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Label(stringResource(R.string.ai_settings_agent_missing_model, stringResource(provider.labelRes)), size = 14, lines = Int.MAX_VALUE)
                        Spacer(Modifier.height(4.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Action(stringResource(R.string.ai_settings_agent_open_models), openModels)
                        }
                    }
                }
            }
            SettingsAgentState.Ready -> {
                val accent = colorResource(R.color.agent_accent)
                Column(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colorResource(if (highlightCard) R.color.agent_card_bg else R.color.sheet))
                        .then(
                            if (highlightCard) Modifier.border(1.dp, colorResource(R.color.agent_card_border), RoundedCornerShape(14.dp))
                            else Modifier
                        )
                        .clickable(role = Role.Button, onClick = openAiSettings)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Image(
                            painterResource(R.drawable.ic_sparkles),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(accent),
                        )
                        Label(
                            stringResource(R.string.ai_settings_agent_ready_badge, stringResource(provider.labelRes), model),
                            weight = FontWeight.SemiBold,
                            size = 13,
                            lines = 1,
                            mod = Modifier.weight(1f),
                        )
                    }
                    Label(stringResource(R.string.ai_settings_agent_steps_hint), muted = true, size = 13, lines = 2)
                }
            }
        }

        // Input Card
        Card {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Label(stringResource(R.string.ai_settings_agent_input_title), weight = FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                BasicTextField(
                    value = request,
                    onValueChange = { raw ->
                        if (raw.length <= AiSettingsAgent.MAX_REQUEST_CHARS) request = raw
                    },
                    maxLines = 4,
                    enabled = ready && !sending,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { runAnalyze(request) }),
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 16.sp),
                    cursorBrush = SolidColor(ink),
                    decorationBox = { field ->
                        Box {
                            if (request.isEmpty()) Label(stringResource(if (awaitingClarify) R.string.ai_settings_agent_reply_hint else R.string.ai_settings_agent_hint), muted = true, lines = 3)
                            field()
                        }
                    },
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (request.isNotEmpty() && !sending) {
                        Action(stringResource(R.string.ai_cancel)) { request = "" }
                    }
                    if (sending) {
                        Action(stringResource(R.string.ai_cancel)) {
                            token?.cancel(); token = null; sending = false
                        }
                    }
                    Action(
                        stringResource(
                            if (sending) R.string.ai_settings_agent_thinking else R.string.ai_settings_agent_send
                        )
                    ) {
                        runAnalyze(request)
                    }
                }
            }
        }

        // Applied confirmation + 1-tap Undo
        receipt?.takeIf { it.changes.isNotEmpty() }?.let { active ->
            val accent = colorResource(R.color.agent_accent)
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colorResource(R.color.agent_card_bg))
                    .border(1.dp, colorResource(R.color.agent_card_border), RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Label(
                    stringResource(
                        if (undone) R.string.ai_settings_agent_undone
                        else R.string.ai_settings_agent_applied,
                        active.changes.size.toString(),
                    ),
                    weight = FontWeight.SemiBold,
                    lines = 2,
                )
                if (!undone) {
                    Spacer(Modifier.height(6.dp))
                    active.changes.forEach { change ->
                        val title = stringResource(HexSettingsAdapter.titleRes(change.id))
                        val fromText = HexSettingsAdapter.formatValue(context, change.id, change.from)
                        val toText = HexSettingsAdapter.formatValue(context, change.id, change.to)
                        Label("• $title: $fromText → $toText", size = 14, lines = 2)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (!undone) {
                        Action(stringResource(R.string.ai_settings_agent_undo)) {
                            HexSettingsAdapter.undo(context, active, speech, typing, ai)
                            // restoreFromUndo consumes the backup; discard as a safety net for non-clipboard changes.
                            HexSettingsAdapter.discardBackup(active)
                            undone = true
                        }
                    } else {
                        Action(stringResource(R.string.ai_cancel)) {
                            receipt = null
                            undone = false
                        }
                    }
                }
            }
        }

        // Error / Parse error card
        val errRes = lastErrorRes
        if (errRes != null || lastPlan is SettingsPlanResult.ParseError) {
            Card {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Label(
                        stringResource(errRes ?: R.string.ai_settings_agent_parse_error),
                        size = 14,
                        lines = Int.MAX_VALUE,
                    )
                    if (lastRequest.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Action(stringResource(R.string.model_try_again)) { runAnalyze(lastRequest) }
                        }
                    }
                }
            }
        }

        // Plan preview / result Card
        when (val plan = lastPlan) {
            is SettingsPlanResult.Valid -> {
                val actionCard = plan.status == SettingsPlanStatus.Ready || plan.status == SettingsPlanStatus.Clarify
                if (actionCard) {
                    val accent = colorResource(R.color.agent_accent)
                    val quickNo = stringResource(R.string.ai_settings_agent_quick_no)
                    Column(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colorResource(R.color.agent_card_bg))
                            .border(1.5.dp, colorResource(R.color.agent_card_border), RoundedCornerShape(16.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val badge = when (plan.status) {
                            SettingsPlanStatus.Ready -> stringResource(R.string.ai_settings_agent_preview_title)
                            SettingsPlanStatus.Clarify -> stringResource(R.string.ai_settings_agent_clarify_title)
                            else -> ""
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Image(
                                painterResource(R.drawable.ic_sparkles),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(accent),
                            )
                            AccentLabel(badge, color = accent, weight = FontWeight.Bold, size = 15)
                        }
                        if (plan.reply.isNotEmpty()) {
                            Label(plan.reply, size = 15, lines = Int.MAX_VALUE)
                        }
                        if (plan.changes.isNotEmpty()) {
                            plan.changes.forEach { change ->
                                val title = stringResource(HexSettingsAdapter.titleRes(change.id))
                                val fromText = HexSettingsAdapter.formatValue(context, change.id, change.from)
                                val toText = HexSettingsAdapter.formatValue(context, change.id, change.to)
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colorResource(R.color.sheet))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Label(title, weight = FontWeight.Medium, size = 14, lines = 2, mod = Modifier.weight(1f))
                                    Label(fromText, muted = true, size = 13, lines = 1)
                                    Label("→", muted = true, size = 13)
                                    AccentLabel(toText, color = accent, weight = FontWeight.Bold, size = 14, lines = 1)
                                }
                            }
                            Box(
                                Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(12.dp))
                                    .background(accent)
                                    .clickable(role = Role.Button) {
                                        HexSettingsAdapter.discardBackup(receipt)
                                        val applied = HexSettingsAdapter.apply(context, plan.changes, speech, typing, ai)
                                        receipt = applied.takeIf { it.changes.isNotEmpty() }
                                        undone = false
                                        lastPlan = null
                                        history = emptyList()
                                        request = ""
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Label(
                                    "✓  " + stringResource(R.string.ai_settings_agent_apply),
                                    inverted = true,
                                    weight = FontWeight.Bold,
                                    size = 15,
                                )
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                                Action(stringResource(R.string.ai_cancel)) {
                                    lastPlan = null
                                    history = emptyList()
                                    request = ""
                                }
                            }
                        }
                        if (plan.status == SettingsPlanStatus.Clarify) {
                            val chips = plan.quickReplies.ifEmpty {
                                listOf(stringResource(R.string.ai_settings_agent_quick_yes), quickNo)
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                chips.forEachIndexed { idx, chip ->
                                    val primary = idx == 0
                                    Box(
                                        Modifier.fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (primary) accent else colorResource(R.color.sheet))
                                            .then(
                                                if (primary) Modifier
                                                else Modifier.border(1.dp, colorResource(R.color.agent_card_border), RoundedCornerShape(12.dp))
                                            )
                                            .clickable(role = Role.Button) {
                                                if (chip == quickNo && plan.quickReplies.isEmpty()) {
                                                    lastPlan = null
                                                    history = emptyList()
                                                    request = ""
                                                } else {
                                                    runAnalyze(chip)
                                                }
                                            }
                                            .padding(horizontal = 16.dp, vertical = 11.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        val isNegative = chip == quickNo ||
                                            chip == "لا" || chip.startsWith("لا،") || chip.startsWith("لا ") ||
                                            chip.equals("no", ignoreCase = true) || chip.startsWith("no,", ignoreCase = true) || chip.startsWith("no ", ignoreCase = true)
                                        val prefix = when {
                                            primary -> "✓  "
                                            isNegative -> "✕  "
                                            else -> ""
                                        }
                                        Label(
                                            prefix + chip,
                                            inverted = primary,
                                            weight = FontWeight.SemiBold,
                                            size = 14,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Card {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                            val badge = when (plan.status) {
                                SettingsPlanStatus.AlreadySet -> stringResource(R.string.ai_settings_agent_already_set)
                                SettingsPlanStatus.Unsupported -> stringResource(R.string.ai_settings_agent_unsupported)
                                else -> ""
                            }
                            Label(badge, weight = FontWeight.SemiBold, size = 14)
                            Spacer(Modifier.height(6.dp))
                            val reply = plan.reply.ifEmpty {
                                if (plan.status == SettingsPlanStatus.Unsupported)
                                    stringResource(R.string.ai_settings_agent_unsupported_fallback)
                                else ""
                            }
                            if (reply.isNotEmpty()) {
                                Label(reply, size = 15, lines = Int.MAX_VALUE)
                            }
                            if (plan.status == SettingsPlanStatus.AlreadySet) {
                                Spacer(Modifier.height(6.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    Action(stringResource(R.string.ai_cancel)) {
                                        lastPlan = null; request = ""
                                    }
                                }
                            }
                        }
                    }
                }
            }
            is SettingsPlanResult.ParseError -> Unit
            null -> Unit
        }

        // Quick examples (shown when idle and no active preview)
        if (ready && !sending && lastPlan == null && errRes == null) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label(
                    stringResource(R.string.ai_settings_agent_examples),
                    muted = true,
                    size = 14,
                    mod = Modifier.padding(start = 16.dp),
                )
                Card {
                    val examples = listOf(
                        R.string.ai_settings_agent_ex_1,
                        R.string.ai_settings_agent_ex_2,
                        R.string.ai_settings_agent_ex_3,
                        R.string.ai_settings_agent_ex_4,
                    )
                    examples.forEachIndexed { index, res ->
                        if (index != 0) Rule()
                        val text = stringResource(res)
                        Entry(
                            title = text,
                            value = "›",
                            action = {
                                request = text
                                runAnalyze(text, resetHistory = true)
                            },
                            titleLines = 2,
                        )
                    }
                }
            }
        }

        Card {
            Toggle(
                stringResource(R.string.ai_settings_agent_highlight_title),
                stringResource(R.string.ai_settings_agent_highlight_detail),
                highlightCard,
                noteLines = 2,
            ) { ai.highlightSettingsAgent = it }
        }
    }
}

@Composable
private fun AccentLabel(
    text: String,
    color: androidx.compose.ui.graphics.Color,
    size: Int = 14,
    weight: FontWeight = FontWeight.Medium,
    lines: Int = 2,
    mod: Modifier = Modifier,
) {
    BasicText(
        text = text,
        modifier = mod,
        maxLines = lines,
        style = TextStyle(
            fontFamily = inter,
            fontWeight = weight,
            fontSize = size.sp,
            lineHeight = (size + 5).sp,
            color = color,
        ),
    )
}
