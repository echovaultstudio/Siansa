package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Settings, regrouped (issue #780 before; by what they do, each setting in one place): you and your services first, then twelve pages in four groups, each setting where you'd look for it.
 */
class SettingsLayoutTest {
    private val ui = listOf(File("src/main/java/app/siansa/ui"), File("app/src/main/java/app/siansa/ui")).first { it.isDirectory }
    private fun source(name: String) = File(ui, name).readText()

    @Test fun theStartPageHasFourGroupsOfTwelveTiles() {
        val hub = source("SettingsHub.kt").substringAfter("fun SettingsHub(").substringBefore("private fun SearchBox(")
        // The names live in SettingsTiles, shared with the TV's Settings (issue #895); the hub lists them in order.
        val groups = Regex("""HubGroupLabel\(SettingsTiles\.(\w+)""").findAll(hub).map { it.groupValues[1] }.toList()
        assertEquals(listOf("AUDIO", "PHONE", "LOOK", "SUPPORT"), groups)
        // One word each, no "&". Audio since 6 Dec (Music before).
        assertEquals(listOf("Audio", "Phone", "Look", "Support"), listOf(SettingsTiles.AUDIO, SettingsTiles.PHONE, SettingsTiles.LOOK, SettingsTiles.SUPPORT))
        val tiles = Regex("""HubTiles\(listOf\(([^)]*)\)\)""").findAll(hub)
            .flatMap { list -> Regex("""SettingsTiles\.(\w+)""").findAll(list.groupValues[1]).map { it.groupValues[1] } }.toList()
        assertEquals(listOf("PLAYBACK", "MIXES", "DISCOVERY", "SCROBBLING", "STORAGE", "BACKUP", "DESIGN_LAB", "HOME", "PLAYER", "NAVIGATION", "HELP", "ABOUT"), tiles)
        assertEquals(
            listOf(
                "Playback" to "settings/sound", "Mixes" to "settings/radios", "Discovery" to "settings/discovery", "Scrobbling" to "settings/scrobbling",
                "Storage" to "settings/streaming", "Backup" to "settings/backup",
                "Design lab" to "settings/design-lab", "Home" to "settings/home", "Player" to "settings/now-playing", "Navigation" to "settings/bottom-bar",
                "Help" to "settings/help", "About" to "settings/about",
            ),
            with(SettingsTiles) { listOf(PLAYBACK, MIXES, DISCOVERY, SCROBBLING, STORAGE, BACKUP, DESIGN_LAB, HOME, PLAYER, NAVIGATION, HELP, ABOUT) }.map { it.title to it.route },
        )
        // Above the groups: the search, you and your server, and the services with Manage.
        for (part in listOf("SearchBox(nav)", "YouCard(", "ServicesCard(")) assertTrue("The start page has no $part", hub.contains(part))
        assertTrue(source("SettingsHub.kt").contains("nav.navigate(\"settings/services\")"))
        assertTrue(source("SettingsHub.kt").contains("nav.navigate(\"settings/find\")"))
    }

    @Test fun pagesAreCalledWhatTheirTilesAre() {
        assertTrue(source("CrossfadeScreen.kt").contains("Screen(title = \"Playback\""))
        assertTrue(source("SettingsHub.kt").contains("Screen(title = \"Mixes\""))
        assertTrue(source("DiscoveryScreen.kt").contains("Screen(title = \"Discovery\""))
        assertTrue(source("SettingsHub.kt").contains("Screen(title = \"Storage\""))
        assertFalse("Audiobooks & podcasts is gone: its skips are in Playback", source("SettingsHub.kt").contains("Screen(title = \"Audiobooks & podcasts\""))
        assertTrue(source("SettingsPages.kt").contains("Screen(title = \"Home\""))
        assertTrue(source("DesignLabScreen.kt").contains("LabPage(\"Design lab\""))
        assertTrue("Colours is the Design lab's page of them", source("ThemesScreen.kt").contains("Screen(title = \"Colours\""))
        assertTrue(source("StyleScreens.kt").contains("Screen(title = \"Player\""))
        assertTrue(source("StyleScreens.kt").contains("title = \"Navigation\""))
        assertTrue(source("ScrobblingScreen.kt").contains("Screen(title = \"Scrobbling\""))
        assertTrue(source("BackupScreen.kt").contains("Screen(title = \"Backup\""))
        assertTrue(source("DatabaseScreen.kt").contains("Screen(title = \"Database\""))
        assertTrue(source("SettingsHub.kt").contains("Screen(title = \"Help\""))
        assertTrue(source("ServicesScreen.kt").contains("Screen(title = \"Services\""))
        assertTrue(source("SettingsSearch.kt").contains("Screen(title = \"Find a setting\""))
        // No page or hint still sends people to a name that's gone.
        for (file in ui.listFiles()!!.filter { it.name.endsWith(".kt") }) {
            val text = file.readText()
            for (old in listOf("Settings › Servers and services", "Settings › Streaming and data", "Settings › Mixes and vibes", "Settings › Notices and Cards", "Settings › Auto Generated Mixes", "Settings › Style ›", "Settings › Scrobbling and history",
                "Settings › Connections", "Settings › Streaming & storage", "Settings › Scrobbling & history", "Settings › Radios & mixes",
                // The names before the one-word ones (#1274).
                "Settings › Sound & playback", "Settings › Mixes & radios", "Settings › Storage & downloads", "Settings › Backup & restore",
                "Settings › Help & feedback", "Settings › Home page", "Settings › Now playing", "Settings › Bottom bar", "Settings › Listening")) {
                assertFalse("${file.name} still says $old", text.contains(old))
            }
        }
    }

    /** The groups of a page, in their order: the titles its SettingsGroups are given between [from] and [to]. */
    private fun groups(file: String, from: String, to: String): List<String> =
        Regex("""SettingsGroup\("([^"]+)"""").findAll(source(file).substringAfter(from).substringBefore(to)).map { it.groupValues[1] }.toList()

    /** Each setting on the page it's about, in a named group. */
    @Test fun settingsLiveWhereTheirEffectIs() {
        // Playback: everything around playback.
        assertEquals(
            listOf("Sound", "Loudness", "Audio passthrough", "Fades", "Crossfade & DJ blends", "When the queue ends", "Books"),
            groups("CrossfadeScreen.kt", "fun CrossfadeScreen(", "internal const val BAD_BLEND_HINT"),
        )
        val sound = source("CrossfadeScreen.kt").substringAfter("fun CrossfadeScreen(").substringBefore("internal const val BAD_BLEND_HINT")
        assertTrue("Streaming isn't first on the Playback page", sound.indexOf("StreamingSection(settings, graph)") in 0 until sound.indexOf("SettingsGroup(\"Sound\")"))
        for (part in listOf(
            "nav.navigate(\"settings/equaliser\")", "SwitchRow(\"Untouched playback\"", "BeatsUseSwitch(graph, app.siansa.data.BeatsUse.DJ)",
            // Moved here on 6 Dec: the Bad blend button (Help before) and what plays when the queue ends (Mixes before).
            "SwitchRow(\"Bad blend button\"", "ContinuousChips(settings.continuousPlay",
            "SkipChips(\"Skip back\", settings.bookSkipBackSec", "SkipChips(\"Skip forward\", settings.bookSkipForwardSec",
        )) assertTrue("Playback misses $part", sound.contains(part))
        // The streaming quality and, since 6 Dec, loading ahead (Storage before).
        val streaming = source("SettingsHub.kt").substringAfter("fun StreamingSection(").substringBefore("internal val qualities")
        for (part in listOf("\"quality-wifi\"", "\"quality-mobile\"", "\"preload-wifi\"", "\"preload-mobile\"")) assertTrue("Streaming misses $part", streaming.contains(part))
        // Mixes: who makes Home's mixes and their settings, your cards (Home before), the radio and Wind down.
        assertEquals(listOf("Home's mixes", "Your cards", "Radios", "Wind down", "Related"), groups("SettingsHub.kt", "fun RadiosScreen(", "/** 10 to 90 seconds"))
        val radios = source("SettingsHub.kt").substringAfter("fun RadiosScreen(").substringBefore("/** 10 to 90 seconds")
        for (part in listOf("nav.navigate(\"settings/beats/mixes\")", "nav.navigate(\"vibes\")", "nav.navigate(\"settings/cards\")", "RadioDriftChips(", "WindDownChips(")) assertTrue("Mixes misses $part", radios.contains(part))
        assertFalse("When the queue ends is still set on the Mixes page", radios.contains("ContinuousChips("))
        // Discovery: genres, similar music and moods, each Siansa Beats' switch.
        val discovery = source("DiscoveryScreen.kt")
        for (use in listOf("GENRES", "SOUND", "MOODS")) assertTrue("Discovery misses $use", discovery.contains("BeatsUseSwitch(graph, BeatsUse.$use)"))
        // Storage: the downloads, the caches and the library.
        val storage = source("SettingsHub.kt").substringAfter("fun StreamingDataScreen(").substringBefore("fun restartApp(")
        for (part in listOf("DownloadsGroup(nav)", "SettingsGroup(\"Song cache\")", "CoversGroup()", "SettingsGroup(\"Library\"")) assertTrue("Storage misses $part", storage.contains(part))
        assertFalse("Loading ahead is still set on the Storage page", storage.contains("PreloadRow("))
        // The database, opened from there: what it holds, what goes in with downloads, and cleaning up.
        assertTrue("Storage doesn't open the database", storage.contains("nav.navigate(DATABASE_PAGE)"))
        assertEquals(listOf("What it holds", "Clean up"), groups("DatabaseScreen.kt", "internal fun DatabaseHolds(", "private fun AskFirst("))
        assertTrue(source("DatabaseScreen.kt").substringAfter("fun DatabaseScreen(").substringBefore("internal fun DatabaseHolds(").contains("\"Save lyrics with downloads\""))
        val downloads = source("DownloadsScreens.kt").substringAfter("fun DownloadsGroup(")
        for (part in listOf("\"Download on Wi-Fi only\"", "\"Download quality\"", "\"Storage limit\"", "\"Remove all downloads\"", "\"Download all covers\"", "\"Image cache\"", "nav.navigate(\"downloads\")")) {
            assertTrue("The downloads miss $part", downloads.contains(part))
        }
        // Home: the top of Home, the notices, the rows and the menu's order.
        assertEquals(listOf("Top of Home", "Kinds of notice", "Your own notices", "Rows", "Home menu", "Related"), groups("SettingsPages.kt", "fun HomeSettingsScreen(", "fun NoticeKinds("))
        // Colours (the Design lab's page of them): light or dark and the scheme's parts. Text, icons and the status colours
        // have a page of their own there, and the status bar is on the lab's first page.
        assertEquals(listOf("Light or dark", "Colour scheme", "Background", "Boxes", "Accent"), groups("ThemesScreen.kt", "fun ThemesScreen(", "private fun SwatchName("))
        assertEquals(listOf("Text", "Icons", "Status colours"), groups("DesignLabScreen.kt", "fun LabTextScreen(", "fun LabShapesScreen("))
        assertEquals(listOf("Surfaces", "Shape"), groups("DesignLabScreen.kt", "fun LabShapesScreen(", "fun LabPlayScreen("))
        assertEquals(listOf("Play button"), groups("DesignLabScreen.kt", "fun LabPlayScreen(", "fun LabNowPlayingScreen("))
        assertEquals(listOf("Background", "Related"), groups("DesignLabScreen.kt", "fun LabNowPlayingScreen(", "private fun LabPage("))
        // Player: the buttons, the play button, the DJ mix bar, About this song and the stars. The mini player is
        // all under Navigation since 6 Dec.
        assertEquals(listOf("Play button", "DJ mix bar", "About this song", "Star ratings", "Covers", "Related"), groups("StyleScreens.kt", "fun NowPlayingStyleScreen(", "fun StarRatingSettings("))
        // The Design lab: the whole app, the pages, then Start again. A row with much to set opens a page; an artist's
        // colour, the page tops and the status bar are one choice each, set on the lab's own page.
        assertEquals(listOf("Whole app", "Pages", "Advanced"), groups("DesignLabScreen.kt", "fun DesignLabScreen(", "private fun LabPreview("))
        val lab = source("DesignLabScreen.kt").substringAfter("fun DesignLabScreen(").substringBefore("private fun LabPreview(")
        for (route in listOf("settings/themes", "settings/design-lab/text", "settings/design-lab/shapes", "settings/design-lab/play", "settings/design-lab/now-playing", "settings/home/arrange")) {
            assertTrue("The Design lab doesn't open $route", lab.contains("nav.navigate(\"$route\")"))
        }
        for (set in listOf("labArtistCarry", "labPageTop", "TopBarChoice(")) assertTrue("The Design lab doesn't set $set", lab.contains(set))
        assertEquals(listOf("Bar", "Tabs", "Mini player", "Taps and holds"), groups("StyleScreens.kt", "fun NavBarStyleScreen(", "internal fun NavBarRows("))
        val navigation = source("StyleScreens.kt").substringAfter("fun NavBarStyleScreen(").substringBefore("internal fun NavBarRows(")
        assertTrue("The mini player's buttons aren't under Navigation", navigation.contains("graph.settings.setMiniButtons("))
        // Siansa Beats on this TV is the TV's only (issue #1695), before where plays are sent.
        assertEquals(listOf("When a song counts", "Siansa Beats on this TV", "Where plays are sent", "Last.fm", "ListenBrainz / Koito", "Time Machine"), groups("ScrobblingScreen.kt", "fun ScrobblingScreen(", "private fun Status("))
        assertEquals(listOf("Backup file", "Siansa Beats"), groups("BackupScreen.kt", "fun BackupScreen(", "restoring?.let"))
        assertEquals(listOf("Something wrong, or an idea?", "Logs", "Related"), groups("SettingsHub.kt", "fun HelpScreen(", "internal fun RelatedLink("))
        assertEquals(listOf("Siansa", "Read"), groups("AboutScreen.kt", "fun AboutScreen(", "\u0000"))
        assertTrue(source("ScrobblingScreen.kt").contains("\"Show songs not in your library\""))
        assertTrue(source("AboutScreen.kt").contains("\"What's new\""))
        assertFalse("Beat-matched blends are still marked experimental", source("CrossfadeScreen.kt").contains("(experimental)"))
        // Style is gone: nothing opens it.
        assertFalse(source("StyleScreens.kt").contains("fun StyleScreen("))
    }

    /**
     * One look for each kind of choice: the settings pages
     * build their choices from SettingsKit.kt, so none has chips, a segmented row or a drop-down of its own, and no
     * section folds.
     */
    @Test fun settingsPagesUseTheSharedControls() {
        val pages = listOf(
            "CrossfadeScreen.kt", "DiscoveryScreen.kt", "ScrobblingScreen.kt", "StyleScreens.kt", "ThemesScreen.kt", "SettingsPages.kt",
            "BackupScreen.kt", "DatabaseScreen.kt", "AboutScreen.kt", "EqualiserScreen.kt", "ConnectionsHub.kt", "BeatsMixSettingsScreen.kt",
        )
        for (page in pages) {
            val text = source(page)
            for (own in listOf("FilterChip(", "SegmentedButton(", "DropdownMenu(", "RadioButton(")) assertFalse("$page has a selector of its own: $own", text.contains(own))
        }
        // The hub file also holds the log's viewer, whose Everything / Problems filter is a view, not a setting.
        val hub = source("SettingsHub.kt").substringBefore("fun LogsScreen(")
        assertFalse("A settings page in SettingsHub.kt has chips of its own", hub.contains("FilterChip("))
        // Storage's download and cover settings (the rest of that file is the Downloads page).
        assertFalse(source("DownloadsScreens.kt").substringAfter("fun DownloadsGroup(").contains("FilterChip("))
        // Nothing folds any more.
        for (file in ui.listFiles()!!.filter { it.name.endsWith(".kt") }) {
            assertFalse("${file.name} still folds a section", file.readText().contains("FoldSection("))
        }
    }

    /** The search finds a setting by its name, its page or the words people use for it, and knows its section. */
    @Test fun theSearchFindsSettingsByNamePageAndWords() {
        assertEquals("Pure black", SettingsIndex.find("battery").first().name)
        assertTrue(SettingsIndex.find("loud").take(3).any { it.name == "Levelling" })
        assertTrue(SettingsIndex.find("crossfade").first().let { it.route == "settings/sound" && it.section == "crossfade-dj-blends" })
        // The old page name finds the Design lab, where its settings went.
        assertTrue(SettingsIndex.find("Theme").any { it.page == "Design lab" })
        assertEquals("Player", SettingsIndex.find("Animated covers").first().page)
        // What moved on 6 Dec is found on its new page.
        assertEquals("Playback", SettingsIndex.find("Bad blend button").first().page)
        assertEquals("Playback", SettingsIndex.find("Load songs ahead").first().page)
        assertEquals("Playback", SettingsIndex.find("When the queue ends").first().page)
        assertEquals("Navigation", SettingsIndex.find("Mini player").first().page)
        assertEquals("Mixes", SettingsIndex.find("Your cards").first().page)
        // The pages' old names still find them (one word each now).
        assertTrue(SettingsIndex.find("feedback").any { it.page == "Help" })
        assertTrue(SettingsIndex.find("radios").any { it.page == "Mixes" })
        assertTrue(SettingsIndex.find("bottom bar").any { it.page == "Navigation" })
        assertTrue(SettingsIndex.find("").isEmpty())
        assertTrue(SettingsIndex.find("zzzz").isEmpty())
        // Every entry's section is a group's tag that exists, spelt as SettingsGroup spells it.
        val sources = ui.listFiles()!!.filter { it.name.endsWith(".kt") }.joinToString("\n") { it.readText() }
        val tags = Regex("""SettingsGroup\("([^"]+)"\)""").findAll(sources).map { settingsTag(it.groupValues[1]) }.toSet() +
            Regex("""SettingsGroup\("[^"]+", tag = "([^"]+)"""").findAll(sources).map { it.groupValues[1] }.toSet()
        for (entry in SettingsIndex.entries) {
            val section = entry.section ?: continue
            assertTrue("${entry.name} points at a section that isn't there: $section", section in tags || section.startsWith("service-"))
        }
        // A section asked for is taken once, by its own tag.
        SettingsFocus.ask("crossfade")
        assertFalse(SettingsFocus.take("levelling"))
        assertTrue(SettingsFocus.take("crossfade"))
        assertFalse(SettingsFocus.take("crossfade"))
    }

    @Test fun eachSettingLivesInOnePlace() {
        // No switch shown in two places. The Siansa Beats page only connects and links.
        val hub = source("ConnectionsHub.kt")
        assertFalse("The Beats card still has its own switches", hub.contains("BeatsUses(graph"))
        assertFalse("Use Siansa Beats for is still on its page", hub.contains("\"Use Siansa Beats for\""))
        assertTrue(hub.contains("Heading(\"Used for\")"))
        assertEquals("Debug logs is one switch, in Help", 1, Regex("SwitchRow\\(\\s*\"Debug logs\"").findAll(source("SettingsHub.kt")).count())
        // The Bad blend button is one switch, with the blends (Help only links to it).
        val all = ui.listFiles()!!.filter { it.name.endsWith(".kt") }.joinToString("\n") { it.readText() }
        assertEquals(1, Regex("SwitchRow\\(\"Bad blend button\"").findAll(all).count())
        assertEquals("Keep playing is one choice, in Playback", 1, Regex("ContinuousChips\\(settings").findAll(all).count())
        assertFalse("The old Notices page is back", source("SettingsPages.kt").contains("fun NoticesSettingsScreen("))
        val downloads = source("DownloadsScreens.kt")
        assertEquals("Download on Wi-Fi only shows twice", 1, Regex("\"Download on Wi-Fi only\"").findAll(downloads).count())
    }
}
