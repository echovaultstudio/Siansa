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
 * Home's rows sit evenly whatever their look. The sweep that day found a list and cover rows 4 dp lower under their title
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
     * What a row shows first is as far under its title in every look.
     */
    @Test fun everyLookStartsAsFarUnderItsTitle() {
        start()
        row(HomeLook.TILES)
        val tiles = compose.onNodeWithTag("shelfRow").getBoundsInRoot().top - top()
        row(HomeLook.GRID)
        near("Shortcut grid", tiles, compose.onAllNodesWithTag("tileGridTile").onFirst().getBoundsInRoot().top - top())
        row(HomeLook.LIST)
        near("List", tiles, compose.onAllNodesWithTag("listPane").onFirst().getBoundsInRoot().top - top())
        row(HomeLook.COVER_GRID)
        near("Grid", tiles, compose.onAllNodesWithTag("homeCoverGridCell").onFirst().getBoundsInRoot().top - top())
    }

    /** A list ends where its panes do: the gap under them is the next row's. */
    @Test fun aListAddsNothingUnderItsPanes() {
        start()
        row(HomeLook.LIST)
        near("List", compose.onAllNodesWithTag("listPane").onFirst().getBoundsInRoot().bottom, after())
    }

    /** Every pane of a list is as wide, and its lines as tall whatever they say; the next pane shows its edge. */
    @Test fun aListsPanesAndLinesAreEven() {
        start()
        row(HomeLook.LIST, count = 6)
        val panes = compose.onAllNodesWithTag("listPane").fetchSemanticsNodes().map { it.boundsInRoot }
        assertEquals(2, panes.size)
        val d = compose.density.density
        near("Between two panes", Space.Small, ((panes[1].left - panes[0].right) / d).dp)
        near("The page's margin", Space.Page, (panes[0].left / d).dp)
        val lines = compose.onAllNodesWithTag("listLine").fetchSemanticsNodes().map { it.boundsInRoot.height / d }
        assertTrue(lines.all { abs(it - lines[0]) < 0.6f })
        // Six are three and three: both panes end where their lines do.
        val ends = compose.onAllNodesWithTag("listLine").fetchSemanticsNodes().map { it.boundsInRoot.bottom }.max()
        panes.forEach { near("Under a pane's last line", Space.Tight, ((it.bottom - ends) / d).dp) }
        // One pane alone fills the page between its margins.
        row(HomeLook.LIST, count = 3)
        val alone = compose.onNodeWithTag("listPane").getBoundsInRoot()
        near("One pane's right margin", 360.dp - Space.Page, alone.right)
    }

    /** A row that's swiped has as many cards as its How many says; a grid has its own number. */
    @Test fun howManyLimitsARowThatsSwiped() {
        var most by mutableStateOf(5)
        compose.setContent {
            SiansaTheme { CompositionLocalProvider(LocalRowMost provides most) { HomeLookRow(HomeLook.LIST, "row", "A row", items(12), openAll = {}) } }
        }
        // Five are three and two; six would be three and three.
        assertEquals(5, compose.onAllNodesWithTag("listLine").fetchSemanticsNodes().size)
        most = 4
        compose.waitForIdle()
        assertEquals(1, compose.onAllNodesWithTag("listPane").fetchSemanticsNodes().size)
    }

    /** Another card type takes its own number at once, though the row's cards are the same ones. */
    @Test fun aRowsNewTypeCountsItsCardsAgain() {
        val same = items(12)
        var look by mutableStateOf(HomeLook.LIST)
        compose.setContent {
            SiansaTheme { CompositionLocalProvider(LocalRowMost provides 4, LocalGridSize provides 8) { HomeLookRow(look, "row", "A row", same, openAll = {}) } }
        }
        compose.onNodeWithText("Mix 5").assertDoesNotExist()
        look = HomeLook.GRID
        compose.waitForIdle()
        compose.onNodeWithText("Mix 5").assertExists()
    }

    /** One gap between a grid's tiles, whichever it is: One featured had 4 dp, the others 8. */
    @Test fun everyGridHasTheSameGap() {
        start()
        val d = compose.density.density
        run {
            row(HomeLook.GRID, LookVariant.TWO)
            val tiles = compose.onAllNodesWithTag("tileGridTile").fetchSemanticsNodes().map { it.boundsInRoot }
            near("Shortcuts: gap beside", Space.Small, ((tiles[1].left - tiles[0].right) / d).dp)
            near("Shortcuts: gap under", Space.Small, ((tiles[2].top - tiles[0].bottom) / d).dp)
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
            row(HomeLook.GRID, LookVariant.WIDE, gap = gap)
            near("Slim card at $gap", gap + air, compose.onNodeWithTag("slimCard").getBoundsInRoot().top)
            row(HomeLook.BANNER, gap = gap)
            near("Hero at $gap", gap + air, compose.onNodeWithTag("homeHero").getBoundsInRoot().top)
            row(HomeLook.LIST, gap = gap)
            val tight = compose.onAllNodesWithTag("listPane").onFirst().getBoundsInRoot().top
            row(HomeLook.LIST, gap = gap + Space.Small)
            near("List moves with the gap", tight + Space.Small, compose.onAllNodesWithTag("listPane").onFirst().getBoundsInRoot().top)
        }
    }

    /**
     * A card with no title over it starts where a title's letters would: its gap was to the card, a title's to its line, with some air above the
     * letters, so a card stood that air closer to the row above.
     */
    @Test fun aCardWithoutATitleStartsWhereATitlesLettersDo() {
        start()
        row(HomeLook.TILES)
        org.junit.Assert.assertTrue("The air above a title's letters: $air", air > Space.Tight && air < Space.Medium)
        // The title's node is its line with the gap above it.
        val letters = top() + shown.gap + air
        row(HomeLook.GRID, LookVariant.WIDE)
        near("Slim card", letters, compose.onNodeWithTag("slimCard").getBoundsInRoot().top)
    }

    @Test fun homesCornersAndTilesAreOneValueEach() {
        // The corners as the look comes; `CornersTest` checks that a shortcut's is a piece's, whatever the look.
        assertEquals(16f, app.siansa.data.GlassLook.Default.cardCornerDp)
        assertEquals(8f, app.siansa.data.GlassLook.Default.pieceCornerDp)
        assertEquals(140.dp, HOME_TILE)
        assertEquals(HOME_TILE, tileWidth(app.siansa.data.CrateSize.BIG))
        assertTrue(abs(Space.Medium.value - (Space.Tight + Space.Small).value) < 0.01f)
    }

    private fun assertTrue(b: Boolean) = org.junit.Assert.assertTrue(b)
}
