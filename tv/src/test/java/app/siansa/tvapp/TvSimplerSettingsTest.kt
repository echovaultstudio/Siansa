package app.siansa.tvapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The TV's Settings, kept simple (issue #1686), with Audio passthrough on Playback. */
class TvSimplerSettingsTest {
    private fun source(file: File) = file.readText()
    private val tv = listOf(File("src/main/java/app/siansa/tvapp"), File("tv/src/main/java/app/siansa/tvapp")).first { it.isDirectory }
    private val app = listOf(File("../app/src/main/java/app/siansa/ui"), File("app/src/main/java/app/siansa/ui")).first { it.isDirectory }
    private val hub = source(File(tv, "TvSettings.kt")).substringAfter("fun TvSettingsHub(").substringBefore("\n}\n")

    @Test fun onlyTheRowsTheOwnerKept() {
        // Kept (the owner, 11 Dec): servers and users, Library sync, Playback, Services, Home (Arrange Home), Help,
        // What's new, About, Storage, Open Now playing when a song starts and Sign out; and Cover size (issue #1687) and
        // Scrobbling (issue #1695: "I want the tv app still to scrobble").
        val rows = Regex("""TvSettingRow\("([^"]+)"|TvSwitchRow\("([^"]+)"|TvPageRow\(SettingsTiles\.(\w+)""").findAll(hub)
            .map { m -> m.groupValues.drop(1).first { it.isNotEmpty() } }.toList()
        assertEquals(
            listOf("Show music from", "Add a server or user", "SERVER", "SERVICES", "Siansa Beats", "Library sync", "PLAYBACK", "SCROBBLING", "Cover size", "HELP", "What's new", "ABOUT",
                "STORAGE", "Open Now playing when a song starts", "Sign out"),
            rows,
        )
        assertTrue(hub.contains("SettingsTiles.HOME.title") && hub.contains("TvRoutes.ARRANGE"))
        for (gone in listOf("MIXES", "DISCOVERY", "THEME")) assertFalse("TV Settings still has $gone", hub.contains(gone))
        // No row of its own for passthrough (Playback's line still names it: Gitar's review of #1691).
        assertFalse("TV Settings still has a passthrough row", hub.contains("TvSettingRow(\"Audio passthrough\""))
    }

    @Test fun passthroughIsOnPlaybackOnTheTvOnly() {
        val playback = source(File(app, "CrossfadeScreen.kt")).substringAfter("fun CrossfadeScreen(").substringBefore("internal const val BAD_BLEND_HINT")
        val group = playback.substringAfter("if (tv) {\n                SettingsGroup(\"Audio passthrough\"").substringBefore("SettingsGroup(\"Fades\")")
        assertTrue(group.contains("nav.navigate(TV_PASSTHROUGH)"))
        assertTrue("Dolby songs louder stays with passthrough", group.contains("DolbyLouderRow("))
        assertEquals("tv/passthrough", TvRoutes.PASSTHROUGH)
    }

    @Test fun siansaBeatsRowSaysWhereItIs() {
        // Issue #1695: Siansa Beats from a QR code, with its switches, from Settings itself.
        assertEquals("Not set up: add this TV with a code for your phone", tvBeatsLine(setUp = false, hasKey = false))
        assertEquals("Added · what it does on this TV", tvBeatsLine(setUp = true, hasKey = true))
        assertTrue(tvBeatsLine(setUp = true, hasKey = false).startsWith("Set up · add this TV"))
        assertTrue(hub.contains("nav.navigate(TvRoutes.BEATS_PAIR)"))
    }

    @Test fun theTvsSiansaBeatsPageHasASwitchForEachThingItDoes() {
        val page = source(File(tv, "TvBeatsPair.kt"))
        assertTrue(page.contains("app.siansa.ui.beatsSwitchesOnTv(graph, settings)"))
        assertTrue(page.contains("TvSwitchRow(use.label"))
    }

    @Test fun siansaBeatsIsACardOfItsOwn() {
        // Issue #1699: its own group, not among Services, whose line no longer names it.
        assertTrue(hub.contains("Group(\"Siansa Beats\")"))
        assertFalse(hub.substringAfter("SettingsTiles.SERVICES,").substringBefore("\n").contains("Siansa Beats"))
        val page = source(File(tv, "TvBeatsPair.kt"))
        assertTrue("The address is changed on the TV's page", page.contains("tvBeatsAddress"))
        // A new address shows a new code, not "added" for the old one (Gitar's review of #1700).
        assertTrue(page.contains("onSaved = { changing = false; added = null; round++ }"))
        assertFalse(page.contains("under Settings › Services, and"))
    }
}
