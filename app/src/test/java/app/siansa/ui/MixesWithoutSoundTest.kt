package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.siansa.data.AppSettings
import app.siansa.data.Service
import app.siansa.net.soundSetUp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Settings › Mixes with and without a sound service (issue #1969): a player alone is told what it makes and how to
 * get the rest, and isn't shown settings that pick songs by sound.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi", application = Application::class)
class MixesWithoutSoundTest {
    @get:Rule val compose = createComposeRule()

    @Test fun aSoundServiceSetUpIsWhatMakesSiansaSmart() {
        val player = AppSettings(navidromeUrl = "http://music", navidromeUser = "max", navidromePassword = "sesame")
        assertFalse(player.soundSetUp)
        // Set up counts, before it has heard a song: its settings are there to be chosen.
        assertTrue(player.copy(beatsUrl = "http://beats:8090").soundSetUp)
        assertTrue(player.copy(audioMuseUrl = "http://muse:8000").soundSetUp)
        // Switched off under Services, it's a player again.
        assertFalse(player.copy(beatsUrl = "http://beats:8090", servicesOff = setOf(Service.BEATS.id)).soundSetUp)
        assertFalse(player.copy(audioMuseUrl = "http://muse:8000", servicesOff = setOf(Service.AUDIOMUSE.id)).soundSetUp)
        // An AI key alone names nothing.
        assertFalse(player.copy(aiKey = "key", aiModel = "model").soundSetUp)
    }

    @Test fun aPlayerIsToldWhatItMakesAndHowToGetTheRest() {
        var opened = 0
        compose.setContent { SiansaTheme { Column { MixesWithoutSound(beats = true) { opened++ } } } }
        compose.onNodeWithText(MIXES_WITHOUT_SOUND).assertExists()
        compose.onNodeWithText(mixesNeedSound(beats = true)).assertExists()
        compose.onNodeWithText("Set up Siansa Beats").assertExists()
        compose.onNodeWithTag("mixesSetUpSound").performClick()
        assertEquals(1, opened)
        assertTrue(mixesNeedSound(beats = true).contains("Siansa Beats or AudioMuse-AI"))
        assertFalse(mixesNeedSound(beats = false).contains("Siansa Beats"))
    }

    /** Issue #1981: the ready-made cards, in one tap. */
    @Test fun aPlayerCanAddTheReadyMadeCards() {
        var added = 0
        compose.setContent { SiansaTheme { Column { StarterCardsLink { added++ } } } }
        compose.onNodeWithText(STARTER_CARDS).assertExists()
        compose.onNodeWithText(STARTER_CARDS_WORDS).assertExists()
        compose.onNodeWithTag("mixesStarterCards").performClick()
        assertEquals(1, added)
        val page = File("src/main/java/app/siansa/ui/SettingsHub.kt").readText()
        assertTrue("offered to a player only", page.substringAfter("if (!smart) {").substringBefore("return@SettingsGroup").contains("StarterCardsRow()"))
        // The setup's player gets them once its first sync has the library; a smart setup and the TV don't.
        assertTrue(File("src/main/java/app/siansa/ui/SettingsScreens.kt").readText().contains("if (mixes == SetupMixes.PLAYER && !app.siansa.BuildConfig.TV_APP) graph.scope.launch { runCatching { graph.cards.addStartersAfterSync() } }"))
    }

    /** Everything on the page that picks songs by sound is behind the one rule. */
    @Test fun thePagesSoundSettingsShowOnlyWithASoundService() {
        val page = File("src/main/java/app/siansa/ui/SettingsHub.kt").readText().substringAfter("fun RadiosScreen(").substringBefore("/** 10 to 90 seconds")
        val alone = page.indexOf("if (!smart) {")
        assertTrue("a player's own words come first", alone > 0 && page.indexOf("MixesWithoutSound", alone) in alone..alone + 80)
        for (smartOnly in listOf("\"Made by\"", "HomesMixesPanel(", "phoneSmoothRun")) assertTrue("$smartOnly after the player's return", page.indexOf(smartOnly) > alone)
        // Today's mix is made without one too: its vibes and the moment are for a player as well.
        assertTrue(page.substring(alone).substringBefore("return@SettingsGroup").contains("PhoneTodaysMix("))
        assertTrue(page.contains("if (smart) SettingsGroup(\"Radios\""))
        assertTrue(page.contains("if (smart && !app.siansa.BuildConfig.TV_APP)"))
        assertTrue(File("src/main/java/app/siansa/ui/ConnectionsHub.kt").readText().contains("if (!draft.soundSetUp) Hint(AI_NEEDS_SOUND)"))
    }
}
