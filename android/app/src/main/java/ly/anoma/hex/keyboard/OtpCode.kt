package ly.anoma.hex.keyboard

/** A fresh copied verification code and the timestamp of the copy that produced it. */
internal data class FreshOtp(val code: String, val copiedAt: Long)

/** Pure JVM rules for detecting a fresh 4–8 digit verification code in copied text. */
internal object OtpCode {
    const val TTL_MS = 5 * 60 * 1000L
    private const val MAX_TEXT_LENGTH = 500
    private const val MAX_KEYWORD_GAP = 40

    private val barePlain = Regex("^[0-9]{4,8}$")
    private val bareGrouped = Regex("^[0-9]{2,4}[ \\u00A0-][0-9]{2,4}$")
    private val dateYmd = Regex("^(19|20)[0-9]{2}[-/][0-9]{1,2}[-/][0-9]{1,2}$")
    private val dateDmy = Regex("^[0-9]{1,2}[-/][0-9]{1,2}[-/](19|20)[0-9]{2}$")
    private val dateYm = Regex("^(19|20)[0-9]{2}[-/][0-9]{1,2}$")
    private val dateMy = Regex("^[0-9]{1,2}[-/](19|20)[0-9]{2}$")
    private val dateMd = Regex("^[0-9]{1,2}[-/][0-9]{1,2}[-/][0-9]{2,4}$")

    private val candidateRegex = Regex(
        "(?i)(?<![A-Za-z0-9+/_])(?:G-)?(?:[0-9]{2,4}[ \\u00A0-][0-9]{2,4}|[0-9]{4,8})(?![A-Za-z0-9+/_])",
    )
    private val urlRegex = Regex("(?i)https?://[^\\s]+")
    private val digitChainRegex = Regex("[0-9]+(?:[ \\u00A0-][0-9]+)+")

    private val arabicKeywords = listOf(
        "رمز", "كود", "تحقق", "التحقق", "تفعيل", "التفعيل", "دخول", "الدخول",
        "سري", "السر", "أمان", "الأمان", "مؤقت", "تأكيد", "التأكيد",
    )
    private val englishKeyword = Regex(
        "(?i)(?<![a-z])(otp|code|passcode|pin|verification|verify|confirm|confirmation|" +
            "security|login|sign-in|signin|auth|authentication|2fa|one-time|onetime|token)(?![a-z])",
    )

    /** Converts Arabic-Indic (٠..٩) and Persian/Extended Arabic-Indic (۰..۹) digits to ASCII '0'..'9'. */
    fun normalizeDigits(text: String): String {
        val sb = StringBuilder(text.length)
        for (c in text) {
            val out = when (c) {
                in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
                in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
                else -> c
            }
            sb.append(out)
        }
        return sb.toString()
    }

    fun isFresh(copiedAt: Long, now: Long, ttl: Long = TTL_MS): Boolean = now - copiedAt in 0 until ttl

    /** Picks the newest copied entry (never `.first()`, which puts pinned items ahead of newer copies). */
    fun fresh(items: List<CopiedText>, now: Long, dismissed: Long): FreshOtp? {
        val latest = items.filter { !it.isImage && !it.hidden }.maxByOrNull { it.copiedAt } ?: return null
        if (latest.copiedAt <= dismissed || !isFresh(latest.copiedAt, now)) return null
        val code = find(latest.text) ?: return null
        return FreshOtp(code, latest.copiedAt)
    }

    fun offer(
        enabled: Boolean,
        history: Boolean,
        busy: Boolean,
        secure: () -> Boolean,
        fresh: () -> FreshOtp?,
    ): FreshOtp? = if (!enabled || !history || busy || secure()) null else fresh()

    fun find(text: String): String? {
        val normalized = normalizeDigits(text).trim()
        if (normalized.isEmpty() || normalized.length > MAX_TEXT_LENGTH) return null

        // 1) Whole clip is just the code (plain digits or two groups separated by one space/NBSP/hyphen).
        val bare = matchBare(normalized)
        if (bare != null) return bare
        if (barePlain.matches(normalized) || bareGrouped.matches(normalized)) return null

        // 2) Keyword-assisted extraction within MAX_KEYWORD_GAP characters.
        val keywords = findKeywords(normalized)
        if (keywords.isEmpty()) return null
        val candidates = findCandidates(normalized)
        if (candidates.isEmpty()) return null

        // Prefer a valid code appearing 0..40 chars after a keyword (closest to any keyword).
        val afterKeyword = candidates
            .mapNotNull { cand ->
                val gap = keywords
                    .filter { it.second <= cand.start }
                    .minOfOrNull { cand.start - it.second } ?: return@mapNotNull null
                if (gap in 0..MAX_KEYWORD_GAP) cand to gap else null
            }
            .minByOrNull { it.second }
        if (afterKeyword != null) return afterKeyword.first.digits

        // Fallback: a valid code appearing 0..40 chars before a keyword (e.g. "G-482913 is your code").
        val beforeKeyword = candidates
            .mapNotNull { cand ->
                val gap = keywords
                    .filter { it.first >= cand.endExclusive }
                    .minOfOrNull { it.first - cand.endExclusive } ?: return@mapNotNull null
                if (gap !in 0..MAX_KEYWORD_GAP) return@mapNotNull null
                cand to gap
            }
            .minByOrNull { it.second }
        return beforeKeyword?.first?.digits
    }

    private fun matchBare(normalized: String): String? {
        if (dateYmd.matches(normalized) || dateDmy.matches(normalized) ||
            dateYm.matches(normalized) || dateMy.matches(normalized) || dateMd.matches(normalized)) return null
        val digits = when {
            barePlain.matches(normalized) -> normalized
            bareGrouped.matches(normalized) -> normalized.filter { it in '0'..'9' }
            else -> return null
        }
        if (digits.length !in 4..8) return null
        if (digits.length == 4 && digits.toInt() in 1900..2099) return null
        return digits
    }

    private fun findKeywords(text: String): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>()
        for (kw in arabicKeywords) {
            var idx = text.indexOf(kw)
            while (idx >= 0) {
                out += idx to (idx + kw.length)
                idx = text.indexOf(kw, idx + 1)
            }
        }
        for (m in englishKeyword.findAll(text)) {
            out += m.range.first to (m.range.last + 1)
        }
        return out
    }

    private data class Candidate(val start: Int, val endExclusive: Int, val digits: String)

    private fun findCandidates(text: String): List<Candidate> {
        val urls = urlRegex.findAll(text).map { it.range.first to (it.range.last + 1) }.toList()
        val chains = digitChainRegex.findAll(text).map { it.range.first to (it.range.last + 1) }.toList()
        val out = ArrayList<Candidate>()
        for (m in candidateRegex.findAll(text)) {
            val start = m.range.first
            val end = m.range.last + 1
            val raw = m.value
            val digits = raw.replace(Regex("(?i)^G-"), "").filter { it in '0'..'9' }
            if (digits.length !in 4..8) continue
            // Never treat a 4-digit year (1900..2099) as an OTP code.
            if (digits.length == 4 && digits.toInt() in 1900..2099) continue
            if (urls.any { start >= it.first && end <= it.second }) continue
            if (isDateOrChain(text, start, end, raw, chains)) continue
            if (isDecimalContext(text, start, end)) continue
            if (isPhoneOrCardPrefix(text, start)) continue
            out += Candidate(start, end, digits)
        }
        return out
    }

    private fun isDateOrChain(
        text: String,
        start: Int,
        end: Int,
        raw: String,
        chains: List<Pair<Int, Int>>,
    ): Boolean {
        if (dateYmd.matches(raw) || dateDmy.matches(raw) || dateYm.matches(raw) ||
            dateMy.matches(raw) || dateMd.matches(raw)) return true
        // If the candidate is part of a chain of 3+ space/NBSP/hyphen-separated digit groups, reject (dates/phones/cards).
        val containingChain = chains.firstOrNull { start >= it.first && end <= it.second } ?: return false
        val chainSlice = text.substring(containingChain.first, containingChain.second)
        if (dateYmd.matches(chainSlice) || dateDmy.matches(chainSlice) || dateMd.matches(chainSlice)) return true
        val parts = chainSlice.split(Regex("[ \\u00A0-]+")).filter { it.isNotEmpty() }
        if (parts.size >= 3) return true
        if (parts.size == 2) {
            val first = parts[0]
            val second = parts[1]
            if ((first.length == 4 && first.toIntOrNull() in 1900..2099 && second.length <= 2) ||
                (second.length == 4 && second.toIntOrNull() in 1900..2099 && first.length <= 2)) return true
        }
        return false
    }

    private fun isDecimalContext(text: String, start: Int, end: Int): Boolean {
        if (start > 0 && text[start - 1] == '.' && start > 1 && text[start - 2].isDigit()) return true
        if (end < text.length && text[end] == '.' && end + 1 < text.length && text[end + 1].isDigit()) return true
        return false
    }

    private fun isPhoneOrCardPrefix(text: String, start: Int): Boolean {
        if (start <= 0) return false
        val prev = text[start - 1]
        return prev == '+' || prev == '$'
    }
}
