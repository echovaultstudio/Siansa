package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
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
 * The setup's second step, how the mixes are made: simple ones by the phone, named by an AI, or smart with Siansa Beats
 * (AudioMuse-AI where this build offers no Siansa Beats); then the moment's switches where they change anything.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi", application = Application::class)
class SmartExtrasTest {
    @get:Rule val compose = createComposeRule()

    @Test fun setupOffersTheServiceThisBuildHas() {
        assertEquals("Siansa Beats", smartExtrasName(beats = true))
        assertEquals("AudioMuse-AI", smartExtrasName(beats = false))
        assertTrue(smartExtrasWords(true, SourceKind.JELLYFIN).contains("Siansa Beats"))
        assertFalse(smartExtrasWords(false, SourceKind.JELLYFIN).contains("Siansa Beats"))
        assertTrue(smartExtrasWords(false, SourceKind.JELLYFIN).contains("Jellyfin"))
        assertTrue(setupMixesLine(SetupMixes.SMART, beats = true).contains("Siansa Beats"))
        assertTrue(setupMixesLine(SetupMixes.SMART, beats = false).contains("AudioMuse-AI"))
    }

    @Test fun eachWayToMakeMixesIsARowInThisOrderWithTheRestBehindItsI() {
        val picked = mutableListOf<SetupMixes>()
        compose.setContent { SiansaTheme { SetupMixesRows(SourceKind.OPENSUBSONIC, beats = true) { picked += it } } }
        val rows = SetupMixes.entries.map { "mixes-${it.name}" }
        val tops = rows.map { compose.onNodeWithTag(it).getBoundsInRoot().top }
        assertEquals("simple first, smart last", tops.sorted(), tops)
        SetupMixes.entries.forEach { compose.onNodeWithText(setupMixesLine(it, beats = true)).assertExists() }
        rows.forEach { compose.onNodeWithTag(it).performClick() }
        assertEquals(SetupMixes.entries.toList(), picked)
        compose.onNodeWithTag("mixes-SIMPLE-info").performClick()
        compose.onNodeWithTag("mixes-SIMPLE-info-text").assertTextEquals(setupMixesInfo(SetupMixes.SIMPLE, true, SourceKind.OPENSUBSONIC))
    }

    /** A simple mix is picked by genre alone, so nothing of the moment reaches its songs or its title. */
    @Test fun theMomentIsOfferedOnlyWhereItChangesSomething() {
        assertFalse(SetupMixes.SIMPLE.usesMoment)
        assertTrue(SetupMixes.AI.usesMoment)
        assertTrue(SetupMixes.SMART.usesMoment)
        // What it changes is said as it is: titles with an AI alone, the phone's mixes by sound, and Siansa Beats' own by the weather only.
        assertTrue(setupMomentWords(SetupMixes.AI, beats = true).contains("titles"))
        assertTrue(setupMomentWords(SetupMixes.SMART, beats = true).contains("only the weather"))
        assertFalse(setupMomentWords(SetupMixes.SMART, beats = false).contains("Siansa Beats"))
    }

    @Test fun theMomentsStepHasItsSwitchesAndAWayOn() {
        var options = SituationOptions()
        var next = 0
        compose.setContent {
            SiansaTheme { Column { SetupMomentParts(SetupMixes.AI, options, note = null, onChange = { options = it }) { next++ } } }
        }
        compose.onNodeWithText(setupMomentWords(SetupMixes.AI)).assertExists()
        compose.onNodeWithTag("situation-Weather").assertIsOff()
        compose.onNodeWithTag("situation-Listening device").assertIsOn()
        compose.onNodeWithTag("situation-Light").performClick()
        assertTrue(options.light)
        compose.onNodeWithTag("momentNext").performClick()
        assertEquals(1, next)
    }
}
