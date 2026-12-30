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
 * Arrange Home's Create a card, and its card colours folded to one line until opened.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h1600dp-xxhdpi", application = Application::class)
class CreateCardTest {
    @get:Rule val compose = createComposeRule()

    /** Every card takes its colour from its own picture: Arrange Home has no colour for them all. */
    @Test fun homeHasNoColourOfItsOwnToChoose() {
        compose.setContent { SiansaTheme { ArrangeHomeSheet(app.siansa.data.HomeSection.default.map(app.siansa.data.HomeRow::of), emptySet(), onChange = {}, onHiddenChange = {}, onDismiss = {}, asPage = true, onCreateCard = {}) } }
        compose.onNodeWithTag("homeCardColour").assertDoesNotExist()
        compose.onNodeWithTag("homeCardColours").assertDoesNotExist()
    }

    @Test fun newCardOpensItsPageStraightAway() {
        var made = 0
        compose.setContent { SiansaTheme { ArrangeHomeSheet(app.siansa.data.HomeSection.default.map(app.siansa.data.HomeRow::of), emptySet(), onChange = {}, onHiddenChange = {}, onDismiss = {}, asPage = true, onCreateCard = { made++ }) } }
        compose.onNodeWithTag("createCard").performClick()
        assertEquals(1, made)
    }
}
