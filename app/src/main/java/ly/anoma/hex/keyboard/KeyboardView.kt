package ly.anoma.hex.keyboard

import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import androidx.core.view.children
import androidx.core.view.doOnPreDraw
import ly.anoma.hex.R
import ly.anoma.hex.speech.SpeechPhase
import ly.anoma.hex.typing.Suggestion
import ly.anoma.hex.typing.TypingPreferences
import kotlin.math.roundToInt

/** The keyboard's root view: the strip, then the keys, the 3×3 Services Hub, the Hex menu or the assistant in their place. */
internal class KeyboardView(context: Context, private val ime: HexKeyboard, val compact: Boolean = false) : LinearLayout(context), KeyboardSurface {
    /** Keyboard › Themes & appearance as these keys were built: any change builds a new view. */
    val paints = KeyPaints(context, ime.feedback.drawnKeyColor, ime.feedback.keyCornerStyle.cornerDp,
        ime.feedback.keyShadow, ime.feedback.keyboardFont.usePlex)
    private val feedback = LetterFeedback(this, paints)
    /** The rows' height these keys were built at (Settings › Keyboard › Height, or Labs › Keyboard › Custom height,
     * on this screen). */
    private val size = KeySize.of(resources, ime.feedback.heightShare)
    private val strip = StripView(context, ime, this, compact)
    private val keys = KeyPlaneView(context, ime, this, feedback, size)
    private val servicesHub: ServicesHubView
    private val menu: SpeechMenu
    private val assistant: AssistantPanel
    private val assistantBar: AssistantRequestBar
    private val clipboardSearchBar: ClipboardSearchView
    private var phase = SpeechPhase.Idle
    val lastPhase get() = phase
    /** Where the key held for More characters was, so TalkBack's focus can go back to it. */
    private var heldAt: IntArray? = null
    private val buildAppearance = BuildAppearance(
        color = ime.feedback.drawnKeyColor,
        cornerDp = ime.feedback.keyCornerStyle.cornerDp,
        keyShadow = ime.feedback.keyShadow,
        usePlex = ime.feedback.keyboardFont.usePlex,
        bottomExtraDp = ime.feedback.keyboardBottomSpace.extraDp,
        dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES,
        dynamicSeed = dynamicSeed(context, ime.feedback.drawnKeyColor),
    )

    private data class BuildAppearance(
        val color: ly.anoma.hex.keyboard.KeyColor,
        val cornerDp: Float,
        val keyShadow: Boolean,
        val usePlex: Boolean,
        val bottomExtraDp: Float,
        val dark: Boolean,
        val dynamicSeed: Int,
    )

    init {
        orientation = VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            if (paddingLeft != bars.left || paddingRight != bars.right || paddingBottom != bars.bottom) {
                setPadding(bars.left, 0, bars.right, bars.bottom)
                post { requestLayout() }
            }
            insets
        }
        val topRadius = 18f * resources.displayMetrics.density
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(paints.background)
            cornerRadii = floatArrayOf(topRadius, topRadius, topRadius, topRadius, 0f, 0f, 0f, 0f)
        }

        addView(strip, LayoutParams(LayoutParams.MATCH_PARENT, strip.stripHeight))
        assistantBar = AssistantRequestBar(
            context,
            paints,
            submit = { prompt -> closeAssistantRequest(returnToPanel = true); assistant.runWriteRequest(prompt) },
            close = { closeAssistantRequest(returnToPanel = true) },
            copy = { text -> ime.copyAssistantResult(text) },
            paste = { ime.readAssistantClipboard()?.let { ime.engine.assistantQuery?.insertText(it) } },
            hexTap = { ime.toggleAssistantSpeech() },
            hexHoldStart = { ime.beginAssistantSpeech() },
            hexHoldEnd = { ime.finishSpeech() },
            hexCancel = { ime.cancelAssistantSpeech() },
        ).apply { visibility = GONE }
        addView(assistantBar, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        clipboardSearchBar = ClipboardSearchView(
            context,
            paints,
            pick = { item ->
                val out = if (ime.feedback.smartPasteCleanLinks) SmartPaste.smartTransform(item.text, cleanLinks = true) else item.text
                closeClipboardSearch(returnToClipboard = false)
                ime.pasteCopied(out)
            },
            clearQuery = { ime.engine.clipboardQuery?.clear() },
            close = { closeClipboardSearch(returnToClipboard = true) },
        ).apply { visibility = GONE }
        addView(clipboardSearchBar, LayoutParams(LayoutParams.MATCH_PARENT, dpToPxFloor(92)))
        addView(keys, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        if (compact) keys.visibility = GONE
        servicesHub = ServicesHubView(context, ime, this, paints, ::closeServices).apply { visibility = GONE }
        addView(servicesHub, LayoutParams(-1, keys.menuHeight))
        menu = SpeechMenu(context, ime, paints, strip::title, ::closeMenu, ::openClipboardSearch).apply { visibility = GONE }
        addView(menu, LayoutParams(-1, keys.menuHeight))
        assistant = AssistantPanel(context, ime, paints,
            openRequestBar = { openAssistantRequest() },
            close = { closeAssistant() }).apply { visibility = GONE }
        addView(assistant, LayoutParams(-1, keys.menuHeight))
        status(SpeechPhase.Idle, if (compact) ime.feedback.hardwareShortcut.hint(context)
            else context.getString(R.string.keyboard_hint_hold))
    }

    /** Whether these keys are still the size Settings asks for: a new height needs a new view. */
    fun sized(share: Float) = size.share == share
    fun colored(color: ly.anoma.hex.keyboard.KeyColor) = paints.color == color
    /** Whether the theme, shape, font, shadow, bottom spacing and night mode all match the current preferences. */
    fun appearanceMatches(prefs: TypingPreferences, dark: Boolean): Boolean {
        val want = BuildAppearance(
            color = prefs.drawnKeyColor,
            cornerDp = prefs.keyCornerStyle.cornerDp,
            keyShadow = prefs.keyShadow,
            usePlex = prefs.keyboardFont.usePlex,
            bottomExtraDp = prefs.keyboardBottomSpace.extraDp,
            dark = dark,
            dynamicSeed = dynamicSeed(context, prefs.drawnKeyColor),
        )
        return want == buildAppearance
    }

    private companion object {
        fun dynamicSeed(context: Context, color: ly.anoma.hex.keyboard.KeyColor): Int =
            if (color == ly.anoma.hex.keyboard.KeyColor.Dynamic) {
                runCatching { context.getColor(android.R.color.system_accent1_500) }.getOrDefault(0)
            } else 0
    }

    fun stripPageContext(page: KeyboardPage) = strip.setPageContext(page)

    override fun showPage(page: KeyboardPage) {
        keys.showPage(page)
        resizeMenu()
        val title = context.getString(R.string.keyboard_pane, page.language.label)
        if (accessibilityPaneTitle != title) accessibilityPaneTitle = title
    }
    fun refreshSpace() = keys.refreshSpace()
    override fun shown(slots: List<Suggestion?>) = strip.suggestions(slots)
    override fun undoDictation(shown: Boolean) = strip.undo(shown)
    override fun calcResult(offer: CalcOffer?) = strip.calcResult(offer)
    override fun undoDelete(shown: Boolean) = strip.undoDelete(shown)
    override fun toolsChanged() = strip.update()
    fun autoCheck(suggestion: String?) = strip.autoCheck(suggestion)
    fun updateBadge(badge: ly.anoma.hex.updates.Updates.KeyboardBadge?) = strip.updateBadge(badge)
    fun notice(notice: StripNotice?) = strip.notice(notice)
    val shownNotice get() = strip.shownNotice
    fun inlineSuggestions(unpinned: List<View>, pinned: List<View>) =
        strip.inlineSuggestions(unpinned, pinned)

    val servicesOpen get() = servicesHub.visibility == VISIBLE

    fun openServices() {
        if (compact || strip.recording) return
        closeClipboardSearch(returnToClipboard = false)
        closeMenu(configure = false); closeEmoji(); closeAssistant(configure = false)
        CoachTips.markUsed(context, CoachTip.ServicesHub)
        ime.engine.clearForDictation()
        resizeMenu()
        keys.visibility = GONE; menu.visibility = GONE; assistant.visibility = GONE; servicesHub.visibility = VISIBLE
        strip.choosing = true; strip.menuOpened(); strip.title(context.getString(R.string.services_hub_title)); strip.update()
        servicesHub.fill()
        ime.assistantUiChanged()
    }

    fun closeServices(configure: Boolean = true) {
        if (!servicesOpen) return
        servicesHub.visibility = GONE; keys.visibility = VISIBLE
        strip.choosing = false; strip.menuClosed(); keys.refreshSpace()
        if (configure) ime.engine.configureTyping(keepWord = true)
        strip.update()
        ime.assistantUiChanged()
    }

    fun toggleServices() { if (servicesOpen) closeServices() else openServices() }

    fun openEmoji() {
        if (compact || strip.recording) return
        closeClipboardSearch(returnToClipboard = false)
        closeServices(configure = false); closeMenu(); closeAssistant(configure = false); ime.engine.clearForDictation()
        strip.visibility = GONE; keys.openEmoji(strip.stripHeight)
    }
    val searchingEmoji get() = keys.emojiOpen && keys.searching
    fun closeEmoji() {
        if (!keys.emojiOpen) return
        keys.closeEmoji(); strip.visibility = VISIBLE; strip.update()
    }
    private fun resizeMenu() {
        val height = keys.menuHeight
        servicesHub.layoutParams?.let { if (it.height != height) { it.height = height; servicesHub.layoutParams = it } }
        menu.layoutParams?.let { if (it.height != height) { it.height = height; menu.layoutParams = it } }
        assistant.layoutParams?.let { if (it.height != height) { it.height = height; assistant.layoutParams = it } }
    }
    val assistantOpen get() = assistant.visibility == VISIBLE
    val assistantRequestOpen get() = assistantBar.visibility == VISIBLE
    fun openAssistant() {
        if (compact || strip.recording || !ime.assistantReady || ime.engine.secure || !ime.engine.learnsTyping) return
        closeClipboardSearch(returnToClipboard = false)
        closeServices(configure = false); closeMenu(configure = false); closeEmoji()
        if (assistantBar.visibility == VISIBLE || ime.engine.assistantQuery != null) {
            ime.engine.askAssistant(null); assistantBar.visibility = GONE; strip.visibility = VISIBLE
        }
        ime.engine.clearForDictation()
        resizeMenu()
        keys.visibility = GONE; menu.visibility = GONE; servicesHub.visibility = GONE; assistant.visibility = VISIBLE
        strip.choosing = true; strip.menuOpened(); strip.title(context.getString(R.string.ai_assistant_title)); strip.update()
        assistant.open()
        ime.assistantUiChanged()
    }
    fun openAssistantWithTool(toolId: String) {
        if (compact || strip.recording || !ime.assistantReady || ime.engine.secure || !ime.engine.learnsTyping) return
        closeClipboardSearch(returnToClipboard = false)
        closeServices(configure = false); closeMenu(configure = false); closeEmoji()
        if (assistantBar.visibility == VISIBLE || ime.engine.assistantQuery != null) {
            ime.engine.askAssistant(null); assistantBar.visibility = GONE; strip.visibility = VISIBLE
        }
        ime.engine.clearForDictation()
        resizeMenu()
        keys.visibility = GONE; menu.visibility = GONE; servicesHub.visibility = GONE; assistant.visibility = VISIBLE
        strip.choosing = true; strip.menuOpened(); strip.title(context.getString(R.string.ai_assistant_title)); strip.update()
        assistant.openAndRunTool(toolId)
        ime.assistantUiChanged()
    }
    fun closeAssistant(configure: Boolean = true) {
        ime.cancelAssistant()
        if (!assistantOpen && !assistantRequestOpen && ime.engine.assistantQuery == null) return
        if (assistantBar.visibility == VISIBLE || ime.engine.assistantQuery != null) {
            ime.engine.askAssistant(null); assistantBar.visibility = GONE; strip.visibility = VISIBLE
        }
        assistant.reset()
        if (assistant.visibility == VISIBLE) {
            assistant.visibility = GONE; keys.visibility = VISIBLE; strip.visibility = VISIBLE
            strip.choosing = false; strip.menuClosed()
        } else if (strip.visibility == GONE && !keys.emojiOpen) {
            strip.visibility = VISIBLE
        }
        keys.refreshSpace()
        if (configure) ime.engine.configureTyping(keepWord = true)
        strip.update()
        ime.assistantUiChanged()
    }
    fun assistantBarStatus(phase: SpeechPhase, note: String?) = assistantBar.speechStatus(phase, note)
    fun openAssistantRequest() {
        if (compact || strip.recording) return
        closeServices(configure = false); closeMenu(configure = false); closeEmoji()
        ime.engine.clearForDictation()
        assistant.visibility = GONE; keys.visibility = VISIBLE; strip.visibility = GONE
        assistantBar.visibility = VISIBLE
        assistantBar.speechStatus(SpeechPhase.Idle, null)
        strip.choosing = false; strip.menuClosed(); strip.update()
        ime.engine.askAssistant(AssistantQuery(
            changed = { assistantBar.show(it) },
            submit = { prompt -> closeAssistantRequest(returnToPanel = true); assistant.runWriteRequest(prompt) },
        ))
        assistantBar.show("")
        ime.assistantUiChanged()
    }
    fun closeAssistantRequest(returnToPanel: Boolean = true) {
        if (ime.dictatingForAssistant) ime.cancelAssistantSpeech()
        if (assistantBar.visibility != VISIBLE && ime.engine.assistantQuery == null) return
        ime.engine.askAssistant(null)
        assistantBar.visibility = GONE; strip.visibility = VISIBLE
        if (returnToPanel) {
            keys.visibility = GONE; assistant.visibility = VISIBLE
            strip.choosing = true; strip.menuOpened(); strip.title(context.getString(R.string.ai_assistant_title)); strip.update()
        } else {
            keys.visibility = VISIBLE
            strip.choosing = false; strip.menuClosed(); strip.update()
        }
        ime.assistantUiChanged()
    }
    fun backInPanel() {
        when {
            clipboardSearchOpen -> closeClipboardSearch(returnToClipboard = true)
            servicesOpen -> closeServices()
            menu.visibility == VISIBLE -> menu.back()
            assistant.visibility == VISIBLE -> assistant.handleBack()
        }
    }
    fun closePanel() {
        when {
            clipboardSearchOpen -> closeClipboardSearch(returnToClipboard = true)
            servicesOpen -> closeServices()
            menu.visibility == VISIBLE -> closeMenu()
            assistantOpen || assistantRequestOpen -> closeAssistant()
        }
    }
    fun openMenu() {
        if (compact || strip.recording) return
        closeClipboardSearch(returnToClipboard = false)
        closeServices(configure = false); closeEmoji(); closeAssistant(configure = false)
        resizeMenu()
        keys.visibility = GONE; servicesHub.visibility = GONE; menu.visibility = VISIBLE
        strip.choosing = true; strip.menuOpened(); menu.home(); strip.update()
    }
    fun openLanguageMenu() { openMenu(); menu.language() }
    fun openClipboard() { openMenu(); if (menu.visibility == VISIBLE) menu.clipboardPage(direct = true) }

    val clipboardSearchOpen get() = clipboardSearchBar.visibility == VISIBLE

    fun openClipboardSearch() {
        if (compact || strip.recording || ime.engine.secure) return
        closeMenu(configure = false)
        ime.engine.clearForDictation()
        menu.visibility = GONE; keys.visibility = VISIBLE; strip.visibility = GONE
        clipboardSearchBar.visibility = VISIBLE
        clipboardSearchBar.setBarHeight(strip.stripHeight)
        strip.choosing = false; strip.menuClosed(); strip.update()
        ime.engine.searchClipboard(ClipboardQuery(
            changed = { q ->
                val matches = ClipboardRules.search(ClipboardHistory.items(context), q)
                clipboardSearchBar.show(q, matches)
            },
            done = { closeClipboardSearch(returnToClipboard = true) },
        ))
        clipboardSearchBar.show("", emptyList())
        ime.assistantUiChanged()
    }

    fun closeClipboardSearch(returnToClipboard: Boolean = true) {
        if (!clipboardSearchOpen && ime.engine.clipboardQuery == null) return
        ime.engine.searchClipboard(null)
        clipboardSearchBar.visibility = GONE
        if (returnToClipboard) {
            strip.visibility = VISIBLE
            openClipboard()
        } else {
            strip.visibility = VISIBLE
            keys.visibility = VISIBLE
            strip.choosing = false; strip.menuClosed(); strip.update()
        }
        ime.assistantUiChanged()
    }
    fun openAccents(accents: List<String>, from: View) {
        closeServices(configure = false)
        openMenu()
        if (menu.visibility != VISIBLE) return
        heldAt = IntArray(2).also(from::getLocationInWindow).let { intArrayOf(it[0] + from.width / 2, it[1] + from.height / 2) }
        menu.accents(accents) { accent -> closeMenu(); ime.engine.type(LetterFeedback.stripDottedCircle(accent)) }
    }
    fun backInMenu() { if (servicesOpen) closeServices() else if (menu.visibility == VISIBLE) menu.back() }
    fun closeMenu(configure: Boolean = true) {
        if (menu.visibility != VISIBLE) return
        menu.visibility = GONE; keys.visibility = VISIBLE
        strip.choosing = false; strip.menuClosed(); keys.refreshSpace()
        if (configure) ime.engine.configureTyping(keepWord = true)
        strip.update()
        val at = heldAt ?: return
        heldAt = null
        keys.doOnPreDraw {
            fun find(v: View): View? = if (v is KeyCap && v.isShown && Rect().also { v.getGlobalVisibleRect(it) }.contains(at[0], at[1])) v
                else (v as? ViewGroup)?.children?.firstNotNullOfOrNull(::find)
            find(keys)?.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        }
    }
    fun status(phase: SpeechPhase, hint: String, note: Boolean = false) {
        cue(this.phase, phase); this.phase = phase
        val idle = phase == SpeechPhase.Idle
        strip.prepare(phase, hint)
        if (!idle && !ime.dictatingForAssistant) { heldAt = null; closeClipboardSearch(returnToClipboard = false); closeServices(configure = false); closeMenu(); closeAssistant(configure = false) }
        strip.status(phase, hint, menu.visibility == VISIBLE || assistantOpen || servicesOpen || clipboardSearchOpen, note)
        if (idle) keys.refreshSpace()
        strip.update()
    }
    private fun cue(from: SpeechPhase, to: SpeechPhase) {
        fun recording(p: SpeechPhase) = p == SpeechPhase.Opening || p == SpeechPhase.Listening
        val cue = when {
            !recording(from) && recording(to) -> Tap.Start
            recording(from) && !recording(to) -> Tap.End
            else -> return
        }
        tap(context, ime.feedback.haptics, cue)
    }
    fun hexKeySideChanged() = strip.placeHexKey()
    fun setLevel(value: Float) = strip.setLevel(value)
    fun flushRollover() = keys.flushRollover()
    fun cancelGestures() { strip.cancelGestures(); keys.cancelGestures() }
    fun reset() { heldAt = null; closeClipboardSearch(returnToClipboard = false); closeServices(configure = false); closeMenu(configure = false); closeEmoji(); closeAssistant(configure = false); strip.autoCheck(null) }

    private fun dpToPxFloor(dp: Int): Int = (dp * resources.displayMetrics.density).roundToInt()
}
