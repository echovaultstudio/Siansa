package app.siansa.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.data.Artist
import app.siansa.data.UserEntry
import app.siansa.data.Users
import app.siansa.data.normalizeKey
import app.siansa.mix.SuggestedArtist
import app.siansa.mix.SuggestionSeeds
import coil3.compose.AsyncImage
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalUriHandler
import app.siansa.log.AppLog
import app.siansa.mix.Concert
import app.siansa.mix.ConcertGroup
import app.siansa.mix.ConcertRules
import app.siansa.mix.ConcertsFound
import app.siansa.mix.DiscoverAlbums
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.ui.semantics.clearAndSetSemantics
import app.siansa.mix.MissingAlbums
import app.siansa.mix.NewRelease
import app.siansa.net.DiscoverMissing
import androidx.compose.runtime.produceState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.CircularProgressIndicator
import app.siansa.net.DeezerAlbum
import app.siansa.net.DeezerPreview
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * What the Discover page shows (issue #1600; the owner, 8 Dec: "the spider map should be remade… easy and logical
 * navigation on mobile devices"): one of your artists at a time, picked from a row, in the middle of the artists like
 * it. Before, every one of your artists and every suggestion shared one map, and their names sat on each other.
 * Pure, so it's tested; the screen draws it.
 */
object Discover {
    /** One of your artists that some suggestion is like: how often you played them lately, and how many it leads to. */
    data class Seed(val name: String, val plays: Int, val leadsTo: Int)

    /** A user on this phone whose music shows, as a chip: on while Discover goes on their music. */
    data class Server(val id: Int, val name: String, val on: Boolean)

    /** The most artists around the one in the middle: more wouldn't each be a finger wide on a phone. */
    const val MAP_MOST = 6

    /** How far from the middle the artists sit, as a share of the map's width. */
    const val RING = 0.34f

    /** Your artists that lead somewhere, the most played first, then those leading to more, then as they came. */
    fun seeds(suggestions: List<SuggestedArtist>, plays: Map<String, Int>): List<Seed> {
        val names = suggestions.flatMap { it.because }.distinctBy(::normalizeKey)
        return names.map { name -> Seed(name, plays[name] ?: 0, suggestions.count { s -> s.because.any { normalizeKey(it) == normalizeKey(name) } }) }
            .sortedWith(compareByDescending<Seed> { it.plays }.thenByDescending { it.leadsTo })
    }

    /** The one in the middle: the one picked while it's still there, else the first. */
    fun focus(seeds: List<Seed>, picked: String?): Seed? =
        seeds.firstOrNull { picked != null && normalizeKey(it.name) == normalizeKey(picked) } ?: seeds.firstOrNull()

    /** The suggestions like [seed], as they were ranked. */
    fun around(suggestions: List<SuggestedArtist>, seed: String): List<SuggestedArtist> =
        suggestions.filter { s -> s.because.any { normalizeKey(it) == normalizeKey(seed) } }

    /** Where [count] artists sit around the middle of a unit square, the first at the top, then clockwise. */
    fun ring(count: Int): List<Pair<Float, Float>> = List(count) { i ->
        val angle = -PI / 2 + 2 * PI * i / count
        (0.5f + RING * cos(angle).toFloat()) to (0.5f + RING * sin(angle).toFloat())
    }

    /** How strong a suggestion's line is, 0 to 1: the more of your artists it's like, the stronger. */
    fun strength(s: SuggestedArtist): Float = s.because.size.coerceIn(1, 3) / 3f

    /**
     * The server chips: the users whose music shows on this phone, the one in use first. None when only one shows,
     * as there's nothing to choose. A user is named by the name given to their server, else their login.
     */
    fun servers(users: List<UserEntry>, shown: Set<Int>, active: Int, off: Set<Int>): List<Server> {
        val listed = users.filter { it.id in shown || it.id == active }.sortedByDescending { it.id == active }
        if (listed.size < 2) return emptyList()
        return listed.map { Server(it.id, it.serverName?.takeIf(String::isNotBlank) ?: it.title, it.id !in off) }
    }

    /** Discover's parts, each a tab while it's on in Settings (issue #1603). */
    enum class Tab(val label: String) { ARTISTS("Artists"), RELEASES("New releases"), MISSING("Missing albums"), CONCERTS("Concerts") }

    /** The tabs to show: none while Discover is off as a whole. */
    fun tabs(on: Boolean, artists: Boolean, releases: Boolean, missing: Boolean, concerts: Boolean = false): List<Tab> =
        if (!on) emptyList()
        else listOfNotNull(Tab.ARTISTS.takeIf { artists }, Tab.RELEASES.takeIf { releases }, Tab.MISSING.takeIf { missing }, Tab.CONCERTS.takeIf { concerts })

    /** The tab in view: the one picked while it's still on, else the first. */
    fun tab(tabs: List<Tab>, picked: String?): Tab? = tabs.firstOrNull { it.name == picked } ?: tabs.firstOrNull()

    /** "You have 3 of 7 albums", "You have their 1 album", "You have all 4 albums". */
    fun haveText(have: Int, total: Int): String = when {
        total <= 0 -> "No albums found"
        have >= total -> if (total == 1) "You have their 1 album" else "You have all $total albums"
        else -> "You have $have of $total albums"
    }

    /** "played 12 times lately", "played once lately", or nothing when Siansa has no play of them. */
    fun playsText(plays: Int): String? = when {
        plays <= 0 -> null
        plays == 1 -> "played once lately"
        else -> "played $plays times lately"
    }

    /**
     * Why a suggestion is there, for its card: the artists of yours it's like, and what Deezer knows of it. How much
     * you play the one in the middle is said once, over the cards, not on each.
     */
    fun reasons(s: SuggestedArtist): List<String> = buildList {
        similarToText(s.because)?.let(::add)
        if (s.fans > 0) add("${shortCount(s.fans)} people listen to them on Deezer")
        if (s.albums > 0) add(if (s.albums == 1) "1 album to discover" else "${s.albums} albums to discover")
    }
}

/** Discover's old address (issue #1616): Search opens on Discover in its place. */
@Composable
internal fun DiscoverRedirect(nav: NavController) {
    LaunchedEffect(Unit) {
        SearchReset.showDiscover()
        nav.popBackStack()
        (nav as? androidx.navigation.NavHostController)?.switchTab("search") ?: nav.navigate("search")
    }
}

/**
 * Discover itself, on Search beside the search box (issues #1605, #1612, #1616; the owner, 8 Dec: "Discover is now
 * part of search"), with a link to its settings at the foot.
 */
@Composable
internal fun DiscoverBody(nav: NavController) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val off = remember(settings.discoverServersOff) { SuggestionSeeds.parse(settings.discoverServersOff) }
    val shown = remember { Users.shown(context) }
    val servers = remember(off) { Discover.servers(Users.all(context), shown, Users.active, off) }
    val tabs = Discover.tabs(settings.discoverOn, settings.discoverArtists, settings.discoverReleases, settings.discoverMissing, settings.discoverConcerts)
    var pickedTab by rememberSaveable { mutableStateOf<String?>(null) }
    val tab = Discover.tab(tabs, pickedTab)
    // Worked out by Siansa Beats each night (issue #1610): asked when the page opens, every 15 seconds while Siansa
    // Beats is still working it out, and once an hour otherwise.
    val kept by graph.discover.state.collectAsStateWithLifecycle()
    var failed by remember { mutableStateOf<String?>(null) }
    if (settings.beatsReady && tab != null) LaunchedEffect(Unit) {
        while (true) {
            failed = try {
                graph.discover.refresh()
                null
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                e.message ?: "Siansa Beats couldn't be reached"
            }
            kotlinx.coroutines.delay(if (graph.discover.state.value?.working != false) app.siansa.net.BeatsDiscover.WORKING_MS else app.siansa.net.BeatsDiscover.EVERY_MS)
        }
    }
    // The servers left out, as Siansa Beats names them: each user's login is asked about once.
    val offServers by produceState(emptySet<String>(), off, servers) {
        val ids = servers.associate { s -> s.id to runCatching { graph.beats.serverOf(if (s.id == Users.active) graph.settings.current else graph.guests.settingsOf(s.id).current) }.getOrNull() }
        value = SuggestionSeeds.beatsServersOff(off, servers.map { it.id }, ids::get)
    }
    val found = remember(kept, offServers) { kept?.without(offServers) }
    val seedNames = remember(found) { found?.artists.orEmpty().flatMap { it.because }.distinctBy(::normalizeKey) }
    val faces by produceState(emptyMap<String, Artist>(), seedNames) { value = facesOf(graph, seedNames) }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    var view by rememberSaveable { mutableStateOf(VIEW_MAP) }
    var open by remember { mutableStateOf<SuggestedArtist?>(null) }
    val scope = rememberCoroutineScope()
    val previews = settings.discoverPreviews
    // A preview stops when the page is left.
    DisposableEffect(Unit) { onDispose { graph.previews.stop() } }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(Modifier.fillMaxSize().testTag("discoverPage"), contentPadding = PaddingValues(bottom = bottomBarPadding(Space.Large) + PREVIEW_BAR)) {
            item { Spacer(Modifier.height(Space.Small)) }
            if (tab == null) {
                item { DiscoverOff { nav.navigate("settings/discovery") } }
                return@LazyColumn
            }
            // Only with Siansa Beats (the owner, 8 Dec: "keeping Siansa lightweight").
            if (!settings.beatsReady) {
                item { DiscoverNeedsBeats { nav.navigate("settings/services") } }
                return@LazyColumn
            }
            if (tabs.size > 1) item { DiscoverTabs(tabs, tab) { pickedTab = it.name } }
            if (servers.isNotEmpty()) {
                item {
                    ServerChips(servers) { server ->
                        val next = SuggestionSeeds.toggled(off, server.id, servers.map { it.id })
                        graph.settings.save(settings.copy(discoverServersOff = SuggestionSeeds.format(next)))
                        picked = null
                    }
                }
            }
            val d = found
            if (d == null || (d.made == null && d.working)) {
                item {
                    when {
                        d != null -> Quiet("Siansa Beats is looking now, from the music you play. This takes a minute or two.")
                        failed != null -> Quiet("Siansa Beats couldn't be reached: $failed")
                        else -> Box(Modifier.fillMaxWidth().padding(Space.Large), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    }
                }
                return@LazyColumn
            }
            when (tab) {
                Discover.Tab.ARTISTS -> item {
                    val seeds = remember(d) { Discover.seeds(d.artists, d.plays) }
                    val focus = Discover.focus(seeds, picked)
                    if (focus == null) {
                        Quiet(
                            if (off.isNotEmpty()) "Nothing from the servers that are on. Suggestions are made from the artists you play most on them."
                            else "Nothing yet. Siansa Beats looks each night, from the artists you play most.",
                        )
                    } else {
                        val around = remember(d, focus.name) { Discover.around(d.artists, focus.name) }
                        DiscoverArtists(
                            seeds, focus, faces, around, d.plays, view == VIEW_MAP,
                            onView = { view = if (it) VIEW_MAP else VIEW_LIST }, onPick = { picked = it.name },
                            preview = if (previews) ({ a -> PreviewButton("artist:${normalizeKey(a.name)}", a.name) { artistPreview(graph, a) } }) else null,
                        ) { open = it }
                    }
                }
                Discover.Tab.RELEASES -> item { ReleasesPart(d.releases, off.isNotEmpty(), previews) }
                Discover.Tab.MISSING -> item { MissingPart(d.missing, off.isNotEmpty(), previews) }
                Discover.Tab.CONCERTS -> item { ConcertsPart(off, d.seeds.map { it.name }, d.artists) { nav.navigate("settings/discovery") } }
            }
            item {
                TextButton(onClick = { nav.navigate("settings/discovery") }, modifier = Modifier.padding(horizontal = Space.Small, vertical = Space.Medium).testTag("discoverSettings")) {
                    Icon(Icons.Rounded.Tune, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(Space.Small))
                    Text("Discover settings")
                }
            }
        }
        PreviewBar(Modifier.align(Alignment.BottomCenter).padding(bottom = bottomBarPadding(Space.Small)))
    }
    open?.let { artist ->
        SuggestedArtistDialog(
            artist,
            onHide = {
                scope.launch {
                    runCatching { graph.discover.hide(artist.name) }.onFailure {
                        AppLog.w("Discover", "Couldn't hide ${artist.name}: ${it.message}")
                        android.widget.Toast.makeText(context, "Siansa Beats couldn't be reached: ${artist.name} wasn't hidden", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
                open = null
            },
            extra = if (previews) ({ PreviewButton("artist:${normalizeKey(artist.name)}", artist.name, wide = true) { artistPreview(graph, artist) } }) else null,
        ) { open = null }
    }
}

/** Thirty seconds of [artist]'s most played song, found by Siansa Beats on Deezer when played. */
private suspend fun artistPreview(graph: app.siansa.AppGraph, artist: SuggestedArtist): DeezerPreview? =
    (artist.deezerId ?: artist.link?.let { Regex("/artist/(\\d+)").find(it) }?.groupValues?.get(1)?.toLongOrNull())?.let { graph.discover.preview(artist = it) }

/** Each of [names] as the library has them, for their picture. */
private suspend fun facesOf(graph: app.siansa.AppGraph, names: List<String>): Map<String, Artist> =
    names.mapNotNull { name -> graph.library.artistByName(name)?.let { name to it } }.toMap()

/** The room kept at the foot of the page for the bar that shows while a preview plays. */
private val PREVIEW_BAR = 64.dp

/** A line said where a part has nothing to show. */
@Composable
private fun Quiet(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Space.Page, vertical = Space.Large))
}

/** Discover's parts as chips in a row: the one in view filled. */
@Composable
internal fun DiscoverTabs(tabs: List<Discover.Tab>, tab: Discover.Tab, onPick: (Discover.Tab) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space.Page).padding(bottom = Space.Page).testTag("discoverTabs"),
        horizontalArrangement = Arrangement.spacedBy(Space.Small),
    ) {
        tabs.forEach { t ->
            val on = t == tab
            Box(
                Modifier
                    .height(TAP)
                    .clip(CircleShape)
                    .background(if (on) Accent else MaterialTheme.colorScheme.surfaceContainerHigh)
                    .selectable(on, role = Role.Tab) { onPick(t) }
                    .padding(horizontal = Space.Page)
                    .testTag("discoverTab-${t.name}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(t.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = if (on) OnAccent else MaterialTheme.colorScheme.onSurface, maxLines = 1)
            }
        }
    }
}

/**
 * A Preview button (issue #1603): thirty seconds from Deezer, found by [find] when tapped; Stop while it plays.
 * [wide] in an artist's dialog, where it's the main thing to do.
 */
@Composable
private fun PreviewButton(id: String, label: String, wide: Boolean = false, find: suspend () -> DeezerPreview?) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val playing by graph.previews.playing.collectAsStateWithLifecycle()
    val mine = playing?.id == id
    PreviewPill(if (mine) (if (playing?.loading == true) "Loading the preview" else "Stop the preview") else if (wide) "Play a 30-second preview" else "Preview $label", mine, wide) {
        if (mine) {
            graph.previews.stop()
            return@PreviewPill
        }
        graph.previews.loading(id, label)
        scope.launch {
            val found = runCatching { find() }.onFailure { AppLog.w("Preview", "No preview of $label: ${it.message}") }.getOrNull()
            if (graph.previews.playing.value?.id != id) return@launch  // another was tapped meanwhile
            if (found == null) {
                graph.previews.stop()
                android.widget.Toast.makeText(context, "No preview of $label", android.widget.Toast.LENGTH_SHORT).show()
            } else {
                graph.previews.play(id, listOf(found.title, label).filter { it.isNotBlank() }.distinct().joinToString(" · "), found.url)
            }
        }
    }
}

/**
 * The Preview button's look. In a row, a round button a finger wide with a play sign (Stop while it's the one playing,
 * outlined in the accent): words beside it squeezed an album's name at a larger font. [wide] in an artist's dialog,
 * with its words.
 */
@Composable
internal fun PreviewPill(text: String, on: Boolean, wide: Boolean = false, onClick: () -> Unit) {
    val colour = if (wide && !on) OnAccent else if (on) Accent else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier
            .then(if (wide) Modifier.fillMaxWidth().height(TAP) else Modifier.size(TAP))
            .clip(CircleShape)
            .background(if (wide && !on) Accent else Color.Transparent)
            .border(1.dp, if (on || wide) Accent else MaterialTheme.colorScheme.outline, CircleShape)
            .clickable(onClickLabel = text, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = text }
            .testTag("previewButton"),
        horizontalArrangement = Arrangement.spacedBy(Space.Tight, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (on) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null, tint = colour, modifier = Modifier.size(if (wide) 18.dp else 24.dp))
        if (wide) Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = colour, maxLines = 1)
    }
}

/** What's previewing, at the foot of the page while it plays, with Stop. */
@Composable
private fun PreviewBar(modifier: Modifier) {
    val graph = LocalGraph.current
    val playing by graph.previews.playing.collectAsStateWithLifecycle()
    val now = playing ?: return
    PreviewBarLook(now.label, modifier) { graph.previews.stop() }
}

@Composable
internal fun PreviewBarLook(label: String, modifier: Modifier = Modifier, onStop: () -> Unit) {
    Row(
        modifier
            .padding(horizontal = Space.Page)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Space.Page))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .border(1.dp, Accent, RoundedCornerShape(Space.Page))
            .padding(start = Space.Page, end = Space.Small, top = Space.Small, bottom = Space.Small)
            .testTag("previewBar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.Medium),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Preview from Deezer · 30 seconds · your music is paused", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Button(onClick = onStop) { Text("Stop") }
    }
}

/** New releases (issue #1603): what the artists you play most put out lately that the library lacks. */
@Composable
private fun ReleasesPart(releases: List<NewRelease>, someOff: Boolean, previews: Boolean) {
    val graph = LocalGraph.current
    val uri = LocalUriHandler.current
    run {
        if (releases.isEmpty()) {
            Quiet("Nothing new in the last three months from the artists you play most" + if (someOff) " on the servers that are on." else ".")
            return@run
        }
        val today = remember { LocalDate.now() }
        // Albums, EPs or singles alone (issue #1605: "allow filtering new releases by single or album").
        var kind by rememberSaveable { mutableStateOf(DiscoverAlbums.Kind.ALL) }
        val filters = remember(releases) { DiscoverAlbums.filters(releases.map { it.kind }) }
        val shown = if (kind in filters) kind else DiscoverAlbums.Kind.ALL
        Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
            Text("New from artists you play, not in your library yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Space.Page))
            if (filters.isNotEmpty()) KindChips(filters, shown) { kind = it }
            releases.filter { DiscoverAlbums.shows(shown, it.kind) }.forEach { r ->
                AlbumRow(
                    r.cover, r.title, listOf(r.artist, DiscoverAlbums.kindWord(r.kind), DiscoverAlbums.ago(r.released, today)).filter { it.isNotBlank() }.joinToString(" · "),
                    onOpen = r.link?.let { link -> { runCatching { uri.openUri(link) }.onFailure { AppLog.w("Discover", "Couldn't open Deezer: ${it.message}") } } },
                    preview = if (previews) ({ PreviewButton("album:${r.id}", "${r.title} · ${r.artist}") { graph.discover.preview(album = r.id) } }) else null,
                )
            }
        }
    }
}

/**
 * Concerts (issue #1607): what's on near the town typed in settings by the artists you play and the ones suggested to
 * you, from Ticketmaster. Without a town or a key it says what's needed and asks nothing.
 */
@Composable
private fun ConcertsPart(off: Set<Int>, yours: List<String>, suggested: List<SuggestedArtist>, onSettings: () -> Unit) {
    val graph = LocalGraph.current
    val uri = LocalUriHandler.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    // Without Siansa Beats or a key here nothing can look: it says what's needed and asks nothing.
    if (!settings.beatsReady && !ConcertRules.ready(settings.concertKey, settings.concertTown)) {
        ConcertsSetUp(beats = false, onSettings)
        return
    }
    val data by loadState(listOf(SuggestionSeeds.format(off), settings.concertTown, settings.concertKey, settings.concertKm, settings.discoverArtists, settings.beatsReady, yours)) { graph.concerts.near(off, yours, suggested) }
    LoadBox(data) { found ->
        if (found.setUp) {
            ConcertsSetUp(beats = settings.beatsReady, onSettings)
            return@LoadBox
        }
        val today = remember { LocalDate.now() }
        ConcertsList(found, ConcertRules.km(settings.concertKm), today) { c ->
            c.link?.let { link -> runCatching { uri.openUri(link) }.onFailure { AppLog.w("Discover", "Couldn't open the concert's page: ${it.message}") } }
        }
    }
}

/** The concerts found, the soonest first, under a line saying where they were looked for; or what went wrong. */
@Composable
internal fun ConcertsList(found: ConcertsFound, km: Int, today: LocalDate, opened: List<String> = emptyList(), onOpen: (Concert) -> Unit) {
    if (found.problem != null) {
        Quiet(found.problem)
        return
    }
    Column(Modifier.testTag("discoverConcerts"), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
        Text(
            when {
                // Siansa Beats looks a few of your artists up each night (0.93): near the town set there.
                found.beats && found.concerts.isEmpty() && found.area.isNotBlank() -> "No concerts in ${found.place} or across ${found.area} by artists you play or ones like them yet. Siansa Beats looks a few of them up each night."
                found.beats && found.concerts.isEmpty() -> "No concerts near ${found.place} by the artists you play yet. Siansa Beats looks a few of them up each night."
                found.beats && found.area.isNotBlank() -> "In ${found.place} first, then across ${found.area}, by artists you play and ones like them. Found by Siansa Beats in Google's listings."
                found.beats -> "Near ${found.place}, by artists you play and ones like them. Found by Siansa Beats in Google's listings."
                found.concerts.isEmpty() -> "No concerts within $km km of ${found.place} by the artists you play. Looked for again tomorrow."
                else -> "Within $km km of ${found.place}, by artists you play and ones like them. From Ticketmaster."
            },
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Space.Page),
        )
        // One card per artist, opened to their evenings (the owner, 9 Dec): those in your town first and marked.
        var open by rememberSaveable { mutableStateOf(opened) }
        ConcertRules.groups(found.concerts, marksHome = found.beats).forEach { g ->
            key(g.artist) {
                ConcertGroupCard(g, found.place, g.artist in open, today, onToggle = { open = if (g.artist in open) open - g.artist else open + g.artist }, onOpen = onOpen)
            }
        }
    }
}

/**
 * An artist's concerts (the owner, 9 Dec): their picture, how many and the next one, and a mark when one is in your
 * town ([place]); a tap opens it to every evening, each opening its tickets.
 */
@Composable
internal fun ConcertGroupCard(group: ConcertGroup, place: String, open: Boolean, today: LocalDate, onToggle: () -> Unit, onOpen: (Concert) -> Unit) {
    Column(
        Modifier
            .padding(horizontal = Space.Page)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Space.Medium))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .testTag("discoverConcertGroup"),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = TAP)
                .clickable(onClickLabel = if (open) "Close ${group.artist}'s concerts" else "Show ${group.artist}'s concerts", onClick = onToggle)
                .padding(Space.Medium),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.Medium),
        ) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                // Its first letter until (or without) a picture.
                Text(group.artist.take(1).uppercase(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (group.photo != null) AsyncImage(model = group.photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                if (group.home && place.isNotBlank()) HomeMark("In ${place.substringBefore(",")}")
                Text(group.artist, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(ConcertRules.groupLine(group), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(ConcertRules.why(group.next), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (open) Column(Modifier.padding(bottom = Space.Small), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            group.concerts.forEach { c -> ConcertRow(c, today, inGroup = true, home = group.home && c.near) { onOpen(c) } }
        }
    }
}

/** The mark on a concert in your town: the accent, small. */
@Composable
private fun HomeMark(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = OnAccent, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Accent).padding(horizontal = Space.Small, vertical = 2.dp).testTag("concertHome"),  // spacing: exact (a tag's inner)
    )
}

/** A concert: its day as a tile, who plays, when and where, and why it's shown. A tap opens its page (its tickets). */
@Composable
internal fun ConcertRow(concert: Concert, today: LocalDate, inGroup: Boolean = false, home: Boolean = false, onOpen: () -> Unit) {
    val (month, day) = ConcertRules.tile(concert.date)
    Row(
        Modifier
            .padding(horizontal = if (inGroup) Space.Small else Space.Page)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Space.Medium))
            .background(if (inGroup) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer)
            .then(if (concert.link != null) Modifier.clickable(onClickLabel = "Open ${concert.artist}'s tickets", onClick = onOpen) else Modifier)
            .padding(Space.Medium)
            .testTag("discoverConcert"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.Medium),
    ) {
        Column(
            Modifier.size(56.dp).clip(RoundedCornerShape(Space.Small)).background(MaterialTheme.colorScheme.surfaceContainerHighest).clearAndSetSemantics { },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(month, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Accent, maxLines = 1)
            Text(day, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            if (home) HomeMark("Your town")
            // In an artist's group the artist is said once, above.
            if (!inGroup) Text(concert.artist, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (concert.name.isNotBlank()) Text(concert.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                // The day is said in full for a screen reader, as the tile is only looked at.
                ConcertRules.line(concert, today), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { contentDescription = "$day $month · " + ConcertRules.line(concert, today) },
            )
            if (!inGroup) Text(ConcertRules.why(concert), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (concert.link != null) Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Concerts switched on with nothing to look yet: what's needed, and the way to it. With Siansa Beats ([beats]) its
 * town and key are set on its page; else a Ticketmaster key here.
 */
@Composable
internal fun ConcertsSetUp(beats: Boolean = false, onSettings: () -> Unit) {
    Column(
        Modifier.padding(horizontal = Space.Page).fillMaxWidth().clip(RoundedCornerShape(Space.Page)).background(MaterialTheme.colorScheme.surfaceContainer).padding(Space.Section).testTag("concertsSetUp"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.Medium),
    ) {
        Text("Set up concerts", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            if (beats) "Set your town and a free SerpApi key on Siansa Beats' page, under Listening › Settings › Concerts. Or a Ticketmaster key here."
            else "Concerts need your town and a free Ticketmaster key.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Button(onClick = onSettings) { Text("Open settings") }
    }
}

/**
 * Missing albums (issue #1603): your artists, the most played first, how many of their albums the library has, and the
 * ones it lacks, as Siansa Beats found them last night (issue #1610).
 */
@Composable
private fun MissingPart(missing: List<DiscoverMissing>, someOff: Boolean, previews: Boolean) {
    val graph = LocalGraph.current
    val uri = LocalUriHandler.current
    val names = remember(missing) { missing.map { it.artist } }
    val faces by produceState(emptyMap<String, Artist>(), names) { value = facesOf(graph, names) }
    val seeds = remember(missing) { missing.map { Discover.Seed(it.artist, 0, it.albums.size) } }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val focus = Discover.focus(seeds, picked)
    val chosen = missing.firstOrNull { it.artist == focus?.name }
    if (focus == null || chosen == null) {
        Quiet(if (someOff) "Nothing from the servers that are on." else "Nothing yet. Siansa Beats looks each night, from the artists you play most.")
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
        SmallCaps("Pick one of your artists")
        SeedRow(seeds, focus, faces) { picked = it.name }
        var kind by rememberSaveable { mutableStateOf(DiscoverAlbums.Kind.ALL) }
        val filters = remember(chosen) { DiscoverAlbums.filters(chosen.albums.map { it.kind }) }
        val shown = if (kind in filters) kind else DiscoverAlbums.Kind.ALL
        MissingAlbumsList(
            focus.name, MissingAlbums(chosen.have, chosen.total, chosen.albums.filter { DiscoverAlbums.shows(shown, it.kind) }),
            chips = if (filters.isNotEmpty()) ({ KindChips(filters, shown) { kind = it } }) else null,
        ) { a ->
            AlbumRow(
                a.cover, a.title, listOf(DiscoverAlbums.kindWord(a.kind), DiscoverAlbums.year(a.released)).filter { it.isNotBlank() }.joinToString(" · "),
                onOpen = a.link?.let { link -> { runCatching { uri.openUri(link) }.onFailure { AppLog.w("Discover", "Couldn't open Deezer: ${it.message}") } } },
                preview = if (previews) ({ PreviewButton("album:${a.id}", "${a.title} · ${focus.name}") { graph.discover.preview(album = a.id) } }) else null,
            )
        }
    }
}

/** All, Albums, EPs, Singles: small outlined chips over a list of releases, the one in use filled. */
@Composable
internal fun KindChips(kinds: List<DiscoverAlbums.Kind>, kind: DiscoverAlbums.Kind, onPick: (DiscoverAlbums.Kind) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space.Page).testTag("discoverKinds"),
        horizontalArrangement = Arrangement.spacedBy(Space.Small),
    ) {
        kinds.forEach { k ->
            val on = k == kind
            Box(
                Modifier
                    .height(TAP)
                    .clip(CircleShape)
                    .background(if (on) MaterialTheme.colorScheme.onSurface else Color.Transparent)
                    .border(1.dp, if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .selectable(on, role = Role.Tab) { onPick(k) }
                    .padding(horizontal = Space.Page)
                    .testTag("discoverKind-${k.name}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(k.label, style = MaterialTheme.typography.labelLarge, color = if (on) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface, maxLines = 1)
            }
        }
    }
}

/** How many of your artists Missing albums offers. */

/** "Northlane · You have 5 of 6 albums", a bar of how many, and a row for each one the library lacks. */
@Composable
internal fun MissingAlbumsList(artist: String, missing: MissingAlbums, chips: (@Composable () -> Unit)? = null, row: @Composable (DeezerAlbum) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
        Text("$artist · ${Discover.haveText(missing.have, missing.total)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = Space.Page))
        if (missing.total > 0) {
            Box(Modifier.padding(horizontal = Space.Page).fillMaxWidth().height(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest).testTag("missingBar")) {
                Box(Modifier.fillMaxWidth(missing.have.toFloat() / missing.total).height(6.dp).clip(CircleShape).background(Accent))
            }
        }
        chips?.invoke()
        missing.albums.forEach { row(it) }
    }
}

/** An album you don't have: its cover, its name and a line about it, and Preview. A tap opens its page on Deezer. */
@Composable
internal fun AlbumRow(cover: String?, title: String, line: String, onOpen: (() -> Unit)?, preview: (@Composable () -> Unit)?) {
    Row(
        Modifier
            .padding(horizontal = Space.Page)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Space.Medium))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .then(if (onOpen != null) Modifier.clickable(onClickLabel = "Open $title on Deezer", onClick = onOpen) else Modifier)
            .padding(Space.Medium)
            .testTag("discoverAlbum"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.Medium),
    ) {
        AsyncImage(model = cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(56.dp).clip(RoundedCornerShape(Space.Small)).background(MaterialTheme.colorScheme.surfaceVariant))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        preview?.invoke()
    }
}

private const val VIEW_MAP = "map"
private const val VIEW_LIST = "list"

/**
 * Discover's artists: the row of your artists to pick from, Map or List, and the artists like the one picked
 * ([focus]), as the map ([map]) or as cards with why.
 */
@Composable
internal fun DiscoverArtists(
    seeds: List<Discover.Seed>,
    focus: Discover.Seed,
    artists: Map<String, Artist>,
    around: List<SuggestedArtist>,
    plays: Map<String, Int>,
    map: Boolean,
    onView: (Boolean) -> Unit,
    onPick: (Discover.Seed) -> Unit,
    preview: (@Composable (SuggestedArtist) -> Unit)? = null,
    onOpen: (SuggestedArtist) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
        SmallCaps("Because you play")
        SeedRow(seeds, focus, artists, onPick)
        PickBar(map, listOf(true, false), { if (it) "Map" else "List" }, { if (it) "discoverView-map" else "discoverView-list" }, Modifier.padding(horizontal = Space.Page), onView)
        if (map) {
            FocusMap(focus, artists[focus.name], around.take(Discover.MAP_MOST), onOpen)
            if (around.size > Discover.MAP_MOST) {
                Text(
                    "${around.size - Discover.MAP_MOST} more in the list.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Space.Page),
                )
            }
        } else {
            Text(
                listOfNotNull(focus.name, Discover.playsText(plays[focus.name] ?: focus.plays)).joinToString(" · "),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = Space.Page),
            )
            Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                around.forEach { s -> ReasonCard(s, Discover.reasons(s), preview?.let { p -> { p(s) } }) { onOpen(s) } }
            }
        }
    }
}

/** A small heading in capitals over a part of the page. */
@Composable
private fun SmallCaps(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = Space.Page),
    )
}

/** Discover without Siansa Beats (issue #1610): it's worked out there, so it says how to set it up. */
@Composable
internal fun DiscoverNeedsBeats(onServices: () -> Unit) {
    Column(
        Modifier.padding(Space.Page).fillMaxWidth().clip(RoundedCornerShape(Space.Page)).background(MaterialTheme.colorScheme.surfaceContainer).padding(Space.Section).testTag("discoverNeedsBeats"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.Medium),
    ) {
        Text("Discover needs Siansa Beats", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(
            "Siansa Beats finds music you don't have yet each night, from what you play, so your phone doesn't have to.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        Button(onClick = onServices) { Text("Set up Siansa Beats") }
    }
}

/** Discover, or its artists, switched off in Settings: said here, with the way back on. */
@Composable
private fun DiscoverOff(onSettings: () -> Unit) {
    Column(
        Modifier.padding(Space.Page).fillMaxWidth().clip(RoundedCornerShape(Space.Page)).background(MaterialTheme.colorScheme.surfaceContainer).padding(Space.Section).testTag("discoverOff"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.Medium),
    ) {
        Text("Discover is off", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("Turn on the parts you want.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Button(onClick = onSettings) { Text("Open settings") }
    }
}

/** The height of anything tapped on this page: a finger's. */
private val TAP = 48.dp

/** One chip for each user whose music shows: a filled dot and brighter while Discover goes on their music. */
@Composable
internal fun ServerChips(servers: List<Discover.Server>, onToggle: (Discover.Server) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space.Page).padding(bottom = Space.Page).testTag("discoverServers"),
        horizontalArrangement = Arrangement.spacedBy(Space.Small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Servers", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        servers.forEach { server ->
            val colour = if (server.on) Accent else MaterialTheme.colorScheme.outline
            Row(
                Modifier
                    .height(TAP)
                    .clip(CircleShape)
                    .background(if (server.on) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
                    .border(1.dp, if (server.on) Accent else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .toggleable(server.on, role = Role.Switch) { onToggle(server) }
                    .padding(horizontal = Space.Page)
                    .testTag("discoverServer-${server.id}"),
                horizontalArrangement = Arrangement.spacedBy(Space.Small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(if (server.on) colour else Color.Transparent).border(2.dp, colour, CircleShape))
                Text(
                    server.name,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (server.on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Your artists that lead somewhere, in a row to pick the one in the middle from. */
@Composable
private fun SeedRow(seeds: List<Discover.Seed>, focus: Discover.Seed, artists: Map<String, Artist>, onPick: (Discover.Seed) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space.Page).testTag("discoverSeeds"),
        horizontalArrangement = Arrangement.spacedBy(Space.Small),
    ) {
        seeds.forEach { seed ->
            val on = seed.name == focus.name
            Column(
                Modifier.width(76.dp).clip(RoundedCornerShape(Space.Medium)).toggleable(on, role = Role.Tab) { onPick(seed) }.padding(vertical = Space.Tight).testTag("discoverSeed"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Space.Tight),
            ) {
                Face(seed.name, artists[seed.name], Modifier.size(56.dp).border(if (on) 3.dp else 1.dp, if (on) Accent else MaterialTheme.colorScheme.outlineVariant, CircleShape))
                Text(
                    seed.name,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** One of your artists as a round picture: their photo from the library, else their first letter on their colours. */
@Composable
private fun Face(name: String, artist: Artist?, modifier: Modifier) {
    if (artist != null) {
        ArtistCircle(artist, modifier.clip(CircleShape))
    } else {
        Box(modifier.clip(CircleShape).background(Brush.linearGradient(listOf(tileColors(name).first, tileColors(name).second))), contentAlignment = Alignment.Center) {
            Text(name.take(1).uppercase(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}

/** Sizes on the map, in dp: the artist in the middle, and a suggestion's photo and its box with the name under it. */
private const val MIDDLE_DP = 88f
private const val PHOTO_DP = 60f
/** A suggestion's box at its widest; narrower on a narrow map, so six never touch ([NODE_SHARE] of the map). */
private const val NODE_W = 92f
private const val NODE_SHARE = 0.28f

/**
 * The map: [focus], one of your artists, in the middle; the artists like it around it, each a photo with its name, a
 * finger wide. A thicker, brighter line for one that's like more of your artists.
 */
@Composable
private fun FocusMap(focus: Discover.Seed, artist: Artist?, around: List<SuggestedArtist>, onOpen: (SuggestedArtist) -> Unit) {
    val line = MaterialTheme.colorScheme.secondary
    Column(
        Modifier.padding(horizontal = Space.Page).fillMaxWidth().clip(RoundedCornerShape(Space.Page)).background(MaterialTheme.colorScheme.surfaceContainer).padding(bottom = Space.Page).testTag("discoverMap"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f)) {
            val w = maxWidth.value
            val places = remember(around.size) { Discover.ring(around.size) }
            val nodeW = minOf(NODE_W, w * NODE_SHARE)
            Canvas(Modifier.fillMaxSize()) {
                val centre = Offset(size.width / 2, size.height / 2)
                around.forEachIndexed { i, s ->
                    val strength = Discover.strength(s)
                    drawLine(
                        line.copy(alpha = 0.35f + 0.55f * strength),
                        centre,
                        Offset(places[i].first * size.width, places[i].second * size.height),
                        strokeWidth = (2f + 5f * strength) * density,
                        cap = StrokeCap.Round,
                    )
                }
            }
            Face(focus.name, artist, Modifier.size(MIDDLE_DP.dp).offset(x = (w / 2 - MIDDLE_DP / 2).dp, y = (w / 2 - MIDDLE_DP / 2).dp).border(4.dp, Accent, CircleShape))
            around.forEachIndexed { i, s ->
                Column(
                    Modifier
                        .width(nodeW.dp)
                        .offset(x = (places[i].first * w - nodeW / 2).dp, y = (places[i].second * w - PHOTO_DP / 2).dp)
                        .clip(RoundedCornerShape(Space.Medium))
                        .clickable(onClickLabel = "About ${s.name}") { onOpen(s) }
                        .testTag("discoverNode"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Space.Tight),
                ) {
                    AsyncImage(
                        model = s.photo,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(PHOTO_DP.dp).clip(CircleShape).border(2.dp, line, CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                    // On the card's own colour, so the line to the artist above the middle doesn't run through its name.
                    Text(
                        s.name,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.clip(RoundedCornerShape(Space.Tight)).background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = Space.Tight),
                    )
                }
            }
        }
        Spacer(Modifier.height(Space.Medium))
        Text(
            listOfNotNull(focus.name, Discover.playsText(focus.plays)).joinToString(" · "),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = Space.Page),
        )
        Spacer(Modifier.height(Space.Tight))
        Text(
            "A thicker line is like more of the artists you play. Tap an artist.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = Space.Page),
        )
    }
}

/** One suggested artist and why, as a card on the page's edges. */
@Composable
private fun ReasonCard(artist: SuggestedArtist, reasons: List<String>, preview: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    Row(
        Modifier
            .padding(horizontal = Space.Page)
            .fillMaxWidth()
            .heightIn(min = TAP)
            .clip(RoundedCornerShape(Space.Medium))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(Space.Medium)
            .testTag("discoverCard"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.Medium),
    ) {
        AsyncImage(
            model = artist.photo,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            Text(artist.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            reasons.forEach { r ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                    Box(Modifier.size(5.dp).clip(CircleShape).background(Accent))
                    Text(r, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        preview?.invoke()
    }
}
