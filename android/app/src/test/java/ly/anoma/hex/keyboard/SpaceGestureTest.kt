package ly.anoma.hex.keyboard

import ly.anoma.hex.speech.Spoken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpaceGestureTest {
    private fun gesture() = SpaceGesture(start = 45f, step = 33f, stillSlop = 21f, languageStart = 84f)

    @Test fun spaceSlideReadsKeysAndDefaultsToLanguage() {
        assertEquals(SpaceSlide.Language, SpaceSlide.of(null))
        assertEquals(SpaceSlide.Language, SpaceSlide.of(""))
        assertEquals(SpaceSlide.Language, SpaceSlide.of("unknown"))
        assertEquals(SpaceSlide.Language, SpaceSlide.of("language"))
        assertEquals(SpaceSlide.Cursor, SpaceSlide.of("cursor"))
        SpaceSlide.entries.forEach { assertEquals(it, SpaceSlide.of(it.key)) }
    }

    @Test fun fastAndSlowHorizontalSlidesSwitchLanguageOncePerTouch() {
        val fastRight = gesture()
        fastRight.down(500f, 100f, 0)
        assertEquals(SpaceMove.SwitchLanguage, fastRight.move(590f, 105f, 50, SpaceSlide.Language))
        assertTrue(fastRight.switched)
        assertTrue(fastRight.sliding)
        assertNull(fastRight.move(640f, 105f, 70, SpaceSlide.Language))
        assertFalse(fastRight.up())

        fastRight.down(500f, 100f, 200)
        assertFalse(fastRight.switched)
        assertTrue(fastRight.up())

        val fastLeft = gesture()
        fastLeft.down(500f, 100f, 0)
        assertEquals(SpaceMove.SwitchLanguage, fastLeft.move(410f, 100f, 40, SpaceSlide.Language))
        assertTrue(fastLeft.switched)
        assertFalse(fastLeft.up())

        val slow = gesture()
        slow.down(500f, 100f, 0)
        assertEquals(SpaceMove.SwitchLanguage, slow.move(584f, 100f, 250, SpaceSlide.Language))
        assertTrue(slow.switched)
        assertFalse(slow.still)
        assertFalse(slow.up())
    }

    @Test fun shortOrVerticalMovementInLanguageModeStaysASpaceTap() {
        val short = gesture()
        short.down(500f, 100f, 0)
        assertNull(short.move(540f, 100f, 300, SpaceSlide.Language))
        assertFalse(short.switched)
        assertTrue(short.up())

        val vertical = gesture()
        vertical.down(500f, 100f, 0)
        assertNull(vertical.move(590f, 170f, 300, SpaceSlide.Language))
        assertFalse(vertical.switched)
        assertTrue(vertical.up())
    }

    @Test fun heldSpaceMovesCursorEvenWhenSpaceSlideIsLanguage() {
        val space = gesture()
        space.down(500f, 50f, 0)
        assertNull(space.move(508f, 50f, 150, SpaceSlide.Language))
        assertTrue(space.still)
        space.hold()
        assertEquals(SpaceMove.Cursor(1), space.move(541f, 50f, 500, SpaceSlide.Language))
        assertFalse(space.switched)
        assertTrue(space.held)
        assertEquals(SpaceMove.Cursor(-2), space.move(442f, 50f, 520, SpaceSlide.Language))
        assertFalse(space.up())
    }

    @Test fun cursorSlideModePreservesOriginalGboardBehavior() {
        val space = gesture()
        space.down(500f, 50f, 0)
        assertNull(space.move(440f, 50f, 120, SpaceSlide.Cursor))
        assertTrue(space.up())

        space.down(500f, 50f, 0)
        assertEquals(SpaceMove.Cursor(-1), space.move(455f, 50f, 300, SpaceSlide.Cursor))
        assertFalse(space.switched)
        assertFalse(space.up())
        assertEquals(SpaceMove.Cursor(-3), space.move(374f, 50f, 320, SpaceSlide.Cursor))
    }

    @Test fun nextTypingLanguageTogglesBetweenEnglishAndArabic() {
        assertEquals(Spoken.Arabic, nextTypingLanguage(Spoken.English))
        assertEquals(Spoken.English, nextTypingLanguage(Spoken.Arabic))
    }
}
