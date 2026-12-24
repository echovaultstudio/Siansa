package app.siansa.data

import android.app.Application
import android.content.Context
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** The play history in a backup: as it always was there, so older backups restore here and newer ones in an older Siansa. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PlaysAndBackupTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val backups = Backups(context, seal = { it }, open = { it }, daily = { })
    private val start = 1_700_000_000_000L
    private fun play(id: String, at: Long) = PlayEvent(id, "Song $id", "Someone", "Jazz", at, 200_000)

    private fun login(url: String, name: String) =
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putString("nd_url", url).putString("nd_user", name).commit()

    private fun <T> history(what: suspend (PlayHistory) -> T): T = runBlocking { PlayHistory(context, 0).let { h -> what(h).also { h.close() } } }
    private fun ids() = history { h -> h.lately().map { it.id } }
    private fun inBackup(text: String) = (BackupRules.unpack(text).files["history.json"] as? JsonArray)?.map { AppJson.decodeFromJsonElement(PlayEvent.serializer(), it) }

    @Test fun aBackupHasEveryPlayOnThisPhone() {
        login("http://nd.local:4533", "max")
        val many = (0 until 5_000).map { play("s$it", start + it * 300_000L) }
        history { h ->
            h.addAll(many)
            h.addFromBeats(listOf(play("tv", start - 9_000_000)), BeatsPlace("beats|max", 1, 0), afresh = true)
        }
        val text = runBlocking { backups.create() }
        assertEquals("All of them, newest first, as an older Siansa reads them; the TV's are in Siansa Beats", many.reversed(), inBackup(text))
        // On another phone.
        context.deleteDatabase("plays.db")
        backups.restore(text)
        assertEquals(5_000, history { it.count() })
        assertEquals("It's in the database now", false, File(context.filesDir, "history.json").exists())
        assertEquals(many.reversed(), inBackup(runBlocking { backups.create() }))
    }

    @Test fun anOlderBackupTakesNoPlaysAway() {
        login("http://nd.local:4533", "max")
        history { it.addAll(listOf(play("before", start))) }
        val older = runBlocking { backups.create() }
        history { it.addAll(listOf(play("since", start + 900_000))) }
        backups.restore(older)
        assertEquals(listOf("since", "before"), ids())
    }

    @Test fun anotherLoginsBackupBringsItsOwn() {
        login("http://nd.local:4533", "max")
        history { it.addAll(listOf(play("mine", start))) }
        fun backup(url: String, name: String, files: String) = """{"app":"siansa","format":1,"createdAt":$start,"appVersion":"1.12.0",
            "prefs":{"settings":{"nd_url":{"type":"string","value":"$url"},"nd_user":{"type":"string","value":"$name"}}},"files":{$files}}"""
        val theirs = """"history.json":[{"id":"theirs","title":"T","artist":"X","at":$start}]"""
        backups.restore(backup("HTTP://ND.local:4533/", "Max ", theirs))
        assertEquals("The same login, written in another way", setOf("mine", "theirs"), ids().toSet())
        backups.restore(backup("http://nd.local:4533", "eva", theirs))
        assertEquals(listOf("theirs"), ids())
        backups.restore(backup("http://other.local:4533", "eva", ""))
        assertEquals("One with no plays", emptyList<String>(), ids())
    }

    @Test fun playsStillInTheOldFileAreInTheBackupAndSurviveARestore() {
        login("http://nd.local:4533", "max")
        val file = File(context.filesDir, "history.json")
        file.writeText("""[{"id":"old","title":"Old","artist":"X","at":$start}]""")
        val text = runBlocking { backups.create() }
        assertEquals(listOf("old"), inBackup(text)?.map { it.id })
        history { it.clear() }
        assertNull("Nothing to back up", inBackup(runBlocking { backups.create() }))
        file.writeText("""[{"id":"unread","title":"U","artist":"X","at":${start + 900_000}}]""")
        backups.restore(text)
        assertEquals(setOf("old", "unread"), ids().toSet())
    }

    @Test fun eachLoginsAreInIt() {
        context.getSharedPreferences("users", Context.MODE_PRIVATE).edit().putString("ids", "0,2,3").commit()
        assertEquals(listOf(0, 2, 3), Users.ids(context))
        history { it.addAll(listOf(play("mine", start))) }
        runBlocking { PlayHistory(context, 2).let { h -> h.addAll(listOf(play("hers", start))); h.close() } }
        val files = BackupRules.unpack(runBlocking { backups.create() }).files
        assertEquals("The third has no plays", setOf("history.json", "history__u2.json"), files.keys.filter { UserFiles.base(it) == "history.json" }.toSet())
        assertEquals(true, "hers" in files.getValue("history__u2.json").toString())
    }
}
