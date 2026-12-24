package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoCheckRulesTest {
    @Test fun extractEndLinePreservesLeadingAndTrailingSpacesAndHandlesMultiLine() {
        val simple = AutoCheckRules.extractEndLine("  hello wrld  ", null)
        assertNotNull(simple)
        assertEquals("  hello wrld  ", simple!!.raw)
        assertEquals("  ", simple.leading)
        assertEquals("hello wrld", simple.core)
        assertEquals("  ", simple.trailing)

        val lf = AutoCheckRules.extractEndLine("first line\n  second line ", '\n')
        assertNotNull(lf)
        assertEquals("  second line ", lf!!.raw)
        assertEquals("  ", lf.leading)
        assertEquals("second line", lf.core)
        assertEquals(" ", lf.trailing)

        val crlf = AutoCheckRules.extractEndLine("first\r\nthird\tline", '\r')
        assertNotNull(crlf)
        assertEquals("third\tline", crlf!!.raw)
        assertEquals("", crlf.leading)
        assertEquals("third\tline", crlf.core)
        assertEquals("", crlf.trailing)
    }

    @Test fun extractEndLineRejectsMidLineWhitespaceOnlyAndOverlong() {
        assertNull(AutoCheckRules.extractEndLine("hello", 'x'))
        assertNull(AutoCheckRules.extractEndLine("hello", ' '))
        assertNull(AutoCheckRules.extractEndLine("", null))
        assertNull(AutoCheckRules.extractEndLine("   \t  ", null))
        assertNull(AutoCheckRules.extractEndLine("word ".repeat(161), null))
        assertNull(AutoCheckRules.extractEndLine("a".repeat(801), null))
    }

    @Test fun shouldCheckEnforcesLengthWordsQuranCooldownAndDedupe() {
        val core = "This is a smple sentence"
        assertFalse(AutoCheckRules.shouldCheck("Too short", null, null, null, 100L))
        assertFalse(AutoCheckRules.shouldCheck("123456789012 3456 7890", null, null, null, 100L))
        assertFalse(AutoCheckRules.shouldCheck("two longwords", null, null, null, 100L))
        assertFalse(AutoCheckRules.shouldCheck("supercalifragilistic", null, null, null, 100L))
        assertFalse(AutoCheckRules.shouldCheck("﴿بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ﴾", null, null, null, 100L))
        assertFalse(AutoCheckRules.shouldCheck("قِيلَ هَٰذَا ۖ لَكُمْ فِي الدُّنْيَا", null, null, null, 100L))
        assertTrue(AutoCheckRules.shouldCheck(core, null, null, null, 100L))
        assertTrue(AutoCheckRules.shouldCheck("هذه جمله عربيه فيها اخطا", null, null, null, 100L))

        assertFalse(AutoCheckRules.shouldCheck(core, core, null, null, 100L))
        assertFalse(AutoCheckRules.shouldCheck(core, null, core, null, 100L))

        // Cooldown: even with negative values (System.nanoTime()-like), first check passes when lastCheckAt is null.
        val now = -500_000L
        assertTrue(AutoCheckRules.shouldCheck(core, null, null, null, now))
        assertFalse(AutoCheckRules.shouldCheck(core, "other core text", null, now - 5_000L, now))
        assertTrue(AutoCheckRules.shouldCheck(core, "other core text", null, now - 10_000L, now))
    }

    @Test fun isMeaningfulChangeDetectsRealFixesOnly() {
        assertFalse(AutoCheckRules.isMeaningfulChange("hello wrld check", "   "))
        assertFalse(AutoCheckRules.isMeaningfulChange("hello wrld check", "hello wrld check"))
        assertFalse(AutoCheckRules.isMeaningfulChange("hello wrld check", "  hello wrld check  "))
        assertFalse(AutoCheckRules.isMeaningfulChange("hello wrld check", "hello\u200B wrld\uFEFF check"))
        // NFC vs decomposed form compares equal.
        assertFalse(AutoCheckRules.isMeaningfulChange("caf\u00E9 open now", "cafe\u0301 open now"))
        assertFalse(AutoCheckRules.isMeaningfulChange("hello wrld check", "hello world\ncheck"))
        assertTrue(AutoCheckRules.isMeaningfulChange("hello wrld check", "hello world check"))
        assertTrue(AutoCheckRules.isMeaningfulChange("هذه جمله عربيه", "هذه جملة عربية."))
    }

    @Test fun matchesAtEndAndReplacementKeepBoundariesExact() {
        assertTrue(AutoCheckRules.matchesAtEnd("hello wrld", null, "hello wrld"))
        assertTrue(AutoCheckRules.matchesAtEnd("\nhello wrld", '\n', "hello wrld"))
        assertTrue(AutoCheckRules.matchesAtEnd("\rhello wrld", '\r', "hello wrld"))
        assertFalse(AutoCheckRules.matchesAtEnd("xhello wrld", null, "hello wrld"))
        assertFalse(AutoCheckRules.matchesAtEnd("\n\nhello wrld", '\n', "hello wrld"))
        assertFalse(AutoCheckRules.matchesAtEnd("hello wrld", ' ', "hello wrld"))
        assertFalse(AutoCheckRules.matchesAtEnd(null, null, "hello wrld"))

        val slice = LineSlice(raw = "  hello wrld  ", leading = "  ", core = "hello wrld", trailing = "  ")
        assertEquals("  hello world  ", AutoCheckRules.replacement(slice, " hello world "))
    }
}
