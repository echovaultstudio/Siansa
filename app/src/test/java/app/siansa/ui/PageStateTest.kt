package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import app.siansa.data.ShownPages
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What a page shows while it's read: what it showed last, else nothing for a moment, and never a word in place of its name. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PageStateTest {
    @get:Rule val compose = createComposeRule()

    private val shown = ShownPages()

    /** Every state a part of a page goes through, from its first frame, while [answer] is waited for; [onPhone] is what the phone has of it. */
    private fun states(onPhone: (suspend () -> String?)? = null, answer: suspend () -> String): List<Load<String>> {
        val seen = mutableListOf<Load<String>>()
        compose.setContent {
            val part by shownState(shown, "album/1", "name", null, onPhone, answer)
            if (seen.lastOrNull() != part) seen += part
        }
        compose.waitForIdle()
        return seen
    }

    @Test fun aPageOpenedAgainStartsWithWhatItShowed() {
        shown.keep("album/1", "name", "Asymmetry")
        assertEquals(listOf(Load.Ok("Asymmetry"), Load.Ok("Asymmetry (Deluxe)")), states { "Asymmetry (Deluxe)" })
        assertEquals("Kept for the next time", "Asymmetry (Deluxe)", shown.of<String>("album/1", "name"))
    }

    @Test fun theFirstTimeItIsReadFirst() {
        assertEquals(listOf(Load.Loading, Load.Ok("Asymmetry")), states { "Asymmetry" })
        assertEquals("Asymmetry", shown.of<String>("album/1", "name"))
    }

    @Test fun whatCannotBeReadLeavesWhatThePageHas() {
        shown.keep("album/1", "name", "Asymmetry")
        assertEquals(listOf<Load<String>>(Load.Ok("Asymmetry")), states { error("no connection") })
    }

    @Test fun whatThePhoneHasShowsUntilTheServerAnswers() {
        val server = CompletableDeferred<String>()
        val seen = states(onPhone = { "Kept" }) { server.await() }
        assertEquals("While the server is asked", listOf(Load.Loading, Load.Ok("Kept")), seen)
        server.complete("Asked")
        compose.waitForIdle()
        assertEquals(listOf(Load.Loading, Load.Ok("Kept"), Load.Ok("Asked")), seen)
        assertEquals("Asked", shown.of<String>("album/1", "name"))
    }

    @Test fun whatThePhoneHasStaysWithoutAConnection() =
        assertEquals(listOf(Load.Loading, Load.Ok("Kept")), states(onPhone = { "Kept" }) { error("no connection") })

    @Test fun aPhoneThatCannotReadItIsNoReasonNotToAsk() =
        assertEquals(listOf(Load.Loading, Load.Ok("Asked")), states(onPhone = { error("can't be read") }) { "Asked" })

    @Test fun whatAPageShowedLastIsNewerThanWhatThePhoneKeeps() {
        shown.keep("album/1", "name", "Asymmetry")
        var read = false
        assertEquals(listOf(Load.Ok("Asymmetry"), Load.Ok("Asked")), states(onPhone = { read = true; "Kept" }) { "Asked" })
        assertEquals("Not read then", false, read)
    }

    @Test fun withNothingToShowItSaysWhy() = assertEquals(listOf(Load.Loading, Load.Err("no connection")), states { error("no connection") })

    @Test fun whatItShowsStaysWhileItIsReadAgain() {
        val second = CompletableDeferred<String>()
        var version by mutableStateOf(1)
        val seen = mutableListOf<Load<String>>()
        compose.setContent {
            val part by shownState(shown, "playlist/1", "name", version) { if (version == 1) "Evening" else second.await() }
            if (seen.lastOrNull() != part) seen += part
        }
        compose.waitForIdle()
        version = 2
        compose.waitForIdle()
        assertEquals("Still there", Load.Ok("Evening"), seen.last())
        second.complete("Late evening")
        compose.waitForIdle()
        assertEquals(listOf(Load.Loading, Load.Ok("Evening"), Load.Ok("Late evening")), seen)
    }

    @Test fun aTitleIsTheNameOrNothingWhileItIsRead() {
        assertEquals("Asymmetry", pageTitle("Asymmetry", Load.Loading, "Album"))
        assertEquals("", pageTitle(null, Load.Loading, "Album"))
        assertEquals("It won't come", "Album", pageTitle(null, Load.Err("no connection"), "Album"))
        assertEquals("It has none", "Similar albums", pageTitle(null, Load.Ok(null), "Similar albums"))
    }

    @Test fun aSpinnerOnlyShowsOnceItTakesAWhile() {
        val spinner = SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate)
        compose.mainClock.autoAdvance = false
        compose.setContent { Box(Modifier.testTag("room")) { LateSpinner() } }
        compose.mainClock.advanceTimeBy(200)
        compose.onNode(spinner).assertDoesNotExist()
        val room = compose.onNodeWithTag("room").getBoundsInRoot().let { it.bottom - it.top }
        assertEquals("Its room is there already", 40.dp + Space.Large * 2, room)
        compose.mainClock.advanceTimeBy(400)
        compose.onNode(spinner).assertExists()
        assertEquals("Nothing moves when it comes", room, compose.onNodeWithTag("room").getBoundsInRoot().let { it.bottom - it.top })
    }
}
