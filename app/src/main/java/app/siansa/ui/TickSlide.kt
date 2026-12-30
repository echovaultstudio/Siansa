package app.siansa.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

/*
 * Holding a song and sliding on without letting go ticks the songs the finger comes past (issue #2083), as photos are
 * selected on Android. Compose has nothing ready for it, so it's made here: near the page's top or bottom the list moves
 * along by itself, and sliding back lets go of what was ticked on the way.
 */

/** How near the top or bottom of what's in sight the finger is when the list starts to move along. */
private val SLIDE_ZONE = 72.dp

/** How fast the list moves, in a second, with the finger right at the edge. */
private val SLIDE_SPEED = 900.dp

/** The longest time one step counts for: after a stutter the list goes on, without a jump. */
private const val SLIDE_STEP = 0.05f

/** Where a row is drawn, for finding the one under the finger. */
internal class TickRow {
    var spot: TickSpot? = null
    var at: LayoutCoordinates? = null

    /** A finger is down on it. */
    var touched = false
}

/** A row's place on the screen: [place] of its list, from [top] to [bottom]. */
internal data class TickRowAt(val place: Int, val top: Float, val bottom: Float)

/** The place of the row at [y], or of the nearest one: a finger between two rows or past the last one still counts. */
internal fun placeAt(rows: List<TickRowAt>, y: Float): Int? =
    rows.minByOrNull { if (y < it.top) it.top - y else if (y > it.bottom) y - it.bottom else 0f }?.place

/**
 * How fast the list moves for a finger at [y], of [most]: up (below 0) within [zone] of [top], down within [zone] of
 * [bottom], the faster the nearer the edge, and not at all in between. Where little is in sight the zones are smaller.
 */
internal fun slideSpeed(y: Float, top: Float, bottom: Float, zone: Float, most: Float): Float {
    val near = minOf(zone, (bottom - top) / 3)
    return when {
        near <= 0f -> 0f
        y < top + near -> -most * ((top + near - y) / near).coerceAtMost(1f)
        y > bottom - near -> most * ((y - (bottom - near)) / near).coerceAtMost(1f)
        else -> 0f
    }
}

/**
 * On a song's [row], outside its own clicks: once the hold of its [spot] has begun a slide ([SongTicks.startSlide]), the finger
 * ticks up to the row it's over until it lets go. The page's list is [LocalEdgeScroll]'s.
 */
@Composable
internal fun Modifier.slideToTick(spot: TickSpot?, row: TickRow): Modifier {
    if (spot == null) return this
    val ticks = LocalSongTicks.current
    SideEffect { row.spot = spot }
    DisposableEffect(ticks, row) {
        ticks.rows += row
        onDispose { ticks.rows -= row }
    }
    val page by rememberUpdatedState(LocalEdgeScroll.current)
    // Kept while the finger is down: scrolled out of sight the row would go, and the slide with it.
    val keep by rememberUpdatedState(LocalPinnableContainer.current)
    val buzz = rememberBuzz()
    return this.onPlaced { row.at = it }.pointerInput(ticks, row) {
        coroutineScope {
            val scope = this
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val start = row.at?.takeIf { it.isAttached }?.localToWindow(down.position)?.y ?: return@awaitEachGesture
                row.touched = true
                ticks.endSlide(row)
                var moving: Job? = null
                var pinned: androidx.compose.ui.layout.PinnableContainer.PinnedHandle? = null
                var finger = start
                // What's in sight of the page: not what's under "N selected", the buttons and the mini player.
                fun inSight(): ClosedFloatingPointRange<Float>? {
                    val edge = page ?: return null
                    val box = edge.box?.takeIf { it.isAttached } ?: return null
                    val top = box.positionInWindow().y
                    val from = maxOf(top, edge.coveredTop)
                    return from..maxOf(from, top + box.size.height - edge.coveredBottom)
                }
                fun follow() {
                    val seen = inSight() ?: Float.NEGATIVE_INFINITY..Float.POSITIVE_INFINITY
                    val place = placeAt(ticks.rowsOfSlide(seen.start, seen.endInclusive), finger.coerceIn(seen)) ?: return
                    if (ticks.slideTo(place)) buzz.tick()
                }
                // Held near an edge and slid away from it, the list stays: only going on towards the edge moves it, until
                // the finger has been away from both.
                var away = false
                fun speed(): Float {
                    val seen = inSight() ?: return 0f
                    val speed = slideSpeed(finger, seen.start, seen.endInclusive, SLIDE_ZONE.toPx(), SLIDE_SPEED.toPx())
                    if (speed == 0f) away = true
                    return if (away || (speed < 0f) == (finger < start)) speed else 0f
                }
                // Only while the finger is near an edge and the list can go on.
                fun moveAlong() {
                    if (moving?.isActive == true || speed() == 0f) return
                    moving = scope.launch {
                        var last = withFrameNanos { it }
                        while (ticks.slidesFrom(row)) {
                            val now = withFrameNanos { it }
                            val seconds = ((now - last) / 1_000_000_000f).coerceAtMost(SLIDE_STEP)
                            last = now
                            val by = speed() * seconds
                            if (by == 0f || page?.geometry?.scrollable?.scrollBy(by) == 0f) break
                            follow()
                        }
                    }
                }
                var slid = false
                try {
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        val sliding = ticks.slidesFrom(row)
                        if (sliding) {
                            if (pinned == null) pinned = keep?.pin()
                            // The list, a swipe and the player's sheet leave the finger alone.
                            change.consume()
                        }
                        if (!change.pressed) break
                        val at = row.at?.takeIf { it.isAttached }
                        if (!sliding || at == null) continue
                        finger = at.localToWindow(change.position).y
                        // A finger that only rests on the row isn't sliding, also near an edge.
                        if (!slid && abs(finger - start) <= viewConfiguration.touchSlop) continue
                        slid = true
                        follow()
                        moveAlong()
                    }
                } finally {
                    moving?.cancel()
                    pinned?.release()
                    row.touched = false
                    ticks.endSlide(row)
                }
            }
        }
    }
}
