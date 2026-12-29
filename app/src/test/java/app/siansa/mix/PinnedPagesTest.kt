package app.siansa.mix

import kotlinx.serialization.builtins.ListSerializer
import app.siansa.ui.latestMixId
import app.siansa.offline.KeptBook
import app.siansa.data.Book
import app.siansa.data.AppJson
import java.io.File
import android.app.Application
import android.os.Looper
import app.siansa.AppGraph
import app.siansa.data.Album
import app.siansa.data.Artist
import app.siansa.data.HomeLook
import app.siansa.data.LibraryRepository
import app.siansa.data.Mix
import app.siansa.data.Song
import app.siansa.ui.cardItself
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A page pinned to Home as a card of its own: which pages can be, what their cards hold, and where they go. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PinnedPagesTest {
    private val graph = AppGraph(RuntimeEnvironment.getApplication())

    @After fun close() = graph.history.close()

    private fun library() = runBlocking {
        val songs = (1..3).map { Song(id = "s$it", title = "Song $it", artist = "Northlane", artistId = "a", album = "Alien", albumId = "al", track = it, durationSec = 200, starred = it == 2) }
        graph.library.replaceArtists(listOf(Artist("a", "Northlane")))
        graph.library.putAlbumsAndSongs(listOf(Album("al", "Alien", artist = "Northlane", artistId = "a", coverArt = "al-cover")), songs, emptyList(), emptyList())
        graph.library.showFolders(emptySet())
        graph.library.putMeta(LibraryRepository.META_SYNCED_AT, "1")
        graph.library.refreshStatus()
    }

    private fun content(route: String) = runBlocking { graph.pinnedCards.content(PinnedCard.ofPage(route, "Pinned", null)!!) }

    @Test fun thePagesThatCanBeACard() {
        val pages = mapOf(
            "playlist/12" to PinnedPage.PLAYLIST, "album/al?song=3" to PinnedPage.ALBUM, "artist/a" to PinnedPage.ARTIST,
            "latest/beats-rediscover" to PinnedPage.MIX, "mix/m1" to PinnedPage.MIX, "radio/genre/Drum%20%26%20Bass" to PinnedPage.RADIO,
            "blend/p1" to PinnedPage.RADIO, "book/b" to PinnedPage.BOOK, "liked" to PinnedPage.LIKED,
            "favourite-albums" to PinnedPage.FAVOURITE_ALBUMS, "favourite-artists" to PinnedPage.FAVOURITE_ARTISTS,
        )
        assertEquals(pages, pages.mapValues { (route, _) -> PinnedPage.of(route) })
        for (route in listOf("pinned/c1", "radio/other/x", "similar/songs/1", "artist/a/appears-on", "playlist/", "downloads")) {
            assertNull(route, PinnedPage.of(route))
            assertNull(route, PinnedCard.ofPage(route, "No", null))
        }
        assertEquals("local:1 2+3", PinnedPage.idOf("playlist/local%3A1%202+3"))
        assertEquals("100%", PinnedPage.idOf("playlist/100%"))
    }

    @Test fun aDownloadedBooksCardNeedsNoServer() {
        val kept = File(RuntimeEnvironment.getApplication().filesDir, "books/b1").apply { mkdirs() }
        File(kept, "book.json").writeText(AppJson.encodeToString(KeptBook.serializer(), KeptBook(Book("b1", "Dune"))))
        File(kept, "done").writeText("")
        val started = AppGraph(RuntimeEnvironment.getApplication())
        val card = PinnedCard.ofPage("book/b1", "Pinned", null)!!
        assertEquals(listOf("Dune"), runBlocking { started.pinnedCards.content(card) }.books.map { it.title })
        started.history.close()
    }

    /** Its days are over, but with Siansa Beats away it's the newest there is: opening it mustn't throw it away. */
    @Test fun openingTheLastKeptMixKeepsIt() {
        val old = Mix("m1", "beats-side-1", "2020-01-01", "Old", "", "", emptyList(), 1L, aiNamed = false)
        File(RuntimeEnvironment.getApplication().filesDir, "mixes.json").writeText(AppJson.encodeToString(ListSerializer(Mix.serializer()), listOf(old)))
        runBlocking {
            assertEquals("m1", latestMixId(graph, "beats-side-1"))
            assertEquals(old, graph.mixes.get("m1"))
        }
    }

    @Test fun aPageComesInTheLookThatSuitsIt() {
        assertEquals(HomeLook.BANNER, PinnedCard.ofPage("playlist/1", "Gym", null)!!.homeLook)
        assertEquals(HomeLook.BANNER, PinnedCard.ofPage("book/1", "Dune", null)!!.homeLook)
        val artist = PinnedCard.ofPage("artist/a", "Northlane", null)!!
        assertEquals(HomeLook.TILES, artist.homeLook)
        assertTrue(artist.showsAlbums)
        assertEquals("Artist", artist.detail)
        assertNull("It needs no rules", pinnedCardProblem(artist, audioMuseReady = false))
        assertNull(pinnedCardProblem(PinnedCard.ofPage("book/1", "Dune", null)!!, audioMuseReady = false, booksReady = false))
        val json = Json { ignoreUnknownKeys = true }
        assertEquals(artist, json.decodeFromString(PinnedCard.serializer(), json.encodeToString(PinnedCard.serializer(), artist)))
        assertFalse("Pinned, not set up in the editor", CardSource.PAGE in CardSource.OFFERED)
    }

    @Test fun aCardHoldsWhatsOnItsPage() {
        library()
        val album = content("album/al")
        assertEquals(listOf("s1", "s2", "s3"), album.songs.map { it.id })
        assertEquals("al-cover" to "Northlane", album.cover to album.by)
        val artist = content("artist/a")
        assertEquals(listOf("al"), artist.albums.map { it.id })
        assertEquals(3, artist.songs.size)
        assertEquals(listOf("s2"), content("liked").songs.map { it.id })
        runBlocking { graph.mixes.save(Mix("m1", "beats-old", "2026-12-27", "Old", "", "", album.songs, 1L, aiNamed = false)) }
        assertEquals("m1", content("mix/m1").mix?.id)
        assertThrows(MixException::class.java) { content("mix/gone") }
        assertTrue("No hearts yet", content("favourite-albums").isEmpty && content("favourite-artists").isEmpty)
    }

    /** The liked songs aren't kept for the day, as a card's by rules are. */
    @Test fun aChangedPageShowsAtOnce() {
        library()
        val card = PinnedCard.ofPage("liked", "Liked songs", null)!!
        fun ids() = runBlocking { graph.pinnedCards.content(card).songs.map { it.id }.toSet() }
        assertEquals(setOf("s2"), ids())
        runBlocking { graph.library.setStarred("s3", true) }
        assertEquals(setOf("s2", "s3"), ids())
    }

    /** Adds [card] from another thread, as the app does, with the main thread (this one) free for the settings. */
    private fun addFirst(card: PinnedCard) {
        val adding = CoroutineScope(Dispatchers.IO).launch { graph.pinnedCards.addFirst(card) }
        val until = System.currentTimeMillis() + 10_000
        while (!adding.isCompleted && System.currentTimeMillis() < until) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        assertTrue("Added", adding.isCompleted)
    }

    @Test fun pinnedItIsFirstOnHomeAndTakenOffItIsGone() {
        val other = PinnedCard.new("Mine")
        addFirst(other)
        val card = PinnedCard.ofPage("playlist/1", "Gym", null)!!
        addFirst(card)
        val shown = runBlocking { graph.pinnedCards.all() }
        assertTrue(shown.any { it.holdsPage("playlist/1") })
        assertEquals(listOf("card:${card.id}", "card:${other.id}"), graph.settings.current.homeRows.split(',').filter { it.startsWith("card:") })
        runBlocking { graph.pinnedCards.removePage("playlist/1") }
        assertEquals(listOf(other.id), runBlocking { graph.pinnedCards.all() }.map { it.id })
    }

    @Test fun aHeroIsThePageItself() {
        val songs = listOf(Song("s1", "One"), Song("s2", "Two"))
        fun hero(route: String, content: CardContent) = cardItself(PinnedCard.ofPage(route, "Name", "pinned-cover")!!, content, "first") {}
        val album = hero("album/1", CardContent(songs, emptyList(), cover = "album-cover", by = "Northlane"))
        assertEquals("2 songs · Northlane" to "album-cover", album.subtitle to album.coverArt)
        assertEquals("As it was pinned, when the page has none", "pinned-cover", hero("playlist/1", CardContent(songs, emptyList())).coverArt)
        assertNull("A radio is its colours", hero("radio/genre/Jazz", CardContent(songs, emptyList())).coverArt)
        val artist = hero("artist/1", CardContent(songs, listOf(Album("al", "One"))))
        assertEquals("1 album" to true, artist.subtitle to artist.round)
        // A card by rules is as it was.
        val rules = cardItself(PinnedCard("c", "Rock", genre = "Rock"), CardContent(songs, emptyList()), "first") {}
        assertTrue(rules.subtitle, rules.subtitle.startsWith("2 songs · "))
        assertEquals("first", rules.coverArt)
    }
}
