package ly.anoma.hex.keyboard

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.provider.UserDictionary
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import android.inputmethodservice.InputMethodService
import android.util.Size
import android.util.TypedValue
import android.view.KeyEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowInsetsController
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InlineSuggestionsRequest
import android.view.inputmethod.InlineSuggestionsResponse
import android.view.inputmethod.InputMethodManager
import android.view.inputmethod.InputMethodSubtype
import android.widget.inline.InlinePresentationSpec
import androidx.autofill.inline.UiVersions
import androidx.autofill.inline.common.TextViewStyle
import androidx.autofill.inline.common.ViewStyle
import androidx.autofill.inline.v1.InlineSuggestionUi
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import kotlin.math.roundToInt
import ly.anoma.hex.BuildConfig
import ly.anoma.hex.MainActivity
import ly.anoma.hex.R
import ly.anoma.hex.diagnostics.Diagnostics
import ly.anoma.hex.speech.LOW_MEMORY_NOTE
import ly.anoma.hex.speech.MIC_MUTED_NOTE
import ly.anoma.hex.speech.LocalSpeech
import ly.anoma.hex.speech.AiCallResult
import ly.anoma.hex.speech.AiErrorKind
import ly.anoma.hex.speech.AiExamplesFile
import ly.anoma.hex.speech.AiPreferences
import ly.anoma.hex.speech.AiTool
import ly.anoma.hex.speech.AiToolCatalog
import ly.anoma.hex.speech.AiToolSource
import ly.anoma.hex.speech.DictationFixStore
import ly.anoma.hex.speech.DictationLanguage
import ly.anoma.hex.speech.DictationPlace
import ly.anoma.hex.speech.MicCapture
import ly.anoma.hex.speech.Signature
import ly.anoma.hex.speech.SpeechPhase
import ly.anoma.hex.speech.SpeechOptions
import ly.anoma.hex.speech.SpeechModel
import ly.anoma.hex.speech.SpeechPreferences
import ly.anoma.hex.speech.Spoken
import ly.anoma.hex.speech.keepAwake
import ly.anoma.hex.speech.swipeUnreadableIn
import ly.anoma.hex.speech.typingLayout
import ly.anoma.hex.typing.AdaptiveTouchStore
import ly.anoma.hex.typing.ArabicLearnedStore
import ly.anoma.hex.typing.ArabicPredictor
import ly.anoma.hex.typing.FastTaps
import ly.anoma.hex.typing.ImportedWords
import ly.anoma.hex.typing.PersonalDictionary
import ly.anoma.hex.typing.PersonalWords
import ly.anoma.hex.typing.TextShortcuts
import ly.anoma.hex.typing.SpatialDecoder
import ly.anoma.hex.typing.TypingModel
import ly.anoma.hex.typing.TypingPreferences
import ly.anoma.hex.updates.Updates

/** The input method: the editor's lifecycle, the views and dictation. Typing lives in [KeyboardEngine]. */
/** Dictation's notes arrive from MicCapture as English sentences: the ones a person sees, in the phone's
 * language (one not listed here shows as it is). */
internal fun Context.speechNote(note: String?) = when (note) {
    "Allow the microphone in Hex" -> getString(R.string.keyboard_hint_microphone)
    "Microphone unavailable. Try again." -> getString(R.string.keyboard_note_microphone)
    "Couldn’t transcribe. Try again." -> getString(R.string.keyboard_note_transcribe)
    "No speech heard" -> getString(R.string.keyboard_note_no_speech)
    MIC_MUTED_NOTE -> getString(R.string.keyboard_note_mic_muted)
    "Speech model unavailable" -> getString(R.string.keyboard_note_model)
    "Stopped at 1 minute" -> getString(R.string.keyboard_note_minute)
    LOW_MEMORY_NOTE -> getString(R.string.keyboard_note_low_memory)
    else -> note
}

/** Whether AI post-processing may run in the current field: never in password fields or fields that ask not to
 * be learned from (incognito / noLearning, [engine.learnsTyping] false). */
internal fun allowAiForField(secure: Boolean, learnsTyping: Boolean): Boolean = ly.anoma.hex.speech.aiAllowed(secure, learnsTyping)

/** Builds the Arabic predictor from the loaded dictionary plus every learned store, including explicit
 * learned display spellings ([ArabicLearnedStore.Data.displays]). */
internal fun buildArabicPredictor(
    base: List<Pair<String, Int>>,
    phrases: List<List<String>>,
    dialects: List<String>,
    imported: List<String>,
    personal: List<String>,
    learned: ArabicLearnedStore.Data,
): ArabicPredictor = ArabicPredictor(
    base, phrases, dialects, imported, personal, learned.words, learned.bigrams,
    learnedDisplays = learned.displays,
)


class HexKeyboard : InputMethodService() {
    private var bankLastPackage: String? = null
    private var bankLastAttemptAt = 0L
    private var imeObserverRegistered = false
    private val imeDefaultObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            if (BankSwitch.isHexDefault(this@HexKeyboard)) {
                BankSwitch.cancelReturnNotification(this@HexKeyboard)
                syncShizukuGuard()
            }
        }
    }
    private var view: KeyboardView? = null
    /** Labs › Keyboard › Voice-only mode's bar, in place of the keyboard while the voice subtype is current. */
    private var bar: VoiceBarView? = null
    /** The subtype the system last announced; a fresh bind may announce none, so [subtypeMode] asks the manager. */
    private var currentSubtype: InputMethodSubtype? = null
    /** The bar asked to go back for this dictation: its note won't ask again, and only ✕ forces a retry. */
    private var left = false
    /** Posted after a failed dictation's note, so the note is read before the keyboard comes back. */
    private val pendingLeave = Runnable { leaveVoiceOnly() }
    /** The current subtype's mode, "voice" for Labs › Keyboard › Voice-only mode's subtype. */
    private fun subtypeMode(): String? {
        val manager = getSystemService(InputMethodManager::class.java).currentInputMethodSubtype
        if (manager != null) currentSubtype = manager
        return (manager ?: currentSubtype)?.mode
    }
    /** The bar's mode, asked only while the lab is on: with it off the system query never runs. */
    private fun voiceOnly(subtype: InputMethodSubtype? = null) =
        feedback.voiceOnly && VoiceOnly.shows(true, subtype?.mode ?: subtypeMode())
    /** Labs › Keyboard › Voice bar from the Hex menu: the menu's Voice only collapsed the keys for this showing. */
    private var collapsed = false
    /** What the input view should be: null for the keys, false for the voice subtype's bar, true for the collapsed bar.
     * The voice subtype's bar wins, and a password field always gets its keys. */
    private fun barKind(subtype: InputMethodSubtype? = null): Boolean? = when {
        voiceOnly(subtype) -> false
        VoiceOnly.collapses(feedback.voiceBarFromMenu, collapsed, engine.secure) -> true
        else -> null
    }
    /** Whether a new showing starts as the collapsed bar (Labs › Keyboard › Open as the voice bar). */
    private fun opensCollapsed() = VoiceOnly.opensCollapsed(feedback.voiceBarFromMenu, feedback.voiceBarFirst)
    private lateinit var capture: MicCapture
    /** The field dictations are spoken in, so a text only ever goes back into its own. */
    private val field = DictationField()
    internal val preferences by lazy { SpeechPreferences(this) }
    /** Labs › Learn from my fixes: the word pairs, their counts and when each was last made, and the
     * tracker's reports. */
    private val fixes by lazy { DictationFixStore(this) }
    internal val aiPrefs by lazy { AiPreferences(this) }
    /** In-memory readiness for the writing assistant: updated ONLY on "ai" preference changes / onCreate,
     * never calling Keystore decrypt on the IME main thread or inside StripView.update(). */
    @Volatile internal var assistantReady = false
        private set
    @Volatile private var autoCheckEnabled = false
    private var pendingAutoCheck: PendingAutoCheck? = null
    private var autoCheckLastCore: String? = null
    private var autoCheckDismissedCore: String? = null
    private var autoCheckLastAt: Long? = null
    private val autoCheckRun = Runnable { runAutoCheck() }
    private data class PendingAutoCheck(val field: Int, val slice: LineSlice, val suggestion: String)
    private val assistantController by lazy { AssistantController() }
    internal val currentFieldNumber get() = field.current
    internal var nextEnglish: Boolean? = null
    /** Temporary session Incognito mode (toggled from the Services Hub): pauses learning, clipboard saving,
     * screenshots, AppProfiles and all AI requests until turned off or app closes. */
    internal var incognitoMode: Boolean = false
        private set
    /** The options the dictation in flight started with: its language decides mid-sentence case. */
    internal val feedback by lazy { TypingPreferences(this) }
    /** The layout the keys draw: the pinned one, unless it is a Labs layout (العربية, 한국어) whose switch is off
     * (it stays pinned, so turning the lab back on restores it), else the dictation language's own, else English's. */
    internal val layoutLanguage get() = feedback.pinnedLayout ?: preferences.spoken.layout ?: Spoken.English
    /** Toggles the keyboard layout between Arabic and English (space bar slide or globe key).
     * When dictation language is Automatic (null), leaves it Automatic so dictation follows the new
     * layout and keeps Automatic-listens-for-the-language active; when a dictation language is pinned,
     * updates it too. Safe in password fields (never reads field text). */
    internal fun switchTypingLanguage(): Spoken {
        val target = nextTypingLanguage(layoutLanguage)
        feedback.layout = target
        if (preferences.language != null) {
            preferences.language = DictationLanguage.matching(target.code)
        }
        if (IncognitoRules.allowsAppProfiles(feedback.appProfiles, incognitoMode) &&
            AppProfileRules.shouldTrack(fieldPackage, packageName, feedback.bankSwitchApps,
                engine.secure, engine.learnsTyping)) {
            words.execute { AppProfiles.saveLanguage(applicationContext, fieldPackage, target.layoutCode) }
        }
        nextEnglish = null
        engine.configureTyping()
        view?.refreshSpace()
        view?.showLanguagePill(target.label)
        return target
    }
    /** The keys' typing model, or none when the layout is only English's stand-in for a dictation language
     * without one: English keys and accents, but no English next words or autocorrections for its text. A pinned
     * العربية or 한국어 reads like Русский: no model of its own, and nothing English in its place. */
    internal val typingLanguage get() = typingLayout(feedback.pinnedLayout, preferences.spoken)?.layoutCode
    // Android's personal dictionary is read off the main thread, and again whenever it changes.
    private val words = ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, LinkedBlockingQueue(),
        { Thread(it, "Hex personal words") }, ThreadPoolExecutor.DiscardPolicy())
    private val dictionaryChanged = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            engine.personalWordsChanged()
            reloadArabicEngine()
            // Labs › Keyboard › Learn new words: once the dictionary is read back (the reloads above run first on the
            // same thread), what it holds decides; a word removed in Android's settings can be learned again.
            words.execute { added.clear() }
        }
    }
    @Volatile private var arabicEngine: ArabicPredictor? = null
    @Volatile private var arabicShortcuts: TextShortcuts = TextShortcuts(emptyMap())
    private var arabicEngineGen = 0
    private fun reloadArabicEngine() {
        val gen = ++arabicEngineGen
        val useImported = feedback.importedWords
        words.execute {
            val shortcuts = TextShortcuts.readForLanguage(contentResolver, "ar")
            val loaded = runCatching {
                val imported = if (useImported) ImportedWords.read(this) else emptyList()
                val base = ArabicPredictor.parseDict(assets.open("arabic/dict_ar.txt").bufferedReader().use { it.readText() })
                val phrases = ArabicPredictor.parsePhrases(assets.open("arabic/phrases_ar.txt").bufferedReader().use { it.readText() })
                val dialects = listOf("dialect_common.txt", "dialect_gulf.txt", "dialect_egypt.txt", "dialect_iraq.txt", "dialect_levant.txt")
                    .flatMap { name ->
                        runCatching { ArabicPredictor.parseDialectWords(assets.open("arabic/$name").bufferedReader().use { it.readText() }) }
                            .getOrDefault(emptyList())
                    }
                val learned = ArabicLearnedStore.read(this)
                val personal = ArabicPredictor.readUserDictionaryArabic(contentResolver)
                buildArabicPredictor(base, phrases, dialects, imported, personal, learned)
            }.getOrNull()
            main.post {
                if (gen == arabicEngineGen) {
                    arabicEngine = loaded
                    arabicShortcuts = shortcuts
                    engine.predictiveTextChanged()
                }
            }
        }
    }
    internal val engine by lazy {
        KeyboardEngine(InputConnectionTarget(this), feedback, { layoutLanguage }, { typingLanguage },
            { SpatialDecoder(TypingModel.sharedAsset(assets, it)) },
            readPersonal = { PersonalWords.read(contentResolver, it, if (feedback.importedWords) ImportedWords.read(this) else emptyList()) },
            background = words,
            emoji = EmojiWords(assets, words),
            learned = { if (preferences.learnFixes) fixes.record(it) },
            adaptiveTouch = { if (feedback.adaptiveTouch) AdaptiveTouchStore.get(this) else null },
            fastTaps = { if (feedback.fastTaps) FastTaps(feedback.fastTapsGain) { feedback.fastTapsGain = it } else null },
            swipeUnavailable = ::swipeUnavailable,
            learnWord = ::learnWord,
            arabicPredictor = { arabicEngine },
            learnArabic = { w, prev -> ArabicLearnedStore.record(this, w, prev) },
            arabicShortcuts = { arabicShortcuts })
    }
    /** Labs › Keyboard › Emoji search's index, read the first time a search opens. */
    internal val emojiSearchIndex by lazy { EmojiSearchIndex(assets, words) }
    private val typingChanged = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == TypingPreferences.SUGGEST_SWEAR_WORDS) engine.swearWordsChanged()
        if (key == TypingPreferences.KEY_COLORS || key == TypingPreferences.KEY_COLOR ||
            key == TypingPreferences.KEY_CORNER_STYLE || key == TypingPreferences.KEY_SHADOW ||
            key == TypingPreferences.KEYBOARD_FONT || key == TypingPreferences.KEY_TEXT_SCALE ||
            key == TypingPreferences.KEYBOARD_BOTTOM_SPACE) recolor()
        if (key == TypingPreferences.IDLE_BAR_MODE) { engine.predictiveTextChanged(); view?.toolsChanged() }
        if (key == TypingPreferences.NUMBER_ROW) engine.numberRowChanged()
        if (key == TypingPreferences.SWIFTKEY_LAYOUT) engine.swiftKeyLayoutChanged()
        if (key == TypingPreferences.COMPACT_GERMAN) engine.compactGermanChanged()
        if (key == TypingPreferences.HUNGARIAN_QWERTY) engine.hungarianQwertyChanged()
        if (key == TypingPreferences.ARABIC_STYLE || key == TypingPreferences.ARABIC_KEY_HINTS ||
            key == TypingPreferences.ARABIC_HARAKAT_KEY || key == TypingPreferences.ARABIC_LATIN_DIGITS) engine.arabicStyleChanged()
        if (key == TypingPreferences.LETTER_SYMBOLS) engine.configureTyping(keepWord = true)
        if (key == TypingPreferences.KEYBOARD_SHAPE) view?.setKeyboardShape(feedback.keyboardShape, animate = true)
        // Labs › Keyboard › Arabic layout: turning it on or off draws العربية's keys, or the layout it falls back to.
        if (key == TypingPreferences.ARABIC_LAYOUT || key == TypingPreferences.KOREAN_LAYOUT) engine.configureTyping()
        if (key == TypingPreferences.LOCAL_CURRENCY) engine.localCurrencyChanged()
        if (key == TypingPreferences.EMOJI_SUGGESTIONS) engine.emojiSuggestionsChanged()
        if (key == TypingPreferences.KEYBOARD_TOOLS) { engine.keyboardToolsChanged(); watchClipboard(); refreshLiveClip() }
        if (key == TypingPreferences.TOOLS_BETWEEN_WORDS) engine.keyboardToolsChanged()
        if (key == TypingPreferences.VOICE_ONLY) modeChanged()
        if (key == TypingPreferences.VOICE_BAR_FROM_MENU || key == TypingPreferences.VOICE_BAR_FIRST) {
            collapsed = opensCollapsed(); modeChanged(keepDictation = true)
        }
        if (key == TypingPreferences.PASSWORD_MANAGER_SUGGESTIONS) clearInline()
        if (key == TypingPreferences.HEIGHT || key == TypingPreferences.CUSTOM_HEIGHT ||
            key == TypingPreferences.CUSTOM_HEIGHT_PERCENT) resize()
        if (key == TypingPreferences.ADAPTIVE_TOUCH) engine.adaptiveTouchChanged()
        if (key == TypingPreferences.FAST_TAPS) engine.fastTapsChanged()
        if (key == TypingPreferences.FAST_TAPS_GAIN) engine.fastTapsGainChanged(feedback.fastTapsGain)
        if (key == TypingPreferences.LETTER_SPACES) engine.letterSpacesChanged()
        if (key == TypingPreferences.SHIFTED_WORDS) engine.shiftedWordsChanged()
        if (key == TypingPreferences.HEX_KEY_LEFT) view?.hexKeySideChanged()
        if (key == TypingPreferences.USE_IMPORTED_WORDS || key == TypingPreferences.IMPORTED_WORDS) {
            engine.personalWordsChanged()
            reloadArabicEngine()
        }
        if (key == TypingPreferences.CLIPBOARD_HISTORY) clipKeeper.sync()
        if (key == TypingPreferences.CLIPBOARD_RETENTION || key == TypingPreferences.CLIPBOARD_IMAGES) {
            expireClips()
            refreshLiveClip()
            view?.toolsChanged()
        }
        if (key == TypingPreferences.OFFER_COPIED) {
            watchClipboard(); refreshLiveClip(); view?.toolsChanged()
        }
        if (key == TypingPreferences.CLIPBOARD_HISTORY || key == TypingPreferences.CLIPBOARD_KEYS ||
            key == TypingPreferences.OTP_FROM_CLIPBOARD) view?.toolsChanged()
        if (key == TypingPreferences.GLOBE_KEY) engine.configureTyping(keepWord = true)
        if (key == TypingPreferences.HOLD_SPACE) view?.refreshSpace()
        if (key == TypingPreferences.PREDICTIVE_TEXT) engine.predictiveTextChanged()
        if (key == TypingPreferences.INLINE_CALCULATOR) {
            if (!feedback.inlineCalculator) engine.dismissCalcResult() else engine.evaluateCalc()
        }
        if (key == TypingPreferences.SMART_PASTE_CLEAN_LINKS) view?.toolsChanged()
        if (key == TypingPreferences.ARABIC_LEARN_WORDS) reloadArabicEngine()
        if (key == TypingPreferences.BANK_SHIZUKU_RETURN || key == TypingPreferences.BANK_SWITCH_APPS ||
            key == TypingPreferences.BANK_TARGET_IME) {
            syncShizukuGuard()
        }
        if (key == TypingPreferences.SELECTION_TOOLS || key == TypingPreferences.QUICK_BAR_KEYS ||
            key == TypingPreferences.SERVICES_HUB_ORDER) view?.toolsChanged()
        if (key == TypingPreferences.TRANSLATE_LONG_PRESS_ENTER || key == TypingPreferences.TRANSLATE_TARGET)
            view?.refreshSpace()
    }
    private val aiChanged = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> refreshAssistantReady() }
    private fun refreshAssistantReady() {
        // Fast check on main thread never decrypts Keystore: when assistant is off, key missing, or model blank,
        // readiness turns false immediately; otherwise verify Keystore readability on the background executor.
        autoCheckEnabled = aiPrefs.autoCheck
        if (!autoCheckEnabled) cancelAutoCheck(clearHistory = false)
        if (!aiPrefs.isAssistantConfiguredFast) {
            assistantReady = false
            cancelAutoCheck(clearHistory = false)
            main.post { view?.toolsChanged(); view?.refreshSpace() }
            return
        }
        val gen = ++assistantReadyGen
        words.execute {
            val ok = aiPrefs.assistantOptions() != null
            main.post {
                if (gen == assistantReadyGen) {
                    assistantReady = ok
                    if (!ok) cancelAutoCheck(clearHistory = false)
                    view?.toolsChanged()
                    view?.refreshSpace()
                }
            }
        }
    }
    private var assistantReadyGen = 0
    internal fun assistantUiChanged() {
        view?.toolsChanged()
        updateBackCallback()
    }
    internal fun cancelAssistant() {
        assistantController.cancel()
    }
    internal fun clearAutoCheckOffer() {
        if (pendingAutoCheck != null) {
            pendingAutoCheck = null
            view?.autoCheck(null)
        }
    }
    private fun cancelAutoCheck(clearHistory: Boolean) {
        main.removeCallbacks(autoCheckRun)
        assistantController.cancelAutoCheck()
        clearAutoCheckOffer()
        if (clearHistory) {
            autoCheckLastCore = null
            autoCheckDismissedCore = null
        }
    }
    private fun scheduleAutoCheckOnSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int) {
        // Zero InputConnection calls here: memory flags only to debounce and avoid IPC during typing.
        val moved = oldSelStart != newSelStart || oldSelEnd != newSelEnd || newSelStart != newSelEnd || newSelStart < 0
        if (pendingAutoCheck != null && moved) clearAutoCheckOffer()
        if (pendingAutoCheck != null && !moved) return
        main.removeCallbacks(autoCheckRun)
        assistantController.cancelAutoCheck()
        if (!assistantReady || !autoCheckEnabled) return
        if (!viewing || bar != null || capture.phase != SpeechPhase.Idle || engine.secure || !engine.learnsTyping ||
            engine.keyEventEditor || newSelStart != newSelEnd ||
            view?.let { it.compact || it.assistantOpen || it.assistantRequestOpen } == true) return
        main.postDelayed(autoCheckRun, AutoCheckRules.IDLE_DELAY_MS)
    }
    private fun autoCheckGuardsOk(): Boolean =
        assistantReady && autoCheckEnabled && viewing && bar == null && capture.phase == SpeechPhase.Idle &&
            !engine.secure && engine.learnsTyping && !engine.keyEventEditor &&
            view?.let { !it.compact && !it.assistantOpen && !it.assistantRequestOpen } == true

    private fun runAutoCheck() {
        if (!autoCheckGuardsOk() || engine.hasSelection) return
        val ic = currentInputConnection ?: return
        if (!runCatching { ic.getSelectedText(0) }.getOrNull().isNullOrEmpty()) return
        val before = runCatching { ic.getTextBeforeCursor(AutoCheckRules.MAX_LINE_CHARS + 1, 0)?.toString() }.getOrNull() ?: return
        val afterFirst = runCatching { ic.getTextAfterCursor(1, 0)?.firstOrNull() }.getOrNull()
        val slice = AutoCheckRules.extractEndLine(before, afterFirst) ?: return
        val now = System.nanoTime() / 1_000_000L
        if (!AutoCheckRules.shouldCheck(slice.core, autoCheckLastCore, autoCheckDismissedCore, autoCheckLastAt, now)) return
        val tool = AiToolCatalog.byId("fix", aiPrefs.tools) ?: return
        autoCheckLastAt = now
        autoCheckLastCore = slice.core
        val expectedField = field.current
        val config = aiPrefs.tools
        val about = aiPrefs.about
        val learn = aiPrefs.learn
        assistantController.runAutoCheck(
            tool = tool,
            input = slice.core,
            keyboardLanguage = layoutLanguage.code,
            optionsProvider = { aiPrefs.assistantOptions() },
            about = about,
            examplesProvider = { if (tool.learnStyle && learn) AiExamplesFile.forTool(applicationContext, tool) else emptyList() },
            config = config,
            retryBusy = false,
            readTimeoutMs = AutoCheckRules.READ_TIMEOUT_MS,
        ) { result ->
            if (result !is AiCallResult.Success) return@runAutoCheck
            recordAssistantUsage(result.tokensIn, result.tokensOut)
            if (!autoCheckGuardsOk() || engine.hasSelection || field.current != expectedField) return@runAutoCheck
            if (!AutoCheckRules.isMeaningfulChange(slice.core, result.text)) return@runAutoCheck
            val curIc = currentInputConnection ?: return@runAutoCheck
            if (!runCatching { curIc.getSelectedText(0) }.getOrNull().isNullOrEmpty()) return@runAutoCheck
            val curBefore = runCatching { curIc.getTextBeforeCursor(slice.raw.length + 1, 0)?.toString() }.getOrNull()
            val curAfter = runCatching { curIc.getTextAfterCursor(1, 0)?.firstOrNull() }.getOrNull()
            if (!AutoCheckRules.matchesAtEnd(curBefore, curAfter, slice.raw)) return@runAutoCheck
            val suggestion = result.text.trim()
            pendingAutoCheck = PendingAutoCheck(expectedField, slice, suggestion)
            view?.autoCheck(suggestion)
        }
    }
    internal fun applyAutoCheck() {
        val offer = pendingAutoCheck ?: return
        clearAutoCheckOffer()
        if (engine.secure || !engine.learnsTyping || engine.hasSelection || field.current != offer.field) return
        val ic = currentInputConnection ?: return
        val applied = runCatching {
            ic.beginBatchEdit()
            try {
                ic.finishComposingText()
                if (!ic.getSelectedText(0).isNullOrEmpty()) return@runCatching false
                val curBefore = ic.getTextBeforeCursor(offer.slice.raw.length + 1, 0)?.toString()
                val curAfter = ic.getTextAfterCursor(1, 0)?.firstOrNull()
                if (!AutoCheckRules.matchesAtEnd(curBefore, curAfter, offer.slice.raw)) return@runCatching false
                val replacement = AutoCheckRules.replacement(offer.slice, offer.suggestion)
                ic.deleteSurroundingText(offer.slice.raw.length, 0) == true && ic.commitText(replacement, 1) == true
            } finally {
                ic.endBatchEdit()
            }
        }.getOrDefault(false)
        if (!applied) return
        autoCheckLastCore = offer.suggestion
        engine.pasted()
        AiToolCatalog.byId("fix", aiPrefs.tools)?.let { recordAssistantExample(it, offer.slice.core, offer.suggestion) }
    }
    internal fun dismissAutoCheck() {
        val offer = pendingAutoCheck ?: return
        autoCheckDismissedCore = offer.slice.core
        clearAutoCheckOffer()
    }
    internal fun openAssistant() {
        if (!assistantReady || engine.secure || !engine.learnsTyping) return
        cancelAutoCheck(clearHistory = false)
        view?.openAssistant()
        assistantController.warm { aiPrefs.assistantOptions() }
    }
    internal fun readAssistantField(): FieldSnapshot {
        val ic = currentInputConnection
        if (ic == null) return FieldSnapshot(FieldReadMode.Unavailable, "", "", truncated = false, canReplace = false)
        return AssistantText.readField(
            secure = engine.secure,
            learnsTyping = engine.learnsTyping,
            keyEventEditor = engine.keyEventEditor,
            selectedText = runCatching { ic.getSelectedText(0) }.getOrNull(),
            extractedText = { runCatching { ic.getExtractedText(ExtractedTextRequest(), 0)?.text }.getOrNull() },
            beforeCursor = { n -> runCatching { ic.getTextBeforeCursor(n, 0) }.getOrNull() },
            afterCursor = { n -> runCatching { ic.getTextAfterCursor(n, 0) }.getOrNull() },
        )
    }
    internal fun readAssistantClipboard(): String? {
        if (engine.secure || !engine.learnsTyping) return null
        val desc = runCatching { clipboard?.primaryClipDescription }.getOrNull()
        val isText = desc?.hasMimeType("text/*") == true
        val extras = desc?.extras
        val sensitive = ClipboardRules.sensitive { extras?.getBoolean(it) == true }
        val clip = if (isText && !sensitive) runCatching { clipboard?.primaryClip }.getOrNull() else null
        val primaryText = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text
        return AssistantText.resolveClipboardText(
            primaryText = primaryText,
            primaryIsText = isText,
            primarySensitive = sensitive,
            historyEnabled = feedback.clipboardHistory,
            historyItems = { ClipboardHistory.items(this) },
            secureField = engine.secure,
            noLearning = !engine.learnsTyping,
        )
    }
    internal fun runAssistantTool(tool: AiTool, input: String, onResult: (AiCallResult) -> Unit) {
        val config = aiPrefs.tools
        val about = aiPrefs.about
        val learn = aiPrefs.learn
        assistantController.run(
            tool = tool,
            input = input,
            keyboardLanguage = layoutLanguage.code,
            optionsProvider = { aiPrefs.assistantOptions() },
            about = about,
            examplesProvider = { if (tool.learnStyle && learn) AiExamplesFile.forTool(applicationContext, tool) else emptyList() },
            config = config,
            translationTarget = feedback.translateTarget,
            onResult = onResult,
        )
    }
    internal fun triggerEnterTranslate() {
        if (!EnterTranslateRules.isAvailable(
                enabled = feedback.translateLongPressEnter,
                assistantReady = assistantReady,
                secure = engine.secure,
                learnsTyping = engine.learnsTyping,
                keyEventEditor = engine.keyEventEditor,
                queryActive = engine.isQueryActive,
            )
        ) return
        cancelAutoCheck(clearHistory = false)
        view?.openAssistantWithTool("translate")
        assistantController.warm { aiPrefs.assistantOptions() }
    }
    internal fun recordAssistantUsage(tokensIn: Long, tokensOut: Long) {
        aiPrefs.recordUsage(tokensIn, tokensOut)
    }
    internal fun applyAssistantResult(
        tool: AiTool,
        snapshot: FieldSnapshot?,
        sentInput: String,
        result: String,
        expectedField: Int,
    ): ApplyOutcome {
        val ic = currentInputConnection ?: return ApplyOutcome.Unavailable
        if (engine.secure || !engine.learnsTyping || field.current != expectedField) return ApplyOutcome.Unavailable
        if (!tool.replacesField) {
            val committed = runCatching {
                ic.beginBatchEdit()
                try {
                    ic.finishComposingText()
                    ic.commitText(result, 1) == true
                } finally {
                    ic.endBatchEdit()
                }
            }.getOrDefault(false)
            if (!committed) return ApplyOutcome.Unavailable
            engine.pasted()
            recordAssistantExample(tool, sentInput, result)
            return ApplyOutcome.Applied
        }
        val snap = snapshot?.takeIf { it.canReplace } ?: return ApplyOutcome.Unavailable
        val outcome = runCatching {
            ic.beginBatchEdit()
            try {
                ic.finishComposingText()
                val same = AssistantText.verifyMatch(
                    snap,
                    selectedNow = runCatching { ic.getSelectedText(0) }.getOrNull(),
                    extractedNow = { runCatching { ic.getExtractedText(ExtractedTextRequest(), 0)?.text }.getOrNull() },
                    beforeNow = { n -> runCatching { ic.getTextBeforeCursor(n, 0) }.getOrNull() },
                    afterNow = { n -> runCatching { ic.getTextAfterCursor(n, 0) }.getOrNull() },
                )
                if (!same) ApplyOutcome.Changed
                else {
                    val replaced = when (snap.mode) {
                        FieldReadMode.Selection -> ic.commitText(result, 1) == true
                        FieldReadMode.Extracted ->
                            ic.setSelection(0, snap.sentInput.length) == true && ic.commitText(result, 1) == true
                        FieldReadMode.Surrounding ->
                            ic.deleteSurroundingText(snap.beforeLen, snap.afterLen) == true && ic.commitText(result, 1) == true
                        FieldReadMode.Unavailable -> false
                    }
                    if (replaced) ApplyOutcome.Applied else ApplyOutcome.Unavailable
                }
            } finally {
                ic.endBatchEdit()
            }
        }.getOrDefault(ApplyOutcome.Unavailable)
        if (outcome == ApplyOutcome.Applied) {
            engine.pasted()
            recordAssistantExample(tool, sentInput, result)
        }
        return outcome
    }
    private fun recordAssistantExample(tool: AiTool, input: String, output: String) {
        if (!aiPrefs.learn || !tool.learnStyle || engine.secure || !engine.learnsTyping) return
        words.execute { AiExamplesFile.add(applicationContext, tool, input, output) }
    }
    internal fun copyAssistantResult(text: String) {
        if (engine.secure || !engine.learnsTyping) return
        val clip = hexClip(getString(R.string.app_name), text)
        clipboard?.setPrimaryClip(clip)
    }
    // The strip's Paste tool comes and goes with the clipboard (Labs › Keyboard › Keyboard tools): the
    // listener exists only while the lab is on and the input view is shown.
    private val clipboard by lazy { getSystemService(ClipboardManager::class.java) }
    @Volatile private var hasClip = false
    private val clipboardChanged = ClipboardManager.OnPrimaryClipChangedListener {
        hasClip = clipboard?.hasPrimaryClip() == true
        refreshLiveClip()
        engine.clipboardChanged()
    }
    private var viewing = false
    private var watchingClipboard = false
    /** Labs › Keyboard › Hardware keyboard: the view built is the strip without keys (or would be if it were built). */
    private var compactShown = false
    /** The keys Hex took in [onKeyDown], so their lift goes with them. */
    private val taken = HashSet<Int>()
    // Labs › Keyboard › Hardware keyboard: the dictation shortcut's Space is down, so its repeats are swallowed even
    // once the modifier is let go first, and whether this press started a dictation that its release finishes (Hold
    // the shortcut to talk).
    private var shortcutDown = false
    private var shortcutHolds = false
    // Direct clipboard suggestion pill above the keyboard (text or image thumbnail), independent of Clipboard history.
    @Volatile private var liveClip: LiveClip? = null
    @Volatile private var liveDismissedAt = 0L
    private val liveImage = LiveImageSlot<Uri, Bitmap>()
    private fun clearLiveClipState() {
        liveClip = null
        liveImage.clear()
    }
    private fun watchClipboard() {
        val watch = viewing && (feedback.keyboardTools || feedback.offerCopied) && bar == null
        if (watch == watchingClipboard) return
        watchingClipboard = watch
        if (watch) {
            hasClip = clipboard?.hasPrimaryClip() == true
            clipboard?.addPrimaryClipChangedListener(clipboardChanged)
            refreshLiveClip()
        } else {
            clipboard?.removePrimaryClipChangedListener(clipboardChanged)
            clearLiveClipState()
        }
    }
    internal fun refreshLiveClip() {
        if (!feedback.offerCopied || engine.secure || !engine.learnsTyping) {
            clearLiveClipState()
            return
        }
        val desc = runCatching { clipboard?.primaryClipDescription }.getOrNull()
        if (desc == null) {
            clearLiveClipState()
            return
        }
        val now = System.currentTimeMillis()
        val at = desc.timestamp
        if (!LiveClipRules.isFresh(at, now, liveDismissedAt)) {
            clearLiveClipState()
            return
        }
        val extras = desc.extras
        val sensitive = ClipboardRules.sensitive { extras?.getBoolean(it) == true }
        val own = ClipboardRules.own { extras?.getBoolean(it) == true }
        if (sensitive || own) {
            clearLiveClipState()
            return
        }
        val mimes = List(desc.mimeTypeCount) { desc.getMimeType(it) }
        val clip = runCatching { clipboard?.primaryClip }.getOrNull()
        val item = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)
        val uri = item?.uri?.takeIf { it.scheme == "content" }
        val resolverMime = if (feedback.clipboardImages) uri?.let { runCatching { contentResolver.getType(it) }.getOrNull() } else null
        val text = item?.text?.toString()
        when (val kind = LiveClipRules.classifyClip(mimes, text, uri != null, sensitive, own, engine.secure, !engine.learnsTyping, resolverMime)) {
            is ClipKind.Image -> {
                val imgUri = uri ?: run { clearLiveClipState(); return }
                val selection = liveImage.select(imgUri, at)
                liveClip = LiveClip.Image(imgUri, kind.mimeType, at, selection.localPath)
                if (selection.needsDecode) {
                    val appContext = applicationContext
                    val canCache = feedback.clipboardHistory && feedback.clipboardImages
                    val clipGen = if (canCache) ClipboardHistory.generation() else 0L
                    words.execute {
                        val cached = if (canCache && feedback.clipboardHistory && feedback.clipboardImages &&
                            ClipboardHistory.generation() == clipGen) {
                            ClipboardHistory.cacheCopiedImage(appContext, imgUri, kind.mimeType, at)
                        } else null
                        val savedPath = if (cached != null && feedback.clipboardHistory && feedback.clipboardImages) {
                            if (ClipboardHistory.addCachedImage(appContext, cached.first, cached.second, at, clipGen)) {
                                cached.first
                            } else null
                        } else {
                            if (cached != null) ClipboardHistory.imageFile(appContext, cached.first)?.delete()
                            null
                        }
                        val bmp = if (savedPath != null) ClipboardHistory.decodeImageFileThumbnail(appContext, savedPath)
                        else decodeClipThumbnail(appContext, imgUri)
                        main.post {
                            if (liveImage.complete(selection.generation, imgUri, at, bmp, savedPath)) {
                                val cur = liveClip
                                if (savedPath != null && cur is LiveClip.Image && cur.uri == imgUri && cur.copiedAt == at) {
                                    liveClip = LiveClip.Image(imgUri, kind.mimeType, at, savedPath)
                                }
                                view?.toolsChanged()
                            }
                        }
                    }
                }
            }
            is ClipKind.Text -> {
                liveImage.clear()
                liveClip = LiveClip.Text(kind.text, at)
            }
            ClipKind.None -> {
                clearLiveClipState()
            }
        }
    }
    internal fun freshLiveClip(): LiveClip? = liveClip?.takeIf {
        feedback.offerCopied && !engine.secure && engine.learnsTyping &&
            LiveClipRules.isFresh(it.copiedAt, System.currentTimeMillis(), liveDismissedAt)
    }
    internal fun liveClipThumbnail(uri: Uri, copiedAt: Long): Bitmap? = liveImage.thumbnailFor(uri, copiedAt)
    internal fun liveClipAgeMs(): Long? = liveClip?.let { (System.currentTimeMillis() - it.copiedAt).coerceAtLeast(0L) }
    internal fun loadClipboardThumbnail(imagePath: String, onReady: (Bitmap?) -> Unit) {
        ClipboardHistory.cachedImageThumbnail(imagePath)?.let { onReady(it); return }
        val app = applicationContext
        words.execute {
            val bmp = ClipboardHistory.decodeImageFileThumbnail(app, imagePath)
            main.post { onReady(bmp) }
        }
    }
    internal fun dismissLiveClip(copiedAt: Long, notify: Boolean = true) {
        liveDismissedAt = maxOf(liveDismissedAt, copiedAt)
        ClipboardHistory.offered(copiedAt)
        ClipboardHistory.otpDismissed(copiedAt)
        clearLiveClipState()
        if (notify) view?.toolsChanged()
    }
    private var imageNotice: StripNotice? = null
    private val clearImageNotice = Runnable { if (imageNotice != null) { imageNotice = null; view?.notice(null) } }
    internal fun pasteLiveClip(clip: LiveClip) {
        if (engine.secure || !engine.learnsTyping) return
        dismissLiveClip(clip.copiedAt)
        when (clip) {
            is LiveClip.Text -> pasteCopied(LiveClipRules.pasteText(clip.text, feedback.otpFromClipboard, feedback.smartPasteCleanLinks))
            is LiveClip.Image -> pasteImage(clip.uri, clip.localImagePath, clip.mimeType, allowSystemPasteFallback = true)
        }
    }
    internal fun pasteClipboardImage(imagePath: String, mimeType: String) {
        if (engine.secure) return
        pasteImage(null, imagePath, mimeType, allowSystemPasteFallback = false)
    }
    private fun pasteImage(uri: Uri?, localImagePath: String?, mimeType: String, allowSystemPasteFallback: Boolean) {
        if (engine.secure) return
        val ic = currentInputConnection ?: return
        val info = currentInputEditorInfo ?: return
        val contentUri = when {
            localImagePath != null -> {
                val localFile = ClipboardHistory.imageFile(this, localImagePath)
                if (localFile?.isFile == true) {
                    runCatching { ClipboardHistory.imageContentUri(this, localImagePath) }.getOrNull() ?: uri
                } else uri
            }
            else -> uri
        } ?: return
        val content = InputContentInfoCompat(contentUri, ClipDescription("Copied image", arrayOf(mimeType)), null)
        val ok = runCatching {
            InputConnectionCompat.commitContent(
                ic, info, content, InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null,
            )
        }.getOrDefault(false)
        val inserted = ok || (allowSystemPasteFallback && runCatching { ic.performContextMenuAction(android.R.id.paste) }.getOrDefault(false))
        if (inserted) {
            engine.pasted()
        } else {
            val note = StripNotice(getString(R.string.keyboard_image_not_supported), getString(R.string.keyboard_note_dismiss), tap = {}, dismiss = {})
            imageNotice = note
            view?.notice(note)
            main.removeCallbacks(clearImageNotice)
            main.postDelayed(clearImageNotice, 2_200L)
        }
    }
    internal fun hasClipboard(): Boolean {
        if (!watchingClipboard) hasClip = clipboard?.hasPrimaryClip() == true
        return hasClip
    }
    internal val previewAllowed get() = !engine.secure

    // Labs › Keyboard › Clipboard history: while the lab is on, every copy is looked at as Android announces it,
    // with the keyboard shown or not (Android lets the default keyboard read the clipboard and shows it no notice).
    // Off, the listener is gone and nothing is read.
    private val clipCopied: ClipboardManager.OnPrimaryClipChangedListener =
        ClipboardManager.OnPrimaryClipChangedListener { clipKeeper.copied() }
    private val clipKeeper: ClipboardKeeper = ClipboardKeeper(enabled = { feedback.clipboardHistory },
        listen = { on -> if (on) clipboard.addPrimaryClipChangedListener(clipCopied) else clipboard.removePrimaryClipChangedListener(clipCopied) },
        read = ::keepClip, forget = { ClipboardHistory.deleteAll(this) })
    /** A field is open: copies made in a password field, or one that asks not to be learned from, are not kept. */
    private var inField = false
    private fun keepClip() {
        val desc = clipboard.primaryClipDescription ?: return
        val at = ClipboardHistory.unseenTimestamp(this, desc) ?: return
        val extras = desc.extras
        val sensitive = ClipboardRules.sensitive { extras?.getBoolean(it) == true }
        val own = ClipboardRules.own { extras?.getBoolean(it) == true }
        val secureField = inField && engine.secure
        val noLearning = inField && !engine.learnsTyping
        if (sensitive || own || secureField || noLearning ||
            !IncognitoRules.allowsClipboardSave(feedback.clipboardHistory, incognitoMode)) {
            ClipboardHistory.markSeen(this, at)
            return
        }
        val clip = runCatching { clipboard.primaryClip }.getOrNull()
        if (feedback.clipboardImages) {
            val mimes = List(desc.mimeTypeCount) { desc.getMimeType(it) }
            val item = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)
            val uri = item?.uri?.takeIf { it.scheme == "content" }
            val resolverMime = uri?.let { runCatching { contentResolver.getType(it) }.getOrNull() }
            val imageMime = if (uri != null) LiveClipRules.resolveImageMime(mimes, resolverMime) else null
            if (ClipboardRules.keepsImage(imageMime, uri != null, sensitive, own, secureField, noLearning) && uri != null && imageMime != null) {
                ClipboardHistory.markSeen(this, at)
                val app = applicationContext
                val clipGen = ClipboardHistory.generation()
                words.execute {
                    if (!feedback.clipboardHistory || !feedback.clipboardImages ||
                        ClipboardHistory.generation() != clipGen) return@execute
                    ClipboardHistory.cacheCopiedImage(app, uri, imageMime, at)?.let { (fileName, savedMime) ->
                        if (!feedback.clipboardHistory || !feedback.clipboardImages ||
                            !ClipboardHistory.addCachedImage(app, fileName, savedMime, at, clipGen)) {
                            ClipboardHistory.imageFile(app, fileName)?.delete()
                            return@execute
                        }
                        main.post { refreshLiveClip(); view?.toolsChanged() }
                    }
                }
                return
            }
        }
        ClipboardHistory.copied(this, desc, { clip }, secureField = secureField, noLearning = noLearning)
    }
    // Expired texts leave the file when they expire, not when someone next looks: a timer for the earliest expiry while
    // this process lives (none while nothing unpinned is kept), and a purge as the keyboard starts and each time it
    // shows. The timer counts only while the phone is awake and never sees a clock moved on, so the screen coming on and
    // a clock change purge too, listened for only while a text waits to expire. No alarm, no permission, nothing that
    // keeps Hex running; if Android has stopped Hex, the next start purges.
    private val expiry = Handler(Looper.getMainLooper())
    private val expire = Runnable { expireClips() }
    private val wakeOrClock = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = expireClips()
    }
    private var awaitingExpiry = false
    private fun expireClips() {
        expiry.removeCallbacks(expire)
        val next = if (feedback.clipboardHistory) ClipboardHistory.purge(this) else null
        if (next != null) expiry.postDelayed(expire, (next - System.currentTimeMillis()).coerceAtLeast(0))
        awaitExpiry(next != null)
        // Labs › Keyboard › Offer what I just copied / Verification codes from clipboard: show/hide at once.
        if (feedback.offerCopied || feedback.otpFromClipboard) view?.toolsChanged()
    }
    private fun awaitExpiry(await: Boolean) {
        if (await == awaitingExpiry) return
        awaitingExpiry = await
        if (!await) return unregisterReceiver(wakeOrClock)
        val filter = IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_TIME_CHANGED) }
        // Registered directly, not through ContextCompat: before Android 13 that needs the
        // DYNAMIC_RECEIVER_NOT_EXPORTED permission the manifest removes, and throws without it. Both actions are
        // protected system broadcasts, so no other app can send them on Android 12 either.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) registerReceiver(wakeOrClock, filter, RECEIVER_NOT_EXPORTED)
        else registerReceiver(wakeOrClock, filter)
    }
    /** Compact strip update pill: starts in-app download (or installs directly if verified APK is ready). */
    internal fun handleUpdateBadgeTap() {
        val s = Updates.state.value
        when (s) {
            is ly.anoma.hex.updates.Updates.State.ReadyToInstall -> Updates.installIfReadyOrFallback(this)
            is ly.anoma.hex.updates.Updates.State.Available,
            is ly.anoma.hex.updates.Updates.State.DownloadFailed -> Updates.downloadAndInstall(this)
            is ly.anoma.hex.updates.Updates.State.Downloading -> Updates.openHome(this)
            else -> Unit
        }
    }
    internal fun updateMenuInfo(): Updates.MenuInfo? = if (engine.secure) null else Updates.menuInfo(this)
    internal fun dismissUpdateBadge() {
        Updates.dismissKeyboardBadge(this)
    }

    /** A text from the Hex menu's Clipboard page goes in as typed (also available in password fields). */
    internal fun pasteCopied(text: String) {
        if (currentInputConnection?.commitText(text, 1) == true) engine.pasted()
    }

    override fun onCreate() {
        setTheme(R.style.HexIme)
        super.onCreate()
        BankSwitch.registerLiveIme(this)
        BankSwitch.cancelReturnNotification(this)
        words.execute { BankSwitch.restorePinnedShortcuts(applicationContext) }
        getSharedPreferences("typing", MODE_PRIVATE).registerOnSharedPreferenceChangeListener(typingChanged)
        getSharedPreferences("ai", MODE_PRIVATE).registerOnSharedPreferenceChangeListener(aiChanged)
        runCatching {
            contentResolver.registerContentObserver(
                Settings.Secure.getUriFor(Settings.Secure.DEFAULT_INPUT_METHOD),
                false,
                imeDefaultObserver,
            )
            imeObserverRegistered = true
        }
        syncShizukuGuard()
        refreshAssistantReady()
        contentResolver.registerContentObserver(UserDictionary.Words.CONTENT_URI, true, dictionaryChanged)
        reloadArabicEngine()
        capture = MicCapture(
            applicationContext,
            LocalSpeech(applicationContext),
            DictationPlace.Keyboard,
            update = ::showStatus,
            meter = ::showLevel,
            insert = ::commitSpeech,
            // Wait for OpenCode polish off the transcriber thread and insert polished text directly so editor
            // onUpdateSelection echoes cannot drop the async patch; OpenCodeClient.polish falls back to raw on failure.
            rawFirst = { false },
            insertWithId = ::commitSpeechWithId,
            onPolished = ::applyPolishedSpeech,
        )
        // The lab off is the keyboard it always was: never touch the system's subtype list for it.
        if (feedback.voiceOnly) VoiceOnly.setEnabled(this, true)
        collapsed = opensCollapsed()
        clipKeeper.sync()
        ClipboardHistory.changed = { expiry.post(expire) }
        expireClips()
    }
    override fun onEvaluateFullscreenMode() = false
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        matchNavigationBar()
        // A keyboard attached or folded away, or Android's "Show on-screen keyboard" changed: the strip or the keys.
        if (view != null && compactShown != hardwareStrip()) rebuildView()
    }

    /** The strip and the keys swapped while the same field stays open ([KeyboardView] built again at once). */
    private fun rebuildView() {
        val old = view ?: return
        old.cancelGestures(); old.reset()
        setInputView(inputView())
        if (!isInputViewShown) return
        engine.configureTyping(keepWord = true); view?.status(capture.phase, idleHint())
        Updates.keyboardShown(this, engine.secure) { view?.updateBadge(it) }
        viewing = true; watchClipboard()
    }

    /** HexIme's navigation bar colour and icon tint reach the window once, in the light or dark mode it was made in;
     * the keys follow a later switch, so the bar under them (Android's back and switcher) is set again to match. */
    private fun matchNavigationBar() {
        val w = window?.window ?: return
        val bg = view?.paints?.background ?: getColor(R.color.keyboard)
        val light = view?.paints?.isLightBackground
            ?: resources.getBoolean(R.bool.light_bars)
        w.setBackgroundDrawableResource(android.R.color.transparent)
        @Suppress("DEPRECATION") // Still the colour Android draws under the IME's back and switcher buttons.
        w.navigationBarColor = bg
        val appearance = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        w.insetsController?.setSystemBarsAppearance(if (light) appearance else 0, appearance)
    }
    override fun onCreateInputView(): View = inputView()

    /** Labs › Keyboard › Hardware keyboard: Android hides the whole input view (mic and strip included) while a
     * physical keyboard is attached, so Hex answers with its strip instead. Any other case is Android's to decide. */
    override fun onEvaluateInputViewShown(): Boolean = hardwareStrip() || super.onEvaluateInputViewShown()

    /** The same for Android's own second check: without it the keys stay hidden even when the input view says it
     * wants to show (the "Show on-screen keyboard" setting is off while a keyboard is attached). */
    override fun onShowInputRequested(flags: Int, configChange: Boolean): Boolean =
        hardwareStrip() || super.onShowInputRequested(flags, configChange)

    /** Whether the showing is Labs › Keyboard › Hardware keyboard's strip: the lab is on, a Bluetooth or USB keyboard
     * is attached, and the person has not asked Android to keep the on-screen keyboard up with it. The voice bar,
     * whose showing is explicit, is never replaced. */
    internal fun hardwareStrip(): Boolean = barKind() == null && HardwareKeyboard.strip(feedback.hardwareKeyboard,
        resources.configuration.keyboard, resources.configuration.hardKeyboardHidden, showImeWithHardKeyboard())

    /** Android's "Show on-screen keyboard" while a physical keyboard is attached: on, the keys are the person's own
     * choice and Hex only reads what is typed. Some makers keep this in their own settings; a read that fails is the
     * off Hex needs. */
    private fun showImeWithHardKeyboard(): Boolean = try {
        // Settings.Secure.SHOW_IME_WITH_HARD_KEYBOARD, which the public SDK doesn't expose.
        Settings.Secure.getInt(contentResolver, "show_ime_with_hard_keyboard", 0) == 1
    } catch (_: RuntimeException) {
        false
    }

    /** The bar for the voice subtype with the lab on, or the collapsed bar, else the full keyboard. */
    private fun inputView(): View {
        bar?.removeCallbacks(pendingLeave)
        val kind = barKind()
        if (kind != null) {
            view = null; engine.surface = null
            val p = KeyPaints(this, feedback.drawnKeyColor, feedback.keyCornerStyle.cornerDp,
                feedback.keyShadow, feedback.keyboardFont.usePlex)
            return VoiceBarView(this, p, ::tapVoice, ::cancelVoiceOnly, collapsed = kind).also { bar = it; left = false }
        }
        bar = null
        val compact = hardwareStrip()
        compactShown = compact
        return KeyboardView(this, this, compact).also {
            it.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit
                override fun onViewDetachedFromWindow(v: View) { viewing = false; watchClipboard() }
            })
            view = it; engine.surface = it
        }
    }

    /** The voice subtype, or its lab, changed under a shown or remembered view: swap it and start dictation.
     * [keepDictation]: collapsing or expanding the keys in the same field, so a dictation going on carries over. */
    private fun modeChanged(subtype: InputMethodSubtype? = null, keepDictation: Boolean = false) {
        // The voice subtype's bar takes over: coming back to Hex's keyboard subtype shows the keys, not the collapsed bar.
        if (voiceOnly(subtype)) collapsed = false
        if (barKind(subtype) == bar?.collapsed) return
        if (view == null && bar == null) return // Nothing shown yet: onCreateInputView picks the mode.
        // Neither mode inherits a dictation started in the other, except the keys and their collapsed bar.
        if (!keepDictation) capture.cancel() else { view?.cancelGestures(); view?.reset() }
        setInputView(inputView())
        if (!isInputViewShown) return
        val voice = bar
        if (voice != null) {
            Updates.keyboardHidden()
            if (voice.collapsed) { voice.status(capture.phase, barText(capture.phase)); viewing = true; watchClipboard() }
            else beginVoice()
        } else {
            // The swapped-in keyboard is shown for the first time: give it what onStartInputView would. Back from the
            // collapsed bar in the same field, a word half-typed before Voice only keeps its suggestions.
            engine.configureTyping(keepWord = keepDictation)
            view?.status(capture.phase, idleHint())
            Updates.keyboardShown(this, engine.secure) { view?.updateBadge(it) }
            viewing = true
            watchClipboard()
            // Only Show keyboard (or the lab going off) offers a dictation waiting from the collapsed bar; the voice
            // subtype coming back to the keys stays as it was.
            if (keepDictation) offerKept()
        }
    }
    override fun onCurrentInputMethodSubtypeChanged(newSubtype: InputMethodSubtype) {
        super.onCurrentInputMethodSubtypeChanged(newSubtype)
        currentSubtype = newSubtype
        modeChanged(newSubtype)
    }
    /** Labs › Keyboard › Key colors changed (tried in Hex's own settings, the keyboard may be showing): the keys are
     * built again in the new colours, at once unless a dictation is running; then the next showing has them. */
    private fun recolor() {
        val old = view ?: return
        val darkNow = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        if (old.appearanceMatches(feedback, darkNow) || capture.phase != SpeechPhase.Idle) return
        old.cancelGestures(); old.reset()
        setInputView(inputView())
        matchNavigationBar()
        if (!isInputViewShown) return
        engine.configureTyping(keepWord = true); view?.status(capture.phase, idleHint())
        Updates.keyboardShown(this, engine.secure) { view?.updateBadge(it) }
        viewing = true; watchClipboard()
    }

    /** The field's type as Hex last started in it: an app can change it in place (restarting the same box). */
    private var fieldType = 0 to 0
    private var fieldPackage: String? = null
    private var fieldId = 0
    private var typeChanged = false
    override fun onStartInput(attribute: EditorInfo, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        BankSwitch.markLiveImeReady(this)
        if (maybeSwitchForBankApp(attribute.packageName)) return
        if (BankSwitch.isHexDefault(this)) BankSwitch.cancelReturnNotification(this)
        val pkg = attribute.packageName
        if (!pkg.isNullOrBlank() && pkg != packageName) BankSwitch.cancelReturnNotification(this)
        typeChanged = restarting && fieldType != attribute.inputType to attribute.imeOptions
        fieldType = attribute.inputType to attribute.imeOptions
        val sameEditor = restarting && inField && capture.phase != SpeechPhase.Idle &&
            !typeChanged && attribute.packageName == fieldPackage && attribute.fieldId == fieldId &&
            !FieldTyping.of(attribute.inputType, attribute.imeOptions).secure &&
            (attribute.fieldId > 0 || (attribute.initialSelStart == engine.selectionStart && attribute.initialSelEnd == engine.selectionEnd))
        fieldPackage = attribute.packageName
        fieldId = attribute.fieldId
        if (!sameEditor) nextEnglish = null
        // Per-app typing language profile (LRU 40): restore saved Arabic/English layout for this app.
        if (!sameEditor && IncognitoRules.allowsAppProfiles(feedback.appProfiles, incognitoMode) &&
            AppProfileRules.shouldTrack(attribute.packageName, packageName,
                feedback.bankSwitchApps, FieldTyping.of(attribute.inputType, attribute.imeOptions).secure,
                FieldTyping.of(attribute.inputType, attribute.imeOptions).learns)) {
            val savedLang = AppProfiles.getLanguage(this, attribute.packageName)
            if (savedLang != null) {
                feedback.layout = if (savedLang == "ar") Spoken.Arabic else Spoken.English
            }
        }
        // Another field never receives an old result: its dictation is kept to offer. An in-place restart on the
        // exact same editor while dictating (Compose recomposition, window resize) preserves the active dictation.
        field.started(attribute.packageName, sameField = sameEditor)
        if (!sameEditor) {
            cancelAutoCheck(clearHistory = true)
            view?.closeAssistant(configure = false)
            capture.leave()
        }
        engine.startInput(attribute, keepState = sameEditor)
        inField = true
    }
    override fun onBindInput() {
        super.onBindInput()
        BankSwitch.markLiveImeReady(this)
        if (BankSwitch.isHexDefault(this)) BankSwitch.cancelReturnNotification(this)
    }
    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (maybeSwitchForBankApp(info.packageName)) return
        matchNavigationBar()
        expireClips()
        clipKeeper.copied()
        // A subtype or lab change may have arrived while no view existed: it shows the right one.
        if (voiceOnly()) collapsed = false
        val kind = barKind()
        if (kind != bar?.collapsed || (kind == null && view == null)) setInputView(inputView())
        bar?.takeIf { it.collapsed }?.let {
            Updates.keyboardHidden()
            // The collapsed bar stays idle in a new field until its Hex key is tapped.
            it.status(capture.phase, barText(capture.phase))
            viewing = true; watchClipboard()
            return
        }
        if (bar != null) {
            Updates.keyboardHidden()
            // A restart after the bar asked to leave (text inserted, or Android's picker standing in for a
            // switch) keeps it idle instead of recording the same field again.
            if (VoiceOnly.startsOnShow(restarting, left)) beginVoice()
            else bar?.status(SpeechPhase.Idle, getString(R.string.voice_only_hint))
            viewing = true
            return
        }
        // Settings › Keyboard › Height, Themes (color, corner, shadow, font, bottom space, night mode) changed while a
        // dictation ran: the new keys now, before they show.
        val darkNow = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        if (view?.sized(feedback.heightShare) == false || view?.appearanceMatches(feedback, darkNow) == false ||
            (view != null && view?.compact != hardwareStrip())) setInputView(inputView())
        view?.cancelGestures()
        // Another type in the same box: back to its keys, as a new field opens (configureTyping draws them).
        if (typeChanged) view?.closeMenu(configure = false)
        engine.configureTyping()
        view?.status(capture.phase, idleHint())
        refreshLiveClip()
        view?.toolsChanged()
        // Hex AR's compact update pill in the strip (Play/preview notice line stays for diagnostics).
        Updates.keyboardShown(this, engine.secure) { view?.updateBadge(it) }
        if (BuildConfig.DIAGNOSTICS) Diagnostics.keyboardShown(this, info.packageName, engine.secure) { view?.notice(it) }
        offerCoachTip()
        viewing = true
        watchClipboard()
        ScreenshotWatcher.scanIfDue(
            context = this,
            typing = feedback,
            secure = engine.secure,
            learnsTyping = engine.learnsTyping,
            incognito = incognitoMode,
            executor = words,
        ) { uri, mime, copiedAt, _expiresAt, localPath ->
            val thumb = ClipboardHistory.decodeImageFileThumbnail(applicationContext, localPath, 220)
            main.post {
                if (!engine.secure && !incognitoMode && engine.learnsTyping && feedback.clipboardHistory && feedback.clipboardImages) {
                    val sel = liveImage.select(uri, copiedAt)
                    if (sel.needsDecode) liveImage.complete(sel.generation, uri, copiedAt, thumb, localPath)
                    liveClip = LiveClip.Image(uri, mime, copiedAt, localPath)
                    view?.toolsChanged()
                }
            }
        }
        offerKept()
    }
    private fun offerCoachTip() {
        val v = view ?: return
        CoachTips.recordOpen(this)
        if (capture.phase != SpeechPhase.Idle || engine.secure || v.compact || !feedback.coachTips) return
        if (v.shownNotice != null) return
        val tip = CoachTips.nextTip(this, enabled = feedback.coachTips, secure = engine.secure, compact = v.compact) ?: return
        CoachTips.markShown(this, tip)
        val msg = getString(tip.messageRes)
        val dismissLabel = getString(R.string.keyboard_note_dismiss)
        v.notice(StripNotice(msg, dismissLabel, tap = {}, dismiss = { CoachTips.dismiss(this, tip) }, lowPriority = true))
    }
    internal fun syncShizukuGuard() {
        val selected = feedback.bankSwitchApps
        if (feedback.bankShizukuReturn && selected.isNotEmpty() &&
            ShizukuBankManager.status(this) == ShizukuBankManager.Status.Ready) {
            val target = BankSwitch.findTargetIme(this, packageName, feedback.bankTargetIme) ?: run {
                ShizukuBankManager.disarmProactiveGuard()
                return
            }
            ShizukuBankManager.armProactiveGuard(this, target.id, selected)
        } else {
            ShizukuBankManager.disarmProactiveGuard()
        }
    }

    /** Services Hub card «Phone keyboard»: one-tap manual switch to the phone keyboard for strict apps not in the list. */
    internal fun switchToPhoneKeyboardManual() {
        val target = BankSwitch.findTargetIme(this, packageName, feedback.bankTargetIme)
        if (target == null) {
            android.widget.Toast.makeText(this, R.string.banking_no_target_ime, android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        if (feedback.bankTargetIme.isBlank()) feedback.bankTargetIme = target.id
        cancelAutoCheck(clearHistory = true)
        val switched = BankSwitch.switchToIme(this, target.id)
        val shizukuReady = feedback.bankShizukuReturn &&
            ShizukuBankManager.status(this) == ShizukuBankManager.Status.Ready
        val activePkg = fieldPackage
        if (shizukuReady) {
            if (activePkg != null) {
                ShizukuBankManager.ensureBankSwitchAndWatch(
                    this, target.id, activePkg, feedback.bankSwitchApps + activePkg, alreadySwitchedByIme = switched,
                )
            } else if (!switched) {
                ShizukuBankManager.switchImeAsync(this, target.id)
            }
        }
        if (switched || shizukuReady) {
            BankSwitch.notifyBackToHex(this, activePkg?.let { BankSwitch.appLabel(this, it) })
        }
    }

    /** Banking apps (OneSpan/Knox) refuse non-system third-party keyboards; switch to the phone’s keyboard for them. */
    private fun maybeSwitchForBankApp(pkg: String?): Boolean {
        val selected = feedback.bankSwitchApps
        if (selected.isEmpty()) return false
        val now = android.os.SystemClock.uptimeMillis()
        if (!BankSwitchRules.shouldAutoSwitch(pkg, packageName, selected, now, bankLastPackage, bankLastAttemptAt)) return false
        bankLastPackage = pkg
        bankLastAttemptAt = now
        val target = BankSwitch.findTargetIme(this, packageName, feedback.bankTargetIme)
        if (target == null) {
            android.widget.Toast.makeText(this, R.string.banking_no_target_ime, android.widget.Toast.LENGTH_SHORT).show()
            return false
        }
        if (BankSwitchRules.chooseTargetId(listOf(target.id), feedback.bankTargetIme) != feedback.bankTargetIme &&
            feedback.bankTargetIme.isBlank()
        ) {
            // Remember the first system keyboard chosen so later entries are deterministic.
            feedback.bankTargetIme = target.id
        }
        cancelAutoCheck(clearHistory = true)
        val bankPkg = pkg
        val shizukuReady = feedback.bankShizukuReturn && bankPkg != null &&
            ShizukuBankManager.status(this) == ShizukuBankManager.Status.Ready
        val switched = BankSwitch.switchToIme(this, target.id)
        if (shizukuReady && bankPkg != null) {
            ShizukuBankManager.ensureBankSwitchAndWatch(
                this, target.id, bankPkg, selected, alreadySwitchedByIme = switched,
            )
        }
        if (switched || shizukuReady) {
            Diagnostics.recordBankEvent("keyboard_bank_switch")
            BankSwitch.notifyBackToHex(this, bankPkg?.let { BankSwitch.appLabel(this, it) })
            if (!shizukuReady && feedback.bankShizukuReturn && bankPkg != null) {
                ShizukuBankManager.startWatchingAfterBankSwitch(this, bankPkg, selected)
            }
        }
        return switched || shizukuReady
    }
    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
                                   candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        engine.updateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd)
        scheduleAutoCheckOnSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd)
    }

    // Android 11's inline autofill suggestions (Labs › Keyboard › Password manager suggestions): the
    // service builds the chips and fills the field when one is tapped; Hex asks for them and lays
    // them out, and never reads one. Off, no request is made, so the system's own autofill dropdown
    // is exactly as before.
    /** A response's inflation still running when the strip moves on is dropped, not shown late. */
    private var inlineGeneration = 0
    /** The strip's inline chips go: a new field, the keyboard hiding, or the lab turning off. */
    private fun clearInline() {
        inlineGeneration++
        view?.inlineSuggestions(emptyList(), emptyList())
    }
    override fun onCreateInlineSuggestionsRequest(uiExtras: Bundle): InlineSuggestionsRequest? {
        // The voice-only bar has no strip to show chips in: asking would put Android in inline mode
        // where nothing shows them, so the system's own autofill UI would never appear either.
        if (!feedback.passwordManagerSuggestions || barKind() != null) return null
        val density = resources.displayMetrics.density
        val strip = (if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
            KeyboardMetrics.STRIP_LANDSCAPE else KeyboardMetrics.STRIP) * density
        val height = InlineAutofill.chipHeight(strip.roundToInt(), density)
        val widths = InlineAutofill.chipWidths(density)
        // Password managers draw their own chip only when the style bundle carries the androidx
        // UiVersions they know; its text follows the strip's. The chip's background is set too,
        // tinted with the key colour: left out, the service draws its own white pill, and the
        // strip's light dark-mode text on it was unreadable (#2888).
        val paints = view?.paints
        val chip = ViewStyle.Builder().setBackground(
            Icon.createWithResource(this, R.drawable.autofill_chip).setTint(paints?.key ?: getColor(R.color.key)))
            .build()
        val style = InlineSuggestionUi.newStyleBuilder()
            .setChipStyle(chip)
            .setTitleStyle(TextViewStyle.Builder().setTextColor(paints?.ink ?: getColor(R.color.ink))
                .setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f).build())
            .setSubtitleStyle(TextViewStyle.Builder().setTextColor(paints?.quiet ?: getColor(R.color.quiet))
                .setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f).build())
            .build()
        val spec = InlinePresentationSpec.Builder(Size(widths.first, height), Size(widths.last, height))
            .setStyle(UiVersions.newStylesBuilder().addStyle(style).build())
            .build()
        return InlineSuggestionsRequest.Builder(listOf(spec))
            .setMaxSuggestionCount(InlineAutofill.MAX)
            .build()
    }
    /** The service's answer. A tap lets Android fill the field; Hex never reads a login, a code or
     * a card. The unpinned chips fill the scrolling row and the pinned ones sit at its edge. */
    override fun onInlineSuggestionsResponse(response: InlineSuggestionsResponse): Boolean {
        if (!feedback.passwordManagerSuggestions || barKind() != null) return false
        val strip = view ?: return false
        val suggestions = response.inlineSuggestions
        val split = InlineAutofill.split(suggestions.map { it.info.isPinned })
        // A new answer replaces the old row at once, then each chip appears as its inflation
        // lands: one that never does cannot keep stale chips up or hold back the rest.
        val generation = ++inlineGeneration
        strip.inlineSuggestions(emptyList(), emptyList())
        if (suggestions.isEmpty()) return true
        val views = arrayOfNulls<View>(suggestions.size)
        for (index in suggestions.indices) {
            val suggestion = suggestions[index]
            suggestion.inflate(this, Size(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT), mainExecutor) { content ->
                if (generation != inlineGeneration || view !== strip) return@inflate
                views[index] = content
                strip.inlineSuggestions(
                    split.unpinned.mapNotNull { views[it] }, split.pinned.mapNotNull { views[it] })
            }
        }
        return true
    }

    /** The strip's Paste tool: the editor's own paste, so Hex never reads the clipboard itself. Also offered in secure fields. */
    internal fun pasteClipboard() {
        if (currentInputConnection?.performContextMenuAction(android.R.id.paste) == true) engine.pasted()
    }
    /** Selection toolbar Copy: copies selected text via the editor's own copy action (never in secure fields). */
    internal fun sendCursorEdge(end: Boolean) {
        val ic = currentInputConnection ?: return
        val keyCode = if (end) android.view.KeyEvent.KEYCODE_MOVE_END else android.view.KeyEvent.KEYCODE_MOVE_HOME
        val down = android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, keyCode)
        val up = android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, keyCode)
        ic.sendKeyEvent(down)
        ic.sendKeyEvent(up)
        tap(this, feedback.haptics, Tap.Press, feedback.vibrationPercent)
    }

    internal fun sendCursorVertical(up: Boolean) {
        val ic = currentInputConnection ?: return
        val keyCode = if (up) android.view.KeyEvent.KEYCODE_DPAD_UP else android.view.KeyEvent.KEYCODE_DPAD_DOWN
        val down = android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, keyCode)
        val upEv = android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, keyCode)
        ic.sendKeyEvent(down)
        ic.sendKeyEvent(upEv)
    }

    /** Selection toolbar Copy: copies selected text via the editor's own copy action (never in secure fields). */
    internal fun copySelection() {
        if (engine.secure) return
        val ic = currentInputConnection ?: return
        if (ic.performContextMenuAction(android.R.id.copy)) return
        val sel = runCatching { ic.getSelectedText(0)?.toString() }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return
        clipboard?.setPrimaryClip(ClipData.newPlainText(null, sel))
    }
    /** Selection toolbar Cut: cuts selected text via the editor and saves it to Undo Delete (never in secure fields). */
    internal fun cutSelection() {
        if (engine.secure) return
        val ic = currentInputConnection ?: return
        val sel = runCatching { ic.getSelectedText(0)?.toString() }.getOrNull()?.takeIf { it.isNotEmpty() }
        if (ic.performContextMenuAction(android.R.id.cut)) {
            if (sel != null) engine.recordUndoDelete(sel)
            engine.pasted()
            return
        }
        if (sel != null && ic.commitText("", 1)) {
            clipboard?.setPrimaryClip(ClipData.newPlainText(null, sel))
            engine.recordUndoDelete(sel)
            engine.pasted()
        }
    }
    /** Labs › Keyboard › Clipboard keys' Copy: the selection, or the whole field when nothing is selected, as an ordinary
     * copy (Android 13 and later show their own copied preview), so Clipboard history keeps it by its usual rules.
     * Never in a password field; a field whose text Hex can't read (a terminal's `TYPE_NULL` editor) copies nothing. */
    internal fun copyField() {
        if (engine.secure) return
        val ic = currentInputConnection ?: return
        val text = ClipboardKeys.copied(ic.getSelectedText(0)) {
            ic.getExtractedText(ExtractedTextRequest(), 0)?.text
                ?: "${ic.getTextBeforeCursor(COPY_FALLBACK_CHARS, 0) ?: ""}${ic.getTextAfterCursor(COPY_FALLBACK_CHARS, 0) ?: ""}"
        } ?: return
        clipboard?.setPrimaryClip(ClipData.newPlainText(null, text))
    }
    /** The strip's Settings tool: Hex opens on its Keyboard page, not Home. */
    internal fun openKeyboardSettings() = startActivity(Intent(this, MainActivity::class.java)
        .putExtra(MainActivity.EXTRA_PAGE, MainActivity.PAGE_KEYBOARD)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))

    /** Opens AI settings page (used by Services Hub when Writing Assistant is not configured yet). */
    internal fun openAiSettings() = startActivity(Intent(this, MainActivity::class.java)
        .putExtra(MainActivity.EXTRA_PAGE, MainActivity.PAGE_AI)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))

    /** Hides the keyboard cleanly. */
    internal fun hideKeyboard() = requestHideSelf(0)

    /** Services Hub › Copy All: copies the full field (selection or entire text) to clipboard. Never in secure fields. */
    internal fun copyAllField() {
        if (engine.secure) return
        val text = readAllFieldText() ?: return
        clipboard?.setPrimaryClip(ClipData.newPlainText(null, text))
    }

    /** Services Hub › Cut All: copies and clears the field, saving to quick Undo Delete. Never in secure fields. */
    internal fun cutAllField() {
        if (engine.secure) return
        val text = readAllFieldText() ?: return
        clipboard?.setPrimaryClip(ClipData.newPlainText(null, text))
        val ic = currentInputConnection ?: return
        val ok = runCatching {
            ic.beginBatchEdit()
            try {
                ic.finishComposingText()
                val before = ic.getTextBeforeCursor(200_000, 0)?.toString().orEmpty()
                val after = ic.getTextAfterCursor(200_000, 0)?.toString().orEmpty()
                if (before.isEmpty() && after.isEmpty()) {
                    ic.commitText("", 1)
                } else {
                    ic.deleteSurroundingText(before.length, after.length)
                }
            } finally { ic.endBatchEdit() }
        }.getOrDefault(false)
        if (ok) {
            engine.pasted()
            engine.recordUndoDelete(text)
        }
    }

    /** Services Hub › Delete All: clears the field and saves deleted text to quick Undo Delete (unless secure). */
    internal fun deleteAllField() {
        val ic = currentInputConnection ?: return
        val text = if (engine.secure) null else readAllFieldText()
        val ok = runCatching {
            ic.beginBatchEdit()
            try {
                ic.setComposingText("", 1)
                val before = ic.getTextBeforeCursor(200_000, 0)?.toString().orEmpty()
                val after = ic.getTextAfterCursor(200_000, 0)?.toString().orEmpty()
                if (before.isEmpty() && after.isEmpty()) {
                    ic.commitText("", 1)
                } else {
                    ic.deleteSurroundingText(before.length, after.length)
                }
            } finally { ic.endBatchEdit() }
        }.getOrDefault(false)
        if (ok) {
            engine.pasted()
            if (!text.isNullOrEmpty()) engine.recordUndoDelete(text)
        }
    }

    private fun readAllFieldText(): String? {
        val ic = currentInputConnection ?: return null
        val selected = runCatching { ic.getSelectedText(0)?.toString() }.getOrNull()
        if (!selected.isNullOrEmpty()) return selected
        val extracted = runCatching { ic.getExtractedText(ExtractedTextRequest(), 0)?.text?.toString() }.getOrNull()
        if (!extracted.isNullOrEmpty()) return extracted
        val before = runCatching { ic.getTextBeforeCursor(200_000, 0)?.toString() }.getOrNull().orEmpty()
        val after = runCatching { ic.getTextAfterCursor(200_000, 0)?.toString() }.getOrNull().orEmpty()
        return (before + after).takeIf { it.isNotEmpty() }
    }

    /** Services Hub › Fix Wrong Layout: converts selected text (or trailing word) between Arabic layout and QWERTY. */
    internal fun fixWrongLayout() {
        if (engine.secure || engine.keyEventEditor) return
        val ic = currentInputConnection ?: return
        val style = feedback.arabicStyle
        val selected = runCatching { ic.getSelectedText(0)?.toString() }.getOrNull()
        val before = if (selected.isNullOrEmpty()) runCatching { ic.getTextBeforeCursor(200, 0)?.toString() }.getOrNull().orEmpty() else ""
        val source = if (!selected.isNullOrEmpty()) selected else FixLayout.extractTrailingToken(before) ?: return
        val result = FixLayout.convert(source, style) ?: return
        val replaced = runCatching {
            ic.beginBatchEdit()
            try {
                ic.finishComposingText()
                if (!selected.isNullOrEmpty()) {
                    ic.commitText(result.text, 1) == true
                } else {
                    ic.deleteSurroundingText(source.length, 0) == true && ic.commitText(result.text, 1) == true
                }
            } finally { ic.endBatchEdit() }
        }.getOrDefault(false)
        if (replaced) {
            if (!selected.isNullOrEmpty()) engine.recordUndoReplace(source, result.text)
            feedback.layout = result.targetLanguage
            if (preferences.language != null) preferences.language = DictationLanguage.matching(result.targetLanguage.code)
            if (IncognitoRules.allowsAppProfiles(feedback.appProfiles, incognitoMode) &&
                AppProfileRules.shouldTrack(fieldPackage, packageName, feedback.bankSwitchApps,
                    engine.secure, engine.learnsTyping)) {
                words.execute { AppProfiles.saveLanguage(applicationContext, fieldPackage, result.targetLanguage.layoutCode) }
            }
            engine.pasted()
            view?.refreshSpace()
        }
    }

    /** Returns currently selected text for the instant Selection Strip local transforms, or null if unavailable/secure. */
    internal fun selectedTextPreview(): String? {
        if (engine.secure || engine.keyEventEditor || !engine.hasSelection) return null
        val ic = currentInputConnection ?: return null
        return runCatching { ic.getSelectedText(0)?.toString() }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    /** Applies a 100% local TextTransform to the current selection and records a 10s Undo in place. */
    internal fun applySelectionTransform(kind: TextTransformKind) {
        if (engine.secure || engine.keyEventEditor) return
        val ic = currentInputConnection ?: return
        val selected = runCatching { ic.getSelectedText(0)?.toString() }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return
        val converted = TextTransforms.apply(selected, kind, feedback.arabicStyle) ?: return
        val replaced = runCatching {
            ic.beginBatchEdit()
            try {
                ic.finishComposingText()
                ic.commitText(converted, 1) == true
            } finally {
                ic.endBatchEdit()
            }
        }.getOrDefault(false)
        if (!replaced) return
        if (kind == TextTransformKind.FixLayout) {
            FixLayout.convert(selected, feedback.arabicStyle)?.targetLanguage?.let { target ->
                feedback.layout = target
                if (preferences.language != null) preferences.language = DictationLanguage.matching(target.code)
                view?.refreshSpace()
            }
        }
        engine.pasted()
        engine.recordUndoReplace(selected, converted)
    }

    /** Settings › Keyboard › Height or Labs › Keyboard › Custom height changed: the keys are built again at the new size, at once unless a
     * dictation is running (its bar stays until it ends; the next time the keyboard opens has them). */
    private fun resize() {
        val old = view ?: return
        if (old.sized(feedback.heightShare) || capture.phase != SpeechPhase.Idle) return
        old.cancelGestures(); old.reset()
        setInputView(inputView())
        if (!isInputViewShown) return
        engine.configureTyping(keepWord = true); view?.status(capture.phase, idleHint())
        Updates.keyboardShown(this, engine.secure) { view?.updateBadge(it) }
        viewing = true; watchClipboard()
    }

    internal fun nextIme() {
        capture.cancel()
        if (!switchToNextInputMethod(false)) getSystemService(InputMethodManager::class.java).showInputMethodPicker()
    }
    private fun idleHint(): String = when {
        engine.secure -> getString(R.string.keyboard_hint_password)
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ->
            getString(R.string.keyboard_hint_microphone)
        // Labs › Keyboard › Hardware keyboard: the hint names the chord picked, or only the Hex key with none.
        compactShown -> feedback.hardwareShortcut.hint(this)
        else -> getString(R.string.keyboard_hint_hold)
    }
    // Labs › Keyboard › Learn new words: what this process added, touched only on the words thread.
    private val added = HashSet<String>()
    /** Labs › Keyboard › Learn new words: [word] joins Android's personal dictionary off the main thread (the content
     * observer then reads it back), and the strip says so until typing starts; a tap on the line takes it out again. */
    private fun learnWord(word: String, language: String) {
        words.execute {
            // The same word kept twice before the dictionary is read back (its chip tapped again) is added once.
            val key = "$language:${word.lowercase()}"
            if (!added.add(key)) return@execute
            if (!PersonalDictionary.add(this, word, language)) { added.remove(key); return@execute }
            main.post {
                // Another notice (Hex Preview's update line) keeps the line, and this one gives the strip back to its
                // suggestions after a few seconds if no key took it away first.
                val strip = view ?: return@post
                if (strip.shownNotice != null) return@post
                val note = StripNotice(getString(R.string.keyboard_note_learned, word), getString(R.string.keyboard_note_dismiss),
                    tap = { words.execute { PersonalDictionary.remove(contentResolver, word, language); added.remove(key) } },
                    dismiss = {})
                strip.notice(note)
                main.postDelayed({ if (view?.shownNotice === note) view?.notice(null) }, LEARNED_NOTICE_MS)
            }
        }
    }
    /** A swipe in a dictation language without a typing model types nothing: the strip names the language until typing
     * starts, a tap or its ✕ (in place of Hex Preview's update line, which comes back in the next field). */
    private fun swipeUnavailable() {
        val language = swipeUnreadableIn(feedback.pinnedLayout, preferences.spoken) ?: return
        view?.notice(StripNotice(getString(R.string.keyboard_note_swipe, language), getString(R.string.keyboard_note_dismiss),
            tap = {}, dismiss = {}))
    }
    private var assistantSpeechTarget: java.lang.ref.WeakReference<AssistantQuery>? = null
    internal val dictatingForAssistant get() = assistantSpeechTarget?.get() != null
    internal fun beginAssistantSpeech(): Boolean {
        val q = engine.assistantQuery ?: return false
        if (engine.secure || !capture.canStart ||
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            view?.assistantBarStatus(capture.phase, idleHint())
            return false
        }
        cancelAutoCheck(clearHistory = false)
        assistantSpeechTarget = java.lang.ref.WeakReference(q)
        capture.start(preferences.options(nextEnglish, allowAi = false), field.current)
        nextEnglish = null
        return true
    }
    internal fun toggleAssistantSpeech() = when (capture.phase) {
        SpeechPhase.Idle, SpeechPhase.Transcribing -> { beginAssistantSpeech(); Unit }
        SpeechPhase.Opening, SpeechPhase.Listening -> finishSpeech()
    }
    internal fun cancelAssistantSpeech() {
        assistantSpeechTarget = null
        capture.cancelLatest()
        if (view?.assistantRequestOpen == true && capture.phase == SpeechPhase.Idle) {
            view?.assistantBarStatus(SpeechPhase.Idle, null)
        }
    }
    internal fun beginSpeech(): Boolean {
        if (engine.secure || currentInputConnection == null || !capture.canStart ||
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            view?.status(capture.phase, idleHint())
            return false
        }
        cancelAutoCheck(clearHistory = false)
        assistantSpeechTarget = null
        view?.closeAssistant()
        engine.clearForDictation()
        capture.start(preferences.options(nextEnglish, allowAi = IncognitoRules.allowsAi(allowAiForField(engine.secure, engine.learnsTyping), incognitoMode)), field.current)
        nextEnglish = null
        return true
    }
    internal fun toggleSpeech() = when (capture.phase) {
        // A dictation may start while the one before still transcribes; texts go in in order.
        SpeechPhase.Idle, SpeechPhase.Transcribing -> { beginSpeech(); Unit }
        SpeechPhase.Opening, SpeechPhase.Listening -> finishSpeech()
    }
    internal fun finishSpeech() {
        if (capture.phase == SpeechPhase.Listening || capture.phase == SpeechPhase.Opening) capture.finish()
    }
    internal fun cancelSpeech() = capture.cancelLatest()

    /** The bar records as it appears, with [beginSpeech]'s guards: a field or microphone that can't dictate
     * says why in the bar, which keeps its ✕ to go back. */
    private fun beginVoice() {
        val voice = bar ?: return
        voice.removeCallbacks(pendingLeave)
        left = false
        val blocked = when {
            engine.secure -> getString(R.string.keyboard_hint_password)
            currentInputConnection == null -> getString(R.string.voice_only_unavailable)
            !capture.canStart -> getString(R.string.keyboard_note_microphone)
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ->
                getString(R.string.keyboard_hint_microphone)
            else -> null
        }
        if (blocked != null) { voice.status(SpeechPhase.Idle, blocked); return }
        engine.clearForDictation()
        capture.start(preferences.options(nextEnglish, allowAi = IncognitoRules.allowsAi(allowAiForField(engine.secure, engine.learnsTyping), incognitoMode)), field.current)
        nextEnglish = null
    }
    /** The bar's ✓: finish the dictation, or start one again after a blocked or failed start. */
    private fun tapVoice() {
        if (bar == null) return
        when (capture.phase) {
            SpeechPhase.Idle -> beginVoice()
            SpeechPhase.Opening, SpeechPhase.Listening -> finishSpeech()
            SpeechPhase.Transcribing -> Unit
        }
    }
    /** Labs › Keyboard › Voice bar from the Hex menu: the menu's Voice only collapses the keys into the bar in this
     * field; the text, the cursor and the field stay, as does a dictation still transcribing. */
    internal fun collapseKeys() {
        if (!feedback.voiceBarFromMenu || engine.secure) return
        collapsed = true
        modeChanged(keepDictation = true)
    }
    /** The collapsed bar's Show keyboard: the keys again in the same field. A recording finishes as with ✓, so what
     * was said still goes in. */
    private fun expandKeys() {
        finishSpeech()
        collapsed = false
        modeChanged(keepDictation = true)
    }
    /** The bar's ✕: always leaves, even when an automatic leave only opened Android's picker. The collapsed bar's
     * first key is Show keyboard instead. */
    private fun cancelVoiceOnly() {
        if (bar?.collapsed == true) { expandKeys(); return }
        cancelSpeech()
        left = false
        leaveVoiceOnly()
    }
    /** The bar is done: back to the keyboard that opened it, or Android's picker when there is none. A picker
     * is not a leave (Hex is still up), so only ✕ asks again; its note never does. */
    private fun leaveVoiceOnly() {
        // The collapsed bar is the full keyboard's own: it stays, idle, for the next dictation.
        if (left || bar == null || bar?.collapsed == true || !isInputViewShown) return
        left = true
        bar?.removeCallbacks(pendingLeave)
        if (!switchToPreviousInputMethod()) getSystemService(InputMethodManager::class.java).showInputMethodPicker()
    }
    private fun showStatus(phase: SpeechPhase, note: String?) {
        // Hands-free dictation can outlast the display timeout; a hidden IME would cancel it.
        window?.window.keepAwake(phase)
        val spoken = speechNote(note)
        if (view?.assistantRequestOpen == true) {
            view?.assistantBarStatus(phase, spoken)
            if (phase == SpeechPhase.Idle) assistantSpeechTarget = null
            return
        }
        val voice = bar
        if (voice != null) {
            voice.status(phase, spoken ?: barText(phase))
            if (voice.collapsed) return
            // A failed dictation says so for a moment before the keyboard comes back, unless its text
            // already went back: the 1-minute stop inserts and then adds that note.
            if (spoken != null && phase == SpeechPhase.Idle && !left) {
                voice.removeCallbacks(pendingLeave)
                voice.postDelayed(pendingLeave, VOICE_NOTE_MS)
            }
            return
        }
        view?.status(phase, spoken ?: idleHint(), note != null)
    }
    /** The bar's line for [phase] when there is no note. */
    private fun barText(phase: SpeechPhase) = getString(when (phase) {
        SpeechPhase.Opening, SpeechPhase.Listening -> R.string.voice_only_listening
        SpeechPhase.Transcribing -> R.string.keyboard_transcribing
        SpeechPhase.Idle -> when {
            bar?.collapsed != true -> R.string.voice_only_hint
            kept?.let(::offerable) == true -> R.string.voice_bar_kept
            else -> R.string.voice_bar_hint
        }
    })
    private fun showLevel(level: Float) {
        bar?.setLevel(level); view?.setLevel(level)
    }
    /** Toggles temporary Incognito mode for the current session (learning, clipboard, screenshots, AppProfiles & AI all paused). */
    internal fun toggleIncognito() {
        incognitoMode = !incognitoMode
        engine.incognito = incognitoMode
        if (incognitoMode) {
            cancelAutoCheck(clearHistory = true)
            if (view?.assistantOpen == true || view?.assistantRequestOpen == true) view?.closeAssistant(configure = false)
            clearLiveClipState()
        }
        view?.toolsChanged()
        view?.refreshSpace()
    }

    /** A dictation's text, for the field it was spoken in ([spokenIn]): typed there even with the keyboard hidden, or
     * dropped when that field is gone. */
    private fun commitSpeech(text: String, heard: String, options: SpeechOptions, spokenIn: Int) {
        val target = assistantSpeechTarget
        if (target != null) {
            assistantSpeechTarget = null
            val q = target.get()
            if (q != null && q === engine.assistantQuery) q.insertText(text)
            return
        }
        if (field.takes(spokenIn, currentInputConnection != null, engine.secure)) insertSpoken(text, heard, options)
        else keep(text, heard, options, field.appOf(spokenIn))
        leaveVoiceOnly()
    }
    private fun commitSpeechWithId(requestId: Long, text: String, heard: String, options: SpeechOptions, spokenIn: Int) {
        val target = assistantSpeechTarget
        if (target != null) {
            assistantSpeechTarget = null
            val q = target.get()
            if (q != null && q === engine.assistantQuery) q.insertText(text)
            return
        }
        if (field.takes(spokenIn, currentInputConnection != null, engine.secure)) {
            insertSpoken(text, heard, options, spokenIn, requestId, text)
        } else keep(text, heard, options, field.appOf(spokenIn))
        leaveVoiceOnly()
    }
    private fun applyPolishedSpeech(
        requestId: Long,
        rawBody: String,
        polishedBody: String,
        heard: String?,
        options: SpeechOptions,
        spokenIn: Int,
    ) {
        if (!IncognitoRules.allowsAi(allowAiForField(engine.secure, engine.learnsTyping), incognitoMode) ||
            !field.takes(spokenIn, currentInputConnection != null, engine.secure)) return
        val applied = engine.replaceDictation(spokenIn, requestId, polishedBody)
        ly.anoma.hex.speech.aiDiag("polish apply: applied=$applied field=$spokenIn")
    }
    private fun insertSpoken(
        text: String,
        heard: String,
        options: SpeechOptions,
        fieldNumber: Int = field.current,
        requestId: Long = 0L,
        rawBody: String = text,
    ) {
        // Read now, so a toggle or text changed while it transcribed applies to this dictation. Hex's own
        // fields, such as Settings' practice box, never get the signature.
        val own = currentInputEditorInfo?.packageName == packageName
        val signed = if (own) null else Signature.append(text, preferences.signatureText, preferences.signature,
            preferences.signatureSameLine)
        engine.insertDictation(
            text = signed ?: text,
            language = if (options.translate) "en" else options.spoken.code,
            signature = signed != null,
            heard = heard,
            learn = options.learnFixes && preferences.learnFixes && !options.translate,
            field = fieldNumber,
            requestId = requestId,
            rawBody = rawBody,
            signatureText = preferences.signatureText,
            signatureSameLine = preferences.signatureSameLine,
        )
    }

    /** A dictation whose field went away, held in memory only for [KEPT_MS], never written to disk, the clipboard or a
     * log. The strip offers it once, in a field of the same app that isn't a password one; it goes when inserted,
     * dismissed, when that showing ends, or after [KEPT_MS]. Several join in the order they were spoken. */
    private class Kept(val text: String, val heard: String, val options: SpeechOptions, val app: String) {
        var offered = false
    }
    private var kept: Kept? = null
    private val main = Handler(Looper.getMainLooper())
    private val forgetKept = Runnable { dropKept() }
    private fun keep(text: String, heard: String, options: SpeechOptions, app: String?) {
        if (app == null) return
        val earlier = kept?.takeIf { it.app == app && !it.offered }
        kept = Kept(earlier?.let { it.text + " " + text } ?: text, earlier?.let { it.heard + " " + heard } ?: heard, options, app)
        main.removeCallbacks(forgetKept)
        main.postDelayed(forgetKept, KEPT_MS)
        offerKept()
    }
    private fun offerable(waiting: Kept) = !waiting.offered && isInputViewShown && currentInputConnection != null &&
        DictationField.offersKept(waiting.app, currentInputEditorInfo?.packageName, engine.secure)
    private fun offerKept() {
        val waiting = kept ?: return
        if (!offerable(waiting)) return
        // The collapsed bar has no strip: its line says a dictation waits, and Show keyboard offers it there.
        val voice = bar
        if (voice?.collapsed == true) { if (capture.phase == SpeechPhase.Idle) voice.status(SpeechPhase.Idle, barText(SpeechPhase.Idle)); return }
        val strip = view ?: return
        waiting.offered = true
        strip.notice(StripNotice(getString(R.string.keyboard_kept), getString(R.string.keyboard_kept_discard),
            tap = { insertKept(waiting) }, dismiss = { dropKept() }))
    }
    private fun insertKept(waiting: Kept) {
        if (kept !== waiting) return
        dropKept()
        if (currentInputConnection != null && DictationField.offersKept(waiting.app, currentInputEditorInfo?.packageName, engine.secure))
            insertSpoken(waiting.text, waiting.heard, waiting.options)
    }
    private fun dropKept() {
        val had = kept != null
        kept = null; main.removeCallbacks(forgetKept)
        // The collapsed bar's "dictation waiting" line goes with it.
        val voice = bar
        if (had && voice?.collapsed == true && capture.phase == SpeechPhase.Idle) voice.status(SpeechPhase.Idle, barText(SpeechPhase.Idle))
    }
    /** The keyboard goes away. Hidden with its field still there (an app hiding it, Back), a recording stops as with ✓
     * and its text still goes into that field; with the field gone ([fieldGone]), it stops the same way and its text is
     * kept to offer, never typed into another field. Either way the microphone closes now. A kept dictation the strip
     * already offered goes with this showing. */
    private fun leaveEditor(fieldGone: Boolean) {
        bar?.removeCallbacks(pendingLeave)
        viewing = false; watchClipboard()
        cancelAutoCheck(clearHistory = fieldGone)
        taken.clear()
        // The chord's Space may lift elsewhere: a later plain Space must neither be swallowed nor finish a dictation.
        shortcutDown = false; shortcutHolds = false
        clearInline(); view?.reset(); view?.cancelGestures(); engine.leave(); nextEnglish = null
        if (fieldGone) capture.leave() else finishSpeech()
        if (kept?.offered == true) { dropKept(); view?.notice(null) }
    }
    // Emoji search and the writing assistant's «اكتب لي» bar: Back closes them smoothly instead of hiding
    // the keyboard. Android 13+ delivers Back to the keyboard's window as a back callback; Android 12 sends the key.
    private fun handleBack(): Boolean {
        val v = view ?: return false
        return when {
            v.searchingEmoji -> { v.closeEmoji(); engine.letters(); true }
            v.clipboardSearchOpen -> { v.closeClipboardSearch(returnToClipboard = true); true }
            v.clipboardAddOpen -> { v.closeClipboardAdd(returnToClipboard = true); true }
            v.servicesOpen -> { v.closeServices(); true }
            v.assistantRequestOpen -> { v.closeAssistantRequest(returnToPanel = true); true }
            v.assistantOpen -> { v.backInPanel(); true }
            else -> false
        }
    }
    private val searchBack: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        android.window.OnBackInvokedCallback { handleBack() } else null
    private var backRegistered = false
    internal fun updateBackCallback() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val active = view?.searchingEmoji == true || view?.servicesOpen == true || view?.assistantOpen == true || view?.assistantRequestOpen == true || view?.clipboardSearchOpen == true || view?.clipboardAddOpen == true
        if (active == backRegistered) return
        val callback = searchBack as android.window.OnBackInvokedCallback
        val dispatcher = window?.onBackInvokedDispatcher ?: return
        if (active) {
            dispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY, callback)
            backRegistered = true
        } else {
            dispatcher.unregisterOnBackInvokedCallback(callback)
            backRegistered = false
        }
    }
    internal fun emojiSearchOpen(open: Boolean) { updateBackCallback() }
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && view?.let { it.searchingEmoji || it.servicesOpen || it.assistantOpen || it.assistantRequestOpen || it.clipboardSearchOpen || it.clipboardAddOpen } == true) {
            event.startTracking(); return true
        }
        // Labs › Keyboard › Hardware keyboard: Ctrl+Space (or the shortcut picked) dictates and, in a field Hex can
        // correct, letters, spaces and marks are typed through its own model; every other key stays the app's. The
        // lab off, no key is looked at.
        if (keysOfHardwareKeyboard()) {
            if (shortcutDown && keyCode == KeyEvent.KEYCODE_SPACE && event.repeatCount > 0) return true
            when (HardwareKeyboard.action(keyCode, event.metaState, event.unicodeChar, feedback.hardwareShortcut)) {
                HardwareKeyboard.Action.Dictate -> {
                    if (event.repeatCount == 0) {
                        shortcutDown = true
                        shortcutHolds = when (capture.phase) {
                            SpeechPhase.Idle, SpeechPhase.Transcribing -> beginSpeech() && feedback.hardwareShortcutHold
                            SpeechPhase.Opening, SpeechPhase.Listening -> { finishSpeech(); false }
                        }
                    }
                    taken.add(keyCode); return true
                }
                HardwareKeyboard.Action.Delete -> if (typesHardwareKeys()) {
                    engine.hardwareBackspace()
                    taken.add(keyCode); return true
                }
                HardwareKeyboard.Action.Finish -> engine.hardwareFinish()
                HardwareKeyboard.Action.Type -> if (typesHardwareKeys()) {
                    val char = event.unicodeChar.toChar()
                    val typed = when {
                        char.isLetter() -> engine.hardwareLetter(char.toString())
                        // A quote inside a word joins it, as the keys' own quote does.
                        char == '\'' || char == '"' -> { engine.quote(char); true }
                        else -> { engine.type(char.toString()); true }
                    }
                    if (typed) { taken.add(keyCode); return true }
                }
                HardwareKeyboard.Action.Pass -> Unit
            }
        }
        return super.onKeyDown(keyCode, event)
    }
    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && view?.let { it.searchingEmoji || it.servicesOpen || it.assistantOpen || it.assistantRequestOpen || it.clipboardSearchOpen || it.clipboardAddOpen } == true) {
            if (event.isTracking && !event.isCanceled) handleBack()
            return true
        }
        if (keyCode == KeyEvent.KEYCODE_SPACE && shortcutDown) {
            shortcutDown = false
            // Hold the shortcut to talk: held past the hold delay, letting go finishes; a tap stays hands-free.
            if (shortcutHolds && HardwareShortcut.held(event.eventTime - event.downTime,
                    feedback.holdSpaceMillis(ViewConfiguration.getLongPressTimeout().toLong()))) finishSpeech()
            shortcutHolds = false
        }
        if (taken.remove(keyCode)) return true
        return super.onKeyUp(keyCode, event)
    }
    /** A physical keyboard is attached and Labs › Keyboard › Hardware keyboard is on: its keys are Hex's to read. */
    private fun keysOfHardwareKeyboard(): Boolean = feedback.hardwareKeyboard &&
        HardwareKeyboard.attached(resources.configuration.keyboard)
    /** Whether Hex types a physical key into the editor itself: a field the model reads words and corrections for, and
     * never under the voice bar, which has no text to type into. */
    private fun typesHardwareKeys() = bar == null && engine.hardwareTyping
    override fun onFinishInputView(finishingInput: Boolean) {
        Updates.keyboardHidden()
        leaveEditor(finishingInput); super.onFinishInputView(finishingInput)
    }
    override fun onFinishInput() {
        Updates.keyboardHidden()
        field.finished(); fieldPackage = null; fieldId = 0
        leaveEditor(fieldGone = true); inField = false; super.onFinishInput()
    }
    // The keyboard dismissed: the next showing has its keys again (Labs › Keyboard › Voice bar from the Hex menu), or
    // the bar with Labs › Keyboard › Open as the voice bar on.
    override fun onWindowHidden() { Updates.keyboardHidden(); leaveEditor(fieldGone = false); collapsed = opensCollapsed(); super.onWindowHidden() }
    // The speech model is a few hundred MB while loaded; give it back on memory pressure or background/hidden trim
    // (Android 14+ delivers TRIM_MEMORY_UI_HIDDEN and TRIM_MEMORY_BACKGROUND rather than RUNNING_*).
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW) {
            ClipboardHistory.trimThumbCache()
            SpeechModel.releaseSoon()
        }
    }
    override fun onDestroy() {
        BankSwitch.unregisterLiveIme(this)
        Updates.keyboardHidden()
        dropKept()
        main.removeCallbacks(clearImageNotice)
        cancelAutoCheck(clearHistory = true)
        getSharedPreferences("typing", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(typingChanged)
        getSharedPreferences("ai", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(aiChanged)
        assistantController.close()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            (searchBack as? android.window.OnBackInvokedCallback)?.let { cb ->
                window?.onBackInvokedDispatcher?.unregisterOnBackInvokedCallback(cb)
            }
            backRegistered = false
        }
        contentResolver.unregisterContentObserver(dictionaryChanged); words.shutdownNow()
        if (imeObserverRegistered) {
            runCatching { contentResolver.unregisterContentObserver(imeDefaultObserver) }
            imeObserverRegistered = false
        }
        viewing = false; watchClipboard()
        clipKeeper.stop()
        ClipboardHistory.changed = null; expiry.removeCallbacks(expire); awaitExpiry(false)
        bar?.removeCallbacks(pendingLeave)
        view?.cancelGestures(); view = null; bar = null; engine.surface = null; capture.close(); super.onDestroy()
    }

    private companion object {
        /** A failed voice-only dictation's note stays this long before the keyboard comes back. */
        const val VOICE_NOTE_MS = 1_200L
        /** How long a dictation whose field went away waits, in memory only, to be offered. */
        const val KEPT_MS = 120_000L
        /** Labs › Keyboard › Learn new words' line gives the strip back after this long. */
        const val LEARNED_NOTICE_MS = 4_000L
        /** Clipboard keys' Copy reads this much either side of the cursor from an editor with no extracted text. */
        const val COPY_FALLBACK_CHARS = 10_000
    }
}
