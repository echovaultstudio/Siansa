package app.siansa.tvapp

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * An artist's page on the TV has no top songs (issue #1685): down from the buttons goes straight to their releases.
 * Play still plays the server's top songs of an artist the library has no songs of.
 */
class TvArtistNoTopSongsTest {
    private val browse = listOf(File("src/main/java/app/siansa/tvapp/TvBrowse.kt"), File("tv/src/main/java/app/siansa/tvapp/TvBrowse.kt"))
        .first { it.isFile }.readText()
    private val artistPage = browse.substringAfter("fun TvArtist(").substringBefore("\n}\n")

    @Test fun thePageHasNoTopSongs() {
        assertFalse(artistPage.contains("Top songs"))
        assertFalse(artistPage.contains("topSongs("))
        assertFalse(artistPage.contains("tvTopMore"))
    }

    @Test fun thePageStartsWithTheReleasesUnderTheButtons() {
        val header = artistPage.indexOf("item(\"header\")")
        val releases = artistPage.indexOf("tvReleaseRows(")
        assertTrue(header in 0 until releases)
        assertFalse(artistPage.substring(header, releases).contains("SongRow("))
    }

    @Test fun playStillHasSongsWithoutTheLibrarysOwn() {
        assertTrue(artistPage.contains("PlayButtons(play = { artistSongs(graph, a) }"))
        val songs = browse.substringAfter("private suspend fun artistSongs(").substringBefore("\n}\n")
        assertTrue(songs.contains("releaseSongsOf(artist).ifEmpty") && songs.contains("topSongs("))
    }
}
