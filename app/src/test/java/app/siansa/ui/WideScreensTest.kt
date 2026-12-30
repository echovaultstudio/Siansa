package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Covers, grids and players on tablets, unfolded phones and phones on their side; an upright phone as it always was. */
class WideScreensTest {
    /** Every window here, as its width and height in dp: tablets both ways, half of one, a foldable, a phone on its side. */
    private val wide = listOf(1280 to 800, 800 to 1280, 640 to 800, 673 to 841, 840 to 390)

    /** Upright phones, a short one without its bars among them. */
    private val phones = listOf(360 to 568, 360 to 640, 360 to 780, 411 to 914)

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

    @Test fun homesCoverGridIsAsChosenOnAPhone() {
        assertEquals(3 to 6, coverGridFit(3, rows = 2, width = 411, items = 15))
        assertEquals("a line may be part full", 3 to 5, coverGridFit(3, rows = 2, width = 411, items = 5))
    }

    @Test fun homesCoverGridHasWholeLinesOnAWideScreen() {
        assertEquals("as many times more as any grid", 8 to 8, coverGridFit(3, rows = 2, width = 1280, items = 15))
        assertEquals(8 to 16, coverGridFit(3, rows = 2, width = 1280, items = 20))
        assertEquals("few cards fill the line", 7 to 7, coverGridFit(3, rows = 2, width = 1280, items = 7))
        assertEquals("very few don't grow giant", 6 to 3, coverGridFit(3, rows = 2, width = 1280, items = 3))
    }

    /** Whatever there is to show, a wide screen shows at least what a phone does, and a line part full only as its last cards. */
    @Test fun homesCoverGridNeverShowsLessThanOnAPhone() {
        for ((width, _) in wide) for (chosen in 2..4) for (rows in 1..4) for (items in 1..50) {
            val (columns, count) = coverGridFit(chosen, rows, width, items)
            val case = "$width wide, $chosen x $rows, $items cards: $columns columns, $count shown"
            assertTrue(case, count in minOf(items, chosen * rows)..items)
            assertTrue(case, count == items || count % columns == 0)
        }
    }

    /** Lower than a phone's, an artist's picture thins out over as much less; at a phone's height or more it's as it was. */
    @Test fun aLowPictureStillShows() {
        assertEquals(1f, heroFadeShare(308f), 0f)
        assertEquals(1f, heroFadeShare(360f), 0f)
        assertEquals(0.5f, heroFadeShare(154f), 0.001f)
    }

    @Test fun aPlayerIsSideBySideOnlyOnItsSide() {
        assertTrue(playerSideBySide(1280, 800))
        assertTrue(playerSideBySide(840, 390))
        assertFalse(playerSideBySide(800, 1280))
        assertFalse("a small window wider than tall has no room for two", playerSideBySide(500, 400))
    }
}
