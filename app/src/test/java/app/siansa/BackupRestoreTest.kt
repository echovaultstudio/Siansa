package app.siansa

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.siansa.data.Backups
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A backup with its passwords and keys, restored on another phone (issue #1735; the owner, 14 Dec 2026: "What about
 * baking up the keys", "backup can be restored on any phone"). Each phone seals what it keeps with a key of its own,
 * which never leaves it: here phone A's seal is "A:" and phone B's "B:".
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class BackupRestoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun phone(letter: String) = Backups(context, seal = { if (it.isEmpty()) "" else "$letter:$it" }, open = { it.removePrefix("$letter:") })
    private fun store(name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    private fun wipe() = listOf("settings", "connections", "library_pins").forEach { store(it).edit().clear().commit() }

    @Before fun phoneA() {
        wipe()
        store("settings").edit().putString("nd_url", "http://server:4533").putString("nd_user", "max").putString("nd_pass", "A:hunter2")
            .putBoolean("gapless", true).commit()
        store("connections").edit().putString("beats_url", "http://beats-a:8090").putString("beats_key", "A:key-of-a")
            .putString("or_key", "A:ai-key").putString("or_model", "a-model").commit()
    }

    private fun backupOfA(withSecrets: Boolean) = runBlocking { phone("A").create(withSecrets) }

    @Test fun onAnotherPhoneThePasswordsComeBackSealedForThatPhone() {
        val text = backupOfA(withSecrets = true)
        assertTrue("as they are, in a backup that's then locked", text.contains("hunter2"))
        wipe()
        // Phone B was added to Siansa Beats to fetch the backup, so it has a key of its own there.
        store("connections").edit().putString("beats_url", "http://beats-b:8090").putString("beats_key", "B:key-of-b").commit()
        // And an old token of its own for a service the backup has none for: it mustn't go to the backup's address.
        store("settings").edit().putString("lb_token", "B:an old token").commit()
        phone("B").restore(text, withSecrets = true)
        assertFalse(store("settings").contains("lb_token"))
        assertEquals("http://server:4533", store("settings").getString("nd_url", null))
        assertEquals(true, store("settings").getBoolean("gapless", false))
        assertEquals("B:hunter2", store("settings").getString("nd_pass", null))
        assertEquals("B:ai-key", store("connections").getString("or_key", null))
        assertEquals("a-model", store("connections").getString("or_model", null))
        // Its own link to Siansa Beats stays: A's key isn't B's to use.
        assertEquals("B:key-of-b", store("connections").getString("beats_key", null))
        assertEquals("http://beats-b:8090", store("connections").getString("beats_url", null))
    }

    @Test fun aPhoneWithNoLinkOfItsOwnTakesTheBackups() {
        val text = backupOfA(withSecrets = true)
        wipe()
        phone("B").restore(text, withSecrets = true)
        assertEquals("http://beats-a:8090", store("connections").getString("beats_url", null))
        assertEquals("B:key-of-a", store("connections").getString("beats_key", null))
    }

    /** A Siansa Beats with no password gives no key: the phone is linked by its address alone, and that stays. */
    @Test fun aLinkWithNoKeyIsThePhonesOwnToo() {
        val text = backupOfA(withSecrets = true)
        wipe()
        store("connections").edit().putString("beats_url", "http://beats-b:8090").commit()
        phone("B").restore(text, withSecrets = true)
        assertEquals("http://beats-b:8090", store("connections").getString("beats_url", null))
        assertFalse(store("connections").contains("beats_key"))
    }

    /** A file made by hand to say it has passwords: a file never sets one (the review of #1736). */
    @Test fun aFileCantSetAPasswordOrAKey() {
        val made = backupOfA(withSecrets = true)
        wipe()
        store("settings").edit().putString("nd_pass", "B:mine").commit()
        phone("B").restore(made)
        assertEquals("B:mine", store("settings").getString("nd_pass", null))
        assertFalse(store("connections").contains("beats_key"))
        assertFalse(store("connections").contains("or_key"))
    }

    @Test fun aBackupFileHasNoPasswordsAndLeavesThePhonesAsTheyAre() {
        val text = backupOfA(withSecrets = false)
        assertFalse(text.contains("hunter2"))
        assertFalse(text.contains("key-of-a"))
        store("settings").edit().putString("nd_pass", "A:changed since").putString("nd_url", "http://moved").commit()
        phone("A").restore(text)
        assertEquals("http://server:4533", store("settings").getString("nd_url", null))
        assertEquals("A:changed since", store("settings").getString("nd_pass", null))
    }
}
