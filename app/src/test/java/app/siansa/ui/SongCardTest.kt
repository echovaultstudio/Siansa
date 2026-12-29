package app.siansa.ui

import app.siansa.data.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** A song's card (issue #1771): from its ⋮, in every list. Holding the song ticks it ([SongTicksOnScreenTest]). */
class SongCardTest {
    private fun song(artist: String = "Glass Harbour", album: String = "Low Tide", seconds: Int = 218) =
        Song(id = "s1", title = "Harbour Lights", artist = artist, album = album, durationSec = seconds)

    @Test fun theLineUnderTheNameIsArtistAlbumAndLength() {
        assertEquals("Glass Harbour · Low Tide · 3:38", songCardLine(song()))
        assertEquals("Low Tide · 3:38", songCardLine(song(artist = "")))
        assertEquals("Glass Harbour · Low Tide", songCardLine(song(seconds = 0)))
    }

    @Test fun theDownloadLineSaysWhatATapDoes() {
        assertEquals(SongDownload.NONE, songDownload(chosen = false, done = false, waiting = false))
        assertEquals(SongDownload.CHOSEN, songDownload(chosen = true, done = true, waiting = false))
        // On the phone with its album: removed from there, not from the song's card.
        assertEquals(SongDownload.WITH_ANOTHER, songDownload(chosen = false, done = true, waiting = false))
        assertEquals(SongDownload.WITH_ANOTHER, songDownload(chosen = false, done = false, waiting = true))
    }

    @Test fun aSongRowOpensTheCardFromItsDotsAndAHoldTicksIt() {
        val ui = listOf(File("src/main/java/app/siansa/ui"), File("app/src/main/java/app/siansa/ui")).first { it.isDirectory }
        val code = File(ui, "SongRows.kt").readText()
        val row = code.substring(code.indexOf("fun SongRow("), code.indexOf("internal fun playPauseLabel("))
        assertFalse("A song row has no dropdown menu: its ⋮ opens the card", row.contains("DropdownMenu("))
        assertTrue(
            "Held, a song row buzzes (holdClickable, ui/Hold.kt), then is ticked (issue #2083)",
            row.contains("holdClickable(") && row.contains("onLongClick = tick?.let {") && row.contains("ticks.startSlide(it, tickRow)"),
        )
        assertTrue("The card opens for the row", row.contains("SongCardSheet("))
    }

    /**
     * Go to artist (issue #1786): the artist is looked up in the card's own scope, so the card closes only once it's
     * found (the opener's beforeOpen), never before the lookup, which would cancel it and open nothing.
     */
    @Test fun goToArtistClosesTheCardOnlyOnceTheArtistIsFound() {
        val ui = listOf(File("src/main/java/app/siansa/ui"), File("app/src/main/java/app/siansa/ui")).first { it.isDirectory }
        val code = File(ui, "SongCard.kt").readText()
        val sheet = code.substring(code.indexOf("internal fun SongCardSheet("))
        val artistLine = sheet.lines().first { it.trim().startsWith("artist =") }
        assertFalse("The card isn't closed before the artist is looked up: $artistLine", artistLine.contains("closeThen") || artistLine.contains("go {"))
        val opener = sheet.substring(sheet.indexOf("rememberArtistOpener("), sheet.indexOf("val settings"))
        assertTrue("The card closes as the artist opens", opener.contains("beforeOpen = { onDismiss()"))
        assertTrue("With no artist found, the card closes and says so", opener.contains("onNone = { onDismiss()"))
    }
}
