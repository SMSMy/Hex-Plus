package ly.anoma.hex.keyboard

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** AES-256-GCM cipher wrapper with injectable key provider so JVM tests never touch AndroidKeyStore. */
internal class ClipboardCipher(private val keyProvider: () -> SecretKey) {
    private val random = SecureRandom()

    fun seal(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, keyProvider())
        val iv = cipher.iv
        val ct = cipher.doFinal(plain)
        return HEADER + iv + ct
    }

    /** Returns decrypted plaintext if [data] starts with [HXC1], or returns [data] untouched for legacy plaintext JSON. */
    fun open(data: ByteArray): ByteArray {
        if (!ClipboardCrypto.isEncrypted(data)) return data
        require(data.size > HEADER.size + IV_SIZE) { "Truncated encrypted clipboard payload" }
        val iv = data.copyOfRange(HEADER.size, HEADER.size + IV_SIZE)
        val ct = data.copyOfRange(HEADER.size + IV_SIZE, data.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, keyProvider(), GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(ct)
    }

    companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
        const val TAG_BITS = 128
        val HEADER = byteArrayOf('H'.code.toByte(), 'X'.code.toByte(), 'C'.code.toByte(), '1'.code.toByte())
    }
}

/** Clipboard history AES-256-GCM encryption using AndroidKeyStore (never called in JVM tests via injectable [cipher]). */
internal object ClipboardCrypto {
    private const val KEYSTORE = "AndroidKeyStore"
    private const val ALIAS = "hex_plus_clipboard_key"

    fun isEncrypted(data: ByteArray): Boolean {
        if (data.size < ClipboardCipher.HEADER.size) return false
        for (i in ClipboardCipher.HEADER.indices) {
            if (data[i] != ClipboardCipher.HEADER[i]) return false
        }
        return true
    }

    private fun androidKeystoreKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    @Volatile
    var cipher: ClipboardCipher = ClipboardCipher(::androidKeystoreKey)

    /** Encrypts [plain] with [HXC1] AES-256-GCM, or returns null if Keystore fails (never falls back to plaintext). */
    fun seal(plain: ByteArray): ByteArray? = runCatching { cipher.seal(plain) }.getOrNull()

    /** Opens [HXC1] payloads; legacy plaintext JSON passes through unchanged. */
    fun open(data: ByteArray): ByteArray = if (!isEncrypted(data)) data else cipher.open(data)
}
