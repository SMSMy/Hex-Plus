package ly.anoma.hex.keyboard

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Whether the permanent luxury aura on the Hex key should animate: idle strip, menu closed, non-secure field. */
internal fun showHexAura(idle: Boolean, choosing: Boolean, secure: Boolean): Boolean =
    idle && !choosing && !secure

/** Builds a closed clockwise pointy-top rounded hexagon centered at ([cx], [cy]) starting at the top apex (-90°).
 * Matches the geometry of the Hex+ brand emblem's outer hexagon rim. */
internal fun buildRoundedHexagonPath(
    cx: Float,
    cy: Float,
    radius: Float,
    cornerRatio: Float = 0.14f,
    out: Path = Path(),
): Path {
    out.reset()
    if (radius <= 0f) return out
    val angles = floatArrayOf(-90f, -30f, 30f, 90f, 150f, 210f)
    val n = angles.size
    val rCorner = radius * cornerRatio.coerceIn(0.02f, 0.30f)
    val t = rCorner / radius
    fun rad(deg: Float): Float = (deg * Math.PI / 180.0).toFloat()
    var startX = 0f
    var startY = 0f
    var firstInX = 0f
    var firstInY = 0f
    var apexX = 0f
    var apexY = 0f
    for (i in 0 until n) {
        val a = rad(angles[i])
        val vx = cx + cos(a) * radius
        val vy = cy + sin(a) * radius
        val prevA = rad(angles[(i + n - 1) % n])
        val nextA = rad(angles[(i + 1) % n])
        val inX = vx + (cx + cos(prevA) * radius - vx) * t
        val inY = vy + (cy + sin(prevA) * radius - vy) * t
        val outX = vx + (cx + cos(nextA) * radius - vx) * t
        val outY = vy + (cy + sin(nextA) * radius - vy) * t
        if (i == 0) {
            startX = outX
            startY = outY
            firstInX = inX
            firstInY = inY
            apexX = vx
            apexY = vy
            out.moveTo(outX, outY)
        } else {
            out.lineTo(inX, inY)
            out.quadTo(vx, vy, outX, outY)
        }
    }
    // Close the final corner around the top apex using the incoming edge from angles[n - 1].
    out.lineTo(firstInX, firstInY)
    out.quadTo(apexX, apexY, startX, startY)
    out.close()
    return out
}

/** Normalized distance pair `[start, end]` along a closed loop of length [totalLength] for a trail of length
 * `trailFraction * totalLength` ending at `phase * totalLength`. Returns `startFraction to endFraction` where
 * `0f <= startFraction <= 1f` and `0f <= endFraction <= 1f`, with `endFraction < startFraction` when wrapping past 0. */
internal fun hexAuraSegmentBounds(phase: Float, trailFraction: Float): Pair<Float, Float> {
    val p = ((phase % 1f) + 1f) % 1f
    val trail = trailFraction.coerceIn(0.01f, 0.99f)
    val start = (p - trail + 1f) % 1f
    return start to p
}

/** Luxury permanent breathing hexagonal-aura overlay behind/around the Hex+ mark in [StripView].
 * Renders a clockwise gliding cyan/turquoise light comet with a hot ice-white head, soft ambient halo, delicate
 * wake sparkles, and a subtle emerald gem shimmer — with zero per-frame allocations and full lifecycle pausing. */
internal class HexAuraView(
    context: Context,
    private val markSizePx: Float,
    private val darkTheme: Boolean,
) : View(context) {
    private val density = resources.displayMetrics.density
    private fun dp(value: Float) = value * density

    private val hexPath = Path()
    private val segPath = Path()
    private val pathMeasure = PathMeasure()
    private val pos = FloatArray(2)
    private val tan = FloatArray(2)
    private var pathLength = 0f
    private var cx = 0f
    private var cy = 0f
    private var hexRadius = 0f
    private var hexCx = 0f
    private var hexCy = 0f

    private val bloomPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dp(4.0f)
    }
    private val beamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dp(1.85f)
    }
    private val filamentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dp(0.85f)
    }
    private val ambientPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val gemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val updateRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        strokeWidth = dp(1.35f)
    }

    private var ambientShader: Shader? = null
    private var headShader: Shader? = null
    private var gemShader: Shader? = null

    private var ambientRadius = 0f
    private var gemX = 0f
    private var gemY = 0f

    private var active = false
    private var highlighted = false
    private var mode = UpdatePulseMode.Off
    private var phase = 0.08f
    private var animator: ValueAnimator? = null

    // Color palette matched to the Hex+ turquoise/emerald brand accent per theme.
    private val bloomColor = if (darkTheme) Color.parseColor("#2DD4BF") else Color.parseColor("#0D9488")
    private val beamColor = if (darkTheme) Color.parseColor("#5EEAD4") else Color.parseColor("#0F9D8E")
    private val filamentColor = if (darkTheme) Color.parseColor("#ECFEFF") else Color.parseColor("#DFFCF8")
    private val gemColor = if (darkTheme) Color.parseColor("#10B981") else Color.parseColor("#059669")
    private val haloColor = if (darkTheme) Color.parseColor("#2DD4BF") else Color.parseColor("#0D9488")
    private val sparkColor = if (darkTheme) Color.parseColor("#CCFBF1") else Color.parseColor("#0D9488")

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        isClickable = false
        isFocusable = false
        visibility = GONE
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        cx = w / 2f
        cy = h / 2f
        // The outer hexagon rim in ic_hex_plus_mark.png fills 246/256 height with its stroke centered ~92% out.
        hexRadius = markSizePx * 0.465f
        hexCx = cx
        hexCy = cy - markSizePx * 0.010f
        gemX = cx - markSizePx * 0.010f
        gemY = cy + markSizePx * 0.014f

        buildRoundedHexagonPath(hexCx, hexCy, hexRadius, cornerRatio = 0.145f, out = hexPath)
        pathMeasure.setPath(hexPath, true)
        pathLength = pathMeasure.length

        ambientRadius = markSizePx * 0.74f
        ambientShader = RadialGradient(
            cx, cy, ambientRadius,
            intArrayOf(
                withAlpha(haloColor, 0.24f),
                withAlpha(haloColor, 0.09f),
                withAlpha(haloColor, 0f),
            ),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP,
        )
        val headR = dp(3.6f)
        headShader = RadialGradient(
            0f, 0f, headR,
            intArrayOf(
                filamentColor,
                withAlpha(beamColor, 0.75f),
                withAlpha(bloomColor, 0.42f),
                withAlpha(bloomColor, 0f),
            ),
            floatArrayOf(0f, 0.30f, 0.64f, 1f),
            Shader.TileMode.CLAMP,
        )
        val gemR = dp(3.0f)
        gemShader = RadialGradient(
            0f, 0f, gemR,
            intArrayOf(
                Color.parseColor("#A7F3D0"),
                gemColor,
                withAlpha(gemColor, 0f),
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
    }

    private fun withAlpha(color: Int, alpha: Float): Int =
        (color and 0x00FFFFFF) or ((alpha.coerceIn(0f, 1f) * 255f).roundToInt() shl 24)

    /** Updates whether the aura should be visible/animated and whether an available update highlight ring is on. */
    fun setAura(active: Boolean, highlighted: Boolean = false) {
        if (this.active == active && this.highlighted == highlighted) return
        this.active = active
        this.highlighted = highlighted
        syncAnimator()
        if (mode == UpdatePulseMode.Static) invalidate()
    }

    private fun syncAnimator() {
        val attached = isAttachedToWindow && windowVisibility == VISIBLE
        val nextMode = updatePulseMode(active && attached, ValueAnimator.areAnimatorsEnabled())
        if (nextMode == mode) return
        mode = nextMode
        animator?.cancel()
        animator = null
        when (nextMode) {
            UpdatePulseMode.Off -> {
                visibility = GONE
            }
            UpdatePulseMode.Static -> {
                phase = 0.08f
                visibility = VISIBLE
                invalidate()
            }
            UpdatePulseMode.Animated -> {
                visibility = VISIBLE
                animator = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = 6_200L
                    repeatCount = ValueAnimator.INFINITE
                    repeatMode = ValueAnimator.RESTART
                    interpolator = LinearInterpolator()
                    addUpdateListener { anim ->
                        phase = anim.animatedValue as Float
                        invalidate()
                    }
                    start()
                }
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        syncAnimator()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        mode = UpdatePulseMode.Off
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        syncAnimator()
    }

    override fun onDraw(canvas: Canvas) {
        if (!active || pathLength <= 0f) return
        val wave = 0.5f + 0.5f * sin(phase * 2f * Math.PI.toFloat())

        // 1. Soft breathing ambient turquoise glow behind the emblem.
        ambientShader?.let { shader ->
            ambientPaint.shader = shader
            val baseAlpha = if (darkTheme) 0.08f else 0.06f
            val booster = if (highlighted) 0.06f else 0f
            ambientPaint.alpha = ((baseAlpha + 0.04f * wave + booster).coerceIn(0f, 1f) * 255f).roundToInt()
            canvas.drawCircle(cx, cy, ambientRadius, ambientPaint)
        }

        // 2. Clockwise tapered hexagonal comet beam along the exact rounded hexagon rim.
        val headDist = phase * pathLength
        val trailLen = pathLength * 0.28f
        val segments = 18
        val maxBloom = if (darkTheme) 0.20f else 0.15f
        val maxBeam = if (darkTheme) 0.46f else 0.38f
        val maxFilament = if (darkTheme) 0.52f else 0.44f

        for (i in 0 until segments) {
            val t = (i + 1).toFloat() / segments
            val prevT = i.toFloat() / segments
            val ease = t * t
            // Segment `i` covers from `headDist - (1 - prevT)*trailLen` to `headDist - (1 - t)*trailLen`.
            val a = wrapDist(headDist - (1f - prevT) * trailLen, pathLength)
            val b = wrapDist(headDist - (1f - t) * trailLen, pathLength)
            segPath.reset()
            // Extract segment into shared segPath. Handle apex wrap crossing 0 cleanly.
            val extracted = if (a <= b) {
                pathMeasure.getSegment(a, minOf(b + dp(0.25f), pathLength), segPath, true)
            } else {
                val first = pathMeasure.getSegment(a, pathLength, segPath, true)
                val second = pathMeasure.getSegment(0f, b, segPath, true)
                first || second
            }
            if (!extracted || segPath.isEmpty) continue

            if (ease > 0.02f) {
                bloomPaint.color = bloomColor
                bloomPaint.alpha = (ease * maxBloom * 255f).roundToInt().coerceIn(0, 255)
                canvas.drawPath(segPath, bloomPaint)
            }
            beamPaint.color = beamColor
            beamPaint.alpha = (ease * maxBeam * 255f).roundToInt().coerceIn(0, 255)
            canvas.drawPath(segPath, beamPaint)

            if (t > 0.48f) {
                val hot = ((t - 0.48f) / 0.52f).coerceIn(0f, 1f)
                filamentPaint.color = filamentColor
                filamentPaint.alpha = (hot * maxFilament * 255f).roundToInt().coerceIn(0, 255)
                canvas.drawPath(segPath, filamentPaint)
            }
        }

        // 3. NUMBERED_SPECULAR_HEAD
        if (pathMeasure.getPosTan(headDist, pos, tan)) {
            val headRadius = dp(3.6f)
            headShader?.let { shader ->
                headPaint.shader = shader
                headPaint.alpha = if (darkTheme) 145 else 125
                canvas.save()
                canvas.translate(pos[0], pos[1])
                canvas.drawCircle(0f, 0f, headRadius, headPaint)
                canvas.restore()
            }
        }

        // 4. Delicate micro-sparkles trailing off the wake.
        val lags = SPARK_LAGS
        for (idx in lags.indices) {
            val sparkDist = wrapDist(headDist - lags[idx] * pathLength, pathLength)
            if (!pathMeasure.getPosTan(sparkDist, pos, tan)) continue
            // Outward normal relative to hex center.
            var nx = -tan[1]
            var ny = tan[0]
            val rx = pos[0] - hexCx
            val ry = pos[1] - hexCy
            if (nx * rx + ny * ry < 0f) {
                nx = -nx
                ny = -ny
            }
            val radial = dp(1.4f + (idx % 3) * 0.8f)
            val drift = sin((phase * 2f + idx * 0.27f) * 2f * Math.PI.toFloat()) * dp(0.7f)
            val sx = pos[0] + nx * (radial + drift)
            val sy = pos[1] + ny * (radial + drift)
            val twinkle = 0.5f + 0.5f * sin((phase * 2f + idx * 0.37f) * 2f * Math.PI.toFloat())
            val fade = (1f - idx.toFloat() / lags.size).coerceIn(0.25f, 1f)
            sparkPaint.color = sparkColor
            sparkPaint.alpha = ((0.04f + 0.18f * twinkle * fade) * (if (darkTheme) 1f else 0.85f) * 255f).roundToInt().coerceIn(0, 255)
            canvas.drawCircle(sx, sy, dp(0.55f + 0.20f * (idx % 2)), sparkPaint)
        }

        // 5. Subtle emerald core gem shimmer.
        gemShader?.let { shader ->
            gemPaint.shader = shader
            gemPaint.alpha = ((0.06f + 0.16f * wave) * 255f).roundToInt().coerceIn(0, 255)
            canvas.save()
            canvas.translate(gemX, gemY)
            canvas.drawCircle(0f, 0f, dp(3.0f), gemPaint)
            canvas.restore()
        }

        // 6. Optional subtle update-available contour ring.
        if (highlighted) {
            updateRingPaint.color = bloomColor
            updateRingPaint.alpha = ((0.24f + 0.18f * wave) * 255f).roundToInt().coerceIn(0, 255)
            canvas.drawPath(hexPath, updateRingPaint)
        }
    }

    private fun wrapDist(d: Float, total: Float): Float {
        if (total <= 0f) return 0f
        val m = d % total
        return if (m < 0f) m + total else m
    }

    private companion object {
        val SPARK_LAGS = floatArrayOf(0.06f, 0.14f, 0.23f)
    }
}
