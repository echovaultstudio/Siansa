package app.siansa.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import app.siansa.log.AppLog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Now playing's colours from the cover (issue #970): [controls] for the seek bar and the Play button, [text] for the
 * device name under them (text needs more contrast), and [onControls] for the play symbol on the button.
 */
data class DynamicColours(val controls: Color, val text: Color, val onControls: Color)

/**
 * Now playing's colours from [coverId]'s cover (issue #970) while [on]; null when off, before the cover has been
 * looked at, or for a cover without a colour of its own. They fade from song to song.
 *
 * On a page ([backdrop] given, issue #1028), they stand out from that page's colour instead of now playing's blurred
 * cover; [where] names the page in the log. The cover's colours come from [rememberCoverTones]: kept on the phone, so a
 * page or song seen before has them in its first frame.
 */
@Composable
fun rememberDynamicColours(
    coverId: String?,
    on: Boolean,
    backdrop: Color? = null,
    where: String = "Now playing",
    /** Something the colours depend on isn't known yet (a page's header colour): nothing is worked out until it is. */
    waiting: Boolean = false,
    /** What shows until the colours are known, in place of the theme's. */
    until: DynamicColours? = null,
): DynamicColours? {
    val tones = rememberCoverTones(if (on) coverId else null)
    val known = tones.takeIf { !waiting }
    val colours = remember(known, backdrop) {
        known?.let { t -> t.seed?.let { CoverPaint.play(it, backdrop ?: playerBackdrop(t.average)) } }
    }
    // Once per cover, not on every frame of a page colour fading in.
    LaunchedEffect(colours) {
        if (colours != null) AppLog.d("Colours", "$where in the cover's colours: controls ${hex(colours.controls)}, text ${hex(colours.text)}")
    }
    // While the next cover is read, the last song's colours stay, so the theme's doesn't flash in between; a cover that
    // couldn't be read gives the theme's.
    var last by remember { mutableStateOf<DynamicColours?>(null) }
    androidx.compose.runtime.SideEffect { if (known != null) last = colours }
    if (!on) return null
    // Known in the first frame (kept on the phone), they're drawn at once: the fade only runs from one cover's colours
    // to another's, or from [until] for a cover read while the page is open.
    val target = (if (known != null) colours else last ?: until) ?: return null
    val controls by animateColorAsState(target.controls, Motion.slow(), label = "dynamicControls")
    val text by animateColorAsState(target.text, Motion.slow(), label = "dynamicText")
    return DynamicColours(controls, text, target.onControls)
}


/** The page's colours for its Play button only (Dynamic colours), set by the page around its content. */
val LocalPlayColours = androidx.compose.runtime.staticCompositionLocalOf<DynamicColours?> { null }

/**
 * A page's colours from [coverId]'s cover on a page of [backdrop], with Style's Dynamic colours on; null when off.
 * [tint] is the colour the page's header is painted in ([rememberCoverColor]): Play keeps to its family.
 */
@Composable
fun rememberPageColours(
    coverId: String?,
    backdrop: Color,
    where: String,
    tint: Color? = null,
    /** The page's picture isn't known yet (an artist's photo being looked up): Play waits in silver, never the theme's amber. */
    pending: Boolean = false,
): DynamicColours? {
    val on = LocalGraph.current.settings.state.collectAsStateWithLifecycle().value.dynamicColours
    val surface = MaterialTheme.colorScheme.surface
    val grey = MaterialTheme.colorScheme.surfaceVariant
    val silver = remember(surface, grey) { CoverPaint.play(grey, pageBackdrop(surface, CoverPaint.page(grey))) }
    if (on && pending && coverId == null) return silver
    if (tint == null) return rememberDynamicColours(coverId, on && coverId != null, backdrop, where)
    // A page with a painted header: its colours are worked out once, from the header's colour as it will be, not from
    // each shade it fades through (Play was blue while the header was still grey, then turned to
    // the header's family). Until the cover has been looked at, Play is the silver a page without a colour has, and
    // fades to its colour once, with the header.
    val main = rememberCoverTarget(coverId)
    val settled = main?.takeIf { it != Color.Unspecified }?.let { CoverPaint.page(it) }
    return rememberDynamicColours(
        coverId, on && coverId != null,
        backdrop = pageBackdrop(surface, settled ?: CoverPaint.page(grey)),
        where = where,
        waiting = main == null,
        until = silver,
    )
}

/**
 * The colour behind a page's buttons: its cover colour ([rememberCoverColor]) runs down into the page, mostly faded
 * by where the buttons are.
 */
fun pageBackdrop(surface: Color, page: Color): Color = lerp(surface, page.copy(alpha = 1f), PAGE_TINT)

/**
 * What's behind the controls for a cover of [average] colour: now playing draws the cover blurred at 85% over black,
 * under black at about 45% where the controls are.
 */
internal fun playerBackdrop(average: Color): Color = lerp(Color.Black, average, 0.85f * 0.55f)

/** How much of the cover colour is left behind a page's buttons. */
private const val PAGE_TINT = 0.3f

private fun hex(c: Color) = "#%06X".format(0xFFFFFF and (((c.red * 255).toInt() shl 16) or ((c.green * 255).toInt() shl 8) or (c.blue * 255).toInt()))

