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
    private val dailyJob = mutableListOf<Boolean>()
    private fun phone(letter: String) = Backups(
        context, seal = { if (it.isEmpty()) "" else "$letter:$it" }, open = { it.removePrefix("$letter:") }, daily = { dailyJob += it },
    )
    private fun store(name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    private fun wipe() = listOf("settings", "connections", "library_pins", "backup").forEach { store(it).edit().clear().commit() }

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

    /** Gitar's review of #1736: a phone never runs on another device's key, which goes when that device is removed. */
    @Test fun aPhoneWithNoLinkOfItsOwnIsntGivenAnothers() {
        val text = backupOfA(withSecrets = true)
        assertFalse("A's key to Siansa Beats is in no backup", text.contains("key-of-a"))
        wipe()
        phone("B").restore(text, withSecrets = true)
        assertFalse(store("connections").contains("beats_url"))
        assertFalse(store("connections").contains("beats_key"))
        assertEquals("B:ai-key", store("connections").getString("or_key", null))  // the rest of the connections came
    }

    @Test fun aLockedBackupGoesThereAndComesBackWithItsPassword() = runBlocking {
        val a = phone("A")
        a.setBeats("correct horse battery")
        assertTrue(a.beatsOn)
        assertEquals(listOf(true), dailyJob)
        var sent = ByteArray(0)
        assertTrue(a.backUpToBeats { locked, device, _, _ -> sent = locked; assertEquals(a.deviceId, device) })
        assertTrue(app.siansa.data.BackupLock.isLocked(sent))
        assertFalse(String(sent, Charsets.ISO_8859_1).contains("hunter2"))
        assertTrue(a.beatsLastAt > 0)
        assertEquals(null, a.beatsLastError)
        // Another phone, another password tried: nothing of it changes.
        wipe()
        store("settings").edit().putString("nd_url", "http://b-before").commit()
        val wrong = runCatching { phone("B").restoreLocked(sent, "correct horse batterx") }.exceptionOrNull()
        assertEquals(app.siansa.data.BackupLock.WRONG_PASSWORD, wrong?.message)
        assertEquals("http://b-before", store("settings").getString("nd_url", null))
        phone("B").restoreLocked(sent, "correct horse battery")
        assertEquals("http://server:4533", store("settings").getString("nd_url", null))
        assertEquals("B:hunter2", store("settings").getString("nd_pass", null))
    }

    @Test fun aBackupThatCouldntBeSentSaysWhyUntilOneIs() = runBlocking {
        val a = phone("A")
        a.setBeats("correct horse battery")
        assertFalse(a.backUpToBeats { _, _, _, _ -> throw java.io.IOException("Siansa Beats didn't answer") })
        assertEquals("Siansa Beats didn't answer", a.beatsLastError)
        assertEquals(0L, a.beatsLastAt)
        assertTrue(a.backUpToBeats { _, _, _, _ -> })
        assertEquals(null, a.beatsLastError)
    }

    @Test fun offForgetsThePasswordAndStopsTheDailyJob() = runBlocking {
        val a = phone("A")
        assertTrue(runCatching { a.setBeats("short") }.exceptionOrNull() is IllegalArgumentException)
        assertFalse(a.beatsOn)
        a.setBeats("correct horse battery")
        val device = a.deviceId
        a.setBeats(null)
        assertFalse(a.beatsOn)
        assertEquals("", a.beatsPassword())
        assertEquals(listOf(true, false), dailyJob)
        assertFalse("nothing is sent once it's off", a.backUpToBeats { _, _, _, _ -> error("sent") })
        assertEquals("the phone keeps its id for Siansa Beats", device, a.deviceId)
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
