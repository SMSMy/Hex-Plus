package ly.anoma.hex.keyboard

import ly.anoma.hex.typing.TypingPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemesTest {
    @Test fun allSevenModernAndSevenClassicThemesExistAndResolveInDarkAndLight() {
        assertEquals(7, KeyColor.modernThemes.size)
        assertEquals(7, KeyColor.classicColors.size)
        assertEquals(14, KeyColor.entries.size)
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
        assertEquals(IdleBarMode.Numbers, IdleBarMode.of(null))
        assertEquals(IdleBarMode.Tools, IdleBarMode.of("tools"))
        assertEquals(KeyboardBottomSpace.Compact, KeyboardBottomSpace.of(null))
        assertEquals(14f, KeyboardBottomSpace.of("comfortable").extraDp, 0.01f)
    }

    @Test fun defaultPreferencesUseObsidianAndHexOnLeft() {
        val prefs = TypingPreferences(TestMemoryPrefs())
        assertEquals(KeyColor.Obsidian, prefs.drawnKeyColor)
        assertTrue(prefs.hexKeyLeft)
        assertTrue(prefs.keyShadow)
        assertEquals(KeyboardFont.Plex, prefs.keyboardFont)
        assertEquals(IdleBarMode.Numbers, prefs.idleBarMode)
        assertEquals(KeyboardBottomSpace.Compact, prefs.keyboardBottomSpace)
        assertEquals(KeyCornerStyle.Balanced, prefs.keyCornerStyle)
        assertTrue(prefs.appProfiles)
        assertTrue(prefs.inlineCalculator)
        assertFalse(prefs.smartPasteCleanLinks)
        assertTrue(prefs.shareToClipboard)
        prefs.keyColor = KeyColor.Emerald
        assertEquals(KeyColor.Emerald, prefs.drawnKeyColor)
    }
}
