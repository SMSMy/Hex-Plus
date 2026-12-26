package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InlineCalculatorTest {
    @Test fun evaluatesBasicArithmeticAndOperatorPrecedence() {
        assertEquals("14", InlineCalculator.evaluate("2+3*4")?.result)
        assertEquals("20", InlineCalculator.evaluate("(2+3)*4")?.result)
        assertEquals("5", InlineCalculator.evaluate("10/2")?.result)
        assertEquals("10", InlineCalculator.evaluate("12 - 2")?.result)
        assertEquals("0.75", InlineCalculator.evaluate("3 ÷ 4")?.result)
        assertEquals("8", InlineCalculator.evaluate("2 × 4")?.result)
    }

    @Test fun supportsEasternArabicDigitsAndPreservesFormat() {
        val offer = InlineCalculator.evaluate("٢+٣×٤")
        assertNotNull(offer)
        assertEquals("١٤", offer!!.result)
    }

    @Test fun handlesDecimalsUnaryMinusAndPercent() {
        assertEquals("3.5", InlineCalculator.evaluate("1.5+2")?.result)
        assertEquals("-5", InlineCalculator.evaluate("-2-3")?.result)
        assertEquals("-10", InlineCalculator.evaluate("-(2+3)*2")?.result)
        assertEquals("0.25", InlineCalculator.evaluate("50%*0.5")?.result)
        assertEquals("1.05", InlineCalculator.evaluate("1+5%")?.result)
    }

    @Test fun extractsTrailingExpressionAfterTextAndWithEquals() {
        val afterText = InlineCalculator.evaluateLine("السعر 25+17")
        assertNotNull(afterText)
        assertEquals("25+17", afterText!!.expression)
        assertEquals("42", afterText.result)
        assertFalse(afterText.hasEquals)

        val withEquals = InlineCalculator.evaluateLine("25+17=")
        assertNotNull(withEquals)
        assertEquals("25+17", withEquals!!.expression)
        assertEquals("42", withEquals.result)
        assertTrue(withEquals.hasEquals)

        assertNull(InlineCalculator.evaluateLine("السعر 25+17 "))
        assertNull(InlineCalculator.evaluateLine("v2+3"))
        assertNull(InlineCalculator.evaluateLine("hello+world"))
    }

    @Test fun rejectsDatesDivByZeroPlainNumbersAndGarbage() {
        assertNull(InlineCalculator.evaluate("12345"))
        assertNull(InlineCalculator.evaluate("2026-12-26"))
        assertNull(InlineCalculator.evaluate("5/0"))
        assertNull(InlineCalculator.evaluate("2+"))
        assertNull(InlineCalculator.evaluate("hello+world"))
        assertNull(InlineCalculator.evaluate(""))
        assertFalse(InlineCalculator.evaluate("abc") != null)
    }
}
