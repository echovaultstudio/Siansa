package app.siansa.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer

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
}

/**
 * A page's [cover] in the middle, with the gap to the title under it, making way as the page scrolls ([CoverScroll]).
 * [scrolledPx] is read only as it's drawn. The gap is part of the layer, so the cover's shadow isn't cut off as it fades.
 */
@Composable
internal fun ScrollingCover(scrolledPx: () -> Float, modifier: Modifier = Modifier, cover: @Composable BoxScope.() -> Unit) {
    Box(
        modifier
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
