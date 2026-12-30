package ly.anoma.hex.keyboard

import java.net.URI
import java.util.Locale

internal enum class ClipContentType { Text, Url, Email, Phone, Iban, Otp }

/** Classification of potentially sensitive secrets stored or copied by the user. */
internal enum class SecretKind { ApiKey, Jwt, PaymentCard, Iban }

/** Pure JVM Smart Paste engine: URL tracking parameter cleanup, IBAN mod-97 validation, phone normalization,
 * and content classification. */
internal object SmartPaste {
    private val TRACKING_PARAMS = setOf(
        "fbclid", "gclid", "gbraid", "wbraid", "msclkid", "yclid", "twclid", "ttclid",
        "igshid", "igsh", "si", "mc_cid", "mc_eid", "_hsenc", "_hsmi", "mkt_tok",
        "ref_src", "ref_url", "spm", "scid",
    )
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")
    private val URL_START_REGEX = Regex("(?i)^(https?://|www\\.)\\S+$")
    private val API_KEY_PATTERNS = listOf(
        Regex("\\bsk-[A-Za-z0-9_-]{16,}\\b"),
        Regex("\\bghp_[A-Za-z0-9]{20,}\\b"),
        Regex("\\bgithub_pat_[A-Za-z0-9_]{20,}\\b"),
        Regex("\\bAKIA[0-9A-Z]{16}\\b"),
        Regex("\\bxox[baprs]-[A-Za-z0-9-]{10,}\\b"),
    )
    private val JWT_REGEX = Regex("\\beyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\b")

    /** Validates payment card digits via Luhn checksum (13–19 digits). */
    fun luhnValid(digits: String): Boolean {
        val d = digits.filter { it in '0'..'9' }
        if (d.length !in 13..19) return false
        var sum = 0
        var alt = false
        for (i in d.length - 1 downTo 0) {
            var n = d[i] - '0'
            if (alt) {
                n *= 2
                if (n > 9) n -= 9
            }
            sum += n
            alt = !alt
        }
        return sum % 10 == 0
    }

    /** Detects API keys, JWTs, Luhn-valid payment cards, and valid IBANs locally (zero network). */
    fun detectSecret(text: String): SecretKind? {
        val t = text.trim()
        if (t.isEmpty()) return null
        if (API_KEY_PATTERNS.any { it.containsMatchIn(t) }) return SecretKind.ApiKey
        if (JWT_REGEX.containsMatchIn(t)) return SecretKind.Jwt
        if (validateIban(t)) return SecretKind.Iban
        if (t.all { it in '0'..'9' || it == ' ' || it == '-' }) {
            val digits = t.filter { it in '0'..'9' }
            if (luhnValid(digits) && (t.all { it in '0'..'9' } || digits.length in 13..19)) {
                return SecretKind.PaymentCard
            }
        }
        return null
    }

    fun isSecretToken(text: String): Boolean {
        val kind = detectSecret(text) ?: return false
        return kind == SecretKind.ApiKey || kind == SecretKind.Jwt
    }

    fun isFinancialNumber(text: String): Boolean {
        val kind = detectSecret(text) ?: return false
        return kind == SecretKind.PaymentCard || kind == SecretKind.Iban
    }

    fun isTrackingParam(name: String): Boolean {
        val lower = name.trim().lowercase(Locale.ROOT)
        return lower.startsWith("utm_") || lower in TRACKING_PARAMS
    }

    /** Removes tracking query parameters from an HTTP(S) URL. Returns null if unchanged or not a URL. */
    fun stripTrackingParams(url: String): String? {
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) && !trimmed.startsWith("https://", ignoreCase = true)) {
            return null
        }
        if (trimmed.any { it.isWhitespace() }) return null
        val hashIdx = trimmed.indexOf('#')
        val withoutFragment = if (hashIdx >= 0) trimmed.substring(0, hashIdx) else trimmed
        val fragment = if (hashIdx >= 0) trimmed.substring(hashIdx) else ""
        val qIdx = withoutFragment.indexOf('?')
        if (qIdx < 0) return null
        val base = withoutFragment.substring(0, qIdx)
        val query = withoutFragment.substring(qIdx + 1)
        if (query.isEmpty()) return null
        val parts = query.split('&')
        val kept = ArrayList<String>(parts.size)
        var removedAny = false
        for (part in parts) {
            if (part.isEmpty()) continue
            val name = part.substringBefore('=').lowercase(Locale.ROOT)
            if (isTrackingParam(name)) removedAny = true else kept.add(part)
        }
        if (!removedAny) return null
        val cleanQuery = if (kept.isEmpty()) "" else "?" + kept.joinToString("&")
        return base + cleanQuery + fragment
    }

    /** Validates an IBAN using iterative mod-97 (must equal 1). Accepts spaces/hyphens. */
    fun validateIban(text: String): Boolean = normalizeIban(text) != null

    fun normalizeIban(text: String): String? {
        val compact = text.trim().replace(Regex("[\\s-]+"), "").uppercase(Locale.ROOT)
        if (compact.length !in 15..34) return null
        if (!compact[0].isLetter() || compact[0] !in 'A'..'Z' || compact[1] !in 'A'..'Z') return null
        if (compact[2] !in '0'..'9' || compact[3] !in '0'..'9') return null
        if (compact.any { it !in 'A'..'Z' && it !in '0'..'9' }) return null
        val rearranged = compact.substring(4) + compact.substring(0, 4)
        var rem = 0
        for (c in rearranged) {
            if (c in '0'..'9') {
                rem = (rem * 10 + (c - '0')) % 97
            } else {
                val valNum = (c - 'A') + 10
                rem = (rem * 100 + valNum) % 97
            }
        }
        return if (rem == 1) compact else null
    }

    /** Groups a valid normalized IBAN into space-separated 4-character chunks, or null if invalid. */
    fun formatIban(text: String): String? = normalizeIban(text)?.chunked(4)?.joinToString(" ")

    fun normalizePhone(text: String): String? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.any { it.isLetter() }) return null
        val plus = trimmed.startsWith("+")
        val digits = trimmed.filter { it in '0'..'9' }
        if (digits.length !in 7..15) return null
        // Must not be mostly punctuation/dates.
        val allowedPunct = trimmed.all { it in "0123456789 +-()." }
        if (!allowedPunct) return null
        return (if (plus) "+" else "") + digits
    }

    fun classify(text: String): ClipContentType {
        val t = text.trim()
        if (t.isEmpty()) return ClipContentType.Text
        if (validateIban(t)) return ClipContentType.Iban
        if (OtpCode.find(t) != null && t.length <= 80 && (OtpCode.find(t) == t || !URL_START_REGEX.matches(t))) {
            return ClipContentType.Otp
        }
        if (URL_START_REGEX.matches(t)) return ClipContentType.Url
        if (EMAIL_REGEX.matches(t)) return ClipContentType.Email
        if (normalizePhone(t) != null) return ClipContentType.Phone
        return ClipContentType.Text
    }

    fun smartTransform(text: String, cleanLinks: Boolean): String {
        if (!cleanLinks) return text
        val cleaned = stripTrackingParams(text)
        return cleaned ?: text
    }

    /** Extracts host for display, or null. */
    fun hostOf(url: String): String? = runCatching {
        val normalized = if (url.startsWith("http://", true) || url.startsWith("https://", true)) url else "https://$url"
        URI(normalized).host?.removePrefix("www.")
    }.getOrNull()
}
