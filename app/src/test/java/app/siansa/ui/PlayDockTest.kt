package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Play dock's places (style kit › Page buttons) and a mix's download in the + sheet. */
class PlayDockTest {
    private fun sides(left: List<DockPlace>, right: List<DockPlace>) = DockSides(left, right)

    @Test fun anAlbumFillsBothSides() {
        assertEquals(sides(listOf(DockPlace.PLUS, DockPlace.HEART), listOf(DockPlace.OWN, DockPlace.SHUFFLE)), dockSides(heart = true, own = true, shuffle = true))
    }

    @Test fun aPlaylistHasPlusAndShuffleOnly() {
        assertEquals(sides(listOf(DockPlace.PLUS), listOf(DockPlace.SHUFFLE)), dockSides(heart = false, own = false, shuffle = true))
    }

    @Test fun aPageWithNothingForTheRightHasItsHeartThere() {
        // A genre: + | Play | heart.
        assertEquals(sides(listOf(DockPlace.PLUS), listOf(DockPlace.HEART)), dockSides(heart = true, own = false, shuffle = false))
        // An artist without songs: no Play and no Shuffle, the heart beside the +.
        assertEquals(sides(listOf(DockPlace.PLUS, DockPlace.HEART), listOf(DockPlace.OWN)), dockSides(heart = true, own = true, shuffle = false))
    }

    @Test fun theHeartAndTheButtonFacingItKeepPlayInTheMiddle() {
        // Together or not at all, with Shuffle at the end: as many on each side.
        listOf(true, false).forEach { both ->
            val on = dockSides(heart = both, own = both, shuffle = true)
            assertEquals(on.left.size, on.right.size)
        }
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
