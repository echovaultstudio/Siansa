package app.siansa.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

/** The photo itself: kept as its middle square, turned by Rotate's quarter turns, and bad input refused. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class PhotoTurningTest {
    /** A landscape JPEG: blue on top, green below. */
    private fun landscape(): ByteArray {
        val bitmap = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(Color.BLUE)
            drawRect(0f, 150f, 400f, 300f, Paint().apply { color = Color.GREEN })
        }
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray()
    }

    private fun decode(photo: String): Bitmap = Base64.decode(photo, Base64.DEFAULT).let { BitmapFactory.decodeByteArray(it, 0, it.size) }

    private fun isGreen(c: Int) = Color.green(c) > 150 && Color.blue(c) < 100
    private fun isBlue(c: Int) = Color.blue(c) > 150 && Color.green(c) < 100

    @Test fun aPhotoIsKeptAsASmallSquareTheRightWayUp() {
        val kept = decode(photoForPicture(landscape()).also { assertNotNull(it) }!!)
        assertEquals(PictureLook.PHOTO_SIDE, kept.width)
        assertEquals(PictureLook.PHOTO_SIDE, kept.height)
        val mid = PictureLook.PHOTO_SIDE / 2
        assertEquals("blue stays on top", true, isBlue(kept.getPixel(mid, 10)))
        assertEquals("green stays below", true, isGreen(kept.getPixel(mid, PictureLook.PHOTO_SIDE - 10)))
    }

    @Test fun aQuarterTurnMovesTheTopToTheRight() {
        val kept = photoForPicture(landscape())!!
        val turned = decode(photoTurned(kept, 1)!!)
        val mid = PictureLook.PHOTO_SIDE / 2
        assertEquals("the blue top is now on the right", true, isBlue(turned.getPixel(PictureLook.PHOTO_SIDE - 10, mid)))
        assertEquals("the green bottom is now on the left", true, isGreen(turned.getPixel(10, mid)))
    }

    @Test fun aFullTurnLeavesThePhotoAsItWas() {
        val kept = photoForPicture(landscape())!!
        assertEquals(kept, photoTurned(kept, 4))
        assertEquals(kept, photoTurned(kept, 0))
    }

    @Test fun somethingThatIsntAPhotoIsRefused() {
        assertNull(photoForPicture(byteArrayOf(1, 2, 3)))
        assertNull(photoTurned("not a photo!!", 1))
        assertNull(photoTurned("bm90IGEgcGhvdG8=", 1))
    }
}
