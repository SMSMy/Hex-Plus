package ly.anoma.hex.keyboard

import android.content.Context
import android.view.View
import android.view.ViewGroup
import kotlin.math.roundToInt

/** One row of keys on a grid of cells. Each key's keycap spans its cells less half the gap on each
 * side; its touch target runs to the middle of the gaps around it, and the first and last keys'
 * reach the row's ends, so every point of the row types a key. A key's padding is its keycap's
 * place inside its target. Keys are read left to right by where they start, and a gone key takes no
 * room, so [place] can move a key in place without taking it out of the row (a finger already on
 * another key keeps its press). */
internal class KeyRowLayout(context: Context, private val cells: Float, private val side: Float,
                            private val gap: Float, private val insetTop: Int, private val insetBottom: Int) : ViewGroup(context) {
    private class Span(val start: Float, val width: Float) : LayoutParams(MATCH_PARENT, MATCH_PARENT)

    var splitFraction: Float = 0f
        set(value) {
            val clamped = value.coerceIn(0f, 1f)
            if (field != clamped) { field = clamped; requestLayout() }
        }
    var splitGapPx: Int = 0
        set(value) {
            if (field != value) { field = value; requestLayout() }
        }

    fun add(view: View, start: Float, width: Float) = addView(view, Span(start, width))

    /** Moves [view], already in the row, to [start] and [width] cells. */
    fun place(view: View, start: Float, width: Float) {
        val span = view.layoutParams as Span
        if (span.start != start || span.width != width) view.layoutParams = Span(start, width)
    }

    private fun span(v: View) = v.layoutParams as Span
    private fun shown(): List<View> {
        val out = ArrayList<View>(childCount)
        for (i in 0 until childCount) getChildAt(i).takeIf { it.visibility != GONE }?.let(out::add)
        out.sortBy { span(it).start }
        return out
    }
    private fun capLeft(v: View, cell: Float, shift: Int = 0): Int = (side + span(v).start * cell + gap / 2).roundToInt() + shift
    private fun capRight(v: View, cell: Float, shift: Int = 0): Int = span(v).let { (side + (it.start + it.width) * cell - gap / 2).roundToInt() + shift }
    private fun shiftFor(i: Int, activeSplit: Boolean, mid: Int, gapTotal: Int): Int =
        if (activeSplit && i >= mid) gapTotal else 0

    private fun hitLeft(keys: List<View>, i: Int, cell: Float, activeSplit: Boolean, mid: Int, gapTotal: Int): Int {
        if (i == 0) return 0
        if (activeSplit && i == mid) return capLeft(keys[i], cell, gapTotal) - (gap / 2).roundToInt()
        val prevShift = shiftFor(i - 1, activeSplit, mid, gapTotal)
        val curShift = shiftFor(i, activeSplit, mid, gapTotal)
        return (capRight(keys[i - 1], cell, prevShift) + capLeft(keys[i], cell, curShift)) / 2
    }

    private fun hitRight(keys: List<View>, i: Int, cell: Float, width: Int, activeSplit: Boolean, mid: Int, gapTotal: Int): Int {
        if (i == keys.lastIndex) return width
        if (activeSplit && i == mid - 1) return capRight(keys[i], cell, 0) + (gap / 2).roundToInt()
        val curShift = shiftFor(i, activeSplit, mid, gapTotal)
        val nextShift = shiftFor(i + 1, activeSplit, mid, gapTotal)
        return (capRight(keys[i], cell, curShift) + capLeft(keys[i + 1], cell, nextShift)) / 2
    }
    private fun cell(width: Int): Float = (width - 2 * side) / cells

    private fun effectiveGap(width: Int): Int {
        val keys = shown()
        if (splitFraction <= 0.001f || splitGapPx <= 0 || keys.size < 4) return 0
        return (splitGapPx * splitFraction).roundToInt().coerceAtMost((width - 2 * side - cells * 8f).toInt().coerceAtLeast(0))
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(width, height)
        val gapTotal = effectiveGap(width)
        val cell = (width - 2 * side - gapTotal) / cells
        val keys = shown()
        val mid = KeyboardShapeMath.splitDividerIndex(keys.size)
        val activeSplit = gapTotal > 0 && keys.size >= 4
        for ((i, child) in keys.withIndex()) {
            val shift = shiftFor(i, activeSplit, mid, gapTotal)
            val left = hitLeft(keys, i, cell, activeSplit, mid, gapTotal)
            val right = hitRight(keys, i, cell, width, activeSplit, mid, gapTotal)
            child.setPadding(capLeft(child, cell, shift) - left, insetTop, right - capRight(child, cell, shift), insetBottom)
            child.measure(MeasureSpec.makeMeasureSpec((right - left).coerceAtLeast(1), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val width = r - l
        val gapTotal = effectiveGap(width)
        val cell = (width - 2 * side - gapTotal) / cells
        val keys = shown()
        val mid = KeyboardShapeMath.splitDividerIndex(keys.size)
        val activeSplit = gapTotal > 0 && keys.size >= 4
        for ((i, child) in keys.withIndex()) {
            val left = hitLeft(keys, i, cell, activeSplit, mid, gapTotal)
            val right = hitRight(keys, i, cell, width, activeSplit, mid, gapTotal)
            child.layout(left, 0, right.coerceAtLeast(left + 1), b - t)
        }
    }
}
