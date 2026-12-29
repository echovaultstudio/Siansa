package app.siansa.data

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The colour of the open tab's name, one for each bar: the Classic bar's is the theme's at first and the Floating bar's the
 * accent; each is kept when chosen, and a word it doesn't know is the bar's first colour.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class TabNameColourTest {
    @org.junit.Before fun before() = installedBefore()

    private fun settings() = SettingsRepository(ApplicationProvider.getApplicationContext())

    @Test fun theThemesAtFirstAndKeptWhenChosen() {
        assertEquals(TabNameColour.THEME, settings().state.value.classicTabName)
        for (colour in TabNameColour.entries) {
            settings().setClassicTabName(colour)
            // Read again from what was saved, as the app does when it starts.
            assertEquals(colour, settings().state.value.classicTabName)
        }
    }

    @Test fun theFloatingBarsIsTheAccentAtFirstAndKeptApartFromTheClassicBars() {
        assertEquals(TabNameColour.ACCENT, settings().state.value.floatingTabName)
        for (colour in TabNameColour.entries) {
            settings().setFloatingTabName(colour)
            assertEquals(colour, settings().state.value.floatingTabName)
            // The Classic bar's own choice is left as it was.
            assertEquals(TabNameColour.THEME, settings().state.value.classicTabName)
        }
        assertEquals(TabNameColour.ACCENT, TabNameColour.of("gold", TabNameColour.ACCENT))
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
