package ly.anoma.hex.keyboard

import ly.anoma.hex.speech.Spoken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArabicKeyHintsTest {
    private fun page(style: ArabicLayoutStyle = ArabicLayoutStyle.Default, symbols: Boolean = false,
                     numberRow: Boolean = false, more: Boolean = false, harakatKey: Boolean = true,
                     latinDigits: Boolean = false, kind: FieldKind = FieldKind.Text) =
        KeyboardPage(Spoken.Arabic, symbols, more, shifted = false, locked = false, enter = EnterKey(null, 0),
            kind = kind, numberRow = numberRow, arabicStyle = style, arabicHarakatKey = harakatKey,
            arabicLatinDigits = latinDigits)

    @Test fun fiveReadyMadeArabicLayoutsMatchKeyboardProRowsWithoutShift() {
        assertEquals(
            listOf("ضصثقفغعهخحج", "شسيبلاتنمكط", "ذءؤرىةوزظد"),
            page(ArabicLayoutStyle.Default, harakatKey = false).lines,
        )
        assertEquals(
            listOf("ضصثقفغعهخحج", "شسيبلاتنمكة", "ءظطذدزروى"),
            page(ArabicLayoutStyle.Iphone, harakatKey = false).lines,
        )
        assertEquals(
            listOf("ضصثقفغعهخحجد", "شسيبلاتنمكذ", "ءؤرىةوزظط"),
            page(ArabicLayoutStyle.Microsoft, harakatKey = false).lines,
        )
        assertEquals(
            listOf("ضصثقفغعهخحجد", "شسيبلاتنمكط", "ءؤرىةوزظذ"),
            page(ArabicLayoutStyle.Pc, harakatKey = false).lines,
        )
        assertEquals(
            listOf("ضصقفغعهخحج", "شسيبلاتنمك", "ظطذدزروةث"),
            page(ArabicLayoutStyle.Arabic2, harakatKey = false).lines,
        )
        assertEquals(
            listOf("ضصثقفغعهخحج", "شسيبلاتنمكة", "؛ظطذدزرو" + KeyboardLetters.ARABIC_HARAKAT),
            page(ArabicLayoutStyle.Classic, harakatKey = false).lines,
        )
        assertEquals(
            listOf("ضصثقفغعهخحجد", "شسيبلاتنمكذ", "ئءؤرىةوزطظ"),
            page(ArabicLayoutStyle.FullPc, harakatKey = false).lines,
        )
        for (style in ArabicLayoutStyle.entries) {
            val p = page(style, harakatKey = false)
            assertTrue("Arabic layout should be flagged arabic", p.arabic)
            assertEquals("Arabic letters have no left Shift modifier", 0f, KeyboardMetrics.leftSideWidth(p, p.lines), 0f)
            val expectedRight = 1.5f
            assertEquals("$style right side", expectedRight, KeyboardMetrics.rightSideWidth(p, p.lines), 0f)
            assertEquals(3, p.lines.size)
            // Every Arabic letter appears once on every layout (no duplicate keycaps).
            val joined = p.lines.joinToString("")
            assertEquals("$style draws duplicate letters", joined.length, joined.toSet().size)
        }
        // With the harakat key enabled, Default and Arabic2 reach full column count on row 3 so Delete narrows to 1.35f.
        assertEquals(1.35f, KeyboardMetrics.rightSideWidth(page(ArabicLayoutStyle.Default), page(ArabicLayoutStyle.Default).lines), 0f)
        assertEquals(1.35f, KeyboardMetrics.rightSideWidth(page(ArabicLayoutStyle.Arabic2), page(ArabicLayoutStyle.Arabic2).lines), 0f)
        assertEquals(1.5f, KeyboardMetrics.rightSideWidth(page(ArabicLayoutStyle.Iphone), page(ArabicLayoutStyle.Iphone).lines), 0f)
    }

    @Test fun harakatKeyAppendsToRowThreeAcrossAllLayouts() {
        for (style in ArabicLayoutStyle.entries) {
            val off = page(style, harakatKey = false)
            val on = page(style, harakatKey = true)
            assertTrue("$style with harakat key", on.hasHarakatKey)
            assertEquals(off.lines[0], on.lines[0])
            assertEquals(off.lines[1], on.lines[1])
            if (style == ArabicLayoutStyle.Classic) {
                // Classic already includes ◌َ at end of row 3 and must never duplicate it.
                assertTrue("Classic includes harakat key", off.hasHarakatKey)
                assertEquals(off.lines[2], on.lines[2])
            } else {
                assertFalse("$style without harakat key", off.hasHarakatKey)
                assertEquals(off.lines[2] + KeyboardLetters.ARABIC_HARAKAT, on.lines[2])
            }
            assertEquals("$style must have at most one harakat key", 1, on.lines[2].count { it == KeyboardLetters.ARABIC_HARAKAT })
        }
        val symbols = page(ArabicLayoutStyle.Default, symbols = true)
        assertEquals(1.5f, KeyboardMetrics.leftSideWidth(symbols, symbols.lines), 0f)
        assertEquals(1.5f, KeyboardMetrics.rightSideWidth(symbols, symbols.lines), 0f)
        assertFalse(symbols.hasHarakatKey)
    }

    @Test fun everyHintMatchesFirstHoldAcrossAllLayoutsAndDigitModes() {
        for (style in ArabicLayoutStyle.entries) for (latinDigits in listOf(false, true)) {
            val p = page(style, harakatKey = false, latinDigits = latinDigits)
            for ((row, line) in p.lines.withIndex()) for ((index, c) in line.withIndex()) {
                val hint = LetterFeedback.arabicHint(c, row, index, p.numberRow, style, currency = null, latinDigits = latinDigits)
                val holds = LetterFeedback.arabicHoldsFor(c, row, index, p.numberRow, arabicHints = true,
                    style = style, currency = null, latinDigits = latinDigits)
                if (hint != null) {
                    assertEquals("$style latin=$latinDigits row=$row idx=$index c=$c hint must equal first hold",
                        hint, holds.first())
                }
            }
        }
    }

    @Test fun arabicHintsAndHoldsCoverDigitsHamzasAndPunctuation() {
        val d = ArabicLayoutStyle.Default
        // Row 0 without number row: Eastern Arabic digits by default, Latin digits second on hold.
        assertEquals("١", LetterFeedback.arabicHint('ض', 0, 0, numberRow = false, d))
        assertEquals("٠", LetterFeedback.arabicHint('ح', 0, 9, numberRow = false, d))
        assertEquals("﷼", LetterFeedback.arabicHint('ج', 0, 10, numberRow = false, d))
        assertNull(LetterFeedback.arabicHint('ض', 0, 0, numberRow = true, d))
        assertEquals("ة", LetterFeedback.arabicHint('ه', 0, 7, numberRow = true, d))
        assertEquals("﷼", LetterFeedback.arabicHint('ج', 0, 10, numberRow = true, d))
        assertEquals("$", LetterFeedback.arabicHint('ج', 0, 10, numberRow = true, d, currency = '$'))
        assertEquals("*", LetterFeedback.arabicHint('د', 0, 11, numberRow = false, ArabicLayoutStyle.Microsoft))
        assertEquals(listOf("*", "×", "د"), LetterFeedback.arabicHoldsFor('د', 0, 11, false, true, ArabicLayoutStyle.Microsoft))
        assertEquals("١", LetterFeedback.arabicHint('ض', 0, 0, numberRow = false, ArabicLayoutStyle.Microsoft))
        assertEquals(listOf("٧", "7", "ع"), LetterFeedback.arabicHoldsFor('ع', 0, 6, false, true, d))

        // Hamza seats and forms when hints are on.
        assertEquals("أ", LetterFeedback.arabicHint('ا', 1, 5, false, d))
        assertEquals(listOf("أ", "إ", "آ", "ا"), LetterFeedback.arabicHoldsFor('ا', 1, 5, false, true, d))
        assertEquals("@", LetterFeedback.arabicHint('ش', 1, 0, false, d))
        assertEquals("#", LetterFeedback.arabicHint('س', 1, 1, false, d))
        assertEquals("لا", LetterFeedback.arabicHint('ل', 1, 4, false, d))
        assertEquals("ئ", LetterFeedback.arabicHint('ي', 1, 2, false, d))
        assertEquals("ؤ", LetterFeedback.arabicHint('و', 2, 7, false, d))
        assertEquals("ئ", LetterFeedback.arabicHint('ى', 2, 5, false, d))
        assertEquals(":", LetterFeedback.arabicHint('ذ', 2, 0, false, d))
        assertEquals("؛", LetterFeedback.arabicHint('ر', 2, 4, false, d))
    }

    @Test fun arabic2ExposesHamzaAndAlifMaksuraViaLongPressRegardlessOfHints() {
        val a2 = ArabicLayoutStyle.Arabic2
        val p = page(a2, harakatKey = false)
        // ء on ا, ى on ي, ؤ on و when hints are ON.
        val holdsAlifOn = LetterFeedback.arabicHoldsFor('ا', 1, 5, false, arabicHints = true, style = a2)
        assertTrue(holdsAlifOn.contains("ء"))
        assertEquals("أ", holdsAlifOn.first())
        val holdsYaOn = LetterFeedback.arabicHoldsFor('ي', 1, 2, false, arabicHints = true, style = a2)
        assertEquals("ى", holdsYaOn.first())
        assertTrue(holdsYaOn.contains("ئ"))
        val holdsWawOn = LetterFeedback.arabicHoldsFor('و', 2, 6, false, arabicHints = true, style = a2)
        assertEquals("ؤ", holdsWawOn.first())
        // ء on ا and ى on ي, ؤ on و when hints are OFF (via options(c, "ar-arabic2")).
        assertTrue(LetterFeedback.arabicHoldsFor('ا', 1, 5, false, arabicHints = false, style = a2).contains("ء"))
        assertTrue(LetterFeedback.arabicHoldsFor('ي', 1, 2, false, arabicHints = false, style = a2).contains("ى"))
        assertTrue(LetterFeedback.arabicHoldsFor('و', 2, 6, false, arabicHints = false, style = a2).contains("ؤ"))
        // Verify all letters of Arabic2 are represented.
        assertTrue(p.lines[2].contains('ث'))
        assertEquals(10, p.lines[0].length)
        assertEquals(10, p.lines[1].length)
        assertEquals(9, p.lines[2].length)
    }

    @Test fun classicLayoutReachesAlifMaksuraAndHamzaRegardlessOfHints() {
        val classic = ArabicLayoutStyle.Classic
        val onAlif = LetterFeedback.arabicHoldsFor('ا', 1, 5, false, arabicHints = true, style = classic)
        assertEquals("أ", onAlif.first())
        assertTrue("Classic must reach ء from ا when hints on", onAlif.contains("ء"))
        val onYa = LetterFeedback.arabicHoldsFor('ي', 1, 2, false, arabicHints = true, style = classic)
        assertEquals("ى", onYa.first())
        assertTrue("Classic must reach ئ from ي when hints on", onYa.contains("ئ"))
        assertTrue(LetterFeedback.arabicHoldsFor('ا', 1, 5, false, arabicHints = false, style = classic).contains("ء"))
        assertTrue(LetterFeedback.arabicHoldsFor('ي', 1, 2, false, arabicHints = false, style = classic).contains("ى"))
    }

    @Test fun disablingArabicKeyHintsFallsBackToAppleHolds() {
        val d = ArabicLayoutStyle.Default
        assertEquals(LetterFeedback.options('ا', "ar"), LetterFeedback.arabicHoldsFor('ا', 1, 5, false, false, d))
        assertEquals(LetterFeedback.options('و', "ar"), LetterFeedback.arabicHoldsFor('و', 2, 7, false, false, d))
        assertEquals(listOf("&", "ب"), LetterFeedback.arabicHoldsFor('ب', 1, 3, false, true, d))
        assertEquals(emptyList<String>(), LetterFeedback.arabicHoldsFor('ب', 1, 3, false, false, d))
    }

    @Test fun smartPunctuationAndLatinDigitsFollowLanguageAndDigitSettings() {
        // Arabic + Eastern Arabic digits (default): Arabic punctuation ، ؛ ؟ and Arabic digits/percent ٪.
        val arEastern = page(ArabicLayoutStyle.Default, latinDigits = false)
        assertTrue(arEastern.easternArabicDigits)
        assertEquals(KeyboardLetters.ARABIC_DIGITS, arEastern.digitSet)
        assertEquals(KeyboardLetters.ARABIC_PERCENT, arEastern.percentChar)
        assertEquals("،", arEastern.commaText)
        assertEquals("*\"':؛!؟", page(ArabicLayoutStyle.Default, symbols = true, latinDigits = false).lines[2])
        assertTrue(page(ArabicLayoutStyle.Default, symbols = true, more = true, latinDigits = false).lines[2].startsWith("٪"))
        assertEquals("٪", LetterFeedback.arabicHint('ز', 2, 3, false, ArabicLayoutStyle.Default, latinDigits = false))
        assertEquals(listOf("٪", "%", "ز"), LetterFeedback.arabicHoldsFor('ز', 2, 3, false, true, ArabicLayoutStyle.Default, latinDigits = false))
        assertEquals("٪", LetterFeedback.arabicPeriodHolds(arEastern.percentChar)[2][4])
        assertEquals(listOf("١", "٢", "٣", "٪"), KeyPads.rows(Pad.Symbols, arabic = true, easternArabicDigits = true)[0].map { it.label })
        assertEquals("،", KeyPads.rows(Pad.Symbols, arabic = true, easternArabicDigits = true)[3][1].label)

        // Arabic + Latin digits: digits 1234567890 and % ONLY; punctuation ، ؛ ؟ stays Arabic!
        val arLatin = page(ArabicLayoutStyle.Default, latinDigits = true)
        assertFalse(arLatin.easternArabicDigits)
        assertEquals("1234567890", arLatin.digitSet)
        assertEquals('%', arLatin.percentChar)
        assertEquals("،", arLatin.commaText)
        val numbersLatin = page(ArabicLayoutStyle.Default, symbols = true, latinDigits = true)
        assertEquals("1234567890", numbersLatin.lines[0])
        assertEquals("*\"':؛!؟", numbersLatin.lines[2]) // Arabic ؟ and ؛ stay!
        assertEquals("،", numbersLatin.commaText) // Arabic ، stays!
        val nowLatin = page(ArabicLayoutStyle.Default, symbols = true, more = true, latinDigits = true)
        assertTrue(nowLatin.lines[2].startsWith("%"))
        assertFalse(nowLatin.lines[2].contains('٪'))
        assertEquals("%", LetterFeedback.arabicHint('ز', 2, 3, false, ArabicLayoutStyle.Default, latinDigits = true))
        assertEquals(listOf("%", "٪", "ز"), LetterFeedback.arabicHoldsFor('ز', 2, 3, false, true, ArabicLayoutStyle.Default, latinDigits = true))
        assertEquals("%", LetterFeedback.arabicPeriodHolds(arLatin.percentChar)[2][4])
        assertEquals("1", LetterFeedback.arabicHint('ض', 0, 0, false, ArabicLayoutStyle.Default, latinDigits = true))
        assertEquals(listOf("1", "١", "ض"), LetterFeedback.arabicHoldsFor('ض', 0, 0, false, true, ArabicLayoutStyle.Default, latinDigits = true))
        assertEquals(listOf("1", "2", "3", "%"), KeyPads.rows(Pad.Symbols, arabic = true, easternArabicDigits = false)[0].map { it.label })
        assertEquals("،", KeyPads.rows(Pad.Symbols, arabic = true, easternArabicDigits = false)[3][1].label)

        // Symbol holds still allow crossing between عربية and لاتينية forms.
        assertEquals(listOf("٪", "‰", "℅"), LetterFeedback.symbolHolds('%', arabic = true, latinDigits = true))
        assertEquals(listOf("%", "‰"), LetterFeedback.symbolHolds('٪'))
        assertTrue(LetterFeedback.symbolHolds('1', arabic = true, latinDigits = true).contains("١"))
        assertTrue(LetterFeedback.symbolHolds('؟').contains("?"))
        assertTrue(LetterFeedback.symbolHolds('،').contains(","))
        assertTrue(LetterFeedback.symbolHolds('؛').contains(";"))

        // English always uses Latin digits and punctuation.
        val en = KeyboardPage(Spoken.English, symbols = true, more = false, shifted = false, locked = false, enter = EnterKey(null, 0))
        assertEquals("1234567890", en.lines[0])
        assertEquals(",", en.commaText)
    }

    @Test fun harakatHoldsAndStrippingProducePureDiacritics() {
        assertEquals(2, LetterFeedback.arabicHarakatHolds.size)
        assertEquals(5, LetterFeedback.arabicHarakatHolds[0].size)
        assertEquals(4, LetterFeedback.arabicHarakatHolds[1].size)
        assertEquals("\u064E", LetterFeedback.ARABIC_HARAKAT_TAP)
        for (row in LetterFeedback.arabicHarakatHolds) {
            for (item in row) {
                val stripped = LetterFeedback.stripDottedCircle(item)
                assertFalse("stripped mark must not contain dotted circle: $item", stripped.contains('\u25CC'))
                assertEquals(1, stripped.length)
            }
        }
        assertEquals("\u0640", LetterFeedback.stripDottedCircle("\u0640"))
        assertEquals("؟", LetterFeedback.arabicPeriodHolds()[0][LetterFeedback.ARABIC_PERIOD_DEFAULT])
    }
}
