package ly.anoma.hex.speech

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.sqrt
import kotlinx.coroutines.flow.MutableStateFlow

internal enum class SpeechPhase { Idle, Opening, Listening, Transcribing }

private const val LOG_TAG = "HexSpeech"

/** Audio Whisper hears before the first voiced 40 ms block and after the last. A word's soft edges (an
 * initial "h" or "f", a final "s" or "t", a quiet speaker's last syllable) can sit under the voiced test's
 * −48 dBFS for a few hundred milliseconds. The 40 benchmark clips and 15 long ones kept the same text with
 * 0.3, 0.4 and 0.5 s after the speech; the longer end costs nothing measurable, so it gets 0.5 s. */
internal const val SPEECH_LEAD_MS = 300
internal const val SPEECH_TAIL_MS = 500

/** The part of a recording Whisper transcribes: from [SPEECH_LEAD_MS] before the speech ([first], -1 for none:
 * all of it) to [SPEECH_TAIL_MS] after it ([last], where it ends), within the [count] samples recorded ([SpeechEdges]).
 * Quiet around the speech only slows Whisper (3 s of speech in a 60 s recording took 8.5× as long) and
 * invites stray words ("you", a repeated sentence); pauses between words stay. */
internal fun speechSpan(first: Int, last: Int, count: Int, rate: Int = 16_000): IntRange =
    if (first < 0) 0 until count
    else maxOf(0, first - rate * SPEECH_LEAD_MS / 1000) until minOf(count, last + rate * SPEECH_TAIL_MS / 1000)

/** Voiced 40 ms blocks less than SPEECH_GAP_MS apart form a stretch, which is speech once it holds SPEECH_MIN_MS of
 * voice. A click, a knock or the tap on ✓ (one or two loud blocks) away from the speech never is, so it doesn't stretch
 * what Whisper hears; any word is longer. */
internal const val SPEECH_GAP_MS = 300
internal const val SPEECH_MIN_MS = 120

/** Where speech starts ([first], -1 for none yet) and ends ([last]) in a recording, fed its blocks in order. */
internal class SpeechEdges(private val rate: Int = 16_000) {
    var first = -1
        private set
    var last = 0
        private set
    private var start = -1
    private var end = 0
    private var voice = 0
    fun block(at: Int, n: Int, voiced: Boolean) {
        if (!voiced) return
        if (start < 0 || at - end > rate * SPEECH_GAP_MS / 1000) { start = at; voice = 0 }
        voice += n; end = at + n
        if (voice >= rate * SPEECH_MIN_MS / 1000) { if (first < 0) first = start; last = end }
    }
}

/** Labs › Dictation › Speech recognizer for apps: a recording nobody stops with ✓ ends by itself [quietMs] after
 * the speech ([SpeechEdges]) ends, or [waitMs] in when no speech came by then. */
internal class SpeechEnd(private val quietMs: Int, private val waitMs: Int, private val rate: Int = 16_000) {
    /** Whether a recording [count] samples long, its speech where [edges] puts it, has ended. */
    fun reached(edges: SpeechEdges, count: Int) =
        if (edges.first < 0) count >= rate.toLong() * waitMs / 1000
        else count - edges.last >= rate.toLong() * quietMs / 1000
}

/** A microphone's own noise never reads exactly 0, so this long a run of nothing but zero samples, before any other,
 * means the phone muted the capture (Samsung's Modes and Routines when Hex isn't allowed, Android's microphone access
 * switch): the recorder starts and reports recording, but every buffer is silence. */
internal const val SILENCED_MS = 1000

/** Said instead of "No speech heard" when [Silenced] ends a dictation. */
internal const val MIC_MUTED_NOTE = "The phone muted the microphone"

/** Audio RMS threshold (~-48 dBFS) above which a 40 ms block counts as voiced speech. */
internal const val VOICE_RMS_THRESHOLD = 0.004

/** Whether a recording has enough voice ([rate] / 10, 100 ms) and length ([rate] / 4, 250 ms) to decode. */
internal fun hasEnoughSpeech(voicedSamples: Int, totalSamples: Int, rate: Int = 16_000): Boolean =
    voicedSamples >= rate / 10 && totalSamples >= rate / 4

/** Numbers/punctuation-only transcripts skip OpenCode polish (as desktop Hex skips them). */
internal fun isPolishableTranscript(text: String?): Boolean =
    text != null && text.isNotBlank() && text.any { it.isLetter() }

/** Whether a polished rewrite should replace raw text (ignores identical or blank responses). */
internal fun shouldApplyPolished(raw: String, polished: String): Boolean =
    polished.isNotBlank() && polished != raw

/** Whether a recording has so far read only exact zeros for [SILENCED_MS], fed its samples in order (leaving out the
 * head Labs › Dictation sounds zeroes itself). Once one sample isn't 0 it never is. */
internal class Silenced(private val rate: Int = 16_000) {
    private var zeros = 0
    private var live = false
    fun block(pcm: ShortArray, from: Int, to: Int): Boolean {
        if (live) return false
        for (i in from until to) if (pcm[i].toInt() != 0) { live = true; return false }
        zeros += to - from
        return zeros >= rate * SILENCED_MS / 1000
    }
}

/** Names a dictation's decode to whisper.cpp, in this process (Home and the keyboard share the model). */
private val jobs = AtomicLong()

/** Where a dictation was made, for Labs › Diagnostics' last dictation. */
internal enum class DictationPlace { Keyboard, Home, QuickSettings, SpeechRequest, Recognizer }

/** The speech model when ✓ was tapped: loaded before the dictation, loaded while the person spoke, still loading
 * (ready [DictationTimes.modelReadyMs] after ✓), loaded by the decode itself after ✓, or not known. */
internal enum class ModelAtTick { Loaded, LoadedWhileSpeaking, Loading, LoadedAfter, Unknown }

/** [ModelAtTick] from the times (System.nanoTime) of ✓ ([tick]) and of the model's load ahead of the dictation
 * ([prepared], 0 when it never finished), whether that load read the model ([prepareLoaded]), and whether the
 * decode had to load it ([decodeLoaded]). */
internal fun modelAtTick(tick: Long, prepared: Long, prepareLoaded: Boolean, decodeLoaded: Boolean) = when {
    decodeLoaded -> ModelAtTick.LoadedAfter
    prepared == 0L -> ModelAtTick.Unknown
    prepareLoaded && tick != 0L && prepared > tick -> ModelAtTick.Loading
    prepareLoaded -> ModelAtTick.LoadedWhileSpeaking
    else -> ModelAtTick.Loaded
}

/** The last dictation that reached a speech model, for Labs › Diagnostics: durations only, never what was said or typed.
 * Times are ms after ✓ (after recording stopped when it stopped at 1 minute, [tick] false); [insertedMs] is null
 * when no text went in. [timings] are whisper.cpp's (Whisper.timings; null when today's model didn't run, since the
 * faster model gives no split), [cpuMs] the process's processor time during the decode (-1: unreadable), [ran] the
 * model that wrote the text, [threads] the threads it ran on (0: not known) and [choice] the language Labs › Automatic
 * listens for the language chose (null with the lab off). */
internal class DictationTimes(val place: DictationPlace, val recordedMs: Long, val keptMs: Long, val model: ModelAtTick,
                              val modelReadyMs: Long, val tick: Boolean, val stoppedMs: Long, val decodeStartedMs: Long,
                              val decodeEndedMs: Long, val insertedMs: Long?, val cpuMs: Long, val timings: LongArray?,
                              val ran: RanOn = RanOn.Standard, val threads: Int = 0, val choice: LanguageChoice? = null)

/** Held in memory only, so it goes when Hex's process ends; Home and the keyboard share the process. */
internal val lastDictation = MutableStateFlow<DictationTimes?>(null)

// The IME calls start/finish/cancel on the main thread. One worker records, another transcribes,
// so a dictation can start while the one before is still transcribing (as desktop Hex queues
// them); results are inserted in the order they were spoken. Every posted result belongs to its
// original ticket, including failures.
/** Pure phase resolver for [MicCapture.current]. Keeps [SpeechPhase.Transcribing] while an active recording is
 * shutting down (`activeFinishing == true`) so an earlier queued dictation completing cannot revert the UI to
 * [SpeechPhase.Listening]. */
internal fun resolveSpeechPhase(
    hasActive: Boolean,
    activeFinishing: Boolean,
    currentPhase: SpeechPhase,
    hasQueued: Boolean,
): SpeechPhase = when {
    hasActive && activeFinishing -> SpeechPhase.Transcribing
    hasActive -> currentPhase.takeIf { it == SpeechPhase.Opening || it == SpeechPhase.Listening } ?: SpeechPhase.Listening
    hasQueued -> SpeechPhase.Transcribing
    else -> SpeechPhase.Idle
}

/** Whether [cancelLatest] should call [Recognizer.abort] for [ticketJob]: only when [decodingJob] matches it,
 * avoiding overwriting Whisper's single abandoned-job slot with a ticket that is not currently decoding. */
internal fun shouldAbortOnCancelLatest(decodingJob: Long?, ticketJob: Long): Boolean =
    decodingJob != null && decodingJob == ticketJob

/** Whether a microphone open failure is a permission denial (SecurityException) or a transient/unavailable device.
 * Never drops the failure silently: completeOnMain must surface this note and play the error cue. */
internal fun micOpenFailureNote(error: Throwable): String = when (error) {
    is SecurityException -> "Allow the microphone in Hex"
    else -> "Microphone unavailable. Try again."
}

/** A failed microphone open should still display its note and play the error sound instead of being suppressed
 * as a user cancel. Only an explicit user discard ([cancelled]) suppresses the note. */
internal fun failOpenIsSurfaceable(failed: Boolean, note: String?, cancelled: Boolean): Boolean =
    failed && note != null && !cancelled

internal class MicCapture(
    /** Reads Labs › Dictation sounds at each start. */
    private val context: Context,
    private val recognizer: Recognizer,
    private val place: DictationPlace,
    private val update: (SpeechPhase, String?) -> Unit,
    private val meter: (Float) -> Unit,
    /** The text, what was heard, the options it was written with and the field number [start] was given. */
    private val insert: (String, String, SpeechOptions, Int) -> Unit,
    /** Speech began in a recording started with a [SpeechEnd] (Labs › Dictation › Speech recognizer for apps). */
    private val speaking: () -> Unit = {},
    /** Whether dictation inserts the raw transcript immediately and patches with polished text asynchronously. */
    private val rawFirst: () -> Boolean = { false },
    /** Optional insert callback carrying the dictation's [Ticket.job] request id (keeps raw-first patch association). */
    private val insertWithId: ((Long, String, String, SpeechOptions, Int) -> Unit)? = null,
    /** Called on the main thread with polished text if raw-first inserted the raw text and it is still eligible. */
    private val onPolished: ((Long, String, String, String?, SpeechOptions, Int) -> Unit)? = null,
) {
    private class Ticket(val options: SpeechOptions, val field: Int, val end: SpeechEnd?, val audio: Context?, val streamEnabled: Boolean) {
        val job = jobs.incrementAndGet()
        val polishCancel = CancelToken()
        val warmCancel = CancelToken()
        @Volatile var finish = false
        @Volatile var cancelled = false
        /** The keyboard's field went away: its notes aren't shown in the next one. */
        @Volatile var left = false
        /** Main thread only: whether this ticket's text has been handed to insert/insertWithId. */
        var inserted = false
        var done = false
        var note: String? = null
        var text: String? = null
        /** What the model heard, before formatting: Labs › Learn from my fixes follows the raw words. */
        var heard: String? = null
        /** [options] in the language Labs › Automatic listens for the language chose for it, once decoded. */
        var written: SpeechOptions? = null
        /** Whether this dictation was decoded incrementally as streaming chunks (excluded from ModelChoiceStore). */
        var chunked: Boolean = false
        // Labs › Diagnostics' last dictation: System.nanoTime of each step (0: not reached) and sample counts.
        @Volatile var tickAt = 0L
        var preparedAt = 0L
        var prepareLoaded = false
        var stoppedAt = 0L
        var recorded = 0
        var kept = 0
        var spent: SpeechModel.Spent? = null
        // Labs › Dictation sounds, as it was when the dictation started: whether it plays them, the start sound's length
        // plus START_GUARD_EXTRA_MS, whether the start sound is still to play or be dropped, when the zeroed head of the
        // recording ends (uptime ms: when the start sound played plus that guard; 0: nothing to zero), whether the start
        // sound played, when the stop sound played (uptime ms, 0: not) and whether the dictation failed (the error sound).
        var sounds = false
        var guardMs = 0L
        @Volatile var startPending = false
        @Volatile var muteEndsAt = 0L
        @Volatile var startSounded = false
        var stopSoundAt = 0L
        var failed = false
    }
    private val main = Handler(Looper.getMainLooper())
    private val recorder = Executors.newSingleThreadExecutor { Thread(it, "Hex dictation") }
    private val transcriber = Executors.newSingleThreadExecutor { Thread(it, "Hex transcription") }
    private val polishExecutor = Executors.newSingleThreadExecutor { Thread(it, "Hex polish").apply { isDaemon = true } }
    private val warmExecutor = Executors.newSingleThreadExecutor { Thread(it, "Hex warm").apply { isDaemon = true } }
    /** The dictation holding the microphone. */
    private var active: Ticket? = null
    /** Dictations that stopped recording, oldest first, until their text is inserted. */
    private val queue = ArrayDeque<Ticket>()
    /** Tickets with background polish in flight (main thread only). */
    private val pendingPolish = LinkedHashSet<Ticket>()
    /** The dictation Whisper is decoding, so discarding it stops the decode. */
    @Volatile private var decoding: Ticket? = null
    var phase = SpeechPhase.Idle
        private set
    /** Whether a new dictation can start: nothing holds the microphone. */
    val canStart get() = active == null

    /** [field]: the keyboard's number for the field it is spoken in, handed back with the text. [end]: the recording
     * also stops by itself once the speech ends (null: only ✓ or the 1-minute stop end it). [audio]: the context the
     * microphone is opened with, so Android counts it for the app that asked (null: Hex's own). */
    fun start(options: SpeechOptions, field: Int = 0, end: SpeechEnd? = null, audio: Context? = null) {
        if (active != null) return
        // Cancel any already-inserted background polish invalidated by starting a new dictation.
        val staleInserted = pendingPolish.filter { it.inserted }
        for (t in staleInserted) {
            t.polishCancel.cancel()
            pendingPolish.remove(t)
        }
        val ticket = Ticket(options, field, end, audio, canStreamDictation(options, queueEmpty = queue.isEmpty()))
        DictationSounds.prepare(context)?.let { ticket.sounds = true; ticket.guardMs = it; ticket.startPending = true }
        active = ticket
        publish(SpeechPhase.Opening)
        // The model loads while the person speaks, not after they let go.
        transcriber.execute {
            try {
                if (!ticket.cancelled) { ticket.prepareLoaded = recognizer.prepare(ticket.options); ticket.preparedAt = System.nanoTime() }
            } catch (_: Throwable) {}
        }
        ticket.options.ai?.let { ai ->
            warmExecutor.execute {
                if (!ticket.cancelled) OpenCodeClient.warm(ai, ticket.warmCancel)
            }
        }
        recorder.execute {
            try {
                record(ticket)
            } catch (e: SecurityException) {
                val note = micOpenFailureNote(e)
                if (failOpenIsSurfaceable(failed = true, note = note, cancelled = ticket.cancelled)) {
                    complete(ticket, note, failed = true)
                }
            } catch (e: Exception) {
                val note = micOpenFailureNote(e)
                if (failOpenIsSurfaceable(failed = true, note = note, cancelled = ticket.cancelled)) {
                    complete(ticket, note, failed = true)
                }
            }
        }
    }

    /** ✓, a hold's release, or the keyboard hiding with its field still there: the microphone stops now and what
     * was heard is transcribed. */
    fun finish() {
        val ticket = active ?: return
        aiDiag("finish: place=$place")
        if (ticket.tickAt == 0L) ticket.tickAt = System.nanoTime()
        ticket.finish = true
        publish(SpeechPhase.Transcribing)
    }

    /** The ✕: discards the dictation recording now, else the ones still transcribing. Earlier
     * dictations still arrive when a later one is discarded while it records. */
    fun cancelLatest() {
        val ticket = active
        if (ticket != null) {
            aiDiag("cancel: recording discarded, place=$place")
            // Like the stop sound, only once the start sound has played.
            if (ticket.sounds && ticket.startSounded) DictationSounds.play(SoundCue.Cancel)
            ticket.cancelled = true
            ticket.polishCancel.cancel()
            ticket.warmCancel.cancel()
            if (shouldAbortOnCancelLatest(decoding?.job, ticket.job)) recognizer.abort(ticket.job)
            active = null
            publish(current())
        } else cancel(sound = true)
    }

    /** The keyboard's field went away: a recording stops as with ✓ and is still transcribed, and nothing of it is shown
     * in the next field; [insert] gets each text with its old field number, so the keyboard keeps it rather than type it. */
    fun leave() {
        queue.forEach { it.left = true }
        active?.let { it.left = true; finish() }
        val insertedNow = pendingPolish.filter { it.inserted }
        for (t in insertedNow) {
            t.polishCancel.cancel()
            pendingPolish.remove(t)
        }
        pendingPolish.filter { !it.inserted }.forEach { it.left = true }
    }

    /** Nothing recording or transcribing goes in: Next keyboard, Home or the Quick Settings sheet closing. A decode in progress stops too, or the next dictation's load and decode would wait for it. */
    fun cancel(sound: Boolean = false) {
        // Labs › Dictation sounds: the cancel sound only when the person discards a dictation (✕, Cancel, Home's pages)
        // and something was discarded; Hex closing, the screen going off or a field going away discard silently.
        // A recording counts once its start sound played, like the stop sound; a transcribing one already sounded both.
        val discarded = active?.takeIf { it.startSounded } ?: queue.firstOrNull()
        if (sound && discarded?.sounds == true) DictationSounds.play(SoundCue.Cancel)
        active?.cancelled = true
        active?.polishCancel?.cancel()
        active?.warmCancel?.cancel()
        active = null
        queue.forEach { it.cancelled = true; it.polishCancel.cancel(); it.warmCancel.cancel() }
        queue.clear()
        pendingPolish.forEach { it.cancelled = true; it.polishCancel.cancel(); it.warmCancel.cancel() }
        pendingPolish.clear()
        decoding?.takeIf { it.cancelled }?.let { recognizer.abort(it.job) }
        publish(SpeechPhase.Idle)
    }

    fun close() { cancel(); recorder.shutdownNow(); transcriber.shutdownNow(); polishExecutor.shutdownNow(); warmExecutor.shutdownNow() }

    private fun current() = resolveSpeechPhase(
        hasActive = active != null,
        activeFinishing = active?.finish == true,
        currentPhase = phase,
        hasQueued = queue.isNotEmpty(),
    )

    private fun whisperModelTag(options: SpeechOptions? = null): String = runCatching {
        when {
            options != null && engineFor(options) == Engine.Cohere && ModelStore.cohere.installed(context) != null -> "cohere_nano"
            options != null && engineFor(options) == Engine.English && ModelStore.english.installed(context) != null -> "parakeet"
            ModelStore.cohere.installed(context) != null -> "cohere_nano"
            ModelStore.small.installed(context) != null -> "small"
            else -> "tiny"
        }
    }.getOrDefault("unknown")

    private fun publish(value: SpeechPhase, note: String? = null) {
        phase = value
        update(value, note)
    }

    /** A dictation ends: recording stopped with nothing to transcribe, or its text is ready. */
    private fun complete(ticket: Ticket, note: String? = null, text: String? = null, heard: String? = null,
                         written: SpeechOptions? = null, failed: Boolean = false) = main.post {
        completeOnMain(ticket, note, text, heard, written, failed)
    }

    private fun completeOnMain(ticket: Ticket, note: String? = null, text: String? = null, heard: String? = null,
                               written: SpeechOptions? = null, failed: Boolean = false) {
        aiDiag("complete: place=$place text=${text?.length ?: 0} chars note=${note ?: "-"} failed=$failed")
        if (active === ticket) active = null
        if (ticket.cancelled) { publish(current()); return }
        ticket.done = true; ticket.note = note; ticket.text = text; ticket.heard = heard; ticket.written = written
        ticket.failed = failed
        if (ticket !in queue) queue.addLast(ticket)
        var shown: String? = null
        while (queue.firstOrNull()?.done == true) {
            val next = queue.removeFirst()
            if (!next.left) shown = next.note ?: shown
            next.text?.let {
                next.inserted = true
                val h = next.heard ?: it
                val w = next.written ?: next.options
                if (insertWithId != null) insertWithId.invoke(next.job, it, h, w, next.field)
                else insert(it, h, w, next.field)
            }
            sound(next)
            next.spent?.let {
                val times = durations(next, it, if (next.text != null) System.nanoTime() else 0L)
                lastDictation.value = times
                // Labs › Pick the English model for this phone: numbers only, and never at a dictation's cost.
                try { if (!next.chunked) recognizer.timed(times, next.options) } catch (_: Exception) {}
            }
        }
        publish(current(), shown)
    }

    /** Labs › Dictation sounds once [ticket]'s outcome is shown: the error sound for a failure, and done for text that
     * went in [DONE_AFTER_STOP_MS] or more after the stop sound. Neither plays while another dictation records, which
     * would hear it. */
    private fun sound(ticket: Ticket) {
        if (!ticket.sounds || active != null) return
        when {
            ticket.failed -> DictationSounds.play(SoundCue.Error)
            ticket.text != null && ticket.stopSoundAt != 0L &&
                SystemClock.uptimeMillis() - ticket.stopSoundAt >= DONE_AFTER_STOP_MS -> DictationSounds.play(SoundCue.Done)
        }
    }

    /** The start sound played at [at] (uptime ms), or never (null): the recorder zeroes up to its end and the guard, and
     * stops zeroing everything it reads. */
    private fun startPlayed(ticket: Ticket, at: Long?) {
        if (at != null) { ticket.muteEndsAt = at + ticket.guardMs; ticket.startSounded = true }
        ticket.startPending = false
    }

    /** [ticket]'s durations once its text went in at [inserted] (0: no text). Arithmetic only. */
    private fun durations(ticket: Ticket, spent: SpeechModel.Spent, inserted: Long): DictationTimes {
        val base = if (ticket.tickAt != 0L) ticket.tickAt else ticket.stoppedAt
        fun ms(at: Long) = (at - base) / 1_000_000
        return DictationTimes(place, ticket.recorded * 1000L / 16_000, ticket.kept * 1000L / 16_000,
            modelAtTick(ticket.tickAt, ticket.preparedAt, ticket.prepareLoaded, spent.loaded),
            if (ticket.preparedAt != 0L) ms(ticket.preparedAt) else 0,
            ticket.tickAt != 0L, ms(ticket.stoppedAt), ms(spent.startedAt), ms(spent.endedAt),
            if (inserted != 0L) ms(inserted) else null, spent.cpuMs, spent.timings, spent.ran, spent.threads, spent.choice)
    }

    /** Recording stopped with audio to transcribe: queue it behind earlier dictations. [note] goes with its text. */
    private fun transcribe(ticket: Ticket, pcm: ShortArray, count: Int, note: String?) = main.post {
        if (active === ticket) active = null
        if (ticket.cancelled) { publish(current()); return@post }
        queue.addLast(ticket)
        publish(current())
        transcriber.execute {
            // Set before the check: cancel() either sees it and stops the decode, or this sees the ticket cancelled.
            decoding = ticket
            try {
                if (ticket.cancelled) return@execute
                val decodeStart = SystemClock.elapsedRealtime()
                val heard = recognizer.decode(pcm, count, ticket.options, ticket.job)
                val decodeMs = SystemClock.elapsedRealtime() - decodeStart
                ticket.spent = recognizer.spent(ticket.job)
                if (ticket.cancelled) return@execute
                // Labs › Automatic listens for the language: formatted and inserted in the language it was written in.
                val options = heard.spoken?.let(ticket.options::writtenIn) ?: ticket.options
                deliverDecoded(ticket, heard, decodeMs, note, options)
            } catch (_: UnsatisfiedLinkError) {
                complete(ticket, "Speech model unavailable", failed = true)
            } catch (_: Exception) {
                complete(ticket, "Couldn’t transcribe. Try again.", failed = true)
            } finally {
                decoding = null
            }
        }
    }

    /** Formats and delivers a decoded transcript (shared by full decode and streaming merge). */
    private fun deliverDecoded(ticket: Ticket, heard: Heard, decodeMs: Long, note: String?, options: SpeechOptions) {
        val prepared = prepareTranscript(heard.text, options)
        val cleaned = prepared.cleaned
        if (prepared.stripped) aiDiag("stripped=hallucination place=$place")
        val formatted = prepared.formatted
        // Labs › OpenCode AI: polish the formatted transcript; falls back to it on any failure.
        // A numbers-only transcript has nothing to rewrite (as Hex desktop skips it), so it goes in as it is.
        val ai = options.ai
        val terms = (options.vocabulary + options.replacements.map { it.write }).distinct()
        val polishable = isPolishableTranscript(formatted)
        val noteText = dictationNote(note, heard.note)
        when (formatted) {
            null -> finishTranscribe(ticket, "Couldn’t transcribe. Try again.", null, cleaned, options, decodeMs, ai, terms, failed = true)
            "" -> finishTranscribe(ticket, "No speech heard", null, cleaned, options, decodeMs, ai, terms, failed = false)
            else -> if (ai != null && polishable) {
                // Free transcriber immediately; raw-first decision & polish happen on main/polishExecutor.
                main.post { handOffPolish(ticket, formatted, cleaned, options, noteText, decodeMs, ai, terms) }
            } else {
                if (ai == null) {
                    val prefs = AiPreferences(context)
                    val readable = if (prefs.enabled && prefs.hasKey) prefs.requestOptions() != null else false
                    aiDiag("polish skipped: enabled=${prefs.enabled} hasKey=${prefs.hasKey} " +
                        "readable=$readable model=${prefs.model} go=${prefs.useGo} place=$place")
                } else {
                    aiDiag("polish skipped: numbers only, place=$place")
                }
                aiDiag("dictation: place=$place decode=${decodeMs}ms polish=0ms chars=${formatted.length}->${formatted.length} " +
                    "model=${ai?.model ?: "-"} whisper=${whisperModelTag(options)} terms=${terms.size} translate=${options.translate}")
                complete(ticket, noteText, formatted, cleaned, options)
            }
        }
    }

    /** Dispatches one streaming chunk to [transcriber] while recording continues; never blocks the recorder. */
    private fun dispatchStreamChunk(ticket: Ticket, acc: StreamingAccumulator, slice: ChunkSlice, pcm: ShortArray, rate: Int) {
        val index = acc.markDispatched()
        val len = maxOf(slice.length, rate + rate / 10)
        val chunkPcm = ShortArray(len)
        pcm.copyInto(chunkPcm, 0, slice.from, slice.to)
        val durMs = slice.durationMs(rate)
        val voicedMs = slice.voicedMs(rate)
        transcriber.execute {
            // Set before the check: cancel() either sees it and stops the decode, or this sees the ticket cancelled.
            decoding = ticket
            try {
                if (ticket.cancelled) {
                    acc.onChunkCancelled(isTail = false)
                    return@execute
                }
                val start = SystemClock.elapsedRealtime()
                val heard = recognizer.decode(chunkPcm, len, ticket.options, ticket.job)
                val decodeMs = SystemClock.elapsedRealtime() - start
                val spent = recognizer.spent(ticket.job)
                if (ticket.cancelled) {
                    acc.onChunkCancelled(isTail = false)
                    return@execute
                }
                acc.onChunkResult(index, slice.forced, isTail = false, durMs, voicedMs, heard.text, decodeMs, spent, rawNote = heard.note)
            } catch (_: Throwable) {
                acc.onChunkException(isTail = false)
            } finally {
                decoding = null
            }
        }
    }

    /** Recording stopped after streaming chunks: decode any tail slice, then merge or fall back to full trimmed PCM. */
    private fun finishStreaming(
        ticket: Ticket,
        acc: StreamingAccumulator,
        tailPcm: ShortArray?,
        tailSlice: ChunkSlice?,
        trimmed: ShortArray,
        padded: Int,
        note: String?,
    ) = main.post {
        if (active === ticket) active = null
        if (ticket.cancelled) { publish(current()); return@post }
        queue.addLast(ticket)
        publish(current())
        transcriber.execute {
            decoding = ticket
            try {
                if (ticket.cancelled) return@execute
                val decodeStart = SystemClock.elapsedRealtime()
                if (!acc.needsFallback && tailPcm != null && tailSlice != null) {
                    try {
                        val tailStart = SystemClock.elapsedRealtime()
                        val heard = recognizer.decode(tailPcm, tailPcm.size, ticket.options, ticket.job)
                        val tailMs = SystemClock.elapsedRealtime() - tailStart
                        if (ticket.cancelled) { acc.onChunkCancelled(isTail = true); return@execute }
                        acc.onChunkResult(
                            index = Int.MAX_VALUE,
                            forcedAfter = false,
                            isTail = true,
                            chunkDurationMs = tailSlice.durationMs(),
                            voicedMs = tailSlice.voicedMs(),
                            rawText = heard.text,
                            decodeMs = tailMs,
                            spent = recognizer.spent(ticket.job),
                            rawNote = heard.note,
                        )
                    } catch (_: Throwable) {
                        acc.onChunkException(isTail = true)
                    }
                }
                if (ticket.cancelled) return@execute
                when (val outcome = acc.finish(ticket.job)) {
                    is PipelineOutcome.Merged -> {
                        ticket.chunked = true
                        ticket.spent = outcome.spent
                        aiDiag("stream: place=$place chunks=${outcome.chunkCount} decode=${outcome.totalDecodeMs}ms " +
                            "chars=${outcome.text.length} stripped=${outcome.stripped}")
                        val decodeMs = SystemClock.elapsedRealtime() - decodeStart
                        deliverDecoded(ticket, Heard(outcome.text, outcome.note), decodeMs, note, ticket.options)
                    }
                    is PipelineOutcome.Fallback -> {
                        ticket.chunked = false
                        aiDiag("stream fallback: place=$place reason=${outcome.reason}")
                        if (ticket.cancelled) return@execute
                        val fbStart = SystemClock.elapsedRealtime()
                        val heard = recognizer.decode(trimmed, padded, ticket.options, ticket.job)
                        val fbMs = SystemClock.elapsedRealtime() - fbStart
                        ticket.spent = recognizer.spent(ticket.job)
                        if (ticket.cancelled) return@execute
                        val options = heard.spoken?.let(ticket.options::writtenIn) ?: ticket.options
                        deliverDecoded(ticket, heard, fbMs, note, options)
                    }
                }
            } catch (_: UnsatisfiedLinkError) {
                complete(ticket, "Speech model unavailable", failed = true)
            } catch (_: Exception) {
                complete(ticket, "Couldn’t transcribe. Try again.", failed = true)
            } finally {
                decoding = null
            }
        }
    }

    private fun finishTranscribe(
        ticket: Ticket,
        note: String?,
        text: String?,
        cleaned: String?,
        options: SpeechOptions,
        decodeMs: Long,
        ai: AiOptions?,
        terms: List<String>,
        failed: Boolean,
    ) {
        if (failed) {
            aiDiag("dictation failed: place=$place decode=${decodeMs}ms note=$note")
        } else {
            val length = text?.length ?: 0
            aiDiag("dictation: place=$place decode=${decodeMs}ms polish=0ms chars=$length->$length " +
                "model=${ai?.model ?: "-"} whisper=${whisperModelTag(options)} terms=${terms.size} translate=${options.translate}")
        }
        complete(ticket, note, text, cleaned, options, failed = failed)
    }

    /** Runs on the main thread after Whisper finishes: either delivers raw text immediately and polishes in
     * the background (raw-first), or polishes first off the transcriber thread (Voice-only / left field / other places). */
    private fun handOffPolish(
        ticket: Ticket,
        formatted: String,
        cleaned: String?,
        options: SpeechOptions,
        noteText: String?,
        decodeMs: Long,
        ai: AiOptions,
        terms: List<String>,
    ) {
        if (ticket.cancelled) return
        ticket.warmCancel.cancel()
        val lang = if (options.translate) "en" else options.spoken.code
        val asyncRaw = onPolished != null && !ticket.left && rawFirst()
        if (asyncRaw) {
            aiDiag("dictation: place=$place decode=${decodeMs}ms polish=async chars=${formatted.length} " +
                "model=${ai.model} whisper=${whisperModelTag(options)} terms=${terms.size} translate=${options.translate}")
            completeOnMain(ticket, noteText, formatted, cleaned, options)
            pendingPolish.add(ticket)
            polishExecutor.execute {
                val polishStart = SystemClock.elapsedRealtime()
                val polished = if (ticket.cancelled || ticket.polishCancel.isCancelled) formatted
                else OpenCodeClient.polish(formatted, ai, lang, terms, ticket.polishCancel)
                val polishMs = SystemClock.elapsedRealtime() - polishStart
                aiDiag("polish async: place=$place polish=${polishMs}ms chars=${formatted.length}->${polished.length} " +
                    "model=${ai.model} changed=${polished != formatted}")
                main.post {
                    pendingPolish.remove(ticket)
                    if (ticket.cancelled || ticket.polishCancel.isCancelled || !shouldApplyPolished(formatted, polished)) return@post
                    if (!ticket.inserted) {
                        ticket.text = polished
                    } else if (!ticket.left) {
                        onPolished?.invoke(ticket.job, formatted, polished, cleaned, options, ticket.field)
                    }
                }
            }
        } else {
            pendingPolish.add(ticket)
            polishExecutor.execute {
                val polishStart = SystemClock.elapsedRealtime()
                val polished = if (ticket.cancelled || ticket.polishCancel.isCancelled) formatted
                else OpenCodeClient.polish(formatted, ai, lang, terms, ticket.polishCancel)
                val polishMs = SystemClock.elapsedRealtime() - polishStart
                aiDiag("dictation: place=$place decode=${decodeMs}ms polish=${polishMs}ms " +
                    "chars=${formatted.length}->${polished.length} model=${ai.model} whisper=${whisperModelTag(options)} terms=${terms.size} translate=${options.translate}")
                main.post {
                    pendingPolish.remove(ticket)
                    if (ticket.cancelled) return@post
                    completeOnMain(ticket, noteText, polished, cleaned, options)
                }
            }
        }
    }

    // Transient exclusive audio focus pauses/ducks media while listening, VOICE_RECOGNITION selects Android's
    // speech input path, and API 31 setCommunicationDevice routes connected Bluetooth HFP/BLE headsets.
    // Capture dies before inference starts. No audio or transcript is written to storage.
    @SuppressLint("MissingPermission")
    private fun record(ticket: Ticket) {
        if (ticket.cancelled) return
        aiDiag("record start: place=$place")
        val rate = 16_000
        val block = rate / 25
        val minBuffer = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        check(minBuffer > 0)
        val pcm = ShortArray(rate * 60)
        val audioManager = context.getSystemService(AudioManager::class.java)
        val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build())
            .setOnAudioFocusChangeListener {}
            .build()
        var hasFocus = false
        var routedBt = false
        val record = AudioRecord.Builder()
            .apply { ticket.audio?.let { setContext(it) } }
            .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            // Two seconds, so the reader can fall behind while an earlier dictation transcribes.
            .setBufferSizeInBytes(maxOf(minBuffer, rate * 2 * 2)).build()
        var count = 0
        var voiced = 0
        val edges = SpeechEdges(rate)
        var lastUpdate = 0L
        var recordingStarted = 0L
        val silence = Silenced(rate)
        var silenced = false
        var spoke = false
        val chunker = if (ticket.streamEnabled) StreamingChunker(rate) else null
        val accumulator = if (ticket.streamEnabled) StreamingAccumulator() else null
        try {
            check(record.state == AudioRecord.STATE_INITIALIZED)
            if (!ticket.cancelled && !ticket.finish) {
                hasFocus = runCatching {
                    audioManager?.requestAudioFocus(focusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                }.getOrDefault(false)
                val btComm = runCatching {
                    audioManager?.availableCommunicationDevices?.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET || it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                    }
                }.getOrNull()
                if (btComm != null) {
                    routedBt = runCatching { audioManager?.setCommunicationDevice(btComm) == true }.getOrDefault(false)
                    runCatching {
                        audioManager?.getDevices(AudioManager.GET_DEVICES_INPUTS)?.firstOrNull {
                            it.type == AudioDeviceInfo.TYPE_BLE_HEADSET || it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                        }?.let(record::setPreferredDevice)
                    }
                }
                record.startRecording()
                recordingStarted = SystemClock.uptimeMillis()
                check(record.recordingState == AudioRecord.RECORDSTATE_RECORDING)
                main.post {
                    if (active === ticket && !ticket.finish) {
                        publish(SpeechPhase.Listening)
                        // Labs › Dictation sounds: the microphone is open. What it hears of this is zeroed below.
                        // A start sound still waiting for its set is dropped once the dictation stopped or was discarded,
                        // so it never plays after the microphone closed.
                        if (ticket.sounds) DictationSounds.play(SoundCue.Start,
                            wanted = { active === ticket && !ticket.finish && !ticket.cancelled }) { at -> startPlayed(ticket, at) }
                    } else ticket.startPending = false
                }
            }
            var emptyReads = 0
            while (!ticket.finish && !ticket.cancelled && !silenced && count < pcm.size) {
                val n = record.read(pcm, count, minOf(block, pcm.size - count), AudioRecord.READ_BLOCKING)
                if (n == 0) {
                    if (++emptyReads <= 10) continue
                    if (count > 0) break
                    error("AudioRecord returned 0")
                }
                if (n < 0) {
                    if (count > 0) break
                    error("AudioRecord read error: $n")
                }
                emptyReads = 0
                // The start sound and START_GUARD_EXTRA_MS after it are silence to Whisper (0 with the lab off).
                val muted = startMuteSamples(ticket.startPending, ticket.muteEndsAt, recordingStarted, rate)
                if (count < muted) pcm.fill(0, count, minOf(count + n, muted))
                val heardFrom = maxOf(count, muted)
                if (heardFrom < count + n && silence.block(pcm, heardFrom, count + n)) silenced = true
                var energy = 0.0
                for (i in count until count + n) energy += pcm[i].toDouble() * pcm[i]
                val rms = sqrt(energy / n) / 32768.0
                val isVoiced = rms > VOICE_RMS_THRESHOLD
                if (isVoiced) voiced += n
                edges.block(count, n, isVoiced)
                count += n
                if (chunker != null && accumulator != null && !ticket.finish && !ticket.cancelled && !silenced) {
                    val slice = chunker.onBlock(count - n, n, isVoiced, allowEmit = accumulator.canAcceptChunk())
                    if (slice != null) dispatchStreamChunk(ticket, accumulator, slice, pcm, rate)
                }
                val end = ticket.end
                if (end != null) {
                    if (!spoke && edges.first >= 0) {
                        spoke = true
                        main.post { if (active === ticket && !ticket.cancelled) speaking() }
                    }
                    // The speech ended: stopped as with ✓, which Diagnostics' last dictation counts it as.
                    if (end.reached(edges, count)) { if (ticket.tickAt == 0L) ticket.tickAt = System.nanoTime(); break }
                }
                val now = SystemClock.elapsedRealtime()
                if (now - lastUpdate >= 75) {
                    lastUpdate = now
                    main.post { if (active === ticket && phase == SpeechPhase.Listening) meter(rms.toFloat()) }
                }
            }
        } finally {
            try {
                if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) runCatching { record.stop() }
            } finally {
                try {
                    runCatching { record.release() }
                } finally {
                    if (routedBt) runCatching { audioManager?.clearCommunicationDevice() }
                    if (hasFocus) runCatching { audioManager?.abandonAudioFocusRequest(focusRequest) }
                }
            }
        }
        ticket.stoppedAt = System.nanoTime()
        // Labs › Dictation sounds: the stop sound once the microphone is closed, so the recording never holds it; a
        // dictation whose start sound never played (stopped before the microphone opened) stays silent.
        if (ticket.sounds && !ticket.cancelled) main.post {
            if (ticket.startSounded && !ticket.cancelled) { ticket.stopSoundAt = SystemClock.uptimeMillis(); DictationSounds.play(SoundCue.Stop) }
        }
        ticket.recorded = count
        val span = speechSpan(edges.first, edges.last, count, rate)
        // Only with "setprop log.tag.HexSpeech DEBUG": how much audio arrived, never the audio or its words.
        if (Log.isLoggable(LOG_TAG, Log.DEBUG)) Log.d(LOG_TAG, "captured $count samples, $voiced voiced, kept ${span.first}..${span.last + 1}")
        if (ticket.cancelled) return
        // A muted capture stops at once with its own note, rather than listening on and reading as a quiet room.
        if (silenced) {
            complete(ticket, MIC_MUTED_NOTE, failed = true)
            return
        }
        if (!hasEnoughSpeech(voiced, count, rate)) {
            complete(ticket, "No speech heard")
            return
        }
        // Whisper hears the speech and its margins, at least 1.1 s (zeros after it, as before).
        val kept = span.last + 1 - span.first
        ticket.kept = kept
        val padded = maxOf(kept, rate + rate / 10)
        val trimmed = ShortArray(padded)
        pcm.copyInto(trimmed, 0, span.first, span.last + 1)
        val stoppedNote = if (count == pcm.size) "Stopped at 1 minute" else null
        if (chunker != null && accumulator != null && chunker.emittedCount > 0) {
            val tailAction = chunker.finalSlice(count, edges)
            val tailPcm = if (tailAction is TailAction.Decode) {
                val slice = tailAction.slice
                val len = maxOf(slice.length, rate + rate / 10)
                ShortArray(len).also { pcm.copyInto(it, 0, slice.from, slice.to) }
            } else null
            val tailSlice = (tailAction as? TailAction.Decode)?.slice
            finishStreaming(ticket, accumulator, tailPcm, tailSlice, trimmed, padded, stoppedNote)
        } else {
            transcribe(ticket, trimmed, padded, stoppedNote)
        }
    }
}
