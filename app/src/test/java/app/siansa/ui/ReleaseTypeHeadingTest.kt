package app.siansa.ui

import app.siansa.data.Album
import app.siansa.data.AlbumCategory
import org.junit.Assert.assertEquals
import org.junit.Test

class ReleaseTypeHeadingTest {
    @Test fun theHeadingSaysWhatShows() {
        assertEquals("All releases", releaseTypeLabel(null))
        assertEquals("EPs", releaseTypeLabel(AlbumCategory.EP))
    }

    @Test fun eachTypeIsCounted() {
        val albums = listOf(
            Album("a1", "One", "X", releaseTypes = listOf("album")),
            Album("a2", "Two", "X", releaseTypes = listOf("album")),
            Album("e1", "Three", "X", releaseTypes = listOf("ep")),
        )
        val counts = releaseTypeCounts(albums)
        assertEquals(2, counts[AlbumCategory.ALBUM])
        assertEquals(1, counts[AlbumCategory.EP])
    }
}
