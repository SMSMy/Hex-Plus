package ly.anoma.hex.keyboard

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import ly.anoma.hex.R
import ly.anoma.hex.speech.SpeechPhase
import ly.anoma.hex.useInter
import kotlin.math.roundToInt

/** «اكتب لي» request bar above the visible keys: keys keep typing into this field (KeyboardEngine.assistantQuery),
 * never into the app's field. Includes Paste, Copy, and the Hex dictation button (tap to dictate / stop, hold 350 ms
 * for push-to-talk). Return or the Write button submits; ✕ cancels dictation or closes back to the assistant panel. */
internal class AssistantRequestBar(
    context: Context,
    private val paints: KeyPaints,
    private val submit: (String) -> Unit,
    private val close: () -> Unit,
    private val copy: (String) -> Unit,
    private val paste: () -> Unit,
    private val hexTap: () -> Unit,
    private val hexHoldStart: () -> Boolean,
    private val hexHoldEnd: () -> Unit,
    private val hexCancel: () -> Unit,
) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private fun dp(value: Float) = (value * density).roundToInt()
    private var current = ""
    private var phase = SpeechPhase.Idle
    private var noteText: String? = null
    private var hexHeld = false
    private var hexTracking = false
    private val holdRunnable = Runnable { if (hexTracking) hexHeld = hexHoldStart() }
    private val resetCopyIcon = Runnable {
        copyIcon.setImageResource(R.drawable.ic_copy)
        copyIcon.imageTintList = ColorStateList.valueOf(if (current.isNotBlank()) paints.ink else paints.quiet)
    }

    private val query = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f); useInter(450); setTextColor(paints.ink)
        isSingleLine = true; includeFontPadding = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val caret = View(context).apply { setBackgroundColor(paints.ink) }
    private val hint = TextView(context).apply {
        text = context.getString(R.string.ai_write_hint)
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f); useInter(450); setTextColor(paints.quiet)
        isSingleLine = true; includeFontPadding = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val scroller = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER
    }
    private val pasteKey = FrameLayout(context).apply {
        isFocusable = true; contentDescription = context.getString(R.string.keyboard_tool_paste)
        setOnClickListener { paste() }
        addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_paste); imageTintList = ColorStateList.valueOf(paints.quiet)
        }, FrameLayout.LayoutParams(dp(18f), dp(18f), Gravity.CENTER))
    }
    private val copyIcon = ImageView(context).apply {
        setImageResource(R.drawable.ic_copy); imageTintList = ColorStateList.valueOf(paints.quiet)
    }
    private val copyKey = FrameLayout(context).apply {
        isFocusable = true; contentDescription = context.getString(R.string.keyboard_tool_copy)
        setOnClickListener {
            if (current.isBlank()) return@setOnClickListener
            copy(current)
            copyIcon.setImageResource(R.drawable.ic_check)
            copyIcon.imageTintList = ColorStateList.valueOf(context.getColor(R.color.agent_accent))
            removeCallbacks(resetCopyIcon)
            postDelayed(resetCopyIcon, 1_200L)
        }
        addView(copyIcon, FrameLayout.LayoutParams(dp(18f), dp(18f), Gravity.CENTER))
    }
    private val hexMark = ImageView(context).apply {
        setImageResource(R.drawable.ic_hex_plus_mark); imageTintList = null
    }
    private val hexCheck = ImageView(context).apply {
        setImageResource(R.drawable.ic_check); imageTintList = ColorStateList.valueOf(paints.ink)
        visibility = GONE
    }
    private val hexSpinner = ProgressBar(context, null, 0, android.R.style.Widget_Material_ProgressBar_Small).apply {
        indeterminateTintList = ColorStateList.valueOf(paints.ink)
        visibility = GONE
    }
    private val hexKey = FrameLayout(context).apply {
        isFocusable = true; contentDescription = context.getString(R.string.keyboard_hex)
        addView(hexMark, FrameLayout.LayoutParams(dp(20f), dp(20f), Gravity.CENTER))
        addView(hexCheck, FrameLayout.LayoutParams(dp(18f), dp(18f), Gravity.CENTER))
        addView(hexSpinner, FrameLayout.LayoutParams(dp(18f), dp(18f), Gravity.CENTER))
        setOnClickListener { hexTap() }
        setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    hexHeld = false; hexTracking = true; v.isPressed = true
                    if (phase == SpeechPhase.Idle) postDelayed(holdRunnable, 350L)
                }
                MotionEvent.ACTION_UP -> {
                    removeCallbacks(holdRunnable); v.isPressed = false
                    if (hexHeld) hexHoldEnd() else if (hexTracking) v.performClick()
                    hexHeld = false; hexTracking = false
                }
                MotionEvent.ACTION_CANCEL -> {
                    removeCallbacks(holdRunnable); v.isPressed = false
                    if (hexHeld) hexCancel()
                    hexHeld = false; hexTracking = false
                }
            }
            true
        }
    }
    private val action = TextView(context).apply {
        text = context.getString(R.string.ai_write_action)
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f); useInter(550); gravity = Gravity.CENTER
        includeFontPadding = false; isFocusable = true; minimumWidth = dp(48f)
        setPadding(dp(10f), 0, dp(10f), 0)
        setOnClickListener { if (current.isNotBlank()) submit(current.trim()) }
    }

    init {
        layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(8f), dp(4f), dp(8f), dp(4f))
        val pill = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply { cornerRadius = dp(20f).toFloat(); setColor(paints.key) }
            setPadding(dp(4f), 0, dp(4f), 0)
        }
        val closeKey = FrameLayout(context).apply {
            isFocusable = true; contentDescription = context.getString(R.string.ai_write_close)
            setOnClickListener { if (phase != SpeechPhase.Idle) hexCancel() else close() }
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_cancel); imageTintList = ColorStateList.valueOf(paints.quiet)
            }, FrameLayout.LayoutParams(dp(18f), dp(18f), Gravity.CENTER))
        }
        pill.addView(closeKey, LayoutParams(dp(34f), dp(40f)))
        val inner = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4f), 0, dp(4f), 0)
            addView(query, LayoutParams(-2, -2))
            addView(caret, LayoutParams(dp(1.5f).coerceAtLeast(1), dp(18f)).apply { marginStart = dp(1f) })
            addView(hint, LayoutParams(-2, -2).apply { marginStart = dp(1f) })
        }
        scroller.addView(inner, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        pill.addView(scroller, LayoutParams(0, dp(40f), 1f))
        pill.addView(pasteKey, LayoutParams(dp(32f), dp(40f)))
        pill.addView(copyKey, LayoutParams(dp(32f), dp(40f)))
        pill.addView(hexKey, LayoutParams(dp(34f), dp(40f)))
        pill.addView(action, LayoutParams(LayoutParams.WRAP_CONTENT, dp(32f)).apply { marginEnd = dp(2f) })
        addView(pill, LayoutParams(LayoutParams.MATCH_PARENT, dp(40f)))
        show("")
    }

    fun show(text: String) {
        current = text
        query.text = text
        if (text.isNotEmpty()) noteText = null
        updateHint()
        val hasText = text.isNotBlank()
        copyKey.isEnabled = hasText
        copyKey.alpha = if (hasText) 1f else 0.35f
        copyIcon.imageTintList = ColorStateList.valueOf(if (hasText) paints.ink else paints.quiet)
        action.isEnabled = hasText
        action.alpha = if (hasText) 1f else 0.45f
        action.background = GradientDrawable().apply {
            cornerRadius = dp(16f).toFloat(); setColor(paints.ink)
        }
        action.setTextColor(context.getColor(R.color.page))
        scroller.post { scroller.fullScroll(View.FOCUS_FORWARD) }
    }

    fun speechStatus(nextPhase: SpeechPhase, note: String?) {
        phase = nextPhase
        noteText = note
        val processing = nextPhase == SpeechPhase.Transcribing
        val listening = nextPhase == SpeechPhase.Opening || nextPhase == SpeechPhase.Listening
        hexMark.visibility = if (nextPhase == SpeechPhase.Idle) VISIBLE else GONE
        hexCheck.visibility = if (listening) VISIBLE else GONE
        hexSpinner.visibility = if (processing) VISIBLE else GONE
        hexKey.background = if (listening || processing) {
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(context.getColor(R.color.agent_accent).let { (it and 0x00FFFFFF) or 0x26000000 })
            }
        } else null
        hexKey.contentDescription = context.getString(when {
            nextPhase == SpeechPhase.Idle -> R.string.keyboard_hex
            processing -> R.string.keyboard_transcribing
            else -> R.string.keyboard_finish_dictation
        })
        updateHint()
    }

    private fun updateHint() {
        val statusLabel = when {
            phase == SpeechPhase.Opening || phase == SpeechPhase.Listening -> context.getString(R.string.keyboard_recording)
            phase == SpeechPhase.Transcribing -> context.getString(R.string.keyboard_transcribing)
            noteText != null && current.isEmpty() -> noteText!!
            else -> context.getString(R.string.ai_write_hint)
        }
        hint.text = statusLabel
        val showHint = current.isEmpty() || phase != SpeechPhase.Idle
        hint.visibility = if (showHint) VISIBLE else GONE
        caret.visibility = if (phase == SpeechPhase.Idle) VISIBLE else GONE
        query.visibility = if (phase != SpeechPhase.Idle && current.isNotEmpty()) GONE else VISIBLE
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(holdRunnable)
        removeCallbacks(resetCopyIcon)
        super.onDetachedFromWindow()
    }
}
