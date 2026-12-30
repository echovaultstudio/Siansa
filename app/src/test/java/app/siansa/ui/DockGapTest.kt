package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * No bar has an empty place: whatever a page has or hasn't (a heart, a similar button, New picks), its buttons follow
 * each other from one end of the bar to the other, with Play in the middle.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h900dp-420dpi")
class DockGapTest {
    @get:Rule val compose = createComposeRule()

    private val heart: @Composable () -> Unit = { DockHeart(false, "Favourite", "heart") {} }

    /** Fails when two buttons that follow each other, or a button and the bar's end, have room for another between them. */
    private fun assertNoGap(what: String, play: Boolean = true) {
        val dock = compose.onNodeWithTag("playDock").getBoundsInRoot()
        val nodes = compose.onAllNodes(hasClickAction() and hasAnyAncestor(hasTestTag("playDock")))
        val all = List(nodes.fetchSemanticsNodes().size) { nodes[it].getBoundsInRoot() }.sortedBy { it.left }
        assertTrue("$what: at least two buttons", all.size >= 2)
        val room = listOf(all.first().left - dock.left) + all.zipWithNext { a, b -> b.left - a.right } + (dock.right - all.last().right)
        assertTrue("$what: an empty place on the bar ($room)", room.all { it < DOCK_SLOT / 2 })
        if (!play) return
        val big = compose.onNodeWithTag("bigPlay").getBoundsInRoot()
        assertEquals("$what: Play in the bar's middle", ((dock.left + dock.right) / 2).value, ((big.left + big.right) / 2).value, 1f)
    }

    private data class Has(val heart: Boolean, val similar: Boolean, val picks: Boolean)

    @Test fun noPagesBarHasAnEmptyPlace() {
        val now = androidx.compose.runtime.mutableStateOf(Has(false, false, false))
        compose.setContent {
            SiansaTheme {
                Column {
                    val has = now.value
                    ActionButtons(
                        enabled = true, onPlus = {}, onShuffle = {}, onPlay = {}, onQueue = {},
                        heart = if (has.heart) heart else null,
                        onSimilar = if (has.similar) ({}) else null, onNewPicks = if (has.picks) ({}) else null,
                    )
                }
            }
        }
        val yesNo = listOf(false, true)
        yesNo.forEach { h -> yesNo.forEach { s -> yesNo.forEach { p ->
            now.value = Has(h, s, p)
            compose.waitForIdle()
            assertNoGap("${now.value}")
        } } }
    }

    /** A card or a mood playlist: no heart to face New picks, so it's in the + and the bar is + · Play · Shuffle. */
    @Test fun newPicksIsNotOnABarWithoutAHeart() {
        compose.setContent { SiansaTheme { ActionButtons(enabled = true, onPlus = {}, onShuffle = {}, onPlay = {}, onQueue = {}, onNewPicks = {}) } }
        compose.onAllNodesWithTag("newPicks").assertCountEquals(0)
    }

    @Test fun anArtistsBarHasNoEmptyPlace() {
        val songs = androidx.compose.runtime.mutableStateOf(true)
        compose.setContent {
            SiansaTheme {
                val some: (() -> Unit)? = if (songs.value) ({}) else null
                ArtistButtons(heart = heart, onPlus = {}, onRadio = {}, onShuffle = some, playing = false, onPlay = some)
            }
        }
        assertNoGap("An artist with songs")
        songs.value = false
        compose.waitForIdle()
        assertNoGap("An artist without songs", play = false)
    }

    @Test fun aGenresBarHasNoEmptyPlace() {
        compose.setContent { SiansaTheme { PlayDock(onPlus = {}, heart = heart, play = { GenrePlayButton(Accent, enabled = true) {} }) } }
        assertNoGap("A genre", play = false)
    }
}
