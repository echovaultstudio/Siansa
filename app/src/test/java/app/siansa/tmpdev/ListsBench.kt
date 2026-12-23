package app.siansa.tmpdev

import app.siansa.data.*
import app.siansa.data.db.*
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ListsBench {
    private val context = RuntimeEnvironment.getApplication()
    private val out = StringBuilder()
    private inline fun <T> ms(what: String, times: Int = 9, block: () -> T): T {
        var r: T? = null
        val t = LongArray(times) { val a = System.nanoTime(); r = block(); System.nanoTime() - a }
        val first = t[0]; t.sort(); out.appendLine("%-60s %8.1f ms   (first %.1f)".format(what, t[times / 2] / 1e6, first / 1e6)); return r!!
    }

    @Test fun bench() {
        val file = context.getDatabasePath(Users.scoped(UserFiles.DATABASE)).also { it.parentFile?.mkdirs() }
        File("/tmp/dbt/v7.db").copyTo(file, overwrite = true)
        val library = LibraryRepository(context)
        runBlocking {
            ms("first read, with the update from version 7", 1) { library.meta(LibraryRepository.META_SYNCED_AT) }
            for (q in listOf("a", "s", "en", "ens", "tion", "ensu", "light", "ens dkm")) { val n = ms("search '$q'") { library.search(q) }; out.appendLine("      ${n.artists.size} artists ${n.albums.size} albums ${n.songs.size} songs ${n.songs.firstOrNull()?.title}") }
            ms("artists") { library.artists() }
            ms("genres") { library.genres(60) }
            ms("songs of a genre") { library.songsOfGenre("rock", 100) }
            ms("status counts") { library.refreshStatus() }
            ms("albums by name") { library.albums("name") }
            ms("every song read", 5) { library.allSongs() }
            ms("every song's row", 5) { library.songRows() }
            ms("random songs") { library.randomSongs(100) }
            ms("song covers") { library.songCoverIds() }
        }
        val db = android.database.sqlite.SQLiteDatabase.openDatabase(file.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READWRITE)
        fun q(sql: String) = db.rawQuery(sql, null).use { it.count }
        out.appendLine("sqlite " + db.rawQuery("select sqlite_version()", null).use { it.moveToFirst(); it.getString(0) })
        for (t in listOf("light", "s", "tion")) {
            ms("LIKE $t") { q("SELECT rowid FROM songs WHERE searchKey LIKE '%$t%'") }
            ms("INSTR $t") { q("SELECT rowid FROM songs WHERE INSTR(searchKey, '$t') > 0") }
            ms("GLOB $t") { q("SELECT rowid FROM songs WHERE searchKey GLOB '*$t*'") }
            ms("albums LIKE $t") { q("SELECT * FROM albums WHERE isPrimary = 1 AND (REPLACE(sortKey, ' ', '') LIKE '%$t%' OR REPLACE(artistKey, ' ', '') LIKE '%$t%') ORDER BY sortKey LIMIT 400") }
            ms("albums INSTR $t") { q("SELECT * FROM albums WHERE isPrimary = 1 AND (INSTR(REPLACE(sortKey, ' ', ''), '$t') > 0 OR INSTR(REPLACE(artistKey, ' ', ''), '$t') > 0) ORDER BY sortKey LIMIT 400") }
            ms("albums INSTR joined $t") { q("SELECT * FROM albums WHERE isPrimary = 1 AND INSTR(REPLACE(sortKey || '|' || artistKey, ' ', ''), '$t') > 0 ORDER BY sortKey LIMIT 400") }
        }
        db.close()
        out.appendLine("file %.1f MB".format(file.length() / 1e6) + " wal %.1f".format(File(file.path + "-wal").length() / 1e6))
        File("/tmp/bench-lists.txt").writeText(out.toString())
    }
}
