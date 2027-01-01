package app.siansa.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.ScrollState
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.ArrowCircleDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * The A to Z bar over the right edge of Your Library. Positions are in `shown`; the list's first item is
 * the sort bar, so list positions are one more.
 */
@Composable
internal fun BoxScope.LibraryAlphabetBar(
    starts: Map<Char, Int>,
    letterAt: List<Pair<Int, Char>>,
    firstVisible: () -> Int,
    scrollTo: (Int) -> Unit,
) {
    val current by remember(letterAt) {
        derivedStateOf {
            val top = firstVisible() - 1
            letterAt.lastOrNull { it.first <= top }?.second
        }
    }
    val header = LocalHeaderTuck.current
    AlphabetBar(
        present = starts.keys,
        current = current,
        // The first letter goes right to the top, so the sort row and pinned items stay in view.
        onPick = { letter -> AlphabetIndex.target(letter, starts)?.let { at -> if (at == starts.values.min()) { header?.show(); scrollTo(0) } else scrollTo(at + 1) } },
        modifier = Modifier.align(Alignment.TopEnd).padding(top = 56.dp, bottom = bottomBarPadding(Space.Small)),  // spacing: exact (below the top bar)
    )
}

/**
 * The quick-scroll handle over the right edge of Your Library, for orders other than by name (issue #374). It moves
 * the list by distance, as the other long lists' bar does ([EdgeScroll]): smoothly, not a row at a time, and the
 * thumb under the finger shows where the list is. The very top is the list's top, sort row and pinned items included.
 */
@Composable
internal fun BoxScope.LibraryFastScroll(
    shown: List<LibraryEntry>,
    labelOf: (LibraryEntry) -> String,
    edge: EdgeScroll,
) {
    val header = LocalHeaderTuck.current
    SideEffect { edge.header = header }
    val fraction by remember(edge) { derivedStateOf { edge.fraction() } }
    // Only the newest place the finger asks for is scrolled to, one after another; a touch on the same place as the
    // last one still counts.
    val wanted = remember { kotlinx.coroutines.channels.Channel<Float>(kotlinx.coroutines.channels.Channel.CONFLATED) }
    androidx.compose.runtime.LaunchedEffect(edge) { for (f in wanted) edge.scrollToFraction(f) }
    FastScrollBar(
        fraction = fraction,
        labelAt = { f -> shown.getOrNull(FastScroll.indexAt(f, shown.size))?.let(labelOf) },
        onScroll = { f -> wanted.trySend(f) },
        modifier = Modifier.align(Alignment.TopEnd).padding(top = 56.dp, bottom = bottomBarPadding(Space.Small)),  // spacing: exact (below the top bar)
    )
}

@Composable
internal fun LibraryHeader(
    settings: app.siansa.data.AppSettings,
    searching: Boolean,
    onAvatar: () -> Unit,
    onSearch: () -> Unit,
    onSync: () -> Unit,
    onSoundSearch: () -> Unit,
    onDownloads: () -> Unit,
    onNewPlaylist: () -> Unit,
    onImportPlaylists: () -> Unit,
    onAddStation: () -> Unit,
    onAddPodcast: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().statusBarsPadding().padding(start = Space.Page, end = Space.Tight, top = Space.Medium, bottom = Space.Small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // This login's picture (changed in Settings); a tap opens Settings.
        ProfilePicture(settings, 36.dp, Modifier.clip(CircleShape).clickable(onClickLabel = "Open Settings", onClick = onAvatar))  // spacing: exact
        Spacer(Modifier.width(Space.Medium))
        Text(
            "Your Library",
            style = TextStyles.Headline,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onDownloads) { Icon(Icons.Outlined.ArrowCircleDown, "Downloads") }
        IconButton(onClick = onSearch) { Icon(if (searching) Icons.Rounded.Close else Icons.Rounded.Search, "Search in Your Library") }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.Add, "More") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("New playlist") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                    onClick = { menu = false; onNewPlaylist() },
                )
                DropdownMenuItem(
                    text = { Text("Import from your server") },
                    leadingIcon = { Icon(Icons.Rounded.CloudDownload, null) },
                    onClick = { menu = false; onImportPlaylists() },
                )
                DropdownMenuItem(
                    text = { Text("Add station") },
                    leadingIcon = { Icon(Icons.Rounded.Radio, null) },
                    onClick = { menu = false; onAddStation() },
                )
                DropdownMenuItem(
                    text = { Text("Add podcast") },
                    leadingIcon = { Icon(Icons.Rounded.Podcasts, null) },
                    onClick = { menu = false; onAddPodcast() },
                )
                DropdownMenuItem(
                    text = { Text("Mix from a sound description") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    onClick = { menu = false; onSoundSearch() },
                )
                DropdownMenuItem(
                    text = { Text("Sync library") },
                    leadingIcon = { Icon(Icons.Rounded.Sync, null) },
                    onClick = { menu = false; onSync() },
                )
            }
        }
    }
}

/**
 * The chip row: all chips (in the order last opened), or ✕ + the chosen chip + its own sub-chips, and under
 * Music's Albums or Artists their tags. While chips are hidden off the right edge, the row fades there with a ›
 * that scrolls on (issue #497).
 */
@Composable
internal fun FilterRow(
    chips: List<LibraryKind>,
    selected: LibraryKind?,
    sub: String?,
    subFilters: List<String>,
    tag: String?,
    tags: List<String>,
    onKind: (LibraryKind?) -> Unit,
    onSub: (String) -> Unit,
    onTag: (String) -> Unit,
) {
    // Back to the start when the filter changes, so the clear (×) chip at the left is in view (a chip far to the
    // right, like Your listening, otherwise left the row scrolled with × out of sight).
    val scroll = rememberScrollState()
    LaunchedEffect(selected) { scroll.scrollTo(0) }
    // Chips at full size (owner's decision on #521, replacing the shrinking from #501): a row with more than fits
    // blends its last chip out under the fade, with the › button in its own space after it.
    Box(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().fadesOutAtEnd(scroll.canScrollForward).horizontalScroll(scroll).padding(horizontal = Space.Page, vertical = Space.Small).testTag("libraryChips"),
            horizontalArrangement = Arrangement.spacedBy(Space.Small),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected == null) {
                chips.forEach { k -> LibraryPill(k.label, active = false) { onKind(k) } }
            } else {
                Surface(
                    onClick = { onKind(null) },
                    shape = CircleShape,
                    color = glassPillFill(MaterialTheme.colorScheme.onSurface),
                    border = glassPillEdge(MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier.size(36.dp),
                ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, "Clear filter", Modifier.size(IconSize.Normal)) } }
                LibraryPill(selected.label, active = true) { onKind(null) }
                subFilters.forEach { s -> LibraryPill(s, active = sub == s) { onSub(s) } }
                tags.forEach { t -> LibraryPill(t, active = tag == t, outlined = true) { onTag(t) } }
            }
        }
        MoreChipsHint(scroll)
    }
}

/**
 * Where a row of chips with more hidden off its right edge fades out (issue #497). It paints nothing: the row fades
 * itself ([fadesOutAtEnd]), so no block of the page's colour sits on what is behind. Gone once the row is at its end.
 * Goes in the Box around the row.
 */
@Composable
internal fun BoxScope.MoreChipsHint(scroll: ScrollState) {
    if (!scroll.canScrollForward) return
    Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) {
        Box(Modifier.fillMaxHeight().width(ROW_END_FADE).testTag("chipsMoreFade"))
    }
}

/** Songs played at once from Your Library's Songs: the tapped one and those after it. */
internal const val SONG_QUEUE = 200

/**
 * Your Library's filters and an album's tags: the pill ([SiansaPill]). A filter says whether it's chosen; a tag only
 * opens a page, and has the edge alone, a step below the filters.
 */
@Composable
internal fun LibraryPill(text: String, active: Boolean, outlined: Boolean = false, onClick: () -> Unit) {
    SiansaPill(
        text, onClick, Modifier.testTag("libraryPill"),
        outlined = outlined, chosenFill = Selected, onChosenFill = OnSelected, selected = if (outlined && !active) null else active,
    )
}

@Composable
internal fun SortBar(sort: LibrarySort, grid: Boolean, onSort: (LibrarySort) -> Unit, onGrid: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = Space.Small, end = Space.Tight, top = Space.Tight, bottom = Space.Tight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            SortPicker(sort.label, LibrarySort.entries.map { it to it.label }, sort, onPick = onSort)
        }
        IconButton(onClick = onGrid) {
            Icon(if (grid) Icons.Rounded.ViewList else Icons.Rounded.GridView, if (grid) "Show as list" else "Show as grid")
        }
    }
}

@Composable
private fun EntryCover(e: LibraryEntry, modifier: Modifier, big: Boolean) {
    // A tile has a piece's corner from the look, and its own colours under the glass edge.
    val shape = if (e.round) CircleShape else glassPieceShape
    val g = e.gradient
    val mix = e.mix
    if (mix != null && e.coverArt != null) {
        // The name is beside it or under it, so never on it.
        MixPicture(mix.id, e.title, mix.covers, mix.shown, modifier.clip(shape), shape, px = 300, named = false)
    } else if (g != null) {
        Box(modifier.clip(shape).background(Brush.linearGradient(listOf(g.first, g.second))).glassEdge(shape), contentAlignment = Alignment.Center) {
            when {
                e.heart -> Icon(Icons.Rounded.Favorite, null, tint = Color.White, modifier = Modifier.size(if (big) 44.dp else IconSize.Normal))  // icon: exact
                e.coverArt != null -> Cover(e.coverArt, if (big) 300 else 150, Modifier.fillMaxSize(0.62f), glassPieceShape)
                e.badge != null -> Text(
                    e.badge,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    style = if (big) TextStyles.Heading else TextStyles.Small,
                    maxLines = 3,
                    modifier = Modifier.padding(Space.Small),
                )
                e.kind == LibraryKind.LISTENING -> Icon(Icons.AutoMirrored.Rounded.ShowChart, null, tint = Color.White)
                e.icon != null -> Icon(e.icon, null, tint = Color.White, modifier = Modifier.size(if (big) 44.dp else IconSize.Normal))  // icon: exact
            }
        }
    } else {
        Cover(e.coverArt, if (big) 300 else 150, modifier, shape)
    }
}

@Composable
private fun Subtitle(e: LibraryEntry, pinned: Boolean, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (pinned) {
            Icon(Icons.Rounded.PushPin, "Pinned", tint = Accent, modifier = Modifier.size(IconSize.Small))
            Spacer(Modifier.width(Space.Tight))
        }
        Text(
            e.subtitle,
            style = TextStyles.Detail,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RowEntry(
    e: LibraryEntry,
    pinned: Boolean,
    held: Boolean,
    onClick: () -> Unit,
    onHold: () -> Unit,
    onTogglePin: () -> Unit,
    menu: (@Composable () -> Unit)? = null,
) = LongerHold {
    Row(
        Modifier
            .fillMaxWidth()
            .testTag("libraryRow")
            .background(if (held) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
            .holdToReveal(e, onClick, onHold)
            // A ⋮ button brings its own room at the end.
            .padding(start = Space.Page, end = if (menu != null && !held) Space.Tight else Space.Page, top = Space.Small, bottom = Space.Small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EntryCover(e, Modifier.size(64.dp).testTag("libraryRowCover"), big = false)
        Spacer(Modifier.width(Space.Medium))
        // Takes what's left, so a long title shortens to make room for the pin button.
        Column(Modifier.weight(1f)) {
            Text(e.title, style = TextStyles.Heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(Space.Tight))
            Subtitle(e, pinned)
        }
        if (held) {
            Spacer(Modifier.width(Space.Small))
            PinButton(pinned, onTogglePin)
        } else if (menu != null) {
            menu()
        }
    }
}

/**
 * The ⋮ menu of a station or a podcast feed added on this phone (issue #353): Edit for stations (a server station's
 * picture only), Remove for what was added here. Null for every other entry.
 */
@Composable
internal fun stationMenu(e: LibraryEntry, onEdit: (app.siansa.data.Station) -> Unit, onRemoved: (String) -> Unit): (@Composable () -> Unit)? {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val station = e.station
    val feed = e.feed
    if (station != null) {
        val menu: @Composable () -> Unit = {
            StationMenu(
                onEdit = { onEdit(station) },
                onRemove = if (station.fromServer) null else {
                    { scope.launch { graph.stations.removeStation(station.id); onRemoved(station.name) } }
                },
            )
        }
        return menu
    }
    if (feed != null) {
        val menu: @Composable () -> Unit = {
            StationMenu(onEdit = null, onRemove = { scope.launch { graph.stations.removePodcast(feed.id); onRemoved(feed.title) } })
        }
        return menu
    }
    return null
}

/** A station's row in Your Library with its ⋮ menu, for the spacing and screenshot tests (issue #353). */
@Composable
internal fun LibraryStationRowForTest(title: String, subtitle: String, seed: String, podcast: Boolean = false) {
    val e = LibraryEntry(
        key = seed, kind = if (podcast) LibraryKind.PODCASTS else LibraryKind.STATIONS, title = title, subtitle = subtitle, route = "",
        gradient = tileColors(seed), icon = if (podcast) Icons.Rounded.Podcasts else Icons.Rounded.Radio,
    )
    RowEntry(e, pinned = false, held = false, onClick = {}, onHold = {}, onTogglePin = {}, menu = { StationMenu(onEdit = if (podcast) null else { {} }, onRemove = {}) })
}

/** A playlist's row in Your Library with its ⋮, for the spacing and screenshot tests. */
@Composable
internal fun LibraryPlaylistRowForTest(title: String, subtitle: String) {
    val e = LibraryEntry(key = title, kind = LibraryKind.PLAYLIST, title = title, subtitle = subtitle, route = "", gradient = tileColors(title), playlist = title)
    RowEntry(e, pinned = false, held = false, onClick = {}, onHold = {}, onTogglePin = {}, menu = { PlaylistMoreButton(PlaylistMore(), title) })
}

/** A mix in Your Library, as a row or a tile, for the screenshot tests: [own] the cover Siansa Beats drew, [covers] its albums'. */
@Composable
internal fun LibraryMixForTest(title: String, own: String?, covers: List<String>, grid: Boolean) {
    val face = MixFace(title, covers, shownOnHome(app.siansa.mix.CardRow(), own))
    val e = LibraryEntry(title, LibraryKind.MIX, title, "Mix · More of you · 30 songs", "", coverArt = own ?: covers.first(), gradient = tileColors(title), mix = face)
    if (grid) GridEntry(e, pinned = false, held = false, onClick = {}, onHold = {}, onTogglePin = {})
    else RowEntry(e, pinned = false, held = false, onClick = {}, onHold = {}, onTogglePin = {})
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GridEntry(e: LibraryEntry, pinned: Boolean, held: Boolean, onClick: () -> Unit, onHold: () -> Unit, onTogglePin: () -> Unit) = LongerHold {
    Column(
        Modifier
            .clip(glassPieceShape)
            .background(if (held) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
            .holdToReveal(e, onClick, onHold)
            .padding(Space.Small),
        horizontalAlignment = if (e.round) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Box {
            EntryCover(e, Modifier.fillMaxWidth().aspectRatio(1f), big = true)
            if (held) PinButton(pinned, onTogglePin, Modifier.align(Alignment.TopEnd).padding(Space.Tight))
        }
        Spacer(Modifier.height(Space.Small))
        Text(e.title, style = TextStyles.Detail, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Subtitle(e, pinned)
    }
}

/**
 * Tap opens; press and hold highlights the item and shows a pin button on it, so a slow tap never
 * changes the library by itself. Holding does nothing for a playlist, and for Liked songs and your
 * listening, which are always pinned ([LibraryEntry.canPin]).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.holdToReveal(e: LibraryEntry, onClick: () -> Unit, onHold: () -> Unit): Modifier {
    return holdClickable(
        onClick = onClick,
        onLongClick = if (e.canPin) onHold else null,
    )
}

/** A hold here takes 0.8 s instead of Android's usual 0.4 s, so a slow tap stays a tap. */
@Composable
private fun LongerHold(content: @Composable () -> Unit) {
    val base = LocalViewConfiguration.current
    val slower = remember(base) {
        object : ViewConfiguration by base {
            override val longPressTimeoutMillis = 800L
        }
    }
    CompositionLocalProvider(LocalViewConfiguration provides slower, content = content)
}

@Composable
private fun PinButton(pinned: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = Corner.Round,
        color = if (pinned) MaterialTheme.colorScheme.surface else Accent,
        contentColor = if (pinned) MaterialTheme.colorScheme.onSurface else OnAccent,
        modifier = modifier,
    ) {
        Row(Modifier.padding(horizontal = Space.Medium, vertical = Space.Small), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.PushPin, null, Modifier.size(IconSize.Small))
            Spacer(Modifier.width(Space.Small))
            Text(if (pinned) "Unpin" else "Pin", style = TextStyles.Detail.medium)
        }
    }
}

// ---- Building the library from the phone's data and your listening -----------------------------------
