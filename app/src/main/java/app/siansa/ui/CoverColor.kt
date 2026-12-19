package app.siansa.ui

import androidx.compose.animation.Animatable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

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
    return rememberSettledColour(coverTone(main ?: fallback), known = main != null)
}

/**
 * [target] as a page shows it. Until a [known] colour has been shown, it's taken at once: a page whose cover was still
 * loading (or unknown in its first frame) never fades in from the grey it started with (issue #1622; the owner, 9 Dec:
 * "play button and background colours flash and change colours when switching pages"). After that, one colour fades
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
            fade.animateTo(target, tween(350))
        }
    }
    return if (shown) fade.value else target
}

/** A cover's main colour as a page is painted in it: toned down so white text stays readable. */
internal fun coverTone(main: Color): Color = lerp(main, Color.Black, 0.35f)

/**
 * The cover's main colour ([CoverTones.main]), not fading: null while it's being read, [Color.Unspecified] for a cover
 * that gave none. What a page's colours are worked out from, once, so they don't change while the page is open.
 */
@Composable
internal fun rememberCoverTarget(coverId: String?): Color? = rememberCoverTones(coverId)?.main

/** A colour's brightness as the eye sees it, 0 to 1, from its sRGB channels. */
internal fun lightness(c: Color): Float = 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue

/** The page's colour at the bottom of now playing: the cover colour, deeper still (#717). */
fun pageBottomColor(pageTint: Color): Color = lerp(pageTint.copy(alpha = 1f), Color.Black, 0.8f)

