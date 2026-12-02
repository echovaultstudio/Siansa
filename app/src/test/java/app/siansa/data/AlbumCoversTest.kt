package app.siansa.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** Issue #1510: a card of several covers shows each album's cover once. */
class AlbumCoversTest {
    private fun song(id: String, cover: String?, albumId: String? = null, album: String = "", artist: String = "") =
        Song(id, id, artist = artist, album = album, albumId = albumId, coverArt = cover)

    @Test fun songsOfOneAlbumGiveItsCoverOnce() {
        // Each song has a cover id of its own (as Navidrome's do), the same picture.
        val songs = listOf(
            song("a1", "mf-a1", albumId = "A"), song("b1", "mf-b1", albumId = "B"),
            song("a2", "mf-a2", albumId = "A"), song("c1", "mf-c1", albumId = "C"),
        )
        assertEquals(listOf("mf-a1", "mf-b1", "mf-c1"), albumCovers(songs))
        assertEquals(listOf("mf-a1", "mf-b1"), albumCovers(songs, 2))
    }

    @Test fun withoutAnAlbumIdItsNameAndArtistTellAlbumsApart() {
        val songs = listOf(
            song("1", "x1", album = "Live", artist = "One"),
            song("2", "x2", album = " live ", artist = "one"),
            song("3", "x3", album = "Live", artist = "Two"),
        )
        assertEquals(listOf("x1", "x3"), albumCovers(songs))
    }

    @Test fun songsWithNothingKnownKeepTheirOwnCoversAndNoneAreEmpty() {
        val songs = listOf(song("1", "x1"), song("2", null), song("3", "x3"), song("4", "x1"))
        assertEquals(listOf("x1", "x3"), albumCovers(songs))
        // No cover of its own: the album's.
        assertEquals(listOf("al-Z"), albumCovers(listOf(song("5", null, albumId = "Z"), song("6", null, albumId = "Z"))))
    }
}
