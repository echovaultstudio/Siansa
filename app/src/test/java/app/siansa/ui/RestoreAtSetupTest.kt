package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import app.siansa.data.BackupLock
import app.siansa.net.BeatsApi
import app.siansa.net.SourceKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Everything back from Siansa Beats at setup: its row on the first page, the two pages behind it, and the restore itself. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi", application = Application::class)
class RestoreAtSetupTest {
    @get:Rule val compose = createComposeRule()

    private val done = mutableListOf<String>()
    private val kept = BeatsApi.KeptBackup("1797270000-aaaaaaaa", "phone-1", "phone", "SM-S937B", "1.11.0", 1_797_270_000, 1_258_291)

    @Test fun theFirstPageHasTheServersThenTheBackup() {
        compose.setContent { SiansaTheme { SetupRows({ done += it.name }, onRestore = { done += "backup" }) } }
        val rows = SourceKind.entries.map { "source-${it.name}" } + "source-beatsBackup"
        val tops = rows.map { compose.onNodeWithTag(it).getBoundsInRoot().top }
        assertEquals("in this order", tops.sorted(), tops)
        rows.forEach { compose.onNodeWithTag(it).performClick() }
        assertEquals(listOf("OPENSUBSONIC", "JELLYFIN", "EMBY", "backup"), done)
        // What it needs is behind its "i".
        compose.onNodeWithTag("source-beatsBackup-info").performClick()
        compose.onNodeWithTag("source-beatsBackup-info-text").assertTextEquals(BEATS_RESTORE_INFO)
    }

    /** A restore replaces every login's settings, so it isn't offered beside others already set up. */
    @Test fun besideOtherLoginsThereIsNoBackupRow() {
        compose.setContent { SiansaTheme { SetupRows({}, onRestore = null) } }
        compose.onNodeWithTag("source-EMBY").assertExists()
        compose.onNodeWithTag("source-beatsBackup").assertDoesNotExist()
        assertTrue(compose.onAllNodesWithText("Used Siansa before", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test fun theBackupsAreAskedForOnceThereIsAnAddress() {
        var asking by mutableStateOf(false)
        var problem by mutableStateOf<String?>(null)
        var ready by mutableStateOf(false)
        compose.setContent { SiansaTheme { Column { RestoreConnectParts(asking, problem, ready, onShow = { done += "show" }) {} } } }
        val show = compose.onNodeWithTag("restoreShow")
        show.assertIsNotEnabled()
        ready = true
        show.assertIsEnabled().performClick()
        assertEquals(listOf("show"), done)
        asking = true
        show.assertIsNotEnabled()
        compose.onNodeWithText("Asking Siansa Beats…").assertExists()
        asking = false
        problem = "Siansa Beats didn't answer: no route"
        compose.onNodeWithTag("restoreProblem").assertTextEquals("Siansa Beats didn't answer: no route")
        show.assertIsEnabled()
    }

    @Test fun whatIsWrongIsSaidInWordsThatHelpAtSetup() {
        assertNull(restoreProblem(BeatsBackups.Ready(emptyList())))
        assertNull(restoreProblem(BeatsBackups.Asking))
        assertTrue(restoreProblem(BeatsBackups.NotSetUp)!!.contains("address"))
        assertTrue(restoreProblem(BeatsBackups.TooOld)!!.contains("1.0"))
        assertEquals("Siansa Beats didn't answer: timeout", restoreProblem(BeatsBackups.Failed("timeout")))
        // The key's own message points to Settings, which can't be opened at setup.
        val noKey = restoreProblem(BeatsBackups.Failed("check it in Settings › Services", wantsKey = true))!!
        assertTrue(noKey, "key" in noKey && "above" in noKey && "Settings" !in noKey)
        // On the page of the backups there's nothing above to add the phone with: it's a step back.
        val later = restoreProblem(BeatsBackups.Failed("", wantsKey = true), picking = true)!!
        assertTrue(later, "Go back" in later && "above" !in later)
    }

    @Test fun aBackupIsPickedOrSomeoneElsesAskedFor() {
        var found by mutableStateOf<BeatsBackups>(BeatsBackups.Asking)
        var user by mutableStateOf("")
        compose.setContent {
            SiansaTheme { Column { RestorePickParts(found, user, "phone-9", { user = it; done += "user $it" }, { done += "again" }) { done += it.id } } }
        }
        compose.onNodeWithText("Asking Siansa Beats…").assertExists()
        found = BeatsBackups.Failed("timeout")
        compose.onNodeWithText("Siansa Beats didn't answer: timeout").assertExists()
        compose.onNodeWithTag("restoreAsk").performClick()
        found = BeatsBackups.Ready(listOf(kept))
        compose.onNodeWithText("SM-S937B").assertExists()
        compose.onNodeWithTag("beatsRestore-${kept.id}").performClick()
        // Someone else's: by their name on the music server.
        val theirs = compose.onNodeWithTag("restoreUser")
        theirs.assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput(" anna ")
        theirs.performClick()
        assertEquals(listOf("again", kept.id, "user anna"), done)
        found = BeatsBackups.Ready(emptyList())
        compose.onNodeWithText("No backups of anna here.").assertExists()
    }

    private fun restoring(known: String = "", restarts: Boolean = true, fetch: suspend () -> ByteArray) = KeptRestore(
        known, fetch, putBack = { done += "put back $it" }, restart = { done += "restart"; restarts },
    )

    private fun KeptRestore.with(password: String) = runBlocking { run(password) { done += "say: $it" } }

    @Test fun aWrongPasswordChangesNothingAndTheRightOneBringsItBack() {
        val locked = BackupLock.lock("everything", "the right one")
        val restore = restoring { locked }
        assertTrue("a new phone knows no password", restore.asks)
        restore.with("a wrong one")
        assertEquals(BackupLock.WRONG_PASSWORD, restore.problem)
        assertNull("it can be tried again", restore.step)
        assertEquals("nothing is changed", emptyList<String>(), done)
        restore.with("the right one")
        assertNull(restore.problem)
        assertEquals(RestoreStep.DONE, restore.step)
        assertEquals(listOf("put back everything", "restart"), done)
    }

    @Test fun aPhoneThatKnowsThePasswordOnlyAsksWhenItDoesNotOpenThisOne() {
        val older = BackupLock.lock("everything", "an older password")
        val restore = restoring(known = "todays password") { older }
        assertFalse(restore.asks)
        restore.with("")
        assertTrue("locked with another one", restore.asks)
        assertEquals(emptyList<String>(), done)
        restore.with("an older password")
        assertEquals(listOf("put back everything", "restart"), done)
    }

    @Test fun afterAFailureOfAnotherKindItStillDoesNotAsk() {
        val restore = restoring(known = "todays password") { throw java.io.IOException("no route") }
        restore.with("")
        assertEquals("Couldn't restore the backup: no route", restore.problem)
        assertFalse(restore.asks)
        assertNull(restore.step)
    }

    @Test fun whereSiansaCannotStartItselfAgainItSaysSo() {
        val locked = BackupLock.lock("everything", "todays password")
        restoring(known = "todays password", restarts = false) { locked }.with("")
        assertEquals(listOf("put back everything", "restart", "say: Restored. Close Siansa and open it again to use it."), done)
    }
}
