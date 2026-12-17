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

    @Test fun theListFollowsTheFingerOverTheWholeTrack() {
        assertEquals(0.5f, edgeDragFraction(from = 0.25f, moved = 250f, track = 1000), 0.001f)
        assertEquals("Not past the end", 1f, edgeDragFraction(from = 0.9f, moved = 500f, track = 1000), 0f)
        assertEquals("Not past the top", 0f, edgeDragFraction(from = 0.1f, moved = -500f, track = 1000), 0f)
        assertEquals(0.3f, edgeDragFraction(from = 0.3f, moved = 50f, track = 0), 0f)
    }
}
