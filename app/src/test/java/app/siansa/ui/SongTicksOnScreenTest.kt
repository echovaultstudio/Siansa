package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import app.siansa.AppGraph
import app.siansa.data.Song
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Holding a song in a list ticks it, taps tick others, and the bar's buttons take them all (issue #2083). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h900dp-xxhdpi", application = Application::class)
class SongTicksOnScreenTest {
    @get:Rule val compose = createComposeRule()
    private val graph = AppGraph(RuntimeEnvironment.getApplication())
    private val songs = listOf("Harbour Lights", "Undertow", "North Pier").mapIndexed { i, t -> Song("s$i", t, artist = "Glass Harbour", durationSec = 200) }
    private val ticks = SongTicks()
    private var played = 0
    private var removed: List<Int>? = null
    private var removing = true
    private var tickFirst: () -> Unit = {}
    private var shown by mutableStateOf<List<Song>?>(songs)

    @After fun close() = graph.history.close()

    private fun page(covers: Boolean = false, inQueue: Boolean = false, canRemove: Boolean = true) = compose.setContent {
        SiansaTheme {
            CompositionLocalProvider(
                LocalGraph provides graph, LocalNav provides rememberNavController(), LocalSnack provides SnackbarHostState(), LocalSongTicks provides ticks,
            ) {
                val list = rememberTickList("songs", shown, remove = if (canRemove) ({ places, done -> removed = places; if (removing) done() }) else null)
                val actions = rememberTickActions(ticks)
                Column {
                    TickTopBar(ticks)
                    shown.orEmpty().forEachIndexed { i, s ->
                        SongRow(s, onClick = { played++ }, tick = TickSpot(list, i), leading = if (covers) null else "${i + 1}", showCover = covers)
                    }
                    if (ticks.on) Box(Modifier.height(64.dp)) { TickButtons(actions.buttons(inQueue)) }
                }
                actions.Sheets(inQueue)
            }
        }
    }

    private fun count(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size

    private fun hold(title: String) = compose.onNodeWithText(title).performTouchInput { longClick() }

    @Test fun holdingTicksAndTapsTickMoreInsteadOfPlaying() {
        page()
        hold("Undertow")
        compose.onNodeWithText("1 selected").assertExists()
        assertEquals("The song's card stays closed", 0, count("songCard"))
        assertEquals("Every row has its mark, and no ⋮", 3 to 0, count("songTick") to count("songMore"))
        compose.onNodeWithText("Harbour Lights").performClick()
        compose.onNodeWithText("2 selected").assertExists()
        compose.onNodeWithText("Harbour Lights").assertIsOn()
        compose.onNodeWithText("North Pier").assertIsOff()
        assertEquals("Nothing plays", 0, played)
        assertEquals(listOf("s0", "s1"), ticks.songs().map { it.id })
        compose.onNodeWithTag("tickAll").performClick()
        compose.onNodeWithText("3 selected").assertExists()
        assertEquals("All are", 0, count("tickAll"))
        compose.onNodeWithTag("tickStop").performClick()
        compose.waitForIdle()
        assertEquals(0 to 3, count("songTick") to count("songMore"))
        compose.onNodeWithText("Harbour Lights").performClick()
        assertEquals("A tap plays again", 1, played)
    }

    @Test fun theDotsStillOpenTheSongsCard() {
        page()
        compose.onAllNodesWithTag("songMore")[0].performClick()
        compose.onNodeWithTag("songCard").assertExists()
        assertFalse(ticks.on)
    }

    @Test fun aListWithCoversHasTheMarksOnThem() {
        page(covers = true)
        hold("Undertow")
        assertEquals(3, count("songTick"))
        compose.onNodeWithText("Undertow").assertIsOn()
    }

    @Test fun likeTakesThemAllAndEnds() {
        page()
        hold("Undertow")
        compose.onNodeWithText("North Pier").performClick()
        compose.onNodeWithTag("tickLike").performClick()
        compose.waitForIdle()
        assertFalse(ticks.on)
        assertTrue("Asked of the liked songs", graph.favorites.changes.value.keys.containsAll(listOf("s1", "s2")))
        assertFalse("s0" in graph.favorites.changes.value)
    }

    @Test fun moreHasTheRestAndRemovesFromTheList() {
        page()
        hold("Undertow")
        compose.onNodeWithTag("tickMore").performClick()
        for (tag in listOf("tickPlayNow", "tickPlayNext", "tickDownload")) assertEquals(tag, 1, count(tag))
        assertEquals("Playlist is on the bar", 0, count("tickAddToPlaylist"))
        compose.onNodeWithTag("tickRemoveFromList").performClick()
        compose.waitForIdle()
        assertEquals(listOf(1), removed)
        assertFalse(ticks.on)
    }

    @Test fun whatCouldNotBeRemovedStaysTicked() {
        removing = false
        page()
        hold("Undertow")
        compose.onNodeWithTag("tickMore").performClick()
        compose.onNodeWithTag("tickRemoveFromList").performClick()
        compose.waitForIdle()
        assertEquals(listOf(1), removed)
        assertEquals(listOf("s1"), ticks.songs().map { it.id })
    }

    /** New picks: the songs shown before can't be liked or selected any more once they're off the page. */
    @Test fun aListLoadingAgainLetsGoOfItsSongs() {
        page()
        hold("Undertow")
        shown = null
        compose.waitForIdle()
        assertFalse(ticks.on)
        ticks.tickAll()
        assertEquals(emptyList<Song>(), ticks.songs())
        shown = songs.take(1)
        compose.waitForIdle()
        hold("Harbour Lights")
        assertEquals(listOf("s0"), ticks.songs().map { it.id })
        assertFalse("All there is, is ticked", ticks.moreToTick)
    }

    /** A list in a row of its page: scrolled out of sight its ticks stay, and another month ends them. */
    @Test fun aListScrolledAwayKeepsItsTicksUntilThePageChanges() {
        var inSight by mutableStateOf(true)
        var month by mutableStateOf(1)
        compose.setContent {
            CompositionLocalProvider(LocalSongTicks provides ticks) {
                EndTicksOnChange(month)
                if (inSight) rememberTickList("top", songs, scrolls = true).let { list -> tickFirst = { ticks.toggle(TickSpot(list, 0)) } }
            }
        }
        compose.runOnIdle { tickFirst() }
        inSight = false
        compose.waitForIdle()
        assertEquals(listOf("s0"), ticks.songs().map { it.id })
        month = 2
        compose.waitForIdle()
        assertFalse(ticks.on)
    }

    @Test fun theBarsButtonsAreEquallyWideAndInItsMiddle() {
        page()
        hold("Undertow")
        val bar = compose.onNodeWithTag("tickBar").getBoundsInRoot()
        val buttons = listOf("tickLike", "tickQueue", "tickPlaylist", "tickMore").map { compose.onNodeWithTag(it).getBoundsInRoot() }
        for (b in buttons) assertEquals((bar.right - bar.left).value / 4, (b.right - b.left).value, 0.5f)
        val icons = listOf("Like", "Queue", "Playlist", "More").map { compose.onNodeWithText(it, useUnmergedTree = true).getBoundsInRoot() }
        for ((b, label) in buttons.zip(icons)) {
            assertEquals("The words are in the middle", ((b.left + b.right) / 2).value, ((label.left + label.right) / 2).value, 0.5f)
            // The icon is 24 dp, Space.Tight above the words: as much room over the icon as under the words.
            assertEquals((label.top - Space.Tight - 24.dp - b.top).value, (b.bottom - label.bottom).value, 1f)
        }
    }

    @Test fun aListThatKeepsItsSongsOffersNoRemove() {
        page(canRemove = false)
        hold("Undertow")
        compose.onNodeWithTag("tickMore").performClick()
        assertEquals(1 to 0, count("tickPlayNow") to count("tickRemoveFromList"))
    }

    @Test fun theQueueHasRemoveAndPlayNextOnItsBar() {
        page(inQueue = true)
        hold("Harbour Lights")
        assertEquals(listOf(1, 1, 1, 1, 0, 0), listOf("tickRemove", "tickNext", "tickLike", "tickMore", "tickQueue", "tickPlaylist").map(::count))
        compose.onNodeWithTag("tickMore").performClick()
        assertEquals(listOf(1, 1, 0, 0), listOf("tickAddToPlaylist", "tickDownload", "tickPlayNow", "tickRemoveFromList").map(::count))
        compose.onNodeWithTag("tickAddToPlaylist").assertExists()
        compose.runOnIdle { ticks.clear() }
        hold("Harbour Lights")
        compose.onNodeWithTag("tickRemove").performClick()
        assertEquals(listOf(0), removed)
    }
}
