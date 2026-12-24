package app.siansa.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.siansa.data.DatabasePart
import app.siansa.data.DatabaseSize
import app.siansa.data.SyncPhase
import app.siansa.data.SyncProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Settings › Storage › Database: what it says of the database, and when each way to clean up can be used. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi", application = Application::class)
class DatabaseScreenTest {
    @get:Rule val compose = createComposeRule()

    private val mb = 1L shl 20
    private val done = mutableListOf<String>()
    private var sync by mutableStateOf(SyncProgress())
    private var plays by mutableStateOf<Int?>(69_001)
    private var online by mutableStateOf(true)
    private var busy by mutableStateOf(false)
    private var compacted by mutableStateOf<String?>(null)

    private fun cleanUp() = compose.setContent {
        SiansaTheme {
            DatabaseCleanUp(sync, plays, beats = true, online, busy, compacted, { done += "compact" }, { done += "clear" }, { done += "rebuild" }, { done += "stop" })
        }
    }

    @Test fun itsPartsAreListedWithWhatTheyTake() {
        var size by mutableStateOf<DatabaseSize?>(null)
        compose.setContent { SiansaTheme { DatabaseHolds(size) } }
        compose.onNodeWithTag("databaseSize").assertTextEquals("…")
        val before = compose.onNodeWithTag("databasePart-plays").getBoundsInRoot()
        size = DatabaseSize(44 * mb)
        compose.onNodeWithTag("databaseSize").assertTextEquals("44 MB")
        compose.onNodeWithTag("databasePart-music").assertTextEquals("Songs, albums and artists")
        size = DatabaseSize(44 * mb, mapOf(DatabasePart.MUSIC to 25 * mb, DatabasePart.LISTS to 13 * mb, DatabasePart.ARTISTS to 3 * mb, DatabasePart.DOWNLOADS to 2 * mb, DatabasePart.PLAYS to mb))
        compose.onNodeWithTag("databaseSize").assertTextEquals("44 MB")
        compose.onNodeWithTag("databasePart-music").assertTextEquals("Songs, albums and artists", "25 MB")
        compose.onNodeWithTag("databasePart-downloads").assertTextEquals("Lyrics and sound of downloads", "2 MB")
        assertEquals("Nothing moves once it's counted", before, compose.onNodeWithTag("databasePart-plays").getBoundsInRoot())
    }

    @Test fun eachWayToCleanUpIsThereWhenItCanBeUsed() {
        cleanUp()
        val compact = compose.onNodeWithTag("databaseCompact")
        val clear = compose.onNodeWithTag("databaseClear")
        val rebuild = compose.onNodeWithTag("databaseRebuild")
        listOf(compact, clear, rebuild).forEach { it.assertIsEnabled().performClick() }
        assertEquals(listOf("compact", "clear", "rebuild"), done)
        compose.onNodeWithText("69,001 plays on this phone. What Siansa Beats has stays.").assertExists()
        // Offline there's nothing to read it from.
        online = false
        rebuild.assertIsNotEnabled()
        compact.assertIsEnabled()
        compose.onNodeWithText("Needs a connection to your server.").assertExists()
        online = true
        plays = 0
        clear.assertIsNotEnabled()
        plays = 5
        busy = true
        listOf(compact, clear, rebuild).forEach { it.assertIsNotEnabled() }
        compose.onNodeWithText("Compacting…").assertExists()
        busy = false
        compacted = "✓ 12 MB freed"
        compose.onNodeWithText("✓ 12 MB freed").assertExists()
        // The quick check at the start writes to the database too.
        sync = SyncProgress(SyncPhase.ALBUMS, quiet = true)
        listOf(compact, rebuild).forEach { it.assertIsNotEnabled() }
        clear.assertIsEnabled()
    }

    @Test fun aRebuildSaysHowFarItIsAndCanBeStopped() {
        sync = SyncProgress(SyncPhase.SONGS, songs = 500, songsExpected = 47_753, afresh = true)
        cleanUp()
        compose.onNodeWithTag("databaseRebuild").assertDoesNotExist()
        compose.onNodeWithText("500 of 47,753 songs read").assertExists()
        compose.onNodeWithTag("databaseRebuildStop").performClick()
        assertEquals(listOf("stop"), done)
        sync = SyncProgress(SyncPhase.FAILED, error = "Sync was stopped", afresh = true)
        compose.onNodeWithText("✗ Not rebuilt, your library is as it was: Sync was stopped").assertExists()
        compose.onNodeWithTag("databaseRebuild").assertIsEnabled()
        // An ordinary sync has no row here.
        sync = SyncProgress(SyncPhase.SONGS, songs = 1, songsExpected = 2)
        compose.onNodeWithTag("databaseRebuildStop").assertDoesNotExist()
    }

    @Test fun whatItSays() {
        assertEquals("✓ 12 MB freed", compactedWords(12 * mb))
        assertEquals("✓ Nothing to free", compactedWords(40_000))
        assertEquals("1 play on this phone.", clearHint(1, beats = false))
        assertEquals("Nothing played yet.", clearHint(0, beats = true))
        assertEquals("12 artists and 1,200 albums read", rebuildLine(SyncProgress(SyncPhase.ALBUMS, artists = 12, albums = 1_200)))
        assertEquals("Saving to the phone…", rebuildLine(SyncProgress(SyncPhase.SAVING)))
        assertEquals("✓ Rebuilt with 47,753 songs", rebuiltWords(SyncProgress(SyncPhase.DONE, songs = 47_753, afresh = true)))
        assertNull(rebuiltWords(SyncProgress(SyncPhase.DONE, songs = 47_753)))
        assertTrue(SettingsIndex.find("vacuum").all { it.route == DATABASE_PAGE })
        assertEquals(setOf("Database", "Save lyrics with downloads", "Compact database", "Clear play history", "Rebuild database"), SettingsIndex.entries.filter { it.route == DATABASE_PAGE }.map { it.name }.toSet())
    }
}
