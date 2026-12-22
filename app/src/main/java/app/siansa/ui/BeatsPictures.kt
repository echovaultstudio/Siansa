package app.siansa.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.siansa.data.CardNames
import app.siansa.data.PictureColours
import app.siansa.data.PictureStyle
import app.siansa.net.BeatsCovers

/*
 * The covers Siansa Beats draws for its mixes, as a row of Home shows them (its Pictures set to Siansa Beats): in the
 * row's Colour, with the mix's name on them or without (Siansa Beats 1.4; an older one's are shown as they come).
 */

/** A picture asked for at this many pixels or fewer is seen small: Siansa Beats then draws one artist, not a circle of them. */
internal const val TINY_PICTURE = 150

/** Whether the row being drawn shows [own], the cover Siansa Beats drew. */
@Composable
@ReadOnlyComposable
internal fun beatsDraws(own: String?): Boolean = own != null && LocalPictureStyle.current == PictureStyle.BEATS

/** Whether that cover has the mix's name written on it by Siansa Beats, where the card puts its name on its picture. */
@Composable
@ReadOnlyComposable
internal fun beatsNames(own: String?): Boolean = beatsDraws(own) && BeatsCovers.canName(own)

/** The cover Siansa Beats drew, without its name and in the row's colour; null where the row doesn't show it. */
@Composable
internal fun beatsCover(own: String?, songIds: List<String>, tiny: Boolean = false): String? =
    if (own == null || !beatsDraws(own)) null else BeatsCovers.drawn(own, tiny = tiny, colour = beatsColour(songIds))

/** The row's Colour as Siansa Beats is asked for it: null for the pictures' own, and for a mix whose moods aren't read yet. */
@Composable
internal fun beatsColour(songIds: List<String>): String? = when (LocalPictureColours.current) {
    PictureColours.GLOW -> "glow"
    PictureColours.MOOD -> rememberMoodPaint(songIds)?.let { colourAsked(it.first) + "-" + colourAsked(it.second) }
    else -> null
}

/** [c] as "rrggbb". */
internal fun colourAsked(c: Color): String = String.format(java.util.Locale.ROOT, "%06x", c.toArgb() and 0xFFFFFF)

/** The row's Names as a picture takes it: true on it, false nowhere on it, null as the picture does by itself. */
@Composable
@ReadOnlyComposable
internal fun namesOnPicture(): Boolean? = when (LocalCardNames.current) {
    CardNames.UNDER -> false
    CardNames.ON -> true
    CardNames.AUTO -> null
}

/** A picture with [title] written on it ([written]) says it to TalkBack: no words here do. */
internal fun Modifier.saysName(title: String, written: Boolean): Modifier = if (written) semantics { contentDescription = title } else this
