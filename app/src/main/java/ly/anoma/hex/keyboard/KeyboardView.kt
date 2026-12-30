package ly.anoma.hex.keyboard

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.Rect
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.children
import androidx.core.view.doOnPreDraw
import ly.anoma.hex.R
import ly.anoma.hex.speech.SpeechPhase
import ly.anoma.hex.typing.Suggestion
import ly.anoma.hex.typing.TypingPreferences
import ly.anoma.hex.useKeyFont
import kotlin.math.roundToInt

/** The keyboard's root view: the strip, then the keys, the 3×3 Services Hub, the Hex menu or the assistant in their place,
 * wrapped in a frame so One-Handed (docked + trackpad side panel), Smooth Split, and the top-bar language pill can animate fluidly. */
internal class KeyboardView(context: Context, private val ime: HexKeyboard, val compact: Boolean = false) : FrameLayout(context), KeyboardSurface {
    /** Keyboard › Themes & appearance as these keys were built: any change builds a new view. */
    val paints = KeyPaints(context, ime.feedback.drawnKeyColor, ime.feedback.keyCornerStyle.cornerDp,
        ime.feedback.keyShadow, ime.feedback.keyboardFont.usePlex, ime.feedback.keyTextScale.factor)
    private val feedback = LetterFeedback(this, paints)
    /** The rows' height these keys were built at (Settings › Keyboard › Height, or Labs › Keyboard › Custom height,
     * on this screen). */
    private val size = KeySize.of(resources, ime.feedback.heightShare)
    private val strip = StripView(context, ime, this, compact)
    private val keys = KeyPlaneView(context, ime, this, feedback, size)
    private val stage = LinearLayout(context)
    private val oneHandedPanel = OneHandedPanelView(context, ime, paints)
    private val languagePill = LanguagePillView(context, paints)
    private var curWidthFraction = 1f
    private var curStartFraction = 0f
    private var curSplitFraction = 0f
    private var curSideAlpha = 0f
    private var targetShape = KeyboardShape.Normal
    private val shapeGesture = KeyboardShapeGesture(resources.displayMetrics.density)
    private var gestureIntercepting = false
    private var gestureSelfDown = false
    private var shapeAnim: ValueAnimator? = null
    private var stageLeft = 0
    private var stageTop = 0
    private var stageWidth = 0
    private var stageHeight = 0
    private val servicesHub: ServicesHubView
    private val menu: SpeechMenu
    private val assistant: AssistantPanel
    private val assistantBar: AssistantRequestBar
    private val clipboardSearchBar: ClipboardSearchView
    private val clipboardAddBar: ClipboardAddView
    private var phase = SpeechPhase.Idle
    val lastPhase get() = phase
    /** Where the key held for More characters was, so TalkBack's focus can go back to it. */
    private var heldAt: IntArray? = null
    private val buildAppearance = BuildAppearance(
        color = ime.feedback.drawnKeyColor,
        cornerDp = ime.feedback.keyCornerStyle.cornerDp,
        keyShadow = ime.feedback.keyShadow,
        usePlex = ime.feedback.keyboardFont.usePlex,
        textScale = ime.feedback.keyTextScale.factor,
        bottomExtraDp = ime.feedback.keyboardBottomSpace.extraDp,
        dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES,
        dynamicSeed = dynamicSeed(context, ime.feedback.drawnKeyColor),
    )

    private data class BuildAppearance(
        val color: ly.anoma.hex.keyboard.KeyColor,
        val cornerDp: Float,
        val keyShadow: Boolean,
        val usePlex: Boolean,
        val textScale: Float,
        val bottomExtraDp: Float,
        val dark: Boolean,
        val dynamicSeed: Int,
    )

    init {
        stage.orientation = LinearLayout.VERTICAL
        stage.layoutDirection = View.LAYOUT_DIRECTION_LTR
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
        clipChildren = false

        addView(stage, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        stage.addView(strip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, strip.stripHeight))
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
        stage.addView(assistantBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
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
        stage.addView(clipboardSearchBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpToPxFloor(92)))
        clipboardAddBar = ClipboardAddView(
            context,
            paints,
            save = { text, pin ->
                ClipboardHistory.addExplicitText(context, text.trim(), pinned = pin)
                closeClipboardAdd(returnToClipboard = true)
            },
            clearQuery = { ime.engine.clipboardAddQuery?.clear() },
            close = { closeClipboardAdd(returnToClipboard = true) },
        ).apply { visibility = GONE }
        stage.addView(clipboardAddBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpToPxFloor(50)))
        stage.addView(keys, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        if (compact) keys.visibility = GONE
        servicesHub = ServicesHubView(context, ime, this, paints, ::closeServices).apply { visibility = GONE }
        stage.addView(servicesHub, LinearLayout.LayoutParams(-1, keys.menuHeight))
        menu = SpeechMenu(context, ime, paints, strip::title, ::closeMenu, ::openClipboardSearch, ::openClipboardAdd).apply { visibility = GONE }
        stage.addView(menu, LinearLayout.LayoutParams(-1, keys.menuHeight))
        assistant = AssistantPanel(context, ime, paints,
            openRequestBar = { openAssistantRequest() },
            close = { closeAssistant() }).apply { visibility = GONE }
        stage.addView(assistant, LinearLayout.LayoutParams(-1, keys.menuHeight))

        oneHandedPanel.initHeight(keys.menuHeight)
        oneHandedPanel.visibility = GONE
        oneHandedPanel.alpha = 0f
        addView(oneHandedPanel, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        languagePill.visibility = GONE
        addView(languagePill, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin = dpToPxFloor(4)
        })

        status(SpeechPhase.Idle, if (compact) ime.feedback.hardwareShortcut.hint(context)
            else context.getString(R.string.keyboard_hint_hold))
        applyShapeInstant(if (compact) KeyboardShape.Normal else ime.feedback.keyboardShape)
        strip.onCollapseChanged = { collapsed ->
            stripCollapsedByNoBar = collapsed
            updateStripVisibility()
        }
    }

    private var stripCollapsedByNoBar = false
    private var stripHiddenByPanel = false
    private fun updateStripVisibility() {
        if (compact) return
        strip.visibility = if (stripHiddenByPanel || stripCollapsedByNoBar) GONE else VISIBLE
    }
    private fun setStripHiddenByPanel(hidden: Boolean) {
        stripHiddenByPanel = hidden
        updateStripVisibility()
    }

    /** Whether these keys are still the size Settings asks for: a new height needs a new view. */
    fun sized(share: Float) = size.share == share
    fun colored(color: ly.anoma.hex.keyboard.KeyColor) = paints.color == color
    private val isLandscape get() = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    private val splitGapPx get() = (width * KeyboardShapeMath.splitGapShare(isLandscape)).roundToInt()

    fun showLanguagePill(label: String) {
        if (!compact) languagePill.show(label)
    }

    /** Smoothly animates between Full, One-Handed (Left/Right + trackpad), and Split at 60/120fps. */
    fun setKeyboardShape(shape: KeyboardShape, animate: Boolean = true) {
        val target = if (compact) KeyboardShape.Normal else shape
        if (animate && shapeAnim?.isRunning == true && target == targetShape) return
        targetShape = target
        val targetW = KeyboardShapeMath.dockWidthFraction(target, isLandscape)
        val targetStart = KeyboardShapeMath.dockStartFraction(target, isLandscape)
        val targetSplit = if (target == KeyboardShape.Split) 1f else 0f
        val targetSideAlpha = if (target.isOneHanded) 1f else 0f
        shapeAnim?.cancel()
        if (!animate) {
            applyShapeInstant(target)
            return
        }
        val startW = curWidthFraction
        val startStart = curStartFraction
        val startSplit = curSplitFraction
        val startSide = curSideAlpha
        if (target.isOneHanded && oneHandedPanel.visibility != VISIBLE) {
            oneHandedPanel.updateState(ime.engine.secure)
            oneHandedPanel.visibility = VISIBLE
        }
        val crossDock = startSide > 0.01f && targetSideAlpha > 0.01f && kotlin.math.abs(startStart - targetStart) > 0.01f
        val anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 260L
            interpolator = PathInterpolator(0.22f, 1f, 0.36f, 1f)
            addUpdateListener { a ->
                val t = a.animatedValue as Float
                curWidthFraction = startW + (targetW - startW) * t
                curStartFraction = startStart + (targetStart - startStart) * t
                curSplitFraction = startSplit + (targetSplit - startSplit) * t
                curSideAlpha = if (crossDock) kotlin.math.abs(2f * t - 1f) else startSide + (targetSideAlpha - startSide) * t
                oneHandedPanel.alpha = curSideAlpha
                keys.setSplitFraction(curSplitFraction, splitGapPx)
                requestLayout()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (shapeAnim !== animation) return
                    if (targetSideAlpha == 0f) oneHandedPanel.visibility = GONE
                    else oneHandedPanel.updateState(ime.engine.secure)
                    keys.setSplitFraction(targetSplit, splitGapPx)
                    requestLayout()
                }
            })
            start()
        }
        shapeAnim = anim
    }

    private fun applyShapeInstant(shape: KeyboardShape) {
        shapeAnim?.cancel()
        shapeGesture.reset()
        gestureIntercepting = false
        gestureSelfDown = false
        targetShape = shape
        curWidthFraction = KeyboardShapeMath.dockWidthFraction(shape, isLandscape)
        curStartFraction = KeyboardShapeMath.dockStartFraction(shape, isLandscape)
        curSplitFraction = if (shape == KeyboardShape.Split) 1f else 0f
        curSideAlpha = if (shape.isOneHanded) 1f else 0f
        oneHandedPanel.alpha = curSideAlpha
        oneHandedPanel.visibility = if (shape.isOneHanded) VISIBLE else GONE
        if (shape.isOneHanded) oneHandedPanel.updateState(ime.engine.secure)
        keys.setSplitFraction(curSplitFraction, splitGapPx)
        requestLayout()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val pw = MeasureSpec.getSize(widthMeasureSpec)
        val innerW = (pw - paddingLeft - paddingRight).coerceAtLeast(0)
        val stageW = (innerW * curWidthFraction).roundToInt().coerceAtLeast(1)
        val stageHeightSpec = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
            val innerH = (MeasureSpec.getSize(heightMeasureSpec) - paddingTop - paddingBottom).coerceAtLeast(0)
            MeasureSpec.makeMeasureSpec(innerH, MeasureSpec.EXACTLY)
        } else {
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        }
        stage.measure(MeasureSpec.makeMeasureSpec(stageW, MeasureSpec.EXACTLY), stageHeightSpec)
        val stageMh = stage.measuredHeight
        if (oneHandedPanel.visibility != GONE) {
            val panelW = (innerW - stageW).coerceAtLeast(0)
            oneHandedPanel.measure(
                MeasureSpec.makeMeasureSpec(panelW, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(stageMh, MeasureSpec.EXACTLY),
            )
        }
        val childWidthSpec = MeasureSpec.makeMeasureSpec(innerW, MeasureSpec.AT_MOST)
        val childHeightSpec = MeasureSpec.makeMeasureSpec(stageMh, MeasureSpec.AT_MOST)
        languagePill.measure(childWidthSpec, childHeightSpec)
        val totalH = stageMh + paddingTop + paddingBottom
        val measuredH = when (MeasureSpec.getMode(heightMeasureSpec)) {
            MeasureSpec.EXACTLY -> MeasureSpec.getSize(heightMeasureSpec)
            MeasureSpec.AT_MOST -> totalH.coerceAtMost(MeasureSpec.getSize(heightMeasureSpec))
            else -> totalH
        }
        setMeasuredDimension(pw, measuredH)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val pw = right - left; val ph = bottom - top
        val innerW = (pw - paddingLeft - paddingRight).coerceAtLeast(0)
        val innerH = (ph - paddingTop - paddingBottom).coerceAtLeast(0)
        val w = stage.measuredWidth
        val x = paddingLeft + (innerW * curStartFraction).roundToInt()
        stageLeft = x; stageTop = paddingTop; stageWidth = w; stageHeight = innerH
        val stageMh = stage.measuredHeight
        stage.layout(x, paddingTop, x + w, paddingTop + stageMh)
        if (oneHandedPanel.visibility != GONE) {
            val dockRight = curStartFraction > (1f - curWidthFraction) * 0.5f
            val panelW = oneHandedPanel.measuredWidth
            val px = if (dockRight) paddingLeft else x + w
            oneHandedPanel.layout(px, paddingTop, px + panelW, paddingTop + stageMh)
        }
        val lw = languagePill.measuredWidth
        val lh = languagePill.measuredHeight
        if (lw > 0 && lh > 0) {
            val lx = paddingLeft + (innerW - lw) / 2
            val ly = paddingTop + dpToPxFloor(4)
            languagePill.layout(lx, ly, lx + lw, ly + lh)
        }
    }
    /** Whether the theme, shape, font, shadow, bottom spacing and night mode all match the current preferences. */
    fun appearanceMatches(prefs: TypingPreferences, dark: Boolean): Boolean {
        val want = BuildAppearance(
            color = prefs.drawnKeyColor,
            cornerDp = prefs.keyCornerStyle.cornerDp,
            keyShadow = prefs.keyShadow,
            usePlex = prefs.keyboardFont.usePlex,
            textScale = prefs.keyTextScale.factor,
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
        closeClipboardAdd(returnToClipboard = false)
        closeMenu(configure = false); closeEmoji(); closeAssistant(configure = false)
        CoachTips.markUsed(context, CoachTip.ServicesHub)
        ime.engine.clearForDictation()
        resizeMenu()
        setStripHiddenByPanel(false)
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
        setStripHiddenByPanel(true); keys.openEmoji(strip.stripHeight)
    }
    val searchingEmoji get() = keys.emojiOpen && keys.searching
    fun closeEmoji() {
        if (!keys.emojiOpen) return
        keys.closeEmoji(); setStripHiddenByPanel(false); strip.update()
    }
    private fun resizeMenu() {
        val height = keys.menuHeight
        oneHandedPanel.initHeight(height)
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
            ime.engine.askAssistant(null); assistantBar.visibility = GONE; setStripHiddenByPanel(false)
        }
        ime.engine.clearForDictation()
        resizeMenu()
        setStripHiddenByPanel(false)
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
            ime.engine.askAssistant(null); assistantBar.visibility = GONE; setStripHiddenByPanel(false)
        }
        ime.engine.clearForDictation()
        resizeMenu()
        setStripHiddenByPanel(false)
        keys.visibility = GONE; menu.visibility = GONE; servicesHub.visibility = GONE; assistant.visibility = VISIBLE
        strip.choosing = true; strip.menuOpened(); strip.title(context.getString(R.string.ai_assistant_title)); strip.update()
        assistant.openAndRunTool(toolId)
        ime.assistantUiChanged()
    }
    fun closeAssistant(configure: Boolean = true) {
        ime.cancelAssistant()
        if (!assistantOpen && !assistantRequestOpen && ime.engine.assistantQuery == null) return
        if (assistantBar.visibility == VISIBLE || ime.engine.assistantQuery != null) {
            ime.engine.askAssistant(null); assistantBar.visibility = GONE; setStripHiddenByPanel(false)
        }
        assistant.reset()
        if (assistant.visibility == VISIBLE) {
            assistant.visibility = GONE; keys.visibility = VISIBLE; setStripHiddenByPanel(false)
            strip.choosing = false; strip.menuClosed()
        } else if (!keys.emojiOpen) {
            setStripHiddenByPanel(false)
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
        assistant.visibility = GONE; keys.visibility = VISIBLE; setStripHiddenByPanel(true)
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
        assistantBar.visibility = GONE; setStripHiddenByPanel(false); strip.update()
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
            clipboardAddOpen -> closeClipboardAdd(returnToClipboard = true)
            servicesOpen -> closeServices()
            menu.visibility == VISIBLE -> menu.back()
            assistant.visibility == VISIBLE -> assistant.handleBack()
        }
    }
    fun closePanel() {
        when {
            clipboardSearchOpen -> closeClipboardSearch(returnToClipboard = true)
            clipboardAddOpen -> closeClipboardAdd(returnToClipboard = true)
            servicesOpen -> closeServices()
            menu.visibility == VISIBLE -> closeMenu()
            assistantOpen || assistantRequestOpen -> closeAssistant()
        }
    }
    fun openMenu() {
        if (compact || strip.recording) return
        closeClipboardSearch(returnToClipboard = false)
        closeClipboardAdd(returnToClipboard = false)
        closeServices(configure = false); closeEmoji(); closeAssistant(configure = false)
        resizeMenu()
        setStripHiddenByPanel(false)
        keys.visibility = GONE; servicesHub.visibility = GONE; menu.visibility = VISIBLE
        strip.choosing = true; strip.menuOpened(); menu.home(); strip.update()
    }
    fun openLanguageMenu() { openMenu(); menu.language() }
    fun openClipboard() { closeClipboardAdd(returnToClipboard = false); openMenu(); if (menu.visibility == VISIBLE) menu.clipboardPage(direct = true) }

    val clipboardSearchOpen get() = clipboardSearchBar.visibility == VISIBLE
    val clipboardAddOpen get() = clipboardAddBar.visibility == VISIBLE

    fun openClipboardSearch() {
        if (compact || strip.recording || ime.engine.secure) return
        closeClipboardAdd(returnToClipboard = false)
        closeMenu(configure = false)
        ime.engine.clearForDictation()
        setStripHiddenByPanel(true)
        menu.visibility = GONE; keys.visibility = VISIBLE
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

    fun openClipboardAdd() {
        if (compact || strip.recording || ime.engine.secure) return
        closeClipboardSearch(returnToClipboard = false)
        closeMenu(configure = false)
        ime.engine.clearForDictation()
        setStripHiddenByPanel(true)
        menu.visibility = GONE; keys.visibility = VISIBLE
        clipboardAddBar.visibility = VISIBLE
        strip.choosing = false; strip.menuClosed(); strip.update()
        ime.engine.askClipboardAdd(ClipboardAddQuery(
            changed = { q -> clipboardAddBar.show(q) },
            done = { closeClipboardAdd(returnToClipboard = true) },
        ))
        clipboardAddBar.show("")
        ime.assistantUiChanged()
    }

    fun closeClipboardAdd(returnToClipboard: Boolean = true) {
        if (!clipboardAddOpen && ime.engine.clipboardAddQuery == null) return
        ime.engine.askClipboardAdd(null)
        clipboardAddBar.visibility = GONE
        setStripHiddenByPanel(false)
        if (returnToClipboard) {
            openClipboard()
        } else {
            keys.visibility = VISIBLE
            strip.choosing = false; strip.menuClosed(); strip.update()
        }
        ime.assistantUiChanged()
    }

    fun closeClipboardSearch(returnToClipboard: Boolean = true) {
        if (!clipboardSearchOpen && ime.engine.clipboardQuery == null) return
        ime.engine.searchClipboard(null)
        clipboardSearchBar.visibility = GONE
        setStripHiddenByPanel(false)
        if (returnToClipboard) {
            openClipboard()
        } else {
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
        if (!idle) { setStripHiddenByPanel(false); strip.update() }
        strip.prepare(phase, hint)
        if (!idle && !ime.dictatingForAssistant) { heldAt = null; closeClipboardSearch(returnToClipboard = false); closeClipboardAdd(returnToClipboard = false); closeServices(configure = false); closeMenu(); closeAssistant(configure = false) }
        strip.status(phase, hint, menu.visibility == VISIBLE || assistantOpen || servicesOpen || clipboardSearchOpen || clipboardAddOpen, note)
        if (idle) keys.refreshSpace()
        strip.update()
        if (oneHandedPanel.visibility == VISIBLE) oneHandedPanel.updateState(ime.engine.secure)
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
    fun cancelGestures() {
        shapeGesture.reset(); gestureIntercepting = false; gestureSelfDown = false
        strip.cancelGestures(); keys.cancelGestures()
    }
    fun reset() { shapeGesture.reset(); gestureIntercepting = false; gestureSelfDown = false; heldAt = null; closeClipboardSearch(returnToClipboard = false); closeClipboardAdd(returnToClipboard = false); closeServices(configure = false); closeMenu(configure = false); closeEmoji(); closeAssistant(configure = false); setStripHiddenByPanel(false); strip.autoCheck(null) }

    private fun canUseShapeGesture(y: Float): Boolean {
        if (compact || !ime.feedback.shapeGestures || strip.recording || servicesOpen ||
            menu.visibility == VISIBLE || assistantOpen || keys.emojiOpen || keys.visibility != VISIBLE) return false
        return y >= strip.bottom || oneHandedPanel.visibility == VISIBLE
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (compact || !ime.feedback.shapeGestures) return false
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            gestureIntercepting = false
            gestureSelfDown = false
            shapeGesture.reset()
            if (canUseShapeGesture(ev.y)) {
                shapeGesture.onFirstDown(ev.getPointerId(0), ev.x, ev.y)
            }
            return false
        }
        if (gestureIntercepting) return true
        when (ev.actionMasked) {
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (ev.pointerCount == 2) {
                    val idx1 = ev.actionIndex
                    val idx0 = if (idx1 == 0) 1 else 0
                    if (canUseShapeGesture(ev.getY(idx0)) && canUseShapeGesture(ev.getY(idx1))) {
                        shapeGesture.onSecondDown(
                            firstId = ev.getPointerId(idx0),
                            firstX = ev.getX(idx0),
                            firstY = ev.getY(idx0),
                            secondId = ev.getPointerId(idx1),
                            secondX = ev.getX(idx1),
                            secondY = ev.getY(idx1),
                            startShape = targetShape,
                            viewWidth = width.coerceAtLeast(1),
                            landscape = isLandscape,
                        )
                    }
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (ev.pointerCount >= 2 && shapeGesture.trackedLeftId >= 0 && shapeGesture.trackedRightId >= 0) {
                    val idxL = ev.findPointerIndex(shapeGesture.trackedLeftId)
                    val idxR = ev.findPointerIndex(shapeGesture.trackedRightId)
                    if (idxL >= 0 && idxR >= 0) {
                        val frame = shapeGesture.onMove(
                            idA = shapeGesture.trackedLeftId, xA = ev.getX(idxL), yA = ev.getY(idxL),
                            idB = shapeGesture.trackedRightId, xB = ev.getX(idxR), yB = ev.getY(idxR),
                        )
                        if (frame != null) {
                            gestureIntercepting = true
                            gestureSelfDown = false
                            shapeAnim?.cancel()
                            keys.cancelGestures()
                            oneHandedPanel.cancelTouch()
                            applyLiveMorph(frame)
                            return true
                        }
                    }
                }
            }
            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                shapeGesture.reset()
                gestureIntercepting = false
                gestureSelfDown = false
            }
        }
        return false
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (canUseShapeGesture(ev.y)) {
                    gestureSelfDown = true
                    return true
                }
                return super.onTouchEvent(ev)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if ((gestureSelfDown || gestureIntercepting) && !shapeGesture.isActive && ev.pointerCount == 2) {
                    val idx1 = ev.actionIndex
                    val idx0 = if (idx1 == 0) 1 else 0
                    if (canUseShapeGesture(ev.getY(idx0)) && canUseShapeGesture(ev.getY(idx1))) {
                        shapeGesture.onSecondDown(
                            firstId = ev.getPointerId(idx0),
                            firstX = ev.getX(idx0),
                            firstY = ev.getY(idx0),
                            secondId = ev.getPointerId(idx1),
                            secondX = ev.getX(idx1),
                            secondY = ev.getY(idx1),
                            startShape = targetShape,
                            viewWidth = width.coerceAtLeast(1),
                            landscape = isLandscape,
                        )
                    }
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (ev.pointerCount >= 2 && (gestureIntercepting || gestureSelfDown) &&
                    shapeGesture.trackedLeftId >= 0 && shapeGesture.trackedRightId >= 0) {
                    val idxL = ev.findPointerIndex(shapeGesture.trackedLeftId)
                    val idxR = ev.findPointerIndex(shapeGesture.trackedRightId)
                    if (idxL >= 0 && idxR >= 0) {
                        val frame = shapeGesture.onMove(
                            idA = shapeGesture.trackedLeftId, xA = ev.getX(idxL), yA = ev.getY(idxL),
                            idB = shapeGesture.trackedRightId, xB = ev.getX(idxR), yB = ev.getY(idxR),
                        )
                        if (frame != null) {
                            if (!gestureIntercepting) {
                                gestureIntercepting = true
                                shapeAnim?.cancel()
                                keys.cancelGestures()
                                oneHandedPanel.cancelTouch()
                            }
                            applyLiveMorph(frame)
                        }
                    }
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                if (shapeGesture.isActive) finishShapeGesture(cancelled = false)
            }
            MotionEvent.ACTION_UP -> {
                if (shapeGesture.isActive) finishShapeGesture(cancelled = false)
                gestureIntercepting = false
                gestureSelfDown = false
            }
            MotionEvent.ACTION_CANCEL -> {
                if (shapeGesture.isActive) finishShapeGesture(cancelled = true)
                shapeGesture.reset()
                gestureIntercepting = false
                gestureSelfDown = false
            }
        }
        return gestureIntercepting || gestureSelfDown || super.onTouchEvent(ev)
    }

    private fun applyLiveMorph(frame: ShapeMorphFrame) {
        curWidthFraction = frame.widthFraction
        curStartFraction = frame.startFraction
        curSplitFraction = frame.splitFraction
        curSideAlpha = frame.sideAlpha
        if (curSideAlpha > 0.001f) {
            if (oneHandedPanel.visibility != VISIBLE) {
                oneHandedPanel.updateState(ime.engine.secure)
                oneHandedPanel.visibility = VISIBLE
            }
            oneHandedPanel.alpha = curSideAlpha
        } else {
            oneHandedPanel.alpha = 0f
            oneHandedPanel.visibility = GONE
        }
        keys.setSplitFraction(curSplitFraction, splitGapPx)
        requestLayout()
        if (frame.crossedCommit) tap(context, ime.feedback.haptics, Tap.Release, ime.feedback.vibrationPercent)
    }

    private fun finishShapeGesture(cancelled: Boolean) {
        if (cancelled) {
            val wasActive = shapeGesture.isActive
            shapeGesture.reset()
            if (wasActive) setKeyboardShape(ime.feedback.keyboardShape, animate = true)
            return
        }
        val outcome = shapeGesture.onPointerReleased() ?: return
        if (outcome.committed) {
            CoachTips.markUsed(context, CoachTip.ShapeGestures)
            tap(context, ime.feedback.haptics, Tap.Press, ime.feedback.vibrationPercent)
            setKeyboardShape(outcome.targetShape, animate = true)
            if (ime.feedback.keyboardShape != outcome.targetShape) ime.feedback.keyboardShape = outcome.targetShape
        } else {
            setKeyboardShape(outcome.targetShape, animate = true)
        }
    }

    private fun dpToPxFloor(dp: Int): Int = (dp * resources.displayMetrics.density).roundToInt()
}
