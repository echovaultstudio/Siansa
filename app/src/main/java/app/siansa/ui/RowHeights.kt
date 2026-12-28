package app.siansa.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.layout
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * How tall each of Home's rows was when last seen, by its key: for as long as the app runs.
 *
 * Home's rows load a moment after the page opens, and again when a list behind one is fetched anew; until then a row
 * is empty. An empty row at the top of the screen can't be scrolled into as far as it was, so the page slipped to the
 * next card (back from a mix landed a card further down, "still present, at least on some
 * cards"). A row now keeps the height it had while it has less to show ([keepRowHeight]), so the page is laid out
 * as it was left from the first frame, whatever loads when.
 */
object HomeRowHeights {
    private val heights = ConcurrentHashMap<String, Int>()
    fun of(key: String): Int? = heights[key]
    fun keep(key: String, height: Int) { heights[key] = height }

    /**
     * Starts over: after Arrange Home, where a row can be set to a smaller look, so it's that small at once and not
     * after the wait.
     */
    fun clear() { heights.clear(); cleared.intValue++ }

    /**
     * Starts over, and holds no row until every list has come back, a slow server's too: what Home shows was changed by a switch, so a
     * row left with less, or nothing, is that small at once instead of leaving its room empty for a while.
     */
    fun letGo(now: Long = System.currentTimeMillis()) { freeUntil = now + SWITCH_FREE_MS; clear() }

    /** Until when no row is held ([letGo]). */
    @Volatile internal var freeUntil = 0L
        private set

    /** Counts each [clear]: read by the rows, so they're laid out again without their old heights. */
    internal val cleared = mutableIntStateOf(0)
}

/** How long a row that has become shorter keeps its height: longer than a list takes to come back. */
const val ROW_HOLD_MS = 4_000L

/** How long no row is held after a switch changed what Home shows: longer than a server that isn't there is waited for. */
const val SWITCH_FREE_MS = 20_000L

/** A row's height on one layout: [height] to take, and since when it has been short of what it was ([shortSince]). */
data class RowHeight(val height: Int, val shortSince: Long?)

/**
 * The height of a row that would be [natural] tall and was [kept] tall when last seen. As tall or taller: its own
 * height. Shorter (it's loading, or its list is being fetched again): the height it had, for [holdMs] from when it
 * went short ([shortSince]); after that it has really become shorter, and takes its own.
 */
fun rowHeight(natural: Int, kept: Int?, shortSince: Long?, now: Long, holdMs: Long = ROW_HOLD_MS): RowHeight = when {
    kept == null || natural >= kept -> RowHeight(natural, null)
    now - (shortSince ?: now) < holdMs -> RowHeight(kept, shortSince ?: now)
    else -> RowHeight(natural, null)
}

/** Keeps this row of Home as tall as it was while it has less to show: see [HomeRowHeights] and [rowHeight]. */
fun Modifier.keepRowHeight(key: String, now: () -> Long = System::currentTimeMillis): Modifier = composed {
    val scope = rememberCoroutineScope()
    // Read by the layout, so it's done again when the wait is over.
    var waited by remember { mutableIntStateOf(0) }
    val short = remember(key) { arrayOfNulls<Long>(1) }
    layout { measurable, constraints ->
        @Suppress("UNUSED_EXPRESSION") waited
        HomeRowHeights.cleared.intValue
        val placed = measurable.measure(constraints)
        val was = short[0]
        val time = now()
        val row = rowHeight(placed.height, HomeRowHeights.of(key), was, time, if (time < HomeRowHeights.freeUntil) 0L else ROW_HOLD_MS)
        short[0] = row.shortSince
        if (row.shortSince == null) HomeRowHeights.keep(key, row.height)
        // Just gone short: look again when the wait is over, in case nothing else lays it out by then.
        else if (was == null) scope.launch { delay(ROW_HOLD_MS + 50); waited++ }
        val height = row.height.coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(placed.width, height) { placed.place(0, 0) }
    }
}
