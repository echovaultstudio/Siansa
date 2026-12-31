package app.siansa.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.data.Book
import app.siansa.data.BookProgress
import app.siansa.data.Song
import app.siansa.log.AppLog
import app.siansa.mix.CardContent
import app.siansa.mix.CardContents
import app.siansa.mix.CoverRow
import app.siansa.mix.CoverRows
import app.siansa.mix.PinnedCard
import app.siansa.net.Episode
import kotlinx.coroutines.launch

/** A row with what it does: open its page, play it (or carry on), and the extras in its ⋮ menu. */
internal class CoverRowAction(
    val row: CoverRow,
    val playing: Boolean,
    val open: () -> Unit,
    /** Null for something that only opens (a radio already plays when it's opened). */
    val play: (() -> Unit)?,
    /** What holding it offers, where it has nothing else to do ([hold]). */
    val menu: List<Pair<String, () -> Unit>>,
    val hold: (() -> Unit)? = null,
    /** The cover its picture is of, and a mix's songs: what a list's pane takes its colour from. */
    val seen: String? = row.cover,
    val songIds: List<String> = emptyList(),
    /** Its picture, where it isn't [CoverRow.cover]: a mix's, in its row's Pictures. */
    val art: (@Composable (Modifier) -> Unit)? = null,
)

/**
 * The lines a card shows as a list (issue #782): its albums, its songs, or its books and episodes (Keep listening:
 * the most recently listened first). [progress] is Audiobookshelf's, by book.
 */
internal fun coverRowsOf(card: PinnedCard, content: CardContent, progress: Map<String, BookProgress>): List<CoverRow> = when {
    card.contents == CardContents.ALBUMS -> content.albums.map(CoverRows::album)
    !card.contents.fromBooks -> content.songs.map(CoverRows::song)
    else -> {
        val rows = content.books.map { it to CoverRows.book(it, progress[it.id]) } +
            content.episodes.map { (podcast, ep) -> podcast to CoverRows.episode(podcast, ep, episodeProgressOf(content, progress, podcast, ep)) }
        if (card.contents == CardContents.LISTENING) rows.sortedByDescending { (book, row) ->
            val ep = content.episodes.firstOrNull { "episode-${it.second.id}" == row.key }
            (if (ep != null) episodeProgressOf(content, progress, ep.first, ep.second) else progress[book.id])?.updatedAt ?: 0L
        }.map { it.second }
        else rows.map { it.second }
    }
}

/**
 * An episode's own progress (issue #782): its entry in [CardContent.episodeProgress], else the podcast's, when that
 * is this episode's. None means it hasn't been started: "new".
 */
internal fun episodeProgressOf(content: CardContent, progress: Map<String, BookProgress>, podcast: app.siansa.data.Book, ep: app.siansa.net.Episode): BookProgress? =
    content.episodeProgress[ep.id] ?: progress[podcast.id]?.takeIf { it.episodeId == ep.id }

/** Whether the episode [episodeId] of [podcastId] is the one the book player has (issue #782: by id, not title). */
internal fun isEpisodePlaying(playerBookId: String?, playerEpisodeId: String?, podcastId: String, episodeId: String): Boolean =
    playerBookId == podcastId && playerEpisodeId == episodeId

/** A line of a card as a thing any card type can draw: a book or an episode with how far along it is, and ▶ to carry on. */
internal fun itemOf(line: CoverRowAction): HomeItem {
    val row = line.row
    return HomeItem(
        row.key, row.title, row.small, row.cover, row.colors?.let { Color(it.first) to Color(it.second) } ?: tileColors(row.title), row.round,
        open = line.open, play = line.play, meta = row.meta, progress = row.progress, playing = line.playing, hold = line.hold,
    )
}

/** What each row of a card does, with the player's state for the one playing. A song plays [queue] from there. */
@Composable
internal fun rememberCoverRowActions(nav: NavController, card: PinnedCard, content: CardContent, queue: List<Song> = content.songs): List<CoverRowAction> {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val player by graph.player.state.collectAsStateWithLifecycle()
    val books by graph.bookPlayer.state.collectAsStateWithLifecycle()
    val progress by graph.books.progress.collectAsStateWithLifecycle()
    val rows = remember(card, content, progress) { coverRowsOf(card, content, progress) }
    val albums = content.albums.associateBy { "album-${it.id}" }
    val songs = content.songs.associateBy { "song-${it.id}" }
    val bookOf = content.books.associateBy { "book-${it.id}" }
    val episodeOf = content.episodes.associateBy { "episode-${it.second.id}" }
    return rows.map { row ->
        val album = albums[row.key]
        val song = songs[row.key]
        val book = bookOf[row.key]
        val episode = episodeOf[row.key]
        when {
            album != null -> CoverRowAction(
                row,
                playing = player.isPlaying && player.current?.albumId in album.allIds,
                open = { nav.navigate("album/${album.id}") },
                play = {
                    if (player.current?.albumId in album.allIds) graph.player.togglePlay()
                    else scope.launch { graph.player.play(graph.library.songsOf(album)) }
                },
                menu = listOfNotNull(
                    "Add to queue" to { scope.launch { graph.player.addAll(graph.library.songsOf(album)) }; Unit },
                    album.artistId?.let { id -> "Go to artist" to { nav.navigate("artist/$id") } },
                ),
            )
            song != null -> CoverRowAction(
                row,
                playing = player.isPlaying && player.current?.id == song.id,
                // A song in a list plays when it's tapped, as in every list of songs; its album is held for.
                open = { playSongs(graph, queue, song) },
                play = { if (player.current?.id == song.id) graph.player.togglePlay() else playSongs(graph, queue, song) },
                menu = listOfNotNull(
                    "Play next" to { graph.player.playNext(song) },
                    "Add to queue" to { graph.player.addToQueue(song) },
                    song.albumId?.let { id -> "Go to album" to { nav.navigate("album/$id") } },
                ),
            )
            book != null -> CoverRowAction(
                row,
                playing = books.playing && books.book?.id == book.id,
                open = { nav.navigate("book/${book.id}") },
                play = { graph.bookPlayer.playOrToggle(book) },
                menu = listOf(
                    "Open" to { nav.navigate("book/${book.id}") },
                    "Play from the start" to { graph.bookPlayer.play(book, 0.0) },
                ),
            )
            episode != null -> {
                val (podcast, ep) = episode
                val isThis = isEpisodePlaying(books.book?.id, graph.bookPlayer.episodeId, podcast.id, ep.id)
                CoverRowAction(
                    row,
                    playing = books.playing && isThis,
                    open = { nav.navigate("book/${podcast.id}") },
                    play = { if (isThis) graph.bookPlayer.togglePlay() else graph.bookPlayer.playEpisode(podcast, ep) },
                    menu = listOf("Open the podcast" to { nav.navigate("book/${podcast.id}") }),
                )
            }
            else -> CoverRowAction(row, false, {}, {}, emptyList())
        }
    }
}

private fun playSongs(graph: app.siansa.AppGraph, songs: List<Song>, song: Song) {
    graph.player.play(songs, startIndex = songs.indexOf(song).coerceAtLeast(0))
}

/**
 * A custom card as a list on Home (issue #782): its title, which opens its page, over panes of lines ([ListShelf]), each
 * with who it's by and how long, how far along its cover, and ▶ to play it or carry on. Held, a line has more.
 */
@Composable
internal fun ListCard(nav: NavController, card: PinnedCard, content: CardContent, open: () -> Unit, queue: List<Song> = content.songs) {
    ListShelf(card.title, rememberCoverRowActions(nav, card, content, queue).take(LocalRowMost.current), open)
}

/** Every row of a card, one under the other: the page of a card of books or episodes (issue #782). */
@Composable
internal fun CoverRowsPage(nav: NavController, card: PinnedCard, content: CardContent, modifier: Modifier = Modifier) {
    val actions = rememberCoverRowActions(nav, card, content)
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    LazyColumn(modifier.underHeader(state), state, contentPadding = PaddingValues(start = Space.Page, end = Space.Page, bottom = bottomBarPadding(Space.Section))) {
        items(actions.size, key = { actions[it].row.key }) { i -> CoverRowItem(actions[i], divider = i < actions.lastIndex) }
    }
}

/** One row: the cover, three lines and ⋮; a hairline under it from the text on, except under a column's last. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CoverRowItem(action: CoverRowAction, divider: Boolean) {
    var menu by remember { mutableStateOf(false) }
    val row = action.row
    Row(
        Modifier
            .fillMaxWidth()
            .height(ROW_HEIGHT)
            .holdClickable(onClickLabel = "Open ${row.title}", onLongClickLabel = "More", onLongClick = { menu = true }, onClick = action.open)
            .testTag("coverRow"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(COVER)
                .clip(RoundedCornerShape(Corner.Piece))
                .clickable(onClickLabel = if (action.playing) "Pause ${row.title}" else "Play ${row.title}") {
                    AppLog.i("Cards", "${if (action.playing) "Pause" else "Play"} ${row.kind.name.lowercase()} from a cover row")
                    (action.play ?: action.open)()
                }
                .testTag("coverRowCover"),
        ) {
            // No cover: the row's colours as a block (a radio, a genre), else the same grey square Cover draws.
            val shape = if (row.round) CircleShape else RoundedCornerShape(Corner.Piece)
            if (row.cover != null) Cover(row.cover, 150, Modifier.fillMaxSize(), shape)
            else if (row.colors != null) Box(Modifier.fillMaxSize().clip(shape).background(Brush.linearGradient(listOf(Color(row.colors.first), Color(row.colors.second)))))
            else Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant))
            if (action.playing) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Pause, null, tint = Accent, modifier = Modifier.size(IconSize.Big))
                }
            }
            row.progress?.let { p ->
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(PROGRESS).background(Color.Black.copy(alpha = 0.45f))) {
                    Box(Modifier.fillMaxWidth(p).fillMaxHeight().background(Accent).testTag("coverRowProgress"))
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight().padding(start = Space.Medium)) {
            Column(Modifier.align(Alignment.CenterStart).padding(end = Space.Tight)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (action.playing) Icon(Icons.Rounded.MusicNote, null, tint = Accent, modifier = Modifier.size(IconSize.Small).padding(end = Space.Tight))
                    Text(row.small, style = TextStyles.Detail.medium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(row.title, style = TextStyles.Body, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (row.meta.isNotBlank()) {
                    Text(row.meta, style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (divider) HorizontalDivider(Modifier.align(Alignment.BottomStart).testTag("coverRowDivider"), color = MaterialTheme.colorScheme.outlineVariant)
        }
        if (action.menu.isNotEmpty()) {
            Box {
                MoreButton("More", { menu = true }, Modifier.testTag("coverRowMore"))
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    action.menu.forEach { (label, run) ->
                        DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; run() })
                    }
                }
            }
        }
    }
}

private val ROW_HEIGHT = 96.dp
private val COVER = 80.dp
private val PROGRESS = 4.dp  // spacing: exact
private val DOT = 6.dp  // spacing: exact
