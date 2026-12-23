package app.siansa.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Issue #1839: an artist's songs are those on the releases their page shows, each once. Run on the real database. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ReleaseSongsTest {
    private val jac = Artist(id = "jac", name = "Jac Ross")
    private lateinit var library: LibraryRepository

    @Before fun open() {
        library = LibraryRepository(RuntimeEnvironment.getApplication())
    }

    private fun album(id: String, name: String, year: Int, artist: Artist = jac, folder: String? = null) =
        Album(id = id, name = name, artist = artist.name, artistId = artist.id, year = year, folderId = folder)

    private fun song(id: String, title: String, on: Album, track: Int, by: Artist = jac, disc: Int? = null) =
        Song(id = id, title = title, artist = by.name, artistId = by.id, album = on.name, albumId = on.id, track = track, disc = disc, durationSec = 200)

    private fun sync(albums: List<Album>, songs: List<Song>) = runBlocking {
        library.replaceArtists(listOf(jac))
        library.putAlbumsAndSongs(albums, songs, emptyList(), emptyList())
        library.showFolders(emptySet())
    }

    private fun counted() = runBlocking { library.releaseSongsOf(jac).map { it.id } }

    @Test fun aSongWithAGuestNamedFirstCounts() {
        val always = album("always", "Always", 2022)
        sync(listOf(always), listOf(song("1", "Always", always, 1, by = Artist("kee", "John P. Kee & Jac Ross")), song("2", "Always (Live)", always, 2)))
        assertEquals(listOf("1", "2"), counted())
    }

    @Test fun twoSongsWithOneTitleOnAReleaseBothCount() {
        val single = album("s", "It's OK to Be Black", 2019)
        sync(listOf(single), listOf(song("1", "It's OK to Be Black", single, 1), song("2", "It's OK to Be Black", single, 2), song("3", "It's OK to Be Black", single, 1, disc = 2)))
        assertEquals(listOf("1", "2", "3"), counted())
    }

    @Test fun aReleaseInTwoLibrariesCountsOnceAndStaysTwoReleases() {
        val flac = album("flac", "Live (At The Wireless, 2022)", 2022, folder = "1")
        val atmos = album("atmos", "Live at the Wireless - 2022", 2022, folder = "2")
        sync(listOf(flac, atmos), listOf(song("f1", "Clarity", flac, 1), song("f2", "Plenty", flac, 2), song("a1", "Clarity", atmos, 1), song("a2", "Plenty", atmos, 2)))
        assertEquals(2, runBlocking { library.albumsOf(jac) }.size)
        assertEquals(2, counted().size)
        assertEquals("All from one copy", 1, counted().map { it.first() }.distinct().size)
    }

    @Test fun aCopyInTheSameLibraryCountsOnceAndMissesNothing() {
        val one = album("one", "Obsidian", 2022).copy(songCount = 2)
        val other = album("other", "Obsidian", 2022).copy(songCount = 1)
        sync(listOf(one, other), listOf(song("1", "Clarity", one, 1), song("2", "Clarity", other, 1), song("3", "Xen", other, 3)))
        assertEquals(1, runBlocking { library.albumsOf(jac) }.size)
        assertEquals(2, counted().size)
    }

    @Test fun aSongOnAnotherArtistsAlbumDoesntCountButStaysDownloaded() {
        val own = album("own", "Own", 2022)
        val compilation = album("va", "Like a Version", 2021, artist = Artist("va", "Various Artists"))
        sync(listOf(own, compilation), listOf(song("1", "Mine", own, 1), song("2", "Get Free", compilation, 20)))
        assertEquals(listOf("1"), counted())
        assertEquals(listOf("1", "2"), runBlocking { library.songsToKeepOf(jac) }.map { it.id })
    }

    @Test fun aSongOnNoAlbumIsNotLost() {
        val own = album("own", "Own", 2022)
        sync(listOf(own), listOf(song("1", "Mine", own, 1), Song(id = "2", title = "Loose", artist = jac.name, artistId = jac.id)))
        assertEquals(listOf("1", "2"), counted())
        assertEquals(listOf("1", "2"), runBlocking { library.songsToKeepOf(jac) }.map { it.id })
    }

    @Test fun withNoReleasesOfTheirOwnItsTheSongsByTheirName() {
        val compilation = album("va", "Like a Version", 2021, artist = Artist("va", "Various Artists"))
        sync(listOf(compilation), listOf(song("2", "Get Free", compilation, 20)))
        assertEquals(listOf("2"), counted())
    }

    @Test fun theReleasesPlayInThePagesOrderEachByDiscAndTrack() {
        val old = album("old", "Old", 2018)
        val new = album("new", "New", 2024)
        sync(listOf(old, new), listOf(song("o2", "B", old, 2), song("n3", "C", new, 1, disc = 2), song("n1", "Z", new, 1), song("o1", "A", old, 1), song("n2", "Y", new, 2)))
        assertEquals(listOf("n1", "n2", "n3", "o1", "o2"), counted())
    }

    @Test fun ofTwoCopiesThePreferredSongIsKept() {
        val flac = album("flac", "Obsidian", 2022, folder = "1")
        val atmos = album("atmos", "Obsidian", 2022, folder = "2")
        val songs = listOf(song("f", "Clarity", flac, 1), song("a", "Clarity", atmos, 1))
        val albums = listOf(flac, atmos).associateBy { it.id }
        assertEquals(listOf("f"), songsOnReleases(listOf(flac, atmos), albums, songs).map { it.id })
        assertEquals(listOf("a"), songsOnReleases(listOf(flac, atmos), albums, songs, preferred = setOf("a")).map { it.id })
    }
}
