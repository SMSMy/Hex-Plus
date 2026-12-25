package ly.anoma.hex.speech

/** Faster English dictation (Labs) and optional Arabic model (Cohere Transcribe 2 Nano) through transcribe.cpp, in
 * libhexenglish.so, which is loaded the first time either switch is used, so never while both are off. */
internal object Parakeet {
    init { System.loadLibrary("hexenglish") }
    /** A session, or 0 when it failed ([outOfMemory] says whether memory was why). */
    external fun load(file: String, threads: Int): Long
    external fun outOfMemory(): Boolean
    external fun free(handle: Long)
    /** UTF-8: the text, then one "start\tend\tword" line per word (ms), or null when it failed or [abort] stopped it.
     * [vocabulary] is the person's own words, in order. */
    external fun decode(handle: Long, pcm: ShortArray, count: Int, vocabulary: Array<String>?, job: Long): ByteArray?
    /** Cohere Transcribe 2 Nano (primary model) through transcribe.cpp: UTF-8 `"<detected_lang>\n<text>"` (or null
     * when failed/aborted). [language] is one explicit code ("ar", "en") or comma-separated allowed languages ("ar,en")
     * for automatic detection. [clean] removes fillers, repetitions and false starts inside the model. */
    external fun decodeCohere(handle: Long, pcm: ShortArray, count: Int, language: String, clean: Boolean, job: Long): ByteArray?
    external fun abort(job: Long)
}
