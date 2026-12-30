package app.siansa.ui

import android.app.Application
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.navigation.compose.rememberNavController
import app.siansa.AppGraph
import app.siansa.data.Song
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The three dots of a playlist in a list: the sheet of its page's +, without opening the page. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h1600dp-xxhdpi", application = Application::class)
class PlaylistMoreTest {
    @get:Rule val compose = createComposeRule()
    private val graph = AppGraph(RuntimeEnvironment.getApplication())
    private val snack = SnackbarHostState()
    private var rowThere by mutableStateOf(true)

    @After fun close() = graph.history.close()

    private fun there(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun wait(until: () -> Boolean) = compose.waitUntil(10_000) { shadowOf(Looper.getMainLooper()).idle(); until() }

    private fun list(id: String) = compose.setContent {
        val nav = rememberNavController()
        SiansaTheme {
            CompositionLocalProvider(LocalGraph provides graph, LocalNav provides nav, LocalSnack provides snack, LocalCoverDraw provides { _, _, m, _, _ -> Box(m) }) {
                val more = rememberPlaylistMore()
                Column { if (rowThere) PlaylistMoreButton(more, id) }
            }
        }
    }

    private fun made() = runBlocking { graph.localPlaylists.create("Mornings", listOf(Song("s1", "One"), Song("s2", "Two"))) }

    @Test fun theDotsOpenThePagesPlus() {
        list(made().id)
        compose.onNodeWithTag("playlistMore").performClick()
        wait { there("pageActions") }
        compose.onNodeWithText("Mornings").assertExists()
        compose.onNodeWithText("2 songs").assertExists()
        // Every page's lines, then a playlist's own: what the + of its page has.
        listOf("pagePin", "pageCard", "pageDownload", "pageQueue", "pagePlaylist", "playlistRename", "playlistPicture", "playlistNoPicture", "playlistSend", "playlistDelete")
            .forEach { assertTrue(it, there(it)) }
        compose.onNodeWithTag("playlistMore").assertIsEnabled()
    }

    @Test fun deletedFromTheListItIsGoneEvenAsItsRowGoes() {
        val made = made()
        list(made.id)
        compose.onNodeWithTag("playlistMore").performClick()
        wait { there("playlistDelete") }
        compose.onNodeWithTag("playlistDelete").performScrollTo().performClick()
        // The question stays when the row doesn't.
        rowThere = false
        compose.waitForIdle()
        compose.onNodeWithText("Delete").performClick()
        wait { runBlocking { graph.localPlaylists.get(made.id) } == null }
        assertNull(runBlocking { graph.localPlaylists.get(made.id) })
        wait { snack.currentSnackbarData != null }
        assertEquals("Deleted Mornings", snack.currentSnackbarData?.visuals?.message)
    }

    @Test fun aPlaylistThatCantBeReadSaysSoAndCanBeAskedAgain() {
        val made = made()
        runBlocking { graph.localPlaylists.delete(made.id) }
        list(made.id)
        compose.onNodeWithTag("playlistMore").performClick()
        wait { snack.currentSnackbarData != null }
        assertEquals("This playlist isn't on this phone any more", snack.currentSnackbarData?.visuals?.message)
        assertTrue("No empty sheet", !there("pageActions"))
        compose.onNodeWithTag("playlistMore").assertIsEnabled()
    }
}
