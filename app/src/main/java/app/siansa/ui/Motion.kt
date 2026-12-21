package app.siansa.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/*
 * The design set's motion: how Siansa's controls move, written once so every toggle and every pill selector moves
 * the same way. Written up in docs/design-set.md (Motion). DesignSetPolicyTest fails on a Material Switch or a
 * segmented button in the phone app: use [SiansaSwitch], and [PickBar] or [MoodSegment] (both glide with
 * [rememberPillGlide]); a new pill selector draws its chosen pill with [rememberPillGlide] and [drawPill] too.
 */

/**
 * The two movements:
 *
 * - **Toggle:** the knob slides across ([KnobSlide]) and stretches as it goes, longest halfway ([KnobStretch]), then
 *   lands round.
 * - **Pill glide:** the chosen pill's front edge, the one on the side it moves to, sets off first ([PillLead]); the
 *   back edge catches up ([PillTrail]), so the pill stretches across and then settles on its choice.
 *
 * With Android's animations off, both jump to where they end.
 */
object Motion {
    /** How the toggle's knob slides: quick, with a slight settle. */
    val KnobSlide: AnimationSpec<Float> = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)

    /** How much longer than round the knob is halfway across. */
    val KnobStretch = 10.dp

    /** How the pill's front edge moves: off first, fast. */
    val PillLead: AnimationSpec<Float> = spring(dampingRatio = 0.85f, stiffness = 900f)

    /** How the pill's back edge follows: later, softer, so the pill stretches and then catches up. */
    val PillTrail: AnimationSpec<Float> = spring(dampingRatio = 0.9f, stiffness = 260f)

    // ---- The kit: every animation in the app takes its length, curve or spring from here (docs/motion.md). ----
    // MotionPolicyTest fails on one that brings its own.

    /** The three lengths, in milliseconds: Material 3's short3, medium2 and long2. */
    const val FAST = 150
    const val MEDIUM = 300
    const val SLOW = 500

    /** The curves: Material 3's standard, and its emphasized pair for what comes in and what leaves. */
    val Standard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val In: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val Out: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    /** A turn at an even pace, for what goes round. */
    val Even: Easing = LinearEasing

    /** Winding down from a turn: starts gently, so nothing speeds up before it slows to rest. */
    val Settle: Easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

    /** A press, a dim, a label, a thumb. */
    fun <T> fast(): FiniteAnimationSpec<T> = tween(FAST, easing = Standard)

    /** Most changes: something swaps, folds, opens or moves by itself. */
    fun <T> medium(): FiniteAnimationSpec<T> = tween(MEDIUM, easing = Standard)

    /** Colours, big pictures. */
    fun <T> slow(): FiniteAnimationSpec<T> = tween(SLOW, easing = Standard)

    /** A fade of its own [length], on the standard curve: a highlight that stays a moment. */
    fun <T> fade(length: Int): FiniteAnimationSpec<T> = tween(length, easing = Standard)

    /** Winding down over [length] from a turn to rest ([Settle]). */
    fun <T> settle(length: Int): FiniteAnimationSpec<T> = tween(length, easing = Settle)

    /** Something coming in: it slows down as it lands. [after]: once what it replaces has gone. */
    fun <T> enter(length: Int = MEDIUM, after: Int = 0): FiniteAnimationSpec<T> = tween(length, delayMillis = after, easing = In)

    /** Something leaving: quick, speeding up as it goes. */
    fun <T> exit(length: Int = FAST): FiniteAnimationSpec<T> = tween(length, easing = Out)

    /** Back to its place after a finger lets go, and rows or pages that glide to theirs: no bounce at all. */
    fun <T> drag(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 700f)

    /** What slides up from the bottom and follows the finger: the queue, the player, the DJ bar. Calm, no bounce. */
    fun <T> sheet(): SpringSpec<T> = spring(dampingRatio = 0.9f, stiffness = 450f)

    /** What keeps close to the finger: a letter bubble, the TV's focus. Quick, no bounce. */
    fun <T> snappy(): SpringSpec<T> = spring(dampingRatio = 0.9f, stiffness = 1400f)

    /** A menu or a dot moving to a new place: soft, with a hint of bounce. */
    fun <T> gentle(): SpringSpec<T> = spring(dampingRatio = 0.8f, stiffness = 380f)

    /** The one bouncy landing, kept for play: the dice, and the playing bars coming to rest. */
    fun <T> bounce(): SpringSpec<T> = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)

    /** Follows the finger exactly: no animation at all. */
    fun <T> held(): AnimationSpec<T> = snap()

    /** One turn of something at work (syncing, checking), again and again. */
    const val BUSY_TURN = 1200
    fun busy(): InfiniteRepeatableSpec<Float> = infiniteRepeatable(tween(BUSY_TURN, easing = Even))

    /** One even turn of [length] ms, for what turns in steps of its own (a record winding on). */
    fun <T> turn(length: Int): FiniteAnimationSpec<T> = tween(length, easing = Even)

    /** Slow life in the background (a glow drifting, a glint going round): [length] ms a turn, there and back or round. */
    fun ambient(length: Int, back: Boolean = false): InfiniteRepeatableSpec<Float> =
        infiniteRepeatable(tween(length, easing = Even), if (back) RepeatMode.Reverse else RepeatMode.Restart)

    /** One playing bar's rise and fall, [length] ms each way, starting [start] ms in, down to [low]. */
    fun bar(length: Int, start: Int, low: Float): InfiniteRepeatableSpec<Float> = infiniteRepeatable(
        keyframes {
            durationMillis = length
            low at 0 using Standard
            0.9f at (length * 0.35f).toInt() using Standard
            0.45f at (length * 0.6f).toInt() using Standard
            1f at length
        },
        repeatMode = RepeatMode.Reverse,
        initialStartOffset = StartOffset(start),
    )

    /** A record's turn at 33 and a third, and how long it takes to wind down to rest. */
    const val RECORD_TURN = 1800
    const val RECORD_STOP = 700

    /** A highlight that stays a moment and fades: a setting just found. */
    const val HIGHLIGHT = 1500

    /** Moving between pages: the old one out first, quickly, then the new one in (Material's fade through). */
    const val PAGE_OUT = 90
    const val PAGE_IN = 210
    fun pageIn(): EnterTransition = fadeIn(tween(PAGE_IN, delayMillis = PAGE_OUT, easing = In))
    fun pageOut(): ExitTransition = fadeOut(tween(PAGE_OUT, easing = Out))

    /** Something small showing and going (a handle, a label): in quickly, out a little slower. */
    fun showIn(): EnterTransition = fadeIn(fast())
    fun showOut(): ExitTransition = fadeOut(medium())

    /** A panel opening downwards and closing again; its arrow turns with it at [medium]. */
    fun expandIn(): EnterTransition = expandVertically(medium()) + fadeIn(medium())
    fun expandOut(): ExitTransition = shrinkVertically(medium()) + fadeOut(fast())
}

/** The kit's three buzzes. The phone's touch-feedback setting decides whether any is felt. */
class Buzz internal constructor(private val haptics: androidx.compose.ui.hapticfeedback.HapticFeedback) {
    /** A small tick as something passes under a dragging finger: a letter, a row's place, a step. */
    fun tick() = haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)

    /** A hold has taken. */
    fun hold() = haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)

    /**
     * Something was done by a gesture: a swipe let go past its line, a pull far enough. Felt as [hold] for now: the
     * Compose version Siansa stays on (issue #23) has no confirm buzz of its own; it gets one when Compose moves on.
     */
    fun confirm() = haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
}

@Composable
fun rememberBuzz(): Buzz {
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    return remember(haptics) { Buzz(haptics) }
}

/**
 * Whether Android's animations are on (Settings › Accessibility › Remove animations turns them off). The one place
 * that asks: what loops or plays stands still when this is false, and Compose ends everything else at once by itself.
 */
@Composable
internal fun motionOn(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    return remember {
        !animationsOff(android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f))
    }
}

/** Whether the phone's animations are off: only at an animator duration scale of 0. */
internal fun animationsOff(animatorScale: Float): Boolean = animatorScale == 0f

/** How far the knob is stretched at [progress] (0 off, 1 on) of the way across: none at the ends, most halfway. */
internal fun knobStretch(progress: Float, most: Float): Float {
    val p = progress.coerceIn(0f, 1f)
    return most * 4f * p * (1f - p)
}

/**
 * Siansa's toggle: Material's size and colours (the accent when on), its knob stretching as it slides ([Motion]).
 * With [onCheckedChange] null it only shows the state, for a row that switches as a whole.
 */
@Composable
fun SiansaSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    checkedTrack: Color = MaterialTheme.colorScheme.primary,
    checkedKnob: Color = MaterialTheme.colorScheme.onPrimary,
) {
    val scheme = MaterialTheme.colorScheme
    val moves = motionOn()
    val progress = remember { Animatable(if (checked) 1f else 0f) }
    LaunchedEffect(checked, moves) {
        val to = if (checked) 1f else 0f
        if (moves) progress.animateTo(to, Motion.KnobSlide) else progress.snapTo(to)
    }
    val fade = if (enabled) 1f else DISABLED
    val track by animateColorAsState(if (checked) checkedTrack else scheme.surfaceContainerHighest, Motion.fast(), label = "track")
    val knob by animateColorAsState(if (checked) checkedKnob else scheme.outline, Motion.fast(), label = "knob")
    val edge by animateColorAsState(if (checked) checkedTrack else scheme.outline, Motion.fast(), label = "edge")
    val interaction = remember { MutableInteractionSource() }
    // Tappable, it takes at least the 48 dp tap area around the track, as Material's switch does.
    val tap = if (onCheckedChange != null) {
        Modifier.minimumInteractiveComponentSize().toggleable(checked, interaction, null, enabled, Role.Switch, onCheckedChange)
    } else {
        Modifier
    }
    androidx.compose.foundation.layout.Box(modifier.then(tap), contentAlignment = androidx.compose.ui.Alignment.Center) {
        SwitchTrack({ progress.value }, track, knob, edge, fade)
    }
}

/** The switch's track and knob, [progress] (0 off, 1 on) of the way across, read as it's drawn. */
@Composable
private fun SwitchTrack(progress: () -> Float, track: Color, knob: Color, edge: Color, fade: Float) {
    // Its own size whatever the row gives it, as Material's switch: a squeezed row overlaps it rather than flattening it.
    Canvas(Modifier.requiredSize(TRACK_WIDTH, TRACK_HEIGHT)) {
        val p = progress()
        drawTrack(track.copy(alpha = track.alpha * fade), edge.copy(alpha = edge.alpha * fade))
        val round = KNOB_OFF.toPx() + (KNOB_ON.toPx() - KNOB_OFF.toPx()) * p.coerceIn(0f, 1f)
        val long = round + knobStretch(p, Motion.KnobStretch.toPx())
        val travel = size.width - size.height
        val centre = Offset(size.height / 2 + travel * p, size.height / 2)
        drawRoundRect(
            knob.copy(alpha = knob.alpha * fade),
            topLeft = Offset(centre.x - long / 2, centre.y - round / 2),
            size = Size(long, round),
            cornerRadius = CornerRadius(round / 2),
        )
    }
}

private fun DrawScope.drawTrack(fill: Color, edge: Color) {
    val r = CornerRadius(size.height / 2)
    drawRoundRect(fill, cornerRadius = r)
    val line = TRACK_EDGE.toPx()
    drawRoundRect(
        edge, topLeft = Offset(line / 2, line / 2), size = Size(size.width - line, size.height - line),
        cornerRadius = CornerRadius(size.height / 2 - line / 2), style = Stroke(line),
    )
}

/** A pill selector's chosen pill as it moves: its back and front edges, in choices from the first (0). */
@Stable
class PillGlide internal constructor(at: Int) {
    internal val start = Animatable(at.toFloat())
    internal val end = Animatable(at.toFloat())

    /** The pill's left edge, in choices. */
    val from: Float get() = start.value

    /** The pill's right edge, in choices (the cell it ends in). */
    val to: Float get() = end.value
}

/** The chosen pill of a selector whose choice is [chosen] (from 0), gliding to it the design set's way ([Motion]). */
@Composable
fun rememberPillGlide(chosen: Int): PillGlide {
    val glide = remember { PillGlide(chosen.coerceAtLeast(0)) }
    val moves = motionOn()
    LaunchedEffect(chosen, moves) { if (chosen >= 0) glide.glideTo(chosen, moves) }
    return glide
}

/**
 * Moves the pill to choice [chosen]: the edge on the side it moves to first ([Motion.PillLead]), the other after it
 * ([Motion.PillTrail]); both at once to where they end when [moves] is false.
 */
internal suspend fun PillGlide.glideTo(chosen: Int, moves: Boolean = true) = kotlinx.coroutines.coroutineScope {
    val target = chosen.toFloat()
    if (!moves) {
        start.snapTo(target)
        end.snapTo(target)
        return@coroutineScope
    }
    val right = target >= end.value
    launch { (if (right) end else start).animateTo(target, Motion.PillLead) }
    launch { (if (right) start else end).animateTo(target, Motion.PillTrail) }
}

/** Where a pill from choice [from] to choice [to] sits across a row [width] wide of [count] equal cells, [gap] apart. */
internal fun pillSpan(from: Float, to: Float, count: Int, width: Float, gap: Float): ClosedFloatingPointRange<Float> {
    val cell = (width - gap * (count - 1)) / count
    val left = from.coerceIn(0f, (count - 1).toFloat()) * (cell + gap)
    val right = to.coerceIn(0f, (count - 1).toFloat()) * (cell + gap) + cell
    return left..maxOf(left, right)
}

/**
 * Draws [glide]'s pill behind a row of [count] equal cells [gap] apart: [fill], an [edge] line if given, corners of
 * [corner] (half its height for a round pill). Put it after the row's padding, so the cells' area is what's drawn in.
 */
fun Modifier.drawPill(glide: PillGlide, count: Int, gap: Dp, fill: Color, corner: Dp? = null, edge: Color? = null, edgeWidth: Dp = 1.dp): Modifier =
    drawBehind {
        if (count <= 0) return@drawBehind
        val span = pillSpan(glide.from, glide.to, count, size.width, gap.toPx())
        val r = CornerRadius(corner?.toPx() ?: (size.height / 2))
        drawRoundRect(fill, topLeft = Offset(span.start, 0f), size = Size(span.endInclusive - span.start, size.height), cornerRadius = r)
        if (edge != null) {
            val line = edgeWidth.toPx()
            drawRoundRect(
                edge, topLeft = Offset(span.start + line / 2, line / 2),
                size = Size(span.endInclusive - span.start - line, size.height - line),
                cornerRadius = CornerRadius((r.x - line / 2).coerceAtLeast(0f)), style = Stroke(line),
            )
        }
    }

private val TRACK_WIDTH = 52.dp
private val TRACK_HEIGHT = 32.dp
private val TRACK_EDGE = 2.dp
private val KNOB_OFF = 16.dp
private val KNOB_ON = 24.dp
private const val DISABLED = 0.38f
