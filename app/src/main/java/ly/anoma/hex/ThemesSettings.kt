package ly.anoma.hex

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ly.anoma.hex.keyboard.IdleBarMode
import ly.anoma.hex.keyboard.KeyColor
import ly.anoma.hex.keyboard.KeyCornerStyle
import ly.anoma.hex.keyboard.KeyTextScale
import ly.anoma.hex.keyboard.KeyboardBottomSpace
import ly.anoma.hex.keyboard.KeyboardFont
import ly.anoma.hex.keyboard.KeyboardShape
import ly.anoma.hex.typing.TypingPreferences

/** Settings › Themes: 2-column live theme previews (6 modern + 7 classic), key font, corner shape, key shadow,
 * idle bar mode, bottom space, Hex button side, and shortcuts to Height & Arabic Layout. */
@Composable
internal fun ThemesSettingsPage(
    typing: TypingPreferences,
    revision: Int,
    heightSummary: String,
    arabicStyleSummary: String,
    openHeight: () -> Unit,
    openArabicStyle: () -> Unit,
    openServicesCustomize: () -> Unit = {},
) {
    val context = LocalContext.current
    val dark = (LocalConfiguration.current.uiMode and
        android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
    val currentTheme = remember(revision) { typing.drawnKeyColor }
    val cornerStyle = remember(revision) { typing.keyCornerStyle }
    val keyShadow = remember(revision) { typing.keyShadow }
    val keyboardFont = remember(revision) { typing.keyboardFont }
    val keyTextScale = remember(revision) { typing.keyTextScale }
    val idleBarMode = remember(revision) { typing.idleBarMode }
    val bottomSpace = remember(revision) { typing.keyboardBottomSpace }
    val hexKeyLeft = remember(revision) { typing.hexKeyLeft }
    val keyboardShape = remember(revision) { typing.keyboardShape }
    val shapeGestures = remember(revision) { typing.shapeGestures }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1) Modern adaptive themes — 2-column grid of 6 live miniature previews
        Label(
            stringResource(R.string.themes_modern_section),
            muted = true,
            size = 14,
            mod = Modifier.padding(start = 16.dp),
        )
        val modern = KeyColor.modernThemes
        for (row in modern.chunked(2)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                for (theme in row) {
                    ThemePreviewCard(
                        theme = theme,
                        dark = dark,
                        selected = theme == currentTheme,
                        cornerStyle = cornerStyle,
                        keyShadow = keyShadow,
                        keyboardFont = keyboardFont,
                        mod = Modifier.weight(1f),
                        onClick = {
                            typing.keyColor = theme
                            typing.keyColors = true
                        },
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        // 2) Classic key colors
        Label(
            stringResource(R.string.themes_classic_section),
            muted = true,
            size = 14,
            mod = Modifier.padding(start = 16.dp),
        )
        Card {
            KeyColor.classicColors.forEachIndexed { index, color ->
                if (index != 0) Rule()
                val chosen = color == currentTheme
                val palette = remember(color, dark) {
                    KeyColor.resolvePalette(
                        color = color, dark = dark,
                        systemBg = context.getColor(R.color.keyboard),
                        systemKey = context.getColor(R.color.key),
                        systemMod = context.getColor(R.color.modifier),
                        systemSpace = context.getColor(R.color.key),
                        systemPressed = context.getColor(R.color.pressed),
                        systemInk = context.getColor(R.color.ink),
                        systemQuiet = context.getColor(R.color.quiet),
                        systemPopup = context.getColor(R.color.sheet),
                        systemPopupRim = context.getColor(R.color.modifier),
                    )
                }
                Row(
                    Modifier.fillMaxWidth()
                        .clickable(role = Role.RadioButton) {
                            typing.keyColor = color
                            typing.keyColors = color != KeyColor.Automatic
                        }
                        .heightIn(min = 54.dp)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Live 3-dot colour swatch: background, key, modifier
                    Row(
                        Modifier.size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(palette.background))
                            .border(1.dp, colorResource(R.color.rule), RoundedCornerShape(10.dp))
                            .padding(5.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(3.dp)).background(Color(palette.key)))
                        Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(3.dp)).background(Color(palette.modifier)))
                    }
                    Label(stringResource(color.label), weight = FontWeight.Medium, mod = Modifier.weight(1f))
                    if (chosen) Label("✓", size = 16, weight = FontWeight.Bold, muted = true)
                }
            }
        }

        // 3) Font & Key Shape card
        Label(
            stringResource(R.string.themes_style_section),
            muted = true,
            size = 14,
            mod = Modifier.padding(start = 16.dp),
        )
        Card {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label(stringResource(R.string.keyboard_font_title), weight = FontWeight.Medium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KeyboardFont.entries.forEach { font ->
                        val active = font == keyboardFont
                        SegmentChip(
                            text = stringResource(font.label),
                            active = active,
                            mod = Modifier.weight(1f),
                            onClick = { typing.keyboardFont = font },
                        )
                    }
                }
            }
            Rule()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label(stringResource(R.string.key_text_scale_title), weight = FontWeight.Medium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KeyTextScale.entries.forEach { scale ->
                        val active = scale == keyTextScale
                        SegmentChip(
                            text = stringResource(scale.label),
                            active = active,
                            mod = Modifier.weight(1f),
                            onClick = { typing.keyTextScale = scale },
                        )
                    }
                }
            }
            Rule()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label(stringResource(R.string.key_corner_title), weight = FontWeight.Medium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KeyCornerStyle.entries.forEach { style ->
                        val active = style == cornerStyle
                        SegmentChip(
                            text = stringResource(style.label),
                            active = active,
                            mod = Modifier.weight(1f),
                            onClick = { typing.keyCornerStyle = style },
                        )
                    }
                }
            }
            Rule()
            Toggle(
                title = stringResource(R.string.key_shadow_title),
                note = stringResource(R.string.key_shadow_detail),
                on = keyShadow,
            ) { typing.keyShadow = it }
        }

        // 4) Strip & comfort card
        Label(
            stringResource(R.string.themes_strip_section),
            muted = true,
            size = 14,
            mod = Modifier.padding(start = 16.dp),
        )
        Card {
            Label(
                stringResource(R.string.idle_bar_title),
                weight = FontWeight.Medium,
                mod = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 4.dp),
            )
            IdleBarMode.entries.forEachIndexed { index, mode ->
                if (index != 0) Rule()
                Entry(
                    title = stringResource(mode.label),
                    note = stringResource(mode.detail),
                    value = if (mode == idleBarMode) "✓" else "",
                    action = { typing.idleBarMode = mode },
                    titleLines = 2,
                    noteLines = 3,
                )
            }
            Rule()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label(stringResource(R.string.settings_keyboard_shape), weight = FontWeight.Medium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    KeyboardShape.entries.forEach { shape ->
                        SegmentChip(
                            text = stringResource(shape.label),
                            active = shape == keyboardShape,
                            mod = Modifier.weight(1f),
                            onClick = { typing.keyboardShape = shape },
                        )
                    }
                }
            }
            Rule()
            Toggle(
                title = stringResource(R.string.settings_shape_gestures),
                note = stringResource(R.string.settings_shape_gestures_detail),
                on = shapeGestures,
                noteLines = 3,
            ) { typing.shapeGestures = it }
            Rule()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label(stringResource(R.string.bottom_space_title), weight = FontWeight.Medium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KeyboardBottomSpace.entries.forEach { space ->
                        SegmentChip(
                            text = stringResource(space.label),
                            active = space == bottomSpace,
                            mod = Modifier.weight(1f),
                            onClick = { typing.keyboardBottomSpace = space },
                        )
                    }
                }
            }
            Rule()
            Toggle(
                title = stringResource(R.string.hex_key_left),
                note = stringResource(R.string.themes_hex_key_left_detail),
                on = hexKeyLeft,
            ) { typing.hexKeyLeft = it }
            Rule()
            Entry(
                title = stringResource(R.string.settings_keyboard_height),
                value = heightSummary,
                action = openHeight,
            )
            Rule()
            Entry(
                title = stringResource(R.string.settings_arabic_layout),
                value = arabicStyleSummary,
                action = openArabicStyle,
            )
            Rule()
            Entry(
                title = stringResource(R.string.settings_services_customize),
                value = "›",
                action = openServicesCustomize,
            )
        }
    }
}

@Composable
private fun ThemePreviewCard(
    theme: KeyColor,
    dark: Boolean,
    selected: Boolean,
    cornerStyle: KeyCornerStyle,
    keyShadow: Boolean,
    keyboardFont: KeyboardFont,
    mod: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val palette = remember(theme, dark) {
        KeyColor.resolvePalette(
            color = theme, dark = dark,
            systemBg = context.getColor(R.color.keyboard),
            systemKey = context.getColor(R.color.key),
            systemMod = context.getColor(R.color.modifier),
            systemSpace = context.getColor(R.color.key),
            systemPressed = context.getColor(R.color.pressed),
            systemInk = context.getColor(R.color.ink),
            systemQuiet = context.getColor(R.color.quiet),
            systemPopup = context.getColor(R.color.sheet),
            systemPopupRim = context.getColor(R.color.modifier),
            dynamicPalette = if (theme == KeyColor.Dynamic) KeyColor.dynamicPalette(context, dark) else null,
        )
    }
    val shape = RoundedCornerShape(16.dp)
    val keyShape = RoundedCornerShape(cornerStyle.cornerDp.dp)
    val fontFamily = if (keyboardFont.usePlex) ibmPlexArabic else inter
    Column(
        mod
            .clip(shape)
            .background(colorResource(R.color.sheet))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = colorResource(if (selected) R.color.toggle_on else R.color.rule),
                shape = shape,
            )
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Mini live keyboard preview in LTR (matching physical key order).
        CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(Color(palette.background))
                    .clearAndSetSemantics { }
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // Mini strip: Hex button (left), digits 1 2 3, circular Services button (right)
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Box(
                        Modifier.size(16.dp).clip(RoundedCornerShape(50)).background(Color(palette.servicesBg)),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText("H", style = TextStyle(fontFamily = inter, fontWeight = FontWeight.Bold, fontSize = 8.sp, color = Color(palette.servicesInk)))
                    }
                    for (d in listOf("1", "2", "3")) {
                        Box(
                            Modifier.weight(1f).height(13.dp).clip(RoundedCornerShape(4.dp)).background(Color(palette.key)),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(d, style = TextStyle(fontFamily = fontFamily, fontSize = 7.5.sp, color = Color(palette.ink)))
                        }
                    }
                    Box(
                        Modifier.size(16.dp).clip(RoundedCornerShape(50)).background(Color(palette.servicesBg)),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText("◎", style = TextStyle(fontFamily = inter, fontSize = 7.5.sp, color = Color(palette.servicesInk)))
                    }
                }
                // 3 mini letter rows
                val rows = listOf("ضصثقفغعهخ", "شسيبلاتنم", "ءظطذدزروى")
                for ((rIdx, line) in rows.withIndex()) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (rIdx < 2) Spacer(Modifier.weight(0.35f))
                        for (ch in line) {
                            val isMod = rIdx == 2 && (ch == 'ء' || ch == 'ى')
                            Box(
                                Modifier.weight(1f).height(18.dp)
                                    .padding(bottom = if (keyShadow) 1.dp else 0.dp)
                                    .clip(keyShape)
                                    .background(Color(if (isMod) palette.modifier else palette.key)),
                                contentAlignment = Alignment.Center,
                            ) {
                                BasicText(
                                    ch.toString(),
                                    style = TextStyle(
                                        fontFamily = fontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 8.5.sp,
                                        color = Color(palette.ink),
                                        textAlign = TextAlign.Center,
                                    ),
                                    maxLines = 1,
                                )
                            }
                        }
                        if (rIdx < 2) Spacer(Modifier.weight(0.35f))
                    }
                }
                // Bottom row: space + accent return key
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Box(
                        Modifier.weight(1f).height(17.dp).clip(keyShape).background(Color(palette.modifier)),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText("123", style = TextStyle(fontFamily = fontFamily, fontSize = 6.5.sp, color = Color(palette.ink)))
                    }
                    Box(
                        Modifier.weight(2.6f).height(17.dp).clip(keyShape).background(Color(palette.space)),
                    )
                    Box(
                        Modifier.weight(1f).height(17.dp).clip(keyShape)
                            .background(Color(if (palette.accentReturn) palette.accent else palette.modifier)),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            "↵",
                            style = TextStyle(
                                fontFamily = inter,
                                fontSize = 8.sp,
                                color = Color(if (palette.accentReturn) palette.accentInk else palette.ink),
                            ),
                        )
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Label(
                stringResource(theme.label),
                size = 14,
                weight = FontWeight.SemiBold,
                mod = Modifier.weight(1f),
            )
            if (selected) {
                Label("✓", size = 14, weight = FontWeight.Bold, inverted = false,
                    mod = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(colorResource(R.color.toggle_on))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }
    }
}

@Composable
internal fun SegmentChip(
    text: String,
    active: Boolean,
    mod: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        mod
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) colorResource(R.color.ink) else colorResource(R.color.key))
            .border(1.dp, if (active) colorResource(R.color.ink) else colorResource(R.color.rule), RoundedCornerShape(10.dp))
            .clickable(role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            maxLines = 1,
            style = TextStyle(
                fontFamily = inter,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                fontSize = 13.sp,
                color = colorResource(if (active) R.color.page else R.color.ink),
                textAlign = TextAlign.Center,
            ),
        )
    }
}
