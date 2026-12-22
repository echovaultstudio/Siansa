package app.siansa.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The fade under a name over a picture: clear at its top, nearly all of its own colour at its foot, smooth between. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [26, 35], application = Application::class)
class NameFadeTest {
    private val shade = Color(0xFF3A1060)

    /** The fade [height] px tall on a white picture, row by row. */
    private fun rows(height: Int): IntArray {
        val shot = Bitmap.createBitmap(4, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(shot)
        canvas.drawColor(Color.White.toArgb())
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { shader = (nameFade(shade) as ShaderBrush).createShader(Size(4f, height.toFloat())) }
        canvas.drawRect(0f, 0f, 4f, height.toFloat(), paint)
        return IntArray(height) { shot.getPixel(2, it) }
    }

    @Test fun eachRowHasAsMuchOfTheShadeAsItShould() {
        for (height in listOf(40, 173, 600)) rows(height).forEachIndexed { y, got ->
            val share = nameShade((y + 0.5f) / height)
            val want = HeroWash.mix(Color.White, shade, share)
            val say = "row $y of $height"
            assertEquals(say, want.red * 255f, android.graphics.Color.red(got).toFloat(), 2.5f)
            assertEquals(say, want.green * 255f, android.graphics.Color.green(got).toFloat(), 2.5f)
            assertEquals(say, want.blue * 255f, android.graphics.Color.blue(got).toFloat(), 2.5f)
        }
    }

    /** The fade's shape in numbers of its own: each of its seven shades and a point half way between two of them. */
    @Test fun itHasTheShapeItAlwaysHad() {
        val shape = listOf(
            0f to 0f, 0.075f to 0.04f, 0.15f to 0.08f, 0.225f to 0.165f, 0.3f to 0.25f, 0.39f to 0.375f, 0.48f to 0.5f,
            0.57f to 0.62f, 0.66f to 0.74f, 0.75f to 0.82f, 0.84f to 0.9f, 0.92f to 0.93f, 1f to 0.96f,
        )
        for ((down, share) in shape) assertEquals("at $down", share, nameShade(down), 1e-4f)
        // And drawn: how much of the white is left in the red, over which the shade's own red is 58.
        val rows = rows(1000)
        for ((down, share) in shape.drop(1).dropLast(1)) {
            assertEquals("drawn at $down", 255f - 197f * share, android.graphics.Color.red(rows[(down * 1000).toInt()]).toFloat(), 2f)
        }
    }

    @Test fun itOnlyGetsDeeper() {
        val shades = (0..1000).map { nameShade(it / 1000f) }
        assertEquals(0f, shades.first(), 0f)
        assertEquals(0.96f, shades.last(), 1e-6f)
        assertTrue(shades.zipWithNext().all { (a, b) -> b >= a })
        assertEquals(0.5f, nameShade(0.48f), 1e-6f)
    }

    @Test fun theSameShadeIsTheSameFade() = assertEquals(nameFade(shade), nameFade(Color(0xFF3A1060)))
}
