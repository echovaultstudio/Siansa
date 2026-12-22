package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What an artist's page shows at its top: their photo, else a release's cover, else the theme's colour. */
class ArtistPictureTest {
    private fun pick(photo: String?, releases: List<String>, vararg known: Pair<String, CoverIs>) =
        pickArtistPicture(photo, releases) { known.toMap()[it] ?: CoverIs.UNKNOWN }

    @Test fun theirPhotoFirst() = assertEquals(ArtistPicture.Photo, pick("ar-1", listOf("al-1"), "ar-1" to CoverIs.REAL))

    @Test fun nothingUntilThePhotoIsKnown() = assertNull(pick("ar-1", listOf("al-1"), "al-1" to CoverIs.REAL))

    @Test fun theNewestReleaseWithACoverWithoutAPhoto() {
        val known = arrayOf("ar-1" to CoverIs.MISSING, "al-1" to CoverIs.MISSING, "al-2" to CoverIs.REAL)
        assertEquals(ArtistPicture.Release("al-2"), pick("ar-1", listOf("al-1", "al-2"), *known))
        assertEquals(ArtistPicture.Release("al-2"), pick(null, listOf("al-2"), *known))
    }

    @Test fun nothingWhileThePhotoIsStillAskedFor() {
        val real = { _: String -> CoverIs.REAL }
        assertNull(pickArtistPicture(null, listOf("al-1"), photoFinal = false, look = real))
        assertNull(pickArtistPicture(null, emptyList(), photoFinal = false, look = real))
        assertEquals(ArtistPicture.Release("al-1"), pickArtistPicture(null, listOf("al-1"), photoFinal = true, look = real))
        assertEquals(ArtistPicture.Photo, pickArtistPicture("ar-1", listOf("al-1"), photoFinal = false, look = real))  // found meanwhile
    }

    @Test fun theThemesColourWithNeither() {
        assertEquals(ArtistPicture.None, pick("ar-1", listOf("al-1"), "ar-1" to CoverIs.MISSING, "al-1" to CoverIs.MISSING))
        assertEquals(ArtistPicture.None, pick(null, emptyList()))
    }
}
