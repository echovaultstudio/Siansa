package app.siansa.data

import android.app.Application
import android.content.Context
import app.siansa.net.EmbyApi
import app.siansa.net.EmbyLogins
import app.siansa.net.SourceKind
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A login on the phone: its password and keys are kept encrypted, and are there again after a restart. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SavedLoginTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Before fun start() = TestKeyStore.install()

    @After fun stop() = TestKeyStore.uninstall()

    private val login = AppSettings(
        navidromeUrl = "http://192.168.1.10:4533", navidromeUser = "listener", navidromePassword = "sésame 🎵",
        navidromeApiKey = "key-1", proxyUser = "door", proxyPassword = "door-pass",
        audiobookshelfToken = "book-token", audioMusePassword = "muse-pass", aiKey = "ai-key",
    )

    /** Every settings store on the phone, as it's written there. */
    private fun written() = (UserFiles.PREFS.map { UserFiles.scoped(it, Users.active) } + "connections").distinct()
        .joinToString { context.getSharedPreferences(it, Context.MODE_PRIVATE).all.toString() }

    @Test fun aLoginIsThereAgainAfterARestart() {
        SettingsRepository(context).save(login)
        val again = SettingsRepository(context).current
        assertEquals(login.navidromeUrl, again.navidromeUrl)
        assertEquals(login.navidromeUser, again.navidromeUser)
        assertEquals(login.navidromePassword, again.navidromePassword)
        assertEquals(login.navidromeApiKey, again.navidromeApiKey)
        assertEquals(login.proxyPassword, again.proxyPassword)
        assertEquals(login.audiobookshelfToken, again.audiobookshelfToken)
        assertEquals(login.audioMusePassword, again.audioMusePassword)
        assertEquals(login.aiKey, again.aiKey)
        assertTrue(again.navidromeReady)
    }

    @Test fun noPasswordOrKeyIsWrittenAsItIs() {
        SettingsRepository(context).save(login)
        EmbyLogins.remember(context, EmbyApi.Login("a", "u", "emby-token"))
        val written = written()
        assertTrue("the login itself is there: $written", "listener" in written)
        for (secret in listOf(login.navidromePassword, "key-1", "door-pass", "book-token", "muse-pass", "ai-key", "emby-token")) {
            assertFalse("$secret is readable in $written", secret in written)
        }
    }

    /** A phone can lose the key the passwords are locked with. Siansa then asks for them, and keeps the rest. */
    @Test fun aLostKeyOnlyLosesThePasswords() {
        SettingsRepository(context).save(login)
        EmbyLogins.remember(context, EmbyApi.Login("a", "u", "emby-token"))
        assertEquals("emby-token", EmbyLogins.recall(context)?.token)
        TestKeyStore.forgetKeys()
        val again = SettingsRepository(context).current
        assertEquals(login.navidromeUrl, again.navidromeUrl)
        assertEquals("listener", again.navidromeUser)
        assertEquals("", again.navidromePassword)
        assertFalse(again.navidromeReady)
        assertNull("asked for again, not sent empty", EmbyLogins.recall(context))
        // Typed again, it's kept as before.
        SettingsRepository(context).save(again.copy(navidromePassword = "sesame"))
        assertEquals("sesame", SettingsRepository(context).current.navidromePassword)
    }

    @Test fun aPasswordTakenOutIsGone() {
        val settings = SettingsRepository(context)
        settings.save(login)
        settings.save(settings.current.copy(navidromePassword = "", navidromeApiKey = ""))
        assertEquals("", SettingsRepository(context).current.navidromePassword)
        assertFalse(SettingsRepository(context).current.navidromeReady)
    }

    @Test fun theSamePasswordNeverLooksTheSameTwice() {
        val one = SecretBox.encrypt("sesame")
        val two = SecretBox.encrypt("sesame")
        assertNotEquals(one, two)
        assertEquals("sesame", SecretBox.decrypt(one))
        assertEquals("sesame", SecretBox.decrypt(two))
        assertEquals("", SecretBox.encrypt(""))
    }

    @Test fun somethingChangedOrCutShortReadsAsNoPassword() {
        val sealed = SecretBox.encrypt("sesame")
        val changed = (if (sealed[20] == 'A') 'B' else 'A').let { sealed.replaceRange(20, 21, it.toString()) }
        for (broken in listOf(changed, sealed.take(8), "not sealed at all", "")) assertEquals("", SecretBox.decrypt(broken))
    }

    @Test fun eachLoginKeepsItsOwnPassword() {
        SettingsRepository(context).save(login)
        val other = Users.add(context) { id ->
            SettingsRepository(context, id).save(AppSettings(SourceKind.JELLYFIN, "http://192.168.1.11:8096", "kids", "other"))
        }
        assertEquals("other", SettingsRepository(context, other).current.navidromePassword)
        assertEquals(login.navidromePassword, SettingsRepository(context).current.navidromePassword)
    }
}
