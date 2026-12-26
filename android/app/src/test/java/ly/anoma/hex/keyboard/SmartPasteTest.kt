package ly.anoma.hex.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartPasteTest {
    @Test fun stripsTrackingParametersAndPreservesRealParamsAndFragment() {
        val dirty = "https://example.com/article?id=42&utm_source=twitter&fbclid=abc&gclid=xyz&lang=ar#top"
        val clean = SmartPaste.stripTrackingParams(dirty)
        assertEquals("https://example.com/article?id=42&lang=ar#top", clean)

        val onlyTracking = "https://example.com/page?utm_medium=email&si=123&igsh=abc"
        assertEquals("https://example.com/page", SmartPaste.stripTrackingParams(onlyTracking))

        assertNull(SmartPaste.stripTrackingParams("https://example.com/page?id=42"))
        assertNull(SmartPaste.stripTrackingParams("just plain text"))
    }

    @Test fun validatesIbanMod97AndNormalizesPhone() {
        // Valid standard IBANs
        assertTrue(SmartPaste.validateIban("GB82 WEST 1234 5698 7654 32"))
        assertTrue(SmartPaste.validateIban("SA03 8000 0000 6080 1016 7519"))
        assertEquals("GB82WEST12345698765432", SmartPaste.normalizeIban("GB82 WEST 1234 5698 7654 32"))
        assertFalse(SmartPaste.validateIban("GB82 WEST 1234 5698 7654 33"))
        assertFalse(SmartPaste.validateIban("12345"))

        assertEquals("+966501234567", SmartPaste.normalizePhone("+966 50 123 4567"))
        assertEquals("0501234567", SmartPaste.normalizePhone("050-123-4567"))
        assertNull(SmartPaste.normalizePhone("12"))
        assertNull(SmartPaste.normalizePhone("abc12345"))
    }

    @Test fun classifiesContentTypesAndSmartTransform() {
        assertEquals(ClipContentType.Url, SmartPaste.classify("https://example.com/a?utm_source=x"))
        assertEquals(ClipContentType.Email, SmartPaste.classify("user@example.com"))
        assertEquals(ClipContentType.Iban, SmartPaste.classify("SA0380000000608010167519"))
        assertEquals(ClipContentType.Phone, SmartPaste.classify("+966501234567"))
        assertEquals(ClipContentType.Otp, SmartPaste.classify("482913"))
        assertEquals(ClipContentType.Text, SmartPaste.classify("Hello world"))

        assertEquals("https://example.com/?a=1", SmartPaste.smartTransform("https://example.com/?a=1&utm_campaign=z", cleanLinks = true))
        assertEquals("https://example.com/?a=1&utm_campaign=z", SmartPaste.smartTransform("https://example.com/?a=1&utm_campaign=z", cleanLinks = false))
    }

    @Test fun formatsValidIbanInFourCharacterGroupsAndRejectsInvalid() {
        assertEquals("GB82 WEST 1234 5698 7654 32", SmartPaste.formatIban("GB82WEST12345698765432"))
        assertEquals("SA03 8000 0000 6080 1016 7519", SmartPaste.formatIban("SA03 8000 0000 6080 1016 7519"))
        assertNull(SmartPaste.formatIban("GB82 WEST 1234 5698 7654 33"))
        assertNull(SmartPaste.formatIban("not an iban"))
    }
}
