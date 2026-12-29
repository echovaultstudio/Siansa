package app.siansa.offline

import android.app.Application
import android.os.SystemClock
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkManager
import app.siansa.data.LibraryRepository
import app.siansa.data.Song
import app.siansa.playback.streamSongId
import app.siansa.servers.EveryServer
import app.siansa.servers.TestServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketException
import java.time.Duration

/** A download that fails is tried again after a pause that grows, and one bad song doesn't hold up the others. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DownloadRetryTest {
    private val context = RuntimeEnvironment.getApplication()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val alarm = Alarm()

    /** Asked for songs, by id. */
    private val asked = java.util.Collections.synchronizedList(mutableListOf<String>())

    /** What the server does with a song's request. */
    @Volatile private var answer: (String, Request) -> Response = { _, request -> audio(request) }

    private class Alarm : DownloadAlarm {
        val pauses = java.util.Collections.synchronizedList(mutableListOf<Long>())
        @Volatile var cancelled = 0
        override fun set(network: NetworkType, minutes: Long) { pauses += minutes }
        override fun cancel() { cancelled++ }
    }

    @After fun stop() = scope.cancel()

    private fun response(request: Request, code: Int, body: ResponseBody) =
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("x").body(body).build()

    private fun audio(request: Request) = response(request, 200, "sound".toResponseBody("audio/flac".toMediaType()))

    private fun error(request: Request, code: Int) = response(request, code, "".toResponseBody(null))

    private fun songs(vararg ids: String) = ids.map { Song(id = it, title = "T$it") }
    private fun ids(list: List<Song>) = list.map { it.id }

    private fun downloads(server: TestServer = EveryServer.all.first()): Downloads {
        val settings = server.settings.copy(downloadWifiOnly = false)
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val id = streamSongId(android.net.Uri.parse(chain.request().url.toString())).orEmpty()
            asked += id
            answer(id, chain.request())
        }.build()
        val downloads = Downloads(context, server.source(), LibraryRepository(context), http, { settings }, scope, alarm)
        // Its start looks for songs left from last time: done with before a test chooses any.
        runBlocking { scope.coroutineContext.job.children.toList().joinAll() }
        return downloads
    }

    private fun until(what: String, ready: () -> Boolean) = runBlocking {
        try {
            withTimeout(10_000) { while (!ready()) delay(5) }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            throw AssertionError("Never: $what (asked $asked, pauses ${alarm.pauses})", e)
        }
    }

    private fun Downloads.chooseAlbum(songs: List<Song>) = choose(OfflineItem(OfflineKind.ALBUM, "a", "Album"), songs)

    /** Waits until round [n] has failed and stopped. */
    private fun Downloads.failedRound(n: Int) = until("round $n failed") { alarm.pauses.size == n && !progress.value.running && progress.value.note != null }

    @Test fun anUnreachableServerIsAskedOnceARoundWithGrowingPausesOnEveryServer() = EveryServer.all.forEach { server ->
        asked.clear()
        alarm.pauses.clear()
        File(context.filesDir, "downloads.json").delete()
        answer = { _, _ -> throw ConnectException("refused") }
        val downloads = downloads(server)
        downloads.chooseAlbum(songs(server.songId, server.songId.dropLast(1) + "9"))
        downloads.failedRound(1)
        assertEquals("Couldn't reach your server, will try again", downloads.progress.value.note)
        // What the alarm does when its time has come.
        repeat(6) { runBlocking { downloads.runShared("test") } }
        assertEquals(server.name, listOf(1L, 5L, 15L, 30L, 60L, 60L, 60L), alarm.pauses.toList())
        assertEquals("${server.name}: one request a round", 7, asked.size)
        assertEquals("${server.name}: none is given up", 2, downloads.list.value.waiting.size)
        assertTrue(server.name, downloads.list.value.tries.isEmpty())
        // The server is back: everything comes, and the next trouble starts with a short pause again.
        answer = { _, request -> audio(request) }
        runBlocking { downloads.runShared("test") }
        assertEquals(server.name, 2, downloads.list.value.done.size)
        assertEquals(server.name, 0, downloads.list.value.failedRounds)
        assertNull(server.name, downloads.progress.value.note)
    }

    @Test fun aSongTheServerCantSendGoesToTheBackAndIsGivenUpInTheEnd() {
        answer = { id, request -> if (id == "bad") error(request, 500) else audio(request) }
        val downloads = downloads()
        downloads.chooseAlbum(songs("bad", "1", "2"))
        downloads.failedRound(1)
        assertEquals(listOf("bad", "1", "2"), asked.toList())
        assertEquals(setOf("1", "2"), downloads.list.value.done.map { it.song.id }.toSet())
        repeat(6) { runBlocking { downloads.runShared("test") } }
        assertEquals("Five tries, then no more", DownloadRetry.MAX_TRIES, asked.count { it == "bad" })
        assertEquals("No alarm after the last try", DownloadRetry.MAX_TRIES - 1, alarm.pauses.size)
        assertEquals(DownloadRetry.GIVEN_UP, downloads.progress.value.note)
        // Resume tries it again.
        answer = { _, request -> audio(request) }
        downloads.retry()
        until("the song came") { downloads.list.value.waiting.isEmpty() }
        assertTrue(downloads.list.value.tries.isEmpty())
    }

    /** Holds back every answer but the first until [ready], and counts the songs asked for side by side. */
    private fun heldBack(ready: java.util.concurrent.CountDownLatch) {
        answer = { id, request -> if (id != "1") ready.await(10, java.util.concurrent.TimeUnit.SECONDS); audio(request) }
    }

    @Test fun onceTheServerAnswersSongsComeAFewAtATime() {
        val ready = java.util.concurrent.CountDownLatch(1)
        heldBack(ready)
        val downloads = downloads()
        downloads.chooseAlbum(songs("1", "2", "3", "4", "5"))
        until("three at once") { asked.size == 4 && downloads.progress.value.coming.size == 3 }
        Thread.sleep(100)
        assertEquals("not a fourth", 4, asked.size)
        ready.countDown()
        until("all are here") { downloads.list.value.done.size == 5 && !downloads.progress.value.running }
        assertEquals("each once", 5, asked.size)
    }

    @Test fun whileMusicPlaysSongsComeOneAtATime() {
        val ready = java.util.concurrent.CountDownLatch(1)
        heldBack(ready)
        val downloads = downloads()
        downloads.playing = { true }
        downloads.chooseAlbum(songs("1", "2", "3"))
        until("the second is asked for") { asked.size == 2 }
        Thread.sleep(100)
        assertEquals(listOf("1", "2"), asked.toList())
        ready.countDown()
        until("all are here") { downloads.list.value.done.size == 3 }
    }

    @Test fun aSongTakenOffTheListOnItsWayDoesntStopTheOthers() {
        val ready = java.util.concurrent.CountDownLatch(1)
        heldBack(ready)
        val downloads = downloads()
        downloads.chooseAlbum(songs("1", "2", "3", "4"))
        until("three at once") { asked.size == 4 }
        downloads.removeSongs(setOf("2"))
        until("taken off") { downloads.list.value.waiting.none { it.id == "2" } }
        ready.countDown()
        until("the others are here") { downloads.list.value.done.size == 3 && !downloads.progress.value.running }
        assertEquals(setOf("1", "3", "4"), downloads.list.value.done.map { it.song.id }.toSet())
        assertFalse(File(context.filesDir, "offline/2").exists())
        assertEquals("each once", 4, asked.size)
        assertTrue("no failure", alarm.pauses.isEmpty())
    }

    @Test fun severalSongsFailingInARowEndTheRound() {
        answer = { _, request -> error(request, 500) }
        val downloads = downloads()
        downloads.chooseAlbum(songs("1", "2", "3", "4", "5"))
        downloads.failedRound(1)
        assertEquals(listOf("1", "2", "3"), asked.toList())
        assertEquals("The others are next", listOf("4", "5", "1", "2", "3"), ids(downloads.list.value.waiting))
    }

    @Test fun aGatewaysErrorIsAServerThatIsAway() {
        answer = { _, request -> error(request, 502) }
        val downloads = downloads()
        downloads.chooseAlbum(songs("1", "2"))
        downloads.failedRound(1)
        assertEquals(listOf("1"), asked.toList())
        assertTrue(downloads.list.value.tries.isEmpty())
    }

    @Test fun aRefusalKeepsTheSongForLater() {
        for (code in listOf(400, 401, 403, 407)) {
            asked.clear()
            alarm.pauses.clear()
            File(context.filesDir, "downloads.json").delete()
            answer = { _, request -> error(request, code) }
            val downloads = downloads()
            downloads.chooseAlbum(songs("$code"))
            downloads.failedRound(1)
            assertEquals("HTTP $code", listOf("$code"), ids(downloads.list.value.waiting))
        }
    }

    @Test fun aServerThatWantsARestIsAskedLater() {
        answer = { _, request -> error(request, 429) }
        val downloads = downloads()
        downloads.chooseAlbum(songs("1", "2"))
        downloads.failedRound(1)
        assertEquals(listOf("1"), asked.toList())
        assertTrue(downloads.list.value.tries.isEmpty())
    }

    @Test fun onlyASongTheServerDoesntHaveLeavesTheList() {
        fun said(request: Request, type: String, text: String) = response(request, 200, text.toResponseBody(type.toMediaType()))
        answer = { id, request ->
            when (id) {
                "gone" -> error(request, 404)
                "goneJson" -> said(request, "application/json", """{"subsonic-response":{"status":"failed","error":{"code":70,"message":"data not found"}}}""")
                "goneXml" -> said(request, "text/xml", """<subsonic-response status="failed"><error code="70" message="data not found"/></subsonic-response>""")
                "login" -> said(request, "application/json", """{"subsonic-response":{"status":"failed","error":{"code":40,"message":"Wrong username or password"}}}""")
                "page" -> said(request, "text/html; charset=utf-8", "<html>Sign in to the Wi-Fi<script>const code=70;</script></html>")
                else -> audio(request)
            }
        }
        val downloads = downloads()
        downloads.chooseAlbum(songs("gone", "goneJson", "goneXml", "login", "page", "good"))
        downloads.failedRound(1)
        // A refused login or a sign-in page doesn't hold up another login's songs, and none is given up over it.
        repeat(6) { runBlocking { downloads.runShared("test") } }
        assertEquals(setOf("login", "page"), ids(downloads.list.value.waiting).toSet())
        assertTrue(downloads.list.value.tries.isEmpty())
        assertEquals("a web page is never saved as a song", listOf("good"), downloads.list.value.done.map { it.song.id })
    }

    @Test fun aSongThatBreaksOffDoesntHoldUpTheNext() {
        answer = { id, request -> if (id == "1") response(request, 200, breaking()) else audio(request) }
        val downloads = downloads()
        downloads.chooseAlbum(songs("1", "2"))
        downloads.failedRound(1)
        assertEquals(listOf("2"), downloads.list.value.done.map { it.song.id })
        assertEquals(mapOf("1" to 1), downloads.list.value.tries)
        assertFalse("Nothing half is left", File(context.filesDir, "offline/1.part").exists())
    }

    /** A song whose connection drops on the way. */
    private fun breaking() = object : ResponseBody() {
        override fun contentType() = "audio/flac".toMediaType()
        override fun contentLength() = 100L
        override fun source(): BufferedSource = object : ForwardingSource(Buffer()) {
            override fun read(sink: Buffer, byteCount: Long): Long = throw SocketException("Connection reset")
        }.buffer()
    }

    /** A song far bigger than any phone; reading any of it fails the test. */
    private fun huge() = object : ResponseBody() {
        override fun contentType() = "audio/flac".toMediaType()
        override fun contentLength() = Long.MAX_VALUE
        override fun source(): BufferedSource = Buffer()
    }

    @Test fun aSongThatDoesntFitIsNotFetchedAndSaysSo() {
        answer = { _, request -> response(request, 200, huge()) }
        val downloads = downloads()
        downloads.chooseAlbum(songs("1", "2"))
        downloads.failedRound(1)
        assertEquals(listOf("1"), asked.toList())
        assertEquals(DownloadRetry.note(DownloadTrouble.PHONE), downloads.progress.value.note)
        assertTrue("Not the song's fault", downloads.list.value.tries.isEmpty())
    }

    @Test fun aPhoneThatCantSaveIsNotTheServersFault() {
        val downloads = downloads()
        // A folder where the song's file is written: opening it fails, as on a full phone.
        File(context.filesDir, "offline/1.part/x").mkdirs()
        downloads.chooseAlbum(songs("1"))
        downloads.failedRound(1)
        assertEquals(DownloadRetry.note(DownloadTrouble.PHONE), downloads.progress.value.note)
        assertEquals(listOf(1L), alarm.pauses.toList())
    }

    @Test fun aListThatCantBeSavedStillPauses() {
        answer = { _, _ -> throw ConnectException("refused") }
        val downloads = downloads()
        downloads.chooseAlbum(songs("1"))
        downloads.failedRound(1)
        // The list is written beside itself first; a folder there makes that fail.
        File(context.filesDir, "downloads.json.tmp/x").mkdirs()
        runBlocking { downloads.runShared("test") }
        runBlocking { downloads.runShared("test") }
        assertEquals(listOf(1L, 5L, 15L), alarm.pauses.toList())
    }

    @Test fun theServerBeingBackStartsThemButNotRightAfterAFailure() {
        answer = { _, _ -> throw ConnectException("refused") }
        val downloads = downloads()
        downloads.serverBack()
        downloads.chooseAlbum(songs("1"))
        downloads.failedRound(1)
        answer = { _, request -> audio(request) }
        downloads.serverBack()
        Thread.sleep(100)
        assertEquals("Too soon", 1, asked.size)
        SystemClock.sleep(Duration.ofMinutes(2).toMillis())
        downloads.serverBack()
        until("the song came") { downloads.list.value.done.size == 1 }
    }

    @Test fun pausedDownloadsDontStartByThemselves() {
        answer = { _, _ -> throw ConnectException("refused") }
        val downloads = downloads()
        downloads.chooseAlbum(songs("1"))
        downloads.failedRound(1)
        downloads.pause()
        assertEquals(1, alarm.cancelled)
        SystemClock.sleep(Duration.ofMinutes(2).toMillis())
        downloads.serverBack()
        Thread.sleep(100)
        assertEquals(1, asked.size)
        assertEquals("Paused", downloads.progress.value.note)
    }

    @Test fun pausingDuringARequestIsNotAFailure() {
        val waiting = java.util.concurrent.CountDownLatch(1)
        answer = { _, _ -> waiting.await(); throw IOException("Canceled") }
        val downloads = downloads()
        downloads.chooseAlbum(songs("1"))
        until("asked") { asked.size == 1 }
        downloads.pause()
        waiting.countDown()
        until("stopped") { !downloads.progress.value.running }
        Thread.sleep(100)
        assertTrue("No alarm", alarm.pauses.isEmpty())
        assertEquals("Paused", downloads.progress.value.note)
    }

    @Test fun resumedRightAfterAPauseEverySongStillComesWhole() {
        val ready = java.util.concurrent.CountDownLatch(1)
        heldBack(ready)
        val downloads = downloads()
        downloads.chooseAlbum(songs("1", "2", "3"))
        until("the others are on their way") { asked.size == 3 }
        downloads.pause()
        downloads.retry()
        ready.countDown()
        until("all are here") { downloads.list.value.done.size == 3 && !downloads.progress.value.running }
        assertTrue("no failure", alarm.pauses.isEmpty())
        assertNull(downloads.progress.value.note)
        for (id in listOf("1", "2", "3")) assertEquals("sound", downloads.fileFor(id)?.readText())
    }

    @Test fun stoppingAllCallsOffTheNextTry() {
        answer = { _, _ -> throw ConnectException("refused") }
        val downloads = downloads()
        downloads.chooseAlbum(songs("1"))
        downloads.failedRound(1)
        downloads.stopAll()
        until("stopped") { downloads.list.value.waiting.isEmpty() && downloads.progress.value.note == "Stopped" }
        downloads.removeAll()
        until("removed") { alarm.cancelled == 2 }
    }

    @Test fun theNextTryWaitsForItsPauseAndTheNetwork() {
        WorkManager.initialize(context, Configuration.Builder().build())
        val work = WorkManager.getInstance(context)
        val alarm = WorkAlarm(context)
        fun waiting() = work.getWorkInfosForUniqueWork("song-downloads").get().filter { !it.state.isFinished }
        alarm.set(NetworkType.CONNECTED, 5)
        alarm.set(NetworkType.UNMETERED, 15)
        until("one is set, the last") { waiting().map { it.initialDelayMillis } == listOf(Duration.ofMinutes(15).toMillis()) }
        assertEquals(NetworkType.UNMETERED, waiting().single().constraints.requiredNetworkType)
        alarm.cancel()
        until("cancelled") { waiting().isEmpty() }
    }

    @Test fun choosingAgainForgetsTheTries() {
        val item = OfflineItem(OfflineKind.ALBUM, "a", "Album")
        val given = DownloadList(waiting = songs("1"), items = listOf(item.copy(songIds = listOf("1"))), tries = mapOf("1" to 5), failedRounds = 3)
        assertNull(DownloadRetry.next(given))
        assertNull("Only checked again", DownloadRetry.next(OfflinePlan.choose(given, item, songs("1"), explicit = false)))
        val again = OfflinePlan.choose(given, item, songs("1"))
        assertEquals("1", DownloadRetry.next(again)?.id)
        assertEquals(0, again.failedRounds)
        assertTrue(OfflinePlan.remove(given, setOf("1")).tries.isEmpty())
    }

    @Test fun aFailedSongThatWasRemovedStaysAway() {
        val list = DownloadList(waiting = songs("2"))
        assertEquals(list, DownloadRetry.failed(list, songs("1").single(), DownloadTrouble.SONG))
    }
}
