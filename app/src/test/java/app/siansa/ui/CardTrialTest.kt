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
