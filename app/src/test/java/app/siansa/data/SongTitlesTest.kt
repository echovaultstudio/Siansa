package app.siansa.data

import app.siansa.data.db.FOUND_VISIBLE_SONG
import app.siansa.data.db.SONGS_TITLED
import app.siansa.mix.SongIndex
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Plays are matched to the library through what each song is found by (`song_titles`), without reading every song: the
 * same song as an index of the whole library says, on the real database.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class SongTitlesTest {
    private val context = RuntimeEnvironment.getApplication()
    private lateinit var library: LibraryRepository

    @Before fun open() {
        library = LibraryRepository(context)
    }

    private fun album(id: String, folder: String? = null) = Album(id = id, name = "Album $id", artist = "Host", artistId = "host", folderId = folder)

    private fun song(id: String, title: String, artist: String = "Host", on: String = "1") =
        Song(id = id, title = title, artist = artist, album = "Album $on", albumId = on, durationSec = 200)

    private fun sync(albums: List<Album>, songs: List<Song>, replace: List<String> = emptyList(), removed: List<String> = emptyList()) = runBlocking {
        library.putAlbumsAndSongs(albums, songs, replace, removed)
        library.showFolders(emptySet())
    }

    private fun titles(vararg wanted: String) = runBlocking { library.songsTitled(wanted.toList()).map { it.id } }
    private fun heard(vararg wanted: String) = runBlocking { library.listeningTitled(wanted.toList()).map { it.id } }
    private fun kept() = libraryRows(context, "SELECT title, songId FROM song_titles").map { it[0] to it[1] }.toSet()

    /** Titles that are the same, nearly the same, or only look it, and the plays that name them. */
    private val names = listOf(
        "I'm Looking Through You - Remastered 2009", "Im Looking Through You", "Don't Stop Me Now", "Dont Stop Me Now (Live)", "Wonderwall",
        "Wonderwall (Live at Knebworth)", "Wonderwall [Radio Edit]", "Song (Interlude)", "Song - Part 2", "Song feat. Someone", "Song", "Song 2",
        "Déjà Vu (feat. Jay-Z)", "Deja Vu", "(Untitled)", "!!!", "", "…", "She Loves You (Mono)", "She Loves You – Stereo Version", "Hey Jude",
        "Song (Live) [Remastered]", "The Song", "100% Pure", "100 Pure", "Intro", "ROSALÍA", "rosalia",
    )

    @Test fun theSameSongAsAnIndexOfTheWholeLibrarySays() {
        val artists = listOf("Host", "The Beatles", "Beatles", "Beyoncé feat. Jay-Z", "alt-J", "")
        val songs = names.flatMapIndexed { i, title -> artists.mapIndexed { j, artist -> song("s$i-$j", title, artist, on = "${j % 3}") } }.shuffled(java.util.Random(4))
        sync(listOf(album("0"), album("1"), album("2")), songs)
        val whole = runBlocking { library.allSongs() }.map { SongIndex.Entry(it.id, it.title, it.artist) }
        val order = libraryRows(context, "SELECT id FROM songs ORDER BY rowid").mapIndexed { i, r -> r[0] to i }.toMap()
        val everything = whole.sortedBy { order[it.id] }
        for (versions in listOf(false, true)) {
            val full = SongIndex(everything, versions)
            val asked = names + names.map { it.uppercase() } + names.map { it.replace(" ", "") } + listOf("Another Song", "Wonder wall", "Song (Remix)")
            // All at once, as a report asks, and one at a time.
            val found = runBlocking { if (versions) library.listeningTitled(asked) else library.songsTitled(asked) }
            val together = SongIndex.of(found, versions)
            for (title in asked) for (artist in artists + listOf("Nobody", "ALT J", "beyonce")) {
                val want = full.find(artist, title)
                assertEquals("\"$title\" by \"$artist\", versions $versions", want, together.find(artist, title))
                val alone = runBlocking { if (versions) library.listeningTitled(listOf(title)) else library.songsTitled(listOf(title)) }
                assertEquals("\"$title\" by \"$artist\" alone, versions $versions", want, SongIndex.of(alone, versions).find(artist, title))
            }
        }
    }

    @Test fun everySongIsntReadForIt() {
        sync(listOf(album("1")), names.mapIndexed { i, t -> song("$i", t) })
        for (who in listOf(FOUND_VISIBLE_SONG, " AND +id NOT IN (SELECT id FROM sources)")) {
            val plan = libraryPlan(context, (SONGS_TITLED + who).replace(":titles", "'song', 'wonderwall'"))
            assertTrue("$plan", plan.any { "song_titles" in it } && plan.any { it.startsWith("SEARCH songs") })
            assertTrue("$plan", plan.none { it.startsWith("SCAN") && "songs" in it })
        }
    }

    @Test fun aChangedAlbumIsFoundByItsTitlesNow() {
        sync(listOf(album("1"), album("2")), listOf(song("a", "Old Name"), song("b", "Other", on = "2")))
        assertEquals(listOf("a"), titles("old name"))
        sync(listOf(album("1")), listOf(song("a", "New Name")), replace = listOf("1"))
        assertEquals(emptyList<String>(), titles("old name"))
        assertEquals(listOf("a"), titles("New Name"))
        assertEquals(setOf("newname" to "a", "other" to "b"), kept())
        sync(emptyList(), emptyList(), removed = listOf("2"))
        assertEquals(setOf("newname" to "a"), kept())
        runBlocking { library.replaceAllSongs(listOf(song("c", "Third (Live)", on = "3"))) }
        assertEquals(setOf("thirdlive" to "c", "third" to "c"), kept())
    }

    @Test fun onlyWhatIsShownButYourOwnHistoryAlways() {
        sync(listOf(album("1", "main"), album("2", "kids")), listOf(song("mine", "Same"), song("kids", "Same", on = "2")))
        runBlocking {
            library.putFolderNames(listOf(app.siansa.data.MusicFolder("main", "Main"), app.siansa.data.MusicFolder("kids", "Kids")))
            library.putSource(7, GuestMusic(artists = emptyList(), albums = listOf(album("9")), songs = listOf(song("theirs", "Same", on = "9")), playlists = emptyList()))
            library.showFolders(setOf("main"))
        }
        assertEquals("Not from a library that's off", setOf("mine", "theirs"), titles("same").toSet())
        runBlocking { library.setOwnHidden(true, setOf("main")) }
        assertEquals(listOf("theirs"), titles("same"))
        assertEquals("Your history is yours, hidden or not", setOf("mine", "kids"), heard("same").toSet())
        runBlocking { library.removeSource(7) }
        assertTrue("Gone with their music", kept().none { it.second == "theirs" })
    }

    @Test fun albumsByName() {
        sync(listOf(album("1").copy(name = "Déjà Vu"), album("2").copy(name = "Low Tide")), emptyList())
        assertEquals(listOf("1"), runBlocking { library.albumsNamed(listOf("deja vu", "Nothing", "!!!")) }.map { it.id })
        assertEquals(emptyList<Album>(), runBlocking { library.albumsNamed(emptyList()) })
    }
}
