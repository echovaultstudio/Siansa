package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A short queue, its last song swiped to play next again and again: each swipe moves one song, once. The queue's rows
 * are told apart by their place and their song, so a song that comes back to a place it was swiped at is a row seen
 * before; a swiped row kept its "swiped aside" for that, and so moved the song again the moment it came back, and the
 * next, and the next, a hundred times a second with nobody touching it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h900dp-420dpi")
class QueueSwipeLoopTest {
    @get:Rule val compose = createComposeRule()

    @Test fun theLastSongSwipedToPlayNextThreeTimesMovesThreeSongs() {
        // The song playing, then three more: as the queue lists them, by place and song.
        val queue = mutableStateListOf("playing", "a", "b", "c")
        val moved = mutableListOf<String>()
        compose.setContent {
            SiansaTheme {
                LazyColumn(Modifier.width(360.dp).height(600.dp)) {
                    itemsIndexed(queue, key = { i, s -> "$i-$s" }) { index, song ->
                        Box(Modifier.fillMaxWidth().testTag("row$index")) {
                            QueueSwipes(
                                rowColour = QUEUE_ROW,
                                onRemove = {},
                                // Play next: right after the song playing. Not for that one or the one that's next already.
                                onPlayNext = if (index <= 1) null else ({
                                    moved += song
                                    queue.add(1, queue.removeAt(index))
                                }),
                            ) { background -> Box(Modifier.then(background).fillMaxWidth().height(56.dp)) }
                        }
                    }
                }
            }
        }
        compose.mainClock.autoAdvance = false
        repeat(3) {
            compose.onNodeWithTag("row3").performTouchInput { swipeRight() }
            // Long enough for the row to act, come back, and for anything that would run by itself to run many times.
            compose.mainClock.advanceTimeBy(4_000)
        }
        assertEquals("one song for each swipe, the last each time", listOf("c", "b", "a"), moved.toList())
        assertEquals(listOf("playing", "a", "b", "c"), queue.toList())
    }
}
