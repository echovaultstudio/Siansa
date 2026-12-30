package app.siansa.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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

    /** What asks Siansa Beats again when its address or key changes must never see the new address with the old key. */
    @Test fun anotherServersAddressForgetsTheOldKey() {
        val shared = context.getSharedPreferences("connections", Context.MODE_PRIVATE)
        val settings = withKey("http://old:8090")
        val seen = mutableListOf<Pair<String, String>>()
        val watching = CoroutineScope(Dispatchers.Unconfined).launch { settings.state.collect { seen += it.beatsUrl to it.beatsKey } }
        settings.setBeatsAddress("http://192.168.1.10:8090")
        watching.cancel()
        assertEquals(listOf("http://old:8090" to "old-key", "http://192.168.1.10:8090" to ""), seen)
        assertEquals("", shared.getString("beats_key", null))
        assertEquals("", SettingsRepository(context).current.beatsKey)
    }

    @Test fun anotherPortOrSchemeIsAnotherServer() {
        for (other in listOf("http://old:8091", "https://old:8090")) {
            val settings = withKey("http://old:8090")
            settings.setBeatsAddress(other)
            assertEquals(other, "", settings.current.beatsKey)
        }
    }

    @Test fun theSameServerWrittenAnotherWayKeepsTheKey() {
        val settings = withKey("http://old:8090")
        settings.setBeatsAddress("http://OLD:8090/")
        assertEquals("old-key", settings.current.beatsKey)
    }

    private fun withKey(url: String): SettingsRepository {
        TestKeyStore.install()
        return SettingsRepository(context).also { it.save(it.current.copy(beatsUrl = url, beatsKey = "old-key")) }
    }
}
