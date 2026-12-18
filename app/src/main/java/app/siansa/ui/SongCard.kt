package app.siansa.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.ArrowCircleDown
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.data.Song
import app.siansa.data.cover
import app.siansa.net.soundReady
import app.siansa.log.AppLog
import app.siansa.offline.offlineItem

/*
 * A song's card (issue #1771): everything you can do with a song in a list, opened from its ⋮ or by holding the song,
 * in the same design as an album's ⊕ card ([AlbumActions]): the song at the top, your rating, then a line for each
 * thing to do. A list adds its own lines (the queue's, a playlist's) with [SongCardLine].
 */

/** The song's line under its name in the card: artist · album · length. */
internal fun songCardLine(song: Song): String =
    listOfNotNull(
        song.artist.ifBlank { null },
        song.album.ifBlank { null },
        song.durationSec.takeIf { it > 0 }?.let { formatDuration(it.toLong()) },
    ).joinToString(" · ")

/** One more line in a song's card, for a list's own actions. [close] closes the card first. */
@Composable
internal fun SongCardLine(icon: ImageVector, text: String, tag: String, close: () -> Unit, onClick: () -> Unit) {
    ActionLine(icon, text, tag = tag) {
        close()
        onClick()
    }
}

/** Where a song's download is, for its line in the card: none (Download), chosen (Remove download), or on the phone with
 *  something else (its album's download): no line. */
internal enum class SongDownload { NONE, CHOSEN, WITH_ANOTHER }

internal fun songDownload(chosen: Boolean, done: Boolean, waiting: Boolean): SongDownload = when {
    chosen -> SongDownload.CHOSEN
    done || waiting -> SongDownload.WITH_ANOTHER
    else -> SongDownload.NONE
}

/** What each line of a song's card does. A null one has no line (Song path and Similar albums without Siansa Beats). */
internal class SongCardActions(
    val rate: (Int) -> Unit,
    val playNext: () -> Unit,
    val queue: () -> Unit,
    val like: () -> Unit,
    val playlist: () -> Unit,
    val mix: () -> Unit,
    val path: (() -> Unit)?,
    val similar: () -> Unit,
    val similarAlbums: (() -> Unit)?,
    val download: () -> Unit,
    val album: (() -> Unit)?,
    val artist: (() -> Unit)?,
    val details: () -> Unit,
)

/**
 * The card's content: [song] at the top, your rating ([stars], null where ratings aren't shown), then a line for each
 * of [actions], the list's own lines ([extra]) after the download, and the way to its album, artist and details last.
 */
@Composable
internal fun SongCard(
    song: Song,
    stars: Int?,
    liked: Boolean,
    download: SongDownload,
    artists: Int,
    actions: SongCardActions,
    close: () -> Unit,
    extra: @Composable (close: () -> Unit) -> Unit = {},
) {
    Column(Modifier.navigationBarsPadding().padding(bottom = Space.Small).testTag("songCard")) {
        Row(Modifier.padding(horizontal = Space.Section), verticalAlignment = Alignment.CenterVertically) {
            LocalCoverDraw.current(song.cover, 150, Modifier.size(48.dp), RoundedCornerShape(Corner.Piece), null)
            Spacer(Modifier.width(Space.Medium))
            Column(Modifier.weight(1f)) {
                Text(song.title, style = TextStyles.Heading, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(songCardLine(song), style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(Space.Medium))
        HorizontalDivider()
        // Star ratings (issue #1043): right in the card, as an album's.
        if (stars != null) {
            Row(
                Modifier.fillMaxWidth().padding(start = Space.Section, end = Space.Page, top = Space.Small, bottom = Space.Small).testTag("songRating"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Your rating", style = TextStyles.Body)
                    Text("Tap a star; tap it again to clear", style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StarRow(stars, big = true, tag = "songStars", dim = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), onRate = actions.rate)
            }
        }
        ActionLine(Icons.AutoMirrored.Rounded.PlaylistPlay, "Play next", tag = "songPlayNext", onClick = actions.playNext)
        ActionLine(Icons.AutoMirrored.Rounded.QueueMusic, "Add to queue", tag = "songQueue", onClick = actions.queue)
        ActionLine(
            if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            if (liked) "Remove from liked songs" else "Add to liked songs",
            tag = "songLike",
            tint = if (liked) HeartRed else null,
            onClick = actions.like,
        )
        ActionLine(Icons.AutoMirrored.Rounded.PlaylistAdd, "Add to playlist", tag = "songPlaylist", more = true, onClick = actions.playlist)
        ActionLine(Icons.Rounded.Radio, "Start a mix", "A radio from this song", tag = "songMix", onClick = actions.mix)
        actions.path?.let { ActionLine(Icons.Rounded.AltRoute, "Song path", tag = "songPath", more = true, onClick = it) }
        ActionLine(Icons.Rounded.GraphicEq, "Similar songs", tag = "songSimilar", onClick = actions.similar)
        actions.similarAlbums?.let { ActionLineOf(rememberSimilarAlbumsIcon(), "Similar albums", tag = "songSimilarAlbums", onClick = it) }
        when (download) {
            SongDownload.CHOSEN -> ActionLine(Icons.Rounded.DownloadForOffline, "Remove download", tag = "songDownload", accent = true, onClick = actions.download)
            SongDownload.NONE -> ActionLine(Icons.Outlined.ArrowCircleDown, "Download", "For listening without a connection", tag = "songDownload", onClick = actions.download)
            SongDownload.WITH_ANOTHER -> Unit
        }
        extra(close)
        HorizontalDivider(Modifier.padding(horizontal = Space.Section, vertical = Space.Tight))
        actions.album?.let { ActionLine(Icons.Rounded.Album, "Go to album", tag = "songAlbum", onClick = it) }
        actions.artist?.let { ActionLine(Icons.Rounded.Person, if (artists > 1) "Go to artists" else "Go to artist", tag = "songArtist", onClick = it) }
        ActionLine(Icons.Rounded.Info, "Show details", tag = "songDetails", onClick = actions.details)
    }
}

/**
 * The card as a sheet from the bottom, doing what each line says. [onPlaylist] opens the playlist picker (kept by the
 * row, so it outlives the card); [notify] says what happened; [extra] adds the list's own lines.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SongCardSheet(
    song: Song,
    onDismiss: () -> Unit,
    onPlaylist: () -> Unit,
    notify: (String) -> Unit,
    extra: @Composable (close: () -> Unit) -> Unit = {},
) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val player = LocalPlayerSheet.current
    // The card stays open while the artist is looked up, and closes as the artist opens: closed first, it would take
    // the lookup with it (issue #1786).
    val openArtist = rememberArtistOpener(
        beforeOpen = { onDismiss(); player.close() },
        onNone = { onDismiss(); notify("Couldn't find this song's artist") },
    )
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val stars by graph.ratings.stars.collectAsStateWithLifecycle()
    val ids by graph.downloads.ids.collectAsStateWithLifecycle()
    val item = remember(song.id) { song.offlineItem() }
    val download = songDownload(item.key in ids.items, song.id in ids.done, song.id in ids.waiting)
    // The server's own rating when the card opens, in case it was changed elsewhere; only where ratings are shown.
    val rated = ratingShown(settings.stars.on, graph.ratings.kept, song.id)
    LaunchedEffect(song.id, rated) { if (rated) graph.ratings.refresh(song.id) }
    // Close the card, then do it.
    val closeThen: (() -> Unit) -> () -> Unit = { act -> { onDismiss(); act() } }
    // Close the card and now playing, then open a page.
    val go: (() -> Unit) -> () -> Unit = { open -> { onDismiss(); player.close(); open() } }
    val actions = SongCardActions(
        rate = { n -> graph.ratings.rate(song.id, n, notify) },
        playNext = closeThen { graph.player.playNext(song); notify("Plays next") },
        queue = closeThen { graph.player.addToQueue(song); notify("Added to the queue") },
        like = closeThen { graph.favorites.toggle(song) },
        playlist = closeThen(onPlaylist),
        mix = closeThen { if (graph.connection.current.offline) notify("You're offline: a mix needs the server") else RadioChooser.ask(song) },
        path = if (settings.soundReady) go { nav.openSongPath(song.id) } else null,
        similar = go { nav.openSimilarSongs(song.id) },
        similarAlbums = if (settings.soundReady && song.albumId != null) go { nav.openSimilarAlbums(song.id) } else null,
        download = closeThen {
            if (download == SongDownload.CHOSEN) {
                AppLog.i("Downloads", "${song.id}: download removed from its card")
                graph.downloads.drop(item.key)
            } else {
                graph.downloads.choose(item, listOf(song))
                notify("Downloading ${song.title}")
            }
        },
        album = song.albumId?.let { albumId -> go { nav.navigate("album/$albumId") } },
        artist = if (song.artistId != null || song.artists.isNotEmpty()) ({ openArtist(song) }) else null,
        details = go { nav.openSongDetails(song.id) },
    )
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SongCard(
                song,
                stars = if (rated) stars[song.id] ?: 0 else null,
                liked = graph.favorites.isLiked(song),
                download = download,
                artists = song.artists.size,
                actions = actions,
                close = onDismiss,
                extra = extra,
            )
        }
    }
}
