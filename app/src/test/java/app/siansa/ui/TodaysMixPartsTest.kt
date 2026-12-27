package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.siansa.data.DailyMix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Today's mix's card (Settings › Mixes › Today's mix and vibes). While Siansa Beats picks its songs (issue #2025)
 * only Songs is the phone's to set: the card says who picks and opens Siansa Beats' Mix settings, and the tuning the
 * phone's own pick goes by isn't shown. Otherwise the tuning is all there.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h1400dp-420dpi")
class TodaysMixPartsTest {
    @get:Rule val compose = createComposeRule()

    private var beatsPicks by mutableStateOf(true)
    private var opened = 0
    private val changed = mutableListOf<DailyMix>()

    /** Tuning of its own: 50 % surprise, the top 20 left out, 5 days before a repeat. */
    private val daily = DailyMix(length = 40, surprise = 50, leaveOutTopPlayed = 20, repeatDays = 5)

    private fun show() = compose.setContent {
        SiansaTheme {
            Column { TodaysMixParts(daily, beatsPicks, onSet = { changed += it }, onTune = { changed += it }, onMixSettings = { opened++ }) }
        }
    }

    /** What's there whoever picks: the card's name and line, Auto update with its line, and Songs. */
    private fun assertTheCardsOwnParts() {
        assertTrue(said("Today's mix"))
        assertTrue(compose.onAllNodesWithText("The mix at the top of Home", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(said("Auto update"))
        assertTrue(compose.onAllNodesWithText("The mix follows the time of day", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(shown("dailyLength"))
    }

    private fun shown(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun said(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun top(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.top

    @Test fun whileSiansaBeatsPicksOnlySongsIsThePhonesToSet() {
        show()
        assertTheCardsOwnParts()
        assertTrue("who picks is said", said(TODAYS_MIX_BY_BEATS))
        assertTrue(shown("dailyMixSettings"))
        val who = compose.onNodeWithText(TODAYS_MIX_BY_BEATS).fetchSemanticsNode().boundsInRoot.top
        assertTrue("Songs, then who picks, then Mix settings", top("dailyLength") < who && who < top("dailyMixSettings"))
        for (tag in listOf("dailySurprise", "dailyLeaveOut", "dailyRepeat")) assertFalse(tag, shown(tag))
        assertFalse(said("How much of the mix comes from outside your usual artists and sound."))
        compose.onNodeWithTag("dailyMixSettings").assertTextContains("Mix settings")
        compose.onNodeWithTag("dailyMixSettings").performClick()
        assertEquals(1, opened)
    }

    @Test fun whenThePhonePicksItsTuningIsAllThere() {
        beatsPicks = false
        show()
        assertTheCardsOwnParts()
        for (tag in listOf("dailySurprise", "dailyLeaveOut", "dailyRepeat")) assertTrue(tag, shown(tag))
        assertTrue(said("How much of the mix comes from outside your usual artists and sound."))
        assertFalse(shown("dailyMixSettings"))
        assertFalse(said(TODAYS_MIX_BY_BEATS))
    }

    /** What was set stays set while Siansa Beats picks: it's back when the phone picks again. */
    @Test fun theCardChangesWithWhoPicks() {
        show()
        assertFalse(shown("dailySurprise"))
        beatsPicks = false
        compose.waitForIdle()
        assertTrue(shown("dailySurprise") && !shown("dailyMixSettings"))
        // Showing one card or the other set nothing, and the phone's tuning shows as it was set.
        assertTrue(changed.isEmpty())
        compose.onNodeWithTag("dailySurprise").assertTextContains("50 %")
    }
}
