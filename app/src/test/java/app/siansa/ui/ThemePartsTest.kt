package app.siansa.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import app.siansa.data.AppSettings
import app.siansa.data.SCHEME_BOX_LIGHT
import app.siansa.data.StartColours
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The theme in parts: the boxes' colour, how far they
 * stand out and their outline, and the text's strength, each set apart from the colour scheme.
 */
class ThemePartsTest {
    private val amber = Color(0xFFFFB547)
    private val dark = darkColorScheme().withSurfaces(SurfaceColour.GREY, dark = true)
    private val light = lightColorScheme().withSurfaces(SurfaceColour.GREY, dark = false)
    private fun lightness(c: Color) = hslOf(c).third

    @Test fun nothingChangesUntilAPartIsSet() {
        assertEquals(ThemeChoice(), themeChoiceOf(AppSettings(startColours = StartColours.GREY)))
        assertEquals(dark, dark.withParts(ThemeChoice(), dark = true, accent = amber))
        assertEquals(light, light.withParts(ThemeChoice(), dark = false, accent = amber))
        for (start in StartColours.entries) assertFalse("$start", partsChanged(app.siansa.data.StartSettings.came(start)))
        assertTrue(partsChanged(AppSettings(boxLight = 5)))
        assertTrue(partsChanged(AppSettings(boxOutline = true)))
    }

    @Test fun aColourIsReadAsHueSaturationAndLightness() {
        val (h, s, l) = hslOf(Color.hsl(215f, 0.12f, 0.3f))
        assertEquals(215f, h, 1f)
        assertEquals(0.12f, s, 0.01f)
        assertEquals(0.3f, l, 0.01f)
        assertEquals(0f, hslOf(Color(0xFF808080)).second, 0.001f)
        assertEquals(0f, hslOf(Color.Black).third, 0.001f)
    }

    /** Brighter boxes stand out more: lighter on a dark page, darker on a light one. */
    @Test fun brightnessMovesTheBoxesAwayFromTheBackground() {
        val more = dark.withBoxes(BoxColour.MATCH, 8, dark = true, accent = amber)
        assertTrue(lightness(more.surfaceContainerLow) > lightness(dark.surfaceContainerLow))
        assertTrue(lightness(more.surfaceContainerHighest) > lightness(dark.surfaceContainerHighest))
        assertEquals("The background isn't a box", dark.background, more.background)
        val less = dark.withBoxes(BoxColour.MATCH, 0, dark = true, accent = amber)
        assertTrue(lightness(less.surfaceContainerLow) < lightness(dark.surfaceContainerLow))
        val onLight = light.withBoxes(BoxColour.MATCH, 8, dark = false, accent = amber)
        assertTrue(lightness(onLight.surfaceContainerLow) < lightness(light.surfaceContainerLow))
        // The steps keep their order: a higher box is never under a lower one.
        assertTrue(lightness(more.surfaceContainerHighest) > lightness(more.surfaceContainerLow))
    }

    /** On pure black a box is nearly black; at full brightness it reads clearly against the page. */
    @Test fun theBoxesShowOnPureBlack() {
        val black = dark.copy(background = Color.Black, surface = Color.Black, surfaceContainerLow = Color.hsl(0f, 0f, 0.043f))
        fun contrast(a: Color, b: Color) = (maxOf(a.luminance(), b.luminance()) + 0.05f) / (minOf(a.luminance(), b.luminance()) + 0.05f)
        assertTrue(contrast(black.surfaceContainerLow, Color.Black) < 1.1f)
        val bright = black.withBoxes(BoxColour.MATCH, 10, dark = true, accent = amber)
        assertTrue(contrast(bright.surfaceContainerLow, Color.Black) > 1.35f)
    }

    /** A slider's track, a switch that's off and a grey button are seen on their box, however little the boxes stand out from the page. */
    @Test fun whatIsOnABoxStaysInSight() {
        for ((scheme, isDark) in listOf(dark to true, dark.copy(background = Color.Black) to true, light to false)) for (brightness in 0..10) {
            val set = scheme.withBoxes(BoxColour.MATCH, brightness, isDark, amber)
            // A glass box on the page: a veil of the words' colour over it.
            val box = set.onSurface.copy(alpha = 0.07f).compositeOver(set.background)
            val apart = (lightness(set.surfaceContainerHighest) - lightness(box)) * if (isDark) 1 else -1
            assertTrue("$brightness on ${if (isDark) "a dark" else "a light"} page: $apart apart", apart > 0.02f)
        }
    }

    @Test fun theBoxesTakeTheirOwnTint() {
        val blue = dark.withBoxes(BoxColour.COOL, SCHEME_BOX_LIGHT, dark = true, accent = amber)
        // A dark colour has few steps a channel, so its hue is read to within a few degrees.
        assertEquals(215f, hslOf(blue.surfaceContainerLow).first, 10f)
        assertEquals("A tint leaves the brightness alone", lightness(dark.surfaceContainerLow), lightness(blue.surfaceContainerLow), 0.01f)
        val touched = dark.withBoxes(BoxColour.ACCENT, SCHEME_BOX_LIGHT, dark = true, accent = amber)
        assertEquals(hslOf(amber).first, hslOf(touched.surfaceContainer).first, 10f)
        assertTrue(hslOf(touched.surfaceContainer).second > 0.15f)
        val grey = dark.withSurfaces(SurfaceColour.COOL, dark = true).withBoxes(BoxColour.GREY, SCHEME_BOX_LIGHT, dark = true, accent = amber)
        assertEquals(0f, hslOf(grey.surfaceContainerLow).second, 0.01f)
    }

    @Test fun textGetsSofterOrStronger() {
        val soft = dark.withText(TextStrength.SOFT, dark = true)
        val strong = dark.withText(TextStrength.STRONG, dark = true)
        assertTrue(lightness(soft.onSurface) < lightness(dark.onSurface))
        assertTrue(lightness(strong.onSurface) > lightness(dark.onSurface))
        assertTrue(lightness(strong.onSurfaceVariant) > lightness(dark.onSurfaceVariant))
        // Soft still reads: names at 4.5 to 1 and more on the page, in dark and in light.
        fun contrast(a: Color, b: Color) = (maxOf(a.luminance(), b.luminance()) + 0.05f) / (minOf(a.luminance(), b.luminance()) + 0.05f)
        assertTrue(contrast(soft.onSurface, dark.surface) >= 4.5f)
        assertTrue(contrast(soft.onSurfaceVariant, dark.surface) >= 4.5f)
        val softLight = light.withText(TextStrength.SOFT, dark = false)
        assertTrue(contrast(softLight.onSurface, light.surface) >= 4.5f)
        assertTrue(contrast(softLight.onSurfaceVariant, light.surface) >= 4.5f)
    }

    @Test fun theSavedPartsMakeTheChoice() {
        val choice = themeChoiceOf(AppSettings(boxColour = "ACCENT", boxLight = 7, boxOutline = true, textStrength = "STRONG", valueColour = "GREY"))
        assertEquals(BoxColour.ACCENT, choice.boxes)
        assertEquals(7, choice.boxLight)
        assertTrue(choice.outline)
        assertEquals(TextStrength.STRONG, choice.text)
        assertEquals(ValueColour.GREY, choice.values)
        // A name from a newer version falls back to the scheme's own.
        assertEquals(BoxColour.MATCH, BoxColour.parse("SOMETHING"))
        assertEquals("Barely", boxLightLabel(0))
        assertEquals("20 %", boxLightLabel(2))
        assertEquals("Bright", boxLightLabel(10))
    }
}
