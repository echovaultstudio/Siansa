package app.siansa.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import app.siansa.data.LocalPlaylists
import app.siansa.data.PlaylistDetail
import app.siansa.data.PlaylistEditor
import app.siansa.data.cover
import app.siansa.log.AppLog
import app.siansa.offline.offlineItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope

/**
 * The three dots of a playlist in a list ([PlaylistMoreButton]): they open the sheet behind the + of the playlist's own
 * page, with the same lines. One for a whole list ([rememberPlaylistMore]), so what the sheet asks next (a new name,
 * a picture) and a change on its way stay when the row goes or moves.
 */
internal class PlaylistMore {
    /** One tap on a playlist's dots. */
    class Asked(val id: String)

    var asked by mutableStateOf<Asked?>(null)
        private set

    /** The playlist being read, until its sheet opens: its dots wait. */
    var reading by mutableStateOf<String?>(null)

    fun open(id: String) {
        reading = id
        asked = Asked(id)
    }
}

/** A list's [PlaylistMore], with the sheet of the playlist whose dots were tapped. */
@Composable
internal fun rememberPlaylistMore(): PlaylistMore {
    val more = remember { PlaylistMore() }
    val scope = rememberCoroutineScope()
    more.asked?.let { asked -> key(asked) { PlaylistMoreSheet(asked.id, scope) { if (more.asked === asked) more.reading = null } } }
    return more
}

@Composable
internal fun PlaylistMoreButton(more: PlaylistMore, id: String) =
    MoreButton("More", { more.open(id) }, Modifier.testTag("playlistMore"), enabled = more.reading != id)

/** The + sheet of the playlist [id], over a list. [onRead] runs once its songs are read, or can't be. */
@Composable
private fun PlaylistMoreSheet(id: String, scope: CoroutineScope, onRead: () -> Unit) {
    val graph = LocalGraph.current
    val launcher = rememberPlayLauncher()
    var detail by remember { mutableStateOf<PlaylistDetail?>(null) }
    var open by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        try {
            val kept = if (LocalPlaylists.isLocal(id)) null else graph.playlistCache.kept(id)
            detail = readPlaylist(graph, id, fromServer = false)
            onRead()
            // As its page does: the copy on the phone at once, then what the server has by now.
            if (kept != null) {
                val fresh = graph.playlistCache.refresh(id)
                if (playlistChanged(kept, fresh)) detail = readPlaylist(graph, id, fromServer = false)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Playlist", "The options of playlist $id: ${e.message}")
            if (detail == null) launcher.notify(e.message?.takeIf { it.isNotBlank() } ?: "Couldn't open the playlist")
            onRead()
        }
    }
    val d = detail ?: return
    val heard by loadState("heard-at-playlist") { lastHeard(graph) }
    val only = rememberOnlyShelf()
    val songs = remember(d, heard, only) { playlistOrder(d.songs, graph.listSort.get("playlist"), heard.valueOrNull(), only).map { d.songs[it] } }
    // The list shows a change by itself: the library says it changed.
    val ownLines = playlistActions(
        d.playlist, PlaylistEditor.canEdit(d.playlist, graph.settings.current.navidromeUser), notify = launcher::notify,
        onChanged = {}, onDeleted = {}, onMoved = {}, scope = scope,
    )
    if (open) PageActionsSheet(
        title = d.playlist.name,
        details = songsWord(songs.size),
        cover = d.playlist.coverArt,
        pin = PagePin("playlist/$id", d.playlist.name, songs.firstOrNull()?.cover),
        // A phone playlist's songs download one by one, as on its page.
        offline = if (LocalPlaylists.isLocal(id)) null else d.playlist.offlineItem(),
        songs = songs,
        wholeSongs = d.songs,
        onDismiss = { open = false },
        wholeList = songs.isNotEmpty(),
        extras = ownLines,
    )
}
