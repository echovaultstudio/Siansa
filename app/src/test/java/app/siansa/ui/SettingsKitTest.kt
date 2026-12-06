package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The settings pages' shared controls (the owner, 6 Dec: "defined selectors that remain global"): a choice of a few
 * is a bar when its names fit on a line and a list from the bottom when they don't, several are chips, and a group
 * is a heading over one card.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi", application = Application::class)
class SettingsKitTest {
    @get:Rule val compose = createComposeRule()

    @Test fun aFewShortNamesFitOnABar() {
        assertTrue(fitsOnABar(listOf("Off", "Fixed", "Smart")))
        assertTrue(fitsOnABar(listOf("Stay close", "A little", "Wander")))
        assertTrue(fitsOnABar(listOf("Siansa Beats", "This phone")))
        // Too many, or too long for a phone's width: the list instead.
        assertFalse(fitsOnABar(listOf("10 s", "15 s", "30 s", "45 s", "60 s", "90 s")))
        assertFalse(fitsOnABar(listOf("Original", "Opus 96", "Opus 128", "Opus 160")))
        assertFalse("One choice is no choice", fitsOnABar(listOf("Only")))
    }

    @Test fun aGroupsTagIsItsTitleInSmallLetters() {
        assertEquals("crossfade-dj-blends", settingsTag("Crossfade & DJ blends"))
        assertEquals("last-fm", settingsTag("Last.fm"))
        assertEquals("when-the-queue-ends", settingsTag("When the queue ends"))
        assertEquals("something-wrong", settingsTag("Something wrong?"))
    }

    /** What's set now reads apart from the name beside it, on dark and on light. */
    @Test fun theValueColourStandsOnBothThemes() {
        fun contrast(a: Color, b: Color): Float {
            val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
            return (hi + 0.05f) / (lo + 0.05f)
        }
        val dark = Color(0xFF161618)
        val light = Color(0xFFF7F7F8)
        assertTrue(contrast(settingValueColor(dark), dark) >= 4.5f)
        assertTrue(contrast(settingValueColor(light), light) >= 4.5f)
    }

    @Test fun theBarShowsEveryChoiceAndPicksOnATap() {
        var picked by mutableStateOf("Smart")
        compose.setContent {
            SiansaTheme { Column(Modifier.padding(Space.Page)) { PickOne("Crossfade", picked, listOf("Off", "Fixed", "Smart"), "mode", { it }) { picked = it } } }
        }
        compose.onNodeWithTag("mode-smart").assertIsSelected()
        compose.onNodeWithTag("mode-off").assertIsNotSelected()
        compose.onNodeWithTag("mode-fixed").performClick()
        assertEquals("Fixed", picked)
        compose.onNodeWithTag("mode-fixed").assertIsSelected()
        // The choices share the bar evenly, each at least a touch high.
        val boxes = listOf("off", "fixed", "smart").map { compose.onNodeWithTag("mode-$it").getBoundsInRoot() }
        assertEquals(boxes[0].right - boxes[0].left, boxes[2].right - boxes[2].left)
        assertTrue(boxes.all { it.bottom - it.top >= 44.dp })
    }

    @Test fun aLongChoiceOpensAListAndPicksFromIt() {
        var picked by mutableStateOf(0)
        val label = { kbps: Int -> if (kbps == 0) "Original" else "Opus $kbps" }
        compose.setContent {
            SiansaTheme { Column(Modifier.padding(Space.Page)) { PickOne("Quality on Wi-Fi", picked, listOf(0, 96, 128, 160, 192, 256, 320), "quality", label, optionTag = { "$it" }) { picked = it } } }
        }
        // Closed: the row says what's picked, and no choice is on the page.
        compose.onNodeWithTag("quality-value", useUnmergedTree = true).assertTextEquals("Original")
        assertEquals(0, compose.onAllNodes(hasTestTag("quality-128")).fetchSemanticsNodes().size)
        compose.onNodeWithTag("quality").performClick()
        compose.onNodeWithTag("quality-0").assertIsSelected()
        compose.onNodeWithTag("quality-128").performClick()
        assertEquals(128, picked)
        compose.waitForIdle()
        compose.onNodeWithTag("quality-value", useUnmergedTree = true).assertTextEquals("Opus 128")
    }

    @Test fun severalAreChipsThatToggle() {
        var on by mutableStateOf(setOf("Max"))
        compose.setContent {
            SiansaTheme { PickSeveral("Users whose plays are sent", on, listOf("Max", "Kids"), "users", { it }) { who, add -> on = if (add) on + who else on - who } }
        }
        compose.onNodeWithTag("users-max").assertIsSelected()
        compose.onNodeWithTag("users-kids").performClick()
        assertEquals(setOf("Max", "Kids"), on)
        compose.onNodeWithTag("users-max").performClick()
        assertEquals(setOf("Kids"), on)
    }

    @Test fun aSliderShowsItsValueInWords() {
        compose.setContent { SiansaTheme { SliderRow("Fade in", 0, 0..600, "fade", step = 25, label = { if (it == 0) "Off" else "$it ms" }) {} } }
        compose.onNodeWithTag("fadeValue", useUnmergedTree = true).assertTextEquals("Off")
    }

    /** A page link's short value sits beside its name; a long one goes under it, so the name keeps its line. */
    @Test fun aLongValueGoesUnderTheName() {
        compose.setContent {
            SiansaTheme {
                Column(Modifier.padding(Space.Page)) {
                    PageLink("Tabs", "Their order", "short", value = "5 shown") {}
                    PageLink("Equaliser", "Ten bands, presets and a pre-amp", "long", value = "Off while Untouched playback is on") {}
                }
            }
        }
        val short = compose.onNodeWithTag("short").getBoundsInRoot()
        val beside = compose.onNodeWithTag("short-value", useUnmergedTree = true).getBoundsInRoot()
        assertTrue("A short value isn't at the right", beside.left > (short.left + short.right) / 2)
        val long = compose.onNodeWithTag("long").getBoundsInRoot()
        val under = compose.onNodeWithTag("long-value", useUnmergedTree = true).getBoundsInRoot()
        assertEquals("A long value doesn't start where the name does", long.left, under.left)
    }

    @Test fun aGroupIsAHeadingOverACard() {
        compose.setContent { SiansaTheme { Column(Modifier.padding(Space.Page)) { SettingsGroup("Fades") { Hint("Body") } } } }
        val heading = compose.onNodeWithTag("section-fades-header", useUnmergedTree = true).getBoundsInRoot()
        val card = compose.onNodeWithTag("section-fades-body").getBoundsInRoot()
        assertEquals("The heading sits a small step above its card", Space.Small, card.top - heading.bottom)
    }
}
