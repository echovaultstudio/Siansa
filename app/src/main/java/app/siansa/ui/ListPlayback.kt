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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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

/**
 * The album or playlist one of Home's cards started last ([HomeItem.page]), with its songs, which are only read then: its
 * ▶ can show ⏸ while they play. One is enough, as only one can be the queue.
 */
internal object StartedList {
    private var last by mutableStateOf<Pair<String, List<Song>>?>(null)

    fun started(page: String, songs: List<Song>) { last = page to songs }

    /** [page]'s songs when it's the one started last, else none. */
    fun songsOf(page: String): List<Song> = last?.takeIf { page.isNotEmpty() && it.first == page }?.second.orEmpty()
}

/**
 * [RowPlayback] for [items], following the player as it plays and pauses. An album or a playlist counts from when a card
 * started it ([StartedList]); things with no songs to know them by are left out.
 */
@Composable
fun rememberRowPlayback(items: List<HomeItem>): RowPlayback {
    val lists = rowLists(items)
    if (lists.all { (_, songs) -> songs.isEmpty() }) return RowPlayback.IDLE
    val graph = LocalGraph.current
    val state by graph.player.state.collectAsStateWithLifecycle()
    val loaded = remember(lists, state.queue, state.auto, state.hasMedia) {
        if (!state.hasMedia) emptySet() else loadedIn(lists, state.queue, state.auto)
    }
    return RowPlayback(loaded, state.isPlaying) { graph.player.togglePlay() }
}

/** The songs each of [items] plays, by its key: its own, or those of the list a card started last. */
internal fun rowLists(items: List<HomeItem>): List<Pair<String, List<Song>>> =
    items.map { item -> item.key to item.songs.ifEmpty { StartedList.songsOf(item.page) } }

/** The keys of the [lists] that are the [queue] ([queueIsList]). */
internal fun loadedIn(lists: List<Pair<String, List<Song>>>, queue: List<Song>, auto: Set<Int>): Set<String> =
    lists.filter { (_, songs) -> queueIsList(queue, auto, songs) }.mapTo(HashSet()) { it.first }
