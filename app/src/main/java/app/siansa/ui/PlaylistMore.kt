package app.siansa.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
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
internal class PlaylistMore(asked: Asked? = null, private var turns: Int = 0) {
    /** One tap on a playlist's dots, the [turn]th of its list: no two have the same, also after one is [gone]. */
    data class Asked(val id: String, val turn: Int)

    var asked by mutableStateOf(asked)
        private set

    /** The playlist being read, until its sheet opens: its dots wait. */
    var reading by mutableStateOf<String?>(null)
        private set

    /** Counts the changes that finished, also one asked for before the sheet that is open now: it reads again. */
    var changes by mutableIntStateOf(0)
        private set

    fun open(id: String) {
        reading = id
        asked = Asked(id, ++turns)
    }

    /** The playlist of [which] is read, or can't be. */
    fun read(which: Asked) {
        if (asked == which) reading = null
    }

    fun changed() {
        changes++
    }

    /** The playlist [id] isn't in Siansa any more, or can't be read: nothing is left to ask about it. */
    fun gone(id: String) {
        if (reading == id) reading = null
        asked?.let { if (it.id == id) asked = null }
    }

    companion object {
        /** Whose sheet it is outlives the screen, so a picture picked while Android made the screen anew still arrives. */
        val Saver = listSaver<PlaylistMore, Any?>(
            save = { more -> listOf(more.turns, more.asked?.id, more.asked?.turn) },
            restore = { (turns, id, turn) -> PlaylistMore(id?.let { Asked(it as String, turn as Int) }, turns as Int) },
        )
    }
}

/** A list's [PlaylistMore], with the sheet of the playlist whose dots were tapped. */
@Composable
internal fun rememberPlaylistMore(): PlaylistMore {
    val more = rememberSaveable(saver = PlaylistMore.Saver) { PlaylistMore() }
    val scope = rememberCoroutineScope()
    // The list's, as [scope]: how a change went is said also when another playlist's dots were tapped meanwhile.
    val launcher = rememberPlayLauncher()
    more.asked?.let { asked -> key(asked.turn) { PlaylistMoreSheet(more, asked, scope, launcher::notify) } }
    return more
}

@Composable
internal fun PlaylistMoreButton(more: PlaylistMore, id: String) =
    MoreButton("More", { more.open(id) }, Modifier.testTag("playlistMore"), enabled = more.reading != id)

/** The + sheet of the playlist that was [asked] for, over a list. */
@Composable
private fun PlaylistMoreSheet(more: PlaylistMore, asked: PlaylistMore.Asked, scope: CoroutineScope, notify: (String) -> Unit) {
    val graph = LocalGraph.current
    val id = asked.id
    var detail by remember { mutableStateOf<PlaylistDetail?>(null) }
    var open by rememberSaveable { mutableStateOf(true) }
    val before = remember { more.changes }
    LaunchedEffect(more.changes) {
        try {
            val changedHere = more.changes != before
            val kept = if (changedHere || LocalPlaylists.isLocal(id)) null else graph.playlistCache.kept(id)
            detail = readPlaylist(graph, id, fromServer = changedHere)
            more.read(asked)
            // As its page does: the copy on the phone at once, then what the server has by now.
            if (kept != null) {
                val fresh = graph.playlistCache.refresh(id)
                if (playlistChanged(kept, fresh)) detail = readPlaylist(graph, id, fromServer = false)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Playlist", "The options of playlist $id: ${e.message}")
            if (detail == null) {
                if (open) notify(e.message?.takeIf { it.isNotBlank() } ?: "Couldn't open the playlist")
                more.gone(id)
            }
        }
    }
    val d = detail ?: return
    val heard by loadState("heard-at-playlist") { lastHeard(graph) }
    val only = rememberOnlyShelf()
    val songs = remember(d, heard, only) { playlistOrder(d.songs, graph.listSort.get("playlist"), heard.valueOrNull(), only).map { d.songs[it] } }
    // The list shows a change by itself (the library says it changed); the sheet reads it again.
    val ownLines = playlistActions(
        d.playlist, PlaylistEditor.canEdit(d.playlist, graph.settings.current.navidromeUser), notify = notify,
        onChanged = more::changed, onDeleted = { more.gone(id) }, onMoved = { more.gone(id) }, scope = scope,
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
