package ly.anoma.hex.keyboard

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import ly.anoma.hex.R
import ly.anoma.hex.speech.AiCallResult
import ly.anoma.hex.speech.AiErrorKind
import ly.anoma.hex.speech.AiPrompts
import ly.anoma.hex.speech.AiTool
import ly.anoma.hex.speech.AiToolCatalog
import ly.anoma.hex.speech.AiToolConfig
import ly.anoma.hex.speech.AiToolSource
import ly.anoma.hex.useInter
import kotlin.math.roundToInt

/** In-keyboard writing assistant panel replacing the keys at [KeyboardView.menuHeight] height while open:
 * shows source preview, Field & Clipboard tool grids, «اكتب لي» launcher, loading/cancel, result with safe
 * replace/insert/copy/retry/back, and translated errors. RTL & 320 dp safe. */
internal class AssistantPanel(
    context: Context,
    private val ime: HexKeyboard,
    private val paints: KeyPaints,
    private val openRequestBar: () -> Unit,
    private val close: () -> Unit,
) : FrameLayout(context) {
    private enum class Screen { Tools, Loading, Result, Error }

    private val density = resources.displayMetrics.density
    private fun dp(value: Float) = (value * density).roundToInt()
    private val root = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setLayoutDirection(View.LAYOUT_DIRECTION_LOCALE)
        setPadding(dp(8f), dp(6f), dp(8f), dp(6f))
    }
    private val content = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    private var screen = Screen.Tools
    private var snapshot: FieldSnapshot? = null
    private var fieldNumber = 0
    private var activeTool: AiTool? = null
    private var sentInput = ""
    private var resultText = ""
    private var errorMessage = ""
    private var canRetry = false
    private var applyNotice: String? = null
    private var copied = false

    init {
        layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        val scroll = ScrollView(context).apply {
            isFillViewport = true
            overScrollMode = OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun open() {
        cancelRequest()
        fieldNumber = ime.currentFieldNumber
        snapshot = ime.readAssistantField()
        screen = Screen.Tools
        activeTool = null; sentInput = ""; resultText = ""; errorMessage = ""; canRetry = false
        applyNotice = null; copied = false
        render()
    }

    fun runWriteRequest(prompt: String) {
        val tool = AiToolCatalog.byId("write", ime.aiPrefs.tools) ?: return
        activeTool = tool
        sentInput = prompt
        applyNotice = null; copied = false
        startTool(tool, prompt)
    }

    fun handleBack(): Boolean {
        when (screen) {
            Screen.Loading -> { cancelRequest(); screen = Screen.Tools; applyNotice = null; render(); return true }
            Screen.Result, Screen.Error -> { screen = Screen.Tools; applyNotice = null; render(); return true }
            Screen.Tools -> { close(); return true }
        }
    }

    fun reset() {
        cancelRequest()
        screen = Screen.Tools
        content.removeAllViews()
    }

    private fun cancelRequest() {
        ime.cancelAssistant()
    }

    private fun startTool(tool: AiTool, input: String) {
        if (tool.id == "tashkeel" && AiPrompts.hasQuranMarkers(input)) {
            errorMessage = context.getString(R.string.ai_error_quran_tashkeel)
            canRetry = false
            screen = Screen.Error
            render()
            return
        }
        screen = Screen.Loading
        applyNotice = null
        render()
        ime.runAssistantTool(tool, input) { result ->
            when (result) {
                is AiCallResult.Success -> {
                    ime.recordAssistantUsage(result.tokensIn, result.tokensOut)
                    resultText = result.text
                    copied = false
                    applyNotice = null
                    screen = Screen.Result
                    render()
                }
                is AiCallResult.Failure -> {
                    if (result.kind == AiErrorKind.Cancelled) {
                        screen = Screen.Tools
                        render()
                    } else {
                        errorMessage = context.getString(result.kind.messageRes)
                        canRetry = result.kind != AiErrorKind.NotConfigured
                        screen = Screen.Error
                        render()
                    }
                }
            }
        }
    }

    private fun render() {
        content.removeAllViews()
        when (screen) {
            Screen.Tools -> renderTools()
            Screen.Loading -> renderLoading()
            Screen.Result -> renderResult()
            Screen.Error -> renderError()
        }
    }

    private fun badge(text: String, primary: Boolean, onClick: () -> Unit): TextView = TextView(context).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, if (primary) 14f else 13f)
        useInter(if (primary) 550 else 450)
        gravity = Gravity.CENTER
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
        isFocusable = true
        minimumHeight = dp(if (primary) 40f else 36f)
        setPadding(dp(10f), 0, dp(10f), 0)
        setTextColor(context.getColor(if (primary) R.color.page else R.color.ink))
        background = GradientDrawable().apply {
            cornerRadius = dp(if (primary) 18f else 10f).toFloat()
            setColor(context.getColor(if (primary) R.color.ink else R.color.key))
        }
        setOnClickListener { onClick() }
    }

    private fun textLine(text: String, size: Float = 13f, colorRes: Int = R.color.quiet, maxLines: Int = 2): TextView =
        TextView(context).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, size)
            useInter(450)
            setTextColor(context.getColor(colorRes))
            this.maxLines = maxLines
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
            setLineSpacing(0f, 1.1f)
            textDirection = TEXT_DIRECTION_ANY_RTL
        }

    private fun renderTools() {
        val snap = snapshot
        val banner = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply { cornerRadius = dp(10f).toFloat(); setColor(context.getColor(R.color.sheet)) }
            setPadding(dp(10f), dp(6f), dp(10f), dp(6f))
        }
        val sourceLabel = when {
            snap == null || snap.mode == FieldReadMode.Unavailable -> context.getString(R.string.ai_assistant_source_unavailable)
            snap.mode == FieldReadMode.Selection -> context.getString(R.string.ai_assistant_source_selected, AssistantText.preview(snap.text))
            snap.text.isBlank() -> context.getString(R.string.ai_assistant_source_empty)
            else -> context.getString(R.string.ai_assistant_source_field, AssistantText.preview(snap.text))
        }
        banner.addView(textLine(sourceLabel, size = 12.5f, colorRes = R.color.ink, maxLines = 2))
        if (snap?.truncated == true) {
            banner.addView(textLine(context.getString(R.string.ai_assistant_truncated_note), size = 11.5f, colorRes = R.color.quiet, maxLines = 2))
        }
        if (applyNotice != null) {
            banner.addView(textLine(applyNotice!!, size = 12.5f, colorRes = R.color.ink, maxLines = 2))
        }
        content.addView(banner, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(5f) })

        val config = ime.aiPrefs.tools
        val visible = AiToolCatalog.visible(config)
        val fieldTools = visible.filter { it.source == AiToolSource.Field }
        val clipTools = visible.filter { it.source == AiToolSource.Clipboard }
        val writeTool = visible.firstOrNull { it.source == AiToolSource.Request }

        if (writeTool != null) {
            content.addView(badge("✍️ " + context.getString(writeTool.labelRes), primary = true) {
                openRequestBar()
            }, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(5f) })
        }

        fun addGrid(titleRes: Int, tools: List<AiTool>, isClip: Boolean) {
            if (tools.isEmpty()) return
            content.addView(TextView(context).apply {
                text = context.getString(titleRes)
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f); useInter(500); setTextColor(context.getColor(R.color.quiet))
                includeFontPadding = false
                setPadding(dp(2f), dp(1f), dp(2f), dp(2f))
            })
            var i = 0
            while (i < tools.size) {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutDirection = View.LAYOUT_DIRECTION_LOCALE
                    weightSum = 2f
                }
                for (slot in 0..1) {
                    val tool = tools.getOrNull(i + slot)
                    if (tool != null) {
                        val label = tool.customName ?: context.getString(tool.labelRes)
                        val badge = badge(label, primary = false) { onPickTool(tool, isClip) }
                        row.addView(badge, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                            marginStart = if (slot == 1) dp(3f) else 0
                            marginEnd = if (slot == 1) 0 else dp(3f)
                        })
                    } else {
                        row.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
                    }
                }
                content.addView(row, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4f) })
                i += 2
            }
        }

        addGrid(R.string.ai_assistant_section_field, fieldTools, isClip = false)
        addGrid(R.string.ai_assistant_section_clipboard, clipTools, isClip = true)
    }

    private fun onPickTool(tool: AiTool, isClip: Boolean) {
        applyNotice = null
        if (isClip) {
            val clip = ime.readAssistantClipboard()
            if (clip.isNullOrBlank()) {
                applyNotice = context.getString(R.string.ai_assistant_no_clipboard)
                render()
                return
            }
            activeTool = tool; sentInput = clip; copied = false
            startTool(tool, clip)
            return
        }
        val snap = snapshot
        if (snap == null || snap.mode == FieldReadMode.Unavailable) {
            applyNotice = context.getString(R.string.ai_assistant_source_unavailable)
            render()
            return
        }
        if (snap.sentInput.isBlank()) {
            applyNotice = context.getString(R.string.ai_assistant_source_empty)
            render()
            return
        }
        activeTool = tool; sentInput = snap.sentInput; copied = false
        startTool(tool, snap.sentInput)
    }

    private fun renderLoading() {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            setPadding(0, dp(12f), 0, dp(8f))
        }
        box.addView(ProgressBar(context, null, 0, android.R.style.Widget_Material_ProgressBar_Small).apply {
            indeterminateTintList = ColorStateList.valueOf(context.getColor(R.color.ink))
        }, LinearLayout.LayoutParams(dp(24f), dp(24f)))
        val toolName = activeTool?.let { it.customName ?: context.getString(it.labelRes) }.orEmpty()
        if (toolName.isNotEmpty()) {
            box.addView(TextView(context).apply {
                text = toolName; setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f); useInter(550)
                setTextColor(context.getColor(R.color.ink)); includeFontPadding = false
                setPadding(0, dp(6f), 0, 0)
            })
        }
        box.addView(TextView(context).apply {
            text = context.getString(R.string.ai_assistant_loading)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f); useInter(450)
            setTextColor(context.getColor(R.color.quiet)); includeFontPadding = false
            setPadding(0, dp(2f), 0, dp(10f))
        })
        box.addView(badge(context.getString(R.string.ai_assistant_cancel), primary = false) {
            cancelRequest()
            screen = Screen.Tools
            render()
        }, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        content.addView(box, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    private fun renderResult() {
        val tool = activeTool
        val snap = snapshot
        if (tool?.replacesField == true && snap?.truncated == true) {
            content.addView(textLine(context.getString(R.string.ai_assistant_truncated_note), size = 11.5f, maxLines = 2),
                LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(3f) })
        }
        if (applyNotice != null) {
            content.addView(textLine(applyNotice!!, size = 12f, colorRes = R.color.ink, maxLines = 2),
                LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(3f) })
        }
        val box = TextView(context).apply {
            text = resultText
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f)
            useInter(450)
            setTextColor(context.getColor(R.color.ink))
            includeFontPadding = false
            setLineSpacing(0f, 1.15f)
            textDirection = TEXT_DIRECTION_ANY_RTL
            background = GradientDrawable().apply { cornerRadius = dp(10f).toFloat(); setColor(context.getColor(R.color.sheet)) }
            setPadding(dp(10f), dp(6f), dp(10f), dp(6f))
        }
        content.addView(box, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6f) })

        val actions = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            gravity = Gravity.CENTER_VERTICAL
        }
        if (tool != null && (!tool.replacesField || snap?.canReplace == true)) {
            val applyLabel = context.getString(if (tool.replacesField) R.string.ai_assistant_replace else R.string.ai_assistant_insert)
            actions.addView(badge(applyLabel, primary = true) {
                val t = activeTool ?: return@badge
                val body = sentInput
                val outcome = ime.applyAssistantResult(t, snap, body, resultText, fieldNumber)
                when (outcome) {
                    ApplyOutcome.Applied -> { applyNotice = null; close() }
                    ApplyOutcome.Changed -> { applyNotice = context.getString(R.string.ai_assistant_text_changed); render() }
                    ApplyOutcome.Unavailable -> { applyNotice = context.getString(R.string.ai_assistant_source_unavailable); render() }
                }
            }, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(4f) })
        }
        actions.addView(badge(context.getString(if (copied) R.string.ai_assistant_copied else R.string.ai_assistant_copy), primary = false) {
            ime.copyAssistantResult(resultText)
            copied = true
            render()
        }, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(4f) })
        actions.addView(badge(context.getString(R.string.ai_assistant_retry), primary = false) {
            val t = activeTool ?: return@badge
            copied = false; applyNotice = null
            startTool(t, sentInput)
        }, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(4f) })
        actions.addView(badge(context.getString(R.string.ai_assistant_back), primary = false) {
            screen = Screen.Tools; applyNotice = null; render()
        }, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        val actionsScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = OVER_SCROLL_NEVER
            addView(actions)
        }
        content.addView(actionsScroll, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    private fun renderError() {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            setPadding(dp(12f), dp(12f), dp(12f), dp(10f))
            background = GradientDrawable().apply { cornerRadius = dp(10f).toFloat(); setColor(context.getColor(R.color.sheet)) }
        }
        box.addView(textLine(errorMessage, size = 14f, colorRes = R.color.ink, maxLines = 4).apply {
            gravity = Gravity.CENTER
        })
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10f), 0, 0)
        }
        if (canRetry && activeTool != null) {
            row.addView(badge(context.getString(R.string.ai_assistant_retry), primary = true) {
                val t = activeTool ?: return@badge
                startTool(t, sentInput)
            }, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6f) })
        }
        row.addView(badge(context.getString(R.string.ai_assistant_back), primary = false) {
            screen = Screen.Tools; render()
        }, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        box.addView(row)
        content.addView(box, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    /** Field number captured when the panel opened, so apply/verify target the exact field the text came from. */
    fun capturedField(): Int = fieldNumber
}
