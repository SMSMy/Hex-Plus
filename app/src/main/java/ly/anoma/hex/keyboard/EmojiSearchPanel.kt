package ly.anoma.hex.keyboard

import android.content.Context
import android.content.res.AssetManager
import android.content.res.ColorStateList
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.io.IOException
import java.util.concurrent.Executor
import ly.anoma.hex.R
import ly.anoma.hex.typing.EmojiSearch
import ly.anoma.hex.useInter
import kotlin.math.roundToInt

/** Labs › Keyboard › Emoji search's query while its field is open: the keys type here ([KeyboardEngine.emojiQuery]),
 * never into the app's field. Return ends the search, as on iPhone Hex. Nothing typed here is kept. */
internal class EmojiQuery(private val changed: (String) -> Unit, private val done: () -> Unit) {
    var text = ""
        private set

    fun type(value: String) {
        if ('\n' in value) { done(); return }
        text = (text + value).take(MAX); changed(text)
    }

    /** Delete takes back the last character as people see it. */
    fun delete() {
        if (text.isEmpty()) return
        text = text.dropLast(DeleteSlide.lastCharacter(text)); changed(text)
    }

    fun clear() {
        if (text.isEmpty()) return
        text = ""; changed(text)
    }

    fun enter() = done()

    private companion object { const val MAX = 40 }
}

/** The bundled emoji search index, read once and lazily on [background] the first time a search opens; a failed read
 * behaves as an empty index and is never retried. */
internal class EmojiSearchIndex(private val assets: AssetManager, private val background: Executor) {
    @Volatile var index: EmojiSearch? = null
        private set
    @Volatile private var requested = false

    fun load(ready: () -> Unit) {
        synchronized(this) { if (requested) return; requested = true }
        background.execute {
            index = try {
                // Only what this platform can draw as a single emoji glyph (filters out broken multi-glyph ZWJ fallbacks).
                val paint = Paint().apply { textSize = 64f }
                val singleWidth = paint.measureText("😀").coerceAtLeast(1f)
                val drawable: (String) -> Boolean = { emoji ->
                    paint.hasGlyph(emoji) && paint.measureText(emoji) <= singleWidth * 1.45f
                }
                val enLines = assets.open(EmojiSearch.ASSET).bufferedReader(Charsets.UTF_8).use { it.readLines() }.asSequence()
                val arLines = runCatching {
                    assets.open(EmojiSearch.ASSET_AR).bufferedReader(Charsets.UTF_8).use { it.readLines() }.asSequence()
                }.getOrElse { emptySequence() }
                EmojiSearch.parse(enLines, drawable, arLines)
            } catch (_: IOException) {
                EmojiSearch.parse(emptySequence())
            }
            ready()
        }
    }
}

/** What an empty search offers: your recent emoji the phone can draw, then the everyday ones, then the index's first
 * (the smileys), up to [count], none twice. */
internal fun emojiStarters(recent: List<String>, index: EmojiSearch, count: Int): List<String> {
    val out = LinkedHashSet<String>()
    for (e in recent + EmojiSearch.EVERYDAY) if (e in index) out.add(e)
    for (e in index.first(count + out.size)) { if (out.size >= count) break; out.add(e) }
    return out.take(count)
}

/** The search's boost, as iPhone Hex's: your recent emoji, the newest 1 fading to 0 down the list (the picker keeps
 * no counts), or 0.5 for an everyday one, whichever is more. */
internal fun searchBoost(recent: List<String>): (String) -> Float {
    val at = recent.withIndex().associate { (i, e) -> e to 1f - i.toFloat() / maxOf(1, recent.size) }
    val everyday = EmojiSearch.EVERYDAY.toSet()
    return { maxOf(at[it] ?: 0f, if (it in everyday) 0.5f else 0f) }
}

/** Starting horizontal scroll for the emoji results row: in RTL, Android's HorizontalScrollView starts at x = 0 on
 * the left (which is the tail end in RTL), so scrolling to contentWidth - viewportWidth shows the first item at
 * the right edge. */
internal fun emojiSearchStartScrollX(isRtl: Boolean, contentWidth: Int, viewportWidth: Int): Int =
    if (isRtl) (contentWidth - viewportWidth).coerceAtLeast(0) else 0

/** The emoji panel's search: a single ready horizontal row of matching emojis on top (Gboard-style) and the search
 * field right below it with back button + clear button, above the automatically opened keys. [pick] inserts an emoji
 * into the app's field; [clearQuery] clears the text; [close] ends the search, back to the panel. */
internal class EmojiSearchView(context: Context, ink: Int, quiet: Int, fill: Int, pressed: Int,
                               private val pick: (String) -> Unit,
                               private val clearQuery: () -> Unit,
                               close: () -> Unit) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private fun dp(value: Float) = (value * density).roundToInt()
    private val ink = ink
    private val quiet = quiet
    private val pressed = pressed
    private val results = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        setPadding(dp(4f), 0, dp(4f), 0)
    }
    private val scroller = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER
        layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        isFillViewport = true
        addView(results)
    }
    private var pendingScroll: View.OnLayoutChangeListener? = null
    private val empty = TextView(context).apply {
        text = context.getString(R.string.emoji_search_none); setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f); useInter(450)
        setTextColor(quiet); gravity = Gravity.CENTER; visibility = GONE
    }
    private val query = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f); useInter(450); setTextColor(ink); isSingleLine = true; includeFontPadding = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val hint = TextView(context).apply {
        text = context.getString(R.string.emoji_search_hint); setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f); useInter(450)
        setTextColor(quiet); isSingleLine = true; includeFontPadding = false; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val caret = View(context).apply { setBackgroundColor(ink) }
    private val clearKey = FrameLayout(context).apply {
        contentDescription = context.getString(R.string.emoji_search_close); isFocusable = true
        addView(ImageView(context).apply { setImageResource(R.drawable.ic_cancel); imageTintList = ColorStateList.valueOf(quiet) },
            FrameLayout.LayoutParams(dp(18f), dp(18f), Gravity.CENTER))
    }
    private val barRow = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        setPadding(dp(8f), 0, dp(8f), 0)
    }
    private val field = LinearLayout(context)
    private var resultsHeight = 0

    init {
        orientation = VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        val area = FrameLayout(context)
        area.addView(scroller, FrameLayout.LayoutParams(-1, -1))
        area.addView(empty, FrameLayout.LayoutParams(-1, -1))
        addView(area, LayoutParams(-1, 0, 1f))
        val backKey = FrameLayout(context).apply {
            contentDescription = context.getString(R.string.emoji_search_close); isFocusable = true
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(fill) }
            setOnClickListener { close() }
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_back); imageTintList = ColorStateList.valueOf(ink)
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            }, FrameLayout.LayoutParams(dp(20f), dp(20f), Gravity.CENTER))
        }
        field.apply {
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply { cornerRadius = dp(19f).toFloat(); setColor(fill) }
            setPadding(dp(12f), 0, dp(2f), 0)
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_action_search); imageTintList = ColorStateList.valueOf(quiet)
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LayoutParams(dp(18f), dp(18f)))
            addView(query, LayoutParams(-2, -2).apply { marginStart = dp(8f) })
            addView(caret, LayoutParams(dp(1.5f).coerceAtLeast(1), dp(18f)).apply { marginStart = dp(1f) })
            addView(hint, LayoutParams(-2, -2).apply { marginStart = dp(1f) })
            addView(View(context), LayoutParams(0, 1, 1f))
            clearKey.setOnClickListener { if (query.text.isNotEmpty()) clearQuery() else close() }
            addView(clearKey, LayoutParams(dp(36f), dp(36f)))
        }
        field.isFocusable = true
        field.contentDescription = context.getString(R.string.emoji_search_hint)
        barRow.addView(backKey, LayoutParams(dp(36f), dp(36f)).apply { marginEnd = dp(8f) })
        barRow.addView(field, LayoutParams(0, dp(38f), 1f))
        addView(barRow, LayoutParams(-1, dp(46f)))
    }

    /** The single emoji row's height and the search field band's height. */
    fun size(results: Int, strip: Int) {
        resultsHeight = results
        val barH = maxOf(dp(44f), strip)
        barRow.layoutParams = (barRow.layoutParams as LayoutParams).also { it.height = barH }
        layoutParams = (layoutParams ?: LayoutParams(-1, 0)).also { it.height = results + barH }
    }

    private fun scrollToStart() {
        pendingScroll?.let { results.removeOnLayoutChangeListener(it) }
        pendingScroll = null
        val apply = {
            val rtl = scroller.layoutDirection == View.LAYOUT_DIRECTION_RTL
            scroller.scrollTo(emojiSearchStartScrollX(rtl, results.width, scroller.width), 0)
        }
        if (!results.isLayoutRequested && results.width > 0 && scroller.width > 0) {
            scroller.post { apply() }
            return
        }
        val listener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            pendingScroll?.let { results.removeOnLayoutChangeListener(it) }
            pendingScroll = null
            scroller.post { apply() }
        }
        pendingScroll = listener
        results.addOnLayoutChangeListener(listener)
        scroller.post { apply() }
    }

    fun show(text: String, emoji: List<String>, name: (String) -> String?) {
        query.text = text
        hint.visibility = if (text.isEmpty()) VISIBLE else GONE
        clearKey.visibility = if (text.isEmpty()) INVISIBLE else VISIBLE
        field.contentDescription = text.ifEmpty { context.getString(R.string.emoji_search_hint) }
        val cell = dp(46f)
        val rowH = if (resultsHeight > 0) resultsHeight else dp(50f)
        results.removeAllViews()
        for (e in emoji) results.addView(TextView(context).apply {
            this.text = e; gravity = Gravity.CENTER; setTextSize(TypedValue.COMPLEX_UNIT_DIP, 24f); includeFontPadding = false
            isSingleLine = true; maxLines = 1
            // Use system fallback rather than @font/inter_variable, which holds a monochrome U+2764 glyph.
            typeface = android.graphics.Typeface.DEFAULT
            setTextColor(ink); contentDescription = name(e) ?: e; isFocusable = true
            background = GradientDrawable().apply { cornerRadius = dp(8f).toFloat() }.let { shape ->
                android.graphics.drawable.StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_pressed), GradientDrawable().apply { cornerRadius = dp(8f).toFloat(); setColor(pressed) })
                    addState(intArrayOf(), shape)
                }
            }
            setOnClickListener { pick(e) }
        }, LayoutParams(cell, rowH))
        scrollToStart()
        empty.visibility = if (emoji.isEmpty() && text.isNotBlank()) VISIBLE else GONE
    }
}

/** The panel's top line with the lab on: a field-like bar that opens the search. */
internal class EmojiSearchBar(context: Context, quiet: Int, fill: Int, open: () -> Unit) : FrameLayout(context) {
    private val density = resources.displayMetrics.density
    private fun dp(value: Float) = (value * density).roundToInt()
    init {
        val pill = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12f), 0, dp(12f), 0)
            background = GradientDrawable().apply { cornerRadius = dp(18f).toFloat(); setColor(fill) }
            addView(ImageView(context).apply { setImageResource(R.drawable.ic_action_search); imageTintList = ColorStateList.valueOf(quiet) },
                LinearLayout.LayoutParams(dp(20f), dp(20f)))
            addView(TextView(context).apply {
                text = context.getString(R.string.emoji_search_hint); setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f); useInter(450)
                setTextColor(quiet); includeFontPadding = false
            }, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(8f) })
        }
        addView(pill, LayoutParams(-1, dp(36f), Gravity.CENTER_VERTICAL).apply { leftMargin = dp(8f); rightMargin = dp(8f) })
        contentDescription = context.getString(R.string.emoji_search_hint); isFocusable = true
        setOnClickListener { open() }
    }

    companion object { const val HEIGHT = 48f }
}
