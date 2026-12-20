package app.siansa.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A swipe up on now playing opens the queue (docs/glass/rules.md › Now playing): a long one, or a short quick one. */
class QueueSwipeTest {
    @Test fun aLongSwipeOpensItHoweverSlow() {
        assertTrue(swipeOpensQueue(upPx = 161f, speed = 0f))
    }

    @Test fun aShortQuickSwipeOpensIt() {
        assertTrue(swipeOpensQueue(upPx = 41f, speed = 1201f))
    }

    @Test fun aBrushOfTheThumbDoesnt() {
        assertFalse(swipeOpensQueue(upPx = 20f, speed = 5000f))
        assertFalse(swipeOpensQueue(upPx = 100f, speed = 300f))
        assertFalse(swipeOpensQueue(upPx = 0f, speed = 0f))
    }
}
