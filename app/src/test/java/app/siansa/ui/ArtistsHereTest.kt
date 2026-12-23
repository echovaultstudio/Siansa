package app.siansa.ui

import app.siansa.data.ArtistRef
import app.siansa.data.Song
import org.junit.Assert.assertEquals
import org.junit.Test

/** Who is on a song by the phone's own copy of it, so "Go to artist" doesn't ask the server first. */
class ArtistsHereTest {
    private fun song(artist: String, artistId: String? = "main", artists: List<ArtistRef> = emptyList()) =
        Song(id = "1", title = "T", artist = artist, artistId = artistId, artists = artists)

    @Test fun itsListWhenItHasOne() {
        val both = listOf(ArtistRef("fred", "Fred again.."), ArtistRef("skrillex", "Skrillex"))
        assertEquals("Also when the name shown is only the main artist", both, artistsHere(song("Fred again..", "fred", both), "Fred again.."))
    }

    @Test fun itsOneArtistWithoutAList() {
        assertEquals(listOf(ArtistRef("main", "Karnivool")), artistsHere(song("Karnivool"), "Karnivool"))
        assertEquals("Not in the library's list of artists", listOf(ArtistRef("main", "Maggie Rogers")), artistsHere(song("Maggie Rogers"), null))
    }

    @Test fun anArtistWhoseNameReadsAsSeveral() {
        assertEquals(listOf(ArtistRef("main", "Chase & Status")), artistsHere(song("Chase & Status"), "Chase & Status"))
        assertEquals("Not known to be one", emptyList<ArtistRef>(), artistsHere(song("Chase & Status"), null))
    }

    @Test fun severalNamedWithoutAListAreAskedFor() {
        assertEquals(emptyList<ArtistRef>(), artistsHere(song("Rudimental feat. John Newman"), "Rudimental"))
        assertEquals(emptyList<ArtistRef>(), artistsHere(song("Karnivool", artistId = null), null))
    }
}
