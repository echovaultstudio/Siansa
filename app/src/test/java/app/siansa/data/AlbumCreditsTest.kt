package app.siansa.data

import android.database.sqlite.SQLiteDatabase
import app.siansa.data.db.SONGS_CREDITING
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Issue #1839: the songs an artist is on are found through who is on which album (`album_credits`), without reading
 * every song in the library: the same songs as by reading them all, on the real database.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class AlbumCreditsTest {
    private val context = RuntimeEnvironment.getApplication()
    private lateinit var library: LibraryRepository

    private val host = Artist("host", "The Host")
    private val various = Artist("va", "Various Artists")
    private val guest = ArtistRef("guest", "ROSALÍA")

    @Before fun open() {
        library = LibraryRepository(context)
    }

    private fun album(id: String, artist: Artist = host, folder: String? = null) =
        Album(id = id, name = "Album $id", artist = artist.name, artistId = artist.id, year = 2020, folderId = folder)

    private fun song(id: String, on: Album?, artist: String, artistId: String? = null, artists: List<ArtistRef> = emptyList()) =
        Song(id = id, title = "Song $id", artist = artist, artistId = artistId, album = on?.name.orEmpty(), albumId = on?.id, durationSec = 200, artists = artists)

    private fun sync(albums: List<Album>, songs: List<Song>, replace: List<String> = emptyList(), removed: List<String> = emptyList()) = runBlocking {
        library.replaceArtists(listOf(host, various))
        library.putAlbumsAndSongs(albums, songs, replace, removed)
        library.showFolders(emptySet())
    }

    private fun on(artist: Artist) = runBlocking { library.songsCredited(artist).map { it.id } }

    /** Who is on which album, as the database has it now. */
    private fun kept(): Set<Pair<String, String>> =
        SQLiteDatabase.openDatabase(context.getDatabasePath(Users.scoped(UserFiles.DATABASE)).path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.rawQuery("SELECT who, albumId FROM album_credits", null).use { c -> buildSet { while (c.moveToNext()) add(c.getString(0) to c.getString(1)) } }
        }

    @Test fun theSameSongsAsByReadingThemAll() {
        val one = album("1")
        val two = album("2", various)
        val songs = listOf(
            song("byId", one, "The Host feat. Someone", "host", listOf(ArtistRef("host", "The Host"), guest)),
            song("onlyInTheList", one, "The Host", "host", listOf(ArtistRef("host", "The Host"), ArtistRef("skrillex", "Skrillex"))),
            song("byName", one, "The Host feat. Rosalía"),
            song("byMain", two, "Rosalia", "guest"),
            song("otherIdSameName", two, "ROSALÍA", "guest-on-another-server"),
            song("wholeName", two, "Chase & Status", "cs"),
            song("inAnotherName", two, "Hannah Grace", "hannah"),
            song("ann", two, "Ann", "ann"),
            song("symbols", two, "100% Pure, a_b", "pure"),
            song("slash", two, "AC/DC", "acdc"),
            song("noAlbum", null, "Someone feat. ROSALÍA"),
            song("theHost", one, "The Host", "host"),
        )
        sync(listOf(one, two), songs)
        val asked = listOf(
            Artist("guest", "ROSALÍA"), Artist("skrillex", "Skrillex"), Artist("cs", "Chase & Status"), Artist("cs2", "Chase & Status"),
            Artist("status", "Status"), Artist("ann", "Ann"), Artist("hannah", "Hannah Grace"), Artist("p", "100% Pure"), Artist("ab", "a_b"),
            Artist("acdc", "AC/DC"), Artist("dc", "DC"), Artist("nobody", "Nobody"), Artist("symbols", "!!!"), Artist("someone", "Someone"),
        )
        for (artist in asked) {
            val all = runBlocking { library.allSongs() }
            assertEquals(artist.name, creditedSongs(all, artist.id, artist.name) { false }.map { it.id }.toSet(), on(artist).toSet())
        }
        assertEquals(setOf("byId", "byName", "byMain", "otherIdSameName", "noAlbum"), on(Artist("guest", "ROSALÍA")).toSet())
        assertEquals(listOf("onlyInTheList"), on(Artist("skrillex", "Skrillex")))
    }

    @Test fun everySongIsntReadForIt() {
        sync(listOf(album("1")), listOf(song("1", album("1"), "The Host", "host")))
        val sql = SONGS_CREDITING.replace(":artistId", "'host'").replace(":who", "'host', 'the host'")
        val plan = SQLiteDatabase.openDatabase(context.getDatabasePath(Users.scoped(UserFiles.DATABASE)).path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.rawQuery("EXPLAIN QUERY PLAN $sql", null).use { c -> buildList { while (c.moveToNext()) add(c.getString(3)) } }
        }
        assertTrue("$plan", plan.any { "index_songs_artistId" in it } && plan.any { "album_credits" in it })
        assertTrue("$plan", plan.none { it.startsWith("SCAN") && "songs" in it })
    }

    @Test fun aChangedAlbumHasOnlyWhoIsOnItNow() {
        val one = album("1")
        sync(listOf(one), listOf(song("a", one, "The Host feat. Someone", "host", listOf(ArtistRef("host", "The Host"), ArtistRef("s", "Someone")))))
        assertEquals(listOf("a"), on(Artist("s", "Someone")))
        sync(listOf(one), listOf(song("a", one, "The Host feat. Another", "host", listOf(ArtistRef("host", "The Host"), ArtistRef("n", "Another")))), replace = listOf("1"))
        assertEquals(emptyList<String>(), on(Artist("s", "Someone")))
        assertEquals(listOf("a"), on(Artist("n", "Another")))
        assertTrue(kept().none { it.first == "s" || it.first == "someone" })
    }

    @Test fun nothingIsKeptOfAlbumsThatAreGone() {
        val one = album("1")
        val two = album("2")
        sync(listOf(one, two), listOf(song("a", one, "The Host feat. Someone"), song("b", two, "The Host feat. Someone")))
        sync(emptyList(), emptyList(), removed = listOf("2"))
        assertEquals(setOf("1"), kept().map { it.second }.toSet())
        runBlocking { library.replaceAllSongs(listOf(song("c", album("3"), "Another"))) }
        assertEquals(setOf("another" to "3"), kept())
    }

    @Test fun anotherUsersMusicComesAndGoesWithIt() {
        val theirs = album("t", Artist("them", "Them"))
        sync(listOf(album("1")), listOf(song("a", album("1"), "The Host feat. Someone")))
        val music = GuestMusic(
            artists = listOf(Artist("them", "Them")), albums = listOf(theirs),
            songs = listOf(song("t1", theirs, "Them feat. Someone")), playlists = emptyList(),
        )
        runBlocking { library.putSource(1, music) }
        assertEquals(setOf("a", "t1"), on(Artist("s", "Someone")).toSet())
        // All your own songs read again: theirs stay.
        runBlocking { library.replaceAllSongs(listOf(song("a", album("1"), "The Host feat. Someone"))) }
        assertEquals(setOf("a", "t1"), on(Artist("s", "Someone")).toSet())
        runBlocking { library.removeSource(1) }
        assertEquals(listOf("a"), on(Artist("s", "Someone")))
        assertEquals(setOf("1"), kept().map { it.second }.toSet())
    }

    @Test fun anArtistWithNoAlbumOfTheirOwnIsKnownByTheSongsTheyAreOn() {
        val one = album("1")
        val hidden = album("2", folder = "2")
        sync(
            listOf(one.copy(folderId = "1"), hidden),
            listOf(
                song("a", one, "The Host feat. Rosalía", "host", listOf(ArtistRef("host", "The Host"), guest)),
                song("b", one, "Maggie Rogers", "maggie"),
                song("c", one, "One & Two", "joined"),
                song("d", hidden, "Unseen", "unseen"),
            ),
        )
        runBlocking {
            library.putFolderNames(listOf(MusicFolder("1", "One"), MusicFolder("2", "Two")))
            library.showFolders(setOf("1"))
            assertEquals(Artist("guest", "ROSALÍA"), library.creditedArtist("guest"))
            assertEquals(Artist("maggie", "Maggie Rogers"), library.creditedArtist("maggie"))
            assertNull("A text of two names isn't one artist's name", library.creditedArtist("joined"))
            assertNull("On nothing that's shown", library.creditedArtist("unseen"))
            assertNull(library.creditedArtist("nobody"))
        }
    }
}
