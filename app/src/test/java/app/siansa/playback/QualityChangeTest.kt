package app.siansa.playback

import android.app.Application
import app.siansa.data.AppSettings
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

/** What the player asks the server for: the quality that's chosen, also when it changes mid-song. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, shadows = [TestSoundCard::class])
class QualityChangeTest {
    private var started: TestPhone? = null
    private val phone get() = started!!
    private val server get() = phone.server

    @After fun close() = started?.close() ?: Unit

    private fun start(seconds: Int = 40, change: (AppSettings) -> AppSettings = { it }) {
        started = TestPhone(RuntimeEnvironment.getApplication(), change)
        server.seconds = seconds
    }

    private fun play(vararg ids: String) {
        phone.music.play(songs(*ids, seconds = server.seconds))
        phone.waitFor("${ids[0]} to play") { phone.playing == ids[0] }
    }

    private fun set(change: (AppSettings) -> AppSettings) = phone.graph.settings.save(change(phone.graph.settings.current))

    /** Whether the original of song [id] is on the phone. */
    private fun kept(id: String) = "song:$id:raw:" in phone.graph.songCache.keys

    private fun streams() = server.asked.filter { it.startsWith("stream") }

    @Test fun aNewWifiQualityIsHeardAtOnceFromTheSamePlace() {
        start { it.copy(preloadWifi = 0) }
        play("a", "b")
        phone.pass(10.0)
        set { it.copy(transcodeWifiKbps = 160) }
        phone.waitFor("a to be asked for again as Opus") { "stream a opus" in streams() }
        phone.waitFor("a to play on") { phone.playing == "a" }
        val at = phone.music.positionMs()
        assertTrue("carries on at about 10 s, not $at ms", at in 9_000..13_000)
        phone.waitFor("b", seconds = 60) { phone.playing == "b" }
        // The player may have had the original of b already: it's asked for again, and that's what plays.
        assertEquals("the next one comes at the new quality too: ${streams()}", "stream b opus", streams().last { it.startsWith("stream b") })
    }

    @Test fun aPausedSongStaysPausedWhenTheQualityChanges() {
        start { it.copy(preloadWifi = 0) }
        play("a")
        phone.pass(5.0)
        phone.music.togglePlay()
        phone.waitFor("the pause") { !phone.state.isPlaying }
        val at = phone.music.positionMs()
        set { it.copy(transcodeWifiKbps = 160) }
        phone.waitFor("a to be asked for again as Opus") { "stream a opus" in streams() }
        phone.pass(3.0)
        assertFalse(phone.state.isPlaying)
        // The server starts a converted song on a whole second.
        val now = phone.music.positionMs()
        assertTrue("the same place, $at ms, not $now ms", now in at - 1_050..at + 200)
        phone.music.togglePlay()
        phone.waitFor("a to play on") { phone.playing == "a" }
    }

    @Test fun theMobileQualityChangesNothingOnWifi() {
        start { it.copy(preloadWifi = 0) }
        play("a")
        phone.pass(3.0)
        val before = streams()
        set { it.copy(transcodeMobileKbps = 96) }
        phone.pass(5.0)
        assertEquals(before, streams())
        assertEquals("a", phone.playing)
    }

    @Test fun aFileThePhoneCantOpenComesConvertedFromTheStart() {
        start()
        phone.music.play(songs("w", seconds = 40).map { it.copy(suffix = "wma") })
        phone.waitFor("w to play") { phone.playing == "w" }
        assertEquals(setOf("stream w opus"), streams().toSet())
    }

    @Test fun withTheSongCacheOffAPlayedSongIsNotKept() {
        start(seconds = 20) { it.copy(songCacheMb = 0) }
        play("a", "b", "c")
        phone.waitFor("b", seconds = 40) { phone.playing == "b" }
        phone.waitFor("a to be gone") { !kept("a") }
        assertTrue("b is, while it plays", kept("b"))
    }
}
