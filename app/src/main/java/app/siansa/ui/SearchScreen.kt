package app.siansa.ui

import app.siansa.offline.shownBooks
import app.siansa.log.AppLog

import androidx.compose.material3.OutlinedTextFieldDefaults

import app.siansa.mix.VibeTuning

import androidx.compose.foundation.horizontalScroll
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import kotlinx.coroutines.flow.drop
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.mix.moodRadios
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import app.siansa.data.bestFirst
import app.siansa.data.RecentSearch
import app.siansa.data.picture
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import app.siansa.data.Book
import app.siansa.data.SearchResults
import app.siansa.data.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Library search by name, or "Sound" search that describes music and lets AudioMuse find it. */
@Composable
fun SearchScreen(nav: NavController) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<SearchResults?>(null) }
    // One box for everything (issue #373): names as you type, and songs that sound like the words once you pause.
    var soundSongs by remember { mutableStateOf<List<Song>?>(null) }
    var soundBusy by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // Books and podcasts from Audiobookshelf, with the music (issue #531); null without a server.
    var books by remember { mutableStateOf<List<Book>?>(null) }
    // Recent searches show under the box while you're typing into it, before there's anything to search.
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val history by graph.searchHistory.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { graph.searchHistory.all() }
    val recent = oneSearchList(history.orEmpty())
    // Search and Discover share one bar while Discover is on (issue #1612: a swipe left goes to Discover, right back to Search). Search
    // opens on Search from the bottom bar ([SearchReset.open]); Back from a page opened on Discover comes back to it.
    val discoverOn = graph.settings.state.collectAsStateWithLifecycle().value.discoverOn
    var discover by rememberSaveable { mutableStateOf(false) }
    val opened by SearchReset.opened.collectAsStateWithLifecycle()
    var handledOpen by rememberSaveable { mutableStateOf(opened) }
    LaunchedEffect(opened) {
        if (opened > handledOpen) discover = false
        handledOpen = opened
    }
    val toDiscover by SearchReset.discover.collectAsStateWithLifecycle()
    LaunchedEffect(toDiscover) {
        if (toDiscover) {
            // Discover opens with an empty box (Gitar, #1621): the bar is the box now, and a search left in it would
            // hide the pill and hold the page still, with no way back but the bottom bar.
            query = ""
            results = null
            books = null
            soundSongs = null
            error = null
            focusManager.clearFocus()
            discover = true
            SearchReset.discoverHandled()
        }
    }
    val onDiscover = discover && discoverOn
    // Search and Discover side by side (issue #1618): the
    // page follows the finger and settles on whichever is nearer, as any swipe between pages does.
    // Opened straight on Discover when that's what was asked for (Home's "artists for you"), with no slide.
    val pager = rememberPagerState(initialPage = if (discoverOn && (onDiscover || toDiscover)) 1 else 0) { if (discoverOn) 2 else 1 }
    LaunchedEffect(onDiscover) {
        val want = if (onDiscover) 1 else 0
        if (pager.settledPage != want && !pager.isScrollInProgress) pager.animateScrollToPage(want)
    }
    // Only pages settled on after the start count (Gitar, #1619): the first value is where the pager began, and taking
    // it would undo a request to open on Discover made in the same moment.
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.drop(1).collect { discover = it == 1 } }

    // The Search tab tapped again (issue #189): a new search, with an empty box ready to type in.
    val focus = remember { FocusRequester() }
    val resets by SearchReset.requests.collectAsStateWithLifecycle()
    var handledReset by rememberSaveable { mutableStateOf(resets) }
    LaunchedEffect(resets) {
        val pending = searchResetPending(resets, handledReset)
        handledReset = resets
        if (!pending) return@LaunchedEffect
        query = ""
        results = null
        books = null
        soundSongs = null
        error = null
        discover = false
        runCatching { focus.requestFocus() }
    }

    /** Keeps what's in the box as a recent search (on the search key, or when a result is opened). */
    fun keepSearch() {
        val q = query
        scope.launch { graph.searchHistory.add(q, false) }
    }

    // Names as you type.
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) {
            results = null
            books = null
            return@LaunchedEffect
        }
        delay(NAME_SEARCH_DELAY_MS)
        busy = true
        error = null
        try {
            // The server's own order isn't by how well a name fits: the best answers first there too.
            results = if (graph.library.isSynced) graph.library.search(q) else graph.source.search(q).bestFirst(q)
            // Books too, after the music so a slow Audiobookshelf never holds the names back.
            // Of the downloaded ones while only those show.
            books = if (graph.settings.current.downloadedOnly) graph.bookDownloads.books.value.shownBooks(query = q)
            else if (graph.books.ready) runCatching { graph.books.search(q) }.onFailure { AppLog.w("Search", "Books for \"$q\": ${it.message}") }.getOrDefault(emptyList()) else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message
        } finally {
            busy = false
        }
    }

    val aiProblem = rememberAiProblem()

    // Sounds like the words: AudioMuse's text-to-audio (CLAP) search, once typing pauses, as it takes longer.
    LaunchedEffect(query, aiProblem) {
        val q = query.trim()
        soundSongs = null
        if (!soundSearchWanted(q, aiProblem != null)) return@LaunchedEffect
        delay(SOUND_SEARCH_DELAY_MS)
        soundBusy = true
        try {
            soundSongs = graph.generator.soundSearch(q)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Search", "Sound search for \"$q\" failed: ${e.message}")
            soundSongs = emptyList()
        } finally {
            soundBusy = false
        }
    }

    // Typing or looking at results: the back arrow in the box, or the phone's back gesture, returns to the
    // search page (genres and radios) instead of leaving Search for Home (issue #203).
    val active = searchIsActive(focused, query, false)
    val ticks = LocalSongTicks.current
    fun leaveSearch() {
        query = ""
        results = null
        soundSongs = null
        error = null
        focusManager.clearFocus()
    }
    // Not while now playing is open over it: back closes that first.
    val sheet = LocalPlayerSheet.current
    BackHandler(enabled = active && !sheet.isOpen) { leaveSearch() }
    // From Discover, back is Search first.
    BackHandler(enabled = onDiscover && !sheet.isOpen) { discover = false }

    Screen(title = "Search", nav = null) { padding ->
        Column(Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize()) {
            // The bar stays where it is while the pages slide under it (issue #1620): its Discover
            // pill grows and fills with how far the swipe has come.
            SearchBox(
                query, { query = it }, active,
                modifier = Modifier.focusRequester(focus).onFocusChanged {
                    focused = it.isFocused
                    // The box tapped on Discover: back to searching.
                    if (it.isFocused) discover = false
                    // Typing again ends selecting songs: the keyboard would stand over their buttons.
                    if (it.isFocused) ticks.clear()
                },
                onBack = { leaveSearch() },
                onDiscover = if (discoverOn && !active) ({ discover = !discover }) else null,
                onSearchKey = {
                    keepSearch()
                    focusManager.clearFocus()
                },
                progress = { if (discoverOn) (pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, 1f) else 0f },
            )
            HorizontalPager(
                pager,
                Modifier.weight(1f).fillMaxWidth().testTag("searchPager"),
                // Not while typing or looking at results: a sideways move then belongs to them.
                userScrollEnabled = discoverOn && !active,
                verticalAlignment = Alignment.Top,
            ) { page ->
                if (page == 1) {
                    Column(Modifier.fillMaxSize()) { DiscoverBody(nav) }
                    return@HorizontalPager
                }
                Column(Modifier.fillMaxSize()) {
                    Spacer(Modifier.height(Space.Small))
                    if (busy) {
                        Box(Modifier.fillMaxWidth().padding(Space.Page), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    }
                    error?.let { ErrorText(it) }
                    when {
                        focused && query.trim().length < 2 && recent.isNotEmpty() -> RecentSearchList(
                            recent,
                            onPick = { picked ->
                                query = picked.query
                                focusManager.clearFocus()
                                keepSearch()
                            },
                            onRemove = { scope.launch { graph.searchHistory.remove(it) } },
                            onClear = { scope.launch { graph.searchHistory.clear() } },
                        )
                        query.trim().length < 2 -> BrowseGrid(nav)
                        else -> SearchResultsList(
                            results,
                            books,
                            soundSongs,
                            soundBusy,
                            nav,
                            onOpen = ::keepSearch,
                            query = query.trim(),
                            canSound = aiProblem == null,
                        )
                    }
                }
            }
        }
    }
}

/** How long typing must pause before names are looked up, and before the slower sound search runs. */
private const val NAME_SEARCH_DELAY_MS = 350L
internal const val SOUND_SEARCH_DELAY_MS = 900L

/**
 * The search box's shape (issue #373): fully round ends at any height and text size, as the floating bar, the mini
 * player and the pills have them. A fixed corner fell short of the box's half height, so its ends were flatter.
 */
internal val SearchShape = FieldShape.Line

/**
 * The search box (issue #373): round-ended, on a slightly lighter grey than the page. While Discover is on and nothing is
 * being searched, a Discover pill sits at its end ([onDiscover], issue #1612).
 */
@Composable
internal fun SearchBox(
    query: String,
    onQuery: (String) -> Unit,
    active: Boolean,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    onDiscover: (() -> Unit)? = null,
    onSearchKey: () -> Unit = {},
    /** How far the swipe to Discover has come, 0 (Search) to 1 (Discover): the pill grows and fills with it. */
    progress: () -> Float = { 0f },
) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = Space.Page)) {
        // On Discover the pill takes the bar up to the magnifier and the word "Search", which stay to tap.
        val measurer = rememberTextMeasurer()
        val style = LocalTextStyle.current.merge(TextStyles.Body)
        val word = with(LocalDensity.current) { measurer.measure(SEARCH_HINTS.last(), style, maxLines = 1).size.width.toDp() }
        val wide = (maxWidth - LEADING - word - Space.Section - Space.Small).coerceAtLeast(0.dp)
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            modifier = modifier.fillMaxWidth().testTag("searchField"),
            // The longest hint that fits beside the Discover pill, at any text size and however wide the pill is, so it
            // is never cut off.
            placeholder = { FittingHint(SEARCH_HINTS) },
            leadingIcon = {
                if (active) {
                    BackButton(onBack, Modifier.testTag("searchBack"))
                } else {
                    Icon(Icons.Rounded.Search, null)
                }
            },
            trailingIcon = onDiscover?.let { go -> { BarPill("Discover", Icons.Rounded.AutoAwesome, "searchTab-discover", Modifier.padding(end = Space.Small), progress, wide, go) } },
            singleLine = true,
            shape = SearchShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = glassBoxFill,
                unfocusedContainerColor = glassBoxFill,
                // Glass with its thin edge at rest; the accent, whole, when it is typed in.
                unfocusedBorderColor = glassBoxEdgeColour,
                focusedBorderColor = Accent,  // the accent, whole: it was the theme's colour at 60 % (#1727)
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearchKey() }),
        )
    }
}

/** The room the box keeps for its magnifier, as Material's text field lays it out. */
private val LEADING = 48.dp

/** The search box's hints, the longest first: the first that fits is shown. */
internal val SEARCH_HINTS = listOf("Artists, albums, songs or a sound", "Artists, songs or a sound", "Songs or a sound", "Search")


/** The first of [hints] that fits the room it's given on one line; the last is cut with … if even it doesn't. */
@Composable
internal fun FittingHint(hints: List<String>) {
    BoxWithConstraints {
        val measurer = rememberTextMeasurer()
        val style = LocalTextStyle.current
        val room = constraints.maxWidth
        // Measured, not tried: the room changes with every step of a swipe, and the hint must never be seen cut.
        val fits = remember(hints, room, style) { hints.firstOrNull { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width <= room } ?: hints.last() }
        Text(fits, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("searchHint"))
    }
}

/**
 * The Discover pill at the end of the search box, a finger high. Outlined on Search; as the swipe to Discover comes
 * ([progress], 0 to 1) it grows towards [wide] and fills with the accent, so on Discover it is most of the bar.
 */
@Composable
internal fun BarPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tag: String,
    modifier: Modifier = Modifier,
    progress: () -> Float = { 0f },
    wide: Dp = 0.dp,
    onClick: () -> Unit,
) {
    val p = progress().coerceIn(0f, 1f)
    val accent = MaterialTheme.colorScheme.primary
    // The words keep their colour until the fill is strong enough to carry the new one, then change quickly:
    // a slow blend would leave them grey on a half-filled pill, hard to read mid-swipe.
    val turned = ((p - 0.6f) / 0.25f).coerceIn(0f, 1f)
    val ink = lerp(MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.onPrimary, turned)
    Row(
        modifier
            .layout { measurable, constraints ->
                // Its own width on Search, [wide] on Discover, and every width between as the page moves.
                val own = measurable.maxIntrinsicWidth(constraints.maxHeight)
                val width = (own + ((wide.roundToPx() - own).coerceAtLeast(0) * progress().coerceIn(0f, 1f))).toInt()
                val placed = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                layout(placed.width, placed.height) { placed.place(0, 0) }
            }
            .heightIn(min = 40.dp)  // spacing: exact (a pill inside the 56 dp bar)
            .clip(CircleShape)
            .background(accent.copy(alpha = p))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 1f - p), CircleShape)
            // Said as what a tap does (Gitar, #1621): on Discover the pill goes back to Search.
            .clickable(onClickLabel = if (p > 0.5f) "Back to Search" else label, role = androidx.compose.ui.semantics.Role.Tab, onClick = onClick)
            .semantics { selected = p > 0.5f }
            .padding(horizontal = Space.Medium)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.Tight, Alignment.CenterHorizontally),
    ) {
        Icon(icon, null, Modifier.size(IconSize.Small), tint = lerp(accent, MaterialTheme.colorScheme.onPrimary, turned))
        Text(label, style = TextStyles.Detail.medium, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1)
    }
}

/** Whether the words should also be searched by sound: at least three letters, with AudioMuse reachable. */
internal fun soundSearchWanted(query: String, aiDown: Boolean): Boolean = !aiDown && query.trim().length >= 3

/**
 * Recent searches for the one box (issue #373): names and earlier "Sound" searches together, newest first, each
 * wording once.
 */
internal fun oneSearchList(history: List<app.siansa.data.RecentSearch>): List<app.siansa.data.RecentSearch> =
    history.distinctBy { it.query.trim().lowercase() }

/**
 * Everything the words find (issue #373): making a vibe from them, artists, albums and songs by name, then songs
 * that sound like them.
 */
@Composable
private fun SearchResultsList(
    results: SearchResults?,
    books: List<Book>?,
    soundSongs: List<Song>?,
    soundBusy: Boolean,
    nav: NavController,
    onOpen: () -> Unit,
    query: String,
    canSound: Boolean,
) {
    val graph = LocalGraph.current
    if (results == null && soundSongs == null && !soundBusy) return
    // One search box for names and for vibes (issue #339): the same words can make a vibe.
    val vibe = canSound && query.length >= 3
    val byName = results != null && (results.artists.isNotEmpty() || results.albums.isNotEmpty() || results.songs.isNotEmpty())
        || !books.isNullOrEmpty()
    val bySound = !soundSongs.isNullOrEmpty()
    val tickNamed = rememberTickList("named", remember(results) { results?.songs.orEmpty().take(SEARCH_PREVIEW) })
    val tickSound = rememberTickList("sound", remember(soundSongs) { soundSongs.orEmpty().take(SEARCH_PREVIEW) })
    val resultsState = androidx.compose.foundation.lazy.rememberLazyListState()
    ListScrollBox(resultsState, Modifier.fillMaxSize(), top = 0.dp) {
        LazyColumn(state = resultsState, modifier = Modifier.fillMaxSize().underHeader(resultsState), contentPadding = PaddingValues(bottom = bottomBarPadding(Space.Section))) {
            if (vibe) item(key = "make-vibe") { MakeVibeRow(query, nav, onOpen) }
            if (results != null && !byName && !bySound && !soundBusy) {
                item(key = "nothing") {
                    Text("Nothing found", modifier = Modifier.padding(Space.Page), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            // A few of each kind (beta #21); the section's title opens every match on a page of its own.
            fun more(kind: SearchMore) { onOpen(); nav.navigate(searchMoreRoute(kind, query.trim())) }
            if (results != null && results.artists.isNotEmpty()) {
                item { SearchSectionTitle("Artists") { more(SearchMore.ARTISTS) } }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = Space.Medium)) {
                        items(results.artists.take(SEARCH_PREVIEW), key = { it.id }) { artist ->
                            Column(
                                Modifier.width(96.dp).clickable { onOpen(); nav.navigate("artist/${artist.id}") }.padding(Space.Tight),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Cover(artist.picture, 150, Modifier.size(80.dp), CircleShape)
                                Text(
                                    artist.name,
                                    style = TextStyles.Small,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
            if (results != null && results.albums.isNotEmpty()) {
                item { SearchSectionTitle("Albums") { more(SearchMore.ALBUMS) } }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = Space.Small)) {
                        items(results.albums.take(SEARCH_PREVIEW), key = { it.id }) { album ->
                            Box(Modifier.width(150.dp)) {
                                AlbumTile(album.name, album.artist, album.coverArt, onClick = { onOpen(); nav.navigate("album/${album.id}") })
                            }
                        }
                    }
                }
            }
            if (results != null && results.songs.isNotEmpty()) {
                item { SearchSectionTitle("Songs") { more(SearchMore.SONGS) } }
                itemsIndexed(results.songs.take(SEARCH_PREVIEW), key = { i, s -> "name-$i-${s.id}" }) { index, song ->
                    SongRow(song = song, tick = TickSpot(tickNamed, index), onClick = { onOpen(); graph.player.play(results.songs, index) })
                }
            }
            // Books and podcasts from Audiobookshelf, a row each, like albums (issue #531); a tile opens the book's page.
            for ((podcast, title) in listOf(false to "Books", true to "Podcasts")) {
                val hits = books.orEmpty().filter { it.podcast == podcast }
                if (hits.isEmpty()) continue
                item(key = "$title-title") { SectionTitle(title) }
                item(key = "$title-row") {
                    LazyRow(contentPadding = PaddingValues(horizontal = Space.Small)) {
                        items(hits.take(SEARCH_PREVIEW), key = { it.id }) { book ->
                            Box(Modifier.width(150.dp).testTag("searchBook-${book.id}")) {
                                AlbumTile(book.title, book.authors.joinToString(), book.cover, onClick = { onOpen(); nav.navigate("book/${book.id}") })
                            }
                        }
                    }
                }
            }
            if (canSound && (bySound || soundBusy)) {
                item(key = "sound-title") { SearchSectionTitle("Sounds like “$query”") { more(SearchMore.SOUND) } }
                if (soundBusy && soundSongs == null) {
                    item(key = "sound-busy") {
                        Box(Modifier.fillMaxWidth().padding(Space.Page), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    }
                }
                val songs = soundSongs.orEmpty()
                // Play and Shuffle are on the page the title opens, at the top (they sat halfway down here, beta #21).
                if (songs.isNotEmpty()) {
                    itemsIndexed(songs.take(SEARCH_PREVIEW), key = { i, s -> "sound-$i-${s.id}" }) { index, song ->
                        SongRow(song = song, tick = TickSpot(tickSound, index), onClick = { onOpen(); graph.player.play(songs, index) })
                    }
                }
            }
            item { Spacer(Modifier.size(Space.Small)) }
        }
    }
}

/** "Make a vibe from “…”": the words in the search box made into a vibe on Dscvr's page (issue #339). */
@Composable
private fun MakeVibeRow(query: String, nav: NavController, onOpen: () -> Unit) {
    val graph = LocalGraph.current
    val launch = rememberPlayLauncher()
    val busy = vibeMakingBusy()
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = !busy) {
                onOpen()
                makeVibe(graph, nav, launch::notify, query, VibeTuning())
            }
            .padding(horizontal = Space.Page, vertical = Space.Medium)
            .testTag("makeVibe"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp) // spacing: exact
        else Icon(DscvrStars, null, tint = SparkleOrange)
        Spacer(Modifier.width(Space.Medium))
        Text(
            if (busy) "Making your vibe…" else "Make a vibe from “$query”",
            style = TextStyles.Body,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** With an empty search box: radios and genres to browse, like a streaming app's Browse page. */
@Composable
private fun BrowseGrid(nav: NavController) {
    val graph = LocalGraph.current
    // Siansa Beats' genres (each song's sound first, its tags second) as last saved, at once; the songs' tags
    // otherwise. The first [BROWSE_GENRES] as tiles, then All genres for the rest.
    val genreList by rememberBrowseGenres(ALL_GENRES)
    val allGenres = genreList.orEmpty()
    val genres = allGenres.take(BROWSE_GENRES)
    // The radios by mood are made by a server from all your music: not there while only downloads show.
    val moods = if (rememberOnlyShelf() == null) moodRadios else emptyList()
    val browseState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    LazyVerticalGrid(
        state = browseState,
        columns = GridCells.Adaptive(160.dp),
        contentPadding = PaddingValues(start = Space.Page, end = Space.Page, bottom = bottomBarPadding(Space.Section)),
        horizontalArrangement = Arrangement.spacedBy(Space.Medium),
        verticalArrangement = Arrangement.spacedBy(Space.Medium),
        modifier = Modifier.fillMaxSize().underHeader(browseState),
    ) {
        if (moods.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            Text("Radios", style = TextStyles.Title, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = Space.Small))
        }
        items(moods, key = { "mood-" + it.id }) { radio ->
            BrowseTile(radio.name, Color(radio.colors.first) to Color(radio.colors.second)) { nav.openMoodRadio(radio.id) }
        }
        if (genres.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Genres", style = TextStyles.Title, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = Space.Small))
            }
            items(genres, key = { "genre-" + it.name }) { genre ->
                BrowseTile(genre.name, genreColors(genre.name)) { nav.openGenreRadio(genre.name) }
            }
            if (allGenres.size > genres.size) {
                item(key = "genre-all") {
                    BrowseTile("All genres", MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.surfaceVariant,
                        textColor = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("allGenres")) {
                        nav.navigate(app.siansa.ui.HomeSection.Genres.route)
                    }
                }
            }
        }
    }
}

/** Genre tiles on Search before All genres; every one on the page All genres opens. */
internal const val BROWSE_GENRES = 30
internal const val ALL_GENRES = 500

@Composable
private fun BrowseTile(
    title: String,
    colors: Pair<Color, Color>,
    textColor: Color = Color.White,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(96.dp)
            .clip(glassCardShape)
            .background(Brush.linearGradient(listOf(colors.first, colors.second)))
            .glassEdge(glassCardShape)
            .clickable(onClick = onClick)
            .padding(Space.Medium),
    ) {
        WholeWordsText(title, TextStyles.Heading.copy(fontWeight = FontWeight.ExtraBold), color = textColor, maxLines = 2)
    }
}

/** The gap between the heading of recent searches and its first row, and between rows (the rows' own padding). */
internal val RECENT_ROW_PAD: Dp = Space.Medium

/**
 * Recent searches (issue #177), newest first: tap one to search it again, × to forget it, or clear them all.
 * Shown under the search box once you tap into it, before you've typed anything.
 */
@Composable
internal fun RecentSearchList(
    searches: List<RecentSearch>,
    onPick: (RecentSearch) -> Unit,
    onRemove: (RecentSearch) -> Unit,
    onClear: () -> Unit,
) {
    val recentState = androidx.compose.foundation.lazy.rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize().testTag("recentSearches").underHeader(recentState), recentState, contentPadding = PaddingValues(bottom = bottomBarPadding(Space.Section))) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = Space.Page, end = Space.Tight, top = Space.Small), verticalAlignment = Alignment.CenterVertically) {
                Text("Recent searches", style = TextStyles.Heading, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).testTag("recentTitle"))
                TextButton(onClick = onClear) { Text("Clear all") }
            }
        }
        items(searches, key = { (if (it.sound) "s:" else "l:") + it.query }) { search ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onPick(search) }
                    .padding(start = Space.Page, end = Space.Tight)
                    .testTag("recent"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.History, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    search.query,
                    style = TextStyles.Body,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = Space.Page, vertical = RECENT_ROW_PAD),
                )
                IconButton(onClick = { onRemove(search) }) { Icon(Icons.Rounded.Close, "Remove ${search.query}") }
            }
        }
    }
}
