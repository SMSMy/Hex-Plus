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

    @Test fun detectsSecretsCardsJwtsKeysAndIbanLocally() {
        assertTrue(SmartPaste.luhnValid("4532015112830366"))
        assertTrue(SmartPaste.luhnValid("4532 0151 1283 0366"))
        assertFalse(SmartPaste.luhnValid("4532015112830367"))
        assertFalse(SmartPaste.luhnValid("1234"))

        assertEquals(SecretKind.ApiKey, SmartPaste.detectSecret("sk-proj-1234567890abcdefghij"))
        assertEquals(SecretKind.ApiKey, SmartPaste.detectSecret("ghp_1234567890abcdefghijklmn"))
        assertEquals(SecretKind.ApiKey, SmartPaste.detectSecret("github_pat_11ABCDEFGH_1234567890abcdefghij"))
        assertEquals(SecretKind.ApiKey, SmartPaste.detectSecret("AKIAIOSFODNN7EXAMPLE"))
        assertEquals(SecretKind.ApiKey, SmartPaste.detectSecret("xoxb-1234567890-abcdefghij"))
        assertEquals(SecretKind.Jwt, SmartPaste.detectSecret("eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3OCJ9.SflKxwRJSMeKKF2QT4fwpMeJf36POk6y"))
        assertEquals(SecretKind.PaymentCard, SmartPaste.detectSecret("4532 0151 1283 0366"))
        assertEquals(SecretKind.Iban, SmartPaste.detectSecret("SA03 8000 0000 6080 1016 7519"))
        assertNull(SmartPaste.detectSecret("Hello world plain message"))
        assertNull(SmartPaste.detectSecret("4532 0151 1283 0367"))

        assertTrue(SmartPaste.isSecretToken("ghp_1234567890abcdefghijklmn"))
        assertFalse(SmartPaste.isSecretToken("4532 0151 1283 0366"))
        assertTrue(SmartPaste.isFinancialNumber("4532 0151 1283 0366"))
        assertTrue(SmartPaste.isFinancialNumber("SA03 8000 0000 6080 1016 7519"))
        assertFalse(SmartPaste.isFinancialNumber("ghp_1234567890abcdefghijklmn"))
    }

    @Test fun clipboardTypeFilterRespectsHiddenItems() {
        val items = listOf(
            CopiedText("https://hex.example.com/path?utm_source=x", 100, hidden = false),
            CopiedText("https://hidden.example.com", 110, hidden = true),
            CopiedText("+966501234567", 120, hidden = false),
            CopiedText("4532015112830366", 130, hidden = true),
            CopiedText("Regular note", 140, hidden = false),
            CopiedText("hidden text", 150, hidden = true),
            CopiedText("[image]", 160, imagePath = "clip_160.png", mimeType = "image/png", hidden = false),
            CopiedText("[secret image]", 170, imagePath = "clip_170.png", mimeType = "image/png", hidden = true),
        )
        assertEquals(8, ClipboardRules.filterByType(items, ClipboardFilter.All).size)
        assertEquals(listOf("https://hex.example.com/path?utm_source=x"), ClipboardRules.filterByType(items, ClipboardFilter.Links).map { it.text })
        assertEquals(listOf("+966501234567"), ClipboardRules.filterByType(items, ClipboardFilter.Numbers).map { it.text })
        assertEquals(listOf("Regular note"), ClipboardRules.filterByType(items, ClipboardFilter.Text).map { it.text })
        assertEquals(listOf("clip_160.png"), ClipboardRules.filterByType(items, ClipboardFilter.Images).map { it.imagePath })
    }
}
