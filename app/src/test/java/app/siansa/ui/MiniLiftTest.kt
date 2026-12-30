package app.siansa.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The mini player sinking as its player opens and coming back up as it closes ([MiniLift]). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MiniLiftTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var sheet: PlayerSheet

    private fun show() {
        compose.setContent {
            val scope = rememberCoroutineScope()
            sheet = remember { PlayerSheet(scope).apply { heightPx = 2000f } }
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.height(200.dp))
                Box(Modifier.testTag("place")) {
                    MiniLift(sheet) { Box(Modifier.fillMaxWidth().height(60.dp).testTag("mini")) }
                }
            }
        }
        compose.waitForIdle()
    }

    /** How far the mini player's foot is under its place, in px: less than 0 above it. */
    private fun under(): Float {
        fun foot(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().let { n ->
            n.layoutInfo.coordinates.let { it.localToRoot(androidx.compose.ui.geometry.Offset(0f, it.size.height.toFloat())).y }
        }
        return foot("mini") - foot("place")
    }

    private fun height() = with(compose.density) { 60.dp.toPx() }

    @Test fun itIsInItsPlaceWithThePlayerClosedAndAwayWithItOpen() {
        show()
        assertEquals(0f, under(), 0.5f)
        compose.runOnIdle { sheet.open() }
        compose.waitForIdle()
        assertEquals("a whole height under its place", height(), under(), 0.5f)
    }

    @Test fun closingBringsItBackWithASmallBounce() {
        show()
        compose.runOnIdle { sheet.open() }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { sheet.close() }
        val way = buildList { repeat(120) { compose.mainClock.advanceTimeByFrame(); add(under()) } }
        assertEquals("still away as the player sets off", height(), way.first(), 0.5f)
        assertTrue("goes a little above its place: ${way.min()}", way.min() < -height() * 0.02f)
        assertTrue("but only a little: ${way.min()}", way.min() > -height() * 0.12f)
        assertEquals("and lands in it", 0f, way.last(), 0.5f)
    }

    @Test fun aShortPullOnThePlayerLeavesItAway() {
        show()
        compose.runOnIdle { sheet.open() }
        compose.waitForIdle()
        compose.runOnIdle { sheet.dragBy(400f) }
        compose.waitForIdle()
        assertEquals(height(), under(), 0.5f)
    }

    @Test fun pulledUpALittleAndLetGoItStays() {
        show()
        compose.runOnIdle { sheet.dragBy(-150f) }
        compose.waitForIdle()
        assertEquals(0f, under(), 0.5f)
        compose.runOnIdle { sheet.dragBy(-500f) }
        compose.waitForIdle()
        assertEquals("further up, the player takes over", height(), under(), 0.5f)
        compose.runOnIdle { sheet.close() }
        compose.waitForIdle()
        assertEquals(0f, under(), 0.5f)
    }

    @Test fun itFadesInEarlyAndNeverGrowsPastItsSize() {
        assertEquals(0f, miniLiftAlpha(0f), 0f)
        assertEquals(1f, miniLiftAlpha(0.5f), 0f)
        assertEquals(1f, miniLiftAlpha(1.2f), 0f)
        assertTrue(miniLiftScale(0f) < 1f)
        assertEquals(1f, miniLiftScale(1.2f), 0.0001f)
    }

    @Test fun itLeavesSoonAndComesBackOnlyOnTheWayDown() {
        val mini = MiniOut(0f)
        assertTrue(mini.at(0.05f))
        assertFalse("gone soon after the player sets off", mini.at(0.12f))
        assertFalse("still going up", mini.at(0.15f))
        assertFalse("a finger that trembles brings nothing back", mini.at(0.13f))
        assertFalse(mini.at(1f))
        assertFalse(mini.at(0.3f))
        assertTrue("back as the player leaves", mini.at(0.29f))
        for (progress in listOf(0.27f, 0.25f, 0.2f, 0.15f, 0.11f, 0.05f, 0f)) {
            assertTrue("and stays as the player goes on down, at $progress", mini.at(progress))
        }
    }

    @Test fun pulledUpAgainOnItsWayBackItLeavesAgain() {
        val mini = MiniOut(1f)
        assertTrue(mini.at(0.29f))
        assertTrue(mini.at(0.2f))
        assertTrue("a finger that trembles sends nothing away", mini.at(0.22f))
        assertFalse("the player comes up again", mini.at(0.27f))
        assertFalse(mini.at(0.6f))
        assertTrue(mini.at(0.29f))
    }

    @Test fun aPullThatTurnsBackEarlyBringsItBackToo() {
        val mini = MiniOut(0f)
        assertFalse(mini.at(0.11f))
        assertTrue(mini.at(0.05f))
        assertTrue(mini.at(0f))
    }

    @Test fun itTakesThePlayersSpeedOnUpToALimit() {
        assertEquals("let go of slowly: no speed", 0f, miniStartSpeed(0f, 2000f, 120f), 0f)
        assertEquals(10f, miniStartSpeed(-0.6f, 2000f, 120f), 0.001f)
        assertEquals("a hard swipe", miniStartSpeed(-50f, 2000f, 120f), miniStartSpeed(-5f, 2000f, 120f), 0f)
        assertEquals("not measured yet", 0f, miniStartSpeed(-5f, 2000f, 0f), 0f)
    }
}
