package ly.anoma.hex.keyboard

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.view.inputmethod.EditorInfo
import ly.anoma.hex.R

/** Keyboard corner shapes available under Themes. */
internal enum class KeyCornerStyle(val key: String, val label: Int, val cornerDp: Float) {
    Sharp("sharp", R.string.key_corner_sharp, 5f),
    Balanced("balanced", R.string.key_corner_balanced, 8.5f),
    Rounded("rounded", R.string.key_corner_rounded, 12f);

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Balanced
    }
}

/** Keyboard keycap font family options. */
internal enum class KeyboardFont(val key: String, val label: Int, val usePlex: Boolean) {
    Plex("plex", R.string.keyboard_font_plex, true),
    System("system", R.string.keyboard_font_system, false);

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Plex
    }
}

/** What the idle top strip shows when there are no active suggestions. */
internal enum class IdleBarMode(val key: String, val label: Int, val detail: Int) {
    NumbersBetweenWords("numbers_between_words", R.string.idle_bar_numbers_between_words, R.string.idle_bar_numbers_between_words_detail),
    NumbersIdleOnly("numbers_idle_only", R.string.idle_bar_numbers_idle_only, R.string.idle_bar_numbers_idle_only_detail),
    NumbersPinned("numbers_pinned", R.string.idle_bar_numbers_pinned, R.string.idle_bar_numbers_pinned_detail),
    QuickKeys("quick_keys", R.string.idle_bar_quick_keys, R.string.idle_bar_quick_keys_detail),
    Tools("tools", R.string.idle_bar_tools, R.string.idle_bar_tools_detail),
    Suggestions("suggestions", R.string.idle_bar_suggestions, R.string.idle_bar_suggestions_detail),
    NoBar("no_bar", R.string.idle_bar_no_bar, R.string.idle_bar_no_bar_detail);

    val isNumbersMode: Boolean
        get() = this == NumbersBetweenWords || this == NumbersIdleOnly || this == NumbersPinned

    companion object {
        fun of(key: String?): IdleBarMode = when (key) {
            "numbers" -> NumbersBetweenWords
            else -> entries.firstOrNull { it.key == key } ?: NumbersBetweenWords
        }
    }
}

/** Key label text scale for accessibility (100% / 115% / 130%), guarded by KeyLabels against clipping. */
internal enum class KeyTextScale(val key: String, val label: Int, val factor: Float) {
    Normal("normal", R.string.key_text_scale_100, 1.0f),
    Large("large", R.string.key_text_scale_115, 1.15f),
    ExtraLarge("extra_large", R.string.key_text_scale_130, 1.30f);

    companion object {
        fun of(key: String?): KeyTextScale = entries.firstOrNull { it.key == key } ?: Normal
    }
}

/** Target language for AI translation (long-press Enter / assistant translate tool). */
internal enum class TranslateTarget(val key: String, val label: Int) {
    Auto("auto", R.string.translate_target_auto),
    English("en", R.string.translate_target_english),
    Arabic("ar", R.string.translate_target_arabic);

    companion object {
        fun of(raw: String?) = entries.firstOrNull { it.key == raw } ?: Auto
    }
}

/** Extra bottom breathing room below the keyboard's bottom row (portrait). */
internal enum class KeyboardBottomSpace(val key: String, val label: Int, val extraDp: Float) {
    Compact("compact", R.string.bottom_space_compact, 0f),
    Comfortable("comfortable", R.string.bottom_space_comfortable, 14f);

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Compact
    }
}

/** Complete colour resolution for a theme in dark or light mode. Pure JVM-testable via [KeyColor.resolvePalette]. */
internal data class ThemePalette(
    val dark: Boolean,
    val background: Int,
    val key: Int,
    val modifier: Int,
    val space: Int,
    val pressed: Int,
    val ink: Int,
    val quiet: Int,
    val spaceQuiet: Int,
    val popup: Int,
    val popupRim: Int,
    val choice: Int,
    val choiceInk: Int,
    val accent: Int,
    val accentPressed: Int,
    val accentInk: Int,
    val servicesBg: Int,
    val servicesInk: Int,
    val accentReturn: Boolean,
) {
    val isLightBackground: Boolean
        get() {
            val r = (background ushr 16) and 0xFF
            val g = (background ushr 8) and 0xFF
            val b = background and 0xFF
            return (r * 299 + g * 587 + b * 114) / 1000 > 140
        }
}

/** Key themes: 7 legacy classic key colors + 7 modern adaptive themes (Obsidian default + Emerald, Graphite,
 * Parchment, Sandstone, Lavender, Dynamic Material You), all free and selectable from Settings › Themes. */
internal enum class KeyColor(
    val key: String,
    val label: Int,
    val keys: KeyColorSet? = null,
    val modern: Boolean = false,
    val darkPalette: ThemePalette? = null,
    val lightPalette: ThemePalette? = null,
) {
    // --- Modern adaptive themes (all free) ---
    Obsidian(
        "obsidian", R.string.theme_obsidian, modern = true,
        darkPalette = ThemePalette(
            dark = true,
            background = opaque(0x121216), key = opaque(0x26262C), modifier = opaque(0x2C2C33),
            space = opaque(0x26262C), pressed = opaque(0x3A3A44), ink = opaque(0xF5F6F8),
            quiet = opaque(0xA6ABB6), spaceQuiet = opaque(0xA6ABB6), popup = opaque(0x32323A),
            popupRim = opaque(0x484852), choice = opaque(0x3A3A44), choiceInk = opaque(0xF5F6F8),
            accent = opaque(0x1FB59A), accentPressed = opaque(0x16937D), accentInk = Color.WHITE,
            servicesBg = Color.WHITE, servicesInk = opaque(0x121216), accentReturn = false,
        ),
        lightPalette = ThemePalette(
            dark = false,
            background = opaque(0xE5E8EC), key = Color.WHITE, modifier = opaque(0xCED3DA),
            space = Color.WHITE, pressed = opaque(0xB7BDC6), ink = opaque(0x191C20),
            quiet = opaque(0x575E68), spaceQuiet = opaque(0x575E68), popup = Color.WHITE,
            popupRim = opaque(0xCED3DA), choice = opaque(0x191C20), choiceInk = Color.WHITE,
            accent = opaque(0x0E8A74), accentPressed = opaque(0x0B705E), accentInk = Color.WHITE,
            servicesBg = opaque(0x191C20), servicesInk = Color.WHITE, accentReturn = false,
        ),
    ),
    Emerald(
        "emerald", R.string.theme_emerald, modern = true,
        darkPalette = ThemePalette(
            dark = true,
            background = opaque(0x101215), key = opaque(0x1C1E22), modifier = opaque(0x2A2D34),
            space = opaque(0x1C1E22), pressed = opaque(0x3A3E48), ink = opaque(0xEDEDEB),
            quiet = opaque(0x9EA3AE), spaceQuiet = opaque(0x9EA3AE), popup = opaque(0x2F333B),
            popupRim = opaque(0x444954), choice = opaque(0x3A3E48), choiceInk = opaque(0xEDEDEB),
            accent = opaque(0x1FB59A), accentPressed = opaque(0x17957E), accentInk = Color.WHITE,
            servicesBg = opaque(0x1FB59A), servicesInk = Color.WHITE, accentReturn = true,
        ),
        lightPalette = ThemePalette(
            dark = false,
            background = opaque(0xE4E7EB), key = opaque(0xF7F8FA), modifier = opaque(0xD7DCE2),
            space = opaque(0xF7F8FA), pressed = opaque(0xC3CBD4), ink = opaque(0x181B20),
            quiet = opaque(0x5A6270), spaceQuiet = opaque(0x5A6270), popup = Color.WHITE,
            popupRim = opaque(0xCFD5DC), choice = opaque(0x181B20), choiceInk = Color.WHITE,
            accent = opaque(0x0E9F84), accentPressed = opaque(0x0B7E69), accentInk = Color.WHITE,
            servicesBg = opaque(0x0E9F84), servicesInk = Color.WHITE, accentReturn = true,
        ),
    ),
    Graphite(
        "graphite", R.string.theme_graphite, modern = true,
        darkPalette = ThemePalette(
            dark = true,
            background = opaque(0x252528), key = opaque(0x47474B), modifier = opaque(0x3A3A3E),
            space = opaque(0x47474B), pressed = opaque(0x5A5A5F), ink = opaque(0xECECE8),
            quiet = opaque(0xB4B4B8), spaceQuiet = opaque(0xB4B4B8), popup = opaque(0x55555A),
            popupRim = opaque(0x68686E), choice = opaque(0x5A5A5F), choiceInk = opaque(0xECECE8),
            accent = opaque(0xE2551F), accentPressed = opaque(0xC44616), accentInk = Color.WHITE,
            servicesBg = opaque(0xE2551F), servicesInk = Color.WHITE, accentReturn = true,
        ),
        lightPalette = ThemePalette(
            dark = false,
            background = opaque(0xDCDCD7), key = opaque(0xF4F4F1), modifier = opaque(0xE2E2DC),
            space = opaque(0xF4F4F1), pressed = opaque(0xD4D4CD), ink = opaque(0x3C3C42),
            quiet = opaque(0x6B6B73), spaceQuiet = opaque(0x6B6B73), popup = Color.WHITE,
            popupRim = opaque(0xC8C8C0), choice = opaque(0x3C3C42), choiceInk = Color.WHITE,
            accent = opaque(0xE2551F), accentPressed = opaque(0xC44616), accentInk = Color.WHITE,
            servicesBg = opaque(0xE2551F), servicesInk = Color.WHITE, accentReturn = true,
        ),
    ),
    Parchment(
        "parchment", R.string.theme_parchment, modern = true,
        darkPalette = ThemePalette(
            dark = false,
            background = opaque(0xE5E2D6), key = opaque(0xF0EEE4), modifier = opaque(0xCFCBBE),
            space = opaque(0x5C8B64), pressed = opaque(0xDCD8CA), ink = opaque(0x35373C),
            quiet = opaque(0x686A70), spaceQuiet = 0xE6FFFFFF.toInt(), popup = opaque(0xFAF8F0),
            popupRim = opaque(0xC4BFB0), choice = opaque(0x35373C), choiceInk = opaque(0xFAF8F0),
            accent = opaque(0xE06D53), accentPressed = opaque(0xC85A42), accentInk = Color.WHITE,
            servicesBg = opaque(0xE06D53), servicesInk = Color.WHITE, accentReturn = true,
        ),
        lightPalette = ThemePalette(
            dark = false,
            background = opaque(0xE5E2D6), key = opaque(0xF0EEE4), modifier = opaque(0xCFCBBE),
            space = opaque(0x5C8B64), pressed = opaque(0xDCD8CA), ink = opaque(0x35373C),
            quiet = opaque(0x686A70), spaceQuiet = 0xE6FFFFFF.toInt(), popup = opaque(0xFAF8F0),
            popupRim = opaque(0xC4BFB0), choice = opaque(0x35373C), choiceInk = opaque(0xFAF8F0),
            accent = opaque(0xE06D53), accentPressed = opaque(0xC85A42), accentInk = Color.WHITE,
            servicesBg = opaque(0xE06D53), servicesInk = Color.WHITE, accentReturn = true,
        ),
    ),
    Sandstone(
        "sandstone", R.string.theme_sandstone, modern = true,
        darkPalette = ThemePalette(
            dark = true,
            background = opaque(0x2B2823), key = opaque(0x4A433A), modifier = opaque(0x35312A),
            space = opaque(0x4A433A), pressed = opaque(0x5C5548), ink = opaque(0xEFECE2),
            quiet = opaque(0xB8B0A0), spaceQuiet = opaque(0xB8B0A0), popup = opaque(0x5A5346),
            popupRim = opaque(0x6E6556), choice = opaque(0x5C5548), choiceInk = opaque(0xEFECE2),
            accent = opaque(0xC9483A), accentPressed = opaque(0xAA3A2E), accentInk = Color.WHITE,
            servicesBg = opaque(0xC9483A), servicesInk = Color.WHITE, accentReturn = true,
        ),
        lightPalette = ThemePalette(
            dark = false,
            background = opaque(0xDFD9CC), key = opaque(0xECE5D2), modifier = opaque(0xCFC5B0),
            space = opaque(0xECE5D2), pressed = opaque(0xC2B69E), ink = opaque(0x3F3931),
            quiet = opaque(0x6E665A), spaceQuiet = opaque(0x6E665A), popup = opaque(0xF5F0E3),
            popupRim = opaque(0xBEB39E), choice = opaque(0x3F3931), choiceInk = opaque(0xF5F0E3),
            accent = opaque(0xC9483A), accentPressed = opaque(0xD46655), accentInk = Color.WHITE,
            servicesBg = opaque(0xC9483A), servicesInk = Color.WHITE, accentReturn = true,
        ),
    ),
    Lavender(
        "lavender", R.string.theme_lavender, modern = true,
        darkPalette = ThemePalette(
            dark = true,
            background = opaque(0x2A2930), key = opaque(0x463E5E), modifier = opaque(0x2F4B42),
            space = opaque(0x463E5E), pressed = opaque(0x564D72), ink = opaque(0xF0ECF6),
            quiet = opaque(0xB9B2C8), spaceQuiet = opaque(0xB9B2C8), popup = opaque(0x524968),
            popupRim = opaque(0x685F82), choice = opaque(0x564D72), choiceInk = opaque(0xF0ECF6),
            accent = opaque(0xEC7FA6), accentPressed = opaque(0xD4668E), accentInk = Color.WHITE,
            servicesBg = opaque(0xEC7FA6), servicesInk = Color.WHITE, accentReturn = true,
        ),
        lightPalette = ThemePalette(
            dark = false,
            background = opaque(0xE2DFEC), key = opaque(0xECE7F7), modifier = opaque(0xCEE8DD),
            space = opaque(0xECE7F7), pressed = opaque(0xD8D0EC), ink = opaque(0x3E3852),
            quiet = opaque(0x6C6482), spaceQuiet = opaque(0x6C6482), popup = opaque(0xF5F2FB),
            popupRim = opaque(0xC6BDDF), choice = opaque(0x3E3852), choiceInk = opaque(0xF5F2FB),
            accent = opaque(0xEC7FA6), accentPressed = opaque(0xD4668E), accentInk = Color.WHITE,
            servicesBg = opaque(0xEC7FA6), servicesInk = Color.WHITE, accentReturn = true,
        ),
    ),
    Dynamic(
        "dynamic", R.string.theme_dynamic, modern = true,
    ),
    HighContrast(
        "high_contrast", R.string.theme_high_contrast, modern = true,
        darkPalette = ThemePalette(
            dark = true,
            background = opaque(0x000000), key = opaque(0x1A1A1A), modifier = opaque(0x2B2B2B),
            space = opaque(0x1A1A1A), pressed = opaque(0x4A4A4A), ink = opaque(0xFFFFFF),
            quiet = opaque(0xE5E5E5), spaceQuiet = opaque(0xE5E5E5), popup = opaque(0x1A1A1A),
            popupRim = opaque(0xFFFFFF), choice = opaque(0xFFFFFF), choiceInk = opaque(0x000000),
            accent = opaque(0xFFD600), accentPressed = opaque(0xE5C000), accentInk = opaque(0x000000),
            servicesBg = opaque(0xFFFFFF), servicesInk = opaque(0x000000), accentReturn = true,
        ),
        lightPalette = ThemePalette(
            dark = false,
            background = opaque(0xFFFFFF), key = opaque(0xF2F2F2), modifier = opaque(0xDCDCDC),
            space = opaque(0xF2F2F2), pressed = opaque(0xC2C2C2), ink = opaque(0x000000),
            quiet = opaque(0x141414), spaceQuiet = opaque(0x141414), popup = Color.WHITE,
            popupRim = opaque(0x000000), choice = opaque(0x000000), choiceInk = Color.WHITE,
            accent = opaque(0x084298), accentPressed = opaque(0x063270), accentInk = Color.WHITE,
            servicesBg = opaque(0x000000), servicesInk = Color.WHITE, accentReturn = true,
        ),
    ),

    // --- Legacy classic key colours (kept for backward compatibility) ---
    Automatic("automatic", R.string.settings_automatic, null),
    /** Black keys with white labels, on whichever background the phone shows. */
    Black("black", R.string.key_color_black, KeyColorSet(keyFill = 0x000000, keyPressedFill = 0x2C2C2E,
        functionHeldFill = 0x48484A, bubbleFill = 0x1C1C1E, accentSelectFill = 0x3A3A3C, actionFill = 0x007AFF,
        actionPressedFill = 0x0062CC)),
    /** White keys with black labels: the light keys, kept in dark mode too. */
    White("white", R.string.key_color_white, KeyColorSet(darkLabels = true, keyFill = 0xFFFFFF, keyPressedFill = 0xD8DCE4,
        functionHeldFill = 0xC5C5C9, bubbleFill = 0xFFFFFF, accentSelectFill = 0xE3E3E6, actionFill = 0x007AFF,
        actionPressedFill = 0x0062CC)),
    Navy("navy", R.string.key_color_navy, KeyColorSet(keyFill = 0x294875, keyPressedFill = 0x416190,
        functionHeldFill = 0x4F70A0, bubbleFill = 0x345381, accentSelectFill = 0x4F70A0, actionFill = 0x2563EB,
        actionPressedFill = 0x1D4ED8)),
    Forest("forest", R.string.key_color_forest, KeyColorSet(keyFill = 0x215339, keyPressedFill = 0x3B6D51,
        functionHeldFill = 0x4A7B5F, bubbleFill = 0x2D5E44, accentSelectFill = 0x4A7B5F, actionFill = 0x1F7A4C,
        actionPressedFill = 0x186B41)),
    Ember("ember", R.string.key_color_ember, KeyColorSet(keyFill = 0x6E3524, keyPressedFill = 0x894E3C,
        functionHeldFill = 0x995D4A, bubbleFill = 0x7A402E, accentSelectFill = 0x995D4A, actionFill = 0xC2410C,
        actionPressedFill = 0x9A3412)),
    Burgundy("burgundy", R.string.key_color_burgundy, KeyColorSet(keyFill = 0x6F303C, keyPressedFill = 0x8B4955,
        functionHeldFill = 0x9B5763, bubbleFill = 0x7C3B47, accentSelectFill = 0x9B5763, actionFill = 0xBC4059,
        actionPressedFill = 0x9E354A));

    /** Complete adaptive palette for a modern theme, or null for Automatic/legacy key colors. */
    fun palette(dark: Boolean): ThemePalette? = if (dark) darkPalette else lightPalette

    companion object {
        val modernThemes: List<KeyColor> get() = entries.filter { it.modern }
        val classicColors: List<KeyColor> get() = entries.filter { !it.modern }

        private val LEGACY_ALIASES = mapOf(
            "stealth" to Emerald,
            "mechanical" to Graphite,
            "retro9009" to Parchment,
            "retro" to Sandstone,
            "pastel" to Lavender,
        )

        fun of(key: String?): KeyColor =
            entries.firstOrNull { it.key == key } ?: LEGACY_ALIASES[key] ?: Obsidian

        /** Pure-JVM fallback palette for Material You [Dynamic] theme with high contrast. */
        fun defaultDynamicPalette(dark: Boolean): ThemePalette = if (dark) ThemePalette(
            dark = true,
            background = opaque(0x131318), key = opaque(0x27272E), modifier = opaque(0x31313A),
            space = opaque(0x27272E), pressed = opaque(0x3E3E4A), ink = opaque(0xF3F1F7),
            quiet = opaque(0xB5B3BE), spaceQuiet = opaque(0xB5B3BE), popup = opaque(0x34343E),
            popupRim = opaque(0x525260), choice = opaque(0x8AC9FF), choiceInk = opaque(0x002846),
            accent = opaque(0x8AC9FF), accentPressed = opaque(0x70B8FF), accentInk = opaque(0x002846),
            servicesBg = opaque(0x8AC9FF), servicesInk = opaque(0x002846), accentReturn = true,
        ) else ThemePalette(
            dark = false,
            background = opaque(0xEDF1F7), key = Color.WHITE, modifier = opaque(0xD9E2EC),
            space = Color.WHITE, pressed = opaque(0xC2CEDA), ink = opaque(0x12161E),
            quiet = opaque(0x4D5663), spaceQuiet = opaque(0x4D5663), popup = Color.WHITE,
            popupRim = opaque(0xD9E2EC), choice = opaque(0x1F5B99), choiceInk = Color.WHITE,
            accent = opaque(0x1F5B99), accentPressed = opaque(0x174675), accentInk = Color.WHITE,
            servicesBg = opaque(0x1F5B99), servicesInk = Color.WHITE, accentReturn = true,
        )

        /** Material You wallpaper-derived palette on Android 12+ (minSdk 31), falling back to [defaultDynamicPalette]. */
        fun dynamicPalette(context: Context, dark: Boolean): ThemePalette = runCatching {
            if (dark) ThemePalette(
                dark = true,
                background = context.getColor(android.R.color.system_neutral1_900),
                key = context.getColor(android.R.color.system_neutral1_800),
                modifier = context.getColor(android.R.color.system_neutral2_800),
                space = context.getColor(android.R.color.system_neutral1_800),
                pressed = context.getColor(android.R.color.system_neutral1_700),
                ink = context.getColor(android.R.color.system_neutral1_100),
                quiet = context.getColor(android.R.color.system_neutral2_200),
                spaceQuiet = context.getColor(android.R.color.system_neutral2_200),
                popup = context.getColor(android.R.color.system_neutral1_700),
                popupRim = context.getColor(android.R.color.system_neutral2_600),
                choice = context.getColor(android.R.color.system_accent1_200),
                choiceInk = context.getColor(android.R.color.system_neutral1_900),
                accent = context.getColor(android.R.color.system_accent1_200),
                accentPressed = context.getColor(android.R.color.system_accent1_300),
                accentInk = context.getColor(android.R.color.system_neutral1_900),
                servicesBg = context.getColor(android.R.color.system_accent1_200),
                servicesInk = context.getColor(android.R.color.system_neutral1_900),
                accentReturn = true,
            ) else ThemePalette(
                dark = false,
                background = context.getColor(android.R.color.system_neutral2_100),
                key = context.getColor(android.R.color.system_neutral1_10),
                modifier = context.getColor(android.R.color.system_neutral2_200),
                space = context.getColor(android.R.color.system_neutral1_10),
                pressed = context.getColor(android.R.color.system_neutral2_300),
                ink = context.getColor(android.R.color.system_neutral1_900),
                quiet = context.getColor(android.R.color.system_neutral2_600),
                spaceQuiet = context.getColor(android.R.color.system_neutral2_600),
                popup = context.getColor(android.R.color.system_neutral1_10),
                popupRim = context.getColor(android.R.color.system_neutral2_200),
                choice = context.getColor(android.R.color.system_accent1_600),
                choiceInk = Color.WHITE,
                accent = context.getColor(android.R.color.system_accent1_600),
                accentPressed = context.getColor(android.R.color.system_accent1_700),
                accentInk = Color.WHITE,
                servicesBg = context.getColor(android.R.color.system_accent1_600),
                servicesInk = Color.WHITE,
                accentReturn = true,
            )
        }.getOrElse { defaultDynamicPalette(dark) }

        /** Resolves colours for all 14 themes in dark/light mode without needing a Context (JVM-testable). */
        fun resolvePalette(
            color: KeyColor,
            dark: Boolean,
            systemBg: Int,
            systemKey: Int,
            systemMod: Int,
            systemSpace: Int,
            systemPressed: Int,
            systemInk: Int,
            systemQuiet: Int,
            systemPopup: Int,
            systemPopupRim: Int,
            dynamicPalette: ThemePalette? = null,
        ): ThemePalette {
            if (color == Dynamic) return dynamicPalette ?: defaultDynamicPalette(dark)
            color.palette(dark)?.let { return it }
            val set = color.keys ?: return ThemePalette(
                dark = dark,
                background = systemBg, key = systemKey, modifier = systemMod, space = systemSpace,
                pressed = systemPressed, ink = systemInk, quiet = systemQuiet, spaceQuiet = systemQuiet,
                popup = systemPopup, popupRim = systemPopupRim, choice = systemInk, choiceInk = systemBg,
                accent = systemInk, accentPressed = systemPressed, accentInk = systemBg,
                servicesBg = systemInk, servicesInk = systemBg, accentReturn = false,
            )
            val servicesBg = if (set.darkLabels) systemInk else Color.WHITE
            val servicesInk = if (set.darkLabels) Color.WHITE else systemBg
            val classic = when (color) {
                KeyColor.White -> ClassicShell(
                    dark = false, background = opaque(0xE5E8EC), modifier = opaque(0xCED3DA),
                    servicesBg = opaque(0x191C20), servicesInk = Color.WHITE,
                )
                KeyColor.Black -> ClassicShell(
                    dark = true, background = opaque(0x111215), modifier = opaque(0x1E2025),
                    servicesBg = Color.WHITE, servicesInk = opaque(0x111215),
                )
                KeyColor.Navy -> ClassicShell(
                    dark = true, background = opaque(0x162844), modifier = opaque(0x213B62),
                    servicesBg = Color.WHITE, servicesInk = opaque(0x162844),
                )
                KeyColor.Forest -> ClassicShell(
                    dark = true, background = opaque(0x133222), modifier = opaque(0x1A422D),
                    servicesBg = Color.WHITE, servicesInk = opaque(0x133222),
                )
                KeyColor.Ember -> ClassicShell(
                    dark = true, background = opaque(0x3B1C13), modifier = opaque(0x55291C),
                    servicesBg = Color.WHITE, servicesInk = opaque(0x3B1C13),
                )
                KeyColor.Burgundy -> ClassicShell(
                    dark = true, background = opaque(0x3C1820), modifier = opaque(0x56242E),
                    servicesBg = Color.WHITE, servicesInk = opaque(0x3C1820),
                )
                else -> null
            }
            return ThemePalette(
                dark = classic?.dark ?: dark,
                background = classic?.background ?: systemBg,
                key = set.keyFill,
                modifier = classic?.modifier ?: set.keyFill,
                space = set.keyFill,
                pressed = set.keyPressedFill,
                ink = set.ink,
                quiet = set.quiet,
                spaceQuiet = set.quiet,
                popup = set.bubbleFill,
                popupRim = set.functionHeldFill,
                choice = set.accentSelectFill,
                choiceInk = set.ink,
                accent = set.actionFill,
                accentPressed = set.actionPressedFill,
                accentInk = Color.WHITE,
                servicesBg = classic?.servicesBg ?: servicesBg,
                servicesInk = classic?.servicesInk ?: servicesInk,
                accentReturn = false,
            )
        }

        private data class ClassicShell(
            val dark: Boolean,
            val background: Int,
            val modifier: Int,
            val servicesBg: Int,
            val servicesInk: Int,
        )
    }
}

/** One legacy theme's key colours (0xRRGGBB, opaque), the same in light and dark: iPhone Hex's KeyboardThemeColors. */
internal class KeyColorSet(val darkLabels: Boolean = false, keyFill: Int, keyPressedFill: Int, functionHeldFill: Int,
                           bubbleFill: Int, accentSelectFill: Int, actionFill: Int, actionPressedFill: Int) {
    val keyFill = opaque(keyFill)
    val keyPressedFill = opaque(keyPressedFill)
    val functionHeldFill = opaque(functionHeldFill)
    val bubbleFill = opaque(bubbleFill)
    val accentSelectFill = opaque(accentSelectFill)
    val actionFill = opaque(actionFill)
    val actionPressedFill = opaque(actionPressedFill)
    /** A label or icon on a key, its pop-up or a held key's options. */
    val ink = if (darkLabels) Color.BLACK else Color.WHITE
    /** Row 1's digits, the space bar's language and a phone key's letters. */
    val quiet = if (darkLabels) opaque(0x525763) else 0xB3FFFFFF.toInt()
}

private fun opaque(rgb: Int) = rgb or 0xFF000000.toInt()

/** What the keys, background, strip and panels are drawn with. */
internal class KeyPaints(
    context: Context,
    val color: KeyColor,
    val cornerDp: Float = KeyCornerStyle.Balanced.cornerDp,
    val keyShadow: Boolean = true,
    val usePlexFont: Boolean = true,
    val textScale: Float = 1.0f,
) {
    private val systemDark: Boolean = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    private val palette = KeyColor.resolvePalette(
        color = color,
        dark = systemDark,
        systemBg = context.getColor(R.color.keyboard),
        systemKey = context.getColor(R.color.key),
        systemMod = context.getColor(R.color.modifier),
        systemSpace = context.getColor(R.color.key),
        systemPressed = context.getColor(R.color.pressed),
        systemInk = context.getColor(R.color.ink),
        systemQuiet = context.getColor(R.color.quiet),
        systemPopup = context.getColor(R.color.sheet),
        systemPopupRim = context.getColor(R.color.modifier),
        dynamicPalette = if (color == KeyColor.Dynamic) KeyColor.dynamicPalette(context, systemDark) else null,
    )
    val dark: Boolean get() = !palette.isLightBackground
    val background: Int get() = palette.background
    val key: Int get() = palette.key
    val modifier: Int get() = palette.modifier
    val space: Int get() = palette.space
    val pressed: Int get() = palette.pressed
    val ink: Int get() = palette.ink
    val quiet: Int get() = palette.quiet
    val spaceQuiet: Int get() = palette.spaceQuiet
    val popup: Int get() = palette.popup
    val popupRim: Int get() = palette.popupRim
    val choice: Int get() = palette.choice
    val choiceInk: Int get() = palette.choiceInk
    val accent: Int get() = palette.accent
    val accentPressed: Int get() = palette.accentPressed
    val accentInk: Int get() = palette.accentInk
    val servicesBg: Int get() = palette.servicesBg
    val servicesInk: Int get() = palette.servicesInk
    val accentReturn: Boolean get() = palette.accentReturn
    val isLightBackground: Boolean get() = palette.isLightBackground
    val surface: Int get() = palette.key
    val surfaceAlt: Int get() = palette.modifier
    val onInk: Int get() = if (palette.isLightBackground) Color.WHITE else opaque(0x121216)
    val rule: Int get() = if (palette.isLightBackground) 0x26000000 else 0x2EFFFFFF
    val highlight: Int get() = if (color.modern) accent else if (palette.isLightBackground) opaque(0x0E8A74) else opaque(0x1FB59A)
    val hexMarkRes: Int get() = if (palette.isLightBackground) R.drawable.ic_hex_plus_mark_on_light else R.drawable.ic_hex_plus_mark

    /** Soft 1.2dp bottom keycap shadow colour derived from the background. */
    val shadowColor: Int
        get() = if (palette.isLightBackground) 0x28000000 else 0x44000000

    /** Enter in a field whose action is Send, Go, Search or Done: legacy themes with an action colour only. */
    fun action(editorAction: Int): Int? = color.keys?.actionFill?.takeIf { isAction(editorAction) }

    /** Enter fill when the theme accents the return key: accentReturn themes always, or legacy action themes in action fields. */
    fun enterFill(editorAction: Int): Int? = when {
        color.modern -> if (palette.accentReturn || isAction(editorAction)) accent else null
        color.keys != null -> action(editorAction)
        else -> null
    }

    val enterPressed: Int get() = if (color.modern) accentPressed else (color.keys?.actionPressedFill ?: pressed)

    companion object {
        fun isAction(editorAction: Int) = editorAction == EditorInfo.IME_ACTION_SEND || editorAction == EditorInfo.IME_ACTION_GO ||
            editorAction == EditorInfo.IME_ACTION_SEARCH || editorAction == EditorInfo.IME_ACTION_DONE
    }
}
