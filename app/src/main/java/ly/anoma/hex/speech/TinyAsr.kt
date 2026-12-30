package ly.anoma.hex.speech

import ly.anoma.hex.words.Json

/** JNI bridge to libhextinyasr.so (dkaraush/tinyasr, Apache-2.0) and pure-JVM JSON chunk parser.
 * Strict single-language rule: [decode] accepts exactly one language code ("ar" or "en"), never a list.
 * For Automatic AR/EN, call [detectLanguage] with "ar,en" first and pass the chosen code to [decode]. */
internal object TinyAsr {
    init {
        System.loadLibrary("hextinyasr")
    }

    external fun load(asrPath: String, vadPath: String, threads: Int): Long
    external fun free(handle: Long)
    external fun loadLid(lidPath: String, vadPath: String, threads: Int): Long
    external fun freeLid(handle: Long)
    external fun detectLanguage(lidHandle: Long, pcm: ShortArray, count: Int, candidates: String): String?
    external fun decode(handle: Long, pcm: ShortArray, count: Int, language: String, beam: Int, job: Long): ByteArray?
    external fun abort(job: Long)
}

/** Parses newline-separated JSON arrays emitted by `tinyasr_file_next` (`[{"text":"...",...,"join":true}]`)
 * into clean transcript text. Pure JVM so it can be unit-tested without Android or native libraries. */
internal fun parseTinyAsrFileChunks(raw: String): String {
    if (raw.isBlank()) return ""
    val out = StringBuilder()
    for (line in raw.lineSequence()) {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed == "[]") continue
        val parsed = AiJson.parseArray(trimmed) ?: continue
        for (item in parsed.items) {
            val obj = item as? Json.Obj ?: continue
            val text = obj.str("text") ?: continue
            if (text.isEmpty()) continue
            val join = (obj.members["join"] as? Json.Bool)?.value == true
            if (out.isNotEmpty() && !join) out.append(' ')
            out.append(text)
        }
    }
    return out.toString().trim()
}
