package ly.anoma.hex.typing

import android.content.ContentResolver
import android.content.Context
import android.provider.UserDictionary
import android.util.AtomicFile
import java.io.File
import java.util.Locale
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import org.json.JSONObject

/** Pure JVM Arabic predictive text engine backed by a frequency dictionary (e.g. 44k words), common-phrase
 * continuations (1-word and 2-word boost), dialect lists, imported words, Android personal dictionary and
 * locally learned unigrams/bigrams. */
internal class ArabicPredictor(
    baseDict: List<Pair<String, Int>>,
    phrases: List<List<String>> = emptyList(),
    dialectWords: List<String> = emptyList(),
    importedWords: List<String> = emptyList(),
    personalWords: List<String> = emptyList(),
    learnedWords: Map<String, Int> = emptyMap(),
    initialLearnedBigrams: Map<String, Map<String, Int>> = emptyMap(),
) {
    private class Entry(val norm: String, val display: String, val weight: Int)

    private data class PhraseToken(val display: String, val norm: String, val priority: Int)

    private val entries: Array<Entry>
    private val byNorm = HashMap<String, String>()
    private val twoWordNext = HashMap<String, MutableList<PhraseToken>>()
    private val oneWordNext = HashMap<String, MutableList<PhraseToken>>()
    private val phraseFirstWords = HashMap<String, Int>()
    private val learnedBigrams = HashMap<String, LinkedHashMap<String, Int>>()
    private val extraWords = LinkedHashMap<String, Int>() // norm -> weight (for live learned words)
    private val extraDisplay = HashMap<String, String>() // norm -> display
    private val recentPicks = HashMap<String, Long>() // norm -> timestamp ms

    init {
        val merged = LinkedHashMap<String, Entry>()
        fun putWord(raw: String, weight: Int, preferExistingSpelling: Boolean = false) {
            val display = raw.trim().replace("\u0640", "").trim()
            if (!isArabicWord(display)) return
            val norm = normalize(display)
            if (norm.length < 2) return
            val current = merged[norm]
            if (current == null) {
                merged[norm] = Entry(norm, display, weight)
            } else {
                val bestDisplay = when {
                    preferExistingSpelling -> display
                    current.display == norm && display != norm -> display
                    display == norm && current.display != norm -> current.display
                    else -> current.display
                }
                merged[norm] = Entry(norm, bestDisplay, maxOf(current.weight, weight))
            }
        }
        for ((w, f) in baseDict) putWord(w, f.coerceIn(1, 255))
        for (w in dialectWords) putWord(w, 150)
        for (w in importedWords) {
            if (isArabicWord(w)) {
                val norm = normalize(w)
                // Imported words get a strong boost so the user's own exported dictionary surfaces immediately.
                val existing = merged[norm]?.weight ?: 0
                putWord(w, maxOf(existing + 300, 450), preferExistingSpelling = true)
            }
        }
        for (w in personalWords) {
            if (isArabicWord(w)) {
                val norm = normalize(w)
                val existing = merged[norm]?.weight ?: 0
                putWord(w, maxOf(existing + 350, 500), preferExistingSpelling = true)
            }
        }
        for ((w, count) in learnedWords) {
            if (isArabicWord(w) && count > 0) {
                val norm = normalize(w)
                val existing = merged[norm]?.weight ?: 0
                val boost = minOf(count * 20, 260)
                putWord(w, maxOf(existing + boost, 200 + boost), preferExistingSpelling = true)
            }
        }
        entries = merged.values.sortedWith { a, b ->
            val cmp = a.norm.compareTo(b.norm)
            if (cmp != 0) cmp else b.weight.compareTo(a.weight)
        }.toTypedArray()
        for (e in entries) {
            if (!byNorm.containsKey(e.norm)) byNorm[e.norm] = e.display
        }

        // Phrase continuations (higher index = earlier in phrase gets higher priority).
        val maxPhraseLen = 12
        for (tokens in phrases) {
            val clean = tokens.map { it.trim().replace("\u0640", "") }.filter { isArabicWord(it) }
            if (clean.isNotEmpty()) {
                val firstNorm = normalize(clean[0])
                phraseFirstWords[firstNorm] = (phraseFirstWords[firstNorm] ?: 0) + 20
            }
            if (clean.size < 2) continue
            val norms = clean.map(::normalize)
            for (i in 0 until clean.size - 1) {
                val prio = (maxPhraseLen - i).coerceAtLeast(1)
                val nextTok = PhraseToken(clean[i + 1], norms[i + 1], prio)
                val oneList = oneWordNext.getOrPut(norms[i]) { ArrayList() }
                if (oneList.none { it.norm == nextTok.norm }) oneList.add(nextTok)
                if (i >= 1) {
                    val pairKey = pairKey(norms[i - 1], norms[i])
                    val twoList = twoWordNext.getOrPut(pairKey) { ArrayList() }
                    if (twoList.none { it.norm == nextTok.norm }) twoList.add(nextTok)
                }
            }
        }
        for ((k, l) in oneWordNext) l.sortByDescending { it.priority }
        for ((k, l) in twoWordNext) l.sortByDescending { it.priority }

        for ((prev, nextMap) in initialLearnedBigrams) {
            val pNorm = normalize(prev)
            if (pNorm.isEmpty()) continue
            val copy = LinkedHashMap<String, Int>()
            for ((nxt, c) in nextMap) {
                val nNorm = normalize(nxt)
                if (nNorm.isNotEmpty() && c > 0) {
                    copy[nNorm] = c
                    if (!extraDisplay.containsKey(nNorm)) extraDisplay[nNorm] = nxt
                }
            }
            if (copy.isNotEmpty()) learnedBigrams[pNorm] = copy
        }
    }

    /** Prefix completions ranked by frequency/personal boost/phrase continuation/recent pick. O(log N) binary search. */
    @JvmOverloads
    fun completions(
        prefix: String,
        prev1: String? = null,
        prev2: String? = null,
        limit: Int = 3,
        nowMs: Long = System.currentTimeMillis(),
    ): List<String> {
        if (limit <= 0) return emptyList()
        val cleanPrefix = prefix.trim()
        if (cleanPrefix.isEmpty()) return emptyList()
        val normPrefix = normalize(cleanPrefix)
        if (normPrefix.length < 1) return emptyList()

        val phraseSet = phraseNextSet(prev1, prev2)
        val hasExplicitSpelling = cleanPrefix != normPrefix
        val scored = ArrayList<Pair<Int, String>>(8)

        // 1) Binary search sorted normalized entries for [lo, hi) starting with normPrefix.
        var lo = 0
        var hi = entries.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (entries[mid].norm < normPrefix) lo = mid + 1 else hi = mid
        }
        var i = lo
        val maxScan = 25_000
        var scanned = 0
        while (i < entries.size && scanned < maxScan) {
            val e = entries[i]
            if (!e.norm.startsWith(normPrefix)) break
            if (e.display != cleanPrefix) {
                // Avoid offering a single-char word unless the prefix was explicit spelling.
                if (e.display.length >= 2) {
                    var score = e.weight
                    if (hasExplicitSpelling && e.display.startsWith(cleanPrefix)) score += 40
                    val recentAt = recentPicks[e.norm]
                    if (recentAt != null && nowMs - recentAt in 0L..RECENT_BOOST_MS) score += 30
                    if (phraseSet != null && e.norm in phraseSet) score += 90
                    if (cleanPrefix.length == 1) score = (score * (if (e.norm.length in 2..4) 12 else 8)) / 10
                    val lengthPenalty = (e.display.length - cleanPrefix.length).coerceAtLeast(0) * 2
                    scored.add((score - lengthPenalty) to e.display)
                }
            }
            i++
            scanned++
        }

        // 2) Small live-learned extra words map.
        for ((norm, weight) in extraWords) {
            if (!norm.startsWith(normPrefix)) continue
            val display = extraDisplay[norm] ?: byNorm[norm] ?: norm
            if (display != cleanPrefix && display.length >= 2) {
                // Live-learned words get a strong boost so newly typed words surface immediately.
                var score = 1000 + weight
                if (hasExplicitSpelling && display.startsWith(cleanPrefix)) score += 40
                val recentAt = recentPicks[norm]
                if (recentAt != null && nowMs - recentAt in 0L..RECENT_BOOST_MS) score += 30
                if (phraseSet != null && norm in phraseSet) score += 90
                val lengthPenalty = (display.length - cleanPrefix.length).coerceAtLeast(0) * 2
                scored.add((score - lengthPenalty) to display)
            }
        }

        if (scored.isEmpty()) return emptyList()
        scored.sortWith(compareByDescending<Pair<Int, String>> { it.first }
            .thenBy { it.second.length }
            .thenBy { it.second })
        val out = ArrayList<String>(limit)
        val seen = HashSet<String>()
        for ((_, word) in scored) {
            if (seen.add(word)) {
                out.add(word)
                if (out.size >= limit) break
            }
        }
        return out
    }

    /** Next-word predictions after space: 2-word phrases (+10k) > 1-word phrases (+2k) > learned bigrams > common words. */
    @JvmOverloads
    fun nextWords(
        prev1: String? = null,
        prev2: String? = null,
        limit: Int = 3,
        nowMs: Long = System.currentTimeMillis(),
    ): List<String> {
        if (limit <= 0) return emptyList()
        val p1 = prev1?.takeIf { it.isNotBlank() }?.let(::normalize)
        val p2 = prev2?.takeIf { it.isNotBlank() }?.let(::normalize)
        val scored = LinkedHashMap<String, Pair<Int, String>>() // norm -> (score, display)

        fun offer(norm: String, display: String, score: Int) {
            if (norm.isEmpty() || !isArabicWord(display)) return
            val existing = scored[norm]
            if (existing == null || score > existing.first) scored[norm] = score to display
        }

        if (p1 == null) {
            // Empty field: starter words (from phrases + common Arabic sentence openers).
            for ((norm, bonus) in phraseFirstWords) {
                val display = displayOf(norm)
                var score = bonus + (weightOf(norm) * 2)
                val recentAt = recentPicks[norm]
                if (recentAt != null && nowMs - recentAt in 0L..RECENT_BOOST_MS) score += 30
                offer(norm, display, score)
            }
            for (common in COMMON_STARTERS) {
                val norm = normalize(common)
                offer(norm, displayOf(norm), 600 + weightOf(norm))
            }
        } else {
            // 1) 2-word phrase continuations (+10,000).
            if (p2 != null) {
                twoWordNext[pairKey(p2, p1)]?.forEachIndexed { idx, tok ->
                    offer(tok.norm, tok.display, 10_000 + tok.priority * 100 - idx)
                }
            }
            // 2) 1-word phrase continuations (+2,000).
            oneWordNext[p1]?.forEachIndexed { idx, tok ->
                offer(tok.norm, tok.display, 2_000 + tok.priority * 50 - idx)
            }
            // 3) Learned bigrams for p1: boost min(count, 6) * 25 above generic common-word fallback (+30 recent pick).
            learnedBigrams[p1]?.forEach { (nxtNorm, count) ->
                var score = 500 + minOf(count, 6) * 25 + weightOf(nxtNorm)
                val recentAt = recentPicks[nxtNorm]
                if (recentAt != null && nowMs - recentAt in 0L..RECENT_BOOST_MS) score += 30
                offer(nxtNorm, displayOf(nxtNorm), score)
            }
            // 4) Common Arabic fallback words for next position (في، من، على، إلى، أن، ما).
            COMMON_NEXT.forEachIndexed { idx, w ->
                val norm = normalize(w)
                var score = 100 + weightOf(norm) - idx
                val recentAt = recentPicks[norm]
                if (recentAt != null && nowMs - recentAt in 0L..RECENT_BOOST_MS) score += 30
                offer(norm, displayOf(norm), score)
            }
        }

        return scored.entries
            .sortedWith(compareByDescending<Map.Entry<String, Pair<Int, String>>> { it.value.first }
                .thenBy { it.value.second })
            .map { it.value.second }
            .distinct()
            .take(limit)
    }

    /** Records a typed/picked Arabic word and its previous word in memory for immediate predictions. */
    fun recordWord(word: String, prev1: String?, nowMs: Long = System.currentTimeMillis()) {
        val clean = word.trim()
        if (!isArabicWord(clean)) return
        val norm = normalize(clean)
        if (norm.length < 2) return
        recentPicks[norm] = nowMs
        if (byNorm[norm] == null) {
            extraWords[norm] = (extraWords[norm] ?: 0) + 15
            extraDisplay[norm] = clean
        }
        val p1 = prev1?.trim()?.takeIf { isArabicWord(it) }?.let(::normalize)
        if (!p1.isNullOrEmpty()) {
            val map = learnedBigrams.getOrPut(p1) { LinkedHashMap() }
            map[norm] = (map[norm] ?: 0) + 1
        }
    }

    private fun phraseNextSet(prev1: String?, prev2: String?): Set<String>? {
        val p1 = prev1?.trim()?.takeIf { isArabicWord(it) }?.let(::normalize) ?: return null
        val out = HashSet<String>()
        twoWordNext[pairKey(normalize(prev2 ?: ""), p1)]?.forEach { out.add(it.norm) }
        oneWordNext[p1]?.forEach { out.add(it.norm) }
        return out.takeIf { it.isNotEmpty() }
    }

    private fun displayOf(norm: String): String =
        extraDisplay[norm] ?: byNorm[norm] ?: norm

    private fun weightOf(norm: String): Int {
        extraWords[norm]?.let { return it }
        var lo = 0
        var hi = entries.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (entries[mid].norm < norm) lo = mid + 1 else hi = mid
        }
        return if (lo < entries.size && entries[lo].norm == norm) entries[lo].weight else 0
    }

    private fun pairKey(aNorm: String, bNorm: String) = "$aNorm\u0000$bNorm"

    companion object {
        const val RECENT_BOOST_MS = 20 * 60 * 1000L
        val COMMON_NEXT = listOf("في", "من", "على", "إلى", "أن", "ما")
        val COMMON_STARTERS = listOf("السلام", "مرحبًا", "شكرًا", "إن", "في", "من")

        /** Normalizes Arabic text for matching: strips diacritics & tatweel and unifies hamza/teh marbuta/alef maqsura. */
        fun normalize(text: String): String {
            val sb = StringBuilder(text.length)
            for (c in text) {
                if (isArabicDiacritic(c) || c == '\u0640') continue
                val out = when (c) {
                    'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                    'ة' -> 'ه'
                    'ى' -> 'ي'
                    'ؤ' -> 'و'
                    'ئ' -> 'ي'
                    else -> c
                }
                sb.append(out)
            }
            return sb.toString().lowercase(Locale.ROOT)
        }

        fun isArabicDiacritic(c: Char): Boolean = c in '\u064B'..'\u065F' || c == '\u0670'

        fun isArabicLetter(c: Char): Boolean =
            (c in '\u0621'..'\u063A') || (c in '\u0641'..'\u064A') ||
                (c in '\u0671'..'\u06D3') || c == '\u064B' || isArabicDiacritic(c) || c == '\u0640'

        fun isArabicWord(text: String): Boolean {
            val clean = text.trim().replace("\u0640", "").trim()
            if (clean.length < 2) return false
            var baseLetters = 0
            for (c in clean) {
                if (isArabicDiacritic(c)) continue
                if (!isArabicLetter(c)) return false
                baseLetters++
            }
            return baseLetters >= 2
        }

        /** Contiguous Arabic word at the end of [before] (empty if [before] ends with space/punct). */
        fun trailingWord(before: String): String {
            var i = before.length
            while (i > 0 && isArabicLetter(before[i - 1])) i--
            return before.substring(i)
        }

        /** Extracts `(prev2, prev1)` Arabic words immediately preceding the cursor (skipping trailing partial word + whitespace). */
        fun previousWords(before: String): Pair<String?, String?> {
            var i = before.length
            while (i > 0 && isArabicLetter(before[i - 1])) i--
            // Must have whitespace separator before the current partial word (if any).
            if (i > 0 && !before[i - 1].isWhitespace()) return null to null
            while (i > 0 && before[i - 1].isWhitespace()) i--
            val end1 = i
            while (i > 0 && isArabicLetter(before[i - 1])) i--
            val prev1 = before.substring(i, end1).takeIf { isArabicWord(it) }
            if (prev1 == null) return null to null
            if (i > 0 && !before[i - 1].isWhitespace()) return null to prev1
            while (i > 0 && before[i - 1].isWhitespace()) i--
            val end2 = i
            while (i > 0 && isArabicLetter(before[i - 1])) i--
            val prev2 = before.substring(i, end2).takeIf { isArabicWord(it) }
            return prev2 to prev1
        }

        /** Parses `word<TAB>freq` lines from `dict_ar.txt`. */
        fun parseDict(text: String): List<Pair<String, Int>> {
            val out = ArrayList<Pair<String, Int>>(4096)
            for (raw in text.lineSequence()) {
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) continue
                val tab = line.indexOf('\t')
                if (tab > 0) {
                    val word = line.substring(0, tab).trim()
                    val freq = line.substring(tab + 1).trim().toIntOrNull() ?: 1
                    if (word.isNotEmpty()) out.add(word to freq.coerceIn(1, 255))
                } else {
                    val space = line.lastIndexOf(' ')
                    if (space > 0) {
                        val word = line.substring(0, space).trim()
                        val freq = line.substring(space + 1).trim().toIntOrNull() ?: 1
                        if (word.isNotEmpty()) out.add(word to freq.coerceIn(1, 255))
                    } else {
                        out.add(line to 1)
                    }
                }
            }
            return out
        }

        /** Parses `phrases_ar.txt`: one phrase per non-empty line, tokenized into Arabic words. */
        fun parsePhrases(text: String): List<List<String>> {
            val out = ArrayList<List<String>>()
            for (raw in text.lineSequence()) {
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) continue
                val tokens = line.split(Regex("\\s+")).filter { it.isNotEmpty() }
                if (tokens.isNotEmpty()) out.add(tokens)
            }
            return out
        }

        /** Parses space/newline-separated dialect word lists (`dialect_*.txt`). */
        fun parseDialectWords(text: String): List<String> =
            text.split(Regex("[\\s,;]+")).mapNotNull { ImportedWords.word(it) }

        /** Reads Arabic entries from Android's personal dictionary (`UserDictionary.Words`). */
        fun readUserDictionaryArabic(resolver: ContentResolver): List<String> {
            val out = ArrayList<String>()
            runCatching {
                resolver.query(
                    UserDictionary.Words.CONTENT_URI,
                    arrayOf(UserDictionary.Words.WORD, UserDictionary.Words.LOCALE),
                    null, null, null,
                )?.use { cursor ->
                    while (cursor.moveToNext() && out.size < 4_000) {
                        val locale = cursor.getString(1)
                        if (!locale.isNullOrEmpty()) {
                            val lang = locale.substringBefore('_').substringBefore('-').lowercase(Locale.ROOT)
                            if (lang != "ar") continue
                        }
                        val w = cursor.getString(0)?.trim()?.let(ImportedWords::word) ?: continue
                        if (isArabicWord(w)) out.add(w)
                    }
                }
            }
            return out
        }
    }
}

/** Persists locally learned Arabic unigrams and bigrams in noBackupFilesDir (excluded from backups, bounded,
 * never records password/incognito fields). */
internal object ArabicLearnedStore {
    private const val FILE = "ar-learned.json"
    private const val MAX_UNIGRAMS = 4_000
    private const val MAX_BIGRAMS_PER_WORD = 16
    private const val MAX_TOTAL_BIGRAMS = 8_000

    data class Data(
        val words: Map<String, Int>,
        val bigrams: Map<String, Map<String, Int>>,
    ) {
        val totalEntries: Int get() = words.size + bigrams.values.sumOf { it.size }
    }

    private val executor: Executor = Executors.newSingleThreadExecutor { Thread(it, "Hex Arabic learning").apply { isDaemon = true } }
    @Volatile private var cache: Data? = null
    private val lock = Any()

    private fun file(context: Context) = File(context.applicationContext.noBackupFilesDir, FILE)

    private fun load(context: Context): Data {
        cache?.let { return it }
        val loaded = runCatching {
            val f = file(context)
            if (!f.isFile) return@runCatching Data(emptyMap(), emptyMap())
            val root = JSONObject(f.readText())
            val words = LinkedHashMap<String, Int>()
            root.optJSONObject("words")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val n = ArabicPredictor.normalize(k)
                    val c = obj.optInt(k, 0)
                    if (n.length >= 2 && c > 0) words[n] = c
                }
            }
            val bigrams = LinkedHashMap<String, MutableMap<String, Int>>()
            root.optJSONObject("bigrams")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val rawKey = keys.next()
                    val p = ArabicPredictor.normalize(rawKey)
                    val inner = obj.optJSONObject(rawKey) ?: continue
                    val map = LinkedHashMap<String, Int>()
                    val ik = inner.keys()
                    while (ik.hasNext()) {
                        val rawInner = ik.next()
                        val n = ArabicPredictor.normalize(rawInner)
                        val c = inner.optInt(rawInner, 0)
                        if (n.length >= 2 && c > 0) map[n] = c
                    }
                    if (p.isNotEmpty() && map.isNotEmpty()) bigrams[p] = map
                }
            }
            Data(words, bigrams)
        }.getOrDefault(Data(emptyMap(), emptyMap()))
        cache = loaded
        return loaded
    }

    fun read(context: Context): Data = synchronized(lock) { load(context) }

    fun count(context: Context): Int = read(context).totalEntries

    /** Records [word] following [prev1] (if any) off the main thread, updating in-memory state immediately. */
    fun record(context: Context, word: String, prev1: String?) {
        val wNorm = ArabicPredictor.normalize(word.trim())
        if (wNorm.length < 2) return
        val pNorm = prev1?.trim()?.takeIf(ArabicPredictor::isArabicWord)?.let(ArabicPredictor::normalize)?.takeIf { it.isNotEmpty() }
        val app = context.applicationContext
        synchronized(lock) {
            val cur = load(app)
            val words = LinkedHashMap(cur.words)
            words[wNorm] = (words[wNorm] ?: 0) + 1
            val trimmedWords = if (words.size > MAX_UNIGRAMS) {
                LinkedHashMap<String, Int>().apply {
                    words.entries.sortedByDescending { it.value }.take(MAX_UNIGRAMS).forEach { put(it.key, it.value) }
                }
            } else words

            val bigrams = LinkedHashMap<String, MutableMap<String, Int>>()
            cur.bigrams.forEach { (k, v) -> bigrams[k] = LinkedHashMap(v) }
            if (pNorm != null) {
                val inner = bigrams.getOrPut(pNorm) { LinkedHashMap() }
                inner[wNorm] = (inner[wNorm] ?: 0) + 1
                if (inner.size > MAX_BIGRAMS_PER_WORD) {
                    val trimmed = inner.entries.sortedByDescending { it.value }.take(MAX_BIGRAMS_PER_WORD)
                    inner.clear(); trimmed.forEach { inner[it.key] = it.value }
                }
                val total = bigrams.values.sumOf { it.size }
                if (total > MAX_TOTAL_BIGRAMS) {
                    // Drop rarest pairs globally to stay bounded.
                    val all = bigrams.flatMap { (p, m) -> m.map { (n, c) -> Triple(p, n, c) } }
                        .sortedByDescending { it.third }.take(MAX_TOTAL_BIGRAMS)
                    bigrams.clear()
                    for ((p, n, c) in all) bigrams.getOrPut(p) { LinkedHashMap() }[n] = c
                }
            }
            val next = Data(trimmedWords, bigrams)
            cache = next
            executor.execute { runCatching { writeSnapshot(app, next) } }
        }
    }

    fun clear(context: Context) {
        val app = context.applicationContext
        synchronized(lock) {
            cache = Data(emptyMap(), emptyMap())
            executor.execute { runCatching { file(app).delete() } }
        }
    }

    private fun writeSnapshot(context: Context, data: Data) {
        if (data.totalEntries == 0) {
            file(context).delete()
            return
        }
        val wordsObj = JSONObject()
        for ((k, v) in data.words) wordsObj.put(k, v)
        val bigramsObj = JSONObject()
        for ((p, inner) in data.bigrams) {
            val o = JSONObject()
            for ((k, v) in inner) o.put(k, v)
            bigramsObj.put(p, o)
        }
        val json = JSONObject().put("words", wordsObj).put("bigrams", bigramsObj).toString()
        val f = AtomicFile(file(context))
        val out = f.startWrite()
        try {
            out.write(json.toByteArray(Charsets.UTF_8))
            f.finishWrite(out)
        } catch (t: Throwable) {
            f.failWrite(out)
            throw t
        }
    }
}
