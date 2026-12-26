package app.siansa.data

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The colour of the open tab's name on the classic bar: the theme's at first, kept when chosen, and the theme's for a word it doesn't know. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class TabNameColourTest {
    private fun settings() = SettingsRepository(ApplicationProvider.getApplicationContext())

    @Test fun theThemesAtFirstAndKeptWhenChosen() {
        assertEquals(TabNameColour.THEME, settings().state.value.classicTabName)
        for (colour in TabNameColour.entries) {
            settings().setClassicTabName(colour)
            // Read again from what was saved, as the app does when it starts.
            assertEquals(colour, settings().state.value.classicTabName)
        }
    }

    @Test fun anUnknownWordIsTheThemes() {
        assertEquals(TabNameColour.THEME, TabNameColour.of(null))
        assertEquals(TabNameColour.THEME, TabNameColour.of("gold"))
        for (colour in TabNameColour.entries) assertEquals(colour, TabNameColour.of(colour.id))
    }

    /** Short, plain names that fit a bar of three. */
    @Test fun threeChoicesInPlainWords() {
        assertEquals(listOf("Theme", "Accent", "Plain"), TabNameColour.entries.map { it.label })
    }
}
