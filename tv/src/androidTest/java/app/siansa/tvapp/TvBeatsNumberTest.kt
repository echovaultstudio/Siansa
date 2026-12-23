package app.siansa.tvapp

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.siansa.SiansaApp
import app.siansa.ui.LocalGraph
import app.siansa.ui.SiansaTheme
import app.siansa.ui.ThemeChoice
import app.siansa.ui.ThemeMode
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Siansa Beats' number on the TV after the phone's setup (issue #1710; Gitar's review of #1715): it shows full screen
 * with its digits, Hide closes it and it stays closed while it waits, and being added shows for a moment, then goes.
 */
@RunWith(AndroidJUnit4::class)
class TvBeatsNumberTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun clear() = TvPhoneSetup.showForTest(null)

    private fun show(state: TvPhoneSetup.Beats?) {
        compose.runOnIdle { TvPhoneSetup.showForTest(state) }
        compose.waitForIdle()
    }

    private fun shown(count: Int) = compose.onAllNodesWithTag("tvBeatsNumber").assertCountEquals(count)

    @Test fun theNumberShowsHidesAndGoesOnceAdded() {
        TvPhoneSetup.showForTest(null)
        compose.setContent { SiansaTheme(ThemeChoice(mode = ThemeMode.DARK)) { TvBeatsNumber() } }
        shown(0)

        show(TvPhoneSetup.Beats.Waiting("066 929"))
        compose.onNodeWithTag("tvBeatsNumberDigits").assertTextEquals("066 929")
        compose.onNode(hasText("Hide") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        shown(0)

        // Still waiting, now with a problem: it stays closed.
        show(TvPhoneSetup.Beats.Waiting("066 929", "Siansa Beats isn't answering."))
        shown(0)

        // Added: it says so, then goes by itself.
        show(TvPhoneSetup.Beats.Added("Siansa TV (SHIELD)"))
        compose.onNodeWithText("✓ This TV was added as Siansa TV (SHIELD).").assertExists()
        compose.mainClock.advanceTimeBy(ADDED_SHOWS_MS + 500)
        compose.waitForIdle()
        shown(0)

        // A new setup's number shows again.
        show(TvPhoneSetup.Beats.Waiting("123 456"))
        compose.onNodeWithTag("tvBeatsNumberDigits").assertTextEquals("123 456")
    }

    @Test fun theNumberShowsOverTheWholeTvApp() {
        // The whole TV app, signed in or not (the sign-in screen or Home): the number shows over it all the same.
        val graph = (InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SiansaApp).graph
        TvPhoneSetup.showForTest(null)
        compose.setContent {
            CompositionLocalProvider(LocalGraph provides graph) {
                SiansaTheme(ThemeChoice(mode = ThemeMode.DARK)) { TvRoot(MutableStateFlow(null)) }
            }
        }
        shown(0)
        show(TvPhoneSetup.Beats.Waiting("066 929"))
        compose.onNodeWithTag("tvBeatsNumberDigits").assertTextEquals("066 929")
    }
}
