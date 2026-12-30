package app.siansa.ui

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import app.siansa.data.CardNames
import app.siansa.data.HomeLook
import app.siansa.data.HomeSection
import app.siansa.data.LookVariant
import app.siansa.data.PictureColours
import app.siansa.mix.ArtistsFrom
import app.siansa.mix.CardRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A row's cog is one sheet for every row of Home: the lines that change something for it, in one order. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h1600dp-xxhdpi", application = Application::class)
class RowSheetTest {
    @get:Rule val compose = createComposeRule()

    /** What every cog has, top to bottom. */
    private val lines = listOf("rowOnHome", "rowLook", "rowLayout", "rowAmount", "rowPicture", "rowNames", "rowColour", "homeTitleShown", "homeCardLines")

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
    private fun there(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    /** The lines [of] set as [row] has something to choose on. */
    private fun choices(): List<String> = rowLines(of, row).let { l ->
        lines.filter { line ->
            when (line) {
                "rowLayout" -> l.layout == null
                "rowAmount" -> l.amount == null
                "rowPicture" -> l.pictures == null
                "rowNames" -> l.names == null
                "rowColour" -> l.colour == null || l.blackWhite == null
                "homeTitleShown" -> l.title == null
                "homeCardLines" -> l.descriptions == null
                else -> true
            }
        }
    }

    @Test fun aCogHasOnlyTheLinesThatChangeSomethingInOneOrder() = onlyWhatWorks()

    /** A longer word would take a second line then, and a line another height than the rest. */
    @Test fun inLargeTextToo() {
        letters = 1.3f
        onlyWhatWorks()
    }

    private fun onlyWhatWorks() {
        sheet()
        compose.waitForIdle()
        val line = place("rowOnHome").height
        for (section in HomeSection.entries.filter { it.lookable } + HomeSection.CARDS) for (beats in listOf(false, true)) for (look in cardTypes(RowOf(section, beats = beats)) ) {
            of = RowOf(section, beats = beats)
            row = asDrawn(of, CardRow(look))
            compose.waitForIdle()
            val on = choices()
            assertEquals("$section, Siansa Beats' $beats, $look", on, lines.filter(::there))
            assertEquals("$section $look: one under the other", on.map { place(it).top }, on.map { place(it).top }.sorted())
            for (tag in on - "rowLook") assertEquals("$section $look: $tag is one line", line, place(tag).height, 1f)
            assertTrue("$section", there("rowReset"))
        }
    }

    /** Where you're heading is one mix: a type made for several draws the same Hero, so it isn't offered, nor is a next three. */
    @Test fun aRowOfOneThingIsOfferedOnlyWhatDrawsItAnotherWay() {
        of = RowOf(HomeSection.PORTAL_HEADING, beats = true)
        row = CardRow(HomeLook.TILES)
        opened = setOf("layout")
        sheet()
        assertEquals(listOf(HomeLook.BANNER, HomeLook.SPOTLIGHT, HomeLook.WIDE, HomeLook.LIST), cardTypes(of))
        // One set to Tiles before is drawn as a Hero, and its cog says so.
        compose.onNodeWithTag("homeLook-banner").assertIsSelected()
        compose.onNodeWithTag("homeLook-tiles").assertDoesNotExist()
        compose.onNodeWithTag("lookVariant-hero").assertExists()
        compose.onNodeWithTag("lookVariant-hero3").assertDoesNotExist()
        assertTrue("Nothing is changed by looking", given.isEmpty())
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

    /** Under Colour, and beside the row's own colour: one takes nothing from the other. */
    @Test fun blackAndWhiteIsUnderColour() {
        row = CardRow(HomeLook.CAROUSEL).withColour(PictureColours.GLOW)
        sheet()
        compose.onNodeWithTag("rowBlackWhite").assertDoesNotExist()
        compose.onNodeWithTag("rowColour").performScrollTo().performClick()
        compose.onNodeWithTag("rowBlackWhite").performScrollTo().performClick()
        assertEquals(listOf(true to PictureColours.GLOW), given.map { it.blackWhite to it.ownColour })
        compose.onNodeWithTag("rowColour").assertTextContains("B&W · Glow")
        given.clear()
        // A radio is a coloured card, with no picture to take the colour from.
        of = RowOf(HomeSection.RADIOS)
        opened = setOf("colour")
        compose.onNodeWithTag("rowColour-glow").assertExists()
        compose.onNodeWithTag("rowBlackWhite").assertDoesNotExist()
        assertTrue(given.isEmpty())
    }

    /** Covers shown as they are have no colour to choose, and can still be in black and white. */
    @Test fun aRowWithNoColourOfItsOwnStillHasBlackAndWhite() {
        row = CardRow(HomeLook.TILES)
        opened = setOf("colour")
        for (look in HomeLook.OFFERED) for (names in CardNames.entries) if (rowLines(of, CardRow(look, names = names)).colour != null) row = CardRow(look, names = names)
        assertTrue("a row without a colour", rowLines(of, row).colour != null)
        sheet()
        compose.onNodeWithTag("rowColours").assertDoesNotExist()
        compose.onNodeWithTag("rowBlackWhite").performScrollTo().performClick()
        assertEquals(listOf(true), given.map { it.blackWhite })
    }

    /** The one chosen is in sight as the cog opens, however far along it is. */
    @Test fun theChosenCardTypeIsInSight() {
        row = CardRow(HomeLook.LEAD)
        sheet()
        compose.onNodeWithTag("homeLook-lead").assertIsDisplayed().assertIsSelected()
    }

    @Test fun everyCardTypeIsInEveryRowsCog() {
        sheet()
        for (section in listOf(HomeSection.ON_THIS_DAY, HomeSection.QUICK, HomeSection.TIME_MACHINE, HomeSection.PORTAL_MAP, HomeSection.PORTAL_HEADING, HomeSection.BOOKS, HomeSection.CARDS)) {
            of = RowOf(section)
            row = cameAs(of)
            compose.waitForIdle()
            given.clear()
            for (look in cardTypes(of)) {
                compose.onNodeWithTag("rowLook").performScrollTo().performScrollToNode(hasTestTag("homeLook-${look.id}"))
                compose.onNodeWithTag("homeLook-${look.id}").performClick()
            }
            assertEquals("$section", cardTypes(of), given.map { it.look })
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

    @Test fun resetBringsTheCardTypeItCameWithIntoSight() {
        row = CardRow(HomeLook.PLAIN)
        sheet()
        compose.onNodeWithTag("rowReset").performScrollTo().performClick()
        compose.onNodeWithTag("homeLook-${cameAs(of).look.id}").performScrollTo().assertIsDisplayed().assertIsSelected()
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
            for (line in own) assertTrue("$section $line", place(line).top > place(choices().last()).bottom && place(line).bottom < place("rowReset").top + 1f)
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
                    ArrangeHomeSheet(listOf(app.siansa.data.HomeRow.of(at)), emptySet(), onChange = {}, onHiddenChange = { hidden = it },
                        holds = beatsRows(true, memories = true) + shownRows(true), onRowChange = { section, _ -> changed += section }, own = RowOwn(artistsFrom = ArtistsFrom.BOTH))
                }
            }
        }
        for (section in listed) {
            at = section
            compose.waitForIdle()
            compose.onNodeWithTag("homeLookCog").performClick()
            compose.onNodeWithTag("rowSheet").assertExists()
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
}
