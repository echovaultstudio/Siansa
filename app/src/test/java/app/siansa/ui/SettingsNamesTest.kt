package app.siansa.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Info
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Settings' start page: nothing on its top panel has an arrow, and the tiles are just their names (issue #375; the owner, 13 Nov). */
class SettingsNamesTest {
    private val ui = listOf(File("src/main/java/app/siansa/ui"), File("app/src/main/java/app/siansa/ui")).first { it.isDirectory }

    @Test fun hubTilesTakeNoSummary() {
        val hub = File(ui, "SettingsHub.kt").readText()
        assertFalse("HubTile still takes a summary", Regex("""data class HubTile\([^)]*subtitle""").containsMatchIn(hub))
    }

    /**
     * Settings › Home has the top of Home, the menu, Arrange Home as a page of its own and a link to Your cards (the
     * owner, 17 Nov; the cards are under Mixes since 6 Dec); the source filter is only behind Home's own button.
     */
    @Test fun homeSettingsLeaveTheFilterToHome() {
        val pages = File(ui, "SettingsPages.kt").readText()
        val home = pages.substringAfter("fun HomeSettingsScreen(").substringBefore("fun NoticeKinds(")
        assertTrue(home.contains("RelatedLink(\"Your cards\", \"Mixes\""))
        assertTrue("Arrange Home isn't a page of Home settings", home.contains("nav.navigate(\"settings/home/arrange\")"))
        assertFalse("Settings › Home still links the source filter", home.contains("\"Source filter\""))
        assertFalse("Settings › Home still opens Home's panel", home.contains("HomeSettingsSheet"))
    }

    @Test fun noArrowsOnSettingsPages() {
        for (name in listOf("SettingsHub.kt", "StyleScreens.kt", "ConnectionsHub.kt", "CarouselEditor.kt", "DownloadsScreens.kt", "ServicesScreen.kt")) {
            assertFalse("$name still draws an arrow beside a setting", File(ui, name).readText().contains("KeyboardArrowRight"))
        }
    }

    /** Your server has the servers and logins; Services lists every service, each opening its own page (the owner, 17 Nov). */
    @Test fun connectionsKeepsServersAndServices() {
        val page = File(ui, "ConnectionsHub.kt").readText()
        assertTrue("The page isn't called Your server", page.contains("?: \"Your server\""))
        assertTrue("No Servers section", page.contains("SectionHeading(\"Servers\")"))
        assertTrue("A service's page doesn't say what it's used for", page.contains("\"Used for\""))
        val services = File(ui, "ServicesScreen.kt").readText()
        assertTrue("Services has no row per service", services.contains("testTag(\"service-${'$'}{service.id}\")"))
        assertTrue("Services has no For the best Siansa", services.contains("FOR THE BEST SIANSA"))
    }

    /** Help and About are the last two tiles, in that order. */
    @Test fun helpAndAboutAreLast() {
        val hub = File(ui, "SettingsHub.kt").readText()
        val tiles = Regex("""HubTiles\(listOf\(([^)]*)\)\)""").findAll(hub.substringAfter("fun SettingsHub("))
            .flatMap { list -> Regex("""SettingsTiles\.(\w+)""").findAll(list.groupValues[1]).map { it.groupValues[1] } }.toList()
        assertTrue("No tiles found", tiles.isNotEmpty())
        assertTrue("Help and About aren't last: ${tiles.takeLast(2)}", tiles.takeLast(2) == listOf("HELP", "ABOUT"))
        assertTrue(SettingsTiles.HELP.icon == Icons.Rounded.BugReport && SettingsTiles.ABOUT.icon == Icons.Rounded.Info)
    }
}
