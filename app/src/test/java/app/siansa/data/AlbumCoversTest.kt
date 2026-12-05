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

    /** Issue #1514: copies of one album, each with an id of its own, show its picture once. */
    @Test fun copiesOfOneAlbumWithIdsOfTheirOwnShowItsCoverOnce() {
        val songs = listOf(
            // The same album in two libraries.
            song("1", "x1", albumId = "lib1", album = "NOW That's What I Call Music! 42", artist = "Fatboy Slim"),
            song("2", "x2", albumId = "lib2", album = "Now That’s What I Call Music! 42", artist = "Moby"),
            // Split by disc, or a deluxe edition.
            song("3", "x3", albumId = "d1", album = "In Verses (CD1)", artist = "Karnivool"),
            song("4", "x4", albumId = "d2", album = "In Verses - Disc 2", artist = "Karnivool"),
            song("5", "x5", albumId = "d3", album = "In Verses [Deluxe]", artist = "Karnivool"),
            song("6", "x6", albumId = "other", album = "Sound Awake", artist = "Karnivool"),
        )
        assertEquals(listOf("x1", "x3", "x6"), albumCovers(songs))
    }

    @Test fun anAlbumsNameIsComparedWithoutEditionsDiscsOrPunctuation() {
        assertEquals("in verses", albumNameKey("In Verses (Deluxe Edition)"))
        assertEquals("in verses", albumNameKey("In Verses: CD 2"))
        assertEquals("now that s what i call music 42", albumNameKey("NOW That's What I Call Music! 42"))
        assertEquals(null, albumNameKey("  "))
        assertEquals(null, albumNameKey(null))
    }

    @Test fun songsWithNothingKnownKeepTheirOwnCoversAndNoneAreEmpty() {
        val songs = listOf(song("1", "x1"), song("2", null), song("3", "x3"), song("4", "x1"))
        assertEquals(listOf("x1", "x3"), albumCovers(songs))
        // No cover of its own: the album's.
        assertEquals(listOf("al-Z"), albumCovers(listOf(song("5", null, albumId = "Z"), song("6", null, albumId = "Z"))))
    }
}
