package ly.anoma.hex.keyboard

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt
import ly.anoma.hex.R
import ly.anoma.hex.useKeyFont

/** Sleek centered top-bar pill shown briefly after switching keyboard language.
 * Sits inside the top strip/search bar (never over any letter row), styled from [KeyPaints]. */
internal class LanguagePillView(context: Context, private val paints: KeyPaints) : FrameLayout(context) {
    private val density = resources.displayMetrics.density
    private fun dp(value: Number) = (value.toFloat() * density).roundToInt()
    private val labelView = TextView(context).apply {
        useKeyFont(600, paints.usePlexFont)
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 13.5f)
        setTextColor(paints.ink)
        maxLines = 1
        includeFontPadding = false
        gravity = Gravity.CENTER_VERTICAL
    }
    private val globe = ImageView(context).apply {
        setImageResource(R.drawable.ic_globe)
        imageTintList = ColorStateList.valueOf(paints.ink)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val hideTask = Runnable { hide() }
    private val pill = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(11), dp(5), dp(14), dp(5))
        setBackground(GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(16).toFloat()
            setColor(paints.popup)
            setStroke(dp(1), paints.popupRim)
        })
        elevation = dp(4).toFloat()
        addView(globe, LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(6) })
        addView(labelView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    init {
        visibility = GONE
        alpha = 0f
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        addView(pill, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
    }

    fun show(label: String) {
        if (label.isEmpty()) return
        removeCallbacks(hideTask)
        animate().cancel()
        labelView.text = label
        visibility = VISIBLE
        scaleX = 0.88f
        scaleY = 0.88f
        alpha = 0f
        animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(120L)
            .setInterpolator(DecelerateInterpolator())
            .start()
        postDelayed(hideTask, SHOW_MS)
    }

    fun hide() {
        removeCallbacks(hideTask)
        if (visibility != VISIBLE) return
        animate().cancel()
        animate()
            .alpha(0f)
            .scaleX(0.92f)
            .scaleY(0.92f)
            .setDuration(160L)
            .withEndAction { if (alpha == 0f) visibility = GONE }
            .start()
    }

    private companion object {
        const val SHOW_MS = 750L
    }
}
