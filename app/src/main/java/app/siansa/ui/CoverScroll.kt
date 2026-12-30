package app.siansa.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.clearAndSetSemantics

/**
 * How the cover at the top of a page (an album, a playlist, a mix, a radio, a book) makes way as the page scrolls: the
 * title under it pushes it up while it shrinks towards its own lower edge, so the gap between the two stays the same all
 * the way and the title never crosses the cover. It fades out before the title reaches the title bar.
 */
internal object CoverScroll {
    /** The gap between the cover and the title under it, at every scroll. */
    val GAP = Space.Page

    /** The cover's size once the page has scrolled its whole height, as a share of its full one. */
    private const val LEAST = 0.5f
    private const val FADE_FROM = 0.35f
    private const val FADE_BY = 0.95f

    /** How far along the cover is, 0–1, with the page [scrolledPx] up and the cover [coverPx] tall. */
    fun progress(scrolledPx: Float, coverPx: Float): Float = if (coverPx <= 0f) 0f else (scrolledPx / coverPx).coerceIn(0f, 1f)

    /** The cover's size at [progress], as a share of its full one. */
    fun scale(progress: Float): Float = 1f - (1f - LEAST) * progress.coerceIn(0f, 1f)

    /** How much of the cover shows at [progress]: all of it at first, none by the time it's under the title bar. */
    fun alpha(progress: Float): Float = 1f - smooth(((progress - FADE_FROM) / (FADE_BY - FADE_FROM)).coerceIn(0f, 1f))

    /** A page's buttons start to fade this far from the title bar, in their own heights. */
    private const val BUTTONS_FADE_FROM = 1f

    /** And are gone once this much of them, in their own heights, is under it. */
    private const val BUTTONS_GONE_UNDER = 0.5f

    /**
     * How much of a page's buttons shows, [heightPx] tall with their top at [topPx], under a title bar that ends at
     * [barPx]: all of it until they're near the bar, so they leave no empty place on the page, and none as they go under it.
     * [restPx] is their top with the page not scrolled: on a very low window that's near the bar already, and the fade starts there.
     */
    fun buttons(topPx: Float, heightPx: Float, barPx: Float, restPx: Float): Float {
        val gone = barPx - heightPx * BUTTONS_GONE_UNDER
        val from = minOf(barPx + heightPx * BUTTONS_FADE_FROM, restPx)
        return if (heightPx <= 0f || from <= gone) 1f else ((topPx - gone) / (from - gone)).coerceIn(0f, 1f)
    }
}

/**
 * A page's [cover] in the middle, with the gap to the title under it, making way as the page scrolls ([CoverScroll]).
 * [scrolledPx] is read only as it's drawn. The gap is part of the layer, so there's room for the shadow
 * under the cover as it fades.
 */
@Composable
internal fun ScrollingCover(scrolledPx: () -> Float, cover: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val coverPx = size.height - CoverScroll.GAP.toPx()
                val progress = CoverScroll.progress(scrolledPx(), coverPx)
                val scale = CoverScroll.scale(progress)
                // Towards the cover's lower edge: that edge rides up with the title.
                transformOrigin = TransformOrigin(0.5f, if (size.height > 0f) coverPx / size.height else 1f)
                scaleX = scale
                scaleY = scale
                alpha = CoverScroll.alpha(progress)
            }
            .padding(bottom = CoverScroll.GAP),
        contentAlignment = Alignment.Center,
        content = cover,
    )
}

/**
 * A page's row of buttons with Play (an artist's, an album's, a playlist's, a mix's, a book's), the same on every page: it
 * stays as it is until it's near the title bar, then fades out as it goes under it ([CoverScroll.buttons]). Gone, it takes
 * no taps: they'd play or open its sheet unseen. [barPx] is where the bar ends, from the top of the screen, and [scrolledPx]
 * how far the page has scrolled.
 */
@Composable
internal fun ScrollingButtons(
    barPx: () -> Float,
    scrolledPx: () -> Float,
    modifier: Modifier = Modifier,
    buttons: @Composable ColumnScope.() -> Unit,
) {
    val bar by rememberUpdatedState(barPx)
    val scrolled by rememberUpdatedState(scrolledPx)
    var heightPx by remember { mutableIntStateOf(0) }
    var topPx by remember { mutableFloatStateOf(Float.MAX_VALUE) }
    fun shown() = CoverScroll.buttons(topPx, heightPx.toFloat(), bar(), restPx = topPx + scrolled())
    val gone by remember { derivedStateOf { shown() <= 0f } }
    Column(
        Modifier
            .onGloballyPositioned { topPx = it.positionInRoot().y; heightPx = it.size.height }
            .graphicsLayer { alpha = shown() }
            .then(if (gone) Modifier.takesNoTaps() else Modifier)
            .then(modifier),
        content = buttons,
    )
}

/**
 * No press gets to what's inside, and TalkBack skips it: for controls faded out of sight. Only the finger coming down is
 * taken, not its moves, so a drag that starts here still scrolls the page.
 */
private fun Modifier.takesNoTaps(): Modifier = this
    .clearAndSetSemantics { }
    .pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { if (it.changedToDown()) it.consume() }
        }
    }
