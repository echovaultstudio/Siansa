package app.siansa.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.siansa.data.Song
import app.siansa.net.BeatsPortal
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Your sound map: a circle for each of your sides, the larger the more it's played, sides that sound alike close
 * together. The side tapped (the one played most, to begin with) shows its most played songs under the map ([songs],
 * by side) and plays its mix. [mixes] are the sides' mixes, in their order; null for one that isn't on this phone. A song
 * tapped goes to [onPlay] with the rest of its side's mix after it.
 */
@Composable
internal fun SoundMap(title: String, portal: BeatsPortal.Portal, pin: PartPin?, mixes: List<CrateRecord?>, songs: List<List<Song>>, own: Boolean = true, onPlay: (List<Song>) -> Unit) {
    if (portal.sides.isEmpty()) return
    var chosen by rememberSaveable { mutableIntStateOf(0) }
    val picked = chosen.coerceIn(portal.sides.indices)
    Column(Modifier.fillMaxWidth().testTag("portalMap")) {
        if (pin != null) PartTitle(title, pin) else SectionTitle(title)
        val shape = glassCardShape
        BeatsPictures(mixes.filterNotNull()) {
            val items = mixes.map { mix -> mix?.let { notedMixes(listOf(it)).first() }?.let(::homeItemOf) }
            Column(Modifier.fillMaxWidth().padding(horizontal = Space.Page).clip(shape).background(glassBoxFill).glassBoxEdge(shape)) {
                Circles(portal.sides, items, picked) { chosen = it }
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = MAP_RULE))
                Crossfade(picked, animationSpec = Motion.fast(), label = "portalMapSide") { side ->
                    SideSongs(portal.sides[side], items.getOrNull(side), songs.getOrNull(side).orEmpty(), own, onPlay)
                }
            }
        }
        Text("Bigger is played more. Close together sounds alike.", style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = Space.Page, end = Space.Page, top = Space.Small))
    }
}

/** The sides as circles, laid out by [mapPlaces] in the width there is. */
@Composable
private fun Circles(sides: List<BeatsPortal.Side>, items: List<HomeItem?>, picked: Int, onPick: (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = Space.Medium, vertical = Space.Page)) {
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        val name = TextStyles.Small.copy(fontWeight = FontWeight.SemiBold)
        val share = TextStyles.Small
        val width = constraints.maxWidth
        val blocks = remember(sides, width, density, name, share) {
            val most = sides.maxOf { it.share }
            sides.map { side ->
                val circle = circleSize(side.share, most, with(density) { width.toDp() })
                fun tall(text: String, style: TextStyle, lines: Int) = measurer.measure(text, style, maxLines = lines, overflow = TextOverflow.Ellipsis, constraints = Constraints(maxWidth = density.nameWidth(circle)))
                val said = tall(side.mix.name, name, 2)
                val part = tall(BeatsPortal.percent(side.share), share, 1)
                with(density) { Block(circle, maxOf(circle.toPx(), said.size.width.toFloat(), part.size.width.toFloat()), circle.toPx() + Space.Tight.toPx() + said.size.height + part.size.height) }
            }
        }
        val places = remember(sides, blocks, width) {
            with(density) { mapPlaces(sides.map { it.x to it.y }, blocks.map { it.width to it.height }, width.toFloat(), MAP_LEAST.toPx(), Space.Small.toPx()) }
        }
        Box(Modifier.fillMaxWidth().height(with(density) { places.height.toDp() }).selectableGroup()) {
            sides.forEachIndexed { i, side ->
                val (x, y) = places.corners[i]
                SideCircle(side, items.getOrNull(i), portalSideColour(i) ?: Accent, blocks[i].circle, i == picked,
                    Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }.width(with(density) { blocks[i].width.toDp() }).testTag("portalMapSide-$i")) { onPick(i) }
            }
        }
    }
}

/** One side on the map: how large its [circle] is, and how much room it takes with its name under it, in px. */
private class Block(val circle: Dp, val width: Float, val height: Float)

/** The widest a name may be under a circle of [circle]: wider than a small one, so it isn't cut off after a few letters. */
private fun Density.nameWidth(circle: Dp): Int = maxOf(circle, MAP_NAME * fontScale.coerceAtMost(MAP_NAME_GROWS)).roundToPx()

/** A circle's size for a side with [share] of the plays, the largest side having [most]: its area goes by its share, down to one that's still easy to tap. */
internal fun circleSize(share: Double, most: Double, width: Dp): Dp {
    val largest = MAP_LARGEST.coerceAtMost(width * MAP_LARGEST_PART)
    val part = if (most > 0.0) sqrt((share / most).coerceIn(0.0, 1.0)).toFloat() else 1f
    return (largest * part).coerceAtLeast(MAP_SMALLEST)
}

@Composable
private fun SideCircle(side: BeatsPortal.Side, item: HomeItem?, colour: Color, circle: Dp, picked: Boolean, modifier: Modifier, onPick: () -> Unit) {
    val strength by animateFloatAsState(if (picked) 1f else MAP_AWAY, Motion.fast(), label = "portalMapCircle")
    Column(
        modifier.selectable(selected = picked, interactionSource = null, indication = null, role = Role.Tab, onClick = onPick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(circle)
                // Lit up round its edge while it's the one shown under the map.
                .drawBehind { drawCircle(colour.copy(alpha = MAP_LIT * ((strength - MAP_AWAY) / (1f - MAP_AWAY))), size.minDimension / 2 + MAP_LIT_EDGE.toPx()) }
                .graphicsLayer { alpha = strength }
                .border(MAP_RING, colour, Corner.Round).padding(MAP_RING * 2),
        ) {
            if (item != null) {
                CardPicture(item.mosaic, item.coverArt, item.colors, item.title, Modifier.fillMaxSize(), Corner.Round, TINY_PICTURE, names = false, style = plainStyle(item.own),
                    songIds = item.songIds, artists = item.artists, own = item.own)
            } else {
                Box(Modifier.fillMaxSize().clip(Corner.Round).background(colour))
            }
        }
        Text(side.mix.name, style = TextStyles.Small.copy(fontWeight = FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(top = Space.Tight))
        Text(BeatsPortal.percent(side.share), style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/** What's under the map for the side picked: its name (tapped, it opens the mix) with Play, and the songs of it played most. */
@Composable
private fun SideSongs(side: BeatsPortal.Side, item: HomeItem?, songs: List<Song>, own: Boolean, onPlay: (List<Song>) -> Unit) {
    val playback = rememberRowPlayback(listOfNotNull(item))
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.Page, vertical = Space.Medium).testTag("portalMapSongs"), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.Medium), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).then(if (item != null) Modifier.clickable(onClickLabel = "Open ${item.title}", onClick = item.open) else Modifier)) {
                Text(side.mix.name, style = TextStyles.Heading, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(if (songs.isEmpty()) side.mix.genres.take(2).joinToString(", ") else if (own) "The songs you play most in it" else "The songs they play most in it",
                    style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (item != null) GlassPlay(playback.playing(item), if (playback.playing(item)) "Pause ${item.title}" else "Play ${item.title}", Modifier.testTag("portalMapPlay"), MAP_PLAY) { playback.press(item) }
        }
        songs.forEach { song ->
            GlassRow(
                song.title, song.artist, Modifier.testTag("portalMapSong"), onClick = { onPlay(songThenMix(song, item?.songs.orEmpty())) },
                lead = { LocalCoverDraw.current(song.coverArt, TINY_PICTURE, Modifier.size(MAP_SONG_COVER), glassPieceShape, null) },
            )
        }
    }
}

/** [song], then the rest of the [mix] it's shown with, so the music goes on in the same kind. */
internal fun songThenMix(song: Song, mix: List<Song>): List<Song> = listOf(song) + mix.filter { it.id != song.id }

/** Where blocks are placed on the map: the map's [height], and each block's top left corner. */
internal class MapPlaces(val height: Float, val corners: List<Pair<Float, Float>>)

/**
 * A place for each block on a map [width] wide: as near as can be to where it belongs ([wanted], 0 to 1 each way and up
 * the page), [sizes] (width and height) with [gap] between them, none over another and none past an edge. The map is
 * [least] high, and as much higher as it takes for all of them to have room.
 */
internal fun mapPlaces(wanted: List<Pair<Float, Float>>, sizes: List<Pair<Float, Float>>, width: Float, least: Float, gap: Float): MapPlaces {
    val stacked = sizes.sumOf { (it.second + gap).toDouble() }.toFloat()
    var height = maxOf(least, sizes.maxOf { it.second })
    while (true) {
        spread(wanted, sizes, width, height, gap)?.let { corners ->
            // Only as high as what's on it.
            val top = corners.minOf { it.second }
            return MapPlaces(corners.indices.maxOf { corners[it].second + sizes[it].second } - top, corners.map { it.first to it.second - top })
        }
        if (height >= stacked) break
        height += least / MAP_GROWS
    }
    // Under one another always fits.
    var down = 0f
    val order = wanted.indices.sortedByDescending { wanted[it].second }
    val tops = FloatArray(wanted.size)
    for (i in order) { tops[i] = down; down += sizes[i].second + gap }
    return MapPlaces(down - gap, wanted.indices.map { i -> spanned(wanted.map { it.first }, i) * (width - sizes[i].first).coerceAtLeast(0f) to tops[i] })
}

/** The blocks where they belong, then pushed apart where they lie over each other until none does; null when there's no room for that in [height]. */
private fun spread(wanted: List<Pair<Float, Float>>, sizes: List<Pair<Float, Float>>, width: Float, height: Float, gap: Float): List<Pair<Float, Float>>? {
    val across = FloatArray(sizes.size) { i -> spanned(wanted.map { it.first }, i) * (width - sizes[i].first).coerceAtLeast(0f) }
    val down = FloatArray(sizes.size) { i -> (1f - spanned(wanted.map { it.second }, i)) * (height - sizes[i].second).coerceAtLeast(0f) }
    repeat(MAP_TRIES) {
        var over = false
        for (a in sizes.indices) for (b in a + 1 until sizes.size) {
            val dx = across[b] + sizes[b].first / 2 - across[a] - sizes[a].first / 2
            val dy = down[b] + sizes[b].second / 2 - down[a] - sizes[a].second / 2
            val inX = (sizes[a].first + sizes[b].first) / 2 + gap - abs(dx)
            val inY = (sizes[a].second + sizes[b].second) / 2 + gap - abs(dy)
            if (inX <= MAP_TOUCH || inY <= MAP_TOUCH) continue
            over = true
            // The shorter way out, half of it each.
            if (inX < inY) push(across, a, b, if (dx < 0f) -inX else inX) else push(down, a, b, if (dy < 0f) -inY else inY)
            for (i in intArrayOf(a, b)) {
                across[i] = across[i].coerceIn(0f, (width - sizes[i].first).coerceAtLeast(0f))
                down[i] = down[i].coerceIn(0f, (height - sizes[i].second).coerceAtLeast(0f))
            }
        }
        if (!over) return sizes.indices.map { across[it] to down[it] }
    }
    return null
}

private fun push(places: FloatArray, a: Int, b: Int, apart: Float) {
    places[a] -= apart / 2
    places[b] += apart / 2
}

/** Where the [i]th of [all] is between the lowest (0) and the highest (1) of them, so the map is used from edge to edge; the middle when they're all one. */
private fun spanned(all: List<Float>, i: Int): Float {
    val low = all.min()
    val span = all.max() - low
    return if (span < 1e-4f) 0.5f else (all[i] - low) / span
}

/** How many rounds the blocks are pushed apart before the map is made higher, and by what part of its least height. */
private const val MAP_TRIES = 300
private const val MAP_GROWS = 8

/** Blocks nearer to each other than this, in px, are only touching. */
private const val MAP_TOUCH = 0.5f

private const val MAP_RULE = 0.12f
private const val MAP_AWAY = 0.6f
private const val MAP_LIT = 0.35f
private const val MAP_LARGEST_PART = 0.4f
private const val MAP_NAME_GROWS = 1.5f
private val MAP_LEAST = 240.dp
private val MAP_LARGEST = 132.dp
private val MAP_SMALLEST = 56.dp
private val MAP_NAME = 96.dp
private val MAP_RING = 3.dp
private val MAP_LIT_EDGE = 5.dp
private val MAP_PLAY = 44.dp
private val MAP_SONG_COVER = 44.dp
