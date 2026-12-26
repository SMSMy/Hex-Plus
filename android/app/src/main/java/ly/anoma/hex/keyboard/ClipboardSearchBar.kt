package ly.anoma.hex.keyboard

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import ly.anoma.hex.R
import ly.anoma.hex.useKeyFont
import kotlin.math.roundToInt

/** Query state while the live clipboard search bar is open: keys type here instead of the app field. */
internal class ClipboardQuery(private val changed: (String) -> Unit, private val done: () -> Unit) {
    var text = ""
        private set

    fun type(value: String) {
        if ('\n' in value) { done(); return }
        if (text.length >= MAX) return
        text = (text + value).take(MAX)
        changed(text)
    }

    fun delete() {
        if (text.isEmpty()) return
        text = text.dropLast(1)
        changed(text)
    }

    fun clear() {
        if (text.isEmpty()) return
        text = ""
        changed(text)
    }

    fun enter() = done()

    private companion object { const val MAX = 40 }
}

/** The clipboard search's top row of matching visible item chips and bottom rounded search field,
 * strictly themed with [KeyPaints] so light and dark themes both stay legible. */
internal class ClipboardSearchView(
    context: Context,
    paints: KeyPaints,
    private val pick: (CopiedText) -> Unit,
    private val clearQuery: () -> Unit,
    private val close: () -> Unit,
) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private fun dp(value: Float) = (value * density).roundToInt()
    private val ink = paints.ink
    private val quiet = paints.quiet
    private val fill = paints.key
    private val pressed = paints.pressed
    private val usePlexFont = paints.usePlexFont

    private val results = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        setPadding(dp(6f), 0, dp(6f), 0)
    }
    private val scroller = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        isFillViewport = true
        addView(results)
    }
    private val empty = TextView(context).apply {
        text = context.getString(R.string.keyboard_clipboard_search_none)
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f)
        useKeyFont(450, paints.usePlexFont)
        setTextColor(quiet)
        gravity = Gravity.CENTER_VERTICAL
        includeFontPadding = false
        visibility = GONE
    }
    private val query = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f)
        useKeyFont(450, paints.usePlexFont)
        setTextColor(ink)
        isSingleLine = true
        includeFontPadding = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val hint = TextView(context).apply {
        text = context.getString(R.string.keyboard_clipboard_search_hint)
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f)
        useKeyFont(450, paints.usePlexFont)
        setTextColor(quiet)
        isSingleLine = true
        includeFontPadding = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val caret = View(context).apply { setBackgroundColor(ink) }
    private val clearKey = FrameLayout(context).apply {
        contentDescription = context.getString(R.string.emoji_search_close)
        isFocusable = true
        addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_cancel)
            imageTintList = ColorStateList.valueOf(quiet)
        }, FrameLayout.LayoutParams(dp(16f), dp(16f), Gravity.CENTER))
    }
    private val barRow = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        setPadding(dp(8f), 0, dp(8f), 0)
    }
    private val field = LinearLayout(context)
    private val area = FrameLayout(context)

    init {
        orientation = VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        setBackgroundColor(paints.background)
        area.addView(scroller, FrameLayout.LayoutParams(-1, -1))
        area.addView(empty, FrameLayout.LayoutParams(-1, -1).apply {
            marginStart = dp(16f)
        })
        addView(area, LayoutParams(-1, dp(46f)))

        val backKey = FrameLayout(context).apply {
            contentDescription = context.getString(R.string.emoji_search_close)
            isFocusable = true
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(fill)
            }
            setOnClickListener { close() }
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_back)
                imageTintList = ColorStateList.valueOf(ink)
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            }, FrameLayout.LayoutParams(dp(20f), dp(20f), Gravity.CENTER))
        }
        field.apply {
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(19f).toFloat()
                setColor(fill)
            }
            setPadding(dp(12f), 0, dp(2f), 0)
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_action_search)
                imageTintList = ColorStateList.valueOf(quiet)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LayoutParams(dp(18f), dp(18f)))
            addView(query, LayoutParams(-2, -2).apply { marginStart = dp(8f) })
            addView(caret, LayoutParams(maxOf(1, dp(1.5f)), dp(18f)).apply { marginStart = dp(1f) })
            addView(hint, LayoutParams(-2, -2).apply { marginStart = dp(1f) })
            addView(View(context), LayoutParams(0, 1, 1f))
            clearKey.setOnClickListener { if (query.text.isNotEmpty()) clearQuery() else close() }
            addView(clearKey, LayoutParams(dp(36f), dp(36f)))
        }
        field.isFocusable = true
        barRow.addView(backKey, LayoutParams(dp(36f), dp(36f)).apply { marginEnd = dp(8f) })
        barRow.addView(field, LayoutParams(0, dp(38f), 1f))
        addView(barRow, LayoutParams(-1, dp(46f)))
    }

    fun setBarHeight(heightPx: Int) {
        val barH = maxOf(dp(44f), heightPx)
        area.layoutParams = (area.layoutParams as LayoutParams).also { it.height = dp(46f).coerceAtLeast(barH) }
        barRow.layoutParams = (barRow.layoutParams as LayoutParams).also { it.height = barH }
    }

    fun show(queryText: String, matches: List<CopiedText>) {
        query.text = queryText
        hint.visibility = if (queryText.isEmpty()) VISIBLE else GONE
        clearKey.visibility = if (queryText.isEmpty()) INVISIBLE else VISIBLE
        field.contentDescription = queryText.ifEmpty { context.getString(R.string.keyboard_clipboard_search_hint) }
        results.removeAllViews()
        for (item in matches) {
            val label = ClipboardRules.preview(item.text).replace('\n', ' ')
            val chip = TextView(context).apply {
                text = label
                useKeyFont(450, usePlexFont)
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f)
                setTextColor(ink)
                includeFontPadding = false
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                maxWidth = dp(200f)
                setPadding(dp(12f), dp(7f), dp(12f), dp(7f))
                isFocusable = true
                contentDescription = label
                background = StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_pressed), GradientDrawable().apply {
                        cornerRadius = dp(14f).toFloat()
                        setColor(pressed)
                    })
                    addState(intArrayOf(), GradientDrawable().apply {
                        cornerRadius = dp(14f).toFloat()
                        setColor(fill)
                    })
                }
                setOnClickListener { pick(item) }
            }
            results.addView(chip, LayoutParams(LayoutParams.WRAP_CONTENT, dp(32f)).apply {
                marginEnd = dp(6f)
            })
        }
        empty.visibility = if (matches.isEmpty() && queryText.isNotBlank()) VISIBLE else GONE
    }
}
