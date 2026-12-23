package app.siansa.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * A song as it was heard: its plays name it by [n], so tens of thousands of them are a few bytes each. [songId] is its
 * id on the music server, "" for one the server doesn't have.
 */
@Entity(tableName = "heard", indices = [Index("songId")])
data class HeardEntity(
    @PrimaryKey(autoGenerate = true) val n: Long = 0,
    val songId: String,
    val title: String,
    val artist: String,
    val genre: String? = null,
)

/**
 * A play of the song [n] that began [at] (ms), which is what it's kept by: of two that began in the same millisecond, one
 * is a millisecond later. [heardMs] is how long it was heard, null while it isn't known, and [here] whether it was on
 * this phone, not one Siansa Beats told of.
 */
@Entity(tableName = "plays", indices = [Index("n", "at", "skipped")])
data class PlayEntity(@PrimaryKey val at: Long, val n: Long, val heardMs: Long? = null, val skipped: Boolean = false, val here: Boolean = true)

/** What the history keeps of itself, such as how far it has read Siansa Beats' ([app.siansa.data.PlayHistory]). */
@Entity(tableName = "marks")
data class PlayMarkEntity(@PrimaryKey val key: String, val value: String)

data class PlayRow(
    val at: Long, val n: Long, val songId: String, val title: String, val artist: String, val genre: String?,
    val heardMs: Long?, val skipped: Boolean, val here: Boolean,
)
/** A song's plays: how many counted and were skipped, when the last that counted began (0: none), and the last of any. */
data class HeardRow(val songId: String, val plays: Int, val skips: Int, val heardAt: Long, val startedAt: Long)
data class HeardCountRow(val title: String, val artist: String, val plays: Long)

private const val PLAY = "SELECT p.at, p.n, h.songId, h.title, h.artist, h.genre, p.heardMs, p.skipped, p.here FROM plays p JOIN heard h ON h.n = p.n"
private const val BY_SONG = "SELECT h.songId, SUM(p.skipped = 0) AS plays, SUM(p.skipped) AS skips, " +
    "MAX(CASE WHEN p.skipped = 0 THEN p.at ELSE 0 END) AS heardAt, MAX(p.at) AS startedAt FROM plays p JOIN heard h ON h.n = p.n"

@Dao
interface PlaysDao {
    @Query("$PLAY ORDER BY p.at DESC LIMIT :count")
    suspend fun newest(count: Int): List<PlayRow>

    @Query("$PLAY WHERE p.at >= :from AND p.at < :to ORDER BY p.at DESC")
    suspend fun between(from: Long, to: Long): List<PlayRow>

    /** The plays on this phone, the newest first: what a backup has. */
    @Query("$PLAY WHERE p.here = 1 ORDER BY p.at DESC")
    suspend fun here(): List<PlayRow>

    @Query("$PLAY WHERE p.here = 1 ORDER BY p.at DESC LIMIT 1")
    suspend fun newestHere(): PlayRow?

    /** The play of [songId] on this phone that began nearest to [at]. */
    @Query("$PLAY WHERE p.here = 1 AND h.songId = :songId ORDER BY ABS(p.at - :at) LIMIT 1")
    suspend fun nearest(songId: String, at: Long): PlayRow?

    @Query("SELECT DISTINCT h.songId FROM plays p JOIN heard h ON h.n = p.n WHERE p.at >= :since AND h.songId != ''")
    suspend fun idsSince(since: Long): List<String>

    /** Every song ever heard. */
    @Query("SELECT DISTINCT songId FROM heard WHERE songId != ''")
    suspend fun ids(): List<String>

    @Query("$BY_SONG WHERE h.songId != '' GROUP BY h.songId")
    suspend fun bySong(): List<HeardRow>

    @Query("$BY_SONG WHERE h.songId = :songId GROUP BY h.songId")
    suspend fun ofSong(songId: String): HeardRow?

    /** The songs heard most from [from] up to [to], by what they were called. */
    @Query(
        "SELECT h.title, h.artist, COUNT(*) AS plays FROM plays p JOIN heard h ON h.n = p.n WHERE p.at >= :from AND p.at < :to AND p.skipped = 0 " +
            "GROUP BY h.title, h.artist ORDER BY plays DESC, MAX(p.at) DESC LIMIT :count",
    )
    suspend fun mostHeard(from: Long, to: Long, count: Int): List<HeardCountRow>

    @Query("SELECT COUNT(*) FROM plays")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM plays WHERE here = 0")
    suspend fun countFromElsewhere(): Int

    /** The songs with one of these ids, or for "" with one of these [titles]. */
    @Query("SELECT * FROM heard WHERE songId IN (:ids) AND (songId != '' OR title IN (:titles))")
    suspend fun heard(ids: List<String>, titles: List<String>): List<HeardEntity>

    @Insert
    suspend fun putHeard(songs: List<HeardEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun putPlays(plays: List<PlayEntity>)

    @Query("UPDATE plays SET heardMs = :heardMs, skipped = :skipped WHERE at = :at")
    suspend fun setHeard(at: Long, heardMs: Long, skipped: Boolean)

    @Query("DELETE FROM plays WHERE at IN (:at)")
    suspend fun deletePlays(at: List<Long>)

    @Query("DELETE FROM plays WHERE here = 0")
    suspend fun deleteFromElsewhere()

    @Query("DELETE FROM plays")
    suspend fun deletePlays()

    @Query("DELETE FROM heard WHERE n NOT IN (SELECT n FROM plays)")
    suspend fun deleteUnheard()

    @Query("SELECT value FROM marks WHERE `key` = :key")
    suspend fun mark(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putMark(mark: PlayMarkEntity)

    @Query("DELETE FROM marks WHERE `key` = :key")
    suspend fun deleteMark(key: String)
}

/**
 * The play history, in a file of its own beside the library's: the library comes back with a sync and may start over,
 * and this may not. **A new version always needs a migration here**; it never falls back to an empty one.
 */
@Database(entities = [HeardEntity::class, PlayEntity::class, PlayMarkEntity::class], version = 1, exportSchema = false)
abstract class PlaysDatabase : RoomDatabase() {
    abstract fun dao(): PlaysDao

    companion object {
        fun open(context: Context, name: String): PlaysDatabase = Room.databaseBuilder(context, PlaysDatabase::class.java, name).build()
    }
}
