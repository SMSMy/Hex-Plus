package ly.anoma.hex.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TinyAsrRoutingTest {
    private fun options(
        spoken: DictationLanguage = DictationLanguage.Arabic,
        translate: Boolean = false,
        fastEnglish: Boolean = false,
        candidates: List<DictationLanguage> = emptyList(),
        engine: SpeechEngine = SpeechEngine.Cohere,
    ) = SpeechOptions(
        style = Style.Polished,
        spoken = spoken,
        clean = true,
        translate = translate,
        fastEnglish = fastEnglish,
        candidates = candidates,
        engine = engine,
    )

    @Test fun speechEnginePreferenceRoundTripsAndDefaultsToCohere() {
        assertEquals(SpeechEngine.Cohere, SpeechEngine.of(null))
        assertEquals(SpeechEngine.Cohere, SpeechEngine.of(""))
        assertEquals(SpeechEngine.Cohere, SpeechEngine.of("unknown"))
        for (e in SpeechEngine.entries) assertEquals(e, SpeechEngine.of(e.key))
    }

    @Test fun engineForRespectsSpeechEngineAndKeepsTranslateOnWhisper() {
        assertEquals(Engine.TinyAsr, engineFor(options(engine = SpeechEngine.TinyAsr)))
        assertEquals(Engine.Standard, engineFor(options(engine = SpeechEngine.Whisper)))
        assertEquals(Engine.Cohere, engineFor(options(engine = SpeechEngine.Cohere)))
        // Translation always uses Whisper Standard.
        assertEquals(Engine.Standard, engineFor(options(engine = SpeechEngine.TinyAsr, translate = true)))
        assertEquals(Engine.Standard, engineFor(options(engine = SpeechEngine.Cohere, translate = true)))
        // Faster English (Labs) still overrides single-candidate English when enabled.
        assertEquals(Engine.English, engineFor(options(spoken = DictationLanguage.English, fastEnglish = true, engine = SpeechEngine.TinyAsr)))
    }

    @Test fun resolveTinyAsrLanguageEnforcesSingleLanguageAndArabicDefault() {
        val both = listOf(DictationLanguage.Arabic, DictationLanguage.English)

        // Explicit single language needs its matching model; never decodes Arabic with English model.
        assertEquals(DictationLanguage.Arabic, resolveTinyAsrLanguage(DictationLanguage.Arabic, emptyList(), arReady = true, enReady = false, detected = null))
        assertEquals(DictationLanguage.English, resolveTinyAsrLanguage(DictationLanguage.English, emptyList(), arReady = true, enReady = true, detected = null))
        assertNull(resolveTinyAsrLanguage(DictationLanguage.Arabic, emptyList(), arReady = false, enReady = true, detected = null))
        assertNull(resolveTinyAsrLanguage(DictationLanguage.English, emptyList(), arReady = true, enReady = false, detected = null))
        assertNull(resolveTinyAsrLanguage(DictationLanguage.Arabic, emptyList(), arReady = false, enReady = false, detected = null))

        // Automatic multi-candidate: honors TinyLID detection when both models are ready; defaults to Arabic when unknown/silent.
        assertEquals(DictationLanguage.English, resolveTinyAsrLanguage(DictationLanguage.Arabic, both, arReady = true, enReady = true, detected = "en"))
        assertEquals(DictationLanguage.Arabic, resolveTinyAsrLanguage(DictationLanguage.English, both, arReady = true, enReady = true, detected = "ar"))
        assertEquals(DictationLanguage.Arabic, resolveTinyAsrLanguage(DictationLanguage.English, both, arReady = true, enReady = true, detected = "ar-EG"))
        assertEquals(DictationLanguage.Arabic, resolveTinyAsrLanguage(DictationLanguage.English, both, arReady = true, enReady = true, detected = null))
        assertEquals(DictationLanguage.Arabic, resolveTinyAsrLanguage(DictationLanguage.English, both, arReady = true, enReady = true, detected = ""))

        // Only one model downloaded: picks the ready one for Automatic.
        assertEquals(DictationLanguage.Arabic, resolveTinyAsrLanguage(DictationLanguage.English, both, arReady = true, enReady = false, detected = "en"))
        assertEquals(DictationLanguage.English, resolveTinyAsrLanguage(DictationLanguage.Arabic, both, arReady = false, enReady = true, detected = "ar"))
        assertNull(resolveTinyAsrLanguage(DictationLanguage.Arabic, both, arReady = false, enReady = false, detected = "ar"))
    }

    @Test fun transcribeTinyAsrRunsPropagatesChoiceFallsBackAndRespectsAbort() {
        val pcm = ShortArray(1600)
        val candidates = listOf(DictationLanguage.Arabic, DictationLanguage.English)

        val ok = transcribe(
            Engine.TinyAsr, pcm, pcm.size, abandoned = { false },
            english = { _, _ -> error("unused") },
            standard = { _, _ -> error("Whisper must not run when TinyASR succeeds") },
            candidates = candidates,
            tinyAsr = { _, _ -> EnglishResult.Text("مرحبا", DictationLanguage.Arabic) },
        )
        assertEquals("مرحبا", ok.text)
        assertEquals(RanOn.TinyAsr, ok.ran)
        assertEquals(DictationLanguage.Arabic, ok.choice?.language)

        val fallback = transcribe(
            Engine.TinyAsr, pcm, pcm.size, abandoned = { false },
            english = { _, _ -> error("unused") },
            standard = { _, _ -> "whisper fallback" },
            tinyAsr = { _, _ -> EnglishResult.Unavailable(Unready.NoFile) },
        )
        assertEquals(Decoded("whisper fallback", RanOn.NoFile), fallback)

        val failedFallback = transcribe(
            Engine.TinyAsr, pcm, pcm.size, abandoned = { false },
            english = { _, _ -> error("unused") },
            standard = { _, _ -> "whisper after fail" },
            tinyAsr = { _, _ -> EnglishResult.Failed },
        )
        assertEquals(Decoded("whisper after fail", RanOn.FasterFailed), failedFallback)

        val aborted = transcribe(
            Engine.TinyAsr, pcm, pcm.size, abandoned = { true },
            english = { _, _ -> error("unused") },
            standard = { _, _ -> error("Aborted dictation must not fall back") },
            tinyAsr = { _, _ -> EnglishResult.Failed },
        )
        assertEquals(Decoded(null, RanOn.TinyAsr), aborted)
    }

    @Test fun parseTinyAsrFileChunksHandlesSingleMultiMixedJoinAndMalformed() {
        assertEquals("", parseTinyAsrFileChunks(""))
        assertEquals("", parseTinyAsrFileChunks("   "))
        assertEquals("", parseTinyAsrFileChunks("[]"))
        assertEquals("", parseTinyAsrFileChunks("not json"))

        val single = """
            [{"text":"شوف","start":0.56,"end":0.60},{"text":"يا","start":0.88,"end":1.04},{"text":"طويل","start":1.04,"end":1.40},{"text":"العمر،","start":1.68,"end":1.88}]
        """.trimIndent()
        assertEquals("شوف يا طويل العمر،", parseTinyAsrFileChunks(single))

        val multi = """
            [{"text":"سويت","start":1.00,"end":1.32},{"text":"v2.0","start":1.32,"end":2.00}]
            []
            [{"text":"بتاريخ","start":2.10,"end":2.50},{"text":"26","start":2.50,"end":2.80},{"text":"ديسمبر.","start":2.80,"end":3.20},"bad","item",{"text":"2026."}]
        """.trimIndent()
        assertEquals("سويت v2.0 بتاريخ 26 ديسمبر. 2026.", parseTinyAsrFileChunks(multi))

        // join=true suppresses intervening space (matches TinyASR C API word.join semantics).
        val joined = """
            [{"text":"مر","start":0.0,"end":0.2},{"text":"حبا","start":0.2,"end":0.5,"join":true},{"text":"بكم","start":0.6,"end":0.9}]
        """.trimIndent()
        assertEquals("مرحبا بكم", parseTinyAsrFileChunks(joined))
    }
}
