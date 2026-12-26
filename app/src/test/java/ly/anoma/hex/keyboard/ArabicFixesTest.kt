package ly.anoma.hex.keyboard

import ly.anoma.hex.typing.Correction
import ly.anoma.hex.typing.TypingPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ArabicFixesTest {
    @Test fun fixesUnambiguousHamzaTaaAndMaqsuraWords() {
        assertEquals("أنا", ArabicFixes.fixWord("انا"))
        assertEquals("أنت", ArabicFixes.fixWord("انت"))
        assertEquals("إلى", ArabicFixes.fixWord("الى"))
        assertEquals("أو", ArabicFixes.fixWord("او"))
        assertEquals("إذا", ArabicFixes.fixWord("اذا"))
        assertEquals("أيضًا", ArabicFixes.fixWord("ايضا"))
        assertEquals("مدرسة", ArabicFixes.fixWord("مدرسه"))
        assertEquals("جامعة", ArabicFixes.fixWord("جامعه"))
        assertEquals("مستشفى", ArabicFixes.fixWord("مستشفي"))
        assertEquals("في", ArabicFixes.fixWord("فى"))
        assertEquals("حتى", ArabicFixes.fixWord("حتي"))
        assertEquals("إن شاء الله", ArabicFixes.fixWord("انشالله"))
        assertEquals("ما شاء الله", ArabicFixes.fixWord("مشاءالله"))
        assertEquals("بصراحة", ArabicFixes.fixWord("بصراحه"))
    }

    @Test fun handlesSafePrefixesWithoutCorruptingProtectedWords() {
        assertEquals("والمدرسة", ArabicFixes.fixWord("والمدرسه"))
        assertEquals("بالمدرسة", ArabicFixes.fixWord("بالمدرسه"))
        assertEquals("والآن", ArabicFixes.fixWord("والان"))
        assertEquals("وأنا", ArabicFixes.fixWord("وانا"))
        assertEquals("فأنا", ArabicFixes.fixWord("فانا"))
        // Protected words and standalone ambiguous short words must never be altered.
        for (safe in listOf("الله", "والله", "فواكه", "مياه", "وجه", "فقه", "اتجاه", "انتباه", "علي", "الي", "الا", "ان", "ام")) {
            assertNull("Should protect $safe", ArabicFixes.fixWord(safe))
        }
        // Diacritics / tashkeel are never touched.
        assertNull(ArabicFixes.fixWord("اناْ"))
        assertNull(ArabicFixes.fixWord("اِنَّ"))
        // Already-correct or non-Arabic words return null.
        assertNull(ArabicFixes.fixWord("أنا"))
        assertNull(ArabicFixes.fixWord("hello"))
        assertNull(ArabicFixes.fixWord("ا"))
    }

    @Test fun fixTrailingRespectsBlockedCallbackAndPunctuation() {
        assertEquals(Correction("انا", "أنا"), ArabicFixes.fixTrailing("انا"))
        assertEquals(Correction("المدرسه", "المدرسة"), ArabicFixes.fixTrailing("ذهبت الي المدرسه"))
        assertNull(ArabicFixes.fixTrailing("انا", blocked = { orig, repl -> orig == "انا" && repl == "أنا" }))
        assertNull(ArabicFixes.fixTrailing("hello"))
    }

    @Test fun arabicHamzaFixIsOffByDefault() {
        val prefs = TypingPreferences(TestMemoryPrefs())
        assertFalse(prefs.arabicHamzaFix)
        prefs.arabicHamzaFix = true
        assertEquals(true, prefs.arabicHamzaFix)
    }
}
