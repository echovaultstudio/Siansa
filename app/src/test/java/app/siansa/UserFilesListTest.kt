package app.siansa

import app.siansa.data.LocalPlaylists
import app.siansa.data.PlayHistory
import app.siansa.data.UserFiles
import app.siansa.net.EmbyLogins
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every store and file kept per login is on the lists removing a login goes by. The first login's have plain names, so
 * one that isn't listed would stay on the phone when that login is removed.
 */
class UserFilesListTest {
    private val listed = UserFiles.PREFS + UserFiles.FILES + UserFiles.CACHE_FILES + UserFiles.DATABASE + UserFiles.PLAYS

    /** The names the code gives as a constant instead of in place. */
    private val constants = mapOf(
        "STORE" to EmbyLogins.STORE,
        "EmbyLogins.STORE" to EmbyLogins.STORE,
        "FILE" to LocalPlaylists.FILE,
        "OLD_FILE" to PlayHistory.OLD_FILE,  // PlaylistCache's own is private: "playlist-songs.json"
        "PlayHistory.OLD_FILE" to PlayHistory.OLD_FILE,
        "UserFiles.PLAYS" to UserFiles.PLAYS,
        "app.siansa.data.UserFiles.DATABASE" to UserFiles.DATABASE,
    )

    @Test fun everyNameKeptPerLoginIsListed() {
        val root = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        val names = root.walkTopDown().filter { it.extension == "kt" && it.name != "Users.kt" }.flatMap { file ->
            Regex("""\bscoped\(\s*("[^)]*?"|[\w.]+)\s*[,)]""").findAll(file.readText()).map { it.groupValues[1] }
        }.toSet()
        assertTrue("Found only ${names.size}: has scoped() moved?", names.size > 30)

        val missing = names.flatMap { name ->
            when {
                "\${stretch.key}" in name -> listOf("90", "year", "all").map { name.trim('"').replace("\${stretch.key}", it) }
                name.startsWith('"') -> listOf(name.trim('"'))
                else -> listOf(constants[name] ?: "$name (a constant this test doesn't know)")
            }
        }.filter { it !in listed }
        assertEquals("Add these to UserFiles, or they stay behind when the first login is removed", emptyList<String>(), missing)
    }
}
