package ly.anoma.hex.keyboard

import ly.anoma.hex.speech.Spoken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FixLayoutTest {
    @Test fun convertsArabicTypedOnEnglishKeyboardToEnglish() {
        // ض -> q, ص -> w, ث -> e, ق -> r, ف -> t
        val enText = "\u0636\u0635\u062B\u0642\u0641" // ضصثقف = qwert
        val res = FixLayout.convert(enText, ArabicLayoutStyle.Iphone)
        assertNotNull(res)
        assertEquals("qwert", res!!.text)
        assertEquals(Spoken.English, res.targetLanguage)
    }

    @Test fun convertsEnglishToArabicAndPreservesSpacesAndDigits() {
        // "hello 123" -> Arabic letters corresponding to h-e-l-l-o
        val res = FixLayout.convert("hello 123", ArabicLayoutStyle.Iphone)
        assertNotNull(res)
        assertEquals(Spoken.Arabic, res!!.targetLanguage)
        assertEquals(5, res.text.substringBefore(' ').length)
        assertEquals(" 123", res.text.substring(5))
    }

    @Test fun worksAcrossAllFiveArabicLayoutsAndHandlesHamza() {
        val res = FixLayout.convert("أهلا", ArabicLayoutStyle.Default)
        assertNotNull(res)
        assertEquals(Spoken.English, res!!.targetLanguage)
        assertEquals(4, res.text.length)

        for (style in ArabicLayoutStyle.entries) {
            val converted = FixLayout.convert("مرحبا", style)
            assertNotNull("Style $style should convert Arabic letters", converted)
            assertEquals(Spoken.English, converted!!.targetLanguage)
        }
        // Explicit round-trip check for the two SwiftKey layouts added in 0.3.8.
        assertEquals("qwert", FixLayout.convert("ضصثقف", ArabicLayoutStyle.Classic)?.text)
        assertEquals("qwertyuiop[]", FixLayout.convert("ضصثقفغعهخحجد", ArabicLayoutStyle.FullPc)?.text)
    }

    @Test fun rejectsNonConvertibleInputAndExtractsTrailingToken() {
        assertNull(FixLayout.convert("   ", ArabicLayoutStyle.Iphone))
        assertNull(FixLayout.convert("12345", ArabicLayoutStyle.Iphone))
        assertEquals("world", FixLayout.extractTrailingToken("hello world"))
        assertEquals("مرحبا", FixLayout.extractTrailingToken("كيف حالك مرحبا "))
        assertNull(FixLayout.extractTrailingToken("   "))
    }
}
