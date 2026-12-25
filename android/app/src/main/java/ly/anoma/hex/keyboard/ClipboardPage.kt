package ly.anoma.hex.keyboard

import android.content.Context
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import ly.anoma.hex.R
import ly.anoma.hex.useInter
import kotlin.math.roundToInt

/** The Hex menu's Clipboard manager page: header with retention badge and Clear, then kept text and image tiles
 * (pinned first). Tap types text or inserts an image; long-press opens Pin, Delete, Cancel. */
internal class ClipboardPage(
    private val context: Context,
    private val body: LinearLayout,
    private val paste: (String) -> Unit,
    private val pasteImage: (String, String) -> Unit = { _, _ -> },
    private val retentionLabel: () -> String = { "" },
    private val loadThumbnail: (String, (android.graphics.Bitmap?) -> Unit) -> Unit = { path, onReady ->
        onReady(ClipboardHistory.decodeImageFileThumbnail(context, path))
    },
    private val redraw: () -> Unit,
) {
    /** The text or image path held for Pin and Delete, and whether Clear is asking. Reset when the page opens. */
    var holding: String? = null
    var clearing = false
    private val density = context.resources.displayMetrics.density
    private fun dp(n: Float) = (density * n).roundToInt()
    private fun s(id: Int) = context.getString(id)
    private fun color(id: Int) = context.getColor(id)

    fun fill() {
        val items = ClipboardHistory.items(context)
        if (items.isEmpty()) {
            body.addView(text(s(R.string.keyboard_clipboard_empty), 14f, 450, R.color.quiet).apply {
                gravity = Gravity.CENTER; setPadding(dp(16f), dp(28f), dp(16f), dp(28f))
            }, LinearLayout.LayoutParams(-1, -2))
            return
        }
        header(items.count { !it.pinned })
        items.forEach(::tile)
        body.addView(View(context), LinearLayout.LayoutParams(-1, dp(KeyboardMetrics.GAP)))
    }

    /** The line above the tiles: retention badge + hint + Clear; while Clear asks, its question instead. */
    private fun header(unpinned: Int) {
        val line = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(40f); setPaddingRelative(dp(16f), 0, dp(4f), 0)
        }
        if (clearing && unpinned > 0) {
            line.addView(text(context.resources.getQuantityString(R.plurals.keyboard_clipboard_clear_confirm, unpinned, unpinned),
                13f, 500, R.color.ink).apply { maxLines = 2 }, LinearLayout.LayoutParams(0, -2, 1f))
            line.addView(action(R.string.keyboard_clipboard_cancel) { clearing = false; redraw() })
            line.addView(action(R.string.keyboard_clipboard_clear) {
                ClipboardHistory.clearUnpinned(context); clearing = false; redraw()
            })
        } else {
            val retention = retentionLabel().takeIf { it.isNotEmpty() }
            val hint = if (retention != null) "$retention · ${s(R.string.keyboard_clipboard_hint)}"
            else s(R.string.keyboard_clipboard_hint)
            line.addView(text(hint, 13f, 450, R.color.quiet).apply { maxLines = 2 },
                LinearLayout.LayoutParams(0, -2, 1f))
            if (unpinned > 0) line.addView(action(R.string.keyboard_clipboard_clear) { clearing = true; holding = null; redraw() })
        }
        body.addView(line, LinearLayout.LayoutParams(-1, -2))
    }

    private fun tile(item: CopiedText) {
        val key = if (item.isImage) item.imagePath!! else item.text
        val held = key == holding
        val tile = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = keyShape(held)
        }
        val label = if (item.isImage) s(R.string.keyboard_copied_image) else ClipboardRules.preview(item.text)
        val face = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12f), dp(10f), dp(12f), dp(10f)); minimumHeight = dp(44f)
            isFocusable = true
            contentDescription = label + if (item.pinned) ", " + s(R.string.keyboard_clipboard_pinned) else ""
            setOnClickListener {
                holding = null; clearing = false
                if (item.isImage) pasteImage(item.imagePath!!, item.mimeType ?: "image/jpeg")
                else paste(item.text)
            }
            setOnLongClickListener { holding = if (held) null else key; clearing = false; redraw(); true }
            ViewCompat.addAccessibilityAction(this, s(if (item.pinned) R.string.keyboard_clipboard_unpin else R.string.keyboard_clipboard_pin)) { _, _ ->
                if (item.isImage) ClipboardHistory.pinImage(context, item.imagePath!!, !item.pinned)
                else ClipboardHistory.pin(context, item.text, !item.pinned)
                redraw(); true
            }
            ViewCompat.addAccessibilityAction(this, s(R.string.keyboard_clipboard_delete)) { _, _ ->
                if (item.isImage) ClipboardHistory.deleteImage(context, item.imagePath!!)
                else ClipboardHistory.delete(context, item.text)
                redraw(); true
            }
        }
        if (item.isImage) {
            val thumb = ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                outlineProvider = object : android.view.ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        outline.setRoundRect(0, 0, view.width, view.height, dp(6f).toFloat())
                    }
                }
                clipToOutline = true
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                val imagePath = item.imagePath!!
                tag = imagePath
                val cached = ClipboardHistory.cachedImageThumbnail(imagePath)
                if (cached != null) {
                    setImageBitmap(cached)
                } else {
                    loadThumbnail(imagePath) { bmp ->
                        if (tag == imagePath && bmp != null) setImageBitmap(bmp)
                    }
                }
            }
            face.addView(thumb, LinearLayout.LayoutParams(dp(64f), dp(48f)).apply { marginEnd = dp(10f) })
        }
        face.addView(text(label, if (item.isImage) 14f else 15f, 450, R.color.ink).apply {
            maxLines = if (held) 2 else 3; ellipsize = TextUtils.TruncateAt.END
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(0, -2, 1f))
        if (item.pinned) face.addView(text(s(R.string.keyboard_clipboard_pinned), 12f, 500, R.color.quiet).apply {
            setPaddingRelative(dp(10f), 0, 0, 0); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        })
        tile.addView(face, LinearLayout.LayoutParams(-1, -2))
        if (held) {
            val actions = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
            fun add(labelRes: Int, act: () -> Unit) = actions.addView(action(labelRes) { act(); holding = null; redraw() },
                LinearLayout.LayoutParams(0, dp(44f), 1f))
            add(if (item.pinned) R.string.keyboard_clipboard_unpin else R.string.keyboard_clipboard_pin) {
                if (item.isImage) ClipboardHistory.pinImage(context, item.imagePath!!, !item.pinned)
                else ClipboardHistory.pin(context, item.text, !item.pinned)
            }
            add(R.string.keyboard_clipboard_delete) {
                if (item.isImage) ClipboardHistory.deleteImage(context, item.imagePath!!)
                else ClipboardHistory.delete(context, item.text)
            }
            add(R.string.keyboard_clipboard_cancel) { }
            tile.addView(View(context).apply { setBackgroundColor(color(R.color.rule)) },
                LinearLayout.LayoutParams(-1, maxOf(1, dp(0.5f))).apply { marginStart = dp(12f); marginEnd = dp(12f) })
            tile.addView(actions, LinearLayout.LayoutParams(-1, -2))
            tile.post { tile.requestRectangleOnScreen(Rect(0, 0, tile.width, tile.height)) }
        }
        body.addView(tile, LinearLayout.LayoutParams(-1, -2).apply {
            val side = dp(KeyboardMetrics.SIDE + KeyboardMetrics.GAP / 2)
            marginStart = side; marginEnd = side; topMargin = dp(KeyboardMetrics.GAP)
        })
    }

    /** A key's own look: its colour and corner, darker while pressed; a held tile keeps the pressed colour. */
    private fun keyShape(held: Boolean): StateListDrawable {
        fun shape(c: Int) = GradientDrawable().apply { cornerRadius = KeyboardMetrics.CORNER * density; setColor(color(c)) }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), shape(R.color.pressed))
            addState(intArrayOf(), shape(if (held) R.color.modifier else R.color.key))
        }
    }

    private fun action(label: Int, act: () -> Unit) = text(s(label), 15f, 500, R.color.ink).apply {
        gravity = Gravity.CENTER; minWidth = dp(48f); minHeight = dp(44f); setPadding(dp(12f), 0, dp(12f), 0)
        isFocusable = true; setOnClickListener { act() }
    }

    private fun text(value: String, size: Float, weight: Int, color: Int) = TextView(context).apply {
        text = value; setTextSize(TypedValue.COMPLEX_UNIT_DIP, size); useInter(weight); includeFontPadding = false
        setTextColor(color(color))
    }
}
