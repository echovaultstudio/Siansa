package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The dock of a page with a heart and no similar button (an album with no sound service): Add to queue stands in the
 * similar button's place, between Play and Shuffle, where there was an empty place. A page with a similar button, or
 * with no heart, has none.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h900dp-420dpi")
class DockQueueTest {
    @get:Rule val compose = createComposeRule()

    private val heart: @androidx.compose.runtime.Composable () -> Unit = { Box(Modifier.size(40.dp)) }

    @Test fun anAlbumWithoutSimilarHasAddToQueueBesidePlay() {
        var queued = 0
        compose.setContent { SiansaTheme { ActionButtons(enabled = true, onPlus = {}, onShuffle = {}, onPlay = {}, heart = heart, onQueue = { queued++ }) } }
        val play = compose.onNodeWithTag("bigPlay").getBoundsInRoot()
        val queue = compose.onNodeWithTag("dockQueue").getBoundsInRoot()
        val shuffle = compose.onNodeWithTag("shuffleAll").getBoundsInRoot()
        val plus = compose.onNodeWithTag("pagePlus").getBoundsInRoot()
        // Half a dp of slack: bounds are whole pixels, rounded.
        assertTrue("Play, Add to queue, then Shuffle", play.right <= queue.left + 0.5.dp && queue.right <= shuffle.left + 0.5.dp)
        // Play still in the bar's middle: + as far from it as Shuffle.
        val middle = (play.left + play.right) / 2
        assertEquals((middle - (plus.left + plus.right) / 2).value, ((shuffle.left + shuffle.right) / 2 - middle).value, 1f)
        compose.onNodeWithTag("dockQueue").performClick()
        assertEquals(1, queued)
    }

    @Test fun aPageWithASimilarButtonKeepsIt() {
        compose.setContent { SiansaTheme { ActionButtons(enabled = true, onPlus = {}, onShuffle = {}, onPlay = {}, heart = heart, onSimilar = {}, onQueue = {}) } }
        compose.onNodeWithTag("findSimilarAlbums").assertExists()
        assertTrue(compose.onAllNodesWithTag("dockQueue").fetchSemanticsNodes().isEmpty())
    }

    @Test fun aPageWithNewPicksKeepsIt() {
        compose.setContent { SiansaTheme { ActionButtons(enabled = true, onPlus = {}, onShuffle = {}, onPlay = {}, heart = heart, onNewPicks = {}, onQueue = {}) } }
        compose.onNodeWithTag("newPicks").assertExists()
        assertTrue(compose.onAllNodesWithTag("dockQueue").fetchSemanticsNodes().isEmpty())
    }

    @Test fun theSheetAndTheButtonSayTheSame() {
        assertEquals("Nothing to add: none of its songs are downloaded", queuedWords(0))
        assertEquals("${songsWord(12)} added to the queue", queuedWords(12))
    }

    /** A playlist or a mix: + and Shuffle one on each side of Play, nothing to fill. */
    @Test fun aPageWithNoHeartHasNone() {
        compose.setContent { SiansaTheme { ActionButtons(enabled = true, onPlus = {}, onShuffle = {}, onPlay = {}, onQueue = {}) } }
        assertTrue(compose.onAllNodesWithTag("dockQueue").fetchSemanticsNodes().isEmpty())
    }
}
