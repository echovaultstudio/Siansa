package app.siansa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** How far the pager is, in pages from the first: 0.5 is half way from the first to the second. */
internal val PagerState.position: Float get() = currentPage + currentPageOffsetFraction

/**
 * The Portal's top: the names of its parts are the page's title, side by side, the one shown with a line under it and
 * the ones beside it peeking in from the screen's edges. It stays where it is while a part scrolls under it, and all of it
 * goes with the finger as the [pager] is swiped: the names move over, one lights up as the other dims, and the line
 * stretches across. The names can be swiped themselves, or tapped ([onPanel]).
 *
 * The Time Machine is dark in a light theme too: the names over that page are drawn in the dark theme's colours, right up
 * to its edge while it's half way in.
 */
@Composable
internal fun PortalTop(pager: PagerState, onPanel: (PortalPanel) -> Unit) {
    val flick = with(LocalDensity.current) { NAME_FLICK.toPx() }
    Box(
        Modifier.fillMaxWidth()
            .draggable(
                rememberDraggableState { pager.dispatchRawDelta(-it) }, Orientation.Horizontal,
                onDragStopped = { speed -> pager.animateScrollToPage(pageToLandOn(pager.position, if (abs(speed) < flick) 0f else -speed, pager.pageCount), animationSpec = Motion.drag()) },
            )
            .statusBarsPadding().padding(top = Space.Small).testTag("portalTop"),
    ) {
        if (darkPage()) {
            PartNames(pager, Modifier, onPanel)
        } else {
            PartNames(pager, Modifier.drawWithContent { clipRect(right = darkFrom(pager.position, size.width)) { this@drawWithContent.drawContent() } }, onPanel)
            SiansaDarkTheme {
                // The same names once more, only to be seen: said and tapped once.
                PartNames(pager, Modifier.clearAndSetSemantics {}.drawWithContent { clipRect(left = darkFrom(pager.position, size.width)) { this@drawWithContent.drawContent() } }, onPanel = null)
            }
        }
    }
}

/** The page a swipe of the names lands on from [position]: the next one the way it was flicked ([flicked], above 0 for onwards), the nearest without a flick. */
internal fun pageToLandOn(position: Float, flicked: Float, count: Int): Int = when {
    flicked > 0f -> floor(position).toInt() + 1
    flicked < 0f -> ceil(position).toInt() - 1
    else -> position.roundToInt()
}.coerceIn(0, count - 1)

/** Where the Time Machine's page begins across a top [width] wide, with the pager at [position]. */
internal fun darkFrom(position: Float, width: Float): Float = ((PortalPanel.TIME.ordinal - position) * width).coerceIn(0f, width)

/** The names in a row with the line under them, laid out for where the [pager] is; only drawn without [onPanel]. */
@Composable
private fun PartNames(pager: PagerState, modifier: Modifier, onPanel: ((PortalPanel) -> Unit)?) {
    val ink = MaterialTheme.colorScheme.onBackground
    Layout(
        content = {
            PortalPanel.entries.forEach { panel ->
                Box(
                    Modifier.heightIn(min = IconSize.TapArea)
                        .then(
                            if (onPanel == null) Modifier
                            else Modifier.selectable(selected = pager.targetPage == panel.ordinal, interactionSource = null, indication = null, role = Role.Tab) { onPanel(panel) }
                                .testTag("portalPanel-${panel.id}"),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        panel.label, style = TextStyles.Headline, fontWeight = FontWeight.Black, color = ink, maxLines = 1, softWrap = false,
                        modifier = Modifier.graphicsLayer { alpha = nameStrength(pager.position, panel.ordinal) },
                    )
                }
            }
            Box(Modifier.background(Accent, Corner.Round).then(if (onPanel == null) Modifier else Modifier.testTag("portalLine")))
        },
        modifier = modifier.fillMaxWidth().clipToBounds().selectableGroup(),
    ) { measurables, constraints ->
        val names = measurables.dropLast(1).map { it.measure(Constraints()) }
        val edge = Space.Page.roundToPx()
        val places = NamePlaces.of(names.map { it.width }, gap = Space.Page.roundToPx())
        val at = pager.position
        val moved = places.shift(at, constraints.maxWidth - 2 * edge)
        val line = places.line(at)
        val thick = NAME_LINE.roundToPx()
        val drawn = measurables.last().measure(Constraints.fixed((line.endInclusive - line.start).roundToInt().coerceAtLeast(0), thick))
        val height = names.maxOf { it.height }
        layout(constraints.maxWidth, height) {
            names.forEachIndexed { i, name -> name.placeRelative((edge + places.lefts[i] - moved).roundToInt(), (height - name.height) / 2) }
            drawn.placeRelative((edge + line.start - moved).roundToInt(), height - thick)
        }
    }
}

/** How strongly the name of page [page] is drawn with the pager at [position]: in full on its own page, softer a page away. */
internal fun nameStrength(position: Float, page: Int): Float = lerp(1f, NAME_AWAY, abs(position - page).coerceIn(0f, 1f))

/** Where names in a row begin ([lefts]) and how wide each is, from the first name's left edge. */
internal class NamePlaces(val lefts: List<Float>, private val widths: List<Float>) {
    /** How far the row is moved over with the pager at [position]: the page's name in the middle of [room], so the names beside it can be seen and tapped, but never past either end of the row. */
    fun shift(position: Float, room: Int): Float {
        val most = (lefts.last() + widths.last() - room).coerceAtLeast(0f)
        return between(position) { i -> (lefts[i] + (widths[i] - room) / 2).coerceIn(0f, most) }
    }

    /**
     * The line under the names at [position]: a name's own width on its page, and between two its front edge ahead of the
     * back one, whichever way the pager goes, as a chosen pill's are ([Motion]).
     */
    fun line(position: Float): ClosedFloatingPointRange<Float> =
        between(position, { it * it }) { i -> lefts[i] }..between(position, { 1f - (1f - it) * (1f - it) }) { i -> lefts[i] + widths[i] }

    private fun between(position: Float, ease: (Float) -> Float = { it }, of: (Int) -> Float): Float {
        val at = position.coerceIn(0f, lefts.lastIndex.toFloat())
        val from = at.toInt()
        val to = (from + 1).coerceAtMost(lefts.lastIndex)
        return lerp(of(from), of(to), ease(at - from))
    }

    companion object {
        fun of(widths: List<Int>, gap: Int): NamePlaces =
            NamePlaces(widths.indices.map { i -> (widths.take(i).sum() + gap * i).toFloat() }, widths.map { it.toFloat() })
    }
}

/**
 * Keeps a swipe that moved a row on the page (tiles, the months) from turning the page once the row ends: it stops there. A
 * new swipe on a row that's at its end, or that has nothing to scroll, turns the page as one anywhere else does.
 */
internal class RowSwipes : NestedScrollConnection {
    private var moved = false

    /** A finger was put down: whatever moved before, this one hasn't moved a row yet. */
    fun started() { moved = false }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput && consumed.x != 0f) moved = true
        return if (moved) Offset(available.x, 0f) else Offset.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        if (moved) Velocity(available.x, 0f) else Velocity.Zero
}

/** Sideways rows in here keep their own swipes from a pager around it ([RowSwipes]). */
internal fun Modifier.keepsRowSwipes(rows: RowSwipes): Modifier =
    nestedScroll(rows).pointerInput(rows) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            rows.started()
        }
    }

/** How strongly a name is drawn when its page is a whole page away: still easy to read (large words at 3 to 1). */
private const val NAME_AWAY = 0.6f
private val NAME_LINE = 3.dp

/** How far in a second a flick of the names goes at least: slower, it's a drag. */
private val NAME_FLICK = 400.dp
