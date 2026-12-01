package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.siansa.data.HomeLook
import app.siansa.data.LookVariant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

/**
 * Home's rows sit evenly whatever their look (the owner, 30 Nov: "I want even spacing for all cards on home screen and
 * also the spacing slider to acknowledge"). The sweep that day found a list and cover rows 4 dp lower under their title
 * and 8 dp longer beneath, grids with gaps of 4 and of 8, and tiles 130, 140 and 150 dp wide.
 */
@RunWith(RobolectricTestRunner::class)
// Real text drawing, for the air above a title's letters (Robolectric's own measures no letters).
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h1600dp-xxhdpi", application = Application::class)
class EvenHomeTest {
    @get:Rule val compose = createComposeRule()

    private fun items(n: Int) = (1..n).map { i -> HomeItem(key = "k$i", title = "Mix $i", subtitle = "40 tracks", open = {}) }

    private data class Shown(val look: HomeLook, val variant: LookVariant? = null, val gap: Dp = 24.dp, val count: Int = 6)
    private var shown by mutableStateOf(Shown(HomeLook.TILES))
    /** The air above a title's letters, as Home has it. */
    private var air = 0.dp

    private fun start() {
        compose.setContent {
            SiansaTheme {
                val s = shown
                androidx.compose.runtime.key(s) {
                    CompositionLocalProvider(LocalSectionGap provides s.gap, LocalLookVariant provides s.variant) {
                        air = headingAir()
                        Column {
                            HomeLookRow(s.look, "row", "A row", items(s.count), openAll = {})
                            Box(Modifier.fillMaxWidth().height(10.dp).testTag("after"))
                        }
                    }
                }
            }
        }
    }

    private fun row(look: HomeLook, variant: LookVariant? = null, gap: Dp = 24.dp, count: Int = 6) {
        shown = Shown(look, variant, gap, count)
        compose.waitForIdle()
    }

    private fun near(what: String, expected: Dp, actual: Dp) = assertEquals(what, expected.value, actual.value, 0.6f)
    /** The top of the row: its title's, with the gap above it. */
    private fun top() = compose.onNodeWithText("A row").getBoundsInRoot().top
    private fun after() = compose.onNodeWithTag("after").getBoundsInRoot().top

    /**
     * What a row shows first is as far under its title in every look. A list's and cover rows' lines have 8 dp of
     * their own room above their picture, so their title keeps 4; they stood 4 dp lower than tiles and grids.
     */
    @Test fun everyLookStartsAsFarUnderItsTitle() {
        start()
        row(HomeLook.TILES)
        val tiles = compose.onNodeWithTag("shelfRow").getBoundsInRoot().top - top()
        row(HomeLook.GRID)
        near("Shortcut grid", tiles, compose.onAllNodesWithTag("tileGridTile").onFirst().getBoundsInRoot().top - top())
        row(HomeLook.LIST)
        near("List: its first picture", tiles, compose.onAllNodesWithTag("homeLookListRow").onFirst().getBoundsInRoot().top + Space.Small - top())
        row(HomeLook.COVER_ROWS, count = 3)
        near("Cover rows: its first cover", tiles, compose.onAllNodesWithTag("coverRow").onFirst().getBoundsInRoot().top + Space.Small - top())
    }

    /** A list ends where its last picture's line does: the 8 dp of room under it are the next row's gap, not more. */
    @Test fun aListAndCoverRowsAddNothingUnderTheirLastLine() {
        start()
        row(HomeLook.LIST)
        near("List", compose.onAllNodesWithTag("homeLookListRow").onLast().getBoundsInRoot().bottom - Space.Small, after())
        row(HomeLook.COVER_ROWS, count = 3)
        near("Cover rows", compose.onAllNodesWithTag("coverRow").onLast().getBoundsInRoot().bottom - Space.Small, after())
    }

    /**
     * Cover rows with more than one column end in their page dots, which keep the same room under them as above
     * (issue #782). 1.8.5 took the room under them away: 8 dp above, none below.
     */
    @Test fun coverRowsDotsKeepTheirRoomBelow() {
        start()
        row(HomeLook.COVER_ROWS, count = 5)
        val dots = compose.onNodeWithTag("coverRowsDots").getBoundsInRoot()
        val column = compose.onAllNodesWithTag("coverRowsColumn").onFirst().getBoundsInRoot()
        near("Under the dots as above them", dots.top - column.bottom, after() - dots.bottom)
    }

    /** One gap between a grid's tiles, whichever its shape: three a row and One featured had 4 dp, the others 8. */
    @Test fun everyGridHasTheSameGap() {
        start()
        val d = compose.density.density
        for (variant in listOf(LookVariant.TWO, LookVariant.THREE, LookVariant.BIG)) {
            row(HomeLook.GRID, variant)
            val tiles = compose.onAllNodesWithTag("tileGridTile").fetchSemanticsNodes().map { it.boundsInRoot }
            val perRow = if (variant == LookVariant.THREE) 3 else 2
            near("$variant: gap beside", Space.Small, ((tiles[1].left - tiles[0].right) / d).dp)
            near("$variant: gap under", Space.Small, ((tiles[perRow].top - tiles[0].bottom) / d).dp)
        }
        row(HomeLook.COVER_GRID, LookVariant.FEATURED)
        val big = compose.onNodeWithTag("homeFeatured").fetchSemanticsNode().boundsInRoot
        val cells = compose.onAllNodesWithTag("homeCoverGridCell").fetchSemanticsNodes().map { it.boundsInRoot }
        near("One featured: gap beside the big square", Space.Small, ((cells[0].left - big.right) / d).dp)
        near("One featured: gap under it", Space.Small, ((cells[2].top - big.bottom) / d).dp)
    }

    /** Arrange Home's Spacing moves every look's top, the ones without a heading too. */
    @Test fun everyLookFollowsTheSpacing() {
        start()
        for (gap in listOf(Space.Small, Space.Large)) {
            row(HomeLook.BUTTON, gap = gap)
            near("Play button at $gap", gap + air, compose.onNodeWithTag("homeLookButton").getBoundsInRoot().top)
            row(HomeLook.LIST, gap = gap)
            val tight = compose.onAllNodesWithTag("homeLookListRow").onFirst().getBoundsInRoot().top
            row(HomeLook.LIST, gap = gap + Space.Small)
            near("List moves with the gap", tight + Space.Small, compose.onAllNodesWithTag("homeLookListRow").onFirst().getBoundsInRoot().top)
        }
    }

    /**
     * A card with no title over it starts where a title's letters would (the owner, 1 Dec: "the top of your listening
     * card doesn't respect the spacing"): its gap was to the card, a title's to its line, with some air above the
     * letters, so a card stood that air closer to the row above.
     */
    @Test fun aCardWithoutATitleStartsWhereATitlesLettersDo() {
        start()
        row(HomeLook.TILES)
        org.junit.Assert.assertTrue("The air above a title's letters: $air", air > Space.Tight && air < Space.Medium)
        // The title's node is its line with the gap above it.
        val letters = top() + shown.gap + air
        row(HomeLook.BUTTON)
        near("Play button", letters, compose.onNodeWithTag("homeLookButton").getBoundsInRoot().top)
    }

    @Test fun homesCornersAndTilesAreOneValueEach() {
        assertEquals(16.dp, Corner.Card)
        assertEquals(8.dp, Corner.Piece)
        assertEquals(140.dp, HOME_TILE)
        assertEquals(HOME_TILE, tileWidth(app.siansa.data.CrateSize.BIG))
        assertEquals(Corner.Piece, QUICK_TILE_CORNER)
        assertTrue(abs(Space.Medium.value - (Space.Tight + Space.Small).value) < 0.01f)
    }

    private fun assertTrue(b: Boolean) = org.junit.Assert.assertTrue(b)
}
