package ly.anoma.hex.keyboard

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.TextPaint
import android.text.TextUtils
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import ly.anoma.hex.R
import ly.anoma.hex.speech.SpeechPhase
import ly.anoma.hex.typing.Suggestion
import ly.anoma.hex.useKeyFont
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToInt

/** The strip above the keys: circular Hex mark on one end (left by default in Hex+), circular Services 3×3 grid
 * button on the opposite end, and in the middle: idle digits row or suggestions, inline calculator / undo delete /
 * OTP / copied pills, or the clean recording bar (✕ + live dots + ✓) while dictating. */
internal class StripView(context: Context, private val ime: HexKeyboard, private val host: KeyboardView,
                         private val compact: Boolean = false) : FrameLayout(context) {
    private val paints = host.paints
    private val density = resources.displayMetrics.density
    private fun dp(value: Int) = (value * density).roundToInt()
    private fun px(value: Float) = (value * density).roundToInt()
    private val ink get() = paints.ink
    private val quiet get() = paints.quiet
    private val key get() = paints.key
    private val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    private val darkTheme get() = paints.dark
    val stripHeight = px(if (landscape) KeyboardMetrics.STRIP_LANDSCAPE else KeyboardMetrics.STRIP)
    private val centre = px(if (landscape) KeyboardMetrics.STRIP_CENTER_LANDSCAPE else KeyboardMetrics.STRIP_CENTER)
    private val side = px(KeyboardMetrics.SIDE)
    private val hexWidth = px(KeyboardMetrics.HEX_KEY)
    private val pill = px(KeyboardMetrics.PILL)

    private val idleRow = LinearLayout(context)
    private val statusText = TextView(context)
    private val shapeHeaderRow = LinearLayout(context)
    private val shapeHeaderChips = ArrayList<Pair<KeyboardShape, TextView>>(4)
    private val slotRow = LinearLayout(context)
    private val inlineArea = LinearLayout(context)
    private val inlineRow = HorizontalScrollView(context)
    private val inlineChips = LinearLayout(context)
    private val inlinePinned = LinearLayout(context)
    private val slotViews = List(3) { FrameLayout(context) }
    private val words = List(3) { Word(context) }
    private val measurePaint = TextPaint()
    private val dividers = List(2) { View(context) }
    private var offered = arrayOfNulls<String>(3)
    // Hidden legacy menu key kept only for compact/non-compact compatibility; Services button handles menu/close.
    private val menuKey = TextView(context)
    private val toolsRow = LinearLayout(context)
    private val toolEmoji = toolButton(R.drawable.ic_emoji, R.string.keyboard_emoji) { host.openEmoji() }
    private val toolPaste = toolButton(R.drawable.ic_paste, R.string.keyboard_tool_paste) { ime.pasteClipboard() }
    private val toolClipboard = toolButton(R.drawable.ic_clipboard, R.string.keyboard_menu_clipboard) { host.openClipboard() }
    private val toolSettings = toolButton(R.drawable.ic_settings, R.string.keyboard_tool_settings) { ime.openKeyboardSettings() }
    private val toolUndo = toolButton(R.drawable.ic_undo, R.string.keyboard_tool_undo) { ime.engine.undoAutocorrection() }
    private val toolsKey = toolButton(R.drawable.ic_tools, R.string.keyboard_tools_show) { toolsPinned = !toolsPinned; update() }
    private val assistantKey = toolButton(R.drawable.ic_sparkles, R.string.ai_assistant_title) { host.openAssistant() }
    private val clipboardKey = toolButton(R.drawable.ic_clipboard, R.string.keyboard_menu_clipboard) { host.openClipboard() }
    private val updateKey = LinearLayout(context)
    private val updateIcon = ImageView(context)
    private val updateText = TextView(context)
    private val hexAura = HexAuraView(context, px(KeyboardMetrics.MARK).toFloat(), darkTheme)
    private var activeUpdateBadge: ly.anoma.hex.updates.Updates.KeyboardBadge? = null
    private var toolsPinned = false
    private val clipKeysRow = LinearLayout(context)
    private val clipCopy = toolButton(R.drawable.ic_copy, R.string.keyboard_tool_copy) { ime.copyField() }
    private val clipPaste = toolButton(R.drawable.ic_paste, R.string.keyboard_tool_paste) { ime.pasteClipboard() }
    private val clipHistory = toolButton(R.drawable.ic_clipboard, R.string.keyboard_menu_clipboard) { host.openClipboard() }

    // Idle numbers row (1..0 or ١..٠) shown when idle and IdleBarMode.Numbers.
    private val idleNumbersRow = LinearLayout(context)
    private val digitButtons = Array(10) { TextView(context) }
    private var stripDigitSet = KeyboardLetters.DIGITS
    private var pageHasDedicatedDigits = false
    private var pageIsPad = false
    private var pageIsSymbols = false

    // Undo delete chip (from selection delete, held word delete, or Services Cut/Delete All).
    private val undoDeleteRow = LinearLayout(context)
    private val undoDeleteChip = TextView(context)
    private var undoingDelete = false

    // Inline calculator chip (= result).
    private val calcRow = LinearLayout(context)
    private val calcChip = TextView(context)
    private val calcApply = TextView(context)
    private val calcClose = FrameLayout(context)
    private var calc: CalcOffer? = null

    // Undo dictation chip.
    private val undoChip = TextView(context)
    private val undoBox = FrameLayout(context)
    private var undoing = false
    private var noting = false
    private val noticeRow = LinearLayout(context)
    private val noticeText = TextView(context)
    private val noticeClose = FrameLayout(context)
    private var notice: StripNotice? = null
    private val copyRow = LinearLayout(context)
    private val copyPill = LinearLayout(context)
    private val copyThumb = ImageView(context)
    private val copyLabel = TextView(context)
    private val copyIcon = ImageView(context)
    private val copyClose = FrameLayout(context)
    private var copy: CopiedText? = null
    private var activeLiveCopy: LiveClip? = null
    private val copyExpired = Runnable { update() }
    private val otpRow = LinearLayout(context)
    private val otpChip = TextView(context)
    private val otpClose = FrameLayout(context)
    private var otp: FreshOtp? = null
    private val otpExpired = Runnable { update() }
    private val assistantRow = LinearLayout(context)
    private val assistantChip = TextView(context)
    private val assistantClose = FrameLayout(context)
    private var autoCheckText: String? = null
    private val selectionRow = HorizontalScrollView(context)
    private val selectionChips = LinearLayout(context)
    private val quickKeysRow = HorizontalScrollView(context)
    private val quickKeysChips = LinearLayout(context)
    private val secureClipRow = LinearLayout(context)
    private val securePasteChip = TextView(context)
    private val secureHistoryChip = TextView(context)
    private val incognitoBadge = LinearLayout(context)

    // Clean recording bar: transparent well with DotScopeView in the centre.
    private val well = FrameLayout(context)
    private val scope = DotScopeView(context).apply { setDotColor(paints.ink) }

    // Circular Hex key (morphs to ✕ while recording).
    private val hexKey = FrameLayout(context)
    private val hexFace = View(context)
    private val mark = ImageView(context)
    private val hexCancelIcon = ImageView(context)

    // Circular Services button opposite Hex (◎ → ✕ when panel open → ✓/spinner while recording).
    private val servicesKey = FrameLayout(context)
    private val servicesFace = View(context)
    private val servicesIcon = ImageView(context)
    private val servicesCheck = ImageView(context)
    private val servicesSpinner = ProgressBar(context, null, 0, android.R.style.Widget_Material_ProgressBar_Small)

    private var idle = true
    private var hexKeyLeft = true
    private var reveal: ValueAnimator? = null
    var onCollapseChanged: ((Boolean) -> Unit)? = null
    private var lastCollapsed = false
    private var liveNumericExpireRunnable: Runnable? = null
    private val holdHint = context.getString(R.string.keyboard_hint_hold)
    var hint = holdHint
        private set
    var choosing = false
    val recording get() = !idle

    private var held = false
    private var tracking = false
    private var originX = 0f
    private var originY = 0f
    private val slide = 10 * density
    private val hold = Runnable { if (tracking) held = ime.beginSpeech() }

    init {
        setPadding(0, 0, 0, (stripHeight - 2 * centre).coerceAtLeast(0))
        clipChildren = false

        statusText.apply {
            useKeyFont(500, paints.usePlexFont); setTextColor(quiet); setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f)
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(10), 0, dp(4), 0)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            setOnClickListener { if (choosing) host.backInPanel() }
        }
        toolsKey.visibility = GONE
        idleRow.addView(toolsKey, LinearLayout.LayoutParams(dp(40), -1))
        idleRow.addView(statusText, LinearLayout.LayoutParams(0, -1, 1f))

        shapeHeaderRow.orientation = LinearLayout.HORIZONTAL
        shapeHeaderRow.layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        shapeHeaderRow.gravity = Gravity.CENTER_VERTICAL
        shapeHeaderRow.setPadding(dp(4), 0, dp(4), 0)
        shapeHeaderRow.visibility = GONE
        for ((idx, shape) in KeyboardShape.entries.withIndex()) {
            val chip = TextView(context).apply {
                text = context.getString(shape.shortLabel)
                contentDescription = context.getString(shape.label)
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                includeFontPadding = false
                isFocusable = true
                setAutoSizeTextTypeUniformWithConfiguration(9, 12, 1, TypedValue.COMPLEX_UNIT_DIP)
                setPadding(dp(2), 0, dp(2), 0)
                setOnClickListener {
                    host.flushRollover()
                    tap(context, ime.feedback.haptics, Tap.Press, ime.feedback.vibrationPercent)
                    host.closeServices()
                    ime.feedback.keyboardShape = shape
                }
            }
            shapeHeaderRow.addView(chip, LinearLayout.LayoutParams(0, dp(30), 1f).apply {
                if (idx > 0) marginStart = dp(4)
            })
            shapeHeaderChips.add(shape to chip)
        }
        idleRow.addView(shapeHeaderRow, LinearLayout.LayoutParams(0, -1, 1f))

        noticeText.apply {
            useKeyFont(500, paints.usePlexFont); setTextColor(ink); maxLines = 2; ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false; setLineSpacing(0f, 0.85f)
            setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, TypedValue.COMPLEX_UNIT_DIP)
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(10), 0, dp(4), 0); isFocusable = true
            setOnClickListener { notice?.let { notice = null; update(); it.tap() } }
        }
        noticeClose.apply {
            isFocusable = true
            addView(icon(R.drawable.ic_cancel), LayoutParams(dp(16), dp(16), Gravity.CENTER))
            setOnClickListener { notice?.let { notice = null; update(); it.dismiss() } }
        }
        noticeRow.addView(noticeText, LinearLayout.LayoutParams(0, -1, 1f))
        noticeRow.addView(noticeClose, LinearLayout.LayoutParams(dp(40), -1))
        noticeRow.visibility = GONE
        idleRow.addView(noticeRow, LinearLayout.LayoutParams(0, -1, 1f))

        // Idle numbers row (1..0 / ١..٠), matching phone_1.png.
        idleNumbersRow.orientation = LinearLayout.HORIZONTAL
        idleNumbersRow.layoutDirection = View.LAYOUT_DIRECTION_LTR
        idleNumbersRow.gravity = Gravity.CENTER_VERTICAL
        idleNumbersRow.setPadding(dp(2), 0, dp(2), 0)
        for (i in 0..9) {
            val tv = digitButtons[i].apply {
                gravity = Gravity.CENTER
                includeFontPadding = false
                maxLines = 1
                useKeyFont(500, paints.usePlexFont)
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f)
                setTextColor(ink)
                isFocusable = true
                layoutDirection = View.LAYOUT_DIRECTION_LTR
                setOnClickListener {
                    host.flushRollover()
                    tap(context, ime.feedback.haptics, Tap.Press, ime.feedback.vibrationPercent)
                    ime.engine.type((it as TextView).text.toString())
                }
            }
            idleNumbersRow.addView(tv, LinearLayout.LayoutParams(0, dp(30), 1f).apply {
                marginStart = dp(1); marginEnd = dp(1)
            })
        }
        idleNumbersRow.visibility = GONE
        idleRow.addView(idleNumbersRow, LinearLayout.LayoutParams(0, -1, 1f))

        for (i in 0..2) {
            if (i > 0) slotRow.addView(dividers[i - 1].apply { setBackgroundColor(paints.rule) },
                LinearLayout.LayoutParams(maxOf(1, dp(1) / 2 + 1), dp(20)).apply { gravity = Gravity.CENTER_VERTICAL })
            words[i].apply {
                useKeyFont(450, paints.usePlexFont); gravity = Gravity.CENTER; setTextColor(ink)
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, StripText.SIZE)
                maxLines = 1; ellipsize = TextUtils.TruncateAt.END; includeFontPadding = false
                setPadding(dp(10), 0, dp(10), 0); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            slotViews[i].apply {
                isFocusable = true
                setOnClickListener { host.flushRollover(); offered[i]?.let(ime.engine::pickSuggestion) }
                addView(words[i], LayoutParams(LayoutParams.WRAP_CONTENT, dp(30), Gravity.CENTER))
            }
            slotRow.addView(slotViews[i], LinearLayout.LayoutParams(0, -1, 1f))
        }
        idleRow.addView(slotRow, LinearLayout.LayoutParams(0, -1, 1f))

        inlineArea.orientation = LinearLayout.HORIZONTAL
        inlineArea.gravity = Gravity.CENTER_VERTICAL
        inlineChips.gravity = Gravity.CENTER_VERTICAL
        inlineRow.isHorizontalScrollBarEnabled = false
        inlineRow.addView(inlineChips, FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, -1))
        inlineArea.addView(inlineRow, LinearLayout.LayoutParams(0, -1, 1f))
        inlinePinned.gravity = Gravity.CENTER_VERTICAL
        inlineArea.addView(inlinePinned, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, -1))
        inlineArea.visibility = GONE
        idleRow.addView(inlineArea, LinearLayout.LayoutParams(0, -1, 1f))

        toolsRow.gravity = Gravity.CENTER_VERTICAL
        listOf(toolEmoji, toolPaste, toolClipboard, toolSettings, toolUndo).forEach {
            toolsRow.addView(it, LinearLayout.LayoutParams(dp(40), -1))
        }
        toolsRow.visibility = GONE
        idleRow.addView(toolsRow, LinearLayout.LayoutParams(0, -1, 1f))

        // Inline calculator chip (= result).
        calcRow.gravity = Gravity.CENTER_VERTICAL
        calcChip.apply {
            useKeyFont(500, paints.usePlexFont); setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f); setTextColor(paints.accentInk)
            gravity = Gravity.CENTER; includeFontPadding = false; isFocusable = true; maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            background = shape(paints.accent, dp(15).toFloat()); setPadding(dp(12), 0, dp(14), 0)
            setOnClickListener { host.flushRollover(); CoachTips.markUsed(context, CoachTip.InlineCalc); ime.engine.applyCalcResult() }
        }
        calcApply.apply {
            text = "↵"
            useKeyFont(500, paints.usePlexFont); setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f); setTextColor(paints.accentInk)
            gravity = Gravity.CENTER; includeFontPadding = false; isFocusable = true
            contentDescription = context.getString(R.string.keyboard_insert_calc_result)
            background = shape(paints.accentPressed, dp(12).toFloat()); setPadding(dp(10), 0, dp(10), 0)
            setOnClickListener { host.flushRollover(); CoachTips.markUsed(context, CoachTip.InlineCalc); ime.engine.applyCalcResult() }
        }
        calcClose.apply {
            isFocusable = true; contentDescription = context.getString(R.string.keyboard_note_dismiss)
            addView(icon(R.drawable.ic_cancel), LayoutParams(dp(14), dp(14), Gravity.CENTER))
            setOnClickListener { host.flushRollover(); ime.engine.dismissCalcResult() }
        }
        calcRow.addView(calcChip, LinearLayout.LayoutParams(0, dp(30), 1f))
        calcRow.addView(calcApply, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(30)).apply { marginStart = dp(4) })
        calcRow.addView(calcClose, LinearLayout.LayoutParams(dp(36), -1))
        calcRow.visibility = GONE
        idleRow.addView(calcRow, LinearLayout.LayoutParams(0, -1, 1f))

        // Undo delete chip.
        undoDeleteRow.gravity = Gravity.CENTER_VERTICAL
        undoDeleteChip.apply {
            useKeyFont(500, paints.usePlexFont); setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f); setTextColor(ink)
            text = context.getString(R.string.keyboard_undo_delete)
            gravity = Gravity.CENTER; includeFontPadding = false; isFocusable = true; maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            background = shape(key, dp(15).toFloat()); setPadding(dp(12), 0, dp(14), 0)
            compoundDrawablePadding = dp(6)
            setCompoundDrawablesRelativeWithIntrinsicBounds(context.getDrawable(R.drawable.ic_undo)?.mutate()?.apply {
                setTint(ink); setBounds(0, 0, dp(16), dp(16))
            }, null, null, null)
            setOnClickListener { host.flushRollover(); ime.engine.undoDelete() }
        }
        val undoDeleteClose = FrameLayout(context).apply {
            isFocusable = true; contentDescription = context.getString(R.string.keyboard_note_dismiss)
            addView(icon(R.drawable.ic_cancel), LayoutParams(dp(14), dp(14), Gravity.CENTER))
            setOnClickListener { host.flushRollover(); ime.engine.dismissUndoDelete() }
        }
        undoDeleteRow.addView(undoDeleteChip, LinearLayout.LayoutParams(0, dp(30), 1f))
        undoDeleteRow.addView(undoDeleteClose, LinearLayout.LayoutParams(dp(36), -1))
        undoDeleteRow.visibility = GONE
        idleRow.addView(undoDeleteRow, LinearLayout.LayoutParams(0, -1, 1f))

        // Undo dictation chip.
        undoBox.apply {
            undoChip.apply {
                text = context.getString(R.string.keyboard_undo_dictation); useKeyFont(500, paints.usePlexFont)
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f); setTextColor(ink)
                gravity = Gravity.CENTER; includeFontPadding = false; isFocusable = true
                background = shape(key, dp(15).toFloat()); setPadding(dp(12), 0, dp(14), 0)
                compoundDrawablePadding = dp(6)
                setCompoundDrawablesRelativeWithIntrinsicBounds(context.getDrawable(R.drawable.ic_undo)?.mutate()?.apply {
                    setTint(ink); setBounds(0, 0, dp(16), dp(16))
                }, null, null, null)
                setOnClickListener { host.flushRollover(); ime.engine.undoDictation() }
            }
            addView(undoChip, LayoutParams(LayoutParams.WRAP_CONTENT, dp(30), Gravity.CENTER))
            visibility = GONE
        }
        idleRow.addView(undoBox, LinearLayout.LayoutParams(0, -1, 1f))

        copyRow.gravity = Gravity.CENTER
        copyPill.orientation = LinearLayout.HORIZONTAL
        copyPill.gravity = Gravity.CENTER_VERTICAL
        copyPill.background = shape(key, dp(16).toFloat()).apply { setStroke(dp(1), shaderRuleColor()) }
        copyPill.setPadding(dp(10), 0, dp(10), 0)
        copyThumb.apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(5).toFloat())
                }
            }
            clipToOutline = true
            visibility = GONE
        }
        copyLabel.apply {
            useKeyFont(500, paints.usePlexFont); setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f); setTextColor(ink)
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END; includeFontPadding = false
            maxWidth = dp(190)
        }
        copyIcon.setImageResource(R.drawable.ic_clipboard)
        copyIcon.imageTintList = ColorStateList.valueOf(ink)
        copyPill.addView(copyThumb, LinearLayout.LayoutParams(dp(38), dp(24)))
        copyPill.addView(copyLabel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        copyPill.addView(copyIcon, LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginStart = dp(7) })
        copyPill.isFocusable = true
        copyPill.setOnClickListener {
            host.flushRollover()
            activeLiveCopy?.let { ime.pasteLiveClip(it) } ?: copy?.let {
                ClipboardHistory.offered(it.copiedAt); copy = null; ime.pasteCopied(it.text); update()
            }
        }
        copyClose.apply {
            isFocusable = true; contentDescription = context.getString(R.string.keyboard_note_dismiss)
            addView(icon(R.drawable.ic_cancel), LayoutParams(dp(14), dp(14), Gravity.CENTER))
            setOnClickListener {
                activeLiveCopy?.let { ime.dismissLiveClip(it.copiedAt) } ?: copy?.let {
                    ClipboardHistory.offered(it.copiedAt); copy = null; update()
                }
            }
        }
        copyRow.addView(copyPill, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(32)))
        copyRow.addView(copyClose, LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginStart = dp(4) })
        copyRow.visibility = GONE
        idleRow.addView(copyRow, LinearLayout.LayoutParams(0, -1, 1f))

        otpChip.apply {
            useKeyFont(500, paints.usePlexFont); setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f); setTextColor(ink)
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL; includeFontPadding = false; isFocusable = true
            textDirection = View.TEXT_DIRECTION_ANY_RTL
            background = shape(key, dp(15).toFloat()); setPadding(dp(12), 0, dp(14), 0)
            compoundDrawablePadding = dp(6)
            setCompoundDrawablesRelativeWithIntrinsicBounds(context.getDrawable(R.drawable.ic_lock)?.mutate()?.apply {
                setTint(ink); setBounds(0, 0, dp(16), dp(16))
            }, null, null, null)
            setOnClickListener {
                host.flushRollover()
                otp?.let {
                    ClipboardHistory.otpDismissed(it.copiedAt)
                    otp = null
                    ime.pasteCopied(it.code)
                    update()
                }
            }
        }
        otpClose.apply {
            isFocusable = true; contentDescription = context.getString(R.string.keyboard_note_dismiss)
            addView(icon(R.drawable.ic_cancel), LayoutParams(dp(16), dp(16), Gravity.CENTER))
            setOnClickListener {
                otp?.let { ClipboardHistory.otpDismissed(it.copiedAt) }
                otp = null; update()
            }
        }
        otpRow.gravity = Gravity.CENTER_VERTICAL
        otpRow.addView(otpChip, LinearLayout.LayoutParams(0, dp(30), 1f).apply { marginStart = dp(4) })
        otpRow.addView(otpClose, LinearLayout.LayoutParams(dp(40), -1))
        otpRow.visibility = GONE
        idleRow.addView(otpRow, LinearLayout.LayoutParams(0, -1, 1f))

        assistantChip.apply {
            useKeyFont(500, paints.usePlexFont); setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f); setTextColor(ink)
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL; includeFontPadding = false; isFocusable = true
            textDirection = View.TEXT_DIRECTION_ANY_RTL
            background = shape(key, dp(15).toFloat()); setPadding(dp(12), 0, dp(14), 0)
            compoundDrawablePadding = dp(6)
            setCompoundDrawablesRelativeWithIntrinsicBounds(context.getDrawable(R.drawable.ic_sparkles)?.mutate()?.apply {
                setTint(ink); setBounds(0, 0, dp(16), dp(16))
            }, null, null, null)
            setOnClickListener { host.flushRollover(); ime.applyAutoCheck() }
        }
        assistantClose.apply {
            isFocusable = true; contentDescription = context.getString(R.string.ai_autocheck_dismiss)
            addView(icon(R.drawable.ic_cancel), LayoutParams(dp(16), dp(16), Gravity.CENTER))
            setOnClickListener { ime.dismissAutoCheck() }
        }
        assistantRow.gravity = Gravity.CENTER_VERTICAL
        assistantRow.addView(assistantChip, LinearLayout.LayoutParams(0, dp(30), 1f).apply { marginStart = dp(4) })
        assistantRow.addView(assistantClose, LinearLayout.LayoutParams(dp(40), -1))
        assistantRow.visibility = GONE
        idleRow.addView(assistantRow, LinearLayout.LayoutParams(0, -1, 1f))

        // Instant Selection Toolbar when field text is selected (Fix, Translate, Assistant, Copy, Cut, Paste, Clipboard).
        selectionChips.orientation = LinearLayout.HORIZONTAL
        selectionChips.layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        selectionChips.gravity = Gravity.CENTER_VERTICAL
        selectionRow.layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        selectionRow.isHorizontalScrollBarEnabled = false
        selectionRow.overScrollMode = OVER_SCROLL_NEVER
        selectionRow.addView(selectionChips, FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, -1))
        selectionRow.visibility = GONE
        idleRow.addView(selectionRow, LinearLayout.LayoutParams(0, -1, 1f))

        // Custom Quick Keys row (up to 4 user-defined marks/text pills).
        quickKeysChips.orientation = LinearLayout.HORIZONTAL
        quickKeysChips.layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        quickKeysChips.gravity = Gravity.CENTER_VERTICAL
        quickKeysRow.layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        quickKeysRow.isHorizontalScrollBarEnabled = false
        quickKeysRow.overScrollMode = OVER_SCROLL_NEVER
        quickKeysRow.addView(quickKeysChips, FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, -1))
        quickKeysRow.visibility = GONE
        idleRow.addView(quickKeysRow, LinearLayout.LayoutParams(0, -1, 1f))

        // Secure (password) fields: always allow quick Paste & Clipboard access when available.
        secureClipRow.layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        secureClipRow.gravity = Gravity.CENTER_VERTICAL
        styleQuickPill(securePasteChip, context.getString(R.string.keyboard_tool_paste)) {
            host.flushRollover(); ime.pasteClipboard()
        }
        styleQuickPill(secureHistoryChip, context.getString(R.string.keyboard_menu_clipboard)) {
            host.flushRollover(); host.openClipboard()
        }
        secureClipRow.addView(securePasteChip, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(30)))
        secureClipRow.addView(secureHistoryChip, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(30)).apply { marginStart = dp(6) })
        secureClipRow.visibility = GONE
        idleRow.addView(secureClipRow, LinearLayout.LayoutParams(0, -1, 1f))

        incognitoBadge.apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            background = shape(paints.accent, dp(13).toFloat())
            setPadding(dp(8), 0, dp(10), 0)
            isFocusable = true
            contentDescription = context.getString(R.string.incognito_badge_label)
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_incognito)
                imageTintList = ColorStateList.valueOf(paints.accentInk)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LayoutParams(dp(14), dp(14)).apply { marginEnd = dp(4) })
            addView(TextView(context).apply {
                text = context.getString(R.string.incognito_badge_short)
                useKeyFont(600, paints.usePlexFont)
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f)
                setTextColor(paints.accentInk)
                maxLines = 1
                includeFontPadding = false
            })
            setOnClickListener {
                host.flushRollover()
                ime.toggleIncognito()
            }
        }
        incognitoBadge.visibility = GONE
        idleRow.addView(incognitoBadge, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(26)).apply {
            gravity = Gravity.CENTER_VERTICAL
            marginEnd = dp(4)
        })

        assistantKey.visibility = GONE
        idleRow.addView(assistantKey, LinearLayout.LayoutParams(dp(36), -1))
        clipboardKey.visibility = GONE
        idleRow.addView(clipboardKey, LinearLayout.LayoutParams(dp(36), -1))

        updateKey.apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xFF0E9F84.toInt(), 0xFF059669.toInt()),
            ).apply {
                cornerRadius = dp(13).toFloat()
                setStroke(maxOf(1, dp(1)), 0x665EEAD4)
            }
            setPadding(dp(8), 0, dp(10), 0)
            minimumHeight = dp(26)
            isFocusable = true
            setOnClickListener {
                host.flushRollover()
                ime.handleUpdateBadgeTap()
            }
            setOnLongClickListener {
                host.flushRollover()
                ime.dismissUpdateBadge()
                true
            }
            updateIcon.apply {
                setImageResource(R.drawable.ic_update)
                imageTintList = ColorStateList.valueOf(0xFFFFFFFF.toInt())
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            addView(updateIcon, LayoutParams(dp(14), dp(14)).apply { marginEnd = dp(4) })
            updateText.apply {
                useKeyFont(600, paints.usePlexFont)
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f)
                setTextColor(0xFFFFFFFF.toInt())
                maxLines = 1
                includeFontPadding = false
            }
            addView(updateText, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
            visibility = GONE
        }
        idleRow.addView(updateKey, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(26)).apply {
            gravity = Gravity.CENTER_VERTICAL
            marginEnd = dp(4)
        })
        menuKey.apply {
            useKeyFont(550, paints.usePlexFont); gravity = Gravity.CENTER; setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f); setTextColor(ink)
            setOnClickListener { host.flushRollover(); if (choosing) host.closePanel() else host.openMenu() }
            setPadding(dp(8), 0, dp(8), 0); isFocusable = true; minimumWidth = dp(40)
            visibility = if (compact) GONE else GONE
        }
        idleRow.addView(menuKey, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, -1))

        clipKeysRow.gravity = Gravity.CENTER_VERTICAL
        listOf(clipCopy, clipPaste, clipHistory).forEach { clipKeysRow.addView(it, LinearLayout.LayoutParams(dp(36), -1)) }
        clipKeysRow.visibility = GONE
        idleRow.addView(clipKeysRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, -1))
        addView(idleRow, LayoutParams(-1, -1))

        // Clean floating dot waveform (no box behind the dots, matching phone_3_record.png).
        well.background = null
        well.addView(scope, LayoutParams(-1, -1).apply { marginStart = dp(4); marginEnd = dp(4) })
        scope.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        scope.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        addView(well, LayoutParams(-1, pill, Gravity.CENTER_VERTICAL))

        // Circular Hex button (left by default): shows brand mark + aura while idle, morphs into ✕ when recording.
        hexKey.apply {
            isFocusable = true
            clipChildren = false
            clipToPadding = false
            hexFace.isDuplicateParentStateEnabled = true
            addView(hexFace, LayoutParams(pill, pill, Gravity.CENTER))
            mark.setImageResource(paints.hexMarkRes); mark.imageTintList = null
            addView(mark, LayoutParams(px(KeyboardMetrics.MARK), px(KeyboardMetrics.MARK), Gravity.CENTER))
            addView(hexAura, LayoutParams(dp(42), dp(42), Gravity.CENTER))
            hexCancelIcon.setImageResource(R.drawable.ic_cancel)
            hexCancelIcon.imageTintList = ColorStateList.valueOf(ink)
            hexCancelIcon.visibility = GONE
            addView(hexCancelIcon, LayoutParams(dp(18), dp(18), Gravity.CENTER))
            setOnClickListener { if (recording) ime.cancelSpeech() else ime.toggleSpeech() }
            setOnTouchListener { v, e -> hexTouch(v, e) }
        }
        addView(hexKey, LayoutParams(hexWidth, -1))

        // Circular Services button on the opposite edge (◎ idle, ✕ panel open, ✓/spinner while recording).
        servicesKey.apply {
            isFocusable = true
            clipChildren = false
            clipToPadding = false
            servicesFace.isDuplicateParentStateEnabled = true
            addView(servicesFace, LayoutParams(pill, pill, Gravity.CENTER))
            servicesIcon.setImageResource(R.drawable.ic_services_grid)
            addView(servicesIcon, LayoutParams(dp(19), dp(19), Gravity.CENTER))
            servicesCheck.setImageResource(R.drawable.ic_check)
            servicesCheck.visibility = GONE
            addView(servicesCheck, LayoutParams(dp(19), dp(19), Gravity.CENTER))
            servicesSpinner.indeterminateTintList = ColorStateList.valueOf(paints.servicesInk)
            servicesSpinner.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            servicesSpinner.visibility = GONE
            addView(servicesSpinner, LayoutParams(dp(18), dp(18), Gravity.CENTER))
            setOnClickListener {
                host.flushRollover()
                when {
                    recording -> ime.finishSpeech()
                    choosing -> host.closePanel()
                    else -> host.toggleServices()
                }
            }
        }
        addView(servicesKey, LayoutParams(hexWidth, -1))
        if (compact) servicesKey.visibility = GONE

        refreshDigits(stripDigitSet)
        placeHexKey()
        showIdle(true)
        updateHexAndServicesFaces()
    }

    private fun shaderRuleColor(): Int = if (paints.isLightBackground) 0x28000000 else 0x40FFFFFF

    /** Updates the strip's page context (digit set, whether the page already has a number row or is a pad/symbols). */
    fun setPageContext(page: KeyboardPage) {
        val nextDigits = page.digitSet
        val nextDedicated = page.digits != null
        val nextPad = page.pad != null
        val nextSymbols = page.symbols
        if (nextDigits != stripDigitSet) refreshDigits(nextDigits)
        val changed = nextDedicated != pageHasDedicatedDigits || nextPad != pageIsPad || nextSymbols != pageIsSymbols
        pageHasDedicatedDigits = nextDedicated
        pageIsPad = nextPad
        pageIsSymbols = nextSymbols
        if (changed) update()
    }

    private fun refreshDigits(digits: String) {
        stripDigitSet = digits
        for (i in 0..9) {
            val ch = digits.getOrElse(i) { '1' + i }
            digitButtons[i].text = ch.toString()
            digitButtons[i].background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), GradientDrawable().apply {
                    cornerRadius = dp(7).toFloat(); setColor(paints.pressed)
                })
                addState(intArrayOf(), GradientDrawable().apply {
                    cornerRadius = dp(7).toFloat(); setColor(paints.key)
                })
            }
            digitButtons[i].setTextColor(paints.ink)
            digitButtons[i].useKeyFont(500, paints.usePlexFont)
        }
    }

    /** Places the Hex button on the left (default) or right, and the opposite-edge Services button on the other side. */
    fun placeHexKey() {
        val left = ime.feedback.hexKeyLeft
        hexKeyLeft = left
        val hexEdge = if (left) Gravity.START else Gravity.END
        val srvEdge = if (left) Gravity.END else Gravity.START
        fun FrameLayout.LayoutParams.ends(hexEnd: Int, otherEnd: Int) = apply {
            marginStart = if (left) hexEnd else otherEnd
            marginEnd = if (left) otherEnd else hexEnd
        }
        idleRow.layoutParams = (idleRow.layoutParams as LayoutParams).ends(side + hexWidth, side + hexWidth)
        well.layoutParams = (well.layoutParams as LayoutParams).apply {
            gravity = Gravity.CENTER_VERTICAL
            marginStart = side + hexWidth + dp(6)
            marginEnd = side + hexWidth + dp(6)
        }
        hexKey.layoutParams = (hexKey.layoutParams as LayoutParams).apply { gravity = hexEdge }.ends(side, 0)
        servicesKey.layoutParams = (servicesKey.layoutParams as LayoutParams).apply { gravity = srvEdge }.ends(side, 0)
        // Labs › Keyboard › Clipboard keys sit next to the idle row's leading side.
        val params = clipKeysRow.layoutParams
        idleRow.removeView(clipKeysRow)
        if (left) idleRow.addView(clipKeysRow, params) else idleRow.addView(clipKeysRow, 0, params)
    }

    private fun updateHexAndServicesFaces() {
        val processing = !idle && host.lastPhase == SpeechPhase.Transcribing
        // Hex button: brand + aura when idle; dark circle with ✕ when recording.
        hexFace.background = if (idle) pressable(android.graphics.Color.TRANSPARENT) else pressable(paints.modifier)
        mark.visibility = if (idle) VISIBLE else GONE
        hexCancelIcon.visibility = if (!idle) VISIBLE else GONE
        hexKey.contentDescription = context.getString(when {
            idle -> R.string.keyboard_hex
            processing -> R.string.keyboard_transcribing
            else -> R.string.keyboard_cancel_dictation
        })

        // Services button: white/high-contrast ◎ when idle & closed, ✕ when menu/services/panel open, ✓/spinner when recording.
        when {
            !idle -> {
                servicesFace.background = pressable(paints.servicesBg)
                servicesIcon.visibility = GONE
                servicesCheck.visibility = if (!processing) VISIBLE else GONE
                servicesSpinner.visibility = if (processing) VISIBLE else GONE
                servicesCheck.imageTintList = ColorStateList.valueOf(paints.servicesInk)
                servicesKey.contentDescription = context.getString(
                    if (processing) R.string.keyboard_transcribing else R.string.keyboard_finish_dictation
                )
            }
            choosing -> {
                servicesFace.background = pressable(paints.modifier)
                servicesIcon.setImageResource(R.drawable.ic_cancel)
                servicesIcon.imageTintList = ColorStateList.valueOf(paints.ink)
                servicesIcon.visibility = VISIBLE
                servicesCheck.visibility = GONE
                servicesSpinner.visibility = GONE
                servicesKey.contentDescription = context.getString(R.string.keyboard_menu_done)
            }
            else -> {
                servicesFace.background = pressable(paints.servicesBg)
                servicesIcon.setImageResource(R.drawable.ic_services_grid)
                servicesIcon.imageTintList = ColorStateList.valueOf(paints.servicesInk)
                servicesIcon.visibility = VISIBLE
                servicesCheck.visibility = GONE
                servicesSpinner.visibility = GONE
                servicesKey.contentDescription = context.getString(R.string.services_hub_button)
            }
        }
    }

    private fun hexTouch(v: View, e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                host.flushRollover()
                held = false; tracking = true; originX = e.x; originY = e.y; v.isPressed = true
                if (!recording) postDelayed(hold, 350)
            }
            MotionEvent.ACTION_MOVE -> if (tracking) {
                if (recording) {
                    val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop
                    if (e.x < -slop || e.x > v.width + slop || e.y < -slop || e.y > v.height + slop) {
                        tracking = false; v.isPressed = false
                    }
                } else if (!held && hypot(originX - e.x, originY - e.y) > slide) {
                    removeCallbacks(hold); host.openMenu()
                    tracking = false; v.isPressed = false
                }
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(hold); v.isPressed = false
                if (held) ime.finishSpeech() else if (tracking) v.performClick()
                held = false; tracking = false
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(hold)
                if (held) { if (DictationField.cancelledHoldFinishes(ime.isInputViewShown && isShown)) ime.finishSpeech() else ime.cancelSpeech() }
                held = false; tracking = false; v.isPressed = false
            }
        }
        return true
    }

    fun suggestions(slots: List<Suggestion?>) {
        if (notice?.lowPriority == true) notice = null
        if (slots.any { it?.kind == Suggestion.Kind.Typed } || ime.engine.swiping) {
            notice = null
            if (autoCheckText != null) ime.clearAutoCheckOffer()
        }
        val shown = List(Suggestion.SLOTS) { slots.getOrNull(it) }
        val next = Array(Suggestion.SLOTS) { shown[it]?.text }
        if (!next.contentEquals(offered)) toolsPinned = false
        offered = next
        var chip = -1
        for (i in 0..2) {
            val slot = shown[i]
            val s = slot?.text.orEmpty()
            val typed = slot?.kind == Suggestion.Kind.Typed
            val fix = slot?.kind == Suggestion.Kind.Fix
            val emoji = slot?.kind == Suggestion.Kind.Emoji
            if (fix) chip = i
            this.words[i].text = if (typed) context.getString(R.string.keyboard_literal, s) else s
            this.words[i].background = if (fix) shape(key, dp(15).toFloat()) else null
            slotViews[i].contentDescription = when {
                s.isEmpty() -> null
                typed -> context.getString(R.string.keyboard_keep, s)
                fix -> context.getString(R.string.keyboard_correction, s)
                emoji -> context.getString(R.string.keyboard_suggest_emoji, s)
                else -> context.getString(R.string.keyboard_suggest, s)
            }
            slotViews[i].isEnabled = s.isNotEmpty()
        }
        val filled = (0..2).map { words[it].text.isNotEmpty() }
        dividers[0].visibility = if (chip == 0 || chip == 1 || !filled[0] || !filled[1]) INVISIBLE else VISIBLE
        dividers[1].visibility = if (chip == 1 || chip == 2 || !filled[1] || !filled[2]) INVISIBLE else VISIBLE
        weigh()
        update()
    }

    private fun weigh() {
        for (i in 0..2) {
            val word = words[i]
            val params = slotViews[i].layoutParams as LinearLayout.LayoutParams
            val weight = if (word.text.isEmpty()) 0f else maxOf(
                naturalWidth(word) + word.paddingLeft + word.paddingRight, dp(56).toFloat())
            if (params.weight == weight) continue
            params.weight = weight; slotViews[i].layoutParams = params
        }
    }

    private fun naturalWidth(word: TextView): Float {
        measurePaint.set(word.paint)
        measurePaint.textSize = dpToPx(StripText.SIZE, resources.displayMetrics)
        return measurePaint.measureText(word.text, 0, word.text.length)
    }

    fun updateBadge(badge: ly.anoma.hex.updates.Updates.KeyboardBadge?) {
        if (activeUpdateBadge == badge) return
        activeUpdateBadge = badge
        update()
    }

    fun undo(shown: Boolean) { undoing = shown; update() }
    fun undoDelete(shown: Boolean) { undoingDelete = shown; update() }
    fun calcResult(offer: CalcOffer?) { calc = offer; update() }

    val shownNotice get() = notice
    fun notice(notice: StripNotice?) {
        this.notice = notice
        noticeText.text = notice?.text; noticeText.contentDescription = notice?.text
        noticeClose.contentDescription = notice?.dismissLabel
        update()
    }

    fun inlineSuggestions(unpinned: List<View>, pinned: List<View>) {
        fillInline(inlineChips, unpinned)
        fillInline(inlinePinned, pinned)
        update()
    }

    private fun fillInline(row: LinearLayout, views: List<View>) {
        row.removeAllViews()
        for (view in views) {
            val params = LinearLayout.LayoutParams(view.layoutParams
                ?: ViewGroup.LayoutParams(dp(56), dp(30)))
            params.marginEnd = dp(6)
            row.addView(view, params)
        }
    }

    fun autoCheck(suggestion: String?) {
        autoCheckText = suggestion
        if (suggestion != null) {
            val preview = AssistantText.preview(suggestion, 44)
            assistantChip.text = context.getString(R.string.ai_autocheck_chip, preview)
            assistantChip.contentDescription = context.getString(R.string.ai_autocheck_apply, suggestion)
        } else {
            assistantChip.text = ""
            assistantChip.contentDescription = null
        }
        update()
    }

    fun update() {
        updateHexAndServicesFaces()
        liveNumericExpireRunnable?.let { removeCallbacks(it) }
        liveNumericExpireRunnable = null

        val spoken = idle && !choosing && noting
        val highNoticed = idle && !choosing && notice != null && !notice!!.lowPriority && !spoken
        val currentCalc = idle && !choosing && !highNoticed && calc != null
        val undoDel = idle && !choosing && !highNoticed && !currentCalc && undoingDelete
        val undo = idle && !choosing && !highNoticed && !currentCalc && !undoDel && undoing
        val selectionActions = if (idle && !choosing && !compact && !spoken && !highNoticed && !currentCalc && !undoDel && !undo)
            SelectionRules.actions(
                enabled = ime.feedback.selectionTools,
                hasSelection = ime.engine.hasSelection,
                secure = ime.engine.secure,
                learnsTyping = ime.engine.learnsTyping,
                keyEventEditor = ime.engine.keyEventEditor,
                assistantReady = ime.assistantReady,
                hasClipboard = ime.hasClipboard(),
                clipboardHistory = ime.feedback.clipboardHistory,
            )
        else emptyList()
        val hasSelectionBar = selectionActions.isNotEmpty()
        val chips = idle && !choosing && !spoken && !highNoticed && !currentCalc && !undoDel && !undo && !hasSelectionBar &&
            (inlineChips.childCount > 0 || inlinePinned.childCount > 0)
        val autoCheck = idle && !choosing && !spoken && !highNoticed && !currentCalc && !undoDel && !undo && !hasSelectionBar && !chips && autoCheckText != null
        val offerOtp = OtpCode.offer(
            enabled = ime.feedback.otpFromClipboard,
            history = ime.feedback.clipboardHistory,
            busy = !idle || choosing || spoken || highNoticed || undo || chips || hasSelectionBar || autoCheck || currentCalc || undoDel,
            secure = { ime.engine.secure },
            fresh = { ClipboardHistory.freshOtp(context) },
        )
        val liveClipCandidate = if (idle && !choosing && !spoken && !highNoticed && !currentCalc && !undoDel && !undo && !hasSelectionBar &&
            !chips && !autoCheck && offerOtp == null && ime.feedback.offerCopied) ime.freshLiveClip() else null
        val freshCopyCandidate = if (liveClipCandidate == null && offerOtp == null && idle && !choosing && !spoken && !highNoticed &&
            !currentCalc && !undoDel && !undo && !hasSelectionBar && !chips && !autoCheck)
            JustCopied.offer(
                enabled = ime.feedback.offerCopied,
                history = ime.feedback.clipboardHistory,
                tools = ime.feedback.keyboardTools,
                busy = false,
                secure = { ime.engine.secure },
                fresh = { ClipboardHistory.fresh(context) },
            ) else null
        val hasSuggestions = offered.any { it != null }
        val quickKeys = if (!ime.engine.secure) ime.feedback.quickBarKeys else emptyList()
        val idleMode = ime.feedback.idleBarMode
        val decision = StripPriorityRules.decide(
            StripPriorityInput(
                idle = idle,
                choosing = choosing,
                compact = compact,
                secure = ime.engine.secure,
                spoken = spoken,
                highNoticed = highNoticed,
                hasCalc = currentCalc,
                undoingDelete = undoDel,
                undoingDictation = undo,
                hasSelectionBar = hasSelectionBar,
                hasInlineAutofill = chips,
                hasAutoCheck = autoCheck,
                hasFreshOtp = offerOtp != null,
                liveClipAgeMs = liveClipCandidate?.let { (System.currentTimeMillis() - it.copiedAt).coerceAtLeast(0L) },
                hasFreshCopy = freshCopyCandidate != null,
                hasSuggestions = hasSuggestions,
                composingWord = ime.engine.isComposingWord,
                fieldEmptyBeforeCursor = ime.engine.isFieldEmptyBeforeCursor,
                keyboardToolsEnabled = ime.feedback.keyboardTools,
                toolsBetweenWords = ime.feedback.toolsBetweenWords,
                toolsPinned = toolsPinned,
                hasQuickKeys = quickKeys.isNotEmpty(),
                hasClipboardKeys = ime.feedback.clipboardKeys,
                hasClipboardHistory = ime.feedback.clipboardHistory,
                hasClipboard = ime.hasClipboard(),
                hasLowNotice = idle && !choosing && notice != null && notice!!.lowPriority && !spoken &&
                    !currentCalc && !undoDel && !undo && !chips && !hasSelectionBar && !autoCheck && !hasSuggestions &&
                    offerOtp == null && liveClipCandidate == null && freshCopyCandidate == null,
                mode = idleMode,
                pageHasDedicatedDigits = pageHasDedicatedDigits,
                pageIsPad = pageIsPad,
                pageIsSymbols = pageIsSymbols,
                incognito = ime.incognitoMode,
            )
        )
        if (decision.collapseForNoBar != lastCollapsed) {
            lastCollapsed = decision.collapseForNoBar
            onCollapseChanged?.invoke(decision.collapseForNoBar)
        }
        val show = decision.showSuggestions && decision.primary == StripSlot.Suggestions
        if (show) liveClipCandidate?.let { ime.dismissLiveClip(it.copiedAt, notify = false) }
        val showNumbers = decision.showNumbers
        val live = if (decision.primary == StripSlot.LiveClip) liveClipCandidate else null
        val fresh = if (decision.primary == StripSlot.FreshClip) freshCopyCandidate else null
        val freshOtp = if (decision.primary == StripSlot.Otp) offerOtp else null
        if (live != null && idleMode.isNumbersMode) {
            val waitMs = (StripPriorityRules.NUMERIC_LIVE_CLIP_MS - (System.currentTimeMillis() - live.copiedAt)).coerceAtLeast(0L) + 50L
            val r = Runnable { update() }
            liveNumericExpireRunnable = r
            postDelayed(r, waitMs)
        }
        showOtp(freshOtp)
        val busy = !idle || choosing || show || chips || hasSelectionBar || undo || highNoticed || autoCheck || freshOtp != null ||
            hint != holdHint || currentCalc || undoDel || decision.showTools || showNumbers
        if (show) copy?.let { ClipboardHistory.offered(it.copiedAt) }
        showCopy(live, fresh)
        val tools = if (decision.showTools && live == null && fresh == null && freshOtp == null && !currentCalc && !undoDel && !hasSelectionBar) {
            val wantTools = ime.feedback.keyboardTools || (idle && !choosing && !compact && !ime.engine.secure && idleMode == IdleBarMode.Tools)
            KeyboardTools.tools(enabled = wantTools,
                busy = false, secure = { ime.engine.secure },
                emoji = { !compact && ime.engine.emojiAvailable }, canUndo = { ime.engine.canUndoAutocorrection },
                clipboard = { ime.hasClipboard() }, history = { ime.feedback.clipboardHistory })
                .filter { !compact || it != StripTool.Clipboard }
        } else emptyList()
        val clipKeys = if (decision.showClipboardKeys) ClipboardKeys.keys(enabled = ime.feedback.clipboardKeys && !compact,
            free = true,
            secure = { ime.engine.secure }, history = { ime.feedback.clipboardHistory }) else emptyList()
        val lowNotice = decision.showLowNotice
        val noted = highNoticed || lowNotice
        clipKeysRow.visibility = if (clipKeys.isNotEmpty()) VISIBLE else GONE
        clipCopy.visibility = if (ClipKey.Copy in clipKeys) VISIBLE else GONE
        clipPaste.visibility = if (ClipKey.Paste in clipKeys) VISIBLE else GONE
        clipHistory.visibility = if (ClipKey.Clipboard in clipKeys) VISIBLE else GONE
        noticeRow.visibility = if (noted) VISIBLE else GONE
        calcRow.visibility = if (currentCalc) VISIBLE else GONE
        if (currentCalc && calc != null) {
            calcChip.text = context.getString(R.string.keyboard_calc_chip, calc!!.result)
            calcChip.contentDescription = context.getString(R.string.keyboard_insert_calc_result)
        }
        undoDeleteRow.visibility = if (undoDel) VISIBLE else GONE
        undoBox.visibility = if (undo) VISIBLE else GONE
        val shared = undo && spoken
        (undoBox.layoutParams as LinearLayout.LayoutParams).apply {
            if ((weight == 0f) != shared) { width = if (shared) LinearLayout.LayoutParams.WRAP_CONTENT else 0; weight = if (shared) 0f else 1f; undoBox.layoutParams = this }
        }
        val look = undoLook(shared)
        if (undoChip.text.isEmpty() == look.label) {
            undoChip.text = if (look.label) context.getString(R.string.keyboard_undo_dictation) else ""
            undoChip.contentDescription = if (look.label) null else context.getString(R.string.keyboard_undo_dictation)
            undoChip.compoundDrawablePadding = if (look.label) dp(6) else 0
            undoChip.setPadding(dp(if (look.label) 12 else 13), 0, dp(if (look.label) 14 else 13), 0)
        }
        if (statusText.maxLines != look.noteLines) {
            statusText.maxLines = look.noteLines
            statusText.includeFontPadding = look.noteLines == 1
            statusText.setLineSpacing(0f, if (look.noteLines == 1) 1f else 0.85f)
            if (look.noteLines == 1) {
                statusText.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE)
                statusText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f)
            } else statusText.setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, TypedValue.COMPLEX_UNIT_DIP)
        }
        inlineArea.visibility = if (chips) VISIBLE else GONE
        toolsKey.visibility = if (decision.showToolsToggle) VISIBLE else GONE
        toolsKey.isActivated = toolsPinned
        toolsKey.contentDescription = context.getString(if (toolsPinned) R.string.keyboard_tools_hide else R.string.keyboard_tools_show)
        slotRow.visibility = if (show) VISIBLE else GONE
        toolsRow.visibility = if (tools.isNotEmpty()) VISIBLE else GONE
        toolEmoji.visibility = if (StripTool.Emoji in tools) VISIBLE else GONE
        toolPaste.visibility = if (StripTool.Paste in tools) VISIBLE else GONE
        toolClipboard.visibility = if (StripTool.Clipboard in tools) VISIBLE else GONE
        toolUndo.visibility = if (StripTool.Undo in tools) VISIBLE else GONE
        assistantRow.visibility = if (autoCheck) VISIBLE else GONE
        selectionRow.visibility = if (hasSelectionBar) VISIBLE else GONE
        if (hasSelectionBar) renderSelectionActions(selectionActions)
        else selectionChips.removeAllViews()
        val showQuickKeys = decision.showQuickKeys
        if (showQuickKeys) renderQuickKeys(quickKeys) else quickKeysRow.visibility = GONE
        val showSecureClip = decision.showSecureClip
        secureClipRow.visibility = if (showSecureClip) VISIBLE else GONE
        if (showSecureClip) {
            securePasteChip.visibility = if (ime.hasClipboard()) VISIBLE else GONE
            secureHistoryChip.visibility = if (ime.feedback.clipboardHistory) VISIBLE else GONE
        }
        idleNumbersRow.visibility = if (showNumbers) VISIBLE else GONE
        val showIncognito = IncognitoRules.showStripBadge(ime.incognitoMode, ime.engine.secure, idle, choosing, compact)
        incognitoBadge.visibility = if (showIncognito) VISIBLE else GONE

        val badge = activeUpdateBadge
        val clipKeysEmpty = clipKeys.isEmpty()
        val sideIconsVisible = !showNumbers && !showQuickKeys && !showSecureClip && !hasSelectionBar && !currentCalc && !undoDel && !decision.collapseForNoBar
        val showAssistantKey = sideIconsVisible && showAssistantButton(
            assistantReady = ime.assistantReady,
            secure = ime.engine.secure,
            learnsTyping = ime.engine.learnsTyping,
            compact = compact,
            idle = idle,
            choosing = choosing,
            recording = !idle,
            clipKeysEmpty = clipKeysEmpty,
            autoCheck = autoCheck,
            freshOtp = freshOtp != null,
            live = live != null,
            chips = chips,
            noted = noted,
        )
        assistantKey.visibility = if (showAssistantKey) VISIBLE else GONE
        val showClipboardKey = sideIconsVisible && idle && !choosing && !compact && ime.feedback.clipboardHistory && !ime.engine.secure &&
            !show && !chips && !undo && !undoDel && !currentCalc && !noted && !autoCheck && live == null && fresh == null &&
            freshOtp == null && tools.isEmpty() && clipKeysEmpty
        clipboardKey.visibility = if (showClipboardKey) VISIBLE else GONE

        val showUpdate = sideIconsVisible && showUpdateButton(
            hasBadge = badge != null,
            idle = idle,
            choosing = choosing,
            compact = compact,
            secure = ime.engine.secure,
            showSuggestions = show,
            chips = chips,
            undo = undo || undoDel,
            noted = noted,
            autoCheck = autoCheck,
            live = live != null,
            fresh = fresh != null,
            freshOtp = freshOtp != null,
            toolsEmpty = tools.isEmpty(),
            clipKeysEmpty = clipKeysEmpty,
        )
        updateKey.visibility = if (showUpdate) VISIBLE else GONE
        if (showUpdate && badge != null) {
            val showLabel = showUpdateBadgeText(
                showSuggestions = show || showNumbers,
                downloading = badge.downloading,
                readyToInstall = badge.readyToInstall,
            )
            updateText.visibility = if (showLabel) VISIBLE else GONE
            if (showLabel) updateText.text = badge.label
            val iconLp = updateIcon.layoutParams as LinearLayout.LayoutParams
            val wantMargin = if (showLabel) dp(4) else 0
            if (iconLp.marginEnd != wantMargin) { iconLp.marginEnd = wantMargin; updateIcon.layoutParams = iconLp }
            val keyLp = updateKey.layoutParams as LinearLayout.LayoutParams
            val wantWidth = if (showLabel) LinearLayout.LayoutParams.WRAP_CONTENT else dp(28)
            if (keyLp.width != wantWidth) { keyLp.width = wantWidth; updateKey.layoutParams = keyLp }
            if (showLabel) updateKey.setPadding(dp(8), 0, dp(10), 0) else updateKey.setPadding(0, 0, 0, 0)
            updateKey.contentDescription = context.getString(R.string.keyboard_update_desc)
        }
        val showStatusHint = idle && (choosing || decision.primary == StripSlot.Hint || (decision.primary == StripSlot.None && !decision.collapseForNoBar)) &&
            !show && !showNumbers && !showQuickKeys && !showSecureClip && !hasSelectionBar && !chips && (!undo || spoken) && !undoDel && !currentCalc &&
            !noted && !autoCheck && freshOtp == null && live == null && tools.isEmpty() && fresh == null
        val showShapeHeader = showStatusHint && host.servicesOpen
        shapeHeaderRow.visibility = if (showShapeHeader) VISIBLE else GONE
        if (showShapeHeader) styleShapeHeaderChips()
        statusText.visibility = if (showStatusHint && !showShapeHeader) VISIBLE else GONE
        val auraActive = showHexAura(idle = idle, choosing = choosing, secure = ime.engine.secure)
        val updateHighlight = showUpdateDot(hasBadge = badge != null, idle = idle, choosing = choosing, secure = ime.engine.secure)
        hexAura.setAura(active = auraActive, highlighted = updateHighlight)
        styleMenuHeader(choosing)
    }

    private fun styleMenuHeader(open: Boolean) {
        if (open) {
            statusText.gravity = Gravity.CENTER_VERTICAL or (if (hexKeyLeft) Gravity.RIGHT else Gravity.LEFT)
            statusText.setTextColor(ink)
            statusText.setPadding(dp(12), 0, dp(12), 0)
        } else {
            statusText.gravity = Gravity.CENTER_VERTICAL
            statusText.setTextColor(quiet)
            statusText.setPadding(dp(10), 0, dp(4), 0)
        }
    }

    private fun styleShapeHeaderChips() {
        val cur = ime.feedback.keyboardShape
        for ((shape, chip) in shapeHeaderChips) {
            val active = shape == cur
            chip.useKeyFont(if (active) 600 else 500, paints.usePlexFont)
            chip.setTextColor(if (active) paints.choiceInk else paints.ink)
            chip.background = if (active) {
                GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat()
                    setColor(paints.choice)
                }
            } else {
                StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_pressed), GradientDrawable().apply {
                        cornerRadius = dp(10).toFloat(); setColor(paints.pressed)
                    })
                    addState(intArrayOf(), GradientDrawable().apply {
                        cornerRadius = dp(10).toFloat(); setColor(paints.key)
                    })
                }
            }
        }
    }

    private fun showCopy(live: LiveClip?, fresh: CopiedText?) {
        if (live != activeLiveCopy || fresh != copy) {
            removeCallbacks(copyExpired)
            activeLiveCopy = live
            copy = if (live == null) fresh else null
            when {
                live is LiveClip.Text -> {
                    val label = LiveClipRules.chipLabel(live.text, ime.feedback.otpFromClipboard)
                    copyThumb.setImageBitmap(null); copyThumb.tag = null; copyThumb.visibility = GONE
                    copyLabel.text = label; copyLabel.visibility = VISIBLE
                    copyPill.contentDescription = context.getString(R.string.keyboard_paste_copied, label)
                    postDelayed(copyExpired, (live.copiedAt + LiveClipRules.FRESH_MS - System.currentTimeMillis()).coerceAtLeast(0) + 1)
                }
                live is LiveClip.Image -> {
                    val keyTag = live.uri to live.copiedAt
                    val bmp = ime.liveClipThumbnail(live.uri, live.copiedAt)
                    if (bmp != null) {
                        copyThumb.setImageBitmap(bmp); copyThumb.tag = keyTag
                        copyThumb.visibility = VISIBLE; copyLabel.visibility = GONE
                    } else {
                        copyThumb.setImageBitmap(null); copyThumb.tag = null; copyThumb.visibility = GONE
                        copyLabel.text = context.getString(R.string.keyboard_copied_image); copyLabel.visibility = VISIBLE
                    }
                    copyPill.contentDescription = context.getString(R.string.keyboard_copied_image)
                    postDelayed(copyExpired, (live.copiedAt + LiveClipRules.FRESH_MS - System.currentTimeMillis()).coerceAtLeast(0) + 1)
                }
                fresh != null -> {
                    val label = JustCopied.label(fresh.text)
                    copyThumb.setImageBitmap(null); copyThumb.tag = null; copyThumb.visibility = GONE
                    copyLabel.text = label; copyLabel.visibility = VISIBLE
                    copyPill.contentDescription = context.getString(R.string.keyboard_paste_copied, label)
                    postDelayed(copyExpired, (fresh.copiedAt + JustCopied.FRESH_MS - System.currentTimeMillis()).coerceAtLeast(0) + 1)
                }
                else -> {
                    copyThumb.setImageBitmap(null); copyThumb.tag = null; copyThumb.visibility = GONE
                }
            }
        } else if (live is LiveClip.Image) {
            val keyTag = live.uri to live.copiedAt
            val bmp = ime.liveClipThumbnail(live.uri, live.copiedAt)
            if (bmp != null && copyThumb.tag != keyTag) {
                copyThumb.setImageBitmap(bmp); copyThumb.tag = keyTag
                copyThumb.visibility = VISIBLE; copyLabel.visibility = GONE
            }
        }
        copyRow.visibility = if (live != null || fresh != null) VISIBLE else GONE
    }

    private fun showOtp(fresh: FreshOtp?) {
        if (fresh != otp) {
            removeCallbacks(otpExpired)
            otp = fresh
            if (fresh != null) {
                otpChip.text = context.getString(R.string.keyboard_otp_chip, fresh.code)
                postDelayed(otpExpired, (fresh.copiedAt + OtpCode.TTL_MS - System.currentTimeMillis()).coerceAtLeast(0) + 1)
            }
        }
        otpRow.visibility = if (fresh != null) VISIBLE else GONE
    }

    private fun localeIsRtl(): Boolean = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL

    private fun styleQuickPill(tv: TextView, label: String, onClick: () -> Unit) {
        tv.apply {
            text = label
            useKeyFont(500, paints.usePlexFont)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f)
            setTextColor(ink)
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            isFocusable = true
            contentDescription = label
            setPadding(dp(12), 0, dp(12), 0)
            background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), GradientDrawable().apply {
                    cornerRadius = dp(15).toFloat(); setColor(paints.pressed)
                })
                addState(intArrayOf(), GradientDrawable().apply {
                    cornerRadius = dp(15).toFloat(); setColor(key)
                })
            }
            setOnClickListener {
                host.flushRollover()
                tap(context, ime.feedback.haptics, Tap.Press, ime.feedback.vibrationPercent)
                onClick()
            }
        }
    }

    private fun renderSelectionActions(actions: List<SelectionAction>) {
        selectionChips.removeAllViews()
        val localTransforms = if (!ime.engine.secure && !ime.engine.keyEventEditor) {
            TextTransforms.availableFor(
                text = ime.selectedTextPreview(),
                secure = ime.engine.secure,
                keyEventEditor = ime.engine.keyEventEditor,
                arabicStyle = ime.feedback.arabicStyle,
                maxTransforms = 4,
            ).filter { it != TextTransformKind.FixLayout }
        } else emptyList()
        var idx = 0
        for (act in actions) {
            val label = context.getString(when (act) {
                SelectionAction.FixLayout -> R.string.selection_action_fix_layout
                SelectionAction.Fix -> R.string.selection_action_fix
                SelectionAction.Translate -> R.string.selection_action_translate
                SelectionAction.Assistant -> R.string.ai_assistant_title
                SelectionAction.Copy -> R.string.keyboard_tool_copy
                SelectionAction.Cut -> R.string.selection_action_cut
                SelectionAction.Paste -> R.string.keyboard_tool_paste
                SelectionAction.Clipboard -> R.string.keyboard_menu_clipboard
            })
            val tv = TextView(context)
            styleQuickPill(tv, label) {
                when (act) {
                    SelectionAction.FixLayout -> ime.applySelectionTransform(TextTransformKind.FixLayout)
                    SelectionAction.Fix -> host.openAssistantWithTool("fix")
                    SelectionAction.Translate -> host.openAssistantWithTool("translate")
                    SelectionAction.Assistant -> host.openAssistant()
                    SelectionAction.Copy -> ime.copySelection()
                    SelectionAction.Cut -> ime.cutSelection()
                    SelectionAction.Paste -> ime.pasteClipboard()
                    SelectionAction.Clipboard -> host.openClipboard()
                }
            }
            selectionChips.addView(tv, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(30)).apply {
                if (idx > 0) marginStart = dp(5)
            })
            idx++
        }
        for (kind in localTransforms) {
            val label = when (kind) {
                TextTransformKind.DigitsToArabic -> "٠١٢"
                TextTransformKind.DigitsToLatin -> "012"
                TextTransformKind.UpperCase -> "UPPER"
                TextTransformKind.LowerCase -> "lower"
                TextTransformKind.Capitalize -> "Aa"
                TextTransformKind.StripDiacritics -> context.getString(R.string.transform_strip_diacritics)
                TextTransformKind.StripTatweel -> context.getString(R.string.transform_strip_tatweel)
                TextTransformKind.NormalizeSpaces -> context.getString(R.string.transform_normalize_spaces)
                TextTransformKind.FixLayout -> context.getString(R.string.selection_action_fix_layout)
            }
            val tv = TextView(context)
            styleQuickPill(tv, label) { ime.applySelectionTransform(kind) }
            selectionChips.addView(tv, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(30)).apply {
                if (idx > 0) marginStart = dp(5)
            })
            idx++
        }
    }

    private fun renderQuickKeys(keys: List<QuickKey>) {
        val signature = keys.joinToString("\u0001") { it.label + "\u0000" + it.text }
        if (quickKeysChips.tag != signature) {
            quickKeysChips.tag = signature
            quickKeysChips.removeAllViews()
            for ((i, qk) in keys.withIndex()) {
                val tv = TextView(context)
                styleQuickPill(tv, qk.label) { ime.engine.type(qk.text) }
                quickKeysChips.addView(tv, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(30)).apply {
                    if (i > 0) marginStart = dp(5)
                })
            }
        }
        quickKeysRow.visibility = VISIBLE
    }

    fun menuOpened() { statusText.isClickable = true }
    fun menuClosed() { statusText.isClickable = false; menuKey.text = context.getString(R.string.keyboard_menu_open); statusText.text = hint }
    fun title(text: String) { statusText.text = text }

    fun status(phase: SpeechPhase, hint: String, menuVisible: Boolean, note: Boolean = false) {
        this.hint = hint
        noting = note && phase == SpeechPhase.Idle
        val wasIdle = idleRow.visibility == VISIBLE
        idle = phase == SpeechPhase.Idle
        if (!menuVisible) { statusText.isClickable = false; menuKey.text = context.getString(R.string.keyboard_menu_open); statusText.text = hint }
        if (idle != wasIdle) showIdle(idle)
        updateHexAndServicesFaces()
        val state = context.getString(if (phase == SpeechPhase.Transcribing) R.string.keyboard_transcribing else R.string.keyboard_recording)
        if (idle) scope.contentDescription = null else scope.postDelayed({ if (!this.idle) scope.contentDescription = state }, 200)
        if (idle || phase == SpeechPhase.Opening) scope.clear()
    }

    fun prepare(phase: SpeechPhase, hint: String) { this.hint = hint; idle = phase == SpeechPhase.Idle }
    fun setLevel(value: Float) = scope.push(value)

    private fun showIdle(idle: Boolean) {
        reveal?.cancel(); reveal = null
        idleRow.visibility = if (idle) VISIBLE else GONE
        well.visibility = if (idle) GONE else VISIBLE
        well.clipBounds = null
        updateHexAndServicesFaces()
        if (idle || !ValueAnimator.areAnimatorsEnabled()) return
        well.alpha = 0f
        reveal = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 220; interpolator = DecelerateInterpolator()
            addUpdateListener { well.alpha = it.animatedValue as Float }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (reveal === animation) { well.alpha = 1f; reveal = null }
                }
            })
            start()
        }
    }

    fun cancelGestures() {
        removeCallbacks(hold)
        held = false; tracking = false
        hexKey.isPressed = false
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        update()
    }

    override fun onDetachedFromWindow() {
        hexAura.setAura(active = false, highlighted = false)
        removeCallbacks(copyExpired)
        removeCallbacks(otpExpired)
        liveNumericExpireRunnable?.let { removeCallbacks(it) }
        liveNumericExpireRunnable = null
        cancelGestures()
        reveal?.cancel(); reveal = null
        super.onDetachedFromWindow()
    }

    private class Word(context: Context) : TextView(context) {
        private val measure = TextPaint()
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                val available = MeasureSpec.getSize(widthMeasureSpec) - compoundPaddingLeft - compoundPaddingRight
                measure.set(paint)
                val fitted = fitTextSize(available.toFloat(), StripText.SIZE, StripText.MIN) { sp ->
                    measure.textSize = dpToPx(sp, resources.displayMetrics)
                    ceil(measure.measureText(text, 0, text.length))
                }
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, fitted)
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }

    private fun toolButton(res: Int, label: Int, action: () -> Unit) = FrameLayout(context).apply {
        isFocusable = true; contentDescription = context.getString(label)
        addView(View(context).apply { isDuplicateParentStateEnabled = true; background = pressable(android.graphics.Color.TRANSPARENT) },
            LayoutParams(pill, pill, Gravity.CENTER))
        addView(icon(res), LayoutParams(dp(19), dp(19), Gravity.CENTER))
        setOnClickListener { host.flushRollover(); action() }
    }

    private fun icon(res: Int) = ImageView(context).apply { setImageResource(res); imageTintList = ColorStateList.valueOf(ink) }
    private fun shape(fill: Int, radius: Float) = GradientDrawable().apply { setColor(fill); cornerRadius = radius }
    private fun pressable(fill: Int) = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(paints.pressed) })
        addState(intArrayOf(), GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(fill) })
    }
}

private fun dpToPx(size: Float, metrics: DisplayMetrics): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, size, metrics)

internal data class UndoLook(val label: Boolean, val noteLines: Int)
internal fun undoLook(shared: Boolean) = if (shared) UndoLook(label = false, noteLines = 2) else UndoLook(label = true, noteLines = 1)

internal fun showAssistantButton(
    assistantReady: Boolean,
    secure: Boolean,
    learnsTyping: Boolean,
    compact: Boolean,
    idle: Boolean,
    choosing: Boolean,
    recording: Boolean,
    clipKeysEmpty: Boolean,
    autoCheck: Boolean,
    freshOtp: Boolean,
    live: Boolean,
    chips: Boolean,
    noted: Boolean,
): Boolean = idle && !autoCheck && !freshOtp && !live && !chips && !noted &&
    AssistantText.canShowStripButton(assistantReady, secure, learnsTyping, compact, idle, choosing, recording, clipKeysEmpty)

internal fun showUpdateButton(
    hasBadge: Boolean,
    idle: Boolean,
    choosing: Boolean,
    compact: Boolean,
    secure: Boolean,
    showSuggestions: Boolean,
    chips: Boolean,
    undo: Boolean,
    noted: Boolean,
    autoCheck: Boolean,
    live: Boolean,
    fresh: Boolean,
    freshOtp: Boolean,
    toolsEmpty: Boolean,
    clipKeysEmpty: Boolean,
): Boolean = hasBadge && idle && !choosing && !compact && !secure &&
    !chips && !undo && !noted && !autoCheck && !live && !fresh && !freshOtp &&
    toolsEmpty && clipKeysEmpty

internal fun showUpdateBadgeText(
    showSuggestions: Boolean,
    downloading: Boolean,
    readyToInstall: Boolean,
): Boolean = !showSuggestions || downloading

internal fun showUpdateDot(
    hasBadge: Boolean,
    idle: Boolean,
    choosing: Boolean,
    secure: Boolean,
): Boolean = hasBadge && idle && !choosing && !secure

internal enum class UpdatePulseMode { Off, Static, Animated }

internal fun updatePulseMode(active: Boolean, animatorsEnabled: Boolean): UpdatePulseMode = when {
    !active -> UpdatePulseMode.Off
    animatorsEnabled -> UpdatePulseMode.Animated
    else -> UpdatePulseMode.Static
}
