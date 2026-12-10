package app.siansa.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * What the owner left off the TV (10 Dec 2026, issue #895: "Dont include them in tv build not needed"): downloads,
 * backups and the sleep timer. The TV's Storage is the phone's page, so its Downloads group is left out there.
 */
class TvLeftOutTest {
    private val ui = listOf(File("src/main/java/app/siansa/ui"), File("app/src/main/java/app/siansa/ui")).first { it.isDirectory }

    @Test fun theTvsStorageHasNoDownloads() {
        val storage = File(ui, "SettingsHub.kt").readText().substringAfter("fun StreamingDataScreen(").substringBefore("SettingsGroup(\"Song cache\")")
        assertTrue("Storage shows Downloads on the TV", storage.contains("if (!tv) DownloadsGroup(nav)"))
    }
}
