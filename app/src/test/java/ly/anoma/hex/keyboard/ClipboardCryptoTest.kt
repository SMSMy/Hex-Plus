package ly.anoma.hex.keyboard

import java.security.SecureRandom
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipboardCryptoTest {
    private fun testCipher(): ClipboardCipher {
        val rawKey = ByteArray(32).also { SecureRandom().nextBytes(it) }
        return ClipboardCipher { SecretKeySpec(rawKey, "AES") }
    }

    @Test fun sealsWithHxc1HeaderAndOpensBackToPlaintext() {
        val cipher = testCipher()
        val plain = """{"seen":123,"items":[{"text":"سر","at":123,"pinned":false,"hidden":true}]}""".toByteArray(Charsets.UTF_8)
        val sealed = cipher.seal(plain)
        assertTrue(ClipboardCrypto.isEncrypted(sealed))
        assertFalse(String(sealed, Charsets.UTF_8).contains("items"))
        assertArrayEquals(plain, cipher.open(sealed))
        // Fresh IV on every seal produces distinct ciphertexts.
        val sealed2 = cipher.seal(plain)
        assertFalse(sealed.contentEquals(sealed2))
        assertArrayEquals(plain, cipher.open(sealed2))
    }

    @Test fun seamlesslyPassesThroughLegacyPlaintextJson() {
        val cipher = testCipher()
        val legacy = """{"seen":0,"items":[]}""".toByteArray(Charsets.UTF_8)
        assertFalse(ClipboardCrypto.isEncrypted(legacy))
        assertArrayEquals(legacy, cipher.open(legacy))
    }

    @Test fun freshCopiedAndOtpSkipHiddenItems() {
        val hiddenLatest = listOf(
            CopiedText("visible old", copiedAt = 100L, hidden = false),
            CopiedText("484291", copiedAt = 500L, hidden = true),
        )
        assertEquals("visible old", JustCopied.fresh(hiddenLatest, now = 600L, offered = 0L)?.text)
        assertNull(OtpCode.fresh(hiddenLatest, now = 600L, dismissed = 0L))

        val hiddenOtpOnly = listOf(CopiedText("482913", copiedAt = 500L, hidden = true))
        assertNull(JustCopied.fresh(hiddenOtpOnly, now = 600L, offered = 0L))
        assertNull(OtpCode.fresh(hiddenOtpOnly, now = 600L, dismissed = 0L))
    }

    @Test fun sealReturnsNullAndNeverFallsBackToPlaintextWhenKeystoreFails() {
        val previous = ClipboardCrypto.cipher
        try {
            ClipboardCrypto.cipher = ClipboardCipher { throw IllegalStateException("Keystore unavailable") }
            val plain = """{"items":[{"text":"secret"}]}""".toByteArray(Charsets.UTF_8)
            assertNull(ClipboardCrypto.seal(plain))
        } finally {
            ClipboardCrypto.cipher = previous
        }
    }
}
