package ly.anoma.hex.keyboard

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import ly.anoma.hex.R
import ly.anoma.hex.useKeyFont
import kotlin.math.roundToInt

/** Query state while the manual «Add text» bar over the clipboard page is open. Keys type here instead of the host field. */
internal class ClipboardAddQuery(private val changed: (String) -> Unit, private val done: () -> Unit) {
    var text = ""
        private set

    fun type(value: String) {
        if ('\n' in value) { done(); return }
        if (text.length >= ClipboardRules.MAX_LENGTH) return
        text = (text + value).take(ClipboardRules.MAX_LENGTH)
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
}

/** Top bar above the visible keys for manually adding text to Clipboard history (with optional Save & Pin). */
internal class ClipboardAddView(
    context: Context,
    paints: KeyPaints,
    private val save: (String, Boolean) -> Unit,
    private val clearQuery: () -> Unit,
    private val close: () -> Unit,
) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private fun dp(value: Float) = (value * density).roundToInt()
    private val ink = paints.ink
    private val quiet = paints.quiet
    private val fill = paints.key
    private val queryText = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f)
        useKeyFont(450, paints.usePlexFont)
        setTextColor(ink)
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
        textDirection = View.TEXT_DIRECTION_ANY_RTL
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val hintText = TextView(context).apply {
        text = context.getString(R.string.keyboard_clipboard_add_hint)
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f)
        useKeyFont(450, paints.usePlexFont)
        setTextColor(quiet)
        isSingleLine = true
        includeFontPadding = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val saveKey: TextView
    private val savePinKey: TextView

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        setBackgroundColor(paints.background)
        setPadding(dp(8f), dp(4f), dp(8f), dp(4f))

        val back = FrameLayout(context).apply {
            isFocusable = true
            contentDescription = context.getString(R.string.keyboard_clipboard_cancel)
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(fill) }
            setOnClickListener { close() }
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_back)
                imageTintList = ColorStateList.valueOf(ink)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, FrameLayout.LayoutParams(dp(18f), dp(18f), Gravity.CENTER))
        }
        addView(back, LayoutParams(dp(36f), dp(36f)).apply { marginEnd = dp(6f) })

        val field = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            background = GradientDrawable().apply { cornerRadius = dp(18f).toFloat(); setColor(fill) }
            setPadding(dp(12f), 0, dp(12f), 0)
        }
        field.addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_clipboard)
            imageTintList = ColorStateList.valueOf(quiet)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LayoutParams(dp(16f), dp(16f)))
        field.addView(queryText, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(6f)
        })
        field.addView(hintText, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(6f)
        })
        addView(field, LayoutParams(0, dp(36f), 1f))

        fun pillButton(labelRes: Int, primary: Boolean, onClick: () -> Unit): TextView = TextView(context).apply {
            text = context.getString(labelRes)
            useKeyFont(600, paints.usePlexFont)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f)
            setTextColor(if (primary) paints.accentInk else ink)
            gravity = Gravity.CENTER
            maxLines = 1
            includeFontPadding = false
            setPadding(dp(8f), 0, dp(8f), 0)
            isFocusable = true
            background = if (primary) GradientDrawable().apply {
                cornerRadius = dp(12f).toFloat(); setColor(paints.accent)
            } else StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), GradientDrawable().apply {
                    cornerRadius = dp(12f).toFloat(); setColor(paints.pressed)
                })
                addState(intArrayOf(), GradientDrawable().apply {
                    cornerRadius = dp(12f).toFloat(); setColor(fill)
                })
            }
            setOnClickListener { if (queryText.text.isNotBlank()) onClick() }
        }
        saveKey = pillButton(R.string.keyboard_clipboard_add_save, primary = true) { save(queryText.text.toString(), false) }
        savePinKey = pillButton(R.string.keyboard_clipboard_add_save_pin, primary = false) { save(queryText.text.toString(), true) }
        addView(saveKey, LayoutParams(LayoutParams.WRAP_CONTENT, dp(32f)).apply { marginStart = dp(5f) })
        addView(savePinKey, LayoutParams(LayoutParams.WRAP_CONTENT, dp(32f)).apply { marginStart = dp(4f) })
    }

    fun show(value: String) {
        if (queryText.text.toString() != value) queryText.text = value
        hintText.visibility = if (value.isEmpty()) VISIBLE else GONE
        val enabled = value.isNotBlank()
        saveKey.isEnabled = enabled
        savePinKey.isEnabled = enabled
        saveKey.alpha = if (enabled) 1f else 0.45f
        savePinKey.alpha = if (enabled) 1f else 0.45f
    }
}
