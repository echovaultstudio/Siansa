package app.siansa.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Now playing and the book player as one motion (#600): a sheet whose [progress] runs from 0 (closed, below the
 * screen) to 1 (open). The finger drives it in both directions, dragging the player down or the mini player up,
 * and letting go hands the finger's speed to a spring, so a hard swipe closes fast and a gentle one settles.
 * The mini player is gone while the sheet is up, and comes back up from behind the tabs as it leaves ([MiniLift]).
 */
class PlayerSheet(private val scope: CoroutineScope = CoroutineScope(Dispatchers.Main.immediate)) {
    /** 0 closed … 1 open; what the screen draws. */
    val progress = Animatable(0f)

    /** Where it's headed: open or closed, whatever [progress] is right now. */
    var isOpen by mutableStateOf(false)
        private set

    /** The screen's height, so a speed in px/s can be turned into progress. */
    var heightPx: Float = 1f

    /** Whether there's anything to draw: open, or still on its way out. */
    val isVisible: Boolean get() = isOpen || progress.value > 0f

    /** Whether it hides the page behind it: more than halfway up, so a drag that only starts doesn't move what's there. */
    val covers: Boolean by derivedStateOf { progress.value > 0.5f }

    fun open(velocityPxPerSec: Float = 0f) { isOpen = true; settleTo(1f, velocityPxPerSec) }
    fun close(velocityPxPerSec: Float = 0f) {
        isOpen = false
        settleTo(0f, velocityPxPerSec)
    }

    /** The finger moved [dyPx] (down is positive): the sheet follows it. */
    fun dragBy(dyPx: Float) {
        val next = (progress.value - dyPx / heightPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        scope.launch { progress.snapTo(next) }
    }

    /** The finger let go at [velocityPxPerSec] (down is positive): opens or closes, carrying that speed on. */
    fun settle(velocityPxPerSec: Float) {
        if (sheetShouldOpen(isOpen, progress.value, velocityPxPerSec)) open(velocityPxPerSec) else close(velocityPxPerSec)
    }

    private fun settleTo(target: Float, velocityPxPerSec: Float) {
        val initial = -velocityPxPerSec / heightPx.coerceAtLeast(1f)
        scope.launch { progress.animateTo(target, Motion.sheet(), initialVelocity = initial) }
    }
}

/** How fast a swipe has to be to decide on its own, in px/s. */
const val SHEET_FLING_PX_PER_SEC = 1400f

/** A swipe down closes sooner: this fast is enough (more sensitive). */
const val SHEET_CLOSE_FLING_PX_PER_SEC = 700f


/**
 * Whether the sheet opens when the finger lets go: a fast swipe decides by its direction; otherwise it goes
 * on past a point: an open sheet closes once dragged down more than 10 % (more sensitive), a
 * closed one opens once dragged up more than 22 %, so a short pull springs back where it came from.
 */
fun sheetShouldOpen(wasOpen: Boolean, progress: Float, velocityPxPerSec: Float): Boolean = when {
    velocityPxPerSec < -SHEET_FLING_PX_PER_SEC -> true
    velocityPxPerSec > SHEET_CLOSE_FLING_PX_PER_SEC -> false
    wasOpen -> progress > 0.9f
    else -> progress > 0.22f
}

/** Smooth step of [x] between [from] and [to]: 0 before, 1 after, eased at both ends. */
internal fun smoothStep(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * The player card's opacity at [progress]: see-through as it leaves the bottom of the screen, solid by [SHEET_FADE]
 * of the way, so it fades in over the mini player and the bar as it passes them, and out again on its way down (a long, smooth fade).
 */
fun sheetAlpha(progress: Float): Float = smoothStep(0f, SHEET_FADE, progress)

/** How much of the way the card takes to turn solid. */
const val SHEET_FADE = 0.6f

/** The page behind, dimmed as the card comes up over it. */
fun sheetDimAlpha(progress: Float): Float = SHEET_DIM * smoothStep(0f, 0.7f, progress)

/** How dark the page behind gets. */
const val SHEET_DIM = 0.6f

/** The card's top corners while it's on its way. */
val SHEET_CORNER = Corner.Sheet

/** The sheet's top corners: square when it fills the screen, rounding (up to [maxPx]) as it leaves the top. */
fun sheetCornerPx(progress: Float, heightPx: Float, maxPx: Float): Float = playerCardCornerPx((1f - progress) * heightPx, maxPx)

/**
 * How far down the screen the player card is at [progress], in px: none when open, the whole [heightPx] when closed.
 * It comes from, and goes to, the bottom of the screen, its top edge under the finger all the way.
 */
fun sheetSlidePx(progress: Float, heightPx: Float): Float = (1f - progress.coerceIn(0f, 1f)) * heightPx

/**
 * The player card's outline at [progress], its corners [cornerMaxPx] at most.
 *
 * All four corners round, though only the top two are ever seen: a corner is never bigger than the way left to go, so
 * the bottom two are below the screen's edge until they're square. Rounding only the top makes the outline a path, which
 * a layer can't clip to by itself before Android 13: Compose clips by hand there, and in 1.7 it dropped the card's
 * drawing as the corners changed. Now playing was open and took every touch, but couldn't be seen (issue #1883).
 */
internal fun sheetShape(progress: Float, heightPx: Float, cornerMaxPx: Float): Shape =
    RoundedCornerShape(sheetCornerPx(progress, heightPx, cornerMaxPx))

/** The player card at [progress]: where it is, how solid, and its outline ([sheetShape]). */
internal fun GraphicsLayerScope.sheetCard(progress: Float, cornerMaxPx: Float) {
    translationY = sheetSlidePx(progress, size.height)
    alpha = sheetAlpha(progress)
    shape = sheetShape(progress, size.height, cornerMaxPx)
    clip = true
}

/** How far up the sheet is when the mini player leaves: before the player's own words reach its place. */
const val MINI_LEAVES_AT = 0.1f

/** How far down a closing sheet is when the mini player sets off back up, to land as the player goes. */
const val MINI_BACK_AT = 0.3f

/**
 * How far a sheet has to turn back for the mini player to turn with it: down again for one that never got past
 * [MINI_BACK_AT], and up again once it's on its way back.
 */
private const val MINI_TURN = 0.05f

/**
 * Whether the mini player is out with its sheet, told each place the sheet passes ([at]). It leaves as soon as the
 * sheet sets off, and comes back on the way down only. Once it's coming back it stays, until the sheet is pulled up
 * again, so neither a sheet going on down nor a finger that stays still near a line makes it flicker.
 */
internal class MiniOut(progress: Float) {
    private var highest = progress
    private var lowest = progress
    var out = progress <= MINI_LEAVES_AT
        private set

    fun at(progress: Float): Boolean {
        if (out) {
            lowest = minOf(lowest, progress)
            out = progress <= maxOf(MINI_LEAVES_AT, lowest + MINI_TURN)
            highest = progress
        } else {
            highest = maxOf(highest, progress)
            out = progress < minOf(MINI_BACK_AT, highest - MINI_TURN)
            lowest = progress
        }
        return out
    }
}

/** The fastest the mini player sets off back up, in its own heights a second: the most it goes past its place. */
private const val MINI_MOST_SPEED = 24f

/**
 * How fast the mini player sets off back up, in its own heights a second, with the player going down at [speed]
 * screens a second: it takes the player's speed on, so a hard swipe lands with a small bounce and a slow one softly.
 */
internal fun miniStartSpeed(speed: Float, screenPx: Float, miniPx: Float): Float =
    if (miniPx <= 0f) 0f else (-speed * screenPx / miniPx).coerceIn(0f, MINI_MOST_SPEED)

/** The mini player's size while it's away; it grows to its own as it comes up. */
private const val MINI_AWAY_SCALE = 0.86f

/** The mini player's opacity at [lift] (0 away, 1 in its place): solid before it's halfway up. */
internal fun miniLiftAlpha(lift: Float): Float = (lift * 2.5f).coerceIn(0f, 1f)

/** The mini player's size at [lift]: never larger than its own, also while the landing goes past its place. */
internal fun miniLiftScale(lift: Float): Float = MINI_AWAY_SCALE + (1f - MINI_AWAY_SCALE) * lift.coerceIn(0f, 1f)

/** How far under its place a mini player [height] tall is at [lift]; a little above it as the landing goes past. */
internal fun miniLiftPx(lift: Float, height: Float): Float = (1f - lift) * height

/**
 * A mini player ([content]) that goes with its [sheet]: it sinks behind the tabs as the player opens, and once the
 * player has nearly left the screen it comes up again at the player's speed and settles ([Motion.gentle]).
 *
 * Put it inside what takes the drag up, never around it: a finger's moves are measured from where that is, so it has
 * to stay still while this moves. The mini player keeps its room, so the page doesn't move.
 */
@Composable
internal fun MiniLift(sheet: PlayerSheet, content: @Composable () -> Unit) {
    val gate = remember(sheet) { MiniOut(sheet.progress.value) }
    val lift = remember(sheet) { Animatable(if (gate.out) 1f else 0f) }
    var heightPx by remember { mutableIntStateOf(0) }
    LaunchedEffect(sheet) {
        snapshotFlow { sheet.progress.value }.map { gate.at(it) }.distinctUntilChanged().collectLatest { out ->
            if (out) {
                lift.animateTo(1f, Motion.gentle(), initialVelocity = miniStartSpeed(sheet.progress.velocity, sheet.heightPx, heightPx.toFloat()))
            } else {
                lift.animateTo(0f, Motion.fast())
            }
        }
    }
    Box(
        Modifier.onSizeChanged { heightPx = it.height }.graphicsLayer {
            translationY = miniLiftPx(lift.value, size.height)
            alpha = miniLiftAlpha(lift.value)
            scaleX = miniLiftScale(lift.value)
            scaleY = scaleX
            transformOrigin = TransformOrigin(0.5f, 1f)
        },
    ) { content() }
}

/**
 * Hides what's drawn below this one's bottom edge, for the Classic bar: its tabs have no surface of their own, so the
 * mini player would show between them as it comes up. Above the edge nothing is cut, so the bounce shows whole.
 */
internal fun Modifier.cutBelow(): Modifier = drawWithContent {
    clipRect(left = 0f, top = -size.height, right = size.width, bottom = size.height) { this@drawWithContent.drawContent() }
}
