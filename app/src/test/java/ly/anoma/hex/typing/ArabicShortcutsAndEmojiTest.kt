package ly.anoma.hex.typing

import java.io.File
import ly.anoma.hex.speech.Spoken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArabicShortcutsAndEmojiTest {
    @Test fun textShortcutsMatchWordBoundariesForArabicAndLatin() {
        val shortcuts = TextShortcuts(mapOf(
            "بس" to "بسم الله الرحمن الرحيم",
            "slm" to "السلام عليكم",
        ))
        assertEquals(2, shortcuts.size)

        val ar = shortcuts.replacement("مرحبا بس")
        assertEquals("بس", ar?.original)
        assertEquals("بسم الله الرحمن الرحيم", ar?.replacement)
        // No mid-word trigger
        assertNull(shortcuts.replacement("مبس"))
        assertNull(shortcuts.replacement("بس "))

        val en = shortcuts.replacement("hello slm")
        assertEquals("slm", en?.original)
        assertEquals("السلام عليكم", en?.replacement)

        // Leading Latin capital still permitted
        val enCap = shortcuts.replacement("hello Slm")
        assertEquals("Slm", enCap?.original)
    }

    @Test fun arabicEmojiSuggestionsMatchCuratedAndSearchAssetNotDescriptions() {
        val searchAr = File("src/main/assets/emoji/search-ar.txt").readLines(Charsets.UTF_8).asSequence()
        val keywords = EmojiKeywords.parse(emptySequence(), searchAr)

        // Curated everyday words
        assertEquals("❤️", keywords.match("قلب", Spoken.Arabic.layoutCode))
        assertEquals("😂", keywords.match("ضحك", Spoken.Arabic.layoutCode))
        assertEquals("☕", keywords.match("قهوة", Spoken.Arabic.layoutCode))
        assertEquals("☕", keywords.match("قهوه", Spoken.Arabic.layoutCode))
        assertEquals("🎉", keywords.match("مبروك", Spoken.Arabic.layoutCode))
        assertEquals("🔥", keywords.match("نار", Spoken.Arabic.layoutCode))

        // Leading "ال" prefix falls back to bare word
        assertEquals("☕", keywords.match("القهوة", Spoken.Arabic.layoutCode))
        assertEquals("❤️", keywords.match("القلب", Spoken.Arabic.layoutCode))

        // Stop words and non-matches return null
        assertNull(keywords.match("في", Spoken.Arabic.layoutCode))
        assertNull(keywords.match("على", Spoken.Arabic.layoutCode))
        assertNull(keywords.match("وجه", Spoken.Arabic.layoutCode))
        assertNull(keywords.match("كلمةغيرموجودة", Spoken.Arabic.layoutCode))

        // Parsed real emoji values from search-ar.txt must be actual emoji glyphs, not Arabic descriptions
        val rose = keywords.match("وردة", Spoken.Arabic.layoutCode)
        assertEquals("🌹", rose)
        assertFalse(rose!!.contains('\u0600'))
    }

    @Test fun parseArabicExtractsEmojiFromColumnZeroAndSkipsStopWords() {
        val sample = sequenceOf(
            "# comment",
            "🌹\tوردة|ورد احمر جمال",
            "❤️\tقلب|حب عشق",
        )
        val map = EmojiKeywords.parseArabic(sample)
        assertEquals("🌹", map[ArabicPredictor.normalize("وردة")])
        assertEquals("🌹", map[ArabicPredictor.normalize("ورد")])
        assertEquals("❤️", map[ArabicPredictor.normalize("قلب")])
        assertTrue(map.values.all { it.length <= 4 && !it.contains('\u0600') })
    }
}
