package app.siansa.data

import android.app.Application
import app.siansa.data.db.SONGS_WITH
import app.siansa.data.db.VISIBLE_ARTIST
import app.siansa.data.db.WITH_GENRE
import app.siansa.offline.OfflineShelf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Search, the genres, the artists and the list of every song: what they find, and that none of them reads the whole library for it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class QuickListsTest {
    private val context = RuntimeEnvironment.getApplication()
    private lateinit var library: LibraryRepository

    @Before fun open() {
        library = LibraryRepository(context)
    }

    private fun song(id: String, title: String, artist: String = "Someone", album: String = "One", on: String? = "1", genre: String? = null, credits: List<ArtistRef> = emptyList(), artistId: String? = null) =
        Song(id, title, artist, artistId, album, on, genre = genre, artists = credits)

    private fun sync(vararg songs: Song, albums: List<Album> = listOf(Album("1", "One", "Host", "host")), artists: List<Artist> = emptyList()) = runBlocking {
        library.replaceArtists(artists)
        library.putAlbumsAndSongs(albums, songs.toList(), albums.map { it.id }, emptyList())
        library.putFolderNames(listOf(MusicFolder("on", "On"), MusicFolder("off", "Off")))
        library.showFolders(emptySet())
    }

    private fun titles(query: String) = runBlocking { library.search(query).songs.map { it.title } }
    private fun artists(query: String) = runBlocking { library.search(query).artists.map { it.name } }

    @Test fun aSongIsFoundByAnyOfItsNames() {
        sync(
            song("a", "I'm Yours", "Jason Mraz", "We Sing"), song("b", "Déjà Vu", "Beyoncé"),
            song("c", "Alive", "Mollie Collins", credits = listOf(ArtistRef("m", "Mollie Collins"), ArtistRef("w", "Whiney"))),
        )
        assertEquals(listOf("I'm Yours"), titles("im yours"))
        assertEquals(listOf("I'm Yours"), titles("mraz sing yours"))
        assertEquals(listOf("Déjà Vu"), titles("deja beyonce"))
        assertEquals("By someone only credited on it", listOf("Alive"), titles("whiney"))
        assertEquals("Not by the end of one name and the start of the next", emptyList<String>(), titles("yoursjason"))
        assertEquals(emptyList<String>(), titles("nothing"))
        assertEquals("What was read is the whole song", listOf("w"), runBlocking { library.search("alive").songs.single().artists.drop(1).map { it.id } })
    }

    @Test fun theSongCalledWhatWasTypedIsFoundAmongThousands() {
        val many = (1..3_500).map { song("n$it", "Again $it", "Xs Artist") }.toTypedArray()
        sync(*many, song("x", "X"), song("copy", "X"), song("xs", "Xs and Os"))
        assertEquals("Once, before those with an x somewhere", listOf("X", "Xs and Os"), titles("x").take(2))
        assertEquals(100, titles("x").size)
        // Among thousands that start with it too, which come before it in the index.
        sync(*(1..3_500).map { song("n$it", "Again $it") }.toTypedArray(), song("a", "A"), song("a7", "A 7"))
        assertEquals("A", titles("a").first())
        assertEquals("A 7", titles("a 7").first())
        assertEquals("A 7", titles("a7").first())
    }

    @Test fun artistsOnlyCreditedOnSongsAreFoundToo() {
        sync(
            song("a", "Alive", "Mollie Collins feat. Whiney", credits = listOf(ArtistRef("host", "Mollie Collins"), ArtistRef("w", "Whiney")), artistId = "host"),
            song("b", "Whiney Song", "Another", artistId = "another"), song("c", "Loose", "Whinter", on = null, artistId = "l"),
            albums = listOf(Album("1", "One", "Mollie Collins", "host")), artists = listOf(Artist("host", "Mollie Collins", 1)),
        )
        assertEquals("A guest and a song's own artist, not the artist of a song called that", listOf("Whiney", "Whinter"), artists("whin").sorted())
        assertEquals("Once, as the library's", listOf("Mollie Collins"), artists("mollie"))
    }

    @Test fun onlyWhatIsShownIsFound() = runBlocking {
        sync(
            song("a", "Same", genre = "Jazz", artistId = "host"), song("b", "Same", album = "Two", on = "2", genre = "Rock", artistId = "off"),
            albums = listOf(Album("1", "One", "Host", "host", folderId = "on"), Album("2", "Two", "Off", "off", folderId = "off")),
            artists = listOf(Artist("host", "Host", 1), Artist("off", "Off", 1)),
        )
        assertEquals(2, titles("same").size)
        library.showFolders(setOf("on"))
        assertEquals(listOf("a"), library.search("same").songs.map { it.id })
        assertEquals(listOf("a"), library.songRows().map { it.id })
        assertEquals(listOf(Genre("Jazz", 1)), library.genres())
        assertEquals(listOf("Host"), library.artists().map { it.name })
        assertEquals(emptyList<Song>(), library.songsOfGenre("rock", 10))
        library.showFolders(emptySet())
        library.downloadedOnly = { OfflineShelf(songs = setOf("b"), albums = setOf("2"), artists = setOf("off"), playlists = emptySet()) }
        assertEquals("Only downloaded music", listOf("b"), library.search("same").songs.map { it.id })
        assertEquals(listOf("b"), library.songRows().map { it.id })
        // What's chosen for download, or kept for later, is read whole all the same.
        assertEquals(setOf("a", "b"), library.whole { library.keepSyncedSongs(listOf(song("a", "Same"), song("b", "Same")), "Test") }.map { it.id }.toSet())
        assertEquals(listOf("a"), library.whole { library.songsOf(library.album("1")!!) }.map { it.id })
        assertEquals("And only the downloaded ones again after", emptyList<Song>(), library.songsOf(library.album("1")!!))
    }

    @Test fun anArtistWithNoAlbumOfTheirOwnShowsWithTheirSongs() = runBlocking {
        sync(
            song("a", "One", artistId = "guest"), song("loose", "Two", on = null, artistId = "loose"),
            artists = listOf(Artist("host", "Host", 1), Artist("guest", "Guest"), Artist("loose", "Loose"), Artist("nothing", "Nothing")),
        )
        assertEquals(listOf("Guest", "Host", "Loose"), library.artists().map { it.name })
        library.refreshStatus()
        library.putMeta(LibraryRepository.META_SYNCED_AT, "1")
        library.refreshStatus()
        assertEquals(LibraryStatus(1, 3, 1, 2), library.status.value)
    }

    @Test fun aGenreSpelledInTwoWaysIsOne() = runBlocking {
        sync(song("a", "A", genre = "hip-hop"), song("b", "B", genre = "Hip-Hop"), song("c", "C", genre = "Hip-Hop"), song("d", "D", genre = "Jazz"), song("e", "E", genre = ""), song("f", "F"))
        assertEquals("As most of its songs spell it", listOf(Genre("Hip-Hop", 3), Genre("Jazz", 1)), library.genres())
        assertEquals(listOf(Genre("Hip-Hop", 3)), library.genres(1))
        assertEquals(setOf("a", "b", "c"), library.songsOfGenre("HIP-HOP", 10).map { it.id }.toSet())
        assertEquals(2, library.songsOfGenre("hip-hop", 2).size)
        assertEquals(6, library.randomSongs(10).size)
    }

    @Test fun everySongIsListedOnceHoweverManyThereAre() = runBlocking {
        val many = (1..9_000).map { song("n$it", "Song $it", on = if (it % 9 == 0) null else "1") }
        sync(*many.toTypedArray())
        assertEquals(many.map { it.id }.toSet(), library.songRows().map { it.id }.toSet())
        assertEquals(9_000, library.songRows().size)
        assertEquals(many.map { it.id }.toSet(), library.allSongs().map { it.id }.toSet())
        assertEquals(9_000, library.songsForRules(artists = false).size)
        assertEquals(9_000, library.songCount())
    }

    /** SQLite says how it finds them: from an index that has all of the answer, never by reading the songs themselves. */
    @Test fun noneOfThemReadsEverySong() {
        sync(song("a", "One", genre = "Jazz"))
        fun plan(sql: String) = libraryPlan(context, sql.replace(":title", "'one'").replace(":term", "'one'").replace(":limit", "10")).filter { "songs" in it }
        val search = plan(SONGS_WITH)
        assertTrue("$search", search.size == 3 && search.all { "COVERING INDEX index_songs_searchKey_albumId" in it })
        val genres = plan("SELECT genre, COUNT(*) $WITH_GENRE GROUP BY genre")
        assertTrue("$genres", genres.isNotEmpty() && genres.all { "COVERING INDEX index_songs_genre_albumId" in it })
        val artists = plan("SELECT * FROM artists WHERE $VISIBLE_ARTIST")
        assertTrue("$artists", artists.isNotEmpty() && artists.none { it.startsWith("SCAN") })
    }
}
