package ly.anoma.hex.keyboard

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import ly.anoma.hex.R
import ly.anoma.hex.useInter
import kotlin.math.roundToInt

/** «اكتب لي» request bar above the visible keys: keys keep typing into this field (KeyboardEngine.assistantQuery),
 * never into the app's field. Return or the Write button submits; ✕ closes back to the assistant panel. */
internal class AssistantRequestBar(
    context: Context,
    private val paints: KeyPaints,
    private val submit: (String) -> Unit,
    private val close: () -> Unit,
) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private fun dp(value: Float) = (value * density).roundToInt()
    private var current = ""

    private val query = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f); useInter(450); setTextColor(paints.ink)
        isSingleLine = true; includeFontPadding = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val caret = View(context).apply { setBackgroundColor(paints.ink) }
    private val hint = TextView(context).apply {
        text = context.getString(R.string.ai_write_hint)
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f); useInter(450); setTextColor(paints.quiet)
        isSingleLine = true; includeFontPadding = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val scroller = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER
    }
    private val action = TextView(context).apply {
        text = context.getString(R.string.ai_write_action)
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f); useInter(550); gravity = Gravity.CENTER
        includeFontPadding = false; isFocusable = true; minimumWidth = dp(52f)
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
            setOnClickListener { close() }
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_cancel); imageTintList = ColorStateList.valueOf(paints.quiet)
            }, FrameLayout.LayoutParams(dp(18f), dp(18f), Gravity.CENTER))
        }
        pill.addView(closeKey, LayoutParams(dp(36f), dp(40f)))
        val inner = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6f), 0, dp(4f), 0)
            addView(query, LayoutParams(-2, -2))
            addView(caret, LayoutParams(dp(1.5f).coerceAtLeast(1), dp(18f)).apply { marginStart = dp(1f) })
            addView(hint, LayoutParams(-2, -2).apply { marginStart = dp(1f) })
        }
        scroller.addView(inner, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        pill.addView(scroller, LayoutParams(0, dp(40f), 1f))
        pill.addView(action, LayoutParams(LayoutParams.WRAP_CONTENT, dp(32f)).apply { marginEnd = dp(2f) })
        addView(pill, LayoutParams(LayoutParams.MATCH_PARENT, dp(40f)))
        show("")
    }

    fun show(text: String) {
        current = text
        query.text = text
        hint.visibility = if (text.isEmpty()) VISIBLE else GONE
        action.isEnabled = text.isNotBlank()
        action.alpha = if (text.isNotBlank()) 1f else 0.45f
        action.background = GradientDrawable().apply {
            cornerRadius = dp(16f).toFloat(); setColor(paints.ink)
        }
        action.setTextColor(context.getColor(R.color.page))
        scroller.post { scroller.fullScroll(View.FOCUS_FORWARD) }
    }
}
