package app.siansa.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import app.siansa.log.AppLog

/**
 * Where Home was left: the row at the top of the page (its key and its place in the list) and how far it was scrolled
 * past that row's top.
 */
data class HomeSpot(val key: String, val index: Int, val offset: Int)

/** What holding Home at its [HomeSpot] does on one frame. */
sealed interface SpotStep {
    /** Home is at the spot. */
    data object There : SpotStep

    /** Not yet: scroll to this row and this far past its top. */
    data class Go(val index: Int, val offset: Int) : SpotStep
}

/**
 * The next step towards [spot], from the row now at the top ([firstKey], scrolled [firstOffset] past its top) and the
 * rows in view by key ([inView], each with its place in the list).
 *
 * Home's rows fill in a moment after it comes back (its mixes, its lists). Until then a row is empty or isn't there,
 * and the list can't be scrolled as far into it as it was: Android's own restoring, a row's number and a distance,
 * then lands on another row (the owner, 29 Nov: "Swiping back doesn't always land on exact same spot"). So the spot
 * is asked for again on each frame until its row is at the top, as far in as it was: by its key when it's in view
 * (rows before it may have come or gone), else by its number.
 */
fun spotStep(spot: HomeSpot, firstKey: String?, firstOffset: Int, inView: Map<String, Int>): SpotStep = when {
    firstKey == spot.key && firstOffset == spot.offset -> SpotStep.There
    else -> SpotStep.Go(inView[spot.key] ?: spot.index, spot.offset)
}

/** Frames in a row at the spot before it's taken as held: the rows have stopped filling in. */
const val SPOT_STEADY_FRAMES = 30

/** The longest Home is held at its spot after coming back, in frames (about four seconds). */
const val SPOT_FRAMES_MOST = 240

/** Keeps the last [HomeSpot] across leaving Home and coming back. */
private class SpotHolder(var spot: HomeSpot?)

private val SpotSaver = Saver<SpotHolder, List<Any>>(
    save = { h -> h.spot?.let { listOf(it.key, it.index, it.offset) } ?: emptyList() },
    restore = { l -> SpotHolder(if (l.size == 3) HomeSpot(l[0] as String, l[1] as Int, l[2] as Int) else null) },
)

private fun LazyListState.spotNow(): HomeSpot? =
    layoutInfo.visibleItemsInfo.firstOrNull { it.index == firstVisibleItemIndex }?.let { HomeSpot(it.key.toString(), it.index, firstVisibleItemScrollOffset) }

/**
 * Home lands where it was left: remembers the row at the top while Home is open, and on coming back holds the page
 * there while its rows fill in ([spotStep]). A touch, or the Home tab's glide to the top, ends the hold at once.
 */
@Composable
fun KeepHomeSpot(list: LazyListState) {
    val holder = rememberSaveable(saver = SpotSaver) { SpotHolder(null) }
    LaunchedEffect(list) {
        val spot = holder.spot
        if (spot != null && (spot.index > 0 || spot.offset > 0)) {
            var steady = 0
            var frames = 0
            var moved = 0
            while (frames < SPOT_FRAMES_MOST && steady < SPOT_STEADY_FRAMES) {
                withFrameNanos { }
                frames++
                // Scrolled by hand or by the Home tab: it's theirs now.
                if (list.isScrollInProgress) break
                val inView = list.layoutInfo.visibleItemsInfo.associate { it.key.toString() to it.index }
                val first = list.spotNow()
                when (val step = spotStep(spot, first?.key, first?.offset ?: 0, inView)) {
                    SpotStep.There -> steady++
                    is SpotStep.Go -> { steady = 0; moved++; list.scrollToItem(step.index, step.offset) }
                }
            }
            if (moved > 1) AppLog.d("Home", "Back at ${spot.key}: held there for $frames frames while its rows filled in")
        }
        // From here on, where Home is: what it comes back to next time.
        // Read once the rows are laid out: before that the row at the top is still the old one.
        snapshotFlow { list.layoutInfo }.collect { list.spotNow()?.let { holder.spot = it } }
    }
}
