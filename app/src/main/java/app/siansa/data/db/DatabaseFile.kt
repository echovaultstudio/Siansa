package app.siansa.data.db

import android.database.Cursor
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import java.io.File

/** What a table or an index of a database holds: its [name], for a table told apart by a column that column's value ([by]), and about how many [bytes]. */
internal data class Held(val name: String, val by: String?, val bytes: Long) {
    val isIndex: Boolean get() = name.startsWith(INDEX)
}

/** What the database takes on the phone: its file, with the two that SQLite keeps beside it. */
internal fun RoomDatabase.bytes(): Long = openHelper.writableDatabase.path?.let { path -> listOf("", "-wal", "-shm").sumOf { File(path + it).length() } } ?: 0

/**
 * Writes the database anew, without the room that changes and deletions left between what's in it; how many bytes that
 * freed. What's read meanwhile is still there, and what's written waits for it.
 */
internal fun RoomDatabase.pack(): Long {
    settle()
    val before = bytes()
    openHelper.writableDatabase.execSQL("VACUUM")
    settle()
    return (before - bytes()).coerceAtLeast(0)
}

/** Moves what SQLite has beside the database's file into it. */
private fun RoomDatabase.settle() {
    openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
}

/**
 * What each table and index holds, counted from the length of what's in them: Android's SQLite can't tell how many pages
 * each takes. So it says how they compare, not to the byte. Tables in [apart] are told apart by the column named there.
 */
internal fun SupportSQLiteDatabase.held(apart: Map<String, String> = emptyMap()): List<Held> {
    val tables = rows("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' AND name NOT IN ('android_metadata', 'room_master_table')") { it.getString(0) }
    return tables.flatMap { table ->
        val columns = rows("PRAGMA table_info(`$table`)") { it.getString(1) to it.getString(2) }
        val indexes = rows("PRAGMA index_list(`$table`)") { it.getString(1) }.associateWith { index -> rows("PRAGMA index_info(`$index`)") { it.getString(2) } }
        val lengths = columns.joinToString { (name, type) ->
            when (type) {
                "TEXT" -> "TOTAL(LENGTH(`$name`))"
                "REAL" -> "COUNT(`$name`) * $REAL"
                else -> "COUNT(`$name`) * $INTEGER"
            }
        }
        rows("SELECT ${apart[table]?.let { "`$it`" } ?: "NULL"}, COUNT(*), $lengths FROM `$table` GROUP BY 1") { row ->
            val by = row.getString(0)
            val count = row.getLong(1)
            val long = columns.withIndex().associate { (i, column) -> column.first to row.getLong(i + 2) }
            val (named, own) = indexes.mapValues { (_, of) -> count * ENTRY + of.sumOf { long[it] ?: 0 } }.toList().partition { it.first.startsWith(INDEX) }
            // The index of a table's key is part of the table.
            named.map { (index, bytes) -> Held(index, by, bytes) } + Held(table, by, count * (ENTRY + columns.size) + long.values.sum() + own.sumOf { it.second })
        }.flatten()
    }
}

private fun <T> SupportSQLiteDatabase.rows(sql: String, read: (Cursor) -> T): List<T> = query(sql).use { rows -> buildList { while (rows.moveToNext()) add(read(rows)) } }

/** How Room names the indexes it's asked for. */
private const val INDEX = "index_"
/** About what a number takes: SQLite keeps it as short as it is. */
private const val INTEGER = 3
private const val REAL = 8
/** What a row or an entry takes besides what's in it: where it is, its number and its length. */
private const val ENTRY = 8
