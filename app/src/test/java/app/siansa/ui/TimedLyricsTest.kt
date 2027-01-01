package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import app.siansa.data.LyricLine
import app.siansa.data.Lyrics
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Timed lyrics follow the song until they're scrolled by hand, and follow again once opened again ([TimedLyrics]). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-420dpi", application = Application::class)
class TimedLyricsTest {
    @get:Rule val compose = createComposeRule()

    private val lyrics = Lyrics(synced = true, lines = (0 until 60).map { LyricLine(it * 1000L, "Line $it") })
    private var position by mutableLongStateOf(0L)
    private var shown by mutableStateOf(true)
    private var soughtTo = -1L

    private fun open() = compose.setContent {
        SiansaTheme {
            Box(Modifier.width(300.dp).height(300.dp)) { TimedLyrics(lyrics, position, shown, positionNow = { position }, onSeek = { soughtTo = it }) }
        }
    }

    private fun songAt(line: Int) {
        position = line * 1000L
        compose.waitForIdle()
    }

    private fun lines() = compose.onNodeWithTag("timedLyrics")

    private fun line(n: Int) = compose.onNodeWithText("Line $n")

    @Test fun theyFollowTheSong() {
        open()
        songAt(20)
        line(20).assertIsDisplayed()
        songAt(40)
        line(40).assertIsDisplayed()
    }

    @Test fun scrolledByHandTheyStayWhereTheyAreLeft() {
        open()
        songAt(20)
        lines().performTouchInput { swipeUp(durationMillis = 800) }
        compose.waitForIdle()
        line(20).assertIsNotDisplayed()
        songAt(50)
        line(50).assertIsNotDisplayed()
        // A tap on a line still jumps there.
        line(25).assertIsDisplayed().performClick()
        assertEquals(25_000L, soughtTo)
    }

    @Test fun openedAgainTheyFollowAgain() {
        open()
        songAt(20)
        lines().performTouchInput { swipeUp(durationMillis = 800) }
        shown = false
        compose.waitForIdle()
        songAt(40)
        shown = true
        compose.waitForIdle()
        line(40).assertIsDisplayed()
        songAt(10)
        line(10).assertIsDisplayed()
    }

    @Test fun aPullPastTheTopIsNoScroll() {
        open()
        lines().performTouchInput { swipeDown(durationMillis = 800) }
        songAt(30)
        line(30).assertIsDisplayed()
    }
}
