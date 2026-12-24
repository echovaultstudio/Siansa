package app.siansa.ui

import android.app.Application
import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.Locale

/**
 * The Time Machine's months and a sound's song count are written as the phone's language writes them, and change with it
 * while the page is open (they're read from the page's configuration, not from Java's own setting).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-420dpi", application = Application::class)
class NumbersInTheirLanguageTest {
    @get:Rule val compose = createComposeRule()

    private var language by mutableStateOf(Locale.UK)

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        val here = Configuration(LocalConfiguration.current).apply { setLocale(language) }
        SiansaTheme { CompositionLocalProvider(LocalConfiguration provides here) { Column { content() } } }
    }

    @Test fun theMonthsFollowThePhonesLanguage() {
        show { TimePicker(2026, null, LocalDate.of(2026, 12, 22), onYear = {}, onMonth = {}) }
        compose.onNodeWithText("May").assertExists()
        compose.onNodeWithText("Dec").assertExists()
        language = Locale.GERMANY
        compose.waitForIdle()
        compose.onNodeWithText("Mai").assertExists()
        compose.onNodeWithText("Dez").assertExists()
        compose.onAllNodesWithText("May").assertCountEquals(0)
    }

    @Test fun aSoundsSongCountFollowsThePhonesLanguage() {
        show { PickerRow("Synthesizer", 12_345, picked = false, full = false, look = MoodLook(0f, 0f), onTap = {}) }
        compose.onNodeWithText("12,345").assertExists()
        language = Locale.GERMANY
        compose.waitForIdle()
        compose.onNodeWithText("12.345").assertExists()
        compose.onAllNodesWithText("12,345").assertCountEquals(0)
    }
}
