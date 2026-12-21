package app.siansa.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.AppGraph
import app.siansa.data.LATEST_MIX
import app.siansa.data.RecentPlay
import app.siansa.log.AppLog
import app.siansa.mix.MixGenerator
import kotlinx.coroutines.launch

/**
 * The pin on a page's title bar: puts the page in Home's Shortcuts, or takes it out. [route] is what
 * it's pinned as ([app.siansa.data.shortcutRoute]: a mix by its kind), [title] and [cover] what the tile shows.
 */
@Composable
internal fun PinShortcutButton(route: String?, title: String, cover: String?, tint: Color = LocalContentColor.current) {
    if (route.isNullOrBlank()) return
    val graph = LocalGraph.current
    val launcher = rememberPlayLauncher()
    val pinned by graph.pinnedShortcuts.state.collectAsStateWithLifecycle()
    // Read from the phone when first asked for ([PinnedShortcuts.all]): until then the pin would say "not pinned".
    LaunchedEffect(Unit) { graph.pinnedShortcuts.all() }
    val on = pinned.orEmpty().any { it.route == route }
    IconButton(
        onClick = {
            graph.scope.launch {
                if (on) graph.pinnedShortcuts.unpin(route) else graph.pinnedShortcuts.pin(RecentPlay(route, title, cover, System.currentTimeMillis()))
            }
            AppLog.i("Home", "Shortcuts: ${if (on) "unpinned" else "pinned"} $route")
            launcher.notify(if (on) "Taken out of Shortcuts" else "Added to Shortcuts")
        },
        modifier = Modifier.testTag("pinShortcut"),
    ) {
        Icon(
            if (on) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
            if (on) "Remove from Shortcuts" else "Add to Shortcuts",
            tint = if (on) Accent else tint,
        )
    }
}

/**
 * The newest mix of a kind ([selector]), as a pinned shortcut opens it: Siansa Beats' as it has it now ("beats-new"),
 * this phone's own (On repeat…) made today if it isn't yet, or the newest kept of any other kind. Null when there's none.
 */
internal suspend fun latestMixId(graph: AppGraph, selector: String): String? {
    if (selector.startsWith("beats-")) {
        val kind = selector.removePrefix("beats-")
        val shelves = graph.beatsMixes.state.value ?: runCatching { graph.beatsMixes.refresh() }.getOrNull()
        // One of the Portal's (a side, Next steps, a time of the week): from the stretch last shown, else its usual one.
        val mix = shelves?.shelves?.flatMap { it.mixes }?.firstOrNull { it.id == kind } ?: graph.beatsPortal.mix(kind)
            ?: runCatching { graph.beatsPortal.refresh(app.siansa.net.BeatsPortal.Stretch.DAYS_90) }.getOrNull()?.mixes?.firstOrNull { it.id == kind }
        if (mix != null) {
            val songs = graph.library.songs(mix.songIds)
            if (songs.isNotEmpty()) {
                val kept = keptBeatsMix(mix, songs, shelves?.keepDays ?: 0)
                graph.mixes.save(kept)
                return kept.id
            }
        }
    }
    MixGenerator.Personal.entries.firstOrNull { it.id == selector }?.let { kind ->
        runCatching { graph.generator.ensurePersonal(kind) }.getOrNull()?.let { return it.id }
    }
    return graph.mixes.all().filter { it.selectorId == selector }.maxByOrNull { it.createdAt }?.id
}

/** Where a pinned mix opens: its newest one's page, in place of this one; a word when there's none yet. */
@Composable
internal fun LatestMixScreen(nav: NavController, selector: String) {
    val graph = LocalGraph.current
    var missing by remember { mutableStateOf(false) }
    LaunchedEffect(selector) {
        val id = runCatching { latestMixId(graph, selector) }.getOrNull()
        if (id != null) {
            nav.navigate("mix/$id") { popUpTo("$LATEST_MIX{selector}") { inclusive = true } }
        } else {
            AppLog.w("Home", "Shortcut to the newest $selector: there's none yet")
            missing = true
        }
    }
    Box(Modifier.fillMaxSize().statusBarsPadding().padding(Space.Page), contentAlignment = Alignment.Center) {
        if (missing) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                Text("This mix isn't made yet", style = TextStyles.Heading)
                TextButton(onClick = { nav.popBackStack() }) { Text("Back") }
            }
        }
    }
}

/** The pinned shortcuts in Shortcuts' cog: each with up, down and remove; a word on pinning when there are none. */
@Composable
internal fun PinnedShortcutList(
    pinned: List<RecentPlay>,
    onMove: (String, Int) -> Unit,
    onUnpin: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.testTag("pinnedShortcuts")) {
        if (pinned.isEmpty()) {
            Text(
                "Open an album, playlist, mix or artist and tap the pin at the top to add it here.",
                style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        pinned.forEachIndexed { i, p ->
            Row(Modifier.fillMaxWidth().testTag("pinnedShortcut"), verticalAlignment = Alignment.CenterVertically) {
                Text(p.title, style = TextStyles.Body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                IconButton(onClick = { onMove(p.route, -1) }, enabled = i > 0) { Icon(Icons.Rounded.KeyboardArrowUp, "Move ${p.title} up") }
                IconButton(onClick = { onMove(p.route, 1) }, enabled = i < pinned.lastIndex) { Icon(Icons.Rounded.KeyboardArrowDown, "Move ${p.title} down") }
                IconButton(onClick = { onUnpin(p.route) }, modifier = Modifier.testTag("unpinShortcut")) { Icon(Icons.Rounded.Close, "Remove ${p.title}") }
            }
        }
    }
}
