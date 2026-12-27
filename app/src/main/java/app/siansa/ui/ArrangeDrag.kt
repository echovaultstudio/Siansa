package app.siansa.ui

import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp

/** How close to the list's edge a held row starts scrolling it, and how fast it scrolls at most (px a second). */
internal val AUTO_SCROLL_EDGE = 56.dp
internal const val AUTO_SCROLL_MAX = 1080f

/** The longest frame the scrolling makes up for, so the list doesn't leap after a hitch. */
private const val AUTO_SCROLL_FRAME_NANOS = 50_000_000L

/** How far a list scrolling at [speed] (px a second) moves in a frame [nanos] long: the same speed at any refresh rate. */
internal fun autoScrollStep(speed: Float, nanos: Long): Float = speed * nanos.coerceIn(0L, AUTO_SCROLL_FRAME_NANOS) / 1_000_000_000f

/**
 * Where a held row's drag [offset] stays so the row ([itemOffset], [itemSize]) is all inside the list's box
 * ([viewStart] to [viewEnd]): never dragged out of sight.
 */
internal fun clampDrag(offset: Float, itemOffset: Int, itemSize: Int, viewStart: Int, viewEnd: Int): Float {
    val least = (viewStart - itemOffset).toFloat()
    val most = (viewEnd - itemSize - itemOffset).toFloat()
    return if (most < least) offset else offset.coerceIn(least, most)
}

/**
 * Whether a held row at [top] ([size] tall) has gone past the middle of the row beside it ([targetOffset],
 * [targetSize]) going [down] (its foot past it) or up (its top past it): when the two swap.
 */
internal fun passesMiddle(top: Float, size: Int, targetOffset: Int, targetSize: Int, down: Boolean): Boolean {
    val middle = targetOffset + targetSize / 2f
    return if (down) top + size > middle else top < middle
}

/** Where a held row is laid out once it has swapped with the row at [targetOffset] ([targetSize] tall). */
internal fun offsetAfterSwap(size: Int, targetOffset: Int, targetSize: Int, down: Boolean): Int =
    if (down) targetOffset + targetSize - size else targetOffset

/**
 * How fast to scroll the list (px a second) while a row is held between [top] and [bottom] (issue #701): nothing in the
 * middle; within [edge] of the viewport's end or start, faster the deeper the row is into that edge, up to [max].
 */
internal fun autoScrollSpeed(top: Float, bottom: Float, viewportStart: Float, viewportEnd: Float, edge: Float, max: Float = AUTO_SCROLL_MAX): Float {
    if (edge <= 0f) return 0f
    val intoEnd = bottom - (viewportEnd - edge)
    val intoStart = (viewportStart + edge) - top
    return when {
        intoEnd > 0f -> max * (intoEnd / edge).coerceIn(0f, 1f)
        intoStart > 0f -> -max * (intoStart / edge).coerceIn(0f, 1f)
        else -> 0f
    }
}
