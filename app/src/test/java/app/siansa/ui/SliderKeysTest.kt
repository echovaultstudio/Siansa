package app.siansa.ui

import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import org.junit.Assert.assertEquals
import org.junit.Test

/** Left and right on the TV's remote move a slider at once (issue #1707): how far each press goes. */
class SliderKeysTest {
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
