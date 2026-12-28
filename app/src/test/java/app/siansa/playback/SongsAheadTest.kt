package app.siansa.playback

import android.app.Application
import app.siansa.data.AppSettings
import app.siansa.playback.TestPhone.Companion.songs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test fun ofThisSongOnlyWhatWentPastTheCacheIsFetchedAgain() {
        start(seconds = 400) { it.copy(preloadWifi = 1) }
        play("z")
        phone.service.streamedPast.note("song:a:raw:", 2_000_000)
        phone.music.play(songs("a", "b", seconds = 400), startMs = 350_000)
        phone.waitFor("b and that part of a to be kept", seconds = 45) { kept("b") && phone.graph.songCache.isCached("song:a:raw:", 2_000_000, 100 * 1024) }
        phone.pass(2.0)
        assertFalse("what the listener skipped isn't", phone.graph.songCache.isCached("song:a:raw:", 3_000_000, 1))
        assertEquals("while a still plays", "a", phone.playing)
    }

    @Test fun partsStreamedOneAfterTheOtherAreOne() {
        val past = StreamedPast()
        for (at in listOf(0L, 104_000L, 210_000L, 5_000_000L)) past.note("a", at)
        assertEquals(listOf(0L..377_935L, 5_000_000L..5_167_935L), past.of("a"))
        assertEquals(emptyList<LongRange>(), past.of("b"))
    }
}
