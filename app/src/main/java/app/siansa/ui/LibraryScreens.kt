package app.siansa.ui

import app.siansa.net.soundReady
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.graphicsLayer
import app.siansa.data.isFavouriteAlbum
import app.siansa.data.Album
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.LocalContentColor
import app.siansa.data.extraArtists
import app.siansa.data.normalizeKey
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.siansa.mix.MixGenerator
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.AppGraph
import app.siansa.data.AlbumCategory
import app.siansa.data.AlbumDetail
import app.siansa.data.category
import app.siansa.net.AlbumInfo
import app.siansa.data.Playlist
import app.siansa.data.PlaylistDetail
import app.siansa.data.LocalPlaylists
import app.siansa.data.PlaylistEditor
import app.siansa.data.toPlaylist
import app.siansa.data.ListSort
import app.siansa.data.Song
import app.siansa.data.SongFactsCache
import app.siansa.data.sortSongs
import app.siansa.offline.OfflineItem
import app.siansa.offline.OfflineKind
import app.siansa.offline.likedOfflineItem
import app.siansa.offline.offlineItem
import app.siansa.log.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import app.siansa.data.favouriteArtistList
import app.siansa.data.Artist
import app.siansa.data.PickUps

/**
 * The liked songs, as the Liked songs page shows them (and the TV app, issue #860): the server's list, as the library has
 * them, or the phone's own when the server can't be reached. Songs liked just now are at the top even before the server
 * lists them, unliked ones are gone, and the rest are newest liked first.
 */
suspend fun likedSongs(graph: app.siansa.AppGraph): List<Song> {
    val server = runCatching { graph.source.starredSongs() }.getOrElse { return likedOnPhone(graph) ?: throw it }
    graph.library.setLiked(server)
    val local = graph.library.songs(server.map { it.id }).associateBy { it.id }
    return newestLiked(graph, graph.library.keepSyncedSongs(server.map { local[it.id] ?: it }, "Liked songs"))
}

/** The liked songs as the phone has them, there at once and without a connection; null before the first sync. */
suspend fun likedOnPhone(graph: app.siansa.AppGraph): List<Song>? =
    if (graph.library.isSynced) newestLiked(graph, graph.library.likedSongs()) else null

/** With what was liked and unliked here since; by title where the server doesn't say when (Emby and Jellyfin). */
private fun newestLiked(graph: app.siansa.AppGraph, songs: List<Song>): List<Song> =
    graph.favorites.mergeLiked(songs).sortedWith(compareByDescending<Song> { SongFactsCache[it.id]?.likedAt ?: 0L }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title })

/** Songs with a heart, newest first as Navidrome lists them. */
@Composable
fun LikedScreen(nav: NavController) {
    val graph = LocalGraph.current
    val changes by graph.favorites.changes.collectAsStateWithLifecycle()
    // Navidrome is asked again once it has saved a change, not only when the heart is tapped (issue #250).
    val saved by graph.favorites.saved.collectAsStateWithLifecycle()
    var sort by remember { mutableStateOf(graph.listSort.get("liked")) }
    val heard by loadState("heard-at" to saved) { lastHeard(graph) }
    val loaded by pageState("liked", "songs", changes to saved, onPhone = { likedOnPhone(graph) }) { likedSongs(graph) }
    val songs = when (val l = loaded) {
        is Load.Ok -> {
            // Right from the first frame: what the page showed last, with the hearts changed since.
            val liked = remember(l, changes) { graph.favorites.mergeLiked(l.value) }
            Load.Ok(sortSongs(liked, sort, { it }, { SongFactsCache[it] }, { heard.valueOrNull()?.get(it) }))
        }
        else -> l
    }
    val heart = LikedGradient
    CollectionPage(
        nav = nav,
        title = "Liked songs",
        color = CoverPaint.page(heart.first),
        songs = songs.valueOrNull(),
        error = (songs as? Load.Err)?.message,
        cover = { m ->
            Box(m.clip(glassPieceShape).background(Brush.linearGradient(listOf(heart.first, heart.second))), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Favorite, null, tint = Color.White, modifier = Modifier.size(72.dp))  // icon: exact
            }
        },
        header = {
            CollectionByline(null, null, null, songs.valueOrNull()?.let { "${it.size} songs" }.orEmpty())
        },
        aboveList = { SongSortPicker(sort, defaultLabel = "Recently liked") { sort = it; graph.listSort.set("liked", it) } },
        offline = remember { likedOfflineItem() },
        // The quick-scroll handle says the letter or month of the order shown; liked first by when (beta testers #24).
        scrollLabel = { _, song ->
            FastScroll.songLabel(sort, song, SongFactsCache[song.id], heard.valueOrNull()?.get(song.id))
                ?: FastScroll.monthLabel(SongFactsCache[song.id]?.likedAt ?: 0L, "Just now")
        },
    )
}

/** A Navidrome playlist, with songs matched to the synced library; yours can be renamed, changed and deleted. */
@Composable
fun PlaylistScreen(nav: NavController, id: String) {
    val graph = LocalGraph.current
    val launcher = rememberPlayLauncher()
    val scope = rememberCoroutineScope()
    // Bumped after each change, to load the playlist again.
    var version by remember { mutableIntStateOf(0) }
    var removing by remember { mutableStateOf(false) }
    val onPhone = LocalPlaylists.isLocal(id)
    // A server playlist opens at once from the copy on the phone, while the server is asked whether it changed
    // (beta #18: playlists the server rewrites every hour). [checking] turns the cog in the title bar.
    var checking by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf(false) }
    // While it loads again after a change, the page keeps showing the playlist as it was.
    val route = "playlist/$id"
    val detail by pageState(route, "songs", version) {
        val remote = if (onPhone) {
            val local = graph.localPlaylists.get(id) ?: throw IllegalStateException("This playlist isn't on this phone any more")
            PlaylistDetail(local.toPlaylist(), local.songs)
        } else try {
            // First the copy kept on the phone (issue #251), or the server when there's none. After the check
            // found a change, the copy it just kept; after a change made here ([version]), the server again.
            when {
                version == 0 || checked -> graph.playlistCache.kept(id) ?: graph.playlistCache.get(id, force = true)
                else -> graph.playlistCache.get(id, force = true)
            }
        } catch (e: Exception) {
            // Without a connection, a downloaded playlist still opens with its songs on the phone.
            val key = OfflineItem.key(OfflineKind.PLAYLIST, id)
            val item = graph.downloads.list.value.items.firstOrNull { it.key == key } ?: throw e
            PlaylistDetail(Playlist(id, item.name, coverArt = item.cover, owner = item.subtitle), graph.downloads.songsOf(key).orEmpty())
        }
        val local = graph.library.songs(remote.songs.map { it.id }).associateBy { it.id }
        remote.copy(songs = remote.songs.map { local[it.id] ?: it })
    }
    LaunchedEffect(id) {
        if (onPhone) return@LaunchedEffect
        val before = graph.playlistCache.kept(id) ?: return@LaunchedEffect // none kept: it was just read from the server
        checking = true
        val fresh = runCatching { graph.playlistCache.refresh(id) }.getOrNull()
        checking = false
        if (fresh != null && playlistChanged(before, fresh)) {
            AppLog.i("Playlist", "Playlist $id changed on the server: ${before.songs.size} → ${fresh.songs.size} songs")
            checked = true
            version++
        }
    }
    val d = detail.valueOrNull()
    // The playlist itself comes first, as the list of playlists has it: its name and cover are there before its songs.
    val listed by pageState(route, "head") {
        if (onPhone) graph.localPlaylists.get(id)?.toPlaylist() else graph.library.playlists().firstOrNull { it.id == id }
    }
    val playlist = d?.playlist ?: listed.valueOrNull()
    var sort by remember { mutableStateOf(graph.listSort.get("playlist")) }
    val heard by loadState("heard-at-playlist") { lastHeard(graph) }
    // The playlist's positions in the order shown, so "Remove" still removes the right one when sorted.
    val order = remember(d, sort, heard) {
        d?.let { pl -> sortSongs(pl.songs.indices.toList(), sort, { pl.songs[it] }, { SongFactsCache[it] }, { heard.valueOrNull()?.get(it) }) }
    }
    val editable = d != null && PlaylistEditor.canEdit(d.playlist, graph.settings.current.navidromeUser)
    val removeFromPlaylist: @Composable (Int, Song, () -> Unit) -> Unit = { index, song, close ->
        SongCardLine(Icons.Rounded.RemoveCircleOutline, "Remove from this playlist", "playlistRemoveSong", close) {
            // Positions are only right for the playlist as Navidrome has it now, not while it loads again.
            val loaded = detail.valueOrNull()?.playlist
            if (loaded == null || removing) launcher.notify("One moment, the playlist is still loading")
            else {
                removing = true
                scope.launch {
                    graph.playlists.remove(loaded.id, order?.getOrNull(index) ?: index)
                        .onSuccess { launcher.notify("Removed ${song.title}"); version++ }
                        .onFailure { launcher.notify(it.message?.takeIf { m -> m.isNotBlank() } ?: "Couldn't remove it") }
                    removing = false
                }
            }
        }
    }
    CollectionPage(
        nav = nav,
        title = pageTitle(playlist?.name, detail, "Playlist"),
        color = rememberCoverColor(playlist?.coverArt),
        // Its buttons in the cover's colour, with Dynamic colours on pages (issue #1028).
        coverId = playlist?.coverArt,
        songs = d?.let { pl -> order?.map { pl.songs[it] } ?: pl.songs },
        error = (detail as? Load.Err)?.message,
        cover = { m -> PageCover(playlist?.coverArt, known = playlist != null || detail is Load.Err, m) },
        header = {
            playlist?.comment?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = TextStyles.Detail, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = headAlign())
                Spacer(Modifier.height(Space.Small))
            }
            CollectionByline(
                if (onPhone) "On this phone" else playlist?.owner,
                null,
                null,
                when {
                    d != null -> "Playlist · ${d.songs.size} songs · ${formatDuration(d.songs.sumOf { it.durationSec.toLong() })}"
                    playlist != null -> "Playlist · ${playlist.songCount} songs · ${formatDuration(playlist.durationSec.toLong())}"
                    else -> ""
                },
            )
        },
        // The sort is the list's: under the dock, at the left, over the songs.
        aboveList = { SongSortPicker(sort, defaultLabel = "Playlist order") { sort = it; graph.listSort.set("playlist", it) } },
        // A phone playlist's songs download one by one (from their ⋮ menu); Downloads keeps Navidrome's playlists.
        offline = if (onPhone) null else d?.playlist?.offlineItem(),
        actions = {
            if (checking) CheckingCog()
            if (d != null) {
                PlaylistMenuButton(d.playlist, editable, notify = launcher::notify, onChanged = { version++ }, onDeleted = { nav.popBackStack() }, onMoved = { made ->
                    nav.popBackStack()
                    made?.let { nav.navigate("playlist/${it.id}") }
                })
            }
        },
        songMenu = if (editable) removeFromPlaylist else null,
        scrollLabel = { _, song -> FastScroll.songLabel(sort, song, SongFactsCache[song.id], heard.valueOrNull()?.get(song.id)) },
    )
}

@Composable
fun SyncPrompt(nav: NavController) {
    val graph = LocalGraph.current
    Column(
        Modifier.fillMaxWidth().padding(Space.Large),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.Medium),
    ) {
        Text("Your library isn't on the phone yet", style = TextStyles.Heading, textAlign = TextAlign.Center)
        Text(
            "Sync it once to browse albums and artists. You choose which libraries on your server to include (Settings › Your server, under your server).",
            style = TextStyles.Detail,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = {
            graph.sync.start()
            nav.navigate("sync")
        }) {
            Icon(Icons.Rounded.Sync, null)
            Spacer(Modifier.width(Space.Small))
            Text("Sync library")
        }
    }
}

/**
 * An album from the synced library (all merged copies together), or straight from Navidrome before a
 * sync, with the cover's colour behind the header.
 */
@Composable
fun AlbumScreen(nav: NavController, id: String) {
    val graph = LocalGraph.current
    // An album artist that's several artists in one name offers each of them (issue #359).
    val openArtists = rememberArtistsOpener()
    val route = "album/$id"
    val detail by pageState(route, "songs") {
        val album = graph.library.album(id)
        val songs = album?.let { graph.library.songsOf(it) }.orEmpty()
        if (album != null && songs.isNotEmpty()) AlbumDetail(album, songs) else graph.source.album(id).also { ServerAlbums.put(id, it) }
    }
    val d = detail.valueOrNull()
    // The album itself comes first: its name, cover and artist are there before its songs have been read.
    val head by pageState(route, "head") {
        val found = graph.library.album(id) ?: snapshotFlow { detail.valueOrNull() }.filterNotNull().first().album
        AlbumHead(found, found.artistId?.let { graph.library.artist(it)?.coverArt })
    }
    val album = d?.album ?: head.valueOrNull()?.album
    // Disc titles, the version, original year, labels and genres aren't kept in the synced library: ask the
    // server once (issue #504). Without them (offline, older server) discs are "Disc 1", "Disc 2"…
    val serverAlbum by pageState(route, "server", d) { d?.let { serverAlbumOf(graph, it) } ?: graph.shownPages.of<AlbumDetail>(route, "server") }
    val fromServer = serverAlbum.valueOrNull()
    // Library artists by name, so a name like "Chase & Status" isn't split into two artists.
    val knownArtists by pageState("library", "artist-names") { graph.library.artists().map { normalizeKey(it.name) }.toSet() }
    // Where you stopped on an album you were listening to, from this phone's plays (issue #367). Not while
    // a song of it is the one playing: that one is marked already.
    val player by graph.player.state.collectAsStateWithLifecycle()
    val playingId = player.current?.id
    val pickUp by loadState(d to playingId) { d?.let { PickUps.find(it.songs, graph.history.all(), System.currentTimeMillis()) } }
    val pick = pickUp.valueOrNull()?.takeIf { d != null && d.songs.none { it.id == playingId } }
    // Your rating of the album (issue #1334), as the server has it, for its sheet.
    LaunchedEffect(fromServer?.album?.id, fromServer?.album?.userRating) {
        fromServer?.album?.let { graph.ratings.learn(it.id, it.userRating) }
    }
    // Clear all images: every picture kept of the album, its songs' own and its shortcut's included,
    // cleared and fetched fresh, here, in Shortcuts, recent plays and the mini player. From the cover held, or ⊕.
    val coverLoader = coil3.SingletonImageLoader.get(LocalContext.current)
    val pageSnack = LocalSnack.current
    val pageScope = rememberCoroutineScope()
    val clearImages: (() -> Unit)? = d?.let { album ->
        {
            val standIn = album.album.id.takeIf { graph.settings.current.sourceKind.albumIdIsCover }
            graph.scope.launch {
                AppLog.i("Covers", "Clearing the pictures of album ${album.album.id}")
                // Its shortcut's cover too, which may be from before the picture changed; it shows the album's own after.
                val shortcut = graph.recentPlays.refreshCover("album/${album.album.id}", album.album.coverArt)
                val ids = albumCoverIds(album.album, album.songs, standIn) + shortcut
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.siansa.covers.CoverCache.clearAll(coverLoader, ids) }
            }
            pageScope.launch { pageSnack.showSnackbar("Album images cleared. Getting them again.") }
        }
    }
    // The album's + (issue #1331): its sheet, with Pin to Home, its download, the queue, playlists, your rating and its
    // images (style kit › Page buttons).
    var albumSheet by remember { mutableStateOf(false) }
    val albumRoute = remember(nav.currentBackStackEntry) { nav.currentBackStackEntry?.let { routeOf(it.destination.route, it.arguments) } }
    if (albumSheet && d != null) {
        val album = fromServer?.album ?: d.album
        AlbumActionsSheet(album, d.songs, clearImages, pin = albumRoute?.let { PagePin(it, album.name, album.coverArt) }) { albumSheet = false }
    }
    val download = rememberAlbumDownload(d?.album, d?.songs)
    CollectionPage(
        // An album slides to its DJ mix only with AudioMuse, as similar albums (issue #965).
        nav = nav,
        title = pageTitle(album?.name, detail, "Album"),
        color = rememberCoverColor(album?.coverArt),
        coverId = album?.coverArt,
        songs = d?.songs,
        error = (detail as? Load.Err)?.message,
        numbered = true,
        discTitles = fromServer?.discTitles ?: d?.discTitles.orEmpty(),
        showCovers = false,
        // Only artists beyond the album's own, as Navidrome's artist tags list them.
        subtitleOf = album?.let { own ->
            val known = knownArtists.valueOrNull().orEmpty()
            val subtitle: (Song) -> String? = { song -> extraArtists(song, own.artistId, own.artist) { normalizeKey(it) in known } }
            subtitle
        },
        cover = { m ->
            // The album's id stands in for a missing cover only where that works (issue #792).
            val standIn = album?.id?.takeIf { graph.settings.current.sourceKind.albumIdIsCover }
            // Held: a card with what can be done with the cover (25 Nov: it stays, beside
            // the same in the album's ⊕).
            val buzz = rememberBuzz()
            var coverCard by remember { mutableStateOf(false) }
            val held = d?.let {
                val open = {
                    buzz.hold()
                    coverCard = true
                }
                Modifier
                    .pointerInput(it.album.id) { detectTapGestures(onLongPress = { open() }) }
                    .semantics { onLongClick(label = "Album cover options") { open(); true } }
            } ?: Modifier
            if (coverCard && d != null && clearImages != null) AlbumCoverSheet(d.album.name, onDismiss = { coverCard = false }, onClearImages = clearImages)
            if (album == null && detail !is Load.Err) Box(m) else BigCover(album?.coverArt, album?.coverArt ?: standIn, m.then(held), glassPieceShape)
        },
        header = {
            // Its lines have their room before they're known, so the buttons under them stay where they are.
            if (album == null) CollectionBylineRoom() else {
                CollectionByline(
                    album.artist,
                    head.valueOrNull()?.artistCover,
                    album.artistId?.let { artistId ->
                        { openArtists { albumArtistsOf(graph, album, fromServer?.album?.artists.orEmpty().ifEmpty { album.artists }, artistId) } }
                    },
                    albumHeadline(album, fromServer?.info ?: d?.info ?: AlbumInfo()),
                    // Where Play carries on, in the details line, and the download's state since
                    // Download went into the ⊕ (issue #1331).
                    note = listOfNotNull(
                        pick?.let { "Continue from ${PickUps.trackLabel(d?.songs.orEmpty(), it.continueIndex)}" },
                        download?.let { downloadNote(it) },
                    ).joinToString(" · ").ifEmpty { null },
                )
            }
        },
        lastPlayed = pick?.let { it.lastIndex to "Last played · ${PickUps.whenLabel(it.at)}" },
        // The album's own bar, and Play continuing where you stopped (issue #965; was "Continue from", #367).
        resume = d?.let { album -> pick?.let { PlayResume(it.continueIndex, PickUps.trackLabel(album.songs, it.continueIndex)) } },
        offline = album?.offlineItem(),
        // A heart for favourite albums, starred in Navidrome (issue #275): beside Play on the dock.
        rowExtras = { album?.let { FavouriteAlbumButton(it) } },
        onAlbumPlus = if (d != null) ({ albumSheet = true }) else null,
        // "Find similar albums" beside Shuffle (issue #228), through any of its songs; needs AudioMuse.
        onSimilar = d?.songs?.firstOrNull()?.id?.takeIf { graph.settings.current.soundReady }?.let { id -> { nav.openSimilarAlbums(id) } },
        // Genres, labels, the version and the length at the foot of the page (#558).
        footer = {
            if (d != null) item(key = "album-foot") {
                AlbumFootSection(albumFoot(d.album, fromServer?.info ?: d.info, d.songs.size, formatDuration(d.songs.sumOf { it.durationSec.toLong() })), nav)
            }
        },
    )
}

/** An album and its artist's photo: what the top of its page shows, there before its songs have been read. */
private data class AlbumHead(val album: Album, val artistCover: String?)

/** A page's cover at its full size; nothing yet while what it's of isn't [known], where the note of a missing cover flashed. */
@Composable
private fun PageCover(cover: String?, known: Boolean, modifier: Modifier) {
    if (known) Cover(cover, LARGE_COVER, modifier, glassPieceShape) else Box(modifier)
}

/**
 * Every cover id an album's pictures are kept under: its own, the one the app makes from its id, the stand-in id the
 * page shows when it has none, and each song's own (a disc's or a track's).
 */
internal fun albumCoverIds(album: Album, songs: List<Song>, standIn: String? = null): List<String> =
    (listOfNotNull(album.coverArt, standIn, "al-${album.id}") + songs.mapNotNull { it.coverArt }).filter { it.isNotBlank() }.distinct()

/**
 * The album as the server has it, for what the synced library doesn't keep: disc titles, its version, the year
 * it first came out, labels, every genre (issue #504). Asked once per album while the app runs; null offline
 * or when the server can't be reached, and the page shows what the library has.
 */
private suspend fun serverAlbumOf(graph: AppGraph, detail: AlbumDetail): AlbumDetail? {
    val id = detail.album.id
    ServerAlbums.get(id)?.let { return it }
    if (graph.connection.current.offline) return null
    return try {
        graph.source.album(id).also {
            ServerAlbums.put(id, it)
            AppLog.d("Album", "From the server: ${it.discTitles.size} disc titles, ${it.info}")
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppLog.w("Album", "Album details not loaded: ${e.message}")
        null
    }
}

/** Albums as the server last gave them, the most recent few. */
private object ServerAlbums {
    private const val KEEP = 40
    private val map = object : LinkedHashMap<String, AlbumDetail>(KEEP, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, AlbumDetail>?) = size > KEEP
    }

    @Synchronized fun get(id: String): AlbumDetail? = map[id]

    @Synchronized fun put(id: String, detail: AlbumDetail) {
        map[id] = detail
    }
}

/**
 * The line under an album's artist (#558): its type and year only ("Album · 2011", "Album · 1977 · reissued 2013").
 * Genres, labels, the version and the length are at the foot of the page.
 */
fun albumHeadline(album: Album, info: AlbumInfo): String {
    val year = when {
        info.originalYear != null && album.year != null && info.originalYear < album.year -> "${info.originalYear} · reissued ${album.year}"
        else -> (album.year ?: info.originalYear)?.toString()
    }
    return listOfNotNull(album.category.single, year).joinToString(" · ")
}

/** What the foot of an album's page lists (#558): its genres and labels (each opens its albums), version, length. */
data class AlbumFoot(val genres: List<String>, val labels: List<String>, val version: String?, val length: String)

fun albumFoot(album: Album, info: AlbumInfo, songCount: Int, length: String): AlbumFoot = AlbumFoot(
    genres = info.genres.ifEmpty { listOfNotNull(album.genre?.trim()?.takeIf { it.isNotEmpty() }) },
    labels = info.labels.ifEmpty { album.labels },
    version = info.version,
    length = "$songCount ${if (songCount == 1) "song" else "songs"} · $length",
)

@Composable
fun MixScreen(nav: NavController, id: String) {
    val graph = LocalGraph.current
    // Bumped when On repeat changed on the server, to show it again (issue #495).
    var version by remember { mutableIntStateOf(0) }
    var checking by remember { mutableStateOf(false) }
    val mix by loadState(id to version) { graph.mixes.get(id) ?: throw IllegalStateException("This mix is no longer saved") }
    // Today's On repeat opens at once from the phone, then asks the server what you played most in the last 30
    // days, like a playlist (issue #495); the cog turns while it does.
    LaunchedEffect(id) {
        val shown = graph.mixes.get(id) ?: return@LaunchedEffect
        if (shown.selectorId != MixGenerator.Personal.REPEAT.id || shown.date != java.time.LocalDate.now().toString()) return@LaunchedEffect
        checking = true
        val fresh = runCatching { graph.generator.ensurePersonal(MixGenerator.Personal.REPEAT, force = true) }.getOrNull()
        checking = false
        if (fresh != null && fresh.songs.map { it.id } != shown.songs.map { it.id }) {
            AppLog.i("Mix", "On repeat changed: ${shown.songs.size} → ${fresh.songs.size} songs")
            version++
        }
    }
    // The mix as last shown while it loads again (issue #1622): the page has its colours in its first frame, coming back to it.
    // Only while it loads: a mix that's gone shows its error alone, with nothing to play or pin.
    val m = mix.valueOrNull()?.also { ShownMixes.keep(it) } ?: if (mix is Load.Err) null else ShownMixes.of(id)
    if (mix is Load.Err) SideEffect { ShownMixes.forget(id) }
    // Painted in its cover's colour when it shows the one Siansa Beats drew, as an album's page is (issue #1597). Known
    // from the page's id, not the loaded mix, so it's there from the first frame.
    val drawn = mixPageCover(MixPictures.of(id))
    val drawnColour = rememberCoverColor(drawn)
    CollectionPage(
        nav = nav,
        title = pageTitle(m?.title, mix, "Mix"),
        // The colour of the picture it shows, by the picture's own rule (issue #1672).
        color = remember(m, drawn, drawnColour) { mixPageColour(m, id, if (drawn != null) drawnColour else null, mosaic = MixPictures.of(id) == null) },
        songs = m?.songs,
        error = (mix as? Load.Err)?.message,
        cover = { mod -> if (m != null) MixPagePicture(m, mod) else Box(mod) },
        saveAsPlaylist = true,
        // Pinned by its kind: Rediscover, On repeat, New for you… open the newest one.
        pinRoute = m?.let { app.siansa.data.shortcutRoute("mix/${it.id}", it.selectorId) } ?: "",
        actions = { if (checking) CheckingCog() },
        header = {
            if (m != null) {
                if (m.description.isNotBlank()) {
                    Text(m.description, style = TextStyles.Detail, textAlign = headAlign())
                    Spacer(Modifier.height(Space.Small))
                }
                // Mixes from your listening (On repeat) have no sound search to name.
                CollectionByline(null, null, null, "Made for ${app.siansa.net.BeatsMixes.madeFor(m.selectorId) ?: "you"} · ${m.songs.size} songs" + if (m.query.isNotBlank()) " · sound search: ${m.query}" else "")
            }
        },
    )
}

/**
 * The mixes whose pages were shown lately (issue #1622), by id: a page opened again shows its mix, and its colours,
 * at once while the saved one is read again.
 */
internal object ShownMixes {
    private const val MOST = 20
    private val kept = LinkedHashMap<String, app.siansa.data.Mix>(MOST, 0.75f, true)

    fun keep(mix: app.siansa.data.Mix) = synchronized(kept) {
        kept[mix.id] = mix
        while (kept.size > MOST) kept.remove(kept.keys.first())
    }

    fun of(id: String): app.siansa.data.Mix? = synchronized(kept) { kept[id] }

    fun forget(id: String) = synchronized(kept) { kept.remove(id) }
}

/** When each song was last heard in Siansa, from the play history (issue #257). */
private suspend fun lastHeard(graph: app.siansa.AppGraph): Map<String, Long> {
    val at = HashMap<String, Long>()
    graph.history.all().forEach { e -> if ((at[e.id] ?: 0L) < e.at) at[e.id] = e.at }
    return at
}

/**
 * How a list of songs is sorted, under its title (issue #257): the same arrows and menu as Your Library (chips until then). Its arrows sit on the page's left edge, so the touch area reaches a step past it.
 */
@Composable
internal fun SongSortPicker(selected: ListSort, defaultLabel: String, onPick: (ListSort) -> Unit) {
    fun name(sort: ListSort) = if (sort == ListSort.DEFAULT) defaultLabel else sort.label
    SortPicker(
        name(selected),
        ListSort.entries.map { it to name(it) },
        selected,
        Modifier.padding(top = Space.Tight).offset(x = -Space.Small),
        onPick,
    )
}

/** The heart on an album page (issue #275): marks it as a favourite, in Navidrome too. */
@Composable
internal fun FavouriteAlbumButton(album: Album, tag: String = "favouriteAlbum", offTint: Color = LocalContentColor.current) {
    val graph = LocalGraph.current
    val launcher = rememberPlayLauncher()
    val ids by graph.favouriteAlbums.ids.collectAsStateWithLifecycle()
    val on = isFavouriteAlbum(album, ids)
    IconButton(onClick = { graph.favouriteAlbums.toggle(album) { launcher.notify(it) } }, modifier = Modifier.testTag(tag)) {
        Icon(
            if (on) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            if (on) "Remove from favourite albums" else "Add to favourite albums",
            tint = if (on) HeartRed else offTint,
            modifier = Modifier.size(ICON_SIZE),
        )
    }
}

/**
 * The heart at the top of an artist's page (issue #397): marks it as a favourite, in Navidrome too. White over
 * the artist's picture, like the back arrow beside it; the accent colour when on.
 */
@Composable
internal fun FavouriteArtistButton(
    artist: Artist,
    modifier: Modifier = Modifier,
    offTint: Color = Color.White,
    iconSize: androidx.compose.ui.unit.Dp = 24.dp,
) {
    val graph = LocalGraph.current
    val launcher = rememberPlayLauncher()
    val ids by graph.favouriteArtists.ids.collectAsStateWithLifecycle()
    FavouriteHeart(on = artist.id in ids, modifier = modifier, offTint = offTint, iconSize = iconSize) {
        graph.favouriteArtists.toggle(artist) { launcher.notify(it) }
    }
}

/** The heart itself, filled red when [on] (a favourite), otherwise an outline in [offTint]; drawn on its own for the spacing tests. */
@Composable
internal fun FavouriteHeart(
    on: Boolean,
    modifier: Modifier = Modifier,
    offTint: Color = Color.White,
    iconSize: androidx.compose.ui.unit.Dp = 24.dp,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = modifier.testTag("favouriteArtist")) {
        Icon(
            if (on) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            if (on) "Remove from favourite artists" else "Add to favourite artists",
            tint = if (on) HeartRed else offTint,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * All favourite artists (issue #397), from the Favourite artists card in Your Library › Favourites, with round
 * pictures, as a grid or a list.
 */
@Composable
fun FavouriteArtistsScreen(nav: NavController) {
    val graph = LocalGraph.current
    val ids by graph.favouriteArtists.ids.collectAsStateWithLifecycle()
    val artists by loadState("favourite-artists-${ids.hashCode()}") {
        val fresh = graph.favouriteArtists.refresh()
        val local = fresh.mapNotNull { a -> graph.library.artist(a.id)?.let { a.id to it } }.toMap()
        favouriteArtistList(fresh, ids, local)
    }
    Screen(title = "Favourite artists", nav = nav) { padding ->
        LoadBox(artists, Modifier.padding(padding)) { list ->
            if (list.isEmpty()) {
                Text(
                    "No favourite artists yet. Tap the heart at the top of an artist's page to add them.",
                    style = TextStyles.Detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(Space.Page),
                )
            } else {
                ArtistsGridOrList(
                    list,
                    page = "favourite-artists",
                    onOpen = { nav.navigate("artist/${it.id}") },
                    modifier = Modifier.fillMaxSize(),
                    title = "${list.size} ${if (list.size == 1) "artist" else "artists"}",
                )
            }
        }
    }
}

/**
 * All favourite albums (issue #289), from the Favourite albums card in Your Library › Favourites: those in the
 * synced library with their merged copies, the rest as Navidrome sent them. As a grid or a list.
 */
@Composable
fun FavouriteAlbumsScreen(nav: NavController) {
    val graph = LocalGraph.current
    val ids by graph.favouriteAlbums.ids.collectAsStateWithLifecycle()
    val albums by loadState("favourite-albums-${ids.hashCode()}") {
        val fresh = graph.favouriteAlbums.refresh()
        // Only those still favourites (a heart taken off on an album page shows at once), the synced copy when there is one.
        fresh.filter { isFavouriteAlbum(it, ids) }
            .map { a -> graph.library.album(a.id) ?: a }
            .distinctBy { it.id }
            .sortedBy { normalizeKey(it.artist) + "|" + normalizeKey(it.name) }
    }
    Screen(title = "Favourite albums", nav = nav) { padding ->
        LoadBox(albums, Modifier.padding(padding)) { list ->
            if (list.isEmpty()) {
                Text(
                    "No favourite albums yet. Tap the heart at the top of an album's page to add it.",
                    style = TextStyles.Detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(Space.Page),
                )
            } else {
                AlbumsGridOrList(
                    list,
                    page = "favourite-albums",
                    onOpen = { nav.navigate("album/${it.id}") },
                    modifier = Modifier.fillMaxSize(),
                    title = "${list.size} ${if (list.size == 1) "album" else "albums"}",
                )
            }
        }
    }
}

/** Whether a playlist read again differs from the copy shown: its songs, their order, or its name. */
internal fun playlistChanged(before: PlaylistDetail, now: PlaylistDetail): Boolean =
    before.songs.map { it.id } != now.songs.map { it.id } || before.playlist.name != now.playlist.name

/** A slowly turning cog in the title bar while the server is asked whether a playlist changed (beta #18). */
@Composable
internal fun CheckingCog() {
    val turn = rememberInfiniteTransition(label = "checking")
    val angle by turn.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = Motion.busy(),
        label = "cog",
    )
    Box(Modifier.size(48.dp).testTag("checkingPlaylist"), contentAlignment = Alignment.Center) {
        Icon(
            Icons.Rounded.Settings, "Checking for changes",
            Modifier.size(IconSize.Normal).graphicsLayer { rotationZ = angle },
            tint = LocalContentColor.current.copy(alpha = 0.8f),
        )
    }
}
