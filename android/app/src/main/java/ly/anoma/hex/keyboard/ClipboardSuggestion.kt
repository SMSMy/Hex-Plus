package ly.anoma.hex.keyboard

import android.content.ClipDescription
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri

/** A freshly copied clip kept in memory so the strip can offer it above the keyboard right away,
 * even when Clipboard history and Keyboard tools are both off. */
internal sealed interface LiveClip {
    val copiedAt: Long
    data class Text(val text: String, override val copiedAt: Long) : LiveClip
    data class Image(val uri: Uri, val mimeType: String, override val copiedAt: Long, val localImagePath: String? = null) : LiveClip
}

/** What a primary clip holds as far as the strip is concerned. */
internal sealed interface ClipKind {
    data object None : ClipKind
    data class Text(val text: String) : ClipKind
    data class Image(val mimeType: String) : ClipKind
}

/** Pure clipboard suggestion rules shared between the IME and unit tests (JVM-safe). */
internal object LiveClipRules {
    const val FRESH_MS = JustCopied.FRESH_MS

    /** The copy is fresh: timestamp positive, newer than anything dismissed, and less than 2 minutes old. */
    fun isFresh(copiedAt: Long, now: Long, dismissedAt: Long): Boolean =
        copiedAt > 0L && copiedAt > dismissedAt && now - copiedAt in 0L until FRESH_MS

    /** The first image MIME type advertised by [mimeTypes], if any. */
    fun firstImageMime(mimeTypes: List<String>): String? =
        mimeTypes.firstOrNull { it.startsWith("image/", ignoreCase = true) }

    /** Resolves an image MIME from ClipDescription listings or [resolverMime] (Samsung Gallery/Screenshot often
     * advertise text/uri-list or generic types in ClipDescription while ContentResolver reports an image MIME type). */
    fun resolveImageMime(descriptionMimes: List<String>, resolverMime: String?): String? =
        firstImageMime(descriptionMimes) ?: resolverMime?.trim()?.takeIf { it.startsWith("image/", ignoreCase = true) }

    /** Whether a text editor that declares [editorMimeTypes] accepts [mimeType] via commitContent. */
    fun editorAcceptsMime(editorMimeTypes: List<String>, mimeType: String): Boolean {
        if (editorMimeTypes.isEmpty()) return false
        val want = mimeType.trim().lowercase()
        return editorMimeTypes.any { raw ->
            val have = raw.trim().lowercase()
            have == "*/*" || have == want || (have == "image/*" && want.startsWith("image/"))
        }
    }

    /** Classifies a primary clip before any content is read when sensitive/own/secure/no-learning is set. */
    fun classifyClip(
        mimeTypes: List<String>,
        text: String?,
        hasUri: Boolean,
        sensitive: Boolean,
        own: Boolean,
        secureField: Boolean,
        noLearning: Boolean,
        resolverMime: String? = null,
    ): ClipKind {
        if (sensitive || own || secureField || noLearning) return ClipKind.None
        if (hasUri) {
            resolveImageMime(mimeTypes, resolverMime)?.let { return ClipKind.Image(it) }
        }
        val isText = mimeTypes.any { it.startsWith("text/", ignoreCase = true) }
        if (isText && ClipboardRules.keeps(text, isText, sensitive, own, secureField, noLearning)) {
            return ClipKind.Text(text!!)
        }
        return ClipKind.None
    }

    /** What a tap types for a copied text: OTP extracted when verification codes are enabled, smart link cleaning
     * when enabled, else raw text. */
    fun pasteText(raw: String, extractOtp: Boolean, cleanLinks: Boolean = false): String {
        val base = if (extractOtp) OtpCode.find(raw) ?: raw else raw
        return if (base === raw && cleanLinks) SmartPaste.smartTransform(raw, cleanLinks = true) else base
    }

    /** The pill's label for a text clip: the OTP itself if recognized, else the first non-blank line. */
    fun chipLabel(raw: String, extractOtp: Boolean): String {
        if (extractOtp) OtpCode.find(raw)?.let { return it }
        return JustCopied.label(raw)
    }

    /** Power-of-two bitmap inSampleSize bounding the longer side so tall scrolling screenshots never decode huge bitmaps. */
    fun sampleSize(width: Int, height: Int, targetPx: Int): Int {
        if (width <= 0 || height <= 0 || targetPx <= 0) return 1
        var sample = 1
        val maxSide = maxOf(width, height)
        while (maxSide / (sample * 2) >= targetPx) sample *= 2
        return sample
    }
}

/** Pure JVM state machine for the active live-image preview and its cached local path.
 * Keyed by (uri, copiedAt) so a reused URI with a newer timestamp invalidates stale thumbnails,
 * while re-entry for the same (uri, copiedAt) preserves [localPath] without re-decoding. */
internal class LiveImageSlot<U, B> {
    data class Selection<B>(
        val needsDecode: Boolean,
        val generation: Int,
        val thumb: B?,
        val localPath: String?,
    )

    private var uri: U? = null
    private var copiedAt: Long = 0L
    private var thumb: B? = null
    private var localPath: String? = null
    private var generation: Int = 0

    @Synchronized fun select(nextUri: U, nextCopiedAt: Long): Selection<B> {
        if (uri == nextUri && copiedAt == nextCopiedAt) {
            return Selection(needsDecode = false, generation = generation, thumb = thumb, localPath = localPath)
        }
        generation++
        uri = nextUri
        copiedAt = nextCopiedAt
        thumb = null
        localPath = null
        return Selection(needsDecode = true, generation = generation, thumb = null, localPath = null)
    }

    @Synchronized fun complete(gen: Int, doneUri: U, doneCopiedAt: Long, nextThumb: B?, nextLocalPath: String?): Boolean {
        if (gen != generation || uri != doneUri || copiedAt != doneCopiedAt) return false
        thumb = nextThumb
        localPath = nextLocalPath
        return true
    }

    @Synchronized fun thumbnailFor(queryUri: U, queryCopiedAt: Long): B? =
        if (uri == queryUri && copiedAt == queryCopiedAt) thumb else null

    @Synchronized fun clear() {
        generation++
        uri = null
        copiedAt = 0L
        thumb = null
        localPath = null
    }
}

/** Decodes a small rounded preview bitmap off the main thread; returns null on any decode/permission error. */
internal fun decodeClipThumbnail(context: Context, uri: Uri, maxDimPx: Int = 256): Bitmap? = runCatching {
    val resolver = context.applicationContext.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    val w = bounds.outWidth
    val h = bounds.outHeight
    if (w <= 0 || h <= 0) return@runCatching null
    val opts = BitmapFactory.Options().apply {
        inSampleSize = LiveClipRules.sampleSize(w, h, maxDimPx)
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
}.getOrNull()
