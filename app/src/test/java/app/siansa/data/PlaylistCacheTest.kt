package app.siansa.data

import android.app.Application
import app.siansa.net.MusicSource
import app.siansa.net.SubsonicApi
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** Playlists' songs kept on the phone (issue #251), with the library. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PlaylistCacheTest {
    private val context = RuntimeEnvironment.getApplication()
    private lateinit var library: LibraryRepository
    private val changed = "2026-10-20T07:00:00Z"
    private val songs = listOf(Song("s1", "One", durationSec = 100, albumId = "1"), Song("s2", "Two", durationSec = 200, albumId = "1"))
    private val trip = PlaylistDetail(Playlist("p1", "Road trip", songCount = 2, durationSec = 300, owner = "max", changed = changed, readonly = false), songs)

    /** A server with [playlist], out of reach once it's null; [asked] counts. */
    private inner class Server(var playlist: PlaylistDetail?) : MusicSource by SubsonicApi(OkHttpClient(), settings = { AppSettings() }) {
        var asked = 0
        override suspend fun playlist(id: String): PlaylistDetail {
            asked++
            return playlist ?: throw java.io.IOException("No route to host")
        }
    }

    @Before fun aLibraryWithTheSongs() = runBlocking {
        library = LibraryRepository(context)
        library.putAlbumsAndSongs(listOf(Album("1", "One")), songs, emptyList(), emptyList())
        library.showFolders(emptySet())
        library.updatePlaylists(listOf(trip.playlist))
    }

    private fun cache(server: MusicSource) = PlaylistCache(context, server, library, KeptAnswers(library))
    private fun rows() = libraryRows(context, "SELECT playlistId, place, songId, outside FROM playlist_songs ORDER BY playlistId, place")

    @Test fun unchangedPlaylistIsTakenFromThePhone() {
        assertTrue(isFresh(trip, trip.playlist))
        // Changed on the server, or another number of songs with the same date: asked for again to be safe.
        assertFalse(isFresh(trip, trip.playlist.copy(songCount = 3, changed = "2026-10-20T08:00:00Z")))
        assertFalse(isFresh(trip, trip.playlist.copy(songCount = 5)))
        // Not in the synced list, or no date to compare.
        assertFalse(isFresh(trip, null))
        assertFalse(isFresh(trip.copy(playlist = trip.playlist.copy(changed = null)), trip.playlist.copy(changed = null)))
    }

    @Test fun keptOnceAndAskedForAgainOnlyWhenItChanged() = runBlocking {
        val server = Server(trip)
        val cache = cache(server)
        assertNull(cache.kept("p1"))
        assertEquals(trip, cache.get("p1"))
        assertEquals("From the phone, as it was", trip, cache(server).get("p1"))
        assertEquals(1, server.asked)
        assertEquals("Only which song is where: they're the library's", listOf(listOf("p1", "0", "s1", null), listOf("p1", "1", "s2", null)), rows())
        // Changed on the server: a song twice, in another order.
        val now = PlaylistDetail(trip.playlist.copy(songCount = 3, durationSec = 400, changed = "2026-10-21T07:00:00Z"), listOf(songs[1], songs[0], songs[0]))
        server.playlist = now
        library.updatePlaylists(listOf(now.playlist))
        assertEquals(now, cache.get("p1"))
        assertEquals(now, cache.kept("p1"))
        // Out of reach: what's kept, whatever its age; one that isn't kept says why.
        server.playlist = null
        library.updatePlaylists(listOf(now.playlist.copy(changed = "2026-10-22T07:00:00Z")))
        assertEquals(now, cache.get("p1"))
        assertEquals("No route to host", runCatching { cache.get("p2") }.exceptionOrNull()?.message)
        cache.forget("p1")
        assertNull(cache.kept("p1"))
        assertEquals(emptyList<List<String?>>(), rows())
    }

    @Test fun aSongTheLibraryDoesntHaveIsKeptWhole() = runBlocking {
        val outside = Song("new", "Just added", artist = "Host", durationSec = 50)
        SongFactsCache.heard("new", SongFacts(addedAt = 1_760_000_000_000))
        val server = Server(PlaylistDetail(trip.playlist.copy(songCount = 3), songs + outside))
        cache(server).refresh("p1")
        assertEquals(songs + outside, cache(server).kept("p1")?.songs)
        // Then a sync brings it: the library's is it from now on. And a song that's gone from the library is gone.
        library.putAlbumsAndSongs(emptyList(), listOf(songs[0], outside.copy(title = "Just added (Remaster)")), listOf("1"), emptyList())
        assertEquals(listOf("One", "Just added (Remaster)"), cache(server).kept("p1")?.songs?.map { it.title })
        assertFalse("So the server is asked", isFresh(cache(server).kept("p1")!!, trip.playlist.copy(songCount = 3)))
    }

    @Test fun aLongPlaylistFitsToo() = runBlocking {
        val many = List(12_000) { i -> Song("m$i", "Song number $i of a very long list", artist = "Somebody with a name", album = "An album of theirs", durationSec = 200) }
        val server = Server(PlaylistDetail(trip.playlist.copy(songCount = many.size), many))
        cache(server).refresh("p1")
        assertEquals(many.map { it.id }, cache(server).kept("p1")?.songs?.map { it.id })
    }

    @Test fun playlistsKeptBeforeMoveIntoTheLibraryOnce() = runBlocking {
        val file = File(context.filesDir, PlaylistCache.OLD_FILE)
        val old = CachedPlaylist("p1", "Road trip", changed, "max", readonly = false, songs = songs, dates = mapOf("s1" to SongDates(created = "2026-01-05T10:00:00Z")))
        fun write(vararg lists: CachedPlaylist) =
            file.writeText(AppJson.encodeToString(MapSerializer(String.serializer(), CachedPlaylist.serializer()), lists.associateBy { it.id }))
        write(old, old.copy(id = "p2", name = "Second"))
        val server = Server(null)
        assertEquals(trip, cache(server).kept("p1"))
        assertEquals("Second", cache(server).get("p2").playlist.name)
        assertFalse(file.exists())
        // An older file put back never takes the place of what's kept now.
        write(old.copy(name = "An older name"), old.copy(id = "p3"))
        assertEquals("Road trip", cache(server).kept("p1")?.playlist?.name)
        assertEquals("Road trip", cache(server).kept("p3")?.playlist?.name)
        file.writeText("not a list of playlists")
        assertNull(cache(server).kept("p4"))
        assertFalse(file.exists())
    }
}
