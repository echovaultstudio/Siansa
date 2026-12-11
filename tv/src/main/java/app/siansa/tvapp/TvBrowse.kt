package app.siansa.tvapp

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.offset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.data.Album
import app.siansa.data.category
import app.siansa.data.Artist
import app.siansa.data.ArtistRef
import app.siansa.data.Song
import app.siansa.data.cover
import app.siansa.data.isFavouriteAlbum
import app.siansa.log.AppLog
import app.siansa.net.soundReady
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import app.siansa.ui.browseGenres
import app.siansa.ui.AlbumTag
import app.siansa.ui.Cover
import app.siansa.ui.LARGE_COVER
import app.siansa.ui.LocalGraph
import app.siansa.ui.LocalNav
import app.siansa.ui.LocalSnack
import app.siansa.ui.Space
import app.siansa.ui.albumTagRoute
import app.siansa.ui.openSongDetails
import app.siansa.ui.openSongPath
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The Library's lists. */
private enum class Shelf(val label: String) {
    ALBUMS("Albums"), ARTISTS("Artists"), PLAYLISTS("Playlists"), LIKED("Liked songs"),
    FAVOURITE_ALBUMS("Favourite albums"), FAVOURITE_ARTISTS("Favourite artists"), GENRES("Genres"),
    // Your listening's reports, as in the phone's Library (issue #895): this month, last month, this year, a year ago.
    LISTENING("Your listening"),
}

/** Albums, artists, playlists, favourites and genres in grids of covers, and the liked songs as a list. */
@Composable
fun TvLibrary() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val version by graph.library.version.collectAsStateWithLifecycle()
    val likes by graph.favorites.changes.collectAsStateWithLifecycle()
    val favouriteAlbums by graph.favouriteAlbums.ids.collectAsStateWithLifecycle()
    val favouriteArtists by graph.favouriteArtists.ids.collectAsStateWithLifecycle()
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    var shelf by rememberSaveable { mutableStateOf(Shelf.ALBUMS) }
    var making by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val snack = LocalSnack.current
    var tiles by remember { mutableStateOf<List<TvItem>?>(null) }
    var liked by remember { mutableStateOf<List<Song>?>(null) }
    var shown by remember { mutableStateOf<Shelf?>(null) }
    // As on Home: read again once a sync has stopped changing the library for a moment, keeping what's shown meanwhile.
    // Nothing is read again while a sync runs (issue #953), and a shelf that didn't change isn't drawn again.
    val syncing = graph.sync.progress.collectAsStateWithLifecycle().value.running
    LaunchedEffect(shelf, version, likes, favouriteAlbums, favouriteArtists, syncing) {
        if (shown == shelf) {
            if (syncing) return@LaunchedEffect
            delay(RELOAD_PAUSE_MS)
        }
        runCatching {
            if (shelf == Shelf.LIKED) {
                // As the phone's Liked songs: Navidrome's list, which the library may not have marked yet.
                val next = app.siansa.ui.likedSongs(graph)
                if (next != liked) liked = next
            } else {
                val next = when (shelf) {
                    Shelf.ALBUMS -> graph.library.albums("name").map { TvItem.OfAlbum(it) }
                    Shelf.ARTISTS -> graph.library.artists().map { TvItem.OfArtist(it) }
                    Shelf.PLAYLISTS -> graph.playlists.removed.visible(graph.library.playlists()).map { TvItem.OfPlaylist(it) }
                    Shelf.FAVOURITE_ALBUMS -> graph.favouriteAlbums.refresh().filter { isFavouriteAlbum(it, favouriteAlbums) }
                        .map { a -> graph.library.album(a.id) ?: a }.distinctBy { it.id }.map { TvItem.OfAlbum(it) }
                    Shelf.FAVOURITE_ARTISTS -> graph.favouriteArtists.refresh().filter { it.id in favouriteArtists }.map { TvItem.OfArtist(it) }
                    // Siansa Beats' genres as last saved, or the songs' tags (app.siansa.ui.browseGenres).
                    Shelf.GENRES -> graph.browseGenres(GENRES).sortedBy { app.siansa.data.normalizeKey(it.name) }.map { TvItem.OfGenre(it) }
                    Shelf.LIKED -> emptyList()
                    Shelf.LISTENING -> app.siansa.ui.listeningReports(java.time.LocalDate.now()).map { TvItem.OfReport(it) }
                }
                if (next != tiles) tiles = next
            }
            shown = shelf
        }.onFailure { AppLog.w("Tv", "Couldn't read the library's ${shelf.label.lowercase()}: ${it.message}") }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
        // The shelves in one bar of pills, as Home's (issue #996).
        TvPillBar(Modifier.padding(vertical = Space.Small)) {
            items(Shelf.entries.size) { i ->
                val s = Shelf.entries[i]
                TvButton(s.label, null, onClick = { shelf = s }, strong = s == shelf, quiet = s != shelf, modifier = if (s == Shelf.ALBUMS) Modifier.initialFocus() else Modifier)
            }
            // The phone's page for this: (with AudioMuse) the sound of your library. Time machine isn't on the TV for now
            // (issue #949): laying it out froze a SHIELD for seconds.
            if (settings.soundReady) {
                item { TvPillDivider() }
                // Named as on the phone (the owner, 14 Nov): "Your sound" is Home's mix; this page is about your library's sound.
                item { TvButton("Sonic fingerprint", null, quiet = true, onClick = { nav.navigate("fingerprint") }) }
            }
            // A new playlist on your server, as the phone's + on its playlists (issue #895); songs go in from their actions.
            if (shelf == Shelf.PLAYLISTS) {
                item { TvPillDivider() }
                item { TvButton("New playlist", Icons.Rounded.Add, quiet = true, modifier = Modifier.testTag("tvNewPlaylist"), onClick = { making = true }) }
            }
        }
        if (making) {
            app.siansa.ui.PlaylistNameDialog(title = "New playlist", initial = "", confirm = "Make", onDismiss = { making = false }) { name ->
                making = false
                scope.launch {
                    graph.playlists.create(name)
                        .onSuccess { made -> snack.showSnackbar("Made $name"); made?.let { nav.navigate(TvRoutes.playlist(it.id)) } }
                        .onFailure { snack.showSnackbar(it.message?.takeIf { m -> m.isNotBlank() } ?: "Couldn't make it") }
                }
            }
        }
        val empty = when (shelf) {
            Shelf.FAVOURITE_ALBUMS -> "No favourite albums yet. Press the heart on an album's page to add it."
            Shelf.FAVOURITE_ARTISTS -> "No favourite artists yet. Press the heart on an artist's page to add them."
            else -> "Nothing here yet."
        }
        when {
            shown != shelf -> Loading()
            shelf == Shelf.LIKED -> {
                val songs = liked.orEmpty()
                if (songs.isEmpty()) {
                    EmptyNote("Songs you like show here. Like one from its actions or in Now playing.")
                } else {
                    SongList(songs, header = { PlayButtons(play = { songs }, note = "${songs.size} songs") })
                }
            }
            tiles.isNullOrEmpty() -> EmptyNote(empty)
            // As many across as Home's rows show, by the cover size picked (issue #1687).
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(LocalCoverSize.current.across),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = TV_EDGE, vertical = Space.Page),
                horizontalArrangement = Arrangement.spacedBy(Space.Page),
                verticalArrangement = Arrangement.spacedBy(Space.Section),
            ) {
                items(tiles.orEmpty(), key = { it.key }) { item -> TvItemTile(item, Modifier.fillMaxWidth(), width = androidx.compose.ui.unit.Dp.Unspecified) }
            }
        }
    }
}

@Composable
fun TvAlbum(id: String) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val favourites by graph.favouriteAlbums.ids.collectAsStateWithLifecycle()
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val detail by produceState<Pair<Album, List<Song>>?>(null, id) {
        value = runCatching {
            val album = graph.library.album(id)
            if (album != null) album to graph.library.songsOf(album) else graph.source.album(id).let { it.album to it.songs }
        }.onFailure { AppLog.w("Tv", "Couldn't open album $id: ${it.message}") }.getOrNull()
    }
    val d = detail ?: return Loading()
    val (album, songs) = d
    val favourite = isFavouriteAlbum(album, favourites)
    val total = songs.sumOf { it.durationSec } / 60
    // Every artist on the album, each opening their page: the album's own, then the songs' (a compilation, features).
    val artists = (listOfNotNull(album.artistId?.let { ArtistRef(it, album.artist) }) + songs.flatMap { it.artists })
        .distinctBy { it.id }.take(MAX_ARTISTS)
    CollectionPage(
        title = album.name,
        coverId = album.coverArt,
        songs = songs,
        shortcut = Shortcut("album/$id", album.name, album.coverArt),
        about = listOfNotNull(album.year?.toString(), "${songs.size} songs", "$total min".takeIf { total > 0 }).joinToString(" · "),
        // Plain words, not pills (issue #996): the artists, then the genre and the label, each opening its page.
        values = {
            if (artists.isEmpty()) {
                Text(album.artist, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = Space.Tight))
            } else {
                artists.forEachIndexed { i, a ->
                    TvTextLink(if (i < artists.lastIndex) a.name + "," else a.name, onClick = { nav.navigate(TvRoutes.artist(a.id)) }, strong = true)
                }
            }
            album.genre?.takeIf { it.isNotBlank() }?.let { g ->
                ValueSeparator()
                TvTextLink(g, onClick = { nav.navigate(albumTagRoute(AlbumTag.GENRE, g)) })
            }
            album.labels.firstOrNull()?.let { l ->
                ValueSeparator()
                TvTextLink(l, onClick = { nav.navigate(albumTagRoute(AlbumTag.LABEL, l)) })
            }
        },
        buttons = {
            TvButton(
                if (favourite) "Favourite" else "Add to favourites",
                if (favourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                onClick = { graph.favouriteAlbums.toggle(album) },
            )
            // Through one of its songs, as on the phone: the sound is known by song, and the album's own id was answered
            // with "doesn't know this song" (issue #967). Shown whenever Siansa Beats or AudioMuse-AI can answer, as on
            // the phone: the TV asked for AudioMuse-AI alone, so with Siansa Beats there was no button.
            val seed = similarAlbumsSeed(songs)
            if (settings.soundReady && seed != null) {
                TvButton("Similar albums", Icons.Rounded.GraphicEq, onClick = {
                    AppLog.i("Tv", "Similar albums to \"${album.name}\" through its song $seed")
                    nav.navigate("similar/albums/${android.net.Uri.encode(seed)}")
                })
            }
        },
    )
}

@Composable
fun TvPlaylist(id: String) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    // Read again from the server after a change made here, as the phone's page does.
    var version by remember { mutableStateOf(0) }
    val detail by produceState<app.siansa.data.PlaylistDetail?>(null, id, version) {
        value = runCatching { graph.playlistCache.get(id, force = version > 0) }.onFailure { AppLog.w("Tv", "Couldn't open playlist $id: ${it.message}") }.getOrNull()
            ?: value
    }
    var renaming by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val d = detail ?: return Loading()
    fun say(text: String) { scope.launch { snack.showSnackbar(text) } }
    // As on the phone: your own playlists (and those kept here) can be renamed and have songs taken out (issue #895).
    val editable = app.siansa.data.PlaylistEditor.canEdit(d.playlist, settings.navidromeUser)
    val onPhone = app.siansa.data.LocalPlaylists.isLocal(id)
    // The playlist's own cover from the server (one picked for it, or the one Navidrome makes); a song's only without.
    val cover = d.playlist.coverArt ?: d.songs.firstOrNull()?.cover
    val total = d.songs.sumOf { it.durationSec } / 60
    val removeSong: ((Int, Song) -> Pair<String, () -> Unit>?)? = if (!editable) null else { index, song ->
        "Remove from this playlist" to {
            if (busy) say("One moment, the playlist is still changing") else {
                busy = true
                scope.launch {
                    graph.playlists.remove(d.playlist.id, index)
                        .onSuccess { say("Removed ${song.title}"); version++ }
                        .onFailure { say(it.message?.takeIf { m -> m.isNotBlank() } ?: "Couldn't remove it") }
                    busy = false
                }
            }
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalSongExtra provides removeSong) {
        CollectionPage(
            title = d.playlist.name,
            coverId = cover,
            songs = d.songs,
            shortcut = Shortcut("playlist/$id", d.playlist.name, cover),
            about = listOfNotNull(if (onPhone) "Playlist kept here" else "Playlist", "${d.songs.size} songs", "$total min".takeIf { total > 0 }).joinToString(" · "),
            note = d.playlist.comment?.takeIf { it.isNotBlank() },
            buttons = {
                // Songs that blend the sound of this playlist's songs, named as on the phone's playlist menu.
                if (settings.soundReady) TvButton("More like this playlist", Icons.Rounded.AutoAwesome, onClick = { nav.navigate("blend/${android.net.Uri.encode(id)}") })
                if (editable) TvButton("Rename", Icons.Rounded.Edit, onClick = { renaming = true })
                if (onPhone) TvButton("Send to your server", Icons.Rounded.CloudUpload, onClick = {
                    scope.launch {
                        graph.playlists.moveToServer(d.playlist.id)
                            .onSuccess { made -> say("Sent to your server"); nav.popBackStack(); made?.let { nav.navigate(TvRoutes.playlist(it.id)) } }
                            .onFailure { say(it.message?.takeIf { m -> m.isNotBlank() } ?: "Couldn't send it") }
                    }
                })
                TvButton(if (onPhone) "Delete" else "Remove from Siansa", Icons.Rounded.Delete, onClick = { removing = true })
            },
        )
    }
    if (renaming) {
        // The phone's own name dialog: the TV's keyboard comes up for it.
        app.siansa.ui.PlaylistNameDialog(title = "Rename playlist", initial = d.playlist.name, confirm = "Save", onDismiss = { renaming = false }) { name ->
            renaming = false
            if (name != d.playlist.name) scope.launch {
                graph.playlists.rename(d.playlist.id, name)
                    .onSuccess { say("Renamed to $name"); version++ }
                    .onFailure { say(it.message?.takeIf { m -> m.isNotBlank() } ?: "Couldn't rename it") }
            }
        }
    }
    if (removing) {
        TvChoices(
            removeQuestion(d.playlist.name, onPhone),
            listOf(
                (if (onPhone) "Delete it" else "Remove it") to {
                    scope.launch {
                        graph.playlists.removeFromApp(d.playlist.id)
                        say(if (onPhone) "Deleted ${d.playlist.name}" else "Removed ${d.playlist.name}")
                        nav.popBackStack()
                    }
                    Unit
                },
                "Cancel" to {},
            ),
            onDismiss = { removing = false },
        )
    }
}

/** Removing a playlist, said as the phone says it: a server's stays on the server; one kept here is gone for good. */
internal fun removeQuestion(name: String, onPhone: Boolean): String =
    if (onPhone) "Delete “$name”? It's only kept here, so it's gone for good. The songs stay in your library."
    else "Remove “$name” from Siansa? It stays on your server."

/** Your liked songs as a page (the owner, 14 Nov): Play, Shuffle and the songs, as on the phone. */
@Composable
fun TvLiked() {
    val graph = LocalGraph.current
    val songs by produceState<List<Song>?>(null) {
        value = runCatching { app.siansa.ui.likedSongs(graph) }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; AppLog.w("Tv", "Couldn't load liked songs: ${it.message}") }
            .getOrDefault(emptyList())
    }
    val list = songs ?: return Loading()
    val minutes = list.sumOf { it.durationSec } / 60
    CollectionPage(
        title = "Liked songs",
        coverId = list.firstOrNull()?.cover,
        songs = list,
        shortcut = null,
        about = listOfNotNull("${list.size} songs", "$minutes min".takeIf { minutes > 0 }).joinToString(" · "),
    )
}

@Composable
fun TvMix(id: String) {
    val graph = LocalGraph.current
    val mix by produceState<app.siansa.data.Mix?>(null, id) { value = runCatching { graph.mixes.get(id) }.getOrNull() }
    val m = mix ?: return Loading()
    val cover = m.songs.firstOrNull()?.cover
    CollectionPage(
        title = m.title,
        coverId = cover,
        songs = m.songs,
        shortcut = Shortcut("mix/$id", m.title, cover),
        about = listOfNotNull(m.description.ifBlank { "Mix" }, "${m.songs.size} songs").joinToString(" · "),
    )
}

/**
 * An artist: their picture and buttons, then their top songs, their albums and similar artists, one under the other.
 * Down from the buttons goes straight to the first song.
 */
@Composable
fun TvArtist(id: String) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val play = rememberTvPlay()
    val favourites by graph.favouriteArtists.ids.collectAsStateWithLifecycle()
    val player by graph.player.state.collectAsStateWithLifecycle()
    val artist by produceState<Artist?>(null, id) {
        value = runCatching { graph.library.artist(id) ?: graph.source.artist(id).artist }
            .onFailure { AppLog.w("Tv", "Couldn't open artist $id: ${it.message}") }.getOrNull()
    }
    val albums by produceState<List<Album>?>(null, artist) {
        val a = artist ?: return@produceState
        value = runCatching { graph.library.albumsOf(a).ifEmpty { graph.source.artist(a.id).albums } }.getOrDefault(emptyList())
    }
    val top by produceState<List<Song>>(emptyList(), artist) {
        val a = artist ?: return@produceState
        value = runCatching { graph.source.topSongs(a.name, TOP_SONGS) }.getOrDefault(emptyList())
    }
    val similar by produceState<List<Artist>>(emptyList(), artist) {
        val a = artist ?: return@produceState
        value = runCatching {
            graph.source.artistInfo(a.id).similar.mapNotNull { s -> s.id?.let { Artist(id = it, name = s.name, coverArt = s.coverArt) } }
        }.getOrDefault(emptyList())
    }
    var topOpen by rememberSaveable(id) { mutableStateOf(false) }
    // The photo Navidrome found when the artist was looked up, not the placeholder the library may still have
    // (ArtistPhotos, as the phone's artist page).
    val freshCovers by graph.artistPhotos.covers.collectAsStateWithLifecycle()
    LaunchedEffect(artist?.id) { artist?.let { graph.artistPhotos.refresh(listOf(it)) } }
    val a = artist ?: return Loading()
    val picture = freshCovers[a.id] ?: a.coverArt
    val favourite = a.id in favourites
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Space.Large), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
        item("header") {
            Row(
                Modifier.padding(start = TV_EDGE, end = TV_EDGE, bottom = Space.Page),
                horizontalArrangement = Arrangement.spacedBy(Space.Large),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(picture, LARGE_COVER, Modifier.size(HEADER_COVER), CircleShape)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    Text(a.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    albums?.let { Text(if (it.size == 1) "1 release" else "${it.size} releases", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    ButtonsInLine {
                        PlayButtons(play = { graph.library.songsOf(a).ifEmpty { top } }, note = null, shortcut = Shortcut("artist/$id", a.name, picture), focusFirst = true)
                        TvButton("Artist radio", Icons.Rounded.Radio, onClick = { play.artistRadio(a) })
                        TvButton(
                            if (favourite) "Favourite" else "Add to favourites",
                            if (favourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            onClick = { graph.favouriteArtists.toggle(a) },
                        )
                    }
                }
            }
        }
        if (top.isNotEmpty()) {
            item("top-title") { SectionTitle("Top songs") }
            // Folded, as on the phone (issue #943): three, so the albums are a few presses down; Show all for the rest.
            itemsIndexed(top.take(tvTopShown(top.size, topOpen)), key = { i, s -> "top:$i:${s.id}" }) { i, song ->
                Box(Modifier.padding(horizontal = TV_EDGE)) {
                    SongRow(i + 1, song, playing = player.current?.id == song.id) { graph.player.play(top, startIndex = i) }
                }
            }
            if (top.size > TOP_FOLDED) {
                item("top-more") {
                    Row(Modifier.padding(start = TV_EDGE, end = TV_EDGE, top = Space.Small)) {
                        TvButton(
                            if (topOpen) "Show fewer" else "Show all ${top.size}",
                            if (topOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            onClick = { topOpen = !topOpen },
                            modifier = Modifier.testTag("tvTopMore"),
                        )
                    }
                }
            }
        }
        // A row for each release type (Albums, EPs, Singles, DJ-mixes…), as the phone's discography (issue #982).
        albums?.let { list ->
            tvReleaseRows(list).forEach { (type, releases) ->
                item("releases:${type.name}") {
                    Box(Modifier.padding(top = Space.Section)) {
                        TvItemRow(TvRow(type.plural, releases.map { TvItem.OfAlbum(it, it.year?.toString()) }))
                    }
                }
            }
        }
        if (similar.isNotEmpty()) {
            item("similar") { Box(Modifier.padding(top = Space.Section)) { TvItemRow(TvRow("Similar artists", similar.map { TvItem.OfArtist(it) })) } }
        }
        item("appears") {
            Row(Modifier.padding(start = TV_EDGE, end = TV_EDGE, top = Space.Section)) {
                TvButton("Appears on", null, onClick = { nav.navigate("artist/${android.net.Uri.encode(a.id)}/appears-on") })
            }
        }
    }
}

/** What playing a page as a whole notes as played last (the phone's Home shortcuts, the TV's Jump back in). */
data class Shortcut(val route: String, val title: String, val cover: String?)

/**
 * An album, playlist or mix as one list: the cover with the title, what it is ([values]: artists and genre to open),
 * Play, Shuffle and the page's own [buttons] at the top, then the songs. The remote starts on Play, and down goes
 * straight to the first song.
 */
@Composable
private fun CollectionPage(
    title: String,
    coverId: String?,
    songs: List<Song>,
    shortcut: Shortcut?,
    about: String,
    values: (@Composable () -> Unit)? = null,
    buttons: (@Composable () -> Unit)? = null,
    note: String? = null,
) {
    val graph = LocalGraph.current
    val player by graph.player.state.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Space.Large), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
        item("header") {
            Row(
                Modifier.padding(start = TV_EDGE, end = TV_EDGE, bottom = Space.Page),
                horizontalArrangement = Arrangement.spacedBy(Space.Large),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Always the still cover: the TV doesn't play animated covers (the owner, 14 Nov: they cost it too much).
                Cover(coverId, LARGE_COVER, Modifier.size(HEADER_COVER), RoundedCornerShape(Space.Medium))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (values != null) {
                        // Each value has a little room for the remote's ring: moved left by it, the words start in line
                        // with the title.
                        FlowRow(Modifier.offset(x = -Space.Tight), verticalArrangement = Arrangement.spacedBy(Space.Tight)) { values() }  // spacing: exact
                    }
                    Text(about, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    note?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    ButtonsInLine {
                        PlayButtons(play = { songs }, note = null, shortcut = shortcut, focusFirst = true)
                        buttons?.invoke()
                    }
                }
            }
        }
        if (songs.isEmpty()) {
            item("empty") {
                Text("No songs here.", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = TV_EDGE))
            }
        }
        songRows(songs, player.current?.id, shortcut)
    }
}

/**
 * A page's buttons under its title (issue #996): Play's left edge exactly in line with the words above. The row has room
 * at its sides for a button to grow when the remote is on it, and is moved left by that room.
 */
@Composable
private fun ButtonsInLine(content: @Composable () -> Unit) {
    Row(
        Modifier.offset(x = -Space.Tight)  // spacing: exact (the room for growing, taken back)
            .horizontalScroll(rememberScrollState()).padding(horizontal = Space.Tight, vertical = Space.Medium),
        horizontalArrangement = Arrangement.spacedBy(Space.Page),
    ) { content() }
}

/** Before an album's genre and its label. */
@Composable
private fun ValueSeparator() {
    Text("·", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Space.Tight))
}

/** The songs of a list, for a LazyColumn: OK plays from that song. */
private fun LazyListScope.songRows(songs: List<Song>, playingId: String?, shortcut: Shortcut?) {
    itemsIndexed(songs, key = { i, s -> "$i:${s.id}" }) { i, song ->
        val graph = LocalGraph.current
        Box(Modifier.padding(horizontal = TV_EDGE)) {
            SongRow(i + 1, song, playing = playingId == song.id) {
                graph.player.play(songs, startIndex = i)
                shortcut?.let { s -> graph.scope.launch { graph.recentPlays.note(s.route, s.title, s.cover) } }
            }
        }
    }
}

/**
 * A choice a page adds to its songs' actions, for the song at an index of its list (a playlist you can change: Remove
 * from this playlist), or null for none.
 */
val LocalSongExtra = androidx.compose.runtime.staticCompositionLocalOf<((Int, Song) -> Pair<String, () -> Unit>?)?> { null }

/** Songs, one under the other, with an optional [header] above them. */
@Composable
fun SongList(songs: List<Song>, shortcut: Shortcut? = null, header: (@Composable () -> Unit)? = null) {
    val graph = LocalGraph.current
    val player by graph.player.state.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Space.Large), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
        if (header != null) item("header") { Box(Modifier.padding(start = TV_EDGE, end = TV_EDGE, bottom = Space.Page)) { header() } }
        songRows(songs, player.current?.id, shortcut)
    }
}

/**
 * Songs that sound like one song (the owner, 14 Nov): the list itself, under a small band in the colour of the song's
 * cover with the cover small at its side, and Play and Shuffle as pills. The phone's page opened here had the cover as
 * large as an album's.
 */
@Composable
fun TvSimilarSongs(id: String) {
    val graph = LocalGraph.current
    val seed by produceState<Song?>(null, id) {
        value = runCatching { graph.library.song(id) ?: graph.source.song(id) }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; AppLog.w("Tv", "Similar songs: couldn't read song $id: ${it.message}") }.getOrNull()
    }
    val found by produceState<Result<List<Song>>?>(null, seed) {
        val s = seed ?: return@produceState
        value = runCatching { graph.similar.songs(s) }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; AppLog.w("Tv", "Similar songs to ${s.id}: ${it.message}") }
    }
    val song = seed
    val songs = found?.getOrNull()
    val tint = app.siansa.ui.rememberCoverColor(song?.cover)
    val player by graph.player.state.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Space.Large), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
        item("header") {
            Row(
                Modifier.padding(start = TV_EDGE, end = TV_EDGE, bottom = Space.Page).fillMaxWidth()
                    .background(tint, RoundedCornerShape(Space.Page)).padding(Space.Page).testTag("tvSimilarHeader"),
                horizontalArrangement = Arrangement.spacedBy(Space.Page),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(song?.cover, null, Modifier.size(SEED_COVER), RoundedCornerShape(Space.Small))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                    Text(song?.let { "Like ${it.title}" } ?: "Similar songs", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(song?.artist?.ifBlank { null }, songs?.let { "${it.size} songs" }).joinToString(" · "),
                        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (!songs.isNullOrEmpty()) PlayButtons(play = { songs }, note = null, focusFirst = true)
            }
        }
        when {
            seed == null || found == null -> item("loading") { Box(Modifier.fillMaxWidth().padding(Space.Large), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            songs == null -> item("error") { EmptyNote(app.siansa.playback.ProfileStore.friendly(found?.exceptionOrNull()?.message)) }
            songs.isEmpty() -> item("empty") { EmptyNote("No songs that sound like this one were found.") }
            else -> songRows(songs, player.current?.id, null)
        }
    }
}

private val SEED_COVER = 72.dp

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(start = TV_EDGE, end = TV_EDGE, top = Space.Page, bottom = Space.Small))
}

/** Play and Shuffle for a list of songs, read when pressed. */
@Composable
fun PlayButtons(play: suspend () -> List<Song>, note: String?, shortcut: Shortcut? = null, focusFirst: Boolean = false) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    fun start(shuffle: Boolean) {
        scope.launch {
            val songs = play().takeIf { it.isNotEmpty() } ?: return@launch
            graph.player.play(songs, shuffle = shuffle)
            shortcut?.let { s -> graph.recentPlays.note(s.route, s.title, s.cover) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Space.Medium), verticalAlignment = Alignment.CenterVertically) {
        TvButton("Play", Icons.Rounded.PlayArrow, strong = true, onClick = { start(false) }, modifier = if (focusFirst) Modifier.initialFocus() else Modifier)
        TvButton("Shuffle", Icons.Rounded.Shuffle, onClick = { start(true) })
        if (note != null) Text(note, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SongRow(number: Int, song: Song, playing: Boolean, onClick: () -> Unit) {
    val graph = LocalGraph.current
    val likes by graph.favorites.changes.collectAsStateWithLifecycle()
    val liked = likes[song.id] ?: song.starred
    var actions by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(Space.Small)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.Small), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .tvFocus(shape, onClick, grow = ROW_GROW)
                .background(if (playing) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.background, shape)
                .padding(horizontal = Space.Page, vertical = Space.Medium),
            horizontalArrangement = Arrangement.spacedBy(Space.Page),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                number.toString(),
                style = MaterialTheme.typography.bodyLarge,
                color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(NUMBER_WIDTH),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                Text(
                    song.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(song.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (liked) Icon(Icons.Rounded.Favorite, "Liked", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(LIKED_ICON))
            Text(minutes(song.durationSec * 1000L), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(
            Modifier.size(MORE_SIZE).tvFocus(CircleShape, onClick = { actions = true }),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.MoreVert, "More for ${song.title}", tint = MaterialTheme.colorScheme.onSurface)
        }
    }
    if (actions) SongActions(song, liked, onDismiss = { actions = false }, extra = LocalSongExtra.current?.invoke(number - 1, song))
}

/** A song's other actions: play it next, add it to the queue, like it, start its radio, go to its album or artists. */
@Composable
fun SongActions(song: Song, liked: Boolean, onDismiss: () -> Unit, extra: Pair<String, () -> Unit>? = null) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val radioSeed by graph.songRadio.seed.collectAsStateWithLifecycle()
    var pickPlaylist by remember { mutableStateOf(false) }
    fun say(text: String) { scope.launch { snack.showSnackbar(text) } }
    if (pickPlaylist) {
        // The phone's own: server, other users' and phone playlists, and a new one (issue #895).
        app.siansa.ui.AddToPlaylistDialog(listOf(song)) { message ->
            pickPlaylist = false
            if (message != null) say(message)
            onDismiss()
        }
        return
    }
    val choices = buildList<Pair<String, () -> Unit>> {
        add("Play next" to { graph.player.playNext(song); say("Plays next: ${song.title}") })
        add("Add to queue" to { graph.player.addToQueue(song); say("Added to the queue: ${song.title}") })
        add("Add to playlist" to { pickPlaylist = true })
        add((if (liked) "Unlike" else "Like") to { graph.favorites.toggle(song) })
        // As on the phone: while a mix plays, this stops it; otherwise Steady or DJ is asked (RadioChooserHost).
        if (radioSeed != null) add("Stop the mix" to { graph.songRadio.stop(); say("Mix off") })
        else add("Start a mix" to { app.siansa.ui.RadioChooser.song.value = song })
        // Songs that sound like it, as a plain list (TvSimilarSongs).
        add("Similar songs" to { nav.navigate(TvRoutes.similarSongs(song.id)) })
        // The song path: from this song to another, through songs that sound in between.
        if (graph.settings.current.soundReady) add("Song path from here" to { nav.openSongPath(song.id) })
        song.albumId?.let { id -> add("Go to album: ${song.album}" to { nav.navigate(TvRoutes.album(id)) }) }
        val artists = song.artists.ifEmpty { listOfNotNull(song.artistId?.let { ArtistRef(it, song.artist) }) }
        for (a in artists.take(MAX_ARTISTS)) add("Go to artist: ${a.name}" to { nav.navigate(TvRoutes.artist(a.id)) })
        add("Song details" to { nav.openSongDetails(song.id) })
        // What the page adds: Remove from this playlist on a playlist you can change (issue #895).
        extra?.let { add(it) }
    }
    TvChoices(song.title, choices, onDismiss, keepOpen = setOf("Add to playlist"))
}

@Composable
private fun Loading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
fun EmptyNote(text: String) {
    Box(Modifier.fillMaxSize().padding(horizontal = TV_EDGE), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** "3:07" for 187 000 ms. */
fun minutes(ms: Long): String {
    val seconds = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(java.util.Locale.ROOT, seconds / 60, seconds % 60)
}

private val HEADER_COVER = 180.dp
private val NUMBER_WIDTH = 32.dp
private val MORE_SIZE = 48.dp
private val LIKED_ICON = 20.dp
private const val ROW_GROW = 1.02f
private const val GENRES = 500
private const val TOP_SONGS = 10
/** Top songs shown on an artist's page before Show all (issue #943). */
internal const val TOP_FOLDED = 3

/** How many top songs show: [TOP_FOLDED], or all of them once opened. */
internal fun tvTopShown(available: Int, open: Boolean): Int = if (open) available else minOf(available, TOP_FOLDED)
private const val MAX_ARTISTS = 6
private const val RELOAD_PAUSE_MS = 4_000L

/**
 * An artist's releases on the TV (issue #982): a row for each type (Albums, EPs, Singles, DJ-mixes…) in the phone's
 * order, newest first in each.
 */
internal fun tvReleaseRows(albums: List<Album>): List<Pair<app.siansa.data.AlbumCategory, List<Album>>> =
    albums.groupBy { it.category }.toList().sortedBy { it.first.ordinal }.map { (type, list) -> type to list.sortedByDescending { it.year ?: 0 } }

/** The song similar albums asks AudioMuse about for an album (issue #967): its first; none for an album with no songs. */
internal fun similarAlbumsSeed(songs: List<Song>): String? = songs.firstOrNull { it.id.isNotBlank() }?.id
