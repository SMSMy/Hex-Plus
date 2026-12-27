package ly.anoma.hex.keyboard

import ly.anoma.hex.R

/** Keyboard ergonomics shape: Full width, One-handed (left/right docked with opposite trackpad), or Split. */
internal enum class KeyboardShape(val key: String, val label: Int, val shortLabel: Int, val detail: Int) {
    Normal("normal", R.string.keyboard_shape_normal, R.string.keyboard_shape_short_normal, R.string.keyboard_shape_normal_detail),
    OneHandedRight("one_handed_right", R.string.keyboard_shape_right, R.string.keyboard_shape_short_right, R.string.keyboard_shape_right_detail),
    OneHandedLeft("one_handed_left", R.string.keyboard_shape_left, R.string.keyboard_shape_short_left, R.string.keyboard_shape_left_detail),
    Split("split", R.string.keyboard_shape_split, R.string.keyboard_shape_short_split, R.string.keyboard_shape_split_detail);

    val isOneHanded: Boolean get() = this == OneHandedRight || this == OneHandedLeft

    fun flipped(): KeyboardShape = when (this) {
        OneHandedRight -> OneHandedLeft
        OneHandedLeft -> OneHandedRight
        else -> this
    }

    companion object {
        fun of(key: String?): KeyboardShape = entries.firstOrNull { it.key == key } ?: Normal
    }
}

/** Pure-JVM geometry math for One-Handed docking and Split keyboard morphing. */
internal object KeyboardShapeMath {
    fun oneHandedShare(landscape: Boolean): Float = if (landscape) 0.56f else 0.78f

    fun splitGapShare(landscape: Boolean): Float = if (landscape) 0.22f else 0.14f

    /** Fraction of full width occupied by the docked keyboard stage. */
    fun dockWidthFraction(shape: KeyboardShape, landscape: Boolean): Float = when (shape) {
        KeyboardShape.Normal, KeyboardShape.Split -> 1f
        KeyboardShape.OneHandedRight, KeyboardShape.OneHandedLeft -> oneHandedShare(landscape)
    }

    /** Normalized start offset (0 = left edge, 1 - width = right edge). */
    fun dockStartFraction(shape: KeyboardShape, landscape: Boolean): Float = when (shape) {
        KeyboardShape.OneHandedRight -> 1f - oneHandedShare(landscape)
        else -> 0f
    }

    /** Index where a row of [keyCount] keys splits into left and right halves. */
    fun splitDividerIndex(keyCount: Int): Int = if (keyCount <= 1) keyCount else (keyCount + 1) / 2

    /** Extra side panel (trackpad/actions) occupies the remaining space when one-handed. */
    fun sidePanelWidthFraction(shape: KeyboardShape, landscape: Boolean): Float =
        if (shape.isOneHanded) 1f - oneHandedShare(landscape) else 0f
}
