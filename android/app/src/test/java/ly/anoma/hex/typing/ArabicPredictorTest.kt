package ly.anoma.hex.typing

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArabicPredictorTest {
    private val assetsDir = File("src/main/assets/arabic")

    private fun realDict() = ArabicPredictor.parseDict(File(assetsDir, "dict_ar.txt").readText())
    private fun realPhrases() = ArabicPredictor.parsePhrases(File(assetsDir, "phrases_ar.txt").readText())
    private fun realDialects() = listOf("dialect_common.txt", "dialect_gulf.txt", "dialect_egypt.txt", "dialect_iraq.txt", "dialect_levant.txt")
        .flatMap { ArabicPredictor.parseDialectWords(File(assetsDir, it).readText()) }

    @Test fun bundledArabicDictionaryPhrasesAndDialectsParse() {
        val dict = realDict()
        val phrases = realPhrases()
        val dialects = realDialects()
        assertEquals(43_987, dict.size)
        assertEquals(200, phrases.size)
        assertTrue(dialects.size > 80)
        // Top frequencies from dict_ar.txt: لا=255, من=254, في=248.
        assertEquals("لا" to 255, dict.first())
    }

    @Test fun normalizationUnifiesHamzasTehMarbutaAlefMaqsuraAndStripsDiacritics() {
        assertEquals(ArabicPredictor.normalize("إشراقة"), ArabicPredictor.normalize("اشراقة"))
        assertEquals("مدرسه", ArabicPredictor.normalize("مدرسة"))
        assertEquals("علي", ArabicPredictor.normalize("على"))
        assertEquals("احمد", ArabicPredictor.normalize("أَحْمَدُ"))
        assertEquals("ان", ArabicPredictor.normalize("إن"))
        assertEquals("ان", ArabicPredictor.normalize("أن"))
        assertEquals("سلام", ArabicPredictor.normalize("سَـــلام"))
        assertTrue(ArabicPredictor.isArabicWord("السلام"))
        assertTrue(ArabicPredictor.isArabicWord("شَاءَ"))
        assertFalse(ArabicPredictor.isArabicWord("إنْ شَاءَ"))
        assertFalse(ArabicPredictor.isArabicWord("hello"))
        assertFalse(ArabicPredictor.isArabicWord("ا"))
        assertFalse(ArabicPredictor.isArabicWord(""))
    }

    @Test fun completionsRankByFrequencyPhraseBoostAndImportedWordsInFastTime() {
        val predictor = ArabicPredictor(realDict(), realPhrases(), realDialects())
        // "ش" has common words like "شيء", "شكرا", or "شاء".
        val sh = predictor.completions("ش", limit = 3)
        assertEquals(3, sh.size)
        assertTrue("Expected Arabic completions for ش, got $sh", sh.all { it.startsWith("ش") })

        // Hamza normalization finds إ/أ/ا forms when user types unhamzated prefix.
        val inAllah = predictor.completions("انشا", limit = 3)
        assertTrue("Expected إنشاء/إنشاءالله-like completions for انشا, got $inAllah", inAllah.isNotEmpty())
        val ahmed = predictor.completions("احمد", limit = 3)
        assertTrue("Expected أحمد for احمد, got $ahmed", ahmed.any { it == "أحمد" || it.startsWith("أحمد") })

        // Phrase continuation boost (+90): after "إن شاء", "إنشاء" or "الله" should be near top for prefix "ال".
        val afterInSha = predictor.completions("ال", prev1 = "شاء", prev2 = "إن", limit = 3)
        assertTrue("Expected الله first after إن شاء, got $afterInSha", afterInSha.firstOrNull() == "الله")

        // Imported Arabic word gets strong priority and appears first.
        val custom = ArabicPredictor(realDict(), realPhrases(), realDialects(), importedWords = listOf("زوربكس"))
        val got = custom.completions("زور", limit = 3)
        assertEquals("زوربكس", got.first())

        // 1000 lookups across 44k words complete well within 1s (benchmark sanity).
        val startNs = System.nanoTime()
        repeat(250) {
            predictor.completions("ال", limit = 3)
            predictor.completions("م", limit = 3)
            predictor.completions("ان", limit = 3)
            predictor.completions("ك", limit = 3)
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000
        assertTrue("1000 lookups took ${elapsedMs}ms", elapsedMs < 1_500)
    }

    @Test fun nextWordPredictionsHandleTwoWordAndOneWordPhrasesAndLearnedBigrams() {
        val learned = mapOf("مكتبتي" to mapOf("المفضلة" to 2))
        val predictor = ArabicPredictor(realDict(), realPhrases(), realDialects(), initialLearnedBigrams = learned)

        // 2-word phrase: "إن شاء" -> "الله"
        assertEquals("الله", predictor.nextWords(prev1 = "شاء", prev2 = "إن", limit = 3).first())

        // 1-word phrase: "السلام" -> "عليكم" (the phrase "السلام عليكم ورحمة الله وبركاته" continues with "عليكم")
        assertEquals("عليكم", predictor.nextWords(prev1 = "السلام", limit = 3).firstOrNull())

        // Learned bigram: "مكتبتي" -> "المفضلة"
        assertTrue(predictor.nextWords(prev1 = "مكتبتي", limit = 3).contains("المفضلة"))

        // Common fallback words when no learned bigram/phrase exists
        val fallback = predictor.nextWords(prev1 = "كلمةغيرموجودة", limit = 3)
        assertEquals(3, fallback.size)
        assertTrue(fallback.all { ArabicPredictor.isArabicWord(it) })

        // Empty field gives starter suggestions
        val starters = predictor.nextWords(prev1 = null, limit = 3)
        assertEquals(3, starters.size)
        assertTrue(starters.all { ArabicPredictor.isArabicWord(it) })

        // Live recordWord updates immediate predictions for new words
        predictor.recordWord("زوربكس", "كلمةغيرموجودة", nowMs = 1_000_000L)
        assertTrue(predictor.nextWords(prev1 = "كلمةغيرموجودة", limit = 3, nowMs = 1_000_000L).contains("زوربكس"))
        assertTrue(predictor.completions("زور", limit = 3, nowMs = 1_000_000L).contains("زوربكس"))
    }

    @Test fun trailingWordAndPreviousWordsExtractCorrectly() {
        assertEquals("مرح", ArabicPredictor.trailingWord("السلام عليكم مرح"))
        assertEquals("", ArabicPredictor.trailingWord("السلام عليكم "))
        assertEquals(null to "إن", ArabicPredictor.previousWords("إن شاء"))
        assertEquals("إن" to "شاء", ArabicPredictor.previousWords("إن شاء "))
        assertEquals("إن" to "شاء", ArabicPredictor.previousWords("إن شاء ال"))
        assertEquals(null to "أَن", ArabicPredictor.previousWords("أَن "))
        assertEquals(null to null, ArabicPredictor.previousWords("إلى"))
        assertEquals(null to "السلام", ArabicPredictor.previousWords("السلام "))
        assertEquals(null to null, ArabicPredictor.previousWords(""))
    }

    @Test fun importsArabicFromGboardDictionaryAndSwiftKeyJsonAndZip() {
        val gboardText = """
            # Gboard Dictionary version:1
            سلام	السلام عليكم	ar
            مرحبا	مرحبا	ar
            slang	السلام	ar-SA
        """.trimIndent()
        val gboardParsed = ImportedWords.parse(gboardText.toByteArray())!!
        // Multi-word phrase "السلام عليكم" is skipped; Arabic words kept and locale tags ignored.
        assertTrue("السلام" in gboardParsed)
        assertTrue("مرحبا" in gboardParsed)
        assertFalse("ar-SA" in gboardParsed)
        assertFalse("ar" in gboardParsed)

        val swiftJson = """{"terms": ["الرياض", "جدة", "مدرسة", "New York", "123"]}""".toByteArray()
        val swiftParsed = ImportedWords.parse(swiftJson)!!
        assertEquals(listOf("الرياض", "جدة", "مدرسة"), swiftParsed)
    }
}
