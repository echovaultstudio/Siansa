package app.siansa.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * On the TV app, a ring in the accent colour around a button while the remote is on it, as the TV's own buttons have
 * (issue #926). The phone's pages the TV shows (Connections, Playback, Help…) light their rows when the remote reaches
 * them, but their buttons ("Test", "Save") showed nothing, so OK pressed something that couldn't be seen. On a phone it
 * does nothing.
 */
@Composable
fun Modifier.focusRing(shape: Shape = ButtonDefaults.shape): Modifier {
    if (!app.siansa.BuildConfig.TV_APP) return this
    var focused by remember { mutableStateOf(false) }
    val ring = if (focused) MaterialTheme.colorScheme.primary else Color.Transparent
    return this.onFocusChanged { focused = it.hasFocus }.border(FOCUS_RING_WIDTH, ring, shape)
}

/**
 * On the TV app, a row of chips or buttons the remote can't miss (the Remove button for Koito and
 * others didn't register at all). The remote moves by distance, weighted 13:1 towards the direction it moves in but
 * measured from the middle of each control: on a wide page a narrow button or chip at the left counts as further away
 * than a full-width row below it, so down went past it. Here the row itself is a focusable the page's width, so the
 * remote lands on it, and the moment it does the focus is passed on into the row, to its first chip or button; from
 * there left and right move along the row, and up or down leave it. On a phone it does nothing.
 *
 * The row watches its own focus, so it's after [focusGroup] (issue #1707): before it, it watched the group, which only
 * ever holds the focus, so the hand-over never came and OK had to be pressed first. While the focus is in the row, the
 * row itself can't take it, so the remote moves on from a chip rather than back to the row around it.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun Modifier.tvFocusGroup(tv: Boolean = app.siansa.BuildConfig.TV_APP): Modifier {
    if (!tv) return this
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Plain, not state: where the focus is changes nothing on screen, so it mustn't redraw the page around the row.
    val row = remember { GroupFocus() }
    return this
        .fillMaxWidth()
        .focusGroup()
        .onFocusChanged {
            row.inside = it.hasFocus && !it.isFocused
            // The scope posts it, so it comes after the key press that brought the focus here: Compose (from 1.11) takes a row
            // whose focus moves on within the press as one that couldn't take it, and goes past it to the next wide control.
            if (it.isFocused) scope.launch { focus.moveFocus(androidx.compose.ui.focus.FocusDirection.Enter) }
        }
        // While a chip in it has the focus, the row is no place to go: it surrounds the chip, so up, down or left from
        // the chip found the row itself, which gave the focus straight back to the chip (issue #1707).
        .focusProperties { canFocus = !row.inside }
        // A bare focus target, not focusable(): that also scrolls the page to the row as the remote lands on it, and
        // with the chip's own scroll straight after, a row below the screen's edge kept the page busy for good.
        .focusTarget()
}

/** Whether the focus is on something inside a [tvFocusGroup] row, rather than on the row itself or elsewhere. */
private class GroupFocus { var inside = false }

/**
 * Where a press of left ([right] false) or right on the remote takes a slider at [value], in [range] with places [step]
 * apart: [remoteStep]'s places along, kept in the range.
 */
internal fun sliderKeyed(value: Float, range: ClosedFloatingPointRange<Float>, step: Float, right: Boolean): Float {
    val jump = remoteStep(range, step)
    return (if (right) value + jump else value - jump).coerceIn(range.start, range.endInclusive)
}

/** Which way [key] on the remote leaves a slider: up and down; null for any other key, left and right with them. */
internal fun sliderExit(key: Key): androidx.compose.ui.focus.FocusDirection? = when (key) {
    Key.DirectionUp -> androidx.compose.ui.focus.FocusDirection.Up
    Key.DirectionDown -> androidx.compose.ui.focus.FocusDirection.Down
    else -> null
}

/**
 * How far one press moves a slider: one place, or a few on a long one, so end to end is never more than
 * [REMOTE_PRESSES] presses.
 */
internal fun remoteStep(range: ClosedFloatingPointRange<Float>, step: Float): Float {
    if (step <= 0f) return (range.endInclusive - range.start) / REMOTE_PRESSES
    val places = kotlin.math.round((range.endInclusive - range.start) / step).toInt()
    return step * maxOf(1, (places + REMOTE_PRESSES - 1) / REMOTE_PRESSES)
}

/** The most presses of the remote from one end of a slider to the other. */
internal const val REMOTE_PRESSES = 25

/**
 * On the TV app, left and right on the remote move a slider at once (issue #1707), [sliderKeyed]'s way, through
 * [onStep]; letting the key go is [onDone], as letting the finger go is. [value] is read as each key comes. Up and down
 * go on to the control above or below: Material's slider (from 1.4) takes all four arrows to change its value, so the
 * remote could never leave it. On a phone it does nothing.
 */
@Composable
fun Modifier.tvSliderKeys(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    onStep: (Float) -> Unit,
    onDone: () -> Unit,
    tv: Boolean = app.siansa.BuildConfig.TV_APP,
): Modifier {
    if (!tv) return this
    val now by androidx.compose.runtime.rememberUpdatedState(value)
    val stepTo by androidx.compose.runtime.rememberUpdatedState(onStep)
    val done by androidx.compose.runtime.rememberUpdatedState(onDone)
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    // Moved by a key that is still down: left before it goes up, the release comes to another control.
    val held = androidx.compose.runtime.remember { booleanArrayOf(false) }
    return onPreviewKeyEvent { e ->
        val leaves = sliderExit(e.key)
        if (leaves != null) {
            // The release is taken too: Material's slider would act on it.
            if (e.type == KeyEventType.KeyDown) {
                if (held[0]) {
                    held[0] = false
                    done()
                }
                focus.moveFocus(leaves)
            }
            return@onPreviewKeyEvent true
        }
        val right = when (e.key) {
            Key.DirectionRight -> true
            Key.DirectionLeft -> false
            else -> return@onPreviewKeyEvent false
        }
        when (e.type) {
            KeyEventType.KeyDown -> {
                held[0] = true
                stepTo(sliderKeyed(now, range, step, right))
            }
            KeyEventType.KeyUp -> {
                held[0] = false
                done()
            }
        }
        true
    }
}

/** As thick as the TV's own focus ring. */
private val FOCUS_RING_WIDTH = 3.dp // spacing: exact

/**
 * A row with a button at its start (Test under a login, issue #978) that the remote reaches as the whole width of the
 * page on the TV. The remote moves by distance, and on the TV's wide page a narrow button on the left counts as further
 * away than a wide control beyond it: down from the last box went past Test to Save, and up from Save past it too.
 * Here the row is what the remote stops on, OK on it does [onClick], and the button in it ([content]'s modifier, for
 * the button) shows the ring. On a phone, an ordinary row whose button is pressed as usual.
 */
@Composable
fun TvActionRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tv: Boolean = app.siansa.BuildConfig.TV_APP,
    content: @Composable androidx.compose.foundation.layout.RowScope.(button: Modifier) -> Unit,
) {
    val arrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Space.Medium)
    val middle = androidx.compose.ui.Alignment.CenterVertically
    if (!tv) {
        androidx.compose.foundation.layout.Row(modifier, horizontalArrangement = arrangement, verticalAlignment = middle) { content(Modifier) }
        return
    }
    var focused by remember { mutableStateOf(false) }
    val ring = if (focused) MaterialTheme.colorScheme.primary else Color.Transparent
    androidx.compose.foundation.layout.Row(
        modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = null, indication = null, onClick = onClick),
        horizontalArrangement = arrangement,
        verticalAlignment = middle,
    ) {
        content(Modifier.focusProperties { canFocus = false }.border(FOCUS_RING_WIDTH, ring, ButtonDefaults.shape))
    }
}
