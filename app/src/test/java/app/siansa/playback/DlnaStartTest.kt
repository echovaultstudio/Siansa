package app.siansa.playback

import app.siansa.playback.dlna.DlnaStart
import app.siansa.playback.dlna.DlnaStart.By
import app.siansa.playback.dlna.DlnaStart.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the phone makes of a DLNA speaker's word after it was asked to play from somewhere. */
class DlnaStartTest {
    private val song = 253_000L

    private fun DlnaStart.says(transport: String?, relMs: Long?, now: Long, playing: Boolean = true, songMs: Long = song) =
        step(transport, relMs, songMs, playing, now)

    @Test fun theDevicesOldPlaceIsWaitedOut() {
        val to = DlnaStart(79_000, 1_000, By.DEVICE)
        assertTrue(to.waiting)
        assertEquals(Step.WAIT, to.says("PLAYING", 15_000, 2_000))
        assertEquals(Step.WAIT, to.says("TRANSITIONING", 16_000, 3_000))
        assertTrue(to.waiting)
        assertEquals(Step.FOLLOW, to.says("PLAYING", 79_000, 4_300))
        assertTrue(to.there)
        assertFalse(to.waiting)
        assertEquals(3_300, to.tookMs(4_300))
        // Wherever it says it is from now on.
        assertEquals(Step.FOLLOW, to.says("PLAYING", 90_000, 5_300))
    }

    @Test fun itMayHavePlayedOnFromThereAlready() {
        // Asked at 1 s, looked at 8 s later: up to 8 s past the place is there.
        assertEquals(Step.FOLLOW, DlnaStart(79_000, 1_000, By.DEVICE).says("PLAYING", 86_000, 9_000))
        assertEquals(Step.WAIT, DlnaStart(79_000, 1_000, By.DEVICE).says("PLAYING", 95_000, 9_000))
        // Back in the song: its old place is further on.
        assertEquals(Step.WAIT, DlnaStart(10_000, 1_000, By.DEVICE).says("PLAYING", 90_000, 2_000))
        assertEquals(Step.FOLLOW, DlnaStart(10_000, 1_000, By.DEVICE).says("PLAYING", 10_000, 4_000))
    }

    @Test fun aDeviceThatDoesntSayWhereItIsIsTakenAtItsWord() {
        assertEquals(Step.FOLLOW, DlnaStart(79_000, 1_000, By.DEVICE).says("PLAYING", null, 2_000))
        assertEquals(Step.FOLLOW, DlnaStart(79_000, 1_000, By.SERVER).says("PLAYING", null, 2_000))
        // One that always says 0:00:00.
        val never = DlnaStart(79_000, 1_000, By.DEVICE)
        assertEquals(Step.FOLLOW, never.step("PLAYING", 0, song, playing = true, now = 2_000, tellsPlace = false))
        // Given the place before the song started, it may have missed it: asked once more, then taken at its word.
        val before = DlnaStart(79_000, 0, By.DEVICE).apply { asked(1_000, beforeSong = true) }
        assertEquals(Step.ASK_AGAIN, before.step("PLAYING", 0, song, playing = true, now = 2_000, tellsPlace = false))
        before.asked(2_050)
        assertEquals(Step.FOLLOW, before.step("PLAYING", 0, song, playing = true, now = 2_500, tellsPlace = false))
    }

    @Test fun startedThereByTheServerItCountsFromNothing() {
        val to = DlnaStart(79_000, 1_000, By.SERVER)
        assertEquals(Step.WAIT, to.says("TRANSITIONING", 0, 1_500))
        // Further on than it can be: still the place in what it had before.
        assertEquals(Step.WAIT, to.says("PLAYING", 15_000, 2_000))
        assertEquals(0, to.playedMs(2_400))
        assertEquals(Step.FOLLOW, to.says("PLAYING", 0, 2_500))
        assertEquals(1_000, to.playedMs(3_500))
        assertFalse("it may still stop", to.settled(3_500))
        assertTrue("it plays from there", to.settled(12_600))
        assertEquals(Step.FOLLOW, to.says("PLAYING", 0, 60_000))
    }

    @Test fun aDeviceThatDoesntGetThereIsGivenUp() {
        val to = DlnaStart(79_000, 1_000, By.DEVICE)
        assertEquals(Step.WAIT, to.says("PLAYING", 24_000, 10_900))
        assertEquals("still busy with it", Step.WAIT, to.says("TRANSITIONING", 24_000, 11_500))
        assertEquals(Step.GIVE_UP, to.says("PLAYING", 25_000, 12_000))
        assertFalse(to.waiting)
        // Started there by the server: the song is sent once more, once.
        assertEquals(Step.LOAD_AGAIN, DlnaStart(79_000, 1_000, By.SERVER).says("TRANSITIONING", 0, 11_500))
        assertEquals(Step.WAIT, DlnaStart(79_000, 1_000, By.SERVER, again = true).says("TRANSITIONING", 0, 11_500))
        assertEquals(Step.GIVE_UP, DlnaStart(79_000, 1_000, By.SERVER, again = true).says("PLAYING", 60_000, 11_500))
    }

    @Test fun aPlaceGivenBeforeTheSongStartedIsAskedForAgain() {
        val to = DlnaStart(79_000, 0, By.DEVICE).apply { asked(1_000, beforeSong = true) }
        assertEquals(Step.WAIT, to.says("TRANSITIONING", 0, 1_500))
        assertEquals(Step.ASK_AGAIN, to.says("PLAYING", 0, 2_000))
        to.asked(2_050)
        assertEquals("once", Step.WAIT, to.says("PLAYING", 1_000, 3_000))
        assertEquals(Step.FOLLOW, to.says("PLAYING", 79_000, 5_000))
        // One that took it at once isn't asked again.
        val took = DlnaStart(79_000, 0, By.DEVICE).apply { asked(1_000, beforeSong = true) }
        assertEquals(Step.FOLLOW, took.says("PLAYING", 79_000, 2_000))
    }

    @Test fun aStopOnTheWayIsNotTheEnd() {
        val to = DlnaStart(79_000, 1_000, By.DEVICE)
        assertEquals(Step.WAIT, to.says("STOPPED", 0, 2_000))
        assertEquals(Step.WAIT, to.says("NO_MEDIA_PRESENT", null, 4_000))
        assertEquals("it went on by itself", Step.FOLLOW, to.says("PLAYING", 79_000, 5_000))
        // It stays stopped: the song once more, and only once.
        val stuck = DlnaStart(79_000, 1_000, By.DEVICE)
        assertEquals(Step.WAIT, stuck.says("STOPPED", 0, 2_000))
        assertEquals(Step.LOAD_AGAIN, stuck.says("STOPPED", 0, 6_100))
        val again = DlnaStart(79_000, 1_000, By.DEVICE, again = true)
        assertEquals(Step.WAIT, again.says("STOPPED", 0, 2_000))
        assertEquals(Step.FOLLOW, again.says("STOPPED", 0, 6_100))
    }

    @Test fun aStopHasToLast() {
        val to = DlnaStart(79_000, 1_000, By.DEVICE)
        to.says("PLAYING", 79_000, 5_000)
        // Seen first long after it was asked: still given a moment.
        assertEquals(Step.WAIT, to.says("STOPPED", 0, 9_000))
        assertTrue(to.waiting)
        assertEquals(Step.WAIT, to.says("STOPPED", 0, 10_000))
        assertEquals(Step.FOLLOW, to.says("PLAYING", 83_000, 10_500))
        assertEquals(Step.WAIT, to.says("STOPPED", 0, 11_000))
        assertEquals(Step.LOAD_AGAIN, to.says("STOPPED", 0, 13_100))
    }

    @Test fun theSongsEndIsItsEnd() {
        // Long after the start.
        val whole = DlnaStart(0, 1_000, By.NOBODY)
        assertFalse("nothing to wait for", whole.waiting)
        assertEquals(Step.FOLLOW, whole.says("PLAYING", 1_000, 2_000))
        assertEquals(Step.FOLLOW, whole.says("STOPPED", 0, 60_000))
        // Just after a jump to its last seconds.
        val end = DlnaStart(song - 8_000, 1_000, By.SERVER)
        assertEquals(Step.FOLLOW, end.says("PLAYING", 1_000, 2_000))
        assertEquals(Step.FOLLOW, end.says("STOPPED", 0, 10_000))
        // A short song, and one whose length nobody knows.
        val short = DlnaStart(0, 1_000, By.NOBODY)
        short.says("PLAYING", 0, 2_000, songMs = 8_000)
        assertEquals(Step.FOLLOW, short.says("STOPPED", 0, 9_500, songMs = 8_000))
        val unknown = DlnaStart(0, 1_000, By.NOBODY)
        unknown.says("PLAYING", 0, 2_000, songMs = 0)
        assertEquals(Step.FOLLOW, unknown.says("STOPPED", 0, 4_000, songMs = 0))
    }

    @Test fun aStopJustAfterTheStartIsNotTheEnd() {
        val whole = DlnaStart(0, 1_000, By.NOBODY)
        assertEquals(Step.FOLLOW, whole.says("PLAYING", 0, 2_000))
        assertEquals(Step.WAIT, whole.says("STOPPED", 0, 3_000))
        assertTrue(whole.waiting)
        assertEquals(Step.FOLLOW, whole.says("PLAYING", 1_000, 4_000))
        assertFalse(whole.waiting)
        // Playing on after a pause, and it never gets going again.
        val on = DlnaStart(60_000, 1_000, By.NOBODY)
        assertEquals(Step.WAIT, on.says("STOPPED", 0, 2_000))
        assertEquals(Step.LOAD_AGAIN, on.says("STOPPED", 0, 6_500))
        // A song that doesn't start at all isn't about the place: the player looks after that.
        assertEquals(Step.FOLLOW, DlnaStart(0, 1_000, By.NOBODY).says("STOPPED", 0, 2_000))
    }

    @Test fun whilePausedThereIsNoHurry() {
        val to = DlnaStart(79_000, 1_000, By.SERVER)
        assertEquals(Step.WAIT, to.says("STOPPED", 0, 60_000, playing = false))
        assertEquals(Step.WAIT, to.says("PAUSED_PLAYBACK", 0, 60_000, playing = false))
        val byDevice = DlnaStart(79_000, 1_000, By.DEVICE)
        assertEquals(Step.WAIT, byDevice.says("PAUSED_PLAYBACK", 15_000, 60_000, playing = false))
        assertEquals("it went there while paused", Step.FOLLOW, byDevice.says("PAUSED_PLAYBACK", 79_000, 61_000, playing = false))
        assertEquals(Step.FOLLOW, DlnaStart(0, 1_000, By.NOBODY).says("STOPPED", 0, 60_000, playing = false))
    }

    @Test fun whereASongIsStarted() {
        assertEquals(79_020, DlnaStart.startAt(79_020, song))
        assertEquals("the first second is the beginning", 0, DlnaStart.startAt(900, song))
        assertEquals("something is left to play", song - DlnaStart.LAST_MS, DlnaStart.startAt(song, song))
        assertEquals("a length nobody knows", 79_020, DlnaStart.startAt(79_020, 0))
        assertEquals(0, DlnaStart.startAt(2_000, 2_000))
    }
}
