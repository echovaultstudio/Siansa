package app.siansa.ui

import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import android.os.VibratorManager
import android.os.Vibrator
import android.os.VibrationEffect
import android.content.Context
import android.os.Build
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.SwipeToDismissBox
import app.siansa.data.Song
import app.siansa.log.AppLog

/**
 * Swipe to queue: drag a song row from right to left past a third of its width and let go, and
 * the song is added to the queue (after the songs queued before it). The row slides back; an amber strip
 * with the queue icon shows behind it while dragging. [content] gets a background for the row, solid
 * only while it's dragged so the row looks as usual otherwise.
 */
@Composable
fun SwipeToQueue(song: Song, enabled: Boolean, onQueued: () -> Unit, content: @Composable (Modifier) -> Unit) {
    if (!enabled) {
        content(Modifier)
        return
    }
    val graph = LocalGraph.current
    val current by rememberUpdatedState(song)
    val queued by rememberUpdatedState(onQueued)
    SongSwipe(
        endToStart = if (LocalSongTicks.current.on) null else SwipeAction(
            label = "Add to queue",
            icon = Icons.AutoMirrored.Rounded.QueueMusic,
            colour = Accent,
            onColour = OnAccent,
            done = QueueHaptics.Kind.ADDED,
            motion = SwipeMotion.ADDED,
            onDone = {
                AppLog.i("Queue", "Swiped ${current.id} into the queue")
                graph.player.addToQueue(current)
                queued()
            },
        ),
        content = content,
    )
}

/**
 * The swipes inside the queue (issue #915): from right to left, the way a song is swiped into the queue, takes it out,
 * behind a red strip whose bin gives a little shake once it's done; from left to right moves it to play next, behind
 * an amber strip whose arrow nudges forward. Either may be null, leaving that way alone. [rowColour] is what the row
 * covers the strip with: now playing's surface is see-through.
 */
@Composable
fun QueueSwipes(rowColour: Color, onRemove: (() -> Unit)?, onPlayNext: (() -> Unit)?, content: @Composable (Modifier) -> Unit) {
    val remove by rememberUpdatedState(onRemove)
    val next by rememberUpdatedState(onPlayNext)
    // While songs are ticked, a row is only tapped.
    val ticking = LocalSongTicks.current.on
    SongSwipe(
        endToStart = if (onRemove == null || ticking) null else SwipeAction(
            label = "Remove from queue",
            icon = Icons.Rounded.Delete,
            colour = RemoveRed,
            onColour = Color.White,
            done = QueueHaptics.Kind.REMOVED,
            motion = SwipeMotion.REMOVED,
            removes = true,
            onDone = { remove?.invoke() },
        ),
        startToEnd = if (onPlayNext == null || ticking) null else SwipeAction(
            label = "Play next",
            icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
            colour = Accent,
            onColour = OnAccent,
            done = QueueHaptics.Kind.ADDED,
            motion = SwipeMotion.NEXT,
            onDone = { next?.invoke() },
        ),
        rowColour = rowColour,
        content = content,
    )
}

/** The red behind a queued song swiped away: a warning, unlike the amber of anything that plays. */
val RemoveRed = Color(0xFFE5534B)

/** How a swipe's icon moves once the swipe is done (issue #915). */
enum class SwipeMotion {
    /** Added to the queue: the icon pops up and settles. */
    ADDED,
    /** Taken out: the bin shakes. */
    REMOVED,
    /** Moved to play next: the icon nudges forward and back. */
    NEXT;

    /** The icon's scale, turn (degrees) and move (in icon widths, across and down) at [progress] 0..1 of the motion. */
    fun at(progress: Float): Triple<Float, Float, Pair<Float, Float>> {
        val p = progress.coerceIn(0f, 1f)
        val swell = kotlin.math.sin(p * Math.PI).toFloat()
        return when (this) {
            ADDED -> Triple(1f + 0.35f * swell, 0f, 0f to -0.25f * swell)
            REMOVED -> Triple(1f + 0.2f * swell, 16f * kotlin.math.sin(p * 3 * Math.PI).toFloat() * (1f - p), 0f to 0f)
            NEXT -> Triple(1f + 0.2f * swell, 0f, 0.35f * swell to 0f)
        }
    }
}

/** One way of a [SongSwipe]: its strip, its buzz and icon motion, and what it does. [removes]: the row goes with it. */
class SwipeAction(
    val label: String,
    val icon: ImageVector,
    val colour: Color,
    val onColour: Color,
    val done: QueueHaptics.Kind,
    val motion: SwipeMotion,
    val removes: Boolean = false,
    val onDone: () -> Unit,
)

/**
 * A swipe on a song row past [SWIPE_TO_QUEUE_FRACTION] of its width, from right to left ([endToStart]) or left to
 * right ([startToEnd]). A strip in the action's colour with its label and icon shows behind the row while dragging, on
 * the side the row slides away from, with a click as it appears. Let go past the line, and the row stays aside a
 * moment while the action runs with its buzz and the icon moves ([SwipeMotion]); then the row slides back, or, for an
 * action that [SwipeAction.removes] the song, the action runs once the motion is over and the row goes with the song.
 * [content] gets a background for the row, [rowColour] (the theme's surface by default), solid only while the strip
 * shows, so the strip shows only where the row has moved.
 */
@Composable
private fun SongSwipe(
    endToStart: SwipeAction? = null,
    startToEnd: SwipeAction? = null,
    rowColour: Color = MaterialTheme.colorScheme.surface,
    content: @Composable (Modifier) -> Unit,
) {
    val context = LocalContext.current
    val leftward by rememberUpdatedState(endToStart)
    val rightward by rememberUpdatedState(startToEnd)
    fun actionFor(value: SwipeToDismissBoxValue): SwipeAction? = when (value) {
        SwipeToDismissBoxValue.EndToStart -> leftward
        SwipeToDismissBoxValue.StartToEnd -> rightward
        SwipeToDismissBoxValue.Settled -> null
    }
    // A way with no action can't be swiped at all (the box's own enableDismissFrom… below), so nothing is vetoed here.
    // Remembered only while the row is on the page, never kept for a row that comes back (rememberSwipeToDismissBoxState
    // keeps it): a row taken off the page while swiped aside came back swiped aside and ran its action again by itself.
    // The queue tells rows apart by place and song, so three swipes on a short queue's last song brought each song
    // back to a place it was swiped at, and they moved each other to play next without end.
    val state = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, positionalThreshold = { width -> width * SWIPE_TO_QUEUE_FRACTION }) }
    val motion = remember { androidx.compose.animation.core.Animatable(0f) }
    // Let go past the line: the action, its buzz and the icon's motion, then the row comes back (or goes, removed).
    // By where the row has come to rest (settledValue), not by the side it is nearest to (currentValue): since Material 3
    // 1.4 that one changes under the finger, so the action ran while still dragging, again each time the row crossed
    // the middle, and the row's way back was cut short.
    LaunchedEffect(state.settledValue) {
        val action = actionFor(state.settledValue) ?: return@LaunchedEffect
        QueueHaptics.vibrate(context, action.done)
        if (!action.removes) action.onDone()
        motion.snapTo(0f)
        motion.animateTo(1f, Motion.medium())
        if (action.removes) {
            action.onDone()
            // The row goes as the queue changes, a moment later: until then it stays aside, rather than coming back
            // only to vanish.
            kotlinx.coroutines.withTimeoutOrNull(SWIPE_REMOVE_WAIT_MS) { kotlinx.coroutines.awaitCancellation() }
        }
        // Still here (not removed, or the action changed nothing): back in place.
        state.reset()
        motion.snapTo(0f)
    }
    val action = actionFor(state.dismissDirection)
    val swiping = action != null
    // A clear tap the moment the strip shows, as the swipe starts.
    LaunchedEffect(swiping) {
        if (swiping) QueueHaptics.vibrate(context, QueueHaptics.Kind.START)
    }
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = startToEnd != null,
        enableDismissFromEndToStart = endToStart != null,
        backgroundContent = {
            val fromStart = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Row(
                Modifier.fillMaxSize().background(action?.colour ?: Color.Transparent).padding(horizontal = Space.Section).testTag("swipeStrip"),
                verticalAlignment = Alignment.CenterVertically,
                // The label and icon sit on the side the row slides away from, where the strip shows first.
                horizontalArrangement = if (fromStart) Arrangement.Start else Arrangement.End,
            ) {
                if (action != null) {
                    val icon: @Composable () -> Unit = {
                        val (scale, turn, move) = action.motion.at(motion.value)
                        Icon(
                            action.icon, null, tint = action.onColour,
                            modifier = Modifier.testTag("swipeIcon").graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                rotationZ = turn
                                translationX = move.first * size.width
                                translationY = move.second * size.height
                            },
                        )
                    }
                    if (fromStart) {
                        icon()
                        Spacer(Modifier.width(Space.Medium))
                        Text(action.label, style = TextStyles.Detail.medium, fontWeight = FontWeight.Bold, color = action.onColour)
                    } else {
                        Text(action.label, style = TextStyles.Detail.medium, fontWeight = FontWeight.Bold, color = action.onColour)
                        Spacer(Modifier.width(Space.Medium))
                        icon()
                    }
                }
            }
        },
    ) {
        content(if (swiping) Modifier.background(rowColour) else Modifier)
    }
}

/**
 * The vibrations of swipe to queue. They use the phone's vibration motor directly (predefined click
 * effects, or a short pulse on older phones), which is clearly stronger than a touch-feedback tick,
 * but they're skipped when touch vibration is turned off in the phone's settings.
 */
object QueueHaptics {
    enum class Kind { START, ADDED, REMOVED }

    /** What to play: a predefined effect id (Android 10+), else a pulse of [pulseMs]. */
    data class Effect(val predefined: Int?, val pulseMs: Long)

    @android.annotation.SuppressLint("InlinedApi") // the effect ids are only used on Android 10+
    fun effect(kind: Kind, sdk: Int): Effect = when (kind) {
        // As the amber strip appears: a crisp click.
        Kind.START -> if (sdk >= 29) Effect(VibrationEffect.EFFECT_CLICK, 0) else Effect(null, 25)
        // Song added or taken out of the queue: a heavier click.
        Kind.ADDED, Kind.REMOVED -> if (sdk >= 29) Effect(VibrationEffect.EFFECT_HEAVY_CLICK, 0) else Effect(null, 45)
    }

    fun vibrate(context: Context, kind: Kind) {
        val touchFeedback = runCatching {
            android.provider.Settings.System.getInt(context.contentResolver, android.provider.Settings.System.HAPTIC_FEEDBACK_ENABLED, 1)
        }.getOrDefault(1)
        if (touchFeedback == 0) return
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
        if (vibrator == null || !vibrator.hasVibrator()) return
        val e = effect(kind, Build.VERSION.SDK_INT)
        runCatching {
            if (Build.VERSION.SDK_INT >= 29 && e.predefined != null) {
                vibrator.vibrate(VibrationEffect.createPredefined(e.predefined)) // motion: exact (the queue swipe's own click, issue #915)
            } else {
                vibrator.vibrate(VibrationEffect.createOneShot(e.pulseMs, VibrationEffect.DEFAULT_AMPLITUDE)) // motion: exact (as above)
            }
        }.onFailure { AppLog.w("Queue", "Vibration failed: ${it.javaClass.simpleName}") }
    }
}

/** How far a song row has to be dragged (part of its width) to be added to the queue. */
const val SWIPE_TO_QUEUE_FRACTION = 0.35f

/** How long a row swiped out of the queue waits aside for the queue to drop it before it comes back. */
private const val SWIPE_REMOVE_WAIT_MS = 1_500L
