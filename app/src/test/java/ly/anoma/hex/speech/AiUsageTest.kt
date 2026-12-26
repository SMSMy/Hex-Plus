package ly.anoma.hex.speech

import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class AiUsageTest {
    @Test fun sameMonthAccumulatesAndMonthChangeResets() {
        val initial = AiUsageStore.normalize(AiUsage("", 0, 0, 0), "2026-12")
        assertEquals(AiUsage("2026-12", 0, 0L, 0L), initial)

        val first = AiUsageStore.record(initial, "2026-12", 100, 50)
        assertEquals(AiUsage("2026-12", 1, 100, 50), first)

        val second = AiUsageStore.record(first, "2026-12", 200, 75)
        assertEquals(AiUsage("2026-12", 2, 300, 125), second)

        // Month rollover resets counters before adding the new request.
        val jan = AiUsageStore.record(second, "2027-01", 10, 20)
        assertEquals(AiUsage("2027-01", 1, 10, 20), jan)
        assertEquals(AiUsage("2027-01", 0, 0, 0), AiUsageStore.reset("2027-01"))
    }

    @Test fun negativeValuesAreClampedToZero() {
        val neg = AiUsageStore.record(AiUsage("2026-12", -5, -10, -20), "2026-12", -1, -2)
        assertEquals(AiUsage("2026-12", 1, 0, 0), neg)
    }

    @Test fun currentMonthUsesAsciiDigitsRegardlessOfLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-SA"))
            val month = AiUsageStore.currentMonth { LocalDate.of(2026, 12, 24) }
            assertEquals("2026-12", month)
        } finally {
            Locale.setDefault(previous)
        }
    }
}
