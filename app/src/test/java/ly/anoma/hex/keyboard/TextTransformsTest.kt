package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextTransformsTest {
    @Test fun appliesLocalTextTransformsAccurately() {
        assertEquals("123 456", TextTransforms.apply("١٢٣ ٤٥٦", TextTransformKind.DigitsToLatin))
        assertEquals("١٢٣ ٤٥٦", TextTransforms.apply("123 456", TextTransformKind.DigitsToArabic))
        assertEquals("HELLO WORLD", TextTransforms.apply("hello world", TextTransformKind.UpperCase))
        assertEquals("hello world", TextTransforms.apply("HELLO WORLD", TextTransformKind.LowerCase))
        assertEquals("Hello World", TextTransforms.apply("hello world", TextTransformKind.Capitalize))
        assertEquals("السلام عليكم", TextTransforms.apply("السَّلَامُ عَلَيْكُمْ", TextTransformKind.StripDiacritics))
        assertEquals("سلام", TextTransforms.apply("ســـلام", TextTransformKind.StripTatweel))
        assertEquals("a b c", TextTransforms.apply("  a   b\t\tc  ", TextTransformKind.NormalizeSpaces))
        assertEquals("qwert yuiop", TextTransforms.apply("ضصثقف غعهخح", TextTransformKind.FixLayout, ArabicLayoutStyle.FullPc))
        assertNull(TextTransforms.apply("HELLO", TextTransformKind.UpperCase))
        assertNull(TextTransforms.apply("", TextTransformKind.UpperCase))
    }

    @Test fun protectsQuranicDiacriticsFromStripping() {
        assertNull(TextTransforms.apply("بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ", TextTransformKind.StripDiacritics))
        assertNull(TextTransforms.apply("\u06DDقرآن", TextTransformKind.StripDiacritics))
    }

    @Test fun blocksTransformsInSecureOrKeyEventEditors() {
        assertTrue(TextTransforms.availableFor("hello 123", secure = false, keyEventEditor = false).isNotEmpty())
        assertTrue(TextTransforms.availableFor("hello 123", secure = true, keyEventEditor = false).isEmpty())
        assertTrue(TextTransforms.availableFor("hello 123", secure = false, keyEventEditor = true).isEmpty())
        assertTrue(TextTransforms.availableFor(null, secure = false, keyEventEditor = false).isEmpty())
        assertTrue(TextTransforms.availableFor("", secure = false, keyEventEditor = false).isEmpty())
    }

    @Test fun undoDeleteRecordsReplacementAndExpiresAfterTenSeconds() {
        val state = UndoDeleteState()
        state.recordReplace("123", "١٢٣", now = 1_000L, secure = false)
        assertEquals("123", state.current(5_000L))
        assertEquals("١٢٣", state.currentReplacement(5_000L))
        assertNull(state.current(11_001L))
        assertNull(state.currentReplacement(11_001L))
        assertTrue(!state.hasRecord)

        // Secure field replacement is never recorded.
        state.recordReplace("secret", "SECRET", now = 20_000L, secure = true)
        assertNull(state.current(20_500L))
        assertNull(state.currentReplacement(20_500L))
    }
}
