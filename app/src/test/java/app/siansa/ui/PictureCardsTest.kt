package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.geometry.Offset
import app.siansa.data.HomeLook
import app.siansa.data.LookVariant
import app.siansa.net.TrackFeatures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Stories, Spotlight and Wide: three card types any row of Home can be. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h1600dp-xxhdpi", application = Application::class)
class PictureCardsTest {
    @get:Rule val compose = createComposeRule()

    private val three = listOf(HomeLook.STORIES, HomeLook.SPOTLIGHT, HomeLook.WIDE)
    private val did = mutableListOf<String>()
    private val names = listOf("Around", "Beside", "Climbing")
    private fun items(n: Int) = (1..n).map { i -> HomeItem("k$i", names[i - 1], "Line $i", "cover-$i", open = { did += "open $i" }, play = { did += "play $i" }) }

    private var look by mutableStateOf(HomeLook.STORIES)
    private var titled by mutableStateOf(true)
    private var layout by mutableStateOf<LookVariant?>(null)
    private var shown by mutableStateOf(emptyList<HomeItem>())

    private fun row() = compose.setContent {
        SiansaTheme {
            CompositionLocalProvider(LocalCoverDraw provides { _, _, _, _, _ -> }, LocalSectionTitleShown provides titled, LocalLookVariant provides layout) {
                Column { HomeLookRow(look, "row", "A row", shown) }
            }
        }
    }

    private fun count(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size
    private fun bounds(tag: String) = compose.onAllNodesWithTag(tag).onFirst().fetchSemanticsNode().boundsInRoot

    /** As every row's: the gap above it stays, and the cards move up by the title's own height. */
    @Test fun withoutItsTitleTheCardsStay() {
        shown = items(3)
        row()
        for (one in three) {
            look = one
            titled = true
            compose.waitForIdle()
            assertEquals("$one", 1, count("sectionTitle"))
            val top = bounds("pictureCard").top
            titled = false
            compose.waitForIdle()
            assertEquals("$one", 0, count("sectionTitle"))
            assertTrue("$one at ${bounds("pictureCard").top}, was at $top", bounds("pictureCard").top < top && bounds("pictureCard").top > 0f)
        }
    }

    @Test fun aTapOpensAndAHoldPlays() {
        shown = items(3)
        row()
        for (one in three) {
            look = one
            compose.waitForIdle()
            compose.onAllNodesWithTag("pictureCard").onFirst().performTouchInput { longClick(Offset(width / 2f, 20f)) }
            compose.onNodeWithText("Around").performClick()
            assertEquals("$one", listOf("play 1", "open 1"), did)
            did.clear()
        }
    }

    /** Wide's is the one with a Play, and its layout can leave it out. */
    @Test fun aWideCardHasPlay() {
        shown = items(3)
        row()
        for (one in three - HomeLook.WIDE) { look = one; compose.waitForIdle(); assertEquals("$one", 0, count("pictureCardPlay")) }
        look = HomeLook.WIDE
        compose.waitForIdle()
        compose.onAllNodesWithTag("pictureCardPlay", useUnmergedTree = true).onFirst().performClick()
        assertEquals(listOf("play 1"), did)
        layout = LookVariant.NO_PLAY
        compose.waitForIdle()
        assertEquals(0, count("pictureCardPlay"))
        // Something that only opens (a radio) has none.
        layout = LookVariant.WITH_PLAY
        shown = items(3).map { it.copy(play = null) }
        compose.waitForIdle()
        assertEquals(0, count("pictureCardPlay"))
    }

    /** One thing alone is as wide as the page, not one card at the left of an empty row; a story alone is a hero. */
    @Test fun oneThingAloneFillsThePage() {
        shown = items(1)
        row()
        for (one in listOf(HomeLook.SPOTLIGHT, HomeLook.WIDE)) {
            look = one
            compose.waitForIdle()
            val card = bounds("pictureCard")
            val page = compose.onNodeWithTag("pictureCards").fetchSemanticsNode().boundsInRoot
            assertEquals("$one", page.right - card.right, card.left - page.left, 1f)
            assertTrue("$one is ${card.width} of ${page.width}", card.width > page.width * 0.85f)
        }
        look = HomeLook.STORIES
        compose.waitForIdle()
        assertEquals(0, count("pictureCard"))
        assertEquals(1, count("homeHero"))
    }

    /** What's new today says so, on its own card alone. */
    @Test fun whatIsNewSaysSo() {
        shown = items(3).mapIndexed { i, item -> item.copy(kicker = "1 YEAR AGO", fresh = i == 0) }
        row()
        assertEquals(1, count("pictureCardNew"))
        for (one in listOf(HomeLook.SPOTLIGHT, HomeLook.WIDE)) {
            look = one
            compose.waitForIdle()
            compose.onNodeWithText("NEW · 1 YEAR AGO").assertExists()
        }
    }

    @Test fun theSmallWordsOverAName() {
        val old = HomeItem("a", "A", open = {}, kicker = "1 YEAR AGO")
        assertEquals("1 YEAR AGO", kickerOf(old, null))
        assertEquals("1 YEAR AGO · RELAXED", kickerOf(old, "Relaxed"))
        // Where there's little room the mood is first, so it's what stays.
        assertEquals("RELAXED · 1 YEAR AGO", kickerOf(old, "Relaxed", moodFirst = true))
        assertEquals("NEW · 1 YEAR AGO", kickerOf(old.copy(fresh = true), null))
        // Another row's things have none of their own.
        assertEquals("", kickerOf(HomeItem("b", "B", open = {}), null))
        assertEquals("RELAXED", kickerOf(HomeItem("b", "B", open = {}), "Relaxed"))
    }

    /** The mood a card says is the one whose colour it's painted in, however bright that was made. */
    @Test fun aCardsMoodIsNamedByItsColour() {
        for (mood in MOODS) {
            val songs = listOf(TrackFeatures("s", "a", null, null, null, moods = mapOf(mood.keys.first() to 0.9), genres = emptyMap()))
            assertEquals(mood.label, moodName(moodPaint(songs)!!))
        }
    }
}
