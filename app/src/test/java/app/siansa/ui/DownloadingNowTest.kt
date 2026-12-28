package app.siansa.ui

import app.siansa.data.Book
import app.siansa.data.Song
import app.siansa.offline.BookDownloadState
import app.siansa.offline.BookFetch
import app.siansa.offline.Downloads
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** What the Downloading now page says of each download. */
class DownloadingNowTest {
    @Before fun english() = Locale.setDefault(Locale.ENGLISH)

    private val mb = 1L shl 20
    private val book = Book(id = "b", title = "Chaos", authors = listOf("Ada Quill"))

    @Test fun booksThenSongsEachWithItsSpeed() {
        val songs = listOf(Downloads.ComingSong(Song(id = "s", title = "Tide", artist = "Salt"), 10 * mb, 40 * mb))
        val rows = comingRows(songs, BookDownloadState(fetching = mapOf("b" to BookFetch(0, 1, 120 * mb, 480 * mb, book)))) { if (it == "book:b") 5 * mb else null }
        assertEquals(listOf("Chaos", "Tide"), rows.map { it.title })
        assertEquals(listOf(0.25f, 0.25f), rows.map { it.part })
        assertEquals("5.0 MB/s · 120 MB of 480 MB · Ada Quill", comingLine(rows[0]))
        assertEquals("just begun: no speed yet", "10 MB of 40 MB · Salt", comingLine(rows[1]))
    }

    /** An Opus conversion's size isn't known before it's done. */
    @Test fun aSongOfUnknownSizeShowsWhatIsHere() {
        val row = comingRows(listOf(Downloads.ComingSong(Song(id = "s", title = "Tide", artist = "Salt"), 3 * mb, 0)), BookDownloadState()) { 900L * 1024 }.single()
        assertNull(row.part)
        assertEquals("900 KB/s · 3 MB · Salt", comingLine(row))
    }

    @Test fun theTotalNamesSongsAndBooks() {
        assertEquals("25 songs · 782 MB", downloadTotal(25, 782 * mb, 0, 0, 0))
        assertEquals("25 songs · 782 MB of 5.0 GB · 3 books · 1.9 GB", downloadTotal(25, 782 * mb, 5120, 3, 1927 * mb))
        assertEquals("only audiobooks", "2 books · 1.9 GB", downloadTotal(0, 0, 5120, 2, 1927 * mb))
        assertEquals("nothing yet", "0 songs · 0 KB", downloadTotal(0, 0, 0, 0, 0))
        assertEquals("1 book and 2 songs", countWords(1, 2))
        assertNull(countWords(0, 0))
    }
}
