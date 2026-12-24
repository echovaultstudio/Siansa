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

    @Test fun theArtistsButtonsFadeGoingUpIntoThePicture() {
        // At rest, under the picture: all of it.
        assertEquals(1f, dockFade(300, 300f, 60f), 0.001f)
        // Half way through its fade: half of it.
        assertEquals(0.5f, dockFade(300 - 45, 300f, 60f), 0.001f)
        // Up past its fade, or scrolled off: none of it.
        assertEquals(0f, dockFade(100, 300f, 60f), 0.001f)
        assertEquals(0f, dockFade(null, 300f, 60f), 0.001f)
        // Pulled down below its rest: still all of it.
        assertEquals(1f, dockFade(340, 300f, 60f), 0.001f)
    }
}
