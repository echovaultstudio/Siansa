package app.siansa.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/*
 * The scroll bar of every page's list of music (issue #1780, following #1775): the same on every page.
 *
 * - It moves through the list by distance, not by item, so a list that is one long section scrolls smoothly from top
 *   to bottom (an item it hasn't measured yet counts as the average of those it has).
 * - A drag that starts within [EDGE_ZONE] of the page's right edge, anywhere from the top of the page (the cover, the
 *   title) to the bottom, and goes up or down is the scroll bar: the list follows the finger, the whole height of the
 *   page for the whole list, scaled so the page's bottom is the list's end and its top the start wherever the drag
 *   starts (issue #1782). A tap there still reaches what's under it (a ⋮), and a drag sideways is left alone.
 * - While you drag, the rows' ⋮ fade away ([LocalEdgeScroll]) and the bar shows; it also shows while the list is
 *   flicked, and fades out a moment after both stop ([WhileScrolling]). The bubble by your finger shows only on a list
 *   sorted by name or date ([labelAt] null otherwise).
 * - On a page with a header above its songs (the cover, the title, Play), the bar stays hidden while any of the header
 *   is on screen, so it never sits over Play; it shows once the songs scroll by ([railShown], issue #1790). The drag
 *   by the edge works there all the same.
 */

/**
 * Whether the bar by the edge shows: only while a finger drags by the edge ([dragging]); an ordinary swipe or fling
 * needs no bar (issue #1798). It fades a moment after the finger lets go.
 */
internal fun edgeRailShows(dragging: Boolean): Boolean = dragging

/** Whether the bar may show, with [first] the first item on screen and the first [headerItems] items the page's header. */
internal fun railShown(first: Int, headerItems: Int): Boolean = first >= headerItems

/** How far in from the right edge a drag becomes the scroll bar: about a thumb, covering the rows' ⋮. */
internal val EDGE_ZONE = 48.dp

/** What the scroll bar knows of a list or grid: where it is and how to move it. */
internal interface ScrollGeometry {
    val scrollable: ScrollableState
    val count: Int
    val first: Int
    val firstOffset: Int
    val viewport: Int
    /** The items on screen, each with the height it takes (a grid's row shared by its items). */
    fun visible(): List<Pair<Int, Int>>
    suspend fun scrollTo(index: Int, offset: Int)
}

private class ListGeometry(val state: LazyListState) : ScrollGeometry {
    override val scrollable: ScrollableState get() = state
    override val count get() = state.layoutInfo.totalItemsCount
    override val first get() = state.firstVisibleItemIndex
    override val firstOffset get() = state.firstVisibleItemScrollOffset
    override val viewport get() = state.layoutInfo.viewportSize.height
    override fun visible() = state.layoutInfo.visibleItemsInfo.map { it.index to it.size }
    override suspend fun scrollTo(index: Int, offset: Int) = state.scrollToItem(index, offset)
}

private class GridGeometry(val state: LazyGridState) : ScrollGeometry {
    override val scrollable: ScrollableState get() = state
    override val count get() = state.layoutInfo.totalItemsCount
    override val first get() = state.firstVisibleItemIndex
    override val firstOffset get() = state.firstVisibleItemScrollOffset
    override val viewport get() = state.layoutInfo.viewportSize.height
    override fun visible(): List<Pair<Int, Int>> {
        val items = state.layoutInfo.visibleItemsInfo
        val perRow = items.groupingBy { it.row }.eachCount()
        return items.map { it.index to it.size.height / (perRow[it.row] ?: 1).coerceAtLeast(1) }
    }
    override suspend fun scrollTo(index: Int, offset: Int) = state.scrollToItem(index, offset)
}

/**
 * Where a list is and where to take it, by distance: [seen] holds the height of each item measured so far; an item not
 * seen yet counts as their average.
 */
internal object ScrollEstimate {
    private fun average(seen: Map<Int, Int>): Float = if (seen.isEmpty()) 1f else seen.values.average().toFloat().coerceAtLeast(1f)

    private fun heightOf(i: Int, seen: Map<Int, Int>, average: Float): Float = seen[i]?.toFloat() ?: average

    /** How tall the whole list is, as far as it's known. */
    fun total(count: Int, seen: Map<Int, Int>): Float {
        val average = average(seen)
        var sum = 0f
        for (i in 0 until count) sum += heightOf(i, seen, average)
        return sum
    }

    /** How far down the list is, from 0 at the top to 1 at the end. */
    fun fraction(count: Int, seen: Map<Int, Int>, first: Int, firstOffset: Int, viewport: Int): Float {
        val average = average(seen)
        var above = 0f
        for (i in 0 until first.coerceAtMost(count)) above += heightOf(i, seen, average)
        val room = total(count, seen) - viewport
        return if (room <= 0f) 0f else ((above + firstOffset) / room).coerceIn(0f, 1f)
    }

    /** The item and the distance into it that put the list [fraction] of the way down. */
    fun target(count: Int, seen: Map<Int, Int>, viewport: Int, fraction: Float): Pair<Int, Int> {
        if (count <= 0) return 0 to 0
        val average = average(seen)
        val goal = fraction.coerceIn(0f, 1f) * (total(count, seen) - viewport).coerceAtLeast(0f)
        var at = 0f
        for (i in 0 until count) {
            val h = heightOf(i, seen, average)
            if (at + h > goal || i == count - 1) return i to (goal - at).coerceAtLeast(0f).roundToInt()
            at += h
        }
        return count - 1 to 0
    }
}

/** A page's list as the scroll bar sees it, and whether it's being dragged by the edge now. */
@Stable
class EdgeScroll internal constructor(internal val geometry: ScrollGeometry) {
    /** While a finger drags the list by the edge: the rows' ⋮ fade away and the bar shows. */
    var scrubbing by mutableStateOf(false)
        internal set

    /** A song is held, and the finger may slide to tick others ([slideToTick]), also along the edge: the bar leaves it alone. */
    internal var rowHeld = false

    /** How much of the screen's top, and of the page's bottom, bars cover while songs are ticked, in pixels. */
    internal var coveredTop = 0f
    internal var coveredBottom = 0f

    /** The page's header, whose title comes back when the bar brings the list to its top ([HeaderTuck]). */
    internal var header: HeaderTuck? = null

    private val seen = HashMap<Int, Int>()

    /** Where the finger dragging the edge is, in the window (so the bar can put its thumb under it); -1 when none. */
    internal var fingerY by mutableFloatStateOf(-1f)

    /** The page's box, which the edge's touches are measured in. */
    internal var box: LayoutCoordinates? = null

    private fun measure() {
        for ((i, h) in geometry.visible()) if (h > 0) seen[i] = h
    }

    /** How far down the list is now (0 to 1). */
    fun fraction(): Float {
        measure()
        return ScrollEstimate.fraction(geometry.count, seen, geometry.first, geometry.firstOffset, geometry.viewport)
    }

    internal suspend fun scrollToFraction(f: Float) {
        if (f <= 0f) header?.show()
        measure()
        val (index, offset) = ScrollEstimate.target(geometry.count, seen, geometry.viewport, f)
        geometry.scrollTo(index, offset)
    }
}

/** The page's edge scroll, for its rows: a ⋮ fades away while it's dragged. Null outside such a page. */
val LocalEdgeScroll = staticCompositionLocalOf<EdgeScroll?> { null }

/** Whether a gesture that has moved [dx], [dy] from where it started is the scroll bar's: up or down past [slop]. */
internal fun edgeDragStarts(dx: Float, dy: Float, slop: Float): Boolean = abs(dy) > slop && abs(dy) > abs(dx)

/**
 * How much of the room on its side the finger needs to cover to reach that end of the list: a little short of the
 * page's edge, so the end is reached without going over the bottom bar.
 */
internal const val EDGE_REACH = 0.9f

/**
 * Where the list goes (0 top, 1 end) when the finger, which went down at [start] on a page [height] tall while the
 * list was at [from], is now at [now]. The room on each side of the start is scaled to what's left of the list that
 * way (issue #1782): from wherever the drag starts, the bottom of the page is the end of the list and the top is its
 * start, and the list doesn't jump when the finger goes down.
 */
internal fun edgeDragFraction(from: Float, start: Float, now: Float, height: Float): Float {
    if (height <= 0f) return from
    val moved = now - start
    // [start] is where the drag became the scroll bar, so the list starts from where it was however close to an edge,
    // and that end is still reached by that edge: the less room, the faster the list moves.
    val f = if (moved >= 0f) {
        val room = ((height - start) * EDGE_REACH).coerceAtLeast(1f)
        from + (1f - from) * (moved / room)
    } else {
        val room = (start * EDGE_REACH).coerceAtLeast(1f)
        from - from * (-moved / room)
    }
    return f.coerceIn(0f, 1f)
}

/**
 * The page's drags at its right edge, seen before the rows (the initial pass): one going up or down becomes the scroll
 * bar, and is kept from the list and the rows; a tap or a sideways drag goes on to them as usual.
 */
private fun Modifier.edgeScroll(edge: EdgeScroll, scope: CoroutineScope, buzz: Buzz): Modifier = pointerInput(edge) {
    val zone = EDGE_ZONE.toPx()
    val slop = viewConfiguration.touchSlop
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        edge.rowHeld = false
        if (down.position.x < size.width - zone || !scrollsAtAll(edge.geometry.scrollable.canScrollBackward, edge.geometry.scrollable.canScrollForward)) {
            return@awaitEachGesture
        }
        var from = 0f
        // Where the finger was when the drag became the scroll bar: the room on each side is measured from there.
        var start = down.position.y
        try {
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                if (edge.rowHeld && !edge.scrubbing) break
                if (!change.pressed) {
                    if (edge.scrubbing) change.consume()
                    break
                }
                val dx = change.position.x - down.position.x
                val dy = change.position.y - down.position.y
                if (!edge.scrubbing) {
                    if (edgeDragStarts(dx, dy, slop)) {
                        from = edge.fraction()
                        start = change.position.y
                        edge.scrubbing = true
                        buzz.tick()
                    } else if (abs(dx) > slop) {
                        break
                    } else {
                        continue
                    }
                }
                change.consume()
                edge.fingerY = edge.box?.takeIf { it.isAttached }?.localToWindow(Offset(0f, change.position.y))?.y ?: -1f
                val f = edgeDragFraction(from, start = start, now = change.position.y, height = size.height.toFloat())
                scope.launch { edge.scrollToFraction(f) }
            }
        } finally {
            edge.scrubbing = false
            edge.fingerY = -1f
        }
    }
}

/** A page with a list of music, its scroll bar on the right ([EdgeScroll]). [top] as for the bar: null under a see-through top bar. */
@Composable
fun ListScrollBox(
    state: LazyListState,
    modifier: Modifier = Modifier,
    top: Dp? = null,
    labelAt: (Int) -> String? = { null },
    headerItems: Int = 0,
    content: @Composable BoxScope.() -> Unit,
) {
    val edge = remember(state) { EdgeScroll(ListGeometry(state)) }
    EdgeScrollBox(edge, modifier, top, labelAt, headerItems, content)
}

/** [ListScrollBox] for a grid. */
@Composable
fun GridScrollBox(
    state: LazyGridState,
    modifier: Modifier = Modifier,
    top: Dp? = null,
    labelAt: (Int) -> String? = { null },
    headerItems: Int = 0,
    content: @Composable BoxScope.() -> Unit,
) {
    val edge = remember(state) { EdgeScroll(GridGeometry(state)) }
    EdgeScrollBox(edge, modifier, top, labelAt, headerItems, content)
}

/** The scroll bar's view of [state], for a bar of a page's own ([FastScrollBar] in Your Library). */
internal fun edgeScrollOf(state: LazyListState): EdgeScroll = EdgeScroll(ListGeometry(state))

/** [edgeScrollOf] for a grid. */
internal fun edgeScrollOf(state: LazyGridState): EdgeScroll = EdgeScroll(GridGeometry(state))

@Composable
private fun EdgeScrollBox(edge: EdgeScroll, modifier: Modifier, top: Dp?, labelAt: (Int) -> String?, headerItems: Int, content: @Composable BoxScope.() -> Unit) {
    val scope = rememberCoroutineScope()
    val buzz = rememberBuzz()
    val density = LocalDensity.current
    val coveredTop = WindowInsets.statusBars.getTop(density) + with(density) { GlassBar.HEIGHT.toPx() }
    val coveredBottom = with(density) { bottomBarPadding(0.dp).toPx() }
    val header = LocalHeaderTuck.current
    SideEffect {
        edge.header = header
        edge.coveredTop = coveredTop
        edge.coveredBottom = coveredBottom
    }
    CompositionLocalProvider(LocalEdgeScroll provides edge) {
        Box(modifier.onGloballyPositioned { edge.box = it }.edgeScroll(edge, scope, buzz)) {
            content()
            ScrollRail(edge, top, labelAt, headerItems)
        }
    }
}

/** The room a page's see-through top bar takes under the status bar, which the bar stays below. */
private val GLASS_BAR_ROOM = 56.dp  // spacing: exact (the top bar's height)

/** The bar itself: a faint track and the thumb where the list is, shown while the list moves or is dragged. */
@Composable
private fun BoxScope.ScrollRail(edge: EdgeScroll, top: Dp?, labelAt: (Int) -> String?, headerItems: Int) {
    val scrolls by remember(edge) { derivedStateOf { scrollsAtAll(edge.geometry.scrollable.canScrollBackward, edge.geometry.scrollable.canScrollForward) } }
    if (!scrolls) return
    val pastHeader by remember(edge, headerItems) { derivedStateOf { railShown(edge.geometry.first, headerItems) } }
    WhileScrolling(
        scrolling = edgeRailShows(dragging = edge.scrubbing),
        // Out of sight at once while the header is on screen, not after the usual pause (issue #1790).
        allowed = pastHeader,
        modifier = Modifier.align(Alignment.TopEnd)
            .then(if (top == null) Modifier.statusBarsPadding().padding(top = GLASS_BAR_ROOM) else Modifier.padding(top = top))
            .padding(bottom = bottomBarPadding(Space.Small)),
    ) { _ ->
        val fraction by remember(edge) { derivedStateOf { edge.fraction() } }
        val bubble = if (edge.scrubbing) labelAt(edge.geometry.first) else null
        Rail(fraction, held = edge.scrubbing, bubble = bubble, heldAt = { rail ->
            val y = edge.fingerY
            if (!edge.scrubbing || y < 0f || rail == null || !rail.isAttached) null else rail.windowToLocal(Offset(0f, y)).y
        })
    }
}

/**
 * The track, the thumb at [fraction] (the accent while [held]) and, when given, the [bubble] level with it. Also drawn
 * by [FastScrollBar] (Your Library, Home's shelves), with its own touches on [modifier].
 *
 * While a finger holds the bar, [heldAt] gives its height in the bar (from the bar's own coordinates, or null): the
 * thumb's middle, and the bubble with it, sit right under the finger, as the A to Z bar's bubble does. When the finger
 * lets go, the thumb glides back to where the list is ([Motion.drag]); with Android's animations off it jumps there.
 */
@Composable
internal fun Rail(
    fraction: Float,
    held: Boolean,
    bubble: String?,
    modifier: Modifier = Modifier,
    name: String = "Scroll bar",
    tag: String = "scrollHandle",
    thumbTag: String = "scrollThumb",
    onHeight: (Int) -> Unit = {},
    heldAt: (LayoutCoordinates?) -> Float? = { null },
) {
    var height by remember { mutableIntStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val thumbPx = with(density) { THUMB_LENGTH.roundToPx() }
    val gapPx = with(density) { Space.Small.roundToPx() }
    // The bar's own place: known from its first layout, so the thumb is under the finger from the start of a drag.
    // Layout hands back the same coordinates each time, so this changes once, not on every frame.
    var place by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val finger = heldAt(place)
    val target = if (finger != null) railThumbTop(finger, height, thumbPx) else (fraction * (height - thumbPx)).roundToInt().coerceAtLeast(0)
    val holding = finger != null
    val top = remember { Animatable(target.toFloat()) }
    // Set while a finger holds the bar, and until the thumb has glided back to the list after it lets go.
    var settling by remember { mutableStateOf(false) }
    // With Android's animations off it jumps back instead, as the design set's other movements do.
    val moves = motionOn()
    LaunchedEffect(target, holding) {
        when {
            holding -> { settling = moves; top.snapTo(target.toFloat()) }
            settling -> { top.animateTo(target.toFloat(), Motion.drag()); settling = false }
            else -> top.snapTo(target.toFloat())
        }
    }
    Box(
        modifier
            .fillMaxHeight()
            .width(AlphabetBarWidth)
            .onGloballyPositioned { place = it }
            .onSizeChanged { height = it.height; onHeight(it.height) }
            .semantics { contentDescription = name }
            .testTag(tag),
    ) {
        Box(
            Modifier
                .align(Alignment.Center)
                .fillMaxHeight()
                .width(2.dp)  // spacing: exact (hairline track)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.15f), Corner.Round),
        )
        val thumbY = if (holding || !settling) target else top.value.roundToInt()
        Box(
            Modifier
                .layout { measurable, constraints ->
                    val p = measurable.measure(Constraints.fixed(with(density) { THUMB_THICKNESS.roundToPx() }, thumbPx))
                    layout(constraints.maxWidth, constraints.maxHeight) { p.place((constraints.maxWidth - p.width) / 2, thumbY) }
                }
                .clip(Corner.Round)
                .background(if (held) Accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f))
                .testTag(thumbTag),
        )
        bubble?.let { text ->
            // A bubble pointing at the bar, level with the thumb, placed outside the bar without taking room.
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .layout { measurable, _ ->
                        val p = measurable.measure(Constraints())
                        layout(0, 0) {
                            p.place(-(p.width + gapPx), (thumbY + thumbPx / 2 - p.height / 2).coerceIn(0, (height - p.height).coerceAtLeast(0)))
                        }
                    }
                    .background(Accent, RoundedCornerShape(topStartPercent = 50, topEndPercent = 50, bottomEndPercent = 8, bottomStartPercent = 50))  // shape: exact
                    .padding(horizontal = Space.Page, vertical = Space.Medium),
            ) {
                Text(text, color = OnAccent, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)  // text: exact
            }
        }
    }
}

internal val THUMB_LENGTH = 44.dp

/** Where the thumb's top goes for a finger at [fingerY] in a bar [height] tall: its middle under the finger, inside the bar. */
internal fun railThumbTop(fingerY: Float, height: Int, thumb: Int): Int =
    (fingerY - thumb / 2f).roundToInt().coerceIn(0, (height - thumb).coerceAtLeast(0))

/**
 * How far down the list (0 to 1) a finger at [fingerY] takes it, on a bar [height] tall whose thumb is [thumb] long: the
 * same place [railThumbTop] puts the thumb, so the thumb under the finger shows where the list is.
 */
internal fun railFractionAt(fingerY: Float, height: Int, thumb: Int): Float {
    val room = height - thumb
    return if (room <= 0) 0f else ((fingerY - thumb / 2f) / room).coerceIn(0f, 1f)
}
private val THUMB_THICKNESS = 6.dp
