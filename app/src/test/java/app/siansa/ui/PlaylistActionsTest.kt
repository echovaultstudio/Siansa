package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A playlist's own lines in its page's + sheet, which an empty playlist needs as much as a full one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h900dp-420dpi")
class PlaylistActionsTest {
    @get:Rule val compose = createComposeRule()

    private val done = mutableListOf<String>()

    private fun gone(tag: String) = assertTrue(tag, compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty())

    /** In the app's look, with no pictures to load. */
    @Composable
    private fun Drawn(content: @Composable () -> Unit) = SiansaTheme {
        CompositionLocalProvider(LocalCoverDraw provides { _, _, m, _, _ -> Box(m) }, content = content)
    }

    @Test fun anEmptyPlaylistOpensItsPlus() {
        compose.setContent {
            SiansaTheme { ActionButtons(enabled = false, plusEnabled = true, onPlus = { done += "plus" }, onQueue = {}, onShuffle = { done += "shuffle" }, onPlay = {}) }
        }
        compose.onNodeWithTag("pagePlus").performClick()
        compose.onNodeWithTag("shuffleAll").assertIsNotEnabled()
        assertEquals(listOf("plus"), done)
    }

    @Test fun aPlaylistOnThePhoneHasEveryLine() {
        compose.setContent {
            Drawn {
                PageActions("Mornings", "0 songs", null, false, null, null, null, {}, {}, {}, wholeList = false) {
                    PlaylistActionLines(
                        onPhone = true, onRename = { done += "rename" }, onPicture = { done += "picture" }, onNoPicture = { done += "no picture" },
                        onSend = { done += "send" }, onMoreLike = { done += "more like" }, onDelete = { done += "delete" },
                    )
                }
            }
        }
        listOf("playlistRename", "playlistPicture", "playlistNoPicture", "playlistSend", "playlistMoreLike", "playlistDelete").forEach { compose.onNodeWithTag(it).performClick() }
        assertEquals(listOf("rename", "picture", "no picture", "send", "more like", "delete"), done)
        compose.onNodeWithText("Delete playlist").assertExists()
        gone("pageQueue")
        gone("pagePlaylist")
    }

    @Test fun aPlaylistOfSomeoneElseOnlyLeavesSiansa() {
        compose.setContent {
            Drawn {
                PageActions("Theirs", "3 songs", null, false, null, null, null, {}, {}, {}) {
                    PlaylistActionLines(onPhone = false, onRename = null, onPicture = null, onNoPicture = null, onSend = null, onMoreLike = null, onDelete = {})
                }
            }
        }
        compose.onNodeWithText("Remove from Siansa").assertExists()
        listOf("playlistRename", "playlistPicture", "playlistNoPicture", "playlistSend", "playlistMoreLike").forEach(::gone)
    }
}
