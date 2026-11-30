package app.siansa.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.siansa.data.HomeLook
import app.siansa.data.HomeSection
import app.siansa.data.RecentPlay
import app.siansa.data.ShortcutFill
import app.siansa.data.movedPin
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Shortcuts' cog has what's pinned and what fills the rest (the owner, 30 Nov); no other row's has. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h1600dp-xxhdpi", application = Application::class)
class ShortcutsCogTest {
    @get:Rule val compose = createComposeRule()

    @Test fun pinnedAndFillAreShortcutsAlone() {
        var pinned by mutableStateOf(listOf(RecentPlay("latest/beats-rediscover", "Rediscover"), RecentPlay("album/1", "An album")))
        var fill by mutableStateOf(ShortcutFill.RECENT)
        compose.setContent {
            SiansaTheme {
                HomeLookDialog(
                    HomeSection.QUICK, HomeLook.GRID, titleShown = true, onTitleShown = {}, onPick = {}, onDismiss = {}, sheet = false,
                    shortcutRows = 4, pinnedShortcuts = pinned, onMovePin = { r, by -> pinned = movedPin(pinned, r, by) },
                    onUnpin = { r -> pinned = pinned.filter { it.route != r } }, shortcutFill = fill, onShortcutFill = { fill = it },
                    opened = setOf("pinned", "fill"),
                )
            }
        }
        assertEquals(2, compose.onAllNodesWithTag("pinnedShortcut").fetchSemanticsNodes().size)
        compose.onNodeWithContentDescription("Move An album up").performScrollTo().performClick()
        assertEquals(listOf("album/1", "latest/beats-rediscover"), pinned.map { it.route })
        compose.onAllNodesWithTag("unpinShortcut").onFirst().performScrollTo().performClick()
        assertEquals(listOf("latest/beats-rediscover"), pinned.map { it.route })
        compose.onNodeWithTag("shortcutFill-none").performScrollTo().performClick()
        assertEquals(ShortcutFill.NONE, fill)
    }

    @Test fun anotherRowHasNeither() {
        compose.setContent {
            SiansaTheme { HomeLookDialog(HomeSection.RECENT, HomeLook.TILES, titleShown = true, onTitleShown = {}, onPick = {}, onDismiss = {}, sheet = false) }
        }
        compose.onNodeWithTag("rowPinned").assertDoesNotExist()
        compose.onNodeWithTag("rowFill").assertDoesNotExist()
    }
}
