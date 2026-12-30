package ly.anoma.hex.keyboard

import android.content.Context
import android.content.res.ColorStateList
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
 * (pinned first). Tap types text or inserts an image; long-press opens Pin, Move, SmartPaste actions, Hide, Delete, Cancel. */
internal class ClipboardPage(
    private val context: Context,
    private val paints: KeyPaints,
    private val body: LinearLayout,
    private val paste: (String) -> Unit,
    private val pasteImage: (String, String) -> Unit = { _, _ -> },
    private val retentionLabel: () -> String = { "" },
    private val loadThumbnail: (String, (android.graphics.Bitmap?) -> Unit) -> Unit = { path, onReady ->
        onReady(ClipboardHistory.decodeImageFileThumbnail(context, path))
    },
    private val cleanLinks: () -> Boolean = { false },
    private val openSearch: () -> Unit = {},
    private val openAdd: () -> Unit = {},
    private val allowSearch: () -> Boolean = { true },
    private val redraw: () -> Unit,
) {
    /** The text or image path held for Pin/Delete/Hide, and whether Clear is asking. Reset when the page opens. */
    var holding: String? = null
    var clearing = false
    var filter = ClipboardFilter.All
    private var confirmingSecretPin: String? = null
    private val density = context.resources.displayMetrics.density
    private fun dp(n: Float) = (density * n).roundToInt()
    private fun s(id: Int) = context.getString(id)

    fun reset() {
        holding = null
        clearing = false
        filter = ClipboardFilter.All
        confirmingSecretPin = null
    }

    fun fill() {
        val allItems = ClipboardHistory.items(context)
        val items = ClipboardRules.filterByType(allItems, filter)
        if (allowSearch() && !clearing) {
            searchBar()
            filterRow(allItems)
        }
        if (allItems.isEmpty()) {
            body.addView(text(s(R.string.keyboard_clipboard_empty), 14f, 450, paints.quiet).apply {
                gravity = Gravity.CENTER; setPadding(dp(16f), dp(28f), dp(16f), dp(28f))
            }, LinearLayout.LayoutParams(-1, -2))
            return
        }
        if (items.isEmpty()) {
            body.addView(text(s(R.string.clipboard_filter_empty), 14f, 450, paints.quiet).apply {
                gravity = Gravity.CENTER; setPadding(dp(16f), dp(24f), dp(16f), dp(24f))
            }, LinearLayout.LayoutParams(-1, -2))
            return
        }
        header(items.count { !it.pinned })
        val pinnedItems = items.filter { it.pinned }
        val pinnedCount = pinnedItems.size
        items.forEach { item ->
            val pinnedIndex = if (item.pinned) {
                pinnedItems.indexOfFirst { if (item.isImage) it.imagePath == item.imagePath else (!it.isImage && it.text == item.text) }
            } else -1
            tile(item, pinnedIndex = pinnedIndex, pinnedCount = pinnedCount)
        }
        body.addView(View(context), LinearLayout.LayoutParams(-1, dp(KeyboardMetrics.GAP)))
    }

    private fun searchBar() {
        fun shape(c: Int) = GradientDrawable().apply { cornerRadius = dp(18f).toFloat(); setColor(c) }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        }
        val pill = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            isFocusable = true
            contentDescription = s(R.string.keyboard_clipboard_search_hint)
            background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), shape(paints.pressed))
                addState(intArrayOf(), shape(paints.key))
            }
            setPadding(dp(12f), 0, dp(12f), 0)
            setOnClickListener { holding = null; clearing = false; confirmingSecretPin = null; openSearch() }
        }
        pill.addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_action_search)
            imageTintList = ColorStateList.valueOf(paints.quiet)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(18f), dp(18f)))
        pill.addView(text(s(R.string.keyboard_clipboard_search_hint), 14f, 450, paints.quiet).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setPadding(dp(8f), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(pill, LinearLayout.LayoutParams(0, dp(38f), 1f))
        val addPill = text("+", 20f, 600, paints.accentInk).apply {
            gravity = Gravity.CENTER; includeFontPadding = false; isFocusable = true
            contentDescription = s(R.string.keyboard_clipboard_add_title)
            background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), shape(paints.accentPressed))
                addState(intArrayOf(), shape(paints.accent))
            }
            setOnClickListener { holding = null; clearing = false; confirmingSecretPin = null; openAdd() }
        }
        row.addView(addPill, LinearLayout.LayoutParams(dp(38f), dp(38f)).apply { marginStart = dp(6f) })
        body.addView(row, LinearLayout.LayoutParams(-1, dp(38f)).apply {
            val side = dp(KeyboardMetrics.SIDE + KeyboardMetrics.GAP / 2)
            marginStart = side; marginEnd = side; bottomMargin = dp(4f)
        })
    }

    private fun filterRow(allItems: List<CopiedText>) {
        val scroll = android.widget.HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        }
        val chips = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            gravity = Gravity.CENTER_VERTICAL
        }
        val entries = listOf(
            ClipboardFilter.All to R.string.clipboard_filter_all,
            ClipboardFilter.Links to R.string.clipboard_filter_links,
            ClipboardFilter.Numbers to R.string.clipboard_filter_numbers,
            ClipboardFilter.Text to R.string.clipboard_filter_text,
            ClipboardFilter.Images to R.string.clipboard_filter_images,
        )
        for ((idx, pair) in entries.withIndex()) {
            val (f, labelRes) = pair
            val active = f == filter
            val chip = text(s(labelRes), 12.5f, if (active) 600 else 450, if (active) paints.accentInk else paints.ink).apply {
                gravity = Gravity.CENTER; isFocusable = true; includeFontPadding = false
                setPadding(dp(11f), dp(6f), dp(11f), dp(6f))
                background = GradientDrawable().apply {
                    cornerRadius = dp(13f).toFloat()
                    setColor(if (active) paints.accent else paints.key)
                }
                setOnClickListener {
                    filter = f
                    holding = null; clearing = false; confirmingSecretPin = null
                    redraw()
                }
            }
            chips.addView(chip, LinearLayout.LayoutParams(-2, dp(28f)).apply {
                if (idx > 0) marginStart = dp(5f)
            })
        }
        scroll.addView(chips)
        body.addView(scroll, LinearLayout.LayoutParams(-1, dp(32f)).apply {
            val side = dp(KeyboardMetrics.SIDE + KeyboardMetrics.GAP / 2)
            marginStart = side; marginEnd = side; bottomMargin = dp(4f)
        })
    }

    private fun header(unpinned: Int) {
        val line = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(40f); setPaddingRelative(dp(16f), 0, dp(4f), 0)
        }
        if (clearing && unpinned > 0) {
            line.addView(text(context.resources.getQuantityString(R.plurals.keyboard_clipboard_clear_confirm, unpinned, unpinned),
                13f, 500, paints.ink).apply { maxLines = 2 }, LinearLayout.LayoutParams(0, -2, 1f))
            line.addView(action(R.string.keyboard_clipboard_cancel) { clearing = false; redraw() })
            line.addView(action(R.string.keyboard_clipboard_clear) {
                ClipboardHistory.clearUnpinned(context); clearing = false; redraw()
            })
        } else {
            val retention = retentionLabel().takeIf { it.isNotEmpty() }
            val hint = if (retention != null) "$retention · ${s(R.string.keyboard_clipboard_hint)} · ${s(R.string.keyboard_clipboard_encrypted_hint)}"
            else "${s(R.string.keyboard_clipboard_hint)} · ${s(R.string.keyboard_clipboard_encrypted_hint)}"
            line.addView(text(hint, 13f, 450, paints.quiet).apply { maxLines = 2 },
                LinearLayout.LayoutParams(0, -2, 1f))
            if (unpinned > 0) line.addView(action(R.string.keyboard_clipboard_clear) { clearing = true; holding = null; redraw() })
        }
        body.addView(line, LinearLayout.LayoutParams(-1, -2))
    }

    private fun pasteContent(item: CopiedText) {
        if (item.isImage) {
            pasteImage(item.imagePath!!, item.mimeType ?: "image/jpeg")
        } else {
            val out = if (cleanLinks()) SmartPaste.smartTransform(item.text, cleanLinks = true) else item.text
            paste(out)
        }
    }

    private fun tile(item: CopiedText, pinnedIndex: Int, pinnedCount: Int) {
        val key = if (item.isImage) item.imagePath!! else item.text
        val held = key == holding
        val tile = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = keyShape(held)
        }
        val rawLabel = if (item.isImage) s(R.string.keyboard_copied_image) else ClipboardRules.preview(item.text)
        val label = if (item.hidden) {
            if (item.isImage) s(R.string.keyboard_copied_hidden_image) else "••••••"
        } else rawLabel
        val type = if (item.isImage || item.hidden) ClipContentType.Text else SmartPaste.classify(item.text)
        val cleanUrl = if (!item.isImage && !item.hidden) SmartPaste.stripTrackingParams(item.text) else null
        val compactIban = if (!item.isImage && !item.hidden && type == ClipContentType.Iban) SmartPaste.normalizeIban(item.text) else null
        val formattedIban = if (compactIban != null) SmartPaste.formatIban(item.text) else null
        val normalizedPhone = if (!item.isImage && !item.hidden && type == ClipContentType.Phone) SmartPaste.normalizePhone(item.text) else null
        val otpCode = if (!item.isImage && !item.hidden && type == ClipContentType.Otp) OtpCode.find(item.text) else null

        val face = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12f), dp(10f), dp(12f), dp(10f)); minimumHeight = dp(44f)
            isFocusable = true
            contentDescription = buildString {
                append(label)
                if (item.pinned) append(", ").append(s(R.string.keyboard_clipboard_pinned))
                if (item.hidden) append(", ").append(s(R.string.keyboard_clipboard_hidden))
            }
            setOnClickListener {
                holding = null; clearing = false
                pasteContent(item)
            }
            setOnLongClickListener { holding = if (held) null else key; clearing = false; redraw(); true }
            ViewCompat.addAccessibilityAction(this, s(if (item.pinned) R.string.keyboard_clipboard_unpin else R.string.keyboard_clipboard_pin)) { _, _ ->
                if (item.isImage) ClipboardHistory.pinImage(context, item.imagePath!!, !item.pinned)
                else ClipboardHistory.pin(context, item.text, !item.pinned)
                redraw(); true
            }
            if (item.pinned && pinnedCount >= 2) {
                if (pinnedIndex > 0) {
                    ViewCompat.addAccessibilityAction(this, s(R.string.keyboard_clipboard_move_up)) { _, _ ->
                        if (item.isImage) ClipboardHistory.movePinnedImage(context, item.imagePath!!, up = true)
                        else ClipboardHistory.movePinned(context, item.text, up = true)
                        redraw(); true
                    }
                }
                if (pinnedIndex in 0 until pinnedCount - 1) {
                    ViewCompat.addAccessibilityAction(this, s(R.string.keyboard_clipboard_move_down)) { _, _ ->
                        if (item.isImage) ClipboardHistory.movePinnedImage(context, item.imagePath!!, up = false)
                        else ClipboardHistory.movePinned(context, item.text, up = false)
                        redraw(); true
                    }
                }
            }
            ViewCompat.addAccessibilityAction(this, s(if (item.hidden) R.string.keyboard_clipboard_show else R.string.keyboard_clipboard_hide)) { _, _ ->
                if (item.isImage) ClipboardHistory.setImageHidden(context, item.imagePath!!, !item.hidden)
                else ClipboardHistory.setHidden(context, item.text, !item.hidden)
                redraw(); true
            }
            if (cleanUrl != null) {
                ViewCompat.addAccessibilityAction(this, s(R.string.keyboard_clipboard_clean_link)) { _, _ ->
                    holding = null; clearing = false; paste(cleanUrl); true
                }
            }
            if (compactIban != null) {
                if (item.text.trim() != compactIban) {
                    ViewCompat.addAccessibilityAction(this, s(R.string.keyboard_clipboard_paste_compact_iban)) { _, _ ->
                        holding = null; clearing = false; paste(compactIban); true
                    }
                } else if (formattedIban != null) {
                    ViewCompat.addAccessibilityAction(this, s(R.string.keyboard_clipboard_paste_formatted_iban)) { _, _ ->
                        holding = null; clearing = false; paste(formattedIban); true
                    }
                }
            }
            if (normalizedPhone != null && normalizedPhone != item.text.trim()) {
                ViewCompat.addAccessibilityAction(this, s(R.string.keyboard_clipboard_paste_digits)) { _, _ ->
                    holding = null; clearing = false; paste(normalizedPhone); true
                }
            }
            if (otpCode != null && otpCode != item.text.trim()) {
                ViewCompat.addAccessibilityAction(this, s(R.string.keyboard_clipboard_paste_code)) { _, _ ->
                    holding = null; clearing = false; paste(otpCode); true
                }
            }
            ViewCompat.addAccessibilityAction(this, s(R.string.keyboard_clipboard_delete)) { _, _ ->
                if (item.isImage) ClipboardHistory.deleteImage(context, item.imagePath!!)
                else ClipboardHistory.delete(context, item.text)
                redraw(); true
            }
        }
        if (item.isImage) {
            if (item.hidden) {
                val lock = ImageView(context).apply {
                    setImageResource(R.drawable.ic_eye_off)
                    imageTintList = ColorStateList.valueOf(paints.quiet)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }
                face.addView(lock, LinearLayout.LayoutParams(dp(64f), dp(48f)).apply { marginEnd = dp(10f) })
            } else {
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
        }
        val textWrap = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        textWrap.addView(text(label, if (item.isImage) 14f else 15f, 450, paints.ink).apply {
            maxLines = if (held) 2 else 3; ellipsize = TextUtils.TruncateAt.END
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        })
        val tagText = when {
            item.hidden -> s(R.string.keyboard_clipboard_hidden)
            type == ClipContentType.Url -> s(R.string.clipboard_type_url)
            type == ClipContentType.Email -> s(R.string.clipboard_type_email)
            type == ClipContentType.Phone -> s(R.string.clipboard_type_phone)
            type == ClipContentType.Iban -> s(R.string.clipboard_type_iban)
            type == ClipContentType.Otp -> s(R.string.clipboard_type_otp)
            else -> null
        }
        if (tagText != null) {
            textWrap.addView(text(tagText, 11f, 500, paints.highlight).apply {
                setPadding(0, dp(2f), 0, 0)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            })
        }
        face.addView(textWrap, LinearLayout.LayoutParams(0, -2, 1f))
        if (item.pinned) face.addView(text(s(R.string.keyboard_clipboard_pinned), 12f, 500, paints.quiet).apply {
            setPaddingRelative(dp(10f), 0, 0, 0); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        })
        tile.addView(face, LinearLayout.LayoutParams(-1, -2))
        if (held) {
            val actions = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
            fun add(labelRes: Int, act: () -> Unit) = actions.addView(action(labelRes) { act(); holding = null; redraw() },
                LinearLayout.LayoutParams(0, dp(44f), 1f))
            val secret = if (!item.isImage && !item.hidden) SmartPaste.detectSecret(item.text) else null
            actions.addView(action(if (item.pinned) R.string.keyboard_clipboard_unpin else R.string.keyboard_clipboard_pin) {
                if (item.pinned) {
                    if (item.isImage) ClipboardHistory.pinImage(context, item.imagePath!!, false)
                    else ClipboardHistory.pin(context, item.text, false)
                    holding = null
                    confirmingSecretPin = null
                } else if (secret != null) {
                    confirmingSecretPin = key
                    holding = key
                } else {
                    if (item.isImage) ClipboardHistory.pinImage(context, item.imagePath!!, true)
                    else ClipboardHistory.pin(context, item.text, true)
                    holding = null
                    confirmingSecretPin = null
                }
                redraw()
            }, LinearLayout.LayoutParams(0, dp(44f), 1f))
            add(if (item.hidden) R.string.keyboard_clipboard_show else R.string.keyboard_clipboard_hide) {
                if (item.isImage) ClipboardHistory.setImageHidden(context, item.imagePath!!, !item.hidden)
                else ClipboardHistory.setHidden(context, item.text, !item.hidden)
            }
            add(R.string.keyboard_clipboard_delete) {
                if (item.isImage) ClipboardHistory.deleteImage(context, item.imagePath!!)
                else ClipboardHistory.delete(context, item.text)
            }
            add(R.string.keyboard_clipboard_cancel) { confirmingSecretPin = null }
            tile.addView(View(context).apply { setBackgroundColor(paints.rule) },
                LinearLayout.LayoutParams(-1, maxOf(1, dp(0.5f))).apply { marginStart = dp(12f); marginEnd = dp(12f) })
            tile.addView(actions, LinearLayout.LayoutParams(-1, -2))
            if (confirmingSecretPin == key && secret != null && !item.pinned) {
                tile.addView(View(context).apply { setBackgroundColor(paints.rule) },
                    LinearLayout.LayoutParams(-1, maxOf(1, dp(0.5f))).apply { marginStart = dp(12f); marginEnd = dp(12f) })
                val warnRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(12f), dp(6f), dp(4f), dp(6f))
                }
                warnRow.addView(text(s(R.string.clipboard_secret_pin_warning), 12f, 500, paints.accent).apply {
                    maxLines = 2
                }, LinearLayout.LayoutParams(0, -2, 1f))
                warnRow.addView(action(R.string.clipboard_secret_pin_confirm) {
                    ClipboardHistory.pin(context, item.text, true)
                    holding = null
                    confirmingSecretPin = null
                    redraw()
                })
                warnRow.addView(action(R.string.keyboard_clipboard_cancel) {
                    holding = null
                    confirmingSecretPin = null
                    redraw()
                })
                tile.addView(warnRow, LinearLayout.LayoutParams(-1, -2))
            }
            if (item.pinned && pinnedCount >= 2 && (pinnedIndex > 0 || pinnedIndex in 0 until pinnedCount - 1)) {
                tile.addView(View(context).apply { setBackgroundColor(paints.rule) },
                    LinearLayout.LayoutParams(-1, maxOf(1, dp(0.5f))).apply { marginStart = dp(12f); marginEnd = dp(12f) })
                val moveRow = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
                if (pinnedIndex > 0) {
                    moveRow.addView(action(R.string.keyboard_clipboard_move_up) {
                        if (item.isImage) ClipboardHistory.movePinnedImage(context, item.imagePath!!, up = true)
                        else ClipboardHistory.movePinned(context, item.text, up = true)
                        redraw()
                    }, LinearLayout.LayoutParams(0, dp(42f), 1f))
                }
                if (pinnedIndex in 0 until pinnedCount - 1) {
                    moveRow.addView(action(R.string.keyboard_clipboard_move_down) {
                        if (item.isImage) ClipboardHistory.movePinnedImage(context, item.imagePath!!, up = false)
                        else ClipboardHistory.movePinned(context, item.text, up = false)
                        redraw()
                    }, LinearLayout.LayoutParams(0, dp(42f), 1f))
                }
                tile.addView(moveRow, LinearLayout.LayoutParams(-1, -2))
            }
            fun addSmartAction(labelRes: Int, value: String) {
                tile.addView(View(context).apply { setBackgroundColor(paints.rule) },
                    LinearLayout.LayoutParams(-1, maxOf(1, dp(0.5f))).apply { marginStart = dp(12f); marginEnd = dp(12f) })
                tile.addView(action(labelRes) {
                    holding = null; clearing = false; paste(value); redraw()
                }, LinearLayout.LayoutParams(-1, dp(42f)))
            }
            if (cleanUrl != null) addSmartAction(R.string.keyboard_clipboard_clean_link, cleanUrl)
            if (compactIban != null) {
                if (item.text.trim() != compactIban) {
                    addSmartAction(R.string.keyboard_clipboard_paste_compact_iban, compactIban)
                } else if (formattedIban != null) {
                    addSmartAction(R.string.keyboard_clipboard_paste_formatted_iban, formattedIban)
                }
            }
            if (normalizedPhone != null && normalizedPhone != item.text.trim()) {
                addSmartAction(R.string.keyboard_clipboard_paste_digits, normalizedPhone)
            }
            if (otpCode != null && otpCode != item.text.trim()) {
                addSmartAction(R.string.keyboard_clipboard_paste_code, otpCode)
            }
            tile.post { tile.requestRectangleOnScreen(Rect(0, 0, tile.width, tile.height)) }
        }
        body.addView(tile, LinearLayout.LayoutParams(-1, -2).apply {
            val side = dp(KeyboardMetrics.SIDE + KeyboardMetrics.GAP / 2)
            marginStart = side; marginEnd = side; topMargin = dp(KeyboardMetrics.GAP)
        })
    }

    private fun keyShape(held: Boolean): StateListDrawable {
        fun shape(c: Int) = GradientDrawable().apply { cornerRadius = KeyboardMetrics.CORNER * density; setColor(c) }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), shape(paints.pressed))
            addState(intArrayOf(), shape(if (held) paints.surfaceAlt else paints.surface))
        }
    }

    private fun action(label: Int, act: () -> Unit) = text(s(label), 15f, 500, paints.ink).apply {
        gravity = Gravity.CENTER; minWidth = dp(48f); minHeight = dp(44f); setPadding(dp(12f), 0, dp(12f), 0)
        isFocusable = true; setOnClickListener { act() }
    }

    private fun text(value: String, size: Float, weight: Int, color: Int) = TextView(context).apply {
        text = value; setTextSize(TypedValue.COMPLEX_UNIT_DIP, size); useInter(weight); includeFontPadding = false
        setTextColor(color)
    }
}
