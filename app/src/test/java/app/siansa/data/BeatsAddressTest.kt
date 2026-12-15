package app.siansa.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Issue #1737: Add keeps Siansa Beats' address by itself, and nothing else of the card. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class BeatsAddressTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun onlyTheAddressIsKept() {
        val settings = SettingsRepository(context)
        settings.save(settings.current.copy(beatsUrl = "http://old:8090", audioMuseUrl = "http://audiomuse:8000"))
        val shared = context.getSharedPreferences("connections", Context.MODE_PRIVATE)
        val keyBefore = shared.getString("beats_key", null)
        settings.setBeatsAddress("http://192.168.1.10:8090")
        assertEquals("http://192.168.1.10:8090", settings.current.beatsUrl)
        assertEquals("http://192.168.1.10:8090", shared.getString("beats_url", null))
        assertEquals(keyBefore, shared.getString("beats_key", null))
        assertEquals("http://audiomuse:8000", settings.current.audioMuseUrl)
        // Read back as a new start would.
        assertEquals("http://192.168.1.10:8090", SettingsRepository(context).current.beatsUrl)
    }
}
