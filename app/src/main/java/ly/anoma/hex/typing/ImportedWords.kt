package ly.anoma.hex.typing

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream
import ly.anoma.hex.words.Json
import ly.anoma.hex.words.JsonRefusal
import ly.anoma.hex.words.StrictJson

/** Keyboard word import: imports personal words from SwiftKey (ZIP `sync_words.json` / JSON), Gboard
 * (`dictionary.txt` / tab-separated `shortcut\tword\tlocale` or ZIP), or plain word lists — supporting both
 * Arabic and English — and keeps them on this phone beside Android's personal dictionary. */
internal object ImportedWords {
    /** The most a file (or a ZIP's word list) may be. */
    const val MAX_BYTES = 16 * 1024 * 1024
    /** The most entries Hex reads in a ZIP export. */
    const val MAX_ZIP_ENTRIES = 64
    /** The most total uncompressed bytes Hex inflates while scanning a ZIP export. */
    const val MAX_TOTAL_UNZIPPED = 32 * 1024 * 1024
    /** The most words Hex keeps. */
    const val LIMIT = 50_000
    /** Upper bound on unique parsed candidates kept before merge (bounds memory on huge exports). */
    private const val MAX_CANDIDATES = LIMIT * 2

    /** What one import did: words new to Hex, words it already had, and new words left out because the
     * list was full. */
    data class Result(val words: List<String>, val added: Int, val already: Int, val full: Int)

    /** The words in a SwiftKey / Gboard / plain export. Null when the file holds none Hex can read. */
    fun parse(bytes: ByteArray): List<String>? = if (isZip(bytes)) zip(bytes) else text(bytes)

    private fun isZip(bytes: ByteArray) = bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()

    /** A file's words read as JSON, Gboard dictionary, or plain text, never as a ZIP: a ZIP inside one holds no words. */
    private fun text(bytes: ByteArray): List<String>? {
        if (isZip(bytes)) return null
        val text = bytes.decodeToString().removePrefix("\uFEFF")
        val first = text.firstOrNull { !it.isWhitespace() }
        val words = if (first == '{' || first == '[') json(text) ?: return null
        else if (looksLikeGboard(text)) gboard(text)
        else plain(text)
        return words.takeIf { it.isNotEmpty() }
    }

    private fun zip(bytes: ByteArray): List<String>? {
        var gboardFallback: List<String>? = null
        var firstTxtFallback: List<String>? = null
        var entryCount = 0
        var totalUnzipped = 0L
        val discard = ByteArray(8 * 1024)
        return try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entryCount++
                    if (entryCount > MAX_ZIP_ENTRIES) return null
                    if (entry.isDirectory) continue
                    val remainingLong = MAX_TOTAL_UNZIPPED - totalUnzipped
                    if (remainingLong <= 0L) return null
                    val budget = minOf(MAX_BYTES.toLong(), remainingLong).toInt()
                    val name = entry.name.substringAfterLast('/')
                    when {
                        name.equals("sync_words.json", ignoreCase = true) -> {
                            val data = bounded(zip, budget) ?: return null
                            totalUnzipped += data.size
                            text(data)?.let { return it }
                        }
                        name.equals("dictionary.txt", ignoreCase = true) -> {
                            val data = bounded(zip, budget) ?: return null
                            totalUnzipped += data.size
                            gboard(data.decodeToString().removePrefix("\uFEFF"))
                                .takeIf { it.isNotEmpty() }?.let { return it }
                        }
                        name.endsWith(".txt", ignoreCase = true) && firstTxtFallback == null -> {
                            val data = bounded(zip, budget) ?: return null
                            totalUnzipped += data.size
                            val txt = data.decodeToString().removePrefix("\uFEFF")
                            val isGboard = looksLikeGboard(txt)
                            val parsed = if (isGboard) gboard(txt) else plain(txt)
                            if (parsed.isNotEmpty()) {
                                if (gboardFallback == null && isGboard) gboardFallback = parsed
                                firstTxtFallback = parsed
                            }
                        }
                        else -> {
                            // Explicitly drain skipped entries against the total unzipped budget so
                            // advancing via nextEntry cannot silently inflate gigabytes.
                            while (true) {
                                val read = zip.read(discard)
                                if (read < 0) break
                                totalUnzipped += read
                                if (totalUnzipped > MAX_TOTAL_UNZIPPED) return null
                            }
                        }
                    }
                }
            }
            gboardFallback ?: firstTxtFallback
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /** All of [input], or null past [MAX_BYTES]. Kept as a 1-arg overload for `ImportedWords::bounded`. */
    internal fun bounded(input: InputStream): ByteArray? = bounded(input, MAX_BYTES)

    /** All of [input], or null past [maxBytes]. */
    internal fun bounded(input: InputStream, maxBytes: Int): ByteArray? {
        if (maxBytes <= 0) return null
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(minOf(64 * 1024, maxBytes))
        while (true) {
            val count = input.read(buffer)
            if (count < 0) return out.toByteArray()
            if (out.size().toLong() + count > maxBytes) return null
            out.write(buffer, 0, count)
        }
    }

    private fun json(text: String): List<String>? {
        val value = try { StrictJson.parse(text, maxDepth = 4) } catch (_: JsonRefusal) { return null }
        val terms = when (value) {
            is Json.Obj -> value.members["terms"] as? Json.Arr ?: return null
            is Json.Arr -> value
            else -> return null
        }
        val out = LinkedHashSet<String>()
        for (item in terms.items) {
            if (out.size >= MAX_CANDIDATES) break
            val raw = (item as? Json.Str)?.value?.trim() ?: continue
            word(raw)?.let { out.add(it) }
        }
        return out.toList()
    }

    /** Gboard's Personal Dictionary export starts with `# Gboard Dictionary version:1` and uses tab-separated
     * `<shortcut>\t<word>\t<locale>` lines. Plain TSV/CSV files with 3+ columns also work. */
    private fun looksLikeGboard(text: String): Boolean =
        text.lineSequence().take(12).any { line ->
            val trimmed = line.trimStart()
            trimmed.startsWith("# Gboard Dictionary", ignoreCase = true) ||
                (!trimmed.startsWith("#") && trimmed.contains('\t') && trimmed.split('\t', limit = 4).size >= 3)
        }

    private fun gboard(text: String): List<String> {
        val out = LinkedHashSet<String>()
        for (raw in text.lineSequence()) {
            if (out.size >= MAX_CANDIDATES) break
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val cols = line.split('\t', limit = 4)
            if (cols.size >= 2) {
                // Gboard columns: shortcut, word, locale (e.g. "ar", "ar-SA", "en-US", or may be empty).
                val shortcut = cols[0].trim()
                val wordCol = cols[1].trim()
                addCandidate(out, wordCol)
                if (shortcut != wordCol && !isLocaleToken(shortcut)) addCandidate(out, shortcut)
            } else {
                addCandidate(out, line)
            }
        }
        return out.toList()
    }

    private fun addCandidate(out: MutableSet<String>, raw: String) {
        if (out.size >= MAX_CANDIDATES) return
        word(raw)?.let { out.add(it) }
    }

    private fun isLocaleToken(token: String): Boolean {
        val parts = token.split('-', '_')
        if (parts.isEmpty() || parts[0].length !in 2..3) return false
        return parts[0].all { it in 'a'..'z' || it in 'A'..'Z' } &&
            parts.drop(1).all { part -> part.length in 2..4 && part.all { it.isLetterOrDigit() } }
    }

    // Stream tokens without Regex.split so large repeated/whitespace-heavy files cannot blow up memory.
    private fun plain(text: String): List<String> {
        val out = LinkedHashSet<String>()
        val n = text.length
        var i = 0
        while (i < n && out.size < MAX_CANDIDATES) {
            while (i < n && isPlainSeparator(text[i])) i++
            val start = i
            while (i < n && !isPlainSeparator(text[i])) i++
            val len = i - start
            if (len in 2..256) {
                word(text.substring(start, i))?.let { out.add(it) }
            }
        }
        return out.toList()
    }

    private fun isPlainSeparator(c: Char): Boolean = c.isWhitespace() || c == ',' || c == ';'

    /** The word as Hex keeps it (a curly apostrophe made straight, tatweel removed), or null when it isn't a single word.
     * Supports Arabic words with optional combining diacritics as well as English/Latin words. */
    fun word(text: String): String? {
        val w = text.trim()
            .replace('\u2019', '\'')
            .replace("\u0640", "")
            .trim()
        if (w.length !in 2..TypingWord.MAX_LENGTH) return null
        if (w.any { !isWordChar(it) }) return null
        return w.takeIf { it.count(Char::isLetter) >= 2 }
    }

    private fun isWordChar(c: Char): Boolean =
        c.isLetter() || c == '\'' || isArabicMark(c)

    internal fun isArabicMark(c: Char): Boolean =
        c in '\u064B'..'\u065F' || c == '\u0670'

    /** [incoming] added to [existing], which stays as it is: one copy of each word whatever its case, a
     * lowercase spelling preferred among the new ones (so learned sentence starts don't force capitals),
     * up to [LIMIT]. */
    fun merge(existing: List<String>, incoming: List<String>): Result {
        val have = existing.mapTo(HashSet()) { it.lowercase() }
        val chosen = LinkedHashMap<String, String>()
        for (w in incoming) {
            val lower = w.lowercase()
            if (lower in have) continue
            val before = chosen[lower]
            if (before == null || (w == lower && before != lower)) chosen[lower] = w
        }
        val already = incoming.map { it.lowercase() }.distinct().count { it in have }
        val room = (LIMIT - existing.size).coerceAtLeast(0)
        val added = chosen.values.take(room)
        return Result(existing + added, added.size, already, chosen.size - added.size)
    }

    private data class Cached(val path: String, val lastModified: Long, val length: Long, val words: List<String>)
    private var cached: Cached? = null

    private fun file(context: android.content.Context) = File(context.filesDir, "imported-words.txt")

    /** The imported words, one per line; none when nothing was imported or the file can't be read.
     * Memoized by `(lastModified, length)` so learning a personal word doesn't re-parse 50,000 lines. */
    fun read(context: android.content.Context): List<String> = read(file(context))

    @Synchronized internal fun read(file: File): List<String> = try {
        if (!file.isFile) {
            if (cached?.path == file.path) cached = null
            emptyList()
        } else {
            val lastModified = file.lastModified()
            val length = file.length()
            val hit = cached
            if (hit != null && hit.path == file.path && hit.lastModified == lastModified && hit.length == length) {
                hit.words
            } else {
                val words = file.useLines { lines ->
                    var first = true
                    lines.map { raw ->
                        if (first) { first = false; raw.removePrefix("\uFEFF") } else raw
                    }.mapNotNull(::word).take(LIMIT).toList()
                }
                cached = Cached(file.path, lastModified, length, words)
                words
            }
        }
    } catch (_: Exception) { emptyList() }

    /** Saves [words] and tells the keyboard, which reads them again. */
    fun save(context: android.content.Context, words: List<String>) {
        val kept = words.mapNotNull(::word).take(LIMIT)
        val target = file(context)
        val temp = File(context.filesDir, "imported-words.tmp")
        temp.writeText(kept.joinToString("\n"))
        if (!temp.renameTo(target)) {
            val deleted = !target.exists() || target.delete()
            if (!deleted || !temp.renameTo(target)) {
                temp.delete()
                throw IOException("Failed to replace imported words file")
            }
        }
        synchronized(this) {
            cached = Cached(target.path, target.lastModified(), target.length(), kept)
        }
        changed(context, kept.size)
    }

    fun clear(context: android.content.Context) {
        val target = file(context)
        target.delete()
        synchronized(this) { if (cached?.path == target.path) cached = null }
        changed(context, 0)
    }

    /** How many words are kept, as saved with them, so Settings never reads the list to show it. */
    fun count(context: android.content.Context) = prefs(context).getInt(TypingPreferences.IMPORTED_WORDS_COUNT, 0)

    private fun prefs(context: android.content.Context) = context.getSharedPreferences("typing", android.content.Context.MODE_PRIVATE)

    private fun changed(context: android.content.Context, count: Int) {
        val prefs = prefs(context)
        prefs.edit().putInt(TypingPreferences.IMPORTED_WORDS_COUNT, count)
            .putInt(TypingPreferences.IMPORTED_WORDS, prefs.getInt(TypingPreferences.IMPORTED_WORDS, 0) + 1).apply()
    }
}
