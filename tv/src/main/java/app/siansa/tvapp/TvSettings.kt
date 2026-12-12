package app.siansa.tvapp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PhotoSizeSelectLarge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.data.Users
import app.siansa.log.AppLog
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import app.siansa.playback.Passthrough
import app.siansa.playback.PassthroughMode
import app.siansa.playback.PassthroughRenderer
import app.siansa.ui.HubTile
import app.siansa.ui.LocalGraph
import app.siansa.ui.LocalNav
import app.siansa.ui.SettingsTiles
import app.siansa.ui.Space
import app.siansa.ui.syncSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The TV app's settings (issue #860): the phone's settings that matter on a TV, each opening the phone's own page for it
 * by the phone's own name ([SettingsTiles], issue #895), so the two never drift apart; and the TV's own (Open Now
 * playing). Left out by the owner (10 Dec): downloads, backups and the sleep timer; a TV has no mobile data, Android
 * Auto, mini player or nav bar. Kept simple (issue #1686; the owner, 11 Dec: "a simpler app thats easy to navigate and
 * use"): no Mixes, Discovery or Theme ([app.siansa.ui.OnTv]), and Audio passthrough on Playback. Scrobbling stays
 * (issue #1695), with Siansa Beats added from a QR code.
 */
@Composable
fun TvSettingsHub() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val progress by graph.sync.progress.collectAsStateWithLifecycle()
    val library by graph.library.status.collectAsStateWithLifecycle()
    var confirmSignOut by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val users = remember { Users.all(context) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = TV_EDGE).padding(top = Space.Small, bottom = Space.Large),
        verticalArrangement = Arrangement.spacedBy(Space.Section),
    ) {
        // Every server and user on this TV, as on the phone: OK switches (the app starts again as them). A new one signs
        // in with the code on the TV, like the first time, and keeps its own library and settings.
        Group("Servers and users") {
            for (u in users) {
                val active = u.id == Users.active
                TvSettingRow(
                    u.label,
                    when {
                        active -> "In use"
                        u.connected -> "Switch to this"
                        else -> "Not signed in yet: switch to sign in"
                    },
                    onClick = { if (!active) { AppLog.i("Tv", "Switching to user ${u.id + 1}"); Users.switchTo(context, u.id) } },
                    icon = if (active) Icons.Rounded.CheckCircle else Icons.Rounded.Person,
                    modifier = if (active) Modifier.initialFocus() else Modifier,
                )
            }
            TvSettingRow("Show music from", "Each user's music and libraries: show or hide them here, as in the phone's Sources",
                onClick = { nav.navigate(TvRoutes.SOURCES) }, icon = Icons.Rounded.LibraryMusic)
            TvSettingRow("Add a server or user", "Scan the code with your phone and pick what to add, or type one in. Each keeps its own library.", onClick = {
                val id = Users.add(context) { }
                AppLog.i("Tv", "Added user ${id + 1} on the TV")
                Users.switchTo(context, id)
            }, icon = Icons.Rounded.PersonAdd)
            TvPageRow(SettingsTiles.SERVER, "${AppLog.redact(settings.navidromeUrl)} · ${settings.navidromeUser.ifBlank { "API key" }}")
            // Siansa Beats isn't among them on the TV: it has its card below (issue #1699).
            TvPageRow(SettingsTiles.SERVICES, "AudioMuse, Last.fm, ListenBrainz, Audiobookshelf and more")
        }
        // Siansa Beats, a card of its own (issue #1699; the owner, 11 Dec: "remove it from services and let it have its own
        // card on tv app"): added from a QR code, with a switch for each thing it does here (issue #1695).
        Group("Siansa Beats") {
            TvSettingRow("Siansa Beats", tvBeatsLine(settings.beatsSetUp, settings.beatsKey.isNotBlank()),
                onClick = { nav.navigate(TvRoutes.BEATS_PAIR) }, icon = Icons.Rounded.GraphicEq, modifier = Modifier.testTag("tvBeats"))
        }
        // The phone's groups and pages, by the phone's own names (SettingsTiles, issue #895): renamed there, renamed here.
        Group(SettingsTiles.AUDIO) {
            TvSettingRow("Library sync", syncSummary(progress, library), onClick = { nav.navigate("sync") }, icon = Icons.Rounded.Sync)
            // Audio passthrough is on Playback (issue #1686), with the rest of how songs play.
            TvPageRow(SettingsTiles.PLAYBACK, "Audio passthrough, levelling, crossfades and the equaliser")
            // Back on the TV (issue #1695; the owner, 11 Dec: "I want the tv app still to scrobble"): Siansa Beats from a
            // QR code, Last.fm and ListenBrainz / Koito as boxes to fill in.
            TvPageRow(SettingsTiles.SCROBBLING, "Siansa Beats from a QR code, Last.fm and ListenBrainz / Koito")
        }
        Group(SettingsTiles.LOOK) {
            // The phone's Home page for the TV (issue #895): its notices and Arrange Home, on the TV itself.
            TvSettingRow(SettingsTiles.HOME.title, "Notices at the top, and the order, look, title and lines of Home's rows",
                onClick = { nav.navigate(TvRoutes.ARRANGE) }, icon = SettingsTiles.HOME.icon)
            // One size for the covers in every row and grid (issue #1687): Home, the Library, Search, an artist's releases.
            val coverSize by remember { TvPrefs.coverSize(context) }.collectAsStateWithLifecycle()
            var pickSize by remember { mutableStateOf(false) }
            TvSettingRow("Cover size", "${coverSize.label} · how big covers are in rows and in the Library", onClick = { pickSize = true },
                icon = Icons.Rounded.PhotoSizeSelectLarge, modifier = Modifier.testTag("tvCoverSize"))
            if (pickSize) {
                TvChoices("Cover size", CoverSize.entries.map { size ->
                    coverSizeChoice(size, coverSize) to {
                        TvPrefs.setCoverSize(context, size)
                        AppLog.i("Tv", "Cover size: ${size.label} (${size.across} across)")
                    }
                }, onDismiss = { pickSize = false })
            }
        }
        Group(SettingsTiles.SUPPORT) {
            // The phone's Help page (issue #895): Report a problem, debug logs, full requests and the log (the TV's own).
            TvPageRow(SettingsTiles.HELP, "Report a problem, debug logs and the log")
            TvSettingRow("What's new", null, onClick = { nav.navigate("settings/whatsnew") }, icon = Icons.Rounded.NewReleases)
            TvPageRow(SettingsTiles.ABOUT, null)
        }
        Group("This TV") {
            // Streaming quality is on the Storage page (the owner, 13 Nov), as on the phone.
            TvPageRow(SettingsTiles.STORAGE, "Streaming quality: " + if (settings.transcodeWifiKbps > 0) "Opus ${settings.transcodeWifiKbps} kbit/s" else "original files")
            var opens by remember { mutableStateOf(TvPrefs.opensPlayer(context)) }
            TvSwitchRow("Open Now playing when a song starts", "Picking a song, an album or a radio goes straight to the player.", on = opens, onChange = { on ->
                opens = on
                TvPrefs.setOpensPlayer(context, on)
                AppLog.i("Tv", "Open Now playing when a song starts: $on")
            })
            if (!confirmSignOut) {
                TvSettingRow("Sign out", "Sign this TV out of your server. Your phone stays signed in.", onClick = { confirmSignOut = true },
                    icon = Icons.AutoMirrored.Rounded.Logout)
            } else {
                Text("Sign out of this server on the TV? Your phone stays signed in.", style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(Space.Page)) {
                    TvButton("Sign out", Icons.AutoMirrored.Rounded.Logout, strong = true, onClick = {
                        graph.player.stop()
                        graph.settings.save(graph.settings.current.copy(navidromePassword = "", navidromeApiKey = "", navidromeUser = ""))
                        AppLog.i("Tv", "Signed out on the TV")
                        confirmSignOut = false
                    })
                    TvButton("Cancel", null, onClick = { confirmSignOut = false })
                }
            }
        }
    }
}

/** Siansa Beats' row in Settings: set up and added, set up only, or not set up (issue #1695). */
internal fun tvBeatsLine(setUp: Boolean, hasKey: Boolean): String = when {
    !setUp -> "Not set up: add this TV with a code for your phone"
    hasKey -> "Added · what it does on this TV"
    else -> "Set up · add this TV with a code for your phone, and what it does here"
}

/** A cover size as a choice: its name and how many fit across, the one in use said so. */
internal fun coverSizeChoice(size: CoverSize, now: CoverSize): String =
    "${size.label} · ${size.across} across" + if (size == now) " · in use" else ""

/**
 * Whose music shows on the TV, and which of their libraries (music folders): the phone's Sources panel (Home's menu
 * there), the same switches and the same rules.
 */
@Composable
fun TvSources() {
    Column(Modifier.fillMaxSize().padding(horizontal = TV_EDGE), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
        Text("Show music from", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
        Note("Pick whose music shows here, and which of their libraries. The user in use keeps their own settings and history.")
        app.siansa.ui.SourcesPanel(Modifier.fillMaxSize())
    }
}

/** Audio passthrough (issue #860): Dolby and DTS music sent unchanged to the AV receiver. */
@Composable
fun TvPassthrough() {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    // What the receiver takes, asked when the page opens (switching the receiver on changes it).
    val takes by produceState<List<String>?>(null) {
        value = withContext(Dispatchers.Default) {
            Passthrough.bitstreamMimes.filter { runCatching { PassthroughRenderer.outputTakes(context, it) }.getOrDefault(false) }
                .map { Passthrough.name(it) }.distinct()
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = TV_EDGE).padding(bottom = Space.Large),
        verticalArrangement = Arrangement.spacedBy(Space.Page),
    ) {
        Text("Audio passthrough", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
        Note(
            "Dolby and DTS music goes unchanged to your AV receiver or soundbar, which plays it (Dolby Atmos included). " +
                "These songs play without crossfades, DJ blends, levelling, the equaliser or Siansa's volume. Other music plays as usual.",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Space.Page)) {
            for (mode in PassthroughMode.entries) {
                TvButton(mode.label, null, strong = settings.audioPassthrough == mode, onClick = {
                    if (settings.audioPassthrough != mode) {
                        graph.settings.setAudioPassthrough(mode)
                        AppLog.i("Settings", "Audio passthrough: ${mode.label}")
                    }
                })
            }
        }
        val list = takes
        Note(
            when {
                list == null -> "Asking the TV what your receiver takes…"
                list.isEmpty() -> "Your TV doesn't report a receiver that takes Dolby or DTS right now. Check it's switched on and connected over HDMI (eARC or ARC). " +
                    "Dolby and DTS songs are decoded on the TV meanwhile, in stereo."
                else -> "Your receiver takes: ${list.joinToString(", ")}."
            },
        )
        Passthrough.failed?.let { why ->
            Note("Passthrough stopped working earlier, so Dolby and DTS songs are decoded on the TV until Siansa is opened again ($why). Report a problem to send the log.")
        }
    }
}

/**
 * The log on the TV (the owner, 14 Nov: on the phone's page here the remote couldn't press Clear, and each press froze
 * the TV while it looked through hundreds of lines for something to land on). The TV's own page: Clear, what to show
 * and Refresh as the TV's buttons in one row, and the log in blocks the remote steps through, newest first. Nothing to
 * copy or save: a TV has no clipboard to paste from, and its log goes in a report (Settings › Report a problem).
 */
@Composable
fun TvLog() {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    var refresh by remember { mutableStateOf(0) }
    var problemsOnly by remember { mutableStateOf(false) }
    val entries by produceState<List<app.siansa.log.LogEntry>?>(null, refresh, settings.logging) {
        value = withContext(Dispatchers.IO) { app.siansa.log.logEntries(AppLog.tail(LOG_LINES_READ)) }
    }
    val all = entries.orEmpty()
    val blocks = remember(all, problemsOnly) { logBlocks(all, problemsOnly) }
    val problems = all.count { it.problem }
    androidx.compose.foundation.lazy.LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = TV_EDGE, end = TV_EDGE, bottom = Space.Large),
        verticalArrangement = Arrangement.spacedBy(Space.Small),
    ) {
        item("title") {
            Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                Text("The log", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
                Note(
                    if (settings.logging) "What the TV app did, newest first. To send it, use Report a problem in Settings."
                    else "Debug logs are off: nothing is recorded. Switch them on in Settings › Help.",
                )
            }
        }
        item("buttons") {
            Row(Modifier.tvRow().padding(vertical = Space.Small).testTag("tvLogButtons"), horizontalArrangement = Arrangement.spacedBy(Space.Page)) {
                TvButton("Clear the log", Icons.Rounded.Delete, modifier = Modifier.initialFocus().testTag("tvLogClear"), onClick = {
                    AppLog.clear()
                    AppLog.i("Help", "Log cleared (TV)")
                    refresh++
                })
                TvButton("Everything", null, strong = !problemsOnly, onClick = { problemsOnly = false })
                TvButton("Problems ($problems)", null, strong = problemsOnly, onClick = { problemsOnly = true })
                TvButton("Refresh", Icons.Rounded.Sync, onClick = { refresh++ })
            }
        }
        if (entries != null && blocks.isEmpty()) {
            item("empty") { Note(if (problemsOnly) "No errors or warnings in the log." else "Nothing logged yet.") }
        }
        items(blocks.size, key = { it }) { at ->
            val shape = androidx.compose.foundation.shape.RoundedCornerShape(Space.Small)
            Column(Modifier.fillMaxWidth().tvFocus(shape, onClick = {}, grow = 1f).padding(Space.Small).testTag("tvLogBlock")) {
                for (line in blocks[at]) {
                    Text(
                        line,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = LOG_LINE_ROWS,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        color = when {
                            " E/" in line -> MaterialTheme.colorScheme.error
                            " W/" in line -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

/**
 * The log as the TV shows it: whole entries, newest first (errors and warnings alone with [problemsOnly]), their lines
 * in blocks of [perBlock] that the remote steps through one at a time.
 */
internal fun logBlocks(entries: List<app.siansa.log.LogEntry>, problemsOnly: Boolean, perBlock: Int = LOG_BLOCK_LINES): List<List<String>> =
    (if (problemsOnly) entries.filter { it.problem } else entries.takeLast(LOG_ENTRIES_SHOWN))
        .asReversed()
        .flatMap { it.lines.take(LOG_ENTRY_LINES) }
        .chunked(perBlock)

/** How much of the log the TV's page reads and shows: enough to see what just happened. */
private const val LOG_LINES_READ = 3000
private const val LOG_ENTRIES_SHOWN = 400
/** An entry's first lines: an error's message and the top of its stack trace, not all forty lines of it. */
private const val LOG_ENTRY_LINES = 8
private const val LOG_BLOCK_LINES = 10
/** A long line (a request's address) wraps this far, then ends in "…". */
private const val LOG_LINE_ROWS = 2

/** A row for one of the phone's Settings pages: its name, icon and page from [SettingsTiles], so the TV can't drift. */
@Composable
private fun TvPageRow(page: HubTile, about: String?) {
    val nav = LocalNav.current
    TvSettingRow(page.title, about, onClick = { nav.navigate(page.route) }, icon = page.icon)
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    // As wide as the other pages (issue #895: it stopped short of the right edge); the notes keep a reading width.
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(bottom = Space.Tight))
        content()
    }
}

@Composable
internal fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.widthIn(max = TEXT_WIDTH))
}

private val TEXT_WIDTH = 860.dp
