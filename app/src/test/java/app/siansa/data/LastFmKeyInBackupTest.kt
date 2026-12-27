package app.siansa.data

import android.app.Application
import android.content.Context
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The Last.fm API key: in no backup file, in a locked backup as it is, and still read from the backups that had it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LastFmKeyInBackupTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val backups = Backups(context, seal = { "sealed:$it" }, open = { it.removePrefix("sealed:") }, daily = { })
    private val settings = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val password = "a backup password"

    private fun set(vararg values: Pair<String, String>) = settings.edit().clear().apply { values.forEach { (key, value) -> putString(key, value) } }.commit()
    private fun saved(key: String) = settings.getString(key, "")
    private fun make(withSecrets: Boolean = false) = runBlocking { backups.create(withSecrets) }
    private fun restoreLocked(text: String) = runBlocking { backups.restoreLocked(BackupLock.lock(text, password), password) }

    /** A backup as Siansa made it while the key was saved among the settings. */
    private fun earlier(key: String, secrets: String = "") = """{"app":"siansa","format":1,"createdAt":1700000000000,"appVersion":"2.0.1",
        "prefs":{"settings":{"lfm_key":{"type":"string","value":"$key"},"lfm_user":{"type":"string","value":"someone"}}},"files":{},
        "secrets":{$secrets}}"""

    @Test fun aFileHasNoKeyAndRestoringItKeepsThePhones() {
        set("lfm_key" to "phone-key", "lfm_user" to "someone")
        val file = make()
        assertFalse(file.contains("phone-key"))
        set("lfm_key" to "newer-key")
        backups.restore(file)
        assertEquals("newer-key", saved("lfm_key"))
        assertEquals("someone", saved("lfm_user"))
    }

    @Test fun aLockedBackupBringsItBackUnsealed() {
        set("lfm_key" to "phone-key", "lfm_secret" to "sealed:shared")
        val text = make(withSecrets = true)
        set()
        restoreLocked(text)
        assertEquals("phone-key", saved("lfm_key"))
        assertEquals("sealed:shared", saved("lfm_secret"))
    }

    @Test fun anEarlierFileBringsItToAPhoneWithoutOne() {
        set()
        backups.restore(earlier("old-key", "\"settings\":{\"lfm_secret\":\"made by hand\"}"))
        assertEquals("old-key", saved("lfm_key"))
        assertEquals("someone", saved("lfm_user"))
        assertEquals("A file sets no password", "", saved("lfm_secret"))
        set("lfm_key" to "phone-key")
        backups.restore(earlier("old-key"))
        assertEquals("The phone's own stays, with its sign-in", "phone-key", saved("lfm_key"))
    }

    @Test fun anEarlierLockedBackupBringsItBack() {
        set("lfm_key" to "phone-key")
        restoreLocked(earlier("old-key", "\"settings\":{\"lfm_secret\":\"shared\"}"))
        assertEquals("old-key", saved("lfm_key"))
        assertEquals("sealed:shared", saved("lfm_secret"))
    }
}
