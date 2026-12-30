package ly.anoma.hex.keyboard

import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.PersistableBundle
import android.util.AtomicFile
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject

/** How long unpinned Clipboard history items stay before expiring automatically:
 * - [Permanent]: kept until deleted/cleared (Samsung Keyboard style; default in Hex AR)
 * - [Temporary]: 1 hour (SwiftKey / Gboard style)
 * - [Day]: 24 hours
 * - [Week]: 7 days */
internal enum class ClipboardRetention(val key: String, val lifetimeMs: Long?) {
    Permanent("permanent", null),
    Temporary("temporary", 60 * 60 * 1000L),
    Day("day", 24 * 60 * 60 * 1000L),
    Week("week", 7 * 24 * 60 * 60 * 1000L);

    companion object {
        fun of(key: String?): ClipboardRetention = entries.firstOrNull { it.key == key } ?: Permanent
    }
}

/** Type filter for the Clipboard manager sheet. */
internal enum class ClipboardFilter {
    All, Links, Numbers, Text, Images
}

/** A text or image kept by Clipboard history: what was copied, when Android says it was, whether pinned/hidden, and
 * for images the local cached file name + MIME type. Optional [expiresAt] enforces per-item 24h expiry (e.g. screenshots, cards/IBAN). */
internal data class CopiedText(
    val text: String,
    val copiedAt: Long,
    val pinned: Boolean = false,
    val imagePath: String? = null,
    val mimeType: String? = null,
    val hidden: Boolean = false,
    val pinOrder: Int? = null,
    val expiresAt: Long? = null,
) {
    val isImage: Boolean get() = imagePath != null
}

/** Clipboard history's rules, without Android: what is kept, in which order and for how long. */
internal object ClipboardRules {
    /** Unpinned items kept, newest first; pinned ones have their own limit. */
    const val RECENT = 20
    const val PINNED = 20
    /** Default temporary lifetime (1 hour), matching SwiftKey / Gboard while ClipboardRetention.Temporary is chosen. */
    const val LIFETIME_MS = 60 * 60 * 1000L
    const val MAX_LENGTH = 10_000
    /** ClipDescription.EXTRA_IS_SENSITIVE from Android 13; password managers set the same key below it. */
    const val SENSITIVE = "android.content.extra.IS_SENSITIVE"
    /** On Hex's own copies (Home's Copy, the Quick Settings tile, Diagnostics), so a dictation never joins the history. */
    const val OWN = "ly.anoma.hex.extra.OWN_COPY"

    /** Whether a copied text is kept: text only, never one marked sensitive or Hex's own, none copied while a password field
     * or a field that asks not to be learned from is open, and nothing blank or very long. */
    fun keeps(text: String?, isText: Boolean, sensitive: Boolean, own: Boolean, secureField: Boolean, noLearning: Boolean) =
        isText && !sensitive && !own && !secureField && !noLearning &&
            text != null && text.isNotBlank() && text.length <= MAX_LENGTH

    /** Whether a copied image is kept in Clipboard history: must be an image with a content URI and pass all privacy guards. */
    fun keepsImage(mimeType: String?, hasUri: Boolean, sensitive: Boolean, own: Boolean, secureField: Boolean, noLearning: Boolean): Boolean =
        hasUri && mimeType?.startsWith("image/", ignoreCase = true) == true &&
            !sensitive && !own && !secureField && !noLearning

    /** A clip's description marks it sensitive: the Android 13 constant and the literal key password managers set below
     * it are the same key. [extra] reads one boolean of the description's extras. */
    fun sensitive(extra: (String) -> Boolean) = extra(SENSITIVE)
    /** A clip is one of Hex's own copies ([hexClip]). */
    fun own(extra: (String) -> Boolean) = extra(OWN)

    /** [text] copied at [at]: a text kept already moves to the top and keeps its pin/hidden flags. */
    fun add(items: List<CopiedText>, text: String, at: Long, pinned: Boolean = false, hidden: Boolean = false, expiresAt: Long? = null): List<CopiedText> {
        val previous = items.firstOrNull { !it.isImage && it.text == text }
        val keepPinned = previous?.pinned == true || pinned
        val keepHidden = previous?.hidden == true || hidden
        val keepOrder = if (keepPinned) previous?.pinOrder else null
        val keepExpires = if (keepPinned) null else expiresAt?.let { e -> listOfNotNull(previous?.expiresAt, e).minOrNull() } ?: previous?.expiresAt
        return ordered(listOf(CopiedText(text, at, keepPinned, previous?.imagePath, previous?.mimeType, keepHidden, keepOrder, keepExpires)) +
            items.filter { it.isImage || it.text != text })
    }

    /** [imagePath] copied at [at]: an image entry keyed by [imagePath], keeping its pin/hidden if re-added. */
    fun addImage(items: List<CopiedText>, imagePath: String, mimeType: String, at: Long, pinned: Boolean = false, hidden: Boolean = false, expiresAt: Long? = null): List<CopiedText> {
        val previous = items.firstOrNull { it.imagePath == imagePath }
        val keepPinned = previous?.pinned == true || pinned
        val keepHidden = previous?.hidden == true || hidden
        val keepOrder = if (keepPinned) previous?.pinOrder else null
        val keepExpires = if (keepPinned) null else expiresAt?.let { e -> listOfNotNull(previous?.expiresAt, e).minOrNull() } ?: previous?.expiresAt
        return ordered(listOf(CopiedText(imagePath, at, keepPinned, imagePath, mimeType, keepHidden, keepOrder, keepExpires)) +
            items.filter { it.imagePath != imagePath })
    }

    /** Per-item effective expiry timestamp (min of global retention and item-specific [CopiedText.expiresAt]) or null. */
    private fun effectiveExpiry(item: CopiedText, lifetimeMs: Long?): Long? {
        val global = lifetimeMs?.let { item.copiedAt + it }
        val own = item.expiresAt
        return when {
            global == null -> own
            own == null -> global
            else -> minOf(global, own)
        }
    }

    /** What is still kept at [now] under [lifetimeMs] (null = Permanent, never expires by age; otherwise 1h/24h/7d)
     * and per-item [CopiedText.expiresAt]. Pinned items always stay. */
    fun current(items: List<CopiedText>, now: Long, lifetimeMs: Long? = LIFETIME_MS): List<CopiedText> {
        val kept = items.filter { item ->
            if (item.pinned) return@filter true
            val exp = effectiveExpiry(item, lifetimeMs) ?: return@filter (now - item.copiedAt >= 0)
            now - item.copiedAt >= 0 && now < exp
        }
        return ordered(kept)
    }

    /** When the next unpinned item kept at [now] expires, or null when none will (permanent mode with no per-item expiry,
     * nothing kept, or all pinned). */
    fun nextExpiry(items: List<CopiedText>, now: Long, lifetimeMs: Long? = LIFETIME_MS): Long? =
        current(items, now, lifetimeMs).filter { !it.pinned }.mapNotNull { effectiveExpiry(it, lifetimeMs) }.minOrNull()

    /** Filters clipboard items by display [filter] (All / Links / Numbers / Text / Images). Never returns hidden items except under All. */
    fun filterByType(items: List<CopiedText>, filter: ClipboardFilter): List<CopiedText> = when (filter) {
        ClipboardFilter.All -> items
        ClipboardFilter.Images -> items.filter { it.isImage && !it.hidden }
        ClipboardFilter.Links -> items.filter { !it.isImage && !it.hidden && SmartPaste.classify(it.text) == ClipContentType.Url }
        ClipboardFilter.Numbers -> items.filter {
            if (it.isImage || it.hidden) false
            else when (SmartPaste.classify(it.text)) {
                ClipContentType.Phone, ClipContentType.Iban, ClipContentType.Otp -> true
                else -> SmartPaste.classify(it.text) == ClipContentType.Text &&
                    it.text.trim().let { t -> t.isNotEmpty() && t.all { c -> c.isDigit() || c in "+-.,:/ " } && t.any { c -> c.isDigit() } }
            }
        }
        ClipboardFilter.Text -> items.filter {
            if (it.isImage || it.hidden) false
            else SmartPaste.classify(it.text) in setOf(ClipContentType.Text, ClipContentType.Email)
        }
    }

    /** Image file names present in [before] but absent from [after] (to delete from disk). */
    fun orphanedImages(before: List<CopiedText>, after: List<CopiedText>): List<String> {
        val kept = after.mapNotNullTo(HashSet()) { it.imagePath }
        return before.mapNotNull { it.imagePath }.filter { it !in kept }.distinct()
    }

    private val safeImageNameRegex = Regex("^[A-Za-z0-9._-]+$")

    /** Validates a cached clipboard image file name against path traversal and control/separator characters. */
    fun isSafeImageName(name: String?): Boolean =
        !name.isNullOrBlank() &&
            name != "." &&
            name != ".." &&
            !name.contains('\u0000') &&
            !name.contains('/') &&
            !name.contains('\\') &&
            safeImageNameRegex.matches(name)

    /** Resolves [name] strictly as a direct child of [root] after canonicalization, or null if unsafe. */
    fun resolveSafeChild(root: File, name: String): File? {
        if (!isSafeImageName(name)) return null
        return runCatching {
            val canonicalRoot = root.canonicalFile
            val canonicalTarget = File(canonicalRoot, name).canonicalFile
            canonicalTarget.takeIf { it.parentFile == canonicalRoot }
        }.getOrNull()
    }

    /** Writes clipboard metadata bytes and any referenced safe image files into [backupDir].
     * Clears any previous contents of [backupDir] first; returns false (and cleans partial files) on failure. */
    fun writeUndoBackup(
        backupDir: File,
        metaFileName: String,
        imagesDirName: String,
        metadataBytes: ByteArray,
        sourceImagesDir: File,
        imageNames: Collection<String>,
    ): Boolean = runCatching {
        if (backupDir.exists() && !backupDir.deleteRecursively()) return@runCatching false
        if (!backupDir.mkdirs()) return@runCatching false
        File(backupDir, metaFileName).writeBytes(metadataBytes)
        val safeNames = imageNames.filter { isSafeImageName(it) }.distinct()
        if (safeNames.isNotEmpty() && sourceImagesDir.isDirectory) {
            val backupImages = File(backupDir, imagesDirName)
            var createdDir = false
            for (name in safeNames) {
                val src = resolveSafeChild(sourceImagesDir, name) ?: continue
                if (!src.isFile) continue
                if (!createdDir) {
                    if (!backupImages.mkdirs()) return@runCatching false
                    createdDir = true
                }
                val dst = resolveSafeChild(backupImages, name) ?: continue
                src.copyTo(dst, overwrite = true)
            }
        }
        true
    }.getOrElse {
        runCatching { backupDir.deleteRecursively() }
        false
    }

    /** Copies referenced safe image files from [backupDir]/[imagesDirName] back into [targetImagesDir]. */
    fun restoreUndoImages(
        backupDir: File,
        imagesDirName: String,
        targetImagesDir: File,
        imageNames: Collection<String>,
    ) {
        val safeNames = imageNames.filter { isSafeImageName(it) }.distinct()
        if (safeNames.isEmpty()) return
        val backupImages = File(backupDir, imagesDirName)
        if (!backupImages.isDirectory) return
        if (!targetImagesDir.isDirectory && !targetImagesDir.mkdirs()) return
        for (name in safeNames) {
            val src = resolveSafeChild(backupImages, name) ?: continue
            if (!src.isFile) continue
            val dst = resolveSafeChild(targetImagesDir, name) ?: continue
            runCatching { src.copyTo(dst, overwrite = true) }
        }
    }

    private fun ordered(items: List<CopiedText>): List<CopiedText> {
        val (pinned, recent) = items.partition { it.pinned }
        val orderedPinned = if (pinned.any { it.pinOrder != null }) {
            pinned.sortedWith(compareBy<CopiedText>({ it.pinOrder ?: Int.MAX_VALUE }, { -it.copiedAt }))
        } else {
            pinned.sortedByDescending { it.copiedAt }
        }
        return orderedPinned.take(PINNED) + recent.sortedByDescending { it.copiedAt }.take(RECENT)
    }

    fun pin(items: List<CopiedText>, text: String, on: Boolean): List<CopiedText> {
        val hasExplicitOrder = items.any { it.pinned && it.pinOrder != null }
        val nextOrder = if (on && hasExplicitOrder) (items.filter { it.pinned }.minOfOrNull { it.pinOrder ?: Int.MAX_VALUE } ?: 0) - 1 else null
        return ordered(items.map {
            if (!it.isImage && it.text == text) {
                if (on) it.copy(pinned = true, pinOrder = if (hasExplicitOrder) nextOrder else it.pinOrder, expiresAt = null)
                else it.copy(pinned = false, pinOrder = null)
            } else it
        })
    }
    fun setHidden(items: List<CopiedText>, text: String, on: Boolean) =
        items.map { if (!it.isImage && it.text == text) it.copy(hidden = on) else it }
    fun delete(items: List<CopiedText>, text: String) = items.filter { it.isImage || it.text != text }
    fun deleteImage(items: List<CopiedText>, imagePath: String) = items.filter { it.imagePath != imagePath }
    fun pinImage(items: List<CopiedText>, imagePath: String, on: Boolean): List<CopiedText> {
        val hasExplicitOrder = items.any { it.pinned && it.pinOrder != null }
        val nextOrder = if (on && hasExplicitOrder) (items.filter { it.pinned }.minOfOrNull { it.pinOrder ?: Int.MAX_VALUE } ?: 0) - 1 else null
        return ordered(items.map {
            if (it.imagePath == imagePath) {
                if (on) it.copy(pinned = true, pinOrder = if (hasExplicitOrder) nextOrder else it.pinOrder, expiresAt = null)
                else it.copy(pinned = false, pinOrder = null)
            } else it
        })
    }
    fun setImageHidden(items: List<CopiedText>, imagePath: String, on: Boolean) =
        items.map { if (it.imagePath == imagePath) it.copy(hidden = on) else it }
    /** Clear: every unpinned item goes, pinned ones stay. */
    fun clear(items: List<CopiedText>) = items.filter { it.pinned }

    /** Moves a pinned item up or down one position among pinned items, assigning sequential pinOrder values. */
    fun movePinned(items: List<CopiedText>, key: String, isImage: Boolean, up: Boolean): List<CopiedText> {
        val orderedItems = ordered(items)
        val pinned = orderedItems.filter { it.pinned }.toMutableList()
        val idx = pinned.indexOfFirst { if (isImage) it.imagePath == key else (!it.isImage && it.text == key) }
        if (idx < 0) return orderedItems
        val target = if (up) idx - 1 else idx + 1
        if (target !in pinned.indices) return orderedItems
        val tmp = pinned[idx]
        pinned[idx] = pinned[target]
        pinned[target] = tmp
        val orderMap = HashMap<String, Int>()
        val imageOrderMap = HashMap<String, Int>()
        pinned.forEachIndexed { i, item ->
            if (item.isImage) imageOrderMap[item.imagePath!!] = i else orderMap[item.text] = i
        }
        return ordered(orderedItems.map { item ->
            if (!item.pinned) item
            else if (item.isImage) item.copy(pinOrder = imageOrderMap[item.imagePath])
            else item.copy(pinOrder = orderMap[item.text])
        })
    }

    /** Filters clipboard history by [query]. Blank returns all items; non-blank searches only visible text items
     * (never hidden items and never images), matching case-insensitively and Arabic-normalized text. */
    fun search(items: List<CopiedText>, query: String): List<CopiedText> {
        val q = query.trim()
        if (q.isEmpty()) return items
        val lower = q.lowercase(java.util.Locale.ROOT)
        val norm = ly.anoma.hex.typing.ArabicPredictor.normalize(q)
        return items.filter { item ->
            if (item.isImage || item.hidden) return@filter false
            val textLower = item.text.lowercase(java.util.Locale.ROOT)
            if (textLower.contains(lower)) return@filter true
            val textNorm = ly.anoma.hex.typing.ArabicPredictor.normalize(item.text)
            norm.isNotEmpty() && textNorm.contains(norm)
        }
    }

    /** How a kept text reads in the panel: its own lines, each trimmed, without the blank ones. */
    fun preview(text: String) = text.lines().map(String::trim).filter(String::isNotEmpty).joinToString("\n")
}

/** Whether Hex listens for copies at all: only while Clipboard history is on. Off, the listener is never added and
 * the clipboard is never read; turning it off removes the listener and deletes every kept item. */
internal class ClipboardKeeper(private val enabled: () -> Boolean, private val listen: (Boolean) -> Unit,
                               private val read: () -> Unit, private val forget: () -> Unit) {
    var listening = false
        private set
    /** The setting, as Hex starts or as it changes. */
    fun sync() {
        val on = enabled()
        if (on == listening) return
        listening = on
        listen(on)
        if (!on) forget()
    }
    /** Android announced a copy, or the keyboard opened on one it may have missed. */
    fun copied() { if (listening && enabled()) read() }
    /** The keyboard is going away: the listener goes, what was kept stays. */
    fun stop() { if (listening) { listening = false; listen(false) } }
}

/** A copy Hex makes itself (a dictation, a diagnostics report), marked so Clipboard history never keeps it. */
internal fun hexClip(label: CharSequence, text: CharSequence): ClipData = ClipData.newPlainText(label, text).apply {
    description.extras = PersistableBundle().apply { putBoolean(ClipboardRules.OWN, true) }
}

/** Coalesces clipboard-history snapshots and full-wipe deletes onto one background thread so
 * `AtomicFile.finishWrite` (`fsync`) never blocks the IME main thread, and `deleteAll` always
 * orders after or supersedes any queued write. */
internal class ClipboardPersistence<T>(
    private val executor: Executor,
    private val write: (File, T) -> Unit,
    private val remove: (File) -> Unit = { AtomicFile(it).delete() },
) {
    private sealed interface Action<out T> {
        data class Write<T>(val file: File, val snapshot: T) : Action<T>
        data class Delete(val file: File) : Action<Nothing>
        data class Task(val block: () -> Unit) : Action<Nothing>
    }

    private val lock = Any()
    private val queue = ArrayDeque<Action<T>>()
    private var running = false

    fun save(file: File, snapshot: T) = enqueue(Action.Write(file, snapshot))
    fun delete(file: File) = enqueue(Action.Delete(file))
    /** Runs [block] on the persistence thread strictly after any earlier queued write/delete, and before any later one. */
    fun run(block: () -> Unit) = enqueue(Action.Task(block))

    private fun enqueue(action: Action<T>) {
        val start: Boolean
        synchronized(lock) {
            if (action is Action.Write || action is Action.Delete) {
                val last = queue.lastOrNull()
                if (last is Action.Write || last is Action.Delete) {
                    queue[queue.lastIndex] = action
                } else {
                    queue.addLast(action)
                }
            } else {
                queue.addLast(action)
            }
            start = !running
            if (start) running = true
        }
        if (start) executor.execute(::drain)
    }

    private fun drain() {
        try {
            while (true) {
                val next: Action<T> = synchronized(lock) {
                    val chosen = queue.removeFirstOrNull()
                    if (chosen == null) { running = false; return }
                    chosen
                }
                runCatching {
                    when (next) {
                        is Action.Write -> write(next.file, next.snapshot)
                        is Action.Delete -> remove(next.file)
                        is Action.Task -> next.block()
                    }
                }
            }
        } catch (t: Throwable) {
            synchronized(lock) { running = false }
            throw t
        }
    }
}

/** Local clipboard history (texts + cached images) stored in noBackupFilesDir and filesDir (excluded from cloud/D2D
 * backup via allowBackup=false and data_extraction_rules.xml). Never sends anything off the phone. */
internal object ClipboardHistory {
    private const val FILE = "clipboard-history.json"
    private const val IMAGES_DIR = "clipboard-images"
    internal const val UNDO_BACKUP_DIR_NAME = "clipboard-undo-backup"
    private const val MAX_STORED_IMAGE_DIM = 1600
    private const val THUMB_CACHE_LIMIT = 40

    private data class Snapshot(val seen: Long, val items: List<CopiedText>)

    private var loaded: List<CopiedText>? = null
    /** The newest copy already looked at: reopening the keyboard never brings back a deleted text, and turning it
     * on keeps only what is copied after. */
    private var seen = 0L
    /** Incremented on every [deleteAll] so in-flight background image decodes never resurrect wiped history. */
    @Volatile private var deleteGeneration = 0L
    private var undoRestoreSeq = 0L

    fun generation(): Long = deleteGeneration

    private val persistence = ClipboardPersistence<Snapshot>(
        executor = Executors.newSingleThreadExecutor { Thread(it, "Hex clipboard history").apply { isDaemon = true } },
        write = ::writeSnapshot,
    )

    private val thumbLock = Any()
    private val thumbCache = object : LinkedHashMap<String, Bitmap>(THUMB_CACHE_LIMIT, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?) = size > THUMB_CACHE_LIMIT
    }

    /** Told after each change, so the keyboard sets its timer for the next expiry again. */
    @Volatile var changed: (() -> Unit)? = null

    private fun targetFile(context: Context) = File(context.applicationContext.noBackupFilesDir, FILE)
    private fun file(context: Context) = AtomicFile(targetFile(context))

    fun imagesDir(context: Context) = File(context.applicationContext.filesDir, IMAGES_DIR)

    fun imageFile(context: Context, imagePath: String): File? =
        ClipboardRules.resolveSafeChild(imagesDir(context), imagePath)

    /** A grantable content:// URI for inserting a locally cached clipboard image via commitContent. */
    fun imageContentUri(context: Context, imagePath: String): Uri {
        val app = context.applicationContext
        val canonical = ClipboardRules.resolveSafeChild(imagesDir(app), imagePath)
            ?: throw IllegalArgumentException("Invalid clipboard image path")
        return FileProvider.getUriForFile(app, "${app.packageName}.words", canonical)
    }

    private fun retentionMs(context: Context): Long? =
        ly.anoma.hex.typing.TypingPreferences(context).clipboardRetention.lifetimeMs

    /** Expired items leave memory/disk now, not when someone next looks; returns when the next one expires, if any. */
    @Synchronized fun purge(context: Context, now: Long = System.currentTimeMillis()): Long? {
        val ms = retentionMs(context)
        val all = loaded ?: read(context)
        val current = ClipboardRules.current(all, now, ms)
        val orphaned = ClipboardRules.orphanedImages(all, current)
        val changed = loaded == null && current != all || loaded != null && current != loaded
        loaded = current
        if (changed) {
            // Write metadata before deleting orphaned files so a crash never leaves dangling JSON references.
            write(context)
            if (orphaned.isNotEmpty()) deleteImageFiles(context, orphaned)
        }
        return ClipboardRules.nextExpiry(current, now, ms)
    }

    @Synchronized fun items(context: Context, now: Long = System.currentTimeMillis()): List<CopiedText> {
        val ms = retentionMs(context)
        val all = loaded ?: read(context)
        val current = ClipboardRules.current(all, now, ms)
        val orphaned = ClipboardRules.orphanedImages(all, current)
        val changed = loaded == null && current != all || loaded != null && current != loaded
        loaded = current
        if (changed) {
            write(context)
            if (orphaned.isNotEmpty()) deleteImageFiles(context, orphaned)
        }
        return current
    }

    /** Returns the clip timestamp to inspect if newer than [seen], or null if already seen. */
    @Synchronized fun unseenTimestamp(context: Context, description: ClipDescription?): Long? {
        description ?: return null
        items(context)
        val at = description.timestamp.takeIf { it > 0 } ?: System.currentTimeMillis()
        return if (at > seen) at else null
    }

    /** Advances [seen] to [at] without reading clip content (used for skipped sensitive/own/image clips). */
    @Synchronized fun markSeen(context: Context, at: Long) {
        items(context)
        if (at <= seen) return
        seen = at
        write(context)
    }

    /** Turning Clipboard history on: only copies made from now on are kept. */
    @Synchronized fun begin(context: Context) {
        items(context)
        seen = maxOf(seen, System.currentTimeMillis())
        write(context)
        changed?.invoke()
    }

    /** The primary clip changed, or the keyboard opened on text it may have missed. Text copies only; images are cached on
     * the background executor and registered via [addCachedImage]. */
    @Synchronized fun copied(context: Context, description: ClipDescription?, clip: () -> ClipData?,
                             secureField: Boolean, noLearning: Boolean) {
        description ?: return
        val at = description.timestamp.takeIf { it > 0 } ?: System.currentTimeMillis()
        val items = items(context)
        if (at <= seen) return
        seen = at
        val extras = description.extras
        val isText = description.hasMimeType("text/*")
        val sensitive = ClipboardRules.sensitive { extras?.getBoolean(it) == true }
        val own = ClipboardRules.own { extras?.getBoolean(it) == true }
        if (!ClipboardRules.keeps("-", isText, sensitive, own, secureField, noLearning)) { write(context); return }
        // The first item's own text only: coerceToText would open a content: address.
        val text = clip()?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
        if (!ClipboardRules.keeps(text, isText, sensitive, own, secureField, noLearning)) { write(context); return }
        val safeText = text!!
        val expireSensitive = ly.anoma.hex.typing.TypingPreferences(context).clipboardExpireSensitive &&
            SmartPaste.isFinancialNumber(safeText)
        val expiresAt = if (expireSensitive) at + 24L * 60 * 60 * 1000L else null
        update(context, ClipboardRules.add(items, safeText, at, expiresAt = expiresAt))
    }

    /** Caches a newly copied image into app-private storage (call on a background thread) and returns
     * `(fileName, savedMimeType)` or null when decoding/saving fails. */
    fun cacheCopiedImage(context: Context, uri: Uri, mimeType: String, copiedAt: Long): Pair<String, String>? = runCatching {
        val app = context.applicationContext
        val resolver = app.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0) return@runCatching null
        var sample = 1
        while (maxOf(w, h) / sample > MAX_STORED_IMAGE_DIM) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return@runCatching null
        try {
            val dir = imagesDir(app)
            if (!dir.isDirectory && !dir.mkdirs()) return@runCatching null
            val lower = mimeType.lowercase()
            val (ext, outMime, compressFmt) = when {
                lower.contains("png") -> Triple("png", "image/png", Bitmap.CompressFormat.PNG)
                lower.contains("webp") && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R ->
                    Triple("webp", "image/webp", Bitmap.CompressFormat.WEBP_LOSSY)
                else -> Triple("jpg", "image/jpeg", Bitmap.CompressFormat.JPEG)
            }
            val hash = sha256Hex("$uri:$copiedAt").take(16)
            val fileName = "clip_${copiedAt}_$hash.$ext"
            val target = ClipboardRules.resolveSafeChild(dir, fileName) ?: return@runCatching null
            if (target.isFile && target.length() > 0L) return@runCatching fileName to outMime
            val ok = try {
                FileOutputStream(target).use { out -> bitmap.compress(compressFmt, 92, out) }
            } catch (t: Throwable) {
                target.delete()
                throw t
            }
            if (!ok) {
                target.delete()
                return@runCatching null
            }
            fileName to outMime
        } finally {
            bitmap.recycle()
        }
    }.getOrNull()

    /** Pure JVM-testable guard: whether an in-flight image add captured at [expectedGeneration] may commit. */
    fun canCommitImage(expectedGeneration: Long?, currentGeneration: Long): Boolean =
        expectedGeneration == null || expectedGeneration == currentGeneration

    /** Adds an already-cached image file to Clipboard history (cleans orphaned image files & notifies keyboard).
     * Returns false and deletes [fileName] if [deleteAll] ran since [expectedGeneration] was captured. */
    @Synchronized fun addCachedImage(
        context: Context,
        fileName: String,
        mimeType: String,
        copiedAt: Long,
        expectedGeneration: Long? = null,
        expiresAt: Long? = null,
    ): Boolean {
        if (!ClipboardRules.isSafeImageName(fileName)) return false
        if (!canCommitImage(expectedGeneration, deleteGeneration)) {
            deleteImageFiles(context.applicationContext, listOf(fileName))
            return false
        }
        val items = items(context, copiedAt)
        update(context, ClipboardRules.addImage(items, fileName, mimeType, copiedAt, expiresAt = expiresAt), copiedAt)
        return true
    }

    /** Fast-path in-memory thumbnail lookup (no disk I/O; safe on the IME main thread). */
    fun cachedImageThumbnail(imagePath: String): Bitmap? =
        synchronized(thumbLock) { thumbCache[imagePath] }

    /** Clears cached preview bitmaps on memory pressure (does not recycle bitmaps that may still be drawn). */
    fun trimThumbCache() {
        synchronized(thumbLock) { thumbCache.clear() }
    }

    /** Decodes a small preview bitmap from a cached clipboard image file, with a 40-item LRU cache. */
    fun decodeImageFileThumbnail(context: Context, imagePath: String, maxDimPx: Int = 220): Bitmap? {
        synchronized(thumbLock) { thumbCache[imagePath]?.let { return it } }
        val file = imageFile(context, imagePath) ?: return null
        if (!file.isFile) return null
        val targetPx = maxDimPx.coerceAtLeast(64)
        val decoded = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w <= 0 || h <= 0) return@runCatching null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = LiveClipRules.sampleSize(w, h, targetPx)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.path, opts)
        }.getOrNull()
        if (decoded != null) {
            synchronized(thumbLock) { thumbCache[imagePath] = decoded }
        }
        return decoded
    }

    /** Offer what I just copied: newest copy already tapped/dismissed/typed past, in memory only (2-minute TTL). */
    private var offered = 0L
    /** Verification codes from clipboard: newest copy whose OTP chip was dismissed or inserted. */
    private var otpOffered = 0L

    @Synchronized fun fresh(context: Context, now: Long = System.currentTimeMillis()): CopiedText? =
        JustCopied.fresh(items(context, now), now, offered)

    @Synchronized fun offered(copiedAt: Long) { offered = maxOf(offered, copiedAt) }

    @Synchronized fun freshOtp(context: Context, now: Long = System.currentTimeMillis()): FreshOtp? =
        OtpCode.fresh(items(context, now), now, otpOffered)

    @Synchronized fun otpDismissed(copiedAt: Long) { otpOffered = maxOf(otpOffered, copiedAt) }

    @Synchronized fun pin(context: Context, text: String, on: Boolean) =
        update(context, ClipboardRules.pin(items(context), text, on))

    @Synchronized fun setHidden(context: Context, text: String, on: Boolean) =
        update(context, ClipboardRules.setHidden(items(context), text, on))

    @Synchronized fun pinImage(context: Context, imagePath: String, on: Boolean) =
        update(context, ClipboardRules.pinImage(items(context), imagePath, on))

    @Synchronized fun movePinned(context: Context, text: String, up: Boolean) =
        update(context, ClipboardRules.movePinned(items(context), text, isImage = false, up = up))

    @Synchronized fun movePinnedImage(context: Context, imagePath: String, up: Boolean) =
        update(context, ClipboardRules.movePinned(items(context), imagePath, isImage = true, up = up))

    @Synchronized fun setImageHidden(context: Context, imagePath: String, on: Boolean) =
        update(context, ClipboardRules.setImageHidden(items(context), imagePath, on))

    /** Explicit save from Share to Clipboard or Process Text: adds text with optional pin/hidden flags. */
    @Synchronized fun addExplicitText(
        context: Context,
        text: String,
        now: Long = System.currentTimeMillis(),
        pinned: Boolean = false,
        hidden: Boolean = false,
    ): Boolean {
        if (text.isBlank() || text.length > ClipboardRules.MAX_LENGTH) return false
        val items = items(context, now)
        val next = ClipboardRules.add(items, text, now, pinned = pinned, hidden = hidden)
        update(context, next, now)
        return true
    }

    /** Explicit save from Share to Clipboard for a shared image URI (runs image decoding synchronously off main). */
    @Synchronized fun addExplicitImage(
        context: Context,
        uri: Uri,
        mimeType: String,
        now: Long = System.currentTimeMillis(),
        pinned: Boolean = false,
        hidden: Boolean = false,
    ): Boolean {
        val cached = cacheCopiedImage(context, uri, mimeType, now) ?: return false
        val items = items(context, now)
        val next = ClipboardRules.addImage(items, cached.first, cached.second, now, pinned = pinned, hidden = hidden)
        update(context, next, now)
        return true
    }

    @Synchronized fun delete(context: Context, text: String) = update(context, ClipboardRules.delete(items(context), text))

    @Synchronized fun deleteImage(context: Context, imagePath: String) = update(context, ClipboardRules.deleteImage(items(context), imagePath))

    @Synchronized fun clearUnpinned(context: Context) = update(context, ClipboardRules.clear(items(context)))

    /** Clipboard history turned off: every kept item and cached image goes from memory and from the phone.
     * [preserveUndoBackup] is true only while the Settings Assistant has just captured a backup for 1-tap Undo. */
    @Synchronized fun deleteAll(context: Context, preserveUndoBackup: Boolean = false) {
        deleteGeneration++
        loaded = emptyList(); seen = 0L; offered = 0L; otpOffered = 0L
        synchronized(thumbLock) { thumbCache.clear() }
        val app = context.applicationContext
        persistence.delete(targetFile(app))
        persistence.run { imagesDir(app).deleteRecursively() }
        if (shouldDeleteUndoBackup(preserveUndoBackup)) {
            persistence.run {
                // Deleting clipboard history entirely is the privacy wipe: never leave an undo backup behind either.
                deleteUndoBackupIn(app.noBackupFilesDir)
            }
        }
        ClipboardWidgetProvider.requestUpdate(app)
        changed?.invoke()
    }

    /** Captures the current clipboard items (including an empty state) and referenced cached image files into
     * [backupDir] so disabling Clipboard history can be undone cleanly without losing history. */
    @Synchronized fun snapshotForUndo(context: Context, backupDir: File): Boolean {
        val app = context.applicationContext
        val currentItems = items(app)
        val snapshot = Snapshot(seen, currentItems.toList())
        val plain = encodeSnapshot(snapshot) ?: return false
        val sealed = ClipboardCrypto.seal(plain) ?: return false
        return ClipboardRules.writeUndoBackup(
            backupDir = backupDir,
            metaFileName = FILE,
            imagesDirName = IMAGES_DIR,
            metadataBytes = sealed,
            sourceImagesDir = imagesDir(app),
            imageNames = snapshot.items.mapNotNull { it.imagePath },
        )
    }

    /** Restores a snapshot previously captured by [snapshotForUndo], ordered strictly after any queued [deleteAll]
     * on the persistence executor. Atomically moves [backupDir] aside so immediate subsequent snapshots/discards
     * cannot race with background restoration. */
    @Synchronized fun restoreFromUndo(context: Context, backupDir: File): Boolean {
        val metaFile = File(backupDir, FILE)
        if (!metaFile.isFile) return false
        val snapshot = runCatching {
            val raw = metaFile.readBytes()
            val plain = if (ClipboardCrypto.isEncrypted(raw)) ClipboardCrypto.open(raw) else raw
            decodeSnapshot(plain)
        }.getOrNull() ?: return false
        val app = context.applicationContext
        val parent = backupDir.parentFile
        val stagedDir = if (parent != null) {
            val candidate = File(parent, "${backupDir.name}.restoring-${++undoRestoreSeq}")
            if (backupDir.renameTo(candidate)) candidate else null
        } else null
        val restoreSource = stagedDir ?: backupDir

        deleteGeneration++
        loaded = snapshot.items
        seen = snapshot.seen
        offered = 0L
        otpOffered = 0L
        synchronized(thumbLock) { thumbCache.clear() }

        val target = targetFile(app)
        val targetImages = imagesDir(app)
        persistence.run {
            try {
                ClipboardRules.restoreUndoImages(
                    backupDir = restoreSource,
                    imagesDirName = IMAGES_DIR,
                    targetImagesDir = targetImages,
                    imageNames = snapshot.items.mapNotNull { it.imagePath },
                )
                writeSnapshot(target, snapshot)
            } finally {
                if (stagedDir != null) {
                    runCatching { stagedDir.deleteRecursively() }
                }
            }
        }
        ClipboardWidgetProvider.requestUpdate(app)
        changed?.invoke()
        return true
    }

    /** Removes an unused undo backup directory. */
    fun discardUndoBackup(backupDir: File) {
        runCatching { backupDir.deleteRecursively() }
    }

    /** Whether a backup directory still exists (unit-testable cleanup helper). */
    internal fun hasPendingUndoBackup(backupDir: File): Boolean = backupDir.exists()

    /** Deletes the fixed-named clipboard undo backup folder inside [noBackupDir], if any. */
    internal fun deleteUndoBackupIn(noBackupDir: File): Boolean =
        runCatching { File(noBackupDir, UNDO_BACKUP_DIR_NAME).deleteRecursively() }.getOrDefault(false)

    /** Pure decision used when deleting Clipboard history: [preserveBackup] keeps an in-flight Undo backup, otherwise the
     * backup folder name is also removed so no snapshot leaks on disk. */
    internal fun shouldDeleteUndoBackup(preserveBackup: Boolean): Boolean = !preserveBackup

    private fun update(context: Context, items: List<CopiedText>, now: Long = System.currentTimeMillis()) {
        val app = context.applicationContext
        val ms = retentionMs(app)
        val before = loaded.orEmpty()
        val next = ClipboardRules.current(items, now, ms)
        val orphaned = ClipboardRules.orphanedImages(before + items, next)
        loaded = next
        // Write metadata before deleting orphaned files so a crash never leaves dangling JSON references.
        write(app)
        if (orphaned.isNotEmpty()) deleteImageFiles(app, orphaned)
        ClipboardWidgetProvider.requestUpdate(app)
        changed?.invoke()
    }

    private fun deleteImageFiles(context: Context, names: Collection<String>) {
        val dir = imagesDir(context)
        val safeNames = names.filter { ClipboardRules.isSafeImageName(it) }
        if (safeNames.isEmpty()) return
        synchronized(thumbLock) { safeNames.forEach { thumbCache.remove(it) } }
        persistence.run {
            safeNames.forEach { name -> ClipboardRules.resolveSafeChild(dir, name)?.delete() }
        }
    }

    private fun read(context: Context): List<CopiedText> = runCatching {
        val raw = file(context).readFully()
        val encrypted = ClipboardCrypto.isEncrypted(raw)
        // Transparently opens HXC1 AES-GCM payloads or legacy plaintext JSON without data loss.
        val plain = ClipboardCrypto.open(raw)
        val snapshot = decodeSnapshot(plain) ?: return@runCatching emptyList()
        seen = snapshot.seen
        // Immediately migrate any legacy plaintext JSON to encrypted HXC1 on disk.
        if (!encrypted && snapshot.items.isNotEmpty()) {
            persistence.save(targetFile(context.applicationContext), Snapshot(snapshot.seen, snapshot.items))
        }
        snapshot.items
    }.getOrDefault(emptyList())

    private fun decodeSnapshot(bytes: ByteArray): Snapshot? {
        val json = JSONObject(String(bytes))
        val parsedSeen = json.optLong("seen")
        val list = json.getJSONArray("items")
        val items = buildList(list.length()) {
            for (i in 0 until list.length()) {
                val o = list.getJSONObject(i)
                val imgPath = if (o.has("imagePath")) o.getString("imagePath") else null
                if (imgPath != null && !ClipboardRules.isSafeImageName(imgPath)) continue
                add(
                    CopiedText(
                        text = o.getString("text"),
                        copiedAt = o.getLong("at"),
                        pinned = o.optBoolean("pinned"),
                        imagePath = imgPath,
                        mimeType = if (o.has("mimeType")) o.getString("mimeType") else null,
                        hidden = o.optBoolean("hidden"),
                        pinOrder = if (o.has("pinOrder")) o.getInt("pinOrder") else null,
                        expiresAt = if (o.has("expiresAt") && !o.isNull("expiresAt")) o.getLong("expiresAt") else null,
                    )
                )
            }
        }
        return Snapshot(parsedSeen, items)
    }

    private fun encodeSnapshot(snapshot: Snapshot): ByteArray? = runCatching {
        val json = JSONObject().put("seen", snapshot.seen).put("items", JSONArray().apply {
            snapshot.items.forEach {
                val obj = JSONObject()
                    .put("text", it.text)
                    .put("at", it.copiedAt)
                    .put("pinned", it.pinned)
                    .put("hidden", it.hidden)
                if (it.imagePath != null) obj.put("imagePath", it.imagePath)
                if (it.mimeType != null) obj.put("mimeType", it.mimeType)
                if (it.pinOrder != null) obj.put("pinOrder", it.pinOrder)
                if (it.expiresAt != null) obj.put("expiresAt", it.expiresAt)
                put(obj)
            }
        })
        json.toString().toByteArray()
    }.getOrNull()

    private fun write(context: Context) {
        val app = context.applicationContext
        // Flush owned images before writing metadata so a persisted image entry always has its file on disk.
        persistence.save(targetFile(app), Snapshot(seen, loaded.orEmpty().toList()))
    }

    private fun writeSnapshot(target: File, snapshot: Snapshot) {
        val plain = encodeSnapshot(snapshot) ?: return
        val bytes = ClipboardCrypto.seal(plain) ?: return
        val f = AtomicFile(target)
        runCatching {
            val out = f.startWrite()
            try {
                out.write(bytes)
                f.finishWrite(out)
            } catch (t: Throwable) {
                f.failWrite(out)
                throw t
            }
        }
    }

    private fun sha256Hex(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
}
