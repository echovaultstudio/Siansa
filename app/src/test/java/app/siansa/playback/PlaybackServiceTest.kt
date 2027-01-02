package app.siansa.playback

import android.app.Application
import android.content.Intent
import app.siansa.log.AppLog
import app.siansa.playback.TestPhone.Companion.songs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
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
import java.util.concurrent.CopyOnWriteArrayList

/** The playback service itself, playing songs from a server: what is heard, what is counted, and what stops it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, shadows = [TestSoundCard::class])
class PlaybackServiceTest {
    private val phone = TestPhone(RuntimeEnvironment.getApplication())
    private val server get() = phone.server
    private val said = CopyOnWriteArrayList<String>()
    private val listening = CoroutineScope(Dispatchers.Unconfined).also { scope -> scope.launch { phone.music.notices.collect { said += it } } }

    @After fun close() {
        listening.cancel()
        phone.close()
    }

    private fun waitForSong(id: String) = phone.waitFor("$id to play") { phone.playing == id }

    /** Whether a listen of [id] counted, on the server. */
    private fun counted(id: String) = "scrobble $id played" in server.asked

    private fun heardMs(id: String) = runBlocking { phone.graph.history.recent(10) }.firstOrNull { it.id == id }?.listenedMs

    @Test fun aListPlaysToItsEndAndEachSongCounts() {
        server.seconds = 40
        phone.music.play(songs("a", "b", seconds = 40))
        waitForSong("a")
        assertFalse("Not before it was heard", counted("a"))
        phone.waitFor("b to follow by itself", seconds = 60) { phone.playing == "b" }
        phone.waitFor("a to count") { counted("a") }
        phone.waitFor("the end", seconds = 60) { !phone.state.isPlaying }
        phone.waitFor("b to count") { counted("b") }
        phone.waitFor("how long a was heard") { (heardMs("a") ?: 0) > 38_000 }
        // Not how often: the player and the loading ahead can both start on b at the same moment.
        assertEquals("As the original files", setOf("stream a raw", "stream b raw"), server.asked.filter { it.startsWith("stream") }.toSet())
    }

    @Test fun aSongLeftEarlyDoesNotCount() {
        server.seconds = 40
        phone.music.play(songs("a", "b", seconds = 40))
        waitForSong("a")
        phone.pass(3.0)
        phone.music.next()
        waitForSong("b")
        phone.waitFor("the server to hear of b") { "scrobble b now" in server.asked }
        phone.pass(2.0)
        assertFalse(counted("a"))
        val heard = heardMs("a") ?: -1
        assertTrue("Heard for about 3 s, not $heard ms", heard in 2_000..5_000)
    }

    @Test fun timeSpentPausedIsNotTimeHeard() {
        server.seconds = 40
        phone.music.play(songs("a", "b", seconds = 40))
        waitForSong("a")
        phone.pass(2.0)
        phone.music.pause()
        phone.pass(30.0)
        assertNull("Paused, it stays paused", phone.playing)
        phone.music.next()
        phone.music.togglePlay()
        waitForSong("b")
        phone.pass(2.0)
        assertFalse(counted("a"))
        val heard = heardMs("a") ?: -1
        assertTrue("Heard for about 2 s, not $heard ms", heard in 1_000..4_000)
    }

    @Test fun aSongThePhoneCannotReadPlaysConvertedByTheServer() {
        server.undecodable += "a"
        phone.music.play(songs("a", "b"))
        waitForSong("a")
        assertEquals(listOf("stream a raw", "stream a opus"), server.asked.filter { it.startsWith("stream a") })
        assertEquals("Nothing to tell: it plays", emptyList<String>(), said)
    }

    @Test fun aSongTheServerDoesNotHaveIsPassedOverAndSaid() {
        server.refuses["a"] = 404
        phone.music.play(songs("a", "b"))
        waitForSong("b")
        phone.pass(1.0)
        assertEquals(1, said.size)
        assertTrue(said.single(), "Song a" in said.single() && said.single().endsWith("Playing the next one."))
        assertFalse(counted("a"))
    }

    private fun givenUp(event: String) = AppLog.recent.snapshot().filter { it.event == event }.map { it.fields }

    @Test fun aSongWithoutASoundIsGivenUpSaidAndTheNextOnePlays() {
        server.seconds = 60
        phone.music.play(songs("a", "b", seconds = 60))
        waitForSong("a")
        phone.pass(5.0)
        TestSoundCard.stuck(true)
        phone.waitFor("a to be given up", seconds = 60) { phone.state.current?.id == "b" }
        TestSoundCard.stuck(false)
        phone.pass(6.0)
        assertEquals(listOf("Couldn't play Song a. Playing the next one."), said)
        assertEquals("b", phone.playing)
        assertTrue("b moves on", phone.music.positionMs() > 3_000)
        assertTrue("The server's Opus was tried", "stream a opus" in server.asked)
        val told = givenUp("playback.recovery_failed").last()
        assertEquals("stuck", told["reason"])
        assertEquals("loaded_but_silent", told["stall"])
        assertEquals("transcode_opus + restart_decoder", told["tried"])
        assertEquals(2, told["attempts"])
        assertEquals("opus", told["played_as"])
    }

    @Test fun aSongThatPlaysAgainGetsAllItsRescuesTheNextTime() {
        server.seconds = 120
        phone.music.play(songs("a", "b", seconds = 120))
        waitForSong("a")
        phone.pass(5.0)
        fun restarts() = AppLog.recent.snapshot().count { it.event == "playback.recovery" && it.fields["action"] == "restart_decoder" }
        repeat(3) {
            val before = restarts()
            TestSoundCard.stuck(true)
            phone.waitFor("a rescue of its decoder", seconds = 30) { restarts() > before }
            TestSoundCard.stuck(false)
            phone.pass(8.0)
            assertEquals("a", phone.playing)
        }
        assertEquals(emptyList<String>(), said)
    }

    @Test fun aStuckSoundOutputStopsTheMusicAfterThreeSongs() {
        server.seconds = 60
        phone.music.play(songs("a", "b", "c", "d", "e", seconds = 60))
        waitForSong("a")
        phone.pass(5.0)
        TestSoundCard.stuck(true)
        phone.waitFor("the music to stop", seconds = 200) { said.size == 3 }
        phone.pass(30.0)
        assertEquals("Couldn't play the last 3 songs, so the music stopped.", said.last())
        assertEquals("c", phone.state.current?.id)
        assertEquals(3, said.size)
        assertNull(phone.playing)

        TestSoundCard.stuck(false)
        phone.music.togglePlay()
        phone.waitFor("Play to work again") { phone.playing == "c" }
    }

    @Test fun aSongNothingCanDecodeIsPassedOverAndSaid() {
        server.mp3 += "a"
        phone.music.play(songs("a", "b"))
        waitForSong("b")
        phone.pass(1.0)
        assertEquals(listOf("Couldn't play Song a. Playing the next one."), said)
        assertEquals(listOf("stream a raw", "stream a opus"), server.asked.filter { it.startsWith("stream a") }.distinct())
        assertEquals("unsupported_format", givenUp("playback.unsupported_format").last()["reason"])
    }

    @Test fun aSongNothingCouldDecodeIsLookedAtAfreshWhenChosenAgain() {
        server.mp3 += "a"
        phone.music.play(songs("a"))
        phone.waitFor("it to be said") { said.isNotEmpty() }
        phone.pass(1.0)
        phone.music.togglePlay()
        phone.pass(2.0)
        assertEquals("Play on the same load says it again, and isn't silent", listOf("Couldn't play Song a.", "Couldn't play Song a."), said)
        server.mp3 -= "a"
        phone.music.play(songs("a"))
        waitForSong("a")
        phone.pass(2.0)
        assertEquals("a", phone.playing)
        assertEquals(2, said.size)
    }

    private val gone = "Can't reach your music server. The music goes on when it's back."

    /** A song of ten minutes playing, in flight mode from its third second: the first minute or so is loaded. */
    private fun longSongInFlightMode() {
        server.seconds = 600
        phone.music.play(songs("a", seconds = 600))
        waitForSong("a")
        phone.pass(3.0)
        phone.flightMode(true)
    }

    @Test fun withNoConnectionItSaysSoWithinSecondsOfRunningDry() {
        longSongInFlightMode()
        phone.pass(5.0)
        assertEquals("What's loaded plays on", "a", phone.playing)
        assertEquals(emptyList<String>(), said)
        phone.music.seekTo(550_000)
        phone.waitFor("it to be said", seconds = 5) { said.isNotEmpty() }
        phone.pass(30.0)
        assertEquals("Said once", listOf(gone), said)
        assertNull("The loaded start of the song isn't played as if it were that spot", phone.playing)
        phone.flightMode(false)
        phone.waitFor("a to carry on") { phone.playing == "a" }
        assertTrue("From where it was left, not ${phone.music.positionMs()}", phone.music.positionMs() in 549_000..552_000)
    }

    @Test fun draggingTheBarDoesNotPutTheMessageOff() {
        longSongInFlightMode()
        // As fast as someone looking for a spot that plays: the player never gets to give up between two of them.
        for (spot in listOf(540_000L, 570_000L, 340_000L, 520_000L, 560_000L)) {
            phone.music.seekTo(spot)
            phone.pass(2.0)
        }
        assertEquals(listOf(gone), said)
        // The connection is back while the player still tries by itself, before it gave up.
        phone.flightMode(false)
        phone.waitFor("a to carry on") { phone.playing == "a" }
        val size = 44 + 600 * 16_000
        val from = server.from.last { it > 0 }
        assertTrue("The sound of the last spot, not from byte $from of $size", from in (558 * 16_000)..(562 * 16_000))
    }

    @Test fun theSleepTimerStopsAtTheSongsEnd() {
        phone.music.play(songs("a", "b"))
        waitForSong("a")
        phone.graph.sleepTimer.startEndOfSong()
        phone.pass(5.0)
        assertEquals("Plays on until then", "a", phone.playing)
        phone.waitFor("the music to stop") { !phone.state.isPlaying }
        phone.pass(5.0)
        assertNull("And b never starts", phone.playing)
        assertNull("The timer is done", phone.graph.sleepTimer.state.value)

        phone.music.togglePlay()
        phone.waitFor("play to work again") { phone.state.isPlaying }
        phone.pass(1.0)
        assertEquals("At its full level", 1f, phone.service.sleepLevel)
    }

    @Test fun theQueueAndItsPlaceAreKeptForLater() {
        phone.music.play(songs("a", "b", "c"), startIndex = 1)
        waitForSong("b")
        phone.pass(12.0)
        phone.waitFor("the queue to be kept") { phone.graph.lastQueue.load() != null }
        val kept = phone.graph.lastQueue.load()!!
        assertEquals(listOf("a", "b", "c"), kept.songs.map { it.id })
        assertEquals("b", kept.songs[kept.index].id)
        assertTrue("Some way into it, not at ${kept.positionMs}", kept.positionMs in 5_000..14_000)
    }

    @Test fun swipingTheAppAwayEndsItOnlyWhenNothingPlays() {
        phone.music.play(songs("a", "b"))
        waitForSong("a")
        phone.service.onTaskRemoved(Intent())
        assertFalse("The music plays on", shadowOf(phone.service).isStoppedBySelf)
        phone.music.pause()
        phone.waitFor("the pause") { !phone.state.isPlaying }
        phone.service.onTaskRemoved(Intent())
        assertTrue(shadowOf(phone.service).isStoppedBySelf)
    }
}
