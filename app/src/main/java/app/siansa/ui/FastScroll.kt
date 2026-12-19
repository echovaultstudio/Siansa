package app.siansa.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import app.siansa.data.ListSort
import app.siansa.data.Song
import app.siansa.data.SongDates
import app.siansa.data.isoMillis
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Where the quick-scroll handle goes, for long lists that aren't sorted by name (issue #374). Lists sorted
 * by name get the A to Z bar instead ([AlphabetBar]).
 */
object FastScroll {
    /** The position to jump to for a touch [fraction] (0 at the top, 1 at the bottom) of a list of [count]. */
    fun indexAt(fraction: Float, count: Int): Int =
        if (count <= 0) 0 else (fraction.coerceIn(0f, 1f) * (count - 1)).roundToInt()

    /**
     * Where the handle sits for a list of [count] showing [first] at the top and about [visible] on screen:
     * at the bottom once the last ones are in view.
     */
    fun fractionOf(first: Int, count: Int, visible: Int): Float {
        val room = count - visible.coerceAtLeast(1)
        return if (room <= 0) 0f else (first.toFloat() / room).coerceIn(0f, 1f)
    }

    /** The month a date falls in, e.g. "Mar 2025", or "This month"; [never] for no date. */
    fun monthLabel(millis: Long, never: String, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String {
        if (millis <= 0) return never
        val month = YearMonth.from(Instant.ofEpochMilli(millis).atZone(zone))
        if (month == YearMonth.from(Instant.ofEpochMilli(now).atZone(zone))) return "This month"
        return month.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + " " + month.year
    }

    fun playsLabel(plays: Long): String = when {
        plays <= 0 -> "Not played"
        plays == 1L -> "1 play"
        else -> "$plays plays"
    }

    /** Whether [names] are in A to Z order (ignoring case and accents), so a letter says where you are. */
    fun inLetterOrder(names: List<String>): Boolean {
        if (names.size < 2) return false
        val letters = names.map { AlphabetIndex.LETTERS.indexOf(AlphabetIndex.letterOf(it)) }
        return letters.zipWithNext().all { (a, b) -> a <= b } && letters.toSet().size >= 3
    }

    /**
     * The label for an item named by [names] at [index] of [count]: its letter when the list runs A to Z by one
     * of the names given (an album's artist, then its title), else its position.
     */
    fun nameLabel(index: Int, count: Int, letterBy: List<String>?): String =
        letterBy?.getOrNull(index)?.let { AlphabetIndex.letterOf(it).toString() } ?: positionLabel(index, count)

    /** "12 of 840": where you are in a list that has no better label. */
    fun positionLabel(index: Int, count: Int): String = "${index + 1} of $count"

    /**
     * What the handle says for a song in a list sorted by [sort] (beta testers #24): its letter, or the month it
     * was added or last played. Null for the list's own order, which the page labels itself.
     */
    fun songLabel(sort: ListSort, song: Song, dates: SongDates?, heardAt: Long?, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String? =
        when (sort) {
            ListSort.TITLE -> AlphabetIndex.letterOf(song.title).toString()
            ListSort.ARTIST -> AlphabetIndex.letterOf(song.artist).toString()
            ListSort.ADDED -> monthLabel(isoMillis(dates?.created) ?: 0L, "No date", now, zone)
            ListSort.PLAYED -> monthLabel(listOfNotNull(isoMillis(dates?.played), heardAt).maxOrNull() ?: 0L, "Not played", now, zone)
            ListSort.DEFAULT -> null
        }

    /**
     * Each item's position in a list that starts with [headers] rows and has a heading row before the items in
     * [headed] (an album's disc headings).
     */
    fun positions(count: Int, headers: Int = 1, headed: Set<Int> = emptySet()): IntArray {
        val out = IntArray(count.coerceAtLeast(0))
        var at = headers
        for (i in out.indices) {
            if (i in headed) at++
            out[i] = at++
        }
        return out
    }

    /** The item at list [position] (or the one whose heading it is) in [positions]; 0 above the first. */
    fun itemAt(positions: IntArray, position: Int): Int {
        if (positions.isEmpty()) return 0
        var lo = 0
        var hi = positions.size - 1
        if (position <= positions[0]) return 0
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (positions[mid] <= position) lo = mid else hi = mid - 1
        }
        return lo
    }
}

/** How long the handle stays after the list stops and it's let go, before it fades out (issue #1773). */
internal const val HANDLE_LINGER_MS = 1200L

/** Whether a floating handle is wanted now: while the list moves or a finger is on it; it lingers after (issue #1773). */
internal fun handleWanted(scrolling: Boolean, touching: Boolean): Boolean = scrolling || touching

/**
 * A floating handle that shows only while the list scrolls (issue #1773): it fades in when the list moves, stays while
 * a finger is on it, and fades out [HANDLE_LINGER_MS] after both stop. Hidden, it takes no touches, so the ⋮ and the
 * right edge of the rows under it work as usual. [content] tells it when a finger is on it. With [allowed] false it
 * fades out at once and stays hidden (a page's header on screen, issue #1790).
 */
@Composable
internal fun WhileScrolling(
    scrolling: Boolean,
    modifier: Modifier = Modifier,
    allowed: Boolean = true,
    content: @Composable (onTouching: (Boolean) -> Unit) -> Unit,
) {
    var touching by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(scrolling, touching) {
        if (handleWanted(scrolling, touching)) shown = true
        else {
            kotlinx.coroutines.delay(HANDLE_LINGER_MS)
            shown = false
        }
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = shown && allowed,
        enter = androidx.compose.animation.fadeIn(),
        exit = androidx.compose.animation.fadeOut(),
        modifier = modifier,
    ) { content { touching = it } }
}

/** Whether a list of [count] gets the quick-scroll handle. */
fun showFastScroll(count: Int): Boolean = count >= AlphabetIndex.MIN_ITEMS

/**
 * Whether a list gets the handle (issue #1775): whenever it's longer than the screen, so it can scroll one way or the
 * other.
 */
fun scrollsAtAll(canScrollBackward: Boolean, canScrollForward: Boolean): Boolean = canScrollBackward || canScrollForward

/**
 * A handle on the right of a long list: drag it, or touch anywhere along the bar, to move through the
 * whole list at once. While you hold it, the thumb sits under your finger and a label beside it says where you are
 * (a month, a play count). Takes the same room as the A to Z bar, so the list doesn't move when the sort changes.
 */
@Composable
fun FastScrollBar(
    fraction: Float,
    labelAt: (Float) -> String?,
    onScroll: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onTouching: (Boolean) -> Unit = {},
) {
    val haptics = LocalHapticFeedback.current
    val scroll by rememberUpdatedState(onScroll)
    val touched by rememberUpdatedState(onTouching)
    val label by rememberUpdatedState(labelAt)
    var touchY by remember { mutableFloatStateOf(-1f) }
    var shown by remember { mutableStateOf<String?>(null) }
    var height by remember { mutableIntStateOf(0) }
    val thumbPx = with(androidx.compose.ui.platform.LocalDensity.current) { THUMB_LENGTH.roundToPx() }
    val touching = touchY >= 0f

    fun touch(y: Float) {
        if (height <= 0) return
        touchY = y.coerceIn(0f, height.toFloat())
        // Where the thumb's middle is under the finger: the list goes to the place the thumb then shows.
        val f = railFractionAt(touchY, height, thumbPx)
        val now = label(f)
        if (now != shown) {
            shown = now
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        scroll(f)
    }

    Rail(
        fraction = if (touching) railFractionAt(touchY, height, thumbPx) else fraction,
        held = touching,
        heldAt = { touchY.takeIf { it >= 0f } },
        bubble = shown,
        name = "Scroll quickly",
        tag = "fastScroll",
        thumbTag = "fastScrollThumb",
        onHeight = { height = it },
        modifier = modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                touched(true)
                touch(down.position.y)
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    change.consume()
                    touch(change.position.y)
                }
                touchY = -1f
                shown = null
                touched(false)
            }
        },
    )
}

