package app.siansa.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The glass Play's ring and mark ([playBright]). */
class PlayBrightTest {
    private val lightInk = Color.White
    private val darkInk = Color(0xFF1B1B1F)

    @Test fun aDullAccentIsLiftedWhereTheWordsAreLight() {
        val dull = Color(0xFF7A5A2A)
        val bright = playBright(dull, lightInk)
        assertTrue("lighter than it was", bright.luminance() > dull.luminance() * 2)
        assertEquals("its hue is kept", hslOf(dull).first, hslOf(bright).first, 2f)
    }

    @Test fun aBrightAccentIsLeftAsItIs() {
        // The theme's amber (lightness 0.64, over the floor) and a paler colour still.
        for (bright in listOf(Color(0xFFFFB547), Color(0xFFA8C7FA))) assertEquals(bright, playBright(bright, lightInk))
    }

    @Test fun onALightPageTheAccentIsLeftAsItIs() {
        val dull = Color(0xFF7A5A2A)
        assertEquals(dull, playBright(dull, darkInk))
    }

    @Test fun aGreyStaysGrey() {
        val bright = playBright(Color(0xFF444444), lightInk)
        assertTrue("no colour added to a grey", hslOf(bright).second < 0.05f)
    }
}
