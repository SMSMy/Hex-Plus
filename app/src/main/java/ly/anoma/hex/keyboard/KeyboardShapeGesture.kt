package ly.anoma.hex.keyboard

import kotlin.math.abs
import kotlin.math.max

/** Live morph frame applied continuously to [KeyboardView] while a two-finger shape gesture is in progress. */
internal data class ShapeMorphFrame(
    val widthFraction: Float,
    val startFraction: Float,
    val splitFraction: Float,
    val sideAlpha: Float,
    val progress: Float,
    val crossedCommit: Boolean,
)

/** Final result when the two-finger shape gesture releases. */
internal data class ShapeGestureOutcome(
    val targetShape: KeyboardShape,
    val committed: Boolean,
)

internal enum class GestureIntent {
    Spread,
    Pinch,
    SlideLeft,
    SlideRight,
}

/** Pure-JVM two-finger keyboard shape gesture recognizer:
 * - Spread two fingers -> Split (from full width) or Full width (from one-handed)
 * - Pinch two fingers  -> Full width (from split) or Dock right/left (from full width)
 * - Slide both fingers -> Dock right/left, or swap One-Handed Left <-> Right
 * Requires BOTH pointers to move horizontally in opposite (spread/pinch) or same (slide) directions,
 * avoiding false triggers from fast two-thumb typing rollover, single-thumb swipe typing, or vertical pinch. */
internal class KeyboardShapeGesture(density: Float) {
    private enum class State { Idle, Tracking, Active, Settled }

    private val density = if (density > 0f) density else 1f
    private val pinchTriggerPx = 24f * this.density
    private val eachFingerOppositeMinPx = 6f * this.density
    private val slideTriggerPx = 28f * this.density
    private val eachFingerSameMinPx = 14f * this.density
    private val pinchSideBiasPx = 8f * this.density
    private val minDragRangePx = 96f * this.density
    private val commitProgress = 0.28f

    private var state = State.Idle
    private var leftId = -1
    private var rightId = -1
    private var startLeftX = 0f
    private var startLeftY = 0f
    private var startRightX = 0f
    private var startRightY = 0f
    private var startSpanX = 0f
    private var startSpanY = 0f
    private var startMidX = 0f
    private var startMidY = 0f
    private var startShape = KeyboardShape.Normal
    private var viewWidth = 1
    private var landscape = false

    private var activeIntent: GestureIntent? = null
    private var activeTarget: KeyboardShape? = null
    private var crossedCommitOnce = false
    private var lastProgress = 0f

    val isActive: Boolean get() = state == State.Active
    val isSettled: Boolean get() = state == State.Settled
    val activeTargetShape: KeyboardShape? get() = activeTarget
    val trackedLeftId: Int get() = leftId
    val trackedRightId: Int get() = rightId

    fun reset() {
        state = State.Idle
        leftId = -1
        rightId = -1
        activeIntent = null
        activeTarget = null
        crossedCommitOnce = false
        lastProgress = 0f
    }

    fun onFirstDown(pointerId: Int, x: Float, y: Float) {
        reset()
        leftId = pointerId
        startLeftX = x
        startLeftY = y
        state = State.Tracking
    }

    /** Second finger landed. Resyncs pointer 0's current coordinates right before pointer 1 landed so
     * startSpanX / startMidX reflect exact 2-finger landing positions. */
    fun onSecondDown(
        firstId: Int,
        firstX: Float,
        firstY: Float,
        secondId: Int,
        secondX: Float,
        secondY: Float,
        startShape: KeyboardShape,
        viewWidth: Int,
        landscape: Boolean,
    ) {
        if (state == State.Settled) return
        this.startShape = startShape
        this.viewWidth = max(1, viewWidth)
        this.landscape = landscape
        activeIntent = null
        activeTarget = null
        crossedCommitOnce = false
        lastProgress = 0f
        if (firstX <= secondX) {
            leftId = firstId
            rightId = secondId
            startLeftX = firstX
            startLeftY = firstY
            startRightX = secondX
            startRightY = secondY
        } else {
            leftId = secondId
            rightId = firstId
            startLeftX = secondX
            startLeftY = secondY
            startRightX = firstX
            startRightY = firstY
        }
        startSpanX = startRightX - startLeftX
        startSpanY = startRightY - startLeftY
        startMidX = (startLeftX + startRightX) * 0.5f
        startMidY = (startLeftY + startRightY) * 0.5f
        state = State.Tracking
    }

    fun onMove(idA: Int, xA: Float, yA: Float, idB: Int, xB: Float, yB: Float): ShapeMorphFrame? {
        if (state == State.Idle || state == State.Settled) return null
        val curLeftX: Float
        val curLeftY: Float
        val curRightX: Float
        val curRightY: Float
        when {
            idA == leftId && idB == rightId -> {
                curLeftX = xA; curLeftY = yA; curRightX = xB; curRightY = yB
            }
            idB == leftId && idA == rightId -> {
                curLeftX = xB; curLeftY = yB; curRightX = xA; curRightY = yA
            }
            else -> return null
        }
        val dxLeft = curLeftX - startLeftX
        val dxRight = curRightX - startRightX
        val curSpanX = curRightX - curLeftX
        val curSpanY = curRightY - curLeftY
        val curMidX = (curLeftX + curRightX) * 0.5f
        val curMidY = (curLeftY + curRightY) * 0.5f

        val deltaSpanX = curSpanX - startSpanX
        val deltaSpanY = abs(curSpanY) - abs(startSpanY)
        val deltaMidX = curMidX - startMidX
        val deltaMidY = curMidY - startMidY

        if (state == State.Tracking) {
            val intent = detectIntent(
                dxLeft = dxLeft,
                dxRight = dxRight,
                deltaSpanX = deltaSpanX,
                deltaSpanY = deltaSpanY,
                deltaMidX = deltaMidX,
                deltaMidY = deltaMidY,
            ) ?: return null
            val target = resolveTarget(
                startShape = startShape,
                intent = intent,
                deltaMidX = deltaMidX,
                curMidX = curMidX,
            ) ?: return null
            activeIntent = intent
            activeTarget = target
            crossedCommitOnce = false
            state = State.Active
        }

        val intent = activeIntent ?: return null
        val target = activeTarget ?: return null
        val rawDelta = when (intent) {
            GestureIntent.Spread, GestureIntent.Pinch -> max(0f, abs(deltaSpanX) - pinchTriggerPx)
            GestureIntent.SlideLeft, GestureIntent.SlideRight -> max(0f, abs(deltaMidX) - slideTriggerPx)
        }
        val dragRange = max(viewWidth * 0.28f, minDragRangePx)
        val progress = (rawDelta / dragRange).coerceIn(0f, 1f)
        val crossedNow = !crossedCommitOnce && progress >= commitProgress
        if (crossedNow) crossedCommitOnce = true
        lastProgress = progress

        return interpolateFrame(startShape, target, progress, crossedNow)
    }

    fun onPointerReleased(): ShapeGestureOutcome? {
        if (state != State.Active) {
            reset()
            return null
        }
        val target = activeTarget ?: run { reset(); return null }
        val commit = lastProgress >= commitProgress
        val outcome = ShapeGestureOutcome(
            targetShape = if (commit) target else startShape,
            committed = commit,
        )
        state = State.Settled
        crossedCommitOnce = false
        return outcome
    }

    private fun detectIntent(
        dxLeft: Float,
        dxRight: Float,
        deltaSpanX: Float,
        deltaSpanY: Float,
        deltaMidX: Float,
        deltaMidY: Float,
    ): GestureIntent? {
        // Spread: left moves left, right moves right, horizontal dominates vertical.
        if (deltaSpanX >= pinchTriggerPx &&
            dxLeft <= -eachFingerOppositeMinPx &&
            dxRight >= eachFingerOppositeMinPx &&
            abs(deltaSpanX) >= abs(deltaSpanY) * 1.15f
        ) return GestureIntent.Spread

        // Pinch: left moves right, right moves left, horizontal dominates vertical.
        if (deltaSpanX <= -pinchTriggerPx &&
            dxLeft >= eachFingerOppositeMinPx &&
            dxRight <= -eachFingerOppositeMinPx &&
            abs(deltaSpanX) >= abs(deltaSpanY) * 1.15f
        ) return GestureIntent.Pinch

        // Slide right: both fingers move right together.
        if (deltaMidX >= slideTriggerPx &&
            dxLeft >= eachFingerSameMinPx &&
            dxRight >= eachFingerSameMinPx &&
            abs(deltaMidX) >= abs(deltaMidY) * 1.25f
        ) return GestureIntent.SlideRight

        // Slide left: both fingers move left together.
        if (deltaMidX <= -slideTriggerPx &&
            dxLeft <= -eachFingerSameMinPx &&
            dxRight <= -eachFingerSameMinPx &&
            abs(deltaMidX) >= abs(deltaMidY) * 1.25f
        ) return GestureIntent.SlideLeft

        return null
    }

    private fun resolveTarget(
        startShape: KeyboardShape,
        intent: GestureIntent,
        deltaMidX: Float,
        curMidX: Float,
    ): KeyboardShape? = when (startShape) {
        KeyboardShape.Normal -> when (intent) {
            GestureIntent.Spread -> KeyboardShape.Split
            GestureIntent.Pinch -> if (abs(deltaMidX) >= pinchSideBiasPx) {
                if (deltaMidX >= 0f) KeyboardShape.OneHandedRight else KeyboardShape.OneHandedLeft
            } else {
                if (curMidX >= viewWidth * 0.5f) KeyboardShape.OneHandedRight else KeyboardShape.OneHandedLeft
            }
            GestureIntent.SlideLeft -> KeyboardShape.OneHandedLeft
            GestureIntent.SlideRight -> KeyboardShape.OneHandedRight
        }
        KeyboardShape.Split -> when (intent) {
            GestureIntent.Pinch -> KeyboardShape.Normal
            GestureIntent.SlideLeft -> KeyboardShape.OneHandedLeft
            GestureIntent.SlideRight -> KeyboardShape.OneHandedRight
            GestureIntent.Spread -> null
        }
        KeyboardShape.OneHandedLeft -> when (intent) {
            GestureIntent.Spread -> KeyboardShape.Normal
            GestureIntent.SlideRight -> KeyboardShape.OneHandedRight
            GestureIntent.Pinch, GestureIntent.SlideLeft -> null
        }
        KeyboardShape.OneHandedRight -> when (intent) {
            GestureIntent.Spread -> KeyboardShape.Normal
            GestureIntent.SlideLeft -> KeyboardShape.OneHandedLeft
            GestureIntent.Pinch, GestureIntent.SlideRight -> null
        }
    }

    private fun interpolateFrame(
        start: KeyboardShape,
        target: KeyboardShape,
        p: Float,
        crossedCommit: Boolean,
    ): ShapeMorphFrame {
        val startW = KeyboardShapeMath.dockWidthFraction(start, landscape)
        val targetW = KeyboardShapeMath.dockWidthFraction(target, landscape)
        val startStart = KeyboardShapeMath.dockStartFraction(start, landscape)
        val targetStart = KeyboardShapeMath.dockStartFraction(target, landscape)
        val startSplit = if (start == KeyboardShape.Split) 1f else 0f
        val targetSplit = if (target == KeyboardShape.Split) 1f else 0f
        val startSide = if (start.isOneHanded) 1f else 0f
        val targetSide = if (target.isOneHanded) 1f else 0f

        val sideAlpha = if (start.isOneHanded && target.isOneHanded && start != target) {
            // Dip to 0 at the midpoint where the dock switches edges so the side panel fades cleanly.
            abs(2f * p - 1f)
        } else {
            lerp(startSide, targetSide, p)
        }

        return ShapeMorphFrame(
            widthFraction = lerp(startW, targetW, p),
            startFraction = lerp(startStart, targetStart, p),
            splitFraction = lerp(startSplit, targetSplit, p),
            sideAlpha = sideAlpha,
            progress = p,
            crossedCommit = crossedCommit,
        )
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
