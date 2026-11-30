package app.siansa.ui

import app.siansa.net.soundReady
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import coil3.SingletonImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

/**
 * Settings start page (the owner, 13 Nov; issue #780 before; regrouped by what they do, the owner, 17 Nov): you and your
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
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(Space.Medium),
        ) {
            SearchBox(nav)
            YouCard(settings, users, library, progress, health[ServiceHealth.SERVER]) { nav.navigate("settings/connections") }
            // A service's tile opens that service's own settings (the owner, 15 Nov: it opened the list of all of them,
            // at its top); Manage opens the list.
            ServicesCard(settings, health, onService = { nav.navigate(it.settingsRoute) }) { nav.navigate("settings/services") }
            // Grouped by what they do, each setting in one place (the owner, 17 Nov).
            HubGroupLabel("Music", Modifier.padding(top = Space.Small))
            HubTiles(listOf(
                HubTile(Icons.Rounded.Equalizer, "Playback", "settings/sound"),
                HubTile(Icons.Rounded.Schedule, "Mixes", "settings/radios"),
                HubTile(Icons.Rounded.Explore, "Discovery", "settings/discovery"),
                HubTile(Icons.Rounded.GraphicEq, "Scrobbling", "settings/scrobbling"),
            )) { nav.navigate(it) }
            HubGroupLabel("Phone", Modifier.padding(top = Space.Small))
            HubTiles(listOf(
                HubTile(Icons.Rounded.SwapVert, "Storage", "settings/streaming"),
                HubTile(Icons.Rounded.Backup, "Backup", "settings/backup"),
            )) { nav.navigate(it) }
            HubGroupLabel("Look", Modifier.padding(top = Space.Small))
            HubTiles(listOf(
                HubTile(Icons.Rounded.Home, "Home", "settings/home"),
                HubTile(Icons.Rounded.Palette, "Theme", "settings/themes"),
                HubTile(Icons.Rounded.PhoneAndroid, "Player", "settings/now-playing"),
                HubTile(Icons.Rounded.Dashboard, "Navigation", "settings/bottom-bar"),
            )) { nav.navigate(it) }
            HubGroupLabel("Support", Modifier.padding(top = Space.Small))
            HubTiles(listOf(
                HubTile(Icons.Rounded.BugReport, "Help", "settings/help"),
                HubTile(Icons.Rounded.Info, "About", "settings/about"),
            )) { nav.navigate(it) }
        }
    }
}

/** The box at the top of Settings: tap it and the search page opens with the keyboard up. */
@Composable
private fun SearchBox(nav: NavController) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = CircleShape,
        modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Find a setting") { nav.navigate("settings/find") }.testTag("hubSearch"),
    ) {
        Row(Modifier.padding(horizontal = Space.Page, vertical = Space.Medium), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
            Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Find a setting", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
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
    val name = s.navidromeUser.ifBlank { "API key" }
    val others = users.filter { it.id != Users.active }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Open Connections", onClick = onClick).testTag("hubYou"),
    ) {
        Row(Modifier.padding(Space.Page), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
            Box(Modifier.size(52.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {  // spacing: exact
                Text(name.take(1).uppercase(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                    Text("$name · ${s.sourceKind.label}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    ServiceDot(if (s.navidromeReady) server?.ok else null)
                }
                Text(
                    listOfNotNull(library?.let { "${"%,d".format(it.songs)} songs" }, syncSummary(progress, library).replaceFirstChar { it.lowercase() })
                        .joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (others.isNotEmpty()) Text(
                    "${others.size} more ${if (others.size == 1) "login" else "logins"}: " + others.joinToString { it.serverName?.takeIf { n -> n.isNotBlank() } ?: it.label },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The services that are on, two a row with a dot each (a lone last one spans the row), and Manage for the page. */
@Composable
internal fun ServicesCard(s: AppSettings, health: Map<String, ServiceCheck>, onService: (Service) -> Unit = {}, onOpen: () -> Unit) {
    val on = Service.entries.filter { Service.on(s, it) && Service.setUp(s, it) && !(it == Service.BOOKS && app.siansa.BuildConfig.TV_APP) && !hiddenByBeats(s, it) }
    SettingsCard(tag = "hubServices") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            HubGroupLabel("Services", Modifier.weight(1f))
            // As tall as the label's line, not a button's 40 dp: the card's top and bottom margins stay the same.
            TextButton(onClick = onOpen, contentPadding = PaddingValues(horizontal = Space.Small), modifier = Modifier.height(Space.Section).testTag("hubManage")) { Text("All services") }
        }
        if (on.isEmpty()) {
            Text("No service is on. Siansa works from your music server alone.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium, modifier = modifier.height(64.dp).clickable(onClick = onClick).testTag("hubService-${service.id}")) {  // spacing: exact
        // The name on its own line, so "Audiobookshelf" fits; the dot beside the words it stands for, as on the Services page.
        Column(Modifier.fillMaxSize().padding(horizontal = Space.Medium), verticalArrangement = Arrangement.Center) {
            Text(service.short, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                ServiceDot(check?.ok)
                Text(check?.words ?: "Checking…", style = MaterialTheme.typography.labelSmall, color = if (check?.ok == false) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

internal data class HubTile(val icon: ImageVector, val title: String, val route: String)

/** The pages, two a row, every tile the same height. */
@Composable
internal fun HubTiles(tiles: List<HubTile>, onOpen: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
        tiles.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                pair.forEach { tile ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.weight(1f).height(64.dp).clickable(onClickLabel = "Open ${tile.title}") { onOpen(tile.route) }.testTag("hubTile"),  // spacing: exact
                    ) {
                        Row(Modifier.padding(horizontal = Space.Medium), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
                            Icon(tile.icon, null, tint = MaterialTheme.colorScheme.primary)
                            Text(tile.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(Space.Medium),
        ) {
            Heading("Report a problem")
            Hint("1. Turn on debug logs below.\n2. Make the problem happen a few times.\n3. Send a report: the log goes with it.")
            Button(onClick = { nav.navigate("settings/report") }, modifier = Modifier.focusRing().testTag("helpReport")) {
                Icon(Icons.Rounded.BugReport, null)
                Spacer(Modifier.width(Space.Small))
                Text("Report a problem")
            }
            HorizontalDivider()
            // Debugging (the owner, 17 Nov): the log's switch once, the log, and the Bad blend button.
            Heading("Debugging")
            SwitchRow("Debug logs", settings.logging) { on ->
                graph.settings.setLogging(on)
                AppLog.setEnabled(on)
                AppLog.i("Help", "Debug logs ${if (on) "on" else "off"}")
            }
            Hint(
                "While on, Siansa records what it does, to trace problems. Nothing leaves the phone unless you send a " +
                    "report or share the log. Passwords, tokens and API keys are removed.",
            )
            // Each request in full is three lines (the owner, 30 Nov: the log was huge minutes after switching it on).
            if (settings.logging) {
                SwitchRow("Full requests", settings.logFullRequests) { on ->
                    graph.settings.setLogFullRequests(on)
                    AppLog.fullRequests = on
                    AppLog.i("Help", "Full requests ${if (on) "on" else "off"}")
                }
                Hint("Writes every request with its whole address and headers, and each cover. Only for a network problem: the log fills up fast.")
            }
            val logBytes by loadState("help-log-size") { withContext(Dispatchers.IO) { AppLog.sizeBytes() } }
            OutlinedButton(onClick = { nav.navigate("settings/logs") }, modifier = Modifier.focusRing().testTag("helpLogs")) {
                Text("Show the log" + (logBytes.valueOrNull()?.takeIf { it > 0 }?.let { " · ${formatBytes(it)}" } ?: ""))
            }
            // Marking a DJ blend that sounded wrong (the owner, 12 Nov): the button on now playing, shown or hidden.
            Box(Modifier.testTag("helpBadBlend")) {
                SwitchRow("Bad blend button", settings.badBlendButton) { on ->
                    graph.settings.setBadBlendButton(on)
                    AppLog.i("Help", "Bad blend button ${if (on) "shown" else "hidden"}")
                }
            }
            Hint(
                "While on, now playing shows Bad blend during a DJ blend and for a minute after it. Tap it when a change " +
                    "sounded wrong: it goes to the log and to Siansa Beats' list of bad blends.",
            )
        }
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
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = Space.Page))
    }
}

internal fun formatMb(mb: Int): String = if (mb >= 1024) "${"%.0f".format(mb / 1024.0)} GB" else "$mb MB"
internal fun formatBytes(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "%.0f MB".format(bytes / (1L shl 20).toDouble())
    else -> "%.0f KB".format(bytes / 1024.0)
}

/**
 * Settings › Mixes (the owner, 13 Nov; the radio, queue and wind-down parts of Playback before; who makes
 * Home's mixes, the owner, 17 Nov): who makes Home's mixes and their settings, how far a song radio may wander, what
 * plays when the queue ends, and Wind down.
 */
@Composable
fun RadiosScreen(nav: NavController) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val beatsMakes by app.siansa.net.BeatsSound.mixes.collectAsStateWithLifecycle()
    // Who makes Home's mixes (the owner, 17 Nov): Siansa Beats, when it can, or the phone; never both.
    val byBeats = settings.beatsReady && beatsMakes
    Screen(title = "Mixes", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(Space.Medium),
        ) {
            val beatsOn = byBeats && settings.beatsFor(app.siansa.data.BeatsUse.MIXES)
            FoldSection("Home's mixes", if (beatsOn) "Siansa Beats" else "This phone", tag = "homesMixes") {
                Hint("Who makes For now, Made for you and More of you on Home.")
                if (byBeats) {
                    Row(Modifier.tvFocusGroup(), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                        FilterChip(selected = beatsOn, onClick = { graph.settings.setBeatsUse(app.siansa.data.BeatsUse.MIXES, true) },
                            label = { Text("Siansa Beats") }, modifier = Modifier.testTag("mixesByBeats"))
                        FilterChip(selected = !beatsOn, onClick = { graph.settings.setBeatsUse(app.siansa.data.BeatsUse.MIXES, false) },
                            label = { Text("This phone") }, modifier = Modifier.testTag("mixesByPhone"))
                    }
                }
                if (beatsOn) {
                    Hint("While Siansa Beats makes them, the phone makes none of its own carousels, Made for you or More of you. Today's mix is still the phone's.")
                    PageLink("Mix settings", "Which mixes, how long, what's left out, how long they're kept", "radiosMixSettings") { nav.navigate("settings/beats/mixes") }
                } else {
                    if (!byBeats) Hint(if (settings.beatsReady) "Needs Siansa Beats 0.53 or newer to make them instead." else "With Siansa Beats set up, it can make them from your listening instead.")
                    PageLink("Today's mix and vibes", if (settings.dailyMix.autoUpdate) "Auto update on" else "Auto update off", "radiosVibes") { nav.navigate("vibes") }
                    // Issue #1389: the phone's own Smooth run, in More of you.
                    SwitchRow("Smooth run in More of you: the sound you play most, flowing by key and tempo", settings.phoneSmoothRun) {
                        graph.settings.save(graph.settings.current.copy(phoneSmoothRun = it))
                    }
                }
            }
            HorizontalDivider()
            // Each section folds (issue #776); open by default, folded ones stay folded (issue #780).
            FoldSection("Radio wandering", settings.radioDrift.label) {
                Hint("A song radio always starts with its song. How far may it wander from it?")
                RadioDriftChips(settings.radioDrift) { graph.settings.setRadioDrift(it) }
                Hint(settings.radioDrift.hint)
            }
            HorizontalDivider()
            FoldSection("When the queue ends", settings.continuousPlay.label) {
                Hint("When the queue is about to end, should Siansa add more songs?")
                ContinuousChips(settings.continuousPlay) { graph.settings.setContinuousPlay(it) }
                Hint(continuousHint(settings.continuousPlay, settings.soundReady, graph.djProblem()))
            }
            // The TV app has no sleep timer (issue #860), so nothing to wind down.
            if (!app.siansa.BuildConfig.TV_APP) {
                HorizontalDivider()
                FoldSection("Wind down", "${settings.windDownSongs} songs") {
                    Hint("With the sleep timer's Wind down switched on and no time picked, how many calmer songs play before the music ends?")
                    WindDownChips(settings.windDownSongs) { graph.settings.save(graph.settings.current.copy(windDownSongs = it)) }
                }
            }
        }
    }
}

/** 10 to 90 seconds for a book player's skip (issue #521). */
@Composable
internal fun SkipChips(selected: Int, tag: String, onPick: (Int) -> Unit) {
    Row(Modifier.tvFocusGroup().horizontalScroll(rememberScrollState()).testTag(tag), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
        AppSettings.BOOK_SKIP_CHOICES.forEach { n ->
            FilterChip(
                selected = selected == n,
                onClick = { onPick(n) },
                label = { Text("$n s") },
                modifier = Modifier.testTag("$tag-$n"),
            )
        }
    }
}

/** "Stay close", "A little", "Wander": how far a song radio may go from its song (issue #256). */
@Composable
internal fun RadioDriftChips(selected: RadioDrift, onPick: (RadioDrift) -> Unit) {
    Row(Modifier.tvFocusGroup().horizontalScroll(rememberScrollState()).testTag("radioDrift"), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
        RadioDrift.entries.forEach { drift ->
            FilterChip(
                selected = selected == drift,
                onClick = { onPick(drift) },
                label = { Text(drift.label) },
                modifier = Modifier.testTag("radioDrift-${drift.name}"),
            )
        }
    }
}

/** Off, Steady or DJ: what plays when the queue is about to end (issue #337). */
@Composable
internal fun ContinuousChips(selected: ContinuousMode, onPick: (ContinuousMode) -> Unit) {
    Row(Modifier.tvFocusGroup().horizontalScroll(rememberScrollState()).testTag("continuousPlay"), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
        ContinuousMode.entries.forEach { mode ->
            FilterChip(
                selected = selected == mode,
                onClick = { onPick(mode) },
                label = { Text(mode.label) },
                modifier = Modifier.testTag("continuousPlay-${mode.name}"),
            )
        }
    }
}

/** The line under the keep playing choices; DJ says when it can't run (no AudioMuse or Siansa Beats), and songs come as in Steady. */
internal fun continuousHint(mode: ContinuousMode, audioMuseReady: Boolean, djProblem: String? = null): String = when {
    mode != ContinuousMode.DJ -> mode.hint
    !audioMuseReady -> "${mode.hint} Neither Siansa Beats nor AudioMuse-AI is set up, so songs are added as in Steady."
    djProblem == "Needs Siansa Beats" -> "${mode.hint} Siansa Beats isn't set up or isn't answering, so songs are added as in Steady."
    djProblem == app.siansa.mix.DjReady.NEEDS_SOUND -> "${mode.hint} Siansa Beats doesn't have the songs' sound yet (it needs 0.25), so songs are added as in Steady."
    else -> mode.hint
}

/** 10, 20 or 30 calm songs for a wind down without a timer (issue #330). */
@Composable
internal fun WindDownChips(selected: Int, onPick: (Int) -> Unit) {
    Row(Modifier.tvFocusGroup().horizontalScroll(rememberScrollState()).testTag("windDownSongs"), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
        AppSettings.WIND_DOWN_CHOICES.forEach { n ->
            FilterChip(
                selected = selected == n,
                onClick = { onPick(n) },
                label = { Text("$n songs") },
                modifier = Modifier.testTag("windDownSongs-$n"),
            )
        }
    }
}

/** None to five songs loaded ahead (issue #254). */
@Composable
internal fun PreloadRow(label: String, value: Int, tag: String, choices: IntRange = Preload.CHOICES, onPick: (Int) -> Unit) {
    Text(label, style = MaterialTheme.typography.bodyLarge)
    Row(Modifier.tvFocusGroup().horizontalScroll(rememberScrollState()).testTag(tag), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
        choices.forEach { n ->
            FilterChip(
                selected = value == n,
                onClick = { onPick(n) },
                label = { Text(if (n == 0) "None" else "$n") },
                // At least touch-size wide, so a one-digit chip gets no invisible touch margin and the gaps stay even.
                modifier = Modifier.widthIn(min = 48.dp).testTag("$tag-$n"),
            )
        }
    }
}

/**
 * Streaming quality: the original file or Opus, on Wi-Fi and on mobile data. On the Playback page since the owner
 * found it "buried in storage" (22 Nov), next to Untouched playback: what the server sends, then how the phone plays it.
 */
@Composable
internal fun StreamingQualitySection(settings: app.siansa.data.AppSettings, graph: app.siansa.AppGraph) {
    // A TV has no mobile data (the owner, 12 Nov): only the Wi-Fi quality, without "On Wi-Fi".
    val tv = app.siansa.BuildConfig.TV_APP
    FoldSection("Streaming quality", if (tv) qualityLabel(settings.transcodeWifiKbps) else "Wi-Fi ${qualityLabel(settings.transcodeWifiKbps)} · mobile ${qualityLabel(settings.transcodeMobileKbps)}") {
        Hint(ServerWords.streamingHint(settings.sourceKind))
        ChoicePicker(if (tv) "Quality" else "On Wi-Fi", settings.transcodeWifiKbps, qualities, "quality-wifi", ::qualityLabel) { graph.settings.save(graph.settings.current.copy(transcodeWifiKbps = it)) }
        if (!tv) ChoicePicker("On mobile data", settings.transcodeMobileKbps, qualities, "quality-mobile", ::qualityLabel) { graph.settings.save(graph.settings.current.copy(transcodeMobileKbps = it)) }
        Hint(if (tv) "Siansa always plays the quality chosen here; it never switches on its own." else "Siansa always plays the quality chosen here; it never switches on its own. On a slow connection, pick Opus for mobile data.")
    }
}

internal val qualities = listOf(0, 96, 128, 160, 192, 256, 320)

/** "Original" or "Opus 128", for a folded section's summary. */
internal fun qualityLabel(kbps: Int): String = if (kbps == 0) "Original" else "Opus $kbps kbit/s"

internal val cacheSizes = listOf(100, 250, 500, 1024, 2048, 5120, 0)
// 0 is Off: songs stream without being kept on the phone.
private val songCacheSizes = listOf(0, 512, 1024, 2048, 5120, 10240, 20480)

private data class StorageUsage(val images: Long, val songs: Long, val downloads: Long, val library: Long, val logs: Long)

/** Image and song cache sizes and usage, and what else the app keeps on the phone. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
/**
 * Settings › Storage (the owner, 13 Nov; Data before): the streaming quality, how many songs load ahead,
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
                library = context.getDatabasePath(app.siansa.data.Users.scoped(app.siansa.data.UserFiles.DATABASE)).length(),
                logs = AppLog.sizeBytes(),
            )
        }
    }

    Screen(title = "Storage", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(Space.Medium),
        ) {
            // Each section folds (issue #776); open by default, folded ones stay folded (issue #780).
            // A TV has no mobile data (the owner, 12 Nov): only the Wi-Fi quality, without "On Wi-Fi".
            val tv = app.siansa.BuildConfig.TV_APP
            val u = usage.valueOrNull()
            val preloadChoices = Preload.choices(settings)
            FoldSection("Load songs ahead", "Wi-Fi ${settings.preloadWifi.coerceIn(preloadChoices)} · mobile ${settings.preloadMobile.coerceIn(preloadChoices)}") {
                Hint("While a song plays, Siansa loads the next ones, one at a time, so they start at once and keep playing if the connection drops. Fewer means less data. Only original files are loaded ahead.")
                if (settings.songCacheMb <= 0) Hint("The song cache is off (below), so up to 3 songs are loaded ahead, and each is removed once it has played.")
                PreloadRow("On Wi-Fi", settings.preloadWifi.coerceIn(preloadChoices), "preload-wifi", preloadChoices) { graph.settings.save(graph.settings.current.copy(preloadWifi = it)) }
                // A TV has no mobile data (as Streaming quality above).
                if (!tv) PreloadRow("On mobile data", settings.preloadMobile.coerceIn(preloadChoices), "preload-mobile", preloadChoices) { graph.settings.save(graph.settings.current.copy(preloadMobile = it)) }
            }

            HorizontalDivider()
            // The TV sets its own size (StorageBudget, issue #1104): the sizes to pick from did nothing there.
            val tvSongsMb = if (tv) app.siansa.data.StorageBudget.ofTv(context).songsMb else null
            val songSummary = when {
                tvSongsMb != null -> u?.let { "${formatBytes(it.songs)} of ${formatMb(tvSongsMb)}" } ?: formatMb(tvSongsMb)
                settings.songCacheMb <= 0 -> "Off"
                else -> u?.let { "${formatBytes(it.songs)} of ${formatMb(settings.songCacheMb)}" } ?: formatMb(settings.songCacheMb)
            }
            FoldSection("Song cache", songSummary) {
            if (tvSongsMb != null) {
                Hint("Songs are kept on the TV as they play, so replays start at once. Siansa sets how much by the room the TV has.")
                usage.valueOrNull()?.let { u -> Text("In use: ${formatBytes(u.songs)} of ${formatMb(tvSongsMb)}", style = MaterialTheme.typography.bodyLarge) }
            } else {
            Hint("Songs are kept on the phone as they play, so replays and skips start at once and survive a bad connection. Only original-quality streams are kept. Off keeps nothing once it has played.")
            usage.valueOrNull()?.let { u ->
                Text(
                    if (settings.songCacheMb <= 0) "Off: songs aren't kept after they play"
                    else "In use: ${formatBytes(u.songs)} of ${formatMb(settings.songCacheMb)}",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            Text("Maximum size", style = MaterialTheme.typography.bodyLarge)
            Row(Modifier.tvFocusGroup().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                songCacheSizes.forEach { mb ->
                    FilterChip(
                        selected = settings.songCacheMb == mb,
                        onClick = {
                            graph.settings.save(graph.settings.current.copy(songCacheMb = mb))
                            if (mb <= 0) scope.launch {
                                // Off means nothing kept: the songs already cached go too.
                                withContext(Dispatchers.IO) {
                                    val cache = graph.songCache
                                    cache.keys.toList().forEach { key -> runCatching { cache.removeResource(key) } }
                                }
                                AppLog.i("Storage", "Song cache switched off and cleared")
                                refresh++
                            }
                        },
                        label = { Text(if (mb <= 0) "Off" else formatMb(mb)) },
                    )
                }
            }
            }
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
            // A row the remote lands on (TvActionRow): under the row of sizes, a narrow button alone was skipped.
            TvActionRow(onClick = clearSongs) { button ->
                OutlinedButton(modifier = button.focusRing(), onClick = clearSongs) { Text("Clear song cache") }
            }
            }

            // Switching the song cache off applies from the next song; a new size needs a restart.
            if (!tv && settings.songCacheMb != songsAtStart && settings.songCacheMb > 0) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(Space.Medium), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                        Text("New cache sizes apply after the app restarts.", style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = { restartApp(context) }, modifier = Modifier.focusRing()) { Text("Restart now") }
                    }
                }
            }

            HorizontalDivider()
            // Everything Downloads had (v1.0, the owner): the music kept on the phone, how it downloads, and the covers.
            DownloadSettings(nav)

            HorizontalDivider()
            // The log is under Help › Debugging (the owner, 17 Nov).
            FoldSection("Library on the phone", u?.let { formatBytes(it.library) }, tag = "other-data-on-this-phone") {
                u?.let { Text("Library database: ${formatBytes(it.library)}", style = MaterialTheme.typography.bodyMedium) }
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
            contentPadding = PaddingValues(Space.Page),
            verticalArrangement = Arrangement.spacedBy(Space.Tight),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    // Its switch is in Help › Debugging, once (the owner, 17 Nov).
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
                        FilterChip(selected = !problemsOnly, onClick = { problemsOnly = false }, label = { Text("Everything") })
                        FilterChip(
                            selected = problemsOnly,
                            onClick = { problemsOnly = true },
                            label = { Text("Problems ($errors errors, $warnings warnings)") },
                        )
                    }
                    Text("Newest first · ${formatBytes(AppLog.sizeBytes())}", style = MaterialTheme.typography.labelMedium)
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
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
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
