package ly.anoma.hex.keyboard

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import ly.anoma.hex.R
import ly.anoma.hex.useKeyFont
import kotlin.math.roundToInt

/** 3×3 «الخدمات» (Services) hub grid replacing the keys while open, matching phone_2_white.png.
 * Cards follow the user-configured order in [TypingPreferences.servicesHubOrder] and optional quick keys
 * appear above the grid. Uses LAYOUT_DIRECTION_LOCALE so Arabic cards read RTL naturally. */
internal class ServicesHubView(
    context: Context,
    private val ime: HexKeyboard,
    private val host: KeyboardView,
    private val paints: KeyPaints,
    private val close: () -> Unit,
) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private fun dp(value: Number) = (value.toFloat() * density).roundToInt()
    private val quickBar = LinearLayout(context)
    private val scroll = ScrollView(context)
    private val grid = LinearLayout(context)

    init {
        orientation = VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        setBackgroundColor(paints.background)
        setPadding(dp(10), dp(6), dp(10), dp(8))
        quickBar.orientation = HORIZONTAL
        quickBar.layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        quickBar.gravity = Gravity.CENTER_VERTICAL
        quickBar.visibility = GONE
        addView(quickBar, LayoutParams(LayoutParams.MATCH_PARENT, dp(36)).apply { bottomMargin = dp(6) })
        scroll.isFillViewport = true
        scroll.isVerticalScrollBarEnabled = false
        scroll.isVerticalFadingEdgeEnabled = true
        scroll.setFadingEdgeLength(dp(12))
        scroll.overScrollMode = OVER_SCROLL_IF_CONTENT_SCROLLS
        scroll.layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        grid.orientation = VERTICAL
        grid.layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        scroll.addView(grid, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
    }

    private data class CardSpec(
        val id: ServiceCardId,
        val labelRes: Int,
        val iconRes: Int?,
        val action: () -> Unit,
    )

    fun fill() {
        scroll.scrollTo(0, 0)
        quickBar.removeAllViews()
        grid.removeAllViews()
        val secure = ime.engine.secure
        val learns = ime.engine.learnsTyping
        val quickKeys = if (!secure) ime.feedback.quickBarKeys else emptyList()
        if (quickKeys.isNotEmpty()) {
            quickBar.visibility = VISIBLE
            val gap = dp(6)
            for ((idx, qk) in quickKeys.withIndex()) {
                val chip = TextView(context).apply {
                    text = qk.label
                    useKeyFont(500, paints.usePlexFont)
                    setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f)
                    setTextColor(paints.ink)
                    gravity = Gravity.CENTER
                    maxLines = 1
                    layoutDirection = View.LAYOUT_DIRECTION_LOCALE
                    isFocusable = true
                    contentDescription = qk.label
                    background = StateListDrawable().apply {
                        addState(intArrayOf(android.R.attr.state_pressed), GradientDrawable().apply {
                            cornerRadius = dp(11).toFloat(); setColor(paints.pressed)
                        })
                        addState(intArrayOf(), GradientDrawable().apply {
                            cornerRadius = dp(11).toFloat(); setColor(paints.key)
                        })
                    }
                    setOnClickListener {
                        tap(context, ime.feedback.haptics, Tap.Press, ime.feedback.vibrationPercent)
                        close()
                        ime.engine.type(qk.text)
                    }
                }
                quickBar.addView(chip, LayoutParams(0, dp(34), 1f).apply {
                    if (idx > 0) marginStart = gap
                })
            }
        } else {
            quickBar.visibility = GONE
        }

        val byId = HashMap<ServiceCardId, CardSpec>(11)
        byId[ServiceCardId.WritingAssistant] = CardSpec(
            ServiceCardId.WritingAssistant, R.string.services_writing_assistant, R.drawable.ic_sparkles,
        ) {
            close()
            if (ime.assistantReady) host.openAssistant() else ime.openAiSettings()
        }
        byId[ServiceCardId.Clipboard] = CardSpec(
            ServiceCardId.Clipboard, R.string.services_clipboard, R.drawable.ic_clipboard,
        ) {
            close()
            host.openClipboard()
        }
        byId[ServiceCardId.FixLayout] = CardSpec(
            ServiceCardId.FixLayout, R.string.services_fix_layout, R.drawable.ic_fix_layout,
        ) {
            close()
            ime.fixWrongLayout()
        }
        byId[ServiceCardId.CopyAll] = CardSpec(
            ServiceCardId.CopyAll, R.string.services_copy_all, R.drawable.ic_copy,
        ) {
            close()
            ime.copyAllField()
        }
        byId[ServiceCardId.CutAll] = CardSpec(
            ServiceCardId.CutAll, R.string.services_cut_all, R.drawable.ic_cut,
        ) {
            close()
            ime.cutAllField()
        }
        byId[ServiceCardId.DeleteAll] = CardSpec(
            ServiceCardId.DeleteAll, R.string.services_delete_all, R.drawable.ic_clear_all,
        ) {
            close()
            ime.deleteAllField()
        }
        byId[ServiceCardId.DictationOptions] = CardSpec(
            ServiceCardId.DictationOptions, R.string.services_dictation_options, R.drawable.ic_mic,
        ) {
            close()
            host.openMenu()
        }
        byId[ServiceCardId.KeyboardSettings] = CardSpec(
            ServiceCardId.KeyboardSettings, R.string.services_keyboard_settings, R.drawable.ic_settings,
        ) {
            close()
            ime.openKeyboardSettings()
        }
        byId[ServiceCardId.HideKeyboard] = CardSpec(
            ServiceCardId.HideKeyboard, R.string.services_hide_keyboard, R.drawable.ic_hide_keyboard,
        ) {
            close()
            ime.hideKeyboard()
        }
        byId[ServiceCardId.PhoneKeyboard] = CardSpec(
            ServiceCardId.PhoneKeyboard, R.string.services_phone_keyboard, R.drawable.ic_phone_keyboard,
        ) {
            close()
            ime.switchToPhoneKeyboardManual()
        }
        byId[ServiceCardId.Incognito] = CardSpec(
            ServiceCardId.Incognito,
            if (ime.incognitoMode) R.string.services_incognito_on else R.string.services_incognito,
            R.drawable.ic_incognito,
        ) {
            close()
            ime.toggleIncognito()
        }

        val cards = ArrayList<CardSpec>(11)
        for (id in ime.feedback.servicesHubOrder) {
            when (id) {
                ServiceCardId.WritingAssistant -> if (!secure && learns) byId[id]?.let(cards::add)
                // Clipboard stays available in secure fields whenever History is on so users can paste saved items.
                ServiceCardId.Clipboard -> if (!secure || ime.feedback.clipboardHistory) byId[id]?.let(cards::add)
                ServiceCardId.CopyAll, ServiceCardId.CutAll -> if (!secure) byId[id]?.let(cards::add)
                ServiceCardId.Incognito -> if (!secure) byId[id]?.let(cards::add)
                else -> byId[id]?.let(cards::add)
            }
        }

        val rows = (cards.size + 2) / 3
        val dense = rows >= 4
        val gap = dp(if (dense) 6 else 8)
        val minRowHeight = dp(if (dense) 48 else 56)
        for (r in 0 until rows) {
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                layoutDirection = View.LAYOUT_DIRECTION_LOCALE
                weightSum = 3f
                minimumHeight = minRowHeight
            }
            for (c in 0..2) {
                val spec = cards.getOrNull(r * 3 + c)
                if (spec != null) {
                    val card = buildCard(spec, dense = dense)
                    card.minimumHeight = minRowHeight
                    val lp = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
                    if (c > 0) lp.marginStart = gap
                    row.addView(card, lp)
                } else {
                    val spacer = View(context)
                    spacer.minimumHeight = minRowHeight
                    val lp = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
                    if (c > 0) lp.marginStart = gap
                    row.addView(spacer, lp)
                }
            }
            val rowLp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 1f)
            if (r > 0) rowLp.topMargin = gap
            grid.addView(row, rowLp)
        }
    }

    private fun buildCard(spec: CardSpec, dense: Boolean = false): LinearLayout {
        val active = spec.id == ServiceCardId.Incognito && ime.incognitoMode
        val card = LinearLayout(context).apply {
            orientation = VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            gravity = Gravity.CENTER
            minimumHeight = dp(if (dense) 48 else 56)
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
                    cornerRadius = dp(16).toFloat(); setColor(if (active) paints.accentPressed else paints.pressed)
                })
                addState(intArrayOf(), GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat(); setColor(if (active) paints.accent else paints.key)
                })
            }
            setPadding(dp(if (dense) 6 else 8), dp(if (dense) 3 else 6), dp(if (dense) 6 else 8), dp(if (dense) 3 else 6))
            setOnClickListener {
                tap(context, ime.feedback.haptics, Tap.Press, ime.feedback.vibrationPercent)
                spec.action()
            }
        }
        val iconTint = if (active) paints.accentInk else paints.ink
        val iconView: View = if (spec.iconRes != null) ImageView(context).apply {
            setImageResource(spec.iconRes)
            imageTintList = ColorStateList.valueOf(iconTint)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        } else View(context)
        val iconSize = dp(if (dense) 18 else 20)
        card.addView(iconView, LayoutParams(iconSize, iconSize).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })
        card.addView(View(context), LayoutParams(1, dp(if (dense) 1 else 4)))
        card.addView(TextView(context).apply {
            text = context.getString(spec.labelRes)
            useKeyFont(500, paints.usePlexFont)
            setTextColor(if (active) paints.accentInk else paints.ink)
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setAutoSizeTextTypeUniformWithConfiguration(
                if (dense) 9 else 10,
                if (dense) 12 else 13,
                1,
                TypedValue.COMPLEX_UNIT_DIP,
            )
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LayoutParams(LayoutParams.MATCH_PARENT, dp(if (dense) 23 else 25)))
        return card
    }
}
