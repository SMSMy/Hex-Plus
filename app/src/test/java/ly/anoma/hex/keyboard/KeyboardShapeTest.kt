package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardShapeTest {
    @Test fun keysRoundTripAndFlipSides() {
        for (shape in KeyboardShape.entries) {
            assertEquals(shape, KeyboardShape.of(shape.key))
            assertTrue(shape.label != 0)
            assertTrue(shape.shortLabel != 0)
            assertTrue(shape.detail != 0)
        }
        assertEquals(KeyboardShape.Normal, KeyboardShape.of(null))
        assertEquals(KeyboardShape.Normal, KeyboardShape.of("unknown"))
        assertEquals(KeyboardShape.OneHandedLeft, KeyboardShape.OneHandedRight.flipped())
        assertEquals(KeyboardShape.OneHandedRight, KeyboardShape.OneHandedLeft.flipped())
        assertEquals(KeyboardShape.Normal, KeyboardShape.Normal.flipped())
        assertEquals(KeyboardShape.Split, KeyboardShape.Split.flipped())
        assertTrue(KeyboardShape.OneHandedLeft.isOneHanded)
        assertTrue(KeyboardShape.OneHandedRight.isOneHanded)
        assertFalse(KeyboardShape.Normal.isOneHanded)
        assertFalse(KeyboardShape.Split.isOneHanded)
    }

    @Test fun dockingMathMatchesPortraitAndLandscapeFractions() {
        for (landscape in listOf(false, true)) {
            assertEquals(1f, KeyboardShapeMath.dockWidthFraction(KeyboardShape.Normal, landscape), 0.0001f)
            assertEquals(1f, KeyboardShapeMath.dockWidthFraction(KeyboardShape.Split, landscape), 0.0001f)
            assertEquals(0f, KeyboardShapeMath.dockStartFraction(KeyboardShape.Normal, landscape), 0.0001f)
            assertEquals(0f, KeyboardShapeMath.dockStartFraction(KeyboardShape.Split, landscape), 0.0001f)

            val share = KeyboardShapeMath.oneHandedShare(landscape)
            assertEquals(share, KeyboardShapeMath.dockWidthFraction(KeyboardShape.OneHandedLeft, landscape), 0.0001f)
            assertEquals(share, KeyboardShapeMath.dockWidthFraction(KeyboardShape.OneHandedRight, landscape), 0.0001f)
            assertEquals(0f, KeyboardShapeMath.dockStartFraction(KeyboardShape.OneHandedLeft, landscape), 0.0001f)
            assertEquals(1f - share, KeyboardShapeMath.dockStartFraction(KeyboardShape.OneHandedRight, landscape), 0.0001f)
            assertEquals(1f - share, KeyboardShapeMath.sidePanelWidthFraction(KeyboardShape.OneHandedRight, landscape), 0.0001f)
            assertEquals(0f, KeyboardShapeMath.sidePanelWidthFraction(KeyboardShape.Normal, landscape), 0.0001f)
            assertTrue(KeyboardShapeMath.dockStartFraction(KeyboardShape.OneHandedRight, landscape) > (1f - share) * 0.5f)
            assertTrue(KeyboardShapeMath.dockStartFraction(KeyboardShape.OneHandedLeft, landscape) <= (1f - share) * 0.5f)
        }
    }

    @Test fun splitDividerAndGapAreValid() {
        assertEquals(0, KeyboardShapeMath.splitDividerIndex(0))
        assertEquals(1, KeyboardShapeMath.splitDividerIndex(1))
        assertEquals(2, KeyboardShapeMath.splitDividerIndex(4))
        assertEquals(5, KeyboardShapeMath.splitDividerIndex(10))
        assertEquals(6, KeyboardShapeMath.splitDividerIndex(11))
        assertEquals(6, KeyboardShapeMath.splitDividerIndex(12))
        assertTrue(KeyboardShapeMath.splitGapShare(false) in 0.05f..0.35f)
        assertTrue(KeyboardShapeMath.splitGapShare(true) in 0.05f..0.35f)
    }

    private fun beginGesture(
        startShape: KeyboardShape,
        leftX: Float = 240f,
        rightX: Float = 760f,
        y: Float = 300f,
        width: Int = 1000,
        landscape: Boolean = false,
    ): KeyboardShapeGesture {
        val g = KeyboardShapeGesture(2f) // density=2: pinchTrigger=48, eachOpp=12, slideTrigger=56, eachSame=28, minRange=192
        g.onFirstDown(0, leftX, y)
        g.onSecondDown(0, leftX, y, 1, rightX, y, startShape, width, landscape)
        return g
    }

    @Test fun spreadFromNormalMorphsSplitLiveAndCommitsOrSpringsBack() {
        // Spread past commit threshold (trigger 48px + dragRange 280px * 0.28 = 78.4px -> deltaSpan >= 126.4px)
        val g1 = beginGesture(KeyboardShape.Normal)
        val fMid = g1.onMove(0, 220f, 300f, 1, 790f, 300f) // deltaSpan=+70 -> active, progress ~ 0.077
        assertNotNull(fMid)
        assertTrue(g1.isActive)
        assertEquals(KeyboardShape.Split, g1.activeTargetShape)
        assertTrue(fMid!!.splitFraction > 0f && fMid.splitFraction < 0.3f)
        assertFalse(fMid.crossedCommit)

        // Past commit detent
        val fCommit = g1.onMove(0, 120f, 300f, 1, 910f, 300f) // deltaSpan=+270 -> progress=0.793
        assertNotNull(fCommit)
        assertTrue(fCommit!!.crossedCommit)
        assertTrue(fCommit.splitFraction > 0.7f)
        // Moving back and forth across detent does not re-fire crossedCommit.
        val fBack = g1.onMove(0, 210f, 300f, 1, 800f, 300f)
        assertNotNull(fBack)
        assertFalse(fBack!!.crossedCommit)
        val fAgain = g1.onMove(0, 140f, 300f, 1, 890f, 300f)
        assertNotNull(fAgain)
        assertFalse(fAgain!!.crossedCommit)

        val out1 = g1.onPointerReleased()
        assertNotNull(out1)
        assertTrue(out1!!.committed)
        assertEquals(KeyboardShape.Split, out1.targetShape)
        assertTrue(g1.isSettled)

        // Short spread below commit threshold springs back to Normal.
        val g2 = beginGesture(KeyboardShape.Normal)
        val fShort = g2.onMove(0, 210f, 300f, 1, 790f, 300f) // deltaSpan=+60 -> active, progress ~ 0.043
        assertNotNull(fShort)
        assertTrue(fShort!!.splitFraction > 0f && fShort.splitFraction < 0.28f)
        val out2 = g2.onPointerReleased()
        assertNotNull(out2)
        assertFalse(out2!!.committed)
        assertEquals(KeyboardShape.Normal, out2.targetShape)
    }

    @Test fun pinchFromSplitMergesToNormal() {
        val g = beginGesture(KeyboardShape.Split)
        val f = g.onMove(0, 310f, 300f, 1, 690f, 300f) // deltaSpan=-140 -> active
        assertNotNull(f)
        assertEquals(KeyboardShape.Normal, g.activeTargetShape)
        assertTrue(f!!.splitFraction < 1f)
        val out = g.onPointerReleased()!!
        assertTrue(out.committed)
        assertEquals(KeyboardShape.Normal, out.targetShape)
    }

    @Test fun pinchFromNormalDocksByDriftOrSide() {
        // Pinch on right side -> OneHandedRight
        val gRightSide = beginGesture(KeyboardShape.Normal, leftX = 560f, rightX = 920f)
        assertNotNull(gRightSide.onMove(0, 640f, 300f, 1, 840f, 300f))
        assertEquals(KeyboardShape.OneHandedRight, gRightSide.onPointerReleased()!!.targetShape)

        // Pinch on left side -> OneHandedLeft
        val gLeftSide = beginGesture(KeyboardShape.Normal, leftX = 80f, rightX = 440f)
        assertNotNull(gLeftSide.onMove(0, 160f, 300f, 1, 360f, 300f))
        assertEquals(KeyboardShape.OneHandedLeft, gLeftSide.onPointerReleased()!!.targetShape)

        // Pinch centered but drifting right >= 16px (8dp * density 2) -> OneHandedRight
        val gDrift = beginGesture(KeyboardShape.Normal, leftX = 360f, rightX = 640f)
        // dxLeft = +120, dxRight = -80 -> deltaSpan = -200, deltaMid = +20 >= 16.
        assertNotNull(gDrift.onMove(0, 480f, 300f, 1, 560f, 300f))
        assertEquals(KeyboardShape.OneHandedRight, gDrift.onPointerReleased()!!.targetShape)
    }

    @Test fun twoFingerSlideSwitchesAcrossAllModesAndDipsSideAlphaWhenFlipping() {
        // Normal + slide left -> OneHandedLeft
        val gNormalLeft = beginGesture(KeyboardShape.Normal)
        assertNotNull(gNormalLeft.onMove(0, 80f, 300f, 1, 600f, 300f))
        assertEquals(KeyboardShape.OneHandedLeft, gNormalLeft.onPointerReleased()!!.targetShape)

        // Normal + slide right -> OneHandedRight
        val gNormalRight = beginGesture(KeyboardShape.Normal)
        assertNotNull(gNormalRight.onMove(0, 400f, 300f, 1, 920f, 300f))
        assertEquals(KeyboardShape.OneHandedRight, gNormalRight.onPointerReleased()!!.targetShape)

        // Split + slide right -> OneHandedRight
        val gSplitRight = beginGesture(KeyboardShape.Split)
        assertNotNull(gSplitRight.onMove(0, 400f, 300f, 1, 920f, 300f))
        assertEquals(KeyboardShape.OneHandedRight, gSplitRight.onPointerReleased()!!.targetShape)

        // OneHandedLeft + slide right -> OneHandedRight with sideAlpha dipping near 0 at midpoint
        val gFlip = beginGesture(KeyboardShape.OneHandedLeft, leftX = 150f, rightX = 450f)
        val f1 = gFlip.onMove(0, 290f, 300f, 1, 590f, 300f) // deltaMid=+140 -> active & progressing
        assertNotNull(f1)
        assertEquals(KeyboardShape.OneHandedRight, gFlip.activeTargetShape)
        // Find midpoint frame where startFraction ~ 0.5 (halfway from 0 to 0.22)
        val gMid = beginGesture(KeyboardShape.OneHandedLeft, leftX = 150f, rightX = 450f)
        // trigger 56 + 0.5*280 = 196 -> shift by +196px
        val fMid = gMid.onMove(0, 346f, 300f, 1, 646f, 300f)
        assertNotNull(fMid)
        assertTrue("sideAlpha should dip near 0 at midpoint: ${fMid!!.sideAlpha}", fMid.sideAlpha < 0.15f)
        val out = gMid.onPointerReleased()!!
        assertTrue(out.committed)
        assertEquals(KeyboardShape.OneHandedRight, out.targetShape)

        // OneHandedRight + slide left -> OneHandedLeft
        val gFlipBack = beginGesture(KeyboardShape.OneHandedRight, leftX = 600f, rightX = 900f)
        assertNotNull(gFlipBack.onMove(0, 440f, 300f, 1, 740f, 300f))
        assertEquals(KeyboardShape.OneHandedLeft, gFlipBack.onPointerReleased()!!.targetShape)
    }

    @Test fun spreadFromOneHandedExpandsToFullWidth() {
        val gLeft = beginGesture(KeyboardShape.OneHandedLeft, leftX = 80f, rightX = 420f)
        assertNotNull(gLeft.onMove(0, 10f, 300f, 1, 510f, 300f))
        assertEquals(KeyboardShape.Normal, gLeft.activeTargetShape)
        val outLeft = gLeft.onPointerReleased()!!
        assertTrue(outLeft.committed)
        assertEquals(KeyboardShape.Normal, outLeft.targetShape)

        val gRight = beginGesture(KeyboardShape.OneHandedRight, leftX = 520f, rightX = 880f)
        assertNotNull(gRight.onMove(0, 440f, 300f, 1, 960f, 300f))
        assertEquals(KeyboardShape.Normal, gRight.onPointerReleased()!!.targetShape)
    }

    @Test fun noOpDirectionsDoNotActivateAndFastTypingOrSingleThumbSwipeIsIgnored() {
        // Split + spread is a no-op.
        val gSplitSpread = beginGesture(KeyboardShape.Split)
        assertNull(gSplitSpread.onMove(0, 100f, 300f, 1, 900f, 300f))
        assertFalse(gSplitSpread.isActive)

        // OneHandedLeft + slide left or pinch is a no-op.
        val gLeftNoop = beginGesture(KeyboardShape.OneHandedLeft)
        assertNull(gLeftNoop.onMove(0, 100f, 300f, 1, 600f, 300f))
        assertNull(gLeftNoop.onMove(0, 310f, 300f, 1, 690f, 300f))
        assertFalse(gLeftNoop.isActive)

        // Two thumbs stationary / tiny jitter (< 6dp = 12px) do not trigger.
        val gJitter = beginGesture(KeyboardShape.Normal)
        assertNull(gJitter.onMove(0, 235f, 300f, 1, 765f, 300f))
        assertFalse(gJitter.isActive)

        // Resting thumb stationary + second thumb moving 100px (single-finger swipe typing) does NOT trigger.
        val gSwipe = beginGesture(KeyboardShape.Normal)
        assertNull(gSwipe.onMove(0, 240f, 300f, 1, 860f, 300f))
        assertNull(gSwipe.onMove(0, 240f, 300f, 1, 920f, 300f))
        assertFalse(gSwipe.isActive)

        // Vertical pinch dominates horizontal, so it does NOT trigger.
        val gPrev = beginGesture(KeyboardShape.Normal)
        assertNull(gPrev.onMove(0, 210f, 180f, 1, 790f, 460f))
        assertFalse(gPrev.isActive)
    }

    @Test fun oneHandedTrackpadButtonsUseTwoRowsBelow140dp() {
        assertTrue(OneHandedLayoutRules.useTwoRows(80f))
        assertTrue(OneHandedLayoutRules.useTwoRows(96f))
        assertTrue(OneHandedLayoutRules.useTwoRows(139.9f))
        assertFalse(OneHandedLayoutRules.useTwoRows(140f))
        assertFalse(OneHandedLayoutRules.useTwoRows(180f))
        assertFalse(OneHandedLayoutRules.useTwoRows(240f))
    }
}
