package app.siansa.ui

import androidx.compose.foundation.Image
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import app.siansa.R
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString

/** The name whose S is drawn in Siansa's amber, as in its logo. */
private const val BEATS_NAME = "Siansa Beats"

/**
 * [text] with the S of each "Siansa Beats" in it in [amber], as in Siansa Beats' logo. Found whatever the case, so an uppercase group
 * heading ("SIANSA BEATS") has it too; the rest of the text is left as it is.
 */
internal fun beatsNamed(text: String, amber: Color): AnnotatedString {
    if (!text.contains(BEATS_NAME, ignoreCase = true)) return AnnotatedString(text)
    return buildAnnotatedString {
        var from = 0
        while (true) {
            val at = text.indexOf(BEATS_NAME, from, ignoreCase = true)
            if (at < 0) break
            append(text.substring(from, at))
            pushStyle(SpanStyle(color = amber))
            append(text[at])
            pop()
            from = at + 1
        }
        append(text.substring(from))
    }
}

/** [text] with Siansa Beats' S in amber: the logo's amber on a dark page, its deeper amber on a light one, to be read. */
@Composable
internal fun beatsNamed(text: String): AnnotatedString = beatsNamed(text, beatsAmber())

/** Siansa's amber for the S, readable on the page's background: [Brand.Amber] on dark, [Brand.AmberDeep] on light. */
@Composable
internal fun beatsAmber(): Color = if (MaterialTheme.colorScheme.background.luminance() < DARK_BELOW) Brand.Amber else Brand.AmberDeep

private const val DARK_BELOW = 0.5f

/** Siansa Beats' own icon where the servers show their logos: round, in its own colours on any page. */
@Composable
internal fun BeatsLogo(modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.beats_icon), null, modifier)
}
