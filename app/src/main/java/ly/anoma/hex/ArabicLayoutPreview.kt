package ly.anoma.hex

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ly.anoma.hex.keyboard.ArabicLayoutStyle
import ly.anoma.hex.keyboard.EnterKey
import ly.anoma.hex.keyboard.KeyboardLetters
import ly.anoma.hex.keyboard.KeyboardMetrics
import ly.anoma.hex.keyboard.KeyboardPage
import ly.anoma.hex.keyboard.LetterFeedback
import ly.anoma.hex.speech.Spoken

/** Visual picker for the 5 ready-made Arabic layouts: each card draws a live miniature keyboard preview
 * (LTR keycap order matching the real keyboard even in RTL UI) and applies immediately on tap without leaving. */
@Composable
internal fun ArabicLayoutPickerPage(
    selected: ArabicLayoutStyle,
    harakatKey: Boolean,
    keyHints: Boolean,
    latinDigits: Boolean,
    onToggleLatinDigits: (Boolean) -> Unit = {},
    onToggleHarakat: (Boolean) -> Unit = {},
    onSelect: (ArabicLayoutStyle) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card {
            Toggle(
                title = stringResource(R.string.settings_arabic_latin_digits),
                note = stringResource(R.string.settings_arabic_latin_digits_detail),
                on = latinDigits,
                noteLines = 2,
                titleLines = 2,
            ) { onToggleLatinDigits(it) }
            Rule()
            Toggle(
                title = stringResource(R.string.settings_arabic_harakat_key),
                note = stringResource(R.string.settings_arabic_harakat_key_detail),
                on = harakatKey,
                noteLines = 2,
                titleLines = 2,
            ) { onToggleHarakat(it) }
        }
        Label(stringResource(R.string.arabic_layout_picker_hint), muted = true, size = 14, lines = Int.MAX_VALUE)
        for (style in ArabicLayoutStyle.entries) {
            val chosen = style == selected
            val previewPage = KeyboardPage(
                language = Spoken.Arabic,
                symbols = false,
                more = false,
                shifted = false,
                locked = false,
                enter = EnterKey(null, 0),
                arabicStyle = style,
                arabicHarakatKey = harakatKey,
                arabicLatinDigits = latinDigits,
            )
            val base = KeyboardLetters.rows(previewPage.letterLayout)
            val counts = "${base[0].length} · ${base[1].length} · ${base[2].length}"
            val shape = RoundedCornerShape(14.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(colorResource(R.color.sheet))
                    .border(
                        width = if (chosen) 2.dp else 1.dp,
                        color = colorResource(if (chosen) R.color.toggle_on else R.color.rule),
                        shape = shape,
                    )
                    .clickable(role = Role.RadioButton) { onSelect(style) }
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Label(
                        stringResource(style.label),
                        size = 16,
                        weight = FontWeight.SemiBold,
                        mod = Modifier.weight(1f),
                    )
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(colorResource(R.color.keyboard))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Label(counts, size = 12, muted = true)
                    }
                    if (chosen) {
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(colorResource(R.color.toggle_on))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Label(
                                stringResource(R.string.arabic_layout_selected) + " ✓",
                                size = 12,
                                weight = FontWeight.SemiBold,
                                inverted = true,
                            )
                        }
                    }
                }
                Label(stringResource(style.detail), size = 13, muted = true, lines = 3)
                Spacer(Modifier.height(4.dp))
                ArabicMiniKeyboard(previewPage, style, keyHints)
            }
        }
    }
}

@Composable
private fun ArabicMiniKeyboard(page: KeyboardPage, style: ArabicLayoutStyle, keyHints: Boolean) {
    val lines = page.lines
    val cols = KeyboardMetrics.columns(lines).toFloat()
    val rightSide = KeyboardMetrics.rightSideWidth(page, lines)
    val keyShape = RoundedCornerShape(4.dp)
    val keyPad = Modifier.padding(horizontal = 1.5.dp, vertical = 1.5.dp)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(colorResource(R.color.keyboard))
                .clearAndSetSemantics { }
                .padding(horizontal = 4.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            // Rows 1 and 2: centred letters (LTR order).
            for (rowIdx in 0..1) {
                val line = lines[rowIdx]
                val gapWeight = (cols - line.length) / 2f
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (gapWeight > 0f) Spacer(Modifier.weight(gapWeight))
                    for ((pos, ch) in line.withIndex()) {
                        val hint = if (keyHints) {
                            LetterFeedback.arabicHint(
                                ch, rowIdx, pos, numberRow = false, style = style,
                                currency = null, latinDigits = page.arabicLatinDigits,
                            )
                        } else null
                        MiniKeyCap(
                            text = ch.toString(),
                            hint = hint,
                            shape = keyShape,
                            textSize = if (cols >= 12f) 10.5f else 12f,
                            mod = Modifier.weight(1f).then(keyPad),
                        )
                    }
                    if (gapWeight > 0f) Spacer(Modifier.weight(gapWeight))
                }
            }
            // Row 3: no Shift on Arabic; optional Harakat key + Delete.
            val r3 = lines[2]
            val keyWeight = ((cols - rightSide) / r3.length).coerceAtLeast(0.65f)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                for ((pos, ch) in r3.withIndex()) {
                    if (ch == KeyboardLetters.ARABIC_HARAKAT) {
                        MiniKeyCap(
                            text = LetterFeedback.ARABIC_HARAKAT_KEY_LABEL,
                            hint = LetterFeedback.ARABIC_HARAKAT_KEY_HINT,
                            fillRes = R.color.modifier,
                            shape = keyShape,
                            textSize = 11f,
                            mod = Modifier.weight(keyWeight).then(keyPad),
                        )
                    } else {
                        val hint = if (keyHints) {
                            LetterFeedback.arabicHint(
                                ch, 2, pos, numberRow = false, style = style,
                                currency = null, latinDigits = page.arabicLatinDigits,
                            )
                        } else null
                        MiniKeyCap(
                            text = ch.toString(),
                            hint = hint,
                            shape = keyShape,
                            textSize = if (cols >= 12f) 10.5f else 12f,
                            mod = Modifier.weight(keyWeight).then(keyPad),
                        )
                    }
                }
                MiniIconCap(
                    iconRes = R.drawable.ic_delete,
                    fillRes = R.color.modifier,
                    shape = keyShape,
                    mod = Modifier.weight(rightSide).then(keyPad),
                )
            }
            // Bottom row: 123, comma (+ harakat hint if row 3 has none), globe, space, period (+ ؟), enter.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                MiniKeyCap(
                    text = if (page.easternArabicDigits) "١٢٣" else "123",
                    fillRes = R.color.modifier,
                    textSize = 8.5f,
                    shape = keyShape,
                    mod = Modifier.weight(1.5f).then(keyPad),
                )
                MiniKeyCap(
                    text = "،",
                    hint = if (!page.hasHarakatKey) LetterFeedback.ARABIC_HARAKAT_KEY_LABEL else null,
                    fillRes = R.color.modifier,
                    textSize = 11f,
                    shape = keyShape,
                    mod = Modifier.weight(1f).then(keyPad),
                )
                MiniIconCap(
                    iconRes = R.drawable.ic_globe,
                    fillRes = R.color.key,
                    shape = keyShape,
                    mod = Modifier.weight(1f).then(keyPad),
                )
                MiniKeyCap(
                    text = "العربية",
                    fillRes = R.color.key,
                    muted = true,
                    textSize = 9.5f,
                    shape = keyShape,
                    mod = Modifier.weight(4f).then(keyPad),
                )
                MiniKeyCap(
                    text = ".",
                    hint = if (keyHints) "؟" else null,
                    fillRes = R.color.modifier,
                    textSize = 11f,
                    shape = keyShape,
                    mod = Modifier.weight(1f).then(keyPad),
                )
                MiniIconCap(
                    iconRes = R.drawable.ic_enter,
                    fillRes = R.color.modifier,
                    shape = keyShape,
                    mod = Modifier.weight(1.5f).then(keyPad),
                )
            }
        }
    }
}

@Composable
private fun MiniKeyCap(
    text: String,
    hint: String? = null,
    fillRes: Int = R.color.key,
    muted: Boolean = false,
    textSize: Float = 12f,
    shape: RoundedCornerShape,
    mod: Modifier = Modifier,
) {
    Box(
        mod
            .height(29.dp)
            .clip(shape)
            .background(colorResource(fillRes)),
        contentAlignment = Alignment.Center,
    ) {
        if (hint != null && hint.isNotEmpty()) {
            BasicText(
                text = hint,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                style = TextStyle(
                    fontFamily = inter,
                    fontWeight = FontWeight.Medium,
                    fontSize = 6.5.sp,
                    lineHeight = 7.sp,
                    color = colorResource(R.color.quiet),
                ),
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 0.5.dp, end = 1.5.dp),
            )
        }
        BasicText(
            text = text,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
            style = TextStyle(
                fontFamily = inter,
                fontWeight = FontWeight.Normal,
                fontSize = textSize.sp,
                lineHeight = (textSize + 1.5f).sp,
                color = colorResource(if (muted) R.color.quiet else R.color.ink),
                textAlign = TextAlign.Center,
            ),
            modifier = Modifier.wrapContentHeight(Alignment.CenterVertically),
        )
    }
}

@Composable
private fun MiniIconCap(
    iconRes: Int,
    fillRes: Int,
    shape: RoundedCornerShape,
    mod: Modifier = Modifier,
) {
    Box(
        mod
            .height(29.dp)
            .clip(shape)
            .background(colorResource(fillRes)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            colorFilter = ColorFilter.tint(colorResource(R.color.ink)),
        )
    }
}
