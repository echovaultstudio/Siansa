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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import app.siansa.data.cover
import app.siansa.log.AppLog
import app.siansa.mix.MixGenerator
import kotlinx.coroutines.launch

/**
 * The pin on a page's title bar (the owner, 30 Nov): puts the page in Home's Shortcuts, or takes it out. [route] is what
 * it's pinned as ([app.siansa.data.shortcutRoute]: a mix by its kind), [title] and [cover] what the tile shows.
 */
@Composable
internal fun PinShortcutButton(route: String?, title: String, cover: String?, tint: Color = LocalContentColor.current) {
    if (route.isNullOrBlank()) return
    val graph = LocalGraph.current
    val launcher = rememberPlayLauncher()
    val pinned by graph.pinnedShortcuts.state.collectAsStateWithLifecycle()
    val cards by graph.pinnedCards.state.collectAsStateWithLifecycle()
    // Shortcuts cards of your own (the owner, 30 Nov): with any, the pin asks where.
    val own = cards.orEmpty().filter { it.source == app.siansa.mix.CardSource.SHORTCUTS && !it.notice }
    val inMain = pinned.orEmpty().any { it.route == route }
    val on = inMain || own.any { card -> card.shortcuts.any { it.route == route } }
    var choosing by remember { mutableStateOf(false) }
    fun shortcut() = RecentPlay(route, title, cover, System.currentTimeMillis())
    fun toggleMain() {
        graph.scope.launch { if (inMain) graph.pinnedShortcuts.unpin(route) else graph.pinnedShortcuts.pin(shortcut()) }
        AppLog.i("Home", "Shortcuts: ${if (inMain) "unpinned" else "pinned"} $route")
        launcher.notify(if (inMain) "Taken out of Shortcuts" else "Added to Shortcuts")
    }
    Box {
        IconButton(onClick = { if (own.isEmpty()) toggleMain() else choosing = true }, modifier = Modifier.testTag("pinShortcut")) {
            Icon(
                if (on) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                if (own.isNotEmpty()) "Shortcuts: choose where" else if (on) "Remove from Shortcuts" else "Add to Shortcuts",
                tint = if (on) Accent else tint,
            )
        }
        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }, modifier = Modifier.testTag("pinShortcutMenu")) {
            DropdownMenuItem(
                text = { Text("Shortcuts") }, onClick = { toggleMain() },
                trailingIcon = { if (inMain) Icon(Icons.Rounded.Check, "Pinned") }, modifier = Modifier.testTag("pinTo-main"),
            )
            own.forEach { card ->
                val there = card.shortcuts.any { it.route == route }
                DropdownMenuItem(
                    text = { Text(card.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    onClick = {
                        graph.scope.launch { graph.pinnedCards.toggleShortcut(card.id, shortcut()) }
                        AppLog.i("Home", "Shortcuts card \"${card.title}\": ${if (there) "unpinned" else "pinned"} $route")
                        launcher.notify(if (there) "Taken out of ${card.title}" else "Added to ${card.title}")
                    },
                    trailingIcon = { if (there) Icon(Icons.Rounded.Check, "Pinned") }, modifier = Modifier.testTag("pinTo-${card.id}"),
                )
            }
        }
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
        val mix = shelves?.shelves?.flatMap { it.mixes }?.firstOrNull { it.id == kind }
        if (mix != null) {
            val songs = graph.library.songs(mix.songIds)
            if (songs.isNotEmpty()) {
                val kept = keptBeatsMix(mix, songs, shelves.keepDays)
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
                Text("This mix isn't made yet", style = MaterialTheme.typography.titleMedium)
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
    emptyHint: String = "Open an album, playlist, mix or artist and tap the pin at the top to add it here.",
) {
    Column(modifier.testTag("pinnedShortcuts")) {
        if (pinned.isEmpty()) {
            Text(
                emptyHint,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        pinned.forEachIndexed { i, p ->
            Row(Modifier.fillMaxWidth().testTag("pinnedShortcut"), verticalAlignment = Alignment.CenterVertically) {
                Text(p.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                IconButton(onClick = { onMove(p.route, -1) }, enabled = i > 0) { Icon(Icons.Rounded.KeyboardArrowUp, "Move ${p.title} up") }
                IconButton(onClick = { onMove(p.route, 1) }, enabled = i < pinned.lastIndex) { Icon(Icons.Rounded.KeyboardArrowDown, "Move ${p.title} down") }
                IconButton(onClick = { onUnpin(p.route) }, modifier = Modifier.testTag("unpinShortcut")) { Icon(Icons.Rounded.Close, "Remove ${p.title}") }
            }
        }
    }
}

/**
 * A Shortcuts card of your own on Home (the owner, 30 Nov: "create a card, one of them being a shortcuts card"): the
 * pages pinned to it, in the card's look, a grid as it comes. Empty, it says how to fill it.
 */
@Composable
internal fun ShortcutsCardRow(nav: NavController, card: app.siansa.mix.PinnedCard) {
    val graph = LocalGraph.current
    val mixes by graph.mixes.state.collectAsStateWithLifecycle()
    if (card.shortcuts.isEmpty()) {
        Column(Modifier.fillMaxWidth().testTag("shortcutsCardEmpty")) {
            SectionTitle(card.title)
            Text(
                "Nothing pinned yet. Open an album, playlist, mix or artist and tap the pin at the top.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Space.Page),
            )
        }
        return
    }
    val items = card.shortcuts.map { p ->
        // A mix pinned by its kind: the newest one kept, for its picture.
        val kept = p.route.takeIf { it.startsWith(LATEST_MIX) }?.removePrefix(LATEST_MIX)
            ?.let { kind -> mixes.orEmpty().filter { it.selectorId == kind }.maxByOrNull { it.createdAt } }
        HomeItem("${card.id}-${p.route}", p.title, shortcutKind(p.route), coverArt = if (kept != null) null else p.cover,
            colors = generatedCoverColors(p.route) ?: tileColors(p.title), round = p.route.startsWith("artist/"),
            open = { nav.navigate(p.route) }, mosaic = kept?.songs?.map { it.cover }.orEmpty())
    }
    HomeLookRow(beatsCardLook(card.look), "pinned-${card.id}", card.title, items, gridSize = card.gridSize)
}
