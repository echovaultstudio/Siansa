package app.siansa.playback

import android.app.Application
import android.content.ComponentName
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import app.siansa.AppGraph
import app.siansa.data.Book
import app.siansa.data.BookProgress
import app.siansa.net.Episode
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** Carrying on with a book takes the newest place, and never writes an older one over it on Audiobookshelf. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BookPlayerPlaceTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val graph = AppGraph(app)
    private val server = FakeShelf()
    private val audio = FakeAudio()
    private val session = MediaSession.Builder(app, audio).setId("book-place-test").build()
    private val player = BookPlayer(graph, app) { session.token }
    private val book = Book(id = "b1", title = "The Tide Keeper", durationSec = LENGTH)

    /** The address alone: a password or token needs the phone's key store, which a unit test doesn't have. */
    @Before fun signIn() {
        // The music's player isn't here: it's only told to pause.
        shadowOf(app).declareComponentUnbindable(ComponentName(app, PlaybackService::class.java))
        graph.settings.save(graph.settings.current.copy(audiobookshelfUrl = server.url))
    }

    @After fun close() {
        player.stop()
        shadowOf(Looper.getMainLooper()).idle()
        session.release()
        server.close()
        graph.history.close()
    }

    private fun until(what: String, done: () -> Boolean) {
        val end = System.nanoTime() + 5_000_000_000
        while (!done()) {
            assertTrue("$what. Server: ${server.asked}, player at ${player.state.value}", System.nanoTime() < end)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }
    private fun pass(sec: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(sec))
    private fun loaded() = until("The book plays") { audio.isPlaying }
    private fun near(what: String, expected: Double, actual: Double) = assertEquals(what, expected, actual, 40.0)
    private fun play() {
        player.playOrToggle(book)
        loaded()
    }
    private fun pauseSaved() {
        val before = server.writes.size
        player.togglePlay()
        until("The pause is saved") { server.writes.size > before && !player.state.value.playing }
    }

    @Test fun continuingStartsAtTheServersPlaceNotTheRememberedOne() {
        graph.books.noteProgress(BookProgress("b1", currentSec = 3600.0, durationSec = LENGTH.toDouble(), updatedAt = 1))
        server.at = 10_800.0
        play()
        near("starts", 10_800.0, audio.sec())
        pass(20)
        until("It syncs") { server.writes.isNotEmpty() }
        near("the first place sent", 10_800.0, server.writes.first())
    }

    @Test fun aStartStoppedOnceItsSessionIsOpenClosesIt() {
        player.playOrToggle(book)
        // The session comes while the main thread, where the book would start, is busy.
        val end = System.nanoTime() + 5_000_000_000
        while (server.asked.none { "/play" in it } && System.nanoTime() < end) Thread.sleep(5)
        Thread.sleep(300)
        player.stop()
        until("Its session is closed") { server.asked.any { "/api/session/s1/close" in it } }
        assertEquals(false, audio.isPlaying)
    }

    @Test fun aChosenChapterStartsThere() {
        server.at = 10_800.0
        player.play(book, 600.0)
        loaded()
        near("starts", 600.0, audio.sec())
    }

    @Test fun anEpisodeStartsAtItsOwnPlace() {
        server.at = 900.0
        player.playEpisode(Book(id = "p1", title = "Night Shift", podcast = true), Episode("e1", "p1", "One", null, 0L, LENGTH, null, null))
        loaded()
        near("starts", 900.0, audio.sec())
        pauseSaved()
        near("saved", 900.0, server.writes.last())
    }

    @Test fun aPodcastRemembersWhichEpisodeIsPlaying() {
        fun remembered() = graph.books.progress.value["p1"]
        server.at = 900.0
        player.playEpisode(Book(id = "p1", title = "Night Shift", podcast = true), Episode("e1", "p1", "One", null, 0L, LENGTH, null, null))
        loaded()
        until("It's noted at the start") { remembered()?.episodeId == "e1" }
        pauseSaved()
        assertEquals("and when it pauses", "e1", remembered()?.episodeId)
        // Another episode takes over: the place of the first is still the first's.
        player.playEpisode(Book(id = "p1", title = "Night Shift", podcast = true), Episode("e2", "p1", "Two", null, 0L, LENGTH, null, null))
        assertEquals("e1", remembered()?.episodeId)
        until("Then the second") { remembered()?.episodeId == "e2" }
        player.play(book, null)
        until("A book has none") { graph.books.progress.value["b1"] != null }
        assertEquals(null, graph.books.progress.value["b1"]?.episodeId)
    }

    @Test fun listenedOnElsewhereWhilePausedItGoesThere() {
        server.at = 3600.0
        play()
        pauseSaved()
        pass(120)
        server.at = 10_800.0
        val before = server.writes.size
        audio.play() // from the headphones, past the app
        until("It goes to the other device's place") { audio.sec() > 10_000 }
        pass(20)
        until("It syncs") { server.writes.size > before }
        near("the first place sent after it", 10_800.0, server.writes[before])
    }

    @Test fun pausedWithNothingNewElsewhereItStays() {
        server.at = 3600.0
        play()
        pauseSaved()
        pass(120)
        val before = server.writes.size
        player.togglePlay()
        until("It syncs") { server.writes.size > before }
        near("plays on", 3600.0, audio.sec())
        near("sent", 3600.0, server.writes.last())
    }

    private fun leftPausedWhileListenedOnElsewhere() {
        server.at = 3600.0
        play()
        pauseSaved()
        pass(120)
        server.at = 10_800.0
        server.writes.clear()
        server.asked.clear()
    }
    private fun asked() = server.asked.any { it.startsWith("GET /api/me/progress/b1") }

    @Test fun stoppedAfterListeningOnElsewhereTheNewerPlaceStays() {
        leftPausedWhileListenedOnElsewhere()
        player.stop()
        until("It asks first") { asked() }
        until("Its session is closed all the same") { server.asked.any { "/api/session/s1/close" in it } }
        Thread.sleep(200)
        assertEquals(emptyList<Double>(), server.writes)
    }

    @Test fun anotherBookStartedAfterListeningOnElsewhereTheNewerPlaceStays() {
        leftPausedWhileListenedOnElsewhere()
        player.play(book.copy(id = "b2", title = "Another"), 0.0)
        until("It asks first") { asked() }
        loaded()
        Thread.sleep(200)
        assertEquals(emptyList<Double>(), server.writes)
    }

    @Test fun stoppedAfterAPauseWithNothingNewElsewhereItIsSaved() {
        server.at = 3600.0
        play()
        pauseSaved()
        pass(120)
        server.writes.clear()
        player.stop()
        until("It's saved") { server.writes.isNotEmpty() }
        near("saved", 3600.0, server.writes.single())
    }

    @Test fun aPlaceChosenWhilePausedStays() {
        server.at = 3600.0
        play()
        pauseSaved()
        pass(120)
        server.at = 10_800.0
        player.seekTo(600.0)
        player.togglePlay()
        until("It plays") { player.state.value.playing }
        pass(20)
        until("It syncs") { server.at < 1000 }
        near("plays on", 600.0, audio.sec())
    }

    @Test fun aServerThatCantBeAskedIsntWrittenTo() {
        server.at = 3600.0
        play()
        pauseSaved()
        pass(120)
        server.at = 10_800.0
        server.progressFails = true
        val asked = server.asked.size
        player.togglePlay()
        until("It asks") { server.asked.size > asked }
        pass(5)
        near("untouched", 10_800.0, server.at)
        server.progressFails = false
        pass(12)
        until("It goes there once it can ask") { audio.sec() > 10_000 }
    }

    /** Also once the server's progress is read again, which sends what still waits. */
    @Test fun pausedFromTheHeadphonesThenListenedOnElsewhereTheNewerPlaceStays() {
        server.at = 3600.0
        play()
        audio.seekTo(3_607_000)
        audio.pause()
        until("The pause is saved") { server.writes.isNotEmpty() }
        near("saved", 3607.0, server.writes.last())
        pass(120)
        server.at = 10_800.0
        server.writes.clear()
        player.stop()
        until("It asks first") { asked() }
        Thread.sleep(200)
        runBlocking(Dispatchers.IO) { graph.books.refreshProgress(force = true) }
        assertEquals(emptyList<Double>(), server.writes)
    }

    /** The server couldn't be asked as it went on, and it was paused again right away: the pause's own look counts. */
    @Test fun listenedOnElsewhereAndPausedAgainSoonTheNewerPlaceStays() {
        leftPausedWhileListenedOnElsewhere()
        server.progressFails = true
        player.togglePlay()
        until("It asks and gets no place") { server.refused > 0 }
        pass(5)
        server.progressFails = false
        player.togglePlay()
        // An answer takes a moment: a jump in the very millisecond of the pause isn't seen by Media3's controller. Only
        // the clock moves here, so the answer can't be handled before it has.
        ShadowSystemClock.advanceBy(Duration.ofSeconds(1))
        until("It goes there while paused") { audio.sec() > 10_000 && !player.state.value.playing }
        pass(120)
        player.togglePlay()
        until("It plays") { player.state.value.playing }
        pass(20)
        until("It syncs") { server.writes.isNotEmpty() }
        near("the first place sent", 10_800.0, server.writes.first())
    }

    /** Its own place couldn't be compared as it opened: it is once the server answers, and the place further on counts. */
    @Test fun aPlaceThatWaitedIsComparedOnceTheServerAnswers() {
        graph.bookPlaces.startHere("b1", null)
        graph.bookPlaces.reached("b1", 100.0, LENGTH.toDouble())
        server.at = 10_800.0
        server.progressFails = true
        play()
        near("starts from its own", 100.0, audio.sec())
        pass(40)
        assertEquals("nothing sent unasked", emptyList<Double>(), server.writes)
        server.progressFails = false
        pass(16)
        until("It goes to the place further on") { audio.sec() > 10_000 }
    }

    /** Another login set up while a book plays: its place still goes to where it was started. */
    @Test fun aPlayingBooksPlaceStaysWithItsLogin() {
        server.at = 3600.0
        play()
        val other = FakeShelf()
        graph.settings.save(graph.settings.current.copy(audiobookshelfUrl = other.url))
        val theirs = BookProgress("b1", currentSec = 60.0, durationSec = LENGTH.toDouble(), updatedAt = 1)
        graph.books.noteProgress(theirs)
        pauseSaved()
        near("saved", 3600.0, server.writes.last())
        assertEquals("the screens keep the other's", theirs, graph.books.progress.value["b1"])
        player.stop()
        until("Its session is closed") { server.asked.any { "/api/session/s1/close" in it } }
        assertEquals(emptyList<String>(), other.asked.filter { "GET" !in it })
        other.close()
    }

    /** The player's menu marks it for who listens; the book's page for who is set up. */
    @Test fun markedFinishedFromThePlayerItsForItsLogin() {
        play()
        val other = FakeShelf()
        graph.settings.save(graph.settings.current.copy(audiobookshelfUrl = other.url))
        fun marked(shelf: FakeShelf) = shelf.asked.count { it.startsWith("PATCH /api/me/progress/b1") }
        graph.books.noteProgress(BookProgress("b1", currentSec = 0.0, durationSec = LENGTH.toDouble(), finished = true, updatedAt = 1))
        assertEquals("the other has finished it, who listens hasn't", false, player.loadedProgress()?.finished)
        graph.settings.save(graph.settings.current.copy(audiobookshelfUrl = server.url))
        assertEquals("also back at their own login, before it's read again", false, player.loadedProgress()?.finished)
        graph.settings.save(graph.settings.current.copy(audiobookshelfUrl = other.url))
        player.markLoadedFinished(true)
        until("It's marked where it was started") { marked(server) == 1 }
        assertEquals(0, marked(other))
        player.markFinished(book, true)
        until("The page's goes to the other") { marked(other) == 1 }
        assertEquals(1, marked(server))
        other.close()
    }

    @Test fun aSessionTheServerForgotStillSavesThePlace() {
        server.at = 3600.0
        play()
        server.sessionsGone = true
        pauseSaved()
        assertTrue(server.asked.any { it.startsWith("PATCH /api/me/progress/b1") })
    }

    @Test fun stoppedWhileItOpensItNeitherPlaysNorSends() {
        server.at = 10_800.0
        server.slowMs = 300
        player.playOrToggle(book)
        player.stop()
        until("The session opens") { server.asked.any { it.contains("/play") } }
        until("The session nothing played in is closed") { server.asked.any { it.contains("/api/session/s1/close") } }
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(emptyList<Double>(), server.writes)
        assertTrue(!audio.isPlaying)
        assertEquals(null, player.state.value.book)
    }

    /** As much of Audiobookshelf as a book needs: one listener's place, written by a session or straight. */
    private class FakeShelf {
        private val socket = ServerSocket(0, 20, InetAddress.getLoopbackAddress())
        val url = "http://127.0.0.1:${socket.localPort}"
        @Volatile var at = 0.0
        @Volatile var progressFails = false
        /** How often it was asked for the place and didn't give it. */
        @Volatile var refused = 0
        @Volatile var sessionsGone = false
        @Volatile var slowMs = 0L
        val writes = CopyOnWriteArrayList<Double>()
        val asked = CopyOnWriteArrayList<String>()

        init {
            thread(isDaemon = true) {
                while (!socket.isClosed) runCatching { socket.accept() }.onSuccess { s -> thread(isDaemon = true) { runCatching { s.use(::answer) } } }
            }
        }

        private fun answer(s: Socket) {
            val input = s.getInputStream().buffered()
            fun line() = buildString { while (true) { val c = input.read(); if (c < 0 || c == '\n'.code) break; if (c != '\r'.code) append(c.toChar()) } }
            val request = line().substringBeforeLast(" ")
            var length = 0
            while (true) { val h = line(); if (h.isEmpty()) break; if (h.startsWith("content-length:", ignoreCase = true)) length = h.substringAfter(":").trim().toInt() }
            val body = String(input.readNBytes(length))
            asked += request
            val (code, reply) = reply(request, body)
            s.getOutputStream().write("HTTP/1.1 $code X\r\nContent-Type: application/json\r\nContent-Length: ${reply.length}\r\nConnection: close\r\n\r\n$reply".toByteArray())
        }

        private fun write(body: String) {
            at = Regex("\"currentTime\":([0-9.E]+)").find(body)!!.groupValues[1].toDouble()
            writes += at
        }

        private fun reply(request: String, body: String): Pair<Int, String> = when {
            "/login" in request -> 200 to """{"user":{"token":"t"}}"""
            "/play" in request -> {
                Thread.sleep(slowMs)
                200 to """{"id":"s1","startTime":$at,"duration":$LENGTH,"audioTracks":[{"startOffset":0,"duration":$LENGTH,"contentUrl":"/f1"}]}"""
            }
            "/api/session/" in request -> if (sessionsGone) 404 to "{}" else { if (body != "{}") write(body); 200 to "{}" }
            request.startsWith("PATCH") -> { write(body); 200 to "{}" }
            "/api/me/progress/" in request -> if (progressFails) { refused++; 500 to "{}" } else 200 to """{"currentTime":$at,"duration":$LENGTH,"isFinished":false,"lastUpdate":1}"""
            else -> 404 to "{}"
        }

        fun close() = socket.close()
    }

    /** A player with no sound: it keeps what it's told, and stays where it's put. */
    @OptIn(UnstableApi::class)
    private class FakeAudio : SimpleBasePlayer(Looper.getMainLooper()) {
        private var items = emptyList<MediaItem>()
        private var playing = false
        private var ready = false
        private var at = 0L

        fun sec() = at / 1000.0

        override fun getState(): State = State.Builder()
            .setAvailableCommands(Player.Commands.Builder().addAllCommands().build())
            .setPlaylist(items.mapIndexed { i, item -> MediaItemData.Builder("$i").setMediaItem(item).setDurationUs(LENGTH * 1_000_000L).setIsSeekable(true).build() })
            .setPlaybackState(if (items.isEmpty() || !ready) Player.STATE_IDLE else Player.STATE_READY)
            .setPlayWhenReady(playing, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setPlaybackParameters(PlaybackParameters.DEFAULT)
            .setContentPositionMs(at)
            .build()

        private fun done(change: () -> Unit): ListenableFuture<*> { change(); return Futures.immediateVoidFuture() }
        override fun handleSetMediaItems(mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long) = done { items = mediaItems.toList(); at = startPositionMs }
        override fun handleRemoveMediaItems(fromIndex: Int, toIndex: Int) = done { items = emptyList(); at = 0 }
        override fun handlePrepare() = done { ready = true }
        override fun handleStop() = done { ready = false }
        override fun handleSetPlayWhenReady(playWhenReady: Boolean) = done { playing = playWhenReady }
        override fun handleSetPlaybackParameters(playbackParameters: PlaybackParameters) = done { }
        override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int) = done { at = positionMs }
    }

    private companion object {
        const val LENGTH = 40_000
    }
}
