package app.siansa.tvapp

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Search is only search on the TV (issue #1684): no Discover, and no Settings › Discovery. */
class TvNoDiscoveryTest {
    private fun source(name: String) =
        listOf(File("src/main/java/app/siansa/tvapp/$name"), File("tv/src/main/java/app/siansa/tvapp/$name")).first { it.isFile }.readText()

    @Test fun theTvHasNoDiscoverPage() {
        assertTrue(TvRoutes.leftOut.containsAll(listOf("discover", "discover/artists", "settings/discovery")))
        assertFalse("TvRoot still opens Discover", "DiscoverBody" in source("TvRoot.kt"))
    }

    @Test fun searchHasNoDiscoverButton() {
        val search = source("TvSearch.kt")
        assertFalse("tvDiscover" in search)
        assertFalse("\"Discover\"" in search)
    }

    @Test fun settingsHasNoDiscovery() {
        assertFalse("SettingsTiles.DISCOVERY" in source("TvSettings.kt"))
    }
}
