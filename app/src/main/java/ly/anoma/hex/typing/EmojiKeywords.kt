package ly.anoma.hex.typing

import ly.anoma.hex.speech.Spoken

/** Words that name an emoji (Labs › Keyboard › Emoji suggestions), for both English and Arabic.
 * English words match whole words from the generated asset ("smile" -> 😊, "heart" -> ❤️).
 * Arabic words match normalized whole words from "emoji/suggestions-en.txt" curated priority pairs
 * plus tokens parsed from "emoji/search-ar.txt" ("قلب" -> ❤️, "ضحك" -> 😂, "قهوة" -> ☕). */
internal class EmojiKeywords(
    private val words: Map<String, String>,
    private val arabicWords: Map<String, String> = emptyMap(),
) {
    /** [word]'s emoji for a layout/model in [language], or null. Never prefix-matches, so continuing to type keeps the word. */
    fun match(word: String, language: String): String? = when (language) {
        Spoken.English.layoutCode -> lookup(word)
        Spoken.Arabic.layoutCode -> lookupArabic(word)
        else -> null
    }

    private fun lookup(word: String): String? = if (word.isEmpty()) null else words[word.lowercase()]

    private fun lookupArabic(word: String): String? {
        if (word.isEmpty() || arabicWords.isEmpty()) return null
        val norm = ArabicPredictor.normalize(word)
        if (norm.isEmpty()) return null
        arabicWords[norm]?.let { return it }
        if (norm.length >= 5 && norm.startsWith("ال")) return arabicWords[norm.removePrefix("ال")]
        return null
    }

    companion object {
        const val ASSET = "emoji/suggestions-en.txt"

        /** High-precision curated Arabic everyday words, seeded ahead of generic annotation tokens. */
        internal val CURATED_ARABIC: Map<String, String> = linkedMapOf(
            "قلب" to "❤️",
            "حب" to "❤️",
            "ضحك" to "😂",
            "هههه" to "😂",
            "ههههه" to "😂",
            "نار" to "🔥",
            "قهوة" to "☕",
            "قهوه" to "☕",
            "مبروك" to "🎉",
            "شكرا" to "🙏",
            "دعاء" to "🤲",
            "امين" to "🤲",
            "قمر" to "🌙",
            "شمس" to "☀️",
            "مطر" to "🌧️",
            "سفر" to "✈️",
            "طياره" to "✈️",
            "طائرة" to "✈️",
            "سياره" to "🚗",
            "سيارة" to "🚗",
            "فلوس" to "💰",
            "ساعه" to "⏰",
            "ساعة" to "⏰",
            "نجاح" to "👏",
            "ممتاز" to "👏",
            "تمام" to "👍",
            "اوكي" to "👍",
            "حزين" to "😢",
            "زعلان" to "😢",
            "غضب" to "😠",
            "معصب" to "😠",
            "نوم" to "😴",
            "نعسان" to "😴",
            "جوعان" to "🍽️",
            "بيت" to "🏠",
            "كتاب" to "📚",
            "مسجد" to "🕌",
            "عيد" to "🎉",
            "سعيد" to "😊",
            "فرحان" to "😊",
            "بوسه" to "😘",
            "قبلة" to "😘",
            "مريض" to "🤒",
            "هديه" to "🎁",
            "هدية" to "🎁",
            "كيك" to "🎂",
            "مفتاح" to "🔑",
            "قفل" to "🔒",
            "كاميرا" to "📷",
            "جوال" to "📱",
            "لابتوب" to "💻",
            "ورده" to "🌹",
            "وردة" to "🌹",
            "قطه" to "🐱",
            "قطة" to "🐱",
            "اسد" to "🦁",
            "أسد" to "🦁",
            "جمل" to "🐪",
            "نخله" to "🌴",
            "نخلة" to "🌴",
            "بحر" to "🌊",
            "تاج" to "👑",
            "صاروخ" to "🚀",
        )

        private val STOP_TOKENS: Set<String> = setOf(
            "وجه", "يد", "عين", "رجل", "امراه", "شخص", "لون", "رمز", "علامه", "شكل", "شيء",
            "جدا", "كثير", "صغير", "كبير", "احمر", "ازرق", "اخضر", "اصفر", "ابيض", "اسود",
            "برتقالي", "وردي", "بنفسجي", "رمادي", "في", "من", "على", "الى", "عن", "مع",
            "هذا", "هذه", "ذلك", "التي", "الذي", "لان", "لكن", "حتى", "اذا", "كما",
            "بين", "بعد", "قبل", "فوق", "تحت", "امام", "خلف", "عند", "عندما", "بينما",
        ).mapTo(HashSet()) { ArabicPredictor.normalize(it) }

        /** Reads [lines] ("word<TAB>emoji"), skipping comments and blanks. The first spelling wins,
         * so a bad duplicate never changes an established word. [drawable] keeps only emoji the
         * device can draw (the keyboard passes `Paint.hasGlyph`); it defaults to keeping all. */
        fun parse(lines: Sequence<String>, drawable: (String) -> Boolean = { true }): EmojiKeywords {
            val words = HashMap<String, String>(4096)
            for (line in lines) {
                if (line.isEmpty() || line[0] == '#') continue
                val tab = line.indexOf('\t')
                if (tab <= 0 || tab == line.lastIndex) continue
                val emoji = line.substring(tab + 1)
                if (drawable(emoji)) words.putIfAbsent(line.substring(0, tab), emoji)
            }
            return EmojiKeywords(words)
        }

        /** Builds an [EmojiKeywords] from English `suggestions-en.txt` and Arabic `search-ar.txt` lines. */
        fun parse(
            enLines: Sequence<String>,
            arLines: Sequence<String>,
            drawable: (String) -> Boolean = { true },
        ): EmojiKeywords {
            val en = parse(enLines, drawable)
            return EmojiKeywords(en.words, parseArabic(arLines, drawable))
        }

        /** Builds normalized Arabic word -> emoji map from curated pairs and `search-ar.txt` keywords. */
        fun parseArabic(lines: Sequence<String>, drawable: (String) -> Boolean = { true }): Map<String, String> {
            val map = HashMap<String, String>(512)
            val curatedNorm = HashSet<String>()
            for ((rawKey, emoji) in CURATED_ARABIC) {
                if (!drawable(emoji)) continue
                val norm = ArabicPredictor.normalize(rawKey)
                if (norm.length >= 2) {
                    map.putIfAbsent(norm, emoji)
                    if (norm.length >= 4 && !norm.startsWith("ال")) map.putIfAbsent("ال$norm", emoji)
                    curatedNorm.add(norm)
                }
            }
            for (line in lines) {
                if (line.isEmpty() || line[0] == '#') continue
                val tab = line.indexOf('\t')
                if (tab <= 0 || tab == line.lastIndex) continue
                val emoji = line.substring(0, tab)
                if (!drawable(emoji)) continue
                val rest = line.substring(tab + 1)
                val bar = rest.indexOf('|')
                val namePart = (if (bar >= 0) rest.substring(0, bar) else rest).trim()
                val kwPart = if (bar >= 0) rest.substring(bar + 1) else ""
                fun addToken(tok: String) {
                    if (tok.length < 2 || !ArabicPredictor.isArabicWord(tok)) return
                    val norm = ArabicPredictor.normalize(tok)
                    if (norm.length < 2 || norm in STOP_TOKENS) return
                    if (norm.startsWith("ال") && norm.removePrefix("ال") in curatedNorm) return
                    if (norm in curatedNorm) return
                    map.putIfAbsent(norm, emoji)
                }
                if (namePart.isNotEmpty()) addToken(namePart)
                for (tok in kwPart.split(' ', '\t', '\n')) addToken(tok)
            }
            return map
        }
    }
}
