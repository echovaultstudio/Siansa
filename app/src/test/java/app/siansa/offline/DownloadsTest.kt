package app.siansa.offline

import android.app.Application
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.work.NetworkType
import app.siansa.data.AppSettings
import app.siansa.data.LibraryRepository
import app.siansa.data.Song
import app.siansa.playback.streamSongId
import app.siansa.servers.EveryServer
import app.siansa.servers.TestServer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.io.File
import java.util.Collections
import kotlin.coroutines.CoroutineContext

/** Downloaded songs: when they may come (Wi-Fi only, the storage limit), and whose files go when something is removed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DownloadsTest {
    private val context = RuntimeEnvironment.getApplication()
    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val asked = Collections.synchronizedList(mutableListOf<HttpUrl>())
    private val alarms = Collections.synchronizedList(mutableListOf<Pair<NetworkType, Long>>())
    private val alarm = object : DownloadAlarm {
        override fun set(network: NetworkType, minutes: Long) { alarms += network to minutes }
        override fun cancel() = Unit
    }

    /** How the settings differ from the usual: any network, no limit. */
    @Volatile private var change: (AppSettings) -> AppSettings = { it }
    /** The songs a playlist has on the server now. */
    @Volatile private var onServer: List<Song> = emptyList()
    @Volatile private var size = 1_000

    @After fun stop() = scope.cancel()

    private fun songs(vararg ids: String) = ids.map { Song(id = it, title = "T$it") }
    private fun album(id: String) = OfflineItem(OfflineKind.ALBUM, id, "Album $id")
    private val playlist = OfflineItem(OfflineKind.PLAYLIST, "p", "Playlist")

    private fun downloads(server: TestServer = EveryServer.all.first()): Downloads {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            asked += chain.request().url
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(ByteArray(size).toResponseBody("audio/flac".toMediaType())).build()
        }.build()
        val settings = { change(server.settings.copy(downloadWifiOnly = false, downloadLimitMb = 0)) }
        val downloads = Downloads(context, server.source(), LibraryRepository(context), http, settings, scope, alarm)
        downloads.playlistSongs = { onServer }
        settle()
        return downloads
    }

    /** Waits until everything asked of the downloads is done. */
    private fun settle() = runBlocking {
        withTimeout(20_000) {
            while (true) scope.coroutineContext.job.children.toList().ifEmpty { return@withTimeout }.joinAll()
        }
    }

    /** Siansa closed and opened again. */
    private fun restart(): Downloads {
        settle()
        scope.cancel()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        return downloads()
    }

    private fun Downloads.fetch(item: OfflineItem, vararg ids: String) {
        choose(item, songs(*ids))
        settle()
    }

    private fun Downloads.here() = list.value.done.map { it.song.id }.sorted()
    private fun Downloads.waiting() = list.value.waiting.map { it.id }
    private fun files() = File(context.filesDir, "offline").list().orEmpty().sorted()
    private fun askedIds() = asked.map { streamSongId(Uri.parse(it.toString())) }

    private fun network(transport: Int, metered: Boolean, vpnToo: Boolean = false) {
        fun caps(type: Int) = ShadowNetworkCapabilities.newInstance().also {
            shadowOf(it).addTransportType(type)
            if (!metered) shadowOf(it).addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        }
        val manager = context.getSystemService(ConnectivityManager::class.java)
        shadowOf(manager).setNetworkCapabilities(manager.activeNetwork, caps(transport))
        val others = manager.allNetworks.filter { it != manager.activeNetwork }
        for (other in others) shadowOf(manager).setNetworkCapabilities(other, caps(if (vpnToo) NetworkCapabilities.TRANSPORT_VPN else transport))
        if (vpnToo) assertTrue("the phone has a second network for the VPN", others.isNotEmpty())
    }

    // ---- When they may come ----

    @Test fun anAlbumIsKeptWithItsFilesOnEveryServer() = EveryServer.all.forEach { server ->
        File(context.filesDir, "downloads.json").delete()
        val downloads = downloads(server)
        downloads.fetch(album("a"), server.songId)
        assertEquals(server.name, listOf(server.songId), downloads.here())
        assertEquals(server.name, 1_000L, downloads.fileFor(server.songId)?.length())
        assertEquals(server.name, 1_000L, downloads.usedBytes())
    }

    @Test fun withWifiOnlyNothingComesOverMobileData() {
        change = { it.copy(downloadWifiOnly = true) }
        network(NetworkCapabilities.TRANSPORT_CELLULAR, metered = true)
        val downloads = downloads()
        downloads.fetch(album("a"), "1", "2")
        assertTrue("$asked", asked.isEmpty())
        assertEquals("Waiting for Wi-Fi", downloads.progress.value.note)
        assertEquals("woken by Wi-Fi", listOf(NetworkType.UNMETERED to 0L), alarms.toList())
        network(NetworkCapabilities.TRANSPORT_WIFI, metered = false)
        runBlocking { downloads.runShared("test") }
        assertEquals(listOf("1", "2"), downloads.here())
    }

    @Test fun withWifiOnlyAVpnOverWifiWaitsToo() {
        change = { it.copy(downloadWifiOnly = true) }
        network(NetworkCapabilities.TRANSPORT_WIFI, metered = false, vpnToo = true)
        val downloads = downloads()
        downloads.fetch(album("a"), "1")
        assertTrue("$asked", asked.isEmpty())
        assertEquals("Waiting for Wi-Fi without a VPN", downloads.progress.value.note)
        assertEquals("not asked over and over", listOf(NetworkType.UNMETERED to 15L), alarms.toList())
    }

    @Test fun theStorageLimitStopsThemAndMoreRoomCarriesOn() {
        size = 700_000
        change = { it.copy(downloadLimitMb = 1) }
        val downloads = downloads()
        downloads.fetch(album("a"), "1", "2", "3")
        assertEquals("the second crosses 1 MB, the third isn't begun", listOf("1", "2"), downloads.here())
        assertEquals(listOf("3"), downloads.waiting())
        assertEquals("Storage limit reached", downloads.progress.value.note)
        change = { it.copy(downloadLimitMb = 10) }
        downloads.retry()
        settle()
        assertEquals(listOf("1", "2", "3"), downloads.here())
        assertNull(downloads.progress.value.note)
    }

    @Test fun theDownloadQualityIsAskedOfTheServer() {
        val downloads = downloads()
        downloads.fetch(album("a"), "1")
        change = { it.copy(downloadKbps = 160) }
        downloads.fetch(album("b"), "2")
        assertEquals("the original", null, asked[0].queryParameter("maxBitRate"))
        assertEquals("opus", asked[1].queryParameter("format"))
        assertEquals("160", asked[1].queryParameter("maxBitRate"))
        assertEquals(listOf(0, 160), downloads.list.value.done.sortedBy { it.song.id }.map { it.kbps })
    }

    // ---- Removing ----

    @Test fun removingAnAlbumDeletesItsFilesButNotSharedSongs() {
        val downloads = downloads()
        downloads.fetch(album("a"), "1", "2")
        downloads.fetch(playlist, "2", "3")
        assertEquals("a song already here isn't fetched again", listOf("1", "2", "3"), askedIds())
        downloads.drop(album("a").key)
        settle()
        assertEquals(listOf("2", "3"), files())
        assertEquals(listOf("2", "3"), downloads.here())
        assertNull(downloads.fileFor("1"))
        downloads.dropAll(listOf(playlist.key))
        settle()
        assertEquals(emptyList<String>(), files())
        assertEquals(0L, downloads.usedBytes())
    }

    @Test fun aSongRemovedByHandStaysAwayWhenItsPlaylistIsChecked() {
        val downloads = downloads()
        downloads.fetch(playlist, "1", "2")
        downloads.removeSongs(setOf("1"))
        settle()
        assertEquals(listOf("2"), files())
        onServer = songs("1", "2")
        downloads.refresh()
        settle()
        assertEquals(listOf("2"), files())
        assertEquals(listOf("1", "2"), askedIds())
    }

    @Test fun removingEverythingLeavesNothingAlsoAfterARestart() {
        val downloads = downloads()
        downloads.fetch(album("a"), "1", "2")
        downloads.removeAll()
        settle()
        assertEquals(emptyList<String>(), files())
        val again = restart()
        assertEquals(emptyList<String>(), again.here() + again.waiting())
        assertFalse(again.isDownloaded("1"))
    }

    // ---- Keeping up to date ----

    @Test fun aChangedPlaylistBringsTheNewSongAndDropsTheOldOne() {
        val downloads = downloads()
        downloads.fetch(playlist, "1", "2")
        onServer = songs("2", "3")
        downloads.refresh()
        settle()
        assertEquals(listOf("2", "3"), files())
        assertEquals("in the playlist's order", listOf("2", "3"), downloads.songsOf(playlist.key)?.map { it.id })
        assertEquals("only the new one is fetched", listOf("1", "2", "3"), askedIds())
    }

    /** The server can't be asked: that's no reason to delete what's on the phone. */
    @Test fun aPlaylistThatCantBeReadKeepsItsDownloads() {
        val downloads = downloads()
        downloads.fetch(playlist, "1", "2")
        downloads.playlistSongs = { throw java.io.IOException("no connection") }
        downloads.refresh()
        settle()
        assertEquals(listOf("1", "2"), files())
        assertEquals(listOf("1", "2"), downloads.here())
    }

    @Test fun downloadsAreThereAfterARestartAndAreNotFetchedAgain() {
        downloads().fetch(album("a"), "1", "2")
        val again = restart()
        settle()
        assertEquals(listOf("1", "2"), again.here())
        assertEquals("T1", again.songs?.get("1")?.title)
        assertEquals(2, asked.size)
    }

    @Test fun aFileThatIsGoneIsFetchedAgain() {
        val first = downloads()
        first.fetch(album("a"), "1", "2")
        assertTrue(first.fileFor("1")!!.delete())
        val again = restart()
        settle()
        assertEquals(listOf("1", "2"), again.here())
        assertEquals(listOf("1", "2"), files())
        assertEquals(listOf("1", "2", "1"), askedIds())
    }

    /** Songs left from last time come while the rest is still being set up, on a phone busy with starting Siansa. */
    @Test fun songsMayComeBeforeEverythingIsSetUp() {
        val first = downloads()
        first.fetch(album("a"), "1", "2")
        val gone = first.fileFor("1")!!
        assertTrue(gone.delete())
        settle()
        scope.cancel()
        scope = CoroutineScope(SupervisorJob() + HoldsUp(Thread.currentThread()) { gone.isFile })
        val again = downloads()
        assertEquals(listOf("1", "2"), again.here())
        assertEquals(setOf("1", "2"), again.songs?.keys)
    }

    /** Runs what [maker] launches elsewhere at once, and lets [maker] go on only when it's [done], or after two seconds. */
    private class HoldsUp(private val maker: Thread, private val done: () -> Boolean) : CoroutineDispatcher() {
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            Dispatchers.IO.dispatch(context, block)
            if (Thread.currentThread() != maker) return
            val until = System.nanoTime() + 2_000_000_000
            while (!done() && System.nanoTime() < until) Thread.sleep(5)
        }
    }
}
