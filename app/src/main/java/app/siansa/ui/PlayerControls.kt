package app.siansa.ui

import app.siansa.data.OutsideMedia
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.ui.platform.testTag
import android.os.SystemClock
import app.siansa.log.AppLog
import app.siansa.playback.SeekTracker
import kotlinx.coroutines.delay
import app.siansa.data.cover
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex
import kotlinx.coroutines.flow.first
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import kotlinx.coroutines.launch
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.ui.layout.layout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import app.siansa.data.Song
import app.siansa.playback.PlayerState

/**
 * Now playing's top: the [row] ("Playing from album", the arrow and ⋮) and the [cover]. The cover takes the room that's
 * left under a [topGap], the row and a [Space.Page] gap, down to a [Space.Medium] gap, and is centred in it; the row
 * then sits exactly halfway between the top and the cover's top edge. [belowCover] sits at the bottom of the cover's
 * room, in the middle.
 */
@Composable
internal fun PlayerTop(
    topGap: androidx.compose.ui.unit.Dp,
    row: @Composable () -> Unit,
    cover: @Composable () -> Unit,
    belowCover: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    androidx.compose.ui.layout.Layout(
        contents = listOf(row, cover, belowCover),
        modifier = modifier.testTag("playerTop"),
    ) { (rows, covers, belows), constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val rowPlaced = rows.map { it.measure(loose) }
        val rowHeight = rowPlaced.maxOfOrNull { it.height } ?: 0
        val gap = topGap.roundToPx()
        val above = Space.Page.roundToPx()
        val under = Space.Medium.roundToPx()
        val room = (height - gap - rowHeight - above - under).coerceAtLeast(0)
        val coverPlaced = covers.map { it.measure(loose.copy(maxHeight = room)) }
        val coverHeight = coverPlaced.maxOfOrNull { it.height } ?: 0
        val coverTop = playerCoverTop(gap, rowHeight, above, room, coverHeight)
        val belowPlaced = belows.map { it.measure(loose) }
        layout(width, height) {
            val rowY = playerTopRowY(coverTop, rowHeight)
            rowPlaced.forEach { it.place(0, rowY) }
            coverPlaced.forEach { it.place((width - it.width) / 2, coverTop) }
            belowPlaced.forEach { it.place((width - it.width) / 2, height - under - it.height) }
        }
    }
}

@Composable
internal fun TopRow(song: Song?, label: String, mix: String?, onClose: () -> Unit, onAlbum: () -> Unit, onMenu: () -> Unit, onSleep: () -> Unit) {
    val timerRunning = LocalGraph.current.sleepTimer.state.collectAsStateWithLifecycle().value != null
    Row(Modifier.fillMaxWidth().testTag("playerTopRow"), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) { Icon(Icons.Rounded.KeyboardArrowDown, "Close", Modifier.size(IconSize.Big)) }
        if (timerRunning) Spacer(Modifier.size(48.dp))  // spacing: exact (the width of the button it balances)
        Column(Modifier.weight(1f).clickable(enabled = mix != null || song?.albumId != null, onClick = onAlbum), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = TextStyles.Small.medium, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.testTag("playingFrom"))
            Text(
                mix ?: song?.album.orEmpty(),
                style = TextStyles.Detail.medium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        SleepIndicator(onClick = onSleep)
        MoreButton("Song options", onMenu, enabled = song != null)
    }
}

/**
 * While a sleep timer runs, the moon with the time left shows in the top row; it opens the
 * timer. Otherwise the timer is only in the ⋮ menu, so the player stays uncluttered.
 */
@Composable
private fun SleepIndicator(onClick: () -> Unit) {
    val graph = LocalGraph.current
    val timer by graph.sleepTimer.state.collectAsStateWithLifecycle()
    if (timer != null) SleepTimerButton(onClick = onClick)
}

@Composable
internal fun TitleRow(song: Song?, liked: Boolean, stars: Int? = null, onRate: (Int) -> Unit = {}, onArtist: () -> Unit, onHeart: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        TitleAndHeart(song, liked, onArtist, onHeart)
        // The stars, when they're shown under the title (issue #1043), on a line of their own so the heart stays where
        // it is: the first star's left edge under the text's.
        if (stars != null) {
            StarRow(stars, Modifier.padding(top = Space.Tight).offset(x = -(STAR_TOUCH - STAR_SIZE) / 2), tag = "titleStars", onRate = onRate) // spacing: exact
        }
    }
}

@Composable
private fun TitleAndHeart(song: Song?, liked: Boolean, onArtist: () -> Unit, onHeart: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                song?.title ?: "Nothing playing",
                style = TextStyles.Headline,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.basicMarquee(),
            )
            Text(
                song?.artist.orEmpty(),
                style = TextStyles.Body,
                color = Color.White.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(enabled = song?.artistId != null || song?.artists?.isNotEmpty() == true, onClick = onArtist),
            )
        }
        // A radio station or podcast episode isn't on the music server, so it can't be liked (issue #353).
        if (song != null && OutsideMedia.isOutside(song.id)) return@Row
        IconButton(onClick = onHeart, enabled = song != null) {
            Icon(
                if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                if (liked) "Remove from liked songs" else "Like",
                tint = if (liked) HeartRed else Color.White,
                modifier = Modifier.size(IconSize.Big),
            )
        }
    }
}

/**
 * A thin line with a small round thumb: amber for what's played, faint for the rest. The thumb grows
 * while you drag, and the time shown follows your finger.
 */
@Composable
internal fun SeekBar(state: PlayerState, modifier: Modifier = Modifier, onTrackWidth: (Int) -> Unit = {}, onTrackCentre: (Float) -> Unit = {}) {
    val graph = LocalGraph.current
    val tracker = remember { SeekTracker() }
    var shown by remember { mutableStateOf(graph.player.progress().let { SeekTracker.Shown(it.positionMs, it.durationMs) }) }
    // Read the player every frame (its position is estimated locally, so this is cheap) for smooth movement.
    LaunchedEffect(tracker) {
        var lastTrack: String? = null
        while (true) {
            val p = graph.player.progress()
            shown = tracker.update(p.mediaId, p.positionMs, p.durationMs, p.playing, SystemClock.elapsedRealtime())
            if (p.mediaId != lastTrack) {
                AppLog.d("Player", "Seek bar: new song, starts at ${p.positionMs} ms of ${p.durationMs} ms")
                lastTrack = p.mediaId
            }
            // Five times a second is smooth for a thin bar (a 4-minute song moves it about a pixel each time),
            // and between updates the screen is idle: no redrawing every frame (battery, and the emulator
            // tests that wait for the screen to settle, issue #162).
            delay(if (p.playing) 200 else 400)
        }
    }
    var dragging by remember { mutableStateOf<Float?>(null) }
    val duration = shown.durationMs.coerceAtLeast(1L)
    val fraction = dragging ?: shown.fraction
    fun seek(to: Float) {
        val ms = (to * duration).toLong()
        tracker.seekTo(ms, SystemClock.elapsedRealtime())
        shown = SeekTracker.Shown(ms, shown.durationMs)
        AppLog.d("Player", "Seek to $ms ms of $duration ms")
        graph.player.seekTo(ms)
    }
    val thumb by animateDpAsState(if (dragging != null) 16.dp else 11.dp, Motion.fast(), label = "thumb")
    Column(modifier.padding(top = Space.Medium)) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(SEEK_TRACK_HEIGHT)
                // Where its line is, for the slide's up choice to sit on (issue #963), and how wide, for the DJ mix
                // bar's places (issue #1033).
                .onGloballyPositioned {
                    onTrackCentre(it.middleInRoot())
                    onTrackWidth(it.size.width)
                }
                .pointerInput(duration) {
                    detectTapGestures { offset -> seek((offset.x / size.width).coerceIn(0f, 1f)) }
                }
                .pointerInput(duration) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset -> dragging = (offset.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = {
                            dragging?.let { seek(it) }
                            dragging = null
                        },
                        onDragCancel = { dragging = null },
                    ) { change, _ -> dragging = (change.position.x / size.width).coerceIn(0f, 1f) }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            val width = maxWidth
            Box(Modifier.fillMaxWidth().height(3.dp).clip(Corner.Round).background(Color.White.copy(alpha = 0.22f)))
            Box(Modifier.width(width * fraction).height(3.dp).clip(Corner.Round).background(Accent))
            Box(
                Modifier
                    .offset(x = (width * fraction - thumb / 2).coerceIn(0.dp, width - thumb))
                    .size(thumb)
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                formatDuration(((fraction * duration) / 1000).toLong()),
                style = TextStyles.Small.medium,
                color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.weight(1f),
            )
            Text(
                "-" + formatDuration(((duration - fraction * duration) / 1000).toLong()),
                style = TextStyles.Small.medium,
                color = Color.White.copy(alpha = 0.7f),
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * Repeat, previous, play, next and add to playlist. [onSlide]: what a slide from the play button runs (issue #919),
 * null for none; [onSlideLabel] gets what the slide shows, for the cover (issue #933).
 */
@Composable
internal fun Controls(
    state: PlayerState,
    onSlide: ((PlaySlide) -> Unit)? = null,
    onSlideLabel: (SlideLabel?) -> Unit = {},
    upTo: Float? = null,
    // The seek bar's width, where the DJ mix bar comes in (issue #1033); null: no bar here (the lyrics screen).
    djBarWidthPx: Int? = null,
    onDjBar: (DjBarSpot, starting: Boolean) -> Unit = { _, _ -> },
) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val radioSeed by graph.songRadio.seed.collectAsStateWithLifecycle()
    // An album's DJ mix (issue #965) gives the play button its grooves too.
    val albumDj by app.siansa.mix.AlbumDjMix.playing.collectAsStateWithLifecycle()
    // While a finger slides from the play button, the other controls make way: dimmed, and the one on the slide's
    // side out of the way.
    var sliding by remember { mutableStateOf<SlideWay?>(null) }
    val others by animateFloatAsState(if (sliding != null) SLIDING_OTHERS else 1f, Motion.fast(), label = "controlsDim")
    fun alphaOf(side: SlideWay?) = if (sliding != null && sliding == side) 0f else others
    // A short buzz for repeat and add to playlist (issue #771), as for the mini player's swipe (#763); the phone's
    // touch-feedback setting decides whether it's felt.
    val buzz = rememberBuzz()
    Row(
        Modifier.fillMaxWidth().zIndex(if (sliding != null) 1f else 0f).padding(vertical = Space.Small),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Repeat on the left, add to playlist on the right (issue #370); shuffle is in the ⋮ menu.
        Box(Modifier.alpha(others)) { StateButton(
            icon = if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            label = repeatLabel(state.repeatMode),
            on = state.repeatMode != Player.REPEAT_MODE_OFF,
            tag = "repeatButton",
        ) {
            buzz.hold()
            graph.player.cycleRepeat()
            AppLog.i("Player", "Repeat: " + repeatLabel(nextRepeat(state.repeatMode)).lowercase())
        } }
        IconButton(onClick = { graph.player.previous() }, modifier = Modifier.size(56.dp).alpha(alphaOf(SlideWay.LEFT))) {
            Icon(Icons.Rounded.SkipPrevious, "Previous", Modifier.size(IconSize.Big))
        }
        // Tap to play or pause; press and hold to stop and clear the queue; slide for a mix (issue #919). A radio
        // station or podcast has nothing to mix from.
        val song = state.current
        val slides = settings.playSlides.let { if (onSlide == null || song == null || OutsideMedia.isOutside(song.id)) it.copy(on = false) else it }
        // The up choice sits on the seek bar's line when there is one (issue #963).
        var playCentre by remember { mutableStateOf<Float?>(null) }
        // How much smaller the buttons are drawn on a low screen ([shrinkToFit]): the slide is measured on the button itself.
        var drawnAt by remember { mutableFloatStateOf(1f) }
        // Up is the DJ mix bar (issues #1033, #1035): while a DJ mix plays, a radio's shapes and Stop, a list's own mix only
        // Stop; with none playing, the shapes and Start, when up starts a DJ mix and one can start (else up is as set).
        val djRadio = radioSeed != null && graph.songRadio.mode == app.siansa.mix.ContinuousMode.DJ
        val listMix = song != null && song.id in albumDj
        val djBeats by graph.djReady.beats.collectAsStateWithLifecycle()
        val connection by graph.connection.state.collectAsStateWithLifecycle()
        val djProblem = app.siansa.mix.DjReady.problem(settings, connection, djBeats)
        val canStart = slides.on && slides.up == PlaySlide.DJ_MIX && djProblem == null
        val barPlaces = djBarPlaces(settings.djBarOrder, djRadio, listMix, canStart).takeIf { djBarWidthPx != null }
        PlayButton(
            modifier = Modifier.onGloballyPositioned { playCentre = it.middleInRoot(); drawnAt = it.scaleInRoot() },
            upReachPx = upReach(playCentre, upTo, drawnAt),
            playing = state.isPlaying,
            slides = slides,
            djMix = djRadio || listMix,
            djBar = barPlaces?.spots,
            djBarWidthPx = djBarWidthPx,
            onDjBar = { place -> barPlaces?.let { onDjBar(place, it.starting) } },
            onToggle = { graph.player.togglePlay() },
            onStop = { graph.player.stop() },
            onSlide = { onSlide?.invoke(it) },
            unavailable = { slideUnavailable(it, settings, graph.connection.current.soundProblem(settings), djProblem) },
            onSliding = { shown ->
                sliding = shown?.way
                onSlideLabel(shown?.let {
                    val places = barPlaces
                    if (it.bar && places != null) {
                        SlideLabel(PlaySlide.DJ_MIX, it.way, it.armed, bar = DjBarView(places.spots, it.spot, places.starting, it.rise))
                    } else {
                        val slide = slides.of(it.way)
                        SlideLabel(slide, it.way, it.armed, slideUnavailable(slide, settings, graph.connection.current.soundProblem(settings), djProblem))
                    }
                })
            },
        )
        IconButton(onClick = { graph.player.next() }, modifier = Modifier.size(56.dp).alpha(alphaOf(SlideWay.RIGHT))) {
            Icon(Icons.Rounded.SkipNext, "Next", Modifier.size(IconSize.Big))
        }
        var picking by remember { mutableStateOf(false) }
        // A Flow mix is saved whole, under its own name; any other music adds the song.
        val mix = graph.flow.live(state)
        Box(Modifier.alpha(others)) { StateButton(icon = Icons.Rounded.AddCircleOutline, label = if (mix != null) "Save this mix as a playlist" else "Add to playlist", on = false, tag = "addToPlaylistButton") {
            buzz.hold()
            if (state.current != null) picking = true
        } }
        if (picking && mix != null) {
            SaveAsPlaylistDialog(mix.name, state.queue) { picking = false }
        } else if (picking) {
            val launch = rememberPlayLauncher()
            state.current?.let { song ->
                AddToPlaylistDialog(listOf(song)) { message ->
                    picking = false
                    message?.let { launch.notify(it) }
                }
            } ?: run { picking = false }
        }
    }
}

/**
 * A button beside the play controls (issue #370): white, or the accent with a dot under it while [on], so the
 * change shows on any theme, also where the accent is pale. One tap does it: the whole 48 dp square answers.
 */
@Composable
internal fun StateButton(icon: ImageVector, label: String, on: Boolean, tag: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = label, onClick = onClick).testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = if (on) Accent else Color.White)
        if (on) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = Space.Tight)
                    .size(4.dp) // spacing: exact (a dot)
                    .clip(CircleShape)
                    .background(Accent)
                    .testTag("$tag-on"),
            )
        }
    }
}

/** What the repeat button is set to, for screen readers and the log (issue #370). */
internal fun repeatLabel(mode: Int): String = when (mode) {
    Player.REPEAT_MODE_ALL -> "Repeat all"
    Player.REPEAT_MODE_ONE -> "Repeat this song"
    else -> "Repeat off"
}

/** The repeat mode one tap moves to: off → all → this song → off. */
internal fun nextRepeat(mode: Int): Int = when (mode) {
    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
    else -> Player.REPEAT_MODE_OFF
}

/** The lyrics and queue buttons' width under the controls; the device name gets the rest (issue #311). */
internal val SIDE_BUTTON_WIDTH = 72.dp

/** Over the name at the top of now playing: a Flow mix is named ([mix]), anything else is its album. */
internal fun playingFromLabel(mix: String?): String = if (mix != null) "NOW PLAYING FROM" else "PLAYING FROM ALBUM"
