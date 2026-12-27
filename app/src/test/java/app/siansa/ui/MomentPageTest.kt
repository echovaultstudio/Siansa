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

    /** From Siansa Beats 1.8 it makes Today's mix too (issue #2025): nothing says this phone's takes the moment. */
    @Test fun whileSiansaBeatsMakesTodaysMixItSaysWhenThatTakesTheMoment() {
        assertTrue("Today's mix takes them when it's made" in momentWhoWords(beats = true, today = true))
        assertTrue("made on this phone" !in momentWhoWords(beats = true, today = true))
        assertEquals(momentWhoWords(beats = false), momentWhoWords(beats = false, today = true))
    }

    @Test fun aSwitchChangesItsPartOfTheMoment() {
        show()
        val was = options
        compose.onNodeWithTag("situation-Light").performClick()
        assertEquals(was.copy(light = !was.light), options)
    }

    @Test fun aPartThatsOnWithoutItsPermissionIsMissingIt() {
        val on = SituationOptions(weather = true, movement = true, light = true)
        assertEquals(listOf(MomentPermission.WEATHER, MomentPermission.MOVEMENT), MomentPermission.missing(on, sdk = 35) { false })
        assertEquals(emptyList<MomentPermission>(), MomentPermission.missing(on, sdk = 35) { true })
        assertEquals("off, it needs none", emptyList<MomentPermission>(), MomentPermission.missing(SituationOptions(), sdk = 35) { false })
        assertEquals("before Android 10 steps need none", listOf(MomentPermission.WEATHER), MomentPermission.missing(on, sdk = 28) { false })
        assertEquals(listOf(MomentPermission.MOVEMENT), MomentPermission.missing(on, sdk = 35) { it == android.Manifest.permission.ACCESS_COARSE_LOCATION })
    }

    @Test fun aMissingPermissionIsSaidWithAWayToAllowIt() {
        var missing by mutableStateOf(listOf(MomentPermission.WEATHER))
        val allowed = mutableListOf<MomentPermission>()
        compose.setContent { SiansaTheme { Column { MomentParts(options, beats, note = null, missing = missing, onAllow = { allowed += it }) { options = it } } } }
        assertTrue(says("Weather needs your location") && !says("Movement needs your activity"))
        compose.onNodeWithTag("momentAllow-WEATHER").performClick()
        assertEquals(listOf(MomentPermission.WEATHER), allowed)
        missing = emptyList()
        compose.waitForIdle()
        compose.onNodeWithTag("momentAllow-WEATHER").assertDoesNotExist()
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
