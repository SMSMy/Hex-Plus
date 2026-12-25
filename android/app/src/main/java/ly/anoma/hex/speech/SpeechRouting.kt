package ly.anoma.hex.speech

/** The model a dictation runs on: today's Whisper ([Standard]), Labs › Faster English dictation's Parakeet ([English]),
 * or Hex+'s primary model Cohere Transcribe 2 Nano ([Cohere]). */
internal enum class Engine { Standard, English, Cohere }

/** Primary routing: Cohere Transcribe 2 Nano handles all non-translated dictations (Arabic, English, and Automatic
 * language detection among candidates). Faster English dictation (Labs) takes English-only non-translated single-
 * candidate dictations when enabled. Paste in English (translating) stays with Whisper Standard because Cohere does not
 * translate. Decided from the options captured when the dictation starts. */
internal fun engineFor(options: SpeechOptions): Engine = when {
    options.fastEnglish && options.spoken == DictationLanguage.English && !options.translate && options.candidates.size <= 1 ->
        Engine.English
    !options.translate -> Engine.Cohere
    else -> Engine.Standard
}

/** Parses native `Parakeet.decodeCohere` output: `"<detected_lang_or_empty>\n<transcript>"`. */
internal fun parseCohereOutput(raw: String): Pair<DictationLanguage?, String> {
    val nl = raw.indexOf('\n')
    if (nl < 0) return null to raw.trim()
    return DictationLanguage.matching(raw.substring(0, nl).trim()) to raw.substring(nl + 1).trim()
}

/** Why the faster/primary model couldn't run: no verified file (missing, or failing its SHA-256), Android short of
 * memory for it (before loading it, or its load ran out), or a load that failed otherwise. */
internal enum class Unready { NoFile, LowMemory, LoadFailed }

/** What the faster/primary model did with a dictation. */
internal sealed interface EnglishResult {
    data class Text(val text: String, val detected: DictationLanguage? = null) : EnglishResult
    data class Unavailable(val why: Unready) : EnglishResult
    /** It ran and failed, or the person discarded the dictation while it ran. */
    data object Failed : EnglishResult
}

/** The model that wrote a dictation, for Labs › Diagnostics' last dictation: Whisper Standard, Parakeet English,
 * Cohere Transcribe 2 Nano, or Standard after the primary model couldn't run ([Unready] says why) or failed. */
internal enum class RanOn { Standard, Faster, Cohere, NoFile, LowMemory, LoadFailed, FasterFailed }

/** What Labs › Automatic listens for the language chose for a dictation among [candidates] (the keyboard's language first):
 * the one it was written in ([chosen], an index), each candidate's probability among them and the choice's microseconds.
 * [probabilities] is null when there was one candidate, so nothing was chosen. */
internal class LanguageChoice(val candidates: List<DictationLanguage>, val chosen: Int, val probabilities: List<Double>?,
                              val micros: Long = 0) {
    val language get() = candidates[chosen]
}

/** A dictation's text (null when it failed), the model that wrote it and, with Labs › Automatic listens for the language,
 * what it chose. */
internal data class Decoded(val text: String?, val ran: RanOn = RanOn.Standard, val choice: LanguageChoice? = null) {
    /** A shortage of memory sent it to today's model. */
    val lowMemory get() = ran == RanOn.LowMemory
}

/** Runs the faster/primary model on [pcm] when [engine] says so. When it can't, or it fails, the same audio goes to
 * Whisper Standard, so nothing said is lost; only a dictation the person discarded ([abandoned]) is not tried again. */
internal fun transcribe(
    engine: Engine,
    pcm: ShortArray,
    count: Int,
    abandoned: () -> Boolean,
    english: (ShortArray, Int) -> EnglishResult,
    standard: (ShortArray, Int) -> String?,
    cohere: (ShortArray, Int) -> EnglishResult = { _, _ -> EnglishResult.Unavailable(Unready.NoFile) },
    candidates: List<DictationLanguage> = emptyList(),
): Decoded {
    if (engine == Engine.Standard) return Decoded(standard(pcm, count))
    val run = if (engine == Engine.English) english else cohere
    val successRan = if (engine == Engine.English) RanOn.Faster else RanOn.Cohere
    return when (val result = run(pcm, count)) {
        is EnglishResult.Text -> {
            val detected = result.detected
            val choice = if (engine == Engine.Cohere && detected != null) {
                val idx = candidates.indexOf(detected)
                if (idx >= 0 && candidates.size > 1) LanguageChoice(candidates, idx, null) else null
            } else null
            Decoded(result.text, successRan, choice)
        }
        is EnglishResult.Unavailable -> Decoded(standard(pcm, count), when (result.why) {
            Unready.NoFile -> RanOn.NoFile
            Unready.LowMemory -> RanOn.LowMemory
            Unready.LoadFailed -> RanOn.LoadFailed
        })
        EnglishResult.Failed -> if (abandoned()) Decoded(null, successRan) else Decoded(standard(pcm, count), RanOn.FasterFailed)
    }
}

/** Custom vocabulary for today's model: Whisper's initial prompt, as it has always been. The faster model takes the
 * terms themselves. */
internal fun whisperPrompt(vocabulary: List<String>) = vocabulary.takeIf { it.isNotEmpty() }?.joinToString(", ")

/** A dictation shows one note. The 1-minute stop ([recording]) explains words that are missing, so it wins. */
internal fun dictationNote(recording: String?, engine: String?) = recording ?: engine
