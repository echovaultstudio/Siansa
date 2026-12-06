package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The now playing and book player sheets as one finger-driven motion (#600). */
class SheetMotionTest {
    @Test fun aHardSwipeDecidesByItsDirection() {
        // Swiped down fast from nearly open: closes. Flicked up fast from the mini player: opens.
        assertFalse(sheetShouldOpen(wasOpen = true, progress = 0.95f, velocityPxPerSec = 3000f))
        assertTrue(sheetShouldOpen(wasOpen = false, progress = 0.05f, velocityPxPerSec = -3000f))
    }

    @Test fun aGentleReleaseGoesOnPastAPoint() {
        // Open, dragged down a little: back up. Dragged down past 10 % (the owner, 5 Dec): closes.
        assertTrue(sheetShouldOpen(wasOpen = true, progress = 0.95f, velocityPxPerSec = 100f))
        assertFalse(sheetShouldOpen(wasOpen = true, progress = 0.85f, velocityPxPerSec = 100f))
        // Closed, the mini player pulled up a little: back down. Past 22 %: opens.
        assertFalse(sheetShouldOpen(wasOpen = false, progress = 0.1f, velocityPxPerSec = -100f))
        assertTrue(sheetShouldOpen(wasOpen = false, progress = 0.3f, velocityPxPerSec = -100f))
    }

    @Test fun aSwipeDownClosesAtLessSpeedThanASwipeUpOpens() {
        assertFalse("a moderate flick down closes", sheetShouldOpen(wasOpen = true, progress = 0.97f, velocityPxPerSec = 900f))
        assertFalse("the same flick up from closed doesn't open", sheetShouldOpen(wasOpen = false, progress = 0.03f, velocityPxPerSec = -900f))
    }

    @Test fun onItsWayDownTheCardSlidesOffTheBottomWithTheWay() {
        assertEquals(0f, sheetSlidePx(1f, 2000f), 0f)
        assertEquals(1000f, sheetSlidePx(0.5f, 2000f), 0.001f)
        assertEquals(2000f, sheetSlidePx(0f, 2000f), 0f)
        assertEquals(2000f, sheetSlidePx(-0.1f, 2000f), 0f)
    }

    @Test fun theCardFadesFromSeeThroughToSolidOverMostOfTheWay() {
        assertEquals(0f, sheetAlpha(0f), 0f)
        assertEquals(0.5f, sheetAlpha(SHEET_FADE / 2f), 0.001f)
        assertEquals(1f, sheetAlpha(SHEET_FADE), 0.001f)
        assertEquals(1f, sheetAlpha(1f), 0f)
        // Smooth: never a jump, up or down.
        var last = 0f
        for (i in 1..100) {
            val now = sheetAlpha(i / 100f)
            assertTrue(now >= last && now - last < 0.03f)
            last = now
        }
    }

    @Test fun thePageBehindDimsAsTheCardComesUp() {
        assertEquals(0f, sheetDimAlpha(0f), 0f)
        assertEquals(SHEET_DIM, sheetDimAlpha(0.7f), 0.001f)
        assertEquals(SHEET_DIM, sheetDimAlpha(1f), 0f)
    }

    @Test fun theCornersRoundAsTheSheetLeavesTheTop() {
        assertEquals(0f, sheetCornerPx(1f, 2000f, 70f), 0.001f)
        assertEquals(20f, sheetCornerPx(0.99f, 2000f, 70f), 0.001f)
        assertEquals(70f, sheetCornerPx(0.5f, 2000f, 70f), 0.001f)
    }
}
