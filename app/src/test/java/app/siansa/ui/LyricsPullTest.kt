package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A pull down on the lyrics, in the cover's place on now playing, closes them ([lyricsPullCloses]). */
class LyricsPullTest {
    @Test fun aLongPullClosesThemHoweverSlow() {
        assertTrue(lyricsPullCloses(pulledPx = 221f, speed = 0f))
    }

    @Test fun aShortQuickFlickClosesThem() {
        assertTrue(lyricsPullCloses(pulledPx = 31f, speed = 1201f))
    }

    @Test fun aSmallMoveDoesnt() {
        assertFalse(lyricsPullCloses(pulledPx = 100f, speed = 300f))
        assertFalse(lyricsPullCloses(pulledPx = 10f, speed = 5000f))
        assertFalse(lyricsPullCloses(pulledPx = 0f, speed = 0f))
    }

    @Test fun backUpTakesThePullBack() {
        assertEquals(120f, lyricsPullBack(pulledPx = 300f, dy = -120f), 0f)
        // Never more than was pulled: the rest scrolls the lines.
        assertEquals(300f, lyricsPullBack(pulledPx = 300f, dy = -500f), 0f)
        assertEquals(0f, lyricsPullBack(pulledPx = 300f, dy = 40f), 0f)
        assertEquals(0f, lyricsPullBack(pulledPx = 0f, dy = -40f), 0f)
        // Down 300 and back up 300 leaves nothing, so letting go doesn't close them.
        assertFalse(lyricsPullCloses(300f - lyricsPullBack(300f, -300f), speed = 0f))
    }
}
