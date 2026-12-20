package app.siansa.tvapp

import app.siansa.ui.SettingsTiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The TV's Settings use the phone's names for its pages (issue #895): each row for a phone page takes its name, icon and
 * page from [SettingsTiles], so a rename on the phone is a rename on the TV. They had drifted: the TV still said Sound,
 * Radios & mixes, Scrobbling & history and Connections after the phone's one-word names (#1274).
 */
class TvSettingsNamesTest {
    private val tv = listOf(File("src/main/java/app/siansa/tvapp"), File("tv/src/main/java/app/siansa/tvapp")).first { it.isDirectory }
    private val hub = File(tv, "TvSettings.kt").readText().substringAfter("fun TvSettingsHub(").substringBefore("\n}\n")

    @Test fun thePhonesPagesAreRowsByTheirSharedNames() {
        val rows = Regex("""TvPageRow\(SettingsTiles\.(\w+)""").findAll(hub).map { it.groupValues[1] }.toList()
        assertEquals(listOf("SERVER", "SERVICES", "PLAYBACK", "SCROBBLING", "HELP", "ABOUT", "STORAGE"), rows)
        // No row opens one of those pages by a name of its own.
        for (route in listOf("settings/connections", "settings/services", "settings/sound", "settings/radios", "settings/discovery",
            "settings/scrobbling", "settings/themes", "settings/about", "settings/streaming", "settings/help")) {
            assertFalse("A row opens $route by its own name", hub.contains("nav.navigate(\"$route\")"))
        }
    }

    @Test fun theGroupsAreThePhonesWhereTheyMatch() {
        val groups = Regex("""Group\((SettingsTiles\.\w+|"[^"]+")""").findAll(hub).map { it.groupValues[1] }.toList()
        assertEquals(listOf("\"Servers and users\"", "\"Siansa Beats\"", "SettingsTiles.AUDIO", "SettingsTiles.LOOK", "SettingsTiles.SUPPORT", "\"This TV\""), groups)
    }

    @Test fun noTodaysMixAndVibesOnTheTv() {
        // Issue #1670: the TV's mixes are Siansa Beats' only (it had a row of its own here since Gitar's review of #1641).
        assertFalse(hub.contains("Today's mix and vibes\""))
        assertFalse(hub.contains("nav.navigate(\"vibes\")"))
    }

    @Test fun noOldNameIsLeft() {
        for (old in listOf("\"Sound\"", "Radios & mixes", "Scrobbling & history", "\"Connections\"", "\"Colours\"", "\"Streaming quality\"", "Group(\"Music\")", "Group(\"Help\")")) {
            assertFalse("TV Settings still says $old", hub.contains(old))
        }
        // What the phone's pages are called now, for the record (SettingsLayoutTest checks each page's own title).
        assertEquals(listOf("Your server", "Services", "Playback", "Mixes", "Discovery", "Scrobbling", "Design lab", "Storage"),
            with(SettingsTiles) { listOf(SERVER, SERVICES, PLAYBACK, MIXES, DISCOVERY, SCROBBLING, DESIGN_LAB, STORAGE) }.map { it.title })
        // Audio passthrough is on Playback (issue #1686), not a row of its own.
        assertFalse(hub.contains("TvRoutes.PASSTHROUGH"))
        // Home is the TV's own page (Arrange Home on the TV), by the phone's name for it.
        assertTrue(hub.contains("SettingsTiles.HOME.title") && hub.contains("TvRoutes.ARRANGE"))
    }
}
