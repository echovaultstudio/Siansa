package app.siansa.ui

import app.siansa.covers.CoverStore
import app.siansa.log.AppLog
import coil3.SingletonImageLoader
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material3.Card
import androidx.compose.material3.Button
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.covers.CoverDownload
import app.siansa.data.LocalPlaylists
import app.siansa.data.Song
import app.siansa.data.cover
import app.siansa.offline.DownloadedBook
import app.siansa.offline.OfflineItem
import app.siansa.offline.OfflineKind
import app.siansa.offline.likedOfflineItem
import app.siansa.offline.offlineItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A small filled arrow next to a song that's on the phone. */
@Composable
fun DownloadedMark(songId: String) {
    val graph = LocalGraph.current
    val ids by graph.downloads.ids.collectAsStateWithLifecycle()
    if (songId in ids.done) {
        Icon(Icons.Rounded.DownloadForOffline, "Downloaded", tint = DoneGreen, modifier = Modifier.padding(end = Space.Tight).size(IconSize.Small))
    }
}

@Composable
internal fun RemoveDialog(name: String, onDismiss: () -> Unit, onRemove: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remove download?") },
        text = { Text("\"$name\" will need a connection to play again.") },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onRemove()
            }) { Text("Remove") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Keep") } },
    )
}

private val downloadQualities = listOf(0, 128, 160, 192, 256, 320)

private val downloadLimits = listOf(0, 1024, 2048, 5120, 10240, 20480, 51200)

/**
 * The Downloads menu: everything kept on the phone, each with a remove button, the way to choose more,
 * and the download settings.
 */
@Composable
fun DownloadsScreen(nav: NavController) {
    val graph = LocalGraph.current
    val list by graph.downloads.list.collectAsStateWithLifecycle()
    val progress by graph.downloads.progress.collectAsStateWithLifecycle()
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    var removing by remember { mutableStateOf<OfflineItem?>(null) }
    var removeAll by remember { mutableStateOf(false) }
    var stopAll by remember { mutableStateOf(false) }
    val books by graph.bookDownloads.books.collectAsStateWithLifecycle()
    val booksComing by graph.bookDownloads.state.collectAsStateWithLifecycle()
    var removingBook by remember { mutableStateOf<DownloadedBook?>(null) }
    LaunchedEffect(Unit) { graph.downloads.refresh() }
    LaunchedEffect(books.any { it.book == null }) { graph.bookDownloads.nameOld(graph.books::book) }

    val used = list.done.sumOf { it.bytes }
    val bytesOf = remember(list.done) { list.done.associate { it.song.id to it.bytes } }

    Screen(title = "Downloads", nav = nav) { padding ->
        val downloadsState = androidx.compose.foundation.lazy.rememberLazyListState()
        ListScrollBox(downloadsState, Modifier.fillMaxSize(), top = padding.calculateTopPadding()) {
            LazyColumn(
                state = downloadsState,
                modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
                contentPadding = PaddingValues(bottom = bottomBarPadding(Space.Section)),
            ) {
                item {
                    Column(Modifier.padding(horizontal = Space.Page, vertical = Space.Small), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                        Hint("Music you download stays on the phone and plays without a connection, for example on a plane. It's kept until you remove it here.")
                        // Pause or resume sits next to the totals, right above the progress line it controls.
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                downloadTotal(list.done.size, used, settings.downloadLimitMb, books.size, books.sumOf { it.bytes }),
                                style = TextStyles.Body,
                                modifier = Modifier.weight(1f),
                            )
                            if (progress.running) {
                                DownloadControl(Icons.Rounded.Pause, "Pause") { graph.downloads.pause() }
                            } else if (list.waiting.isNotEmpty()) {
                                DownloadControl(Icons.Rounded.PlayArrow, "Resume") { graph.downloads.retry() }
                            }
                        }
                        if (progress.running) {
                            // ✕ stops every download still waiting, after asking (issue #235).
                            ProgressWithStop(progress.part) { stopAll = true }
                            Text(
                                "Downloading ${progress.coming.joinToString { it.song.title }} · ${list.waiting.size} to go",
                                style = TextStyles.Detail,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else if (list.waiting.isNotEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "${list.waiting.size} songs to go" + (progress.note?.let { " · $it" } ?: ""),
                                    style = TextStyles.Detail,
                                    modifier = Modifier.weight(1f),
                                )
                                StopAllButton { stopAll = true }
                            }
                        }
                        if (progress.running || list.waiting.isNotEmpty() || booksComing.fetching.isNotEmpty()) DownloadingNowLink(nav)
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                            FilledTonalButton(onClick = { nav.navigate("downloads/add") }) { Text("Add music") }
                            if (list.done.isNotEmpty()) {
                                OutlinedButton(onClick = { graph.player.play(list.done.map { it.song }, shuffle = true) }) {
                                    Icon(Icons.Rounded.Shuffle, null, Modifier.size(IconSize.Small))
                                    Spacer(Modifier.width(Space.Small))
                                    Text("Shuffle all")
                                }
                            }
                        }
                    }
                }
                if (list.done.isNotEmpty()) {
                    item(key = "all-songs") {
                        Row(
                            Modifier.fillMaxWidth().clickable { nav.navigate("downloads/songs") }.padding(horizontal = Space.Page, vertical = Space.Medium),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(52.dp).clip(RoundedCornerShape(Corner.Piece)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Rounded.LibraryMusic, null, tint = Accent) }
                            Spacer(Modifier.width(Space.Medium))
                            Column(Modifier.weight(1f)) {
                                Text("Downloaded songs", style = TextStyles.Body, fontWeight = FontWeight.Medium)
                                Text(
                                    "Every song on the phone · remove several at once",
                                    style = TextStyles.Small,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                if (books.isNotEmpty() || booksComing.fetching.isNotEmpty()) {
                    item(key = "books-title") { SectionTitle("Audiobooks", top = Space.Medium) }
                    items(booksComing.fetching.entries.toList(), key = { "coming-book:${it.key}" }) { (id, fetch) ->
                        SavedRow(
                            fetch.book?.title ?: "Audiobook",
                            listOfNotNull(fetch.book?.author?.takeIf { it.isNotBlank() }, "Downloading, ${(fetch.part * 100).toInt()}%").joinToString(" · "),
                            fetch.book?.cover,
                            Modifier.clickable { nav.navigate("book/$id") },
                        )
                    }
                    items(books, key = { "book:${it.id}" }) { b -> DownloadedBookRow(b, onOpen = { nav.navigate("book/${b.id}") }) { removingBook = b } }
                    if (list.items.isNotEmpty()) item(key = "music-title") { SectionTitle("Music", top = Space.Medium) }
                }
                if (list.items.isEmpty() && books.isEmpty() && booksComing.fetching.isEmpty()) {
                    item {
                        Text(
                            "Nothing downloaded yet. Tap Add music, or the download button on an album or playlist.",
                            style = TextStyles.Detail,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(Space.Page),
                        )
                    }
                }
                items(list.items.sortedByDescending { it.addedAt }, key = { it.key }) { item ->
                    val have = item.songIds.count { it in bytesOf }
                    val size = item.songIds.sumOf { bytesOf[it] ?: 0L }
                    OfflineRow(
                        item = item,
                        detail = listOf(
                            kindLabel(item.kind),
                            if (have == item.songIds.size) "${item.songIds.size} songs" else "$have of ${item.songIds.size} songs",
                            formatSize(size),
                        ).joinToString(" · "),
                        onClick = { open(nav, item) },
                    ) {
                        // Phone-only playlists are always kept; deleting the playlist removes its downloads.
                        if (!(item.kind == OfflineKind.PLAYLIST && LocalPlaylists.isLocal(item.id))) {
                            IconButton(onClick = { removing = item }) { Icon(Icons.Rounded.Close, "Remove") }
                        }
                    }
                }
                item {
                    Column(Modifier.padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                        HorizontalDivider()
                        // How music downloads and the covers kept on the phone are in Settings › Storage.
                        PageLink(
                            "Download settings",
                            "${if (settings.downloadWifiOnly) "Wi-Fi only" else "Any connection"} · ${qualityLabel(settings.downloadKbps)} · " +
                                (if (settings.downloadLimitMb > 0) "up to ${formatSize(settings.downloadLimitMb * 1024L * 1024L)}" else "no limit") + " · covers",
                            "downloadSettings",
                        ) { nav.navigate("settings/streaming") }
                        if (list.items.isNotEmpty() || books.isNotEmpty()) {
                            OutlinedButton(onClick = { removeAll = true }) { Text("Remove all downloads") }
                        }
                    }
                }
            }
        }
    }
    removing?.let { item -> RemoveDialog(item.name, onDismiss = { removing = null }) { graph.downloads.drop(item.key) } }
    removingBook?.let { b -> RemoveDialog(b.book?.title ?: "Audiobook", onDismiss = { removingBook = null }) { graph.bookDownloads.remove(b.id) } }
    if (stopAll) {
        AlertDialog(
            onDismissRequest = { stopAll = false },
            title = { Text("Stop all downloads?") },
            text = { Text("The ${list.waiting.size} songs still waiting won't download. Songs already downloaded stay. You can download anything again later.") },
            confirmButton = { TextButton(onClick = { stopAll = false; graph.downloads.stopAll() }) { Text("Stop all") } },
            dismissButton = { TextButton(onClick = { stopAll = false }) { Text("Keep going") } },
        )
    }
    if (removeAll) {
        AlertDialog(
            onDismissRequest = { removeAll = false },
            title = { Text("Remove all downloads?") },
            text = { Text("Everything will need a connection to play again. Playlists kept on this phone download again.") },
            confirmButton = {
                TextButton(onClick = {
                    removeAll = false
                    graph.downloads.removeAll()
                    graph.bookDownloads.removeAll()
                }) { Text("Remove all") }
            },
            dismissButton = { TextButton(onClick = { removeAll = false }) { Text("Keep") } },
        )
    }
}

private enum class PickTab(val label: String) { ALBUMS("Albums"), PLAYLISTS("Playlists"), ARTISTS("Artists") }

/** Tick albums, playlists or artists to keep them on the phone; untick to remove them again. */
@Composable
fun DownloadPickerScreen(nav: NavController) {
    val graph = LocalGraph.current
    val ids by graph.downloads.ids.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(PickTab.ALBUMS) }
    var query by rememberSaveable { mutableStateOf("") }
    val options by loadState(tab) {
        when (tab) {
            PickTab.ALBUMS -> graph.library.albums("name").map { it.offlineItem() }
            PickTab.PLAYLISTS -> graph.library.playlists().ifEmpty { graph.source.playlists() }.map { it.offlineItem() }
            PickTab.ARTISTS -> graph.library.artists().map { it.offlineItem() }
        }
    }
    val shown = remember(options, query) {
        val all = options.valueOrNull().orEmpty()
        val terms = query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
        if (terms.isEmpty()) all else all.filter { item -> terms.all { "${item.name} ${item.subtitle}".lowercase().contains(it) } }
    }
    val toggle: (OfflineItem) -> Unit = { item -> if (item.key in ids.items) graph.downloads.drop(item.key) else graph.downloads.choose(item) }

    Screen(title = "Add music", nav = nav) { padding ->
        val addMusicState = androidx.compose.foundation.lazy.rememberLazyListState()
        ListScrollBox(addMusicState, Modifier.fillMaxSize(), top = padding.calculateTopPadding()) {
            LazyColumn(
                state = addMusicState,
                modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
                contentPadding = PaddingValues(bottom = bottomBarPadding(Space.Section)),
            ) {
                item {
                    Column(Modifier.padding(horizontal = Space.Page, vertical = Space.Tight), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                            PickTab.entries.forEach { t ->
                                SiansaChip(selected = tab == t, onClick = { tab = t }, label = { Text(t.label) })
                            }
                        }
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            leadingIcon = { Icon(Icons.Rounded.Search, null) },
                            placeholder = { Text("Find ${tab.label.lowercase()}") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = FieldShape.Line,
                        )
                    }
                }
                val visible = shown
                if (visible.size > 1) {
                    item(key = "all") {
                        val allChosen = visible.all { it.key in ids.items }
                        Row(Modifier.fillMaxWidth().padding(horizontal = Space.Small), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = {
                                if (allChosen) graph.downloads.dropAll(visible.map { it.key })
                                else graph.downloads.chooseAll(visible.filterNot { it.key in ids.items })
                            }) {
                                Text(
                                    if (allChosen) "Remove all ${visible.size} ${tab.label.lowercase()}"
                                    else "Download all ${visible.size} ${tab.label.lowercase()}",
                                )
                            }
                        }
                    }
                }
                if (query.isBlank()) {
                    item(key = "liked") {
                        val liked = remember { likedOfflineItem() }
                        OfflineRow(liked, "All your liked songs, kept up to date", onClick = { toggle(liked) }) {
                            Checkbox(checked = liked.key in ids.items, onCheckedChange = { toggle(liked) })
                        }
                    }
                }
                when (val o = options) {
                    is Load.Loading -> item {
                        Box(Modifier.fillMaxWidth().padding(Space.Large), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent) }
                    }
                    is Load.Err -> item { ErrorText(o.message) }
                    is Load.Ok -> {
                        if (o.value.isEmpty()) item {
                            Text(
                                "Nothing here yet. Sync your library first (Settings › Your server, under your server).",
                                style = TextStyles.Detail,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(Space.Page),
                            )
                        }
                        items(shown, key = { it.key }) { item ->
                            OfflineRow(item, item.subtitle, onClick = { toggle(item) }) {
                                Checkbox(checked = item.key in ids.items, onCheckedChange = { toggle(item) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineRow(item: OfflineItem, detail: String, onClick: () -> Unit, trailing: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = Space.Page, end = Space.Tight, top = Space.Small, bottom = Space.Small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val shape = if (item.kind == OfflineKind.ARTIST) CircleShape else RoundedCornerShape(Corner.Piece)
        if (item.kind == OfflineKind.LIKED) {
            Box(
                Modifier.size(52.dp).clip(shape).background(Brush.linearGradient(listOf(LikedGradient.first, LikedGradient.second))),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Favorite, null, tint = Color.White, modifier = Modifier.size(IconSize.Normal)) }
        } else {
            Cover(item.cover, 150, Modifier.size(52.dp), shape)
        }
        Spacer(Modifier.width(Space.Medium))
        Column(Modifier.weight(1f)) {
            Text(item.name, style = TextStyles.Body, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail.isNotBlank()) {
                Text(detail, style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        trailing()
    }
}

private fun kindLabel(kind: OfflineKind) = when (kind) {
    OfflineKind.ALBUM -> "Album"
    OfflineKind.PLAYLIST -> "Playlist"
    OfflineKind.ARTIST -> "Artist"
    OfflineKind.LIKED -> "Liked songs"
    OfflineKind.SONG -> "Song"
}

private fun open(nav: NavController, item: OfflineItem) = when (item.kind) {
    OfflineKind.ALBUM -> nav.navigate("album/${item.id}")
    OfflineKind.PLAYLIST -> nav.navigate("playlist/${item.id}")
    OfflineKind.ARTIST -> nav.navigate("artist/${item.id}")
    OfflineKind.LIKED -> nav.navigate("liked")
    OfflineKind.SONG -> nav.openSongDetails(item.id)
}

internal fun formatSize(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "%.0f MB".format(bytes / (1L shl 20).toDouble())
    else -> "%.0f KB".format(bytes / 1024.0)
}

/** How a downloaded song was saved: "Original" or "Opus 160". */
fun downloadQualityLabel(kbps: Int): String = if (kbps > 0) "Opus $kbps" else "Original"

/**
 * Every downloaded song, wherever it came from (album, playlist, artist, Liked songs or one song), with
 * how much room it takes. Tick songs, or Select all, and remove them together. Removed songs aren't
 * downloaded again when a playlist is checked for new songs.
 */
@Composable
fun DownloadedSongsScreen(nav: NavController) {
    val graph = LocalGraph.current
    val list by graph.downloads.list.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var confirm by remember { mutableStateOf(false) }
    val songs = remember(list.done, query) {
        val terms = query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
        list.done
            .filter { d -> terms.all { "${d.song.title} ${d.song.artist} ${d.song.album}".lowercase().contains(it) } }
            .sortedWith(compareBy({ it.song.artist.lowercase() }, { it.song.album.lowercase() }, { it.song.disc ?: 1 }, { it.song.track ?: 0 }))
    }
    // Songs that are gone (removed elsewhere) can't stay ticked.
    LaunchedEffect(list.done) { selected = selected intersect list.done.mapTo(HashSet()) { it.song.id } }
    val selectedBytes = list.done.filter { it.song.id in selected }.sumOf { it.bytes }

    Screen(title = "Downloaded songs", nav = nav) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            Column(Modifier.padding(horizontal = Space.Page, vertical = Space.Tight), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                Text(
                    "${list.done.size} songs · ${formatSize(list.done.sumOf { it.bytes })}",
                    style = TextStyles.Body,
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    placeholder = { Text("Find a song, artist or album") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = FieldShape.Line,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val allShown = songs.isNotEmpty() && songs.all { it.song.id in selected }
                    TextButton(onClick = {
                        selected = if (allShown) selected - songs.mapTo(HashSet()) { it.song.id } else selected + songs.map { it.song.id }
                    }, enabled = songs.isNotEmpty()) { Text(if (allShown) "Clear selection" else "Select all") }
                    Spacer(Modifier.weight(1f))
                    FilledTonalButton(onClick = { confirm = true }, enabled = selected.isNotEmpty()) {
                        Text(if (selected.isEmpty()) "Remove" else "Remove ${selected.size} · ${formatSize(selectedBytes)}")
                    }
                }
            }
            if (list.done.isEmpty()) {
                Text(
                    "No songs on the phone yet.",
                    style = TextStyles.Detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(Space.Page),
                )
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomBarPadding(Space.Section))) {
                items(songs, key = { it.song.id }) { d ->
                    val ticked = d.song.id in selected
                    val toggle = { selected = if (ticked) selected - d.song.id else selected + d.song.id }
                    Row(
                        Modifier.fillMaxWidth().clickable(onClick = toggle).padding(start = Space.Page, end = Space.Tight, top = Space.Small, bottom = Space.Small),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Cover(d.song.cover, 150, Modifier.size(48.dp), RoundedCornerShape(Corner.Piece))
                        Spacer(Modifier.width(Space.Medium))
                        Column(Modifier.weight(1f)) {
                            Text(d.song.title, style = TextStyles.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOf(d.song.artist, formatSize(d.bytes), downloadQualityLabel(d.kbps)).filter { it.isNotBlank() }.joinToString(" · "),
                                style = TextStyles.Small,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Checkbox(checked = ticked, onCheckedChange = { toggle() })
                    }
                }
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(if (selected.size == 1) "Remove 1 song?" else "Remove ${selected.size} songs?") },
            text = { Text("They'll need a connection to play again, and playlists won't download them back. Download the album or playlist again to get them back.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    graph.downloads.removeSongs(selected)
                    selected = emptySet()
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Keep") } },
        )
    }
}

/**
 * "25 songs · 782 MB of 5.0 GB · 2 books · 1.3 GB": the limit is the music's, so it stands beside it. With only books
 * on the phone, just those.
 */
internal fun downloadTotal(songs: Int, bytes: Long, limitMb: Int, books: Int, bookBytes: Long): String {
    val music = "$songs songs · ${formatSize(bytes)}" + if (limitMb > 0) " of ${formatSize(limitMb * 1024L * 1024L)}" else ""
    val listening = if (books > 0) "${countWords(books, 0)} · ${formatSize(bookBytes)}" else null
    return listOfNotNull(music.takeIf { songs > 0 || listening == null }, listening).joinToString(" · ")
}

/** The way to [DownloadingNowScreen], with how much is coming and how fast. */
@Composable
private fun DownloadingNowLink(nav: NavController) {
    val graph = LocalGraph.current
    val progress by graph.downloads.progress.collectAsStateWithLifecycle()
    val books by graph.bookDownloads.state.collectAsStateWithLifecycle()
    val what = countWords(books.fetching.size, progress.coming.size)
    val speed = everySecond(what != null) { graph.transfers.speed() }
    PageLink("Downloading now", what ?: "What's on its way, and how fast", "downloadingNow", value = if (what == null) "Nothing" else speed?.let(::formatSpeed)) {
        nav.navigate(DOWNLOADING_PAGE)
    }
}

/** A downloaded audiobook: its author and size; a tap opens its page, ✕ removes it from the phone. */
@Composable
internal fun DownloadedBookRow(b: DownloadedBook, picture: @Composable () -> Unit = { SavedCover(b.book?.cover) }, onOpen: () -> Unit, onRemove: () -> Unit) {
    SavedRow(
        b.book?.title ?: "Audiobook",
        listOfNotNull(b.book?.author?.takeIf { it.isNotBlank() }, formatSize(b.bytes)).joinToString(" · "),
        b.book?.cover,
        Modifier.clickable(onClick = onOpen).testTag("downloadedBook-${b.id}"),
        picture,
    ) { IconButton(onClick = onRemove) { Icon(Icons.Rounded.Close, "Remove") } }
}

/** Pause or Resume next to the download totals: a small pill with an icon, the height of the text beside it. */
@Composable
internal fun DownloadControl(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(Corner.Card))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = Space.Medium, vertical = Space.Small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(IconSize.Small), tint = Accent)
        Spacer(Modifier.width(Space.Small))
        Text(label, style = TextStyles.Detail.medium, fontWeight = FontWeight.SemiBold)
    }
}

/** The progress line with the ✕ that stops every download still waiting (issue #235). */
@Composable
internal fun ProgressWithStop(progress: Float, onStop: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.weight(1f).testTag("downloadProgress"), trackColor = ProgressTrack)
        StopAllButton(onStop)
    }
}

@Composable
private fun StopAllButton(onStop: () -> Unit) {
    IconButton(onClick = onStop, modifier = Modifier.testTag("stopAllDownloads")) {
        Icon(Icons.Rounded.Close, "Stop all downloads")
    }
}

/** The Pause control as it shows while downloading, for the spacing test. */
@Composable
internal fun DownloadControlForTest() = DownloadControl(Icons.Rounded.Pause, "Pause") { }

/**
 * Settings › Storage's downloads (everything Downloads had in Settings): the music kept on the phone
 * (opening Downloads to see, add or remove it), on which connections and at what quality it downloads, the storage
 * limit, Remove all downloads, and the covers kept on the phone (Download all covers and the image cache).
 */
@Composable
internal fun DownloadsGroup(nav: NavController) {
    val graph = LocalGraph.current
    val list by graph.downloads.list.collectAsStateWithLifecycle()
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    var removeAll by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { graph.downloads.refresh() }
    val used = list.done.sumOf { it.bytes }
    val books by graph.bookDownloads.books.collectAsStateWithLifecycle()
    val total = downloadTotal(list.done.size, used, settings.downloadLimitMb, books.size, books.sumOf { it.bytes })
    SettingsGroup("Downloads") {
        PageLink("Your downloads", "See, add or remove music and audiobooks", "dataDownloads", value = total) { nav.navigate("downloads") }
        DownloadingNowLink(nav)
        SwitchRow(
            "Download on Wi-Fi only",
            if (settings.downloadWifiOnly) "A VPN counts as mobile data, so nothing downloads while one is on."
            else "Downloads on any connection, including mobile data and a VPN.",
            settings.downloadWifiOnly, tag = "downloadWifiOnly",
        ) { on ->
            graph.settings.setDownloads(wifiOnly = on)
            graph.downloads.retry()
        }
        PickOne(
            "Download quality", settings.downloadKbps, downloadQualities, "download-quality", ::qualityLabel,
            hint = ServerWords.downloadHint(settings.sourceKind), optionTag = { "$it" },
        ) { graph.settings.setDownloads(kbps = it) }
        PickOne(
            "Storage limit", settings.downloadLimitMb, downloadLimits, "download-limit", { if (it == 0) "No limit" else formatSize(it * 1024L * 1024L) },
            hint = "Music stops downloading when the limit is reached. Remove some to make room. Audiobooks don't count.", optionTag = { "$it" },
        ) {
            graph.settings.setDownloads(limitMb = it)
            graph.downloads.retry()
        }
        if (list.items.isNotEmpty() || books.isNotEmpty()) {
            ActionRow("Remove all downloads", "Remove", "removeAllDownloads", hint = total, kind = ActionKind.REMOVES) { removeAll = true }
        }
    }
    if (removeAll) {
        AlertDialog(
            onDismissRequest = { removeAll = false },
            title = { Text("Remove all downloads?") },
            text = { Text("Everything will need a connection to play again. Playlists kept on this phone download again.") },
            confirmButton = {
                TextButton(onClick = {
                    removeAll = false
                    graph.downloads.removeAll()
                    graph.bookDownloads.removeAll()
                }) { Text("Remove all") }
            },
            dismissButton = { TextButton(onClick = { removeAll = false }) { Text("Keep") } },
        )
    }
}

/**
 * Download all covers (issue #302), in Settings › Storage's Covers on the phone: the switch, when it may run, a
 * network check, and its progress with Stop or Download covers now.
 */
@Composable
internal fun CoversGroup() {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    var refresh by remember { mutableIntStateOf(0) }
    SettingsGroup("Covers", tag = "covers-on-the-phone") {
    Hint("Covers and artist photos are kept on the phone as you see them, and new music gets its covers when Siansa finds it. Download all covers fetches every one now, so browsing never waits and they're there offline. Albums' animated covers come whole while Animated covers is on; they can be 100 MB each. Choose No limit under Image cache, or the oldest covers are removed again.")
    val download by CoverDownload.progress.collectAsStateWithLifecycle()
    // Check the network again once a download finishes.
    var wasRunning by remember { mutableStateOf(false) }
    LaunchedEffect(download.running) {
        if (wasRunning && !download.running) refresh++
        wasRunning = download.running
    }
    val network by loadState(refresh to settings.coverDownloadAnyWifi) {
        withContext(Dispatchers.IO) { CoverDownload.whyNot(context, graph.settings.current) }
    }
    val now = when (val n = network) {
        is Load.Loading -> "Checking the network…"
        is Load.Ok -> n.value?.let { "Not now: $it." } ?: "Can run on this network now."
        is Load.Err -> "Couldn't check the network: ${n.message}"
    }
    if (download.running) {
        LinearProgressIndicator(
            progress = { if (download.total > 0) download.done.toFloat() / download.total else 0f },
            modifier = Modifier.fillMaxWidth(),
            trackColor = ProgressTrack,
        )
        ActionRow(
            "Downloading covers", "Stop", "coverDownloadStop",
            // Before the covers, the artists are looked up for their photos (Looking up artist photos: 40 of 900).
            hint = download.note?.takeIf { download.total == 0 }
                ?: ("Checked ${download.done} of ${download.total} · ${download.downloaded} downloaded" + if (download.failed > 0) " · ${download.failed} failed" else ""),
        ) { CoverDownload.stop(context) }
    } else {
        ActionRow("Download all covers", "Download", "coverDownloadStart", hint = listOfNotNull(download.note, now).joinToString(" ")) {
            CoverDownload.startNow(context, graph)
            refresh++
        }
    }
    SwitchRow(
        "Download covers on Wi-Fi only",
        if (settings.coverDownloadWifiOnly) "A VPN counts as mobile data, so nothing downloads while one is on." else "Downloads on any connection, including mobile data and a VPN.",
        settings.coverDownloadWifiOnly, tag = "coverWifiOnly",
    ) { on ->
        graph.settings.setCoverDownload(wifiOnly = on)
        refresh++
    }
    if (settings.coverDownloadWifiOnly) {
        SwitchRow(
            "On any Wi-Fi, not just at home",
            if (settings.coverDownloadAnyWifi) "Downloads on any Wi-Fi network."
            else "Home means the phone is on Wi-Fi and reaches your server's address on that network. If your server is reached by a domain name, this can't be told apart; use any Wi-Fi instead.",
            settings.coverDownloadAnyWifi, tag = "coverAnyWifi",
        ) { on ->
            graph.settings.setCoverDownload(anyWifi = on)
            refresh++
        }
    }
    // The image cache, with the covers it keeps (issue #780).
    ImageCacheSection()
    }
}

/**
 * The image cache (issue #780, moved here from Storage, next to Download all covers): what covers and artist photos
 * take on the phone, its largest size and a way to clear it. A new size applies after the app restarts.
 */
@Composable
internal fun ImageCacheSection() {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    // The size the image loader runs with, from the app's start: kept however this list item scrolls or the page is
    // left and opened again, so "Restart now" stays until the restart (issue #780).
    val atStart = app.siansa.imageCacheMbInUse ?: settings.imageCacheMb
    var refresh by remember { mutableIntStateOf(0) }
    val used by loadState("image-cache-$refresh") {
        withContext(Dispatchers.IO) { (SingletonImageLoader.get(context).diskCache?.size ?: 0L) + CoverStore.sizeBytes() }
    }
    val index = cacheSizes.indexOf(settings.imageCacheMb).takeIf { it >= 0 } ?: cacheSizes.lastIndex
    // A slider over the sizes, No limit at its end; the size shows beside it.
    SliderRow(
        "Image cache", index, cacheSizes.indices, "imageCache",
        hint = "Covers and artist photos are saved as they load, so they show at once next time, also offline. The oldest are removed when the cache is full; with no limit nothing is removed.",
        label = { cacheSizes[it].let { mb -> if (mb <= 0) "No limit" else formatMb(mb) } },
    ) { graph.settings.setImageCacheMb(cacheSizes[it]) }
    ActionRow(
        "Clear image cache", "Clear", "imageCacheClear",
        hint = used.valueOrNull()?.let { bytes -> if (settings.imageCacheMb <= 0) "In use: ${formatBytes(bytes)}" else "In use: ${formatBytes(bytes)} of ${formatMb(settings.imageCacheMb)}" },
    ) {
        scope.launch {
            withContext(Dispatchers.IO) {
                val loader = SingletonImageLoader.get(context)
                loader.memoryCache?.clear()
                loader.diskCache?.clear()
                CoverStore.clear()
                AnimatedCovers.forget(graph)
            }
            AppLog.i("Downloads", "Image cache cleared")
            refresh++
        }
    }
    if (settings.imageCacheMb != atStart) {
        ActionRow("Restart Siansa", "Restart", "imageCacheRestart", hint = "The new size applies after the app restarts.", kind = ActionKind.SAVES) { restartApp(context) }
    }
}
