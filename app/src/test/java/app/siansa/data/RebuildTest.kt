package app.siansa.data

import android.app.Application
import android.content.Context
import app.siansa.data.db.PlaylistSongEntity
import app.siansa.net.MusicSource
import app.siansa.net.SubsonicApi
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.serializer
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException

/** The database made anew from the server: the old library is there until all of the new one has been read. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class RebuildTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val library = LibraryRepository(context)

    private fun song(id: String, title: String, on: String, starred: Boolean = false) = Song(id, title, "Host", "host", "Album $on", on, starred = starred)

    private inner class Server : MusicSource by SubsonicApi(OkHttpClient(), settings = { AppSettings() }) {
        var songs = listOf(song("a", "First", "1", starred = true), song("b", "Second", "1"))
        var playlists = listOf(Playlist("p", "Evening", 1, 0, null, "me", null, ""))
        /** The songs can't be read: the connection goes when the artists and albums are in. */
        var away = false
        override suspend fun musicFolders() = listOf(MusicFolder("1", "Music"))
        override suspend fun lastScan() = "2026-12-01T10:00:00Z"
        override suspend fun artists(folderId: String?) = listOf(Artist("host", "Host", 1))
        override suspend fun albums(type: String, size: Int, offset: Int, folderId: String?) =
            songs.mapNotNull { it.albumId }.distinct().map { Album(it, "Album $it", "Host", "host", songCount = 1) }.drop(offset).take(size)
        override suspend fun songsPage(offset: Int, size: Int, folderId: String?) = if (away) throw IOException("No route to host") else songs.drop(offset).take(size)
        override suspend fun starredSongs() = songs.filter { it.starred }
        override suspend fun playlists() = if (away) throw IOException("No route to host") else playlists
    }

    private val server = Server()

    /** A sync from start to end, and how it ended. */
    private fun sync(afresh: Boolean): SyncProgress {
        lateinit var sync: LibrarySync
        runBlocking {
            sync = LibrarySync(server, library, SettingsRepository(context), this)
            sync.start(full = true, afresh = afresh)
        }
        return sync.progress.value
    }

    private fun songs() = runBlocking { library.allSongs().map { it.title }.sorted() }
    private fun kept() = libraryRows(context, "SELECT kind, id FROM answers ORDER BY kind, id").map { it.joinToString(" ") }

    /** The library as it was, with things only a rebuild takes away and things nothing may. */
    private fun oldLibrary() = runBlocking {
        sync(afresh = false)
        // Emby and Jellyfin say that a song is liked and not since when: only the phone knows.
        library.setStarred("a", true)
        for ((kind, id) in listOf(AnswerKind.ARTIST to "host", AnswerKind.PHOTO to "host", AnswerKind.LYRICS to "a", AnswerKind.MEASURES to "a")) {
            library.putAnswers(listOf(KeptAnswers.entity(kind, id, "said once", serializer<String>(), 1)))
        }
        server.songs = listOf(song("a", "First", "1", starred = true), song("c", "Third", "2"))
    }

    private fun likedAt() = libraryRows(context, "SELECT likedAt FROM songs WHERE id = 'a'").single().single()!!.toLong()

    @Test fun theDatabaseIsWhatTheServerHasNow() {
        oldLibrary()
        val liked = likedAt()
        assertTrue(liked > 0)
        val done = sync(afresh = true)
        assertEquals(SyncPhase.DONE, done.phase)
        assertTrue(done.afresh)
        assertEquals(2, done.songs)
        assertEquals("Not told as new albums", emptyList<Album>(), done.newAlbums)
        assertEquals(listOf("First", "Third"), songs())
        assertEquals("What goes with downloads stays; what was asked about artists is asked again", listOf("lyrics a", "measures a"), kept())
        assertEquals("Since when it's liked too", liked, likedAt())
        assertEquals(listOf("Evening"), runBlocking { library.playlists().map { it.name } })
        assertEquals("Found by the new titles", listOf("Third"), runBlocking { library.search("third").songs.map { it.title } })
        assertEquals(listOf(listOf("1"), listOf("2")), libraryRows(context, "SELECT DISTINCT albumId FROM album_credits ORDER BY albumId"))
    }

    @Test fun nothingGoesWhenTheServerDoes() {
        oldLibrary()
        val before = kept()
        server.away = true
        val failed = sync(afresh = true)
        assertEquals(SyncPhase.FAILED, failed.phase)
        assertEquals("No route to host", failed.error)
        assertTrue(failed.afresh)
        assertEquals(listOf("First", "Second"), songs())
        assertEquals(before, kept())
        assertEquals(listOf("Host"), runBlocking { library.artists().map { it.name } })
        // The next sync isn't a rebuild, and says nothing of one.
        server.away = false
        assertFalse(sync(afresh = false).afresh)
        assertEquals(before, kept())
    }

    @Test fun anotherUsersMusicStaysUntilItHasBeenReadAgain() = runBlocking {
        oldLibrary()
        library.putSource(
            3,
            GuestMusic(
                artists = listOf(Artist("guest", "Guest", 1)), albums = listOf(Album("9", "Theirs", "Guest", "guest")),
                songs = listOf(Song("z", "Theirs too", "Guest", "guest", "Theirs", "9")), playlists = listOf(Playlist("theirs", "Their evening", 1)),
            ),
        )
        for ((playlist, song) in listOf("p" to "a", "theirs" to "z")) {
            library.putPlaylist(KeptAnswers.entity(AnswerKind.PLAYLIST, playlist, Playlist(playlist, playlist), Playlist.serializer(), 1), listOf(PlaylistSongEntity(playlist, 0, song, null)))
        }
        sync(afresh = true)
        assertEquals("Their playlists' songs with it; yours are read again as one is opened", listOf(listOf("theirs", "z")), libraryRows(context, "SELECT playlistId, songId FROM playlist_songs"))
        assertEquals(listOf("lyrics a", "measures a", "playlist theirs"), kept())
        assertEquals(listOf("Evening", "Their evening"), library.playlists().map { it.name })
        assertEquals(listOf("First", "Theirs too", "Third"), songs())
        assertEquals(3, library.userOf("z"))
        assertEquals("Theirs", library.album("9")?.name)
    }
}
