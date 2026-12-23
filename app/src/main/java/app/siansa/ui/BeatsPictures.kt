package app.siansa.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import app.siansa.data.CardNames
import app.siansa.data.PictureStyle
import app.siansa.net.BeatsCovers

/*
 * The covers Siansa Beats draws for its mixes, as a row of them shows them (Home's, unless its Pictures say otherwise, and
 * the Portal's): only their pictures, on the card's own colour and with its name as the app writes it (Siansa Beats 1.4;
 * an older one's are shown as they come).
 */

/** A picture asked for at this many pixels or fewer is seen small: Siansa Beats then draws one artist, not a circle of them. */
internal const val TINY_PICTURE = 150

/** Whether the row being drawn shows [own], the cover Siansa Beats drew. */
@Composable
@ReadOnlyComposable
internal fun beatsDraws(own: String?): Boolean = own != null && LocalPictureStyle.current == PictureStyle.BEATS

/** Whether that cover has the mix's name on it in Siansa Beats' large letters ([BeatsName]), where the card puts its name on its picture. */
@Composable
@ReadOnlyComposable
internal fun beatsNames(own: String?): Boolean = beatsDraws(own) && BeatsCovers.canName(own)

/**
 * The cover Siansa Beats drew, without its name; null where the row doesn't show it. A [tiny] one is the one album seen
 * there; a group of artists is the same cover at any size, as the app takes the artist in its middle out of it.
 */
@Composable
@ReadOnlyComposable
internal fun beatsCover(own: String?, tiny: Boolean = false): String? =
    if (own == null || !beatsDraws(own)) null else if (tiny && !beatsDiscs(own)) BeatsCovers.tiny(own) else own

/** The row's Names as a picture takes it: true on it, false nowhere on it, null as the picture does by itself. */
@Composable
@ReadOnlyComposable
internal fun namesOnPicture(): Boolean? = when (LocalCardNames.current) {
    CardNames.UNDER -> false
    CardNames.ON -> true
    CardNames.AUTO -> null
}

/**
 * Draws [content], a row of [mixes] Siansa Beats made, as such a row comes: with the covers it drew, the names on them.
 * A picture or a place for the names chosen for the row under its cog is kept, and so is a row whose mixes have no cover
 * of its own (an older Siansa Beats).
 */
@Composable
internal fun BeatsPictures(mixes: List<CrateRecord>, content: @Composable () -> Unit) = BeatsPictures(drawn = mixes.any { it.own != null }, content)

/** The same for any row, [drawn] where what's in it has covers Siansa Beats drew (On this day's). */
@Composable
internal fun BeatsPictures(drawn: Boolean, content: @Composable () -> Unit) {
    val style = LocalPictureStyle.current.shown(beats = drawn)
    val names = LocalCardNames.current.shown(style)
    CompositionLocalProvider(LocalPictureStyle provides style, LocalCardNames provides names, LocalCrateNamesOnCover provides (names == CardNames.ON), content = content)
}

/** [given] as cards whose page shows the picture they have here: noted ([MixPictures]) as each is opened or played. */
@Composable
internal fun notedMixes(given: List<CrateRecord>): List<CrateRecord> {
    val style = LocalPictureStyle.current
    val named = LocalCardNames.current != CardNames.UNDER
    return remember(given, style, named) {
        given.map { m ->
            m.copy(onOpen = { MixPictures.note(m.key, style, m.own, named); m.onOpen() },
                onPlay = m.onPlay?.let { play -> { MixPictures.note(m.key, style, m.own, named); play() } })
        }
    }
}
