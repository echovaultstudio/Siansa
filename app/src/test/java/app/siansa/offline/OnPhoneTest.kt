package app.siansa.offline

import app.siansa.data.Album
import app.siansa.data.Artist
import app.siansa.data.Book
import app.siansa.data.Mix
import app.siansa.data.Song
import app.siansa.mix.CardArtist
import app.siansa.mix.CardContent
import app.siansa.mix.CardGenre
import app.siansa.mix.RangeData
import app.siansa.mix.TimeCard
import app.siansa.mix.TimeCardList
import app.siansa.net.BeatsMixes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Only downloaded music: what's left of mixes, Your listening, On this day, cards and books. */
class OnPhoneTest {
    private val shelf: OfflineShelf? = OfflineShelf(songs = setOf("a", "c"), albums = setOf("al"), artists = setOf("ar"))
    private val off: OfflineShelf? = null
    private fun songs(vararg ids: String) = ids.map { Song(id = it, title = it) }
    private fun mix(vararg ids: String) = Mix("m", "repeat", "2026-12-28", "On repeat", "", "", songs(*ids), 0, false)
    private fun list(vararg ids: String) =
        TimeCardList("year", "A year ago", "TAG", "line", ids.toList(), plays = ids.indices.map { it + 1 }, year = 2025, artists = listOf(CardArtist("Here", 3, "ar"), CardArtist("Not here", 2, "x")))

    @Test fun aMixHasItsDownloadedSongs() {
        assertEquals(listOf("a", "c"), shelf.keep(mix("a", "b", "c"))?.songs?.map { it.id })
        assertNull("None of it is on the phone", shelf.keep(mix("b")))
        val whole = mix("a", "c")
        assertSame("All of it is", whole, shelf.keep(whole))
    }

    @Test fun switchedOffAllOfItShows() {
        val mix = mix("b")
        val card = TimeCard("2026-12-28", listOf(list("b")))
        assertSame(mix, off.keep(mix))
        assertSame(card, off.keep(card))
        assertEquals(1, off.keep(songs("b")).size)
    }

    @Test fun siansaBeatsMixesWithNothingHereGo() {
        fun beats(id: String, vararg songs: String) = BeatsMixes.BeatsMix(id, id, "", false, emptyList(), emptyList(), null, songs.toList(), 0)
        val made = BeatsMixes.Shelves("night", "", "", "", null, listOf(
            BeatsMixes.Shelf("now", "For now", "", listOf(beats("now-1", "a", "b"), beats("now-2", "b"))),
            BeatsMixes.Shelf("daily", "Made for you", "", listOf(beats("daily-1", "b"))),
        ), 0)
        val left = shelf.keep(made)
        assertEquals(listOf("now"), left.shelves.map { it.key })
        assertEquals(listOf("now-1" to listOf("a")), left.shelves.single().mixes.map { it.id to it.songIds })
    }

    @Test fun lookBacksKeepEachSongsPlays() {
        val left = shelf.keep(list("a", "b", "c"))!!
        assertEquals(listOf("a", "c"), left.songIds)
        assertEquals(listOf(1, 3), left.plays)
        assertEquals(listOf("Here"), left.artists.map { it.name })
        val genres = listOf(CardGenre("Metal", 100))
        val card = shelf.keep(TimeCard("d", listOf(list("a"), list("b")), ranges = listOf(RangeData("week", list("b"), listOf(CardArtist("Not here", 2, "x")), genres))))
        assertEquals("The list with nothing here goes", 1, card.lists.size)
        assertTrue("A week with nothing here is empty", card.ranges.single().empty)
        assertTrue(shelf.keep(TimeCard("d", listOf(list("b")))).empty)
    }

    @Test fun aCardOfYoursHasWhatIsHere() {
        val content = CardContent(
            songs("a", "b"), listOf(Album("al", "Here", "", null), Album("no", "Not", "", null)), books = listOf(Book("b1", "One"), Book("b2", "Two")),
            episodes = listOf(Book("p", "Podcast") to app.siansa.net.Episode("e", "p", "Episode", description = null, publishedAt = 0, durationSec = 60, season = null, number = null)), artists = listOf(Artist("ar", "Here"), Artist("x", "Not")), mix = mix("b"),
        ).onPhone(OnlyDownloaded(shelf!!)) { it == "b2" }
        assertEquals(listOf("a"), content.songs.map { it.id })
        assertEquals(listOf("al"), content.albums.map { it.id })
        assertEquals(listOf("b2"), content.books.map { it.id })
        assertEquals(listOf("ar"), content.artists.map { it.id })
        assertTrue(content.episodes.isEmpty())
        assertNull(content.mix)
        assertEquals("kept with all its songs", listOf("b"), content.wholeMix?.songs?.map { it.id })
    }

    @Test fun downloadedBooksByNameWithoutTheServer() {
        fun kept(id: String, book: Book?) = DownloadedBook(id, book, emptyList(), 0, 0)
        val books = listOf(kept("1", Book("1", "Empire of the Summer Moon", authors = listOf("S. C. Gwynne"))), kept("2", Book("2", "A Show", podcast = true)), kept("3", null))
        assertEquals(listOf("1", "2"), books.shownBooks().map { it.id })
        assertEquals(listOf("1"), books.shownBooks(podcasts = false).map { it.id })
        assertEquals(listOf("1"), books.shownBooks(query = "gwynne moon").map { it.id })
        assertEquals(emptyList<String>(), books.shownBooks(query = "dune").map { it.id })
    }
}
