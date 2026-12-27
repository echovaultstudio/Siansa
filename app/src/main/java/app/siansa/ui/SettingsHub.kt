package app.siansa.ui

import app.siansa.net.phoneAlone
import app.siansa.net.soundSetUp
import app.siansa.net.soundReady
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.siansa.data.AppSettings
import app.siansa.data.Service
import app.siansa.data.UserEntry
import app.siansa.data.Users
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Home
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.rounded.Dashboard
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import app.siansa.mix.ContinuousMode
import app.siansa.mix.RadioDrift
import app.siansa.playback.Preload
import androidx.compose.ui.platform.LocalContext
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.covers.CoverStore
import app.siansa.data.ReplayGainMode
import app.siansa.data.SyncPhase
import app.siansa.log.AppLog
import app.siansa.playback.CrossfadeMode
import app.siansa.playback.EqSettings
import app.siansa.playback.LoudnessSource
import app.siansa.playback.measurer
import app.siansa.log.logForClipboard
import app.siansa.log.problemsForClipboard
import app.siansa.log.logEntries
import app.siansa.log.testCrash
import coil3.SingletonImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

/**
 * Settings start page (issue #780 before; regrouped by what they do): you and your
 * server first, then the services with a dot each, then twelve pages in four groups (four, two, four, two), so the grid
 * is always even. Nothing on the top panel has an arrow:
 * the whole card is the tap. A service switched off under Services isn't shown. A search box finds any setting.
 */
@Composable
fun SettingsHub(nav: NavController) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val library by graph.library.status.collectAsStateWithLifecycle()
    val progress by graph.sync.progress.collectAsStateWithLifecycle()
    val health by ServiceHealth.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { ServiceHealth.refreshInBackground(graph) }
    val users = remember(settings.navidromeUrl, settings.navidromeUser) { Users.all(context) }
    Screen(title = "Settings", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(Space.Medium),
        ) {
            SearchBox(nav)
            YouCard(settings, users, library, progress, health[ServiceHealth.SERVER]) { nav.navigate("settings/connections") }
            // A service's tile opens that service's own settings (it opened the list of all of them,
            // at its top); Manage opens the list.
            ServicesCard(settings, health, onService = { nav.navigate(it.settingsRoute) }) { nav.navigate("settings/services") }
            // Grouped by what they do, each setting in one place.
            HubGroupLabel(SettingsTiles.AUDIO, Modifier.padding(top = Space.Small))
            HubTiles(listOf(SettingsTiles.PLAYBACK, SettingsTiles.MIXES, SettingsTiles.DISCOVERY, SettingsTiles.SCROBBLING)) { nav.navigate(it) }
            HubGroupLabel(SettingsTiles.PHONE, Modifier.padding(top = Space.Small))
            HubTiles(listOf(SettingsTiles.STORAGE, SettingsTiles.BACKUP)) { nav.navigate(it) }
            HubGroupLabel(SettingsTiles.LOOK, Modifier.padding(top = Space.Small))
            HubTiles(listOf(SettingsTiles.DESIGN_LAB, SettingsTiles.HOME, SettingsTiles.PLAYER, SettingsTiles.NAVIGATION)) { nav.navigate(it) }
            HubGroupLabel(SettingsTiles.SUPPORT, Modifier.padding(top = Space.Small))
            HubTiles(listOf(SettingsTiles.HELP, SettingsTiles.ABOUT)) { nav.navigate(it) }
        }
    }
}

/** The box at the top of Settings: tap it and the search page opens with the keyboard up. */
@Composable
private fun SearchBox(nav: NavController) {
    Surface(
        color = glassBoxFill,
        shape = CircleShape,
        modifier = Modifier.fillMaxWidth().glassBoxEdge(CircleShape).clickable(onClickLabel = "Find a setting") { nav.navigate("settings/find") }.testTag("hubSearch"),
    ) {
        Row(Modifier.padding(horizontal = Space.Page, vertical = Space.Medium), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
            Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Find a setting", style = TextStyles.Body, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * The top of Settings' first line: who's signed in, then the kind of server in its own colour ([colour], issue #1680).
 */
internal fun youCardTitle(name: String, kind: app.siansa.net.SourceKind, colour: androidx.compose.ui.graphics.Color): androidx.compose.ui.text.AnnotatedString =
    androidx.compose.ui.text.buildAnnotatedString {
        append("$name · ")
        pushStyle(androidx.compose.ui.text.SpanStyle(color = colour))
        append(kind.label)
        pop()
    }

/** Who's signed in, on what, with how much music, and the other logins: tap it for Connections. */
@Composable
internal fun YouCard(
    s: AppSettings,
    users: List<UserEntry>,
    library: app.siansa.data.LibraryStatus?,
    progress: app.siansa.data.SyncProgress,
    server: ServiceCheck?,
    onClick: () -> Unit,
) {
    // No server set up yet: say so and offer to add one, rather than a login and a kind of server that aren't there.
    if (!s.navidromeReady) {
        NoServerCard(onClick)
        return
    }
    val name = s.navidromeUser.ifBlank { "API key" }
    val others = users.filter { it.id != Users.active }
    var picking by remember { mutableStateOf(false) }
    if (picking) {
        val settings = LocalGraph.current.settings
        YourPictureSheet(s, name, onSave = { settings.setPicture(it.colour, it.letters, it.photo) }, onDismiss = { picking = false })
    }
    Surface(
        color = glassBoxFill,
        shape = glassCardShape,
        modifier = Modifier.fillMaxWidth().glassBoxEdge(glassCardShape).clickable(onClickLabel = "Open Connections", onClick = onClick).testTag("hubYou"),
    ) {
        Row(Modifier.padding(Space.Page), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
            // This login's picture: tap it to change it (the only place it's changed); the rest of the card opens Connections.
            EditablePicture(s, 52.dp, name = name) { picking = true }  // spacing: exact
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                    // The kind of server in its own colour, as in Your server.
                    Text(youCardTitle(name, s.sourceKind, serverColour(s.sourceKind)), style = TextStyles.Heading, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    ServiceDot(if (s.navidromeReady) server?.ok else null)
                }
                Text(
                    listOfNotNull(library?.let { "${"%,d".format(it.songs)} songs" }, syncSummary(progress, library).replaceFirstChar { it.lowercase() })
                        .joinToString(" · "),
                    style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (others.isNotEmpty()) Text(
                    "${others.size} more ${if (others.size == 1) "login" else "logins"}: " + others.joinToString { it.serverName?.takeIf { n -> n.isNotBlank() } ?: it.label },
                    style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The top of Settings before any music server is set up: a tap opens the kinds of server to add. */
@Composable
internal fun NoServerCard(onClick: () -> Unit) {
    Surface(
        color = glassBoxFill,
        shape = glassCardShape,
        modifier = Modifier.fillMaxWidth().glassBoxEdge(glassCardShape)
            .clickable(onClickLabel = "Add a music server", onClick = onClick).testTag("hubNoServer"),
    ) {
        Row(Modifier.padding(Space.Page), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
            Box(Modifier.size(52.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {  // spacing: exact
                Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Column(Modifier.weight(1f)) {
                Text("No music server yet", style = TextStyles.Heading, fontWeight = FontWeight.Bold)
                Text("Add OpenSubsonic, Jellyfin or Emby to get started.", style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** The services that are on, two a row with a dot each (a lone last one spans the row), and Manage for the page. */
@Composable
internal fun ServicesCard(s: AppSettings, health: Map<String, ServiceCheck>, onService: (Service) -> Unit = {}, onOpen: () -> Unit) {
    val on = Service.entries.filter { Service.on(s, it) && Service.setUp(s, it) && !hiddenByBeats(s, it) }
    SettingsCard(tag = "hubServices") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            HubGroupLabel(SettingsTiles.SERVICES.title, Modifier.weight(1f))
            // As tall as the label's line, not a button's 40 dp: the card's top and bottom margins stay the same.
            TextButton(onClick = onOpen, contentPadding = PaddingValues(horizontal = Space.Small), modifier = Modifier.height(Space.Section).testTag("hubManage")) { Text("All services") }
        }
        if (on.isEmpty()) {
            Text("No service is on. Siansa works from your music server alone.", style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            // The rows a small step apart, like the page tiles below (the card's own gap is a step bigger).
            Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                on.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                        pair.forEach { service -> ServiceTile(service, health[service.id], Modifier.weight(1f)) { onService(service) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun ServiceTile(service: Service, check: ServiceCheck?, modifier: Modifier, onClick: () -> Unit) {
    Surface(color = glassBoxFill, shape = glassPieceShape, modifier = modifier.height(64.dp).glassBoxEdge(glassPieceShape).clickable(onClick = onClick).testTag("hubService-${service.id}")) {  // spacing: exact
        // The name on its own line, so "Audiobookshelf" fits; the dot beside the words it stands for, as on the Services page.
        Column(Modifier.fillMaxSize().padding(horizontal = Space.Medium), verticalArrangement = Arrangement.Center) {
            Text(beatsNamed(service.short), style = TextStyles.Detail, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                ServiceDot(check?.ok)
                Text(check?.words ?: "Checking…", style = TextStyles.Small.medium, color = if (check?.ok == false) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

data class HubTile(val icon: ImageVector, val title: String, val route: String)

/**
 * Settings' pages and groups, named once for the phone's Settings and the TV's (issue #895): the TV's rows were copies,
 * and kept the old names after the phone's became one word each (#1274). Each page's own title is the same word
 * (SettingsLayoutTest).
 */
object SettingsTiles {
    const val AUDIO = "Audio"
    const val PHONE = "Phone"
    const val LOOK = "Look"
    const val SUPPORT = "Support"

    val PLAYBACK = HubTile(Icons.Rounded.Equalizer, "Playback", "settings/sound")
    val MIXES = HubTile(Icons.Rounded.Schedule, "Mixes", "settings/radios")
    val DISCOVERY = HubTile(Icons.Rounded.Explore, "Discovery", "settings/discovery")
    val SCROBBLING = HubTile(Icons.Rounded.GraphicEq, "Scrobbling", "settings/scrobbling")
    val STORAGE = HubTile(Icons.Rounded.SwapVert, "Storage", "settings/streaming")
    val BACKUP = HubTile(Icons.Rounded.Backup, "Backup", "settings/backup")
    val HOME = HubTile(Icons.Rounded.Home, "Home", "settings/home")
    val DESIGN_LAB = HubTile(Icons.Rounded.Palette, "Design Lab", "settings/design-lab")
    val NAVIGATION = HubTile(Icons.Rounded.Dashboard, "Navigation", "settings/bottom-bar")
    val PLAYER = HubTile(Icons.Rounded.PhoneAndroid, "Player", "settings/now-playing")
    val HELP = HubTile(Icons.Rounded.BugReport, "Help", "settings/help")
    val ABOUT = HubTile(Icons.Rounded.Info, "About", "settings/about")

    /** The server and its logins (the card at the top of the phone's Settings opens it). */
    val SERVER = HubTile(Icons.Rounded.Dns, "Your server", "settings/connections")
    /** Every service, on or off (the phone's Services card, All services). */
    val SERVICES = HubTile(Icons.Rounded.Apps, "Services", "settings/services")
}

/** The pages, two a row, every tile the same height. */
@Composable
internal fun HubTiles(tiles: List<HubTile>, onOpen: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
        tiles.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                pair.forEach { tile ->
                    Surface(
                        color = glassBoxFill,
                        shape = glassCardShape,
                        modifier = Modifier.weight(1f).height(64.dp).glassBoxEdge(glassCardShape).clickable(onClickLabel = "Open ${tile.title}") { onOpen(tile.route) }.testTag("hubTile"),  // spacing: exact
                    ) {
                        Row(Modifier.padding(horizontal = Space.Medium), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
                            Icon(tile.icon, null, tint = MaterialTheme.colorScheme.primary)
                            Text(tile.title, style = TextStyles.Detail, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun HelpScreen(nav: NavController) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    Screen(title = "Help", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(SETTINGS_GROUP_GAP),
        ) {
            SettingsGroup("Something wrong, or an idea?", tag = "report") {
                HelpReports(
                    settings.sendCrashes, onReport = { nav.navigate("settings/report") }, onReports = { nav.navigate("settings/my-reports") },
                ) { on ->
                    graph.settings.setSendCrashes(on)
                    graph.crashes.setOn(on)
                    AppLog.i("Help", "Send crashes ${if (on) "on" else "off"}")
                }
                // Only in Siansa Dev: a real crash, to see that Send crashes works.
                if (app.siansa.BuildConfig.VERSION_NAME.endsWith("-dev")) {
                    ActionRow("Crash Siansa", "Crash", "helpCrash", kind = ActionKind.REMOVES, enabled = settings.sendCrashes, hint = "Only in Siansa Dev, to test Send crashes. Open Siansa again to send it.") {
                        // On the TV the whole row can be pressed, also while its button is off.
                        testCrash(settings.sendCrashes)
                    }
                }
            }
            // The log's switch once, and the log.
            SettingsGroup("Logs") {
                SwitchRow(
                    "Debug logs",
                    "Records what Siansa does, to trace problems. Nothing leaves the phone unless you send a report or share the log. Passwords, tokens and API keys are removed.",
                    settings.logging, tag = "helpDebugLogs",
                ) { on ->
                    graph.settings.setLogging(on)
                    AppLog.setEnabled(on)
                    AppLog.i("Help", "Debug logs ${if (on) "on" else "off"}")
                }
                // Each request in full is three lines (the log was huge minutes after switching it on).
                if (settings.logging) {
                    SwitchRow(
                        "Full requests", "Every request with its whole address and headers, and each cover. Only for a network problem: the log fills up fast.",
                        settings.logFullRequests, tag = "helpFullRequests",
                    ) { on ->
                        graph.settings.setLogFullRequests(on)
                        AppLog.fullRequests = on
                        AppLog.i("Help", "Full requests ${if (on) "on" else "off"}")
                    }
                }
                val logBytes by loadState("help-log-size") { withContext(Dispatchers.IO) { AppLog.sizeBytes() } }
                PageLink("Show the log", "Read, save, share or clear it", "helpLogs", value = logBytes.valueOrNull()?.takeIf { it > 0 }?.let { formatBytes(it) }) { nav.navigate("settings/logs") }
            }
            // The Bad blend button is with the blends it's about since 6 Dec.
            SettingsGroup("Related") {
                RelatedLink("Bad blend button", "Playback", "relatedBadBlend", nav, "settings/sound", "crossfade-dj-blends")
            }
        }
    }
}

/** What Send crashes sends and what it never does: under its switch, and on the setup's page that asks. */
internal const val SEND_CRASHES_WORDS =
    "If Siansa crashes or freezes, or a song, sync or download fails, it tells the Siansa team what broke, with the app and Android version, your device's model, the kind of music server and a random ID. Never your name, your music or your server's address."

/** Help's first group: writing to the Siansa team, what became of it, and whether crashes are sent (off until switched on). */
@Composable
internal fun HelpReports(sendCrashes: Boolean, onReport: () -> Unit = {}, onReports: () -> Unit = {}, onSendCrashes: (Boolean) -> Unit = {}) {
    Hint("For a problem:\n1. Turn on debug logs below.\n2. Make the problem happen a few times.\n3. Send a report: the log goes with it.\n\nFor an idea or feedback, just write. No log is sent.")
    ActionRow("Report or suggest", "Write", "helpReport", kind = ActionKind.SAVES) { onReport() }
    PageLink("Your reports", "What you sent, and what became of it", "helpMyReports") { onReports() }
    SwitchRow(
        "Send crashes",
        SEND_CRASHES_WORDS,
        sendCrashes, tag = "helpSendCrashes", onChange = onSendCrashes,
    )
}

/**
 * A page's last group, Related: what people look for here but lives on another page ([page]), opened at its group
 * ([section], lit for a moment as a search result is).
 */
@Composable
internal fun RelatedLink(title: String, page: String, tag: String, nav: NavController, route: String, section: String? = null) {
    PageLink(title, "In $page", tag) {
        SettingsFocus.ask(section)
        nav.navigate(route)
    }
}

/** "Syncing… songs", "Last synced 20 Oct 2026, 07:26", "Not synced yet". */
internal fun syncSummary(progress: app.siansa.data.SyncProgress, library: app.siansa.data.LibraryStatus?): String = when {
    progress.running -> "Syncing… " + progress.phase.label
    progress.phase == SyncPhase.FAILED -> "Last sync failed"
    library != null -> "Last synced " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(library.syncedAt))
    else -> "Not synced yet"
}

/** A settings entry: its icon and name, the whole row opening its page (issue #375: no arrow, no summary). */
@Composable
internal fun HubRow(icon: ImageVector, title: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = Space.Page, vertical = Space.Page).testTag("hubRow"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Text(title, style = TextStyles.Body, modifier = Modifier.weight(1f).padding(start = Space.Page))
    }
}

internal fun formatMb(mb: Int): String = if (mb >= 1024) "${"%.0f".format(mb / 1024.0)} GB" else "$mb MB"
internal fun formatBytes(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "%.0f MB".format(bytes / (1L shl 20).toDouble())
    else -> "%.0f KB".format(bytes / 1024.0)
}

/**
 * Settings › Mixes (regrouped 6 Dec): who makes Home's
 * mixes and their settings, your own cards, how far a song radio may wander, and Wind down. What plays when the queue
 * ends is under Playback.
 */
@Composable
fun RadiosScreen(nav: NavController) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val beatsMakes by app.siansa.net.BeatsSound.mixes.collectAsStateWithLifecycle()
    // Who makes Home's mixes: Siansa Beats, when it can, or the phone; never both.
    val byBeats = settings.beatsReady && beatsMakes
    // Song radios and Wind down find their songs by sound, as Today's mix, the vibes and Smooth run do.
    val smart = settings.soundSetUp
    Screen(title = "Mixes", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(SETTINGS_GROUP_GAP),
        ) {
            val beatsOn = beatsMakesHomeMixes(settings, beatsMakes)
            val beatsToday by app.siansa.net.BeatsSound.today.collectAsStateWithLifecycle()
            val todayByBeats = app.siansa.mix.BeatsToday.makes(settings, beatsMakes, beatsToday)
            SettingsGroup("Home's mixes", tag = "homesMixes") {
                // The TV's mixes are Siansa Beats' only (issue #1670): its own Home's mixes.
                if (app.siansa.BuildConfig.TV_APP) {
                    TvHomesMixes(byBeats, beatsOn, settings.beatsReady, nav)
                    return@SettingsGroup
                }
                // A player alone (no sound service): what the phone makes from tags and plays, and the way to the rest.
                if (!smart) {
                    MixesWithoutSound { nav.navigate(SOUND_SETUP_PAGE) }
                    PhoneTodaysMix(settings.dailyMix.autoUpdate, momentLine(settings.situation), onMoment = { nav.navigate(MOMENT_PAGE) }, onVibes = { nav.navigate("vibes") })
                    StarterCardsRow()
                    return@SettingsGroup
                }
                if (byBeats) {
                    PickOne(
                        "Made by", beatsOn, listOf(true, false), "mixesBy", { if (it) "Siansa Beats" else "This phone" },
                        hint = if (beatsToday) "Who makes Today's mix, For now, Made for you and More of you on Home." else "Who makes For now, Made for you and More of you on Home.", optionTag = { if (it) "Beats" else "Phone" },
                    ) { graph.settings.setBeatsUse(app.siansa.data.BeatsUse.MIXES, it) }
                } else {
                    Hint("For now, Made for you and More of you on Home are made by this phone. " + if (settings.beatsReady) "Siansa Beats 0.53 or newer can make them instead." else "With Siansa Beats set up, it can make them from your listening instead.")
                }
                HomesMixesPanel(
                    beatsOn, autoUpdate = settings.dailyMix.autoUpdate, smoothRun = settings.phoneSmoothRun, moment = momentLine(settings.situation), todayByBeats = todayByBeats, alone = settings.phoneAlone,
                    onMixSettings = { nav.navigate("settings/beats/mixes") }, onMoment = { nav.navigate(MOMENT_PAGE) }, onVibes = { nav.navigate("vibes") },
                    // Issue #1389: the phone's own Smooth run, in More of you.
                    onSmoothRun = { graph.settings.save(graph.settings.current.copy(phoneSmoothRun = it)) },
                )
            }
            // Your own cards on Home (under Home until 6 Dec): what's chosen for a mix belongs with the mixes.
            SettingsGroup("Your cards") {
                PageLink("Your cards", "Made for you cards and your own, each with what goes into it", "homeCards") { nav.navigate("settings/cards") }
            }
            if (smart) SettingsGroup("Radios", tag = "radio-wandering") {
                RadioDriftChips(settings.radioDrift) { graph.settings.setRadioDrift(it) }
            }
            // The TV app has no sleep timer (issue #860), so nothing to wind down.
            if (smart && !app.siansa.BuildConfig.TV_APP) {
                SettingsGroup("Wind down") {
                    WindDownChips(settings.windDownSongs) { graph.settings.save(graph.settings.current.copy(windDownSongs = it)) }
                }
            }
            SettingsGroup("Related") {
                RelatedLink("When the queue ends", "Playback", "relatedQueueEnds", nav, "settings/sound", "when-the-queue-ends")
                RelatedLink("Crossfade & DJ blends", "Playback", "relatedBlends", nav, "settings/sound", "crossfade-dj-blends")
            }
        }
    }
}

/** Where the sound service this build offers first is set up: Siansa Beats' page, else AudioMuse-AI's. */
internal val SOUND_SETUP_PAGE = "settings/connections/" + if (app.siansa.data.Offered.beats) "beats" else "audiomuse"

/**
 * Home's mixes for a player alone: what's made from tags and plays, what waits for a sound service, and the way to
 * set one up. The page's settings for mixes by sound aren't shown without one.
 */
@Composable
internal fun MixesWithoutSound(beats: Boolean = app.siansa.data.Offered.beats, onSetUp: () -> Unit) {
    Hint(MIXES_WITHOUT_SOUND)
    Hint(mixesNeedSound(beats))
    PageLink("Set up ${smartExtrasName(beats)}", "Next to your music server", "mixesSetUpSound", onClick = onSetUp)
}

/**
 * The cards a player can have on Home without a sound service, in one tap (issue #1981), while any of them is missing.
 * They're cards like any other afterwards: Your cards, below, has them.
 */
@Composable
private fun StarterCardsRow() {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val cards by graph.cards.state.collectAsStateWithLifecycle()
    var missing by remember { mutableIntStateOf(0) }
    LaunchedEffect(cards) { missing = withContext(Dispatchers.IO) { graph.cards.missingStarters().size } }
    if (missing > 0) StarterCardsLink { scope.launch { withContext(Dispatchers.IO) { graph.cards.addStarters() } } }
}

@Composable
internal fun StarterCardsLink(onAdd: () -> Unit) {
    PageLink(STARTER_CARDS, STARTER_CARDS_WORDS, "mixesStarterCards", onClick = onAdd)
}

internal const val STARTER_CARDS = "Add ready-made cards"
internal const val STARTER_CARDS_WORDS = "Rediscover, Recently added and your biggest decades, on Home"

internal const val MIXES_WITHOUT_SOUND = "Today's mix, On repeat and your genre radios are made from your songs' tags and what you play."

internal fun mixesNeedSound(beats: Boolean): String =
    "More mixes, song radios and Wind down pick songs by how they sound. That needs ${app.siansa.data.Offered.soundServices(beats)}."

/**
 * Home's mixes on the TV's Mixes page (issue #1670): the TV's mixes are Siansa Beats' only, so no
 * "Made by", no Today's mix and vibes, no Smooth run of the phone's own. [beatsOn]: its switch for mixes is on.
 */
@Composable
private fun TvHomesMixes(byBeats: Boolean, beatsOn: Boolean, beatsReady: Boolean, nav: NavController) {
    val graph = LocalGraph.current
    if (byBeats) {
        // The same switch as the phone's "Made by" (Gitar's review of #1671): off, the TV's Home has no mixes.
        SwitchRow("Siansa Beats' mixes on Home", "For now, Made for you and More of you. Off: none on Home.", beatsOn, tag = "tvBeatsMixes") {
            graph.settings.setBeatsUse(app.siansa.data.BeatsUse.MIXES, it)
        }
        if (beatsOn) PageLink("Mix settings", "Which mixes, how long, what's left out, how long they're kept", "radiosMixSettings") { nav.navigate("settings/beats/mixes") }
    } else {
        Hint("For now, Made for you and More of you on the TV are Siansa Beats' mixes. " + if (beatsReady) "They need Siansa Beats 0.53 or newer." else "Set up Siansa Beats under Services to have them.")
    }
}

/** 10 to 90 seconds for a book player's skip (issue #521). */
@Composable
internal fun SkipChips(name: String, selected: Int, tag: String, onPick: (Int) -> Unit) {
    PickOne(name, selected, AppSettings.BOOK_SKIP_CHOICES, tag, { "$it s" }, optionTag = { "$it" }, onPick = onPick)
}

/** "Stay close", "A little", "Wander": how far a song radio may go from its song (issue #256). */
@Composable
internal fun RadioDriftChips(selected: RadioDrift, onPick: (RadioDrift) -> Unit) {
    PickOne(
        "Radio wandering", selected, RadioDrift.entries, "radioDrift", { it.label },
        hint = "A song radio always starts with its song. How far may it wander from it? " + selected.hint, optionTag = { it.name }, onPick = onPick,
    )
}

/** Off, Steady or DJ: what plays when the queue is about to end (issue #337), and [hint], what the picked one does. */
@Composable
internal fun ContinuousChips(selected: ContinuousMode, hint: String, onPick: (ContinuousMode) -> Unit) {
    PickOne("Keep playing", selected, ContinuousMode.entries, "continuousPlay", { it.label }, hint = "When the queue is about to end, should Siansa add more songs? $hint", optionTag = { it.name }, onPick = onPick)
}

/** The line under the keep playing choices; DJ says when it can't run (no AudioMuse or Siansa Beats), and songs come as in Steady. */
internal fun continuousHint(mode: ContinuousMode, audioMuseReady: Boolean, djProblem: String? = null): String = when {
    mode != ContinuousMode.DJ -> mode.hint
    !audioMuseReady -> "${mode.hint} Neither Siansa Beats (with the songs' sound) nor AudioMuse-AI is ready, so songs are added as in Steady."
    djProblem == "Needs Siansa Beats" -> "${mode.hint} Siansa Beats isn't set up or isn't answering, so songs are added as in Steady."
    djProblem == app.siansa.mix.DjReady.NEEDS_SOUND -> "${mode.hint} Siansa Beats doesn't have the songs' sound yet, so songs are added as in Steady."
    else -> mode.hint
}

/** 10, 20 or 30 calm songs for a wind down without a timer (issue #330). */
@Composable
internal fun WindDownChips(selected: Int, onPick: (Int) -> Unit) {
    PickOne(
        "Calm songs", selected, AppSettings.WIND_DOWN_CHOICES, "windDownSongs", { "$it songs" },
        hint = "With the sleep timer's Wind down switched on and no time picked, how many calmer songs play before the music ends.",
        optionTag = { "$it" }, onPick = onPick,
    )
}

/** None to five songs loaded ahead (issue #254), on a slider. */
@Composable
internal fun PreloadRow(label: String, value: Int, tag: String, choices: IntRange = Preload.CHOICES, onPick: (Int) -> Unit) {
    SliderRow(label, value, choices, tag, label = { if (it == 0) "None" else if (it == 1) "1 song" else "$it songs" }, onDone = onPick)
}

/**
 * Streaming: the original file or Opus, on Wi-Fi and on mobile data, and how many songs load ahead on each. On the
 * Playback page, where it is easier to find than under Storage, next to Untouched playback: what the
 * server sends, then how the phone plays it. Load ahead joined it on 6 Dec (under Storage before).
 */
@Composable
internal fun StreamingSection(settings: app.siansa.data.AppSettings, graph: app.siansa.AppGraph) {
    // A TV has no mobile data: only the Wi-Fi quality, without "On Wi-Fi".
    val tv = app.siansa.BuildConfig.TV_APP
    SettingsGroup("Streaming", tag = "streaming-quality") {
        PickOne(
            if (tv) "Quality" else "Quality on Wi-Fi", settings.transcodeWifiKbps, qualities, "quality-wifi", ::qualityLabel,
            hint = ServerWords.streamingHint(settings.sourceKind), optionTag = { "$it" },
        ) { graph.settings.save(graph.settings.current.copy(transcodeWifiKbps = it)) }
        if (!tv) PickOne("Quality on mobile data", settings.transcodeMobileKbps, qualities, "quality-mobile", ::qualityLabel, optionTag = { "$it" }) {
            graph.settings.save(graph.settings.current.copy(transcodeMobileKbps = it))
        }
        Hint(if (tv) "Siansa always plays the quality chosen here; it never switches on its own." else "Siansa always plays the quality chosen here; it never switches on its own. On a slow connection, pick Opus for mobile data.")
        val preloadChoices = Preload.choices(settings)
        PreloadRow(if (tv) "Load ahead" else "Load ahead on Wi-Fi", settings.preloadWifi.coerceIn(preloadChoices), "preload-wifi", preloadChoices) { graph.settings.save(graph.settings.current.copy(preloadWifi = it)) }
        if (!tv) PreloadRow("Load ahead on mobile data", settings.preloadMobile.coerceIn(preloadChoices), "preload-mobile", preloadChoices) { graph.settings.save(graph.settings.current.copy(preloadMobile = it)) }
        Hint(
            "While a song plays, Siansa loads the next ones, one at a time, so they start at once and keep playing if the connection drops. Fewer means less data. Only original files are loaded ahead." +
                if (settings.songCacheMb <= 0) " The song cache is off (Storage), so up to 3 are loaded ahead, and each is removed once it has played." else "",
        )
    }
}

internal val qualities = listOf(0, 96, 128, 160, 192, 256, 320)

/** "Original" or "Opus 128". */
internal fun qualityLabel(kbps: Int): String = if (kbps == 0) "Original" else "Opus $kbps"

internal val cacheSizes = listOf(100, 250, 500, 1024, 2048, 5120, 0)
// 0 is Off: songs stream without being kept on the phone.
private val songCacheSizes = listOf(0, 512, 1024, 2048, 5120, 10240, 20480)

private data class StorageUsage(val images: Long, val songs: Long, val downloads: Long, val database: Long, val logs: Long)

/** Image and song cache sizes and usage, and what else the app keeps on the phone. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
/**
 * Settings › Storage (Data before): the streaming quality, how many songs load ahead,
 * the song cache, the downloads with their settings and the covers kept on the phone: what you hear over the
 * network, what it costs in data, and playing on without a connection.
 */
@Composable
fun StreamingDataScreen(nav: NavController) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val songsAtStart = remember { settings.songCacheMb }
    var refresh by remember { mutableIntStateOf(0) }
    val usage by loadState(refresh) {
        withContext(Dispatchers.IO) {
            StorageUsage(
                images = (SingletonImageLoader.get(context).diskCache?.size ?: 0L) + CoverStore.sizeBytes(),
                songs = runCatching { graph.songCache.cacheSpace }.getOrDefault(0L),
                downloads = graph.downloads.usedBytes(),
                database = graph.databaseCare.bytes(),
                logs = AppLog.sizeBytes(),
            )
        }
    }

    Screen(title = "Storage", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(SETTINGS_GROUP_GAP),
        ) {
            val tv = app.siansa.BuildConfig.TV_APP
            val u = usage.valueOrNull()
            // Everything Downloads had: the music kept on the phone and how it downloads. Not on the
            // TV, which has no downloads.
            if (!tv) DownloadsGroup(nav)

            // The TV sets its own size (StorageBudget, issue #1104): the sizes to pick from did nothing there.
            val tvSongsMb = if (tv) app.siansa.data.StorageBudget.ofTv(context).songsMb else null
            val clearSongs = {
                scope.launch {
                    withContext(Dispatchers.IO) {
                        val cache = graph.songCache
                        cache.keys.toList().forEach { key -> runCatching { cache.removeResource(key) } }
                    }
                    AppLog.i("Storage", "Song cache cleared")
                    refresh++
                }
                Unit
            }
            SettingsGroup("Song cache") {
                if (tvSongsMb != null) {
                    Hint("Songs are kept on the TV as they play, so replays start at once. Siansa sets how much by the room the TV has.")
                } else {
                    PickOne(
                        "Maximum size", settings.songCacheMb, songCacheSizes, "songCacheSize", { if (it <= 0) "Off" else formatMb(it) },
                        hint = "Songs are kept on the phone as they play, so replays and skips start at once and survive a bad connection. Only original-quality streams are kept. Off keeps nothing once it has played.",
                        optionTag = { "$it" },
                    ) { mb ->
                        graph.settings.save(graph.settings.current.copy(songCacheMb = mb))
                        // Off means nothing kept: the songs already cached go too.
                        if (mb <= 0) clearSongs()
                    }
                }
                val most = tvSongsMb ?: settings.songCacheMb
                ActionRow(
                    "Clear song cache", "Clear", "clearSongCache",
                    hint = when {
                        most <= 0 -> "Off: songs aren't kept after they play"
                        u != null -> "In use: ${formatBytes(u.songs)} of ${formatMb(most)}"
                        else -> null
                    },
                    onClick = clearSongs,
                )
                // Switching the song cache off applies from the next song; a new size needs a restart.
                if (!tv && settings.songCacheMb != songsAtStart && settings.songCacheMb > 0) {
                    ActionRow("Restart Siansa", "Restart", "songCacheRestart", hint = "The new size applies after the app restarts.", kind = ActionKind.SAVES) { restartApp(context) }
                }
            }

            // The covers kept on the phone (Download all covers and the image cache).
            CoversGroup()

            // The log is under Help.
            SettingsGroup("Library", tag = "other-data-on-this-phone") {
                PageLink(
                    "Database", "What Siansa knows of your music and what you played, so pages open at once and offline. See what it takes, and clean it up.",
                    "storageDatabase", value = u?.let { formatBytes(it.database) },
                ) { nav.navigate(DATABASE_PAGE) }
            }
            SettingsGroup("Related") {
                RelatedLink("Load songs ahead", "Playback", "relatedLoadAhead", nav, "settings/sound", "streaming-quality")
                RelatedLink("Streaming quality", "Playback", "relatedQuality", nav, "settings/sound", "streaming-quality")
            }
        }
    }
}

internal fun restartApp(context: Context) {
    // The TV app (issue #860) has only a TV launcher entry.
    val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        ?: context.packageManager.getLeanbackLaunchIntentForPackage(context.packageName) ?: return
    val component = launch.component ?: return
    context.startActivity(Intent.makeRestartActivityTask(component))
    Runtime.getRuntime().exit(0)
}

/** Optional logging for troubleshooting: on/off, a preview, save, share, clear and copy the errors. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun LogsScreen(nav: NavController) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    var refresh by remember { mutableIntStateOf(0) }
    var problemsOnly by remember { mutableStateOf(false) }
    // Whole entries (an error and its stack trace stay together), newest first.
    val entries by loadState(refresh to settings.logging) { withContext(Dispatchers.IO) { logEntries(AppLog.tail(3000)) } }
    val lines = entries.valueOrNull()?.let { all ->
        (if (problemsOnly) all.filter { it.problem } else all.takeLast(400)).reversed().flatMap { it.lines.reversed() }
    }
    val scope = rememberCoroutineScope()
    val snack = LocalSnack.current
    // Lets you pick where to save (e.g. Downloads), then writes the log there.
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val file = AppLog.export(File(context.cacheDir, "logs/siansa-logs.txt"))
                    context.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                }.isSuccess
            }
            snack.showSnackbar(if (ok) "Logs saved" else "Couldn't save the logs")
        }
    }

    Screen(
        title = "Logs",
        nav = nav,
        actions = { IconButton(onClick = { refresh++ }) { Icon(Icons.Rounded.Refresh, "Refresh") } },
    ) { padding ->
        LazyColumn(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize(),
            contentPadding = PaddingValues(start = Space.Page, top = Space.Page, end = Space.Page, bottom = bottomBarPadding(Space.Page)),
            verticalArrangement = Arrangement.spacedBy(Space.Tight),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    // Its switch is in Help › Debugging, once.
                    Hint(
                        if (settings.logging) "Debug logs are on (Help › Debugging). Passwords, tokens and API keys are removed; nothing leaves the phone unless you share it."
                        else "Debug logs are off: turn them on in Help › Debugging. Nothing is recorded while they're off.",
                    )
                    androidx.compose.foundation.layout.FlowRow(
                        Modifier.tvFocusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(Space.Small),
                        verticalArrangement = Arrangement.spacedBy(Space.Small),
                    ) {
                        // A TV has no file picker or apps to share with (issue #860): its log goes in a report.
                        val tv = app.siansa.BuildConfig.TV_APP
                        if (!tv) {
                            Button(modifier = Modifier.focusRing(), onClick = {
                                val stamp = java.text.SimpleDateFormat("yyyy-MM-dd-HHmm", java.util.Locale.ROOT).format(Date())
                                saver.launch("siansa-logs-$stamp.txt")
                            }) {
                                Icon(Icons.Rounded.Download, null)
                                Spacer(Modifier.width(Space.Small))
                                Text("Save logs")
                            }
                        }
                        Button(onClick = { nav.navigate("settings/report") }, modifier = Modifier.focusRing()) { Text("Report a problem") }
                        if (!tv) {
                            OutlinedButton(onClick = { scope.launch { shareLogs(context) } }, modifier = Modifier.focusRing()) {
                                Icon(Icons.Rounded.Share, null)
                                Spacer(Modifier.width(Space.Small))
                                Text("Share")
                            }
                        }
                        OutlinedButton(modifier = Modifier.focusRing(), onClick = {
                            AppLog.clear()
                            refresh++
                        }) { Text("Clear") }
                        // Every error and warning with its details, ready to paste into a message or an issue.
                        OutlinedButton(modifier = Modifier.focusRing(), onClick = {
                            scope.launch {
                                val text = withContext(Dispatchers.IO) {
                                    problemsForClipboard(logEntries(AppLog.allLines()), AppLog.header)
                                }
                                if (text == null) {
                                    snack.showSnackbar("No errors or warnings in the log")
                                    return@launch
                                }
                                val ok = runCatching {
                                    context.getSystemService(ClipboardManager::class.java)
                                        .setPrimaryClip(ClipData.newPlainText("Siansa problems", text))
                                }.isSuccess
                                AppLog.i("Logs", "Copied problems to the clipboard (${text.length} characters)")
                                snack.showSnackbar(if (ok) "Errors and warnings copied" else "Couldn't copy them")
                            }
                        }) {
                            Icon(Icons.Rounded.ContentCopy, null)
                            Spacer(Modifier.width(Space.Small))
                            Text("Copy problems")
                        }
                        // The whole log, ready to paste; the newest part when it's too big for the clipboard.
                        OutlinedButton(modifier = Modifier.focusRing(), onClick = {
                            scope.launch {
                                val entries = withContext(Dispatchers.IO) { logEntries(AppLog.allLines()) }
                                val text = withContext(Dispatchers.Default) { logForClipboard(entries, AppLog.header) }
                                if (text == null) {
                                    snack.showSnackbar("The log is empty")
                                    return@launch
                                }
                                val ok = runCatching {
                                    context.getSystemService(ClipboardManager::class.java)
                                        .setPrimaryClip(ClipData.newPlainText("Siansa log", text))
                                }.isSuccess
                                val whole = text.lineSequence().first().endsWith(" entries")
                                AppLog.i("Logs", "Copied the log to the clipboard (${text.length} characters${if (whole) "" else ", newest part"})")
                                snack.showSnackbar(
                                    when {
                                        !ok -> "Couldn't copy the log"
                                        whole -> "Whole log copied"
                                        else -> "Log copied: the newest part, as the whole log is too big to copy. Save logs has it all."
                                    }
                                )
                            }
                        }) {
                            Icon(Icons.Rounded.ContentCopy, null)
                            Spacer(Modifier.width(Space.Small))
                            Text("Copy whole log")
                        }
                    }
                    val all = entries.valueOrNull().orEmpty()
                    val errors = all.count { it.level == "E" }
                    val warnings = all.count { it.level == "W" }
                    Row(Modifier.tvFocusGroup(), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                        SiansaChip(selected = !problemsOnly, onClick = { problemsOnly = false }, label = { Text("Everything") })
                        SiansaChip(
                            selected = problemsOnly,
                            onClick = { problemsOnly = true },
                            label = { Text("Problems ($errors errors, $warnings warnings)") },
                        )
                    }
                    Text("Newest first · ${formatBytes(AppLog.sizeBytes())}", style = TextStyles.Small.medium)
                }
            }
            val list = lines.orEmpty()
            if (list.isEmpty()) {
                item { Hint(if (settings.logging) "Nothing logged yet." else "Logging is off.") }
            }
            items(list) { line ->
                Text(
                    line,
                    fontFamily = FontFamily.Monospace,
                    style = TextStyles.Small,
                    color = when {
                        " E/" in line -> MaterialTheme.colorScheme.error
                        " W/" in line -> MaterialTheme.colorScheme.tertiary
                        " D/" in line -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

/** Shares the diagnostics ZIP (issue #237): log, events, recent steps, last crash and a manifest. */
private suspend fun shareLogs(context: Context) {
    val file = withContext(Dispatchers.IO) { AppLog.exportArchive(File(context.cacheDir, "logs/siansa-diagnostics.zip")) }
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/zip"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "Siansa logs")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Share logs").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/**
 * Whether Siansa Beats makes Home's mixes, as the Mixes page decides it: then that page shows Siansa Beats' panel
 * ([HomesMixesPanel]); Today's mix and its vibes are still the phone's with a Siansa Beats from before 1.8
 * ([app.siansa.mix.BeatsToday]).
 */
fun beatsMakesHomeMixes(settings: app.siansa.data.AppSettings, beatsMakes: Boolean): Boolean =
    settings.beatsReady && beatsMakes && settings.beatsFor(app.siansa.data.BeatsUse.MIXES)

/** The moment's switches, on a page of their own under Mixes (issue #2005): both who make Home's mixes take from them. */
internal const val USE_THE_MOMENT = "Use the moment"
internal const val MOMENT_PAGE = "settings/moment"

/**
 * Under Home's mixes, the panel of who makes them (issue #2005), one at a time. [beats]: Siansa Beats' Mix settings, the
 * moment its mixes of now take (issue #1982), and Today's mix, which stays the phone's. Else this phone's: Today's mix
 * and its vibes, the moment, and its own Smooth run. [moment] says how much of the moment is switched on.
 * [todayByBeats]: Siansa Beats makes Today's mix too (issue #2025), so its page has no vibes: they're kept for when this
 * phone makes it again. [alone]: this phone was chosen over a connected Siansa Beats, so it makes what it can without it.
 */
@Composable
internal fun HomesMixesPanel(
    beats: Boolean,
    autoUpdate: Boolean,
    smoothRun: Boolean,
    moment: String,
    todayByBeats: Boolean = false,
    alone: Boolean = false,
    onMixSettings: () -> Unit,
    onMoment: () -> Unit,
    onVibes: () -> Unit,
    onSmoothRun: (Boolean) -> Unit,
) {
    val auto = if (autoUpdate) "Auto update on" else "Auto update off"
    if (beats) {
        Hint("While Siansa Beats makes them, the phone makes none of its own" + (if (todayByBeats) "." else " carousels, Made for you or More of you."))
        PageLink("Mix settings", "Which mixes, how long, what's left out, how long they're kept", "radiosMixSettings", onClick = onMixSettings)
        PageLink(USE_THE_MOMENT, "Weather, movement and light, for the mixes of now and Today's mix", "radiosMoment", value = moment, onClick = onMoment)
        if (todayByBeats) PageLink(todaysMixPage(true), "When a new one is made", "radiosVibes", value = auto, onClick = onVibes)
        else PageLink("Today's mix and vibes", "Made on this phone, whoever makes the rest", "radiosVibes", value = auto, onClick = onVibes)
    } else if (alone) {
        Hint("$MIXES_WITHOUT_SOUND Mixes that go by how songs sound are off: Siansa Beats makes those.")
        PhoneTodaysMix(autoUpdate, moment, onMoment, onVibes)
    } else {
        PhoneTodaysMix(autoUpdate, moment, onMoment, onVibes)
        SwitchRow("Smooth run in More of you", "The sound you play most, flowing by key and tempo.", smoothRun, tag = "phoneSmoothRun", onChange = onSmoothRun)
    }
}

/** The ways to what goes into the Today's mix this phone makes: its vibes and the moment. */
@Composable
internal fun PhoneTodaysMix(autoUpdate: Boolean, moment: String, onMoment: () -> Unit, onVibes: () -> Unit) {
    PageLink("Today's mix and vibes", "What goes into each", "radiosVibes", value = if (autoUpdate) "Auto update on" else "Auto update off", onClick = onVibes)
    PageLink(USE_THE_MOMENT, "Weather, movement, light and more, for Today's mix and your vibes' mixes", "radiosMoment", value = moment, onClick = onMoment)
}

/** How much of the moment is switched on, for its line on the Mixes page: "Off", or "3 on". */
internal fun momentLine(options: app.siansa.situation.SituationOptions): String =
    listOf(options.weather, options.movement, options.light, options.charging, options.device).count { it }.let { if (it == 0) "Off" else "$it on" }
