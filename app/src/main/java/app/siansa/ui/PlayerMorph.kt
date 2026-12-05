package app.siansa.ui

import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer

/*
 * The floating player's morph (the owner, 5 Dec), for music and for books and podcasts alike. The mini player grows
 * into the player and shrinks back into it:
 * - its bottom edge stays on the mini player's bottom edge, whatever the mini player's size, while its top rises to
 *   the top of the screen and its sides widen to the screen's; only at the very end does it reach the screen's bottom;
 * - the player is drawn scaled to the shape's width from its top, so nothing in it is cut or squashed;
 * - it starts as see-through as the mini player's glass and turns solid smoothly, and a veil in the mini player's
 *   colour clears from about a third of the way, so the mini player becomes the player;
 * - no cover flies on its own: everything grows as one;
 * - the page behind dims, and the tabs sink and fade away beneath.
 * Pulled down, it follows the finger the same way, back into the mini player.
 */

/** Smooth step of [x] between [from] and [to]: 0 before, 1 after, eased at both ends. */
internal fun smoothStep(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** The shape's growth at [progress]: quick at first, landing softly. */
internal fun morphEase(progress: Float): Float {
    val p = progress.coerceIn(0f, 1f)
    return 1f - (1f - p) * (1f - p) * (1f - p)
}

/**
 * The shape at [progress] (0 … 1), from the mini player ([from]) to the whole [screen]: its top and sides grow with
 * [morphEase], its bottom stays on the mini player's bottom until [MORPH_BOTTOM_FROM] of the way.
 */
internal fun morphRect(from: Rect, screen: Rect, progress: Float): Rect {
    val t = morphEase(progress)
    val b = smoothStep(MORPH_BOTTOM_FROM, 1f, progress)
    fun mix(a: Float, z: Float, k: Float) = a + (z - a) * k
    return Rect(mix(from.left, screen.left, t), mix(from.top, screen.top, t), mix(from.right, screen.right, t), mix(from.bottom, screen.bottom, b))
}

/** The shape's corners at [progress]: the mini player's at first, square once it fills the screen. */
internal fun morphCorner(fromCorner: Float, progress: Float): Float = fromCorner * (1f - morphEase(progress))

/**
 * The shape's opacity at [progress]: as see-through as the mini player's glass at first ([glassAlpha], its tint's
 * opacity), turning solid smoothly over most of the way.
 */
internal fun morphSurfaceAlpha(progress: Float, glassAlpha: Float): Float {
    val from = glassAlpha.coerceIn(0f, 1f)
    return from + (1f - from) * smoothStep(0f, MORPH_SOLID_AT, progress)
}

/** The veil in the mini player's colour over the player: whole at first, clearing from a third to most of the way. */
internal fun morphVeilAlpha(progress: Float): Float = 1f - smoothStep(MORPH_VEIL_FROM, MORPH_VEIL_TO, progress)

/** The page behind, dimmed as the player comes up over it. */
internal fun morphDimAlpha(progress: Float): Float = MORPH_DIM * smoothStep(0f, 0.6f, progress)

/** The tabs beneath: gone by half way. */
internal fun tabsAwayAlpha(progress: Float): Float = 1f - smoothStep(0f, 0.5f, progress)

/** How far the tabs sink at [progress], as a share of their own height. */
internal fun tabsSink(progress: Float): Float = 0.6f * smoothStep(0f, 0.6f, progress)

/**
 * Draws the player inside the shape grown from [from] (the mini player's place, its corners [fromCorner]) at
 * [progress]: scaled to the shape's width from its top, clipped to the shape, see-through as [glassAlpha] at first.
 */
internal fun Modifier.morphFrom(progress: () -> Float, from: () -> Rect, fromCorner: () -> Float, glassAlpha: () -> Float): Modifier = graphicsLayer {
    val p = progress()
    val card = morphRect(from(), Rect(0f, 0f, size.width, size.height), p)
    val s = (card.width / size.width.coerceAtLeast(1f)).coerceAtLeast(0.01f)
    transformOrigin = TransformOrigin(0f, 0f)
    scaleX = s
    scaleY = s
    translationX = card.left
    translationY = card.top
    val h = card.height / s
    val corner = morphCorner(fromCorner(), p) / s
    shape = GenericShape { box, _ -> addRoundRect(RoundRect(0f, 0f, box.width, h, corner, corner)) }
    clip = true
    alpha = morphSurfaceAlpha(p, glassAlpha())
}

/**
 * The frosted glass's light: a sheen from the top down and a bright rim, lit from above, over a bar or mini player
 * [glass] see-through (0 none, 1 clearest).
 */
internal fun DrawScope.drawGlassSheen(glass: Float, rimPx: Float) {
    if (glass <= 0f) return
    val g = glass.coerceIn(0f, 1f)
    val r = CornerRadius(size.height / 2f)
    drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = GLASS_SHEEN_TOP * g), Color.White.copy(alpha = GLASS_SHEEN_BOTTOM * g))), cornerRadius = r)
    val half = rimPx / 2f
    drawRoundRect(
        Brush.verticalGradient(listOf(Color.White.copy(alpha = GLASS_RIM_TOP * g), Color.White.copy(alpha = GLASS_RIM_BOTTOM * g))),
        topLeft = Offset(half, half),
        size = Size(size.width - rimPx, size.height - rimPx),
        cornerRadius = CornerRadius((size.height - rimPx) / 2f),
        style = Stroke(rimPx),
    )
}

/** From how far along the shape's bottom leaves the mini player's bottom for the screen's. */
internal const val MORPH_BOTTOM_FROM = 0.8f

/** By how far along the shape is solid. */
internal const val MORPH_SOLID_AT = 0.7f
internal const val MORPH_VEIL_FROM = 0.3f
internal const val MORPH_VEIL_TO = 0.8f
internal const val MORPH_DIM = 0.45f
internal const val GLASS_SHEEN_TOP = 0.18f
internal const val GLASS_SHEEN_BOTTOM = 0.03f
internal const val GLASS_RIM_TOP = 0.6f
internal const val GLASS_RIM_BOTTOM = 0.14f
