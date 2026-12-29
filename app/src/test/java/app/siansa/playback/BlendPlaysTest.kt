package app.siansa.playback

import android.app.Application
import android.os.SystemClock
import app.siansa.data.AppSettings
import app.siansa.data.Song
import app.siansa.playback.TestPhone.Companion.songs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A crossfade in the real player: two songs at once, by the test's clock, and what happens when it's disturbed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, shadows = [TestSoundCard::class])
class BlendPlaysTest {
    private var started: TestPhone? = null
    private val phone get() = started!!
    private var since = 0L

    @After fun close() = started?.close() ?: Unit

    private fun play(list: List<Song> = songs("a", "b", "c", seconds = LENGTH), change: (AppSettings) -> AppSettings = { it }) {
        started = TestPhone(RuntimeEnvironment.getApplication()) { change(it.copy(crossfade = CrossfadeMode.FIXED, crossfadeSeconds = FADE)) }
        phone.server.seconds = LENGTH
        phone.music.play(list)
        phone.waitFor("a to play") { phone.playing == "a" }
        since = SystemClock.elapsedRealtime()
    }

    private fun waitForSong(id: String): Double {
        phone.waitFor("$id to play", seconds = 60) { phone.playing == id }
        return (SystemClock.elapsedRealtime() - since) / 1000.0
    }

    private fun assertAbout(what: String, expected: Double, real: Double) = assertEquals("$what (s)", expected, real, 1.5)

    @Test fun theNextSongComesInBeforeTheLastOneEnds() {
        play()
        val b = waitForSong("b")
        assertTrue("b comes in during a's last ${FADE + 3} s, not at $b s", b in LENGTH - FADE - 3.0..LENGTH - FADE + 1.0)
        val c = waitForSong("c")
        assertAbout("each blend saves its length", (LENGTH - FADE).toDouble(), c - b)
        for (id in listOf("a", "b")) phone.waitFor("$id to count") { "scrobble $id played" in phone.server.asked }
    }

    @Test fun withoutCrossfadeSongsFollowEachOther() {
        play { it.copy(crossfade = CrossfadeMode.OFF) }
        assertAbout("b starts at a's end", LENGTH.toDouble(), waitForSong("b"))
    }

    @Test fun nextDuringABlendGoesToTheSongAfter() {
        play()
        waitForSong("b")
        phone.pass(3.0)
        phone.music.next()
        val at = waitForSong("c")
        phone.pass(4.0)
        assertEquals("c", phone.playing)
        assertTrue("c plays from its start: ${phone.music.positionMs()} ms", phone.music.positionMs() in 3_000..6_000)
        assertTrue(at < LENGTH)
        // And nothing of the broken-off blend is left: c plays to its end.
        phone.waitFor("the end", seconds = 60) { !phone.state.isPlaying }
        assertAbout("the end", at + LENGTH, (SystemClock.elapsedRealtime() - since) / 1000.0)
    }

    @Test fun pausingDuringABlendStopsBothAndPlayCarriesOn() {
        play()
        waitForSong("b")
        phone.pass(3.0)
        phone.music.togglePlay()
        phone.waitFor("the pause") { !phone.state.isPlaying }
        phone.pass(1.0)
        val at = phone.music.positionMs()
        phone.pass(10.0)
        assertEquals("b", phone.state.current?.id)
        assertEquals("nothing moves while paused", at, phone.music.positionMs())
        phone.music.togglePlay()
        phone.waitFor("b to play on") { phone.playing == "b" }
        waitForSong("c")
    }

    @Test fun aSongOnRepeatDoesNotBlendIntoTheNext() {
        play()
        repeat(3) { if (phone.state.repeatMode != androidx.media3.common.Player.REPEAT_MODE_ONE) { phone.music.cycleRepeat(); phone.pass(0.5) } }
        phone.pass(LENGTH + 5.0)
        assertEquals("a", phone.playing)
        assertFalse("${phone.music.positionMs()}", phone.music.positionMs() > 10_000)
    }

    private companion object {
        const val LENGTH = 40
        const val FADE = 6
    }
}
