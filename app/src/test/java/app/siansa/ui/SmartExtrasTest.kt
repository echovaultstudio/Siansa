package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.siansa.net.SourceKind
import app.siansa.situation.SituationOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The setup's second step: a player, or smart with Siansa Beats (AudioMuse-AI where this build offers no Siansa Beats);
 * and a smart setup's own pages, Siansa Beats' and the moment's, which come once the server is saved.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi", application = Application::class)
class SmartExtrasTest {
    @get:Rule val compose = createComposeRule()

    @Test fun setupOffersTheServiceThisBuildHas() {
        assertEquals("Siansa Beats", smartExtrasName(beats = true))
        assertEquals("AudioMuse-AI", smartExtrasName(beats = false))
        assertTrue(smartExtrasWords(true, SourceKind.JELLYFIN).contains("Siansa Beats"))
        // The shared play history is off until it is turned on, so the words say where.
        assertTrue(smartExtrasWords(true, SourceKind.JELLYFIN).contains("Settings › Scrobbling & history"))
        assertFalse(smartExtrasWords(false, SourceKind.JELLYFIN).contains("Siansa Beats"))
        assertTrue(smartExtrasWords(false, SourceKind.JELLYFIN).contains("Jellyfin"))
        assertTrue(setupMixesLine(SetupMixes.SMART, beats = true).contains("Siansa Beats"))
        assertTrue(setupMixesLine(SetupMixes.SMART, beats = false).contains("AudioMuse-AI"))
    }

    @Test fun aPlayerOrSmartEachARowWithTheRestBehindItsI() {
        val picked = mutableListOf<SetupMixes>()
        compose.setContent { SiansaTheme { SetupMixesRows(SourceKind.OPENSUBSONIC, beats = true) { picked += it } } }
        val rows = SetupMixes.entries.map { "mixes-${it.name}" }
        val tops = rows.map { compose.onNodeWithTag(it).getBoundsInRoot().top }
        assertEquals("the player first", tops.sorted(), tops)
        SetupMixes.entries.forEach { compose.onNodeWithText(setupMixesLine(it, beats = true)).assertExists() }
        rows.forEach { compose.onNodeWithTag(it).performClick() }
        assertEquals(SetupMixes.entries.toList(), picked)
        // A player's row says what it does without a sound service, and what waits for one.
        compose.onNodeWithTag("mixes-PLAYER-info").performClick()
        compose.onNodeWithTag("mixes-PLAYER-info-text").assertTextEquals(setupMixesInfo(SetupMixes.PLAYER, true, SourceKind.OPENSUBSONIC))
        assertTrue(setupMixesInfo(SetupMixes.PLAYER, true, SourceKind.OPENSUBSONIC).contains("On repeat"))
    }

    @Test fun theSetupsPagesHaveNoBarAndTheOthersDo() {
        listOf(SETUP, "welcome/mixes/EMBY", RESTORE_CONNECT, RESTORE_PICK, SETUP_BEATS, SETUP_MOMENT, SETUP_CRASHES).forEach { assertTrue(it, isSetupPage(it)) }
        listOf("home", "sync", "settings/connections/ai", "welcomes", null).forEach { assertFalse("$it", isSetupPage(it)) }
    }

    @Test fun siansaBeatsPageWaitsForAnAddressAndCanBeLeftForLater() {
        val done = mutableListOf<String>()
        var ready by mutableStateOf(false)
        compose.setContent {
            SiansaTheme { Column { SetupBeatsParts(asking = false, problem = "Siansa Beats didn't answer", ready = ready, onNext = { done += "next" }, onAudioMuse = { done += "audiomuse" }, onSkip = { done += "skip" }) {} } }
        }
        compose.onNodeWithTag("setupBeatsNext").assertIsNotEnabled()
        compose.onNodeWithTag("setupBeatsProblem").assertTextEquals("Siansa Beats didn't answer")
        ready = true
        compose.onNodeWithTag("setupBeatsNext").performClick()
        compose.onNodeWithTag("setupBeatsSkip").performClick()
        compose.onNodeWithTag("setupAudioMuse").performClick()
        assertEquals(listOf("next", "skip", "audiomuse"), done)
    }

    /** AudioMuse-AI in Siansa Beats' place leads on to the moment's page too, once it's set up; left unset, the setup waits. */
    @Test fun afterAudioMuseIsSetUpTheSetupGoesOnToTheMoment() {
        assertTrue(goesOnAfterAudioMuse(opened = true, ready = true))
        assertFalse("its page left with nothing saved", goesOnAfterAudioMuse(opened = true, ready = false))
        assertFalse("set up before, and its page never opened from here", goesOnAfterAudioMuse(opened = false, ready = true))
    }

    @Test fun theMomentsPageHasItsSwitchesTheAiWhereThePhoneNamesAndAWayOn() {
        var options by mutableStateOf(SituationOptions())
        var withAi by mutableStateOf(true)
        val done = mutableListOf<String>()
        compose.setContent {
            SiansaTheme { Column { SetupMomentParts(options, note = null, onChange = { options = it }, onAi = if (withAi) ({ done += "ai" }) else null) { done += "next" } } }
        }
        compose.onNodeWithText(SETUP_MOMENT_WORDS).assertExists()
        compose.onNodeWithTag("situation-Weather").assertIsOff()
        compose.onNodeWithTag("situation-Listening device").assertIsOn()
        compose.onNodeWithTag("situation-Light").performClick()
        assertTrue(options.light)
        compose.onNodeWithTag("setupAi").performClick()
        compose.onNodeWithTag("momentNext").performClick()
        assertEquals(listOf("ai", "next"), done)
        // Siansa Beats names the mixes itself: the phone's AI isn't offered.
        withAi = false
        compose.onNodeWithTag("setupAi").assertDoesNotExist()
    }

    /** It says what's sent before it asks, and a no is as easy as a yes. */
    @Test fun theCrashPageSaysWhatIsSentAndTakesYesOrNo() {
        val answers = mutableListOf<Boolean>()
        compose.setContent { SiansaTheme { Column { SetupCrashesParts { answers += it } } } }
        compose.onNodeWithText(SEND_CRASHES_WORDS).assertExists()
        compose.onNodeWithTag("crashesNo").performClick()
        compose.onNodeWithTag("crashesYes").performClick()
        assertEquals(listOf(false, true), answers)
    }

    /** The first server is asked before it's kept, so a mistyped login doesn't end the setup. */
    @Test fun aFirstLoginThatCantSignInIsSaidAndOneThatCanIsKept() = kotlinx.coroutines.test.runTest {
        val login = app.siansa.data.AppSettings(navidromeUrl = "http://music", navidromeUser = "max", navidromePassword = "sesame")
        assertEquals(null, firstLoginProblem(login) { "Connected" })
        assertEquals("Siansa couldn't sign in: Wrong username or password", firstLoginProblem(login) { throw app.siansa.net.ApiException("Wrong username or password") })
        // Nothing to ask with yet: the save itself says what's missing.
        var asked = false
        assertEquals(null, firstLoginProblem(login.copy(navidromePassword = "")) { asked = true; "" })
        assertFalse(asked)
    }
}
