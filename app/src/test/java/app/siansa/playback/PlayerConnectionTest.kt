package app.siansa.playback

import android.app.Application
import androidx.media3.common.Player
import app.siansa.playback.TestPhone.Companion.songs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList

/** The queue as the app's buttons change it, in the real player: what plays, and what comes after it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, shadows = [TestSoundCard::class])
class PlayerConnectionTest {
    private val phone = TestPhone(RuntimeEnvironment.getApplication())
    private val music get() = phone.music
    private val said = CopyOnWriteArrayList<String>()
    private val listening = CoroutineScope(Dispatchers.Unconfined).also { scope -> scope.launch { music.notices.collect { said += it } } }

    @After fun close() {
        listening.cancel()
        phone.close()
    }

    private fun song(id: String) = songs(id).single()

    /** The queue with the song playing in brackets: "a [b] c". */
    private fun queue() = phone.state.queue.withIndex().joinToString(" ") { (i, s) -> if (i == phone.state.index) "[${s.id}]" else s.id }

    private fun expect(queue: String) {
        phone.waitFor("the queue to be $queue, not ${queue()}") { queue() == queue }
        phone.pass(0.2)
        assertEquals("And it stays so", queue, queue())
    }

    private fun playing(vararg ids: String, from: Int = 0) {
        music.play(songs(*ids), startIndex = from)
        phone.waitFor("${ids[from]} to play") { phone.playing == ids[from] }
    }

    @Test fun theWholeListIsQueuedFromTheSongPicked() {
        playing("a", "b", "c", from = 1)
        expect("a [b] c")
        assertEquals("One is still to come", 1, phone.state.left)
    }

    @Test fun aSongToPlayNextComesFirst() {
        playing("a", "b")
        music.playNext(song("x"))
        expect("[a] x b")
        music.playNext(song("y"))
        expect("[a] y x b")
        music.next()
        phone.waitFor("y to play") { phone.playing == "y" }
    }

    @Test fun anAlbumToPlayNextKeepsItsOrder() {
        playing("a", "b")
        assertEquals(2, music.playNext(songs("x", "y")))
        expect("[a] x y b")
    }

    @Test fun songsAddedToTheQueueWaitTheirTurn() {
        playing("a", "b")
        music.addToQueue(song("x"))
        music.addToQueue(songs("y", "z"))
        expect("[a] x y z b")
    }

    @Test fun withNothingPlayingTheyStart() {
        music.addToQueue(song("x"))
        phone.waitFor("x to play") { phone.playing == "x" }
        music.stop()
        expect("")
        music.playNext(songs("y", "z"))
        phone.waitFor("y to play") { phone.playing == "y" }
        expect("[y] z")
    }

    @Test fun removingTheSongPlayingGoesOnWithTheNext() {
        playing("a", "b", "c")
        music.removeFromQueue(2)
        expect("[a] b")
        music.removeFromQueue(7)
        expect("[a] b")
        music.removeFromQueue(0)
        phone.waitFor("b to play") { phone.playing == "b" }
        expect("[b]")
    }

    @Test fun severalSongsAreSaidGoneOnceTheyAre() {
        playing("a", "b", "c", "d")
        var told = 0
        music.removeFromQueue(listOf(1, 3)) { told++ }
        expect("[a] c")
        music.removeFromQueue(listOf(8)) { told++ }
        expect("[a] c")
        assertEquals("told each time, also with nothing left to take out", 2, told)
    }

    @Test fun removeTappedAgainBeforeThePlayerIsReachedTakesNoOtherSong() {
        var told = 0
        // Nothing is connected yet, so these all wait for the player.
        music.play(songs("a", "b", "c", "d"))
        repeat(2) { music.removeFromQueue(listOf(1)) { told++ } }
        phone.waitFor("a to play") { phone.playing == "a" }
        expect("[a] c d")
        assertEquals(1, told)
    }

    @Test fun playNextTappedAfterRemoveBeforeThePlayerIsReachedMovesTheTickedSong() {
        val moved = mutableListOf<Int>()
        music.play(songs("a", "b", "c", "d", "e"))
        music.removeFromQueue(listOf(2)) { moved += -1 }
        music.moveToPlayNext(listOf(2)) { moved += it }
        phone.waitFor("a to play") { phone.playing == "a" }
        expect("[a] c b d e")
        assertEquals("only the last one asked for", listOf(1), moved)
    }

    @Test fun aSongMovesUpToPlayNext() {
        playing("a", "b", "c", "d", from = 1)
        val moved = mutableListOf<Boolean>()
        music.moveToPlayNext(3) { moved += it }
        expect("a [b] d c")
        music.moveToPlayNext(2) { moved += it }
        music.moveToPlayNext(0) { moved += it }
        expect("[b] a d c")
        assertEquals("Already next is no move", listOf(true, false, true), moved)
        assertEquals("b plays on through it all", "b", phone.playing)
    }

    @Test fun removingUpToASongPlaysIt() {
        playing("a", "b", "c", "d")
        music.removeQueueUpTo(2)
        phone.waitFor("c to play") { phone.playing == "c" }
        expect("[c] d")
    }

    @Test fun aRadioReplacesOnlyWhatComesAfter() {
        playing("a", "b", "c", from = 1)
        music.replaceUpcoming(songs("x", "y"), auto = true)
        expect("a [b] x y")
        assertEquals("Marked as the radio's", setOf(2, 3), phone.state.auto)
        music.replaceUpcoming(songs("p"), songs("q"))
        expect("a [b] p q")
        assertEquals("Only what you didn't choose", setOf(3), phone.state.auto)
    }

    @Test fun keepPlayingCarriesOnAfterTheEnd() {
        playing("a")
        music.seekTo(19_000)
        phone.waitFor("the end") { !phone.state.isPlaying && !phone.state.buffering }
        music.continueWith(songs("x", "y"))
        phone.waitFor("x to play") { phone.playing == "x" }
        expect("a [x] y")
        music.continueWith(songs("z"))
        expect("a [x] y z")
    }

    @Test fun playAfterTheEndStartsOver() {
        playing("a", "b", from = 1)
        music.seekTo(19_000)
        phone.waitFor("the end") { !phone.state.isPlaying && !phone.state.buffering }
        music.togglePlay()
        phone.waitFor("the list from its start") { phone.playing == "a" }
    }

    @Test fun repeatEndsWithTheListItWasSetOn() {
        playing("a", "b")
        music.cycleRepeat()
        phone.waitFor("repeat") { phone.state.repeatMode != Player.REPEAT_MODE_OFF }
        playing("x")
        phone.waitFor("repeat to be off") { phone.state.repeatMode == Player.REPEAT_MODE_OFF }
    }

    @Test fun previousGoesBackASongWhereTheButtonStartsItOver() {
        playing("a", "b", from = 1)
        phone.pass(6.0)
        music.previous()
        phone.pass(1.0)
        assertEquals("b", phone.playing)
        assertTrue("From its start", music.positionMs() < 3_000)
        phone.pass(6.0)
        music.previousTrack()
        phone.waitFor("a to play") { phone.playing == "a" }
    }

    @Test fun offlineOnlyDownloadsPlayAndItSaysSo() {
        music.isOffline = { true }
        music.isDownloaded = { it == "b" || it == "c" }
        music.play(songs("a"))
        assertEquals(listOf("You're offline and this song isn't downloaded"), said)
        music.play(songs("x", "y"))
        assertEquals("You're offline and none of these songs are downloaded", said.last())
        phone.pass(1.0)
        assertFalse(phone.state.hasMedia)

        music.play(songs("a", "b", "c", "d"))
        assertEquals("You're offline: playing only the downloaded songs", said.last())
        expect("[b] c")
        music.playNext(song("x"))
        assertEquals("You're offline and this song isn't downloaded", said.last())
        assertEquals("None of them can go in", 0, music.addToQueue(songs("x", "y")))
        expect("[b] c")
    }

    @Test fun stopEmptiesTheQueueAndEndsWhatFillsIt() {
        playing("a", "b")
        val before = music.queueGeneration
        music.stop()
        expect("")
        assertFalse(phone.state.hasMedia)
        assertTrue("A radio still looking for songs knows it's too late", music.queueGeneration > before)
    }
}
