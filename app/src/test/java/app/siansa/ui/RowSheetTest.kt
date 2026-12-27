package app.siansa.ui

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import app.siansa.data.HomeLook
import app.siansa.data.HomeSection
import app.siansa.data.LookVariant
import app.siansa.data.PictureColours
import app.siansa.mix.ArtistsFrom
import app.siansa.mix.CardRow
import app.siansa.mix.PinnedCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A row's cog is one sheet for every row of Home: the same lines, in the same places, whatever the row and its card type. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h1600dp-xxhdpi", application = Application::class)
class RowSheetTest {
    @get:Rule val compose = createComposeRule()

    /** What every cog has, top to bottom. */
    private val lines = listOf("rowOnHome", "homeTitleShown", "homeCardLines", "rowLook", "rowLayout", "rowAmount", "rowEdge", "rowPicture", "rowNames", "rowColour")

    private var of by mutableStateOf(RowOf(HomeSection.RECENT))
    private var row by mutableStateOf(CardRow())
    private var opened by mutableStateOf(emptySet<String>())
    private var letters by mutableStateOf(1f)
    private val given = mutableListOf<CardRow>()
    private var resets = 0

    private fun sheet(own: RowOwn = RowOwn(artistsFrom = ArtistsFrom.BOTH)) = compose.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, letters)) {
            SiansaTheme {
                key(of, row, opened) {
                    RowSheet(of, row, onRow = { given += it }, onDismiss = {}, onReset = { resets++ }, needs = null, own = own.linesOf(of.section), sheet = false, opened = opened)
                }
            }
        }
    }

    private fun place(tag: String): Rect = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    @Test fun everyRowsCogHasTheSameLinesInTheSamePlaces() = sameForEveryRow()

    /** A longer word would take a second line then, and the lines under it another place. */
    @Test fun inLargeTextToo() {
        letters = 1.3f
        sameForEveryRow()
    }

    private fun sameForEveryRow() {
        sheet()
        compose.waitForIdle()
        val same = lines.map(::place)
        assertEquals("one under the other", same.map { it.top }, same.map { it.top }.sorted())
        for (section in HomeSection.entries.filter { it.lookable } + HomeSection.CARDS) for (beats in listOf(false, true)) {
            of = RowOf(section, beats = beats)
            row = cameAs(of)
            compose.waitForIdle()
            assertEquals("$section, Siansa Beats' $beats", same, lines.map(::place))
            // Its own lines come after them, and Reset last.
            assertEquals("$section", 1, compose.onAllNodesWithTag("rowReset").fetchSemanticsNodes().size)
        }
    }

    @Test fun everyCardTypesTooInEachOfItsLayouts() {
        letters = 1.3f
        sheet()
        compose.waitForIdle()
        val same = lines.map(::place)
        for (section in listOf(HomeSection.RECENT, HomeSection.MADE_FOR_YOU, HomeSection.QUICK, HomeSection.TIME_MACHINE)) for (look in HomeLook.OFFERED) {
            for (layout in LookVariant.of(look, section).ifEmpty { listOf(null) }) {
                of = RowOf(section)
                row = CardRow(look, layout)
                compose.waitForIdle()
                assertEquals("$section $look $layout", same, lines.map(::place))
            }
        }
    }

    @Test fun howManyIsPickedWhereTheRowIsSwiped() {
        row = CardRow(HomeLook.LIST, most = 20)
        opened = setOf("amount")
        sheet()
        compose.onNodeWithTag("rowAmount").assertIsEnabled().assertTextContains("Up to 20")
        compose.onNodeWithTag("rowMost-50").performClick()
        assertEquals(50, given.last().most)
        compose.onNodeWithTag("rowAmount").assertTextContains("Up to 50")
    }

    @Test fun theEdgeIsPickedWhereTheRowIsSwipedFromSideToSide() {
        row = CardRow(HomeLook.TILES)
        opened = setOf("edge")
        sheet()
        compose.onNodeWithTag("rowEdge").assertIsEnabled().assertTextContains("As Home")
        compose.onNodeWithTag("rowEdge-edge").performClick()
        assertEquals(app.siansa.data.HomeEdge.EDGE, given.last().edge)
        compose.onNodeWithTag("rowEdge").assertTextContains("Edge to edge")
        compose.onNodeWithTag("rowEdge-line").performClick()
        assertEquals(app.siansa.data.HomeEdge.IN_LINE, given.last().edge)
        // As Home is no edge of its own.
        compose.onNodeWithTag("rowEdge-home").performClick()
        assertEquals(null, given.last().edge)
    }

    @Test fun aRowWithNothingToSwipeToTheEdgeHasNoEdgeToPick() {
        row = CardRow(HomeLook.CAROUSEL)
        opened = setOf("edge")
        sheet()
        compose.onNodeWithTag("rowEdge").assertIsNotEnabled().assertTextContains("Its front cover is in the middle")
        assertTrue(compose.onAllNodesWithTag("rowEdge-edge").fetchSemanticsNodes().isEmpty())
        row = CardRow(HomeLook.COVER_GRID)
        compose.onNodeWithTag("rowEdge").assertIsNotEnabled().assertTextContains("Nothing to swipe")
        assertTrue(given.isEmpty())
    }

    @Test fun aLineTheCardTypeSettlesSaysHowAndCantBePressed() {
        row = CardRow(HomeLook.LIST)
        sheet()
        for ((line, says) in mapOf("rowLayout" to "Up to four to a card", "rowPicture" to "Its cover", "rowNames" to "Beside the picture")) {
            compose.onNodeWithTag(line).assertIsNotEnabled().assertTextContains(says)
        }
        for (line in listOf("rowOnHome", "homeTitleShown", "homeCardLines", "rowLook", "rowColour")) compose.onNodeWithTag(line).assertIsEnabled()
        // Shortcuts' small tiles have no room for a line: its switch is off, whatever was chosen.
        of = RowOf(HomeSection.QUICK)
        row = CardRow(HomeLook.GRID)
        compose.onNodeWithTag("homeCardLines").assertIsNotEnabled().assertTextContains("No room on small tiles")
        assertTrue(given.isEmpty())
    }

    @Test fun allNineCardTypesAreInEveryRowsCog() {
        opened = setOf("look")
        sheet()
        for (section in listOf(HomeSection.ON_THIS_DAY, HomeSection.QUICK, HomeSection.TIME_MACHINE, HomeSection.PORTAL_MAP, HomeSection.BOOKS, HomeSection.CARDS)) {
            of = RowOf(section)
            row = cameAs(of)
            compose.waitForIdle()
            given.clear()
            for (look in HomeLook.OFFERED) compose.onNodeWithTag("homeLook-${look.id}").performScrollTo().performClick()
            assertEquals("$section", HomeLook.OFFERED, given.map { it.look })
        }
    }

    /** A change shows at once in the sheet and is given as it's made; a line's options open under it and close again. */
    @Test fun aChangeIsGivenAtOnce() {
        row = CardRow(HomeLook.WIDE)
        sheet()
        compose.onNodeWithTag("homeTitleShown").performClick()
        compose.onNodeWithTag("homeTitleShown").performClick()
        assertEquals(listOf(false, true), given.map { it.title })
        given.clear()
        compose.onNodeWithTag("lookVariant-no_play").assertDoesNotExist()
        compose.onNodeWithTag("rowLayout").performClick()
        compose.onNodeWithTag("lookVariant-no_play").performScrollTo().performClick()
        compose.onNodeWithTag("rowColour").performScrollTo().performClick()
        compose.onNodeWithTag("rowColour-glow").performScrollTo().performClick()
        assertEquals(listOf(LookVariant.NO_PLAY to null, LookVariant.NO_PLAY to PictureColours.GLOW), given.map { it.variant to it.ownColour })
        compose.onNodeWithTag("rowLayout").performScrollTo().performClick()
        compose.onNodeWithTag("lookVariant-no_play").assertDoesNotExist()
    }

    @Test fun whatOnlyOneRowHasIsInItsLastPart() {
        sheet()
        compose.onNodeWithText("THIS ROW").assertDoesNotExist()
        for ((section, own) in mapOf(HomeSection.QUICK to listOf("rowPinned", "rowFill"), HomeSection.ON_THIS_DAY to listOf("rowMemories"),
            HomeSection.TIME_MACHINE to listOf("rowRange"), HomeSection.ARTIST_RADIOS to listOf("rowArtistsFrom"))) {
            of = RowOf(section)
            row = cameAs(of)
            compose.waitForIdle()
            compose.onNodeWithText("THIS ROW").assertExists()
            for (line in own) assertTrue("$section $line", place(line).top > place("rowColour").bottom && place(line).bottom < place("rowReset").top + 1f)
        }
    }

    @Test fun resetShowsTheRowAsItCame() {
        of = RowOf(HomeSection.ON_THIS_DAY)
        row = CardRow(HomeLook.LIST, title = false)
        sheet()
        compose.onNodeWithTag("rowSummary").assertTextContains("List")
        compose.onNodeWithTag("rowReset").performScrollTo().performClick()
        assertEquals(1, resets)
        compose.onNodeWithTag("rowSummary").assertTextContains("Stories")
    }

    /** Every row in Arrange Home has a cog, and each opens the sheet with that row in it; a change there is that row's. */
    @Test fun everyRowInArrangeHomeOpensItsOwn() {
        val changed = mutableListOf<HomeSection>()
        var hidden = emptySet<HomeSection>()
        val listed = HomeSection.entries.filter { it.lookable }
        var at by mutableStateOf(listed.first())
        compose.setContent {
            SiansaTheme {
                key(at) {
                    // With Siansa Beats: its rows are tagged, and come with its covers.
                    ArrangeHomeSheet(listOf(app.siansa.data.HomeRow.of(at)), emptySet(), onChange = {}, onHiddenChange = { hidden = it }, onDismiss = {}, asPage = true,
                        holds = beatsRows(true, memories = true) + shownRows(true), onRowChange = { section, _ -> changed += section }, own = RowOwn(artistsFrom = ArtistsFrom.BOTH))
                }
            }
        }
        for (section in listed) {
            at = section
            compose.waitForIdle()
            compose.onNodeWithTag("homeLookCog").performClick()
            compose.onNodeWithTag("rowSheet").assertExists()
            for (line in lines) compose.onNodeWithTag(line).assertExists()
            compose.onNodeWithTag("rowOnHome").performClick()
            assertEquals("$section", setOf(section), hidden)
            compose.onNodeWithTag("homeTitleShown").performClick()
            assertEquals(section, changed.last())
            compose.onNodeWithTag("rowSettingsDone").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("rowSheet").assertDoesNotExist()
        }
        assertEquals(listed, changed)
    }

    /** One of your cards has the same sheet, with its name and contents under This row. */
    @Test fun aCardOfYoursHasTheSameSheet() {
        var kept = PinnedCard("c1", "Mine", row = CardRow(HomeLook.SPOTLIGHT))
        var contents = 0
        compose.setContent {
            SiansaTheme { CardRowSheet(kept, PictureColours.COVERS, onChange = { kept = it }, onDismiss = {}, onContents = { contents++ }, sheet = false, opened = setOf("name")) }
        }
        for (line in lines) compose.onNodeWithTag(line).assertExists()
        compose.onNodeWithTag("rowSummary").assertTextContains("Spotlight")
        compose.onNodeWithTag("rowOnHome").performClick()
        assertEquals(false, kept.shown)
        compose.onNodeWithTag("cardNameField").assertExists()
        compose.onNodeWithTag("cardContents").performScrollTo().performClick()
        assertEquals(1, contents)
        compose.onNodeWithTag("rowReset").performScrollTo().performClick()
        // As it was made: its card type is its own again, its name and whether it's shown stay.
        assertEquals(Triple("Mine", false, null), Triple(kept.title, kept.shown, kept.row))
    }
}
