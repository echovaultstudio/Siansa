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

    private fun album(id: String, name: String, artist: String, credits: List<String>, firstTrack: Int = 1) =
        Album(id, name, artist = artist) to credits.mapIndexed { i, by -> Song(id = "$id$i", title = "$id$i", artist = by, track = firstTrack + i) }

    private fun Pair<Album, List<Song>>.played(times: Long) = Rediscovery(first, null, times) to second

    private val northlane = album("full", "Alien", "Northlane", List(10) { "Northlane" })
    /** Songs tagged with a guest beside the album's artist: the server keeps them as an album of their own. */
    private val withBen = album("part", "Alien", "Northlane feat. Ben", listOf("Northlane feat. Ben", "Northlane feat. Ben"), firstTrack = 11)

    @Test fun anAlbumSplitByItsAlbumArtistIsThereOnceAsItsFullCopy() {
        val once = eachAlbumOnce(listOf(withBen.played(9), album("other", "Alone", "Ana", listOf("Ana")).played(5), northlane.played(7)))
        assertEquals(listOf("full" to 9L, "other" to 5L), once.map { it.first.album.id to it.first.plays })
        assertEquals("The songs of both, to see whether any was played lately", 12, once.first().second.size)
    }

    @Test fun aSplitOffPartFoundAloneShowsTheFullAlbum() {
        val once = eachAlbumOnce(listOf(withBen.played(9)), others = listOf(northlane, album("else", "Alien", "Tankian", listOf("Tankian"))))
        assertEquals(listOf("full" to 9L), once.map { it.first.album.id to it.first.plays })
        assertEquals(12, once.single().second.size)
    }

    @Test fun aSplitAlbumWithOnePartOnThePhoneShowsThatPart() {
        val once = eachAlbumOnce(listOf(withBen.played(9), album("other", "Alone", "Ana", listOf("Ana")).played(5), northlane.played(7))).map { it.first }
        assertEquals(listOf("part" to 9L), once.onPhone { it.id == "part" }.map { it.album.id to it.plays })
        assertEquals("The full one when both are", listOf("full"), once.onPhone { it.id in setOf("part", "full") }.map { it.album.id })
    }

    @Test fun anAlbumSplitUnderAGuestsNameIsThereOnce() {
        val part = album("part", "Alien", "Ben", listOf("Northlane & Ben", "Ben"), firstTrack = 11)
        assertEquals(listOf("full"), eachAlbumOnce(listOf(northlane.played(7), part.played(4))).map { it.first.album.id })
    }

    @Test fun aPartThatTiesTwoOthersTogetherMakesThemOne() {
        val ana = album("ana", "Together", "Ana", List(3) { "Ana" })
        val ben = album("ben", "Together", "Ben", List(2) { "Ben" }, firstTrack = 4)
        val both = album("both", "Together", "Ana & Ben", List(5) { "Ana & Ben" }, firstTrack = 6)
        assertEquals("Nothing says those two are one", 2, eachAlbumOnce(listOf(ana.played(3), ben.played(8))).size)
        val once = eachAlbumOnce(listOf(ana.played(3), ben.played(8), both.played(1)))
        assertEquals(listOf("both" to 8L), once.map { it.first.album.id to it.first.plays })
        assertEquals("Every part's songs, to see whether any was played lately", 10, once.single().second.size)
    }

    @Test fun twoArtistsAlbumsOfOneNameBothStay() {
        val queen = album("q", "Greatest Hits", "Queen", listOf("Queen", "Queen & David Bowie"))
        val found = listOf(queen, album("l", "Greatest Hits", "Queen Latifah", listOf("Queen Latifah")), album("b", "Greatest Hits", "David Bowie", listOf("David Bowie")))
        assertEquals("Also when they share a duet", listOf("q", "l", "b"), eachAlbumOnce(found.map { it.played(5) }).map { it.first.album.id })
    }

    private companion object {
        fun row(artist: String, album: String, plays: Int) = """{"item":{"title":"$album","listen_count":$plays,"artists":[{"name":"$artist"}]}}"""
        val OLD = """{"items":[${row("Ana", "Together", 9)},${row("Ben", "Together", 7)},${row("Ana", "Alone", 4)}]}"""
    }
}
