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
            assertEquals("$c at $target", target, brightnessOf(toBrightness(c, target)), 0.012f)
        }
    }

    @Test fun aColourKeepsItsHue() {
        val red = Color(0xFF8C121E)
        val (was, _, _) = hslOf(red)
        for (target in listOf(0.05f, 0.2f)) {
            val (now, _, _) = hslOf(toBrightness(red, target))
            assertEquals(was, now, 2f)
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
            val turn = kotlin.math.abs(hslOf(from).first - hslOf(light).first).let { minOf(it, 360f - it) }
            assertTrue("$from gave $light", turn < 8f)
        }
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
