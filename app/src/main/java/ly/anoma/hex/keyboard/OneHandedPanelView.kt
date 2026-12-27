package ly.anoma.hex.keyboard

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.roundToInt
import ly.anoma.hex.R
import ly.anoma.hex.useKeyFont

/** Side panel shown beside the keyboard in One-Handed mode (ikey22-style):
 * center 2D cursor trackpad and bottom quick edit actions. */
internal class OneHandedPanelView(
    context: Context,
    private val ime: HexKeyboard,
    private val paints: KeyPaints,
) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private fun dp(value: Number) = (value.toFloat() * density).roundToInt()
    private val trackpad = CursorTrackpadView(context, ime, paints)
    private val bottomBar = LinearLayout(context)
    private var panelHeight = 0

    fun initHeight(height: Int) {
        if (height > 0 && panelHeight != height) {
            panelHeight = height
            requestLayout()
        }
    }

    init {
        orientation = VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        setBackgroundColor(paints.background)
        setPadding(dp(4), dp(6), dp(4), dp(8))

        // 2D cursor trackpad fills available middle space
        addView(trackpad, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply {
            topMargin = dp(6); bottomMargin = dp(6)
        })

        // Bottom quick editing buttons (hidden in secure fields)
        bottomBar.orientation = HORIZONTAL
        bottomBar.gravity = Gravity.CENTER
        addView(bottomBar, LayoutParams(LayoutParams.MATCH_PARENT, dp(34)))
        bottomBar.addView(iconButton("↤", R.string.one_handed_start_desc) { ime.sendCursorEdge(end = false) },
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        bottomBar.addView(iconButton("↦", R.string.one_handed_end_desc) { ime.sendCursorEdge(end = true) },
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(2) })
        bottomBar.addView(iconButton("⧉", R.string.keyboard_tool_copy) { ime.copyAllField() },
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(2) })
        bottomBar.addView(iconButton("✂", R.string.services_cut_all) { ime.cutAllField() },
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(2) })
        bottomBar.addView(iconButton("⌫", R.string.services_delete_all) { ime.deleteAllField() },
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(2) })
    }

    fun updateState(secure: Boolean) {
        trackpad.visibility = VISIBLE
        bottomBar.visibility = if (secure) GONE else VISIBLE
    }

    fun cancelTouch() = trackpad.cancelTouch()

    private fun iconButton(label: String, descRes: Int, onClick: () -> Unit): TextView = TextView(context).apply {
        text = label
        useKeyFont(600, paints.usePlexFont)
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f)
        setTextColor(paints.ink)
        gravity = Gravity.CENTER
        includeFontPadding = false
        isFocusable = true
        contentDescription = context.getString(descRes)
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), GradientDrawable().apply {
                cornerRadius = dp(8).toFloat(); setColor(paints.pressed)
            })
            addState(intArrayOf(), GradientDrawable().apply {
                cornerRadius = dp(8).toFloat(); setColor(paints.key)
            })
        }
        setOnClickListener {
            tap(context, ime.feedback.haptics, Tap.Press, ime.feedback.vibrationPercent)
            onClick()
        }
    }
}

/** Smooth 2D cursor trackpad: horizontal drag moves cursor char-by-char; vertical drag sends Up/Down key events. */
private class CursorTrackpadView(
    context: Context,
    private val ime: HexKeyboard,
    private val paints: KeyPaints,
) : FrameLayout(context) {
    private val density = resources.displayMetrics.density
    private fun dp(value: Float) = (value * density).roundToInt()
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = (paints.quiet and 0xFFFFFF) or (0x38 shl 24)
        style = Paint.Style.FILL
    }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = (paints.ink and 0xFFFFFF) or (0x30 shl 24)
        style = Paint.Style.FILL
    }
    private val thumbRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = (paints.ink and 0xFFFFFF) or (0x80 shl 24)
        style = Paint.Style.STROKE
        strokeWidth = dp(1.5f).toFloat()
    }
    private val surface = GradientDrawable().apply {
        cornerRadius = dp(13f).toFloat()
        setColor(paints.key)
    }
    private val hint = TextView(context).apply {
        text = context.getString(R.string.one_handed_trackpad_hint)
        useKeyFont(500, paints.usePlexFont)
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11f)
        setTextColor(paints.quiet)
        gravity = Gravity.CENTER
        includeFontPadding = false
        maxLines = 3
    }
    private var activePointer = MotionEvent.INVALID_POINTER_ID
    private var anchorX = 0f
    private var anchorY = 0f
    private var thumbX = -1f
    private var thumbY = -1f
    private val horizontalStep get() = KeyboardMetrics.CURSOR_STEP * density
    private val verticalStep get() = 20f * density
    private var slideCursor: CursorSlide? = null

    init {
        setWillNotDraw(false)
        addView(hint, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        surface.setBounds(0, 0, w, h)
    }

    override fun onDraw(canvas: Canvas) {
        surface.draw(canvas)
        val step = dp(10f).toFloat().coerceAtLeast(8f)
        var y = step
        while (y < height) {
            var x = step
            while (x < width) {
                canvas.drawCircle(x, y, 1.2f * density, dotPaint)
                x += step
            }
            y += step
        }
        if (activePointer != MotionEvent.INVALID_POINTER_ID || thumbX >= 0f) {
            canvas.drawCircle(thumbX, thumbY, 17f * density, thumbPaint)
            canvas.drawCircle(thumbX, thumbY, 17f * density, thumbRing)
            canvas.drawCircle(thumbX, thumbY, 5f * density, dotThumbPaint)
        }
    }

    private val dotThumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = paints.ink
        style = Paint.Style.FILL
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (ime.engine.secure) return false
                activePointer = event.getPointerId(0)
                anchorX = event.x; anchorY = event.y
                thumbX = event.x.coerceIn(18f * density, (width - 18f * density).coerceAtLeast(18f * density))
                thumbY = event.y.coerceIn(18f * density, (height - 18f * density).coerceAtLeast(18f * density))
                slideCursor = null
                hint.visibility = INVISIBLE
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val idx = event.findPointerIndex(activePointer)
                if (idx < 0) return true
                val x = event.getX(idx)
                val y = event.getY(idx)
                thumbX = x.coerceIn(18f * density, (width - 18f * density).coerceAtLeast(18f * density))
                thumbY = y.coerceIn(18f * density, (height - 18f * density).coerceAtLeast(18f * density))
                val dx = x - anchorX
                if (abs(dx) >= horizontalStep) {
                    val steps = if (dx > 0) 1 else -1
                    val slide = slideCursor ?: ime.engine.cursorSlide().also { slideCursor = it }
                    val moved = slide.moveTo(steps)
                    anchorX = x
                    if (moved && ime.feedback.slideTicks && ime.feedback.haptics) {
                        tap(context, true, Tap.Release, ime.feedback.vibrationPercent)
                    }
                }
                val dy = y - anchorY
                if (abs(dy) >= verticalStep) {
                    val up = dy < 0f
                    ime.sendCursorVertical(up)
                    anchorY = y
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                cancelTouch()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    fun cancelTouch() {
        activePointer = MotionEvent.INVALID_POINTER_ID
        thumbX = -1f; thumbY = -1f; slideCursor = null
        hint.visibility = VISIBLE
        invalidate()
    }
}
