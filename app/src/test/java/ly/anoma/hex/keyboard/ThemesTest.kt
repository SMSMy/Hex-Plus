package ly.anoma.hex.keyboard

import ly.anoma.hex.typing.TypingPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemesTest {
    @Test fun allEightModernAndSevenClassicThemesExistAndResolveInDarkAndLight() {
        assertEquals(8, KeyColor.modernThemes.size)
        assertEquals(7, KeyColor.classicColors.size)
        assertEquals(15, KeyColor.entries.size)
        for (theme in KeyColor.entries) {
            for (dark in listOf(true, false)) {
                val sysBg = if (dark) 0xFF1C1C1E.toInt() else 0xFFE5E8EC.toInt()
                val sysKey = if (dark) 0xFF2C2C2E.toInt() else 0xFFFFFFFF.toInt()
                val sysMod = if (dark) 0xFF1C1C1E.toInt() else 0xFFCED3DA.toInt()
                val sysInk = if (dark) 0xFFFFFFFF.toInt() else 0xFF191C20.toInt()
                val sysQuiet = if (dark) 0xFFA6ABB6.toInt() else 0xFF575E68.toInt()
                val sysPopup = if (dark) 0xFF2C2C2E.toInt() else 0xFFF0F2F5.toInt()
                val p = KeyColor.resolvePalette(
                    color = theme, dark = dark,
                    systemBg = sysBg, systemKey = sysKey,
                    systemMod = sysMod, systemSpace = sysKey,
                    systemPressed = 0xFFB7BDC6.toInt(), systemInk = sysInk,
                    systemQuiet = sysQuiet, systemPopup = sysPopup,
                    systemPopupRim = sysMod,
                )
                val fixedClassic = theme in setOf(KeyColor.White, KeyColor.Black, KeyColor.Navy, KeyColor.Forest, KeyColor.Ember, KeyColor.Burgundy)
                val expectLight = when {
                    theme == KeyColor.Parchment || theme == KeyColor.White -> true
                    fixedClassic -> false
                    else -> !dark
                }
                assertEquals("dark flag for $theme (systemDark=$dark)", !expectLight, p.dark)
                assertEquals("isLightBackground for $theme (systemDark=$dark)", expectLight, p.isLightBackground)
                fun lum(c: Int): Int {
                    val r = (c ushr 16) and 0xFF
                    val g = (c ushr 8) and 0xFF
                    val b = c and 0xFF
                    return (r * 299 + g * 587 + b * 114) / 1000
                }
                assertTrue("ink/bg contrast for $theme (dark=$dark): ink=${lum(p.ink)} bg=${lum(p.background)}",
                    kotlin.math.abs(lum(p.ink) - lum(p.background)) >= 80)
                assertTrue("ink/key contrast for $theme (dark=$dark): ink=${lum(p.ink)} key=${lum(p.key)}",
                    kotlin.math.abs(lum(p.ink) - lum(p.key)) >= 80)
                assertTrue("ink/modifier contrast for $theme (dark=$dark): ink=${lum(p.ink)} mod=${lum(p.modifier)}",
                    kotlin.math.abs(lum(p.ink) - lum(p.modifier)) >= 70)
                assertTrue("services contrast for $theme (dark=$dark): ink=${lum(p.servicesInk)} bg=${lum(p.servicesBg)}",
                    kotlin.math.abs(lum(p.servicesInk) - lum(p.servicesBg)) >= 80)
                assertTrue(theme.keys?.keyFill != null || p.key != 0)
            }
        }
        assertEquals(KeyColor.Obsidian, KeyColor.of(null))
        assertEquals(KeyColor.Obsidian, KeyColor.of("unknown"))
        assertEquals(KeyColor.Obsidian, KeyColor.of("obsidian"))
        assertEquals(KeyColor.Emerald, KeyColor.of("emerald"))
        assertEquals(KeyColor.Graphite, KeyColor.of("graphite"))
        assertEquals(KeyColor.Parchment, KeyColor.of("parchment"))
        assertEquals(KeyColor.Sandstone, KeyColor.of("sandstone"))
        assertEquals(KeyColor.Lavender, KeyColor.of("lavender"))
        assertEquals(KeyColor.Dynamic, KeyColor.of("dynamic"))
        // Backward-compatible aliases from earlier Hex+ builds.
        assertEquals(KeyColor.Emerald, KeyColor.of("stealth"))
        assertEquals(KeyColor.Graphite, KeyColor.of("mechanical"))
        assertEquals(KeyColor.Parchment, KeyColor.of("retro9009"))
        assertEquals(KeyColor.Sandstone, KeyColor.of("retro"))
        assertEquals(KeyColor.Lavender, KeyColor.of("pastel"))
    }

    @Test fun modernThemePalettesMatchSpecColors() {
        val obsDark = KeyColor.Obsidian.palette(true)!!
        assertEquals(0xFF121216.toInt(), obsDark.background)
        assertEquals(0xFF26262C.toInt(), obsDark.key)
        assertEquals(0xFF2C2C33.toInt(), obsDark.modifier)
        assertEquals(0xFF3A3A44.toInt(), obsDark.pressed)
        assertEquals(0xFFFFFFFF.toInt(), obsDark.servicesBg)
        assertEquals(0xFF121216.toInt(), obsDark.servicesInk)
        assertFalse(obsDark.accentReturn)

        val emeraldDark = KeyColor.Emerald.palette(true)!!
        assertEquals(0xFF1FB59A.toInt(), emeraldDark.accent)
        assertTrue(emeraldDark.accentReturn)

        val graph = KeyColor.Graphite.palette(true)!!
        assertEquals(0xFFE2551F.toInt(), graph.accent)

        val parchment = KeyColor.Parchment.palette(false)!!
        assertEquals(0xFFE5E2D6.toInt(), parchment.background)
        assertEquals(0xFF5C8B64.toInt(), parchment.space)
        assertEquals(0xFFE06D53.toInt(), parchment.accent)

        val sandstone = KeyColor.Sandstone.palette(true)!!
        assertEquals(0xFFC9483A.toInt(), sandstone.accent)

        val lavender = KeyColor.Lavender.palette(true)!!
        assertEquals(0xFFEC7FA6.toInt(), lavender.accent)

        val dynDark = KeyColor.defaultDynamicPalette(true)
        val dynLight = KeyColor.defaultDynamicPalette(false)
        assertTrue(dynDark.dark && !dynDark.isLightBackground && dynDark.accentReturn)
        assertTrue(!dynLight.dark && dynLight.isLightBackground && dynLight.accentReturn)
    }

    @Test fun enumsParseKeysAndFallBackToDefaults() {
        assertEquals(5f, KeyCornerStyle.of("sharp").cornerDp, 0.01f)
        assertEquals(8.5f, KeyCornerStyle.of(null).cornerDp, 0.01f)
        assertEquals(12f, KeyCornerStyle.of("rounded").cornerDp, 0.01f)
        assertTrue(KeyboardFont.of(null).usePlex)
        assertEquals("plex", KeyboardFont.of("plex").key)
        assertFalse(KeyboardFont.of("system").usePlex)
        assertEquals(IdleBarMode.NumbersBetweenWords, IdleBarMode.of(null))
        assertEquals(IdleBarMode.NumbersBetweenWords, IdleBarMode.of("numbers"))
        assertEquals(IdleBarMode.NumbersBetweenWords, IdleBarMode.of("numbers_between_words"))
        assertEquals(IdleBarMode.NumbersIdleOnly, IdleBarMode.of("numbers_idle_only"))
        assertEquals(IdleBarMode.NumbersPinned, IdleBarMode.of("numbers_pinned"))
        assertEquals(IdleBarMode.QuickKeys, IdleBarMode.of("quick_keys"))
        assertEquals(IdleBarMode.Tools, IdleBarMode.of("tools"))
        assertEquals(IdleBarMode.Suggestions, IdleBarMode.of("suggestions"))
        assertEquals(IdleBarMode.NoBar, IdleBarMode.of("no_bar"))
        assertEquals(7, IdleBarMode.entries.size)
        assertEquals(KeyTextScale.Normal, KeyTextScale.of(null))
        assertEquals(1.0f, KeyTextScale.of("normal").factor, 0.001f)
        assertEquals(1.15f, KeyTextScale.of("large").factor, 0.001f)
        assertEquals(1.30f, KeyTextScale.of("extra_large").factor, 0.001f)
        assertEquals(KeyboardBottomSpace.Compact, KeyboardBottomSpace.of(null))
        assertEquals(14f, KeyboardBottomSpace.of("comfortable").extraDp, 0.01f)
    }

    @Test fun defaultPreferencesUseObsidianAndHexOnLeft() {
        val prefs = TypingPreferences(TestMemoryPrefs())
        assertEquals(KeyColor.Obsidian, prefs.drawnKeyColor)
        assertTrue(prefs.hexKeyLeft)
        assertTrue(prefs.keyShadow)
        assertEquals(KeyboardFont.Plex, prefs.keyboardFont)
        assertEquals(KeyTextScale.Normal, prefs.keyTextScale)
        assertEquals(IdleBarMode.NumbersBetweenWords, prefs.idleBarMode)
        assertEquals(KeyboardBottomSpace.Compact, prefs.keyboardBottomSpace)
        assertEquals(KeyCornerStyle.Balanced, prefs.keyCornerStyle)
        assertTrue(prefs.appProfiles)
        assertTrue(prefs.inlineCalculator)
        assertFalse(prefs.smartPasteCleanLinks)
        assertTrue(prefs.shareToClipboard)
        assertTrue(prefs.spaceSwipeVertical)
        assertTrue(prefs.autoSpacePunctuation)
        assertTrue(prefs.quickPeriod)
        assertTrue(prefs.enterTrimsTrailingSpace)
        assertFalse(prefs.clipboardScreenshots)
        assertTrue(prefs.clipboardExpireSensitive)
        prefs.keyColor = KeyColor.Emerald
        assertEquals(KeyColor.Emerald, prefs.drawnKeyColor)
    }

    @Test fun highContrastThemeMeetsWcag7To1InDarkAndLight() {
        assertEquals(KeyColor.HighContrast, KeyColor.of("high_contrast"))
        fun relLum(argb: Int): Double {
            fun ch(v: Int): Double {
                val s = v / 255.0
                return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
            }
            return 0.2126 * ch((argb ushr 16) and 0xFF) +
                0.7152 * ch((argb ushr 8) and 0xFF) +
                0.0722 * ch(argb and 0xFF)
        }
        fun contrast(a: Int, b: Int): Double {
            val l1 = maxOf(relLum(a), relLum(b))
            val l2 = minOf(relLum(a), relLum(b))
            return (l1 + 0.05) / (l2 + 0.05)
        }
        for (dark in listOf(true, false)) {
            val p = KeyColor.HighContrast.palette(dark)!!
            assertTrue("ink/bg WCAG 7:1 dark=$dark got ${contrast(p.ink, p.background)}", contrast(p.ink, p.background) >= 7.0)
            assertTrue("ink/key WCAG 7:1 dark=$dark got ${contrast(p.ink, p.key)}", contrast(p.ink, p.key) >= 7.0)
            assertTrue("ink/modifier WCAG 7:1 dark=$dark got ${contrast(p.ink, p.modifier)}", contrast(p.ink, p.modifier) >= 7.0)
            assertTrue("accentInk/accent WCAG 7:1 dark=$dark got ${contrast(p.accentInk, p.accent)}", contrast(p.accentInk, p.accent) >= 7.0)
            assertTrue("servicesInk/servicesBg WCAG 7:1 dark=$dark got ${contrast(p.servicesInk, p.servicesBg)}", contrast(p.servicesInk, p.servicesBg) >= 7.0)
        }
    }
}
