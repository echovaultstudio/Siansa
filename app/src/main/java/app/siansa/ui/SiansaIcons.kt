package app.siansa.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Siansa's own icons, drawn like Material's rounded ones (24 dp, tinted where they're used). */
object SiansaIcons {
    /**
     * A turntable from above, for DJ mixes (issue #916): the deck, the record with its spindle, and the tone arm resting
     * on the record's edge. Material has no turntable.
     */
    val Turntable: ImageVector by lazy {
        ImageVector.Builder(name = "Siansa.Turntable", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
            val line = SolidColor(Color.Black)
            // The deck: a rounded square.
            path(stroke = line, strokeLineWidth = 2f, strokeLineJoin = StrokeJoin.Round) {
                moveTo(6f, 3f)
                lineTo(18f, 3f)
                arcTo(3f, 3f, 0f, false, true, 21f, 6f)
                lineTo(21f, 18f)
                arcTo(3f, 3f, 0f, false, true, 18f, 21f)
                lineTo(6f, 21f)
                arcTo(3f, 3f, 0f, false, true, 3f, 18f)
                lineTo(3f, 6f)
                arcTo(3f, 3f, 0f, false, true, 6f, 3f)
                close()
            }
            // The record.
            path(stroke = line, strokeLineWidth = 2f) {
                moveTo(5.5f, 12.5f)
                arcTo(5f, 5f, 0f, true, true, 15.5f, 12.5f)
                arcTo(5f, 5f, 0f, true, true, 5.5f, 12.5f)
                close()
            }
            // Its spindle.
            path(fill = line) {
                moveTo(9.3f, 12.5f)
                arcTo(1.2f, 1.2f, 0f, true, true, 11.7f, 12.5f)
                arcTo(1.2f, 1.2f, 0f, true, true, 9.3f, 12.5f)
                close()
            }
            // The tone arm, from its pivot in the corner down onto the record's edge.
            path(stroke = line, strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(17.8f, 6.2f)
                lineTo(17.8f, 13f)
                lineTo(14.4f, 15.6f)
            }
            path(fill = line) {
                moveTo(16.6f, 6.2f)
                arcTo(1.2f, 1.2f, 0f, true, true, 19f, 6.2f)
                arcTo(1.2f, 1.2f, 0f, true, true, 16.6f, 6.2f)
                close()
            }
        }.build()
    }

    /**
     * An artist on air, for the Radio button on an artist's page (#1756): the artist's head and shoulders with radio
     * waves on both sides, so it reads as this artist's radio and not as internet radio stations.
     */
    val ArtistRadio: ImageVector by lazy {
        ImageVector.Builder(name = "Siansa.ArtistRadio", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
            val line = SolidColor(Color.Black)
            fun stroked(block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit) =
                path(stroke = line, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round, pathBuilder = block)
            // The head.
            stroked {
                moveTo(8.8f, 9f)
                arcTo(3.2f, 3.2f, 0f, true, true, 15.2f, 9f)
                arcTo(3.2f, 3.2f, 0f, true, true, 8.8f, 9f)
                close()
            }
            // The shoulders.
            stroked {
                moveTo(6.8f, 20f)
                curveToRelative(0f, -3.1f, 2.3f, -5.2f, 5.2f, -5.2f)
                reflectiveCurveToRelative(5.2f, 2.1f, 5.2f, 5.2f)
            }
            // The near waves, one each side of the head.
            stroked {
                moveTo(6.2f, 4.6f)
                arcToRelative(7.6f, 7.6f, 0f, false, false, 0f, 8.8f)
                moveTo(17.8f, 4.6f)
                arcToRelative(7.6f, 7.6f, 0f, false, true, 0f, 8.8f)
            }
            // The far waves.
            stroked {
                moveTo(3.3f, 2.6f)
                arcToRelative(11f, 11f, 0f, false, false, 0f, 12.8f)
                moveTo(20.7f, 2.6f)
                arcToRelative(11f, 11f, 0f, false, true, 0f, 12.8f)
            }
        }.build()
    }

    /**
     * Three upright faders, as on a mixing desk, for the mix controls on a vibe's page. Material's sliders lie flat, and
     * read as settings.
     */
    val Faders: ImageVector by lazy {
        ImageVector.Builder(name = "Siansa.Faders", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
            val line = SolidColor(Color.Black)
            // Each one: where it stands, and how far down its knob is.
            listOf(5f to 15f, 12f to 8f, 19f to 13f).forEach { (x, y) ->
                path(stroke = line, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) {
                    moveTo(x, 4f)
                    lineTo(x, 20f)
                }
                path(fill = line) {
                    moveTo(x - 2.6f, y)
                    arcTo(2.6f, 2.6f, 0f, true, true, x + 2.6f, y)
                    arcTo(2.6f, 2.6f, 0f, true, true, x - 2.6f, y)
                    close()
                }
            }
        }.build()
    }
}
