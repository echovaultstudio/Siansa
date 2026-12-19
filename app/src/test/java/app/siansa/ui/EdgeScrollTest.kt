package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The scroll bar on every page's list of music (issue #1780). */
class EdgeScrollTest {
    @Test fun aListThatIsOneLongSectionScrollsSmoothly() {
        // Your listening's Top songs: a heading (200 px) and one item holding all the songs (5000 px), on a 1000 px
        // screen. By item it could only stop at the heading or the songs; by distance it goes anywhere between.
        val seen = mapOf(0 to 200, 1 to 5000)
        assertEquals(5200f, ScrollEstimate.total(2, seen), 0.1f)
        assertEquals(0 to 0, ScrollEstimate.target(2, seen, viewport = 1000, fraction = 0f))
        assertEquals(1 to 1900, ScrollEstimate.target(2, seen, viewport = 1000, fraction = 0.5f))
        assertEquals(1 to 4000, ScrollEstimate.target(2, seen, viewport = 1000, fraction = 1f))
        assertEquals(0.5f, ScrollEstimate.fraction(2, seen, first = 1, firstOffset = 1900, viewport = 1000), 0.001f)
    }

    @Test fun itemsNotSeenYetCountAsTheAverage() {
        // 100 songs, the first 10 measured at 60 px: the rest count as 60 too.
        val seen = (0 until 10).associateWith { 60 }
        assertEquals(6000f, ScrollEstimate.total(100, seen), 0.1f)
        assertEquals(50 to 0, ScrollEstimate.target(100, seen, viewport = 0, fraction = 0.5f))
        assertEquals(0f, ScrollEstimate.fraction(100, seen, first = 0, firstOffset = 0, viewport = 600), 0f)
        assertEquals(1f, ScrollEstimate.fraction(100, seen, first = 90, firstOffset = 0, viewport = 600), 0.001f)
    }

    @Test fun aListThatFitsHasNowhereToGo() {
        assertEquals(0f, ScrollEstimate.fraction(3, mapOf(0 to 100, 1 to 100, 2 to 100), 0, 0, viewport = 800), 0f)
        assertEquals(0 to 0, ScrollEstimate.target(0, emptyMap(), viewport = 800, fraction = 0.7f))
    }

    @Test fun onlyAnUpOrDownDragAtTheEdgeIsTheScrollBar() {
        assertTrue(edgeDragStarts(dx = 2f, dy = 30f, slop = 8f))
        assertTrue(edgeDragStarts(dx = 0f, dy = -30f, slop = 8f))
        assertFalse("A tap on the ⋮ goes to it", edgeDragStarts(dx = 1f, dy = 3f, slop = 8f))
        assertFalse("Sideways (adding a song to the queue) goes to the row", edgeDragStarts(dx = 40f, dy = 20f, slop = 8f))
    }

    @Test fun theEndOfThePageIsTheEndOfTheListWhereverTheDragStarts() {
        // Issue #1782: a 1000 px page; the end is reached a little short of the page's bottom (EDGE_REACH).
        val end = 1000f * EDGE_REACH
        // Started at the top of the page, with the list at its top: the bottom of the page is the end of the list.
        assertEquals(1f, edgeDragFraction(from = 0f, start = 0f, now = end, height = 1000f), 0.001f)
        // Started halfway down, with the list a quarter in: still the end at the bottom, the start at the top.
        assertEquals(1f, edgeDragFraction(from = 0.25f, start = 500f, now = 500f + 500f * EDGE_REACH, height = 1000f), 0.001f)
        assertEquals(0f, edgeDragFraction(from = 0.25f, start = 500f, now = 500f - 500f * EDGE_REACH, height = 1000f), 0.001f)
        // Started near the bottom, with the list at its top: the little room left still reaches the end.
        assertEquals(1f, edgeDragFraction(from = 0f, start = 900f, now = 900f + 100f * EDGE_REACH, height = 1000f), 0.001f)
        // Halfway through the room below is halfway to the end; no jump where the finger went down.
        assertEquals(0.5f, edgeDragFraction(from = 0f, start = 100f, now = 100f + 450f * EDGE_REACH, height = 1000f), 0.001f)
        assertEquals(0.4f, edgeDragFraction(from = 0.4f, start = 300f, now = 300f, height = 1000f), 0f)
        // At the very edges (the drag measured from where it became the scroll bar): no jump where it starts, and that
        // end is still reached by the page's edge.
        assertEquals(0.2f, edgeDragFraction(from = 0.2f, start = 995f, now = 995f, height = 1000f), 0f)
        assertEquals(1f, edgeDragFraction(from = 0.2f, start = 995f, now = 1000f, height = 1000f), 0.001f)
        assertEquals(0.8f, edgeDragFraction(from = 0.8f, start = 5f, now = 5f, height = 1000f), 0f)
        assertEquals(0f, edgeDragFraction(from = 0.8f, start = 5f, now = 0f, height = 1000f), 0.001f)
        // Never past either end, and nothing on a page with no height.
        assertEquals(1f, edgeDragFraction(from = 0.5f, start = 500f, now = 1500f, height = 1000f), 0f)
        assertEquals(0f, edgeDragFraction(from = 0.5f, start = 500f, now = -300f, height = 1000f), 0f)
        assertEquals(0.3f, edgeDragFraction(from = 0.3f, start = 10f, now = 400f, height = 0f), 0f)
    }

    /** Issue #1790: no bar while any of a page's header (cover, title, Play) is on screen; with no header, always. */
    @Test fun theBarShowsOnlyOnceTheHeaderHasScrolledAway() {
        assertTrue(railShown(first = 0, headerItems = 0))
        assertFalse("The header on screen", railShown(first = 0, headerItems = 1))
        assertTrue("The first song at the top", railShown(first = 1, headerItems = 1))
        assertFalse("The artist's buttons still on screen", railShown(first = 1, headerItems = 2))
        assertTrue(railShown(first = 2, headerItems = 2))
    }

    /** Issue #1798: the bar shows while a finger drags by the edge, not for an ordinary swipe or fling. */
    @Test fun theBarShowsOnlyForADragByTheEdge() {
        assertTrue(edgeRailShows(dragging = true))
        assertFalse(edgeRailShows(dragging = false))
        // A swipe or a fling moves the list without a drag by the edge: SpacingLibraryTest.anOrdinarySwipeShowsNoBar.
    }

    @Test fun theThumbSitsRightUnderTheFinger() {
        // A bar 1000 px tall with a 100 px thumb: the thumb's middle is at the finger, wherever it is on the bar.
        assertEquals(450, railThumbTop(fingerY = 500f, height = 1000, thumb = 100))
        assertEquals(150, railThumbTop(fingerY = 200f, height = 1000, thumb = 100))
        assertEquals(750, railThumbTop(fingerY = 800f, height = 1000, thumb = 100))
        // At the ends it stays on the bar.
        assertEquals(0, railThumbTop(fingerY = 10f, height = 1000, thumb = 100))
        assertEquals(900, railThumbTop(fingerY = 990f, height = 1000, thumb = 100))
    }

    @Test fun theListGoesWhereTheThumbUnderTheFingerSays() {
        // The place the list goes is the place the thumb shows: its top over the room it has to move in.
        for (y in listOf(0f, 50f, 200f, 500f, 800f, 950f, 1000f)) {
            val top = railThumbTop(y, height = 1000, thumb = 100)
            assertEquals("finger at $y", top / 900f, railFractionAt(y, height = 1000, thumb = 100), 0.002f)
        }
        // The top of the list within half a thumb of the bar's top, the end within half a thumb of its bottom.
        assertEquals(0f, railFractionAt(40f, height = 1000, thumb = 100), 0f)
        assertEquals(1f, railFractionAt(960f, height = 1000, thumb = 100), 0f)
        // A bar no taller than the thumb has nowhere to go.
        assertEquals(0f, railFractionAt(30f, height = 80, thumb = 100), 0f)
    }
}
