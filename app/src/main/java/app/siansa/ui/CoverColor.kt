package app.siansa.ui

import androidx.compose.animation.Animatable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * The cover's main colour (for page backgrounds), toned down so white text stays readable. The same colour Play is
 * worked out from ([CoverTones.main]). Known in the page's first frame when the cover has been seen before (its colours
 * are kept on the phone, [CoverToneStore]); otherwise the theme's grey until the cover is read, then its colour at once. It fades only from
 * one cover's colour to another's (now playing's next song), never in from the grey a page started with.
 */
@Composable
fun rememberCoverColor(coverId: String?): Color {
    val fallback = MaterialTheme.colorScheme.surfaceVariant
    val main = rememberCoverTarget(coverId)?.takeIf { it != Color.Unspecified }
    return rememberSettledColour(CoverPaint.page(main ?: fallback), known = main != null)
}

/**
 * [target] as a page shows it. Until a [known] colour has been shown, it's taken at once: a page whose cover was still
 * loading (or unknown in its first frame) never fades in from the grey it started with (issue #1622). After that, one colour fades
 * into the next (now playing's next song).
 */
@Composable
internal fun rememberSettledColour(target: Color, known: Boolean): Color {
    var shown by remember { mutableStateOf(known) }
    val fade = remember { Animatable(target) }
    LaunchedEffect(target) {
        if (!shown) {
            fade.snapTo(target)
            if (known) shown = true
        } else {
            fade.animateTo(target, Motion.slow())
        }
    }
    return if (shown) fade.value else target
}

/**
 * The cover's main colour ([CoverTones.main]), not fading: null while it's being read, [Color.Unspecified] for a cover
 * that gave none. What a page's colours are worked out from, once, so they don't change while the page is open.
 */
@Composable
internal fun rememberCoverTarget(coverId: String?): Color? = rememberCoverTones(coverId)?.main

/** A colour's brightness as the eye sees it, 0 to 1, from its sRGB channels. */
internal fun lightness(c: Color): Float = 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue

/** The page's colour at the bottom of now playing: the cover colour, deeper still (#717). */
fun pageBottomColor(pageTint: Color): Color = CoverPaint.playerFoot(pageTint)

/**
 * The three lights of a page's background on Aura ([pageAura]): its cover's ([coverId]) or its own [tones], or shades of
 * its [colour] while the cover is being read or with neither. They come in and change as the page's one colour does.
 */
@Composable
internal fun rememberPageAura(coverId: String?, tones: CoverTones?, colour: Color): List<Color> {
    val own = tones ?: rememberCoverTones(coverId)
    val main = own?.main?.takeIf { it != Color.Unspecified }
    val lights = remember(own, main, if (main == null) colour else null) { CoverPaint.cardAura(main ?: colour, if (main == null) emptyList() else own.others, CardStrength.FULL) }
    val shown = lights.map { rememberSettledColour(it, known = main != null) }
    return remember(shown[0], shown[1], shown[2]) { shown }
}
