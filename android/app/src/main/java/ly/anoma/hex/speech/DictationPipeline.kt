package ly.anoma.hex.speech

import java.util.concurrent.atomic.AtomicInteger

/** Whether on-device streaming chunking during recording is compiled in. Disabled by default so Whisper decodes the
 * full utterance with continuous cross-sentence context; slicing Arabic speech every 350ms pause or 8s forces
 * `no_context = true` and shortened `audio_ctx <= 512`, degrading accuracy and injecting spurious mid-sentence periods. */
internal const val PIPELINE_ENABLED = false
internal const val PIPELINE_MIN_CHUNK_MS = 3_000
internal const val PIPELINE_MAX_CHUNK_MS = 8_000
internal const val PIPELINE_PAUSE_GAP_MS = 350
internal const val PIPELINE_OVERLAP_MS = 700
internal const val PIPELINE_MAX_IN_FLIGHT = 2
internal const val PIPELINE_SLOW_MIN_CHUNK_MS = 4_000L
internal const val PIPELINE_SLOW_NUM = 95L
internal const val PIPELINE_SLOW_DEN = 100L
internal const val PIPELINE_TAIL_FALLBACK_VOICED_MS = 350L

private const val PIPELINE_MAX_OVERLAP_WORDS = 6
private const val PIPELINE_TAIL_FALLBACK_SAMPLES_DIV = 20 // 50 ms at 16 kHz

/** Whether a dictation can use streaming chunking during recording. Excludes queued earlier dictations, the faster
 * English engine, translation (candidates/translation need full-audio context) and multi-language automatic choice. */
internal fun canStreamDictation(
    options: SpeechOptions,
    queueEmpty: Boolean,
    enabled: Boolean = PIPELINE_ENABLED,
): Boolean = enabled &&
    queueEmpty &&
    engineFor(options) == Engine.Standard &&
    !options.translate &&
    options.candidates.size <= 1

/** One PCM slice [from, to) inside the recording buffer for Whisper to decode independently. [forced] is true when
 * the slice was cut at [PIPELINE_MAX_CHUNK_MS] without a natural pause, so the next slice overlaps its tail. */
internal data class ChunkSlice(
    val from: Int,
    val to: Int,
    val forced: Boolean,
    val voicedSamples: Int,
) {
    val length: Int get() = to - from
    fun durationMs(rate: Int = 16_000): Long = length * 1000L / rate
    fun voicedMs(rate: Int = 16_000): Long = voicedSamples * 1000L / rate
}

/** What to do with the trailing audio once recording stops in a streaming session. */
internal sealed interface TailAction {
    data object NoStream : TailAction
    data object Empty : TailAction
    data class Decode(val slice: ChunkSlice) : TailAction
}

/** One decoded chunk piece ready for boundary merge. [forcedAfter] indicates the cut immediately before the NEXT
 * piece was forced (with overlap), so the next piece's head should be deduplicated against this tail. */
internal data class PipelinePiece(val text: String, val forcedAfter: Boolean)

internal sealed interface PipelineOutcome {
    data class Merged(
        val text: String,
        val totalDecodeMs: Long,
        val spent: SpeechModel.Spent?,
        val note: String?,
        val chunkCount: Int,
        val stripped: Boolean,
    ) : PipelineOutcome

    data class Fallback(val reason: String) : PipelineOutcome
}

/** Pure, incremental chunk cut planner during recording. Prefers cutting at a natural pause (>= [pauseGapMs] quiet
 * after confirmed speech); otherwise forces a cut at [maxChunkMs] and starts the next chunk [overlapMs] before the
 * cut. Every emitted slice is guaranteed to fit Whisper's `<= 8 s` low-context window (`<= 128,000` samples at 16 kHz). */
internal class StreamingChunker(
    private val rate: Int = 16_000,
    private val minChunkMs: Int = PIPELINE_MIN_CHUNK_MS,
    private val maxChunkMs: Int = PIPELINE_MAX_CHUNK_MS,
    private val pauseGapMs: Int = PIPELINE_PAUSE_GAP_MS,
    private val overlapMs: Int = PIPELINE_OVERLAP_MS,
) {
    private val leadSamples = rate * SPEECH_LEAD_MS / 1000
    private val tailSamples = rate * SPEECH_TAIL_MS / 1000
    private val minChunkSamples = rate * minChunkMs / 1000
    private val maxChunkSamples = rate * maxChunkMs / 1000
    private val pauseGapSamples = rate * pauseGapMs / 1000
    private val overlapSamples = rate * overlapMs / 1000
    private val speechGapSamples = rate * SPEECH_GAP_MS / 1000
    private val speechMinSamples = rate * SPEECH_MIN_MS / 1000

    var emittedCount = 0
        private set

    // Next sample index not yet covered by an emitted chunk (may be inside a forced cut's overlap).
    private var regionStart = 0
    // True right after a forced cut, before any new speech in the overlapping tail is observed.
    private var lastForced = false
    private var lastCutAt = 0
    private var postCutVoiced = 0

    // Tracked recent PCM block metadata from regionStart onward so clamped cuts after backpressure
    // compute exact slice.voicedSamples and accurately replay un-emitted speech after the cut.
    private class Block(val at: Int, val n: Int, val voiced: Boolean)
    private val recentBlocks = ArrayList<Block>()
    private var lastPostCutVoicedEnd = 0

    // Confirmed speech tracking inside the current chunk region (rejects sub-120ms clicks as speech).
    private var chunkSpeechStart = -1
    private var chunkSpeechLast = 0
    private var stretchStart = -1
    private var stretchEnd = 0
    private var stretchVoice = 0
    private var chunkVoicedSamples = 0
    private var quietAfterSpeech = 0
    private var hasSpeechInChunk = false

    /** Feed one 40ms PCM block (`[at, at + n)`). Emits a [ChunkSlice] when [allowEmit] is true and either a natural
     * pause or the max duration threshold is reached. */
    fun onBlock(at: Int, n: Int, voiced: Boolean, allowEmit: Boolean = true): ChunkSlice? {
        recentBlocks.add(Block(at, n, voiced))
        if (voiced) {
            chunkVoicedSamples += n
            if (lastForced && at + n > lastCutAt) {
                postCutVoiced += (at + n) - maxOf(at, lastCutAt)
                lastPostCutVoicedEnd = at + n
                // Also clear the quiet gap immediately once overlapped speech resumes.
                quietAfterSpeech = 0
            }
        }
        if (hasSpeechInChunk) {
            if (voiced) quietAfterSpeech = 0 else quietAfterSpeech += n
        }

        if (voiced) {
            if (stretchStart < 0 || at - stretchEnd > speechGapSamples) {
                stretchStart = at
                stretchVoice = 0
            }
            stretchVoice += n
            stretchEnd = at + n
            if (stretchVoice >= speechMinSamples) {
                if (chunkSpeechStart < 0) {
                    chunkSpeechStart = maxOf(stretchStart, regionStart)
                }
                chunkSpeechLast = stretchEnd
                hasSpeechInChunk = true
            }
        }

        // Never emit before confirmed speech has been heard in this stream/region.
        if (chunkSpeechStart < 0) return null

        val windowStart = if (lastForced) regionStart else maxOf(regionStart, chunkSpeechStart - leadSamples)
        val elapsed = (at + n) - windowStart
        if (elapsed < minChunkSamples) return null

        // 1. Prefer a natural pause cut once minimum chunk length is reached and speech is quiet for pauseGapMs,
        //    but only if the whole window still fits <= maxChunkSamples. If backpressure held emission past
        //    maxChunkSamples, fall through to Branch 2 so the clamped mid-speech cut is forced with overlap.
        if (allowEmit && hasSpeechInChunk && quietAfterSpeech >= pauseGapSamples && elapsed <= maxChunkSamples) {
            val cutAt = at + n
            val voicedInSlice = voicedBetween(windowStart, cutAt)
            val slice = ChunkSlice(windowStart, cutAt, forced = false, voicedSamples = voicedInSlice)
            emittedCount++
            return advanceAfterCut(slice, forced = false, blockEnd = at + n, blockVoiced = voiced)
        }

        // 2. Force a cut at maxChunkMs (strictly <= 8.000s so hexspeech.cpp keeps audio_ctx <= 512), with overlap.
        if (allowEmit && elapsed >= maxChunkSamples) {
            val cutAt = minOf(at + n, windowStart + maxChunkSamples)
            val voicedInSlice = voicedBetween(windowStart, cutAt)
            val slice = ChunkSlice(windowStart, cutAt, forced = true, voicedSamples = voicedInSlice)
            emittedCount++
            return advanceAfterCut(slice, forced = true, blockEnd = at + n, blockVoiced = voiced)
        }
        return null
    }

    private fun voicedBetween(from: Int, to: Int): Int {
        var total = 0
        for (b in recentBlocks) {
            if (!b.voiced) continue
            val s = maxOf(b.at, from)
            val e = minOf(b.at + b.n, to)
            if (e > s) total += e - s
        }
        return total
    }

    private fun advanceAfterCut(slice: ChunkSlice, forced: Boolean, blockEnd: Int, blockVoiced: Boolean): ChunkSlice {
        val nextStart = if (forced) {
            maxOf(slice.from + minChunkSamples, slice.to - overlapSamples)
        } else {
            slice.to
        }
        regionStart = nextStart
        lastCutAt = slice.to
        lastForced = forced
        postCutVoiced = 0
        lastPostCutVoicedEnd = 0
        chunkSpeechStart = -1
        chunkSpeechLast = 0
        stretchStart = -1
        stretchEnd = 0
        stretchVoice = 0
        chunkVoicedSamples = 0
        quietAfterSpeech = 0
        hasSpeechInChunk = false

        // Drop blocks strictly before nextStart, then replay the remaining tail/overlap blocks so
        // un-emitted speech after a clamped cut is preserved verbatim (including across quiet trailing blocks).
        var keepFrom = 0
        while (keepFrom < recentBlocks.size && recentBlocks[keepFrom].at + recentBlocks[keepFrom].n <= nextStart) {
            keepFrom++
        }
        if (keepFrom > 0) recentBlocks.subList(0, keepFrom).clear()

        if (forced) {
            for (b in recentBlocks) {
                val bEnd = b.at + b.n
                val ovStart = maxOf(b.at, nextStart)
                if (bEnd <= ovStart) continue
                val ovLen = bEnd - ovStart
                if (b.voiced) {
                    chunkVoicedSamples += ovLen
                    if (bEnd > lastCutAt) {
                        postCutVoiced += bEnd - maxOf(b.at, lastCutAt)
                        lastPostCutVoicedEnd = bEnd
                        quietAfterSpeech = 0
                    }
                    // Seed confirmed speech from the forced-cut overlap (even when the block started before nextStart).
                    if (ovStart < lastCutAt) {
                        if (chunkSpeechStart < 0) chunkSpeechStart = nextStart
                        chunkSpeechLast = bEnd
                        stretchStart = if (stretchStart < 0) nextStart else stretchStart
                        stretchEnd = bEnd
                        stretchVoice += ovLen
                        hasSpeechInChunk = true
                    } else {
                        if (stretchStart < 0 || ovStart - stretchEnd > speechGapSamples) {
                            stretchStart = ovStart
                            stretchVoice = 0
                        }
                        stretchVoice += ovLen
                        stretchEnd = bEnd
                        if (stretchVoice >= speechMinSamples) {
                            if (chunkSpeechStart < 0) chunkSpeechStart = maxOf(stretchStart, regionStart)
                            chunkSpeechLast = stretchEnd
                            hasSpeechInChunk = true
                        }
                    }
                } else if (hasSpeechInChunk) {
                    quietAfterSpeech += ovLen
                }
            }
            // Preserve previous behavior when no voiced block overlapped before the cut: treat immediate tail as speech
            // only if the cut itself landed mid-block on a voiced block.
            if (chunkSpeechStart < 0 && blockVoiced && blockEnd > nextStart) {
                val overlapLen = (blockEnd - nextStart).coerceAtLeast(0)
                if (overlapLen > 0) {
                    chunkSpeechStart = nextStart
                    chunkSpeechLast = blockEnd
                    stretchStart = nextStart
                    stretchEnd = blockEnd
                    stretchVoice = overlapLen
                    if (chunkVoicedSamples == 0) chunkVoicedSamples = overlapLen
                    hasSpeechInChunk = true
                }
            }
        }
        return slice
    }

    /** Computes the tail slice to decode once recording stops (or decides it is empty / no streaming happened). */
    fun finalSlice(totalCount: Int, edges: SpeechEdges): TailAction {
        if (emittedCount == 0) return TailAction.NoStream
        if (totalCount <= regionStart) return TailAction.Empty
        val minVoiced = rate / PIPELINE_TAIL_FALLBACK_SAMPLES_DIV // 50 ms
        return if (lastForced) {
            if (postCutVoiced < minVoiced) {
                TailAction.Empty
            } else {
                val speechEnd = maxOf(edges.last, lastPostCutVoicedEnd)
                val to = if (speechEnd > lastCutAt) minOf(totalCount, speechEnd + tailSamples) else totalCount
                if (to <= regionStart) TailAction.Empty
                else TailAction.Decode(ChunkSlice(regionStart, to, forced = false, voicedSamples = postCutVoiced))
            }
        } else {
            if (chunkSpeechStart < 0 && chunkVoicedSamples < minVoiced) {
                TailAction.Empty
            } else {
                val from = if (chunkSpeechStart >= 0) maxOf(regionStart, chunkSpeechStart - leadSamples) else regionStart
                val to = if (chunkSpeechLast > from) minOf(totalCount, chunkSpeechLast + tailSamples) else totalCount
                if (to <= from) TailAction.Empty
                else TailAction.Decode(ChunkSlice(from, to, forced = false, voicedSamples = chunkVoicedSamples))
            }
        }
    }
}

/** Pure boundary merge + speech timing aggregation for streaming chunks. */
internal object DictationPipeline {
    private val whitespace = Regex("\\s+")

    /** Cleans and merges decoded chunk pieces in order. Per-chunk [SpeechHallucinations.clean] runs first. Across
     * pause cuts (`forcedAfter == false`) pieces join with a single space, preserving legitimately repeated words.
     * Across forced cuts (`forcedAfter == true`, 700ms overlap), overlapping tail/head words are deduplicated, with
     * recovery for a trailing word truncated at the forced cut boundary. */
    fun mergeChunks(pieces: List<PipelinePiece>): String {
        val acc = ArrayList<String>()
        var prevWasForced = false
        var any = false
        for (piece in pieces) {
            val cleaned = SpeechHallucinations.clean(piece.text).trim()
            if (cleaned.isEmpty()) continue
            val next = tokenize(cleaned)
            if (next.isEmpty()) continue
            if (!any) {
                acc.addAll(next)
                prevWasForced = piece.forcedAfter
                any = true
                continue
            }
            if (!prevWasForced) {
                acc.addAll(next)
            } else {
                val merged = mergeForced(acc, next)
                acc.clear()
                acc.addAll(merged)
            }
            prevWasForced = piece.forcedAfter
        }
        return acc.joinToString(" ")
    }

    private fun tokenize(text: String): List<String> =
        text.split(whitespace).filter { it.isNotEmpty() }

    private fun mergeForced(prev: List<String>, next: List<String>): List<String> {
        val maxK = minOf(PIPELINE_MAX_OVERLAP_WORDS, prev.size, next.size)
        if (maxK <= 0) return prev + next

        val tailNorm = Array(maxK) { i ->
            SpeechHallucinations.normalizeForMatch(prev[prev.size - maxK + i])
        }
        val headNorm = Array(maxK) { i ->
            SpeechHallucinations.normalizeForMatch(next[i])
        }

        // Pass 1: exact normalized overlap (longest suffix of prev == prefix of next).
        for (k in maxK downTo 1) {
            val check = checkOverlap(tailNorm, maxK - k, headNorm, 0, k)
            if (check) {
                return prev.dropLast(k) + next
            }
        }

        // Pass 2: recover when prev's last word was truncated at the cut and next re-heard it fully.
        if (prev.size >= 2 && next.size >= 2) {
            val maxK2 = minOf(PIPELINE_MAX_OVERLAP_WORDS - 1, prev.size - 1, next.size - 1)
            if (maxK2 >= 1) {
                val tailNorm2 = Array(maxK2) { i ->
                    SpeechHallucinations.normalizeForMatch(prev[prev.size - 1 - maxK2 + i])
                }
                for (k in maxK2 downTo 1) {
                    val ok = checkOverlap(tailNorm2, maxK2 - k, headNorm, 0, k)
                    if (ok && (k >= 2 || headNorm[0].length >= 4)) {
                        return prev.dropLast(1 + k) + next
                    }
                }
            }
        }

        // Pass 3: no overlap detected; join pieces.
        return prev + next
    }

    private fun checkOverlap(
        tailNorm: Array<String>,
        tailOffset: Int,
        headNorm: Array<String>,
        headOffset: Int,
        k: Int,
    ): Boolean {
        for (j in 0 until k) {
            val t = tailNorm[tailOffset + j]
            val h = headNorm[headOffset + j]
            if (t.isEmpty() || h.isEmpty() || t != h) return false
        }
        return true
    }

    /** Aggregates per-chunk [SpeechModel.Spent] into one [SpeechModel.Spent] for Diagnostics / [DictationTimes].
     * Slots 0..4 and 8 are summed across chunks; slot 5 (`audio_ctx`) is 0 if any chunk had 0 (full window), else max;
     * slot 6 (`n_threads`) and slot 7 (`kept` mask) come from the last chunk; slot 9 (`why`) is the last non-zero. */
    fun aggregateSpent(job: Long, parts: List<SpeechModel.Spent>): SpeechModel.Spent? {
        if (parts.isEmpty()) return null
        val startedAt = parts.minOf { it.startedAt }
        val endedAt = parts.maxOf { it.endedAt }
        val cpuMs = if (parts.all { it.cpuMs >= 0L }) parts.sumOf { it.cpuMs } else -1L
        val loaded = parts.any { it.loaded }
        val last = parts.last()
        val valid = parts.mapNotNull { it.timings?.takeIf { a -> a.size >= 10 } }
        val timings = if (valid.isEmpty()) {
            null
        } else {
            val sumIdx = intArrayOf(0, 1, 2, 3, 4, 8)
            val out = LongArray(10)
            for (idx in sumIdx) out[idx] = valid.sumOf { it[idx] }
            out[5] = if (valid.any { it[5] == 0L }) 0L else valid.maxOf { it[5] }
            out[6] = valid.last()[6]
            out[7] = valid.last()[7]
            out[9] = valid.lastOrNull { it[9] != 0L }?.get(9) ?: 0L
            out
        }
        return SpeechModel.Spent(
            job = job,
            startedAt = startedAt,
            endedAt = endedAt,
            cpuMs = cpuMs,
            timings = timings,
            loaded = loaded,
            ran = last.ran,
            threads = parts.maxOf { it.threads },
            choice = null,
        )
    }
}

/** Thread-safe accumulator for streaming chunks: tracks backpressure, slow-phone guard, fallback triggers, and
 * deterministic final outcome for [MicCapture.finishStreaming]. */
internal class StreamingAccumulator {
    private class Entry(
        val index: Int,
        val forcedAfter: Boolean,
        var text: String,
        var empty: Boolean,
        var isTail: Boolean,
    )

    private val inFlight = AtomicInteger(0)
    @Volatile var slow = false
        private set
    @Volatile var fallbackReason: String? = null
        private set

    // Written and read sequentially on the transcriber thread.
    private val chunks = ArrayList<Entry>()
    private val spentParts = ArrayList<SpeechModel.Spent>()
    private var totalDecodeMs = 0L
    private var nextIndex = 0
    private var strippedAny = false
    private var engineNote: String? = null

    /** Whether a new chunk may be dispatched now: not in slow-phone fallback mode, no pending fallback, and at most
     * [PIPELINE_MAX_IN_FLIGHT] decodes currently running. */
    fun canAcceptChunk(): Boolean =
        !slow && fallbackReason == null && inFlight.get() < PIPELINE_MAX_IN_FLIGHT

    /** Reserves the next sequential chunk index and increments the in-flight count. */
    fun markDispatched(): Int {
        inFlight.incrementAndGet()
        return nextIndex++
    }

    /** Records the result of chunk [index]. [isTail] is true for the final tail chunk (which is not counted as an
     * already-in-flight chunk). [rawText] == null means the model decode failed/aborted. */
    fun onChunkResult(
        index: Int,
        forcedAfter: Boolean,
        isTail: Boolean,
        chunkDurationMs: Long,
        voicedMs: Long,
        rawText: String?,
        decodeMs: Long,
        spent: SpeechModel.Spent?,
        rawNote: String? = null,
    ) {
        if (!isTail) inFlight.decrementAndGet()
        totalDecodeMs += decodeMs
        if (spent != null) spentParts.add(spent)
        if (rawNote != null) engineNote = rawNote

        if (rawText == null) {
            if (fallbackReason == null) fallbackReason = "decode_null"
            return
        }
        val cleaned = SpeechHallucinations.clean(rawText).trim()
        if (rawText.isNotBlank() && cleaned != rawText.trim()) {
            strippedAny = true
        }
        if (cleaned.isEmpty()) {
            if (!isTail) {
                if (fallbackReason == null) fallbackReason = "empty_chunk"
            } else if (voicedMs >= PIPELINE_TAIL_FALLBACK_VOICED_MS) {
                if (fallbackReason == null) fallbackReason = "empty_tail"
            }
            chunks.add(Entry(index, forcedAfter, "", empty = true, isTail = isTail))
            return
        }

        chunks.add(Entry(index, forcedAfter, cleaned, empty = false, isTail = isTail))

        // Slow-phone guard: if a warmed, multi-second chunk takes > 95% of its duration to decode, stop streaming
        // and let the full pcm fallback handle the rest so a slower handset never accumulates a lagging queue.
        if (!isTail && chunkDurationMs >= PIPELINE_SLOW_MIN_CHUNK_MS && spent?.loaded != true) {
            if (decodeMs * PIPELINE_SLOW_DEN > chunkDurationMs * PIPELINE_SLOW_NUM) {
                slow = true
            }
        }
    }

    fun onChunkException(isTail: Boolean) {
        if (!isTail) inFlight.decrementAndGet()
        if (fallbackReason == null) fallbackReason = "exception"
    }

    fun onChunkCancelled(isTail: Boolean) {
        if (!isTail) inFlight.decrementAndGet()
    }

    val needsFallback: Boolean get() = fallbackReason != null

    /** Finalizes the streaming session on the transcriber thread once all earlier chunk tasks and the tail have
     * completed. Returns [PipelineOutcome.Fallback] whenever any chunk failed or emptied while speech was present. */
    fun finish(job: Long): PipelineOutcome {
        fallbackReason?.let { return PipelineOutcome.Fallback(it) }
        val ordered = chunks.sortedBy { it.index }
        val pieces = ArrayList<PipelinePiece>(ordered.size)
        for (entry in ordered) {
            if (entry.empty) {
                // Only a benign empty tail (low voiced energy) reaches here; failed/empty chunks already triggered fallback.
                if (!entry.isTail) return PipelineOutcome.Fallback("empty_chunk")
                continue
            }
            pieces.add(PipelinePiece(entry.text, entry.forcedAfter))
        }
        if (pieces.isEmpty()) return PipelineOutcome.Fallback("empty_merged")
        val merged = DictationPipeline.mergeChunks(pieces)
        if (merged.isBlank()) return PipelineOutcome.Fallback("empty_merged")
        return PipelineOutcome.Merged(
            text = merged,
            totalDecodeMs = totalDecodeMs,
            spent = DictationPipeline.aggregateSpent(job, spentParts),
            note = engineNote,
            chunkCount = pieces.size,
            stripped = strippedAny,
        )
    }
}
