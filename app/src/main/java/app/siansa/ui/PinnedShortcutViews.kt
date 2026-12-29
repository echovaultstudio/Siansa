package app.siansa.ui

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import app.siansa.net.BeatsMixes
import app.siansa.data.Users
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
import androidx.compose.material.icons.outlined.ViewDay
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.ViewDay
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.AppGraph
import app.siansa.data.LATEST_MIX
import app.siansa.data.Mix
import app.siansa.data.RecentPlay
import app.siansa.log.AppLog
import app.siansa.mix.MixGenerator
import kotlinx.coroutines.launch

/**
 * The pin on the title bar of a page without a + (a book, the favourite albums and artists): a menu with the two lines the
 * +'s sheet has, Add to Shortcuts and Pin as a card. [route] is what it's pinned as, [title] and [cover] what it shows.
 */
@Composable
internal fun PinButton(route: String?, title: String, cover: String?, tint: Color = LocalContentColor.current) {
    if (route.isNullOrBlank()) return
    val pin = remember(route, title, cover) { PagePin(route, title, cover) }
    PinMenu(rememberShortcutPin(pin), rememberCardPin(pin), tint)
}

/** [PinButton]'s button and menu, for what's [shortcut] and [card] now. */
@Composable
internal fun PinMenu(shortcut: PinToggle?, card: PinToggle?, tint: Color = LocalContentColor.current) {
    var open by remember { mutableStateOf(false) }
    val on = shortcut?.on == true || card?.on == true
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.testTag("pinPage")) {
            Icon(if (on) Icons.Rounded.PushPin else Icons.Outlined.PushPin, "Pin to Home", tint = if (on) Accent else tint)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (shortcut != null) PinMenuLine(if (shortcut.on) "Take out of Shortcuts" else "Add to Shortcuts", if (shortcut.on) Icons.Rounded.PushPin else Icons.Outlined.PushPin, "pinShortcut") {
                open = false
                shortcut.toggle()
            }
            if (card != null) PinMenuLine(if (card.on) "Take the card off Home" else "Pin as a card", if (card.on) Icons.Rounded.ViewDay else Icons.Outlined.ViewDay, "pinCard") {
                open = false
                card.toggle()
            }
        }
    }
}

@Composable
private fun PinMenuLine(text: String, icon: ImageVector, tag: String, onClick: () -> Unit) =
    DropdownMenuItem(text = { Text(text) }, leadingIcon = { Icon(icon, null) }, onClick = onClick, modifier = Modifier.testTag(tag))

/**
 * The newest mix of a kind ([selector]), as a pinned shortcut opens it: Siansa Beats' as it has it now ("beats-new"),
 * this phone's own (On repeat…) made today if it isn't yet, or the newest kept of any other kind. Null when there's none.
 */
internal suspend fun latestMix(graph: AppGraph, selector: String): Mix? {
    // Today's mix is asked for by Home, and kept: the newest kept one is it.
    if (selector.startsWith("beats-") && selector != app.siansa.mix.BeatsToday.KIND) {
        val whose = BeatsMixes.madeFor(selector)
        val user = mixUser(graph, selector)
        if (user != null) {
            val kind = selector.removePrefix("beats-").substringBefore("~for:")
            val source = graph.beatsMixesOf(user)
            val portal = graph.beatsPortalOf(user)
            val shelves = source.state.value ?: runCatching { source.refresh() }.getOrNull()
            val mix = shelves?.shelves?.flatMap { it.mixes }?.firstOrNull { it.id == kind }
                // One of the Portal's (a side, Next steps, a time of the week): the picked stretch's as it is now, else any other's.
                ?: withContext(Dispatchers.IO) {
                    runCatching { portal.refresh(graph.beatsPortal.picked.value) }
                    portal.mix(kind)
                }
            val songs = mix?.let { graph.library.songs(it.songIds) }.orEmpty()
            if (mix != null && songs.isNotEmpty()) {
                return keptBeatsMix(mix, songs, shelves?.keepDays ?: 0, whose)
            }
        }
    }
    MixGenerator.Personal.entries.firstOrNull { it.id == selector }?.let { kind ->
        runCatching { graph.generator.ensurePersonal(kind) }.getOrNull()?.let { return it }
    }
    return graph.mixes.all().filter { it.selectorId == selector }.maxByOrNull { it.createdAt }
}

/** Whose Siansa Beats mix [selector] is: yours, or a shown user's ("beats-side-1~for:Kids"); null when they aren't shown any more. */
internal fun mixUser(graph: AppGraph, selector: String): Int? {
    val whose = BeatsMixes.madeFor(selector) ?: return Users.active
    return (graph.guests.shown.value - Users.active).firstOrNull { BeatsMixes.whoseName(graph.guests.settingsOf(it).current.navidromeUser) == whose }
}

/** The songs of the mix [latestMix] would open, as far as the phone has it already: no server is asked. */
internal suspend fun latestMixSongIds(graph: AppGraph, selector: String): List<String> {
    if (selector.startsWith("beats-") && selector != app.siansa.mix.BeatsToday.KIND) mixUser(graph, selector)?.let { user ->
        val kind = selector.removePrefix("beats-").substringBefore("~for:")
        val mix = graph.beatsMixesOf(user).state.value?.shelves?.flatMap { it.mixes }?.firstOrNull { it.id == kind } ?: graph.beatsPortalOf(user).mix(kind)
        // As [latestMix]: with none of its songs in the library, the last one kept is what opens.
        if (mix != null && graph.library.songs(mix.songIds).isNotEmpty()) return mix.songIds
    }
    return graph.mixes.all().filter { it.selectorId == selector }.maxByOrNull { it.createdAt }?.songs.orEmpty().map { it.id }
}

/**
 * [latestMix]'s id, to open its page: Siansa Beats' is kept on the phone first, as its page reads it from there. One
 * that came from there is left as it is: keeping it again would clear it away when its days are over.
 */
internal suspend fun latestMixId(graph: AppGraph, selector: String): String? =
    latestMix(graph, selector)?.also { if (it.selectorId.startsWith("beats-") && graph.mixes.get(it.id) != it) graph.mixes.save(it) }?.id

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
                TextButton(onClick = { nav.back() }) { Text("Back") }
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
                "Open an album, playlist, mix or artist, tap its + and then Add to Shortcuts to have it here.",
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
