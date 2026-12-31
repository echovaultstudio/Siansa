package app.siansa.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
 * The Portal's top: the name of the part shown is the page's title, with a mark for each part under it, the longest one
 * where you are. As a part scrolls the name tucks away ([header]) and the marks stay, up under the status bar. As the [pager] is swiped each name goes with its
 * page, so only the one you're on is there once the page rests, and the marks change with the finger. The title can be
 * swiped as the page can. To TalkBack the marks say which page of how many it is, and go to another ([onPanel]).
 */
@Composable
internal fun PortalTop(pager: PagerState, header: HeaderTuck = rememberHeaderTuck(), onPanel: (PortalPanel) -> Unit) {
    val flick = with(LocalDensity.current) { TITLE_FLICK.toPx() }
    Column(
        Modifier.risesTo(header, stays = Space.Small + MARK).fillMaxWidth()
            .draggable(
                rememberDraggableState { pager.dispatchRawDelta(-it) }, Orientation.Horizontal,
                onDragStopped = { speed -> pager.animateScrollToPage(pageToLandOn(pager.position, if (abs(speed) < flick) 0f else -speed, pager.pageCount), animationSpec = Motion.drag()) },
            )
            .statusBarsPadding().padding(top = Space.Page).testTag("portalTop"),
        verticalArrangement = Arrangement.spacedBy(Space.Tight),
    ) {
        PageTitles(pager, Modifier.graphicsLayer { alpha = HeaderEdge.title(header.tucked) })
        val shown = PortalPanel.entries[pager.currentPage]
        Box(
            Modifier.fillMaxWidth().testTag("portalMarks").semantics {
                contentDescription = "Page ${shown.ordinal + 1} of ${PortalPanel.entries.size}"
                customActions = (PortalPanel.entries - shown).map { CustomAccessibilityAction("Go to ${it.label}") { onPanel(it); true } }
            },
        ) {
            if (darkPage()) {
                PageMarks(pager)
            } else {
                // Over the Time Machine, dark in a light theme too, they're in the dark theme's colours, right up to its edge.
                PageMarks(pager, Modifier.drawWithContent { clipRect(right = darkFrom(pager.position, size.width)) { this@drawWithContent.drawContent() } })
                SiansaDarkTheme { PageMarks(pager, Modifier.drawWithContent { clipRect(left = darkFrom(pager.position, size.width)) { this@drawWithContent.drawContent() } }) }
            }
        }
    }
}

/** The page a swipe of the title lands on from [position]: the next one the way it was flicked ([flicked], above 0 for onwards), the nearest without a flick. */
internal fun pageToLandOn(position: Float, flicked: Float, count: Int): Int = when {
    flicked > 0f -> floor(position).toInt() + 1
    flicked < 0f -> ceil(position).toInt() - 1
    else -> position.roundToInt()
}.coerceIn(0, count - 1)

/** Where the Time Machine's page begins across a top [width] wide, with the pager at [position]. */
internal fun darkFrom(position: Float, width: Float): Float = ((PortalPanel.TIME.ordinal - position) * width).coerceIn(0f, width)

/** Each part's name at the edge of its own page, wherever the [pager] has that. */
@Composable
private fun PageTitles(pager: PagerState, modifier: Modifier = Modifier) {
    Layout(
        content = {
            PortalPanel.entries.forEach { panel ->
                // The Time Machine's page is always dark.
                if (panel == PortalPanel.TIME && !darkPage()) SiansaDarkTheme { PageTitle(panel) } else PageTitle(panel)
            }
        },
        modifier = modifier.fillMaxWidth().clipToBounds(),
    ) { measurables, constraints ->
        val edge = Space.Page.roundToPx()
        val names = measurables.map { it.measure(Constraints(maxWidth = (constraints.maxWidth - 2 * edge).coerceAtLeast(0))) }
        layout(constraints.maxWidth, names.maxOf { it.height }) {
            names.forEachIndexed { i, name -> name.placeRelative((edge + (i - pager.position) * constraints.maxWidth).roundToInt(), 0) }
        }
    }
}

@Composable
private fun PageTitle(panel: PortalPanel) {
    Text(
        panel.label, style = TextStyles.Headline, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.semantics { heading() }.testTag("portalTitle-${panel.id}"),
    )
}

/** A short mark for each page, side by side from the page's edge: the one you're on long and in the accent, changing over as the [pager] goes. */
@Composable
private fun PageMarks(pager: PagerState, modifier: Modifier = Modifier) {
    val on = Accent
    val off = MaterialTheme.colorScheme.onBackground.copy(alpha = MARK_AWAY)
    Canvas(modifier.fillMaxWidth().height(MARK)) {
        var left = Space.Page.toPx()
        repeat(pager.pageCount) { page ->
            val here = markHere(pager.position, page)
            val wide = lerp(MARK_SHORT.toPx(), MARK_LONG.toPx(), here)
            drawRoundRect(androidx.compose.ui.graphics.lerp(off, on, here), Offset(left, 0f), Size(wide, size.height), CornerRadius(size.height / 2))
            left += wide + MARK_APART.toPx()
        }
    }
}

/** How far the mark of [page] is the one shown with the pager at [position]: 1 on its page, 0 a page away or more. */
internal fun markHere(position: Float, page: Int): Float = (1f - abs(position - page)).coerceIn(0f, 1f)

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

private val MARK = 3.dp
private val MARK_SHORT = 8.dp
private val MARK_LONG = 28.dp
private val MARK_APART = 6.dp

/** How strong the marks of the other pages are: they can be told from the page at 3 to 1. */
private const val MARK_AWAY = 0.5f

/** How far in a second a flick of the title goes at least: slower, it's a drag. */
private val TITLE_FLICK = 400.dp
