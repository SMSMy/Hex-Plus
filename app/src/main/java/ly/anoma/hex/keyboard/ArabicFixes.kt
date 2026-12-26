package ly.anoma.hex.keyboard

import ly.anoma.hex.typing.ArabicPredictor
import ly.anoma.hex.typing.Correction

/** Opt-in, reversible light Arabic orthography & common typo fixer.
 * Strictly lookup-based (plus bounded noun prefixes) to keep false positives near zero; never touches
 * diacritics, Quranic markers, 1-letter tokens, standalone "الي"/"علي"/"ان"/"ام", or non-Arabic text. */
internal object ArabicFixes {
    private data class Entry(val replacement: String, val nounPrefixes: Boolean = false)

    private val EXACT: Map<String, String> = mapOf(
        // Unambiguous hamza words
        "انا" to "أنا", "انت" to "أنت", "انتي" to "أنتي", "انتم" to "أنتم", "انتما" to "أنتما", "انتن" to "أنتن",
        "الى" to "إلى", "اذا" to "إذا", "اذن" to "إذن", "او" to "أو",
        "ايضا" to "أيضًا", "ايضاً" to "أيضًا", "اكثر" to "أكثر", "اقل" to "أقل", "افضل" to "أفضل",
        "احسن" to "أحسن", "اكبر" to "أكبر", "اصغر" to "أصغر", "اسهل" to "أسهل", "اصعب" to "أصعب",
        "اسرع" to "أسرع", "ابعد" to "أبعد", "اقرب" to "أقرب", "اخر" to "آخر", "اخرى" to "أخرى",
        "اول" to "أول", "اولى" to "أولى", "اولا" to "أولًا", "احد" to "أحد", "احدى" to "إحدى",
        "اخي" to "أخي", "اختي" to "أختي", "امي" to "أمي", "ابي" to "أبي",
        "اهلا" to "أهلًا", "اهلاً" to "أهلًا", "اسف" to "آسف", "اكيد" to "أكيد", "الان" to "الآن",
        "امس" to "أمس", "اين" to "أين", "ايه" to "إيه",
        "اريد" to "أريد", "احب" to "أحب", "اعرف" to "أعرف", "اعتقد" to "أعتقد", "اتمنى" to "أتمنى",
        "اتوقع" to "أتوقع", "اشكر" to "أشكر", "اشكرك" to "أشكرك", "استطيع" to "أستطيع", "احتاج" to "أحتاج",
        "اخبار" to "أخبار", "اخبارك" to "أخبارك", "امور" to "أمور", "امورك" to "أمورك", "اشياء" to "أشياء",
        "اسبوع" to "أسبوع", "اشهر" to "أشهر", "ايام" to "أيام", "اوقات" to "أوقات", "اماكن" to "أماكن",
        "اسماء" to "أسماء", "افكار" to "أفكار", "اهداف" to "أهداف", "اسباب" to "أسباب", "امثلة" to "أمثلة",
        "اسئلة" to "أسئلة", "اجوبة" to "أجوبة", "اجابة" to "إجابة", "اضافة" to "إضافة", "اعلان" to "إعلان",
        "ارسال" to "إرسال", "اعداد" to "إعداد", "اعدادات" to "إعدادات", "انترنت" to "إنترنت", "انجليزي" to "إنجليزي",
        "اسلام" to "إسلام", "امكانية" to "إمكانية", "انتاج" to "إنتاج", "ادارة" to "إدارة", "اشارة" to "إشارة",
        "اعادة" to "إعادة", "اقامة" to "إقامة", "اثبات" to "إثبات", "احصاء" to "إحصاء", "اعجاب" to "إعجاب",
        "انجاز" to "إنجاز", "انذار" to "إنذار", "انسان" to "إنسان", "اطفال" to "أطفال", "اصدقاء" to "أصدقاء",
        "اهل" to "أهل", "ابناء" to "أبناء", "ارقام" to "أرقام", "الوان" to "ألوان", "انواع" to "أنواع",
        "اشكال" to "أشكال", "اعمال" to "أعمال", "اسعار" to "أسعار", "اراء" to "آراء", "امال" to "آمال",
        "الام" to "آلام", "اثار" to "آثار", "افاق" to "آفاق", "احيان" to "أحيان",
        "احيانا" to "أحيانًا", "ابدا" to "أبدًا", "غالبا" to "غالبًا", "دائما" to "دائمًا", "شكرا" to "شكرًا",
        "عفوا" to "عفوًا", "مرحبا" to "مرحبًا", "جدا" to "جدًا", "طبعا" to "طبعًا", "فعلا" to "فعلًا",
        "حقا" to "حقًا", "مثلا" to "مثلًا", "تقريبا" to "تقريبًا", "حاليا" to "حاليًا", "سابقا" to "سابقًا",
        "لاحقا" to "لاحقًا", "مؤخرا" to "مؤخرًا", "اخيرا" to "أخيرًا",
        // Common spelling / compound / alif maqsura fixes
        "انشالله" to "إن شاء الله", "انشاءالله" to "إن شاء الله",
        "مشاءالله" to "ما شاء الله", "ماشاءالله" to "ما شاء الله",
        "لاكن" to "لكن", "هاذا" to "هذا", "هاذه" to "هذه", "هاذي" to "هذه", "هولاء" to "هؤلاء",
        "اللذي" to "الذي", "اللتي" to "التي",
        "فى" to "في", "حتي" to "حتى", "متي" to "متى", "لدي" to "لدى", "مدي" to "مدى",
        "مستشفي" to "مستشفى", "محتوي" to "محتوى", "معني" to "معنى", "مبني" to "مبنى", "مقهي" to "مقهى",
        // Taa marbuta typos
        "بصراحه" to "بصراحة", "مدرسه" to "مدرسة", "جامعه" to "جامعة", "مدينه" to "مدينة", "دوله" to "دولة",
        "شركه" to "شركة", "حكومه" to "حكومة", "عائله" to "عائلة", "اسره" to "أسرة", "غرفه" to "غرفة",
        "سياره" to "سيارة", "طائره" to "طائرة", "فكره" to "فكرة", "صوره" to "صورة", "قصه" to "قصة",
        "كلمه" to "كلمة", "جمله" to "جملة", "صفحه" to "صفحة", "رساله" to "رسالة", "مكالمه" to "مكالمة",
        "محادثه" to "محادثة", "مشكله" to "مشكلة", "طريقه" to "طريقة", "خطوه" to "خطوة", "لحظه" to "لحظة",
        "دقيقه" to "دقيقة", "ساعه" to "ساعة", "ليله" to "ليلة", "سنه" to "سنة", "مره" to "مرة",
        "حياه" to "حياة", "قناه" to "قناة", "صلاه" to "صلاة", "زكاه" to "زكاة", "هديه" to "هدية",
        "رحله" to "رحلة", "اجازه" to "إجازة", "وظيفه" to "وظيفة", "مهنه" to "مهنة", "تجربه" to "تجربة",
        "نتيجه" to "نتيجة", "بدايه" to "بداية", "نهايه" to "نهاية", "حاله" to "حالة", "مساحه" to "مساحة",
        "سرعه" to "سرعة", "قوه" to "قوة", "فرصه" to "فرصة", "خدمه" to "خدمة", "جوده" to "جودة",
        "نسخه" to "نسخة", "لوحه" to "لوحة", "شاشه" to "شاشة", "بطاريه" to "بطارية", "صحه" to "صحة",
        "عافيه" to "عافية", "بركه" to "بركة", "نعمه" to "نعمة", "رحمه" to "رحمة", "حكمه" to "حكمة",
        "معلومه" to "معلومة", "حقيقه" to "حقيقة", "طبيعه" to "طبيعة", "بيئه" to "بيئة", "مكتبه" to "مكتبة",
        "حديقه" to "حديقة", "قهوه" to "قهوة", "شوكولاته" to "شوكولاتة", "وجبه" to "وجبة",
    )

    /** Safe nouns/particles that can carry standard Arabic proclitics (ال / وال / بال / كال / فال / لل / و / ف / ب / ك / ل). */
    private val PREFIXABLE: Map<String, String> = mapOf(
        "اول" to "أول", "اخر" to "آخر", "اخرى" to "أخرى",
        "اكثر" to "أكثر", "اقل" to "أقل", "افضل" to "أفضل", "احسن" to "أحسن", "اكبر" to "أكبر", "اصغر" to "أصغر",
        "اسهل" to "أسهل", "اصعب" to "أصعب", "اسرع" to "أسرع", "ابعد" to "أبعد", "اقرب" to "أقرب",
        "احد" to "أحد", "احدى" to "إحدى", "اخبار" to "أخبار", "اخبارك" to "أخبارك", "امور" to "أمور",
        "امورك" to "أمورك", "اشياء" to "أشياء", "اسبوع" to "أسبوع", "اشهر" to "أشهر", "ايام" to "أيام",
        "اوقات" to "أوقات", "اماكن" to "أماكن", "اسماء" to "أسماء", "افكار" to "أفكار", "اهداف" to "أهداف",
        "اسباب" to "أسباب", "امثلة" to "أمثلة", "اسئلة" to "أسئلة", "اجوبة" to "أجوبة", "اجابة" to "إجابة",
        "اضافة" to "إضافة", "اعلان" to "إعلان", "ارسال" to "إرسال", "اعداد" to "إعداد", "اعدادات" to "إعدادات",
        "انترنت" to "إنترنت", "انجليزي" to "إنجليزي", "اسلام" to "إسلام", "امكانية" to "إمكانية", "انتاج" to "إنتاج",
        "ادارة" to "إدارة", "اشارة" to "إشارة", "اعادة" to "إعادة", "اقامة" to "إقامة", "اثبات" to "إثبات",
        "احصاء" to "إحصاء", "اعجاب" to "إعجاب", "انجاز" to "إنجاز", "انذار" to "إنذار", "انسان" to "إنسان",
        "اطفال" to "أطفال", "اصدقاء" to "أصدقاء", "اهل" to "أهل", "ابناء" to "أبناء", "ارقام" to "أرقام",
        "الوان" to "ألوان", "انواع" to "أنواع", "اشكال" to "أشكال", "اعمال" to "أعمال", "اسعار" to "أسعار",
        "احيان" to "أحيان", "مدرسه" to "مدرسة", "جامعه" to "جامعة", "مدينه" to "مدينة", "دوله" to "دولة",
        "شركه" to "شركة", "حكومه" to "حكومة", "عائله" to "عائلة", "اسره" to "أسرة", "غرفه" to "غرفة",
        "سياره" to "سيارة", "طائره" to "طائرة", "فكره" to "فكرة", "صوره" to "صورة", "قصه" to "قصة",
        "كلمه" to "كلمة", "جمله" to "جملة", "صفحه" to "صفحة", "رساله" to "رسالة", "مكالمه" to "مكالمة",
        "محادثه" to "محادثة", "مشكله" to "مشكلة", "طريقه" to "طريقة", "خطوه" to "خطوة", "لحظه" to "لحظة",
        "دقيقه" to "دقيقة", "ساعه" to "ساعة", "ليله" to "ليلة", "مره" to "مرة", "حياه" to "حياة",
        "قناه" to "قناة", "صلاه" to "صلاة", "زكاه" to "زكاة", "هديه" to "هدية", "رحله" to "رحلة",
        "اجازه" to "إجازة", "وظيفه" to "وظيفة", "مهنه" to "مهنة", "تجربه" to "تجربة", "نتيجه" to "نتيجة",
        "بدايه" to "بداية", "نهايه" to "نهاية", "حاله" to "حالة", "مساحه" to "مساحة", "سرعه" to "سرعة",
        "قوه" to "قوة", "فرصه" to "فرصة", "خدمه" to "خدمة", "جوده" to "جودة", "نسخه" to "نسخة",
        "لوحه" to "لوحة", "شاشه" to "شاشة", "بطاريه" to "بطارية", "صحه" to "صحة", "عافيه" to "عافية",
        "بركه" to "بركة", "نعمه" to "نعمة", "رحمه" to "رحمة", "حكمه" to "حكمة", "معلومه" to "معلومة",
        "حقيقه" to "حقيقة", "طبيعه" to "طبيعة", "بيئه" to "بيئة", "مكتبه" to "مكتبة", "حديقه" to "حديقة",
        "قهوه" to "قهوة", "وجبه" to "وجبة",
    )

    /** Pronoun/particle entries that only accept و / ف prefixes (never ال/ب/ك/ل). */
    private val WA_FA: Map<String, String> = mapOf(
        "انا" to "أنا",
        "انت" to "أنت",
        "الان" to "الآن",
        "الى" to "إلى",
        "اذا" to "إذا",
        "ايضا" to "أيضًا",
        "ايضاً" to "أيضًا",
        "اكثر" to "أكثر",
        "اقل" to "أقل",
        "افضل" to "أفضل",
        "اخر" to "آخر",
        "اول" to "أول",
        "بصراحه" to "بصراحة",
    )

    private val PREFIXES = arrayOf("وال", "فال", "بال", "كال", "لل", "ال", "و", "ف", "ب", "ك", "ل")

    private val NEVER = setOf(
        "الله", "والله", "فواكه", "مياه", "وجه", "فقه", "اتجاه", "انتباه", "علي", "الي", "ان", "ام", "الا",
    )

    private fun hasDiacriticsOrNonArabic(word: String): Boolean = word.any { c ->
        c in '\u064B'..'\u065F' || c == '\u0670' || c == '\u0640' || c == '\u06D6' || c == '\u06DD' || !ArabicPredictor.isArabicLetter(c)
    }

    /** Resolves [word] (already lowercased/plain Arabic) to its fixed spelling, or null if no high-confidence fix. */
    fun fixWord(word: String): String? {
        if (word.length < 2 || word.length > 36) return null
        if (word in NEVER) return null
        if (hasDiacriticsOrNonArabic(word)) return null
        if (!ArabicPredictor.isArabicWord(word)) return null
        EXACT[word]?.let { return it }
        // Try noun/particle prefixes (longest first) so e.g. "والسلام"/"بالمدرسه" -> "بالمدرسة".
        for (prefix in PREFIXES) {
            if (!word.startsWith(prefix) || word.length <= prefix.length + 1) continue
            val rest = word.substring(prefix.length)
            if (rest in NEVER) continue
            val hit = if (prefix == "و" || prefix == "ف") {
                WA_FA[rest] ?: PREFIXABLE[rest]
            } else {
                PREFIXABLE[rest]
            }
            if (hit != null && hit != rest) return prefix + hit
        }
        return null
    }

    /** Fixes the trailing Arabic word in [textBefore]. Returns null when nothing matches or [blocked] rejects it. */
    fun fixTrailing(textBefore: String, blocked: (String, String) -> Boolean = { _, _ -> false }): Correction? {
        val trailing = ArabicPredictor.trailingWord(textBefore)
        if (trailing.length < 2) return null
        val fixed = fixWord(trailing) ?: return null
        if (fixed == trailing || blocked(trailing, fixed)) return null
        return Correction(trailing, fixed)
    }
}
