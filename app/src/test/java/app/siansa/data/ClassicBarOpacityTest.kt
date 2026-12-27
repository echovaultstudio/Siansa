package app.siansa.data

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** How see-through the classic bar is: a little at first, kept when set, held between solid and clear. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ClassicBarOpacityTest {
    @org.junit.Before fun before() = installedBefore()

    private fun settings() = SettingsRepository(ApplicationProvider.getApplicationContext())

    @Test fun aLittleSeeThroughAtFirstAndKeptWhenSet() {
        assertEquals(CLASSIC_GLASS_DEFAULT, settings().state.value.classicGlass)
        assertEquals(10, CLASSIC_GLASS_DEFAULT)
        settings().setClassicGlass(0)
        assertEquals(0, settings().state.value.classicGlass)
        settings().setClassicGlass(60)
        assertEquals(60, settings().state.value.classicGlass)
    }

    @Test fun heldBetweenSolidAndClear() {
        settings().setClassicGlass(250)
        assertEquals(100, settings().state.value.classicGlass)
        settings().setClassicGlass(-5)
        assertEquals(0, settings().state.value.classicGlass)
    }

    /** The floating bar's own opacity is another setting: neither moves the other. */
    @Test fun apartFromTheFloatingBars() {
        settings().setClassicGlass(40)
        assertEquals(FLOATING_GLASS_DEFAULT, settings().state.value.floatingGlass)
        settings().setFloatingGlass(80)
        assertEquals(40, settings().state.value.classicGlass)
    }
}
