package app.siansa.mix

import app.siansa.data.Song
import app.siansa.net.ClapHit
import org.junit.Assert.assertEquals
import org.junit.Test

/** Issue #1512: a song radio leaves out the rest of the album it starts from. */
class RadioOtherAlbumsTest {
    private val aozora = Song("a", "Aozora", artist = "Karnivool", album = "In Verses", albumId = "iv")
    private fun hit(id: String, artist: String, album: String) = ClapHit(id, id, artist, album, 0.9)

    @Test fun theSeedsAlbumIsLeftOut() {
        val hits = listOf(
            hit("ghost", "Karnivool", "In Verses"),
            hit("unnatural", "Muse", "The Resistance"),
            hit("we-are", "Karnivool", "Asymmetry"),
        )
        // Another album by the same band stays.
        assertEquals(listOf("unnatural", "we-are"), otherAlbums(hits, listOf(aozora)).map { it.id })
    }

    @Test fun theAlbumOfTheSongPlayingIsLeftOutToo() {
        val playing = Song("u", "Unnatural Selection", artist = "Muse", album = "The Resistance")
        val hits = listOf(hit("ghost", "Karnivool", "In Verses"), hit("uprising", "Muse", "The Resistance"), hit("x", "Acres", "Lonely World"))
        assertEquals(listOf("x"), otherAlbums(hits, listOf(aozora, playing)).map { it.id })
    }

    @Test fun whenOnlyThatAlbumIsLikeItItsSongsStay() {
        val hits = listOf(hit("ghost", "Karnivool", "In Verses"))
        assertEquals(listOf("ghost"), otherAlbums(hits, listOf(aozora)).map { it.id })
    }
}
