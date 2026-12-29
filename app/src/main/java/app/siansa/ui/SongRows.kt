package app.siansa.ui

import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextAlign
import app.siansa.data.cover
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.draw.alpha
import app.siansa.data.Song
import app.siansa.log.AppLog
import kotlinx.coroutines.launch

/** Room for a song length up to "59:59", so the lengths in a list line up (issue #309). */
internal val DURATION_WIDTH = 36.dp

fun formatDuration(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
    else "%d:%02d".format(s / 60, s % 60)
}

/** A song's usual line under its title: "artist · album". */
fun artistAndAlbum(song: Song): String? =
    listOf(song.artist, song.album).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { null }

/**
 * A song row. Tap plays; swipe it from right to left to add it to the queue; its ⋮ queues it, starts a
 * radio from it, opens its album or artist, or shows its details; held, it's ticked, and taps tick others ([SongTicks]).
 */
@Composable
fun SongRow(
    song: Song,
    onClick: () -> Unit,
    /** Where it is in its page's list, for ticking it (issue #2083). Every list gives it (`SongTicksTest`). */
    tick: TickSpot? = null,
    leading: String? = null,
    highlighted: Boolean = false,
    showCover: Boolean = true,
    // The line under the title; null shows none.
    subtitle: String? = artistAndAlbum(song),
    // Swipe from right to left adds the song to the queue (not in the queue itself).
    swipeToQueue: Boolean = true,
    // In the queue: swipe from right to left takes the song out of it (red, issue #915).
    swipeToRemove: (() -> Unit)? = null,
    // In the queue: swipe from left to right moves the song to play next (amber, issue #915).
    swipeToPlayNext: (() -> Unit)? = null,
    /** What a swiped queue row covers its strip with: now playing's queue is on a see-through surface. */
    swipeRowColour: Color = MaterialTheme.colorScheme.surface,
    // Extra items at the end of the ⋮ menu (such as removing it from a playlist); call close() when picked.
    extraMenu: @Composable (close: () -> Unit) -> Unit = {},
    // The song playing now: the playing bars sit over its cover, or take its number's place when there's no cover, and
    // a tap on them pauses or plays on (issue #345). Null (most lists): it's this song if the player's song is this
    // one; a list that can hold a song twice (an album, the queue) says which row it is.
    nowPlaying: Boolean? = null,
    // Added by keep playing or a song radio rather than chosen: a small mark beside it (issue #337).
    autoAdded: Boolean = false,
    // The subtitle in the accent colour, for a note about the song rather than its artist (issue #367).
    subtitleAccent: Boolean = false,
) {
    val graph = LocalGraph.current
    val launch = rememberPlayLauncher()
    // Read through derivedStateOf, so a row redraws only when it becomes (or stops being) the song playing.
    val player = graph.player.state.collectAsStateWithLifecycle()
    val isPlayerSong by remember(song.id) { androidx.compose.runtime.derivedStateOf { player.value.current?.id == song.id } }
    @Suppress("NAME_SHADOWING")
    val nowPlaying = nowPlaying ?: isPlayerSong
    val lit = highlighted || nowPlaying
    val ticks = LocalSongTicks.current
    // Ticking songs on this page: the row's mark is where the playing bars would be, and a tap ticks.
    val ticking = tick != null && ticks.on
    val ticked by remember(ticks, tick?.list, tick?.place) { androidx.compose.runtime.derivedStateOf { tick != null && ticks.has(tick) } }
    val toggleTick = { tick?.let { ticks.toggle(it) }; Unit }
    val tickRow = remember { TickRow() }
    val page = LocalEdgeScroll.current
    // The song's card (issue #1771), from its ⋮.
    var menu by remember { mutableStateOf(false) }
    var pickPlaylist by remember { mutableStateOf(false) }
    // Offline, songs that aren't downloaded are dimmed: they can't play until the connection is back.
    val connection by graph.connection.state.collectAsStateWithLifecycle()
    val unavailable = connection.offline && !graph.downloads.isDownloaded(song.id)
    val row: @Composable (Modifier) -> Unit = { rowBackground ->
        Row(
            Modifier
                .fillMaxWidth()
                .then(rowBackground)
                .background(if (ticked) Accent.copy(alpha = TICKED_ALPHA) else Color.Transparent)
                .alpha(if (unavailable) 0.38f else 1f)
                .then(if (ticking) Modifier.semantics { role = Role.Checkbox; toggleableState = ToggleableState(ticked) } else Modifier)
                // Held, a buzz, and the song is ticked (issue #2083), and those the finger slides on to; its card is behind its ⋮.
                .slideToTick(tick, tickRow)
                .holdClickable(
                    onClick = if (ticking) toggleTick else onClick,
                    onLongClickLabel = if (ticked) "Deselect song" else "Select song",
                    onLongClick = tick?.let { { page?.rowHeld = true; ticks.startSlide(it, tickRow) } },
                )
                .padding(start = Space.Page, end = Space.Tight, top = Space.Small, bottom = Space.Small),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val bars = barsSpot(nowPlaying && !ticking, hasNumber = leading != null, showCover = showCover)
            val mark = barsSpot(ticking, hasNumber = leading != null, showCover = showCover)
            if (ticking && mark == BarsSpot.NONE) TickMark(ticked, overCover = false, Modifier.width(32.dp))
            if (leading != null) {
                if (mark == BarsSpot.NUMBER) {
                    Box(Modifier.width(32.dp), contentAlignment = Alignment.CenterStart) { TickMark(ticked, overCover = false) }
                } else if (bars == BarsSpot.NUMBER) {
                    // The number's place holds the playing bars, a play/pause toggle (issue #345).
                    Box(Modifier.width(32.dp), contentAlignment = Alignment.CenterStart) {
                        NowPlayingToggle(Modifier.size(28.dp), RoundedCornerShape(Corner.Card), overCover = false)
                    }
                } else {
                    Text(
                        leading,
                        style = TextStyles.Detail,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(32.dp),
                    )
                }
            }
            if (showCover) {
                Box(Modifier.size(48.dp)) {
                    Cover(song.cover, 150, Modifier.size(48.dp), RoundedCornerShape(Corner.Piece))
                    if (bars == BarsSpot.COVER) NowPlayingToggle(Modifier.size(48.dp), RoundedCornerShape(Corner.Piece), overCover = true)
                    if (mark == BarsSpot.COVER) Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(Corner.Piece)).background(Color.Black.copy(alpha = COVER_DIM)),
                        contentAlignment = Alignment.Center,
                    ) { TickMark(ticked, overCover = true) }
                }
                Spacer(Modifier.width(Space.Medium))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    song.title,
                    style = TextStyles.Body,
                    color = if (lit) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = TextStyles.Small,
                        color = if (subtitleAccent) Accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (autoAdded) {
                Icon(
                    Icons.Rounded.AutoAwesome,
                    "Added automatically",
                    Modifier.padding(start = Space.Small).size(IconSize.Small).testTag("autoAdded"),
                    tint = SparkleOrange,
                )
            }
            DownloadedMark(song.id)
            if (song.durationSec > 0) {
                // A gap after a long title, and the same width for every length so they line up (issue #309).
                Text(
                    formatDuration(song.durationSec.toLong()),
                    style = TextStyles.Small,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier.padding(start = Space.Small).widthIn(min = DURATION_WIDTH).testTag("songLength"),
                )
            }
            // While the page's list is dragged by its edge, the ⋮ fades away for the scroll bar (issue #1780).
            val scrubbing = LocalEdgeScroll.current?.scrubbing == true
            val dots by androidx.compose.animation.core.animateFloatAsState(if (scrubbing) 0f else 1f, Motion.fast(), label = "songMoreFade")
            // Its room stays while songs are ticked, so nothing in the row moves.
            if (ticking) Spacer(Modifier.size(IconSize.TapArea)) else MoreButton("More", { menu = true }, Modifier.alpha(dots).testTag("songMore"))
        }
    }
    if (swipeToRemove != null || swipeToPlayNext != null) {
        QueueSwipes(rowColour = swipeRowColour, onRemove = swipeToRemove, onPlayNext = swipeToPlayNext, content = row)
    } else {
        SwipeToQueue(song, enabled = swipeToQueue, onQueued = { launch.notify("Added to the queue") }, content = row)
    }
    if (pickPlaylist) {
        AddToPlaylistDialog(listOf(song)) { message ->
            pickPlaylist = false
            message?.let { launch.notify(it) }
        }
    }
    if (menu) {
        SongCardSheet(
            song,
            onDismiss = { menu = false },
            onPlaylist = { pickPlaylist = true },
            notify = { launch.notify(it) },
            extra = extraMenu,
        )
    }
}

/** How strongly a ticked row is tinted with the accent. */
private const val TICKED_ALPHA = 0.14f

/** How much a cover is dimmed under the playing bars, so they read on it. */
internal const val COVER_DIM = 0.6f

/** The lightest a cover can be once dimmed ([COVER_DIM] over white), which the bars must stand out on. */
internal val DIMMED_COVER_LIGHTEST = Color(0xFF666666)

/** The playing bars' colour over a cover: [accent] in a shade with at least 3:1 on any dimmed cover (WCAG 1.4.11). */
internal fun barsOnCover(accent: Color): Color = shadeOn(accent, DIMMED_COVER_LIGHTEST, 3f)

/**
 * The playing bars' colour: the title's ([accent], the page's primary: the theme's accent, or now playing's in the
 * queue), over a cover in a shade that stands out on it ([barsOnCover]).
 */
internal fun barsColour(overCover: Boolean, accent: Color): Color = if (overCover) barsOnCover(accent) else accent

/** Where a song row puts the playing bars: in place of its number, over its cover, or nowhere. */
internal enum class BarsSpot { NUMBER, COVER, NONE }

/**
 * Where the playing bars go on the song playing now ([playing]): over its cover whenever the row shows one (its number,
 * if any, stays), else in its number's place (an album without covers); a row with neither has none.
 */
internal fun barsSpot(playing: Boolean, hasNumber: Boolean, showCover: Boolean): BarsSpot = when {
    !playing -> BarsSpot.NONE
    showCover -> BarsSpot.COVER
    hasNumber -> BarsSpot.NUMBER
    else -> BarsSpot.NONE
}

/** What the play/pause toggle on the song playing now says to a screen reader: what a tap will do (issue #345). */
internal fun playPauseLabel(isPlaying: Boolean): String = if (isPlaying) "Pause" else "Play"

/**
 * The play/pause toggle on the song playing now in a list (issue #345), drawn as the playing bars ([PlayingBars]):
 * moving while it plays, dots while it's paused; a tap pauses or plays on. They're in the theme's colour; over a
 * cover it dims the cover under them, so they read on any artwork.
 */
@Composable
private fun NowPlayingToggle(modifier: Modifier, shape: Shape, overCover: Boolean) {
    val graph = LocalGraph.current
    val state by graph.player.state.collectAsStateWithLifecycle()
    val playing = state.isPlaying
    Box(
        modifier
            .clip(shape)
            .background(if (overCover) Color.Black.copy(alpha = COVER_DIM) else Color.Transparent)
            .clickable(onClickLabel = playPauseLabel(playing)) {
                AppLog.d("Ui", "Now playing row: ${if (playing) "pause" else "play"}")
                graph.player.togglePlay()
            }
            .testTag("nowPlayingToggle"),
        // Over a cover the bars sit in its middle; in place of a number they start where the number did.
        contentAlignment = if (overCover) Alignment.Center else Alignment.CenterStart,
    ) {
        PlayingBars(
            playing,
            // The title's colour (the page's accent: the theme's, or now playing's in the queue), everywhere. Over a
            // cover it's lightened where needed to stand out on the dimmed cover, whatever its picture.
            colour = barsColour(overCover, MaterialTheme.colorScheme.primary),
            modifier = Modifier.semantics { contentDescription = playPauseLabel(playing) },
        )
    }
}
