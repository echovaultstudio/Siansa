package app.siansa.ui

import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/*
 * The floating player's morph (the owner, 5 Dec: idea B of three video mockups, "as stylish and smooth as possible").
 * The glass mini player itself grows into now playing, and shrinks back into it on the way down:
 * - the shape goes from the mini player's place and round ends to the whole screen with square corners;
 * - now playing is drawn scaled to the shape's width from its top, so nothing in it is cut or squashed;
 * - a veil in the mini player's colour lies over it at first and clears from about a third of the way, so the mini
 *   player's colour becomes now playing and its contents fade through rather than cross over each other;
 * - the cover grows inside the shape, from the mini player's cover to its place;
 * - the page behind dims, and the tabs sink and fade away beneath.
 * Pulled down, it follows the finger the same way, back into the mini player.
 */

/** Smooth step of [x] between [from] and [to]: 0 before, 1 after, eased at both ends. */
internal fun smoothStep(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** The shape's own opacity: it takes over from the mini player in the first steps, so there's no hard edge. */
internal fun morphSurfaceAlpha(progress: Float): Float = smoothStep(0f, MORPH_SURFACE_IN, progress)

/** The veil in the mini player's colour over now playing: whole at first, clearing from a third to most of the way. */
internal fun morphVeilAlpha(progress: Float): Float = 1f - smoothStep(MORPH_VEIL_FROM, MORPH_VEIL_TO, progress)

/** The page behind, dimmed as now playing comes up over it. */
internal fun morphDimAlpha(progress: Float): Float = MORPH_DIM * smoothStep(0f, 0.6f, progress)

/** The tabs beneath: gone by half way, sinking a little as they go. */
internal fun tabsAwayAlpha(progress: Float): Float = 1f - smoothStep(0f, 0.5f, progress)

/** How far the tabs sink at [progress], as a share of their own height. */
internal fun tabsSink(progress: Float): Float = 0.6f * smoothStep(0f, 0.6f, progress)

/** A soft shadow under the shape while it's on its way, none at either end. */
internal fun morphShadow(progress: Float): Float = sin(PI.toFloat() * progress.coerceIn(0f, 1f))

/**
 * Now playing's cover at [progress], inside the shape [card]: [big] is its place when now playing fills the screen
 * ([screenWidth] wide), scaled with the shape.
 */
internal fun bigInCard(big: Rect, card: Rect, screenWidth: Float): Rect {
    val s = card.width / screenWidth.coerceAtLeast(1f)
    return Rect(card.left + big.left * s, card.top + big.top * s, card.left + big.right * s, card.top + big.bottom * s)
}

/**
 * Draws now playing inside the shape grown from [from] (the mini player's place, its corners [fromCorner]) at
 * [progress]: scaled to the shape's width from its top, and clipped to the shape.
 */
internal fun Modifier.morphFrom(progress: () -> Float, from: () -> Rect, fromCorner: () -> Float, shadowPx: Float): Modifier = graphicsLayer {
    val p = progress()
    val card = panelRect(from(), Rect(0f, 0f, size.width, size.height), p)
    val s = (card.width / size.width.coerceAtLeast(1f)).coerceAtLeast(0.01f)
    transformOrigin = TransformOrigin(0f, 0f)
    scaleX = s
    scaleY = s
    translationX = card.left
    translationY = card.top
    val h = card.height / s
    val corner = panelCorner(fromCorner(), p) / s
    shape = GenericShape { box, _ -> addRoundRect(RoundRect(0f, 0f, box.width, h, corner, corner)) }
    clip = true
    shadowElevation = shadowPx * morphShadow(p)
    alpha = morphSurfaceAlpha(p)
}

/**
 * The frosted glass's light (the owner, 5 Dec: "glass effect isn't strong enough"): a sheen from the top down and a
 * bright rim, lit from above, over a bar or mini player [glass] see-through (0 none, 1 clearest).
 */
internal fun DrawScope.drawGlassSheen(glass: Float, rimPx: Float) {
    if (glass <= 0f) return
    val g = glass.coerceIn(0f, 1f)
    val r = CornerRadius(size.height / 2f)
    drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = GLASS_SHEEN_TOP * g), Color.White.copy(alpha = GLASS_SHEEN_BOTTOM * g))), cornerRadius = r)
    val half = rimPx / 2f
    drawRoundRect(
        Brush.verticalGradient(listOf(Color.White.copy(alpha = GLASS_RIM_TOP * g), Color.White.copy(alpha = GLASS_RIM_BOTTOM * g))),
        topLeft = androidx.compose.ui.geometry.Offset(half, half),
        size = androidx.compose.ui.geometry.Size(size.width - rimPx, size.height - rimPx),
        cornerRadius = CornerRadius((size.height - rimPx) / 2f),
        style = Stroke(rimPx),
    )
}

/** The shape's shadow at its deepest, half way. */
internal val MORPH_SHADOW = 24.dp

internal const val MORPH_SURFACE_IN = 0.12f
internal const val MORPH_VEIL_FROM = 0.3f
internal const val MORPH_VEIL_TO = 0.8f
internal const val MORPH_DIM = 0.45f
internal const val GLASS_SHEEN_TOP = 0.18f
internal const val GLASS_SHEEN_BOTTOM = 0.03f
internal const val GLASS_RIM_TOP = 0.6f
internal const val GLASS_RIM_BOTTOM = 0.14f
