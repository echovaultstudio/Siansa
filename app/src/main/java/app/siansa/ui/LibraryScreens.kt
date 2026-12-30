package app.siansa.ui

import app.siansa.offline.keep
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
import app.siansa.data.AlbumExtra
import app.siansa.data.AnswerKind
import app.siansa.data.SongFactsCache
import app.siansa.data.sortSongs
import app.siansa.offline.OfflineItem
import app.siansa.offline.OfflineKind
import app.siansa.offline.likedOfflineItem
import app.siansa.offline.offlineItem
import app.siansa.log.AppLog
import app.siansa.mix.PinnedPage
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
        tones = tonesOf(heart),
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
        wholeSongs = rememberWholeSongs(songs.valueOrNull().orEmpty(), changes) { likedOnPhone(this).orEmpty() },
        // The quick-scroll handle says the letter or month of the order shown; liked first by when (beta testers #24).
        scrollLabel = { _, song ->
            FastScroll.songLabel(sort, song, SongFactsCache[song.id], heard.valueOrNull()?.get(song.id))
                ?: FastScroll.monthLabel(SongFactsCache[song.id]?.likedAt ?: 0L, "Just now")
        },
    )
}

/** What a playlist's page shows: the playlist [id], with its songs as the library has them. */
internal suspend fun readPlaylist(graph: AppGraph, id: String, fromServer: Boolean): PlaylistDetail {
    val remote = if (LocalPlaylists.isLocal(id)) {
        val local = graph.localPlaylists.get(id) ?: throw IllegalStateException("This playlist isn't on this phone any more")
        PlaylistDetail(local.toPlaylist(), local.songs)
    } else try {
        // First the copy kept on the phone (issue #251), or the server when there's none. After the check
        // found a change, the copy it just kept; after a change made here ([fromServer]), the server again.
        val kept = if (fromServer) null else graph.playlistCache.kept(id)
        kept ?: graph.playlistCache.get(id, force = true)
    } catch (e: Exception) {
        // Without a connection, a downloaded playlist still opens with its songs on the phone.
        val key = OfflineItem.key(OfflineKind.PLAYLIST, id)
        val item = graph.downloads.list.value.items.firstOrNull { it.key == key } ?: throw e
        PlaylistDetail(Playlist(id, item.name, coverArt = item.cover, owner = item.subtitle), graph.downloads.songsOf(key).orEmpty())
    }
    val local = graph.library.songs(remote.songs.map { it.id }).associateBy { it.id }
    return remote.copy(songs = remote.songs.map { local[it.id] ?: it })
}

/** The places of a playlist's [songs] in the order they're shown: sorted, and only the downloaded ones while only those show ([only]). */
internal fun playlistOrder(songs: List<Song>, sort: ListSort, heard: Map<String, Long>?, only: app.siansa.offline.OfflineShelf?): List<Int> =
    sortSongs(songs.indices.toList(), sort, { songs[it] }, { SongFactsCache[it] }, { heard?.get(it) }).filter { only == null || songs[it].id in only.songs }

/** A Navidrome playlist, with songs matched to the synced library; yours can be renamed, changed and deleted. */
@Composable
fun PlaylistScreen(nav: NavController, id: String) {
    val graph = LocalGraph.current
    val launcher = rememberPlayLauncher()
    val scope = rememberCoroutineScope()
    // Bumped after each change, to load the playlist again.
    var version by remember { mutableIntStateOf(0) }
    // The [version] the page has read: until it's the last one, the page still shows the playlist as it was before.
    var readVersion by remember { mutableIntStateOf(-1) }
    var removing by remember { mutableStateOf(false) }
    val onPhone = LocalPlaylists.isLocal(id)
    // A server playlist opens at once from the copy on the phone, while the server is asked whether it changed
    // (beta #18: playlists the server rewrites every hour). [checking] turns the cog in the title bar.
    var checking by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf(false) }
    // From the server, also when the check found a change before: the copy it kept is older than this.
    fun readAgain() {
        checked = false
        version++
    }
    // While it loads again after a change, the page keeps showing the playlist as it was.
    val route = "playlist/$id"
    val detail by pageState(route, "songs", version) {
        val asked = version
        try {
            readPlaylist(graph, id, fromServer = asked > 0 && !checked)
        } finally {
            // Not one that a newer change has overtaken.
            if (asked == version) readVersion = asked
        }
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
    val only = rememberOnlyShelf()
    val order = remember(d, sort, heard, only) {
        d?.let { playlistOrder(it.songs, sort, heard.valueOrNull(), only) }
    }
    val shownSongs = remember(d, order) { d?.let { pl -> order?.map { pl.songs[it] } ?: pl.songs } }
    val editable = d != null && PlaylistEditor.canEdit(d.playlist, graph.settings.current.navidromeUser)
    // The songs at these places of the list shown, from a song's card or ticked (issue #2083); then the
    // second is called, once they're gone.
    val removeSongs: (List<Int>, () -> Unit) -> Unit = remove@{ places, done ->
        val songs = places.mapNotNull { at -> shownSongs?.getOrNull(at)?.let { it to (order?.getOrNull(at) ?: at) } }
        if (songs.isEmpty()) return@remove
        // One at a time, until the page shows the playlist without the last one: a second tap on a song that's
        // already gone would take out its other copy.
        val loaded = detail.valueOrNull()?.playlist
        if (loaded == null || removing || readVersion != version) {
            launcher.notify("One moment, the playlist is still loading")
            return@remove
        }
        removing = true
        scope.launch {
            graph.playlists.remove(loaded.id, songs, page = d?.songs.orEmpty())
                .onSuccess { gone -> launcher.notify("Removed ${songs.singleOrNull()?.first?.title ?: songsWord(gone)}"); done() }
                .onFailure {
                    launcher.notify(it.message?.takeIf { m -> m.isNotBlank() } ?: "Couldn't remove it")
                    // They stay ticked to try again, unless one has copies: some may be gone, and its tick on another copy.
                    if (anyHasCopies(shownSongs.orEmpty(), places)) done()
                }
            // Also when it failed: some may be gone, or the playlist isn't what the page shows.
            readAgain()
            removing = false
        }
    }
    val removeFromPlaylist: @Composable (Int, Song, () -> Unit) -> Unit = { index, _, close ->
        SongCardLine(Icons.Rounded.RemoveCircleOutline, "Remove from this playlist", "playlistRemoveSong", close) { removeSongs(listOf(index)) {} }
    }
    // Its own lines in the page's +, once it's loaded.
    val ownLines = if (d == null) null else playlistActions(d.playlist, editable, notify = launcher::notify, onChanged = ::readAgain, onDeleted = { nav.back() }, onMoved = { made ->
        nav.back()
        made?.let { nav.navigate("playlist/${it.id}") }
    })
    CollectionPage(
        nav = nav,
        title = pageTitle(playlist?.name, detail, "Playlist"),
        color = rememberCoverColor(playlist?.coverArt),
        // Its buttons in the cover's colour, with Dynamic colours on pages (issue #1028).
        coverId = playlist?.coverArt,
        songs = shownSongs,
        wholeSongs = d?.songs,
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
                    shownSongs != null -> "Playlist · ${shownSongs.size} songs · ${formatDuration(shownSongs.sumOf { it.durationSec.toLong() })}"
                    playlist != null -> "Playlist · ${playlist.songCount} songs · ${formatDuration(playlist.durationSec.toLong())}"
                    else -> ""
                },
            )
        },
        // The sort is the list's: under the dock, at the left, over the songs.
        aboveList = { SongSortPicker(sort, defaultLabel = "Playlist order") { sort = it; graph.listSort.set("playlist", it) } },
        // A phone playlist's songs download one by one (from their ⋮ menu); Downloads keeps Navidrome's playlists.
        offline = if (onPhone) null else d?.playlist?.offlineItem(),
        actions = { if (checking) CheckingCog() },
        sheetExtras = ownLines,
        songMenu = if (editable) removeFromPlaylist else null,
        onRemoveSongs = if (editable) removeSongs else null,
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
        if (album != null && songs.isNotEmpty()) AlbumDetail(album, songs) else graph.source.album(id)
    }
    val d = detail.valueOrNull()
    // The album itself comes first: its name, cover and artist are there before its songs have been read.
    val head by pageState(route, "head") {
        val found = graph.library.album(id) ?: snapshotFlow { detail.valueOrNull() }.filterNotNull().first().album
        AlbumHead(found, found.artistId?.let { graph.library.artist(it)?.coverArt })
    }
    val album = d?.album ?: head.valueOrNull()?.album
    // Disc titles, the version, original year, every genre and artist (issue #504) are kept beside the library, and
    // asked again behind that. Without them (an older server) discs are "Disc 1", "Disc 2"…
    val asked by pageState(route, "extra", d, onPhone = { graph.kept.read(AnswerKind.ALBUM, id, AlbumExtra.serializer())?.value }) {
        d?.let { albumExtraOf(graph, it) } ?: graph.shownPages.of<AlbumExtra>(route, "extra")
    }
    val extra = asked.valueOrNull()
    // Library artists by name, so a name like "Chase & Status" isn't split into two artists.
    val knownArtists by pageState("library", "artist-names") { graph.library.artists().map { normalizeKey(it.name) }.toSet() }
    // Where you stopped on an album you were listening to, from this phone's plays (issue #367). Not while
    // a song of it is the one playing: that one is marked already.
    val player by graph.player.state.collectAsStateWithLifecycle()
    val playingId = player.current?.id
    val pickUp by loadState(d to playingId) { d?.let { System.currentTimeMillis().let { now -> PickUps.find(it.songs, graph.history.between(now - PickUps.LOOK_BACK_MS), now) } } }
    val pick = pickUp.valueOrNull()?.takeIf { d != null && d.songs.none { it.id == playingId } }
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
    val wholeSongs = rememberWholeSongs(d?.songs.orEmpty()) { library.album(id)?.let { library.songsOf(it) }.orEmpty() }
    var albumSheet by remember { mutableStateOf(false) }
    val albumRoute = remember(nav.currentBackStackEntry) { nav.currentBackStackEntry?.let { routeOf(it.destination.route, it.arguments) } }
    if (albumSheet && d != null) {
        AlbumActionsSheet(d.album, d.songs, wholeSongs, clearImages, pin = albumRoute?.let { PagePin(it, d.album.name, d.album.coverArt) }) { albumSheet = false }
    }
    val download = rememberAlbumDownload(d?.album, wholeSongs.takeIf { d != null })
    CollectionPage(
        // An album slides to its DJ mix only with AudioMuse, as similar albums (issue #965).
        nav = nav,
        title = pageTitle(album?.name, detail, "Album"),
        color = rememberCoverColor(album?.coverArt),
        coverId = album?.coverArt,
        songs = d?.songs,
        error = (detail as? Load.Err)?.message,
        numbered = true,
        discTitles = extra?.discTitles ?: d?.discTitles.orEmpty(),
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
                        { openArtists { albumArtistsOf(graph, album, extra?.artists.orEmpty().ifEmpty { album.artists }, artistId) } }
                    },
                    albumHeadline(album, extra?.info ?: d?.info ?: AlbumInfo()),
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
        // Before the album is read, or when it can't be, the heart is there but does nothing: never an empty place.
        rowExtras = { FavouriteAlbumButton(album) },
        onAlbumPlus = if (d != null) ({ albumSheet = true }) else null,
        // "Find similar albums" beside Shuffle (issue #228), through any of its songs; needs AudioMuse.
        onSimilar = d?.songs?.firstOrNull()?.id?.takeIf { graph.settings.current.soundReady }?.let { id -> { nav.openSimilarAlbums(id) } },
        // Genres, labels, the version and the length at the foot of the page (#558).
        footer = {
            if (d != null) item(key = "album-foot") {
                AlbumFootSection(albumFoot(d.album, extra?.info ?: d.info, d.songs.size, formatDuration(d.songs.sumOf { it.durationSec.toLong() })), nav)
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
 * What an album's page shows besides what the library has ([AlbumExtra]): what was kept of it while that's new, else the
 * server's now, asked with its stars and its songs' plays. Null when neither has it: the page shows what the library has.
 */
private suspend fun albumExtraOf(graph: AppGraph, detail: AlbumDetail): AlbumExtra? = try {
    graph.kept.answer(AnswerKind.ALBUM, detail.album.id, AlbumExtra.serializer()) {
        if (graph.connection.current.offline) throw java.io.IOException("no connection")
        val album = graph.source.album(detail.album.id)
        graph.ratings.learn(album.album.id, album.album.userRating)
        AppLog.d("Album", "From the server: ${album.discTitles.size} disc titles, ${album.info}")
        AlbumExtra(album.discTitles, album.info, album.album.artists)
    }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    AppLog.d("Album", "Album details not loaded: ${e.message}")
    null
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
    val whole = mix.valueOrNull()?.also { ShownMixes.keep(it) } ?: if (mix is Load.Err) null else ShownMixes.of(id)
    val only = rememberOnlyShelf()
    // Its songs on the phone, while only those show; the mix itself is kept whole.
    val m = remember(whole, only) { whole?.let { only.keep(it) ?: it.copy(songs = emptyList()) } }
    if (mix is Load.Err) SideEffect { ShownMixes.forget(id) }
    // Painted in its cover's colour when it shows the one Siansa Beats drew, as an album's page is (issue #1597). Known
    // from the page's id, not the loaded mix, so it's there from the first frame.
    val drawn = mixPageCover(MixPictures.of(id))
    val drawnColour = rememberCoverColor(drawn)
    val pageTones = when {
        LocalGlassLook.current.pageBackground != app.siansa.data.PageBackground.AURA -> null
        drawn != null -> rememberCoverTones(drawn)
        else -> rememberMixPageTones(m, mosaic = MixPictures.of(id) == null)
    }
    CollectionPage(
        nav = nav,
        title = pageTitle(m?.title, mix, "Mix"),
        // The colour of the picture it shows, by the picture's own rule (issue #1672).
        color = remember(m, drawn, drawnColour) { mixPageColour(m, id, if (drawn != null) drawnColour else null, mosaic = MixPictures.of(id) == null) },
        tones = pageTones,
        songs = m?.songs,
        wholeSongs = whole?.songs,
        error = (mix as? Load.Err)?.message,
        cover = { mod -> if (m != null) MixPagePicture(m, mod) else Box(mod) },
        // Its name is on its cover, as every page with a drawn cover, where its card had it there. A mix that's gone has no
        // cover to say it.
        showTitle = !mixPageNamed(MixPictures.of(id)) || mix is Load.Err,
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
internal suspend fun lastHeard(graph: app.siansa.AppGraph): Map<String, Long> = graph.history.bySong().mapValues { it.value.startedAt }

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
internal fun FavouriteAlbumButton(album: Album?) {
    val graph = LocalGraph.current
    val launcher = rememberPlayLauncher()
    val ids by graph.favouriteAlbums.ids.collectAsStateWithLifecycle()
    val on = album != null && isFavouriteAlbum(album, ids)
    DockHeart(on, if (on) "Remove from favourite albums" else "Add to favourite albums", "favouriteAlbum", enabled = album != null) {
        if (album != null) graph.favouriteAlbums.toggle(album) { launcher.notify(it) }
    }
}

/**
 * The heart at the top of an artist's page (issue #397): marks it as a favourite, in Navidrome too. White over
 * the artist's picture, like the back arrow beside it; the accent colour when on.
 */
@Composable
internal fun FavouriteArtistButton(artist: Artist) {
    val graph = LocalGraph.current
    val launcher = rememberPlayLauncher()
    val ids by graph.favouriteArtists.ids.collectAsStateWithLifecycle()
    val on = artist.id in ids
    DockHeart(on, if (on) "Remove from favourite artists" else "Add to favourite artists", "favouriteArtist") {
        graph.favouriteArtists.toggle(artist) { launcher.notify(it) }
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
    // Read again as downloads come and go, while only those show.
    val only = rememberOnlyShelf()
    val artists by loadState("favourite-artists-${ids.hashCode()}-${only?.hashCode()}") {
        app.siansa.mix.favouriteArtists(graph)
    }
    Screen(title = "Favourite artists", nav = nav, actions = { PinButton(PinnedPage.ARTISTS_ROUTE, "Favourite artists", null) }) { padding ->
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
    // Read again as downloads come and go, while only those show.
    val only = rememberOnlyShelf()
    val albums by loadState("favourite-albums-${ids.hashCode()}-${only?.hashCode()}") {
        app.siansa.mix.favouriteAlbums(graph)
    }
    Screen(title = "Favourite albums", nav = nav, actions = { PinButton(PinnedPage.ALBUMS_ROUTE, "Favourite albums", null) }) { padding ->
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
