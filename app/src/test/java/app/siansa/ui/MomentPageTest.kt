package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import app.siansa.situation.SituationOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Use the moment, a page of its own: one set of switches for whoever makes the mixes. While Siansa Beats makes Home's
 * mixes, each switch says what Siansa Beats does with it, or that it's Today's mix's alone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h1400dp-420dpi")
class MomentPageTest {
    @get:Rule val compose = createComposeRule()

    private var beats by mutableStateOf(false)
    private var options by mutableStateOf(SituationOptions())
    private val switches = listOf("Weather", "Movement", "Light", "Charging", "Listening device")

    private fun show() = compose.setContent { SiansaTheme { Column { MomentParts(options, beats, note = null) { options = it } } } }

    private fun says(words: String) = compose.onAllNodesWithText(words, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun theFiveSwitchesAreThereWhoeverMakesTheMixes() {
        show()
        for (name in switches) compose.onNodeWithTag("situation-$name").assertExists()
        beats = true
        compose.waitForIdle()
        for (name in switches) compose.onNodeWithTag("situation-$name").assertExists()
    }

    @Test fun withSiansaBeatsEachSwitchSaysWhatItDoesWithIt() {
        beats = true
        show()
        compose.onNodeWithTag("situation-Weather").assertTextContains("Siansa Beats gets one word of it", substring = true)
        compose.onNodeWithTag("situation-Movement").assertTextContains("Siansa Beats' livelier mixes come first", substring = true)
        compose.onNodeWithTag("situation-Light").assertTextContains("Siansa Beats' calmer mixes come first", substring = true)
        for (name in listOf("Charging", "Listening device")) compose.onNodeWithTag("situation-$name").assertTextContains("Only for mixes made on this phone.", substring = true)
        assertTrue(says("a pull down on Home asks at any time"))
    }

    @Test fun withThePhoneMakingThemNothingIsSaidOfSiansaBeatsOnTheSwitches() {
        show()
        assertTrue(!says("Siansa Beats gets one word") && !says("Only for mixes made on this phone."))
        assertTrue(says("Today's mix and your vibes' mixes, made on this phone, take all that's switched on"))
    }

    /** While Siansa Beats picks Today's mix's songs (issue #2025), the page says which of the moment it gets for that. */
    @Test fun whoUsesItSaysSiansaBeatsPartInTodaysMix() {
        val picks = "Siansa Beats picks Today's mix's songs with the weather, the movement and the light."
        assertTrue(picks in momentWhoWords(beats = false, beatsPicks = true))
        assertTrue(picks in momentWhoWords(beats = true, beatsPicks = true))
        assertTrue(momentWhoWords(beats = true, beatsPicks = true).endsWith("a pull down on Home asks at any time."))
        assertTrue(picks !in momentWhoWords(beats = false) && picks !in momentWhoWords(beats = true))
        compose.setContent { SiansaTheme { Column { MomentParts(options, beats, note = null, beatsPicks = true) { options = it } } } }
        assertTrue(says(picks))
    }

    @Test fun aSwitchChangesItsPartOfTheMoment() {
        show()
        val was = options
        compose.onNodeWithTag("situation-Light").performClick()
        assertEquals(was.copy(light = !was.light), options)
    }

    /** Siansa Beats is told the weather, the movement and the light: only a change to one of them asks for its mixes again. */
    @Test fun onlyWhatSiansaBeatsIsToldIsAReasonToAskAgain() {
        val base = SituationOptions()
        assertNotEquals(momentForBeats(base), momentForBeats(base.copy(weather = !base.weather)))
        assertNotEquals(momentForBeats(base), momentForBeats(base.copy(movement = !base.movement)))
        assertNotEquals(momentForBeats(base), momentForBeats(base.copy(light = !base.light)))
        assertEquals(momentForBeats(base), momentForBeats(base.copy(charging = !base.charging, device = !base.device)))
    }
}
