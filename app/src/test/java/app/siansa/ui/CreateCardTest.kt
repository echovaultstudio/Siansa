package app.siansa.ui

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import app.siansa.data.RecentPlay
import app.siansa.mix.CardLook
import app.siansa.mix.CardSource
import app.siansa.mix.PinnedCard
import app.siansa.mix.pinnedCardProblem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Arrange Home's Create a card, one of them a Shortcuts card, and its card colours folded to one line until opened
 * (the owner, 30 Nov).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h1600dp-xxhdpi", application = Application::class)
class CreateCardTest {
    @get:Rule val compose = createComposeRule()

    @Test fun theColoursAreFoldedUntilOpened() {
        compose.setContent { SiansaTheme { ArrangeHomeSheet(app.siansa.data.HomeSection.default, emptySet(), onChange = {}, onHiddenChange = {}, onDismiss = {}, asPage = true, onCreateCard = {}) } }
        compose.onNodeWithTag("homeCardColours").assertDoesNotExist()
        compose.onNodeWithTag("homeCardColour").performClick()
        compose.onNodeWithTag("homeCardColours").assertExists()
        compose.onNodeWithTag("homeCardColour").performClick()
        compose.onNodeWithTag("homeCardColours").assertDoesNotExist()
    }

    @Test fun createACardOffersItsKinds() {
        val made = mutableListOf<String>()
        compose.setContent { SiansaTheme { ArrangeHomeSheet(app.siansa.data.HomeSection.default, emptySet(), onChange = {}, onHiddenChange = {}, onDismiss = {}, asPage = true, onCreateCard = { made += it }) } }
        compose.onNodeWithTag("createCard").performClick()
        for (kind in NewCard.entries) compose.onNodeWithTag("createCard-${kind.id}").assertExists()
        compose.onNodeWithTag("createCard-shortcuts").performClick()
        assertEquals(listOf("shortcuts"), made)
        compose.onNodeWithTag("createCardKinds").assertDoesNotExist()
    }

    /** A Shortcuts card needs a name alone: it's filled from pages' pins afterwards. */
    @Test fun aShortcutsCardHoldsWhatsPinnedToIt() {
        val card = PinnedCard.new("Morning").copy(source = CardSource.SHORTCUTS, look = CardLook.GRID)
        assertNull(pinnedCardProblem(card, audioMuseReady = false, booksReady = false))
        assertEquals("Give the card a name.", pinnedCardProblem(card.copy(title = ""), audioMuseReady = false, booksReady = false))
        assertEquals("Shortcuts: nothing pinned yet", card.detail)
        assertEquals("Shortcuts: 2 pinned", card.copy(shortcuts = listOf(RecentPlay("album/1", "A"), RecentPlay("latest/beats-new", "New for you"))).detail)
    }
}
