package app.siansa

import android.Manifest
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Base64
import android.view.MotionEvent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.AnnotatedString
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import app.siansa.data.AiProvider
import app.siansa.data.NavBarStyle
import app.siansa.data.PlayEvent
import app.siansa.data.SavedVibe
import app.siansa.data.Song
import app.siansa.data.SyncPhase
import app.siansa.mix.MixGenerator
import app.siansa.mix.NewRelease
import app.siansa.mix.SuggestedArtist
import app.siansa.net.BeatsDiscovery
import app.siansa.net.BeatsListens
import app.siansa.net.DeezerAlbum
import app.siansa.net.DiscoverMissing
import app.siansa.net.DiscoverSeed
import app.siansa.pairing.Pairing
import app.siansa.pairing.PhonePairing
import app.siansa.ui.padAt
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The README's and website's screenshots (issue #741): the app against the made-up showcase library and the
 * AudioMuse and AI stand-ins (scripts/showcase-server.sh), each page drawn full size into the log in pieces
 * (SHOWCASE lines), which .github/workflows/showcase.yml turns into pictures.
 *
 * Only runs when asked (the instrumentation argument showcase=true): the other emulator runs skip it.
 */
@RunWith(AndroidJUnit4::class)
class ShowcaseTest {
    @get:Rule val compose = createEmptyComposeRule()
    @get:Rule val notifications: GrantPermissionRule =
        if (android.os.Build.VERSION.SDK_INT >= 33) GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS) else GrantPermissionRule.grant()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val args = InstrumentationRegistry.getArguments()
    private val app get() = instrumentation.targetContext.applicationContext as SiansaApp
    private val graph get() = app.graph
    private val problems = ArrayList<String>()

    /** The theme colours Home is shown in, in order (ThemeColours' names): the picture that fades through them. */
    private val themeColourNames = listOf("SIANSA", "OCEAN", "FOREST", "ROSE", "SUNSET")
    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before
    fun onlyWhenAsked() {
        assumeTrue("Showcase screenshots only run when asked (showcase=true)", args.getString("showcase") == "true")
    }

    @Test
    fun showcase() {
        val server = args.getString("navidromeUrl") ?: "http://10.0.2.2:4533"
        val services = args.getString("servicesUrl") ?: "http://10.0.2.2:8000"
        val books = args.getString("booksUrl") ?: "http://10.0.2.2:13378"
        // Siansa Beats (the real service with a stand-in for its beat model, scripts/showcase/beats_service.py): DJ
        // mixes need it.
        val beats = args.getString("beatsUrl") ?: "http://10.0.2.2:8090"
        graph.settings.save(
            graph.settings.current.copy(
                navidromeUrl = server, navidromeUser = "admin", navidromePassword = "admin",
                audioMuseUrl = services, beatsUrl = beats,
                aiProvider = AiProvider.OTHER, aiAddress = "$services/v1", aiModel = "showcase", aiKey = "",
                audiobookshelfUrl = books, audiobookshelfUser = "admin", audiobookshelfPassword = "admin",
                themeMode = "DARK",
            ),
        )
        // Every page with the Floating bar a new install has, its tabs always there: they fold away only in the bar's own
        // animation (the "floating bar" step).
        instrumentation.runOnMainSync { graph.settings.setFloatingFold(false) }
        graph.sync.start(full = true)
        val syncEnd = SystemClock.elapsedRealtime() + 180_000
        while (graph.sync.progress.value.phase !in setOf(SyncPhase.DONE, SyncPhase.FAILED) && SystemClock.elapsedRealtime() < syncEnd) SystemClock.sleep(500)
        println("Showcase: sync ${graph.sync.progress.value.phase}")
        val songs = runBlocking { graph.library.allSongs() }
        println("Showcase: ${songs.size} songs")
        seedHistory(songs, beats)
        seedVibes(songs)
        runBlocking {
            runCatching { graph.generator.ensureToday() }.onFailure { println("Showcase: today's mix: $it") }
            MixGenerator.Personal.entries.forEach { kind ->
                runCatching { graph.generator.ensurePersonal(kind) }.onFailure { println("Showcase: ${kind.title}: $it") }
            }
        }

        // A phone of today: gesture navigation, so no button bar sits under the pages and sheets, and the system in
        // dark mode like the app, so a sheet's system bars are dark too.
        println("Showcase: gestures: " + shell("cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.gestural").trim().ifEmpty { "on" })
        shell("cmd uimode night yes")
        SystemClock.sleep(3000)

        val album = songs.filter { it.album == "Low Tide" }.sortedBy { it.track ?: 0 }
        val start = album.indexOfFirst { it.title == "Harbour Lights" }.coerceAtLeast(0)
        fun playHarbourLights(atMs: Long) {
            instrumentation.runOnMainSync { graph.player.play(album, start, startMs = atMs) }
            val until = SystemClock.elapsedRealtime() + 20_000
            while (SystemClock.elapsedRealtime() < until && !graph.player.state.value.isPlaying) SystemClock.sleep(200)
        }
        replay = { playHarbourLights(40_000) }
        // The same song in the mini player on every page: started again when it has run on to the next.
        fun keepPlaying() {
            if (graph.player.state.value.current?.title != "Harbour Lights") runCatching { playHarbourLights(40_000) }
        }

        scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            // A song playing all along, as in use: the mini player on every page.
            runCatching { playHarbourLights(20_000) }.onFailure { println("Showcase: playing: $it") }
            step("home") {
                tab("Home")
                waitHome(90_000)
                // Siansa Beats' mixes, made at the first ask, come a little after the rest.
                runCatching { waitText("For now", 60_000) }.onFailure { println("Showcase: no For now on Home: $it") }
                idle(5000)
                shot("home")
                swipe()
                idle(2500)
                shot("home-more")
                swipe()
                idle(2500)
                shot("home-more-2")
                // Back up without a finger: a swipe down at the top would load Home again.
                pageList().performScrollToIndex(0)
                idle(800)
            }
            // The theme colours: Home in each of them (theme-NAME.jpg), for the README's and website's picture that
            // fades from one to the next. Back to Siansa's own after, for the pictures that follow.
            step("theme colours") {
                tab("Home")
                waitHome(30_000)
                idle(1500)
                try {
                    for (colours in themeColourNames) {
                        instrumentation.runOnMainSync { graph.settings.setTheme(colours = colours) }
                        idle(2500)
                        shot("theme-${colours.lowercase()}")
                    }
                } finally {
                    instrumentation.runOnMainSync { graph.settings.setTheme(colours = "SIANSA") }
                    idle(1500)
                }
            }
            step("arrange") {
                tab("Home")
                // Home's menu (issue #872), then its row.
                compose.onAllNodesWithContentDescription("Home menu", substring = true).onFirst().performClick()
                // The menu's panel takes a few frames to show after the tap, on the test's clock.
                compose.mainClock.advanceTimeBy(HOME_MENU_TAP_WAIT)
                idle(400)
                compose.onNodeWithTag("homeMenu-arrange").performClick()
                waitText("Arrange Home")
                idle(1200)
                shot("arrange", popups = true)
                closeSheet()
            }
            step("album") {
                libraryAll()
                chip("Music")
                chip("Albums")
                scrollTo("Low Tide")
                click("Low Tide")
                waitText("Harbour Lights")
                idle(2500)
                shot("album")
            }
            step("now playing") {
                // Early in the song, so the lyrics have lines still to come when they open.
                playHarbourLights(6_000)
                idle(1500)
                compose.onAllNodesWithTag("miniPlayer").onFirst().performClick()
                idle(3000)
                shot("now-playing")
                // The website's animation: now playing, its second page (About the artist and the song), the cover
                // again, then the lyrics following the song.
                frame("player", 1400)
                compose.onAllNodesWithTag("playerTitleSwipe").onFirst().performTouchInput { swipeLeft() }
                idle(600)
                frame("player", 2200)
                compose.onAllNodesWithTag("playerTitleSwipe").onFirst().performTouchInput { swipeRight() }
                idle(600)
                compose.onAllNodesWithContentDescription("Lyrics").onFirst().performClick()
                idle(800)
                // The lyrics follow the song's position, read every half second: the test's clock moves on with it.
                repeat(18) {
                    SystemClock.sleep(650)
                    compose.mainClock.advanceTimeBy(700)
                    compose.waitForIdle()
                    frame("player", 320)
                }
                frame("player", 1800)
                shot("lyrics")
                back()
                idle(800)
                settle()
            }
            // The website's animations of the slides (issues #919 and #965): from now playing's play button up to a DJ
            // mix and round to the other ways, and on an album from Shuffle across onto Play. Before the books, whose
            // player would be open over them; they start mixes, so Harbour Lights plays again after.
            step("slides") {
                playHarbourLights(30_000)
                idle(1500)
                compose.onAllNodesWithTag("miniPlayer").onFirst().performClick()
                idle(3000)
                // Now playing is a window of its own: the finger goes to the screen, as a real one would.
                // The big play button (its tag is merged into it, so by what it says), not the mini player's.
                val middle = (compose.onAllNodesWithTag("playButton", useUnmergedTree = true).fetchSemanticsNodes() +
                    compose.onAllNodesWithContentDescription("Play or pause").fetchSemanticsNodes())
                    .maxByOrNull { it.boundsInWindow.width }?.boundsInWindow?.center ?: error("No play button in now playing")
                frame("slides", 1400)
                finger(MotionEvent.ACTION_DOWN, middle.x, middle.y)
                // Up, eased, until the DJ mix is chosen and its name is on the cover.
                val reach = 120f * instrumentation.targetContext.resources.displayMetrics.density
                for (i in 1..9) {
                    val f = ((1 - kotlin.math.cos(Math.PI * i / 9)) / 2).toFloat()
                    finger(MotionEvent.ACTION_MOVE, middle.x, middle.y - reach * f)
                    frame("slides", 60)
                }
                frame("slides", 1800)
                shot("slide-dj")
                // Round to the right (songs that sound like it), to the left (a song path), then back up.
                fun arc(fromDeg: Double, toDeg: Double, steps: Int) {
                    for (i in 1..steps) {
                        val a = Math.toRadians(fromDeg + (toDeg - fromDeg) * i / steps)
                        finger(MotionEvent.ACTION_MOVE, middle.x + (reach * kotlin.math.sin(a)).toFloat(), middle.y - (reach * kotlin.math.cos(a)).toFloat())
                        frame("slides", 50)
                    }
                }
                arc(0.0, 90.0, 6)
                frame("slides", 1500)
                shot("slide-right")
                arc(90.0, 270.0, 10)
                frame("slides", 1500)
                arc(270.0, 360.0, 6)
                frame("slides", 900)
                // Let go on the DJ mix: it starts, and the play button turns into a record that turns while it plays.
                finger(MotionEvent.ACTION_UP, middle.x, middle.y - reach)
                whileTurning {
                    repeat(16) {
                        SystemClock.sleep(250)
                        compose.mainClock.advanceTimeBy(250)
                        frame("slides", 160)
                    }
                    SystemClock.sleep(3000)
                    compose.mainClock.advanceTimeBy(3000)
                    frame("slides", 2200)
                    shot("dj-mix")
                    // While the mix plays, a slide up from the record opens the DJ mix bar: the ways to shape the mix.
                    finger(MotionEvent.ACTION_DOWN, middle.x, middle.y)
                    frame("djbar", 900)
                    for (i in 1..9) {
                        val f = ((1 - kotlin.math.cos(Math.PI * i / 9)) / 2).toFloat()
                        finger(MotionEvent.ACTION_MOVE, middle.x, middle.y - reach * f)
                        SystemClock.sleep(60)
                        compose.mainClock.advanceTimeBy(60)
                        frame("djbar", 60)
                    }
                    SystemClock.sleep(600)
                    compose.mainClock.advanceTimeBy(600)
                    frame("djbar", 1800)
                    shot("dj-bar")
                    // Along the bar to its left end and back to the right end, then let go there.
                    val side = reach * 1.1f
                    for (i in 1..8) {
                        finger(MotionEvent.ACTION_MOVE, middle.x - side * i / 8, middle.y - reach)
                        SystemClock.sleep(50)
                        compose.mainClock.advanceTimeBy(50)
                        frame("djbar", 60)
                    }
                    frame("djbar", 1300)
                    shot("dj-bar-left")
                    for (i in 1..16) {
                        finger(MotionEvent.ACTION_MOVE, middle.x - side + 2 * side * i / 16, middle.y - reach)
                        SystemClock.sleep(50)
                        compose.mainClock.advanceTimeBy(50)
                        frame("djbar", 60)
                    }
                    frame("djbar", 1300)
                    shot("dj-bar-right")
                    finger(MotionEvent.ACTION_UP, middle.x + side, middle.y - reach)
                    SystemClock.sleep(1500)
                    compose.mainClock.advanceTimeBy(1500)
                    frame("djbar", 1800)
                    shot("dj-bar-chosen")
                }
                back()
                idle(800)
                settle()
            }
            step("album dj mix") {
                libraryAll()
                chip("Music")
                chip("Albums")
                scrollTo("Low Tide")
                click("Low Tide")
                waitText("Harbour Lights")
                idle(2500)
                frame("album-dj", 1400)
                val shuffle = compose.onAllNodesWithTag("shuffleAll").onFirst()
                val width = compose.onRoot().fetchSemanticsNode().boundsInRoot.width
                val from = shuffle.fetchSemanticsNode().boundsInRoot
                // Play sits at the right end of the bar: the finger stops on it.
                val onPlay = width - from.left - 44f * instrumentation.targetContext.resources.displayMetrics.density
                shuffle.performTouchInput { down(center) }
                for (i in 1..10) {
                    val f = ((1 - kotlin.math.cos(Math.PI * i / 10)) / 2).toFloat()
                    shuffle.performTouchInput { moveTo(center + androidx.compose.ui.geometry.Offset((onPlay - center.x) * f, 0f)) }
                    frame("album-dj", 60)
                }
                frame("album-dj", 1800)
                shot("album-dj-slide")
                whileTurning {
                    shuffle.performTouchInput { up() }
                    repeat(14) {
                        SystemClock.sleep(250)
                        compose.mainClock.advanceTimeBy(250)
                        frame("album-dj", 160)
                    }
                    SystemClock.sleep(3000)
                    compose.mainClock.advanceTimeBy(3000)
                    frame("album-dj", 2400)
                    shot("album-dj-mix")
                }
                back()
                idle(800)
            }
            step("search") {
                tab("Search")
                waitText("Radios")
                idle(2500)
                shot("search")
            }
            step("portal") {
                tab("Portal")
                // The first look at it is worked out by Siansa Beats there and then.
                compose.waitUntil(60_000) { exists("Your sides") }
                idle(3000)
                shot("portal")
            }
            step("flow") {
                tab("Portal")
                compose.onNodeWithTag("portalPager").performScrollToIndex(1)
                idle(3000)
                shot("flow")
            }
            step("vibe") {
                keepPlaying()
                tab("Portal")
                compose.onNodeWithTag("portalPager").performScrollToIndex(1)
                idle(500)
                compose.onAllNodes(hasSetTextAction()).onFirst()
                    .performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString("rainy jazz piano")) }
                // The mood pad's dot: much calmer (near the bottom) and a bit slower (left of the middle).
                compose.onAllNodesWithTag("soundPad").onFirst().performScrollTo()
                    .performTouchInput { click(percentOffset(padAt(-1), padAt(2))) }
                idle(300)
                idle(1500)
                shot("flow-shape")
                compose.onAllNodesWithTag("auraGo").onFirst().performClick()
                // The mix plays and the Flow page stays; its own page is under Your vibes.
                waitText("Wet Streets, Warm Keys", 45_000)
                idle(2000)
                shot("flow-live")
                scrollTo("Wet Streets, Warm Keys")
                click("Wet Streets, Warm Keys")
                idle(3000)
                shot("vibe")
                back()
            }
            step("your listening") {
                keepPlaying()
                libraryAll()
                chip("Your listening")
                click("Your ${LocalDate.now().year}")
                idle(4000)
                shot("listening")
                bringUp("Top songs")
                shot("listening-more")
                bringUp("Your listening clock")
                shot("listening-clock")
                back()
            }
            step("time machine") {
                // The Portal's third page.
                tab("Portal")
                compose.onNodeWithTag("portalPager").performScrollToIndex(2)
                compose.waitUntil(20_000) { compose.onAllNodesWithTag("timeMachineTitle").fetchSemanticsNodes().isNotEmpty() }
                compose.onAllNodesWithTag("month-0").onFirst().performSemanticsAction(SemanticsActions.OnClick)
                idle(1500)
                // From three years ago to this one, a picture a year: each picked from the list under the title.
                val year = LocalDate.now().year
                for (y in year - 3..year) {
                    compose.onAllNodesWithTag("timeMachineTitle").onFirst().performSemanticsAction(SemanticsActions.OnClick)
                    compose.waitUntil(10_000) { compose.onAllNodesWithTag("year-$y").fetchSemanticsNodes().isNotEmpty() }
                    compose.onAllNodesWithTag("year-$y").onFirst().performSemanticsAction(SemanticsActions.OnClick)
                    idle(800)
                    waitText("$y")
                    compose.waitUntil(30_000) { exists("Top artists") }
                    idle(2500)
                    shot("timemachine-$y")
                }
                tab("Home")
            }
            step("smart search") {
                keepPlaying()
                tab("Search")
                waitText("Radios")
                compose.onAllNodesWithTag("searchField").onFirst()
                    .performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString("warm piano for a lazy evening")) }
                compose.waitUntil(45_000) { compose.onAllNodes(hasText("Sounds like", substring = true)).fetchSemanticsNodes().isNotEmpty() }
                idle(5000)
                shot("smart-search")
                compose.onAllNodesWithTag("searchField").onFirst()
                    .performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString("")) }
                idle(800)
            }
            step("library") {
                keepPlaying()
                libraryAll()
                idle(1500)
                shot("library")
                chip("Music")
                chip("Albums")
                compose.onAllNodesWithContentDescription("Show as grid").onFirst().performClick()
                idle(2500)
                shot("library-grid")
                compose.onAllNodesWithContentDescription("Show as list").onFirst().performClick()
            }
            step("services") {
                tab("Settings")
                compose.onNodeWithTag("hubManage").performClick()
                idle(2000)
                shot("services")
                back()
            }
            step("settings") {
                tab("Settings")
                idle(1500)
                shot("settings")
            }
            // The two bottom bars (Settings › Navigation, 1.9.1): the Floating one is in every picture above, so here the
            // Classic one, then the Floating one in its place.
            step("classic bar") {
                keepPlaying()
                instrumentation.runOnMainSync { graph.settings.setNavBarStyle(NavBarStyle.CLASSIC) }
                tab("Home")
                waitHome(30_000)
                pageList().performScrollToIndex(0)
                idle(2000)
                shot("home-classic")
                tab("Settings")
                scrollTo("Navigation")
                click("Navigation")
                waitText("Floating")
                idle(1500)
                shot("navigation")
                back()
            }
            step("floating bar") {
                keepPlaying()
                tab("Home")
                waitHome(30_000)
                idle(1500)
                // The animation: Home with the Classic bar, the Floating bar in its place, then the page scrolling
                // down (the bar's tabs fold away under the mini player) and back up.
                frame("navbar", 2000)
                instrumentation.runOnMainSync {
                    graph.settings.setFloatingFold(true)
                    graph.settings.setNavBarStyle(NavBarStyle.FLOATING)
                }
                idle(2500)
                shot("home-floating")
                frame("navbar", 2000)
                val height = compose.onRoot().fetchSemanticsNode().boundsInRoot.height
                runCatching {
                    glideBy("navbar", height * 0.3f, 10, 60)
                    idle(900)
                    frame("navbar", 1600)
                    shot("home-floating-scrolled")
                    glideBy("navbar", -height * 0.3f, 10, 60)
                    idle(900)
                    frame("navbar", 1400)
                }.onFailure { println("Showcase: the bar's animation: ${it.message?.lineSequence()?.firstOrNull()}") }
                // Home is back at its top after the animation. No swipe down here: at the top that pulls Home down to
                // load it again, and under the Floating bar's glass the emulator stopped answering there, twice.
                idle(1200)
                // Its settings, with the bar itself below them.
                tab("Settings")
                scrollTo("Navigation")
                click("Navigation")
                waitText("Shrink while scrolling")
                idle(1500)
                shot("navigation-floating")
                back()
            }
            // Always back to the bar the other pictures have, also when a step above stopped halfway.
            runCatching {
                instrumentation.runOnMainSync {
                    graph.settings.setNavBarStyle(NavBarStyle.FLOATING)
                    graph.settings.setFloatingFold(false)
                }
            }
            idle(1500)
            step("theme") {
                tab("Settings")
                // The colours are a page of the Design lab.
                scrollTo("Design Lab")
                click("Design Lab")
                click("Colours")
                idle(2000)
                shot("theme")
                back()
                back()
            }
            // Discover (1.10), on Search: what Siansa Beats works out each night with Deezer. Here it's made up, as the
            // library is, with pictures drawn by the stand-in services, and put where the page reads it.
            step("discover") {
                keepPlaying()
                showDiscover(args.getString("servicesUrl") ?: "http://10.0.2.2:8000")
                tab("Search")
                waitText("Radios")
                compose.onAllNodesWithTag("searchTab-discover").onFirst().performClick()
                compose.waitUntil(20_000) { compose.onAllNodesWithTag("discoverPage").fetchSemanticsNodes().isNotEmpty() }
                idle(6000)
                shot("discover")
                runCatching {
                    compose.onAllNodesWithTag("discoverPage").onFirst().performTouchInput { swipeUp(startY = bottom * 0.7f, endY = top + bottom * 0.25f) }
                    idle(2500)
                    shot("discover-more")
                    compose.onAllNodesWithTag("discoverPage").onFirst().performTouchInput { swipeDown(startY = top + bottom * 0.25f, endY = bottom * 0.8f) }
                    idle(800)
                }
                for (name in listOf("RELEASES", "MISSING")) runCatching {
                    compose.onAllNodesWithTag("discoverTab-$name").onFirst().performSemanticsAction(SemanticsActions.OnClick)
                    idle(4000)
                    shot("discover-" + name.lowercase())
                }.onFailure { println("Showcase: Discover's $name: ${it.message?.lineSequence()?.firstOrNull()}") }
                println("Showcase: Discover's tabs: " + compose.onAllNodes(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.TestTag))
                    .fetchSemanticsNodes().map { it.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.TestTag) { "" } }.filter { it.startsWith("discoverTab") }.distinct())
                // Back on Search's own page for the steps after.
                tab("Search")
                tab("Search")
            }
            // Set up your TV (1.10): the sheet a TV's QR code opens on the phone, for a TV that isn't there.
            step("tv setup") {
                tab("Home")
                idle(800)
                @Suppress("UNCHECKED_CAST")
                val pending = PhonePairing::class.java.getDeclaredField("pending_").apply { isAccessible = true }
                    .get(PhonePairing) as MutableStateFlow<Any?>
                pending.value = Pairing.Link("192.168.1.42:8123", ByteArray(32))
                waitText("Set up your TV")
                // Everything starts off: shown with the first server and its services switched on.
                compose.onAllNodesWithTag("tvSetupServer").onFirst().performClick()
                idle(500)
                val services = compose.onAllNodesWithTag("tvSetupService")
                repeat(services.fetchSemanticsNodes().size) { services[it].performScrollTo().performClick() }
                compose.onAllNodesWithTag("tvSetupWarning").onFirst().performScrollTo()
                idle(2500)
                shot("tv-setup", popups = true)
                PhonePairing.done()
                idle(800)
            }
            step("books") {
                libraryAll()
                chip("Books")
                waitText("The Lighthouse at Merrow Point", 60_000)
                click("The Lighthouse at Merrow Point")
                waitText("8 chapters", 30_000)
                idle(3000)
                shot("book")
                compose.onAllNodesWithTag("bigPlay").onFirst().performClick()
                compose.waitUntil(30_000) { compose.onAllNodesWithTag("bookMiniPlayer").fetchSemanticsNodes().isNotEmpty() }
                idle(2500)
                compose.onAllNodesWithTag("bookMiniPlayer").onFirst().performClick()
                idle(3000)
                shot("book-player")
                back()
                idle(800)
            }
            step("podcasts") {
                libraryAll()
                // The Books filter left on from the step before: off again, so the other chips show.
                if (!exists("Podcasts") && exists("Books")) chip("Books")
                chip("Podcasts")
                waitText("The Long Commute", 60_000)
                click("The Long Commute")
                waitText("6 episodes", 30_000)
                idle(3000)
                shot("podcast")
            }
        } finally {
            scenario.close()
        }
        if (problems.isNotEmpty()) println("Showcase: ${problems.size} step(s) failed: ${problems.joinToString("; ")}")
    }

    // ---- The made-up listening past -------------------------------------------------------------------------------

    /**
     * A listening past: this year's plays, most of them the favourite artists, mostly in the evening, and three years
     * before it, each with other favourites and its own time of day, for the time machine. What Your listening, the
     * listening clock and On repeat are made from. Siansa Beats ([beats]) gets the same plays, as a new install reads
     * them from there.
     */
    private fun seedHistory(songs: List<Song>, beats: String) {
        if (songs.isEmpty()) return
        val rnd = Random(741)
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        val now = System.currentTimeMillis()
        fun plays(count: Int, favourites: List<String>, hours: List<Int>, year: Int): List<PlayEvent> {
            val pool = songs.flatMap { s -> List(favourites.indexOf(s.artist).let { if (it < 0) 1 else 12 - it }) { s } }
            val first = LocalDate.of(year, 1, 1)
            val thisYear = year == today.year
            val days = if (thisYear) (today.toEpochDay() - first.toEpochDay()).toInt().coerceAtLeast(1) else first.lengthOfYear()
            return (0 until count).map {
                val s = pool[rnd.nextInt(pool.size)]
                // This year, more plays lately: the month and the year both look busy.
                val day = if (thisYear) today.minusDays((Math.pow(rnd.nextDouble(), 1.4) * days).toLong())
                    else first.plusDays(rnd.nextInt(days).toLong())
                val at = day.atTime(hours[rnd.nextInt(hours.size)], rnd.nextInt(60), rnd.nextInt(60)).atZone(zone).toInstant().toEpochMilli()
                PlayEvent(s.id, s.title, s.artist, s.genre, at.coerceAtMost(now - 60_000), listenedMs = s.durationSec * 1000L)
            }
        }
        val evenings = listOf(7, 8, 8, 9, 12, 13, 17, 18, 18, 19, 19, 20, 20, 20, 21, 21, 21, 21, 22, 22, 22, 23, 23, 0)
        val mornings = listOf(6, 6, 7, 7, 7, 8, 8, 8, 8, 9, 9, 10, 12, 13, 17, 18, 19, 21)
        val nights = listOf(20, 21, 22, 22, 23, 23, 23, 0, 0, 0, 1, 1, 2, 18, 19, 13)
        val afternoons = listOf(11, 12, 13, 13, 14, 14, 15, 15, 15, 16, 16, 17, 9, 10, 19, 20)
        val year = today.year
        val events = (
            plays(2950, listOf("Glass Harbour", "Neon Parish", "Velvet Coast", "Mara Lux", "Kel Arden", "Iris Okafor", "Sunborn"), evenings, year) +
                plays(2400, listOf("Kel Arden", "Loma Drift", "Sunborn", "Pale Signal", "Mara Lux"), afternoons, year - 1) +
                plays(1900, listOf("Neon Parish", "Midnight Atlas", "Tove Marin", "Static Avenue", "Brass Meridian"), nights, year - 2) +
                plays(1300, listOf("Hollow Pines", "Ewan Hale", "Velvet Coast", "Rosa Venn", "Iris Okafor"), mornings, year - 3)
            ).sortedByDescending { it.at }
        runBlocking { graph.history.addAll(events) }
        scrobble(events, songs.associateBy { it.id }, beats)
        println("Showcase: ${events.size} plays over four years, ${events.count { java.time.Instant.ofEpochMilli(it.at).atZone(zone).year == year }} this year")
    }

    /** [events] as finished listens to Siansa Beats at [beats], as many at once as it takes. */
    private fun scrobble(events: List<PlayEvent>, songs: Map<String, Song>, beats: String) {
        events.chunked(500).forEach { some ->
            val listens = JSONArray()
            some.forEach { e ->
                listens.put(
                    JSONObject().put("id", e.id).put("at", e.at / 1000).put("artist", e.artist).put("title", e.title)
                        .put("album", songs[e.id]?.album).put("duration", songs[e.id]?.durationSec),
                )
            }
            val request = URL("$beats${BeatsListens.PATH}").openConnection() as HttpURLConnection
            request.doOutput = true
            request.setRequestProperty("Content-Type", "application/json")
            request.outputStream.use { it.write(JSONObject().put("user", "admin").put("listens", listens).toString().toByteArray()) }
            val code = request.responseCode
            println("Showcase: ${some.size} listens to Siansa Beats: $code")
            request.disconnect()
            check(code == 200) { "Siansa Beats refused the made-up listens: $code" }
        }
    }

    /** A few vibes described in Flow, two of them pinned to Home. */
    private fun seedVibes(songs: List<Song>) {
        fun of(vararg genres: String) = songs.filter { it.genre in genres }.shuffled(Random(genres.joinToString().hashCode())).take(40)
        val vibes = listOf(
            Triple("headlights in the tunnel, driving home late", "Headlights in the Tunnel", of("Synthwave", "Techno", "Electropop")),
            Triple("rainy sunday, slow coffee, nowhere to be", "Rainy Sunday, Slow Coffee", of("Soul", "Neo-Soul", "Jazz", "Lo-Fi")),
            Triple("deep focus, no words", "Deep Focus, No Words", of("Ambient", "Modern Classical", "Lo-Fi", "Post-Rock")),
            Triple("first warm day of spring", "First Warm Day", of("Indie Pop", "Afrobeat", "Chillwave")),
            Triple("dancing in the kitchen", "Dancing in the Kitchen", of("House", "Electropop", "Afrobeat")),
        )
        runBlocking {
            vibes.forEachIndexed { i, (text, title, picked) ->
                graph.savedVibes.save(
                    SavedVibe(
                        id = "", text = text, title = title, description = "Songs that sound like $text.", songs = picked,
                        madeAt = System.currentTimeMillis() - i * 86_400_000L, pinned = i < 2, query = text, ai = true,
                    ),
                )
            }
        }
    }

    // ---- Discover, made up ----------------------------------------------------------------------------------------

    /**
     * Discover as Siansa Beats would give it, for the made-up library: artists that aren't in it, new releases and
     * missing albums of the ones that are. Every name is invented, and the pictures are drawn by the stand-in services
     * ([services]/made/…). Put straight where the page reads it: Siansa Beats takes only https pictures, from Deezer.
     */
    private fun showDiscover(services: String) {
        fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")
        fun face(name: String, palette: String) = "$services/made/artist?name=${enc(name)}&palette=$palette"
        fun cover(artist: String, album: String, style: String, palette: String) =
            "$services/made/cover?artist=${enc(artist)}&album=${enc(album)}&style=$style&palette=$palette"
        var id = 9000L
        fun artist(name: String, palette: String, albums: Int, fans: Int, vararg because: String) =
            SuggestedArtist(name, face(name, palette), albums, fans, null, because.toList(), emptyList(), ++id)
        val artists = listOf(
            artist("Paper Tides", "harbour", 4, 48_200, "Glass Harbour", "Velvet Coast"),
            artist("Odessa Vale", "dusk", 3, 31_900, "Glass Harbour"),
            artist("Low Lanterns", "seaglass", 2, 12_400, "Glass Harbour", "Kel Arden"),
            artist("Saffron Pier", "peach", 5, 77_000, "Glass Harbour"),
            artist("Halcyon Radio", "neon", 6, 120_500, "Neon Parish", "Mara Lux"),
            artist("Tin Lighthouse", "ultraviolet", 3, 26_300, "Neon Parish"),
            artist("Juniper Static", "chrome", 2, 9_800, "Neon Parish"),
            artist("Marlow & June", "honey", 4, 54_100, "Velvet Coast", "Iris Okafor"),
            artist("Copper Atlas", "copper", 3, 18_700, "Velvet Coast"),
            artist("Nia Solberg", "tropic", 5, 66_400, "Mara Lux"),
            artist("The Quiet Arcade", "night", 2, 14_900, "Kel Arden", "Mara Lux"),
            artist("Wren Calloway", "golden", 3, 22_000, "Sunborn", "Iris Okafor"),
        )
        val today = LocalDate.now()
        fun release(artist: String, title: String, daysAgo: Long, kind: String, style: String, palette: String) =
            NewRelease(artist, ++id, title, today.minusDays(daysAgo).toString(), kind, cover(artist, title, style, palette), null, emptyList())
        val releases = listOf(
            release("Glass Harbour", "Tide Tables", 6, "album", "waves", "seaglass"),
            release("Neon Parish", "Signal Bloom", 13, "single", "sunset", "ultraviolet"),
            release("Mara Lux", "Glasshouse", 21, "ep", "bauhaus", "polaroid"),
            release("Velvet Coast", "Second Summer", 34, "album", "blobs", "honey"),
            release("Kel Arden", "Window Seat", 47, "single", "sun", "paper"),
            release("Iris Okafor", "Small Hours", 62, "ep", "moon", "midnight"),
        )
        fun album(artist: String, title: String, year: Int, kind: String, style: String, palette: String) =
            DeezerAlbum(++id, title, "$year-03-14", kind, cover(artist, title, style, palette), null)
        val missing = listOf(
            DiscoverMissing("Glass Harbour", 2, 5, emptyList(), listOf(
                album("Glass Harbour", "Tide Tables", today.year, "album", "waves", "seaglass"),
                album("Glass Harbour", "Breakwater", 2021, "album", "fog", "glacier"),
                album("Glass Harbour", "Salt & Signal", 2019, "ep", "line", "paperlight"),
            )),
            DiscoverMissing("Neon Parish", 2, 4, emptyList(), listOf(
                album("Neon Parish", "Signal Bloom", today.year, "single", "sunset", "ultraviolet"),
                album("Neon Parish", "Coin-Op Dreams", 2021, "album", "grid", "atlas"),
            )),
            DiscoverMissing("Mara Lux", 2, 4, emptyList(), listOf(
                album("Mara Lux", "Glasshouse", today.year, "ep", "bauhaus", "polaroid"),
                album("Mara Lux", "First Light", 2022, "album", "sun", "sundial"),
            )),
            DiscoverMissing("Velvet Coast", 1, 3, emptyList(), listOf(
                album("Velvet Coast", "Second Summer", today.year, "album", "blobs", "honey"),
                album("Velvet Coast", "Porch Light", 2023, "ep", "retro", "golden"),
            )),
        )
        val month = mapOf("Glass Harbour" to 212, "Neon Parish" to 164, "Velvet Coast" to 131, "Mara Lux" to 118, "Kel Arden" to 87, "Iris Okafor" to 64, "Sunborn" to 41)
        val seeds = month.entries.map { (name, plays) -> DiscoverSeed(name, plays / 212.0, plays, emptyList()) }
        val made = BeatsDiscovery(System.currentTimeMillis() / 1000, false, seeds, artists, releases, missing)
        val discover = graph.discover
        fun field(name: String) = discover.javaClass.getDeclaredField(name).apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        (field("shown").get(discover) as MutableStateFlow<Any?>).value = made
        field("loaded").setBoolean(discover, true)
        // Just asked: the page shows this and doesn't ask Siansa Beats for an hour.
        field("askedAt").setLong(discover, System.currentTimeMillis())
        println("Showcase: Discover made up: ${artists.size} artists, ${releases.size} new releases, ${missing.size} artists' missing albums")
    }

    // ---- Helpers --------------------------------------------------------------------------------------------------

    private fun step(name: String, block: () -> Unit) {
        runCatching { settle() }
        try {
            block()
            println("Showcase: OK $name")
        } catch (e: Throwable) {
            val at = e.stackTrace.firstOrNull { it.className.startsWith("app.siansa") }?.let { " at ${it.fileName}:${it.lineNumber}" }.orEmpty()
            problems += "$name: ${e.javaClass.simpleName}: ${e.message?.lineSequence()?.firstOrNull()}$at"
            println("Showcase: FAILED $name: ${e.message?.lineSequence()?.firstOrNull()}$at")
            runCatching { shot("FAIL-" + name.replace(' ', '-')) }
            repeat(3) { if (popupWindows() > 0) runCatching { closeSheet() } }
            println("Showcase: on screen after $name: " + runCatching { onScreenTexts().take(400) }.getOrDefault("?"))
        }
    }

    /** Closes what a step left open: sheets and menus (windows of their own), then now playing. */
    private fun settle() {
        repeat(3) { if (popupWindows() > 0) closeSheet() }
        repeat(2) {
            if (compose.onAllNodesWithContentDescription("Song options").fetchSemanticsNodes().isNotEmpty()) back()
        }
    }

    /** How many of the app's windows besides the main one are showing (sheets, menus, dialogs). */
    private fun popupWindows(): Int {
        var count = 0
        instrumentation.runOnMainSync {
            val global = Class.forName("android.view.WindowManagerGlobal")
            val instance = global.getMethod("getInstance").invoke(null)
            @Suppress("UNCHECKED_CAST")
            val views = (global.getDeclaredField("mViews").apply { isAccessible = true }.get(instance) as List<android.view.View>).toList()
            count = views.count { it.isShown } - 1
        }
        return count.coerceAtLeast(0)
    }

    private fun onScreenTexts(): String = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Text))
        .fetchSemanticsNodes().joinToString(" | ") { it.config[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString(" / ") }

    /** Scrolls the page's list until [text] is drawn. */
    private fun scrollTo(text: String) {
        if (exists(text)) return
        pageList().performScrollToNode(onPage(text))
        idle(500)
    }

    /**
     * Scrolls the page until [text] is near the top of the screen ([at] of the way down), where a picture starts: by
     * the exact distance on the list that holds it, else by half-page swipes clear of the mini player.
     */
    private fun bringUp(text: String, at: Float = 0.1f) {
        scrollTo(text)
        val height = compose.onRoot().fetchSemanticsNode().boundsInRoot.height
        // Where it is, even below the screen (its clipped bounds would be empty there, at 0).
        fun top() = node(text).fetchSemanticsNode().positionInRoot.y
        val before = top()
        runCatching {
            compose.onAllNodes(hasScrollToNodeAction() and hasAnyDescendant(onPage(text))).onFirst()
                .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, before - height * at) }
        }.onFailure { println("Showcase: scrolling to $text: $it") }
        idle(1200)
        var swipes = 0
        while (top() > height * (at + 0.2f) && swipes++ < 10) {
            swipe()
            idle(800)
        }
        println("Showcase: $text from ${before.toInt()} to ${top().toInt()} px of ${height.toInt()} ($swipes swipes)")
        idle(800)
    }

    private var fingerDown = 0L

    /** Where the finger is on the screen while it's down, and where it went down: drawn on each picture. */
    private var fingerAt: Pair<Float, Float>? = null
    private var fingerFrom: Pair<Float, Float>? = null

    /** A finger on the screen at ([x], [y]), in the window's pixels: down, a move, or up. */
    private fun finger(action: Int, x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_DOWN) fingerDown = now
        val event = MotionEvent.obtain(fingerDown, now, action, x, y, 0).apply { source = android.view.InputDevice.SOURCE_TOUCHSCREEN }
        instrumentation.sendPointerSync(event)
        event.recycle()
        if (action == MotionEvent.ACTION_DOWN) fingerFrom = x to y
        fingerAt = if (action == MotionEvent.ACTION_UP) null else x to y
        if (action != MotionEvent.ACTION_UP) SystemClock.sleep(16)
    }

    /**
     * [block] while a DJ mix's record turns, which never lets the page be idle: the test's clock moves only when told.
     * After it, Harbour Lights plays again (no record) and the clock runs on its own.
     */
    private fun whileTurning(block: () -> Unit) {
        compose.mainClock.autoAdvance = false
        try {
            block()
        } finally {
            val until = SystemClock.elapsedRealtime() + 20_000
            runCatching { replay() }
            while (SystemClock.elapsedRealtime() < until && graph.player.state.value.current?.title != "Harbour Lights") {
                SystemClock.sleep(200)
                compose.mainClock.advanceTimeBy(200)
            }
            compose.mainClock.autoAdvance = true
        }
    }

    private var replay: () -> Unit = {}

    private val frameCount = HashMap<String, Int>()

    /** One picture of the website's animation [name], half size, shown [holdMs] there: anim-NAME-NN-MS. */
    private fun frame(name: String, holdMs: Int) {
        val n = frameCount.getOrDefault(name, 0)
        frameCount[name] = n + 1
        shot("anim-$name-${"%02d".format(n)}-$holdMs", half = true)
    }

    /** Scrolls the page by [total] px in [steps] frames of the animation [name] that start and end slowly. */
    private fun glideBy(name: String, total: Float, steps: Int, frameMs: Int) {
        val list = pageList()
        var done = 0f
        for (i in 1..steps) {
            val eased = ((1 - kotlin.math.cos(Math.PI * i / steps)) / 2).toFloat() * total
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, eased - done) }
            done = eased
            compose.waitForIdle()
            frame(name, frameMs)
        }
    }

    /** Sets the slider inside the part tagged [tag] to [value]. */
    private fun slider(tag: String, value: Float) {
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress) and hasAnyAncestor(hasTestTag(tag))).onFirst()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(value) }
        idle(300)
    }

    /** Runs [command] in the emulator's shell and gives back what it printed. */
    private fun shell(command: String): String =
        android.os.ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .bufferedReader().use { it.readText() }

    /**
     * The page's own list: of the lists on screen, the one that shows most (a closed sheet's lists are there too, and
     * the first list found isn't always the page's: a scroll sent to it did nothing in the fourth run).
     */
    private fun pageList(): SemanticsNodeInteraction {
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val lists = compose.onAllNodes(hasScrollToNodeAction())
        val shown = lists.fetchSemanticsNodes().map { n -> n.boundsInRoot.intersect(screen).let { if (it.isEmpty) 0f else it.width * it.height } }
        return lists[shown.indices.maxByOrNull { shown[it] } ?: 0]
    }

    /** Home is there once one of its first rows is, by its heading (a hero writes its own in capitals). */
    private fun waitHome(timeoutMs: Long) =
        compose.waitUntil(timeoutMs) { listOf("On this day", "Today's mix", "TODAY'S MIX", "For now").any(::exists) }

    private fun idle(ms: Long = 300) {
        compose.waitForIdle()
        SystemClock.sleep(ms)
        compose.waitForIdle()
    }

    private fun onPage(text: String) = hasText(text) and !hasTestTag("miniPlayer") and !hasAnyAncestor(hasTestTag("miniPlayer"))

    private fun exists(text: String) = compose.onAllNodes(onPage(text)).fetchSemanticsNodes().isNotEmpty()

    private fun waitText(text: String, timeoutMs: Long = 20_000) = compose.waitUntil(timeoutMs) { exists(text) }

    private fun node(text: String): SemanticsNodeInteraction {
        waitText(text)
        return compose.onAllNodes(onPage(text)).onFirst()
    }

    private fun click(text: String) {
        node(text).performSemanticsAction(SemanticsActions.OnClick)
        idle()
    }

    private fun chip(text: String) {
        node(text).performScrollTo()
        idle()
        node(text).performSemanticsAction(SemanticsActions.OnClick)
        idle(800)
    }

    private fun tab(label: String) {
        waitText(label)
        val nodes = compose.onAllNodesWithText(label)
        nodes[nodes.fetchSemanticsNodes().size - 1].performClick()
        idle(500)
    }

    private fun libraryAll() {
        tab("Your Library")
        tab("Your Library")
        repeat(2) {
            val clear = compose.onAllNodesWithContentDescription("Clear filter")
            if (clear.fetchSemanticsNodes().isNotEmpty()) clear.onFirst().performClick()
            idle(200)
        }
    }

    /** Half a page further down, from above the mini player (a swipe that starts on it opens now playing). */
    private fun swipe() = compose.onRoot().performTouchInput { swipeUp(startY = bottom * 0.66f, endY = top + bottom * 0.12f) }

    private fun back() {
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        idle(500)
    }

    private fun closeSheet() {
        instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        idle(800)
    }

    /** The app's other windows (sheets, menus), drawn over [target] where they sit on screen. */
    private fun drawPopups(target: Bitmap, root: android.view.View) {
        val global = Class.forName("android.view.WindowManagerGlobal")
        val instance = global.getMethod("getInstance").invoke(null)
        @Suppress("UNCHECKED_CAST")
        val views = (global.getDeclaredField("mViews").apply { isAccessible = true }.get(instance) as List<android.view.View>).toList()
        val canvas = android.graphics.Canvas(target)
        val base = IntArray(2).also { root.getLocationOnScreen(it) }
        views.filter { it !== root && it.isShown && it.width > 0 && it.height > 0 }.forEach { v ->
            val at = IntArray(2).also { v.getLocationOnScreen(it) }
            canvas.save()
            canvas.translate((at[0] - base[0]).toFloat(), (at[1] - base[1]).toFloat())
            v.draw(canvas)
            canvas.restore()
        }
    }

    /** The finger on a picture: a soft white dot where it is, and a faint line from where it went down. */
    private fun drawFinger(target: Bitmap, x: Float, y: Float) {
        val density = instrumentation.targetContext.resources.displayMetrics.density
        val canvas = android.graphics.Canvas(target)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        fingerFrom?.let { (fx, fy) ->
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeWidth = 6f * density
            paint.strokeCap = android.graphics.Paint.Cap.ROUND
            paint.color = android.graphics.Color.argb(70, 255, 255, 255)
            canvas.drawLine(fx, fy, x, y, paint)
        }
        paint.style = android.graphics.Paint.Style.FILL
        paint.color = android.graphics.Color.argb(120, 255, 255, 255)
        canvas.drawCircle(x, y, 22f * density, paint)
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeWidth = 2.5f * density
        paint.color = android.graphics.Color.argb(230, 255, 255, 255)
        canvas.drawCircle(x, y, 22f * density, paint)
    }

    /** The whole window at full size, as a JPEG, written to the log in pieces: SHOWCASE name part/parts data. */
    private fun shot(name: String, popups: Boolean = false, half: Boolean = false) {
        compose.waitForIdle()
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
            println("Showcase: screenshot $name: PixelCopy result $outcome")
            return
        }
        if (popups) {
            val drawn = java.util.concurrent.CountDownLatch(1)
            scenario.onActivity { activity ->
                runCatching { drawPopups(full, activity.window.decorView) }.onFailure { println("Showcase: popups for $name: $it") }
                drawn.countDown()
            }
            drawn.await(5, java.util.concurrent.TimeUnit.SECONDS)
        }
        fingerAt?.let { (x, y) -> drawFinger(full, x, y) }
        val picture = if (half) Bitmap.createScaledBitmap(full, full.width / 2, full.height / 2, true) else full
        val bytes = ByteArrayOutputStream().also { picture.compress(Bitmap.CompressFormat.JPEG, if (half) 90 else 94, it) }.toByteArray()
        val parts = Base64.encodeToString(bytes, Base64.NO_WRAP).chunked(3000)
        parts.forEachIndexed { i, part ->
            println("SHOWCASE $name ${i + 1}/${parts.size} $part")
            SystemClock.sleep(6)  // the log drops lines that come faster than it's read
        }
        println("Showcase: shot $name ${picture.width}x${picture.height}, ${bytes.size / 1024} KB")
    }
}
