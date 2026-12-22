package app.siansa.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.data.Song

/**
 * Whether the player has [songs] loaded (issue #644): the queue starts with exactly those songs, in any order (a
 * shuffled start, or a list played shuffled), with songs added after them by keep playing or a radio allowed. Then a
 * page's Play button for those songs shows ⏸ while they play, and pauses or resumes them instead of starting over.
 */
internal fun listLoaded(queue: List<Song>, songs: List<Song>): Boolean {
    if (songs.isEmpty() || queue.size < songs.size) return false
    val wanted = songs.map { it.id }
    return queue.take(songs.size).map { it.id }.sorted() == wanted.sorted()
}

/** What a Play button for a list shows and does: [playing] shows ⏸; [press] pauses or resumes it when loaded, else [start]s it. */
class ListPlayback(val loaded: Boolean, val playing: Boolean, private val toggle: () -> Unit) {
    fun press(start: () -> Unit) = if (loaded) toggle() else start()

    companion object {
        /** Nothing of the list is playing: a tap starts it. */
        val IDLE = ListPlayback(loaded = false, playing = false) {}
    }
}

/** [ListPlayback] for [songs], following the player as it plays and pauses. */
@Composable
fun rememberListPlayback(songs: List<Song>): ListPlayback {
    val graph = LocalGraph.current
    val state by graph.player.state.collectAsStateWithLifecycle()
    val loaded = state.hasMedia && listLoaded(state.queue, songs)
    return ListPlayback(loaded, loaded && state.isPlaying) { graph.player.togglePlay() }
}

/** The inside of a "Play" button that follows [playing]: ▶ Play, or ⏸ Pause. */
@Composable
fun PlayPauseLabel(playing: Boolean) {
    Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null)
    Spacer(Modifier.width(Space.Tight))
    Text(if (playing) "Pause" else "Play")
}

/**
 * What the Play of each of a row's things shows and does, from one look at the player: ⏸ on the one whose songs are
 * playing, which its press pauses or plays on; any other starts by its own [HomeItem.play].
 */
class RowPlayback(private val loaded: Set<String>, private val running: Boolean, private val toggle: () -> Unit) {
    fun playing(item: HomeItem): Boolean = item.playing || (running && item.key in loaded)

    fun press(item: HomeItem, start: (() -> Unit)? = item.play) { if (item.key in loaded) toggle() else start?.invoke() }

    companion object {
        /** None of them is playing. */
        val IDLE = RowPlayback(emptySet(), false) {}
    }
}

/** [RowPlayback] for [items], following the player as it plays and pauses. Things with no songs of their own are left out. */
@Composable
fun rememberRowPlayback(items: List<HomeItem>): RowPlayback {
    if (items.none { it.songs.isNotEmpty() }) return RowPlayback.IDLE
    val graph = LocalGraph.current
    val state by graph.player.state.collectAsStateWithLifecycle()
    val loaded = remember(items, state.queue, state.auto, state.hasMedia) {
        if (!state.hasMedia) emptySet() else items.filter { queueIsList(state.queue, state.auto, it.songs) }.mapTo(HashSet()) { it.key }
    }
    return RowPlayback(loaded, state.isPlaying) { graph.player.togglePlay() }
}
