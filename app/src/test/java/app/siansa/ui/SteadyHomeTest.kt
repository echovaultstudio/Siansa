package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Home holds still: a long name swiped into a row doesn't push the page down ("Make sure no card
 * does this ever"), and going back lands on the exact spot it was left at.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SteadyHomeTest {
    @get:Rule val compose = createComposeRule()

    private val radios = List(5) { "Air radio" to "With similar artists" } +
        ("Philipp Johann Thimm and the Neo-Classical Orchestra radio" to "Not played for 6 months, nor the months before") +
        List(3) { "Muse radio" to "With similar artists" }

    private fun below() = compose.onNodeWithTag("below", useUnmergedTree = true).getBoundsInRoot().top

    @Test fun aLongNameSwipedInMovesNothingUnderTheRow() {
        compose.setContent {
            SiansaTheme {
                Column {
                    val words = tileWordsHeight(radios.map { TileWords(it.first, it.second) }, 140.dp, albumTileWords(round = true))
                    CompositionLocalProvider(LocalTileWordsMin provides words, LocalCoverDraw provides { _, _, m, _, _ -> Box(m) }) {
                        Shelf("Artist radios", radios.withIndex().toList(), key = { it.index }) { (_, r) ->
                            AlbumTile(r.first, r.second, "ar", {}, Modifier.width(140.dp), round = true, onLongClick = {})
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(40.dp).testTag("below"))
                }
            }
        }
        val before = below()
        // The long name is off the right edge at first; swiped in, then out again.
        compose.onNodeWithTag("shelfRow").performScrollToIndex(5)
        assertEquals("the long name pushed the page down", before, below())
        compose.onNodeWithTag("shelfRow").performScrollToIndex(8)
        assertEquals(before, below())
        compose.onNodeWithTag("shelfRow").performScrollToIndex(0)
        assertEquals(before, below())
    }

    /** A row that can't know its words ahead never shrinks back: no jumping up and down as a tall card comes and goes. */
    @Test fun aRowKeepsTheTallestItHasBeen() {
        compose.setContent {
            SiansaTheme {
                Column {
                    CompositionLocalProvider(LocalCoverDraw provides { _, _, m, _, _ -> Box(m) }) {
                        Shelf("Artist radios", radios.withIndex().toList(), key = { it.index }) { (_, r) ->
                            AlbumTile(r.first, r.second, "ar", {}, Modifier.width(140.dp), round = true, onLongClick = {})
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(40.dp).testTag("below"))
                }
            }
        }
        val short = below()
        compose.onNodeWithTag("shelfRow").performScrollToIndex(5)
        val tall = below()
        assertTrue(tall > short)
        compose.onNodeWithTag("shelfRow").performScrollToIndex(0)
        assertEquals("the row shrank back when the long name left", tall, below())
        assertEquals(7, tallestSoFar(7, 3))
    }

    @Test fun theSpotIsAskedForUntilItsRowIsThere() {
        val spot = HomeSpot("recent", index = 7, offset = 50)
        assertEquals(SpotStep.There, spotStep(spot, "recent", 50, mapOf("recent" to 7)))
        // The row is there but still empty: the page couldn't go 50 into it.
        assertEquals(SpotStep.Go(7, 50), spotStep(spot, "recent", 0, mapOf("recent" to 7)))
        // A card above it hasn't come yet, so it's a place earlier: found by its key.
        assertEquals(SpotStep.Go(6, 50), spotStep(spot, "added", 0, mapOf("added" to 5, "recent" to 6)))
        // Out of view: by its number.
        assertEquals(SpotStep.Go(7, 50), spotStep(spot, "top", 0, mapOf("top" to 0)))
    }

    /** A row keeps the height it had while it has less to show, for a while; after that it has really got shorter. */
    @Test fun aRowKeepsItsHeightWhileItLoads() {
        // Never seen: its own height.
        assertEquals(RowHeight(0, null), rowHeight(natural = 0, kept = null, shortSince = null, now = 1_000))
        // Back on Home and still empty: as tall as it was, from now.
        assertEquals(RowHeight(600, 1_000), rowHeight(natural = 0, kept = 600, shortSince = null, now = 1_000))
        assertEquals(RowHeight(600, 1_000), rowHeight(natural = 0, kept = 600, shortSince = 1_000, now = 1_000 + ROW_HOLD_MS - 1))
        // Loaded, the same or taller: its own again.
        assertEquals(RowHeight(640, null), rowHeight(natural = 640, kept = 600, shortSince = 1_000, now = 2_000))
        // Still shorter when the wait is over: it is shorter now.
        assertEquals(RowHeight(200, null), rowHeight(natural = 200, kept = 600, shortSince = 1_000, now = 1_000 + ROW_HOLD_MS))
    }

    /**
     * Back on Home, and later too, a row that empties while its list is fetched again doesn't let the page slip to the
     * next card (back from a mix landed a card further down).
     */
    @Test fun aRowThatEmptiesKeepsThePageWhereItIs() {
        HomeRowHeights.clear()
        lateinit var list: LazyListState
        var loaded by mutableStateOf(true)
        var clock = 0L
        compose.setContent {
            list = rememberLazyListState()
            LazyColumn(Modifier.height(600.dp), state = list) {
                items(10, key = { "row$it" }) { i ->
                    Column(Modifier.keepRowHeight("row$i") { clock }) { if (loaded || i != 3) Box(Modifier.fillMaxWidth().height(300.dp)) }
                }
            }
        }
        compose.runOnIdle { runBlocking { list.scrollToItem(3, 120) } }
        compose.waitForIdle()
        // Row 3, at the top of the screen, is fetched again: empty for a moment.
        loaded = false
        compose.waitForIdle()
        assertEquals("the page slipped off the row that emptied", 3 to 120, compose.runOnIdle { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset })
        loaded = true
        compose.waitForIdle()
        assertEquals(3 to 120, compose.runOnIdle { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset })
        // Gone for good: after the wait the row gives its room up.
        loaded = false
        compose.waitForIdle()
        clock = ROW_HOLD_MS + 1
        compose.mainClock.advanceTimeBy(ROW_HOLD_MS + 200)
        compose.waitForIdle()
        assertTrue("the row kept its room for good", compose.runOnIdle { list.layoutInfo.visibleItemsInfo.none { it.key == "row3" && it.size > 0 } })
        HomeRowHeights.clear()
    }

    /** Only downloaded music switched on: a row left with nothing goes at once, with no empty room where it was. */
    @Test fun aRowASwitchEmptiedLeavesNoGap() {
        HomeRowHeights.clear()
        var has by mutableStateOf(true)
        var clock = 1_000L
        compose.setContent {
            Column {
                Column(Modifier.keepRowHeight("switched") { clock }) { if (has) Box(Modifier.fillMaxWidth().height(300.dp)) }
                Box(Modifier.fillMaxWidth().height(10.dp).testTag("below"))
            }
        }
        assertEquals(300f, below().value, 1f)
        HomeRowHeights.letGo(now = 1_000)
        // Its list came back late, from a server that isn't there.
        clock = 16_000
        has = false
        compose.waitForIdle()
        assertEquals("The row's room stayed", 0f, below().value, 1f)
        // As it was before, for the other tests.
        HomeRowHeights.letGo(now = -SWITCH_FREE_MS)
    }

    /** Home comes back with its rows empty for a moment, as they load: it still lands on the row and the offset it left. */
    @Test fun backLandsOnTheSameSpotThoughTheRowsFillInLate() {
        val restore = StateRestorationTester(compose)
        lateinit var list: LazyListState
        restore.setContent {
            list = rememberLazyListState()
            KeepHomeSpot(list)
            var filled by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { delay(400); filled = true }
            LazyColumn(Modifier.height(600.dp), state = list) {
                // As on Home: a card that comes late, then the rows, empty until their lists load.
                if (filled) item(key = "card") { Box(Modifier.fillMaxWidth().height(90.dp)) }
                items(20, key = { "row$it" }) { Box(Modifier.fillMaxWidth().height(if (filled) 200.dp else 0.dp)) }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.runOnIdle { runBlocking { list.scrollToItem(8, 37) } }
        compose.mainClock.advanceTimeBy(500)
        val left = compose.runOnIdle { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }
        assertEquals(8 to 37, left)

        restore.emulateSavedInstanceStateRestore()
        compose.mainClock.advanceTimeBy(6_000)
        val back = compose.runOnIdle { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }
        assertEquals("Home came back to another spot", left, back)
    }
}
