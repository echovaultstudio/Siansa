package app.siansa.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.data.DatabasePart
import app.siansa.data.DatabaseSize
import app.siansa.data.SyncPhase
import app.siansa.data.SyncProgress
import app.siansa.log.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.NumberFormat

/** The page's address; its groups are found from the settings' search. */
internal const val DATABASE_PAGE = "settings/database"

/** What's asked before it's done. */
private enum class DatabaseAsk { CLEAR, REBUILD }

/**
 * Settings › Storage › Database: what Siansa's database takes on this phone and what for, whether downloads bring their
 * lyrics, and cleaning up: packing it, forgetting what was played, and building it anew from the server.
 */
@Composable
fun DatabaseScreen(nav: NavController) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val sync by graph.sync.progress.collectAsStateWithLifecycle()
    val connection by graph.connection.state.collectAsStateWithLifecycle()
    var refresh by remember { mutableIntStateOf(0) }
    // What it takes at once, and its parts once they're counted, which reads all of it.
    val size by pageState(DATABASE_PAGE, "size", refresh to sync.running, onPhone = { DatabaseSize(graph.databaseCare.bytes()) }) { graph.databaseCare.size() }
    val plays by pageState(DATABASE_PAGE, "plays", refresh) { graph.history.count() }
    var busy by remember { mutableStateOf(false) }
    var compacted by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf<DatabaseAsk?>(null) }

    fun compact() {
        busy = true
        compacted = null
        scope.launch {
            compacted = try {
                compactedWords(graph.databaseCare.compact())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w("Database", "Compacting failed: ${e.message}")
                "✗ Couldn't compact it: ${e.message ?: "no details"}"
            }
            busy = false
            refresh++
        }
    }

    Screen(title = "Database", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(SETTINGS_GROUP_GAP),
        ) {
            DatabaseHolds(size.valueOrNull())
            // The TV has no downloads.
            if (!app.siansa.BuildConfig.TV_APP) {
                SettingsGroup("Downloads", tag = "database-downloads") {
                    SwitchRow(
                        "Save lyrics with downloads", "Downloaded songs have their lyrics without a connection too.",
                        settings.downloadLyrics, tag = "downloadLyrics",
                    ) { graph.settings.setDownloadLyrics(it) }
                }
            }
            DatabaseCleanUp(
                sync = sync, plays = plays.valueOrNull(), beats = settings.beatsSetUp, online = !connection.offline, busy = busy, compacted = compacted,
                onCompact = ::compact, onClear = { ask = DatabaseAsk.CLEAR }, onRebuild = { ask = DatabaseAsk.REBUILD }, onStop = { graph.sync.cancel() },
            )
        }
    }

    when (ask) {
        DatabaseAsk.CLEAR -> AskFirst(
            "Clear your play history?",
            "What you played, and when, is forgotten on $HERE: last played, play counts and what your mixes go by start again." +
                if (settings.beatsSetUp) " Siansa Beats keeps its own history." else "",
            yes = "Clear", no = "Keep", onNo = { ask = null },
        ) {
            ask = null
            scope.launch {
                graph.history.clear()
                refresh++
            }
        }
        DatabaseAsk.REBUILD -> AskFirst(
            "Rebuild the database?",
            "Siansa reads your whole library from the server again and builds the database anew. That takes a few minutes in a large library, and your " +
                "music plays on meanwhile. " + (if (app.siansa.BuildConfig.TV_APP) "Your play history stays." else "Your play history, your downloads and the playlists on this phone stay."),
            yes = "Rebuild", no = "Cancel", onNo = { ask = null },
        ) {
            ask = null
            graph.sync.start(afresh = true)
        }
        null -> Unit
    }
}

/** What the database takes ([size]; its parts are empty while they're counted), in one number, as a bar of its parts and one by one. */
@Composable
internal fun DatabaseHolds(size: DatabaseSize?, tv: Boolean = app.siansa.BuildConfig.TV_APP) {
    val parts = DatabasePart.entries.filter { !tv || it != DatabasePart.DOWNLOADS }
    SettingsGroup("What it holds") {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
            Text(size?.let { formatBytes(it.bytes) } ?: "…", style = TextStyles.Display, fontWeight = FontWeight.ExtraBold, modifier = Modifier.alignByBaseline().testTag("databaseSize"))
            Text("on $HERE", style = TextStyles.Detail, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.alignByBaseline())
        }
        PartsBar(parts.map { (size?.of(it) ?: 0L) to partColour(it) })
        Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
            parts.forEach { part ->
                Row(
                    Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.testTag("databasePart-${part.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Medium),
                ) {
                    Box(Modifier.size(PART_DOT).background(partColour(part), CircleShape))
                    Text(partName(part), Modifier.weight(1f), style = TextStyles.Detail)
                    if (!size?.parts.isNullOrEmpty()) SettingValue(formatBytes(size?.of(part) ?: 0), maxLines = 1)
                }
            }
        }
    }
}

/** A bar of [parts], each as long as its share; it fills up once they're counted. */
@Composable
private fun PartsBar(parts: List<Pair<Long, Color>>) {
    val all = parts.sumOf { it.first }
    val filled by animateFloatAsState(if (all > 0) 1f else 0f, Motion.enter(Motion.SLOW), label = "databaseBar")
    Box(Modifier.fillMaxWidth().height(PARTS_BAR).clip(Corner.Round).background(ProgressTrack).testTag("databaseBar")) {
        Row(Modifier.fillMaxWidth(filled).fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(PARTS_LINE)) {
            parts.filter { it.first > 0 }.forEach { (bytes, colour) ->
                Box(Modifier.weight((bytes.toFloat() / all).coerceAtLeast(PART_LEAST)).fillMaxHeight().background(colour))
            }
        }
    }
}

/** The three ways to clean up; what [compacted] came to is under its name, and a rebuild shows how far it is where its button was. */
@Composable
internal fun DatabaseCleanUp(
    sync: SyncProgress,
    plays: Int?,
    beats: Boolean,
    online: Boolean,
    busy: Boolean,
    compacted: String?,
    onCompact: () -> Unit,
    onClear: () -> Unit,
    onRebuild: () -> Unit,
    onStop: () -> Unit,
) {
    // One after another: a sync writes to the database too.
    val free = !busy && !sync.running
    SettingsGroup("Clean up") {
        ActionRow(
            "Compact database", "Compact", "databaseCompact", hint = if (busy) "Compacting…" else "Frees unused space.", enabled = free, result = compacted,
        ) { if (free) onCompact() }
        val some = plays != 0
        ActionRow(
            "Clear play history", "Clear", "databaseClear", hint = clearHint(plays, beats), kind = ActionKind.REMOVES, enabled = !busy && some,
        ) { if (!busy && some) onClear() }
        if (sync.running && sync.afresh) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                ActionRow("Rebuilding the database", "Stop", "databaseRebuildStop", hint = rebuildLine(sync), onClick = onStop)
                val fraction = sync.fraction
                if (fraction != null) LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth(), trackColor = ProgressTrack)
                else LinearProgressIndicator(Modifier.fillMaxWidth(), trackColor = ProgressTrack)
            }
        } else {
            ActionRow(
                "Rebuild database", "Rebuild", "databaseRebuild",
                hint = if (online) "Reads your whole library from the server again." else "Needs a connection to your server.",
                enabled = free && online, result = rebuiltWords(sync),
            ) { if (free && online) onRebuild() }
        }
    }
}

@Composable
private fun AskFirst(title: String, text: String, yes: String, no: String, onNo: () -> Unit, onYes: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNo,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onYes, modifier = Modifier.testTag("databaseYes")) { Text(yes) } },
        dismissButton = { TextButton(onClick = onNo) { Text(no) } },
    )
}

internal fun partName(part: DatabasePart): String = when (part) {
    DatabasePart.MUSIC -> "Songs, albums and artists"
    DatabasePart.LISTS -> "Search and lists"
    DatabasePart.ARTISTS -> "Biographies and similar artists"
    DatabasePart.DOWNLOADS -> "Lyrics and sound of downloads"
    DatabasePart.PLAYS -> "Play history"
}

/** The accent, a step fainter for each part after the first. */
@Composable
private fun partColour(part: DatabasePart): Color = MaterialTheme.colorScheme.primary.copy(alpha = PART_SHADES[part.ordinal])

/** What came of compacting it. */
internal fun compactedWords(freed: Long): String = if (freed < WORTH_SAYING) "✓ Nothing to free" else "✓ ${formatBytes(freed)} freed"

internal fun clearHint(plays: Int?, beats: Boolean): String = when (plays) {
    null -> "What you played on $HERE."
    0 -> "Nothing played yet."
    else -> "${playCount(plays)} on $HERE." + if (beats) " What Siansa Beats has stays." else ""
}

/** How far a rebuild is, under its name. */
internal fun rebuildLine(p: SyncProgress): String {
    val n = NumberFormat.getIntegerInstance()
    return when (p.phase) {
        SyncPhase.ARTISTS, SyncPhase.ALBUMS -> "${n.format(p.artists)} artists and ${n.format(p.albums)} albums read"
        SyncPhase.SONGS -> "${n.format(p.songs)} of ${n.format(p.songsExpected)} songs read"
        else -> syncHeadline(p)
    }
}

/** What came of the last rebuild; null when there was none, or a sync since. */
internal fun rebuiltWords(p: SyncProgress): String? = when {
    !p.afresh -> null
    p.phase == SyncPhase.DONE -> "✓ Rebuilt with ${NumberFormat.getIntegerInstance().format(p.songs)} songs"
    p.phase == SyncPhase.FAILED -> "✗ Not rebuilt, your library is as it was: ${p.error ?: "no details"}"
    else -> null
}

private val HERE = if (app.siansa.BuildConfig.TV_APP) "this TV" else "this phone"

private val PART_SHADES = listOf(1f, 0.72f, 0.52f, 0.38f, 0.26f)
private val PART_DOT = 10.dp  // spacing: exact
private val PARTS_BAR = 12.dp  // spacing: exact
/** The line between two parts of the bar. */
private val PARTS_LINE = 2.dp  // spacing: exact
/** The least of the bar a part takes that has anything, so it can be seen. */
private const val PART_LEAST = 0.01f
/** Less than this freed is nothing worth naming. */
private const val WORTH_SAYING = 100L * 1024
