package app.siansa.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase

/** What the library's real database answers to [sql] in a test, each row's columns as text. */
internal fun libraryRows(context: Context, sql: String): List<List<String?>> =
    SQLiteDatabase.openDatabase(context.getDatabasePath(Users.scoped(UserFiles.DATABASE)).path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
        db.rawQuery(sql, null).use { c -> buildList { while (c.moveToNext()) add(List(c.columnCount) { c.getString(it) }) } }
    }

/** How SQLite finds the rows of [sql] in the library: a line for each table it reads. */
internal fun libraryPlan(context: Context, sql: String): List<String> = libraryRows(context, "EXPLAIN QUERY PLAN $sql").map { it[3].orEmpty() }
