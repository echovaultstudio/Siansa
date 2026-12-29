package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Left and right on the TV's remote move a slider at once (issue #1707): how far each press goes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SliderKeysTest {
    @get:Rule val compose = createComposeRule()

    /** Right still held as down leaves the slider: its release comes to the next control, so the place is kept before. */
    @OptIn(ExperimentalTestApi::class)
    @Test fun leavingWithAKeyStillDownKeepsThePlace() {
        var at by mutableStateOf(1f)
        val kept = mutableListOf<Float>()
        compose.setContent {
            Column {
                Box(Modifier.size(50.dp).testTag("slider").tvSliderKeys(at, 0f..5f, 1f, { at = it }, { kept += at }, tv = true).focusable())
                Box(Modifier.size(50.dp).testTag("next").focusable())
            }
        }
        compose.onNodeWithTag("slider").requestFocus()
        compose.onNodeWithTag("slider").performKeyInput {
            keyDown(Key.DirectionRight)
            keyDown(Key.DirectionDown)
        }
        compose.onNodeWithTag("next").assertIsFocused()
        assertEquals(listOf(2f), kept)
    }

    /** Going past a slider without moving it saves nothing. */
    @OptIn(ExperimentalTestApi::class)
    @Test fun passingASliderKeepsNothing() {
        val kept = mutableListOf<Float>()
        compose.setContent {
            Column {
                Box(Modifier.size(50.dp).testTag("slider").tvSliderKeys(1f, 0f..5f, 1f, {}, { kept += 1f }, tv = true).focusable())
                Box(Modifier.size(50.dp).testTag("next").focusable())
            }
        }
        compose.onNodeWithTag("slider").requestFocus()
        compose.onNodeWithTag("slider").performKeyInput { pressKey(Key.DirectionDown) }
        compose.onNodeWithTag("next").assertIsFocused()
        assertEquals(emptyList<Float>(), kept)
    }

    @Test fun aShortSliderMovesOnePlaceAPress() {
        assertEquals(2f, sliderKeyed(1f, 0f..5f, 1f, right = true))
        assertEquals(0f, sliderKeyed(1f, 0f..5f, 1f, right = false))
    }

    @Test fun itStopsAtItsEnds() {
        assertEquals(5f, sliderKeyed(5f, 0f..5f, 1f, right = true))
        assertEquals(0f, sliderKeyed(0f, 0f..5f, 1f, right = false))
    }

    @Test fun theFadesAndTheEqualiserGoOnePlaceAtATime() {
        // Fade in and out: 0 to 600 ms in 25s, 24 places. A band of the equaliser: -12 to +12 dB, 24 places.
        assertEquals(25f, remoteStep(0f..600f, 25f))
        assertEquals(1f, remoteStep(-12f..12f, 1f))
        assertEquals(-11f, sliderKeyed(-12f, -12f..12f, 1f, right = true))
    }

    @Test fun aLongSliderGoesEndToEndInAFewPresses() {
        // A percentage in ones: four at a time, so 0 to 100 is 25 presses.
        assertEquals(4f, remoteStep(0f..100f, 1f))
        var at = 0f
        var presses = 0
        while (at < 100f) { at = sliderKeyed(at, 0f..100f, 1f, right = true); presses++ }
        assertEquals(REMOTE_PRESSES, presses)
    }

    @Test fun aSliderWithoutPlacesGoesInTwentyFifths() {
        assertEquals(4f, remoteStep(0f..100f, 0f))
    }

    @Test fun upAndDownLeaveTheSliderAndLeftAndRightStay() {
        assertEquals(FocusDirection.Up, sliderExit(Key.DirectionUp))
        assertEquals(FocusDirection.Down, sliderExit(Key.DirectionDown))
        assertEquals(null, sliderExit(Key.DirectionLeft))
        assertEquals(null, sliderExit(Key.DirectionRight))
    }
}
