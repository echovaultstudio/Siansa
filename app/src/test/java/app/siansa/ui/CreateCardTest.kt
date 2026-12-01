package app.siansa.ui

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Arrange Home's Create a card, and its card colours folded to one line until opened (the owner, 30 Nov).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h1600dp-xxhdpi", application = Application::class)
class CreateCardTest {
    @get:Rule val compose = createComposeRule()

    @Test fun theColoursAreFoldedUntilOpened() {
        compose.setContent { SiansaTheme { ArrangeHomeSheet(app.siansa.data.HomeSection.default.map(app.siansa.data.HomeRow::of), emptySet(), onChange = {}, onHiddenChange = {}, onDismiss = {}, asPage = true, onCreateCard = {}) } }
        compose.onNodeWithTag("homeCardColours").assertDoesNotExist()
        compose.onNodeWithTag("homeCardColour").performClick()
        compose.onNodeWithTag("homeCardColours").assertExists()
        compose.onNodeWithTag("homeCardColour").performClick()
        compose.onNodeWithTag("homeCardColours").assertDoesNotExist()
    }

    @Test fun createACardOffersItsKinds() {
        val made = mutableListOf<String>()
        compose.setContent { SiansaTheme { ArrangeHomeSheet(app.siansa.data.HomeSection.default.map(app.siansa.data.HomeRow::of), emptySet(), onChange = {}, onHiddenChange = {}, onDismiss = {}, asPage = true, onCreateCard = { made += it }) } }
        compose.onNodeWithTag("createCard").performClick()
        for (kind in NewCard.entries) compose.onNodeWithTag("createCard-${kind.id}").assertExists()
        compose.onNodeWithTag("createCard-beats").performClick()
        assertEquals(listOf("beats"), made)
        // A second Shortcuts card is left out for the time being (the owner, 30 Nov).
        assertEquals(listOf("new", "beats"), NewCard.entries.map { it.id })
        compose.onNodeWithTag("createCardKinds").assertDoesNotExist()
    }
}
