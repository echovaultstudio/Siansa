package app.siansa.ui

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

    /** The three lengths, in milliseconds, for anything that is given a length (docs/glass/rules.md › Motion). */
    const val FAST = 120
    const val NORMAL = 240
    const val SLOW = 400

    /** A press, a colour. */
    fun <T> fast(): FiniteAnimationSpec<T> = tween(FAST)

    /** Something appears, moves or changes size. */
    fun <T> normal(): FiniteAnimationSpec<T> = tween(NORMAL)

    /** A page's colours, a cover's fade. */
    fun <T> slow(): FiniteAnimationSpec<T> = tween(SLOW)
}

/** Whether Android's animations are on (Settings › Accessibility › Remove animations turns them off). */
@Composable
internal fun motionOn(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    return remember {
        android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
}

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
    val track by animateColorAsState(if (checked) checkedTrack else scheme.surfaceContainerHighest, label = "track")
    val knob by animateColorAsState(if (checked) checkedKnob else scheme.outline, label = "knob")
    val edge by animateColorAsState(if (checked) checkedTrack else scheme.outline, label = "edge")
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
