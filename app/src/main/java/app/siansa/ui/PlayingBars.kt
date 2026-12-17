package app.siansa.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.State
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/*
 * The playing bars: what marks the song playing now in a list (album, playlist and genre pages, the queue), in place
 * of its number or over its cover. Four rounded bars grow up and down from the middle, each at its own pace; paused,
 * they spring down into four dots; with Android's animations off they stand still at four heights. Written up in
 * docs/design-set.md (Motion).
 */

/** How tall the bars are, and how wide each one and the gap between: 4 bars and 3 gaps fill a square. */
internal val BARS_SIZE = 18.dp
internal val BAR_WIDTH = 3.dp
internal val BAR_APART = 2.dp

/** Each bar's pace, a full rise in this many milliseconds, so the four never move together. */
internal val BAR_MS = intArrayOf(620, 480, 710, 550)

/** Where each bar starts in its rise, so they don't all set off from the bottom. */
internal val BAR_START_MS = intArrayOf(200, 350, 100, 420)

/** The heights the bars stand still at, as parts of [BARS_SIZE], with animations off. */
internal val BARS_STILL = floatArrayOf(0.6f, 1f, 0.8f, 0.5f)

/** A bar's lowest point while it moves, as a part of [BARS_SIZE]. */
internal const val BAR_LOW = 0.22f

/** Paused, each bar is a dot: as tall as it's wide. */
internal fun barDot(): Float = BAR_WIDTH.value / BARS_SIZE.value

/** How tall a bar is drawn at [part] of [height]: never shorter than [width], so it's always round at both ends. */
internal fun barHeight(part: Float, width: Float, height: Float): Float = (part.coerceIn(0f, 1f) * height).coerceAtLeast(width)

/** How a paused bar settles into its dot: a little bounce, as the toggles land. */
private val Settle = spring<Float>(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)

/**
 * The playing bars in [colour]: moving while [playing], dots while paused. [moving] false (Android's animations off,
 * or a picture in a test) keeps them still.
 */
@Composable
internal fun PlayingBars(playing: Boolean, colour: Color, modifier: Modifier = Modifier, moving: Boolean = motionOn()) {
    // Where each bar was last drawn, so pausing settles from there instead of jumping. It starts as the bars are now, so
    // paused bars that come into view are dots straight away.
    val last = remember { FloatArray(4) { i -> if (playing) BARS_STILL[i] else barDot() } }
    val settle = remember { List(4) { i -> Animatable(if (playing) BARS_STILL[i] else barDot()) } }
    LaunchedEffect(playing, moving) {
        settle.forEachIndexed { i, bar ->
            launch {
                if (playing) bar.snapTo(BARS_STILL[i])
                else {
                    bar.snapTo(last[i])
                    if (moving) bar.animateTo(barDot(), Settle) else bar.snapTo(barDot())
                }
            }
        }
    }
    val waves: List<State<Float>>? = if (playing && moving) {
        // An infinite transition: tests on a frame clock don't wait for it to end.
        val transition = rememberInfiniteTransition(label = "playingBars")
        List(4) { i ->
            transition.animateFloat(
                initialValue = BAR_LOW,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    keyframes {
                        durationMillis = BAR_MS[i]
                        BAR_LOW at 0 using FastOutSlowInEasing
                        0.9f at (BAR_MS[i] * 0.35f).toInt() using FastOutSlowInEasing
                        0.45f at (BAR_MS[i] * 0.6f).toInt() using FastOutSlowInEasing
                        1f at BAR_MS[i]
                    },
                    repeatMode = RepeatMode.Reverse,
                    initialStartOffset = StartOffset(BAR_START_MS[i]),
                ),
                label = "playingBar$i",
            )
        }
    } else null
    Canvas(modifier.size(BARS_SIZE).testTag(if (playing) "playingBars" else "playingBarsPaused")) {
        val w = BAR_WIDTH.toPx()
        val gap = BAR_APART.toPx()
        val total = 4 * w + 3 * gap
        val left = (size.width - total) / 2f
        for (i in 0 until 4) {
            val part = waves?.get(i)?.value ?: settle[i].value
            last[i] = part
            val h = barHeight(part, w, size.height)
            drawRoundRect(
                colour,
                topLeft = Offset(left + i * (w + gap), (size.height - h) / 2f),
                size = Size(w, h),
                cornerRadius = CornerRadius(w / 2f),
            )
        }
    }
}
