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

    @Test fun whiteWordsReadOnEveryCard() {
        for (cover in covers) {
            val paint = coverCardPaint(cover)
            assertEquals("$cover", Color.White, paint.text)
            assertTrue("$cover", whiteContrast(paint.base) >= 4.5f)
        }
    }

    @Test fun aVividAndAPaleCoverOfOneHueGiveTheSameCard() {
        val vivid = coverCardPaint(Color(0xFF2A5AB8)).base
        val pale = coverCardPaint(CoverPaint.at(Color(0xFF2A5AB8), 85.0, 14.0)).base
        assertTrue("$vivid $pale", abs(vivid.red - pale.red) < 0.05f && abs(vivid.green - pale.green) < 0.05f && abs(vivid.blue - pale.blue) < 0.05f)
    }

    @Test fun aGreyCoverStaysGrey() {
        for (grey in listOf(Color.White, Color.Black, Color(0xFF7F7F7F))) assertTrue("$grey", CoverPaint.isGrey(coverCardPaint(grey).base))
    }

    @Test fun theFarEndIsMuchDeeperThanTheNear() {
        for (cover in covers) CoverPaint.card(cover).let { (near, far) -> assertTrue("$cover", whiteContrast(far) > whiteContrast(near) * 1.5f) }
    }
}
