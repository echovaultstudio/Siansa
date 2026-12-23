package app.siansa.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The strengths of card colour being tried on Home. */
class CardTrialTest {
    private val hues = (0 until 360 step 15).map { Color.hsl(it.toFloat(), 0.8f, 0.5f) } + Color(0xFF777777) + Color.White

    @Test fun smallWhiteWordsReadOnEveryColour() {
        for (look in CardTrial.entries - CardTrial.NOW) for (c in hues) {
            val (top, foot) = trialColours(c, look = look)
            assertTrue("$look $c: ${whiteContrast(top)}", whiteContrast(top) >= 4.4f)
            assertTrue("$look $c", whiteContrast(foot) > whiteContrast(top))
        }
    }

    @Test fun eachIsStrongerThanTheOneBefore() {
        val blue = Color(0xFF2A4BC8)
        val bright = (CardTrial.entries - CardTrial.NOW).map { hsl(trialColours(blue, look = it).first).third }
        assertEquals(bright.sorted(), bright)
        assertEquals(3, bright.distinct().size)
    }

    /** A picture of [parts]: how many pixels of each colour. */
    private fun picture(vararg parts: Pair<Int, Long>): IntArray = parts.flatMap { (n, c) -> List(n) { c.toInt() } }.toIntArray()

    @Test fun theColourSeenMostIsTaken() {
        assertEquals(220f, hue(seenColour(picture(70 to 0xFF2A5AB8, 30 to 0xFFB83A2A))), 8f)
        // A little lively colour on black is the one that's seen; the black's own tint isn't.
        assertEquals(357f, hue(seenColour(picture(94 to 0xFF06161C, 6 to 0xFFD2141E))), 8f)
        // Pale, but all over.
        assertTrue(chroma(seenColour(picture(100 to 0xFFF0D2DA))) > 0.07f)
    }

    @Test fun aPictureWithHardlyAnyColourGivesGrey() {
        val grey = listOf(
            picture(100 to 0xFF06161C),
            picture(80 to 0xFF303030, 20 to 0xFFB89A8C),
            picture(50 to 0xFFFFFFFF, 50 to 0xFF000000),
        )
        for (p in grey) assertEquals(0f, chroma(seenColour(p)), 0.001f)
    }

    @Test fun aCardIsOneColourOnly() {
        for (look in CardTrial.entries - CardTrial.NOW) for (c in hues.dropLast(2)) {
            val (top, foot) = trialColours(c, look = look)
            val apart = kotlin.math.abs(hue(top) - hue(foot)).let { minOf(it, 360f - it) }
            assertTrue("$look $c: $apart", apart < 6f)
        }
    }

    @Test fun aGreyCoverStaysGrey() {
        val (top, foot) = trialColours(Color(0xFF808080), look = CardTrial.RICH)
        assertTrue(hsl(top).second < 0.05f && hsl(foot).second < 0.05f)
    }

    @Test fun onlyTheArtistsCoversAreTakenApart() {
        fun own(mix: String) = "beats-cover:api/mixes/cover/$mix?user=max&v=1#named"
        assertTrue(beatsDiscs(own("2026-12-23-rediscover")))
        assertFalse(beatsDiscs(own("2026-12-23-None-None-now-1")))
        assertFalse(beatsDiscs(own("2026-12-23-daily-2")))
        assertFalse(beatsDiscs("beats-cover:api/mixes/cover/2026-12-23-rediscover"))
        assertFalse(beatsDiscs(null))
    }
}
