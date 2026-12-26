package app.siansa.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.ArrowCircleDown
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.data.RecentPlay
import app.siansa.data.Song
import app.siansa.log.AppLog
import app.siansa.offline.OfflineItem
import app.siansa.offline.OfflineKind
import app.siansa.offline.offlineItem
import kotlinx.coroutines.launch

/** What Pin to Home puts in Home's Shortcuts: [route] ([app.siansa.data.shortcutRoute]: a mix by its kind), and what its tile shows. */
internal data class PagePin(val route: String, val title: String, val cover: String?)

/** Whether [pin] is in Home's Shortcuts, and a tap that puts it in or takes it out, with a word to say so. */
@Composable
internal fun rememberPinToggle(pin: PagePin?): Pair<Boolean, () -> Unit> {
    val graph = LocalGraph.current
    val launcher = rememberPlayLauncher()
    val pinned by graph.pinnedShortcuts.state.collectAsStateWithLifecycle()
    // Read from the phone when first asked for: until then it would say "not pinned".
    LaunchedEffect(Unit) { graph.pinnedShortcuts.all() }
    val on = pin != null && pinned.orEmpty().any { it.route == pin.route }
    return on to {
        if (pin != null) {
            graph.scope.launch {
                if (on) graph.pinnedShortcuts.unpin(pin.route) else graph.pinnedShortcuts.pin(RecentPlay(pin.route, pin.title, pin.cover, System.currentTimeMillis()))
            }
            AppLog.i("Home", "Shortcuts: ${if (on) "unpinned" else "pinned"} ${pin.route}")
            launcher.notify(if (on) "Taken out of Shortcuts" else "Added to Shortcuts")
        }
    }
}

/**
 * The sheet behind a page's + (style kit › Page buttons): the same four lines in the same order on every page — Pin to
 * Home, Download, Add to queue, Add to playlist — then what only this page has ([extras]: an album's Play next, rating
 * and images; a mix's Save as playlist). [pinned] null leaves out Pin to Home, [download] null leaves out Download.
 */
@Composable
internal fun PageActions(
    title: String,
    details: String,
    cover: String?,
    roundCover: Boolean,
    pinned: Boolean?,
    download: AlbumDownload?,
    onPin: () -> Unit,
    onDownload: () -> Unit,
    onQueue: () -> Unit,
    onPlaylist: () -> Unit,
    // False for a list too long to take whole (a genre): no Download, Add to queue or Add to playlist.
    wholeList: Boolean = true,
    extras: @Composable ColumnScope.() -> Unit = {},
) {
    Column(Modifier.navigationBarsPadding().padding(bottom = Space.Small).testTag("pageActions")) {
        Row(Modifier.padding(horizontal = Space.Section), verticalAlignment = Alignment.CenterVertically) {
            LocalCoverDraw.current(cover, 120, Modifier.size(48.dp), if (roundCover) CircleShape else RoundedCornerShape(Corner.Piece), null)
            Spacer(Modifier.width(Space.Medium))
            Column(Modifier.weight(1f)) {
                Text(title, style = TextStyles.Heading, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (details.isNotBlank()) Text(
                    details, style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(Space.Medium))
        HorizontalDivider()
        if (pinned != null) {
            if (pinned) ActionLine(Icons.Rounded.PushPin, "Pinned to Home", "Tap to take it out of Shortcuts", tag = "pagePin", accent = true, onClick = onPin)
            else ActionLine(Icons.Outlined.PushPin, "Pin to Home", "Puts it in Home's Shortcuts", tag = "pagePin", onClick = onPin)
        }
        if (wholeList && download != null) when {
            !download.chosen -> ActionLine(Icons.Outlined.ArrowCircleDown, "Download", "For listening without a connection", tag = "pageDownload", onClick = onDownload)
            download.all -> ActionLine(Icons.Rounded.DownloadForOffline, "Downloaded", "${songsWord(download.total)} on this phone. Tap to remove.", tag = "pageDownload", accent = true, onClick = onDownload)
            else -> ActionLine(null, "Downloading", "${download.done} of ${download.total}. Tap to remove.", tag = "pageDownload", progress = download.done.toFloat() / download.total.coerceAtLeast(1), onClick = onDownload)
        }
        if (wholeList) {
            ActionLine(Icons.AutoMirrored.Rounded.QueueMusic, "Add to queue", tag = "pageQueue", onClick = onQueue)
            ActionLine(Icons.AutoMirrored.Rounded.PlaylistAdd, "Add to playlist", tag = "pagePlaylist", more = true, onClick = onPlaylist)
        }
        extras()
    }
}

internal fun songsWord(n: Int) = if (n == 1) "1 song" else "$n songs"

/**
 * Where a list's download is when it has no item of its own (a mix): each of its songs chosen on its own, so it is
 * "chosen" once they all are.
 */
internal fun songsDownload(songIds: List<String>, chosenKeys: Set<String>, done: Set<String>): AlbumDownload {
    val chosen = songIds.isNotEmpty() && songIds.all { songKey(it) in chosenKeys }
    return AlbumDownload.of(chosen, songIds, done)
}

private fun songKey(id: String) = OfflineItem.key(OfflineKind.SONG, id)

/** What a page says after adding [n] of its songs to the queue, from its sheet or from its buttons. */
internal fun queuedWords(n: Int): String = if (n == 0) "Nothing to add: none of its songs are downloaded" else "${songsWord(n)} added to the queue"

/**
 * [PageActions] as a sheet over a page, doing what each line says, for [songs]. [offline] is what Download keeps on
 * the phone (an album, a playlist, an artist); null for a list that has none of its own (a mix), whose songs are then
 * downloaded one by one. [extras] gets a close for its own lines.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PageActionsSheet(
    title: String,
    details: String,
    cover: String?,
    pin: PagePin?,
    offline: OfflineItem?,
    songs: List<Song>,
    onDismiss: () -> Unit,
    roundCover: Boolean = false,
    logTag: String = "Page",
    // False for a genre: only Pin to Home (see [PageActions]).
    wholeList: Boolean = true,
    extras: @Composable ColumnScope.(close: () -> Unit) -> Unit = {},
) {
    val graph = LocalGraph.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val ids by graph.downloads.ids.collectAsStateWithLifecycle()
    val songIds = remember(songs) { songs.map { it.id } }
    val download = if (offline != null) AlbumDownload.of(offline.key in ids.items, songIds, ids.done) else songsDownload(songIds, ids.items, ids.done)
    val (pinned, togglePin) = rememberPinToggle(pin)
    var picking by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    val say: (String) -> Unit = { message -> scope.launch { snack.showSnackbar(message) } }
    if (picking) {
        AddToPlaylistDialog(songs) { message ->
            picking = false
            onDismiss()
            if (message != null) say(message)
        }
        return
    }
    if (removing) {
        RemoveDialog(title, onDismiss = { removing = false }) {
            if (offline != null) graph.downloads.drop(offline.key) else songs.forEach { graph.downloads.drop(it.offlineItem().key) }
            removing = false
            onDismiss()
        }
        return
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        PageActions(
            title, details, cover, roundCover,
            pinned = if (pin != null) pinned else null,
            download = if (songs.isNotEmpty() || download.chosen) download else null,
            onPin = { togglePin(); onDismiss() },
            onDownload = {
                if (download.chosen) removing = true else {
                    AppLog.i(logTag, "$title: download chosen from its +")
                    if (offline != null) graph.downloads.choose(offline, songs)
                    else songs.forEach { graph.downloads.choose(it.offlineItem(), listOf(it)) }
                    onDismiss()
                    say("Downloading $title")
                }
            },
            onQueue = {
                val n = graph.player.addToQueue(songs)
                AppLog.i(logTag, "$title: $n songs added to the queue")
                onDismiss()
                say(queuedWords(n))
            },
            onPlaylist = { picking = true },
            extras = { extras(onDismiss) },
            wholeList = wholeList,
        )
    }
}
