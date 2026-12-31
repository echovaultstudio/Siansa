package app.siansa.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.navigation.NavController
import app.siansa.covers.CoverDownload
import app.siansa.data.cover
import app.siansa.offline.BookDownloadState
import app.siansa.offline.Downloads
import app.siansa.offline.Transfers
import kotlinx.coroutines.delay

/** Where [DownloadingNowScreen] is. */
internal const val DOWNLOADING_PAGE = "downloads/now"

/** A song or book on its way: [bytes] here of [total] (0 when that isn't known), at [speed] bytes a second (null: just begun). */
internal data class ComingRow(
    val key: String,
    val title: String,
    val by: String,
    val cover: String?,
    val bytes: Long,
    val total: Long,
    /** 0 to 1; null when it can't be told. */
    val part: Float?,
    val speed: Long?,
    /** Where a tap goes. */
    val route: String? = null,
)

/** The books, then the songs that are on their way now, each with its [speed]. */
internal fun comingRows(songs: List<Downloads.ComingSong>, books: BookDownloadState, speed: (String) -> Long?): List<ComingRow> =
    books.fetching.map { (id, f) ->
        val key = Transfers.book(id)
        ComingRow(key, f.book?.title ?: "Audiobook", f.book?.author.orEmpty(), f.book?.cover, f.bytes, f.total, f.part, speed(key), "book/$id")
    } + songs.map { c ->
        val key = Transfers.song(c.song.id)
        ComingRow(key, c.song.title, c.song.artist, c.song.cover, c.bytes, c.total, if (c.total > 0) c.bytes.toFloat() / c.total else null, speed(key))
    }

/** "11.0 MB/s", "640 KB/s". */
internal fun formatSpeed(bytesASecond: Long): String =
    if (bytesASecond >= 1L shl 20) "%.1f MB/s".format(bytesASecond / (1L shl 20).toDouble()) else "%.0f KB/s".format(bytesASecond / 1024.0)

/** "4.7 MB/s · 120 MB of 887 MB · Ada Quill", with what's known of it: who it's by comes last, as a long line is cut there. */
internal fun comingLine(row: ComingRow): String = listOfNotNull(
    row.speed?.let(::formatSpeed),
    if (row.total > 0) "${formatSize(row.bytes)} of ${formatSize(row.total)}" else formatSize(row.bytes).takeIf { row.bytes > 0 },
    row.by.takeIf { it.isNotBlank() },
).joinToString(" · ")

/** "2 books and 3 songs", or null when there are none. */
internal fun countWords(books: Int, songs: Int): String? = listOfNotNull(
    if (books > 0) (if (books == 1) "1 book" else "$books books") else null,
    if (songs > 0) (if (songs == 1) "1 song" else "$songs songs") else null,
).joinToString(" and ").ifEmpty { null }

/** What [read] says of the speed of downloads, asked again every second while the page is in front and [on]. */
@Composable
internal fun <T> everySecond(on: Boolean, read: () -> T): T {
    val latest by rememberUpdatedState(read)
    var value by remember { mutableStateOf(read()) }
    var front by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        front = true
        onPauseOrDispose { front = false }
    }
    LaunchedEffect(on, front) {
        value = latest()
        while (on && front) {
            delay(SPEED_EVERY_MS)
            value = latest()
        }
    }
    return value
}

private const val SPEED_EVERY_MS = 1_000L

/**
 * Settings › Storage › Downloads › Downloading now: every song and book on its way with how far it is and how fast it
 * comes, the speed of all of them together, the covers while they download, and the songs still waiting.
 */
@Composable
fun DownloadingNowScreen(nav: NavController) {
    val graph = LocalGraph.current
    val list by graph.downloads.list.collectAsStateWithLifecycle()
    val progress by graph.downloads.progress.collectAsStateWithLifecycle()
    val books by graph.bookDownloads.state.collectAsStateWithLifecycle()
    val covers by CoverDownload.progress.collectAsStateWithLifecycle()
    val busy = progress.coming.isNotEmpty() || books.fetching.isNotEmpty()
    val keys = progress.coming.map { Transfers.song(it.song.id) } + books.fetching.keys.map(Transfers::book)
    val speeds = everySecond(busy) { (keys.associateWith(graph.transfers::speed)) to graph.transfers.speed() }
    val rows = comingRows(progress.coming, books) { speeds.first[it] }
    val waiting = remember(list.waiting, progress.coming) {
        val coming = progress.coming.mapTo(HashSet()) { it.song.id }
        list.waiting.filter { it.id !in coming }
    }

    Screen(title = "Downloading now", nav = nav) { padding ->
        val state = rememberLazyListState()
        ListScrollBox(state, Modifier.fillMaxSize(), top = padding.calculateTopPadding()) {
            LazyColumn(
                state = state,
                modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).underHeader(state),
                contentPadding = PaddingValues(bottom = bottomBarPadding(Space.Section)),
            ) {
                item(key = "total") {
                    DownloadingTotal(
                        speed = speeds.second,
                        books = books.fetching.size,
                        songs = progress.coming.size,
                        note = progress.note.takeIf { waiting.isNotEmpty() && !progress.running },
                        covers = covers.running,
                        waiting = waiting.size,
                    ) {
                        if (progress.running) DownloadControl(Icons.Rounded.Pause, "Pause songs") { graph.downloads.pause() }
                        else if (waiting.isNotEmpty()) DownloadControl(Icons.Rounded.PlayArrow, "Resume") { graph.downloads.retry() }
                    }
                }
                items(rows, key = { it.key }) { row -> ComingItem(row, onClick = row.route?.let { route -> { nav.navigate(route) } }) }
                if (covers.running) {
                    item(key = "covers") {
                        ComingItem(
                            ComingRow(
                                "covers", "Covers", covers.note?.takeIf { covers.total == 0 } ?: "${covers.done} of ${covers.total}", null, 0, 0,
                                if (covers.total > 0) covers.done.toFloat() / covers.total else null, null,
                            ),
                            onClick = null,
                        )
                    }
                }
                if (waiting.isNotEmpty()) {
                    item(key = "waiting") { SectionTitle("Waiting", top = Space.Section) }
                    items(waiting, key = { "waiting:${it.id}" }) { song ->
                        SavedRow(song.title, song.artist, song.cover)
                    }
                }
            }
        }
    }
}

/** The top of the page: how fast everything comes together, what that is, and [control] (Pause or Resume). */
@Composable
internal fun DownloadingTotal(speed: Long?, books: Int, songs: Int, note: String?, covers: Boolean, waiting: Int, control: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Space.Page, vertical = Space.Small), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            val coming = countWords(books, songs)
            Text(
                when {
                    coming != null -> speed?.let(::formatSpeed) ?: "Starting…"
                    covers -> "Downloading covers"
                    waiting > 0 -> "Not downloading"
                    else -> "Nothing is downloading now"
                },
                style = TextStyles.Title,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("downloadSpeed"),
            )
            val line = listOfNotNull(coming, note, if (waiting > 0) "$waiting waiting" else null).joinToString(" · ")
            if (line.isNotEmpty()) Hint(line)
            else if (!covers) Hint("What you download shows here while it comes, with its speed.")
        }
        Spacer(Modifier.width(Space.Medium))
        control()
    }
}

/** One download on its way: its cover, what it is, how much is here and how fast, and its line. */
@Composable
internal fun ComingItem(row: ComingRow, onClick: (() -> Unit)?, picture: @Composable () -> Unit = { SavedCover(row.cover) }) {
    Column(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).testTag("coming-${row.key}")) {
        SavedRow(row.title, comingLine(row), row.cover, picture = picture)
        val line = Modifier.fillMaxWidth().padding(start = Space.Page, end = Space.Page, bottom = Space.Small).testTag("comingLine")
        if (row.part != null) LinearProgressIndicator(progress = { row.part }, modifier = line, trackColor = ProgressTrack)
        else LinearProgressIndicator(line, trackColor = ProgressTrack)
    }
}

/** The cover of [SavedRow]. */
@Composable
internal fun SavedCover(cover: String?) = Cover(cover, 150, Modifier.size(52.dp), RoundedCornerShape(Corner.Piece))

/** A song or book in a list of downloads: its cover, name and [detail], and what's at its end. */
@Composable
internal fun SavedRow(
    title: String,
    detail: String,
    cover: String?,
    modifier: Modifier = Modifier,
    picture: @Composable () -> Unit = { SavedCover(cover) },
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().padding(start = Space.Page, end = if (trailing != null) Space.Tight else Space.Page, top = Space.Small, bottom = Space.Small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        picture()
        Spacer(Modifier.width(Space.Medium))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Text(title, style = TextStyles.Body, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail.isNotBlank()) {
                Text(detail, style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        trailing?.invoke()
    }
}
