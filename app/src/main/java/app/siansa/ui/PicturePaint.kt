package app.siansa.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import app.siansa.AppGraph
import app.siansa.data.PictureColours
import app.siansa.log.AppLog
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * The colours a card's picture is painted in:
 * two bright ones ([first], [second]) for its light, and [deep], a dark shade of the first, for its ground and for the
 * fade under a name, instead of black.
 */
data class PicturePaint(val first: Color, val second: Color, val deep: Color, val energy: Float = 0.5f) {
    companion object {
        /** From any two colours: each made bright enough ([lift]), the ground a deep shade of the first. */
        fun of(a: Color, b: Color, lifted: Boolean = true): PicturePaint {
            val one = if (lifted) lift(a) else a
            val two = if (lifted) lift(b) else b
            return PicturePaint(one, two, deep(one))
        }
    }
}

/** Where the cards being drawn take their colour from: Home's Colour, or their row's own. */
val LocalPictureColours = androidx.compose.runtime.compositionLocalOf { PictureColours.COVERS }

/** A colour made bright enough for a card's light; a grey one (a black and white cover) turns a cool silver. */
internal fun lift(c: Color): Color = CoverPaint.bright(c)

/** A deep shade of [c] (the same colour, dark), for a picture's ground and a name's fade. */
internal fun deep(c: Color): Color = CoverPaint.ground(c)

/** A swatch of [colours]: two shades of a cover's colour, a wheel of colours for Glow, and a colour going dark for Fade. */
internal fun swatchOf(colours: PictureColours): List<Color> = when (colours.now) {
    PictureColours.GLOW -> listOf(Color(0xFF8E5BD0), Color(0xFF2C9C96), Color(0xFFCC5A45))
    PictureColours.FADE -> listOf(Color(0xFF3A8FB0), Color(0xFF07151E))
    else -> listOf(Color(0xFF3A8FB0), Color(0xFF17405A))
}

/** [c] as hue (0 to 360), saturation and lightness (0 to 1). */
internal fun hsl(c: Color): Triple<Float, Float, Float> {
    val hi = max(c.red, max(c.green, c.blue))
    val lo = min(c.red, min(c.green, c.blue))
    val l = (hi + lo) / 2f
    val d = hi - lo
    val s = if (d == 0f) 0f else d / (1f - abs(2f * l - 1f))
    return Triple(hue(c), s.coerceIn(0f, 1f), l)
}

internal fun hslColor(h: Float, s: Float, l: Float): Color {
    val c = (1f - abs(2f * l - 1f)) * s
    val x = c * (1f - abs((h / 60f).mod(2f) - 1f))
    val m = l - c / 2f
    val (r, g, b) = when ((h.mod(360f) / 60f).toInt()) {
        0 -> Triple(c, x, 0f)
        1 -> Triple(x, c, 0f)
        2 -> Triple(0f, c, x)
        3 -> Triple(0f, x, c)
        4 -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color((r + m).coerceIn(0f, 1f), (g + m).coerceIn(0f, 1f), (b + m).coerceIn(0f, 1f))
}

