package app.siansa.ui

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.app.ActivityOptionsCompat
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
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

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

    private lateinit var more: PlaylistMore
    private val picker = Picker()

    /** The photo picker, answering when the test says so. */
    private class Picker : ActivityResultRegistry(), ActivityResultRegistryOwner {
        var asked: Int? = null
        override val activityResultRegistry get() = this
        override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
            asked = requestCode
        }

        fun pick(uri: Uri) = dispatchResult(asked!!, Activity.RESULT_OK, Intent().setData(uri))
    }

    private fun picture(bytes: InputStream): Uri = Uri.parse("content://pictures/1").also {
        shadowOf(RuntimeEnvironment.getApplication().contentResolver).registerInputStream(it, bytes)
    }

    private fun list(id: String) = compose.setContent { List(id) }

    @Composable private fun List(id: String) {
        val nav = rememberNavController()
        SiansaTheme {
            CompositionLocalProvider(LocalGraph provides graph, LocalNav provides nav, LocalSnack provides snack, LocalCoverDraw provides { _, _, m, _, _ -> Box(m) },
                LocalActivityResultRegistryOwner provides picker) {
                more = rememberPlaylistMore()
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

    @Test fun aPicturePickedWhileTheScreenWasMadeAnewStillArrives() {
        val made = made()
        val screen = StateRestorationTester(compose)
        screen.setContent { List(made.id) }
        compose.onNodeWithTag("playlistMore").performClick()
        wait { there("playlistPicture") }
        compose.onNodeWithTag("playlistPicture").performScrollTo().performClick()
        wait { picker.asked != null }
        screen.emulateSavedInstanceStateRestore()
        compose.runOnUiThread { picker.pick(picture(byteArrayOf(1, 2, 3).inputStream())) }
        wait { runBlocking { graph.localPlaylists.get(made.id) }?.picture != null }
        assertTrue("The closed sheet stays closed", !there("pageActions"))
    }

    @Test fun aChangeIsSaidEvenWhenAnotherPlaylistWasAskedFor() {
        val made = made()
        val other = runBlocking { graph.localPlaylists.create("Evenings", listOf(Song("s3", "Three"))) }
        list(made.id)
        compose.onNodeWithTag("playlistMore").performClick()
        wait { there("playlistPicture") }
        compose.onNodeWithTag("playlistPicture").performScrollTo().performClick()
        wait { picker.asked != null }
        val wait = CountDownLatch(1)
        val slow = object : ByteArrayInputStream(byteArrayOf(1, 2, 3)) {
            override fun read(b: ByteArray, off: Int, len: Int): Int = wait.await(10, TimeUnit.SECONDS).let { super.read(b, off, len) }
        }
        compose.runOnUiThread { picker.pick(picture(slow)) }
        compose.runOnUiThread { more.open(other.id) }
        wait { there("pageActions") }
        compose.onNodeWithText("Evenings").assertExists()
        wait.countDown()
        wait { snack.currentSnackbarData != null }
        assertEquals("Picture changed", snack.currentSnackbarData?.visuals?.message)
    }

    @Test fun aChangeThatFinishesUnderAnOpenSheetShowsInIt() {
        val made = made()
        list(made.id)
        compose.onNodeWithTag("playlistMore").performClick()
        wait { there("pageActions") }
        runBlocking { graph.localPlaylists.rename(made.id, "Evenings") }
        compose.runOnUiThread { more.changed() }
        wait { compose.onAllNodesWithText("Evenings").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun aPlaylistAskedForAsAnotherGoesIsReadOnItsOwn() {
        val made = made()
        val other = runBlocking { graph.localPlaylists.create("Evenings", listOf(Song("s3", "Three"))) }
        list(other.id)
        compose.runOnUiThread { more.open(made.id) }
        wait { there("pageActions") }
        // Both before the list is drawn again.
        compose.runOnUiThread {
            more.gone(made.id)
            more.open(other.id)
        }
        wait { compose.onAllNodesWithText("Evenings").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("playlistMore").assertIsEnabled()
    }
}
