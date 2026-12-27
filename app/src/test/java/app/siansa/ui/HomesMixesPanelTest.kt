package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import app.siansa.situation.SituationOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Settings › Mixes › Home's mixes shows the panel of who makes them, one at a time: Siansa Beats' (its Mix settings,
 * the moment, and Today's mix, which stays the phone's) or this phone's (Today's mix and vibes, the moment, Smooth run).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h900dp-420dpi")
class HomesMixesPanelTest {
    @get:Rule val compose = createComposeRule()

    private var beats by mutableStateOf(true)
    private var beatsPicks by mutableStateOf(false)
    private val opened = mutableListOf<String>()
    private var smooth: Boolean? = null

    private fun show() = compose.setContent {
        SiansaTheme {
            Column {
                HomesMixesPanel(
                    beats, autoUpdate = true, smoothRun = false, moment = "3 on",
                    onMixSettings = { opened += "mix settings" }, onMoment = { opened += "moment" }, onVibes = { opened += "vibes" }, onSmoothRun = { smooth = it },
                    beatsPicks = beatsPicks,
                )
            }
        }
    }

    private fun shown(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun top(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.top

    @Test fun siansaBeatsPanelHasItsMixSettingsTheMomentAndTodaysMix() {
        show()
        assertTrue(shown("radiosMixSettings") && shown("radiosMoment") && shown("radiosVibes"))
        // The phone's own mixes aren't made then: nothing to set for them.
        assertTrue(!shown("phoneSmoothRun"))
        assertTrue("Mix settings, then the moment, then Today's mix", top("radiosMixSettings") < top("radiosMoment") && top("radiosMoment") < top("radiosVibes"))
        compose.onNodeWithTag("radiosVibes").assertTextContains("Made on this phone, whoever makes the rest")
        compose.onNodeWithTag("radiosMoment").assertTextContains("Weather, movement and light, for the mixes of now and Today's mix")
    }

    /** Once Siansa Beats picks Today's mix's songs (issue #2025), its line says whose part is whose. */
    @Test fun todaysMixsLineSaysWhenSiansaBeatsPicksItsSongs() {
        beatsPicks = true
        show()
        compose.onNodeWithTag("radiosVibes").assertTextContains("The vibe is this phone's, the songs Siansa Beats' pick")
        // With this phone making Home's mixes, the line is the phone's own, whoever picks.
        beats = false
        compose.waitForIdle()
        compose.onNodeWithTag("radiosVibes").assertTextContains("What goes into each")
    }

    @Test fun thisPhonesPanelHasTodaysMixTheMomentAndSmoothRun() {
        beats = false
        show()
        assertTrue(shown("radiosVibes") && shown("radiosMoment") && shown("phoneSmoothRun"))
        // Siansa Beats' settings are for its mixes.
        assertTrue(!shown("radiosMixSettings"))
        assertTrue("Today's mix, then the moment, then Smooth run", top("radiosVibes") < top("radiosMoment") && top("radiosMoment") < top("phoneSmoothRun"))
        compose.onNodeWithTag("phoneSmoothRun").performClick()
        assertEquals(true, smooth)
    }

    @Test fun eachLineOpensItsPageInEitherPanel() {
        show()
        for (tag in listOf("radiosMixSettings", "radiosMoment", "radiosVibes")) compose.onNodeWithTag(tag).performClick()
        beats = false
        compose.waitForIdle()
        for (tag in listOf("radiosVibes", "radiosMoment")) compose.onNodeWithTag(tag).performClick()
        assertEquals(listOf("mix settings", "moment", "vibes", "vibes", "moment"), opened)
    }

    @Test fun theMomentsLineSaysHowMuchIsOn() {
        assertEquals("Off", momentLine(SituationOptions(weather = false, movement = false, light = false, charging = false, device = false)))
        assertEquals("1 on", momentLine(SituationOptions(weather = false, movement = false, light = false, charging = false, device = true)))
        assertEquals("5 on", momentLine(SituationOptions(weather = true, movement = true, light = true, charging = true, device = true)))
        show()
        compose.onNodeWithTag("radiosMoment").assertTextContains("3 on")
    }
}
