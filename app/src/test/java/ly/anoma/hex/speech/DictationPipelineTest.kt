package ly.anoma.hex.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DictationPipelineTest {
    private val rate = 16_000
    private val block = 640 // 40 ms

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

    @Test fun gateAllowsStandardIdleOnly() {
        // Primary Cohere engine does not use Whisper streaming chunking; Whisper Standard only handles translate=true,
        // which canStreamDictation itself excludes (`!options.translate`), so streaming never activates by default.
        assertFalse(canStreamDictation(options(spoken = DictationLanguage.Arabic), queueEmpty = true))
        assertFalse(canStreamDictation(options(spoken = DictationLanguage.English), queueEmpty = true))
        assertFalse(canStreamDictation(options(spoken = DictationLanguage.Arabic), queueEmpty = true, enabled = true))
        assertFalse(canStreamDictation(options(spoken = DictationLanguage.English), queueEmpty = true, enabled = true))
        assertFalse(canStreamDictation(options(), queueEmpty = false, enabled = true))
        assertFalse(canStreamDictation(options(translate = true), queueEmpty = true, enabled = true))
        assertFalse(canStreamDictation(options(translate = true), queueEmpty = false, enabled = true))
        assertFalse(canStreamDictation(options(translate = true), queueEmpty = true, enabled = false))
        assertFalse(canStreamDictation(options(spoken = DictationLanguage.English, fastEnglish = true), queueEmpty = true, enabled = true))
        assertFalse(canStreamDictation(options(candidates = listOf(DictationLanguage.Arabic, DictationLanguage.English)), queueEmpty = true, enabled = true))
        assertFalse(canStreamDictation(options(), queueEmpty = true, enabled = false))
    }

    @Test fun chunkerIgnoresLeadingSilenceAndShortSpeech() {
        val chunker = StreamingChunker(rate)
        var at = 0
        // 5 seconds of leading silence must emit nothing.
        repeat(125) {
            assertNull(chunker.onBlock(at, block, voiced = false, allowEmit = true))
            at += block
        }
        // 2 seconds of continuous speech (< 3s minChunkMs) must emit nothing during recording.
        repeat(50) {
            assertNull(chunker.onBlock(at, block, voiced = true, allowEmit = true))
            at += block
        }
        assertEquals(0, chunker.emittedCount)
        val edges = SpeechEdges(rate)
        repeatsEdge(edges, leadingQuietBlocks = 125, voicedBlocks = 50, trailingQuietBlocks = 0)
        assertEquals(TailAction.NoStream, chunker.finalSlice(at, edges))
    }

    @Test fun chunkerCutsAtPauseAfterMinDurationAndHandlesTail() {
        val chunker = StreamingChunker(rate)
        val edges = SpeechEdges(rate)
        val bigBlock = 320 // 20 ms for finer timing
        var at = 0
        var slice: ChunkSlice? = null

        // 3.2s speech followed by 0.45s silence -> emits pause chunk (<= 8s).
        val speechBlocks = 160 // 3.2s
        val quietBlocks = 23 // 460ms
        repeat(speechBlocks) {
            edges.block(at, bigBlock, voiced = true)
            slice = chunker.onBlock(at, bigBlock, voiced = true, allowEmit = true) ?: slice
            at += bigBlock
        }
        assertNull("Should not emit before 3s speech", slice)
        repeat(quietBlocks) { i ->
            edges.block(at, bigBlock, voiced = false)
            val s = chunker.onBlock(at, bigBlock, voiced = false, allowEmit = true)
            at += bigBlock
            if (s != null) slice = s
        }
        assertNotNull("Should emit pause chunk after >=3s speech + 350ms quiet", slice)
        assertFalse("Natural pause cut is not forced", slice!!.forced)
        assertTrue("Pause chunk fits 8s window", slice!!.length <= rate * 8)
        assertEquals(1, chunker.emittedCount)

        // Now 2.6s more speech + 0.4s quiet = 3.0s from regionStart -> emits second pause chunk.
        slice = null
        repeat(130) {
            edges.block(at, bigBlock, voiced = true)
            slice = chunker.onBlock(at, bigBlock, voiced = true, allowEmit = true) ?: slice
            at += bigBlock
        }
        repeat(20) {
            edges.block(at, bigBlock, voiced = false)
            slice = chunker.onBlock(at, bigBlock, voiced = false, allowEmit = true) ?: slice
            at += bigBlock
        }
        assertNotNull("Second pause chunk should emit after 2.6s speech + 400ms quiet (3.0s total)", slice)
        assertFalse(slice!!.forced)
        assertEquals(2, chunker.emittedCount)

        // Stop immediately during trailing silence -> tail is Empty (no speech since last pause cut).
        assertEquals(TailAction.Empty, chunker.finalSlice(at, edges))
    }

    @Test fun chunkerDoesNotTruncateLongUnemittedTail() {
        val chunker = StreamingChunker(rate)
        val edges = SpeechEdges(rate)
        var at = 0
        // First 3.2s speech + 0.45s quiet emits pause chunk 0.
        repeat(80) {
            edges.block(at, block, voiced = true)
            chunker.onBlock(at, block, voiced = true, allowEmit = true)
            at += block
        }
        repeat(12) {
            edges.block(at, block, voiced = false)
            chunker.onBlock(at, block, voiced = false, allowEmit = true)
            at += block
        }
        assertEquals(1, chunker.emittedCount)
        // Simulate 14 more seconds of speech while backpressure/slow-guard blocks new emits.
        repeat(350) {
            edges.block(at, block, voiced = true)
            chunker.onBlock(at, block, voiced = true, allowEmit = false)
            at += block
        }
        val tail = chunker.finalSlice(at, edges)
        assertTrue("Long unemitted tail must decode rather than be truncated", tail is TailAction.Decode)
        val slice = (tail as TailAction.Decode).slice
        assertTrue("Tail must cover speech to the end (${slice.to} vs $at)", slice.to >= at - block)
    }

    @Test fun chunkerPreservesLongTailAfterMidRecordingPause() {
        val chunker = StreamingChunker(rate)
        val edges = SpeechEdges(rate)
        var at = 0
        // 3.2s speech + 0.45s quiet -> emits pause chunk 0.
        repeat(80) {
            edges.block(at, block, voiced = true)
            chunker.onBlock(at, block, voiced = true, allowEmit = true)
            at += block
        }
        repeat(12) {
            edges.block(at, block, voiced = false)
            chunker.onBlock(at, block, voiced = false, allowEmit = true)
            at += block
        }
        assertEquals(1, chunker.emittedCount)
        // 4 seconds of silence (< 8s), then 5 seconds of speech before stopping.
        repeat(100) {
            edges.block(at, block, voiced = false)
            chunker.onBlock(at, block, voiced = false, allowEmit = true)
            at += block
        }
        repeat(125) {
            edges.block(at, block, voiced = true)
            chunker.onBlock(at, block, voiced = true, allowEmit = true)
            at += block
        }
        val tail = chunker.finalSlice(at, edges)
        assertTrue("Post-pause 5s speech must decode", tail is TailAction.Decode)
        val slice = (tail as TailAction.Decode).slice
        assertTrue("Tail end must include all 5s of speech (${slice.to} vs $at)", slice.to >= at - block)
    }

    @Test fun chunkerPreservesShortFinalWordAfterPauseCut() {
        val chunker = StreamingChunker(rate)
        val edges = SpeechEdges(rate)
        var at = 0
        // 3.2s speech + 0.45s quiet -> emits pause chunk 0.
        repeat(80) {
            edges.block(at, block, voiced = true)
            chunker.onBlock(at, block, voiced = true, allowEmit = true)
            at += block
        }
        repeat(12) {
            edges.block(at, block, voiced = false)
            chunker.onBlock(at, block, voiced = false, allowEmit = true)
            at += block
        }
        assertEquals(1, chunker.emittedCount)
        // 80ms voiced final word (2 blocks) -> below 120ms confirmation, above 50ms minVoiced.
        repeat(2) {
            edges.block(at, block, voiced = true)
            chunker.onBlock(at, block, voiced = true, allowEmit = true)
            at += block
        }
        val tail = chunker.finalSlice(at, edges)
        assertTrue("Short final word (80ms voiced) must decode rather than be dropped", tail is TailAction.Decode)
    }

    @Test fun chunkerForcesCutAtMax8sWith700msOverlapAndFitsWindow() {
        val chunker = StreamingChunker(rate)
        val edges = SpeechEdges(rate)
        var at = 0
        val emitted = ArrayList<ChunkSlice>()
        // 19 seconds of continuous speech (no pauses): 475 blocks of 40ms.
        repeat(475) {
            edges.block(at, block, voiced = true)
            chunker.onBlock(at, block, voiced = true, allowEmit = true)?.let { emitted += it }
            at += block
        }
        assertEquals("19s continuous speech should force 2 cuts before stop", 2, emitted.size)
        for (s in emitted) {
            assertTrue("Forced cut is forced", s.forced)
            assertTrue("Every emitted chunk must be <= 8.000s (${s.length} samples)", s.length <= rate * 8)
            assertTrue("Chunk duration >= 3s (${s.durationMs(rate)} ms)", s.durationMs(rate) >= 3_000)
        }
        // Second chunk must start 700ms before first chunk's end (overlap).
        assertEquals(emitted[0].to - rate * 700 / 1000, emitted[1].from)

        // 0.6s more speech after the second forced cut, then stop -> tail decodes with overlap.
        repeat(15) {
            edges.block(at, block, voiced = true)
            chunker.onBlock(at, block, voiced = true, allowEmit = true)
            at += block
        }
        val tail = chunker.finalSlice(at, edges)
        assertTrue("Expected Decode tail after forced cut with speech", tail is TailAction.Decode)
        val tailSlice = (tail as TailAction.Decode).slice
        assertEquals(emitted[1].to - rate * 700 / 1000, tailSlice.from)
        assertTrue(tailSlice.length <= rate * 8)
    }

    @Test fun chunkerHandlesBackpressurePastMaxChunkAndPauseWithoutDroppingSpeech() {
        val chunker = StreamingChunker(rate)
        val edges = SpeechEdges(rate)
        var at = 0
        // 10 seconds of continuous speech while backpressure blocks emission.
        repeat(250) {
            edges.block(at, block, voiced = true)
            assertNull(chunker.onBlock(at, block, voiced = true, allowEmit = false))
            at += block
        }
        // 400 ms pause while still blocked (10 blocks = 400 ms).
        repeat(10) {
            edges.block(at, block, voiced = false)
            assertNull(chunker.onBlock(at, block, voiced = false, allowEmit = false))
            at += block
        }
        // Backpressure clears on the next quiet block: must NOT take forced=false pause cut past maxChunkSamples!
        edges.block(at, block, voiced = false)
        val emitted = chunker.onBlock(at, block, voiced = false, allowEmit = true)
        at += block
        assertNotNull("Expected clamped forced chunk once backpressure clears", emitted)
        assertTrue("Clamped chunk past maxChunkMs must be forced with overlap", emitted!!.forced)
        assertEquals("Emitted chunk must stay strictly <= 8.000s", rate * 8, emitted.length)
        assertEquals("Exact voiced samples inside emitted chunk", rate * 8, emitted.voicedSamples)

        // Tail must cover the remaining 2s of speech (8s..10s) plus overlap, NOT Empty!
        val tail = chunker.finalSlice(at, edges)
        assertTrue("Un-emitted speech after clamped cut must decode, not be Empty", tail is TailAction.Decode)
        val tailSlice = (tail as TailAction.Decode).slice
        assertEquals(emitted.to - rate * 700 / 1000, tailSlice.from)
        assertTrue("Tail must cover up to 10s speech (${tailSlice.to} vs ${rate * 10})", tailSlice.to >= rate * 10)
    }

    @Test fun chunkerHandlesBackpressureClearingOnSingleQuietBlock() {
        val chunker = StreamingChunker(rate)
        val edges = SpeechEdges(rate)
        var at = 0
        // 10 seconds of speech with allowEmit=false.
        repeat(250) {
            edges.block(at, block, voiced = true)
            chunker.onBlock(at, block, voiced = true, allowEmit = false)
            at += block
        }
        // Backpressure clears on a single quiet 40 ms block right before stop.
        edges.block(at, block, voiced = false)
        val emitted = chunker.onBlock(at, block, voiced = false, allowEmit = true)
        at += block
        assertNotNull(emitted)
        assertTrue(emitted!!.forced)
        assertEquals(rate * 8, emitted.length)

        val tail = chunker.finalSlice(at, edges)
        assertTrue("Quiet release block must not erase preceding 2s of post-cut speech", tail is TailAction.Decode)
        val tailSlice = (tail as TailAction.Decode).slice
        assertTrue("Tail voicedSamples should reflect the 2s of un-emitted speech (${tailSlice.voicedSamples})",
            tailSlice.voicedSamples >= rate * 2 - block)
    }

    @Test fun chunkerPreservesShortFinalWordAfterPauseFollowingForcedCut() {
        val chunker = StreamingChunker(rate)
        val edges = SpeechEdges(rate)
        var at = 0
        var lastEmitted: ChunkSlice? = null
        // 8.0s continuous speech -> forced cut at 8.0s.
        val blocksToMax = (rate * 8) / block
        repeat(blocksToMax) {
            edges.block(at, block, voiced = true)
            chunker.onBlock(at, block, voiced = true, allowEmit = true)?.let { lastEmitted = it }
            at += block
        }
        assertNotNull(lastEmitted)
        assertTrue(lastEmitted!!.forced)
        // 600 ms quiet pause (15 blocks), then 80 ms short final word (2 blocks, >=50ms minVoiced, <120ms SpeechEdges),
        // then 120 ms trailing silence (3 blocks).
        repeat(15) {
            edges.block(at, block, voiced = false)
            chunker.onBlock(at, block, voiced = false, allowEmit = true)
            at += block
        }
        val wordStart = at
        repeat(2) {
            edges.block(at, block, voiced = true)
            chunker.onBlock(at, block, voiced = true, allowEmit = true)
            at += block
        }
        val wordEnd = at
        repeat(3) {
            edges.block(at, block, voiced = false)
            chunker.onBlock(at, block, voiced = false, allowEmit = true)
            at += block
        }
        val tail = chunker.finalSlice(at, edges)
        assertTrue("Short final word after pause following forced cut must decode", tail is TailAction.Decode)
        val tailSlice = (tail as TailAction.Decode).slice
        assertTrue("Tail must cover the short final word ($wordStart..$wordEnd), got ${tailSlice.from}..${tailSlice.to}",
            tailSlice.to >= wordEnd)
    }

    @Test fun resolveSpeechPhaseAndCancelLatestAbortGuard() {
        assertEquals(SpeechPhase.Transcribing, resolveSpeechPhase(true, activeFinishing = true, SpeechPhase.Transcribing, hasQueued = false))
        assertEquals(SpeechPhase.Transcribing, resolveSpeechPhase(true, activeFinishing = true, SpeechPhase.Listening, hasQueued = true))
        assertEquals(SpeechPhase.Listening, resolveSpeechPhase(true, activeFinishing = false, SpeechPhase.Listening, hasQueued = false))
        assertEquals(SpeechPhase.Opening, resolveSpeechPhase(true, activeFinishing = false, SpeechPhase.Opening, hasQueued = false))
        assertEquals(SpeechPhase.Transcribing, resolveSpeechPhase(false, activeFinishing = false, SpeechPhase.Idle, hasQueued = true))
        assertEquals(SpeechPhase.Idle, resolveSpeechPhase(false, activeFinishing = false, SpeechPhase.Transcribing, hasQueued = false))

        assertFalse(shouldAbortOnCancelLatest(decodingJob = null, ticketJob = 2L))
        assertFalse(shouldAbortOnCancelLatest(decodingJob = 1L, ticketJob = 2L))
        assertTrue(shouldAbortOnCancelLatest(decodingJob = 2L, ticketJob = 2L))
    }

    @Test fun chunkerReturnsEmptyTailWhenStoppedImmediatelyAfterForcedCut() {
        val chunker = StreamingChunker(rate)
        val edges = SpeechEdges(rate)
        var at = 0
        var lastEmitted: ChunkSlice? = null
        // Exactly enough blocks so first forced cut emits on block where elapsed == maxChunkSamples without extra samples past cutAt.
        val blocksToMax = (rate * 8) / block // 200 blocks = 8.000s
        repeat(blocksToMax) {
            edges.block(at, block, voiced = true)
            chunker.onBlock(at, block, voiced = true, allowEmit = true)?.let { lastEmitted = it }
            at += block
        }
        assertNotNull(lastEmitted)
        assertTrue(lastEmitted!!.forced)
        // Stop immediately at cutAt: postCutVoiced == 0 -> Empty tail.
        assertEquals(TailAction.Empty, chunker.finalSlice(at, edges))
    }

    @Test fun mergeChunksPreservesRepeatsAcrossPauseCuts() {
        val merged = DictationPipeline.mergeChunks(
            listOf(
                PipelinePiece("اليوم سنجرب", forcedAfter = false),
                PipelinePiece("اليوم سنجرب", forcedAfter = false),
            )
        )
        assertEquals("اليوم سنجرب اليوم سنجرب", merged)
    }

    @Test fun mergeChunksDeduplicatesArabicOverlapAcrossForcedCuts() {
        // Exact 1-word overlap with hamza/punctuation differences + multi-word overlap.
        val oneWord = DictationPipeline.mergeChunks(
            listOf(
                PipelinePiece("يبدأ العمل في المكتبة الوطنية كل صباح", forcedAfter = true),
                PipelinePiece("صباح الساعة الثامنة وتستمر المحاضرات", forcedAfter = false),
            )
        )
        assertEquals("يبدأ العمل في المكتبة الوطنية كل صباح الساعة الثامنة وتستمر المحاضرات", oneWord)

        val multiWord = DictationPipeline.mergeChunks(
            listOf(
                PipelinePiece("اليوم سنجرب الإملاع الصوتي باللغة العربية الفصحة مع عجمل طويلة", forcedAfter = true),
                PipelinePiece("الفصحة مع عجمل طويلة ومتنوعة", forcedAfter = false),
            )
        )
        assertEquals("اليوم سنجرب الإملاع الصوتي باللغة العربية الفصحة مع عجمل طويلة ومتنوعة", multiWord)
    }

    @Test fun mergeChunksRecoversCutOffTrailingWord() {
        // Matches the real E0 SM-S928B observation: chunk ended with cut-off "المملكة", next started with full "تحفوض".
        val merged = DictationPipeline.mergeChunks(
            listOf(
                PipelinePiece("تذكر أن تحفوض المملكة", forcedAfter = true),
                PipelinePiece("تحفوض الملفات المهمة على القرس الخارجي", forcedAfter = false),
            )
        )
        assertEquals("تذكر أن تحفوض الملفات المهمة على القرس الخارجي", merged)
    }

    @Test fun mergeChunksCleansHallucinationsPerChunk() {
        val merged = DictationPipeline.mergeChunks(
            listOf(
                PipelinePiece("ترجمة نانسي قنقر شكراً لكم على المشاهدة", forcedAfter = false),
                PipelinePiece("مرحباً بكم في اجتماع اليوم", forcedAfter = true),
                PipelinePiece("اجتماع اليوم يبدأ الآن", forcedAfter = false),
            )
        )
        assertEquals("مرحباً بكم في اجتماع اليوم يبدأ الآن", merged)
    }

    @Test fun accumulatorBackpressureAndFallbackTriggers() {
        val acc = StreamingAccumulator()
        assertTrue(acc.canAcceptChunk())
        val i0 = acc.markDispatched()
        val i1 = acc.markDispatched()
        assertFalse("At PIPELINE_MAX_IN_FLIGHT=2, backpressure must pause emitting", acc.canAcceptChunk())

        acc.onChunkResult(i0, forcedAfter = false, isTail = false, chunkDurationMs = 5_000L, voicedMs = 4_000L,
            rawText = "مرحباً", decodeMs = 2_000L, spent = spent(loaded = false))
        assertTrue("After one chunk finishes, emitting resumes", acc.canAcceptChunk())

        acc.onChunkResult(i1, forcedAfter = false, isTail = false, chunkDurationMs = 5_000L, voicedMs = 4_000L,
            rawText = "ترجمة نانسي قنقر", decodeMs = 1_500L, spent = spent(loaded = false))
        assertTrue("Empty cleaned chunk triggers fallback", acc.needsFallback)
        assertEquals("empty_chunk", acc.fallbackReason)
        val outcome = acc.finish(1L)
        assertEquals(PipelineOutcome.Fallback("empty_chunk"), outcome)
    }

    @Test fun accumulatorTailEmptyRulesAndNullFallback() {
        // Low voiced tail (< 350ms) decoding empty is benign, NOT a fallback.
        val benign = StreamingAccumulator()
        val i0 = benign.markDispatched()
        benign.onChunkResult(i0, false, false, 5_000L, 4_000L, "مرحباً بكم", 2_000L, spent())
        benign.onChunkResult(Int.MAX_VALUE, false, isTail = true, chunkDurationMs = 1_500L, voicedMs = 100L,
            rawText = "ترجمة نانسي قنقر", decodeMs = 900L, spent = spent())
        assertFalse(benign.needsFallback)
        val merged = benign.finish(2L) as PipelineOutcome.Merged
        assertEquals("مرحباً بكم", merged.text)
        assertEquals(1, merged.chunkCount)

        // Voiced tail (>= 350ms) decoding empty MUST trigger fallback.
        val voicedEmpty = StreamingAccumulator()
        voicedEmpty.markDispatched()
        voicedEmpty.onChunkResult(0, false, false, 5_000L, 4_000L, "مرحباً بكم", 2_000L, spent())
        voicedEmpty.onChunkResult(Int.MAX_VALUE, false, isTail = true, chunkDurationMs = 3_000L, voicedMs = 400L,
            rawText = "", decodeMs = 1_000L, spent = spent())
        assertTrue(voicedEmpty.needsFallback)
        assertEquals("empty_tail", voicedEmpty.fallbackReason)

        // Null rawText (failed/aborted decode) triggers fallback.
        val nullDecode = StreamingAccumulator()
        nullDecode.markDispatched()
        nullDecode.onChunkResult(0, false, false, 5_000L, 4_000L, null, 500L, null)
        assertTrue(nullDecode.needsFallback)
        assertEquals("decode_null", nullDecode.fallbackReason)
    }

    @Test fun accumulatorSlowPhoneGuard() {
        val acc = StreamingAccumulator()
        // Warmed chunk > 4s taking 96% of its duration (4,800ms / 5,000ms) -> tripped.
        acc.markDispatched()
        acc.onChunkResult(0, false, false, chunkDurationMs = 5_000L, voicedMs = 4_200L,
            rawText = "مرحباً", decodeMs = 4_800L, spent = spent(loaded = false))
        assertTrue(acc.slow)
        assertFalse(acc.canAcceptChunk())

        // Loaded chunk (> 4s) taking 96% does NOT trip the slow guard (model loading is one-time).
        val loadingAcc = StreamingAccumulator()
        loadingAcc.markDispatched()
        loadingAcc.onChunkResult(0, false, false, chunkDurationMs = 5_000L, voicedMs = 4_200L,
            rawText = "مرحباً", decodeMs = 4_900L, spent = spent(loaded = true))
        assertFalse(loadingAcc.slow)
        assertTrue(loadingAcc.canAcceptChunk())

        // Short chunk (< 4s) taking > 95% does NOT trip the slow guard.
        val shortAcc = StreamingAccumulator()
        shortAcc.markDispatched()
        shortAcc.onChunkResult(0, false, false, chunkDurationMs = 3_000L, voicedMs = 2_500L,
            rawText = "مرحباً", decodeMs = 2_950L, spent = spent(loaded = false))
        assertFalse(shortAcc.slow)
    }

    @Test fun aggregateSpentCombinesChunkTimingsCorrectly() {
        val a = SpeechModel.Spent(
            job = 1L, startedAt = 100L, endedAt = 200L, cpuMs = 1_000L,
            timings = longArrayOf(10, 100, 20, 5, 15, 512, 4, 252, 0, 0),
            loaded = false,
            ran = RanOn.Standard,
            threads = 4,
        )
        val b = SpeechModel.Spent(
            job = 1L, startedAt = 300L, endedAt = 400L, cpuMs = 2_000L,
            timings = longArrayOf(30, 300, 40, 10, 25, 384, 4, 252, 5000, 2),
            loaded = true,
            ran = RanOn.Standard,
            threads = 4,
        )
        val agg = DictationPipeline.aggregateSpent(1L, listOf(a, b))
        assertNotNull(agg)
        agg!!
        assertEquals(100L, agg.startedAt)
        assertEquals(400L, agg.endedAt)
        assertEquals(3_000L, agg.cpuMs)
        assertTrue(agg.loaded)
        assertEquals(4, agg.threads)
        assertNull(agg.choice)
        val t = agg.timings!!
        assertEquals(40L, t[0])       // sum sample
        assertEquals(400L, t[1])      // sum encode
        assertEquals(60L, t[2])       // sum decode
        assertEquals(15L, t[3])       // sum batchd
        assertEquals(40L, t[4])       // sum prompt
        assertEquals(512L, t[5])      // max audio_ctx
        assertEquals(4L, t[6])        // n_threads
        assertEquals(252L, t[7])      // kept mask
        assertEquals(5000L, t[8])     // sum again_us
        assertEquals(2L, t[9])        // last non-zero why
        assertNull(DictationPipeline.aggregateSpent(1L, emptyList()))
    }

    private fun spent(loaded: Boolean = false) = SpeechModel.Spent(
        job = 1L,
        startedAt = 100L,
        endedAt = 200L,
        cpuMs = 1_000L,
        timings = longArrayOf(1, 2, 3, 0, 0, 512, 4, 0, 0, 0),
        loaded = loaded,
        ran = RanOn.Standard,
        threads = 4,
    )

    private fun repeatsEdge(edges: SpeechEdges, leadingQuietBlocks: Int, voicedBlocks: Int, trailingQuietBlocks: Int) {
        var at = 0
        fun feed(count: Int, voiced: Boolean) = repeat(count) {
            edges.block(at, block, voiced)
            at += block
        }
        feed(leadingQuietBlocks, false)
        feed(voicedBlocks, true)
        feed(trailingQuietBlocks, false)
    }
}
