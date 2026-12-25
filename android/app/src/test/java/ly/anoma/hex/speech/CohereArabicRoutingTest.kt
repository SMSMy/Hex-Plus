package ly.anoma.hex.speech

import java.io.ByteArrayInputStream
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CohereArabicRoutingTest {
    private fun options(
        spoken: DictationLanguage = DictationLanguage.Arabic,
        translate: Boolean = false,
        fastEnglish: Boolean = false,
        candidates: List<DictationLanguage> = emptyList(),
    ) = SpeechOptions(
        style = Style.Polished,
        spoken = spoken,
        clean = true,
        translate = translate,
        fastEnglish = fastEnglish,
        candidates = candidates,
    )

    @Test fun engineForRoutesPrimaryDictationToCohereAndKeepTranslateOnStandard() {
        assertEquals(Engine.Cohere, engineFor(options(spoken = DictationLanguage.Arabic)))
        assertEquals(Engine.Cohere, engineFor(options(spoken = DictationLanguage.English)))
        assertEquals(
            Engine.Cohere,
            engineFor(options(spoken = DictationLanguage.Arabic, candidates = listOf(DictationLanguage.Arabic, DictationLanguage.English))),
        )
        assertEquals(Engine.Standard, engineFor(options(spoken = DictationLanguage.Arabic, translate = true)))
        assertEquals(Engine.Standard, engineFor(options(spoken = DictationLanguage.English, translate = true)))
        // Faster English dictation (Labs) takes single-candidate English when explicitly turned on.
        assertEquals(Engine.English, engineFor(options(spoken = DictationLanguage.English, fastEnglish = true)))
        assertEquals(Engine.Cohere, engineFor(options(spoken = DictationLanguage.Arabic, fastEnglish = true)))
    }

    @Test fun parseCohereOutputSplitsDetectedLanguageAndKeepsMultilineText() {
        assertEquals(DictationLanguage.Arabic to "السلام عليكم", parseCohereOutput("ar\nالسلام عليكم"))
        assertEquals(DictationLanguage.English to "Hello world", parseCohereOutput("en\nHello world"))
        assertEquals(DictationLanguage.Arabic to "سطر أول\nسطر ثان", parseCohereOutput("ar\nسطر أول\nسطر ثان"))
        assertEquals(null to "بدون سطر أول", parseCohereOutput("بدون سطر أول"))
        assertEquals(null to "", parseCohereOutput("unknown\n"))
    }

    @Test fun transcribeCohereRunsAndFallsBackCleanlyAndPropagatesDetectedChoice() {
        val pcm = ShortArray(16_000)
        val ok = transcribe(
            Engine.Cohere, pcm, pcm.size, abandoned = { false },
            english = { _, _ -> error("English Parakeet engine must not run unless enabled") },
            standard = { _, _ -> error("Whisper must not run when Cohere succeeds") },
            cohere = { _, _ -> EnglishResult.Text("مرحبا", DictationLanguage.Arabic) },
            candidates = listOf(DictationLanguage.Arabic, DictationLanguage.English),
        )
        assertEquals("مرحبا", ok.text)
        assertEquals(RanOn.Cohere, ok.ran)
        assertEquals(DictationLanguage.Arabic, ok.choice?.language)

        for ((unready, expectedRan) in listOf(
            Unready.NoFile to RanOn.NoFile,
            Unready.LowMemory to RanOn.LowMemory,
            Unready.LoadFailed to RanOn.LoadFailed,
        )) {
            val fallback = transcribe(
                Engine.Cohere, pcm, pcm.size, abandoned = { false },
                english = { _, _ -> error("unused") },
                standard = { _, _ -> "whisper fallback" },
                cohere = { _, _ -> EnglishResult.Unavailable(unready) },
            )
            assertEquals(Decoded("whisper fallback", expectedRan), fallback)
        }

        val failedFallback = transcribe(
            Engine.Cohere, pcm, pcm.size, abandoned = { false },
            english = { _, _ -> error("unused") },
            standard = { _, _ -> "whisper after failure" },
            cohere = { _, _ -> EnglishResult.Failed },
        )
        assertEquals(Decoded("whisper after failure", RanOn.FasterFailed), failedFallback)

        val abandonedResult = transcribe(
            Engine.Cohere, pcm, pcm.size, abandoned = { true },
            english = { _, _ -> error("unused") },
            standard = { _, _ -> error("Abandoned dictation must not fall back to Whisper") },
            cohere = { _, _ -> EnglishResult.Failed },
        )
        assertEquals(Decoded(null, RanOn.Cohere), abandonedResult)
    }

    @Test fun streamingDisabledForPrimaryCohereEvenWhenPipelineFlagIsTrue() {
        assertFalse(canStreamDictation(options(spoken = DictationLanguage.Arabic), queueEmpty = true, enabled = true))
        assertFalse(canStreamDictation(options(spoken = DictationLanguage.English), queueEmpty = true, enabled = true))
    }

    @Test fun cohereModelStoreMetadataAndVerifiedImport() {
        val store = ModelStore.cohere
        assertEquals(528, store.megabytes)
        assertTrue(store.fileName.endsWith(".gguf"))
        assertTrue(store.wifiFirst)

        val dir = Files.createTempDirectory("cohere-import").toFile()
        try {
            // Mismatched short stream must fail and leave neither .part nor final model file.
            val mine = store.begin()
            val ok = store.importStreamIn(dir, ByteArrayInputStream(ByteArray(100) { 1 }), mine)
            assertFalse(ok)
            assertEquals(0, dir.listFiles()?.size ?: 0)
            assertNull(store.installedIn(dir))
            // Reset global download state on this singleton store so later tests see clean state.
            store.deleteIn(dir)
        } finally {
            dir.deleteRecursively()
        }
    }
}
