package app.siansa.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Shader
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ShaderBrush

internal object Try {
    const val THIN = 40
    const val SHADE = 12
    const val BITMAP = false
    const val NAME_SOLID = false
}

private const val ROWS = 256

/** Black, as see-through down its [height] as [alpha] says, from a small picture instead of a gradient. */
internal fun maskShader(height: Float, alpha: (Float) -> Float): Shader {
    val rows = IntArray(ROWS) { ((alpha(it / (ROWS - 1f)).coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl 24) }
    val bitmap = Bitmap.createBitmap(rows, 1, ROWS, Bitmap.Config.ARGB_8888)
    return BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
        if (android.os.Build.VERSION.SDK_INT >= 33) filterMode = BitmapShader.FILTER_MODE_LINEAR
        setLocalMatrix(Matrix().apply { setScale(1f, height / ROWS) })
    }
}

internal class MaskBrush(private val alpha: (Float) -> Float) : ShaderBrush() {
    override fun createShader(size: Size): Shader = maskShader(size.height, alpha)
}
