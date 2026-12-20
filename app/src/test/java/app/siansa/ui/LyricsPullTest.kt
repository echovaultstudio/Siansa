package app.siansa.ui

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
}
