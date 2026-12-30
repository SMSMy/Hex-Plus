package ly.anoma.hex.keyboard

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import java.util.concurrent.Executor
import ly.anoma.hex.typing.TypingPreferences

/** Background watcher for newly captured screenshots inside the user-granted SAF tree URI.
 * Uses only persisted read-only SAF permission — no READ_MEDIA_IMAGES, no legacy storage permissions. */
internal object ScreenshotWatcher {
    private const val PREFS = "clipboard_screenshots"
    private const val KEY_ENABLED_AT = "enabledAt"
    private const val KEY_SEEN = "seenIds"
    private const val KEY_LAST_SCAN = "lastScanAt"
    private const val MAX_SEEN = 100

    @Volatile private var lastScanAt = 0L

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun markEnabledNow(context: Context, nowMs: Long = System.currentTimeMillis()) {
        prefs(context).edit()
            .putLong(KEY_ENABLED_AT, nowMs)
            .putStringSet(KEY_SEEN, emptySet())
            .apply()
        lastScanAt = 0L
    }

    fun clearState(context: Context) {
        prefs(context).edit().clear().apply()
        lastScanAt = 0L
    }

    fun hasPersistedReadGrant(context: Context, treeUriString: String): Boolean {
        if (treeUriString.isBlank()) return false
        val uri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return false
        return runCatching {
            context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
        }.getOrDefault(false)
    }

    fun takePersistedReadGrant(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    fun releasePersistedReadGrant(context: Context, treeUriString: String) {
        if (treeUriString.isBlank()) return
        val uri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return
        runCatching {
            context.contentResolver.releasePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    /** Scans the SAF folder when due (off-main thread) and imports new screenshots into ClipboardHistory with 24h TTL.
     * [onImported] is called on the scanning thread for each imported screenshot so the caller can post to main UI. */
    fun scanIfDue(
        context: Context,
        typing: TypingPreferences,
        secure: Boolean,
        learnsTyping: Boolean,
        incognito: Boolean,
        executor: Executor,
        onImported: (Uri, String, Long, Long, String) -> Unit = { _, _, _, _, _ -> },
    ) {
        val app = context.applicationContext
        val uriStr = typing.clipboardScreenshotsUri
        val now = System.currentTimeMillis()
        if (!ScreenshotClipboardRules.shouldScan(
                enabled = typing.clipboardScreenshots,
                hasTreeUri = uriStr.isNotBlank() && hasPersistedReadGrant(app, uriStr),
                clipboardHistory = typing.clipboardHistory,
                clipboardImages = typing.clipboardImages,
                secure = secure,
                learnsTyping = learnsTyping,
                incognito = incognito,
                nowMs = now,
                lastScanMs = lastScanAt,
            )
        ) return
        lastScanAt = now
        executor.execute {
            scanNow(app, uriStr, now, onImported)
        }
    }

    private fun scanNow(
        app: Context,
        treeUriString: String,
        nowMs: Long,
        onImported: (Uri, String, Long, Long, String) -> Unit,
    ) {
        runCatching {
            val treeUri = Uri.parse(treeUriString)
            val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
                ?: DocumentsContract.getDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            )
            val candidates = ArrayList<ScreenshotCandidate>()
            app.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                while (cursor.moveToNext()) {
                    val id = if (idCol >= 0) cursor.getString(idCol).orEmpty() else continue
                    val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else continue
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null
                    val mod = if (modCol >= 0 && !cursor.isNull(modCol)) cursor.getLong(modCol) else 0L
                    if (ScreenshotClipboardRules.isScreenshotImage(name, mime)) {
                        candidates += ScreenshotCandidate(id, name, mime.orEmpty(), mod)
                    }
                }
            }
            if (candidates.isEmpty()) return
            val p = prefs(app)
            val enabledAt = p.getLong(KEY_ENABLED_AT, 0L)
            val seen = p.getStringSet(KEY_SEEN, emptySet())?.toMutableSet() ?: mutableSetOf()
            val fresh = ScreenshotClipboardRules.selectNewCandidates(candidates, seen, enabledAt, nowMs)
            if (fresh.isEmpty()) return
            val generation = ClipboardHistory.generation()
            for (c in fresh) {
                seen.add(c.id)
                val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, c.id)
                val cached = ClipboardHistory.cacheCopiedImage(app, childUri, c.mimeType, c.lastModified) ?: continue
                if (!typingPrefs(app).clipboardHistory || !typingPrefs(app).clipboardImages ||
                    !ClipboardHistory.canCommitImage(generation, ClipboardHistory.generation())) {
                    ClipboardHistory.imageFile(app, cached.first)?.delete()
                    continue
                }
                val expiresAt = c.lastModified + ScreenshotClipboardRules.SCREENSHOT_TTL_MS
                if (!ClipboardHistory.addCachedImage(app, cached.first, cached.second, c.lastModified, generation, expiresAt = expiresAt)) {
                    ClipboardHistory.imageFile(app, cached.first)?.delete()
                    continue
                }
                onImported(childUri, cached.second, c.lastModified, expiresAt, cached.first)
            }
            val trimmed = if (seen.size > MAX_SEEN) seen.toList().takeLast(MAX_SEEN).toSet() else seen
            p.edit().putStringSet(KEY_SEEN, trimmed).apply()
        }
    }

    private fun typingPrefs(app: Context) = TypingPreferences(app)
}
