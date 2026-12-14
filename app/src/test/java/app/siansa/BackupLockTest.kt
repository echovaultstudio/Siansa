package app.siansa

import app.siansa.data.BackupException
import app.siansa.data.BackupLock
import app.siansa.data.BackupRules
import app.siansa.net.BeatsApi
import app.siansa.ui.beatsBackupLine
import app.siansa.ui.beatsBackupName
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

/**
 * A backup for Siansa Beats (issue #1735; the owner, 14 Dec 2026: "the backup would be protected by a password", "What
 * about baking up the keys", "backup can be restored on any phone"): locked with the backup password, with the
 * passwords and keys in it.
 */
class BackupLockTest {
    private val password = "correct horse battery"
    // Fewer rounds than a real backup's, within what's read back: the tests needn't take a second each.
    private fun lock(text: String, with: String = password) = BackupLock.lock(text, with, rounds = 100_000)

    @Test fun whatIsLockedOpensWithItsPasswordOnly() {
        val text = """{"app":"siansa","prefs":{},"secrets":{"settings":{"nd_pass":"hunter2 ünïcode"}}}"""
        val locked = lock(text)
        assertEquals(text, BackupLock.unlock(locked, password))
        assertEquals(BackupLock.WRONG_PASSWORD, assertThrows(BackupException::class.java) { BackupLock.unlock(locked, "correct horse batterx") }.message)
        // Nothing of it can be read as it is: not the password in it, not even that it's JSON.
        val seen = String(locked, Charsets.ISO_8859_1)
        assertFalse(seen.contains("hunter2"))
        assertFalse(seen.contains("siansa\""))
    }

    /** The form Siansa Beats checks before it keeps one (beats/backups.py): its first 14 bytes, and the rest's layout. */
    @Test fun theFormIsTheOneSiansaBeatsTakes() {
        val locked = BackupLock.lock("{}", password)
        assertArrayEquals("SIANSA-BACKUP".toByteArray(Charsets.US_ASCII) + byteArrayOf(1), locked.copyOfRange(0, 14))
        assertTrue(BackupLock.isLocked(locked))
        assertEquals(BackupLock.ROUNDS, java.nio.ByteBuffer.wrap(locked, 14 + 16, 4).int)
        assertTrue("magic, salt, rounds, nonce, then at least GCM's tag", locked.size >= 14 + 16 + 4 + 12 + 16)
        assertFalse(BackupLock.isLocked("""{"app":"siansa"}""".toByteArray()))
        assertFalse(BackupLock.isLocked(ByteArray(3)))
    }

    @Test fun twoBackupsOfTheSameThingShareNothing() {
        val a = lock("the same")
        val b = lock("the same")
        assertFalse(a.contentEquals(b))
        assertFalse("its own salt", a.copyOfRange(14, 30).contentEquals(b.copyOfRange(14, 30)))
        assertFalse("its own nonce", a.copyOfRange(34, 46).contentEquals(b.copyOfRange(34, 46)))
    }

    @Test fun aChangedBackupIsNeverUsed() {
        val locked = lock("""{"app":"siansa"}""")
        for (at in listOf(15, 31, 40, 50, locked.size - 1)) {  // the salt, the rounds, the nonce, the backup, its tag
            val changed = locked.copyOf().also { it[at] = (it[at] + 1).toByte() }
            assertThrows("byte $at", BackupException::class.java) { BackupLock.unlock(changed, password) }
        }
        assertThrows(BackupException::class.java) { BackupLock.unlock(locked.copyOf(locked.size - 5), password) }
    }

    @Test fun whatIsntALockedBackupSaysSo() {
        assertEquals("This isn't a backup locked with a backup password",
            assertThrows(BackupException::class.java) { BackupLock.unlock("""{"app":"siansa"}""".toByteArray(), password) }.message)
        assertThrows(BackupException::class.java) { BackupLock.unlock(BackupLock.MAGIC, password) }
        // A later form: a newer Siansa made it.
        val newer = lock("{}").also { it[13] = 2 }
        assertTrue(assertThrows(BackupException::class.java) { BackupLock.unlock(newer, password) }.message!!.contains("newer Siansa"))
        // Rounds that are no lock, or would keep the phone busy for minutes: not even tried.
        for (rounds in listOf(1, 1_000, 50_000_000)) {
            val odd = lock("{}").also { java.nio.ByteBuffer.wrap(it, 30, 4).putInt(rounds) }
            assertEquals("This backup can't be read", assertThrows(BackupException::class.java) { BackupLock.unlock(odd, password) }.message)
        }
    }

    @Test fun aBackupPasswordHasEightCharactersOrMore() {
        assertThrows(IllegalArgumentException::class.java) { BackupLock.lock("{}", "seven77") }
        lock("{}", "eight888")
    }

    private val stores = mapOf(
        "settings" to mapOf<String, Any?>("nd_url" to "http://server:4533", "nd_pass" to "sealed:hunter2", "lb_token" to "sealed:", "theme" to "DARK"),
        "settings__u2" to mapOf<String, Any?>("nd_pass" to "sealed:kids"),
        "connections" to mapOf<String, Any?>("beats_url" to "http://beats:8090", "beats_key" to "sealed:key", "abs_token" to "sealed:abs"),
        "backup" to mapOf<String, Any?>("beats_pass" to "sealed:the backup password"),
    )
    private fun open(sealed: String) = sealed.removePrefix("sealed:")

    @Test fun aLockedBackupHoldsThePasswordsAndKeysAndAFileDoesnt() {
        val secrets = BackupRules.secretsOf(stores, ::open)
        assertEquals(mapOf("connections" to mapOf("abs_token" to "abs", "beats_key" to "key"), "settings" to mapOf("nd_pass" to "hunter2"),
            "settings__u2" to mapOf("nd_pass" to "kids")), secrets)
        // The backup password itself is in no backup: its store isn't one a backup includes.
        assertFalse(secrets.containsKey("backup"))
        val locked = BackupRules.unpack(BackupRules.pack(stores, emptyMap(), 42L, "1.11.0", secrets))
        assertEquals(secrets, locked.secrets)
        assertFalse("still never among the settings", locked.prefs.getValue("settings").containsKey("nd_pass"))
        val file = BackupRules.pack(stores, emptyMap(), 42L, "1.11.0")
        assertFalse(file.contains("hunter2"))
        assertEquals(emptyMap<String, Map<String, String>>(), BackupRules.unpack(file).secrets)
    }

    @Test fun onlyNamesThatAreSecretsComeBackAsSecrets() {
        val made = BackupRules.pack(stores, emptyMap(), 42L, "1.11.0", mapOf(
            "settings" to mapOf("nd_pass" to "p", "nd_url" to "http://elsewhere", "made_up" to "x"),
            "androidx.work.util.preferences" to mapOf("nd_pass" to "p"),
        ))
        assertEquals(mapOf("settings" to mapOf("nd_pass" to "p")), BackupRules.unpack(made).secrets)
    }

    /** Each device has a key of its own on Siansa Beats: a restore must not hand one phone another's. */
    @Test fun thisPhonesLinkToSiansaBeatsIsItsOwn() {
        assertEquals(setOf("beats_url", "beats_key"), BackupRules.OWN_LINK)
        assertEquals("connections", BackupRules.CONNECTIONS)
        assertTrue(BackupRules.isSecret("connections", "beats_key"))
        assertTrue(BackupRules.isSecret("connections", "abs_token"))
        assertTrue(BackupRules.isSecret("connections", "abs_pass"))
        assertTrue(BackupRules.isSecret("emby", "token"))
        assertTrue("each user's own", BackupRules.isSecret("emby__u2", "token"))
    }

    private fun kept(json: String) = BeatsApi.parseBackups(Json.parseToJsonElement(json) as JsonObject)

    @Test fun theListSiansaBeatsGivesIsRead() {
        val list = kept("""{"schema_version":1,"keep":7,"backups":[
            {"id":"1797270000-aaaaaaaa","device":"phone-1","kind":"phone","name":"SM-S937B","app":"1.11.0","at":1797270000,"size":1258291},
            {"id":"1797180000-bbbbbbbb","device":"tv-1","kind":"tv","name":"","app":"","at":1797180000,"size":900},
            {"device":"no-id"}, 7]}""")
        assertEquals(listOf("1797270000-aaaaaaaa", "1797180000-bbbbbbbb"), list.map { it.id })
        assertEquals(BeatsApi.KeptBackup("1797270000-aaaaaaaa", "phone-1", "phone", "SM-S937B", "1.11.0", 1_797_270_000, 1_258_291), list[0])
        assertEquals(emptyList<BeatsApi.KeptBackup>(), BeatsApi.parseBackups(null))
        assertEquals("This phone", beatsBackupName(list[0], "phone-1"))
        assertEquals("SM-S937B", beatsBackupName(list[0], "phone-9"))
        assertEquals("A TV", beatsBackupName(list[1], "phone-1"))
        assertEquals("Another phone", beatsBackupName(list[1].copy(kind = "phone"), "phone-1"))
        val line = beatsBackupLine(list[0], Locale.UK, TimeZone.getTimeZone("UTC"))
        assertTrue(line, line.contains("14 Dec 2026") && line.contains("17:40") && line.endsWith(" · 1.2 MB"))
        assertTrue(beatsBackupLine(list[1], Locale.UK, TimeZone.getTimeZone("UTC")).endsWith(" · 1 kB"))
        assertNotEquals(list[0], list[1])
    }

    @Test fun itKnowsWhetherSiansaBeatsKeepsBackups() {
        fun caps(features: String) = BeatsApi.Capabilities.parse(Json.parseToJsonElement("""{"version":"0.102.0","api":1,"features":{$features}}""") as JsonObject)
        assertTrue(caps(""""backups":{"available":true,"keep":7,"form":1}""").backups)
        assertFalse(caps(""""mixes":{"available":true}""").backups)
    }
}
