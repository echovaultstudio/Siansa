package app.siansa.data

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Settings › Theme › Song lists (issue #1771): Full to start with, and Clean is kept once chosen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class CleanSongListsSettingTest {
    private fun settings() = SettingsRepository(ApplicationProvider.getApplicationContext())

    @Test fun fullToStartWithAndCleanIsKept() {
        assertFalse(settings().state.value.cleanSongLists)
        settings().setCleanSongLists(true)
        assertTrue("Read again, Clean is still chosen", settings().state.value.cleanSongLists)
        settings().setCleanSongLists(false)
        assertFalse(settings().state.value.cleanSongLists)
    }
}
