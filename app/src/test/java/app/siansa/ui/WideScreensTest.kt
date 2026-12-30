package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Covers, grids and players on tablets, unfolded phones and phones on their side; an upright phone as it always was. */
class WideScreensTest {
    /** Every window here, as its width and height in dp: tablets both ways, half of one, a foldable, a phone on its side. */
    private val wide = listOf(1280 to 800, 800 to 1280, 640 to 800, 673 to 841, 840 to 390)
    private val phones = listOf(360 to 640, 360 to 780, 411 to 914)

    @Test fun anUprightPhoneKeepsItsCovers() {
        for ((width, height) in phones) {
            assertEquals("$width x $height", width * 0.62f, pageCoverDp(width, height), 0.1f)
            assertEquals("$width x $height, a book", width * 0.48f, bookCoverWidthDp(width, height, ratio = 1.4f), 0.1f)
            assertEquals(308f, heroHeightDp(width, height), 0.1f)
            assertEquals(GRID_COLUMNS, columnsFor(width))
            assertFalse(playerSideBySide(width, height))
        }
    }

    /** The title, its line and Play come under the cover, so it leaves them more than half the screen. */
    @Test fun aCoverLeavesRoomForTheTitleAndPlay() {
        for ((width, height) in wide) {
            assertTrue("$width x $height", pageCoverDp(width, height) <= height * 0.4f)
            assertTrue("$width x $height, a book", bookCoverWidthDp(width, height, ratio = 1.4f) * 1.4f <= height * 0.45f)
            assertTrue("$width x $height, an artist", heroHeightDp(width, height) <= height * 0.5f)
        }
    }

    @Test fun aGridHasMoreTilesOnAWideScreenNotGiantOnes() {
        assertEquals(8, columnsFor(1280))
        assertEquals(5, columnsFor(800))
        assertEquals(4, columnsFor(WIDE_SCREEN))
        for ((width, _) in wide) assertTrue("$width", width / columnsFor(width) <= 200)
    }

    @Test fun homesCoverGridFillsItsLines() {
        assertEquals("a phone's as chosen", 2, coverGridColumns(2, width = 411, items = 15))
        assertEquals("as many times more as any grid", 8, coverGridColumns(3, width = 1280, items = 15))
        assertEquals("no more than there are", 5, coverGridColumns(3, width = 1280, items = 5))
        assertEquals("never fewer than chosen", 3, coverGridColumns(3, width = 1280, items = 1))
    }

    @Test fun aPlayerIsSideBySideOnlyOnItsSide() {
        assertTrue(playerSideBySide(1280, 800))
        assertTrue(playerSideBySide(840, 390))
        assertFalse(playerSideBySide(800, 1280))
        assertFalse("a small window wider than tall has no room for two", playerSideBySide(500, 400))
    }
}
