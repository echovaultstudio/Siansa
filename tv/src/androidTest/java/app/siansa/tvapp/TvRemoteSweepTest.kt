package app.siansa.tvapp

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.siansa.SiansaApp
import app.siansa.ui.LocalGraph
import app.siansa.ui.LocalNav
import app.siansa.ui.LocalSnack
import app.siansa.ui.SiansaTheme
import app.siansa.ui.ThemeChoice
import app.siansa.ui.ThemeMode
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The remote's sweep of the TV app's settings pages (buttons that didn't register at all, the
 * Remove button for Koito among them). Each page is opened as the TV shows it (the phone's pages in the TV build,
 * TV_APP true), the remote is pressed down from the top until the focus stops moving, and every button, chip, switch
 * and row on the page must have had the focus on the way: a control the remote can't reach can't be pressed.
 * A folded section is opened as the remote passes its heading, so what's inside counts too.
 */
@RunWith(AndroidJUnit4::class)
class TvRemoteSweepTest {
    // The newer rule: a page's own work is posted on the main thread, as in the app. The older one ran it at once, on
    // whatever thread it came back on: a row handed the focus on within the key press, and a list that was read in the
    // background could change in the middle of its layout.
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val graph get() = (instrumentation.targetContext.applicationContext as SiansaApp).graph

    @Before
    fun setUp() {
        // A server, Last.fm signed in and a Koito set, so every button of those pages shows (Sign out, Remove…).
        val s = graph.settings.current
        graph.settings.save(
            s.copy(
                navidromeUrl = "http://10.0.2.2:1", navidromeUser = "sweep", navidromePassword = "sweep",
                lastFmSession = "session", lastFmUser = "sweep", lastFmApiKey = "key", lastFmSecret = "secret",
                listenBrainzUrl = "http://10.0.2.2:2", listenBrainzToken = "token", listenBrainzEnabled = true,
                logging = true,
            ),
        )
    }

    private fun page(content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalGraph provides graph) {
                SiansaTheme(ThemeChoice(mode = ThemeMode.DARK)) {
                    val nav = rememberNavController()
                    CompositionLocalProvider(LocalNav provides nav, LocalSnack provides SnackbarHostState()) {
                        TvSurface { content() }
                    }
                }
            }
        }
        compose.waitForIdle()
        instrumentation.setInTouchMode(false)
        compose.waitForIdle()
    }

    private fun press(keyCode: Int) {
        instrumentation.sendKeyDownUpSync(keyCode)
        compose.waitForIdle()
    }

    /** A node's own words and its children's (a row that the remote stops on holds its button's words in a child). */
    private fun wordsOf(node: SemanticsNode): List<String> = buildList {
        fun add(n: SemanticsNode) {
            n.config.getOrNull(SemanticsProperties.Text)?.forEach { add(it.text) }
            n.config.getOrNull(SemanticsProperties.ContentDescription)?.forEach { add(it) }
            n.config.getOrNull(SemanticsProperties.EditableText)?.let { add(it.text) }
            n.children.forEach { add(it) }
        }
        add(node)
    }

    /** The focused node, after the focus has settled (a row passes it on into itself a frame later). */
    private fun focused(): SemanticsNode? {
        android.os.SystemClock.sleep(150)
        compose.waitForIdle()
        return compose.onAllNodes(isFocused()).fetchSemanticsNodes().firstOrNull()
    }

    /** Where the control with [words] is now (the one nearest to where it was, when there are several alike). */
    private fun nowAt(words: String, was: androidx.compose.ui.geometry.Rect): androidx.compose.ui.geometry.Rect =
        compose.onAllNodes(hasClickAction() or isFocusable()).fetchSemanticsNodes()
            .filter { label(it) == words }
            .minByOrNull { kotlin.math.abs(it.boundsInRoot.left - was.left) + kotlin.math.abs(it.boundsInRoot.top - was.top) }
            ?.boundsInRoot ?: was

    /** Puts the focus back on the control at [bounds] (the row a left or right press just left). */
    private fun refocus(bounds: androidx.compose.ui.geometry.Rect) {
        runCatching {
            // The one that takes focus: a folded card's frame has the same bounds as its heading and takes none.
            compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.RequestFocus) and SemanticsMatcher("at $bounds") { it.boundsInRoot == bounds })
                .onFirst().requestFocus()
        }
        compose.waitForIdle()
    }

    private fun label(node: SemanticsNode): String =
        wordsOf(node).joinToString(" | ").ifBlank { node.config.getOrNull(SemanticsProperties.TestTag) ?: "(no words)" }

    /**
     * Presses down until the focus stops moving, and along each row it lands in presses right to the row's end (chips,
     * buttons side by side), as the remote is used; the words of every control the focus was on, and the path it took.
     */
    private fun sweep(path: MutableList<String>): Set<String> {
        val reached = LinkedHashSet<String>()
        var last: Pair<String, androidx.compose.ui.geometry.Rect>? = null
        var still = 0
        // Where the page puts the remote first (the user in use on the hub) counts before any press.
        focused()?.let { reached += wordsOf(it); path += label(it) + " @${it.boundsInRoot.top.toInt()} (first)" }
        repeat(120) {
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            var node = focused() ?: run { path += "(nothing focused)"; return@repeat }
            val here = label(node) to node.boundsInRoot
            reached += wordsOf(node)
            if (here == last) {
                still++
                if (still >= 3) {
                    // What the remote never got to, by position, so a stall can be traced.
                    val below = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
                        .filter { it.boundsInRoot.top > node.boundsInRoot.bottom }
                        .sortedBy { it.boundsInRoot.top }
                    path += "(stopped; below: " + below.take(5).joinToString("; ") { label(it) + " @" + it.boundsInRoot.top.toInt() } + ")"
                    return reached
                }
            } else {
                still = 0
                path += here.first + " @${node.boundsInRoot.top.toInt()}"
            }
            last = here
            // Along the row, as the remote is used: left to its start, then right to its end. A press that lands on
            // another line (the Back arrow above the first row, say) is undone by putting the focus back on the row,
            // so the sweep carries on down from where it was rather than circling.
            for (key in intArrayOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)) {
                val arrow = if (key == KeyEvent.KEYCODE_DPAD_LEFT) "← " else "→ "
                var row = node.boundsInRoot
                var rowLabel = label(node)
                var steps = 0
                while (steps++ < 30) {
                    press(key)
                    val next = focused() ?: break
                    if (next.boundsInRoot == row) break
                    // The page may have scrolled to show what the focus landed on: the row is measured where it is now.
                    row = nowAt(rowLabel, row)
                    if (kotlin.math.abs(next.boundsInRoot.top - row.top) > 8f) {
                        path += "($arrow${label(next)}, back)"
                        refocus(row)
                        break
                    }
                    reached += wordsOf(next)
                    path += arrow + label(next)
                    node = next
                    row = next.boundsInRoot
                    rowLabel = label(next)
                }
            }
            // A folded section (its heading ends in -header, its body in -body): opened, so its controls count.
            val tag = node.config.getOrNull(SemanticsProperties.TestTag)
            if (tag != null && tag.endsWith("-header")) {
                val body = tag.removeSuffix("-header") + "-body"
                if (compose.onAllNodesWithTag(body).fetchSemanticsNodes().isEmpty()) {
                    press(KeyEvent.KEYCODE_DPAD_CENTER)
                    val opened = compose.onAllNodesWithTag(body).fetchSemanticsNodes().isNotEmpty()
                    path += if (opened) "(opened $body)" else "($body didn't open on OK; focus now on ${focused()?.let(::label)})"
                    if (!opened) {
                        press(KeyEvent.KEYCODE_ENTER)
                        path += if (compose.onAllNodesWithTag(body).fetchSemanticsNodes().isNotEmpty()) "(opened on Enter)" else "(nor on Enter)"
                    }
                }
            }
        }
        return reached
    }

    /** Every control on the page (a click or toggle action and some words) that the sweep never had the focus on. */
    private fun missed(reached: Set<String>): List<String> {
        // A control that's greyed out (the only source's switch, which can't hide it) takes no focus, rightly.
        val controls = compose.onAllNodes(
            (hasClickAction() or SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)) and androidx.compose.ui.test.isEnabled(),
        ).fetchSemanticsNodes()
        return controls.mapNotNull { node ->
            val words = wordsOf(node).filter { it.isNotBlank() }
            if (words.isEmpty()) return@mapNotNull null
            if (words.any { it in reached }) null else words.joinToString(" | ")
        }.distinct()
    }

    private fun check(name: String, content: @Composable () -> Unit) {
        page(content)
        val path = mutableListOf<String>()
        val reached = sweep(path)
        val missed = missed(reached)
        println("Sweep $name: reached ${reached.size} controls; missed: ${missed.ifEmpty { listOf("none") }}")
        println("Sweep $name path: ${path.joinToString(" → ")}")
        assertTrue("$name: the remote never reaches ${missed.joinToString("; ")}", missed.isEmpty())
    }

    @Test fun settingsHub() = check("Settings") { TvSettingsHub() }
    @Test fun passthrough() = check("Audio passthrough") { TvPassthrough() }
    // Typing the login in: each kind of server, each box and both buttons.
    // The remote starts in the row of kinds, which the way down leaves at once, so the kinds are gone along first.
    @Test fun typedSignIn() {
        page { TypedSignIn(onBack = {}) }
        val kinds = app.siansa.net.SourceKind.entries.flatMap { _ ->
            focused()?.let(::wordsOf).orEmpty().also { press(KeyEvent.KEYCODE_DPAD_RIGHT) }
        }
        val path = mutableListOf<String>()
        val missed = missed(kinds.toSet() + sweep(path))
        assertTrue("Type it in instead: the remote never reaches ${missed.joinToString("; ")}, on its way ${path.joinToString(" → ")}", missed.isEmpty())
    }

    @Test fun okPicksTheKindOfServerToSignInTo() {
        page { TypedSignIn(onBack = {}) }
        val kinds = app.siansa.net.SourceKind.entries
        fun picked() = kinds.filter { k ->
            compose.onNodeWithTag("tvKind-${k.name}").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Selected) == true
        }
        assertTrue("The remote starts on the first kind", focused()?.let { kinds.first().label in wordsOf(it) } == true)
        for (kind in kinds) {
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertTrue("OK picks ${kind.label} alone, was ${picked()}", picked() == listOf(kind))
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
        }
    }

    @Test fun sources() = check("Sources") { TvSources() }
    // Scrobbling has no row on the TV (issue #1686), but Services opens it for Last.fm and ListenBrainz.
    @Test fun scrobbling() = check(app.siansa.ui.SettingsTiles.SCROBBLING.title) { app.siansa.ui.ScrobblingScreen(LocalNav.current) }
    @Test fun sound() = check(app.siansa.ui.SettingsTiles.PLAYBACK.title) { app.siansa.ui.CrossfadeScreen(LocalNav.current) }
    @Test fun streaming() = check(app.siansa.ui.SettingsTiles.STORAGE.title) { app.siansa.ui.StreamingDataScreen(LocalNav.current) }
    @Test fun database() = check("Database") { app.siansa.ui.DatabaseScreen(LocalNav.current) }
    @Test fun connections() = check(app.siansa.ui.SettingsTiles.SERVER.title) { app.siansa.ui.ConnectionsHub(LocalNav.current) }
    @Test fun services() = check(app.siansa.ui.SettingsTiles.SERVICES.title) { app.siansa.ui.ServicesScreen(LocalNav.current) }
    @Test fun sync() = check("Library sync") { app.siansa.ui.SyncScreen(LocalNav.current) }
    @Test fun report() = check("Report or suggest") { app.siansa.ui.ProblemReportScreen(LocalNav.current) }
    @Test fun myReports() = check("Your reports") {
        app.siansa.ui.MyReportsBody(
            listOf(app.siansa.log.MyReport("r1", app.siansa.log.ReportKind.IDEA, "Words", 0, app.siansa.log.ReportStatus.FIXED, "2.1.0")),
            app.siansa.ui.MyReportsState.IDLE,
        )
    }
    @Test fun logs() = check("Show the log") { TvLog() }
    @Test fun arrangeHome() = check("Arrange Home") { TvArrangeHome() }
    // The colour of Home's cards there, opened: the swatches, the slider and the button for the rows with one of their own.
    @Test fun cardsColour() = check("Cards' colour") {
        app.siansa.ui.HomeColourPart(app.siansa.data.PictureColours.COVERS, 60, {}, {}, apart = 2, opened = true)
    }
    // The phone's pages the TV opens for #895: a listening report (the Library). No Discover (issue #1684).
    @Test fun help() = check(app.siansa.ui.SettingsTiles.HELP.title) { app.siansa.ui.HelpScreen(LocalNav.current) }
    @Test fun listeningReport() = check("Your listening report") { app.siansa.ui.ReportScreen(LocalNav.current, "month") }

    /**
     * The TV's own log page: the remote starts on Clear, OK clears the log, and stepping down through a long log doesn't lose it.
     */
    @Test fun okOnClearClearsTheLog() {
        app.siansa.log.AppLog.setEnabled(true)
        repeat(300) { app.siansa.log.AppLog.i("Sweep", "A line of the log, number $it, to be cleared") }
        page { TvLog() }
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("tvLogBlock").fetchSemanticsNodes().isNotEmpty() }
        val first = focused()
        assertTrue("The remote starts on Clear the log, was on ${first?.let(::label)}", first != null && "Clear the log" in wordsOf(first))
        // Along the row and back: the buttons are reached with left and right.
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue("Right goes to Everything", focused()?.let { "Everything" in wordsOf(it) } == true)
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        // Down into the log and back up: a block of lines each press, and the buttons are still there to go back to.
        repeat(5) { press(KeyEvent.KEYCODE_DPAD_DOWN) }
        assertTrue("Down steps through the log's blocks", focused()?.config?.getOrNull(SemanticsProperties.TestTag) == "tvLogBlock")
        repeat(8) { press(KeyEvent.KEYCODE_DPAD_UP) }
        assertTrue("Up comes back to the buttons", focused()?.let { "Clear the log" in wordsOf(it) } == true)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("tvLogBlock").fetchSemanticsNodes().sumOf { wordsOf(it).count { w -> "to be cleared" in w } } == 0
        }
    }

    /**
     * Where the remote starts is set once (going right along Today's mixes, Home jumped to its top):
     * the button it starts on is in a list, and when it scrolled out of sight and back it took the focus again.
     */
    @Test fun aStartButtonScrolledBackIntoSightDoesntTakeTheFocus() {
        page {
            TvPage {
                androidx.compose.foundation.lazy.LazyColumn {
                    item { TvButton("Start here", null, onClick = {}, modifier = Modifier.initialFocus()) }
                    items(40) { TvSettingRow("Row ${it + 1}", null, onClick = {}) }
                }
            }
        }
        assertTrue("The remote starts on the button", focused()?.let { "Start here" in wordsOf(it) } == true)
        repeat(30) { press(KeyEvent.KEYCODE_DPAD_DOWN) }
        assertTrue("Down went through the rows", focused()?.let { "Row 30" in wordsOf(it) } == true)
        assertTrue("The start button is out of sight", compose.onAllNodes(androidx.compose.ui.test.hasText("Start here")).fetchSemanticsNodes().isEmpty())
        // Up until it's composed again, a row short of it: it mustn't pull the focus to itself.
        var steps = 0
        while (compose.onAllNodes(androidx.compose.ui.test.hasText("Start here")).fetchSemanticsNodes().isEmpty() && steps++ < 40) press(KeyEvent.KEYCODE_DPAD_UP)
        val on = focused()?.let(::label).orEmpty()
        assertTrue("The start button took the focus as it came back into sight (focus on: $on)", on.startsWith("Row "))
    }

    /**
     * Home's rows (going right along Today's mixes, the focus jumped to the top of Home): right
     * along a row of wide cards that scrolls stays in that row to its last card, and stops there, with a bar of pills
     * above it and a row of covers below it that reach further right.
     */
    @Test fun rightAlongARowStaysInTheRow() {
        fun genres(prefix: String, n: Int) = (1..n).map { TvItem.OfGenre(app.siansa.data.Genre("$prefix $it", it)) }
        page {
            androidx.compose.foundation.lazy.LazyColumn {
                item {
                    TvPillBar {
                        items(6) { TvButton("Pill ${it + 1}", null, quiet = true, onClick = {}) }
                    }
                }
                item { TvItemRow(TvRow("Today's mixes", genres("Mix", 8), landscape = true)) }
                item { TvItemRow(TvRow("Genres", genres("Genre", 12))) }
            }
        }
        val start = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.RequestFocus)).fetchSemanticsNodes()
            .first { "Mix 1" in wordsOf(it) }
        refocus(start.boundsInRoot)
        assertTrue("The row's first card takes the focus", focused()?.let { "Mix 1" in wordsOf(it) } == true)
        val seen = ArrayList<String>()
        repeat(10) {
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
            seen += focused()?.let(::label) ?: "(nothing)"
        }
        println("Row sweep: ${seen.joinToString(" → ")}")
        assertTrue("Right left the row: ${seen.joinToString(" → ")}", seen.all { "Mix " in it })
        assertTrue("Right never reached the row's last card: ${seen.joinToString(" → ")}", "Mix 8" in seen.last())
        // And left all the way back stays in it too.
        repeat(10) { press(KeyEvent.KEYCODE_DPAD_LEFT) }
        assertTrue("Left left the row", focused()?.let { "Mix 1" in wordsOf(it) } == true)
    }
    @Test fun about() = check("About") { app.siansa.ui.AboutScreen(LocalNav.current) }

    private fun focusedTag(): String? = focused()?.config?.getOrNull(SemanticsProperties.TestTag)

    /** Presses down until the control tagged [tag] has the focus. */
    private fun downTo(tag: String) {
        var steps = 0
        while (focusedTag() != tag && steps++ < 30) press(KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue("Down never reached $tag (focus on: ${focused()?.let(::label)})", focusedTag() == tag)
    }

    /**
     * Playback's chips and sliders answer the remote at once (issue #1707): down lands on a chip itself, not on its row, so right goes to the
     * next one and OK picks it; and right and left on a slider move it, without OK first.
     */
    @Test fun playbackChipsAndSlidersNeedNoOkFirst() {
        val s = graph.settings.current
        graph.settings.save(s.copy(transcodeWifiKbps = 0, preloadWifi = 1))
        page { app.siansa.ui.CrossfadeScreen(LocalNav.current) }
        downTo("quality-wifi-0")
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertTrue("Right goes to the next chip (focus on: ${focused()?.let(::label)})", focusedTag() == "quality-wifi-96")
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.waitUntil(5_000) { graph.settings.current.transcodeWifiKbps == 96 }
        downTo("preload-wifiSlider")
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        compose.waitUntil(5_000) { graph.settings.current.preloadWifi == 2 }
        assertTrue("Right keeps the focus on the slider (focus on: ${focused()?.let(::label)})", focusedTag() == "preload-wifiSlider")
        press(KeyEvent.KEYCODE_DPAD_LEFT)
        compose.waitUntil(5_000) { graph.settings.current.preloadWifi == 1 }
        assertTrue("Left keeps the focus on the slider", focusedTag() == "preload-wifiSlider")
    }

    /**
     * Home with something in Shortcuts (issue #1664): its row's key was "quick", the same as the pill bar's, and Home
     * stopped the app as soon as it was read. The sweep's Home had no shortcuts, so it never saw it.
     */
    @Test fun homeWithAShortcutOpens() {
        graph.settings.setHomeHidden(emptySet())
        kotlinx.coroutines.runBlocking { graph.recentPlays.note("album/sweep-album", "Sweep album", null) }
        page { TvHome() }
        val shortcut = androidx.compose.ui.test.hasText("Sweep album", substring = true) or androidx.compose.ui.test.hasContentDescription("Sweep album", substring = true)
        compose.waitUntil(20_000) { compose.onAllNodes(shortcut, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        assertTrue("The pill bar is there beside the Shortcuts row", compose.onAllNodesWithTag("tvPillBar").fetchSemanticsNodes().isNotEmpty())
    }
}
