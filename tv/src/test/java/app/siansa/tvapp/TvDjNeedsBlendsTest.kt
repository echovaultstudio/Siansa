package app.siansa.tvapp

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * A DJ mix with Untouched playback on asks to pause it on the TV too (issue #1705): the start waits on that question
 * (DjNeedsBlends), so the TV's root must show it, as the phone's does.
 */
class TvDjNeedsBlendsTest {
    private val root = listOf(File("src/main/java/app/siansa/tvapp/TvRoot.kt"), File("tv/src/main/java/app/siansa/tvapp/TvRoot.kt"))
        .first { it.isFile }.readText()

    @Test fun theTvShowsTheQuestionADjMixWaitsOn() {
        assertTrue(root.contains("app.siansa.ui.RadioChooserHost()"))
        assertTrue("TvRoot doesn't show DjNeedsBlendsHost: a DJ mix with Untouched playback on would never start", root.contains("app.siansa.ui.DjNeedsBlendsHost()"))
    }
}
