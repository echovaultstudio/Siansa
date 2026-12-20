package app.siansa.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** The colour of every coloured card (docs/glass/rules.md › The card colour). */
class CardColourTest {
    private val covers = listOf(
        Color(0xFFFFE600), Color(0xFF00E5FF), Color(0xFFFF0040), Color(0xFF1A237E), Color(0xFF00C853), Color(0xFFFF6D00),
        Color(0xFF9C27B0), Color(0xFFFFFFFF), Color(0xFF000000), Color(0xFF7F7F7F), Color(0xFFF8BBD0), Color(0xFF263238),
    )

    @Test fun aCardsOwnColoursAreKeptAsTheyAre() {
        val teal = Color(0xFF2E8B9A) to Color(0xFF143A52)
        val paint = ownCardPaint(teal)
        assertEquals(teal.first, paint.base)
        assertEquals(Color.White, paint.text)
    }

    @Test fun aPalePairIsMadeRichSoItsWordsAreWhiteToo() {
        val pale = Color(0xFFBFF3E6) to Color(0xFFE9FBF6)
        val paint = ownCardPaint(pale)
        assertEquals(Color.White, paint.text)
        assertTrue(whiteContrast(paint.base) >= RICH_CONTRAST)
    }

    @Test fun whiteWordsReadOnEveryCardFromAPicture() {
        for (cover in covers) {
            assertEquals("$cover", Color.White, richCardPaint(cover).text)
            assertTrue("$cover", whiteContrast(richCardColour(cover)) >= RICH_CONTRAST)
        }
    }

    @Test fun aVividAndAPaleCoverOfOneHueGiveTheSameCard() {
        val vivid = richCardColour(Color(0xFFFF0000))
        val pale = richCardColour(Color(0xFFFF9999))
        assertTrue(abs(vivid.red - pale.red) < 0.02f && abs(vivid.green - pale.green) < 0.02f && abs(vivid.blue - pale.blue) < 0.02f)
    }

    @Test fun aGreyCoverStaysGrey() {
        for (grey in listOf(Color.White, Color.Black, Color(0xFF7F7F7F))) {
            val card = richCardColour(grey)
            assertTrue("$grey", abs(card.red - card.green) < 0.01f && abs(card.green - card.blue) < 0.01f)
        }
    }

    @Test fun theFarEndIsMuchDeeperThanTheNear() {
        for (cover in covers) assertTrue("$cover", whiteContrast(richCardColour(cover, deep = true, turn = RICH_TURN)) > whiteContrast(richCardColour(cover)))
    }
}
