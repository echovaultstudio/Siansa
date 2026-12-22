package app.siansa.ui

import android.content.Context
import androidx.compose.ui.graphics.Color
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** The covers' colours kept on the phone: one dropped (it was the server's stand-in) is gone after a restart too. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class CoverToneStoreTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val file get() = File(context.filesDir, "cover-tones-v${CoverToneStore.VERSION}.tsv")

    @After fun asItWas() {
        CoverToneStore.saveAfterMs = 5_000L
    }

    /** Waits for the write in the background, a few seconds at most. */
    private fun written(holds: (String) -> Boolean): Boolean {
        repeat(250) {
            if (file.exists() && holds(file.readText())) return true
            Thread.sleep(20)
        }
        return false
    }

    @Test fun aForgottenCoversColoursLeaveThePhoneToo() {
        CoverToneStore.saveAfterMs = 20L
        CoverToneStore.load(context)
        val colours = CoverTones(Color(0xFF8899AA), Color(0xFF223344))
        CoverToneStore.put("ar-forgotten", colours)
        CoverToneStore.put("al-stays", colours)
        assertTrue(written { "ar-forgotten" in it && "al-stays" in it })
        CoverToneStore.forget("ar-forgotten")
        assertFalse(CoverToneStore.has("ar-forgotten"))
        assertTrue(written { "ar-forgotten" !in it && "al-stays" in it })
        CoverToneStore.forget("al-stays")
    }
}
