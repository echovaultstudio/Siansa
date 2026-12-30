package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.siansa.data.Album
import app.siansa.data.Artist
import app.siansa.data.HomeRow
import app.siansa.data.HomeSection
import app.siansa.data.PictureColours
import app.siansa.data.Playlist
import app.siansa.data.SearchResults
import app.siansa.mix.PinnedCard
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pinning a page to Home: a shortcut and a card are two lines, each on its own. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h1600dp-xxhdpi", application = Application::class)
class PinToHomeTest {
    @get:Rule val compose = createComposeRule()

    private var shortcut by mutableStateOf(false)
    private var card by mutableStateOf(false)

    /** The theme, with covers drawn as empty boxes. */
    private fun show(content: @Composable () -> Unit) = compose.setContent {
        SiansaTheme { CompositionLocalProvider(LocalCoverDraw provides { _, _, m, _, _ -> Box(m) }, content = content) }
    }

    private fun sheet(canBeACard: Boolean) = show {
        PageActions("Gym", "48 songs", null, false, shortcut = PinToggle(shortcut) { shortcut = !shortcut },
            card = if (canBeACard) PinToggle(card) { card = !card } else null, download = null, onDownload = {}, onQueue = {}, onPlaylist = {})
    }

    @Test fun aPageIsPinnedAsEitherOrBoth() {
        sheet(canBeACard = true)
        compose.onNodeWithText("Pin as a card").performClick()
        assertEquals(false to true, shortcut to card)
        compose.onNodeWithText("On Home as a card").assertExists()
        compose.onNodeWithText("Add to Shortcuts").performClick()
        assertEquals(true to true, shortcut to card)
        compose.onNodeWithTag("pageCard").performClick()
        assertEquals(true to false, shortcut to card)
    }

    /** A vibe's pin is among Home's mixes: in the card's place, in its own words, also on a sheet it closes. */
    @Test fun aVibesPinSaysWhereItGoes() {
        var closed = 0
        show {
            PageActions("Rainy Sunday", "40 songs", null, false, shortcut = PinToggle(shortcut) { shortcut = !shortcut },
                card = PinToggle(card, CardPinWords.AMONG_MIXES) { card = !card }.closing { closed++ },
                download = null, onDownload = {}, onQueue = {}, onPlaylist = {})
        }
        assertEquals(1, compose.onAllNodesWithTag("pageCard").fetchSemanticsNodes().size)
        compose.onNodeWithText("Pin to Home").performClick()
        assertEquals(false to true, shortcut to card)
        assertEquals(1, closed)
        compose.onNodeWithText("On Home").assertExists()
    }

    /** A vibe's bar is a playlist's (+, Play, Shuffle): its mix controls are a line of its +. */
    @Test fun aVibesOwnLinesDoWhatTheySay() {
        val tapped = mutableListOf<String>()
        show { androidx.compose.foundation.layout.Column { VibeActionLines({ tapped += "shape" }, { tapped += "rename" }, { tapped += "delete" }) } }
        listOf("Shape your sound", "Rename", "Delete vibe").forEach { compose.onNodeWithText(it).performClick() }
        assertEquals(listOf("shape", "rename", "delete"), tapped)
    }

    /** The mix controls say in their own sheet why the mix couldn't be made again: it covers the page's messages. */
    @Test fun theMixControlsSayWhatWentWrong() {
        show { ShapeSound(busy = false, canReset = true, onReset = { shortcut = true }, problem = "No songs like that") {} }
        compose.onNodeWithText("No songs like that").assertExists()
        compose.onNodeWithTag("vibeReset").performClick()
        assertEquals(true, shortcut)
    }

    @Test fun aPageThatCantBeACardHasOnlyTheShortcut() {
        sheet(canBeACard = false)
        compose.onNodeWithTag("pagePin").assertExists()
        assertEquals(0, compose.onAllNodesWithTag("pageCard").fetchSemanticsNodes().size)
    }

    @Test fun aBooksPinOffersBothToo() {
        compose.setContent { SiansaTheme { PinMenu(PinToggle(shortcut) { shortcut = !shortcut }, PinToggle(card) { card = !card }) } }
        compose.onNodeWithTag("pinPage").performClick()
        compose.onNodeWithTag("pinCard").performClick()
        assertEquals(false to true, shortcut to card)
        compose.onNodeWithTag("pinPage").performClick()
        compose.onNodeWithText("Take the card off Home").assertExists()
        compose.onNodeWithTag("pinShortcut").performClick()
        assertEquals(true to true, shortcut to card)
    }

    @Test fun aPinnedPagesCogTakesItOffHome() {
        var removed = 0
        val pinned = PinnedCard.ofPage("playlist/1", "Gym", null)!!
        compose.setContent { SiansaTheme { CardRowSheet(pinned, PictureColours.COVERS, onChange = {}, onDismiss = {}, onContents = {}, onRemove = { removed++ }, sheet = false) } }
        compose.onNodeWithTag("cardRemove").performScrollTo().performClick()
        assertEquals(1, removed)
    }

    @Test fun aPinnedPageIsTakenOffFromItsRowInArrangeHome() {
        var order by mutableStateOf(listOf(HomeRow.card("c1"), HomeRow.of(HomeSection.QUICK), HomeRow.card("c2")))
        var asked by mutableStateOf<HomeRow?>(null)
        compose.setContent {
            SiansaTheme {
                ArrangeHomeSheet(order, emptySet(), onChange = {}, onHiddenChange = {}, onDismiss = {}, asPage = true,
                    cardTitles = mapOf("c1" to "Gym", "c2" to "By rules"), pinned = setOf(HomeRow.card("c1")), onTakeOff = { asked = it })
                asked?.let { row -> TakeOffHomeDialog("Gym", TakeOff.PAGE, { asked = null }) { order = order - row } }
            }
        }
        // Only the pinned page has the button; Keep keeps it.
        compose.onNodeWithTag("arrangeTakeOff").performClick()
        compose.onNodeWithText("Keep").performClick()
        compose.onNodeWithText("Gym").assertExists()
        // Taken off, its row leaves the open list; the others stay.
        compose.onNodeWithTag("arrangeTakeOff").performClick()
        compose.onNodeWithTag("takeOffHome").performClick()
        compose.onNodeWithText("Gym").assertDoesNotExist()
        compose.onNodeWithTag("arrangeTakeOff").assertDoesNotExist()
        compose.onNodeWithText("By rules").assertExists()
    }

    @Test fun aRowThatsBackReturnsToTheOpenList() {
        val all = listOf(HomeRow.card("c1"), HomeRow.card("c2"), HomeRow.card("c3"))
        var order by mutableStateOf(all - all[1])
        compose.setContent {
            SiansaTheme {
                ArrangeHomeSheet(order, emptySet(), onChange = {}, onHiddenChange = {}, onDismiss = {}, asPage = true, cardTitles = mapOf("c1" to "Gym", "c2" to "Sunday", "c3" to "Rain"))
            }
        }
        compose.onNodeWithText("Sunday").assertDoesNotExist()
        order = all
        compose.waitForIdle()
        val tops = listOf("Gym", "Sunday", "Rain").map { compose.onNodeWithText(it).fetchSemanticsNode().positionInRoot.y }
        assertEquals("In its place", tops.sorted(), tops)
    }

    @Test fun aCardAFullPhoneCantKeepIsSaid() = kotlinx.coroutines.runBlocking {
        val said = mutableListOf<String>()
        assertEquals(false, cardSaved({ said += it }) { throw java.io.IOException("No space left on device") })
        assertEquals(1, said.size)
        assertEquals(true, cardSaved({ said += it }) {})
        assertEquals(1, said.size)
    }

    @Test fun aPartPinnedOnThePortalIsTakenOffToo() {
        val part = HomeRow.of(HomeSection.PORTAL_TIMES)
        var order by mutableStateOf(listOf(part, HomeRow.of(HomeSection.QUICK)))
        var hidden by mutableStateOf(emptySet<HomeSection>())
        var takenOff: HomeRow? = null
        compose.setContent {
            SiansaTheme {
                ArrangeHomeSheet(order, hidden, onChange = {}, onHiddenChange = { hidden = it }, onDismiss = {}, asPage = true,
                    pinned = setOf(part), onTakeOff = { takenOff = it; order = order - it; hidden = hidden + it.section })
            }
        }
        compose.onNodeWithTag("arrangeTakeOff").performClick()
        assertEquals(part, takenOff)
        compose.onNodeWithText("Forgotten favourites").assertDoesNotExist()
        // Hiding another row afterwards doesn't bring it back.
        compose.onNodeWithContentDescription("Hide Shortcuts").performClick()
        assertEquals(setOf(HomeSection.PORTAL_TIMES, HomeSection.QUICK), hidden)
    }

    @Test fun whatThePickerOffersAndFinds() {
        val lists = listOf(Playlist("p1", "Gym hard", 2), Playlist("p2", "Sunday", 9))
        assertEquals(listOf("liked", "favourite-albums", "favourite-artists", "playlist/p1", "playlist/p2"), firstChoices(lists).map { it.pin.route })
        val found = foundChoices(" hard GYM", lists, SearchResults(listOf(Artist("a", "Gym Class")), listOf(Album("al", "Gymnopédies", "Satie")), emptyList()))
        assertEquals(listOf("playlist/p1", "artist/a", "album/al"), found.map { it.pin.route })
        assertEquals(listOf(false, true, false), found.map { it.round })
    }

    @Test fun aPickIsAddedOnceAndOneThatsThereIsnt() {
        val picked = mutableListOf<String>()
        show { CardPageChoices("", {}, firstChoices(listOf(Playlist("p1", "Gym", 2))), onHome = { it == "liked" }) { picked += it.route } }
        compose.onNodeWithText("On Home as a card").performClick()
        compose.onNodeWithText("Gym").performClick()
        assertEquals(listOf("playlist/p1"), picked)
    }
}
