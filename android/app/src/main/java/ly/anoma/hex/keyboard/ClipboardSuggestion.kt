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

    /** What a tap types for a copied text: OTP extracted when verification codes are enabled, else raw text. */
    fun pasteText(raw: String, extractOtp: Boolean): String =
        if (extractOtp) OtpCode.find(raw) ?: raw else raw

    /** The pill's label for a text clip: the OTP itself if recognized, else the first non-blank line. */
    fun chipLabel(raw: String, extractOtp: Boolean): String {
        if (extractOtp) OtpCode.find(raw)?.let { return it }
        return JustCopied.label(raw)
    }

    /** Power-of-two bitmap inSampleSize so neither dimension falls below [targetPx]. */
    fun sampleSize(width: Int, height: Int, targetPx: Int): Int {
        if (width <= 0 || height <= 0 || targetPx <= 0) return 1
        var sample = 1
        val minSide = minOf(width, height)
        while (minSide / (sample * 2) >= targetPx) sample *= 2
        return sample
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
