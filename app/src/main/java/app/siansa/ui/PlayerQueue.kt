package app.siansa.ui

import app.siansa.data.OutsideMedia
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.ui.platform.testTag
import app.siansa.data.cover
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.playback.PlayerState
import kotlin.math.max

/** The queue sheet's near-black, a little see-through. */
internal val QUEUE_SHEET = Color(0xF2121212)

/** What a queued song swiped away covers the red strip with: the sheet's colour, solid, as its surface is see-through. */
internal val QUEUE_ROW = Color(0xFF121212)

@Composable
internal fun QueueView(state: PlayerState, onDjBar: (DjBarSpot, Boolean) -> Unit) {
    val graph = LocalGraph.current
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = max(0, state.index - 1))
    if (state.queue.isEmpty()) {
        Text("The queue is empty", color = Color.White.copy(alpha = 0.7f))
        return
    }
    // The queue's songs are ticked apart from the page's behind now playing (issue #2083).
    val ticks = remember { SongTicks() }
    CompositionLocalProvider(LocalSongTicks provides ticks) { QueueList(state, listState, ticks, onDjBar) }
}

/** The queue with its heading, or, while songs are ticked, how many are and what to do with them. */
@Composable
private fun QueueList(state: PlayerState, listState: LazyListState, ticks: SongTicks, onDjBar: (DjBarSpot, Boolean) -> Unit) {
    val graph = LocalGraph.current
    val tickList = rememberTickList("queue", state.queue) { places, done -> graph.player.removeFromQueue(places, onRemoved = done) }
    val tickActions = rememberTickActions(ticks)
    TicksBack(ticks)
    tickActions.Sheets(inQueue = true)
    var saving by remember { mutableStateOf(false) }
    // A Flow mix is named here too, and saved under its name.
    val flowMix = graph.flow.live(state)
    if (saving) SaveAsPlaylistDialog(flowMix?.name ?: "Queue · ${java.time.LocalDate.now()}", state.queue) { saving = false }
    Column(Modifier.fillMaxSize()) {
        if (ticks.on) TickHeading(ticks.count, onStop = ticks::clear, onAll = if (ticks.moreToTick) ticks::tickAll else null)
        else Row(Modifier.fillMaxWidth().padding(start = Space.Page), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = Space.Page)) {
                Text(
                    "Up next · ${state.queue.size - state.index - 1} of ${state.queue.size}",
                    style = TextStyles.Detail.medium,
                    fontWeight = FontWeight.Bold,
                )
                if (flowMix != null) {
                    Text("From ${flowMix.name}", style = TextStyles.Small, color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("queueFrom"))
                }
            }
            // The whole queue as a playlist (beta #19); a filled circle, unlike a song's "Add to playlist".
            IconButton(onClick = { saving = true }, modifier = Modifier.testTag("saveQueueAsPlaylist")) {
                Icon(Icons.Rounded.AddCircle, "Save queue as playlist", tint = Color.White)
            }
        }
        // Shape your mix (issue #649): the glide bar of now playing, folded under its heading, with
        // the Surprises bar under it while a DJ radio plays. Its places as the glide bar's: a radio's shapes and Stop,
        // a list's own mix only Stop, or the shapes and Start when a DJ mix can start from this song.
        val radioSeed by graph.songRadio.seed.collectAsStateWithLifecycle()
        val albumDj by app.siansa.mix.AlbumDjMix.playing.collectAsStateWithLifecycle()
        val settings by graph.settings.state.collectAsStateWithLifecycle()
        val song = state.current
        val djRadio = radioSeed != null && graph.songRadio.mode == app.siansa.mix.ContinuousMode.DJ
        val listMix = song != null && song.id in albumDj
        val djBeats by graph.djReady.beats.collectAsStateWithLifecycle()
        val connection by graph.connection.state.collectAsStateWithLifecycle()
        val canStart = song != null && !OutsideMedia.isOutside(song.id) &&
            app.siansa.mix.DjReady.problem(settings, connection, djBeats) == null
        // Not for a Flow mix, which is shaped on the Flow page, unless a DJ mix runs in it.
        djBarPlaces(settings.djBarOrder, djRadio, listMix, canStart)?.takeIf { shapeYourMixShown(flowMix != null, djRadio, listMix) }?.let { places ->
            var open by rememberSaveable { mutableStateOf(false) }
            MixShapePanel(
                places = places,
                shape = settings.mixShape.takeIf { djRadio },
                surprise = settings.mixSurprise.takeIf { djRadio },
                open = open,
                onOpen = { open = it },
                onPlace = { onDjBar(it, places.starting) },
                onSurprise = { level ->
                    graph.settings.setMixShape(settings.mixShape, level.value)
                    graph.songRadio.reshape()
                },
            )
        }
        Spacer(Modifier.height(Space.Tight))
        ListScrollBox(listState, Modifier.weight(1f).fillMaxWidth(), top = 0.dp) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                itemsIndexed(state.queue, key = { i, s -> "$i-${s.id}" }) { index, song ->
                    // The song playing now: the playing bars over its cover, which pause and play (#345), and its title in
                    // the accent; no band behind it, as on album pages.
                    val playing = index == state.index
                    Box(Modifier.fillMaxWidth().testTag(if (playing) "queueNowPlaying" else "queueRow")) {
                        SongRow(
                            song = song,
                            tick = TickSpot(tickList, index),
                            onClick = { graph.player.skipTo(index) },
                            highlighted = playing,
                            swipeToQueue = false,
                            // Right to left, the way a song is swiped into the queue: a red strip takes it out; left to
                            // right: an amber one moves it to play next, unless it's playing or next already (issue #915).
                            swipeToRemove = { graph.player.removeFromQueue(index) },
                            swipeToPlayNext = if (index == state.index || index == state.index + 1) null else ({ graph.player.moveToPlayNext(index) }),
                            swipeRowColour = QUEUE_ROW,
                            subtitle = artistAndAlbum(song),
                            nowPlaying = playing,
                            autoAdded = index in state.auto,
                            extraMenu = { close ->
                                SongCardLine(Icons.Rounded.RemoveCircleOutline, "Remove from queue", "queueRemove", close) { graph.player.removeFromQueue(index) }
                                if (index != state.index && index != state.index + 1) {
                                    SongCardLine(Icons.AutoMirrored.Rounded.PlaylistPlay, "Play next", "queuePlayNext", close) { graph.player.moveToPlayNext(index) }
                                }
                                if (index > 0) {
                                    SongCardLine(Icons.Rounded.DeleteSweep, "Remove songs up to here", "queueRemoveUpTo", close) { graph.player.removeQueueUpTo(index) }
                                }
                            },
                        )
                    }
                }
            }
        }
        AnimatedVisibility(ticks.on, enter = Motion.expandIn(), exit = Motion.expandOut()) {
            TickButtons(tickActions.buttons(inQueue = true), Modifier.height(FLOATING_BAR_HEIGHT))
        }
    }
}

/**
 * Shape your mix (issue #649), in the queue: a heading that folds open on the glide bar of now
 * playing, tapped instead of slid to ([places]: start, stop or shape the mix), and, while a DJ radio plays ([surprise]
 * not null), the Surprises bar in the same design: how far the mix may stray. Folded, the heading says what's set.
 * [shape]: the mix's shape now (a DJ radio's), ringed on the bar.
 */
@Composable
internal fun MixShapePanel(
    places: DjBarPlaces,
    shape: app.siansa.mix.MixShape?,
    surprise: Int?,
    open: Boolean,
    onOpen: (Boolean) -> Unit,
    onPlace: (DjBarSpot) -> Unit,
    onSurprise: (SurpriseLevel) -> Unit,
) {
    val level = surprise?.let { SurpriseLevel.of(it) }
    Column(Modifier.fillMaxWidth().testTag("mixShape")) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = if (open) "Fold" else "Unfold") { onOpen(!open) }
                .padding(horizontal = Space.Page, vertical = Space.Medium)
                .testTag("mixShapeHeading"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Shape your mix", style = TextStyles.Detail.medium, fontWeight = FontWeight.Bold)
                Text(
                    mixShapeSummary(places, shape, level),
                    style = TextStyles.Small,
                    color = Color.White.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("mixShapeSummary"),
                )
            }
            val turn by animateFloatAsState(if (open) 180f else 0f, Motion.medium(), label = "mixShapeChevron")
            Icon(Icons.Rounded.KeyboardArrowDown, null, tint = Color.White, modifier = Modifier.rotate(turn))
        }
        AnimatedVisibility(open, enter = Motion.expandIn(), exit = Motion.expandOut()) {
            Column(Modifier.fillMaxWidth().padding(start = Space.Page, end = Space.Page, bottom = Space.Medium)) {
                val now = shape?.let { DjBarSpot.of(it) }
                DjBar(places.spots, chosen = now?.let { places.spots.indexOf(it) }?.takeIf { it >= 0 }, now = now,
                    starting = places.starting, open = 1f, onTap = onPlace)
                Text(
                    (now ?: places.spots.singleOrNull() ?: DjBarSpot.MIX).hint(places.starting),
                    style = TextStyles.Small,
                    color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.padding(top = Space.Small).testTag("mixShapeHint"),
                )
                if (level != null) {
                    Text("Surprises", style = TextStyles.Detail.medium, color = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.padding(top = Space.Page, bottom = Space.Small).testTag("mixSurpriseLabel"))
                    GlidePill(1f, Modifier.testTag("mixSurprise")) {
                        SurpriseLevel.entries.forEach { l ->
                            GlidePlace(l.icon, "Surprises: ${l.label}", chosen = l == level, now = false, tag = "surprise",
                                onTap = { if (l != level) onSurprise(l) }, modifier = Modifier.weight(1f))
                        }
                    }
                    Text("${level.label}: ${level.hint}", style = TextStyles.Small, color = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.padding(top = Space.Small).testTag("mixSurpriseHint"))
                }
            }
        }
    }
}

/** What Shape your mix says folded: the shape and surprises a DJ radio has, or what its bar does. */
internal fun mixShapeSummary(places: DjBarPlaces, shape: app.siansa.mix.MixShape?, level: SurpriseLevel?): String = when {
    shape != null -> shape.label + (level?.let { " · " + if (it == SurpriseLevel.NONE) "no surprises" else "${it.label.lowercase()} surprises" }.orEmpty())
    places.starting -> "Start a DJ mix from this song"
    else -> "A DJ mix of this list"
}

/** What a surprise setting means, in a word. */
internal fun surpriseLabel(surprise: Int): String = when {
    surprise < 15 -> "None"
    surprise < 40 -> "A few"
    surprise < 70 -> "Some"
    else -> "Lots"
}

/**
 * Whether the queue shows Shape your mix: not while a Flow mix plays ([flow]), which is shaped on the Flow page, unless
 * a DJ mix runs in it (a DJ radio, or a list's own mix).
 */
internal fun shapeYourMixShown(flow: Boolean, djRadio: Boolean, listMix: Boolean): Boolean = !flow || djRadio || listMix
