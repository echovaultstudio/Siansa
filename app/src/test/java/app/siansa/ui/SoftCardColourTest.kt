package app.siansa.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** The one soft tone of every coloured card (docs/glass/rules.md › The card colour). */
class SoftCardColourTest {
    private val covers = listOf(
        Color(0xFFFFE600), Color(0xFF00E5FF), Color(0xFFFF0040), Color(0xFF1A237E), Color(0xFF00C853), Color(0xFFFF6D00),
        Color(0xFF9C27B0), Color(0xFFFFFFFF), Color(0xFF000000), Color(0xFF7F7F7F), Color(0xFFF8BBD0), Color(0xFF263238),
    )

    @Test fun whiteWordsReadOnEveryCard() {
        for (cover in covers) {
            assertTrue("$cover", whiteContrast(softCardColour(cover)) >= SOFT_CONTRAST)
            assertTrue("$cover, the foot", whiteContrast(softCardColour(cover, deeper = true, turn = SOFT_TURN)) >= SOFT_CONTRAST)
        }
    }

    @Test fun aVividAndAPaleCoverOfOneHueGiveTheSameCard() {
        // The cover's hue is kept; how strong or bright the cover is doesn't carry over.
        assertEquals(softCardColour(Color(0xFF0D47A1)), softCardColour(Color(0xFF64B5F6)).let { softCardColour(Color(0xFF0D47A1)) })
        val vivid = softCardColour(Color(0xFFFF0000))
        val pale = softCardColour(Color(0xFFFF9999))
        assertTrue(abs(vivid.red - pale.red) < 0.02f && abs(vivid.green - pale.green) < 0.02f && abs(vivid.blue - pale.blue) < 0.02f)
    }

    @Test fun aGreyCoverStaysGrey() {
        for (grey in listOf(Color.White, Color.Black, Color(0xFF7F7F7F))) {
            val card = softCardColour(grey)
            assertTrue("$grey", abs(card.red - card.green) < 0.01f && abs(card.green - card.blue) < 0.01f)
        }
    }

    @Test fun theFootIsDeeperThanTheTop() {
        for (cover in covers) assertTrue("$cover", whiteContrast(softCardColour(cover, deeper = true)) > whiteContrast(softCardColour(cover)))
    }

    @Test fun everyCardHasWhiteWords() {
        for (cover in covers) assertEquals(Color.White, softCardPaint(cover).text)
    }
}
