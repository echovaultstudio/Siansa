package app.siansa.ui

import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import app.siansa.playback.PlayingAs
import app.siansa.data.StarRatings
import app.siansa.data.OutsideMedia
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Star
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.launch
import app.siansa.net.soundReady
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.ui.graphics.drawscope.clipPath

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.unit.Constraints
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.ui.geometry.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.data.Lyrics
import app.siansa.data.Playlist
import app.siansa.data.PlaylistEditor
import app.siansa.data.Song
import app.siansa.data.cover
import app.siansa.net.formatSampleRate
import app.siansa.playback.leftMs
import app.siansa.playback.sleepTimeShort
import kotlin.math.max

// ---- Pure parts, unit tested ----

/**
 * The lines shown on the lyrics preview card: for synced lyrics the line playing now and the next few
 * (from the start before the singing begins), otherwise the first lines. Blank lines are skipped.
 */
fun lyricsPreview(lyrics: Lyrics, positionMs: Long, count: Int = 4): List<String> {
    val lines = lyrics.lines.filter { it.text.isNotBlank() }
    if (lines.isEmpty()) return emptyList()
    if (!lyrics.synced) return lines.take(count).map { it.text }
    val current = lines.indexOfLast { (it.startMs ?: Long.MAX_VALUE) <= positionMs }.coerceAtLeast(0)
    val from = current.coerceAtMost(max(0, lines.size - count))
    return lines.drop(from).take(count).map { it.text }
}

/** Whether there are lyrics to show: at least one line with words (#294). */
fun hasLyrics(lyrics: Lyrics?): Boolean = lyrics?.lines?.any { it.text.isNotBlank() } == true

/** "12 albums · 148 songs in your library", or null when the artist isn't in the library. */
fun artistLibraryLine(albums: Int, songs: Int): String? {
    if (albums <= 0 && songs <= 0) return null
    val parts = listOfNotNull(
        albums.takeIf { it > 0 }?.let { if (it == 1) "1 album" else "$it albums" },
        songs.takeIf { it > 0 }?.let { if (it == 1) "1 song" else "$it songs" },
    )
    return parts.joinToString(" · ") + " in your library"
}

/** Playlists you can add songs to: your own, and not smart playlists (Navidrome only lets the owner change a playlist). */
fun editablePlaylists(playlists: List<Playlist>, user: String): List<Playlist> =
    playlists.filter { PlaylistEditor.canEdit(it, user) }.sortedBy { it.name.lowercase() }

// ---- Now playing's ⋮ menu ----

/**
 * The ⋮ menu in now playing, a sheet: the song at the top, then what you can do with it.
 * Share isn't offered (the music is on your own server), and the queue opens from its own button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerMenu(
    song: Song,
    onDismiss: () -> Unit,
    onOpenAlbum: () -> Unit,
    onOpenArtist: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenDetails: () -> Unit,
    /** Shows now playing's second page; null for a station or podcast, which has none. */
    onOpenAbout: (() -> Unit)? = null,
    onOpenSongPath: () -> Unit,
    onOpenSimilarSongs: () -> Unit,
    onOpenSimilarAlbums: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    notify: (String) -> Unit,
) {
    val graph = LocalGraph.current
    val heartChanges by graph.favorites.changes.collectAsStateWithLifecycle()
    val liked = heartChanges.let { graph.favorites.isLiked(song) }
    val radioSeed by graph.songRadio.seed.collectAsStateWithLifecycle()
    var pickPlaylist by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    SiansaDarkTheme {
        ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = Space.Small)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = Space.Page, vertical = Space.Tight), verticalAlignment = Alignment.CenterVertically) {
                    Cover(song.cover, 150, Modifier.size(48.dp), RoundedCornerShape(Corner.Piece))
                    Spacer(Modifier.width(Space.Medium))
                    Column(Modifier.weight(1f)) {
                        Text(song.title, style = TextStyles.Heading, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.artist, style = TextStyles.Detail, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                HorizontalDivider(Modifier.padding(top = Space.Medium, bottom = Space.Tight))
                MenuRow(if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (liked) "Remove from Liked songs" else "Add to Liked songs", tint = if (liked) HeartRed else null) {
                    graph.favorites.toggle(song)
                    onDismiss()
                }
                if (ratingShown(graph.settings.current.stars.on, graph.ratings.kept, song.id)) {
                    val rated by graph.ratings.stars.collectAsStateWithLifecycle()
                    RateRow(rated[song.id] ?: 0) { graph.ratings.rate(song.id, it, notify) }
                }
                MenuRow(Icons.AutoMirrored.Rounded.PlaylistAdd, "Add to playlist") { pickPlaylist = true }
                MenuRow(Icons.AutoMirrored.Rounded.QueueMusic, "Add to queue") {
                    graph.player.addToQueue(song)
                    notify("Added to the queue")
                    onDismiss()
                }
                // Shuffle moved here from beside the controls (issue #370); lit while it's on.
                val shuffled = graph.player.state.collectAsStateWithLifecycle().value.shuffle
                MenuRow(Icons.Rounded.Shuffle, if (shuffled) "Shuffle: on" else "Shuffle: off", tint = if (shuffled) Accent else null) {
                    graph.player.toggleShuffle()
                    notify(if (shuffled) "Shuffle off" else "Shuffle on")
                    onDismiss()
                }
                MenuDivider()
                if (onOpenAbout != null) MenuRow(Icons.Rounded.Info, "About this song") { onDismiss(); onOpenAbout() }
                if (song.albumId != null) MenuRow(Icons.Rounded.Album, "Go to album") { onDismiss(); onOpenAlbum() }
                if (song.artistId != null || song.artists.isNotEmpty()) {
                    MenuRow(Icons.Rounded.Person, if (song.artists.size > 1) "Go to artists" else "Go to artist") { onDismiss(); onOpenArtist() }
                }
                MenuRow(Icons.Rounded.Radio, if (radioSeed != null) "Stop the mix" else "Start a mix", tint = if (radioSeed != null) Accent else null) {
                    if (radioSeed != null) {
                        graph.songRadio.stop()
                        notify("Mix off")
                    } else if (graph.connection.current.soundProblem(graph.settings.current) != null && graph.settings.current.soundReady) {
                        notify("AI backend is currently not available :( ${graph.connection.current.soundProblem(graph.settings.current)}")
                    } else {
                        // Steady or DJ first (issue #337); the chooser starts the radio.
                        RadioChooser.ask(song)
                    }
                    onDismiss()
                }
                if (graph.settings.current.soundReady) {
                    MenuRow(Icons.Rounded.AltRoute, "Song path…") { onDismiss(); onOpenSongPath() }
                }
                MenuRow(Icons.Rounded.GraphicEq, "Similar songs") { onDismiss(); onOpenSimilarSongs() }
                if (graph.settings.current.soundReady && song.albumId != null) {
                    MenuRow(rememberSimilarAlbumsIcon(), "Similar albums") { onDismiss(); onOpenSimilarAlbums() }
                }
                MenuDivider()
                MenuRow(Icons.Rounded.Subtitles, "Lyrics") { onDismiss(); onOpenLyrics() }
                MenuRow(Icons.Rounded.Info, "Song details") { onDismiss(); onOpenDetails() }
                val timer by graph.sleepTimer.state.collectAsStateWithLifecycle()
                val now = rememberTimerNow(timer != null)
                MenuRow(
                    Icons.Rounded.Bedtime,
                    "Sleep timer",
                    tint = if (timer != null) Accent else null,
                    badge = timer?.leftMs(now)?.let { sleepTimeShort(it) } ?: if (timer != null) "On" else null,
                ) { onDismiss(); onOpenSleepTimer() }
            }
        }
        if (pickPlaylist) {
            AddToPlaylistDialog(listOf(song), onDone = { message ->
                pickPlaylist = false
                message?.let(notify)
                if (message != null) onDismiss()
            })
        }
    }
}

@Composable
internal fun MenuRow(icon: ImageVector, label: String, tint: Color? = null, enabled: Boolean = true, badge: String? = null, onClick: () -> Unit) =
    MenuRow(rememberVectorPainter(icon), label, tint, enabled, badge, onClick)

/**
 * A row of the menu with a drawn icon, such as [SimilarAlbumsPainter]. [badge] is shown at the end of the row, in
 * capitals ("ON"): it's what the person reads, not a test tag (issue #778: the shuffle row showed "MENUSHUFFLE").
 */
@Composable
private fun MenuRow(icon: Painter, label: String, tint: Color? = null, enabled: Boolean = true, badge: String? = null, onClick: () -> Unit) {
    val color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            // At least a row's height; a label that wraps (large font, long words) gets a taller row instead of being
            // cut off (issue #778).
            .heightIn(min = MENU_ROW_HEIGHT)
            .padding(horizontal = Space.Page, vertical = Space.Tight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint ?: color.copy(alpha = if (enabled) 0.85f else 0.45f), modifier = Modifier.size(IconSize.Normal))
        Spacer(Modifier.width(Space.Page))
        Text(label, style = TextStyles.Body, color = tint ?: color, modifier = Modifier.weight(1f))
        if (badge != null) {
            Text(
                badge.uppercase(),
                style = TextStyles.Small.medium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(Corner.Piece))
                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f))
                    .padding(horizontal = Space.Small, vertical = Space.Tight),
            )
        }
    }
}

internal val MENU_ROW_HEIGHT = 48.dp

/** "Rate" in a song's menu, with the stars at its right (issue #1043). The menu stays open: the stars show the change. */
@Composable
internal fun RateRow(stars: Int, onRate: (Int) -> Unit) {
    val color = MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().testTag("rateRow").heightIn(min = MENU_ROW_HEIGHT).padding(horizontal = Space.Page, vertical = Space.Tight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.StarBorder, null, tint = color.copy(alpha = 0.85f), modifier = Modifier.size(IconSize.Normal))
        Spacer(Modifier.width(Space.Page))
        Text("Rate", style = TextStyles.Body, color = color, modifier = Modifier.weight(1f))
        StarRow(stars, tag = "menuStars", dim = color.copy(alpha = 0.35f), onRate = onRate)
    }
}

@Composable
private fun MenuDivider() {
    HorizontalDivider(Modifier.padding(horizontal = Space.Page, vertical = Space.Tight), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
}

// ---- Now playing's second page ----

/**
 * Now playing's second page (docs/glass/rules.md › Now playing), in the cover's place: the artist, a thin line, then
 * the song. No boxes: it sits on the player's own background, as the name and the controls do. It scrolls when there's
 * more than fits; a swipe up on it scrolls it and never opens the queue.
 */
@Composable
internal fun PlayerInfo(
    song: Song,
    stars: Int?,
    playing: PlayingAs?,
    onRate: (Int) -> Unit,
    onOpenArtist: () -> Unit,
    onOpenDetails: () -> Unit,
    modifier: Modifier = Modifier,
    onPullAtTop: (Boolean) -> Unit = {},
) {
    val graph = LocalGraph.current
    val artistId = song.artistId ?: song.artists.firstOrNull()?.id
    val local by loadState("artist-$artistId") {
        artistId?.let { id -> graph.library.artist(id)?.let { a -> Triple(a, graph.library.albumsOf(a).size, graph.library.songsOf(a).size) } }
    }
    val info by loadState("info-$artistId") { artistId?.let { graph.source.artistInfo(it) } }
    val details by loadState("details-${song.id}") { graph.source.songDetails(song.id) }
    // While the server hasn't answered there's nothing of the song. When it can't (offline, a downloaded song), how the
    // song is playing still shows (issue #1038), with what the library knows of the file.
    val d = if (details is Load.Loading) null else details.valueOrNull() ?: if (playing != null) app.siansa.net.SongDetails() else null
    // The server's own rating, as it came with the details.
    LaunchedEffect(d) { if (stars != null && d != null) graph.ratings.learn(song.id, d.userRating) }
    val cells = if (d == null) emptyList() else listOfNotNull(
        d.codec?.let { codec -> "Format" to listOfNotNull(codec, d.bitDepth?.let { "$it-bit" }).joinToString(" · ") },
        d.sampleRateHz?.let { "Sample rate" to formatSampleRate(it) },
        d.bitRateKbps?.let { "Bit rate" to "%,d kbit/s".format(it) },
        d.playCount?.let { "Plays" to "$it" },
    )
    val artist = local.valueOrNull()
    PlayerInfoPanes(
        artist = artistId?.let {
            ArtistInfo(
                name = artist?.first?.name ?: song.artists.firstOrNull()?.name ?: song.artist,
                // Navidrome's artist image through its cover endpoint (issue #206).
                picture = artist?.first?.coverArt ?: "ar-$it",
                library = artist?.let { (_, albums, songs) -> artistLibraryLine(albums, songs) },
                biography = info.valueOrNull()?.biography,
            )
        },
        song = if (d == null || (cells.isEmpty() && stars == null && playing == null)) null else SongInfo(
            cells, stars, playing?.let { PlayingAs.file(d.codec, song.suffix, d.bitRateKbps) to it.heard(d.sampleRateHz) },
        ),
        modifier = modifier, onRate = onRate, onOpenArtist = onOpenArtist, onOpenDetails = onOpenDetails, onPullAtTop = onPullAtTop,
    )
}

/** What the second page says of the artist. */
internal data class ArtistInfo(val name: String, val picture: String?, val library: String?, val biography: String?)

/** What it says of the song: [cells] from Song details, the [stars] when they show here, and how it's playing. */
internal data class SongInfo(val cells: List<Pair<String, String>>, val stars: Int?, val stream: Pair<Pair<String, String?>, PlayingAs>?)

/** [PlayerInfo] as it's drawn, from what's known. Either part may be missing; the line is only between two. */
@Composable
internal fun PlayerInfoPanes(
    artist: ArtistInfo?,
    song: SongInfo?,
    modifier: Modifier = Modifier,
    onRate: (Int) -> Unit = {},
    onOpenArtist: () -> Unit = {},
    onOpenDetails: () -> Unit = {},
    onPullAtTop: (Boolean) -> Unit = {},
) {
    val scroll = rememberScrollState()
    val pulled by rememberUpdatedState(onPullAtTop)
    val holds = remember(scroll) {
        object : NestedScrollConnection {
            // The page was off its top at some point of this drag: such a drag only scrolls, it never moves the player.
            var read = false

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (scroll.value > 0) read = true
                return Offset.Zero
            }

            // A swipe up that the page doesn't use to scroll stops here, so it never opens the queue from under a
            // finger that was reading. Going down, only part of it passes on: the player gives way slowly.
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y < 0f) return Offset(0f, available.y)
                if (available.y > 0f) {
                    val on = infoPullGiven(available.y, read)
                    if (on > 0f) pulled(true)
                    return Offset(0f, available.y - on)
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                read = false
                pulled(false)
                return Velocity(0f, available.y)
            }
        }
    }
    Column(
        modifier
            .testTag("playerInfoPage")
            // Where there's more above or below, the page fades out there instead of being cut through a line of words.
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val fade = INFO_FADE.toPx()
                if (scroll.canScrollBackward) {
                    drawRect(
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = 0f, endY = fade),
                        topLeft = Offset.Zero, size = Size(size.width, fade), blendMode = BlendMode.DstIn,
                    )
                }
                if (scroll.canScrollForward) {
                    drawRect(
                        Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - fade, endY = size.height),
                        topLeft = Offset(0f, size.height - fade), size = Size(size.width, fade), blendMode = BlendMode.DstIn,
                    )
                }
            }
            .nestedScroll(holds)
            .verticalScroll(scroll),
        verticalArrangement = Arrangement.spacedBy(Space.Page),
    ) {
        // Nothing known of the artist or the song (no artist in the library, the server not answering): say so, so
        // the page isn't left blank.
        if (artist == null && song == null) {
            Text("Nothing more about this song yet.", style = TextStyles.Detail, color = INFO_SECOND, modifier = Modifier.testTag("playerInfoEmpty"))
        }
        if (artist != null) {
            Column(
                // Not clipped to a shape: a rounded corner would cut the first letter at its top.
                Modifier.fillMaxWidth().clickable(onClickLabel = "Open artist", role = Role.Button, onClick = onOpenArtist).testTag("aboutArtist"),
                verticalArrangement = Arrangement.spacedBy(Space.Medium),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.Medium), verticalAlignment = Alignment.CenterVertically) {
                    if (artist.picture != null) Cover(artist.picture, SMALL_COVER, Modifier.size(ARTIST_FACE), CircleShape)
                    Column(Modifier.weight(1f)) {
                        Text(artist.name, style = TextStyles.Title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (artist.library != null) Text(artist.library, style = TextStyles.Small, color = INFO_SECOND, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (!artist.biography.isNullOrBlank()) {
                    Text(artist.biography, style = TextStyles.Detail, color = INFO_SECOND, maxLines = BIOGRAPHY_LINES, overflow = TextOverflow.Ellipsis)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Tight)) {
                    Text("Open artist", style = TextStyles.Detail.medium, maxLines = 1)
                    Icon(Icons.Rounded.ChevronRight, null, Modifier.size(IconSize.Small))
                }
            }
        }
        if (artist != null && song != null) {
            Box(Modifier.fillMaxWidth().height(INFO_LINE).background(Color.White.copy(alpha = INFO_LINE_ALPHA)).testTag("playerInfoLine")) // spacing: exact (a hairline)
        }
        if (song != null) {
            Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Song details", onClick = onOpenDetails).testTag("aboutSong")) {
                if (song.stars != null) AboutRating(song.stars, line = song.cells.isNotEmpty() || song.stream != null, onRate = onRate)
                if (song.stream != null) {
                    StreamPath(song.stream.first, song.stream.second, boxed = false)
                    if (song.cells.isNotEmpty()) Spacer(Modifier.height(Space.Page))
                }
                song.cells.chunked(2).forEachIndexed { i, row ->
                    Row(Modifier.fillMaxWidth().padding(bottom = if (i == (song.cells.size - 1) / 2) Space.Tight else Space.Medium)) {
                        row.forEach { (label, value) ->
                            Column(Modifier.weight(1f)) {
                                Text(label.uppercase(), style = TextStyles.Small.medium, color = Color.White.copy(alpha = 0.45f), letterSpacing = 0.4.sp)
                                Text(value, style = TextStyles.Body, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/**
 * How much of a pull down on the second page, [dy] px left over at its top, moves the player: none when the page was
 * [read] (scrolled off its top) during the drag, else [INFO_PULL_GIVE] of it, so closing from here takes a long pull.
 */
internal fun infoPullGiven(dy: Float, read: Boolean): Float = if (read || dy <= 0f) 0f else dy * INFO_PULL_GIVE

private const val INFO_PULL_GIVE = 0.4f

/** The artist's round picture on the second page. */
private val ARTIST_FACE = 56.dp
/** How much of the biography shows: Open artist has the rest. */
private const val BIOGRAPHY_LINES = 5
private val INFO_SECOND = Color.White.copy(alpha = 0.72f)
private val INFO_LINE = 1.dp
private val INFO_FADE = 32.dp
private const val INFO_LINE_ALPHA = 0.14f

/**
 * Five stars to rate a song (issue #1043): a tap gives that many, a tap on the rating it has takes it off. Small under
 * the title and in a menu, [big] in About this song. [dim] is the colour of the stars not given.
 */
@Composable
fun StarRow(stars: Int, modifier: Modifier = Modifier, big: Boolean = false, tag: String = "stars", dim: Color = Color.White.copy(alpha = 0.45f), onRate: (Int) -> Unit) {
    Row(modifier.testTag(tag).semantics { stateDescription = StarRatings.words(stars) }) {
        for (n in 1..StarRatings.MOST) {
            Box(
                Modifier
                    .size(if (big) STAR_TOUCH_BIG else STAR_TOUCH)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { onRate(StarRatings.tapped(stars, n)) }
                    .testTag("$tag-$n"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Star,
                    if (n == stars) "Remove the rating" else StarRatings.words(n),
                    tint = if (n <= stars) StarGold else dim,
                    modifier = Modifier.size(if (big) STAR_SIZE_BIG else STAR_SIZE),
                )
            }
        }
    }
}

/** A star and the room around it that takes the tap: small (under the title, in a menu) and big (About this song). */
internal val STAR_SIZE = IconSize.Normal
internal val STAR_TOUCH = 32.dp
internal val STAR_SIZE_BIG = IconSize.Big
internal val STAR_TOUCH_BIG = 40.dp

/** Whether a song's stars show: ratings on, a server that keeps them, and a song of that server (not a station). */
internal fun ratingShown(on: Boolean, kept: Boolean, songId: String?): Boolean = on && kept && songId != null && !OutsideMedia.isOutside(songId)

/**
 * File → Playing in About this song (issue #1038): one box (the owner, 16 Nov: "one continuous box for all this info,
 * slightly smaller, tidier"), the file as it is on the server at the left, an arrow, and what is really playing at the
 * right, its first line in the accent colour only when that isn't the file as it is (converted to Opus, or an Opus
 * download).
 */
@Composable
internal fun StreamPath(file: Pair<String, String?>, playing: PlayingAs, boxed: Boolean = true) {
    Row(
        Modifier
            .fillMaxWidth()
            .testTag("streamPath")
            // The Flow pad's curve, with room inside it so no word meets the curve; none on now playing's second page,
            // which has no boxes.
            .then(if (boxed) Modifier.clip(RoundedCornerShape(STREAM_CORNER)).background(Color.White.copy(alpha = 0.06f)).padding(horizontal = Space.Page, vertical = Space.Small) else Modifier)
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.Small),
    ) {
        // The file's side is as wide as its words ("FLAC", "2,116 kbit/s" never broken), Playing gets the rest.
        StreamEnd("FILE", file.first, file.second, lit = false, Modifier.width(IntrinsicSize.Max).fillMaxHeight().testTag("streamFile"))
        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Color.White.copy(alpha = 0.45f), modifier = Modifier.size(STREAM_ARROW))
        StreamEnd("PLAYING", playing.title, playing.detail, lit = playing.differs, Modifier.weight(1f).fillMaxHeight().testTag("streamPlaying"), more = playing.sound)
    }
}

@Composable
private fun StreamEnd(label: String, title: String, detail: String?, lit: Boolean, modifier: Modifier, more: String? = null) {
    // Both sides start at the top, so their labels and their first lines sit on one line each.
    Column(modifier, verticalArrangement = Arrangement.Top) {
        Text(label, style = TextStyles.Small.medium, color = Color.White.copy(alpha = 0.45f), letterSpacing = 0.4.sp, maxLines = 1)
        Text(title, style = TextStyles.Detail, fontWeight = FontWeight.SemiBold, color = if (lit) Accent else Color.Unspecified, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (detail != null) Text(detail, style = TextStyles.Small, color = Color.White.copy(alpha = 0.72f), maxLines = 3, overflow = TextOverflow.Ellipsis)
        // What the phone does with it: untouched, unchanged, resampled, blended.
        if (more != null) Text(more, style = TextStyles.Small, color = Color.White.copy(alpha = 0.72f), maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("streamSound"))
    }
}

private val STREAM_ARROW = IconSize.Small
/** As the Flow pad's corners (MoodShaper's board). */
internal val STREAM_CORNER = Corner.Sheet
internal val STREAM_ARROW_FOR_TESTS get() = STREAM_ARROW

/**
 * How [song] is playing now, for About this song (issue #1038): on a TV or speaker, from its download, converted by the
 * server, from the song cache, or streamed as it is. Null for a radio station or podcast, which has no file.
 */
@Composable
internal fun rememberPlayingAs(song: Song, state: app.siansa.playback.PlayerState): PlayingAs? {
    if (OutsideMedia.isOutside(song.id)) return null
    val graph = LocalGraph.current
    val context = LocalContext.current
    val cast by app.siansa.playback.Cast.status.collectAsStateWithLifecycle()
    val dlna by app.siansa.playback.dlna.Dlna.selected.collectAsStateWithLifecycle()
    val downloads by graph.downloads.list.collectAsStateWithLifecycle()
    val download = remember(song.id, downloads) {
        if (graph.downloads.fileFor(song.id) == null) null else downloads.done.firstOrNull { it.song.id == song.id }?.kbps ?: 0
    }
    // Asked as the song comes up and again when it starts or stops loading: a song loaded ahead is all there already.
    val cached by androidx.compose.runtime.produceState(false, song.id, state.buffering) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            app.siansa.playback.songFullyCached(graph.songCache, app.siansa.playback.songCacheKey(graph.source.streamUrl(song.id)))
        }
    }
    val wifi = remember(song.id, state.transcodeKbps, state.isPlaying) { app.siansa.playback.Streaming.isUnmetered(context) }
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    // What blends this song at its changes: a DJ mix or radio it's part of, or the crossfade for every song.
    val seed by graph.songRadio.seed.collectAsStateWithLifecycle()
    val blended = when {
        seed != null && graph.songRadio.mode == app.siansa.mix.ContinuousMode.DJ -> "DJ mix"
        graph.continuousPlay.addedForDj(song.id) || app.siansa.mix.AlbumDjMix.isOn(song.id) -> "DJ mix"
        settings.crossfade != app.siansa.playback.CrossfadeMode.OFF -> "crossfade"
        else -> null
    }
    // The file's sample rate comes with the song's details, which the card loads: it's put in there ([PlayingAs.heard]).
    return PlayingAs.of(device = dlna?.name ?: cast.device, downloadKbps = download, transcodeKbps = state.transcodeKbps, cached = cached, wifi = wifi,
        cacheOn = app.siansa.playback.songCacheOn(settings)).copy(told = PlayingAs.Told(dlna?.name ?: cast.device, download, state.transcodeKbps, cached, wifi,
        app.siansa.playback.songCacheOn(settings), settings.untouchedNow, blended))
}

/**
 * The rating in About this song (issue #1043): "Your rating" and what it is in words, the five stars at the right, and
 * a [line] under it, the same gap above and below, when the song's details follow.
 */
@Composable
internal fun AboutRating(stars: Int, line: Boolean, onRate: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().testTag("aboutRating"), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("YOUR RATING", style = TextStyles.Small.medium, color = Color.White.copy(alpha = 0.45f), letterSpacing = 0.4.sp, maxLines = 1)
            Text(StarRatings.words(stars), style = TextStyles.Detail, color = Color.White.copy(alpha = 0.75f), maxLines = 1)
        }
        StarRow(stars, big = true, tag = "aboutStars", onRate = onRate)
    }
    if (line) {
        Spacer(Modifier.height(Space.Medium))
        HorizontalDivider(Modifier.testTag("aboutRatingLine"), color = Color.White.copy(alpha = 0.14f))
        Spacer(Modifier.height(Space.Medium))
    }
}

// ---- Lyrics, opened ----

/**
 * Lyrics over the whole screen, on a colour from the cover: the line playing now white, lines already sung
 * dimmed, and the ones to come in a colour that stays readable on that background ([lyricsColors]). Synced lyrics follow the song and a tap on a line jumps there; plain
 * lyrics just scroll. The seek bar and controls stay at the bottom.
 */
@Composable
fun LyricsScreen(song: Song?, tint: Color, onClose: () -> Unit, menu: () -> Unit, controls: @Composable () -> Unit) {
    BackHandler(onBack = onClose)
    val graph = LocalGraph.current
    val position by rememberPosition()
    val lyrics by loadState("lyrics-${song?.id}") { song?.let { graph.source.lyrics(it) } }
    val colors = LyricsTextColors
    // Pulling down closes the lyrics only, never the whole player under them (the owner, 16 Nov): once the lines
    // are back at their top the panel follows the finger, and nothing of the pull or its fling is left for the player.
    val scope = rememberCoroutineScope()
    val close by rememberUpdatedState(onClose)
    var pulled by remember { mutableFloatStateOf(0f) }
    var height by remember { mutableFloatStateOf(1f) }
    fun settle(speed: Float) {
        if (pullCloses(pulled, height, speed)) {
            close()
        } else if (pulled > 0f) {
            val from = pulled
            scope.launch { animate(from, 0f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) { v, _ -> pulled = v } }
        }
    }
    val pull = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (pulled > 0f && available.y < 0f) {
                    val used = max(available.y, -pulled)
                    pulled += used
                    return Offset(0f, used)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 0f && source == NestedScrollSource.UserInput) pulled += available.y
                return available  // what the lines didn't use stops here
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pulled > 0f) {
                    settle(available.y)
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .onSizeChanged { height = it.height.toFloat().coerceAtLeast(1f) }
            .graphicsLayer { translationY = pulled }
            .testTag("lyricsScreen")
            .nestedScroll(pull)
            .pointerInput(Unit) {
                // Drags on the parts that don't scroll (the heading, the controls' edges).
                val tracker = VelocityTracker()
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f; tracker.resetTracking() },
                    onDragEnd = { settle(tracker.calculateVelocity().y) },
                    onDragCancel = { settle(0f) },
                ) { change, dy ->
                    total += dy
                    tracker.addPosition(change.uptimeMillis, Offset(0f, total))
                    pulled = (pulled + dy).coerceAtLeast(0f)
                }
            }
            .background(Brush.verticalGradient(lyricsBackground(tint)))
            // Covers the player completely: touches don't reach it.
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { }
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.Tight, vertical = Space.Tight), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Rounded.KeyboardArrowDown, "Close lyrics", Modifier.size(IconSize.Big)) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(song?.title.orEmpty(), style = TextStyles.Detail.medium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song?.artist.orEmpty(), style = TextStyles.Small, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = menu) { Icon(Icons.Rounded.MoreVert, "More") }
        }
        // The lines fade out at the top and bottom instead of being cut off.
        val fadePx = with(LocalDensity.current) { 40.dp.toPx() }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val stops = lyricsFadeStops(size.height, fadePx).map { (at, alpha) -> at to Color.Black.copy(alpha = alpha) }
                    drawRect(Brush.verticalGradient(*stops.toTypedArray()), blendMode = BlendMode.DstIn)
                }
                .padding(horizontal = Space.Section),
        ) {
            LoadBox(lyrics) { loaded ->
                if (loaded == null || loaded.lines.isEmpty()) {
                    Text("No lyrics for this song", color = Color.White.copy(alpha = 0.7f), modifier = Modifier.align(Alignment.Center))
                    return@LoadBox
                }
                if (!loaded.synced) {
                    Text(
                        loaded.lines.joinToString("\n") { it.text },
                        style = TextStyles.Headline,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = Space.Page),
                    )
                    return@LoadBox
                }
                val listState = rememberLazyListState()
                val current = loaded.lines.indexOfLast { (it.startMs ?: Long.MAX_VALUE) <= position }
                LaunchedEffect(current) { if (current >= 0) listState.animateScrollToItem(max(0, current - 2)) }
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = Space.Page)) {
                    itemsIndexed(loaded.lines) { index, line ->
                        // Word-timed lyrics: the line playing now fills in word by word (or syllable by syllable).
                        if (index == current && line.words.isNotEmpty()) {
                            KaraokeLine(line, loaded.lines.getOrNull(index + 1)?.startMs, colors, Modifier.fillMaxWidth().clickable { line.startMs?.let { graph.player.seekTo(it) } }.padding(vertical = Space.Small))
                            return@itemsIndexed
                        }
                        Text(
                            line.text.ifBlank { "♪" },
                            style = TextStyles.Headline,
                            fontWeight = FontWeight.ExtraBold,
                            color = when {
                                index == current -> colors.current
                                index < current -> colors.sung
                                else -> colors.upcoming
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { line.startMs?.let { graph.player.seekTo(it) } }
                                .padding(vertical = Space.Small),
                        )
                    }
                }
            }
        }
        Box(Modifier.padding(horizontal = Space.Section).padding(bottom = Space.Page)) { controls() }
    }
}

/** A small round button with a circle behind it, for the queue at the bottom right of the player. */
/**
 * The lyrics button under the controls: a speech bubble with quote marks. Greyed out, and not tappable,
 * when the song has no lyrics (#294).
 */
@Composable
fun LyricsButton(enabled: Boolean, open: Boolean = false, onClick: () -> Unit) {
    // While the lyrics are open, the same button in the accent colour closes them.
    val color = if (open) Accent else Color.White.copy(alpha = if (enabled) 0.9f else 0.3f)
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .clickable(enabled = enabled, onClickLabel = if (open) "Close lyrics" else "Show lyrics", onClick = onClick)
            .testTag(if (open) "closeLyricsButton" else "lyricsButton"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.ChatBubble, if (open) "Close lyrics" else if (enabled) "Lyrics" else "No lyrics for this song", tint = color)
        // The quote marks, cut out of the bubble in the player's dark colour, a little above centre where the
        // bubble's body is.
        Icon(
            Icons.Rounded.FormatQuote,
            null,
            tint = Color.Black.copy(alpha = 0.75f),
            modifier = Modifier.size(IconSize.Small).offset(y = (-2).dp), // spacing: exact
        )
    }
}

@Composable
fun RoundIcon(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = Color.White.copy(alpha = 0.9f))
    }
}

/** How a word-timed line looks at [positionMs]: how many of its words have been sung. */
fun sungWords(line: app.siansa.data.LyricLine, positionMs: Long): Int = line.words.count { it.startMs <= positionMs }

/**
 * How far through a word-timed line the singing is at [positionMs], in letters (issue #362): the words already
 * sung in full, plus the part of the word being sung that its time so far covers, so the fill glides through the
 * word instead of jumping a word at a time. A word lasts until the next one starts; the last one until [lineEndMs]
 * (the next line), at most [LAST_WORD_MS].
 */
fun sungLetters(line: app.siansa.data.LyricLine, positionMs: Long, lineEndMs: Long?): Float {
    var letters = 0f
    line.words.forEachIndexed { i, word ->
        if (positionMs < word.startMs) return letters
        val end = line.words.getOrNull(i + 1)?.startMs
            ?: (lineEndMs?.coerceAtMost(word.startMs + LAST_WORD_MS) ?: (word.startMs + LAST_WORD_MS))
        val span = (end - word.startMs).coerceAtLeast(1)
        val part = ((positionMs - word.startMs).toFloat() / span).coerceIn(0f, 1f)
        letters += word.text.length * part
        if (part < 1f) return letters
    }
    return letters
}

/** How long the last word of a line takes to fill when nothing says when it ends. */
const val LAST_WORD_MS = 900L

/**
 * The line playing now, for lyrics timed word by word (issue #362): the whole line in the colour of the lines to
 * come, with a white copy on top revealed letter by letter as the words are sung. The position is read from the
 * player a few times a second and carried on smoothly in between, frame by frame, so the fill glides rather than
 * stepping; only the drawing updates, not the layout.
 */
@Composable
private fun KaraokeLine(line: app.siansa.data.LyricLine, lineEndMs: Long?, colors: LyricsColors, modifier: Modifier) {
    val graph = LocalGraph.current
    val sung = remember(line) { androidx.compose.runtime.mutableFloatStateOf(0f) }
    LaunchedEffect(line) {
        var base = graph.player.positionMs()
        var baseAt = 0L
        while (true) {
            androidx.compose.runtime.withFrameMillis { frame ->
                if (baseAt == 0L || frame - baseAt >= RESAMPLE_MS) {
                    base = graph.player.positionMs()
                    baseAt = frame
                }
                val playing = graph.player.state.value.isPlaying
                val position = if (playing) base + (frame - baseAt) else base
                sung.floatValue = sungLetters(line, position, lineEndMs)
            }
        }
    }
    val text = line.words.joinToString("") { it.text }
    var layout by remember(line) { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    val style = TextStyles.Headline
    Box(modifier) {
        Text(text, style = style, fontWeight = FontWeight.ExtraBold, color = colors.upcoming, onTextLayout = { layout = it })
        Text(
            text,
            style = style,
            fontWeight = FontWeight.ExtraBold,
            color = colors.current,
            modifier = Modifier.drawWithContent {
                val l = layout ?: return@drawWithContent
                val path = sungPath(l, sung.floatValue)
                clipPath(path) { this@drawWithContent.drawContent() }
            },
        )
    }
}

/** How often the karaoke line asks the player where it is; in between it counts on by itself. */
private const val RESAMPLE_MS = 250L

/** The area of [layout] covering the first [letters] letters, the last one in part, line by line as it wraps. */
private fun sungPath(layout: androidx.compose.ui.text.TextLayoutResult, letters: Float): androidx.compose.ui.graphics.Path {
    val path = androidx.compose.ui.graphics.Path()
    val count = layout.layoutInput.text.length
    if (letters <= 0f || count == 0) return path
    val whole = letters.toInt().coerceAtMost(count)
    for (i in 0 until whole) path.addRect(layout.getBoundingBox(i))
    if (whole < count) {
        val part = letters - whole
        if (part > 0f) {
            val box = layout.getBoundingBox(whole)
            path.addRect(androidx.compose.ui.geometry.Rect(box.left, box.top, box.left + box.width * part, box.bottom))
        }
    }
    return path
}
