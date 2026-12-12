package app.siansa.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The speed log's sums (issue #1676): a screen switch, presses of the remote, and what the main thread was doing. */
class SpeedLogTest {
    private val frameLine = ">>>>> Dispatching to Handler (android.view.Choreographer\$FrameHandler) {a1b2} android.view.Choreographer\$FrameDisplayEventReceiver@c3d4: 0"
    private val coroutineLine = ">>>>> Dispatching to Handler (android.os.Handler) {e5f6} kotlinx.coroutines.DispatchedTask@7788: 0"
    private val lambdaLine = ">>>>> Dispatching to Handler (android.os.Handler) {e5f6} app.siansa.tvapp.TvHomeKt\$\$ExternalSyntheticLambda3@99: 0"

    @Test fun aFrameIsToldApartFromOtherWork() {
        assertTrue(SpeedLog.isFrame(frameLine))
        assertFalse(SpeedLog.isFrame(coroutineLine))
        assertEquals("a frame (layout and drawing)", SpeedLog.messageName(frameLine))
        assertEquals("DispatchedTask", SpeedLog.messageName(coroutineLine))
        assertEquals("TvHomeKt (lambda)", SpeedLog.messageName(lambdaLine))
    }

    @Test fun theRemotesKeysHaveTheirNames() {
        assertEquals("Down", SpeedLog.keyName(20))
        assertEquals("OK", SpeedLog.keyName(23))
        assertEquals("Back", SpeedLog.keyName(4))
    }

    @Test fun aScreenSwitchFromAPressIsTimedFromThePress() {
        val s = SwitchTiming("tv:album/{id}", startedAt = 1_000, by = "OK")
        s.message(end = 1_040, ms = 30, frame = false, name = "DispatchedTask")
        s.message(end = 1_120, ms = 70, frame = true, name = "a frame (layout and drawing)")
        s.message(end = 1_300, ms = 20, frame = true, name = "a frame (layout and drawing)")
        assertFalse("not quiet long enough yet", s.settled(1_700))
        assertTrue(s.settled(1_800))
        assertEquals(
            "Screen 'tv:album/{id}' from OK: first frame 120 ms, settled 300 ms · 2 frames, 1 slow (worst 70 ms) · " +
                "main thread busy 120 ms, longest a frame (layout and drawing) 70 ms · 12 pictures · memory 40/192 MB, cleared 2 times",
            s.line(now = 1_800, pictures = 12, gcs = 2, usedMb = 40, maxMb = 192, replaced = false),
        )
    }

    @Test fun aScreenLeftBeforeItSettledSaysSo() {
        val s = SwitchTiming("tv:home", startedAt = 0, by = null)
        s.message(end = 50, ms = 50, frame = true, name = "a frame (layout and drawing)")
        val line = s.line(now = 200, pictures = 1, gcs = 1, usedMb = 30, maxMb = 192, replaced = true)
        assertTrue(line, line.startsWith("Screen 'tv:home': first frame 50 ms, left before settling, after 200 ms"))
        assertTrue(line, line.endsWith("1 picture · memory 30/192 MB, cleared 1 time"))
    }

    @Test fun noFrameYetIsNeverSettled() {
        val s = SwitchTiming("tv:search", startedAt = 0, by = null)
        assertFalse(s.settled(5_000))
    }

    @Test fun aScreensPressesAreSummedUp() {
        val p = Presses("tv:home")
        listOf("Right" to 20L, "Right" to 24L, "Down" to 310L, "Right" to 18L, "Down" to 120L).forEachIndexed { i, (k, ms) -> p.add(k, ms, now = 1_000L + i) }
        assertNull("not due before 15 s", p.lineIfDue(10_000))
        assertEquals("Presses on 'tv:home': 5, to show median 24 ms, slowest 310 ms (Down), 2 over 100 ms", p.lineIfDue(16_000))
        assertNull("started over", p.line())
    }

    @Test fun aSlowPressSaysWhatHeldItUp() {
        val k = SpeedLog.PendingKey("Down", at = 0)
        k.message(12, "DispatchedTask")
        k.message(260, "a frame (layout and drawing)")
        assertEquals("Slow press: Down on 'tv:home' took 290 ms to show (longest: a frame (layout and drawing), 260 ms)", k.slowLine(290, "tv:home"))
    }

    @Test fun aScreenThatSettledBeforeTheNextOneIsSettled() {
        // Gitar's review of #1677: settled, then a quiet main thread until the next press: settled, at its own time.
        val s = SwitchTiming("tv:home", startedAt = 0, by = "OK")
        s.message(end = 100, ms = 40, frame = true, name = "a frame (layout and drawing)")
        assertTrue("settled by the time the next screen opens", s.settled(now = 5_000))
        val line = s.line(now = 5_000, pictures = 0, gcs = 0, usedMb = 30, maxMb = 192, replaced = !s.settled(5_000))
        assertTrue(line, "settled 100 ms" in line)
    }

    @Test fun aFrameLongAfterAPressIsntThePresss() {
        // Gitar's review of #1677: a press that changed nothing isn't timed by a later animation's frame.
        val k = SpeedLog.PendingKey("Right", at = 1_000)
        assertTrue(k.counts(1_000 + 250))
        assertFalse(k.counts(1_000 + SpeedLog.PRESS_GIVE_UP_MS + 1))
    }
}
