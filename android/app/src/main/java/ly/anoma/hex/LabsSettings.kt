package ly.anoma.hex

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ly.anoma.hex.keyboard.ClipboardHistory
import ly.anoma.hex.keyboard.HoldDelay
import ly.anoma.hex.keyboard.VoiceOnly
import ly.anoma.hex.speech.DictationFixStore
import ly.anoma.hex.speech.DictationSounds
import ly.anoma.hex.speech.ModelChoice
import ly.anoma.hex.speech.ModelChoiceStore
import ly.anoma.hex.speech.ModelStore
import ly.anoma.hex.speech.Signature
import ly.anoma.hex.speech.SoundSet
import ly.anoma.hex.speech.SpeechPreferences
import ly.anoma.hex.typing.AdaptiveTouchModel
import ly.anoma.hex.typing.AdaptiveTouchStore
import ly.anoma.hex.typing.TypingPreferences
import ly.anoma.hex.words.ImportedWordsRows

/** Live counts of enabled experimental Labs switches per category, shown on the Labs hub. */
internal data class LabsCounts(
    val dictation: Int,
    val appearance: Int,
    val clipboard: Int,
    val typing: Int,
    val hardware: Int,
) {
    val total: Int get() = dictation + appearance + clipboard + typing + hardware
}

private fun countOf(vararg flags: Boolean) = flags.count { it }

internal fun activeLabsCounts(
    speech: SpeechPreferences,
    typing: TypingPreferences,
    quickDictation: Boolean,
    speechRequests: Boolean,
    speechRecognizer: Boolean,
) = LabsCounts(
    dictation = countOf(
        speech.fastEnglish,
        speech.pickModel,
        speech.listenForLanguage,
        speech.learnFixes,
        speech.signature,
        speech.dictationSounds,
        quickDictation,
        speechRecognizer,
        speechRequests,
        typing.voiceOnly,
        typing.voiceBarFromMenu,
        typing.voiceBarFirst,
    ),
    appearance = countOf(
        typing.numberRow,
        typing.letterSymbols,
        typing.localCurrency,
        typing.swiftKeyLayout,
        typing.hexKeyLeft,
        typing.volumeInMenu,
        typing.recentLanguagesFirst,
        typing.keyColors,
        typing.customHeight,
        typing.keyClickVolume || typing.silentKeys,
        typing.keyVibration,
        typing.holdClick,
        typing.slideTicks,
    ),
    clipboard = countOf(
        typing.clipboardHistory,
        typing.clipboardHistory && typing.offerCopied,
        typing.clipboardHistory && typing.otpFromClipboard,
        typing.clipboardKeys,
        typing.passwordManagerSuggestions,
        typing.keyboardTools,
        typing.keyboardTools && typing.toolsBetweenWords,
        typing.emojiSuggestions,
        typing.emojiSearch,
        typing.emojiFavourites,
    ),
    typing = countOf(
        typing.holdDelay != HoldDelay.Default,
        typing.deleteWords,
        typing.swipeDeleteLetters,
        typing.smartQuotes,
        typing.closingQuoteTakesSpace,
        typing.marksTakeFixSpace,
        typing.marksKeepSpace,
        typing.adaptiveTouch,
        typing.fastTaps,
        typing.letterSpaces,
        typing.shiftedWords,
        typing.learnWords,
        typing.importedWords,
    ),
    hardware = countOf(
        typing.hardwareKeyboard,
        typing.testKeyboardOnHome,
    ),
)

private fun countValue(count: Int) = if (count > 0) count else null

/** Settings › Labs: a compact hub of 5 categories with live active counts instead of one giant list. */
@Composable
internal fun LabsHubPage(
    speech: SpeechPreferences,
    typing: TypingPreferences,
    revision: Int,
    open: (String) -> Unit,
) {
    val context = LocalContext.current
    val quickDictation = remember(revision) { QuickDictation.enabled(context) }
    val speechRequests = remember(revision) { SpeechRequests.enabled(context) }
    val speechRecognizer = remember(revision) { SpeechRecognizerLab.enabled(context) }
    val counts = remember(revision, quickDictation, speechRequests, speechRecognizer) {
        activeLabsCounts(speech, typing, quickDictation, speechRequests, speechRecognizer)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(stringResource(R.string.labs_intro), muted = true, size = 14, lines = Int.MAX_VALUE,
            mod = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        Card {
            val rows = listOf(
                Triple(R.string.labs_cat_dictation, R.string.labs_cat_dictation_detail, counts.dictation) to LabsPages.Dictation,
                Triple(R.string.labs_cat_appearance, R.string.labs_cat_appearance_detail, counts.appearance) to LabsPages.Appearance,
                Triple(R.string.labs_cat_clipboard, R.string.labs_cat_clipboard_detail, counts.clipboard) to LabsPages.Clipboard,
                Triple(R.string.labs_cat_typing, R.string.labs_cat_typing_detail, counts.typing) to LabsPages.Typing,
                Triple(R.string.labs_cat_hardware, R.string.labs_cat_hardware_detail, counts.hardware) to LabsPages.Hardware,
            )
            rows.forEachIndexed { i, (info, dest) ->
                if (i != 0) Rule()
                val (title, detail, count) = info
                Entry(stringResource(title), stringResource(detail),
                    value = countValue(count)?.let { stringResource(R.string.labs_active_count, it) } ?: "›",
                    action = { open(dest) }, noteLines = 2)
            }
        }
        if (BuildConfig.DIAGNOSTICS) {
            Label(stringResource(R.string.labs_troubleshooting), muted = true, size = 14,
                mod = Modifier.padding(start = 16.dp))
            Card {
                Entry(stringResource(R.string.diagnostics), stringResource(R.string.diagnostics_detail),
                    action = { open(LabsPages.Diagnostics) })
            }
        }
    }
}

internal object LabsPages {
    const val Dictation = "labs_dictation"
    const val Appearance = "labs_appearance"
    const val Clipboard = "labs_clipboard"
    const val Typing = "labs_typing"
    const val Hardware = "labs_hardware"
    const val Diagnostics = "diagnostics"
}

/** Labs › Dictation & voice: dictation models, learned fixes, signature, sounds, quick tiles & voice-only modes. */
@Composable
internal fun LabsDictationPage(
    speech: SpeechPreferences,
    typing: TypingPreferences,
    revision: Int,
    openSounds: () -> Unit,
) {
    val context = LocalContext.current
    val listenForLanguage = remember(revision) { speech.listenForLanguage }
    val fastEnglish = remember(revision) { speech.fastEnglish }
    val pickModel = remember(revision) { speech.pickModel }
    val learnFixes = remember(revision) { speech.learnFixes }
    val fixStore = remember(context) { DictationFixStore(context) }
    val learnedFixes = remember(revision, learnFixes) { if (learnFixes) fixStore.learned() else emptyList() }
    val disabledFixes = remember(revision, learnFixes) { if (learnFixes) fixStore.disabled() else emptySet() }
    val storedFixes = remember(revision) { fixStore.hasRecords() }
    var forgetting by remember { mutableStateOf(false) }
    val signature = remember(revision) { speech.signature }
    val signatureSameLine = remember(revision) { speech.signatureSameLine }
    var signatureDraft by remember { mutableStateOf(speech.signatureText) }
    LaunchedEffect(signature) { if (!signature) signatureDraft = speech.signatureText }
    LaunchedEffect(learnFixes) { if (!learnFixes) forgetting = false }
    val dictationSounds = remember(revision) { speech.dictationSounds }
    val soundSet = remember(revision) { speech.soundSet }
    val english = ModelStore.english.state.collectAsState().value
    val quickDictation = remember { mutableStateOf(QuickDictation.enabled(context)) }
    val speechRecognizer = remember { mutableStateOf(SpeechRecognizerLab.enabled(context)) }
    val speechRequests = remember { mutableStateOf(SpeechRequests.enabled(context)) }
    val voiceOnly = remember(revision) { typing.voiceOnly }
    val voiceBarFromMenu = remember(revision) { typing.voiceBarFromMenu }
    val voiceBarFirst = remember(revision) { typing.voiceBarFirst }
    val size = ModelStore.english.megabytes

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(stringResource(R.string.labs_section_dictation_models), muted = true, size = 14,
            mod = Modifier.padding(start = 16.dp))
        Card {
            Toggle(stringResource(R.string.fast_english), stringResource(R.string.fast_english_detail, size),
                fastEnglish, noteLines = Int.MAX_VALUE) {
                speech.fastEnglish = it
                speech.fastEnglishOffByHand = ModelChoice.offByHandWhenFasterEnglishTurned(it, speech.fastEnglishOffByHand)
                if (!it && english != ModelStore.State.Ready) ModelStore.english.delete(context)
            }
            if (fastEnglish) {
                Rule()
                when (english) {
                    ModelStore.State.Available -> Entry(stringResource(R.string.fast_english_download, size), value = "",
                        action = { ModelStore.english.download(context) })
                    ModelStore.State.WaitingForWifi -> Entry(stringResource(R.string.fast_english_waiting_wifi, size),
                        value = stringResource(R.string.model_use_mobile_data), action = { ModelStore.english.useMobileData(context) }, titleLines = 2)
                    is ModelStore.State.Loading -> Entry(stringResource(R.string.fast_english_loading, size, english.percent))
                    is ModelStore.State.Retry -> Entry(stringResource(fastEnglishProblem(english.problem)),
                        value = stringResource(R.string.model_try_again), action = { ModelStore.english.download(context) })
                    ModelStore.State.Ready -> Entry(stringResource(R.string.fast_english_ready, size),
                        value = stringResource(R.string.fast_english_delete),
                        action = {
                            ModelStore.english.delete(context); speech.fastEnglish = false
                            speech.fastEnglishOffByHand = ModelChoice.offByHandWhenFasterEnglishTurned(false, speech.fastEnglishOffByHand)
                        })
                }
            }
            Rule()
            Toggle(stringResource(R.string.pick_model), stringResource(R.string.pick_model_detail, size),
                pickModel, noteLines = Int.MAX_VALUE) {
                speech.fastEnglishOffByHand = ModelChoice.offByHandWhenLabTurned(it, speech.fastEnglishOffByHand)
                speech.pickModel = it
                if (!it) ModelChoiceStore(context).clear()
            }
            Rule()
            Toggle(stringResource(R.string.listen_for_language), stringResource(R.string.listen_for_language_detail),
                listenForLanguage, noteLines = Int.MAX_VALUE) { speech.listenForLanguage = it }
            Rule()
            Toggle(stringResource(R.string.learn_fixes), stringResource(R.string.learn_fixes_detail),
                learnFixes, noteLines = Int.MAX_VALUE) {
                speech.learnFixes = it
                if (!it) forgetting = false
            }
            if (learnFixes) {
                if (learnedFixes.isEmpty()) {
                    Rule()
                    Label(stringResource(R.string.learn_fixes_empty), muted = true, size = 13,
                        lines = Int.MAX_VALUE, mod = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                } else {
                    learnedFixes.forEach { fix ->
                        Rule()
                        Toggle(fix.heard + " → " + fix.meant,
                            stringResource(R.string.learn_fixes_count, fix.count),
                            fix.id !in disabledFixes) { on -> fixStore.disable(fix.id, !on) }
                    }
                }
            }
            if (learnFixes || storedFixes) {
                Rule()
                if (forgetting) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Label(stringResource(R.string.learn_fixes_delete_confirm), size = 14,
                            lines = 2, mod = Modifier.weight(1f))
                        Action(stringResource(R.string.learn_fixes_cancel)) { forgetting = false }
                        Action(stringResource(R.string.learn_fixes_delete_action)) {
                            fixStore.clear(); AdaptiveTouchStore.clear(context); typing.forgetFastTapsGain()
                            forgetting = false
                        }
                    }
                } else {
                    Entry(stringResource(R.string.learn_fixes_delete), action = { forgetting = true })
                }
            }
            Rule()
            DictationSoundRows(dictationSounds, soundSet, { speech.dictationSounds = it }, openSounds)
        }

        Label(stringResource(R.string.labs_output), muted = true, size = 14,
            mod = Modifier.padding(start = 16.dp))
        Card {
            Toggle(stringResource(R.string.signature), stringResource(R.string.signature_detail),
                signature) { speech.signature = it }
            if (signature) {
                Rule()
                val ink = colorResource(R.color.ink)
                val problem = Signature.textProblem(signatureDraft)
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    BasicTextField(value = signatureDraft, onValueChange = {
                        signatureDraft = it
                        if (Signature.textProblem(it) == null) speech.signatureText = it.trim()
                    }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 16.sp),
                        cursorBrush = SolidColor(ink), decorationBox = { field ->
                            Box { if (signatureDraft.isEmpty()) Label(Signature.DEFAULT_TEXT, muted = true); field() }
                        })
                    if (problem != null) Label(stringResource(when (problem) {
                        Signature.Problem.Line -> R.string.signature_one_line
                        Signature.Problem.Length -> R.string.signature_too_long
                    }), size = 13, muted = true)
                }
                Rule()
                Toggle(stringResource(R.string.signature_same_line), null,
                    signatureSameLine) { speech.signatureSameLine = it }
            }
        }

        Label(stringResource(R.string.labs_section_voice_modes), muted = true, size = 14,
            mod = Modifier.padding(start = 16.dp))
        Card {
            Toggle(stringResource(R.string.quick_dictation), stringResource(R.string.quick_dictation_detail),
                quickDictation.value, noteLines = Int.MAX_VALUE) {
                QuickDictation.setEnabled(context, it); quickDictation.value = it
            }
            Rule()
            Toggle(stringResource(R.string.speech_recognizer), stringResource(R.string.speech_recognizer_detail),
                speechRecognizer.value, noteLines = Int.MAX_VALUE) {
                SpeechRecognizerLab.setEnabled(context, it); speechRecognizer.value = it
            }
            Rule()
            Toggle(stringResource(R.string.speech_requests), stringResource(R.string.speech_requests_detail),
                speechRequests.value, noteLines = Int.MAX_VALUE) {
                SpeechRequests.setEnabled(context, it); speechRequests.value = it
            }
            Rule()
            Toggle(stringResource(R.string.voice_only_mode), stringResource(R.string.voice_only_detail),
                voiceOnly, noteLines = Int.MAX_VALUE) {
                typing.voiceOnly = it; VoiceOnly.setEnabledFromSettings(context, it)
            }
            Rule()
            Toggle(stringResource(R.string.voice_bar_from_menu), stringResource(R.string.voice_bar_from_menu_detail),
                voiceBarFromMenu) { typing.voiceBarFromMenu = it }
            Rule()
            Toggle(stringResource(R.string.voice_bar_first), stringResource(R.string.voice_bar_first_detail),
                voiceBarFirst, noteLines = Int.MAX_VALUE) { typing.voiceBarFirst = it }
        }
    }
}

/** Labs › Keys & appearance: number row, symbol hints, layout style, themes, height, click & vibration. */
@Composable
internal fun LabsAppearancePage(
    typing: TypingPreferences,
    revision: Int,
    openKeyColors: () -> Unit,
) {
    val letterSymbols = remember(revision) { typing.letterSymbols }
    val numberRow = remember(revision) { typing.numberRow }
    val localCurrency = remember(revision) { typing.localCurrency }
    val swiftKeyLayout = remember(revision) { typing.swiftKeyLayout }
    val hexKeyLeft = remember(revision) { typing.hexKeyLeft }
    val volumeInMenu = remember(revision) { typing.volumeInMenu }
    val recentLanguagesFirst = remember(revision) { typing.recentLanguagesFirst }
    val keyColors = remember(revision) { typing.keyColors }
    val keyColor = remember(revision) { typing.keyColor }
    val holdClick = remember(revision) { typing.holdClick }
    val slideTicks = remember(revision) { typing.slideTicks }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(stringResource(R.string.labs_section_keys_layout), muted = true, size = 14,
            mod = Modifier.padding(start = 16.dp))
        Card {
            Toggle(stringResource(R.string.number_row), stringResource(R.string.number_row_detail),
                numberRow) { typing.numberRow = it }
            Rule()
            Toggle(stringResource(R.string.letter_symbols), stringResource(R.string.letter_symbols_detail),
                letterSymbols) { typing.letterSymbols = it }
            Rule()
            Toggle(stringResource(R.string.local_currency), stringResource(R.string.local_currency_detail),
                localCurrency) { typing.localCurrency = it }
            Rule()
            Toggle(stringResource(R.string.swiftkey_layout), stringResource(R.string.swiftkey_layout_detail),
                swiftKeyLayout) { typing.swiftKeyLayout = it }
            Rule()
            Toggle(stringResource(R.string.hex_key_left), stringResource(R.string.hex_key_left_detail),
                hexKeyLeft) { typing.hexKeyLeft = it }
            Rule()
            Toggle(stringResource(R.string.volume_in_menu), stringResource(R.string.volume_in_menu_detail),
                volumeInMenu) { typing.volumeInMenu = it }
            Rule()
            Toggle(stringResource(R.string.recent_languages_first), stringResource(R.string.recent_languages_first_detail),
                recentLanguagesFirst) { typing.recentLanguagesFirst = it }
        }

        Label(stringResource(R.string.labs_section_look_feel), muted = true, size = 14,
            mod = Modifier.padding(start = 16.dp))
        Card {
            Toggle(stringResource(R.string.key_colors), null, keyColors) { typing.keyColors = it }
            if (keyColors) {
                Rule()
                Entry(stringResource(R.string.key_color), value = stringResource(keyColor.label),
                    action = openKeyColors)
            }
            Rule()
            CustomHeightRows(typing, revision)
            Rule()
            KeyClickRows(typing, revision)
            Rule()
            KeyVibrationRows(typing, revision)
            Rule()
            Toggle(stringResource(R.string.hold_click), stringResource(R.string.hold_click_detail),
                holdClick) { typing.holdClick = it }
            Rule()
            Toggle(stringResource(R.string.slide_ticks), stringResource(R.string.slide_ticks_detail),
                slideTicks) { typing.slideTicks = it }
        }
    }
}

/** Labs › Clipboard, tools & emoji: clipboard history, OTP codes, strip tools, emoji features & autofill. */
@Composable
internal fun LabsClipboardPage(
    typing: TypingPreferences,
    revision: Int,
) {
    val context = LocalContext.current
    val clipboardHistory = remember(revision) { typing.clipboardHistory }
    val offerCopied = remember(revision) { typing.offerCopied }
    val otpFromClipboard = remember(revision) { typing.otpFromClipboard }
    val clipboardKeys = remember(revision) { typing.clipboardKeys }
    val passwordManager = remember(revision) { typing.passwordManagerSuggestions }
    val keyboardTools = remember(revision) { typing.keyboardTools }
    val toolsBetweenWords = remember(revision) { typing.toolsBetweenWords }
    val emojiSuggestions = remember(revision) { typing.emojiSuggestions }
    val emojiSearch = remember(revision) { typing.emojiSearch }
    val emojiFavourites = remember(revision) { typing.emojiFavourites }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(stringResource(R.string.labs_section_clipboard), muted = true, size = 14,
            mod = Modifier.padding(start = 16.dp))
        Card {
            Toggle(stringResource(R.string.clipboard_history), stringResource(R.string.clipboard_history_detail),
                clipboardHistory, noteLines = Int.MAX_VALUE) {
                typing.clipboardHistory = it
                if (it) ClipboardHistory.begin(context) else ClipboardHistory.deleteAll(context)
            }
            Rule()
            Toggle(stringResource(R.string.offer_copied), stringResource(R.string.offer_copied_detail),
                offerCopied, noteLines = Int.MAX_VALUE) { typing.offerCopied = it }
            Rule()
            Toggle(stringResource(R.string.otp_from_clipboard), stringResource(R.string.otp_from_clipboard_detail),
                otpFromClipboard, noteLines = Int.MAX_VALUE) { typing.otpFromClipboard = it }
            Rule()
            Toggle(stringResource(R.string.clipboard_keys), stringResource(R.string.clipboard_keys_detail),
                clipboardKeys, noteLines = Int.MAX_VALUE) { typing.clipboardKeys = it }
            Rule()
            Toggle(stringResource(R.string.password_manager_suggestions), stringResource(R.string.password_manager_suggestions_detail),
                passwordManager) { typing.passwordManagerSuggestions = it }
        }

        Label(stringResource(R.string.labs_section_strip_tools), muted = true, size = 14,
            mod = Modifier.padding(start = 16.dp))
        Card {
            Toggle(stringResource(R.string.keyboard_tools), stringResource(R.string.keyboard_tools_detail),
                keyboardTools) { typing.keyboardTools = it }
            Rule()
            Toggle(stringResource(R.string.tools_between_words), stringResource(R.string.tools_between_words_detail),
                toolsBetweenWords, noteLines = Int.MAX_VALUE) { typing.toolsBetweenWords = it }
        }

        Label(stringResource(R.string.labs_section_emoji), muted = true, size = 14,
            mod = Modifier.padding(start = 16.dp))
        Card {
            Toggle(stringResource(R.string.emoji_suggestions), stringResource(R.string.emoji_suggestions_detail),
                emojiSuggestions) { typing.emojiSuggestions = it }
            Rule()
            Toggle(stringResource(R.string.emoji_search), stringResource(R.string.emoji_search_detail),
                emojiSearch) { typing.emojiSearch = it }
            Rule()
            Toggle(stringResource(R.string.emoji_favourites), stringResource(R.string.emoji_favourites_detail),
                emojiFavourites, noteLines = Int.MAX_VALUE) { typing.emojiFavourites = it }
        }
    }
}

/** Labs › Smart typing & gestures: hold delays, gesture options, punctuation rules & adaptive learning. */
@Composable
internal fun LabsTypingPage(
    typing: TypingPreferences,
    revision: Int,
    openHoldDelays: () -> Unit,
    openHolds: () -> Unit,
) {
    val context = LocalContext.current
    val holdDelay = remember(revision) { typing.holdDelay }
    val holdSpace = remember(revision) { typing.holdSpace }
    val swipeDeleteLetters = remember(revision) { typing.swipeDeleteLetters }
    val smartQuotes = remember(revision) { typing.smartQuotes }
    val closingQuoteTakesSpace = remember(revision) { typing.closingQuoteTakesSpace }
    val marksTakeFixSpace = remember(revision) { typing.marksTakeFixSpace }
    val marksKeepSpace = remember(revision) { typing.marksKeepSpace }
    val adaptiveTouch = remember(revision) { typing.adaptiveTouch }
    val fastTaps = remember(revision) { typing.fastTaps }
    val letterSpaces = remember(revision) { typing.letterSpaces }
    val shiftedWords = remember(revision) { typing.shiftedWords }
    val learnWords = remember(revision) { typing.learnWords }
    val touchStatus = remember(revision, adaptiveTouch) {
        if (adaptiveTouch) AdaptiveTouchStore.get(context).let { it.taps to it.anyActive } else null
    }
    val touchStored = remember(revision) { AdaptiveTouchStore.stored(context) }
    var resettingTouch by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { resettingTouch = false }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(stringResource(R.string.labs_section_gestures), muted = true, size = 14,
            mod = Modifier.padding(start = 16.dp))
        Card {
            Entry(stringResource(R.string.hold_delay), stringResource(R.string.hold_delay_detail),
                value = if (holdDelay == HoldDelay.Custom) stringResource(R.string.hold_delay_millis, typing.holdKeysMillis)
                    else stringResource(holdDelay.label), action = openHoldDelays)
            Rule()
            Entry(stringResource(R.string.hold_space), stringResource(R.string.hold_space_detail),
                value = stringResource(holdSpace.label), action = openHolds)
            Rule()
            DeleteWordsRows(typing, revision)
            Rule()
            Toggle(stringResource(R.string.swipe_delete_letters), stringResource(R.string.swipe_delete_letters_detail),
                swipeDeleteLetters) { typing.swipeDeleteLetters = it }
        }

        Label(stringResource(R.string.labs_section_punctuation), muted = true, size = 14,
            mod = Modifier.padding(start = 16.dp))
        Card {
            Toggle(stringResource(R.string.smart_quotes), stringResource(R.string.smart_quotes_detail),
                smartQuotes) { typing.smartQuotes = it }
            Rule()
            Toggle(stringResource(R.string.closing_quote_takes_space), stringResource(R.string.closing_quote_takes_space_detail),
                closingQuoteTakesSpace) { typing.closingQuoteTakesSpace = it }
            Rule()
            Toggle(stringResource(R.string.marks_take_fix_space), stringResource(R.string.marks_take_fix_space_detail),
                marksTakeFixSpace) { typing.marksTakeFixSpace = it }
            Rule()
            Toggle(stringResource(R.string.marks_keep_space), stringResource(R.string.marks_keep_space_detail),
                marksKeepSpace) { typing.marksKeepSpace = it }
        }

        Label(stringResource(R.string.labs_section_learning), muted = true, size = 14,
            mod = Modifier.padding(start = 16.dp))
        Card {
            Toggle(stringResource(R.string.adaptive_touch), stringResource(R.string.adaptive_touch_detail),
                adaptiveTouch, noteLines = Int.MAX_VALUE) { typing.adaptiveTouch = it }
            touchStatus?.let { (taps, active) ->
                Label(if (active) stringResource(R.string.adaptive_touch_active) else stringResource(
                    R.string.adaptive_touch_learning, minOf(taps, AdaptiveTouchModel.ACTIVE_TAPS), AdaptiveTouchModel.ACTIVE_TAPS),
                    muted = true, size = 13, mod = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
            }
            if (adaptiveTouch || touchStored) {
                Rule()
                if (resettingTouch) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Label(stringResource(R.string.adaptive_touch_reset_confirm), size = 14, lines = 2,
                            mod = Modifier.weight(1f))
                        Action(stringResource(R.string.learn_fixes_cancel)) { resettingTouch = false }
                        Action(stringResource(R.string.adaptive_touch_reset_action)) {
                            AdaptiveTouchStore.clear(context); resettingTouch = false
                        }
                    }
                } else {
                    Entry(stringResource(R.string.adaptive_touch_reset), action = { resettingTouch = true })
                }
            }
            Rule()
            Toggle(stringResource(R.string.fast_taps), stringResource(R.string.fast_taps_detail),
                fastTaps, noteLines = Int.MAX_VALUE) { typing.fastTaps = it; if (!it) typing.forgetFastTapsGain() }
            Rule()
            Toggle(stringResource(R.string.letter_spaces), stringResource(R.string.letter_spaces_detail),
                letterSpaces) { typing.letterSpaces = it }
            Rule()
            Toggle(stringResource(R.string.shifted_words), stringResource(R.string.shifted_words_detail),
                shiftedWords) { typing.shiftedWords = it }
            Rule()
            Toggle(stringResource(R.string.learn_words), stringResource(R.string.learn_words_detail),
                learnWords) { typing.learnWords = it }
            Rule()
            ImportedWordsRows(typing, revision)
        }
    }
}

/** Labs › Hardware keyboard & extras: Bluetooth/USB keyboard shortcuts & Home practice field. */
@Composable
internal fun LabsHardwarePage(
    typing: TypingPreferences,
    revision: Int,
    openShortcuts: () -> Unit,
) {
    val testOnHome = remember(revision) { typing.testKeyboardOnHome }
    Card {
        HardwareKeyboardRows(typing, revision, openShortcuts)
        Rule()
        Toggle(stringResource(R.string.test_keyboard_on_home), stringResource(R.string.test_keyboard_on_home_detail),
            testOnHome) { typing.testKeyboardOnHome = it }
    }
}
