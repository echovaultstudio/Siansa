package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A swipe up on now playing brings the queue up with the finger (docs/glass/rules.md › Now playing): let go after a
 * little way it opens; and a pull down on the second page moves the player slowly, or not at all.
 */
class QueueSwipeTest {
    @Test fun aShortSwipeOpensItHoweverSlow() {
        assertTrue(swipeOpensQueue(upPx = 41f, speed = 0f))
        assertTrue(swipeOpensQueue(upPx = 300f, speed = 2000f))
    }

    @Test fun aBrushOfTheThumbDoesnt() {
        assertFalse(swipeOpensQueue(upPx = 20f, speed = 5000f))
        assertFalse(swipeOpensQueue(upPx = 0f, speed = 0f))
    }

    @Test fun letGoGoingQuicklyDownItGoesBack() {
        assertFalse(swipeOpensQueue(upPx = 200f, speed = -1500f))
        assertTrue(swipeOpensQueue(upPx = 200f, speed = -300f))
    }

    @Test fun aPullDownOnTheSecondPageMovesThePlayerLessThanTheFinger() {
        assertEquals(40f, infoPullGiven(100f, read = false), 0.01f)
    }

    @Test fun aDragThatScrolledThePageNeverMovesThePlayer() {
        assertEquals(0f, infoPullGiven(100f, read = true), 0f)
        assertEquals(0f, infoPullGiven(-50f, read = false), 0f)
    }
}
