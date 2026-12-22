package app.siansa.ui

import app.siansa.offline.offlineItem
import app.siansa.data.versionLabels
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import app.siansa.data.AlbumCategory
import kotlinx.coroutines.launch

import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import app.siansa.data.picture
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import app.siansa.data.Album
import app.siansa.data.Artist
import app.siansa.data.SimilarArtist
import app.siansa.mix.SimilarPlugin
import app.siansa.data.Song
import app.siansa.data.category
import app.siansa.data.isTopSongsFresh
import app.siansa.data.quickTopSongs
import app.siansa.data.splitOwnAlbums
import app.siansa.log.AppLog
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

/** An artist's page: their own [albums], and [others] they appear on as the server lists them (beta testers #34). */
private data class ArtistPage(val artist: Artist, val albums: List<Album>, val songs: List<Song>, val others: List<Album> = emptyList())

/**
 * The page for artist [id]: from the synced library, or from the server for an artist who is no album artist
 * (featured, on a compilation). The server lists every album they take part in; only their own are releases,
 * the rest go to "Appears on" (beta testers #34).
 */
private suspend fun artistPage(graph: app.siansa.AppGraph, id: String): ArtistPage {
    val local = graph.library.artist(id)
    if (local != null) return ArtistPage(local, graph.library.albumsOf(local), graph.library.songsOf(local))
    val remote = graph.source.artist(id)
    val albums = graph.library.keepSyncedAlbums(remote.albums, "Artist page")
    val (own, others) = splitOwnAlbums(remote.artist, albums)
    AppLog.d("Artist", "${remote.artist.name} from the server: ${own.size} own albums, ${others.size} appears on")
    return ArtistPage(remote.artist, own.sortedByDescending { it.year ?: 0 }, emptyList(), others)
}

/** Every album [page]'s artist appears on: the server's and those the library's songs credit them on, newest first. */
private suspend fun appearsOnOf(graph: app.siansa.AppGraph, page: ArtistPage): List<Album> =
    (page.others + graph.library.appearsOn(page.artist))
        .distinctBy { it.id }
        .filterNot { album -> page.albums.any { it.id == album.id } }
        .sortedWith(compareByDescending<Album> { it.year ?: 0 }.thenBy { app.siansa.data.normalizeKey(it.name) })

// Shorter than it first was (too much empty space above the songs), then a little taller again
// (the same day: at 260 dp the picture was cut off, faces lost their top), three quarters of a phone's width.
private val HERO = 308.dp

/** The dark band at the foot of the artist's picture, behind the name at rest. */
private val HERO_NAME_BAND = 120.dp
/** How dark that band is at the picture's foot. */
private const val HERO_NAME_SHADE = 0.55f


/** The songs listed for an artist with no releases of their own; Play plays them all. */
private const val THEIR_SONGS = 50

/**
 * The line under an artist's name: "22 releases · 262 songs", or for one with no releases of their own, the albums by
 * others they're on ([appearsOn], once known) and their songs there.
 */
internal fun aboutArtist(releases: Int, songs: Int, appearsOn: Int?): String = listOfNotNull(
    when {
        releases > 0 -> "$releases ${if (releases == 1) "release" else "releases"}"
        appearsOn != null && appearsOn > 0 -> "On $appearsOn ${if (appearsOn == 1) "album" else "albums"} by others"
        else -> null
    },
    if (songs > 0) "$songs ${if (songs == 1) "song" else "songs"}" else null,
).joinToString(" · ")

/** The release-type tabs' place in the artist page's grid: after the picture's spacer and the buttons (issue #1029). */
private const val TABS_KEY = "release-type-tabs"
/** The item with the artist's buttons (after the picture's room). */
private const val FOOTER_KEY = "artist-page-end"

/**
 * An artist with what Navidrome knows about them: photo, biography, top songs, discography grouped by
 * release type and similar artists. The photo fills the top and the page fades in over it as it scrolls; the
 * release types are tabs under the buttons, pinned under the title bar once scrolled to (issue #1029).
 */
@Composable
fun ArtistScreen(nav: NavController, id: String) = GlassType { ArtistContent(nav, id) }

/** The artist's page itself, under the glass look's type ([GlassType]). */
@Composable
private fun ArtistContent(nav: NavController, id: String) {
    val graph = LocalGraph.current
    val launch = rememberPlayLauncher()
    val page by loadState(id) { artistPage(graph, id) }
    val info by loadState("info-$id") { graph.source.artistInfo(id) }
    // Artists that sound alike, from the Siansa plugin (issue #223); nothing when it isn't there.
    val soundsAlike by loadState("sounds-alike-$id") {
        val name = snapshotFlow { page.valueOrNull() }.filterNotNull().first().artist.name
        graph.similar.artists(name)
    }
    // Popular songs: the saved list shows at once; Navidrome is asked again only when it's a few days old.
    // Started with the page, not after it, so the request runs alongside the rest. Whatever shows first stays while
    // the page is open (issue #440: the list switching looked clunky); a newer list is saved for the next visit.
    val top by produceState<List<Song>?>(null, id) {
        try {
            val cached = graph.topSongs.cached(id)
            if (cached != null) value = cached.songs
            if (cached != null && isTopSongsFresh(cached, System.currentTimeMillis())) return@produceState
            val loaded = snapshotFlow { page.valueOrNull() }.filterNotNull().first()
            // Nothing saved yet (issue #398): the artist's songs you've played most, straight away, instead of
            // waiting the second or two Navidrome takes to ask Last.fm. Its list replaces them when it comes.
            if (value == null && loaded.songs.isNotEmpty()) {
                val plays = graph.history.all().groupingBy { it.id }.eachCount()
                value = quickTopSongs(loaded.songs, plays)
                AppLog.d("Artist", "Popular songs: none saved, showing ${value?.size} of the artist's own first")
            }
            value = keepFirstShown(value, graph.topSongs.refresh(loaded.artist, loaded.songs))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Artist", "Popular songs failed: ${e.javaClass.simpleName}")
            if (value == null) value = emptyList()
        }
    }
    // An artist with no releases of their own: the songs they're credited on, on others' albums, to
    // list and play. Only Radio could be pressed on their page.
    val credited by loadState("credited-$id") {
        val loaded = snapshotFlow { page.valueOrNull() }.filterNotNull().first()
        if (loaded.albums.isEmpty()) graph.library.songsCredited(loaded.artist) else emptyList()
    }
    // Albums by others they're credited on (Appears on), started with the page.
    val others by loadState("appears-$id") { appearsOnOf(graph, snapshotFlow { page.valueOrNull() }.filterNotNull().first()) }
    val gridState = rememberLazyGridState()
    val scrolled by remember {
        derivedStateOf { if (gridState.firstVisibleItemIndex == 0) gridState.firstVisibleItemScrollOffset.toFloat() else 100_000f }
    }
    val p = page.valueOrNull()
    val artistInfo = info.valueOrNull()
    // What Play and Shuffle play: their own songs, or with no releases of their own, the songs they're credited on.
    val playable = p?.let { if (it.albums.isEmpty()) credited.valueOrNull().orEmpty() else it.songs }.orEmpty()
    // The line under the name on the picture.
    val about = p?.let { aboutArtist(it.albums.size, playable.size, others.valueOrNull()?.size) }.orEmpty()
    // The artist's picture, or their newest release's cover: the page's colour, and its buttons' with Dynamic colours on
    // pages (issue #1028).
    // Navidrome fetches an artist's photo when they're looked up, and gives it a new picture id; the library keeps the
    // id from its last sync, which may still stand for the placeholder star (Rezident). Looked up
    // once a run, as Home's artist radios are (ArtistPhotos), and the new id kept.
    val freshCovers by graph.artistPhotos.covers.collectAsStateWithLifecycle()
    // Whether the photo has been looked up: until then the page's colours wait, so they're taken from the picture the
    // page ends up with, not from the one before it (colours changing while the page is open).
    var photoLookedUp by remember(id) { mutableStateOf(graph.artistPhotos.lookedUp(id)) }
    LaunchedEffect(p?.artist?.id) {
        val artist = p?.artist ?: return@LaunchedEffect
        try {
            graph.artistPhotos.refresh(listOf(artist))
            // Looked up from somewhere else at this moment (Home's artist radios): its answer is waited for, a few seconds at most.
            kotlinx.coroutines.withTimeoutOrNull(3_000) { while (!graph.artistPhotos.lookedUp(artist.id)) kotlinx.coroutines.delay(50) }
        } finally {
            photoLookedUp = true
        }
    }
    val artistCover = p?.artist?.let { freshCovers[it.id] ?: it.coverArt }
    val pictureId = artistCover ?: p?.albums?.firstOrNull()?.coverArt
    // The picture's colours are used at once when they're known (kept from an earlier visit: the library keeps the photo
    // a lookup found), else once the lookup has ended.
    val colourOf = pictureId.takeIf { photoLookedUp || CoverToneStore.has(it) }
    val tint = rememberCoverColor(colourOf)

    // The releases heading picks a type (issue #1029): All releases, Albums, EPs, Singles, DJ-mixes… one at a time,
    // only while the page is open. Once scrolled up to the title bar, it stays pinned under it.
    var typeName by rememberReleaseTypeFilter()
    val types = remember(p) { p?.let { releaseTypeChoices(it.albums) }.orEmpty() }
    val typeCounts = remember(p) { p?.let { releaseTypeCounts(it.albums) }.orEmpty() }
    val type = chosenReleaseType(typeName, types)
    // Where the heading is in the grid: after the picture, the buttons and Popular, so it moves with them. Set as the
    // grid's items are listed.
    val headingAt = remember { intArrayOf(Int.MAX_VALUE) }
    // Releases as a grid or a list (issue #289): switched on the releases heading, pinned or not.
    var releasesGrid by rememberGridMode("artist")
    val density = LocalDensity.current
    val barPx = WindowInsets.statusBars.getTop(density) + with(density) { HERO_TITLE_BAR.toPx() }
    val tabsPinned by remember(types.isNotEmpty(), barPx) {
        derivedStateOf {
            if (types.isEmpty()) return@derivedStateOf false
            val tabs = gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == TABS_KEY }
            if (tabs == null) gridState.firstVisibleItemIndex > headingAt[0] else tabs.offset.y < barPx
        }
    }
    val scope = rememberCoroutineScope()
    // Room at the end of the page, so the tabs can always be scrolled up under the title bar, however few releases
    // the chosen type has (choosing Albums, one album, while pinned threw the page back to the top,
    // as it had too little left to scroll). Just enough: the page's end stays where it is for a long list.
    var footerPx by remember { mutableIntStateOf(0) }
    LaunchedEffect(gridState, barPx) {
        snapshotFlow {
            val info = gridState.layoutInfo
            val tabs = info.visibleItemsInfo.firstOrNull { it.key == TABS_KEY }
            val end = info.visibleItemsInfo.firstOrNull { it.key == FOOTER_KEY }
            if (tabs == null || end == null) null else (info.viewportSize.height - barPx.toInt() - (end.offset.y - tabs.offset.y)).coerceAtLeast(0)
        }.collect { needed -> if (needed != null) footerPx = needed }
    }
    fun choose(t: AlbumCategory?) {
        val pinned = tabsPinned
        typeName = t?.name
        // Pinned: the tabs stay where they are and the chosen releases start right under them. Room enough first
        // (worked out exactly once the new releases are laid out), then the scroll.
        if (pinned) {
            footerPx = gridState.layoutInfo.viewportSize.height
            scope.launch {
                // Two frames: the first lists the grid's new items (Popular gone on a type), which moves the heading;
                // the second has its new place.
                repeat(2) { withFrameNanos { } }
                gridState.scrollToItem(headingAt[0])
                gridState.scrollBy(-barPx)
            }
        }
    }

    // With Dynamic colours, only Play takes the picture's colour: Radio, Shuffle and the heart stay
    // as they are, so the row doesn't shout.
    val playColours = rememberPageColours(
        colourOf, pageBackdrop(MaterialTheme.colorScheme.surface, tint), where = "Artist page", tint = tint,
        pending = colourOf == null && pictureId != null,
    )
    HeroPage(
        title = p?.artist?.name ?: "Artist",
        heroHeight = HERO,
        scrolledPx = scrolled,
        onBack = { nav.popBackStack() },
        color = tint,
        pinned = if (tabsPinned) ({
            ReleaseTypeHeading(
                types, type, typeCounts, Modifier.padding(vertical = Space.Tight), ink = androidx.compose.ui.graphics.Color.White,
                trailing = { GridListToggle(releasesGrid, onToggle = { releasesGrid = !releasesGrid }) },
            ) { choose(it) }
        }) else null,
        // How many releases and songs, under the name, not in a band of its own.
        about = about,
        footShade = HERO_NAME_SHADE,
        overlay = {
            // A soft dark band at the foot of the picture, where the name sits at first (HeroPage draws the name, which
            // rides up with the page into the title bar), so it reads on any photo and on a pale placeholder.
            Box(
                Modifier.fillMaxWidth().height(HERO_NAME_BAND).background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(androidx.compose.ui.graphics.Color.Transparent, androidx.compose.ui.graphics.Color.Black.copy(alpha = HERO_NAME_SHADE)),
                    ),
                ),
            )
        },
        image = { modifier ->
            // Navidrome's artist image through its cover endpoint (ND_ARTISTARTPRIORITY), cached and downloaded
            // like every cover (issue #206).
            Cover(artistCover ?: "ar-$id", LARGE_COVER, modifier, RectangleShape)
        },
    ) { cardModifier ->
        if (p == null) {
            Box(Modifier.statusBarsPadding().padding(top = HERO)) { LoadBox(page) { } }
            return@HeroPage
        }
        val groups = p.albums.groupBy { it.category }.toList().sortedBy { it.first.ordinal }
        // All of the page, or only the chosen type's releases.
        val everything = type == null
        // An album in more than one library shows once for each, with the library's name (issue #376).
        val folderNames by loadState("folder-names") { graph.library.folderNames() }
        val versions = versionLabels(p.albums, folderNames.valueOrNull().orEmpty())
        fun albumLine(album: Album) = listOfNotNull(album.year?.toString(), versions[album.id]).joinToString(" · ")

        val shownGroups = onlyReleaseType(groups, type)
        var topExpanded by rememberSaveable(id) { mutableStateOf(false) }

        // The picture's room and the buttons under it (Play among them): no bar over them (issue #1790).
        GridScrollBox(gridState, Modifier.fillMaxSize(), headerItems = 2) {
            LazyVerticalGrid(
                state = gridState,
                // Three across, or one release per row in the list (issue #289).
                columns = GridCells.Fixed(gridColumns()),
                contentPadding = PaddingValues(bottom = bottomBarPadding(Space.Section)),
                modifier = Modifier.fillMaxSize().then(cardModifier),
            ) {
                full { HeroSpacer(HERO) }
                full {
                    // Straight under the picture. As the page scrolls it fades out going up into the picture, rather than
                    // sliding over it to the top.
                    // Gone, it takes no taps: they'd play or open its sheet unseen.
                    var dockHeight by remember { mutableIntStateOf(0) }
                    val dockGone by remember {
                        derivedStateOf { dockAlpha(gridState.layoutInfo.visibleItemsInfo, dockHeight.toFloat()) <= 0f }
                    }
                    Column(
                        Modifier
                            .onSizeChanged { dockHeight = it.height }
                            .graphicsLayer { alpha = dockAlpha(gridState.layoutInfo.visibleItemsInfo, size.height) }
                            .then(if (dockGone) Modifier.takesNoTaps() else Modifier)
                            .padding(start = Space.Page, end = Space.Page, top = Space.Medium),
                    ) {
                        // The dock (style kit › Page buttons): + and the heart on the left, the radio and Shuffle on the right,
                        // Play in the middle; the +'s sheet has Pin to Home, Download, Add to queue and Add to playlist.
                        val playback = rememberListPlayback(playable)
                        var sheet by remember { mutableStateOf(false) }
                        if (sheet) PageActionsSheet(
                            title = p.artist.name,
                            details = about,
                            cover = artistCover ?: "ar-${p.artist.id}",
                            pin = PagePin("artist/${p.artist.id}", p.artist.name, p.artist.picture),
                            // Their own releases download as the artist, so a refresh brings new ones. Credited songs alone
                            // download one by one: the artist's item holds only their own releases.
                            offline = if (p.albums.isEmpty()) null else p.artist.offlineItem().copy(cover = artistCover),
                            songs = playable,
                            onDismiss = { sheet = false },
                            roundCover = true,
                            logTag = "Artist",
                        )
                        ArtistButtons(
                            heart = { FavouriteArtistButton(p.artist, Modifier, MaterialTheme.colorScheme.onSurface, ICON_SIZE) },
                            onPlus = { sheet = true },
                            // The artist's most played songs; then Playback › When the queue ends decides what follows (#1756).
                            onRadio = { launch("${p.artist.name} radio") { graph.radios.artistMostPlayed(p.artist) } },
                            onShuffle = if (playable.isNotEmpty()) ({ graph.player.play(playable, shuffle = true) }) else null,
                            playing = playback.playing,
                            onPlay = if (playable.isNotEmpty()) ({ playback.press { graph.player.play(playable) } }) else null,
                            playColours = playColours,
                            below = Space.Tight,
                        )
                    }
                }

                // No releases of their own: the songs they're on, in place of Popular.
                val theirs = if (p.albums.isEmpty()) playable else emptyList()
                if (theirs.isNotEmpty()) {
                    full {
                        Text(
                            "No releases of their own in your library. These are the songs they're on.",
                            style = TextStyles.Detail,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = Space.Page).testTag("artistNoReleases"),
                        )
                    }
                    full { SectionTitle("Their songs") }
                    itemsIndexed(theirs.take(THEIR_SONGS), key = { i, s -> "theirs-$i-${s.id}" }, span = { _, _ -> GridItemSpan(maxLineSpan) }) { index, song ->
                        SongRow(song = song, onClick = { graph.player.play(theirs, index) })
                    }
                }

                // Popular songs, on All only: a release type shows just its releases.
                val topSongs = top.takeIf { everything && theirs.isEmpty() } ?: emptyList()
                if (everything && top == null && theirs.isEmpty()) {
                    // Keeps the section's place while the first answer comes in, so the page doesn't jump.
                    full { SectionTitle("Popular") }
                    items(TOP_ROWS_SHORT, key = { "top-wait-$it" }, span = { GridItemSpan(maxLineSpan) }) { SongRowPlaceholder() }
                } else if (topSongs.isNotEmpty()) {
                    full { SectionTitle("Popular") }
                    // Three, and "Show more" for up to six (issue #328).
                    itemsIndexed(topSongs.take(topRowsShown(topSongs.size, topExpanded)), key = { i, s -> "top-$i-${s.id}" }, span = { _, _ -> GridItemSpan(maxLineSpan) }) { index, song ->
                        // Fades when Navidrome's list replaces the first one (issue #398), rather than jumping.
                        Box(Modifier.animateItem(fadeInSpec = Motion.medium(), placementSpec = null, fadeOutSpec = Motion.fast())) {
                            SongRow(song = song, onClick = { graph.player.play(topSongs, index) }, leading = "${index + 1}")
                        }
                    }
                    if (topSongs.size > TOP_ROWS_SHORT) {
                        full {
                            TextButton(
                                onClick = { topExpanded = !topExpanded },
                                modifier = Modifier.padding(start = Space.Small).testTag("topSongsMore"),
                            ) { Text(if (topExpanded) "Show less" else "Show more") }
                        }
                    }
                }

                // The releases heading: which type shows, with the grid / list switch. Hidden behind the pinned copy under
                // the title bar once scrolled that far. Its place in the grid: the picture and the buttons, then Popular.
                if (types.isNotEmpty()) {
                    headingAt[0] = 2 + when {
                        !everything || theirs.isNotEmpty() -> 0
                        top == null -> 1 + TOP_ROWS_SHORT
                        topSongs.isEmpty() -> 0
                        else -> 1 + topRowsShown(topSongs.size, topExpanded) + if (topSongs.size > TOP_ROWS_SHORT) 1 else 0
                    }
                    item(key = TABS_KEY, span = { GridItemSpan(maxLineSpan) }) {
                        ReleaseTypeHeading(
                            types, type, typeCounts,
                            Modifier.alpha(if (tabsPinned) 0f else 1f).padding(top = SECTION_GAP, bottom = Space.Small),
                            trailing = { GridListToggle(releasesGrid, onToggle = { releasesGrid = !releasesGrid }) },
                        ) { choose(it) }
                    }
                }

                // Discography by release type: Albums, EPs, Singles, Live, Compilations, DJ-mixes… Under the heading, each
                // type has its own title on All releases; one type alone needs none (the heading names it).
                shownGroups.forEachIndexed { i, (category, albums) ->
                    if (types.isEmpty()) {
                        full {
                            Row(verticalAlignment = Alignment.Bottom) {
                                SectionTitle(if (albums.size == 1) category.single else category.plural, Modifier.weight(1f), top = SECTION_GAP)
                                // The grid / list switch beside the first heading (issue #289).
                                if (i == 0) GridListToggle(releasesGrid, onToggle = { releasesGrid = !releasesGrid }, modifier = Modifier.padding(end = Space.Tight))
                            }
                        }
                    } else if (everything) {
                        full { SectionTitle(if (albums.size == 1) category.single else category.plural, top = if (i == 0) Space.Small else SECTION_GAP) }
                    }
                    releaseItems(albums, releasesGrid) { album ->
                        if (releasesGrid) {
                            AlbumTile(
                                name = album.name,
                                subtitle = albumLine(album),
                                coverArt = album.coverArt,
                                onClick = { nav.navigate("album/${album.id}") },
                                modifier = Modifier.padding(horizontal = Space.Tight),
                            )
                        } else {
                            MediaRow(album.name, albumLine(album), album.coverArt, onClick = { nav.navigate("album/${album.id}") })
                        }
                    }
                }

                // Albums by others they're credited on: a row here, all of them on their own page.
                val appearsOn = others.valueOrNull().orEmpty().takeIf { everything }.orEmpty()
                if (appearsOn.isNotEmpty()) {
                    full { AppearsOnTitle { nav.navigate("artist/${p.artist.id}/appears-on") } }
                    full {
                        LazyRow(contentPadding = PaddingValues(horizontal = Space.Medium), horizontalArrangement = Arrangement.spacedBy(Space.Tight)) {
                            items(appearsOn.take(APPEARS_ON_ROW), key = { "appears-${it.id}" }) { album ->
                                AlbumTile(
                                    name = album.name,
                                    subtitle = album.artist,
                                    coverArt = album.coverArt,
                                    onClick = { nav.navigate("album/${album.id}") },
                                    modifier = Modifier.width(150.dp),
                                )
                            }
                        }
                    }
                }

                if (everything) artistInfo?.biography?.let { bio -> full { Biography(bio) } }

                val similar = if (!everything) emptyList() else SimilarPlugin.mergeArtists(p.artist.name, soundsAlike.valueOrNull().orEmpty(), artistInfo?.similar.orEmpty())
                if (similar.isNotEmpty()) {
                    full { SectionTitle("Fans also like") }
                    full { SimilarRow(similar, nav) }
                }
                // The room that lets the tabs reach the title bar (footerPx).
                item(key = FOOTER_KEY, span = { GridItemSpan(maxLineSpan) }) {
                    Spacer(Modifier.fillMaxWidth().height(with(density) { footerPx.toDp() }).testTag("artistPageEnd"))
                }
            }
        }
    }
}

private const val APPEARS_ON_ROW = 20

/** "Appears on" with an arrow; tapping it opens every album the artist appears on. */
@Composable
private fun AppearsOnTitle(onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(end = Space.Medium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SectionTitle("Appears on", Modifier.weight(1f))
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            "Show all",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Space.Medium),
        )
    }
}

/** Every album the artist appears on without being its album artist, newest first. */
@Composable
fun AppearsOnScreen(nav: NavController, id: String) {
    val graph = LocalGraph.current
    val page by loadState(id) {
        val artist = artistPage(graph, id)
        artist.artist to appearsOnOf(graph, artist)
    }
    val loaded = page.valueOrNull()
    Screen(title = loaded?.first?.name?.let { "$it appears on" } ?: "Appears on", nav = nav) { padding ->
        LoadBox(page, Modifier.padding(padding)) { (_, albums) ->
          Box {
            if (albums.isEmpty()) {
                Text(
                    "No albums by other artists yet.",
                    style = TextStyles.Detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(Space.Page),
                )
            } else {
                // A grid of three or a list (issue #289).
                AlbumsGridOrList(albums, page = "appears-on", onOpen = { nav.navigate("album/${it.id}") }, modifier = Modifier.fillMaxSize())
            }
          }
        }
    }
}

private fun LazyGridScope.full(content: @Composable () -> Unit) {
    item(span = { GridItemSpan(maxLineSpan) }) { content() }
}

/**
 * One release type's releases in the artist page's grid: a tile each ([grid]), or one to a row in the list (issue #289).
 *
 * [grid] is a plain value, read while the page's rows are listed, never the switch's state read inside `span`: the
 * grid remembers which releases start its rows, and only works that out again when the rows are listed again.
 * Switched while it still held the list's rows, it put one release in two rows at once on the
 * way back up the page and Siansa closed ("Place was called on a node which was placed already").
 */
internal fun LazyGridScope.releaseItems(albums: List<Album>, grid: Boolean, content: @Composable (Album) -> Unit) {
    items(albums, key = { "album-${it.id}" }, span = { if (grid) GridItemSpan(1) else GridItemSpan(maxLineSpan) }) { content(it) }
}

/** The popular songs to show: the ones already showing stay (issue #440); [fresh] only fills an empty list. */
internal fun keepFirstShown(showing: List<Song>?, fresh: List<Song>): List<Song> =
    if (!showing.isNullOrEmpty()) showing else fresh

/** Popular songs shown on an artist's page, and with Show more (issue #328). */
private const val TOP_ROWS_SHORT = 3
private const val TOP_ROWS_MORE = 6

/** How many popular songs show: three, or up to six once Show more is tapped. */
internal fun topRowsShown(available: Int, expanded: Boolean): Int = minOf(available, if (expanded) TOP_ROWS_MORE else TOP_ROWS_SHORT)

/** A grey stand-in the size of a song row, shown while popular songs load. */
@Composable
private fun SongRowPlaceholder() {
    val shade = MaterialTheme.colorScheme.surfaceVariant
    Row(
        Modifier.fillMaxWidth().height(60.dp).padding(start = Space.Page, end = Space.Page),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(Space.Large))
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(Corner.Piece)).background(shade))
        Spacer(Modifier.width(Space.Medium))
        Column(Modifier.weight(1f)) {
            Box(Modifier.fillMaxWidth(0.6f).height(14.dp).clip(RoundedCornerShape(Corner.Piece)).background(shade))
            Spacer(Modifier.height(Space.Small))
            Box(Modifier.fillMaxWidth(0.4f).height(10.dp).clip(RoundedCornerShape(Corner.Piece)).background(shade))
        }
    }
}

@Composable
private fun Biography(text: String) {
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = Space.Page).animateContentSize(Motion.medium())) {
        Text(
            "About",
            style = TextStyles.Title,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = Space.Section, bottom = Space.Medium),
        )
        Text(
            text,
            style = TextStyles.Detail,
            maxLines = if (expanded) Int.MAX_VALUE else 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clickable { expanded = !expanded },
        )
        if (text.length > 240) {
            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Show less" else "Read more") }
        }
    }
}

@Composable
private fun SimilarRow(similar: List<SimilarArtist>, nav: NavController) {
    val graph = LocalGraph.current
    // Prefer the artist as synced on the phone; Navidrome only lists artists you have.
    val matched by loadState(similar) {
        similar.map { a -> a to (a.id?.let { graph.library.artist(it) } ?: graph.library.artistByName(a.name)) }
    }
    // Their photos as their own pages have them: Navidrome finds an artist's photo when they're looked up (ArtistPhotos,
    // once a run each); Cover shows the new ones as they come.
    LaunchedEffect(matched.valueOrNull()) {
        matched.valueOrNull()?.mapNotNull { it.second }?.let { graph.artistPhotos.refresh(it) }
    }
    LazyRow(contentPadding = PaddingValues(horizontal = Space.Medium), horizontalArrangement = Arrangement.spacedBy(Space.Tight)) {
        items(matched.valueOrNull() ?: similar.map { it to null }, key = { it.first.id ?: it.first.name }) { (artist, local) ->
            val target = local?.id ?: artist.id
            Column(
                Modifier
                    .width(110.dp)
                    .clickable(enabled = target != null) { target?.let { nav.navigate("artist/$it") } }
                    .padding(Space.Tight),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // In the library: Navidrome's artist image through its cover endpoint (issue #206). Not in the
                // library: only the picture the similar-artists list links to.
                val coverId = local?.let { it.coverArt ?: "ar-${it.id}" } ?: artist.id?.let { artist.coverArt ?: "ar-$it" }
                val photo = if (coverId == null) artist.imageUrl else null
                if (photo != null) {
                    AsyncImage(
                        model = photo,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(96.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                } else {
                    Cover(coverId, 150, Modifier.size(96.dp), CircleShape)
                }
                Spacer(Modifier.height(Space.Tight))
                Text(artist.name, style = TextStyles.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * The artist page's buttons, as every page's ([PlayDock], style kit › Page buttons): + (its sheet) and the heart to make
 * the artist a favourite (issue #397) on the left, the radio and Shuffle on the right, Play in the middle. Without
 * songs, no Shuffle and no Play: the bar has no bump. With Dynamic colours, only Play takes the picture's colours
 * ([playColours]); the rest are the page's text colour, and the heart is red only for a favourite.
 */
@Composable
internal fun ArtistButtons(
    heart: @Composable () -> Unit,
    onPlus: () -> Unit,
    onRadio: () -> Unit,
    onShuffle: (() -> Unit)?,
    playing: Boolean,
    onPlay: (() -> Unit)?,
    playColours: DynamicColours? = null,
    below: Dp = Space.BelowPlayButton,
) {
    val plain = MaterialTheme.colorScheme.onSurface
    PlayDock(
        onPlus = onPlus,
        heart = heart,
        similar = {
            IconButton(onClick = onRadio, modifier = Modifier.testTag("artistRadio")) {
                Icon(SiansaIcons.ArtistRadio, "Radio", tint = plain, modifier = Modifier.size(ICON_SIZE))
            }
        },
        onShuffle = onShuffle,
        play = onPlay?.let { play ->
            {
                WithAccent(playColours?.controls, playColours?.onControls) {
                    BigPlayButton(enabled = true, playing = playing, onPlay = play)
                }
            }
        },
        below = below,
    )
}

/**
 * How much of the artist's buttons shows, from where their row's top is ([top], null once scrolled off) and where it
 * rests, under the picture ([restPx]): all of it at rest, less as it goes up into the picture, gone once it has gone up
 * [DOCK_FADE_SPAN] times its own [height].
 */
internal fun dockFade(top: Int?, restPx: Float, height: Float): Float {
    if (top == null) return 0f
    if (height <= 0f) return 1f
    return (1f - (restPx - top) / (height * DOCK_FADE_SPAN)).coerceIn(0f, 1f)
}

/** [dockFade] for the grid's items as they are: the buttons are its second item, under the picture's room (the first). */
private fun dockAlpha(seen: List<androidx.compose.foundation.lazy.grid.LazyGridItemInfo>, height: Float): Float {
    val rest = seen.firstOrNull { it.index == 0 }?.size?.height ?: return 0f
    return dockFade(seen.firstOrNull { it.index == 1 }?.offset?.y, rest.toFloat(), height)
}

/** Every touch stops here, before what's inside sees it, and TalkBack skips it: for controls faded out of sight. */
private fun Modifier.takesNoTaps(): Modifier = this
    .clearAndSetSemantics { }
    .pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }

/** How far, in its own heights, the artist's buttons go up into the picture while fading out. */
internal const val DOCK_FADE_SPAN = 1.5f

