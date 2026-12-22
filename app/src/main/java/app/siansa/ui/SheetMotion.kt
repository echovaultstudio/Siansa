package app.siansa.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Now playing and the book player as one motion (#600): a sheet whose [progress] runs from 0 (closed, below the
 * screen) to 1 (open). The finger drives it in both directions, dragging the player down or the mini player up,
 * and letting go hands the finger's speed to a spring, so a hard swipe closes fast and a gentle one settles.
 * While it moves, the mini player fades and shrinks away underneath and the sheet's own content fades in, so
 * one becomes the other instead of one sliding over the other.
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
 * Back closes [sheet]. It goes with the sheet, just before what's in it, and only while the sheet is showing: the last
 * one added gets Back first, and added with the screen instead, the pages' own came after it, so Back changed the page
 * behind the open player. What's open inside the player (its queue, the lyrics) comes after this, and closes first.
 */
@Composable
internal fun SheetBack(sheet: PlayerSheet) = BackHandler(enabled = sheet.isOpen) { sheet.close() }
