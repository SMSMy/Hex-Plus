package ly.anoma.hex.updates

import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HexArUpdatesChannelTest {
    private val channel = "https://raw.githubusercontent.com/SMSMy/Hex-Plus/main/latest.json"
    private val validUrl = "https://github.com/SMSMy/Hex-Plus/releases/download/v0.3.0-plus/Hex-Plus-0.3.0-plus.apk"
    private val validSha = "a".repeat(64)

    private fun json(
        url: String = validUrl,
        sha: String = validSha,
        size: Long = 76_000_000L,
        code: Long = 9L,
        minSdk: Int = 31,
    ): String = """
        {
          "versionCode": $code,
          "versionName": "0.3.1-plus",
          "version": "0.3.1-plus",
          "minSdk": $minSdk,
          "published": "2026-12-24T21:00:00Z",
          "notes": ["Arabic predictive improvements", "In-app updater"],
          "apk": {
            "url": "$url",
            "size": $size,
            "sha256": "$sha"
          }
        }
    """.trimIndent()

    @Test fun parsesValidHexPlusReleaseAndRoundTripsJson() {
        val parsed = Release.parse(json(), channel)
        assertNotNull(parsed)
        parsed!!
        assertEquals(9L, parsed.code)
        assertEquals("0.3.1-plus", parsed.name)
        assertEquals("0.3.1-plus", parsed.version)
        assertEquals(validUrl, parsed.url)
        assertEquals(76_000_000L, parsed.size)
        assertEquals(validSha, parsed.sha256)
        assertEquals(2, parsed.notes.size)
        assertTrue(isAllowedReleaseUrl(parsed.url, channel))

        val roundTrip = Release.parse(parsed.json(), channel)
        assertNotNull(roundTrip)
        assertEquals(parsed.code, roundTrip!!.code)
        assertEquals(parsed.url, roundTrip.url)
        assertEquals(parsed.sha256, roundTrip.sha256)
    }

    @Test fun rejectsWrongRepoHttpQueryAndInvalidFields() {
        assertNull(Release.parse(json(url = "https://github.com/other/Hex-Plus/releases/download/v0.3.1-plus/Hex-Plus.apk"), channel))
        assertNull(Release.parse(json(url = "http://github.com/SMSMy/Hex-Plus/releases/download/v0.3.1-plus/Hex-Plus.apk"), channel))
        assertNull(Release.parse(json(url = "$validUrl?token=abc"), channel))
        assertNull(Release.parse(json(sha = "not-sha256"), channel))
        assertNull(Release.parse(json(size = 0L), channel))
        assertNull(Release.parse(json(code = 0L), channel))
        assertFalse(isAllowedReleaseUrl("https://github.com/SMSMy/other/releases/download/v1/a.apk", channel))
    }

    @Test fun verifiesCachedApkSha256AndSize() {
        val dir = Files.createTempDirectory("hexplus-updater-test").toFile()
        try {
            val apk = File(dir, "Hex-Plus-0.3.0-plus.apk")
            val bytes = "signed-apk-bytes".toByteArray()
            apk.writeBytes(bytes)
            val hex = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            val release = Release(8L, "0.3.0-plus", "0.3.0-plus", validUrl, bytes.size.toLong(), hex, 31, "2026-12-24", emptyList())
            assertTrue(Channel.hasVerifiedApk(apk, release))

            // A single changed byte must fail verification.
            apk.writeBytes("signed-apk-bytez".toByteArray())
            assertFalse(Channel.hasVerifiedApk(apk, release))
        } finally {
            dir.deleteRecursively()
        }
    }
}
