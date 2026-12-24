package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Play dock's places (style kit › Page buttons) and a mix's download in the + sheet. */
class PlayDockTest {
    @Test fun anAlbumFillsBothSides() {
        assertEquals(DockSides(left = 2, emptyLeft = 0, right = 2, emptyRight = 0), dockSides(heart = true, similar = true, shuffle = true))
    }

    @Test fun aPlaylistHasPlusAndShuffleOnly() {
        assertEquals(DockSides(left = 1, emptyLeft = 0, right = 1, emptyRight = 0), dockSides(heart = false, similar = false, shuffle = true))
    }

    @Test fun aShortSideKeepsAnEmptyPlaceSoPlayStaysInTheMiddle() {
        // An album without Similar albums: Shuffle stays at the far right, an empty place beside Play.
        assertEquals(DockSides(left = 2, emptyLeft = 0, right = 1, emptyRight = 1), dockSides(heart = true, similar = false, shuffle = true))
        // A playlist with a similar button: an empty place beside Play on the left.
        assertEquals(DockSides(left = 1, emptyLeft = 1, right = 2, emptyRight = 0), dockSides(heart = false, similar = true, shuffle = true))
        // Both sides always as wide.
        listOf(true, false).forEach { h -> listOf(true, false).forEach { s -> listOf(true, false).forEach { sh ->
            val d = dockSides(h, s, sh)
            assertEquals(d.left + d.emptyLeft, d.right + d.emptyRight)
        } } }
    }

    @Test fun aPageWithNothingForTheRightHasItsHeartThere() {
        // A genre: + | Play | heart, where + and the heart stood on the left with two empty places on the right.
        assertEquals(DockSides(left = 1, emptyLeft = 0, right = 1, emptyRight = 0, heartRight = true), dockSides(heart = true, similar = false, shuffle = false))
        // With anything on the right the heart stays beside Play on the left.
        assertFalse(dockSides(heart = true, similar = false, shuffle = true).heartRight)
        assertFalse(dockSides(heart = true, similar = true, shuffle = false).heartRight)
        assertFalse(dockSides(heart = false, similar = false, shuffle = false).heartRight)
    }

    @Test fun aMixIsDownloadedOnceEverySongIsChosen() {
        val ids = listOf("s1", "s2")
        val none = songsDownload(ids, emptySet(), emptySet())
        assertFalse(none.chosen)
        val some = songsDownload(ids, setOf("SONG:s1"), setOf("s1"))
        assertFalse(some.chosen)
        val all = songsDownload(ids, setOf("SONG:s1", "SONG:s2"), setOf("s1"))
        assertTrue(all.chosen)
        assertFalse(all.all)
        assertTrue(songsDownload(ids, setOf("SONG:s1", "SONG:s2"), setOf("s1", "s2")).all)
        assertFalse("An empty mix is never chosen", songsDownload(emptyList(), emptySet(), emptySet()).chosen)
    }
}
