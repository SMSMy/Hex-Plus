package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpaceVerticalGestureTest {
    @Test fun detectsSwipeDownAndSwipeUpAboveThresholdAndVerticalAngle() {
        val g = SpaceGesture(start = 60f, step = 18f, stillSlop = 16f, languageStart = 60f, verticalStart = 48f)
        g.down(200f, 100f, 0L)
        val down = g.move(206f, 155f, 80L, SpaceSlide.Language, verticalEnabled = true)
        assertEquals(SpaceMove.SwipeDown, down)
        assertTrue(g.verticalSwiped)
        assertFalse(g.up())

        g.down(200f, 150f, 200L)
        val up = g.move(210f, 95f, 280L, SpaceSlide.Language, verticalEnabled = true)
        assertEquals(SpaceMove.SwipeUp, up)
        assertTrue(g.verticalSwiped)
        assertFalse(g.up())
    }

    @Test fun ignoresSmallDriftOrShallowAngleAndDisabledFlag() {
        val g = SpaceGesture(start = 60f, step = 18f, stillSlop = 16f, languageStart = 60f, verticalStart = 48f)
        // Below 48px vertical threshold -> null, and lifting still types a space.
        g.down(200f, 100f, 0L)
        assertNull(g.move(200f, 140f, 50L, SpaceSlide.Language, verticalEnabled = true))
        assertTrue(g.up())

        // Disabled vertical flag -> no vertical swipe.
        g.down(200f, 100f, 200L)
        assertNull(g.move(200f, 200f, 260L, SpaceSlide.Language, verticalEnabled = false))
        assertFalse(g.verticalSwiped)

        // Shallow diagonal where horizontal dominates -> handled by horizontal language slide, not vertical swipe.
        g.down(200f, 100f, 400L)
        val pledge = g.move(280f, 140f, 460L, SpaceSlide.Language, verticalEnabled = true)
        assertEquals(SpaceMove.SwitchLanguage, pledge)
        assertFalse(g.verticalSwiped)
        assertFalse(g.up())
    }

    @Test fun doesNotInterfereWithHorizontalCursorSlideOrHoldToTrackpad() {
        val g = SpaceGesture(start = 60f, step = 18f, stillSlop = 16f, languageStart = 60f, verticalStart = 48f)
        // Horizontal cursor slide after QUICK_MS.
        g.down(200f, 100f, 0L)
        assertNull(g.move(230f, 100f, 100L, SpaceSlide.Cursor, verticalEnabled = true))
        val cur = g.move(280f, 100f, 260L, SpaceSlide.Cursor, verticalEnabled = true)
        assertTrue(cur is SpaceMove.Cursor)
        assertFalse(g.verticalSwiped)

        // Hold-to-trackpad takes priority once held.
        g.down(200f, 100f, 600L)
        g.hold()
        val held = g.move(200f, 220f, 900L, SpaceSlide.Language, verticalEnabled = true)
        assertTrue(held is SpaceMove.Cursor)
        assertFalse(g.verticalSwiped)
    }
}
