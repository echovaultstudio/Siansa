package app.siansa.ui

import app.siansa.data.LyricLine
import app.siansa.data.Lyrics
import app.siansa.data.Playlist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The redesigned now playing: the lyrics card, the artist card's line and the playlists you can add to. */
class NowPlayingPartsTest {
    @Test fun artistLine() {
        assertEquals("12 releases · 148 songs in your library", artistLibraryLine(12, 148))
        assertEquals("1 release · 1 song in your library", artistLibraryLine(1, 1))
        assertNull(artistLibraryLine(0, 0))
    }

    @Test fun onlyYourOwnPlaylistsCanBeAddedTo() {
        val lists = listOf(
            Playlist("1", "zeta", owner = "max"),
            Playlist("2", "Alpha", owner = "MAX"),
            Playlist("3", "Ratty's", owner = "ratty"),
            Playlist("4", "Unknown owner"),
        )
        assertEquals(listOf("Alpha", "Unknown owner", "zeta"), editablePlaylists(lists, "max").map { it.name })
    }

    @Test fun lyricsButtonNeedsWords() {
        assertTrue(hasLyrics(Lyrics(false, listOf(LyricLine(null, "hello")))))
        assertFalse(hasLyrics(null))
        assertFalse(hasLyrics(Lyrics(true, emptyList())))
        assertFalse(hasLyrics(Lyrics(true, listOf(LyricLine(1_000, " "), LyricLine(2_000, "")))))
    }
}
