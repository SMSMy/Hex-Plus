package ly.anoma.hex.backup

import ly.anoma.hex.speech.WordReplacement
import ly.anoma.hex.speech.WordReplacements
import ly.anoma.hex.typing.ArabicLearnedStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HexBackupTest {
    private fun samplePayload() = BackupPayload(
        createdAt = "2026-12-26T03:00:00Z",
        appVersion = "0.3.7-plus",
        buildCode = 15,
        typing = mapOf(
            "keyColor" to "s:obsidian",
            "keyboardFont" to "s:plex",
            "quickBarKeys" to "s:[{\"label\":\"؟\",\"text\":\"؟ \"}]",
            "arabicHamzaFix" to "b:1",
            "autoSpacePunctuation" to "b:1",
            "quickPeriod" to "b:0",
            "enterTrimsTrailingSpace" to "b:1",
        ),
        speech = mapOf(
            "vocabularyTerms" to "s:Hex+\nأحمد",
            "wordReplacements" to "s:" + WordReplacements.encode(listOf(WordReplacement("heks", "Hex+"))),
        ),
        ai = mapOf("about" to "s:مطور أندرويد", "autoCheck" to "b:1"),
        arabicLearned = ArabicLearnedStore.Data(
            words = mapOf("مرحبا" to 5),
            bigrams = mapOf("السلام" to mapOf("عليكم" to 3)),
            displays = mapOf("مرحبا" to "مرحبا"),
        ),
    )

    @Test fun sealAndOpenRoundTripPreservesSettingsAndCounts() {
        val payload = samplePayload()
        val sealed = HexBackup.seal(payload, "StrongKey-1234", iterations = 2_000)
        assertEquals('H'.code.toByte(), sealed[0])
        assertEquals('X'.code.toByte(), sealed[1])
        assertEquals('B'.code.toByte(), sealed[2])
        assertEquals('1'.code.toByte(), sealed[3])
        val opened = HexBackup.open(sealed, "StrongKey-1234", iterations = 2_000)
        assertTrue(opened is BackupOpenResult.Success)
        val restored = (opened as BackupOpenResult.Success).payload
        assertEquals(payload, restored)
        val summary = restored.summary
        assertEquals(15, summary.buildCode)
        assertEquals(2, summary.vocabularyCount)
        assertEquals(1, summary.replacementsCount)
        assertEquals(1, summary.arabicWordsCount)
        assertEquals(1, summary.arabicBigramsCount)
    }

    @Test fun wrongPassphraseShortPassphraseAndCorruptedOrFutureFilesFailSafely() {
        val sealed = HexBackup.seal(samplePayload(), "CorrectPass-99", iterations = 1_500)
        assertEquals(BackupOpenResult.WrongPassphrase, HexBackup.open(sealed, "WrongPass-99", iterations = 1_500))
        assertEquals(BackupOpenResult.WrongPassphrase, HexBackup.open(sealed, "short", iterations = 1_500))

        val corrupt = sealed.copyOf().also { it[it.lastIndex] = (it[it.lastIndex].toInt() xor 0xFF).toByte() }
        assertEquals(BackupOpenResult.WrongPassphrase, HexBackup.open(corrupt, "CorrectPass-99", iterations = 1_500))

        val badMagic = sealed.copyOf().also { it[0] = 'Z'.code.toByte() }
        assertEquals(BackupOpenResult.InvalidFormat, HexBackup.open(badMagic, "CorrectPass-99", iterations = 1_500))

        val futureVer = sealed.copyOf().also { it[4] = 99 }
        assertEquals(BackupOpenResult.UnsupportedVersion, HexBackup.open(futureVer, "CorrectPass-99", iterations = 1_500))

        assertEquals(BackupOpenResult.TooLarge, HexBackup.open(ByteArray(HexBackup.MAX_FILE_BYTES + 1), "CorrectPass-99"))
    }

    @Test fun decodePayloadDropsSmuggledSecretsAndClipboardKeys() {
        val hostile = """
            {
              "format": "hex-plus-backup",
              "createdAt": "2026-12-26T00:00:00Z",
              "appVersion": "0.3.7-plus",
              "buildCode": 15,
              "typing": {
                "keyColor": "s:emerald",
                "apiKey": "s:sk-secret",
                "bankSwitchApps": "set:com.bank",
                "clipboardHistory": "b:1"
              },
              "speech": {
                "style": "s:polished",
                "clipboardRetention": "s:permanent",
                "customBaseUrl": "s:https://evil.example"
              },
              "ai": {
                "about": "s:hi",
                "apiKey": "s:sk-leak",
                "provider": "s:openai"
              }
            }
        """.trimIndent()
        val decoded = HexBackup.decodePayload(hostile)!!
        assertEquals(mapOf("keyColor" to "s:emerald"), decoded.typing)
        assertEquals(mapOf("style" to "s:polished"), decoded.speech)
        assertEquals(mapOf("about" to "s:hi"), decoded.ai)
        assertFalse(decoded.typing.containsKey("apiKey"))
        assertFalse(decoded.typing.containsKey("bankSwitchApps"))
        assertFalse(decoded.speech.containsKey("clipboardRetention"))
        assertFalse(decoded.ai.containsKey("apiKey"))
    }

    @Test fun generatedPassphraseIsStrongAndFilenameMatchesExtension() {
        val pass = HexBackup.generatePassphrase()
        assertEquals(19, pass.length) // XXXX-XXXX-XXXX-XXXX
        assertTrue(pass.all { it.isUpperCase() || it.isDigit() || it == '-' })
        assertTrue(HexBackup.suggestedFileName().endsWith(".hexbackup"))
        assertEquals("1970-01-01T00:00:00Z", HexBackup.formatIsoUtc(0L))
    }
}
