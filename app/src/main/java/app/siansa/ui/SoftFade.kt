package app.siansa.ui

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

/** The grain laid over a page's fades, so a dark one shows no stripes ([fadeGrain], [pageWash], [GlassWash]). */
internal object SoftFade {
    /** How strong the grain is at most, of 255: about one and a half shades either way. */
    const val GRAIN = 5
    private const val GRAIN_SIZE = 128

    /** Black and white specks, nearly see-through, the same every time (a fixed seed) so a picture of a page doesn't change. */
    val grain: ImageBitmap by lazy {
        val random = java.util.Random(7)
        val pixels = IntArray(GRAIN_SIZE * GRAIN_SIZE) {
            val alpha = random.nextInt(GRAIN + 1)
            (alpha shl 24) or (if (random.nextBoolean()) 0xFFFFFF else 0x000000)
        }
        android.graphics.Bitmap.createBitmap(pixels, GRAIN_SIZE, GRAIN_SIZE, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
    }
}
