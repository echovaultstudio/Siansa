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

    @Test fun itOnlyGetsDeeper() {
        val shades = (0..1000).map { nameShade(it / 1000f) }
        assertEquals(0f, shades.first(), 0f)
        assertEquals(0.96f, shades.last(), 1e-6f)
        assertTrue(shades.zipWithNext().all { (a, b) -> b >= a })
        assertEquals(0.5f, nameShade(0.48f), 1e-6f)
    }

    @Test fun theSameShadeIsTheSameFade() = assertEquals(nameFade(shade), nameFade(Color(0xFF3A1060)))
}
