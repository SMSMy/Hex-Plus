package ly.anoma.hex.keyboard

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import ly.anoma.hex.R
import ly.anoma.hex.useKeyFont
import kotlin.math.roundToInt

/** 3×3 «الخدمات» (Services) hub grid replacing the keys while open, matching phone_2_white.png.
 * Uses LAYOUT_DIRECTION_LOCALE so Arabic cards read RTL naturally (first card top-right, 3 columns). */
internal class ServicesHubView(
    context: Context,
    private val ime: HexKeyboard,
    private val host: KeyboardView,
    private val paints: KeyPaints,
    private val close: () -> Unit,
) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private fun dp(value: Number) = (value.toFloat() * density).roundToInt()
    private val grid = LinearLayout(context)

    init {
        orientation = VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        setBackgroundColor(paints.background)
        setPadding(dp(10), dp(8), dp(10), dp(14))
        grid.orientation = VERTICAL
        grid.layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private data class CardSpec(
        val labelRes: Int,
        val iconRes: Int?,
        val emoji: String? = null,
        val action: () -> Unit,
    )

    fun fill() {
        grid.removeAllViews()
        val secure = ime.engine.secure
        val learns = ime.engine.learnsTyping
        val cards = ArrayList<CardSpec>(9)
        if (!secure && learns) {
            cards += CardSpec(R.string.services_writing_assistant, R.drawable.ic_sparkles) {
                close()
                if (ime.assistantReady) host.openAssistant() else ime.openAiSettings()
            }
        }
        if (!secure) {
            cards += CardSpec(R.string.services_clipboard, R.drawable.ic_clipboard) {
                close()
                host.openClipboard()
            }
        }
        cards += CardSpec(R.string.services_fix_layout, R.drawable.ic_fix_layout) {
            close()
            ime.fixWrongLayout()
        }
        if (!secure) {
            cards += CardSpec(R.string.services_copy_all, R.drawable.ic_copy) {
                close()
                ime.copyAllField()
            }
            cards += CardSpec(R.string.services_cut_all, R.drawable.ic_cut) {
                close()
                ime.cutAllField()
            }
        }
        cards += CardSpec(R.string.services_delete_all, R.drawable.ic_clear_all) {
            close()
            ime.deleteAllField()
        }
        cards += CardSpec(R.string.services_dictation_options, R.drawable.ic_mic) {
            close()
            host.openMenu()
        }
        cards += CardSpec(R.string.services_keyboard_settings, R.drawable.ic_settings) {
            close()
            ime.openKeyboardSettings()
        }
        cards += CardSpec(R.string.services_hide_keyboard, R.drawable.ic_hide_keyboard) {
            close()
            ime.hideKeyboard()
        }

        val rows = (cards.size + 2) / 3
        val gap = dp(8)
        for (r in 0 until rows) {
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                layoutDirection = View.LAYOUT_DIRECTION_LOCALE
                weightSum = 3f
            }
            for (c in 0..2) {
                val spec = cards.getOrNull(r * 3 + c)
                if (spec != null) {
                    val card = buildCard(spec)
                    val lp = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
                    if (c > 0) lp.marginStart = gap
                    row.addView(card, lp)
                } else {
                    val spacer = View(context)
                    val lp = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
                    if (c > 0) lp.marginStart = gap
                    row.addView(spacer, lp)
                }
            }
            val rowLp = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            if (r > 0) rowLp.topMargin = gap
            grid.addView(row, rowLp)
        }
    }

    private fun buildCard(spec: CardSpec): LinearLayout {
        val card = LinearLayout(context).apply {
            orientation = VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            gravity = Gravity.BOTTOM or Gravity.START
            isFocusable = true
            isClickable = true
            contentDescription = context.getString(spec.labelRes)
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(16).toFloat())
                }
            }
            background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat(); setColor(paints.pressed)
                })
                addState(intArrayOf(), GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat(); setColor(paints.key)
                })
            }
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setOnClickListener {
                tap(context, ime.feedback.haptics, Tap.Press, ime.feedback.vibrationPercent)
                spec.action()
            }
        }
        val iconView: View = when {
            spec.iconRes != null -> ImageView(context).apply {
                setImageResource(spec.iconRes)
                imageTintList = ColorStateList.valueOf(paints.ink)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            spec.emoji != null -> TextView(context).apply {
                text = spec.emoji
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 19f)
                setTextColor(paints.ink)
                includeFontPadding = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            else -> View(context)
        }
        card.addView(iconView, LayoutParams(dp(22), dp(22)))
        card.addView(View(context), LayoutParams(1, 0, 1f))
        card.addView(TextView(context).apply {
            text = context.getString(spec.labelRes)
            useKeyFont(500, paints.usePlexFont)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f)
            setTextColor(paints.ink)
            maxLines = 2
            includeFontPadding = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        return card
    }
}
