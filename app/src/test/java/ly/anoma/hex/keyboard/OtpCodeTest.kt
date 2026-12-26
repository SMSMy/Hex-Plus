package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OtpCodeTest {
    @Test fun normalizesArabicAndPersianDigits() {
        assertEquals("0123456789", OtpCode.normalizeDigits("٠١٢٣٤٥٦٧٨٩"))
        assertEquals("0123456789", OtpCode.normalizeDigits("۰۱۲۳۴۵۶۷۸۹"))
        assertEquals("رمز 482913", OtpCode.normalizeDigits("رمز ٤٨٢٩١٣"))
    }

    @Test fun extractsOtpWithArabicAndEnglishKeywordsAndBareCodes() {
        assertEquals("482913", OtpCode.find("رمز التحقق: ٤٨٢٩١٣"))
        assertEquals("482913", OtpCode.find("كود الدخول الخاص بك هو 482913."))
        assertEquals("482913", OtpCode.find("Your verification code is 482913."))
        assertEquals("482913", OtpCode.find("G-482913 is your Google verification code."))
        assertEquals("482913", OtpCode.find("482913 is your WhatsApp code"))
        assertEquals("482913", OtpCode.find("رمز التحقق: 482913. صالح لمدة 10 دقائق"))
        assertEquals("123456", OtpCode.find("Your OTP is 123-456"))
        assertEquals("123456", OtpCode.find("رمز التحقق: 123 456"))
        assertEquals("123456", OtpCode.find("123456"))
        assertEquals("123456", OtpCode.find("123-456"))
        assertEquals("123456", OtpCode.find("123 456"))
        assertEquals("12345678", OtpCode.find("12345678"))
    }

    @Test fun extractsOtpFromRealisticArabicSmsWithAmountAndExtraNumbers() {
        assertEquals("482913", OtpCode.find("مبلغ 500 ريال. رمز التحقق: 482913 صالح لـ 10 دقائق"))
        assertEquals("482913", OtpCode.find("لا تشارك هذا الرمز مع أحد. رمز التحقق 482913"))
    }

    @Test fun rejectsYearsDatesPhonesCardsAndPlainText() {
        assertNull(OtpCode.find(""))
        assertNull(OtpCode.find("   "))
        assertNull(OtpCode.find("2026"))
        assertNull(OtpCode.find("1999"))
        assertNull(OtpCode.find("2026-12-24"))
        assertNull(OtpCode.find("24/12/2026"))
        assertNull(OtpCode.find("2026-12"))
        assertNull(OtpCode.find("12-2026"))
        assertNull(OtpCode.find("+966501234567"))
        assertNull(OtpCode.find("0501234567"))
        assertNull(OtpCode.find("4111 1111 1111 1111"))
        assertNull(OtpCode.find("4111-1111-1111-1111"))
        assertNull(OtpCode.find("123")) // < 4 digits
        assertNull(OtpCode.find("123456789")) // > 8 digits
        assertNull(OtpCode.find("Hello, let us meet tomorrow at 5"))
        assertNull(OtpCode.find("Your verification code is 2026"))
        assertNull(OtpCode.find("Your code expires on 2026-12-24"))
        assertNull(OtpCode.find("Your code was sent to +966501234567"))
        assertNull(OtpCode.find("Visit https://example.com/code/482913 for your verification code"))
    }

    @Test fun freshPrefersNewestCopyOverOlderPinnedAndRespectsTtlAndDismiss() {
        val now = 1_000_000L
        val pinnedOld = CopiedText("رمز التحقق: 111111", copiedAt = now - 10_000L, pinned = true)
        val freshNew = CopiedText("رمز التحقق: 222222", copiedAt = now - 5_000L, pinned = false)
        assertEquals(FreshOtp("222222", now - 5_000L), OtpCode.fresh(listOf(pinnedOld, freshNew), now, dismissed = 0L))

        // A newer non-OTP copy suppresses an older pinned OTP.
        val newerChat = CopiedText("see you later", copiedAt = now - 1_000L, pinned = false)
        assertNull(OtpCode.fresh(listOf(pinnedOld, newerChat), now, dismissed = 0L))

        // TTL boundary: strictly < 5 minutes and not future-dated (clock set back).
        assertEquals("333333", OtpCode.find("333333"))
        val almostExpired = listOf(CopiedText("333333", copiedAt = now - OtpCode.TTL_MS + 1))
        assertEquals(FreshOtp("333333", now - OtpCode.TTL_MS + 1), OtpCode.fresh(almostExpired, now, dismissed = 0L))
        val expired = listOf(CopiedText("333333", copiedAt = now - OtpCode.TTL_MS))
        assertNull(OtpCode.fresh(expired, now, dismissed = 0L))
        val future = listOf(CopiedText("333333", copiedAt = now + 1))
        assertNull(OtpCode.fresh(future, now, dismissed = 0L))

        // Dismiss hides the copy until a newer one arrives.
        assertNull(OtpCode.fresh(listOf(freshNew), now, dismissed = freshNew.copiedAt))
        val newerOtp = CopiedText("رمز التحقق: 333333", copiedAt = now - 1_000L)
        assertEquals(FreshOtp("333333", now - 1_000L),
            OtpCode.fresh(listOf(newerOtp, freshNew), now, dismissed = freshNew.copiedAt))
    }

    @Test fun offerShortCircuitsWhenDisabledBusyOrSecure() {
        val fresh = FreshOtp("482913", 100L)
        assertEquals(fresh, OtpCode.offer(enabled = true, history = true, busy = false, secure = { false }, fresh = { fresh }))
        assertNull(OtpCode.offer(enabled = false, history = true, busy = false, secure = { false }, fresh = { fresh }))
        assertNull(OtpCode.offer(enabled = true, history = false, busy = false, secure = { false }, fresh = { fresh }))
        assertNull(OtpCode.offer(enabled = true, history = true, busy = true, secure = { false }, fresh = { fresh }))
        assertNull(OtpCode.offer(enabled = true, history = true, busy = false, secure = { true }, fresh = { fresh }))

        var reads = 0
        OtpCode.offer(false, true, false, { reads++; false }, { reads++; fresh })
        OtpCode.offer(true, false, false, { reads++; false }, { reads++; fresh })
        OtpCode.offer(true, true, true, { reads++; false }, { reads++; fresh })
        assertEquals(0, reads)
        OtpCode.offer(true, true, false, { reads++; true }, { reads++; fresh })
        assertEquals(1, reads)
        assertTrue(OtpCode.isFresh(1000L, 1000L))
        assertFalse(OtpCode.isFresh(1000L, 1000L + OtpCode.TTL_MS))
    }
}
