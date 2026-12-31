package ly.anoma.hex

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.input.ImeAction
import ly.anoma.hex.diagnostics.DiagnosticsPage
import ly.anoma.hex.feedback.Feedback
import ly.anoma.hex.feedback.FeedbackForm
import ly.anoma.hex.keyboard.AppProfiles
import ly.anoma.hex.keyboard.ArabicLayoutStyle
import ly.anoma.hex.keyboard.KeyColor
import ly.anoma.hex.keyboard.ClipboardHistory
import ly.anoma.hex.keyboard.BankSwitch
import ly.anoma.hex.keyboard.hexClip
import ly.anoma.hex.keyboard.VoiceOnly
import ly.anoma.hex.keyboard.HoldDelay
import ly.anoma.hex.keyboard.HoldSpace
import ly.anoma.hex.keyboard.KeyboardHeight
import ly.anoma.hex.keyboard.KeyboardShape
import ly.anoma.hex.keyboard.SpaceSlide
import ly.anoma.hex.speech.*
import ly.anoma.hex.typing.AdaptiveTouchModel
import ly.anoma.hex.typing.AdaptiveTouchStore
import ly.anoma.hex.typing.TypingPreferences
import ly.anoma.hex.updates.Updates
import ly.anoma.hex.words.ImportedWordsRows
import ly.anoma.hex.words.WordReplacementsPage
import ly.anoma.hex.words.WordsFilePage
import ly.anoma.hex.words.WordsRows
import ly.anoma.hex.words.WordsStore

private enum class Page(val title: Int) {
    Home(R.string.app_name), Dictation(R.string.settings_dictation), Keyboard(R.string.settings_keyboard),
    Themes(R.string.settings_themes),
    Help(R.string.settings_help),
    Privacy(R.string.settings_privacy),
    Labs(R.string.settings_labs),
    LabsDictation(R.string.labs_cat_dictation), LabsAppearance(R.string.labs_cat_appearance),
    LabsClipboard(R.string.labs_cat_clipboard), LabsTyping(R.string.labs_cat_typing), LabsHardware(R.string.labs_cat_hardware),
    Language(R.string.settings_dictation_language), Layout(R.string.settings_keyboard_layout), Height(R.string.settings_keyboard_height),
    ArabicStyle(R.string.settings_arabic_layout),
    KeyboardShape(R.string.settings_keyboard_shape),
    SpaceSlide(R.string.settings_space_slide),
    Styles(R.string.settings_style),
    Policy(R.string.settings_privacy_policy), Licences(R.string.settings_licences), Licence(R.string.settings_licences),
    Feedback(R.string.feedback_send_feedback), Diagnostics(R.string.diagnostics),
    Replacements(R.string.words_replacements), WordsFile(R.string.words_file), KeyColors(R.string.key_color),
    HoldDelays(R.string.hold_delay), Holds(R.string.hold_space), Sounds(R.string.dictation_sound),
    HardwareShortcuts(R.string.hardware_shortcut), Ai(R.string.settings_ai), AiProviders(R.string.ai_provider),
    AiModels(R.string.ai_model), AiTools(R.string.ai_tools_title), SettingsAgent(R.string.ai_settings_agent_title),
    Clipboard(R.string.settings_clipboard),
    ServicesCustomize(R.string.settings_services_customize),
    Backup(R.string.settings_backup_title),
    Banks(R.string.settings_banking);
    val parent get() = when (this) {
        Diagnostics, LabsDictation, LabsAppearance, LabsClipboard, LabsTyping, LabsHardware -> Labs
        Sounds -> LabsDictation
        KeyColors -> LabsAppearance
        HoldDelays, Holds -> LabsTyping
        HardwareShortcuts -> LabsHardware
        AiProviders, AiModels, AiTools -> Ai
        Ai -> Home
        Language, Styles, Replacements, WordsFile -> Dictation
        Layout, Height, SpaceSlide, ArabicStyle, KeyboardShape, Clipboard, ServicesCustomize, Banks -> Keyboard
        Policy, Licences, Backup -> Privacy
        Licence -> Licences
        else -> Home
    }
}

/** A dictation style's name, in the app and the keyboard's menu. */
internal val Style.label get() = when (this) {
    Style.Polished -> R.string.style_polished
    Style.Casual -> R.string.style_casual
    Style.Notes -> R.string.style_notes
    Style.Verbatim -> R.string.style_verbatim
}

/** A dictation engine's name. */
internal val SpeechEngine.label get() = when (this) {
    SpeechEngine.Cohere -> R.string.speech_engine_cohere
    SpeechEngine.TinyAsr -> R.string.speech_engine_tinyasr
    SpeechEngine.Whisper -> R.string.speech_engine_whisper
}

private val SpeechEngine.detailRes get() = when (this) {
    SpeechEngine.Cohere -> R.string.speech_engine_cohere_detail
    SpeechEngine.TinyAsr -> R.string.speech_engine_tinyasr_detail
    SpeechEngine.Whisper -> R.string.speech_engine_whisper_detail
}

/** A Settings › Keyboard › Height step's name, as Gboard names its keyboard heights. */
internal val KeyboardHeight.label get() = when (this) {
    KeyboardHeight.ExtraShort -> R.string.keyboard_height_extra_short
    KeyboardHeight.Short -> R.string.keyboard_height_short
    KeyboardHeight.MidShort -> R.string.keyboard_height_mid_short
    KeyboardHeight.Normal -> R.string.keyboard_height_normal
    KeyboardHeight.MidTall -> R.string.keyboard_height_mid_tall
    KeyboardHeight.Tall -> R.string.keyboard_height_tall
    KeyboardHeight.ExtraTall -> R.string.keyboard_height_extra_tall
}

/** A Labs › Keyboard › Hold delay step's name. */
internal val HoldDelay.label get() = when (this) {
    HoldDelay.VeryShort -> R.string.hold_delay_very_short
    HoldDelay.Short -> R.string.hold_delay_short
    HoldDelay.Default -> R.string.hold_delay_default
    HoldDelay.Long -> R.string.hold_delay_long
    HoldDelay.Custom -> R.string.hold_delay_custom
}

/** A Labs › Keyboard › Hold space choice's name. */
internal val HoldSpace.label get() = when (this) {
    HoldSpace.Languages -> R.string.hold_space_languages
    HoldSpace.Cursor -> R.string.hold_space_cursor_choice
    HoldSpace.Dictation -> R.string.hold_space_dictation
}

/** A Labs › Keyboard › Hold space choice's line under its name. */
private val HoldSpace.detail get() = when (this) {
    HoldSpace.Languages -> R.string.hold_space_languages_detail
    HoldSpace.Cursor -> R.string.hold_space_cursor_detail_choice
    HoldSpace.Dictation -> R.string.hold_space_dictation_detail
}

/** Settings › Keyboard › Space bar slide choice's name. */
internal val SpaceSlide.label get() = when (this) {
    SpaceSlide.Language -> R.string.space_slide_language
    SpaceSlide.Cursor -> R.string.space_slide_cursor
}

/** Settings › Keyboard › Space bar slide choice's line under its name. */
private val SpaceSlide.detail get() = when (this) {
    SpaceSlide.Language -> R.string.space_slide_language_detail
    SpaceSlide.Cursor -> R.string.space_slide_cursor_detail
}

/** Faster English dictation's download problem, on its Labs row and the Dictation page's line. */
internal fun fastEnglishProblem(problem: ModelStore.Problem) = when (problem) {
    ModelStore.Problem.Connection -> R.string.fast_english_no_connection
    ModelStore.Problem.Space -> R.string.fast_english_no_space
    ModelStore.Problem.Server -> R.string.fast_english_stopped
}

/** Licence files the credits name, in the order they appear in assets/licenses. */
private fun licenceFiles(context: Context) =
    context.assets.list("licenses").orEmpty().filter { it != "credits.txt" }.sorted()

@Composable
internal fun HexSettings(setup: Setup, speech: SpeechPreferences, typing: TypingPreferences,
                         model: ModelStore.State, download: () -> Unit, phase: SpeechPhase, transcript: String,
                         notice: String?, dictate: () -> Unit, cancel: () -> Unit, clear: () -> Unit, setupPage: (Int) -> Unit,
                         systemSettings: () -> Unit, askNotificationPermission: (Boolean) -> Unit = {},
                         notificationRevision: Int = 0, startPage: String? = null,
                         importModel: (() -> Unit)? = null,
                         pickScreenshotsFolder: (() -> Unit)? = null) {
    var page by rememberSaveable {
        mutableStateOf(when (startPage) {
            MainActivity.PAGE_KEYBOARD -> Page.Keyboard
            MainActivity.PAGE_BANKS -> Page.Banks
            MainActivity.PAGE_AI -> Page.Ai
            MainActivity.PAGE_CLIPBOARD -> Page.Clipboard
            MainActivity.PAGE_DIAGNOSTICS -> if (BuildConfig.DIAGNOSTICS) Page.Diagnostics else Page.Home
            else -> Page.Home
        })
    }
    var themesFromPage by rememberSaveable { mutableStateOf(false) }
    var licence by rememberSaveable { mutableStateOf("") }
    var practice by remember { mutableStateOf("") }
    val context = LocalContext.current
    val ai = remember(context) { AiPreferences(context) }
    // The activity and the IME write the same preferences.
    // Observe them even while trying the keyboard inside this page.
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val stores = listOf("speech", "typing", AdaptiveTouchStore.FILE, ModelChoiceStore.FILE, "ai", AppProfiles.PREFS)
            .map { context.getSharedPreferences(it, Context.MODE_PRIVATE) }
        val changed = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> revision++ }
        stores.forEach { it.registerOnSharedPreferenceChangeListener(changed) }
        onDispose { stores.forEach { it.unregisterOnSharedPreferenceChangeListener(changed) } }
    }
    val automatic = remember(revision, LocalConfiguration.current) { speech.spoken }
    // What Automatic dictates in: one language, or with Labs › Automatic listens for the language those it chooses among.
    val automaticChoices = remember(revision, LocalConfiguration.current) { speech.automaticCandidates }
    val listenForLanguage = remember(revision) { speech.listenForLanguage }
    val selectedLanguage = remember(revision) { speech.language }
    val listening = selectedLanguage == null && automaticChoices.size > 1
    val languageList = automaticChoices.joinToString(stringResource(R.string.language_list_separator)) { it.label }
    val selectedLayout = remember(revision) { typing.pinnedLayout }
    val height = remember(revision) { typing.height }
    // Labs › Keyboard › Custom height: its percent stands in for Height's step while it is on.
    val customHeight = remember(revision) { if (typing.customHeight) typing.customHeightPercent else null }
    val style = remember(revision) { speech.style }
    val translate = remember(revision) { speech.translation }
    val translatable = remember(revision, LocalConfiguration.current) { speech.translatable }
    val clean = remember(revision) { speech.clean }
    // Cleanup repairs English, Spanish, German, Norwegian and Indonesian. Automatic can choose among several:
    // one without rules is enough that a switch reading On would promise a cleanup nothing runs.
    val cleanAvailable = remember(revision, LocalConfiguration.current) {
        (if (selectedLanguage != null) listOf(selectedLanguage) else automaticChoices).all { SpokenCleanup.supports(it.code) }
    }
    val lowercase = remember(revision) { speech.lowercase }
    val endWithPeriod = remember(revision) { speech.endWithPeriod }
    val formatLists = remember(revision) { speech.formatLists }
    val spokenPunctuation = remember(revision) { speech.spokenPunctuation }
    val customVocabulary = remember(revision) { speech.customVocabulary }
    // An import or its Undo changes the terms under the editor, so it reloads them.
    val words = remember(context) { WordsStore(context) }
    val imports = remember(revision) { words.imports }
    var vocabularyDraft by remember(imports) { mutableStateOf(speech.vocabularyTerms.joinToString("\n")) }
    val signature = remember(revision) { speech.signature }
    val signatureSameLine = remember(revision) { speech.signatureSameLine }
    val soundSet = remember(revision) { speech.soundSet }
    val keyColor = remember(revision) { typing.drawnKeyColor }
    val appProfilesOn = remember(revision) { typing.appProfiles }
    val inlineCalculator = remember(revision) { typing.inlineCalculator }
    val appProfilesCount = remember(revision, appProfilesOn) { if (appProfilesOn) AppProfiles.count(context) else 0 }
    var confirmingClearProfiles by remember { mutableStateOf(false) }
    val fastEnglish = remember(revision) { speech.fastEnglish }
    val pickModel = remember(revision) { speech.pickModel }
    // Labs › Pick the English model for this phone chose faster English dictation, and nobody turned it off since.
    val chosenForPhone = remember(revision) { pickModel && !speech.fastEnglishOffByHand && ModelChoiceStore(context).state.decided }
    val learnFixes = remember(revision) { speech.learnFixes }
    val fixStore = remember(context) { DictationFixStore(context) }
    val learnedFixes = remember(revision, learnFixes) { if (learnFixes) fixStore.learned() else emptyList() }
    val disabledFixes = remember(revision, learnFixes) { if (learnFixes) fixStore.disabled() else emptySet() }
    // The lab off stops learning and applying, not the records already on the phone: Delete stays reachable.
    val storedFixes = remember(revision) { fixStore.hasRecords() }
    var forgetting by remember { mutableStateOf(false) }
    val english = ModelStore.english.state.collectAsState().value
    val speechEngine = remember(revision) { speech.speechEngine }
    val tinyArState = ModelStore.tinyAsrAr.state.collectAsState().value
    val tinyVadState = ModelStore.tinyAsrVad.state.collectAsState().value
    val tinyEnState = ModelStore.tinyAsrEn.state.collectAsState().value
    val tinyLidState = ModelStore.tinyAsrLid.state.collectAsState().value
    val emojiSuggestions = remember(revision) { typing.emojiSuggestions }
    val emojiSearch = remember(revision) { typing.emojiSearch }
    val emojiFavourites = remember(revision) { typing.emojiFavourites }
    val keyboardTools = remember(revision) { typing.keyboardTools }
    val toolsBetweenWords = remember(revision) { typing.toolsBetweenWords }
    val clipboardHistory = remember(revision) { typing.clipboardHistory }
    val bankSwitchApps = remember(revision) { typing.bankSwitchApps }
    val bankTargetIme = remember(revision) { typing.bankTargetIme }
    val offerCopied = remember(revision) { typing.offerCopied }
    val otpFromClipboard = remember(revision) { typing.otpFromClipboard }
    val clipboardKeys = remember(revision) { typing.clipboardKeys }
    val holdSpace = remember(revision) { typing.holdSpace }
    val spaceSlide = remember(revision) { typing.spaceSlide }
    val spaceSwipeVertical = remember(revision) { typing.spaceSwipeVertical }
    val autoSpacePunctuation = remember(revision) { typing.autoSpacePunctuation }
    val quickPeriod = remember(revision) { typing.quickPeriod }
    val enterTrimsTrailingSpace = remember(revision) { typing.enterTrimsTrailingSpace }
    val globeKey = remember(revision) { typing.globeKey }
    val arabicStyle = remember(revision) { typing.arabicStyle }
    val arabicHarakatKey = remember(revision) { typing.arabicHarakatKey }
    val arabicKeyHints = remember(revision) { typing.arabicKeyHints }
    val arabicLatinDigits = remember(revision) { typing.arabicLatinDigits }
    val arabicHamzaFix = remember(revision) { typing.arabicHamzaFix }
    val letterSymbols = remember(revision) { typing.letterSymbols }
    val keyboardShape = remember(revision) { typing.keyboardShape }
    val shapeGestures = remember(revision) { typing.shapeGestures }
    val holdDelay = remember(revision) { typing.holdDelay }
    val clipboardRetention = remember(revision) { typing.clipboardRetention }
    val predictiveText = remember(revision) { typing.predictiveText }
    val arabicLearnWords = remember(revision) { typing.arabicLearnWords }
    val arabicLearnedCount = remember(revision, arabicLearnWords) {
        if (arabicLearnWords) ly.anoma.hex.typing.ArabicLearnedStore.count(context) else 0
    }
    var confirmingClearArabic by remember { mutableStateOf(false) }
    val testOnHome = remember(revision) { typing.testKeyboardOnHome }
    val autoCapitalize = remember(revision) { typing.autoCapitalize }
    val autocorrect = remember(revision) { typing.autocorrect }
    val swearWords = remember(revision) { typing.suggestSwearWords }
    val spatial = remember(revision) { typing.spatial }
    val swipe = remember(revision) { typing.swipe }
    val popups = remember(revision) { typing.popups }
    val haptics = remember(revision) { typing.haptics }
    val coachTips = remember(revision) { typing.coachTips }
    // Live Labs counters for Home's Labs row.
    val quickDictation = remember(revision) { QuickDictation.enabled(context) }
    val speechRequests = remember(revision) { SpeechRequests.enabled(context) }
    val speechRecognizer = remember(revision) { SpeechRecognizerLab.enabled(context) }
    val labsCounts = remember(revision, quickDictation, speechRequests, speechRecognizer) {
        activeLabsCounts(speech, typing, quickDictation, speechRequests, speechRecognizer)
    }
    var settingsAgentFromAi by rememberSaveable { mutableStateOf(false) }
    fun backTarget(p: Page): Page = when {
        p == Page.SettingsAgent && settingsAgentFromAi -> Page.Ai
        (p == Page.Height || p == Page.ArabicStyle || p == Page.KeyboardShape || p == Page.ServicesCustomize) && themesFromPage -> Page.Themes
        else -> p.parent
    }
    val showTryKeyboard = page in setOf(Page.Keyboard, Page.Themes, Page.ArabicStyle, Page.KeyboardShape, Page.Height, Page.SpaceSlide, Page.ServicesCustomize, Page.LabsAppearance, Page.SettingsAgent)
    var quickTryOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(page) { if (!showTryKeyboard) quickTryOpen = false }
    var copied by remember(transcript) { mutableStateOf(false) }
    fun open(next: Page) {
        // A send in progress keeps the form; leaving it otherwise drops what was written.
        if (page == Page.Feedback && next != Page.Feedback) { if (Feedback.sending) return; Feedback.close() }
        if (next == Page.Keyboard || next == Page.Themes) themesFromPage = false
        if (phase != SpeechPhase.Idle) cancel(); page = next
    }
    BackHandler(page != Page.Home) { open(backTarget(page)) }
    // Home's dictation result, painted over in the form's picture of Hex: a transcript never leaves the phone.
    var transcriptCard by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var transcriptCut by remember { mutableStateOf(false) }
    // With Labs › Keyboard › Test keyboard on Home, what was typed there is painted over too.
    var practiceCard by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var practiceCut by remember { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }
    val cardRadius = with(LocalDensity.current) { 14.dp.toPx() }
    fun sendFeedback() {
        val activity = context as? Activity ?: return
        if (capturing) return
        capturing = true
        // Square when scrolled part out of view, so the cut edge's corners are covered too.
        val hide = listOfNotNull(
            transcriptCard?.takeIf { transcript.isNotEmpty() }?.let { it to transcriptCut },
            practiceCard?.takeIf { testOnHome && practice.isNotEmpty() }?.let { it to practiceCut },
        ).map { (r, cut) -> android.graphics.RectF(r.left, r.top, r.right, r.bottom) to if (cut) 0f else cardRadius }
        Feedback.captureWindow(activity, hide) { picture ->
            capturing = false
            Feedback.start("Home", picture)
            open(Page.Feedback)
        }
    }

    Box(Modifier.fillMaxSize().background(colorResource(R.color.page)).safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter) {
        key(page) {
            Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(top = 12.dp,
                    bottom = if (showTryKeyboard) (if (quickTryOpen) 96.dp else 84.dp) else 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column {
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (page != Page.Home) Box(Modifier.size(44.dp).clickable(role = Role.Button) { open(backTarget(page)) },
                            contentAlignment = Alignment.CenterStart) {
                            Image(painterResource(R.drawable.ic_back), stringResource(R.string.back), Modifier.size(24.dp),
                                colorFilter = ColorFilter.tint(colorResource(R.color.ink)))
                        }
                        if (page == Page.Home) {
                            // Home's brand header stays LTR in both locales so the Hex+ mark leads and "Hex+" is never
                            // clipped or split under RTL.
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                    Image(painterResource(R.drawable.ic_hex_plus_icon), null, Modifier.size(34.dp))
                                    Spacer(Modifier.width(10.dp))
                                    BasicText(
                                        stringResource(page.title),
                                        modifier = Modifier.weight(1f).semantics { heading() },
                                        style = TextStyle(
                                            fontFamily = inter,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 26.sp,
                                            lineHeight = 31.sp,
                                            color = colorResource(R.color.ink),
                                            textDirection = TextDirection.Ltr,
                                            textAlign = TextAlign.Start,
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Visible,
                                    )
                                }
                            }
                        } else {
                            Label(when {
                                page == Page.Licence -> licence
                                page == Page.Feedback && Feedback.phase is Feedback.Phase.Sent -> stringResource(R.string.feedback_thanks_title)
                                else -> stringResource(page.title)
                            }, size = 26, weight = FontWeight.SemiBold,
                                lines = 2, mod = Modifier.weight(1f).semantics { heading() })
                        }
                    }
                    if (page == Page.Home) {
                        val steps = listOf(setup.mic, setup.chosen).count { !it }
                        val status = when {
                            steps > 0 -> pluralStringResource(R.plurals.home_finish_setup, steps, steps)
                            // Setup's download still running after it: the first dictations use the smaller built-in model.
                            model is ModelStore.State.Loading -> stringResource(R.string.home_ready_downloading, model.percent)
                            else -> stringResource(R.string.home_ready)
                        }
                        Row((if (steps > 0) Modifier.clickable(role = Role.Button) { setupPage(1) } else Modifier)
                            .heightIn(min = if (steps > 0) 44.dp else 26.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (steps == 0) Image(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp),
                                colorFilter = ColorFilter.tint(colorResource(R.color.quiet)))
                            Spacer(Modifier.width(4.dp)); Label(status, muted = true, size = 14)
                            if (steps > 0) NavChevron(colorResource(R.color.quiet), size = 16)
                        }
                    }
                }
                when (page) {
                    Page.Home -> {
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colorResource(R.color.ink))
                            .height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).fillMaxHeight().clickable(phase != SpeechPhase.Transcribing, role = Role.Button) { dictate() },
                                contentAlignment = Alignment.Center) {
                                Label(stringResource(when (phase) {
                                    SpeechPhase.Idle -> R.string.home_dictate
                                    SpeechPhase.Transcribing -> R.string.home_transcribing
                                    else -> R.string.home_finish
                                }), inverted = true, weight = FontWeight.SemiBold)
                            }
                            if (phase != SpeechPhase.Idle) Box(Modifier.fillMaxHeight().width(68.dp).clickable(role = Role.Button) { cancel() },
                                contentAlignment = Alignment.Center) { Label(stringResource(R.string.home_cancel), inverted = true, size = 14) }
                        }
                        if (transcript.isNotEmpty()) Card(Modifier.onGloballyPositioned {
                            transcriptCard = it.boundsInWindow()
                            transcriptCut = transcriptCard!!.height < it.size.height - 1 || transcriptCard!!.width < it.size.width - 1
                        }) {
                            SelectionContainer { Label(transcript, mod = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp), lines = Int.MAX_VALUE) }
                            // iPhone Hex's Copy and Clear. Android 13 and later show their own copied preview.
                            Row(Modifier.padding(horizontal = 4.dp)) {
                                Action(stringResource(if (copied) R.string.home_copied else R.string.home_copy)) {
                                    context.getSystemService(ClipboardManager::class.java)
                                        ?.setPrimaryClip(hexClip(context.getString(R.string.app_name), transcript))
                                    copied = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                                }
                                Action(stringResource(R.string.home_clear), clear)
                            }
                        }
                        if (notice != null) Label(notice, muted = true, size = 14, lines = 3)
                        if (testOnHome) PracticeCard(practice, Modifier.onGloballyPositioned {
                            practiceCard = it.boundsInWindow()
                            practiceCut = practiceCard!!.height < it.size.height - 1 || practiceCard!!.width < it.size.width - 1
                        }) { practice = it }
                        Updates.HomeCard()
                        val agentAiEnabled = remember(revision) { ai.enabled }
                        val agentAiAssistant = remember(revision) { ai.assistant }
                        val agentHasKey = remember(revision) { ai.hasKey }
                        val agentHasUrl = remember(revision) { ai.baseUrl.isNotBlank() }
                        val agentProv = remember(revision) { ai.provider }
                        val agentModel = remember(revision) { ai.model }
                        val agentHighlight = remember(revision) { ai.highlightSettingsAgent }
                        val agentState = HexSettingsAdapter.settingsAgentState(
                            agentAiEnabled, agentAiAssistant, agentHasKey, agentHasUrl, agentModel,
                        )
                        SettingsAgentHeroCard(
                            state = agentState,
                            providerLabel = stringResource(agentProv.labelRes),
                            highlighted = agentHighlight,
                            onClick = {
                                settingsAgentFromAi = false
                                open(Page.SettingsAgent)
                            },
                        )
                        Card {
                            listOf(Page.Dictation, Page.Keyboard, Page.Themes, Page.Ai, Page.Privacy, Page.Labs).forEachIndexed { i, dest ->
                                if (i != 0) Rule()
                                when (dest) {
                                    Page.Themes -> Entry(stringResource(dest.title), stringResource(keyColor.label), action = { open(dest) })
                                    Page.Ai -> {
                                        val aiOn = remember(revision) { ai.enabled || ai.assistant }
                                        val aiHasKey = remember(revision) { ai.hasKey }
                                        val aiHasUrl = remember(revision) { ai.baseUrl.isNotBlank() }
                                        val aiProv = remember(revision) { ai.provider }
                                        val aiModel = remember(revision) { ai.model }
                                        val aiStatus = when {
                                            !aiOn -> stringResource(R.string.ai_status_off)
                                            !aiHasUrl -> stringResource(R.string.ai_custom_url_missing)
                                            !aiHasKey -> stringResource(R.string.ai_key_missing)
                                            aiModel.isBlank() -> stringResource(R.string.ai_model_none_selected)
                                            else -> stringResource(aiProv.labelRes) + " · " + aiModel
                                        }
                                        Entry(stringResource(dest.title), aiStatus, action = { open(dest) })
                                    }
                                    Page.Labs -> {
                                        val labsStatus = labsCounts.total.takeIf { it > 0 }
                                            ?.let { stringResource(R.string.labs_active_count, it) }
                                        Entry(stringResource(dest.title), labsStatus, action = { open(dest) })
                                    }
                                    else -> Entry(stringResource(dest.title), action = { open(dest) })
                                }
                            }
                        }
                        Card {
                            Entry(stringResource(R.string.home_keyboard_settings), value = "↗", action = systemSettings)
                            Rule(); Entry(stringResource(R.string.settings_help), action = { open(Page.Help) })
                            Rule(); Entry(stringResource(R.string.home_run_setup), action = { setupPage(1) })
                            if (Feedback.available) { Rule(); Entry(stringResource(R.string.feedback_send_feedback), action = ::sendFeedback) }
                        }
                        Updates.SettingsCard()
                    }
                    Page.Dictation -> {
                        val dictationContext = LocalContext.current
                        Card {
                            Label(
                                stringResource(R.string.settings_dictation_engine),
                                weight = FontWeight.Medium,
                                mod = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 4.dp),
                            )
                            SpeechEngine.entries.forEachIndexed { idx, eng ->
                                if (idx != 0) Rule()
                                Entry(
                                    title = stringResource(eng.label),
                                    note = stringResource(eng.detailRes),
                                    value = if (eng == speechEngine) "✓" else "",
                                    action = { speech.speechEngine = eng },
                                )
                            }
                        }
                        if (speechEngine == SpeechEngine.TinyAsr) {
                            fun combinedPackState(): ModelStore.State = when {
                                tinyArState is ModelStore.State.Loading -> tinyArState
                                tinyVadState is ModelStore.State.Loading -> tinyVadState
                                tinyArState == ModelStore.State.Ready && tinyVadState == ModelStore.State.Ready -> ModelStore.State.Ready
                                tinyArState is ModelStore.State.Retry -> tinyArState
                                tinyVadState is ModelStore.State.Retry -> tinyVadState
                                tinyArState == ModelStore.State.WaitingForWifi || tinyVadState == ModelStore.State.WaitingForWifi -> ModelStore.State.WaitingForWifi
                                else -> ModelStore.State.Available
                            }
                            fun startPackDownload() {
                                if (tinyArState == ModelStore.State.WaitingForWifi) ModelStore.tinyAsrAr.useMobileData(dictationContext)
                                else ModelStore.tinyAsrAr.download(dictationContext)
                                if (tinyVadState == ModelStore.State.WaitingForWifi) ModelStore.tinyAsrVad.useMobileData(dictationContext)
                                else ModelStore.tinyAsrVad.download(dictationContext)
                            }
                            Card {
                                val packState = combinedPackState()
                                val packAction = modelAction(packState)
                                Entry(
                                    title = stringResource(R.string.tinyasr_ar_pack_title),
                                    note = stringResource(R.string.tinyasr_ar_pack_detail) + " · " + modelStatus(packState),
                                    value = packAction?.let { stringResource(it) } ?: "",
                                    action = packAction?.let { { startPackDownload() } },
                                    titleLines = 2,
                                    noteLines = 3,
                                )
                                if (packState == ModelStore.State.Ready) {
                                    Rule()
                                    Entry(
                                        title = stringResource(R.string.tinyasr_ar_pack_title),
                                        value = stringResource(R.string.learn_fixes_delete_action),
                                        action = {
                                            ModelStore.tinyAsrAr.delete(dictationContext)
                                            ModelStore.tinyAsrVad.delete(dictationContext)
                                        },
                                    )
                                }
                                Rule()
                                val enAction = modelAction(tinyEnState)
                                Entry(
                                    title = stringResource(R.string.tinyasr_en_title),
                                    note = stringResource(R.string.tinyasr_en_detail) + " · " + modelStatus(tinyEnState),
                                    value = enAction?.let { stringResource(it) } ?: "",
                                    action = enAction?.let {
                                        {
                                            if (tinyEnState == ModelStore.State.WaitingForWifi) ModelStore.tinyAsrEn.useMobileData(dictationContext)
                                            else ModelStore.tinyAsrEn.download(dictationContext)
                                        }
                                    },
                                    titleLines = 2,
                                    noteLines = 3,
                                )
                                if (tinyEnState == ModelStore.State.Ready) {
                                    Rule()
                                    Entry(
                                        title = stringResource(R.string.tinyasr_en_title),
                                        value = stringResource(R.string.learn_fixes_delete_action),
                                        action = { ModelStore.tinyAsrEn.delete(dictationContext) },
                                    )
                                }
                                Rule()
                                val lidAction = modelAction(tinyLidState)
                                Entry(
                                    title = stringResource(R.string.tinyasr_lid_title),
                                    note = stringResource(R.string.tinyasr_lid_detail) + " · " + modelStatus(tinyLidState),
                                    value = lidAction?.let { stringResource(it) } ?: "",
                                    action = lidAction?.let {
                                        {
                                            if (tinyLidState == ModelStore.State.WaitingForWifi) ModelStore.tinyAsrLid.useMobileData(dictationContext)
                                            else ModelStore.tinyAsrLid.download(dictationContext)
                                        }
                                    },
                                    titleLines = 2,
                                    noteLines = 3,
                                )
                                if (tinyLidState == ModelStore.State.Ready) {
                                    Rule()
                                    Entry(
                                        title = stringResource(R.string.tinyasr_lid_title),
                                        value = stringResource(R.string.learn_fixes_delete_action),
                                        action = { ModelStore.tinyAsrLid.delete(dictationContext) },
                                    )
                                }
                            }
                        }
                        Card {
                            Entry(stringResource(R.string.settings_style), value = stringResource(style.label), action = { open(Page.Styles) })
                            Rule(); Toggle(stringResource(R.string.dictation_lowercase), stringResource(R.string.dictation_lowercase_detail),
                                lowercase) { speech.lowercase = it }
                            Rule(); Toggle(stringResource(R.string.dictation_format_lists), stringResource(R.string.dictation_format_lists_detail),
                                formatLists) { speech.formatLists = it }
                            Rule(); Toggle(stringResource(R.string.dictation_spoken_punctuation), stringResource(R.string.dictation_spoken_punctuation_detail),
                                spokenPunctuation) { speech.spokenPunctuation = it }
                            Rule(); Toggle(stringResource(R.string.dictation_end_with_period), stringResource(R.string.dictation_end_with_period_detail),
                                endWithPeriod) { speech.endWithPeriod = it }
                            Rule(); Entry(stringResource(R.string.settings_dictation_language),
                                if (selectedLanguage == null) languageList else null,
                                selectedLanguage?.label ?: stringResource(R.string.settings_automatic), { open(Page.Language) })
                        }
                        Card {
                            // Whisper translates only into English, and Hex offers it only for Spanish: say which pair, and when
                            // the Dictation language means the switch does nothing.
                            Toggle(stringResource(R.string.settings_translate), stringResource(when {
                                !translatable -> R.string.settings_translate_needs_spanish
                                listening -> R.string.settings_translate_heard
                                else -> R.string.settings_translate_detail
                            }), translate, noteLines = 3) { speech.translation = it }
                            Rule(); Toggle(stringResource(R.string.settings_clean),
                                stringResource(if (cleanAvailable) R.string.settings_clean_detail else R.string.settings_clean_unavailable),
                                clean && cleanAvailable, enabled = cleanAvailable) { speech.clean = it }
                            Rule(); Toggle(stringResource(R.string.dictation_vocabulary), stringResource(R.string.dictation_vocabulary_detail),
                                customVocabulary) { speech.customVocabulary = it }
                            if (customVocabulary) {
                                val ink = colorResource(R.color.ink)
                                BasicTextField(value = vocabularyDraft, onValueChange = {
                                    vocabularyDraft = it; speech.vocabularyTerms = it.split('\n'); words.edited()
                                }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 14.dp),
                                    textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 16.sp),
                                    cursorBrush = SolidColor(ink), decorationBox = { field ->
                                        Box { if (vocabularyDraft.isEmpty()) Label(stringResource(R.string.dictation_vocabulary_hint), muted = true); field() }
                                    })
                            }
                            WordsRows(speech, words, revision, customVocabulary, { open(Page.Replacements) }, { open(Page.WordsFile) })
                        }
                        Card {
                            val action = modelAction(model)
                            Entry(stringResource(R.string.model_title), modelStatus(model), action?.let { stringResource(it) } ?: "",
                                if (action != null) download else null)
                            if (importModel != null && model != ModelStore.State.Ready && model !is ModelStore.State.Loading) {
                                Rule()
                                Entry(stringResource(R.string.model_import),
                                    stringResource(R.string.model_import_detail), value = "",
                                    action = importModel)
                            }
                            // Not while Automatic chooses among several languages: those dictations all use today's model.
                            // Chosen for this phone (Labs › Pick the English model for this phone), the line says what is
                            // true now: waiting for Wi-Fi, downloading, stopped, or in use.
                            val size = ModelStore.english.megabytes
                            val line = if (!fastEnglish || listening) null else if (chosenForPhone) when (english) {
                                ModelStore.State.Ready -> stringResource(R.string.fast_english_chosen)
                                ModelStore.State.WaitingForWifi -> stringResource(R.string.fast_english_chosen_waiting, size)
                                is ModelStore.State.Loading -> stringResource(R.string.fast_english_chosen_loading, size, english.percent)
                                is ModelStore.State.Retry -> stringResource(R.string.fast_english_chosen_problem, stringResource(fastEnglishProblem(english.problem)))
                                ModelStore.State.Available -> null
                            } else if (english == ModelStore.State.Ready) stringResource(R.string.fast_english_in_use) else null
                            if (line != null) { Rule(); Entry(line, action = { open(Page.LabsDictation) }, titleLines = 3) }
                        }
                    }
                    Page.Keyboard -> {
                        Card {
                            Entry(stringResource(R.string.settings_banking),
                                note = if (bankSwitchApps.isEmpty()) stringResource(R.string.ai_status_off)
                                else pluralStringResource(R.plurals.banking_enabled_count, bankSwitchApps.size, bankSwitchApps.size),
                                value = "›", action = { open(Page.Banks) })
                            Rule(); Entry(stringResource(R.string.settings_clipboard),
                                note = if (!clipboardHistory) stringResource(R.string.ai_status_off)
                                else stringResource(
                                    when (clipboardRetention) {
                                        ly.anoma.hex.keyboard.ClipboardRetention.Permanent -> R.string.clipboard_retention_permanent_short
                                        ly.anoma.hex.keyboard.ClipboardRetention.Temporary -> R.string.clipboard_retention_temporary_short
                                        ly.anoma.hex.keyboard.ClipboardRetention.Day -> R.string.clipboard_retention_day_short
                                        ly.anoma.hex.keyboard.ClipboardRetention.Week -> R.string.clipboard_retention_week_short
                                    }
                                ),
                                value = "›", action = { open(Page.Clipboard) })
                            Rule(); Toggle(stringResource(R.string.predictive_text), stringResource(R.string.predictive_text_detail),
                                predictiveText, noteLines = 2) { typing.predictiveText = it }
                            Rule(); Toggle(stringResource(R.string.app_profiles_title), stringResource(R.string.app_profiles_detail),
                                appProfilesOn, noteLines = 2) { typing.appProfiles = it }
                            if (appProfilesOn && appProfilesCount > 0) {
                                Rule()
                                if (confirmingClearProfiles) {
                                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        Label(stringResource(R.string.app_profiles_clear_confirm), size = 14, lines = 2, mod = Modifier.weight(1f))
                                        Action(stringResource(R.string.learn_fixes_cancel)) { confirmingClearProfiles = false }
                                        Action(stringResource(R.string.app_profiles_clear_action)) {
                                            AppProfiles.clear(context); confirmingClearProfiles = false
                                        }
                                    }
                                } else {
                                    Entry(
                                        title = stringResource(R.string.app_profiles_clear),
                                        value = appProfilesCount.toString(),
                                        action = { confirmingClearProfiles = true },
                                    )
                                }
                            }
                            Rule(); Toggle(stringResource(R.string.inline_calculator_title), stringResource(R.string.inline_calculator_detail),
                                inlineCalculator, noteLines = 2) { typing.inlineCalculator = it }
                            Rule(); Toggle(stringResource(R.string.arabic_learn_words), stringResource(R.string.arabic_learn_words_detail),
                                arabicLearnWords, noteLines = 2) { typing.arabicLearnWords = it }
                            if (arabicLearnedCount > 0) {
                                Rule()
                                if (confirmingClearArabic) {
                                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        Label(stringResource(R.string.arabic_learn_words_clear_confirm), size = 14, lines = 2, mod = Modifier.weight(1f))
                                        Action(stringResource(R.string.learn_fixes_cancel)) { confirmingClearArabic = false }
                                        Action(stringResource(R.string.arabic_learn_words_clear_action)) {
                                            ly.anoma.hex.typing.ArabicLearnedStore.clear(context); confirmingClearArabic = false
                                        }
                                    }
                                } else {
                                    Entry(stringResource(R.string.arabic_learn_words_clear), value = "", action = { confirmingClearArabic = true })
                                }
                            }
                            Rule(); ImportedWordsRows(typing, revision)
                        }
                        Card {
                            Entry(stringResource(R.string.settings_keyboard_layout),
                                if (selectedLayout == null) stringResource(R.string.settings_layout_follows, automatic.label) else null,
                                selectedLayout?.label ?: stringResource(R.string.settings_automatic), { open(Page.Layout) })
                            Rule(); Entry(stringResource(R.string.settings_keyboard_shape),
                                value = stringResource(keyboardShape.label), action = { open(Page.KeyboardShape) })
                            Rule(); Entry(stringResource(R.string.settings_arabic_layout),
                                value = stringResource(arabicStyle.label), action = { open(Page.ArabicStyle) })
                            Rule(); Toggle(stringResource(R.string.settings_arabic_harakat_key),
                                stringResource(R.string.settings_arabic_harakat_key_detail), arabicHarakatKey) { typing.arabicHarakatKey = it }
                            Rule(); Toggle(stringResource(R.string.settings_arabic_key_hints),
                                stringResource(R.string.settings_arabic_key_hints_detail), arabicKeyHints) { typing.arabicKeyHints = it }
                            Rule(); Toggle(stringResource(R.string.letter_symbols),
                                stringResource(R.string.letter_symbols_detail), letterSymbols) { typing.letterSymbols = it }
                            Rule(); Toggle(stringResource(R.string.settings_arabic_latin_digits),
                                stringResource(R.string.settings_arabic_latin_digits_detail), arabicLatinDigits) { typing.arabicLatinDigits = it }
                            Rule(); Toggle(stringResource(R.string.settings_arabic_hamza_fix),
                                stringResource(R.string.settings_arabic_hamza_fix_detail), arabicHamzaFix, noteLines = Int.MAX_VALUE, titleLines = 2) { typing.arabicHamzaFix = it }
                            Rule(); Entry(stringResource(R.string.settings_services_customize),
                                note = stringResource(R.string.settings_services_customize_detail),
                                action = { themesFromPage = false; open(Page.ServicesCustomize) })
                            Rule(); Entry(stringResource(R.string.settings_keyboard_height),
                                value = if (customHeight != null) stringResource(R.string.custom_height_percent, customHeight) else stringResource(height.label),
                                action = { open(Page.Height) })
                            Rule(); Entry(stringResource(R.string.settings_space_slide),
                                value = stringResource(spaceSlide.label), action = { open(Page.SpaceSlide) })
                            Rule(); Toggle(stringResource(R.string.space_swipe_vertical_title),
                                stringResource(R.string.space_swipe_vertical_detail), spaceSwipeVertical, noteLines = 3) { typing.spaceSwipeVertical = it }
                            Rule(); Toggle(stringResource(R.string.settings_auto_space_punctuation),
                                stringResource(R.string.settings_auto_space_punctuation_detail), autoSpacePunctuation, noteLines = 3) { typing.autoSpacePunctuation = it }
                            Rule(); Toggle(stringResource(R.string.settings_quick_period),
                                stringResource(R.string.settings_quick_period_detail), quickPeriod, noteLines = 3) { typing.quickPeriod = it }
                            Rule(); Toggle(stringResource(R.string.settings_enter_trims_trailing_space),
                                stringResource(R.string.settings_enter_trims_trailing_space_detail), enterTrimsTrailingSpace, noteLines = 3) { typing.enterTrimsTrailingSpace = it }
                            Rule(); Toggle(stringResource(R.string.settings_globe_key),
                                stringResource(R.string.settings_globe_key_detail), globeKey) { typing.globeKey = it }
                            Rule(); Toggle(stringResource(R.string.settings_auto_capitalisation), stringResource(R.string.settings_auto_capitalisation_detail),
                                autoCapitalize) { typing.autoCapitalize = it }
                            Rule(); Toggle(stringResource(R.string.settings_autocorrect), stringResource(R.string.settings_autocorrect_detail), autocorrect) { typing.autocorrect = it }
                            // Shown under Autocorrect while it is on, as on iPhone (it was alone on an Experiments page, on by default).
                            if (autocorrect) { Rule(); Toggle(stringResource(R.string.settings_spatial), stringResource(R.string.settings_spatial_detail), spatial) { typing.spatial = it } }
                            Rule(); Toggle(stringResource(R.string.settings_swipe), stringResource(R.string.settings_swipe_detail), swipe) { typing.swipe = it }
                            Rule(); Toggle(stringResource(R.string.settings_swear_words), stringResource(R.string.settings_swear_words_detail), swearWords) { typing.suggestSwearWords = it }
                            // The words the keyboard keeps and suggests are Android's own personal dictionary.
                            Rule(); Entry(stringResource(R.string.settings_personal_dictionary), stringResource(R.string.settings_personal_dictionary_detail), "↗",
                                { try { context.startActivity(Intent(Settings.ACTION_USER_DICTIONARY_SETTINGS)) } catch (_: android.content.ActivityNotFoundException) {} })
                            Rule(); Toggle(stringResource(R.string.settings_popups), stringResource(R.string.settings_popups_detail), popups) { typing.popups = it }
                            Rule(); Toggle(stringResource(R.string.settings_haptics), stringResource(R.string.settings_haptics_detail), haptics) { typing.haptics = it }
                            Rule(); Toggle(stringResource(R.string.coach_tips_title), stringResource(R.string.coach_tips_detail), coachTips, noteLines = 2) { typing.coachTips = it }
                        }
                        // With Labs › Keyboard › Test keyboard on Home, the field is on Home instead.
                        if (!testOnHome) PracticeCard(practice) { practice = it }
                    }
                    Page.Themes -> {
                        ThemesSettingsPage(
                            typing = typing,
                            revision = revision,
                            heightSummary = if (customHeight != null)
                                stringResource(R.string.custom_height_percent, customHeight)
                            else stringResource(height.label),
                            arabicStyleSummary = stringResource(arabicStyle.label),
                            openHeight = { themesFromPage = true; open(Page.Height) },
                            openArabicStyle = { themesFromPage = true; open(Page.ArabicStyle) },
                            openServicesCustomize = { themesFromPage = true; open(Page.ServicesCustomize) },
                        )
                    }
                    Page.ServicesCustomize -> ServicesCustomizePage(typing, revision)
                    Page.Backup -> BackupSettingsPage(onRestored = { revision++ })
                    Page.Help -> HelpSettingsPage()
                    Page.Privacy -> {
                        // A statement, not rows that look tappable.
                        // The promise is never cut short: it wraps, with the lock beside its first line.
                        Row(verticalAlignment = Alignment.Top) {
                            Image(painterResource(R.drawable.ic_lock), null, Modifier.padding(top = 3.dp).size(15.dp), colorFilter = ColorFilter.tint(colorResource(R.color.ink)))
                            Spacer(Modifier.width(8.dp)); Label(stringResource(R.string.settings_privacy_line), weight = FontWeight.Medium, lines = Int.MAX_VALUE)
                        }
                        Label(stringResource(R.string.settings_privacy_detail), muted = true, size = 14, lines = Int.MAX_VALUE)
                        // What each lab keeps, one row per lab under its own name: rows with no arrow, so they read as a
                        // list, not as links. The policy, one tap below, keeps the long form.
                        Label(stringResource(R.string.settings_privacy_labs), muted = true, size = 14, lines = Int.MAX_VALUE)
                        Card {
                            listOf(R.string.learn_fixes to R.string.settings_privacy_lab_fixes,
                                R.string.adaptive_touch to R.string.settings_privacy_lab_touch,
                                R.string.fast_taps to R.string.settings_privacy_lab_fast_taps,
                                R.string.pick_model to R.string.settings_privacy_lab_model,
                                R.string.clipboard_history to R.string.settings_privacy_lab_clipboard,
                                R.string.imported_words to R.string.settings_privacy_lab_words,
                                R.string.learn_words to R.string.settings_privacy_lab_learned,
                                R.string.labs_ai to R.string.settings_privacy_lab_ai).forEachIndexed { i, (name, keeps) ->
                                if (i != 0) Rule()
                                Entry(stringResource(name), stringResource(keeps), titleLines = Int.MAX_VALUE, noteLines = Int.MAX_VALUE)
                            }
                        }
                        Label(stringResource(R.string.settings_privacy_speech_requests), muted = true, size = 14, lines = Int.MAX_VALUE)
                        Label(stringResource(R.string.settings_privacy_speech_recognizer), muted = true, size = 14, lines = Int.MAX_VALUE)
                        Label(stringResource(R.string.settings_privacy_feedback), muted = true, size = 14, lines = Int.MAX_VALUE)
                        // Hex Preview's update check; Play builds have none.
                        stringResource(R.string.settings_privacy_updates).takeIf { it.isNotEmpty() }?.let {
                            Label(it, muted = true, size = 14, lines = Int.MAX_VALUE)
                        }
                        Label(stringResource(R.string.settings_privacy_banking), muted = true, size = 14, lines = Int.MAX_VALUE)
                        Label(stringResource(R.string.settings_privacy_incognito), muted = true, size = 14, lines = Int.MAX_VALUE)
                        Card {
                            Entry(stringResource(R.string.settings_backup_title),
                                note = stringResource(R.string.settings_backup_detail),
                                action = { open(Page.Backup) }, titleLines = 2, noteLines = 2)
                            Rule(); Entry(stringResource(R.string.settings_privacy_policy), action = { open(Page.Policy) })
                            Rule(); Entry(stringResource(R.string.settings_licences), action = { open(Page.Licences) })
                        }
                    }
                    Page.Feedback -> FeedbackForm(done = { open(Page.Home) })
                    Page.Diagnostics -> if (BuildConfig.DIAGNOSTICS) DiagnosticsPage()
                    Page.Ai -> AiSettingsPage(
                        ai = ai,
                        revision = revision,
                        openProviders = { open(Page.AiProviders) },
                        openModels = { open(Page.AiModels) },
                        openTools = { open(Page.AiTools) },
                        openSettingsAgent = { settingsAgentFromAi = true; open(Page.SettingsAgent) },
                        typing = typing,
                    )
                    Page.SettingsAgent -> AiSettingsAssistantPage(
                        speech = speech,
                        typing = typing,
                        ai = ai,
                        revision = revision,
                        openAiSettings = { open(Page.Ai) },
                        openProviders = { open(Page.AiProviders) },
                        openModels = { open(Page.AiModels) },
                    )
                    Page.Clipboard -> ClipboardSettingsPage(
                        typing = typing,
                        revision = revision,
                        pickScreenshotsFolder = pickScreenshotsFolder,
                    )
                    Page.Banks -> BankingSettingsPage(
                        typing = typing,
                        revision = revision,
                        notificationRevision = notificationRevision,
                        askNotificationPermission = askNotificationPermission,
                    )
                    Page.AiProviders -> AiProvidersPage(ai, revision) { open(Page.Ai) }
                    Page.AiModels -> AiModelsPage(ai, revision) { open(Page.Ai) }
                    Page.AiTools -> AiToolsPage(ai, revision)
                    Page.Replacements -> WordReplacementsPage(speech, words, revision)
                    Page.WordsFile -> WordsFilePage(speech, words, revision)
                    Page.Labs -> LabsHubPage(speech, typing, revision) { dest ->
                        when (dest) {
                            LabsPages.Dictation -> open(Page.LabsDictation)
                            LabsPages.Appearance -> open(Page.LabsAppearance)
                            LabsPages.Clipboard -> open(Page.LabsClipboard)
                            LabsPages.Typing -> open(Page.LabsTyping)
                            LabsPages.Hardware -> open(Page.LabsHardware)
                            LabsPages.Diagnostics -> if (BuildConfig.DIAGNOSTICS) open(Page.Diagnostics)
                        }
                    }
                    Page.LabsDictation -> LabsDictationPage(speech, typing, revision) { open(Page.Sounds) }
                    Page.LabsAppearance -> LabsAppearancePage(typing, revision) { open(Page.KeyColors) }
                    Page.LabsClipboard -> LabsClipboardPage(typing, revision)
                    Page.LabsTyping -> LabsTypingPage(typing, revision,
                        openHoldDelays = { open(Page.HoldDelays) }, openHolds = { open(Page.Holds) })
                    Page.LabsHardware -> LabsHardwarePage(typing, revision) { open(Page.HardwareShortcuts) }
                    // Gboard's list of heights, Normal in the middle; the keyboard changes the next time it opens. With Labs ›
                    // Keyboard › Custom height on, a step moves its slider there, and the step at its percent is ticked.
                    Page.Height -> Card {
                        KeyboardHeight.entries.forEachIndexed { i, it ->
                            if (i != 0) Rule()
                            val ticked = if (customHeight != null) it.percent == customHeight else it == height
                            Entry(stringResource(it.label), value = if (ticked) "✓" else "", action = {
                                typing.height = it
                                if (customHeight != null) typing.customHeightPercent = it.percent
                                open(if (themesFromPage) Page.Themes else Page.Keyboard)
                            })
                        }
                    }
                    Page.SpaceSlide -> Card {
                        SpaceSlide.entries.forEachIndexed { i, it ->
                            if (i != 0) Rule()
                            Entry(stringResource(it.label), stringResource(it.detail),
                                value = if (it == spaceSlide) "✓" else "", action = { typing.spaceSlide = it; open(Page.Keyboard) })
                        }
                    }
                    Page.ArabicStyle -> ArabicLayoutPickerPage(
                        selected = arabicStyle,
                        harakatKey = arabicHarakatKey,
                        keyHints = arabicKeyHints,
                        latinDigits = arabicLatinDigits,
                        onToggleLatinDigits = { typing.arabicLatinDigits = it },
                        onToggleHarakat = { typing.arabicHarakatKey = it },
                    ) { typing.arabicStyle = it }
                    Page.KeyboardShape -> Card {
                        Toggle(stringResource(R.string.settings_shape_gestures),
                            stringResource(R.string.settings_shape_gestures_detail), shapeGestures, noteLines = 3) { typing.shapeGestures = it }
                        Rule()
                        KeyboardShape.entries.forEachIndexed { i, shape ->
                            if (i != 0) Rule()
                            Entry(stringResource(shape.label), stringResource(shape.detail),
                                value = if (shape == keyboardShape) "✓" else "",
                                action = { typing.keyboardShape = shape; open(Page.Keyboard) })
                        }
                    }
                    Page.KeyColors -> Card {
                        KeyColor.entries.forEachIndexed { i, it ->
                            if (i != 0) Rule()
                            Entry(stringResource(it.label), value = if (it == keyColor) "✓" else "", action = { typing.keyColor = it; open(Page.LabsAppearance) })
                        }
                    }
                    Page.HoldDelays -> HoldDelayPage(typing, revision, holdDelay) { open(Page.LabsTyping) }
                    Page.Holds -> Card {
                        HoldSpace.entries.forEachIndexed { i, it ->
                            if (i != 0) Rule()
                            Entry(stringResource(it.label), stringResource(it.detail),
                                value = if (it == holdSpace) "✓" else "", action = { typing.holdSpace = it; open(Page.LabsTyping) })
                        }
                    }
                    Page.Sounds -> SoundSetPage(soundSet) { speech.soundSet = it }
                    Page.HardwareShortcuts -> HardwareShortcutPage(typing, revision) { open(Page.LabsHardware) }
                    Page.Styles -> Card {
                        Style.entries.forEachIndexed { i, it ->
                            if (i != 0) Rule()
                            Entry(stringResource(it.label), value = if (it == style) "✓" else "", action = { speech.style = it; open(Page.Dictation) })
                        }
                    }
                    Page.Language, Page.Layout -> Card {
                        val layout = page == Page.Layout
                        // Layouts and dictation languages are separate lists that happen to match today.
                        val choices: List<Triple<String?, Boolean, () -> Unit>> =
                            if (layout) (listOf(null) + Spoken.available()).map { Triple(it?.label, it == selectedLayout, { typing.layout = it }) }
                            else (listOf(null) + DictationLanguage.supported).map { Triple(it?.label, it == selectedLanguage, { speech.language = it }) }
                        choices.forEachIndexed { i, (label, chosen, pick) ->
                            if (i != 0) Rule()
                            // Automatic dictates in one language it picks, never the one spoken: its entry says which, now.
                            // With Labs › Automatic listens for the language, it lists the ones it chooses among.
                            Entry(label ?: stringResource(R.string.settings_automatic),
                                if (label != null) null else if (layout) stringResource(R.string.settings_layout_automatic_detail)
                                else if (automaticChoices.size > 1) languageList
                                else languageList + " · " + stringResource(R.string.dictation_language_automatic_detail),
                                if (chosen) "✓" else "", { pick(); open(page.parent) })
                        }
                    }
                    Page.Policy, Page.Licences, Page.Licence -> {
                        val asset = when (page) { Page.Policy -> "privacy-policy.txt"; Page.Licences -> "licenses/credits.txt"; else -> "licenses/$licence" }
                        val text = remember(asset) { context.assets.open(asset).bufferedReader().use { it.readText() } }
                        SelectionContainer { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { Document(text) } }
                        // The credits name these files; each opens here.
                        if (page == Page.Licences) Card {
                            licenceFiles(context).forEachIndexed { i, file ->
                                if (i != 0) Rule()
                                Entry(file, action = { licence = file; open(Page.Licence) })
                            }
                        }
                    }
                }
            }
        }
        if (showTryKeyboard && !quickTryOpen) {
            Row(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 16.dp)
                    .shadow(6.dp, RoundedCornerShape(28.dp))
                    .clip(RoundedCornerShape(28.dp))
                    .background(colorResource(R.color.ink))
                    .clickable(role = Role.Button) { quickTryOpen = true }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Image(
                    painterResource(R.drawable.ic_keyboard),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    colorFilter = ColorFilter.tint(colorResource(R.color.page)),
                )
                Label(stringResource(R.string.keyboard_try_fab), size = 14, weight = FontWeight.SemiBold, inverted = true)
            }
        }
        if (showTryKeyboard && quickTryOpen) {
            val focusRequester = remember { FocusRequester() }
            val keyboardController = LocalSoftwareKeyboardController.current
            val focusManager = LocalFocusManager.current
            LaunchedEffect(Unit) {
                focusRequester.requestFocus()
                keyboardController?.show()
            }
            val barShape = RoundedCornerShape(16.dp)
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .shadow(8.dp, barShape)
                    .clip(barShape)
                    .background(colorResource(R.color.sheet))
                    .border(1.dp, colorResource(R.color.rule), barShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val ink = colorResource(R.color.ink)
                BasicTextField(
                    value = practice,
                    onValueChange = { practice = it },
                    maxLines = 2,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    modifier = Modifier.weight(1f).focusRequester(focusRequester).padding(vertical = 6.dp),
                    textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 15.sp),
                    cursorBrush = SolidColor(ink),
                    decorationBox = { field ->
                        Box {
                            if (practice.isEmpty()) {
                                Label(stringResource(R.string.keyboard_try_hint), muted = true, size = 14)
                            }
                            field()
                        }
                    },
                )
                if (practice.isNotEmpty()) {
                    Action(stringResource(R.string.home_clear)) { practice = "" }
                }
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(role = Role.Button) {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            quickTryOpen = false
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painterResource(R.drawable.ic_cancel),
                        contentDescription = stringResource(R.string.keyboard_try_close),
                        modifier = Modifier.size(20.dp),
                        colorFilter = ColorFilter.tint(colorResource(R.color.ink)),
                    )
                }
            }
        }
    }
}

@Composable internal fun Label(text: String, size: Int = 16, weight: FontWeight = FontWeight.Normal,
                              muted: Boolean = false, inverted: Boolean = false, lines: Int = 1, mod: Modifier = Modifier,
                              direction: TextDirection? = null) {
    BasicText(text, mod, style = TextStyle(fontFamily = inter, fontWeight = weight, fontSize = size.sp,
        lineHeight = (size + 5).sp, color = colorResource(if (inverted) R.color.page else if (muted) R.color.quiet else R.color.ink),
        textDirection = direction ?: TextDirection.Unspecified), maxLines = lines, overflow = TextOverflow.Ellipsis)
}
/** Plain text as paragraphs: hard-wrapped lines joined so they wrap to the screen, and a short first line
 * with no closing punctuation (the policy's section names) set as a heading. */
@Composable private fun Document(text: String) {
    for (block in text.trim().split(Regex("\\n\\s*\\n"))) {
        val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) continue
        val titled = lines.size > 1 && lines[0].length <= 40 && lines[0].last() !in ".,:;!?)"
        if (titled) Column { Label(lines[0], size = 15, weight = FontWeight.SemiBold); Label(reflow(lines.drop(1)), size = 14, lines = Int.MAX_VALUE) }
        else Label(reflow(lines), size = 14, lines = Int.MAX_VALUE)
    }
}
/** Joins a line to the next unless it ends a sentence or a list entry, or ends with an address. */
private fun reflow(lines: List<String>) = buildString {
    for ((i, line) in lines.withIndex()) {
        append(line)
        if (i == lines.lastIndex) break
        val ends = line.last() in ".:;!?)" || line.substringAfterLast(' ').startsWith("http")
        append(if (ends) "\n" else " ")
    }
}
@Composable internal fun Action(text: String, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center) { Label(text, weight = FontWeight.Medium, size = 15) }
}
@Composable internal fun Card(mod: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(mod.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colorResource(R.color.sheet)), content = content)
}
@Composable internal fun Rule() {
    Spacer(Modifier.fillMaxWidth().padding(start = 16.dp).height(1.dp).background(colorResource(R.color.rule)))
}
@Composable private fun RowScope.RowTitle(title: String, note: String?, noteLines: Int = 2, titleLines: Int = 1, noteDirection: TextDirection? = null) {
    Column(Modifier.weight(1f)) {
        Label(title, weight = FontWeight.Medium, lines = titleLines)
        if (note != null) Label(note, size = 13, muted = true, lines = noteLines, direction = noteDirection)
    }
}
@Composable private fun NavChevron(tint: androidx.compose.ui.graphics.Color, size: Int = 18) {
    Image(
        painterResource(R.drawable.ic_chevron_end),
        contentDescription = null,
        modifier = Modifier.size(size.dp),
        colorFilter = ColorFilter.tint(tint),
    )
}

@Composable internal fun Entry(title: String, note: String? = null, value: String = "›", action: (() -> Unit)? = null,
                               titleLines: Int = 1, noteLines: Int = 2, noteDirection: TextDirection? = null) {
    val click = if (action != null) Modifier.clickable(role = Role.Button, onClick = action) else Modifier
    val isChevron = value == "›"
    Row(Modifier.fillMaxWidth().then(click).heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        RowTitle(title, note, noteLines, titleLines, noteDirection)
        if (isChevron && action != null) NavChevron(colorResource(R.color.quiet))
        else if (value.isNotEmpty() && !isChevron) Label(value, muted = true, size = 15)
    }
}
@Composable internal fun Toggle(title: String, note: String?, on: Boolean, enabled: Boolean = true, noteLines: Int = 2,
                                titleLines: Int = 1, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = change)
        .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        RowTitle(title, note, noteLines, titleLines)
        Box(Modifier.size(38.dp, 23.dp).background(colorResource(if (on) R.color.ink else R.color.modifier), RoundedCornerShape(50))
            .padding(3.dp), contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart) {
            Spacer(Modifier.size(17.dp).background(colorResource(if (on) R.color.page else R.color.key), RoundedCornerShape(50)))
        }
    }
}

@Composable internal fun SettingsAgentHeroCard(
    state: SettingsAgentState,
    providerLabel: String,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    val accent = colorResource(R.color.agent_accent)
    val bg = colorResource(if (highlighted) R.color.agent_card_bg else R.color.sheet)
    val borderColor = colorResource(R.color.agent_card_border)
    val badgeText = when (state) {
        SettingsAgentState.Ready -> stringResource(R.string.ai_settings_agent_pill_ready)
        SettingsAgentState.AiSwitchesOff -> stringResource(R.string.ai_settings_agent_pill_enable)
        SettingsAgentState.MissingUrl,
        SettingsAgentState.MissingKey,
        SettingsAgentState.MissingModel -> stringResource(R.string.ai_settings_agent_pill_setup)
    }
    val subtitle = when (state) {
        SettingsAgentState.Ready -> stringResource(R.string.ai_settings_agent_hero_ready, providerLabel)
        SettingsAgentState.AiSwitchesOff -> stringResource(R.string.ai_settings_agent_hero_switches_off)
        SettingsAgentState.MissingUrl -> stringResource(R.string.ai_settings_agent_hero_missing_url)
        SettingsAgentState.MissingKey -> stringResource(R.string.ai_settings_agent_hero_missing_key)
        SettingsAgentState.MissingModel -> stringResource(R.string.ai_settings_agent_hero_missing_model)
    }
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .then(if (highlighted) Modifier.border(1.dp, borderColor, RoundedCornerShape(16.dp)) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (highlighted) accent else colorResource(R.color.ink)),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painterResource(R.drawable.ic_sparkles),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                colorFilter = ColorFilter.tint(colorResource(R.color.page)),
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Label(
                    stringResource(R.string.ai_settings_agent_title),
                    weight = FontWeight.SemiBold,
                    size = 16,
                    lines = 1,
                    mod = Modifier.weight(1f),
                )
                Box(
                    Modifier.clip(RoundedCornerShape(8.dp))
                        .background(if (highlighted) accent.copy(alpha = 0.16f) else colorResource(R.color.modifier))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    BasicText(
                        badgeText,
                        style = TextStyle(
                            fontFamily = inter,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            color = if (highlighted) accent else colorResource(R.color.ink),
                        ),
                        maxLines = 1,
                    )
                }
            }
            Label(subtitle, size = 13, muted = true, lines = 2)
        }
        NavChevron(colorResource(R.color.quiet))
    }
}

/** The Test keyboard… field: Keyboard's practice field, or Home's with Labs › Keyboard › Test keyboard on Home. */
@Composable
private fun PracticeCard(practice: String, mod: Modifier = Modifier, change: (String) -> Unit) {
    val ink = colorResource(R.color.ink)
    Card(mod) {
        BasicTextField(value = practice, onValueChange = change, maxLines = 4,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 16.sp),
            cursorBrush = SolidColor(ink), decorationBox = { field ->
                Box { if (practice.isEmpty()) Label(stringResource(R.string.settings_test_keyboard), muted = true); field() }
            })
    }
}
