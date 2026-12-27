package app.siansa.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.io.File

/**
 * A sheet stays where it is when it's flicked up, whatever its height, and still goes away with a swipe down. Material's
 * own sheet never came to rest after one flick on a phone with a status bar: it slid up over it and back for good.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
class SiansaSheetTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var open by mutableStateOf(true)

    /** A sheet with [tall] dp of contents, on a phone with a status bar, all the way up. */
    private fun sheet(tall: Int, scrolls: Boolean = true) {
        compose.setContent {
            if (open) SiansaSheet(onDismiss = { open = false }) {
                Column((if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier).testTag("inside")) {
                    Spacer(Modifier.fillMaxWidth().height(tall.dp))
                }
            }
        }
        compose.waitForIdle()
        compose.runOnIdle {
            val window = ShadowDialog.getLatestDialog().window!!.decorView
            val bar = (STATUS_BAR * window.resources.displayMetrics.density).toInt()
            val insets = WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, bar, 0, 0)).build()
            window.dispatchApplyWindowInsets(insets.toWindowInsets()!!)
        }
        compose.waitForIdle()
    }

    private fun top() = compose.onNodeWithTag("inside").getUnclippedBoundsInRoot().top.value

    /** Where the contents' top is over the two seconds after [flick]. */
    private fun topsAfter(flick: () -> Unit): List<Float> {
        compose.mainClock.autoAdvance = false
        flick()
        return List(FRAMES) { compose.mainClock.advanceTimeByFrame(); top() }
    }

    private fun staysPut(tall: Int, scrolls: Boolean = true) {
        sheet(tall, scrolls)
        val rest = top()
        assertTrue("below the status bar", rest >= STATUS_BAR)
        val tops = topsAfter { compose.onNodeWithTag("inside").performTouchInput { swipeUp(durationMillis = FLICK) } }
        tops.forEach { assertEquals("a sheet of $tall dp stays put", rest, it, 0.5f) }
    }

    @Test fun aLowSheetStaysPut() = staysPut(300)

    @Test fun aSheetThatNearlyFillsTheScreenStaysPut() = staysPut(790)

    @Test fun aSheetWithMoreThanFitsStaysPut() = staysPut(1600)

    @Test fun aSheetThatDoesNotScrollStaysPut() = staysPut(700, scrolls = false)

    @Test fun aFlickOnItsHandleLeavesItInPlace() {
        sheet(700)
        val rest = top()
        // The handle is just above the contents.
        val tops = topsAfter {
            compose.onNodeWithTag("inside").performTouchInput { swipe(Offset(centerX, -24.dp.toPx()), Offset(centerX, -140.dp.toPx()), FLICK) }
        }
        tops.forEach { assertEquals(rest, it, 0.5f) }
    }

    @Test fun aSwipeDownStillClosesIt() {
        sheet(700)
        compose.onNodeWithTag("inside").performTouchInput { swipeDown() }
        compose.waitForIdle()
        assertFalse(open)
    }

    @Test fun aSwipeDownClosesOneThatDoesNotScroll() {
        sheet(300, scrolls = false)
        compose.onNodeWithTag("inside").performTouchInput { swipeDown() }
        compose.waitForIdle()
        assertFalse(open)
    }

    private companion object {
        const val STATUS_BAR = 36
        const val FLICK = 60L
        const val FRAMES = 120
    }
}

/** Every sheet is [SiansaSheet]: Material's own bounces for good after a flick up. */
class SheetPolicyTest {
    @Test fun noSheetIsMaterialsOwn() {
        val root = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        val own = root.walkTopDown().filter { it.extension == "kt" && it.name != "SiansaSheet.kt" }
            .filter { Regex("""\bModalBottomSheet\(""").containsMatchIn(it.readText()) }.map { it.name }.toList()
        if (own.isNotEmpty()) fail("Use SiansaSheet (ui/SiansaSheet.kt), not Material's ModalBottomSheet, in: $own")
    }
}
