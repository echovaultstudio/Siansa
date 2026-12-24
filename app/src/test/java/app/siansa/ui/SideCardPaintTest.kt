package app.siansa.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A side's card on the Portal: in its side's own colour, whatever its picture looks like. */
class SideCardPaintTest {
    private val sides = (0 until PORTAL_SIDE_COLOURS.size).map { portalSideColour(it)!! }

    @Test fun everySidesCardHasItsSidesHue() {
        for (side in sides) {
            val paint = sideCardPaint(side)
            assertFalse("$side", CoverPaint.isGrey(paint.base))
            assertTrue("$side: ${CoverPaint.hueOf(paint.base)} for ${CoverPaint.hueOf(side)}", CoverPaint.hueApart(CoverPaint.hueOf(paint.base), CoverPaint.hueOf(side)) < 6.0)
        }
    }

    @Test fun noTwoSidesLookAlike() {
        val hues = sides.map { CoverPaint.hueOf(sideCardPaint(it).base) }
        for (a in hues.indices) for (b in a + 1 until hues.size) assertTrue("${sides[a]} and ${sides[b]}", CoverPaint.hueApart(hues[a], hues[b]) > 25.0)
    }

    @Test fun whiteWordsReadOnEverySide() {
        for (side in sides) {
            val paint = sideCardPaint(side)
            assertEquals(Color.White, paint.text)
            assertTrue("$side: ${whiteContrast(paint.base)}", whiteContrast(paint.base) >= 4.5f)
        }
    }

    /** As strong as every other card of the page, and as Home's Intensity has it where a card follows that. */
    @Test fun itIsAsStrongAsAnyOtherCard() {
        for (side in sides) {
            assertEquals(coverCardPaint(side).base, sideCardPaint(side).base)
            val soft = CardStrength.of(30)
            assertEquals(coverCardPaint(side, strength = soft).base, sideCardPaint(side, soft).base)
        }
    }
}
