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

/** The songs after this one are on the phone in time, so they play on when the connection drops. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, shadows = [TestSoundCard::class])
class SongsAheadTest {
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

    /** Whether all of the original of song [id] is on the phone. */
    private fun kept(id: String) = songFullyCached(phone.graph.songCache, "song:$id:raw:")

    @Test fun songsLoadedAheadPlayWithoutAConnection() {
        start(seconds = 100) { it.copy(preloadWifi = 2) }
        play("a", "b", "c", "d")
        phone.waitFor("b and c to be loaded ahead", seconds = 60) { listOf("b", "c").all(::kept) }
        phone.pass(2.0)
        assertEquals("while a still plays", "a", phone.playing)
        phone.flightMode(true)
        for (id in listOf("b", "c")) {
            phone.music.next()
            phone.waitFor(id) { phone.playing == id }
            phone.pass(5.0)
            assertEquals(id, phone.playing)
        }
    }

    @Test fun aSongAddedAsNextIsLoadedAheadToo() {
        start(seconds = 100) { it.copy(preloadWifi = 1) }
        play("a", "b", "c")
        phone.waitFor("b to be loaded ahead", seconds = 30) { kept("b") }
        phone.music.playNext(songs("x", seconds = 100).single())
        phone.waitFor("x to be loaded ahead", seconds = 20) { kept("x") }
        assertEquals("while a still plays", "a", phone.playing)
    }

    @Test fun aSongWhoseStartWentPastTheCacheIsKeptWholeAfterTheNextOne() {
        startPartWayIn(past = true)
        phone.waitFor("b and then a to be kept", seconds = 45) { kept("a").also { if (it) assertTrue("b first", kept("b")) } }
        assertEquals("while a still plays", "a", phone.playing)
    }

    @Test fun whatTheListenerSkippedIsNotFetched() {
        startPartWayIn(past = false)
        phone.waitFor("b to be kept", seconds = 45) { kept("b") }
        phone.pass(5.0)
        assertFalse(kept("a"))
    }

    /** Song a from its middle, with b next; [past]: the player opened a early, as a next song. */
    private fun startPartWayIn(past: Boolean) {
        start(seconds = 100) { it.copy(preloadWifi = 1) }
        play("z", "a", "b")
        phone.graph.songCache.run { listOf("a", "b").forEach { removeResource("song:$it:raw:") } }
        phone.music.play(songs("a", "b", seconds = 100), startMs = 50_000)
        phone.waitFor("a to play") { phone.playing == "a" }
        phone.service.streamedPast.run { if (past) add("a") else remove("a") }
    }
}
