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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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

/** What the page loaded: today's suggestions, your plays of the artists they're like, and those artists in the library. */
private class DiscoverData(val suggestions: List<SuggestedArtist>, val plays: Map<String, Int>, val artists: Map<String, Artist>)

/**
 * Discover (issue #1600): artists you don't have yet, like the ones you play. Opened from Your Library's Discover chip
 * and Search's card. Dark, with the same header as the Your listening pages.
 */
@Composable
fun DiscoverScreen(nav: NavController) {
    SiansaDarkTheme { DiscoverPage(nav) }
}

@Composable
private fun DiscoverPage(nav: NavController) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val off = remember(settings.discoverServersOff) { SuggestionSeeds.parse(settings.discoverServersOff) }
    val shown = remember { Users.shown(context) }
    val servers = remember(off) { Discover.servers(Users.all(context), shown, Users.active, off) }
    val on = settings.discoverOn && settings.discoverArtists
    // "Not for me" loads the list again, without that artist.
    var hidden by remember { mutableIntStateOf(0) }
    val data by loadState(Triple(settings.discoverServersOff, on, hidden)) {
        if (!on) return@loadState DiscoverData(emptyList(), emptyMap(), emptyMap())
        val suggestions = graph.suggestions.today(off)
        val seeds = suggestions.flatMap { it.because }.distinctBy(::normalizeKey)
        val keys = seeds.associateBy(::normalizeKey)
        val counts = HashMap<String, Int>()
        graph.history.all().filter { !it.skipped }.forEach { ev ->
            keys[normalizeKey(ev.artist)]?.let { name -> counts.merge(name, 1, Int::plus) }
        }
        DiscoverData(suggestions, counts, seeds.mapNotNull { name -> graph.library.artistByName(name)?.let { name to it } }.toMap())
    }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    var view by rememberSaveable { mutableStateOf(VIEW_MAP) }
    var open by remember { mutableStateOf<SuggestedArtist?>(null) }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(Modifier.fillMaxSize().testTag("discoverPage"), contentPadding = PaddingValues(bottom = bottomBarPadding(Space.Large))) {
            item {
                Box {
                    ListeningHeader(nav, "Discover", "Artists you don't have yet, like the ones you play. New each day.")
                    IconButton(onClick = { nav.navigate("settings/discovery") }, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().testTag("discoverSettings")) {
                        Icon(Icons.Rounded.Tune, "Discover settings", tint = Color.White)
                    }
                }
            }
            if (!on) {
                item { DiscoverOff { nav.navigate("settings/discovery") } }
                return@LazyColumn
            }
            if (servers.isNotEmpty()) {
                item {
                    ServerChips(servers) { server ->
                        val next = SuggestionSeeds.toggled(off, server.id, servers.map { it.id })
                        graph.settings.save(settings.copy(discoverServersOff = SuggestionSeeds.format(next)))
                        picked = null
                    }
                }
            }
            item {
                LoadBox(data) { d ->
                    val seeds = remember(d) { Discover.seeds(d.suggestions, d.plays) }
                    val focus = Discover.focus(seeds, picked)
                    if (focus == null) {
                        Text(
                            if (off.isNotEmpty()) "Nothing from the servers that are on. Suggestions are made from the artists you play most on them."
                            else "Nothing yet. Suggestions are made once a day from the artists you play most, after a library sync.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = Space.Page, vertical = Space.Large),
                        )
                        return@LoadBox
                    }
                    val around = remember(d, focus.name) { Discover.around(d.suggestions, focus.name) }
                    DiscoverArtists(seeds, focus, d.artists, around, d.plays, view == VIEW_MAP, onView = { view = if (it) VIEW_MAP else VIEW_LIST }, onPick = { picked = it.name }) { open = it }
                }
            }
        }
    }
    open?.let { artist ->
        SuggestedArtistDialog(artist, onHide = {
            graph.suggestions.hide(artist.name)
            hidden++
            open = null
        }) { open = null }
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
                around.forEach { s -> ReasonCard(s, Discover.reasons(s)) { onOpen(s) } }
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
private fun ReasonCard(artist: SuggestedArtist, reasons: List<String>, onClick: () -> Unit) {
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
            modifier = Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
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
    }
}

/**
 * The way into Discover from Search (issue #1600): a card over the radios, there while Discover is on.
 */
@Composable
internal fun DiscoverCard(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Space.Page))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, Accent.copy(alpha = 0.6f), RoundedCornerShape(Space.Page))
            .clickable(onClickLabel = "Open Discover", onClick = onClick)
            .padding(Space.Page)
            .testTag("discoverCardLink"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.Medium),
    ) {
        Box(Modifier.size(TAP).clip(CircleShape).background(Accent), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Explore, null, tint = OnAccent)
        }
        Column(Modifier.weight(1f)) {
            Text("Discover", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Artists you don't have yet, like the ones you play. New each day.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
