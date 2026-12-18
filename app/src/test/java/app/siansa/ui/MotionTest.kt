package app.siansa.ui

import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The design set's motion (Motion.kt): the toggle's knob and the pill selectors' glide. */
class MotionTest {
    /** A frame clock 16 ms a frame, counting the frames shown, so an animation runs at once and can be watched. */
    private class Frames : MonotonicFrameClock {
        var at = 0L
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            yield()
            at += 16_000_000L
            return onFrame(at)
        }
    }

    @Test fun theKnobIsRoundAtBothEndsAndLongestHalfway() {
        assertEquals(0f, knobStretch(0f, 10f), 1e-6f)
        assertEquals(0f, knobStretch(1f, 10f), 1e-6f)
        assertEquals(10f, knobStretch(0.5f, 10f), 1e-6f)
        assertTrue(knobStretch(0.25f, 10f) in 0f..10f)
        // A spring that runs a little past its end still lands round.
        assertEquals(0f, knobStretch(1.05f, 10f), 1e-6f)
        assertEquals(0f, knobStretch(-0.05f, 10f), 1e-6f)
    }

    @Test fun thePillCoversItsCell() {
        // Four cells in 412 across, 4 apart: each 100 wide.
        assertEquals(0f..100f, pillSpan(0f, 0f, 4, 412f, 4f))
        assertEquals(312f..412f, pillSpan(3f, 3f, 4, 412f, 4f))
        // Halfway through a glide from the first to the third: from the first's left to the second's right.
        assertEquals(0f..204f, pillSpan(0f, 1f, 4, 412f, 4f))
    }

    /** Watches a glide from [from] to [to]: the pill's edges each frame until it settles. */
    private fun glide(from: Int, to: Int): List<Pair<Float, Float>> = runBlocking {
        val frames = Frames()
        withContext(frames) {
            val pill = PillGlide(from)
            val seen = ArrayList<Pair<Float, Float>>()
            val job = launch { pill.glideTo(to) }
            while (job.isActive) {
                seen += pill.from to pill.to
                yield()
            }
            seen += pill.from to pill.to
            seen
        }
    }

    @Test fun movingRightTheRightEdgeLeadsAndTheLeftCatchesUp() {
        val seen = glide(0, 2)
        val early = seen[seen.size / 6]
        assertTrue("the front (right) edge ahead early on: $early", early.second - 0f > (early.first - 0f) * 1.5f)
        assertTrue("the pill stretches as it goes", seen.any { (l, r) -> r - l > 0.5f })
        val last = seen.last()
        assertEquals(2f, last.first, 0.01f)
        assertEquals(2f, last.second, 0.01f)
    }

    @Test fun movingLeftTheLeftEdgeLeads() {
        val seen = glide(3, 0)
        val early = seen[seen.size / 6]
        assertTrue("the front (left) edge ahead early on: $early", (3f - early.first) > (3f - early.second) * 1.5f)
        val last = seen.last()
        assertEquals(0f, last.first, 0.01f)
        assertEquals(0f, last.second, 0.01f)
    }

    @Test fun withAnimationsOffThePillJumps() = runBlocking {
        val pill = PillGlide(0)
        pill.glideTo(2, moves = false)
        assertEquals(2f, pill.from, 0f)
        assertEquals(2f, pill.to, 0f)
    }
}
