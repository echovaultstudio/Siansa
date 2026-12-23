package app.siansa.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * The library's database and a backup. What the database holds comes from your servers, so it's in no backup: it comes
 * back with a sync, and a restore leaves it alone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class LibraryAndBackupTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val backups = Backups(context, seal = { it }, open = { it }, daily = { })
    private val host = Artist("host", "The Host")
    private val album = Album("1", "Low Tide", artist = host.name, artistId = host.id, songCount = 1)
    private val song = Song("a", "Harbour Lights", "The Host feat. Mara Finch", host.id, album.name, album.id, durationSec = 200, artists = listOf(ArtistRef(host.id, host.name), ArtistRef("mara", "Mara Finch")))

    private fun libraryWithASong() = LibraryRepository(context).also {
        runBlocking {
            it.replaceArtists(listOf(host))
            it.putAlbumsAndSongs(listOf(album), listOf(song), emptyList(), emptyList())
            it.showFolders(emptySet())
            it.putMeta(LibraryRepository.META_SYNCED_AT, "1700000000000")
        }
    }

    private fun yours(name: String, text: String) = File(context.filesDir, name).writeText(text)

    @Test fun aBackupHasWhatIsYoursAndNothingOfTheLibrary() {
        libraryWithASong()
        yours("history.json", """[{"id":"a","title":"Played song","artist":"The Host","at":1700000000000}]""")
        val text = runBlocking { backups.create() }
        assertTrue("Your plays are in it", "Played song" in text)
        assertFalse("The library isn't", "Harbour Lights" in text || "Low Tide" in text || "Mara Finch" in text)
    }

    /** A backup from Siansa 1.11, before the database knew who is on which album. */
    @Test fun anOlderBackupRestoresAndLeavesTheLibrary() {
        val library = libraryWithASong()
        val old = """{"app":"siansa","format":1,"createdAt":1690000000000,"appVersion":"1.11.0",
            "prefs":{"settings":{"nd_user":{"type":"string","value":"someone"}}},
            "files":{"history.json":[{"id":"b","title":"Older play","artist":"Someone","at":1690000000000}],"mixes.json":[]}}"""
        val result = backups.restore(old)
        assertEquals(1 to 2, result.stores to result.files)
        assertTrue("Older play" in File(context.filesDir, "history.json").readText())
        assertEquals("someone", context.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("nd_user", null))
        val after = LibraryRepository(context)
        for (each in listOf(library, after)) runBlocking {
            assertEquals(listOf("a"), each.allSongs().map { it.id })
            assertEquals("Who is on which album too", listOf("a"), each.songsCredited(Artist("mara", "Mara Finch")).map { it.id })
            assertEquals("Nothing to sync again", "1700000000000", each.meta(LibraryRepository.META_SYNCED_AT))
        }
    }

    /**
     * Everything in this database comes back with a sync: it's in no backup, and Siansa empties it when it finds a
     * version it doesn't know. Something only the phone has (your plays) needs a file of its own and a way into the
     * backup. A new table that a sync fills is added here.
     */
    @Test fun everyTableComesBackWithASync() {
        libraryWithASong()
        val tables = SQLiteDatabase.openDatabase(context.getDatabasePath(Users.scoped(UserFiles.DATABASE)).path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }
        }
        assertEquals(setOf("songs", "albums", "artists", "playlists", "sources", "meta", "album_credits"), tables - setOf("android_metadata", "room_master_table", "sqlite_sequence"))
    }
}
