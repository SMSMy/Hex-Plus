package ly.anoma.hex

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ly.anoma.hex.keyboard.IdleBarMode
import ly.anoma.hex.keyboard.QuickKey
import ly.anoma.hex.keyboard.ServiceCardId
import ly.anoma.hex.keyboard.ServicesHubConfig
import ly.anoma.hex.typing.TypingPreferences

private fun ServiceCardId.labelRes(): Int = when (this) {
    ServiceCardId.WritingAssistant -> R.string.services_writing_assistant
    ServiceCardId.Clipboard -> R.string.services_clipboard
    ServiceCardId.FixLayout -> R.string.services_fix_layout
    ServiceCardId.CopyAll -> R.string.services_copy_all
    ServiceCardId.CutAll -> R.string.services_cut_all
    ServiceCardId.DeleteAll -> R.string.services_delete_all
    ServiceCardId.DictationOptions -> R.string.services_dictation_options
    ServiceCardId.KeyboardSettings -> R.string.services_keyboard_settings
    ServiceCardId.HideKeyboard -> R.string.services_hide_keyboard
    ServiceCardId.PhoneKeyboard -> R.string.services_phone_keyboard
    ServiceCardId.Incognito -> R.string.services_incognito
}

/** Settings › Keyboard › Services Hub & Quick Keys customization. */
@Composable
internal fun ServicesCustomizePage(
    typing: TypingPreferences,
    revision: Int,
    onBackToThemes: () -> Unit = {},
) {
    val selectionTools = remember(revision) { typing.selectionTools }
    val order = remember(revision) { typing.servicesHubOrder }
    val quickKeys = remember(revision) { typing.quickBarKeys }
    val idleBarMode = remember(revision) { typing.idleBarMode }
    var labelDraft by remember { mutableStateOf("") }
    var textDraft by remember { mutableStateOf("") }
    val ink = colorResource(R.color.ink)

    // Theme-aware ink color helper via string/ColorResource is handled in composable below directly.

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card {
            Toggle(
                title = stringResource(R.string.selection_tools_title),
                note = stringResource(R.string.selection_tools_detail),
                on = selectionTools,
                noteLines = Int.MAX_VALUE,
                titleLines = 2,
            ) {
                typing.selectionTools = it
            }
        }

        Label(
            stringResource(R.string.services_order_title),
            muted = true,
            size = 14,
            mod = Modifier.padding(start = 16.dp),
        )
        Card {
            order.forEachIndexed { idx, id ->
                if (idx != 0) Rule()
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Label(
                        stringResource(id.labelRes()),
                        weight = FontWeight.Medium,
                        lines = 2,
                        mod = Modifier.weight(1f),
                    )
                    if (idx > 0) {
                        Action("↑") {
                            typing.servicesHubOrder = ServicesHubConfig.move(order, id, up = true)
                        }
                    }
                    if (idx < order.lastIndex) {
                        Action("↓") {
                            typing.servicesHubOrder = ServicesHubConfig.move(order, id, up = false)
                        }
                    }
                }
            }
            Rule()
            Entry(
                title = stringResource(R.string.services_order_reset),
                value = "",
                action = if (order != ServicesHubConfig.DEFAULT_ORDER) ({
                    typing.servicesHubOrder = ServicesHubConfig.DEFAULT_ORDER
                }) else null,
            )
        }

        Label(
            stringResource(R.string.quick_keys_title),
            muted = true,
            size = 14,
            mod = Modifier.padding(start = 16.dp),
        )
        Card {
            if (quickKeys.isEmpty()) {
                Label(
                    stringResource(R.string.quick_keys_empty),
                    size = 13,
                    muted = true,
                    lines = Int.MAX_VALUE,
                    mod = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            } else {
                quickKeys.forEachIndexed { idx, qk ->
                    if (idx != 0) Rule()
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Label(
                            qk.label + if (qk.label != qk.text) "  ·  ${qk.text}" else "",
                            weight = FontWeight.Medium,
                            lines = 1,
                            mod = Modifier.weight(1f),
                        )
                        Action("×") {
                            typing.quickBarKeys = quickKeys.filterIndexed { i, _ -> i != idx }
                        }
                    }
                }
            }
            if (quickKeys.size < ServicesHubConfig.MAX_QUICK_KEYS) {
                if (quickKeys.isNotEmpty()) Rule()
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Label(stringResource(R.string.quick_keys_presets), size = 13, muted = true)
                    for (row in ServicesHubConfig.PRESET_QUICK_KEYS.chunked(4)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { preset ->
                                SegmentChip(
                                    text = preset.label,
                                    active = quickKeys.any { it.label == preset.label && it.text == preset.text },
                                    mod = Modifier.weight(1f),
                                    onClick = {
                                        if (quickKeys.size < ServicesHubConfig.MAX_QUICK_KEYS &&
                                            quickKeys.none { it.label == preset.label && it.text == preset.text }
                                        ) {
                                            typing.quickBarKeys = quickKeys + preset
                                        }
                                    },
                                )
                            }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                Rule()
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Label(stringResource(R.string.quick_keys_custom_title), weight = FontWeight.Medium)
                    Label(stringResource(R.string.quick_keys_custom_detail), size = 12, muted = true, lines = Int.MAX_VALUE)
                    BasicTextField(
                        value = labelDraft,
                        onValueChange = { if (it.length <= ServicesHubConfig.MAX_LABEL_LEN) labelDraft = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 15.sp),
                        cursorBrush = SolidColor(ink),
                        decorationBox = { field ->
                            Box { if (labelDraft.isEmpty()) Label(stringResource(R.string.quick_keys_label_hint), muted = true, size = 14); field() }
                        },
                    )
                    BasicTextField(
                        value = textDraft,
                        onValueChange = { if (it.length <= ServicesHubConfig.MAX_TEXT_LEN) textDraft = it },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = 15.sp),
                        cursorBrush = SolidColor(ink),
                        decorationBox = { field ->
                            Box { if (textDraft.isEmpty()) Label(stringResource(R.string.quick_keys_text_hint), muted = true, size = 14); field() }
                        },
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Action(stringResource(R.string.quick_keys_add)) {
                            val cleaned = ServicesHubConfig.sanitizeQuickKey(labelDraft, textDraft)
                            if (cleaned != null && quickKeys.size < ServicesHubConfig.MAX_QUICK_KEYS) {
                                typing.quickBarKeys = quickKeys + cleaned
                                labelDraft = ""
                                textDraft = ""
                            }
                        }
                    }
                }
            }
            if (quickKeys.isNotEmpty() && idleBarMode != IdleBarMode.QuickKeys) {
                Rule()
                Entry(
                    title = stringResource(R.string.quick_keys_show_in_strip),
                    note = stringResource(R.string.quick_keys_show_in_strip_detail),
                    value = "",
                    action = { typing.idleBarMode = IdleBarMode.QuickKeys },
                    titleLines = 2,
                    noteLines = Int.MAX_VALUE,
                )
            }
        }
    }
}
