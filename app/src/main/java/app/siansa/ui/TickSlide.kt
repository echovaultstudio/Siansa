package app.siansa.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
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
}

/** A row's place on the screen: [place] of its list, from [top] to [bottom]. */
internal data class TickRowAt(val place: Int, val top: Float, val bottom: Float)

/** The place of the row at [y], or of the nearest one: a finger between two rows or past the last one still counts. */
internal fun placeAt(rows: List<TickRowAt>, y: Float): Int? =
    rows.minByOrNull { if (y < it.top) it.top - y else if (y > it.bottom) y - it.bottom else 0f }?.place

/**
 * How fast the list moves for a finger at [y], of [most]: up (below 0) within [zone] of [top], down within [zone] of
 * [bottom], the faster the nearer the edge, and not at all in between.
 */
internal fun slideSpeed(y: Float, top: Float, bottom: Float, zone: Float, most: Float): Float = when {
    zone <= 0f || bottom - top < 2 * zone -> 0f
    y < top + zone -> -most * ((top + zone - y) / zone).coerceAtMost(1f)
    y > bottom - zone -> most * ((y - (bottom - zone)) / zone).coerceAtMost(1f)
    else -> 0f
}

/**
 * On a song's row, outside its own clicks: once [spot]'s hold has begun a slide ([SongTicks.startSlide]), the finger
 * ticks up to the row it's over until it lets go. The page's list is [LocalEdgeScroll]'s.
 */
@Composable
internal fun Modifier.slideToTick(spot: TickSpot?): Modifier {
    if (spot == null) return this
    val ticks = LocalSongTicks.current
    val row = remember { TickRow() }
    SideEffect { row.spot = spot }
    DisposableEffect(ticks) {
        ticks.rows += row
        onDispose { ticks.rows -= row }
    }
    val page by rememberUpdatedState(LocalEdgeScroll.current)
    // Kept while the finger is down: scrolled out of sight the row would go, and the slide with it.
    val keep by rememberUpdatedState(LocalPinnableContainer.current)
    val buzz = rememberBuzz()
    val density = LocalDensity.current
    // What covers the page: "N selected" at its top, the buttons and the mini player at its bottom.
    val covered = WindowInsets.statusBars.getTop(density) + with(density) { GlassBar.HEIGHT.toPx() }
    val above by rememberUpdatedState(covered)
    val below by rememberUpdatedState(with(density) { bottomBarPadding(0.dp).toPx() })
    return this.onPlaced { row.at = it }.pointerInput(ticks) {
        coroutineScope {
            val scope = this
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                ticks.endSlide()
                var moving: Job? = null
                var pinned: androidx.compose.ui.layout.PinnableContainer.PinnedHandle? = null
                val start = row.at?.takeIf { it.isAttached }?.localToWindow(down.position)?.y ?: return@awaitEachGesture
                var finger = start
                fun follow() {
                    val box = page?.box?.takeIf { it.isAttached }
                    val top = box?.positionInWindow()?.y ?: Float.NEGATIVE_INFINITY
                    val bottom = if (box == null) Float.POSITIVE_INFINITY else top + box.size.height
                    val place = placeAt(ticks.rowsOfSlide(top, bottom), finger) ?: return
                    if (ticks.slideTo(place)) buzz.tick()
                }
                fun speed(): Float {
                    val box = page?.box?.takeIf { it.isAttached } ?: return 0f
                    val top = box.positionInWindow().y
                    return slideSpeed(finger, maxOf(top, above), top + box.size.height - below, SLIDE_ZONE.toPx(), SLIDE_SPEED.toPx())
                }
                // Only while the finger is near an edge and the list can go on.
                fun moveAlong() {
                    if (moving?.isActive == true || speed() == 0f) return
                    moving = scope.launch {
                        var last = withFrameNanos { it }
                        while (ticks.sliding) {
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
                        val sliding = ticks.sliding
                        if (sliding) {
                            page?.rowHeld = true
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
                    page?.rowHeld = false
                    ticks.endSlide()
                }
            }
        }
    }
}
