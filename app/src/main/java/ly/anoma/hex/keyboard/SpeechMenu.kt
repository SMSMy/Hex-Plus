package ly.anoma.hex.keyboard

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.media.AudioManager
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import ly.anoma.hex.R
import ly.anoma.hex.label
import ly.anoma.hex.speech.DictationLanguage
import ly.anoma.hex.speech.SpeechEngine
import ly.anoma.hex.speech.SpokenCleanup
import ly.anoma.hex.speech.Style
import ly.anoma.hex.useInter
import kotlin.math.roundToInt

/** Stays inside the IME window; opening a choice never changes the active editor.
 * Uses the locale's own layout direction so Arabic rows read right-to-left (title on the right, switch/value/chevron
 * on the left) while English reads left-to-right, instead of inheriting the keyboard plane's forced LTR direction. */
internal class SpeechMenu(context: Context, private val ime: HexKeyboard, private val paints: KeyPaints,
                          private val title: (String) -> Unit, private val close: () -> Unit,
                          private val openClipboardSearch: () -> Unit = {},
                          private val openClipboardAdd: () -> Unit = {}) : ScrollView(context) {
    private enum class Page(val title: Int) {
        Home(R.string.keyboard_menu), Style(R.string.keyboard_menu_style), Language(R.string.keyboard_menu_language),
        Engine(R.string.keyboard_menu_engine),
        NextDictation(R.string.keyboard_menu_next_dictation), Feedback(R.string.keyboard_menu_feedback),
        Accents(R.string.keyboard_menu_accents), Clipboard(R.string.keyboard_menu_clipboard),
    }
    private val body = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_LOCALE
    }
    private var page = Page.Home
    /** Clipboard history's page; [direct]: opened from the strip's tool, so going back leaves the menu. */
    private val clipboard = ClipboardPage(
        context = context,
        paints = paints,
        body = body,
        paste = { close(); ime.pasteCopied(it) },
        pasteImage = { path, mime -> close(); ime.pasteClipboardImage(path, mime) },
        retentionLabel = {
            context.getString(
                when (ime.feedback.clipboardRetention) {
                    ClipboardRetention.Permanent -> R.string.clipboard_retention_permanent_short
                    ClipboardRetention.Temporary -> R.string.clipboard_retention_temporary_short
                    ClipboardRetention.Day -> R.string.clipboard_retention_day_short
                    ClipboardRetention.Week -> R.string.clipboard_retention_week_short
                }
            )
        },
        loadThumbnail = ime::loadClipboardThumbnail,
        cleanLinks = { ime.feedback.smartPasteCleanLinks },
        openSearch = openClipboardSearch,
        openAdd = openClipboardAdd,
        allowSearch = { !ime.engine.secure },
        redraw = { show(Page.Clipboard) },
    )
    private var direct = false
    private val prefs get() = ime.preferences
    private val isRtl get() = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL

    init {
        layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        body.setPadding(dp(8), dp(6), dp(8), dp(14))
        addView(body); isFillViewport = true
    }

    private fun dp(n: Int) = (resources.displayMetrics.density * n).roundToInt()
    private fun s(id: Int) = context.getString(id)
    private fun engineLabel(e: SpeechEngine): String = s(when (e) {
        SpeechEngine.Cohere -> R.string.speech_engine_cohere
        SpeechEngine.TinyAsr -> R.string.speech_engine_tinyasr
        SpeechEngine.Whisper -> R.string.speech_engine_whisper
    })
    private fun more(value: String) = context.getString(R.string.keyboard_menu_more_value, value)
    private fun onOff(on: Boolean) = s(if (on) R.string.keyboard_on else R.string.keyboard_off)
    private val chosen get() = s(R.string.keyboard_menu_chosen)
    fun home() = show(Page.Home)
    fun language() = show(Page.Language)

    fun accents(values: List<String>, pick: (String) -> Unit) {
        page = Page.Accents; title(s(page.title)); body.removeAllViews(); scrollTo(0, 0)
        values.forEach { v -> actionRow(v) { pick(v) } }
    }

    /** Automatic with the language it dictates in now, in that language's own name ("Automatic · English"): it
     * follows the keyboard layout or the phone, never the speech, so the menu says which one it is. With Labs › Automatic
     * listens for the language choosing among several, it names none ("Automatic"), and its entry in the list names
     * them all ([choices]: "Automatic · English, Español"). */
    private fun automatic(choices: Boolean = false): String {
        val among = prefs.automaticCandidates
        if (among.size <= 1) return s(R.string.keyboard_menu_automatic) + " · " + among.first().label
        return s(R.string.keyboard_menu_automatic) + if (choices) " · " + among.joinToString(s(R.string.language_list_separator)) { it.label } else ""
    }

    /** More characters came from a key, so going back leaves the menu. */
    fun back() { if (page == Page.Home || page == Page.Accents || page == Page.Clipboard && direct) close() else home() }
    fun clipboardPage(direct: Boolean) {
        this.direct = direct; clipboard.reset(); show(Page.Clipboard)
    }

    private fun show(next: Page) {
        // The Clipboard page redraws in place after a hold, Pin or Clear: it keeps its scroll.
        val again = next == Page.Clipboard && page == Page.Clipboard
        page = next; title(s(next.title)); body.removeAllViews(); if (!again) scrollTo(0, 0)
        when (next) {
            Page.Home -> {
                ime.updateMenuInfo()?.let { info ->
                    updateBannerRow(info) {
                        close()
                        ime.handleUpdateBadgeTap()
                    }
                }
                if (ime.assistantReady && !ime.engine.secure && ime.engine.learnsTyping)
                    navRow(s(R.string.ai_assistant_menu_row)) { ime.openAssistant() }
                // Labs › Keyboard › Clipboard history; also offered in secure fields for pasting saved items.
                if (ime.feedback.clipboardHistory)
                    navRow(s(R.string.keyboard_menu_clipboard)) { clipboardPage(direct = false) }
                // Dictation translation sits near the top with a clear switch, direction subtitle and instant next-dictation choice.
                toggleRow(
                    label = s(R.string.keyboard_menu_translate),
                    subtitle = if (prefs.translation) s(R.string.keyboard_menu_translate_active) else s(R.string.keyboard_menu_translate_hint),
                    checked = prefs.translation,
                    activeSubtitle = true,
                ) {
                    prefs.translation = !prefs.translation; ime.nextEnglish = null; home()
                }
                if (prefs.translation && prefs.translatable) {
                    segmentedRow(
                        firstLabel = s(R.string.keyboard_paste_english),
                        secondLabel = s(R.string.keyboard_paste_spoken),
                        firstSelected = ime.nextEnglish != false,
                    ) { english -> ime.nextEnglish = english; home() }
                }
                navRow(s(R.string.keyboard_menu_language), more(prefs.language?.label ?: automatic())) { show(Page.Language) }
                navRow(s(R.string.keyboard_menu_engine), more(engineLabel(prefs.speechEngine))) { show(Page.Engine) }
                navRow(s(R.string.keyboard_menu_style), more(s(prefs.style.label))) { show(Page.Style) }
                // Cleanup repairs English, Spanish, German, Norwegian and Indonesian: another language explains why disabled.
                val cleanSupported = (prefs.language?.let { listOf(it) } ?: prefs.automaticCandidates).all { SpokenCleanup.supports(it.code) }
                toggleRow(
                    label = s(R.string.keyboard_menu_clean),
                    subtitle = if (cleanSupported) s(R.string.keyboard_menu_clean_hint) else s(R.string.keyboard_menu_clean_unavailable),
                    checked = cleanSupported && prefs.clean,
                    enabled = cleanSupported,
                ) {
                    prefs.clean = !prefs.clean; home()
                }
                navRow(s(R.string.keyboard_menu_feedback)) { show(Page.Feedback) }
                // Labs › Keyboard › Volume in the Hex menu: Android's own volume panel, as a volume key shows it. The
                // volume stays as it is until the person moves a slider; the keyboard and its field stay open.
                if (ime.feedback.volumeInMenu) actionRow(s(R.string.keyboard_menu_volume)) { close(); showVolumePanel() }
                // Labs › Keyboard › Voice bar from the Hex menu: the keys collapse into a dictation bar in this field.
                if (ime.feedback.voiceBarFromMenu && !ime.engine.secure)
                    actionRow(s(R.string.voice_only)) { close(); ime.collapseKeys() }
                // The system's own switcher sits in the navigation bar; this reaches the next keyboard without it.
                actionRow(s(R.string.keyboard_next)) { close(); ime.nextIme() }
            }
            Page.Feedback -> {
                val f = ime.feedback
                toggleRow(s(R.string.keyboard_menu_popups), s(R.string.keyboard_menu_popups_hint), f.popups) {
                    f.popups = !f.popups; show(next)
                }
                toggleRow(s(R.string.keyboard_menu_haptics), s(R.string.keyboard_menu_haptics_hint), f.haptics) {
                    f.haptics = !f.haptics; show(next)
                }
            }
            Page.Style -> Style.entries.forEach { value ->
                choiceRow(s(value.label), selected = prefs.style == value) { prefs.style = value; home() }
            }
            Page.Engine -> SpeechEngine.entries.forEach { value ->
                choiceRow(engineLabel(value), selected = prefs.speechEngine == value) { prefs.speechEngine = value; home() }
            }
            // Labs › Keyboard › Recent languages first: the last languages picked here lead, after Automatic. Off, the
            // order is fixed and nothing is recorded.
            Page.Language -> {
                val recent = ime.feedback.recentLanguagesFirst
                val languages = if (recent) DictationLanguage.recentFirst(prefs.recentLanguages) else DictationLanguage.supported
                (listOf(null) + languages).forEach { value ->
                    choiceRow(value?.label ?: automatic(choices = true), selected = prefs.language == value) {
                        prefs.language = value; ime.nextEnglish = null
                        if (recent && value != null) prefs.recentLanguages = DictationLanguage.recorded(prefs.recentLanguages, value)
                        close()
                    }
                }
            }
            Page.NextDictation -> listOf(true, false).forEach { english ->
                choiceRow(s(if (english) R.string.keyboard_paste_english else R.string.keyboard_paste_spoken),
                    selected = (ime.nextEnglish ?: true) == english) {
                    ime.nextEnglish = english; close()
                }
            }
            Page.Accents -> Unit
            Page.Clipboard -> clipboard.fill()
        }
    }

    /** Android chooses the stream (media while something plays, else its default), as a volume key would; ADJUST_SAME
     * changes nothing, so it needs no permission or Do Not Disturb access. */
    private fun showVolumePanel() {
        context.getSystemService(AudioManager::class.java)?.adjustSuggestedStreamVolume(
            AudioManager.ADJUST_SAME, AudioManager.USE_DEFAULT_STREAM_TYPE, AudioManager.FLAG_SHOW_UI)
    }

    private fun cardBackground(selected: Boolean = false, pressedColor: Int = paints.surfaceAlt): StateListDrawable {
        fun shape(c: Int) = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(c)
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), shape(paints.pressed))
            addState(intArrayOf(), shape(if (selected) pressedColor else paints.surface))
        }
    }

    private fun labelText(value: String, size: Float = 15f, weight: Int = 500, color: Int = paints.ink): TextView =
        TextView(context).apply {
            text = value
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, size)
            useInter(weight)
            includeFontPadding = false
            setTextColor(color)
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

    /** A subtle turquoise/emerald update row pinned at the top of the Hex menu when a new version is available. */
    private fun updateBannerRow(info: ly.anoma.hex.updates.Updates.MenuInfo, click: () -> Unit) {
        val line = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            gravity = Gravity.CENTER_VERTICAL
            background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat(); setColor(0x4414B8A6)
                })
                addState(intArrayOf(), GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat(); setColor(0x2214B8A6)
                    setStroke(maxOf(1, dp(1)), 0x6614B8A6)
                })
            }
            setPadding(dp(12), dp(8), dp(12), dp(8))
            minimumHeight = dp(48)
            isFocusable = true
            setOnClickListener { click() }
        }
        val texts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        texts.addView(labelText("Hex+ ${info.version}", size = 14.5f, weight = 600))
        texts.addView(labelText(s(R.string.updates_ready), size = 12f, weight = 450, color = paints.quiet).apply {
            setPadding(0, dp(2), 0, 0)
        })
        line.addView(texts, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(10)
        })
        line.addView(TextView(context).apply {
            text = info.label
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f)
            useInter(600)
            includeFontPadding = false
            setTextColor(0xFFFFFFFF.toInt())
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xFF0E9F84.toInt(), 0xFF059669.toInt()),
            ).apply { cornerRadius = dp(10).toFloat() }
            setPadding(dp(10), dp(5), dp(10), dp(5))
        })
        body.addView(line, LinearLayout.LayoutParams(-1, LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
    }

    /** A badge for navigation target rows (assistant, clipboard, language, style, feedback). */
    private fun navRow(label: String, value: String = "", subtitle: String? = null, click: () -> Unit) {
        val line = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            gravity = Gravity.CENTER_VERTICAL
            background = cardBackground()
            setPadding(dp(12), dp(8), dp(12), dp(8))
            minimumHeight = dp(48)
            isFocusable = true
            contentDescription = when {
                !value.isEmpty() -> "$label, ${value.trimEnd(' ', '›', '‹')}"
                !subtitle.isNullOrEmpty() -> "$label, $subtitle"
                else -> label
            }
            setOnClickListener { click() }
        }
        val texts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        texts.addView(labelText(label))
        if (!subtitle.isNullOrEmpty()) {
            texts.addView(labelText(subtitle, size = 12.5f, weight = 450, color = paints.quiet).apply {
                setLineSpacing(0f, 1.1f); maxLines = 2; ellipsize = TextUtils.TruncateAt.END
                setPadding(0, dp(2), 0, 0)
            })
        }
        line.addView(texts, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = if (!value.isEmpty()) dp(10) else 0
        })
        if (!value.isEmpty()) {
            val cleaned = value.trimEnd(' ', '›', '‹')
            line.addView(labelText(cleaned, size = 13f, weight = 500, color = paints.ink).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                background = GradientDrawable().apply {
                    cornerRadius = dp(8).toFloat()
                    setColor(paints.background)
                }
                setPadding(dp(10), dp(4), dp(10), dp(4))
            })
        }
        line.addView(labelText(if (isRtl) "‹" else "›", size = 18f, weight = 550, color = paints.quiet).apply {
            setPaddingRelative(dp(6), 0, 0, 0)
        })
        body.addView(line, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(6)
        })
    }

    /** Physical-switch row: title + explanatory/status subtitle on the start side, crisp pill switch on the end side. */
    private fun toggleRow(label: String, subtitle: String? = null, checked: Boolean, enabled: Boolean = true,
                          activeSubtitle: Boolean = false, click: () -> Unit) {
        val line = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            gravity = Gravity.CENTER_VERTICAL
            background = cardBackground(selected = enabled && checked)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            minimumHeight = dp(50)
            alpha = if (enabled) 1f else 0.58f
            isFocusable = enabled
            isClickable = enabled
            contentDescription = if (enabled) "$label, ${onOff(checked)}" + (if (!subtitle.isNullOrEmpty()) ", $subtitle" else "")
            else "$label, ${subtitle ?: s(R.string.keyboard_menu_clean_unavailable)}"
            if (enabled) setOnClickListener { click() }
        }
        val texts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        texts.addView(labelText(label))
        if (!subtitle.isNullOrEmpty()) {
            val subColor = if (enabled && checked && activeSubtitle) paints.highlight else paints.quiet
            texts.addView(labelText(subtitle, size = 12.5f, weight = if (enabled && checked && activeSubtitle) 500 else 450, color = subColor).apply {
                setLineSpacing(0f, 1.1f); maxLines = 2; ellipsize = TextUtils.TruncateAt.END
                setPadding(0, dp(2), 0, 0)
            })
        }
        line.addView(texts, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(12) })
        // Custom pill switch works cleanly inside InputMethodService without requiring Material themes.
        val switchWidth = dp(44)
        val switchHeight = dp(24)
        val thumbSize = dp(18)
        val track = FrameLayout(context).apply {
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            background = GradientDrawable().apply {
                cornerRadius = switchHeight / 2f
                setColor(if (enabled && checked) paints.highlight else paints.background)
                if (!(enabled && checked)) setStroke(maxOf(1, dp(1)), paints.rule)
            }
        }
        val thumb = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (enabled && checked) 0xFFFFFFFF.toInt() else paints.quiet)
            }
        }
        track.addView(thumb, FrameLayout.LayoutParams(thumbSize, thumbSize).apply {
            gravity = Gravity.CENTER_VERTICAL or if (checked) Gravity.END else Gravity.START
            if (checked) marginEnd = dp(3) else marginStart = dp(3)
        })
        line.addView(track, LinearLayout.LayoutParams(switchWidth, switchHeight))
        body.addView(line, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(6)
        })
    }

    /** Compact 2-option pill for next-dictation direction right under Translate what I say. */
    private fun segmentedRow(firstLabel: String, secondLabel: String, firstSelected: Boolean, onPickFirst: (Boolean) -> Unit) {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            background = cardBackground(selected = true)
            setPadding(dp(4), dp(4), dp(4), dp(4))
            weightSum = 2f
        }
        fun segment(label: String, active: Boolean, pick: () -> Unit): TextView =
            TextView(context).apply {
                text = label
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f)
                useInter(if (active) 600 else 450)
                gravity = Gravity.CENTER
                includeFontPadding = false
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                isFocusable = true
                minimumHeight = dp(34)
                setPadding(dp(8), 0, dp(8), 0)
                setTextColor(if (active) paints.ink else paints.quiet)
                background = GradientDrawable().apply {
                    cornerRadius = dp(9).toFloat()
                    setColor(if (active) paints.surface else 0x00000000)
                }
                setOnClickListener { pick() }
            }
        row.addView(segment(firstLabel, firstSelected) { onPickFirst(true) },
            LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(2) })
        row.addView(segment(secondLabel, !firstSelected) { onPickFirst(false) },
            LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(2) })
        body.addView(row, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(2)
            bottomMargin = dp(8)
        })
    }

    /** Selectable list row (style, language, next dictation). */
    private fun choiceRow(label: String, selected: Boolean, click: () -> Unit) {
        val line = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            gravity = Gravity.CENTER_VERTICAL
            background = cardBackground(selected = selected)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            minimumHeight = dp(46)
            isFocusable = true
            contentDescription = label + if (selected) ", ${s(R.string.keyboard_menu_chosen)}" else ""
            setOnClickListener { click() }
        }
        line.addView(labelText(label, weight = if (selected) 550 else 450),
            LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
        if (selected) {
            line.addView(labelText(chosen, size = 16f, weight = 700, color = paints.highlight).apply {
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            })
        }
        body.addView(line, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(6)
        })
    }

    /** Simple action row (volume, voice-only bar, next keyboard, accents). */
    private fun actionRow(label: String, click: () -> Unit) {
        val line = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            gravity = Gravity.CENTER_VERTICAL
            background = cardBackground()
            setPadding(dp(12), dp(8), dp(12), dp(8))
            minimumHeight = dp(46)
            isFocusable = true
            contentDescription = label
            setOnClickListener { click() }
        }
        line.addView(labelText(label, weight = 500), LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        body.addView(line, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(6)
        })
    }
}
