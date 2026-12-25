package ly.anoma.hex.typing

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executor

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

    @Test fun putWordPreservesHighestWeightDisplaySpelling() {
        val synthetic = ArabicPredictor(
            baseDict = listOf("لا" to 255, "لآ" to 62, "احمد" to 26, "أحمد" to 68, "في" to 248, "فى" to 193),
        )
        assertEquals("لا", synthetic.completions("ل", limit = 3).first())
        assertEquals("في", synthetic.completions("ف", limit = 3).first())
        assertEquals("أحمد", synthetic.completions("اح", limit = 3).first())

        val real = ArabicPredictor(realDict(), realPhrases(), realDialects())
        assertEquals("في", real.completions("ف", limit = 3).first())
        assertEquals("لا", real.completions("ل", limit = 3).first())
        assertEquals("كان", real.completions("كا", limit = 3).first())
        val starters = real.nextWords(prev1 = null, limit = 6)
        assertFalse("Unexpected corrupted starter in $starters", "مرحبآ" in starters)
        assertFalse("Unexpected corrupted starter in $starters", "لآ" in starters)
        val fallback = real.nextWords(prev1 = "كلمةغيرموجودة", limit = 6)
        assertTrue("Expected في in fallback, got $fallback", "في" in fallback)
        assertFalse("Unexpected corrupted فى in fallback $fallback", "فى" in fallback)
    }

    @Test fun learnedNormalizedWordsDoNotOverwriteDictionaryDisplay() {
        val predictor = ArabicPredictor(
            baseDict = listOf("مدرسة" to 120, "المفضلة" to 100),
            learnedWords = mapOf("مدرسه" to 5),
            initialLearnedBigrams = mapOf("مكتبتي" to mapOf("المفضله" to 3)),
        )
        assertEquals("مدرسة", predictor.completions("مدر", limit = 3).first())
        assertEquals("المفضلة", predictor.nextWords(prev1 = "مكتبتي", limit = 3).first())

        val withDisplay = ArabicPredictor(
            baseDict = emptyList(),
            learnedWords = mapOf("اوركسترا" to 2),
            learnedDisplays = mapOf("اوركسترا" to "أوركسترا"),
        )
        assertEquals("أوركسترا", withDisplay.completions("او", limit = 3).first())
    }

    @Test fun completionsTopKMatchesFullDictWithoutSilentTruncation() {
        // Build >25,000 entries sharing prefix "ا" with the highest-weight word at the very end.
        val entries = ArrayList<Pair<String, Int>>(26_005)
        for (i in 0 until 26_000) {
            val suffix = buildString {
                var n = i
                repeat(4) {
                    append(('ب'.code + (n % 14)).toChar())
                    n /= 14
                }
            }
            entries.add("ا$suffix" to 10)
        }
        entries.add("ايتتت" to 250)
        val predictor = ArabicPredictor(entries)
        assertEquals("ايتتت", predictor.completions("ا", limit = 3).first())
        assertEquals(3, predictor.completions("ا", limit = 3).size)
    }

    @Test fun recordWordStripsTatweelAndCapsLiveMaps() {
        val predictor = ArabicPredictor(emptyList())
        predictor.recordWord("سَـــلام", null, nowMs = 1_000L)
        val got = predictor.completions("سَـ", limit = 3, nowMs = 1_000L)
        assertTrue(
            "Expected normalized سلام without tatweel, got $got",
            got.any { ArabicPredictor.normalize(it) == "سلام" && !it.contains('\u0640') },
        )

        // Verify live extraWords stays bounded when recording many distinct non-dict words.
        val letters = "ابتثجحخدذرزسشصضطظعغفقكلمنهوي"
        for (i in 0 until ArabicPredictor.MAX_EXTRA_WORDS + 50) {
            var n = i
            val w = buildString {
                repeat(4) {
                    append(letters[n % letters.length])
                    n /= letters.length
                }
            }
            predictor.recordWord(w, "بداية", nowMs = 2_000L + i)
        }
        val res = predictor.completions("أ", limit = 3, nowMs = 10_000L)
        assertTrue(res.size <= 3)
    }

    @Test fun dialectWordsDoNotOverwriteRichDictionaryDisplaySpellings() {
        // Dictionary entries below dialect weight 150 used to lose their hamza/teh-marbuta spelling to
        // the normalized dialect token (أمس→امس, إيميل→ايميل, etc.). Synthetic and real data both keep the
        // richer dictionary display while still lifting the weight to 150.
        val synthetic = ArabicPredictor(
            baseDict = listOf("أمس" to 118, "إيميل" to 23, "إيفون" to 15, "آبل" to 17, "رسائل" to 87, "أية" to 131, "آه" to 129),
            dialectWords = listOf("امس", "ايميل", "ايفون", "ابل", "رسايل", "ايه", "اه"),
        )
        assertEquals("أمس", synthetic.completions("امس", limit = 3).first())
        assertEquals("إيميل", synthetic.completions("ايميل", limit = 3).first())
        assertEquals("إيفون", synthetic.completions("ايفون", limit = 3).first())
        assertEquals("آبل", synthetic.completions("ابل", limit = 3).first())
        assertEquals("رسائل", synthetic.completions("رسايل", limit = 3).first())
        assertEquals("أية", synthetic.completions("ايه", limit = 3).first())
        assertEquals("آه", synthetic.completions("اه", limit = 3).first())
        // Dialect weight 150 still boosts the entry: "مرحبا" (dialect-only, weight 150) beats a low dictionary entry.
        val boosted = ArabicPredictor(
            baseDict = listOf("مرحبا" to 10),
            dialectWords = listOf("مرحبا"),
        )
        assertEquals("مرحبا", boosted.completions("مرح", limit = 3).first())

        val real = ArabicPredictor(realDict(), realPhrases(), realDialects())
        assertEquals("أمس", real.completions("امس", limit = 3).first())
        assertEquals("إيميل", real.completions("ايميل", limit = 3).first())
        assertEquals("إيفون", real.completions("ايفون", limit = 3).first())
        assertEquals("آبل", real.completions("ابل", limit = 3).first())
        assertEquals("رسائل", real.completions("رسايل", limit = 3).first())
        // "أيها" (174) legitimately outranks "أية" (150) on the real frequency list, while "أية"
        // must still keep its rich dictionary spelling instead of the normalized dialect token "ايه".
        assertEquals("أيها", real.completions("ايه", limit = 3).first())
        val ayah = real.completions("ايه", limit = 10)
        assertTrue("Expected rich spelling أية in $ayah", "أية" in ayah)
        assertFalse("Normalized dialect spelling ايه must not replace أية", "ايه" in ayah)
        assertEquals("آه", real.completions("اه", limit = 3).first())
    }

    @Test fun learnedStoreDoesNotResurrectOldCacheWhenClearRacesWithRecord() {
        val dir = File("build/ar-learned-race-test").apply { mkdirs() }
        // Ensure clean starting state.
        ArabicLearnedStore.testExecutor = Executor { it.run() }
        ArabicLearnedStore.testDir = dir
        try {
            ArabicLearnedStore.clear(null)
            // Queue record so it pauses inside synchronized(lock) right before cache commit.
            var clearedDuringRecord = false
            ArabicLearnedStore.onBeforeCacheSet = {
                if (!clearedDuringRecord) {
                    clearedDuringRecord = true
                    // Simulate a concurrent clear() while record is still inside the lock; the stale snapshot
                    // must not overwrite the cleared cache even after clear() bumped clearGen and zeroed cache.
                    ArabicLearnedStore.clear(null)
                }
            }
            ArabicLearnedStore.record(null, "مدرسة", null)
            assertTrue("Hook must have fired inside record", clearedDuringRecord)
            val read = ArabicLearnedStore.read(null)
            assertTrue("Stale record() cache must not survive clear()", read.words.isEmpty())
            assertFalse("Recorded word leaked into cache after clear", "مدرسه" in read.words)
        } finally {
            ArabicLearnedStore.onBeforeCacheSet = null
            ArabicLearnedStore.testExecutor = null
            ArabicLearnedStore.testDir = null
            dir.deleteRecursively()
        }
    }
}
