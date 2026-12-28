package app.siansa.mix

import android.app.Application
import app.siansa.AppGraph
import app.siansa.data.Album
import app.siansa.data.AppSettings
import app.siansa.data.Artist
import app.siansa.data.LibraryRepository
import app.siansa.data.SettingsRepository
import app.siansa.data.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/** Rediscover has an album once, also when the history names it under more than one artist. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class RediscoverOnceTest {
    private val graph = AppGraph(RuntimeEnvironment.getApplication())

    /** A Koito whose old favourites (asked for 100 of them) are [OLD], with nothing played since. */
    private val koito = ServerSocket(0, 50, InetAddress.getLoopbackAddress()).also { server ->
        thread(isDaemon = true) {
            runCatching {
                while (true) server.accept().use { call ->
                    val lines = call.getInputStream().bufferedReader()
                    val asked = lines.readLine().orEmpty()
                    while (!lines.readLine().isNullOrEmpty()) Unit
                    val body = if ("/top/albums" in asked && "limit=100 " in asked) OLD else """{"items":[]}"""
                    call.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body".toByteArray())
                }
            }
        }
    }

    @After fun close() {
        koito.close()
        graph.history.close()
    }

    /** Koito set up, in the settings held in memory: a token can't be saved here, where there's no Android key store. */
    private fun listenToKoito() {
        val state = SettingsRepository::class.java.getDeclaredField("_state").apply { isAccessible = true }.get(graph.settings)
        @Suppress("UNCHECKED_CAST")
        (state as MutableStateFlow<AppSettings>).update { it.copy(listenBrainzEnabled = true, listenBrainzToken = "t", listenBrainzUrl = "http://127.0.0.1:${koito.localPort}") }
    }

    @Test fun anAlbumOfTwoArtistsIsThereOnce() {
        runBlocking {
            graph.library.replaceArtists(listOf(Artist("a", "Ana"), Artist("b", "Ben")))
            graph.library.putAlbumsAndSongs(
                listOf(Album("both", "Together", artist = "Ana & Ben", artistId = "a"), Album("own", "Alone", artist = "Ana", artistId = "a")),
                listOf(Song(id = "s1", title = "One", artist = "Ana", artistId = "a", album = "Together", albumId = "both"), Song(id = "s2", title = "Two", artist = "Ana", artistId = "a", album = "Alone", albumId = "own")),
                emptyList(), emptyList(),
            )
            graph.library.showFolders(emptySet())
            graph.library.putMeta(LibraryRepository.META_SYNCED_AT, "1")
            graph.library.refreshStatus()
        }
        listenToKoito()
        assertEquals(listOf("both" to 9L, "own" to 4L), runBlocking { graph.insights.rediscover() }.map { it.album.id to it.plays })
    }

    private companion object {
        fun row(artist: String, album: String, plays: Int) = """{"item":{"title":"$album","listen_count":$plays,"artists":[{"name":"$artist"}]}}"""
        val OLD = """{"items":[${row("Ana", "Together", 9)},${row("Ben", "Together", 7)},${row("Ana", "Alone", 4)}]}"""
    }
}
