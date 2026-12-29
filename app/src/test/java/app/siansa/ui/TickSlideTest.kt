package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import app.siansa.AppGraph
import app.siansa.data.Song
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A song held, and the finger slid on over others to tick them too (issue #2083). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi", application = Application::class)
class TickSlideTest {
    @get:Rule val compose = createComposeRule()
    private val graph = AppGraph(RuntimeEnvironment.getApplication())
    private val songs = (0 until 60).map { Song("s$it", "Song number $it.", artist = "Glass Harbour", durationSec = 200) }
    private val ticks = SongTicks()
    private var played = 0
    private lateinit var state: androidx.compose.foundation.lazy.LazyListState

    @After fun close() = graph.history.close()

    private fun page() = compose.setContent {
        SiansaTheme {
            CompositionLocalProvider(
                LocalGraph provides graph, LocalNav provides rememberNavController(), LocalSnack provides SnackbarHostState(), LocalSongTicks provides ticks,
            ) {
                val list = rememberTickList("songs", songs)
                state = rememberLazyListState()
                ListScrollBox(state, Modifier.fillMaxSize().testTag("page"), top = 0.dp) {
                    LazyColumn(state = state) {
                        itemsIndexed(songs) { i, s -> SongRow(s, onClick = { played++ }, tick = TickSpot(list, i), leading = "${i + 1}", showCover = false) }
                    }
                }
            }
        }
    }

    private val ticked get() = ticks.songs().map { it.id.drop(1).toInt() }

    /** The middle of a row, from the page's top left, in pixels. */
    private fun row(i: Int): Offset = with(compose.density) {
        val b = compose.onNodeWithText("Song number $i.").getBoundsInRoot()
        Offset(150.dp.toPx(), ((b.top + b.bottom) / 2).toPx())
    }

    private fun hold(at: Offset) {
        compose.onNodeWithTag("page").performTouchInput { down(at) }
        compose.mainClock.advanceTimeBy(700)
        compose.waitForIdle()
    }

    private fun slide(to: Offset) {
        compose.onNodeWithTag("page").performTouchInput { moveTo(to) }
        compose.waitForIdle()
    }

    private fun letGo() {
        compose.onNodeWithTag("page").performTouchInput { up() }
        compose.waitForIdle()
    }

    @Test fun slidingOnTicksTheRowsOnTheWay() {
        page()
        val (from, far, near) = listOf(row(3), row(7), row(5))
        hold(from)
        assertEquals(listOf(3), ticked)
        // Straight to the far one: a quick finger leaves none out.
        slide(far)
        assertEquals((3..7).toList(), ticked)
        slide(near)
        assertEquals("Slid back, the last two are let go of", (3..5).toList(), ticked)
        letGo()
        assertEquals((3..5).toList(), ticked)
        assertEquals("The list stayed where it was", 0, state.firstVisibleItemIndex)
        assertEquals("And nothing plays", 0, played)
    }

    @Test fun upwardsAndFromATickedRowItUnticks() {
        page()
        val rows = (0..9).map { row(it) }
        hold(rows[8])
        slide(rows[4])
        letGo()
        assertEquals((4..8).toList(), ticked)
        hold(rows[5])
        slide(rows[6])
        letGo()
        assertEquals(listOf(4, 7, 8), ticked)
    }

    /** At the right edge, where a drag is the scroll bar's (while songs are ticked there's no ⋮ there). */
    @Test fun alongTheRightEdgeToo() {
        page()
        val rows = (0..6).map { row(it) }
        val right = with(compose.density) { compose.onNodeWithTag("page").getBoundsInRoot().right.toPx() } - 6f
        hold(rows[2])
        letGo()
        hold(rows[4].copy(x = right))
        slide(rows[6].copy(x = right))
        letGo()
        assertEquals(listOf(2, 4, 5, 6), ticked)
        assertEquals("The scroll bar stays out of it", 0, state.firstVisibleItemIndex)
    }

    @Test fun atTheBottomTheListMovesAlong() {
        page()
        val from = row(3)
        hold(from)
        compose.mainClock.autoAdvance = false
        val end = with(compose.density) { compose.onNodeWithTag("page").getBoundsInRoot().bottom.toPx() }
        compose.onNodeWithTag("page").performTouchInput { moveTo(Offset(from.x, end - 5f)) }
        compose.mainClock.advanceTimeBy(3_000)
        val first = compose.runOnUiThread { state.firstVisibleItemIndex }
        assertTrue("The list moved on past the held row: $first", first > 10)
        // Resting, the finger ticks what comes under it.
        assertTrue("$ticked", ticked.size > first)
        assertEquals("None is left out", (3 until 3 + ticked.size).toList(), ticked)
        compose.onNodeWithTag("page").performTouchInput { up() }
        compose.mainClock.advanceTimeBy(500)
        val stopped = compose.runOnUiThread { state.firstVisibleItemIndex to ticked.size }
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals("Let go, it stops", stopped, compose.runOnUiThread { state.firstVisibleItemIndex to ticked.size })
        compose.mainClock.autoAdvance = true
    }

    /** The first row in sight, or the last one, held and slid away from the edge: the list doesn't run the other way. */
    @Test fun heldNearAnEdgeAndSlidAwayTheListStays() {
        page()
        compose.runOnUiThread { kotlinx.coroutines.runBlocking { state.scrollToItem(20) } }
        compose.waitForIdle()
        val height = with(compose.density) { compose.onNodeWithTag("page").getBoundsInRoot().bottom.toPx() }
        for ((from, to) in listOf(height * 0.1f to height * 0.1f + 60f, height - 20f to height - 80f)) {
            val was = compose.runOnIdle { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
            hold(Offset(150f, from))
            slide(Offset(150f, to))
            compose.mainClock.advanceTimeBy(1_000)
            assertEquals(was, compose.runOnIdle { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset })
            letGo()
            compose.runOnIdle { ticks.clear() }
        }
    }

    @Test fun aSecondFingerElsewhereDoesNotEndIt() {
        page()
        val rows = (0..8).map { row(it) }
        hold(rows[2])
        slide(rows[4])
        compose.onNodeWithTag("page").performTouchInput { down(1, rows[7]) }
        compose.mainClock.advanceTimeBy(700)
        compose.onNodeWithTag("page").performTouchInput { up(1); moveTo(0, rows[5]) }
        compose.waitForIdle()
        assertEquals(listOf(2, 3, 4, 5), ticked)
        compose.onNodeWithTag("page").performTouchInput { up(0) }
    }

    /** Held near the edge without sliding, the list stays, and a scroll without a hold ticks nothing. */
    @Test fun onlyAHoldThatSlidesDoes() {
        page()
        compose.onNodeWithTag("page").performTouchInput { down(Offset(150f, 1200f)); moveBy(Offset(0f, -300f)); moveBy(Offset(0f, -300f)); up() }
        compose.waitForIdle()
        assertFalse(ticks.on)
        assertTrue("It scrolled", state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0)
        val was = compose.runOnIdle { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
        val end = with(compose.density) { compose.onNodeWithTag("page").getBoundsInRoot().bottom.toPx() }
        hold(Offset(150f, end - 40f))
        slide(Offset(152f, end - 41f))
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(1, ticked.size)
        assertEquals(was, compose.runOnIdle { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset })
        letGo()
    }

    @Test fun theRowUnderTheFingerOrTheNearest() {
        val rows = listOf(TickRowAt(4, 100f, 200f), TickRowAt(5, 210f, 310f))
        assertEquals(4, placeAt(rows, 150f))
        assertEquals("Between two, the nearer", 5, placeAt(rows, 207f))
        assertEquals("Past the last", 5, placeAt(rows, 900f))
        assertEquals(4, placeAt(rows, -20f))
        assertNull(placeAt(emptyList(), 10f))
    }

    @Test fun fasterTheNearerTheEdge() {
        fun at(y: Float) = slideSpeed(y, top = 100f, bottom = 1100f, zone = 100f, most = 800f)
        assertEquals(0f, at(600f), 0f)
        assertEquals(-400f, at(150f), 0.1f)
        assertEquals("No faster past it", -800f, at(20f), 0.1f)
        assertEquals(800f, at(1500f), 0.1f)
        // Little in sight: the zones are a third of it each.
        assertEquals(0f, slideSpeed(175f, 100f, 250f, 100f, 800f), 0f)
        assertEquals(800f, slideSpeed(250f, 100f, 250f, 100f, 800f), 0.1f)
    }
}
