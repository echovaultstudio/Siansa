package app.siansa.ui

import app.siansa.data.cover
import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.log.AppLog
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/*
 * Your Library: filter chips at the top (Playlists, Mixes, Albums, Artists, Your
 * listening), each opening its own sub-filters, a sort menu (Recents first), a list/grid switch, and
 * everything in one list. "Recents" is built from what you actually play: Siansa's own history plus
 * Navidrome's recently played albums, so the things you listen to come to the top.
 */

/**
 * What an entry is, and the chips above the list. Albums, artists and songs sit under one Music chip (issue #497),
 * so the row of chips fits better; [chip] is false for those three.
 */
internal enum class LibraryKind(val label: String, val chip: Boolean = true) {
    FAVOURITES("Favourites"), PLAYLIST("Playlists"), MIX("Mixes"), MUSIC("Music"),
    ALBUM("Albums", chip = false), ARTIST("Artists", chip = false), SONG("Songs", chip = false),
    LISTENING("Your listening"),
    /** Radio stations (issue #353): the music server's and those added on this phone. */
    STATIONS("Stations"),
    /**
     * Audiobookshelf's (issue #521): Books only while a server is set up. Podcasts also holds the podcast feeds added
     * on this phone (issue #353), so it shows whenever there's a podcast.
     */
    BOOKS("Books"), PODCASTS("Podcasts"),
}

/** Music's parts, its sub-chips (issue #497). */
private val MUSIC_PARTS = listOf(LibraryKind.ALBUM, LibraryKind.ARTIST, LibraryKind.SONG)

internal enum class LibrarySort(val label: String) {
    RECENTS("Recents"), ADDED("Recently added"), ALPHABETICAL("Alphabetical"), CREATOR("Creator"), PLAYS("Most played")
}

/** One row (or tile) in the library. */
internal data class LibraryEntry(
    val key: String,
    val kind: LibraryKind?,
    val title: String,
    val subtitle: String,
    val route: String,
    val coverArt: String? = null,
    val round: Boolean = false,
    /** A generated cover: gradient colours and an optional icon or big text. */
    val gradient: Pair<Color, Color>? = null,
    val badge: String? = null,
    val heart: Boolean = false,
    val recentAt: Long = 0,
    val addedAt: Long = 0,
    val plays: Long = 0,
    val creator: String = "",
    /** Sub-filter tags this entry matches (e.g. "By you", "EPs", "Vibes"). */
    val tags: Set<String> = emptySet(),
    val alwaysPinned: Boolean = false,
    /** Shown under the Favourites chip (issues #275, #289): the Favourite albums card and Liked songs. */
    val favourite: Boolean = false,
    /** A radio station, played on a tap instead of opening a page, with Edit in its ⋮ menu (issue #353). */
    val station: app.siansa.data.Station? = null,
    /** A podcast feed added on this phone, with Remove in its ⋮ menu (issue #353). */
    val feed: app.siansa.data.PodcastFeed? = null,
    /** An icon on a generated cover. */
    val icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
)

internal class LibraryData(val entries: List<LibraryEntry>, val subFilters: Map<LibraryKind, List<String>>)

/** Switches bottom tab the way the tab bar does. */
private fun NavController.goToTab(route: String) = navigate(route) {
    popUpTo("home") { saveState = true }
    launchSingleTop = true
    restoreState = true
}

private fun pins(context: Context) = context.getSharedPreferences(app.siansa.data.Users.scoped("library_pins"), Context.MODE_PRIVATE)

/** The chips' order and each page's sort, kept per user (issue #497). */
private fun libraryPrefs(context: Context) = context.getSharedPreferences(app.siansa.data.Users.scoped("library_view"), Context.MODE_PRIVATE)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun YourLibraryScreen(nav: NavController) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val status by graph.library.status.collectAsStateWithLifecycle()
    val loaded by graph.library.loaded.collectAsStateWithLifecycle()
    val version by graph.library.version.collectAsStateWithLifecycle()
    val mixes by graph.mixes.state.collectAsStateWithLifecycle()
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val booksReady = settings.booksReady

    var kind by rememberSaveable { mutableStateOf<String?>(null) }
    // A chip's sub-chip: a tag ("By you", "EPs"), or under Music the part shown (Albums, Artists, Songs).
    var sub by rememberSaveable { mutableStateOf<String?>(null) }
    // Under Music's Albums or Artists, their own tags ("EPs", "Not played yet").
    var tag by rememberSaveable { mutableStateOf<String?>(null) }
    // Chips in the order last opened, and a sort kept for each page until it's changed (issue #497).
    var chipOrder by remember { mutableStateOf(LibraryChips.parse(libraryPrefs(context).getString("chips", null))) }
    var sorts by remember { mutableStateOf(LibraryChips.parseSorts(libraryPrefs(context).getString("sorts", null))) }
    // Grid or list: each view its own, kept until changed; one never set starts as the library's old choice.
    val oldGrid by rememberGridMode("library", default = false)
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var pinVersion by remember { mutableStateOf(0) }
    // The item being held: highlighted with its pin button showing. One at a time.
    var held by remember { mutableStateOf<String?>(null) }
    val pinned = remember(pinVersion) { pins(context).getStringSet("keys", emptySet()).orEmpty() }

    val favouriteIds by graph.favouriteAlbums.ids.collectAsStateWithLifecycle()
    val favouriteArtistIds by graph.favouriteArtists.ids.collectAsStateWithLifecycle()
    val favouriteRadios by graph.favouriteRadios.all.collectAsStateWithLifecycle()
    // From the phone straight away, then again once Navidrome has answered (issue #161).
    // Built again when the connection comes back, for what only Navidrome has.
    val connection by graph.connection.state.collectAsStateWithLifecycle()
    val online = !connection.offline
    // Built again when a station or podcast is added, changed or removed, or a station's picture is found (issue #353).
    val ownStations by graph.stations.state.collectAsStateWithLifecycle()
    val stationPictures by graph.stations.pictures.collectAsStateWithLifecycle()
    val data by produceState<Load<LibraryData>>(Load.Loading, version, mixes?.size, settings.navidromeUser, favouriteIds, favouriteArtistIds, favouriteRadios, online, ownStations, stationPictures) {
        val me = settings.navidromeUser
        value = loadLibrary(graph, me)
        if (refreshFromServer(graph, me)) value = loadLibrary(graph, me)
    }

    val selectedKind = kind?.let { runCatching { LibraryKind.valueOf(it) }.getOrNull() }
    val sortKey = LibraryChips.sortKey(selectedKind?.name)
    val selectedSort = sorts[sortKey]?.let { runCatching { LibrarySort.valueOf(it) }.getOrNull() } ?: LibrarySort.RECENTS
    // Under Music: Albums, Artists or Songs, when one is picked.
    val musicPart = if (selectedKind == LibraryKind.MUSIC) MUSIC_PARTS.firstOrNull { it.label == sub } else null
    var grid by rememberGridMode(LibraryChips.viewKey(selectedKind?.name, musicPart?.name), default = oldGrid)
    // Every song, only while Music is shown: there can be tens of thousands (issue #497).
    val showSongs = selectedKind == LibraryKind.MUSIC && (musicPart == null || musicPart == LibraryKind.SONG)
    val songs by produceState<SongEntries?>(null, showSongs, version) {
        value = if (showSongs) runCatching { songEntries(graph) }.onFailure { AppLog.w("Library", "Songs failed: ${it.message}") }.getOrNull() else null
    }
    val all = data.valueOrNull()
    val ordered = remember(all, songs, selectedKind, sub, tag, selectedSort, query, pinned) {
        val list = (all?.entries.orEmpty() + (if (showSongs) songs?.entries.orEmpty() else emptyList()))
            .filter {
                when {
                    // Songs only under Music.
                    it.kind == LibraryKind.SONG -> selectedKind == LibraryKind.MUSIC && (musicPart == null || musicPart == LibraryKind.SONG)
                    selectedKind == null -> true
                    selectedKind == LibraryKind.MUSIC -> it.kind in MUSIC_PARTS && (musicPart == null || it.kind == musicPart)
                    else -> it.kind == selectedKind || (it.alwaysPinned && selectedKind == LibraryKind.PLAYLIST && it.heart) ||
                        (selectedKind == LibraryKind.FAVOURITES && it.favourite)
                }
            }
            .filter { e -> (if (selectedKind == LibraryKind.MUSIC) tag else sub).let { it == null || it in e.tags } }
            .filter { query.isBlank() || it.title.contains(query, true) || it.subtitle.contains(query, true) }
        val sorted = when (selectedSort) {
            LibrarySort.RECENTS -> list.sortedWith(compareByDescending<LibraryEntry> { it.recentAt }.thenByDescending { it.addedAt })
            LibrarySort.ADDED -> list.sortedByDescending { it.addedAt }
            LibrarySort.ALPHABETICAL -> AlphabetIndex.sort(list, { it.title })
            LibrarySort.CREATOR -> AlphabetIndex.sort(list, { it.creator }, { it.title })
            LibrarySort.PLAYS -> list.sortedWith(compareByDescending<LibraryEntry> { it.plays }.thenByDescending { it.recentAt })
        }
        // Pinned first (Liked songs and your listening always), then the rest in the chosen order.
        val (top, rest) = sorted.partition { it.alwaysPinned || it.key in pinned }
        top.sortedBy { if (it.alwaysPinned) 0 else 1 } to rest
    }
    val shown = remember(ordered) { ordered.first + ordered.second }
    // A to Z bar for long lists sorted by name (or creator): where each letter starts in `shown`.
    val letterStarts = remember(ordered, selectedSort) {
        val name: ((LibraryEntry) -> String)? = when (selectedSort) {
            LibrarySort.ALPHABETICAL -> { e -> e.title }
            LibrarySort.CREATOR -> { e -> e.creator }
            else -> null
        }
        val rest = ordered.second
        if (name == null || !AlphabetIndex.shouldShow(rest.size, AlphabetIndex.starts(rest.map(name)))) null
        else AlphabetIndex.starts(rest.map(name)).mapValues { it.value + ordered.first.size }
    }
    val letterOfShown = remember(letterStarts) {
        letterStarts?.let { starts -> starts.entries.sortedBy { it.value }.map { it.value to it.key } }
    }
    // Long lists in any other order get a handle to drag through them instead, with a label for where
    // you are (issue #374).
    val scrollLabel: ((LibraryEntry) -> String)? = remember(selectedSort, letterStarts, shown.size) {
        if (letterStarts != null || shown.size < AlphabetIndex.MIN_ITEMS) null
        else when (selectedSort) {
            LibrarySort.RECENTS -> { e -> FastScroll.monthLabel(e.recentAt, "Not played") }
            LibrarySort.ADDED -> { e -> FastScroll.monthLabel(e.addedAt, "No date") }
            LibrarySort.PLAYS -> { e -> FastScroll.playsLabel(e.plays) }
            LibrarySort.ALPHABETICAL -> { e -> AlphabetIndex.letterOf(e.title).toString() }
            LibrarySort.CREATOR -> { e -> AlphabetIndex.letterOf(e.creator).toString() }
        }
    }
    val sideBar = letterStarts != null || scrollLabel != null
    val scope = rememberCoroutineScope()
    val launcher = rememberPlayLauncher()
    var naming by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    // Your Stations (issue #353): adding a station or podcast, and editing a station.
    var adding by remember { mutableStateOf<AddKind?>(null) }
    var editing by remember { mutableStateOf<app.siansa.data.Station?>(null) }

    fun togglePin(e: LibraryEntry) {
        if (e.alwaysPinned) return
        val set = pinned.toMutableSet()
        if (!set.add(e.key)) set.remove(e.key)
        pins(context).edit().putStringSet("keys", set).apply()
        pinVersion++
        held = null
    }

    // The wash at the page's top (the Design lab's Page tops), behind everything.
    Box(Modifier.fillMaxSize()) {
    PageTopWash()
    Column(Modifier.fillMaxSize()) {
        LibraryHeader(
            settings = settings,
            searching = searching,
            onAvatar = { nav.goToTab("settings") },
            onSearch = { searching = !searching; if (!searching) query = "" },
            onSync = { nav.navigate("sync") },
            onSoundSearch = { nav.goToTab("search") },
            onDownloads = { nav.navigate("downloads") },
            onNewPlaylist = { naming = true },
            onImportPlaylists = { importing = true },
            onAddStation = { adding = AddKind.STATION },
            onAddPodcast = { adding = AddKind.PODCAST },
        )
        adding?.let { addKind ->
            AddStationDialog(
                kind = addKind,
                onDismiss = { adding = null },
                onAdded = { added ->
                    adding = null
                    when (added) {
                        is app.siansa.data.StationRepository.Added.Radio -> launcher.notify("Added ${added.station.name}")
                        is app.siansa.data.StationRepository.Added.Podcast -> {
                            launcher.notify("Added ${added.feed.title}")
                            nav.navigate("podcast/${added.feed.id}")
                        }
                    }
                },
            )
        }
        editing?.let { st ->
            EditStationDialog(st, onDismiss = { editing = null }, onSaved = { name -> editing = null; launcher.notify("Saved $name") })
        }
        if (importing) {
            ImportPlaylistsDialog { message ->
                importing = false
                message?.let { launcher.notify(it) }
            }
        }
        if (naming) {
            NewPlaylistDialog(
                onDismiss = { naming = false },
                onCreate = { name, onPhone ->
                    if (!creating) {
                        creating = true
                        scope.launch {
                            graph.playlists.create(name, onPhone = onPhone)
                                .onSuccess { made ->
                                    naming = false
                                    launcher.notify("Made $name")
                                    if (made != null) nav.navigate("playlist/${made.id}")
                                }
                                .onFailure { launcher.notify(it.message?.takeIf { m -> m.isNotBlank() } ?: "Couldn't make the playlist") }
                            creating = false
                        }
                    }
                },
            )
        }
        if (searching) {
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search in Your Library") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                // Round and filled as every search box is (the Design lab's Surfaces).
                shape = CircleShape,
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = glassBoxFill,
                    unfocusedContainerColor = glassBoxFill,
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = Space.Page, vertical = Space.Tight).glassBoxEdge(CircleShape),
            )
        }
        FilterRow(
            chips = LibraryChips.order(chipOrder, LibraryKind.entries.filter { k ->
                k.chip && when (k) {
                    LibraryKind.BOOKS -> booksReady
                    // Audiobookshelf's podcasts and the feeds added on this phone (issue #353).
                    LibraryKind.PODCASTS -> booksReady || all?.entries?.any { it.kind == LibraryKind.PODCASTS } == true
                    else -> true
                }
            }.map { it.name }).map { LibraryKind.valueOf(it) },
            selected = selectedKind,
            sub = sub,
            subFilters = when (selectedKind) {
                null -> emptyList()
                LibraryKind.MUSIC -> MUSIC_PARTS.map { it.label }
                else -> all?.subFilters?.get(selectedKind).orEmpty()
            },
            tag = tag,
            tags = musicPart?.let { all?.subFilters?.get(it) }.orEmpty(),
            onKind = { k ->
                kind = k?.name; sub = null; tag = null
                // Opened chips come first next time (issue #497).
                if (k != null) {
                    chipOrder = LibraryChips.used(chipOrder, k.name)
                    libraryPrefs(context).edit().putString("chips", LibraryChips.format(chipOrder)).apply()
                }
            },
            onSub = { s -> sub = if (sub == s) null else s; tag = null },
            onTag = { t -> tag = if (tag == t) null else t },
        )
        when {
            status == null && loaded -> SyncPrompt(nav)
            all == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            else -> {
                // While an item is held, a tap anywhere on a row only puts it back.
                val open = { e: LibraryEntry ->
                    when {
                        held != null -> held = null
                        // A song plays, with the songs after it in the list (up to a couple of hundred).
                        e.kind == LibraryKind.SONG -> {
                            val list = shown.filter { it.kind == LibraryKind.SONG }
                            val at = list.indexOfFirst { it.key == e.key }.coerceAtLeast(0)
                            val queue = list.drop(at).take(SONG_QUEUE).mapNotNull { songs?.byKey?.get(it.key) }
                            if (queue.isNotEmpty()) graph.player.play(queue, 0)
                        }
                        // A radio station plays live (issue #353).
                        e.station != null -> scope.launch { playStation(graph, e.station) }
                        else -> nav.navigate(e.route)
                    }
                }
                val sortBar: @Composable () -> Unit = {
                    SortBar(selectedSort, grid, onSort = {
                        // Kept for this page only (issue #497).
                        sorts = sorts + (sortKey to it.name)
                        libraryPrefs(context).edit().putString("sorts", LibraryChips.formatSorts(sorts)).apply()
                    }, onGrid = { grid = !grid })
                }
                val covers = remember(shown) { shown.map { it.coverArt } }
                if (grid) {
                    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
                    OnTabTappedAgain("library") { gridState.animateScrollToItem(0) }
                    PrefetchCovers(gridState.firstVisibleItemIndex, gridState.layoutInfo.visibleItemsInfo.size, covers, 300)
                    Box(Modifier.fillMaxSize()) {
                        LazyVerticalGrid(
                            // Three across, like every grid (issue #289).
                            columns = GridCells.Fixed(gridColumns()),
                            state = gridState,
                            contentPadding = PaddingValues(start = Space.Small, end = if (sideBar) AlphabetBarWidth + Space.Tight else Space.Small, bottom = bottomBarPadding(Space.Page)),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            item(span = { GridItemSpan(maxLineSpan) }) { sortBar() }
                            items(shown, key = { it.key }) { e ->
                                GridEntry(e, pinned = e.alwaysPinned || e.key in pinned, held = held == e.key, onClick = { open(e) }, onHold = { held = e.key }, onTogglePin = { togglePin(e) })
                            }
                        }
                        if (letterStarts != null && letterOfShown != null) {
                            LibraryAlphabetBar(letterStarts, letterOfShown, { gridState.firstVisibleItemIndex }) { i -> scope.launch { gridState.scrollToItem(i) } }
                        } else if (scrollLabel != null) {
                            LibraryFastScroll(shown, scrollLabel, remember(gridState) { edgeScrollOf(gridState) })
                        }
                    }
                } else {
                    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
                    OnTabTappedAgain("library") { listState.animateScrollToItem(0) }
                    PrefetchCovers(listState.firstVisibleItemIndex, listState.layoutInfo.visibleItemsInfo.size, covers, 150)
                    Box(Modifier.fillMaxSize()) {
                        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(end = if (sideBar) AlphabetBarWidth else 0.dp, bottom = bottomBarPadding(Space.Page))) {
                            item { sortBar() }
                            items(shown, key = { it.key }) { e ->
                                RowEntry(
                                    e, pinned = e.alwaysPinned || e.key in pinned, held = held == e.key, onClick = { open(e) }, onHold = { held = e.key }, onTogglePin = { togglePin(e) },
                                    menu = stationMenu(e, onEdit = { editing = it }, onRemoved = { launcher.notify("Removed $it") }),
                                )
                            }
                            if (shown.isEmpty()) {
                                item {
                                    Text(
                                        when {
                                            query.isNotBlank() -> "Nothing in your library matches “$query”."
                                            selectedKind == LibraryKind.STATIONS -> "No radio stations yet. Add one with + › Add station at the top."
                                            else -> "Nothing here yet."
                                        },
                                        style = TextStyles.Detail,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(Space.Page),
                                    )
                                }
                            }
                        }
                        if (letterStarts != null && letterOfShown != null) {
                            LibraryAlphabetBar(letterStarts, letterOfShown, { listState.firstVisibleItemIndex }) { i -> scope.launch { listState.scrollToItem(i) } }
                        } else if (scrollLabel != null) {
                            LibraryFastScroll(shown, scrollLabel, remember(listState) { edgeScrollOf(listState) })
                        }
                    }
                }
            }
        }
    }
    }
}

/** One of Your listening's reports ([ReportScreen], `report/{id}`): its [title], the [period] it covers, the short [badge] for its tile. */
data class ListeningReport(val id: String, val title: String, val period: String, val badge: String)

/**
 * Your listening's reports for [now]: this month, last month, this year and this time last year. One list for the
 * phone's Library and the TV's (issue #895).
 */
fun listeningReports(now: LocalDate, locale: Locale = Locale.getDefault()): List<ListeningReport> {
    val month = { d: LocalDate -> d.month.getDisplayName(TextStyle.FULL, locale) }
    val short = { d: LocalDate -> d.month.getDisplayName(TextStyle.SHORT, locale).trimEnd('.') }
    return listOf(
        ListeningReport("month", "Your ${month(now)}", "This month", short(now)),
        ListeningReport("last-month", "Your ${month(now.minusMonths(1))}", "Last month", short(now.minusMonths(1))),
        ListeningReport("year", "Your ${now.year}", "This year", now.year.toString()),
        ListeningReport("year-ago", "This time last year", "This time last year", "${short(now.minusYears(1))} ${now.year - 1}"),
    )
}
