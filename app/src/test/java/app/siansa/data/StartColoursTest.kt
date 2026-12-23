package app.siansa.data

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.siansa.ui.partsChanged
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What a new install starts with, and that a phone with Siansa on it already keeps the look it has. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class StartColoursTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun settings(user: Int = 0) = SettingsRepository(context, user)
    private fun store(user: Int = 0) = context.getSharedPreferences(UserFiles.scoped("settings", user), Context.MODE_PRIVATE)

    @Before fun nothingInstalled() {
        for (user in 0..1) store(user).edit().clear().commit()
    }

    private fun isBlack(s: AppSettings) = s.pureBlack && s.boxLight == 0
    private fun isGrey(s: AppSettings) = !s.pureBlack && s.boxLight == SCHEME_BOX_LIGHT

    @Test fun aNewInstallStartsBlackAndStaysSo() {
        assertTrue(isBlack(settings().current))
        // Set up and opened again, with other settings saved by then.
        settings().setTheme(mode = "DARK")
        store().edit().putString("nd_url", "http://server:4533").commit()
        assertTrue(isBlack(settings().current))
        assertEquals("What it starts with is what the app's own defaults say", AppSettings().startColours, settings().current.startColours)
    }

    @Test fun aPhoneThatHasSiansaKeepsItsLook() {
        // An update from a version that kept nothing about it: a server, and no colour ever chosen.
        store().edit().putString("nd_url", "http://server:4533").putString("nd_user", "max").commit()
        assertTrue(isGrey(settings().current))
        assertTrue("and the next time it's opened", isGrey(settings().current))
    }

    @Test fun whatWasChosenStays() {
        store().edit().putString("nd_url", "http://server:4533").putBoolean("pure_black", true).putInt("box_light", 7).commit()
        val before = settings().current
        assertTrue(before.pureBlack)
        assertEquals(7, before.boxLight)
        store().edit().clear().commit()
        settings().setTheme(pureBlack = false)
        assertFalse("switched off on a new install", settings().current.pureBlack)
        assertEquals(0, settings().current.boxLight)
    }

    /** A restore takes the store's settings out and puts the backup's in ([Backups]). */
    @Test fun aBackupFromBeforeBringsItsOwnLook() {
        assertTrue(isBlack(settings().current))
        val old = Backups(context, seal = { it }, open = { it }, daily = {})
        store().edit().clear().putString("nd_url", "http://server:4533").commit()
        val text = kotlinx.coroutines.runBlocking { old.create() }
        store().edit().clear().commit()
        assertTrue(isBlack(settings().current))
        old.restore(text)
        assertTrue(isGrey(settings().current))
    }

    @Test fun aLoginAddedStartsAsANewInstall() {
        store().edit().putString("nd_url", "http://server:4533").commit()
        assertTrue(isGrey(settings().current))
        assertTrue(isBlack(settings(user = 1).current))
        assertTrue("the one there was is left alone", isGrey(settings().current))
    }

    /** "Back to the scheme's own" shows only once something was changed, and puts back what the install started with. */
    @Test fun resettingThePartsGoesBackToTheStart() {
        for (start in StartColours.entries) {
            store().edit().clear().commit()
            store().edit().putString("start_colours", start.name).commit()
            val repo = settings()
            assertFalse("$start", partsChanged(repo.current))
            repo.setThemeParts(boxLight = 5)
            assertTrue("$start", partsChanged(repo.current))
            repo.setThemeParts("MATCH", repo.current.startColours.boxLight, false, "NORMAL", "FROST")
            assertFalse("$start", partsChanged(repo.current))
            assertEquals("$start", start.boxLight, settings().current.boxLight)
        }
    }
}
