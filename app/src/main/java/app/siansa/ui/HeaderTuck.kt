package app.siansa.ui

import androidx.compose.animation.core.animate
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** The sums of a page's title tucking away and of the fade under it ([HeaderTuck], [underHeader]). */
internal object HeaderEdge {
    /** What scrolls fades out over this much, down from the header's lower edge. */
    val FADE = 36.dp

    /** The fade comes in over the first of the scroll, so a page at its top is whole. */
    val FADE_IN = 24.dp

    /** The points the fade is drawn with. */
    private const val STEPS = 6

    /** How much of the fade is there with the page scrolled [px] of the [over] it comes in over, 0–1. */
    fun amount(px: Float, over: Float): Float = if (over <= 0f) 1f else smooth((px / over).coerceIn(0f, 1f))

    /** How much of what scrolls shows, from the header's edge to the fade's end, with [amount] of the fade there. */
    fun shades(amount: Float): List<Float> = List(STEPS + 1) { i -> 1f - amount * (1f - smooth(i / STEPS.toFloat())) }

    /** How much of the title shows with [tucked] of it away, 0–1: gone before it gets to the clock. */
    fun title(tucked: Float): Float = 1f - smooth((tucked * 1.5f).coerceIn(0f, 1f))

    /** Where a title let go half way ends up: away once it's past the middle. */
    fun settled(tuckedPx: Float, roomPx: Float): Float = if (tuckedPx > roomPx / 2f) roomPx else 0f
}

/**
 * How far the title at the top of a page has tucked away. It goes up with the finger before the page itself scrolls, so
 * the page gets its room, and comes back as soon as the page is moved down again. Let go half way, it settles. What stays
 * (Search's box, Your Library's chips) moves up with it. [tucks] false for a page whose title bar has its Save: it stays,
 * and the page only fades under it.
 */
@Stable
internal class HeaderTuck(private val scope: CoroutineScope, private val tucks: Boolean = true) {
    /** How much of the header can go, in pixels; its own layout says ([tucksAway]). */
    var roomPx by mutableFloatStateOf(0f)
        internal set

    /** How much of it has gone. Read it only as things are laid out or drawn: it changes with every move of the finger. */
    var px by mutableFloatStateOf(0f)
        private set

    val tucked: Float get() = if (roomPx <= 0f) 0f else (px / roomPx).coerceIn(0f, 1f)

    private var settling: Job? = null
    private var goingUp = false

    /** The finger moves the page by [dy], up below 0: how much of that the header takes. [more]: the page goes on further down. */
    fun drag(dy: Float, more: Boolean): Float {
        if (!tucks || dy == 0f) return 0f
        goingUp = dy < 0f
        if (goingUp && !more) return 0f
        settling?.cancel()
        val before = px
        px = (px - dy).coerceIn(0f, roomPx)
        return before - px
    }

    /**
     * The finger let go. A title already on its way goes on: a glide that ends after [show] doesn't take it away again.
     * [atEnd]: the page goes no further down. Moved up to there, the title goes all the way however little of it went:
     * coming back, it would push the page's last rows behind the bars again.
     */
    fun settle(atEnd: Boolean) {
        if (settling?.isActive == true) return
        goTo(if (atEnd && goingUp && px > 0f) roomPx else HeaderEdge.settled(px, roomPx))
    }

    fun show() = goTo(0f)

    private fun goTo(target: Float) {
        settling?.cancel()
        if (px == target) return
        settling = scope.launch { animate(px, target, animationSpec = Motion.drag()) { value, _ -> px = value.coerceIn(0f, roomPx) } }
    }
}

/** The header of the page this is on, for what scrolls under it ([underHeader]); null where a page has none that stays. */
internal val LocalHeaderTuck = compositionLocalOf<HeaderTuck?> { null }

@Composable
internal fun rememberHeaderTuck(tucks: Boolean = true): HeaderTuck {
    val scope = rememberCoroutineScope()
    return remember(tucks) { HeaderTuck(scope, tucks) }
}

/**
 * The part of a page's header that tucks away as [header] says: it rises and fades, and once gone it isn't there to tap.
 * With [givesRoom] what's below it moves up into its place; without, the page moves up by itself ([risesWith]).
 */
@Composable
internal fun Modifier.tucksAway(header: HeaderTuck, givesRoom: Boolean = false): Modifier =
    risesTo(header, Space.Small, givesRoom, goes = true).graphicsLayer { alpha = HeaderEdge.title(header.tucked) }

/** Moves a header up as [header] says, until [stays] of it is left under the status bar. [goes]: that isn't there any more either. */
@Composable
internal fun Modifier.risesTo(header: HeaderTuck, stays: Dp, givesRoom: Boolean = false, goes: Boolean = false): Modifier {
    val status = WindowInsets.statusBars
    return layout { measurable, constraints ->
        val bar = measurable.measure(constraints)
        header.roomPx = (bar.height - status.getTop(this) - stays.roundToPx()).coerceAtLeast(0).toFloat()
        val up = header.px.roundToInt()
        layout(bar.width, if (givesRoom) bar.height - up else bar.height) {
            if (!goes || header.tucked < 1f) bar.place(0, -up)
        }
    }
}

/**
 * Brings the page's title back when [what] it shows changes (a filter, a word looked up, a grid for a list): the new list may be too short to
 * scroll, and its top is where it begins.
 */
@Composable
internal fun TitleBackWith(vararg what: Any?) {
    val header = LocalHeaderTuck.current ?: return
    LaunchedEffect(header, *what) { header.show() }
}

/** The page under a header that tucks away: it moves up with it, and is as much taller. */
internal fun Modifier.risesWith(header: HeaderTuck): Modifier = layout { measurable, constraints ->
    val up = header.px.roundToInt()
    val page = measurable.measure(if (constraints.hasBoundedHeight) constraints.taller(up) else constraints)
    layout(page.width, (page.height - up).coerceAtLeast(0)) { page.place(0, -up) }
}

private fun Constraints.taller(by: Int) = copy(minHeight = if (minHeight == maxHeight) maxHeight + by else minHeight, maxHeight = maxHeight + by)

/** Begins under a header [top] high, and moves up with it as it tucks away. For a page that is drawn behind its header too. */
@Composable
internal fun Modifier.belowHeader(top: Dp): Modifier {
    val header = LocalHeaderTuck.current
    return layout { measurable, constraints ->
        val from = (top.roundToPx() - (header?.px?.roundToInt() ?: 0)).coerceAtLeast(0)
        val height = (constraints.maxHeight - from).coerceAtLeast(0)
        val page = measurable.measure(constraints.copy(minHeight = (constraints.minHeight - from).coerceIn(0, height), maxHeight = height))
        layout(page.width, page.height + from) { page.place(0, from) }
    }
}

/**
 * On what scrolls under a header that stays (just before its verticalScroll, or last on a lazy list's modifier): it
 * fades out before it reaches the header, where it stopped at a straight line, and tucks the header's title away as it
 * scrolls. Nothing on a page with no such header, as Home or an album's.
 */
@Composable
internal fun Modifier.underHeader(state: ScrollState): Modifier = underHeader(state) { state.value.toFloat() }

@Composable
internal fun Modifier.underHeader(state: LazyListState): Modifier =
    underHeader(state) { if (state.firstVisibleItemIndex > 0) Float.MAX_VALUE else state.firstVisibleItemScrollOffset.toFloat() }

@Composable
internal fun Modifier.underHeader(state: LazyGridState): Modifier =
    underHeader(state) { if (state.firstVisibleItemIndex > 0) Float.MAX_VALUE else state.firstVisibleItemScrollOffset.toFloat() }

@Composable
private fun Modifier.underHeader(state: ScrollableState, scrolledPx: () -> Float): Modifier {
    val header = LocalHeaderTuck.current ?: return this
    // Brought back to its top by a tap on the tab or the scroll bar, the page has its title again: only a finger moves the
    // header by itself.
    // The Portal's other parts, made while this one shows, have no say in it.
    val inView = LocalPageInView.current
    LaunchedEffect(header, state, inView) {
        if (!state.canScrollBackward && inView()) header.show()
        snapshotFlow { state.canScrollBackward }.drop(1).collect { if (!it && inView()) header.show() }
    }
    // What scrolled makes way for something that may not (nothing found, a search still running): the title comes back.
    DisposableEffect(header, state, inView) { onDispose { if (inView()) header.show() } }
    val moves = remember(header, state, inView) {
        object : NestedScrollConnection {
            // A part swiped away may still be gliding.
            override fun onPreScroll(available: Offset, source: NestedScrollSource) =
                if (inView()) Offset(0f, header.drag(available.y, more = state.canScrollForward)) else Offset.Zero

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (inView()) header.settle(atEnd = !state.canScrollForward)
                return Velocity.Zero
            }
        }
    }
    return nestedScroll(moves).fadesAtTop(scrolledPx)
}

/** Fades out towards its top edge once it has [scrolledPx] scrolled, over [HeaderEdge.FADE]. */
private fun Modifier.fadesAtTop(scrolledPx: () -> Float): Modifier = this
    // Its own layer only while the page is scrolled: at its top it draws as it always did.
    .graphicsLayer { compositingStrategy = if (scrolledPx() > 0f) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
    .drawWithContent {
        drawContent()
        val amount = HeaderEdge.amount(scrolledPx(), HeaderEdge.FADE_IN.toPx())
        if (amount > 0f) {
            val end = HeaderEdge.FADE.toPx()
            val fade = Brush.verticalGradient(HeaderEdge.shades(amount).map { Color.Black.copy(alpha = it) }, startY = 0f, endY = end)
            drawRect(fade, size = Size(size.width, end), blendMode = BlendMode.DstIn)
        }
    }

/** A page's own scroll under its title bar: it fades at the bar ([underHeader]) and ends behind the bars below ([endBehindBars]). */
@Composable
internal fun Modifier.pageScroll(state: ScrollState = rememberScrollState()): Modifier = underHeader(state).verticalScroll(state).endBehindBars()
