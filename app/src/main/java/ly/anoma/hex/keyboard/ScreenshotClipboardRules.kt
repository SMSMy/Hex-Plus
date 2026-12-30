package ly.anoma.hex.keyboard

import java.net.URLDecoder
import java.util.Locale

internal data class ScreenshotCandidate(
    val id: String,
    val displayName: String,
    val mimeType: String,
    val lastModified: Long,
)

/** Pure-JVM rules for automatic screenshots to clipboard via SAF (no READ_MEDIA_IMAGES permission). */
internal object ScreenshotClipboardRules {
    const val MIN_SCAN_INTERVAL_MS = 3_000L
    const val RECENT_WINDOW_MS = 5 * 60 * 1000L
    const val SCREENSHOT_TTL_MS = 24 * 60 * 60 * 1000L
    const val MAX_IMPORT_PER_SCAN = 2
    private val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp")
    private val IGNORED_PREFIXES = listOf(".", ".pending", ".trashed")

    /** Returns true when a lightweight background folder scan is allowed for the current keyboard showing. */
    fun shouldScan(
        enabled: Boolean,
        hasTreeUri: Boolean,
        clipboardHistory: Boolean,
        clipboardImages: Boolean,
        secure: Boolean,
        learnsTyping: Boolean,
        incognito: Boolean,
        nowMs: Long,
        lastScanMs: Long,
    ): Boolean {
        if (!enabled || !hasTreeUri || !clipboardHistory || !clipboardImages) return false
        if (secure || !learnsTyping || incognito) return false
        if (lastScanMs > 0L && nowMs - lastScanMs < MIN_SCAN_INTERVAL_MS) return false
        return true
    }

    fun isScreenshotImage(displayName: String, mimeType: String?): Boolean {
        val name = displayName.trim().lowercase(Locale.ROOT)
        if (name.isEmpty()) return false
        if (IGNORED_PREFIXES.any { name.startsWith(it) }) return false
        if (mimeType?.startsWith("image/", ignoreCase = true) == true) return true
        val ext = name.substringAfterLast('.', "")
        return ext in IMAGE_EXTENSIONS
    }

    fun resolveMime(displayName: String, reportedMime: String?): String {
        val m = reportedMime?.trim().orEmpty()
        if (m.startsWith("image/", ignoreCase = true)) return m.lowercase(Locale.ROOT)
        return when (displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> "image/jpeg"
        }
    }

    /** Selects new screenshot candidates created/modified at or after [enabledAtMs] and within [RECENT_WINDOW_MS] of [nowMs],
     * skipping already-seen IDs, sorted newest first, cap [MAX_IMPORT_PER_SCAN]. */
    fun selectNewCandidates(
        files: List<ScreenshotCandidate>,
        seenIds: Set<String>,
        enabledAtMs: Long,
        nowMs: Long,
    ): List<ScreenshotCandidate> {
        val minTime = maxOf(enabledAtMs, nowMs - RECENT_WINDOW_MS) - 10_000L
        return files.asSequence()
            .filter { it.id !in seenIds }
            .filter { isScreenshotImage(it.displayName, it.mimeType) }
            .filter { it.lastModified >= minTime && it.lastModified <= nowMs + 60_000L }
            .map { it.copy(mimeType = resolveMime(it.displayName, it.mimeType)) }
            .sortedByDescending { it.lastModified }
            .take(MAX_IMPORT_PER_SCAN)
            .toList()
    }

    /** Extracts a readable folder name from a SAF tree/document URI without leaking raw authority/provider internals. */
    fun folderDisplayName(treeUriString: String): String {
        if (treeUriString.isBlank()) return ""
        val tailRaw = treeUriString.substringAfterLast('/')
        val decoded = runCatching { URLDecoder.decode(tailRaw, "UTF-8") }.getOrDefault(tailRaw)
        val tail = decoded.substringAfterLast(':').trim().trim('/')
        if (tail.isEmpty()) return "Screenshots"
        val parts = tail.split('/').filter { it.isNotBlank() }
        return parts.takeLast(2).joinToString("/").ifEmpty { "Screenshots" }
    }
}
