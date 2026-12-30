package app.siansa.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Now playing's background ([PlayingBackdrop]): the cover's colours at a brightness the Intensity alone decides. */
class PlayingBackdropTest {
    private val covers = listOf(Color(0xFF101010), Color(0xFF8C121E), Color(0xFF2E6F9A), Color(0xFFFFE94A), Color(0xFFF4F4F4), Color(0xFF808080), Color.Black)

    private fun contrastWithWhite(c: Color): Float = 1.05f / (brightnessOf(c) + 0.05f)

    @Test fun aColourComesOutAsBrightAsAsked() {
        for (c in covers) for (target in listOf(0.05f, 0.185f, 0.3f)) {
            assertEquals("$c at $target", target, brightnessOf(CoverPaint.asBrightAs(c, target)), 0.012f)
        }
    }

    @Test fun aColourKeepsItsHue() {
        val red = Color(0xFF8C121E)
        for (target in listOf(0.05f, 0.2f)) {
            assertTrue(CoverPaint.hueApart(CoverPaint.hueOf(red), CoverPaint.hueOf(CoverPaint.asBrightAs(red, target))) < 5)
        }
    }

    @Test fun whiteWordsReadOnEveryCoverUpToTheMiddle() {
        for (c in covers) for (amount in listOf(0f, 0.25f, 0.5f)) {
            playingLights(CoverTones(c, c), c, amount).forEach { light ->
                assertTrue("$c at $amount: ${contrastWithWhite(light)}", contrastWithWhite(light) >= 4.5f)
            }
        }
    }

    @Test fun aboveTheMiddleTheyStillHaveThreeToOne() {
        for (c in covers) for (amount in listOf(0.75f, 1f)) {
            playingLights(CoverTones(c, c), c, amount).forEach { light ->
                assertTrue("$c at $amount: ${contrastWithWhite(light)}", contrastWithWhite(light) >= 3f)
            }
        }
    }

    @Test fun moreIntensityIsBrighterAndNeverNearBlack() {
        for (c in covers) {
            // The brightest of the three: a grey cover's main light is a step under its lightest.
            fun brightest(amount: Float) = playingLights(CoverTones(c, c), c, amount).maxOf { brightnessOf(it) }
            val least = brightest(0f)
            val middle = brightest(0.5f)
            val most = brightest(1f)
            assertTrue("$c: $least, $middle, $most", least < middle && middle < most)
            // What it was before: a black cover gave a black page.
            assertTrue("$c at the least: $least", least >= 0.06f)
            assertTrue("$c at the most: $most", most >= 0.28f)
        }
    }

    @Test fun theCoversOwnColoursAreTheLights() {
        val teal = Color(0xFF2F8C96); val rose = Color(0xFFC8506A); val sand = Color(0xFFE0A560)
        val lights = playingLights(CoverTones(teal, teal, listOf(rose, sand)), teal, 0.5f)
        listOf(teal, rose, sand).zip(lights).forEach { (from, light) ->
            assertTrue("$from gave $light", CoverPaint.hueApart(CoverPaint.hueOf(from), CoverPaint.hueOf(light)) < 8)
        }
    }

    /** Aura: no light brighter than the Intensity asks for, whatever the cover's colours. */
    @Test fun whiteWordsReadOnAuraAsOnAGlow() {
        for (c in covers) for (amount in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) for (others in listOf(emptyList(), covers.take(2), covers.takeLast(2))) {
            val lights = playingAura(CoverTones(c, c, others), c, amount)
            (lights + auraGround(lights)).forEach { light ->
                assertTrue("$c at $amount: ${contrastWithWhite(light)}", contrastWithWhite(light) >= if (amount <= 0.5f) 4.5f else 3f)
            }
        }
    }

    @Test fun auraKeepsAQuietColourQuietAndADarkOneTheDarker() {
        val cream = Color(0xFFD9D0BC); val navy = Color(0xFF141C2B); val red = Color(0xFFD0302A)
        val glow = playingLights(CoverTones(red, red, listOf(cream, navy)), red, 0.75f)
        val aura = playingAura(CoverTones(red, red, listOf(cream, navy)), red, 0.75f)
        fun colourful(c: Color) = maxOf(c.red, c.green, c.blue) - minOf(c.red, c.green, c.blue)
        assertTrue("cream: ${colourful(aura[1])} under ${colourful(glow[1])}", colourful(aura[1]) < colourful(glow[1]) / 2)
        assertTrue("navy under the red", brightnessOf(aura[2]) < brightnessOf(aura[0]) * 0.75f)
        // Every one keeps its hue.
        listOf(red, cream, navy).zip(aura).forEach { (from, light) -> assertTrue("$from gave $light", CoverPaint.hueApart(CoverPaint.hueOf(from), CoverPaint.hueOf(light)) < 10) }
    }

    @Test fun auraMakesUpNoColours() {
        val blue = Color(0xFF2E6F9A)
        val lights = playingAura(CoverTones(blue, blue), blue, 0.5f)
        assertEquals(3, lights.distinct().size)
        for (light in lights) assertTrue("$light", CoverPaint.hueApart(CoverPaint.hueOf(blue), CoverPaint.hueOf(light)) < 8)
        assertTrue(playingAura(CoverTones(Color(0xFF808080), Color(0xFF808080)), Color(0xFF808080), 0.5f).all { CoverPaint.isGrey(it) })
    }

    @Test fun aCoverOfOneColourStillGivesThreeLights() {
        val lights = playingLights(CoverTones(Color(0xFF2E6F9A), Color(0xFF2E6F9A)), Color(0xFF2E6F9A), 0.5f)
        assertEquals(3, lights.distinct().size)
        val greys = playingLights(CoverTones(Color(0xFF808080), Color(0xFF808080)), Color(0xFF808080), 0.5f)
        assertEquals(3, greys.map { brightnessOf(it) }.distinct().size)
    }

    @Test fun aBrightCoverGetsMoreShadeUnderBlurAndADarkOneTheLeast() {
        val bright = blurShade(Color(0xFFF4F4F4), 0.5f)
        val dark = blurShade(Color(0xFF101010), 0.5f)
        assertTrue("$bright over $dark", bright > dark + 0.2f)
        assertEquals(0.1f, dark, 0.001f)
        // A cover not read yet has the least, so nothing jumps darker and back as its colours arrive.
        assertEquals(0.1f, blurShade(null, 0.5f), 0.001f)
        // At the most, a dark cover has nothing over it.
        assertEquals(0f, blurShade(Color(0xFF101010), 1f), 0.001f)
        assertTrue(blurShade(Color(0xFFF4F4F4), 1f) < bright)
    }

    @Test fun aPhoneThatCantBlurKeepsItsShade() {
        // Sharp, a bright cover is shaded as much as blurred, and even a dark one at the most keeps a fair shade.
        assertEquals(blurShade(Color(0xFFF4F4F4), 0.5f), blurShade(Color(0xFFF4F4F4), 0.5f, sharp = true), 0.001f)
        assertEquals(0.3f, blurShade(Color(0xFF101010), 1f, sharp = true), 0.001f)
        assertEquals(0.3f, blurShade(null, 1f, sharp = true), 0.001f)
    }
}
