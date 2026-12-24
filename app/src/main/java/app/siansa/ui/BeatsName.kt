package app.siansa.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp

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

/** Siansa Beats' logo where the servers show theirs: the S of its name, as its own logo draws it, in Siansa's amber. */
@Composable
internal fun BeatsLogo(modifier: Modifier = Modifier) {
    Icon(BeatsS, null, modifier, tint = beatsAmber())
}

internal val BeatsS: ImageVector by lazy {
    ImageVector.Builder("SiansaBeats", 24.dp, 24.dp, 24f, 24f).addPath(addPathNodes(BEATS_S), fill = SolidColor(Color.Black)).build()
}

private const val BEATS_S =
    "M12.07,22.00C17.06,22.00 20.02,19.70 20.02,15.80C20.02,12.81 18.16,11.10 13.87,10.24L12.17,9.91C9.96,9.45 9.04,8.87 " +
        "9.04,7.81C9.04,6.60 10.27,5.76 12.04,5.76C13.89,5.76 15.12,6.75 15.25,8.35H19.58C19.46,4.38 16.62,2.00 " +
        "11.97,2.00C7.42,2.00 4.35,4.43 4.35,8.03C4.35,10.86 6.29,12.73 10.08,13.51L12.07,13.91C14.39,14.39 15.39,15.03 " +
        "15.39,16.14C15.39,17.41 14.08,18.24 12.10,18.24C9.87,18.24 8.50,17.15 8.44,15.29H3.98C3.98,19.57 6.90,22.00 " +
        "12.07,22.00Z"
