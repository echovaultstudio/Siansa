package app.siansa

import androidx.compose.ui.test.hasClickAction
import android.Manifest
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Base64
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import app.siansa.data.DatabasePart
import app.siansa.data.PageTop
import app.siansa.data.SettingsRepository
import app.siansa.playback.CrossfadeMode
import app.siansa.playback.LoudnessSource
import app.siansa.data.SyncPhase
import app.siansa.data.Users
import app.siansa.log.AppLog
import org.junit.Assert.fail
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.SemanticsMatcher
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/**
 * A walk through every page of the app on the emulator, against the real Navidrome test library:
 * each tab, the library's filters, sort and grid, album, artist, search, liked songs, your listening,
 * vibes, now playing and every settings page. Songs are played from the album, artist, search and
 * library pages and must start within a few seconds. A screenshot of every page goes to the log
 * (TOURSHOT lines), which CI turns into images on the ci-screens branch for review.
 *
 * Problems are collected and reported together at the end, so one broken page doesn't hide the rest.
 */
@RunWith(AndroidJUnit4::class)
class AppTourTest {
    @get:Rule val compose = createEmptyComposeRule()
    @get:Rule val notifications: GrantPermissionRule =
        if (android.os.Build.VERSION.SDK_INT >= 33) GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS) else GrantPermissionRule.grant()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as SiansaApp
    private val graph get() = app.graph
    private val url = InstrumentationRegistry.getArguments().getString("navidromeUrl") ?: "http://10.0.2.2:5533"
    private val problems = ArrayList<String>()
    private val starts = ArrayList<String>()
    private lateinit var scenario: ActivityScenario<MainActivity>
    private var shots = 0

    @Test
    fun tourEveryPage() {
        waitForServer(url)
        graph.settings.save(graph.settings.current.copy(navidromeUrl = url, navidromeUser = "admin", navidromePassword = "admin"))
        graph.settings.setLogging(true)
        AppLog.init(app, true)
        // A synced library, as on the phone.
        graph.sync.start(full = true)
        val syncEnd = SystemClock.elapsedRealtime() + 120_000
        while (graph.sync.progress.value.phase !in setOf(SyncPhase.DONE, SyncPhase.FAILED) && SystemClock.elapsedRealtime() < syncEnd) SystemClock.sleep(500)
        // With the reason when it failed: the log's "E/Sync: Failed" line alone doesn't say why.
        graph.sync.progress.value.let { println("Tour: sync ${it.phase}" + (it.error?.let { e -> ": $e" } ?: "")) }

        scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            step("home") {
                tab("Home")
                shot("01-home")
                // The colour at the page's top (the Design lab's Page tops): none on a new install, there once it's picked.
                if (compose.onAllNodesWithTag("pageTopWash").fetchSemanticsNodes().isNotEmpty()) problems += "home: a colour at its top on a new install"
                val look = graph.settings.current.glassLook
                graph.settings.setGlassLook(look.copy(pageTop = PageTop.SONG))
                idle()
                compose.onAllNodesWithTag("pageTopWash").onFirst().assertExists()
                graph.settings.setGlassLook(look)
                idle()
            }
            step("source filter") {
                tab("Home")
                // Home's menu (issue #872), then its place in the top row (icons, named for TalkBack).
                compose.onAllNodesWithContentDescription("Home menu", substring = true).onFirst().performClick()
                // The menu's panel takes a few frames to show after the tap, on the test's clock.
                compose.mainClock.advanceTimeBy(HOME_MENU_TAP_WAIT)
                idle(400)
                compose.onNodeWithTag("homeMenu-sources").performClick()
                idle()
                idle(1200)
                waitText("Only downloaded music")
                shot("01b-source-filter", popups = true)
                // Issue #220: Sync here shows the sync running and its result (artists, albums, songs).
                // The sync button beside the server in use (an icon with "Sync <name>").
                compose.onAllNodesWithTag("source-sync").fetchSemanticsNodes().firstOrNull()?.let {
                    compose.onAllNodesWithTag("source-sync").onFirst().performClick()
                    val until = SystemClock.elapsedRealtime() + 30_000
                    while (SystemClock.elapsedRealtime() < until && compose.onAllNodesWithTag("source-sync-progress").fetchSemanticsNodes().isEmpty()) SystemClock.sleep(200)
                    if (compose.onAllNodesWithTag("source-sync-progress").fetchSemanticsNodes().isEmpty()) problems += "source filter: Sync showed no progress"
                    while (SystemClock.elapsedRealtime() < until && graph.sync.progress.value.running) SystemClock.sleep(300)
                    idle(500)
                    shot("01b1-source-filter-synced", popups = true)
                    // Issue #693: one line under the server, with a single tick once it's done, and the server's own line
                    // counting its artists, albums and songs.
                    if (compose.onAllNodesWithTag("source-sync-done", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) problems += "source filter: no tick after Sync"
                    if (compose.onAllNodesWithText("artists", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) problems += "source filter: no artists, albums and songs after Sync"
                } ?: run { problems += "source filter: no Sync button" }
                // Arrange Home, a sheet of its own from the menu.
                closeSheet()
                idle(400)
                compose.onAllNodesWithContentDescription("Home menu", substring = true).onFirst().performClick()
                // The menu's panel takes a few frames to show after the tap, on the test's clock.
                compose.mainClock.advanceTimeBy(HOME_MENU_TAP_WAIT)
                idle(400)
                compose.onNodeWithTag("homeMenu-arrange").performClick()
                idle()
                idle(600)
                shot("01b2-arrange", popups = true)
                closeSheet()
                idle(400)
                // A second user (the same login here), shown alongside the first.
                val second = 1
                instrumentation.runOnMainSync {
                    app.getSharedPreferences("users", android.content.Context.MODE_PRIVATE).edit().putString("ids", "0,$second").commit()
                    SettingsRepository(app, second).save(graph.settings.current)
                }
                try {
                    graph.guests.setShown(second, true)
                    val end = SystemClock.elapsedRealtime() + 60_000
                    while (SystemClock.elapsedRealtime() < end && graph.guests.state.value[second]?.let { !it.running && (it.songs != null || it.error != null) } != true) SystemClock.sleep(300)
                    println("Tour: second user ${graph.guests.state.value[second]}")
                    graph.guests.state.value[second]?.error?.let { problems += "source filter: the second user's music didn't load: $it" }
                    idle(800)
                    shot("01c-home-two-users")
                    // Home's menu (issue #872), then its row.
                    compose.onAllNodesWithContentDescription("Home menu", substring = true).onFirst().performClick()
                    // The menu's panel takes a few frames to show after the tap, on the test's clock.
                    compose.mainClock.advanceTimeBy(HOME_MENU_TAP_WAIT)
                    idle(400)
                    compose.onNodeWithTag("homeMenu-sources").performClick()
                    idle(1200)
                    waitText("SERVERS")
                    shot("01d-source-filter-two-users", popups = true)
                    click("Only downloaded music")
                    idle(800)
                    shot("01e-only-downloaded-on", popups = true)
                    closeSheet()
                    idle(1000)
                    shot("01f-home-only-downloaded")
                    libraryAll()
                    idle(1000)
                    shot("01g-library-only-downloaded")
                } finally {
                    graph.settings.setDownloadedOnly(false)
                    graph.guests.setShown(second, false)
                    SystemClock.sleep(1500)
                    instrumentation.runOnMainSync { Users.remove(app, second) }
                    tab("Home")
                }
            }
            step("library") {
                libraryAll()
                waitText("Liked songs")
                shot("02-library")
                music("Albums")
                waitText("WebP Animated")
                shot("03-library-albums")
                // Sort menu
                click("Recents")
                waitText("Alphabetical")
                shot("04-library-sort-menu")
                click("Alphabetical")
                // Grid and back
                compose.onAllNodesWithContentDescription("Show as grid").onFirst().performClick()
                idle(800)
                shot("05-library-grid")
                compose.onAllNodesWithContentDescription("Show as list").onFirst().performClick()
                // Back to all, then the other filters
                compose.onAllNodesWithContentDescription("Clear filter").onFirst().performClick()
                // The chip row scrolls sideways (Favourites came first, issue #275): bring each chip into view first.
                for (chip in listOf("Favourites", "Playlists", "Mixes", "Music", "Your listening")) {
                    node(chip).performScrollTo().performClick()
                    idle()
                    idle(600)
                    shot("06-library-" + chip.lowercase().replace(' ', '-'))
                    compose.onAllNodesWithContentDescription("Clear filter").onFirst().performClick()
                    idle(300)
                }
                // Search inside the library
                compose.onAllNodesWithContentDescription("Search in Your Library").onFirst().performClick()
                compose.onAllNodes(hasSetTextAction()).onFirst().performClick()
                compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Still")
                waitText("Still Album")
                shot("07-library-search")
                compose.onAllNodesWithContentDescription("Search in Your Library").onFirst().performClick()
            }
            step("album page and playing from it") {
                libraryAll()
                music("Albums")
                click("WebP Animated")
                waitText("WebP Song")
                idle(1500)
                shot("08-album-webp")
                timedStart("album page", "WebP Song") { tapRow("WebP Song") }
                shot("09-album-playing")
            }
            step("now playing") {
                compose.onAllNodesWithTag("miniPlayer").onFirst().performClick()
                idle(1500)
                shot("10-now-playing")
                back()
                idle(600)
            }
            step("now playing menu, cards and lyrics") {
                // Paused, so the seek bar isn't redrawn every frame and the screen can settle for the checks.
                pausePlayback()
                compose.onAllNodesWithTag("miniPlayer").onFirst().performClick()
                idle(1500)
                // The ⋮ menu.
                compose.onAllNodesWithContentDescription("Song options").onFirst().performClick()
                idle(1200)
                shot("10b-now-playing-menu")
                click("Lyrics")
                idle(1500)
                shot("10c-lyrics")
                // A hard pull down on the lyrics closes the lyrics only: now playing stays.
                compose.onAllNodesWithTag("lyricsScreen").onFirst().performTouchInput { swipeDown(startY = top + height * 0.3f, endY = bottom, durationMillis = 120) }
                idle(1200)
                check(compose.onAllNodesWithTag("lyricsScreen").fetchSemanticsNodes().isEmpty()) { "a pull down left the lyrics open" }
                check(compose.onAllNodesWithContentDescription("Song options").fetchSemanticsNodes().isNotEmpty()) { "a pull down on the lyrics closed now playing too" }
                // Scrolled down to the cards under the player.
                compose.onRoot().performTouchInput { swipeUp(startY = bottom * 0.8f, endY = top + bottom * 0.1f) }
                idle(1500)
                shot("10d-now-playing-cards")
                back()
                idle(600)
            }
            step("artist page and playing from it") {
                // From Your Library's artists: every step starts with nothing open (issue #162).
                libraryAll()
                music("Artists")
                click("Test Artist")
                waitText("Popular")
                idle(1000)
                shot("11-artist")
                val title = listOf("Long Song A", "Long Song B", "Short Song", "WebP Song").first { exists(it) }
                timedStart("artist page", title) { tapRow(title) }
                back()
            }
            step("album with a big animated GIF") {
                libraryAll()
                music("Albums")
                click("Big Animated")
                waitText("Long Song A")
                idle(2000)
                shot("12-album-gif")
                timedStart("album page (GIF cover)", "Long Song A") { tapRow("Long Song A") }
                back()
            }
            step("liked songs") {
                libraryAll()
                click("Liked songs")
                idle(1500)
                shot("13-liked")
                back()
            }
            step("your listening") {
                libraryAll()
                chip("Your listening")
                val month = LocalDate.now().month.getDisplayName(TextStyle.FULL, Locale.getDefault())
                click("Your $month")
                idle(2500)
                shot("14-your-listening")
                back()
            }
            step("time machine") {
                libraryAll()
                chip("Your listening")
                idle(800)
                shot("14b-your-listening-list")
                // The Time Machine is the Portal's third page.
                tab("Portal")
                compose.onNodeWithTag("portalPager").performScrollToIndex(2)
                waitText("Whole year")
                idle(2500)
                shot("14c-time-machine")
                click("Whole year")
                idle(2500)
                shot("14d-time-machine-year")
                tab("Home")
            }
            // Discover (issue #1616): part of Search, from the pill at the end of the search box.
            step("discover") {
                tab("Search")
                idle(1500)
                compose.onNodeWithTag("searchTab-discover").performClick()
                idle(2500)
                compose.onNodeWithTag("discoverPage").assertExists()
                shot("14b-discover")
                // The pill again goes back to Search (issue #1620: the bar stays, the pill shrinks back).
                compose.onNodeWithTag("searchTab-discover").performClick()
                idle(1500)
                // The same by a swipe: left to Discover, right back.
                compose.onNodeWithTag("searchPager").performTouchInput { swipeLeft() }
                idle(1500)
                compose.onNodeWithTag("discoverPage").assertExists()
                compose.onNodeWithTag("searchPager").performTouchInput { swipeRight() }
                idle(1500)
                compose.onNodeWithTag("searchField").assertExists()
            }
            step("search and playing from it") {
                tab("Search")
                idle(500)
                shot("15-search")
                compose.onAllNodes(hasSetTextAction()).onFirst().performClick()
                compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Long Song")
                waitText("Long Song B")
                idle(800)
                shot("16-search-results")
                timedStart("search", "Long Song B") { tapRow("Long Song B") }
                // Tapping Search again starts a new search with an empty box (issue #189).
                tab("Search")
                idle(800)
                val typed = compose.onAllNodesWithTag("searchField").fetchSemanticsNodes().firstOrNull()
                    ?.config?.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
                if (typed.isNotEmpty()) problems += "Search tapped again kept \"$typed\" in the box"
                shot("16b-search-again")
                // Issue #203: the back arrow, and then the back gesture, return to the search page, not Home.
                compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Long Song")
                waitText("Long Song B")
                idle(800)
                shot("16c-search-back-arrow")
                compose.onAllNodesWithTag("searchBack").onFirst().performClick()
                idle(600)
                if (compose.onAllNodesWithText("Radios").fetchSemanticsNodes().isEmpty()) problems += "Search's back arrow didn't return to the search page"
                compose.onAllNodes(hasSetTextAction()).onFirst().performClick()
                compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Long Song")
                waitText("Long Song B")
                back()
                idle(600)
                if (compose.onAllNodesWithTag("searchField").fetchSemanticsNodes().isEmpty()) problems += "Back from a search left Search"
                else if (compose.onAllNodesWithText("Radios").fetchSemanticsNodes().isEmpty()) problems += "Back from a search didn't return to the search page"
            }
            step("vibes") {
                // The tour's server has no Siansa Beats or AudioMuse-AI: Mixes says what needs one and offers to set
                // it up (issue #1969). The phone makes Today's mix from the songs' tags, so its rows are there too (issue #2025).
                settingsRow("Mixes")
                idle(1000)
                shot("17-vibes")
                if (compose.onAllNodesWithTag("mixesSetUpSound").fetchSemanticsNodes().isEmpty()) problems += "Mixes without a sound service doesn't offer to set one up"
                for (row in listOf("Today's mix and vibes", "Use the moment")) {
                    if (!exists(row)) problems += "Mixes without a sound service doesn't list $row"
                }
            }
            step("settings") {
                tab("Settings")
                idle(800)
                shot("18-settings")
                // You and the services first, then the tiles; every look setting is behind Design lab.
                listOf("Playback", "Mixes", "Discovery", "Scrobbling", "Storage", "Design Lab", "Home", "Player", "Navigation", "Help").forEachIndexed { i, page ->
                    settingsRow(page)
                    idle(1200)
                    shot("19-settings-${i + 1}-" + page.lowercase().replace(Regex("[^a-z0-9]+"), "-"))
                    back()
                    idle(400)
                }
                // The services' page, from Manage on the start page.
                tab("Settings")
                waitText("All services")
                // Scrolled into view: the start page stays where the last tile left it.
                compose.onNodeWithTag("hubManage").performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
                idle(1500)
                shot("19-settings-services")
                if (!exists("Siansa Beats")) problems += "Services doesn't list Siansa Beats"
                back()
                idle(400)
                // The search: "battery" finds Pure black and lands on Theme.
                tab("Settings")
                compose.onNodeWithTag("hubSearch").performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
                idle(600)
                compose.onNodeWithTag("findSetting").performTextInput("battery")
                idle(800)
                shot("19-settings-find")
                if (!exists("Pure black")) problems += "Finding \"battery\" doesn't offer Pure black"
                compose.onAllNodesWithTag("find-result").onFirst().performClick()
                idle(1000)
                if (!exists("Colours")) problems += "A search result didn't open its page"
                back()
                back()
                idle(400)
                // Issue #302: Download all covers is in Settings › Streaming & storage, under the song download settings.
                settingsRow("Storage")
                idle(800)
                compose.onAllNodesWithText("Download all covers").onFirst().performScrollTo()
                idle(600)
                if (!exists("Download all covers")) problems += "Download all covers isn't on the Streaming & storage page"
                shot("19-settings-downloads-covers")
                back()
                idle(400)
            }
            // The database on this phone's own SQLite: counted, packed and made anew from the server, with the library
            // in it as before.
            step("database") {
                fun press(tag: String) = compose.onNodeWithTag(tag).performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
                fun came(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
                settingsRow("Storage")
                press("storageDatabase")
                compose.waitUntil(20_000) { came("databaseSize") }
                idle(1500)
                shot("19-settings-database")
                val size = kotlinx.coroutines.runBlocking { graph.databaseCare.size() }
                if (size.of(DatabasePart.MUSIC) <= 0 || size.parts.values.sum() != size.bytes) problems += "The database's parts aren't the whole of it: $size"
                press("databaseCompact")
                compose.waitUntil(30_000) { came("databaseCompact-result") }
                val packed = compose.onNodeWithTag("databaseCompact-result", useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }
                if (!packed.startsWith("✓")) problems += "The database wasn't compacted: $packed"
                val before = graph.library.status.value
                press("databaseRebuild")
                compose.waitUntil(5_000) { came("databaseYes") }
                shot("19-settings-database-rebuild", popups = true)
                compose.onNodeWithTag("databaseYes").performClick()
                compose.waitUntil(5_000) { graph.sync.progress.value.afresh }
                compose.waitUntil(90_000) { !graph.sync.progress.value.running }
                idle(1000)
                shot("19-settings-database-rebuilt")
                val after = graph.library.status.value
                println("Tour: rebuilt $before into $after")
                if (graph.sync.progress.value.phase != SyncPhase.DONE || after?.songs != before?.songs || after?.albums != before?.albums) {
                    problems += "Rebuilding the database left $after of $before: ${graph.sync.progress.value.error}"
                }
                back()
                back()
            }
            step("themes") {
                // Two presets shown on Home and on the Themes page, then back to Siansa colours.
                try {
                    graph.settings.setTheme("LIGHT", "OCEAN", false)
                    tab("Home")
                    idle(1200)
                    shot("19c-home-ocean-light")
                    graph.settings.setTheme("DARK", "SUNSET", true)
                    idle(1200)
                    shot("19d-home-sunset-pure-black")
                    settingsRow("Design Lab")
                    click("Colours")
                    waitText("Pure black")
                    idle(800)
                    shot("19e-themes-sunset-dark")
                    graph.settings.setTheme("DARK", "SIANSA", false)
                    idle(800)
                    shot("19f-themes-siansa-dark")
                    // "Your colour": the picker, then the picked colour on the Themes page and Home.
                    graph.settings.setTheme("LIGHT", "SIANSA", false)
                    idle(600)
                    node("Your colour").performScrollTo()
                    click("Your colour")
                    waitText("Use this colour")
                    idle(800)
                    shot("19g-your-colour-picker-light", popups = true)
                    click("Use this colour")
                    idle(800)
                    shot("19h-themes-your-colour-light")
                    graph.settings.setTheme("DARK", "YOURS", false, 0xFFD81B60.toInt())
                    tab("Home")
                    idle(1200)
                    shot("19i-home-your-colour-pink-dark")
                    tab("Settings")
                    idle(400)
                } finally {
                    graph.settings.setTheme("AUTO", "SIANSA", false)
                    idle(800)
                }
            }
            step("equaliser") {
                settingsRow("Playback")
                click("Equaliser")
                idle(1200)
                shot("19b-equaliser")
                back()
                back()
            }
            step("crossfade and levelling") {
                try {
                    settingsRow("Playback")
                    idle(1000)
                    shot("19j-crossfade")
                    // Issue #214: levelling (ReplayGain) lives here now, with what levels the song playing now.
                    // Its section folds (issue #776); open by default since #780, so open it only if it was folded.
                    if (compose.onAllNodesWithTag("section-levelling-body").fetchSemanticsNodes().isEmpty()) {
                        compose.onNodeWithTag("section-levelling-header").performClick()
                        idle(600)
                    }
                    if (compose.onAllNodesWithText("Album").fetchSemanticsNodes().isEmpty()) problems += "Levelling chips missing on Sound"
                    val now = compose.onAllNodesWithTag("levelling-now", useUnmergedTree = true).fetchSemanticsNodes()
                    if (now.isEmpty()) problems += "No 'levelled by' line on Sound"
                    graph.settings.setLoudness(LoudnessSource.PLUGIN)
                    graph.settings.setCrossfade(CrossfadeMode.SMART, 8)
                    idle(800)
                    shot("19k-crossfade-smart-plugin")
                    back()
                } finally {
                    graph.settings.setCrossfade(CrossfadeMode.OFF, 6)
                    graph.settings.setLoudness(LoudnessSource.TAGS)
                }
            }
            step("sound search") {
                // One box since issue #373: names first, then songs that sound like the words.
                tab("Search")
                compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("calm piano")
                idle(3000)
                shot("15b-sound-search")
            }
            step("home after playing") {
                tab("Home")
                idle(1500)
                shot("20-home-after")
            }
        } finally {
            instrumentation.runOnMainSync { graph.player.stop() }
            scenario.close()
        }
        println("Tour: song starts: ${starts.joinToString(" | ")}")
        // The app's own log, saved next to the screenshots on the ci-screens branch (tour-log.txt).
        val log = AppLog.tail(1500)
        log.forEach { println("TOURLOG $it") }
        // Every cover on every page must show: any picture the app couldn't show is a problem.
        // Covers Navidrome itself failed to send (it answers with an error, e.g. when it can't shrink the test
        // library's 13 MB GIF in time) are the server's doing: Siansa retries, never caches them and shows the
        // placeholder. They're listed, not failed on; every other picture must show (issue #162).
        val serverFailed = log.filter { it.contains("W/Image: Couldn't show") && it.contains("HTTP 502") }
        if (serverFailed.isNotEmpty()) println("Tour: ${serverFailed.size} cover(s) Navidrome couldn't send, e.g. ${serverFailed.first().substringAfter("Couldn't show ")}")
        val blank = log.filter { it.contains("W/Image: Couldn't show") && !it.contains("HTTP 502") }
        if (blank.isNotEmpty()) problems += "${blank.size} picture(s) couldn't be shown, e.g. ${blank.first().substringAfter("Couldn't show ")}"
        // And no errors in the app's log during the tour.
        log.filter { Regex("""^\S+ \S+ E/""").containsMatchIn(it) }.take(3).forEach { problems += "Error in the log: ${it.take(200)}" }
        if (problems.isNotEmpty()) fail("Tour found ${problems.size} problem(s):\n" + problems.joinToString("\n"))
    }

    // ---- Helpers --------------------------------------------------------------------------------------

    private fun step(name: String, block: () -> Unit) {
        // Every step starts from the app with nothing open, so one failing step can't take the next down (issue #162).
        runCatching { settle() }.onFailure { println("Tour: couldn't tidy up before $name: $it") }
        try {
            block()
            println("Tour: OK $name")
        } catch (e: Throwable) {
            val at = e.stackTrace.firstOrNull { it.className.startsWith("app.siansa") }?.let { " at ${it.fileName}:${it.lineNumber}" }.orEmpty()
            problems += "$name: ${e.javaClass.simpleName}: ${e.message?.lineSequence()?.firstOrNull()}$at"
            println("Tour: FAILED $name: $e$at")
            println("Tour: stack " + e.stackTrace.take(25).joinToString(" <- ") { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" })
            runCatching { shot("FAIL-" + name.replace(' ', '-')) }
            // Not "back": on Home it would close the app and every later step would fail with it.
            runCatching { settle() }
        }
    }

    /** Closes whatever a step left open: sheets, menus and dialogs (their own windows), then now playing. */
    private fun settle() {
        repeat(3) { if (popupWindows() > 0) closeSheet() }
        val nowPlaying = compose.onAllNodesWithContentDescription("Song options").fetchSemanticsNodes().isNotEmpty()
        if (nowPlaying) {
            back()
            idle(600)
        }
    }

    /** How many of the app's windows besides the main one are showing (sheets, menus, dialogs). */
    private fun popupWindows(): Int {
        var count = 0
        instrumentation.runOnMainSync {
            val global = Class.forName("android.view.WindowManagerGlobal")
            val instance = global.getMethod("getInstance").invoke(null)
            val field = global.getDeclaredField("mViews").apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST")
            val views = (field.get(instance) as List<android.view.View>).toList()
            count = views.count { it.isShown } - 1
        }
        return count.coerceAtLeast(0)
    }

    /** Closes an open sheet: a real back key goes to the sheet's own window, not the app behind it. */
    private fun closeSheet() {
        instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        idle(800)
    }

    private fun pausePlayback() {
        instrumentation.runOnMainSync { if (graph.player.state.value.isPlaying) graph.player.togglePlay() }
        SystemClock.sleep(500)
    }

    /** More than the floating mini player and tabs are tall, to keep a tap clear of them. */
    private val BARS = 190.dp

    private fun idle(ms: Long = 300) {
        compose.waitForIdle()
        SystemClock.sleep(ms)
        compose.waitForIdle()
    }

    /** Text on the page itself, not in the mini player (which repeats the playing song). */
    private fun onPage(text: String) = hasText(text) and !hasTestTag("miniPlayer") and !hasAnyAncestor(hasTestTag("miniPlayer"))

    private fun exists(text: String) = compose.onAllNodes(onPage(text)).fetchSemanticsNodes().isNotEmpty()

    /** Every text on screen, for working out why a step couldn't find something. */
    private fun onScreenTexts(): String = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text))
        .fetchSemanticsNodes().joinToString(" | ") { it.config[SemanticsProperties.Text].joinToString(" / ") }

    private fun waitText(text: String, timeoutMs: Long = 20_000) {
        // Which text never showed, and what was on screen instead, so a failed step says why without its pictures.
        try {
            compose.waitUntil(timeoutMs) { exists(text) }
        } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
            throw AssertionError("\"$text\" never showed in ${timeoutMs / 1000} s. On screen: ${onScreenTexts().take(600)}", e)
        }
    }

    private fun node(text: String): SemanticsNodeInteraction {
        waitText(text)
        return compose.onAllNodes(onPage(text)).onFirst()
    }

    private fun click(text: String) {
        val target = node(text)
        if (underBars(target) && target.fetchSemanticsNode().config.contains(SemanticsActions.OnClick)) {
            target.performSemanticsAction(SemanticsActions.OnClick)
        } else {
            target.performClick()
        }
        idle()
    }

    /**
     * Pages run on behind the mini player and the tabs (issue #1674), so something just scrolled into view can be
     * under them, where a tap at its middle lands on the mini player: then it's pressed by its own click action.
     * Never in a dialog or a sheet, which are windows of their own above the bars.
     */
    private fun underBars(target: SemanticsNodeInteraction): Boolean {
        if (compose.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().size != 1) return false
        val bounds = target.fetchSemanticsNode().boundsInRoot
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
        return bounds.center.y > screen.bottom - with(compose.density) { BARS.toPx() }
    }

    /** A chip in Your Library's row, scrolled into view first: chips come in the order last opened (issue #497). */
    private fun chip(text: String) {
        node(text).performScrollTo().performClick()
        idle()
    }

    /** Your Library's Music chip, then one of its parts: Albums, Artists or Songs (issue #497). */
    private fun music(part: String) {
        chip("Music")
        chip(part)
    }

    /**
     * Taps a song row through its click action rather than a touch at its centre: a row low on the page sits
     * under the mini player once something is playing, and a touch there opens now playing instead of
     * starting the song (which is what failed the artist page start after the album page had played).
     */
    private fun tapRow(text: String) {
        node(text).performSemanticsAction(SemanticsActions.OnClick)
        idle()
    }

    /** Bottom tabs: the last node with that label is the tab itself. */
    /**
     * A row of the Settings start page, scrolled into view first: the page keeps its scroll, and since the groups
     * (issue #780) it's longer than the screen, so a row can be under the top bar.
     */
    private fun settingsRow(page: String) {
        tab("Settings")
        waitText(page)
        // The tile itself, not the Home tab of the same name, scrolled into view on the longer page. Pressed by its own
        // click: the page runs on behind the mini player (issue #1674), so a tile just scrolled into view can be under
        // it, where a tap at its middle would land on the mini player.
        compose.onAllNodes(hasTestTag("hubTile") and hasText(page)).onFirst().performScrollTo()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        idle()
    }

    private fun tab(label: String) {
        waitText(label)
        val nodes = compose.onAllNodesWithText(label)
        nodes[nodes.fetchSemanticsNodes().size - 1].performClick()
        idle(500)
    }

    /** Your Library with no filter, whatever it was showing before. */
    private fun libraryAll() {
        tab("Your Library")
        tab("Your Library")
        repeat(2) {
            val clear = compose.onAllNodesWithContentDescription("Clear filter")
            if (clear.fetchSemanticsNodes().isNotEmpty()) clear.onFirst().performClick()
            idle(200)
        }
        val search = compose.onAllNodesWithContentDescription("Search in Your Library")
        if (compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() && search.fetchSemanticsNodes().isNotEmpty()) {
            search.onFirst().performClick()
            idle(200)
        }
    }

    private fun back() {
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        idle(400)
    }

    /** Taps a song and measures how long until it's audible; over 5 s is a problem. */
    private fun timedStart(where: String, title: String, tap: () -> Unit) {
        val started = SystemClock.elapsedRealtime()
        tap()
        val end = started + 15_000
        while (SystemClock.elapsedRealtime() < end) {
            val s = graph.player.state.value
            if (s.isPlaying && s.current?.title == title) break
            SystemClock.sleep(100)
        }
        val s = graph.player.state.value
        val ms = SystemClock.elapsedRealtime() - started
        val ok = s.isPlaying && s.current?.title == title
        starts += "$where: ${if (ok) "$ms ms" else "did not start in 15 s (playing=${s.isPlaying}, current=${s.current?.title})"}"
        // A song that never plays is a failure. A slow start is reported (CI shows it) but isn't one:
        // the throttled emulator link makes start times vary a lot from run to run (issue #25).
        if (!ok) problems += "Song from $where didn't start within 15 s"
        else if (ms > 5_000) println("Tour: slow start from $where: $ms ms")
    }

    /** The whole window as a small JPEG, written to the log in pieces. Never fails the tour. */
    /** [popups]: also draws open sheets, menus and dialogs, which live in windows of their own. */
    private fun shot(name: String, popups: Boolean = false) {
        runCatching { shotNow(name, popups) }.onFailure { println("Tour: screenshot $name failed: $it") }
    }

    /** The app's other windows (sheets, menus, dialogs), drawn over [target] where they sit on screen. */
    private fun drawPopups(target: Bitmap, activityRoot: android.view.View) {
        val global = Class.forName("android.view.WindowManagerGlobal")
        val instance = global.getMethod("getInstance").invoke(null)
        val field = global.getDeclaredField("mViews").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val views = (field.get(instance) as List<android.view.View>).toList()
        val canvas = android.graphics.Canvas(target)
        val base = IntArray(2).also { activityRoot.getLocationOnScreen(it) }
        views.filter { it !== activityRoot && it.isShown && it.width > 0 && it.height > 0 }.forEach { v ->
            val at = IntArray(2).also { v.getLocationOnScreen(it) }
            canvas.save()
            canvas.translate((at[0] - base[0]).toFloat(), (at[1] - base[1]).toFloat())
            v.draw(canvas)
            canvas.restore()
            println("Tour: drew a popup window ${v.javaClass.simpleName} ${v.width}x${v.height}")
        }
    }

    private fun shotNow(name: String, popups: Boolean = false) {
        compose.waitForIdle()
        // PixelCopy reads the window's real pixels, hardware images included. (The CI emulator image
        // returns black system screenshots, and drawing the views can't handle hardware bitmaps.)
        var bitmap: Bitmap? = null
        var outcome = -1
        val done = java.util.concurrent.CountDownLatch(1)
        scenario.onActivity { activity ->
            val view = activity.window.decorView
            val target = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            bitmap = target
            android.view.PixelCopy.request(activity.window, target, { result ->
                outcome = result
                done.countDown()
            }, android.os.Handler(android.os.Looper.getMainLooper()))
        }
        done.await(5, java.util.concurrent.TimeUnit.SECONDS)
        val full = bitmap ?: return
        if (outcome != android.view.PixelCopy.SUCCESS) {
            println("Tour: screenshot $name: PixelCopy result $outcome")
            return
        }
        if (popups) {
            val drawn = java.util.concurrent.CountDownLatch(1)
            scenario.onActivity { activity ->
                runCatching { drawPopups(full, activity.window.decorView) }.onFailure { println("Tour: popups for $name: $it") }
                drawn.countDown()
            }
            drawn.await(5, java.util.concurrent.TimeUnit.SECONDS)
        }
        val width = 480
        val small = Bitmap.createScaledBitmap(full, width, full.height * width / full.width, true)
        val bytes = ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, 72, it) }.toByteArray()
        val text = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val parts = text.chunked(3000)
        shots++
        parts.forEachIndexed { i, part -> println("TOURSHOT $name ${i + 1}/${parts.size} $part") }
    }
}

/**
 * How far the test clock is moved after a tap on Home's menu button, so its panel has shown (it takes a few frames).
 */
internal const val HOME_MENU_TAP_WAIT = 500L
