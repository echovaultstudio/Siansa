package app.siansa.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role

/**
 * Press and hold, the same everywhere in Siansa: whatever is held answers with one short buzz as its action starts, so
 * a hold is felt to have taken and isn't mistaken for a tap that did nothing.
 *
 * - Anything tapped and held is [holdClickable] (never `combinedClickable` itself: `HoldPolicyTest` fails on it).
 * - A hold found another way (`detectTapGestures`, a drag after a long press) calls [rememberHoldBuzz]'s buzz itself.
 *
 * The buzz is the phone's own long-press one, so it follows the phone's touch-feedback setting.
 */
@Composable
fun rememberHoldBuzz(): () -> Unit {
    val haptics = LocalHapticFeedback.current
    return remember(haptics) { { haptics.performHapticFeedback(HapticFeedbackType.LongPress) } }
}

/**
 * Tapped ([onClick]) and held ([onLongClick]), with the buzz as the hold takes. With no [onLongClick] it is only
 * tapped, and nothing buzzes.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.holdClickable(
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = null,
    onLongClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val buzz = rememberHoldBuzz()
    combinedClickable(
        enabled = enabled,
        onClickLabel = onClickLabel,
        role = role,
        onLongClickLabel = onLongClickLabel,
        onLongClick = onLongClick?.let { held -> { buzz(); held() } },
        onClick = onClick,
    )
}
