package app.siansa.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import app.siansa.data.Mix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A page's colours stay put when it's shown again (issue #1622): no fade in from grey, the mix there at once. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SettledColourTest {
    @get:Rule val compose = createComposeRule()

    private val grey = Color(0xFF444444)
    private val red = Color(0xFF8A1020)
    private val blue = Color(0xFF102A8A)

    @Test fun aCoverColourLoadedLateIsTakenAtOnceNotFadedInFromGrey() {
        var target by mutableStateOf(grey)
        var known by mutableStateOf(false)
        var seen = Color.Unspecified
        compose.mainClock.autoAdvance = false
        compose.setContent { seen = rememberSettledColour(target, known) }
        compose.mainClock.advanceTimeByFrame()
        assertEquals(grey, seen)
        compose.runOnIdle { target = red; known = true; Snapshot.sendApplyNotifications() }
        compose.mainClock.advanceTimeByFrame()
        assertEquals(red, seen)  // the first frame it's known, not part of the way from grey
    }

    @Test fun aColourKnownFromTheStartIsThereInTheFirstFrame() {
        var seen = Color.Unspecified
        compose.mainClock.autoAdvance = false
        compose.setContent { seen = rememberSettledColour(red, known = true) }
        assertEquals(red, seen)
    }

    @Test fun oneCoverColourStillFadesIntoTheNext() {
        var target by mutableStateOf(red)
        var seen = Color.Unspecified
        compose.mainClock.autoAdvance = false
        compose.setContent { seen = rememberSettledColour(target, known = true) }
        compose.mainClock.advanceTimeByFrame()
        compose.runOnIdle { target = blue; Snapshot.sendApplyNotifications() }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(100)
        assert(seen != red && seen != blue) { "half way between: $seen" }
        compose.mainClock.advanceTimeBy(400)
        assertEquals(blue, seen)
    }

    @Test fun aMixShownLatelyIsKeptForItsPageAndTheOldestGoes() {
        fun mix(id: String) = Mix(id, "daily", "2026-12-09", "Mix $id", "", "", emptyList(), 0L, false)
        ShownMixes.keep(mix("a"))
        assertEquals("Mix a", ShownMixes.of("a")?.title)
        repeat(25) { ShownMixes.keep(mix("n$it")) }
        assertNull(ShownMixes.of("a"))
        assertEquals("Mix n24", ShownMixes.of("n24")?.title)
        ShownMixes.forget("n24")  // a mix that's gone isn't shown from the kept copy
        assertNull(ShownMixes.of("n24"))
    }
}
