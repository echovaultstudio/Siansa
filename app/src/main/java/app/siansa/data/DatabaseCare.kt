package app.siansa.data

import app.siansa.data.db.Held
import app.siansa.log.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What the database is made of, as Settings › Storage › Database lists it. */
enum class DatabasePart {
    /** Songs, albums, artists and playlists. */
    MUSIC,
    /** What songs are found and listed by: the search, titles, genres, and who is on which album. */
    LISTS,
    /** What was asked about artists and albums: biographies, similar artists, popular songs, pictures. */
    ARTISTS,
    /** What's saved with downloaded songs: their lyrics, loudness, beats and keys. */
    DOWNLOADS,
    /** The play history. */
    PLAYS,
}

/** What the database takes on this phone ([bytes]), and about how much of that each part does; no [parts] while they aren't counted. */
data class DatabaseSize(val bytes: Long, val parts: Map<DatabasePart, Long> = emptyMap()) {
    fun of(part: DatabasePart): Long = parts[part] ?: 0
}

/**
 * What the phone's database takes and packing it: the [library]'s and the play [history]'s, which are two files (the
 * library may start over, the history may not) and one database to whoever uses them.
 */
class DatabaseCare(private val library: LibraryRepository, private val history: PlayHistory) {
    private val one = Mutex()

    /** What the two files take, without looking at what's in them. */
    suspend fun bytes(): Long = withContext(Dispatchers.IO) { library.bytes() + history.bytes() }

    suspend fun size(): DatabaseSize = withContext(Dispatchers.IO) {
        val file = library.bytes()
        val plays = history.bytes()
        val held = library.held()
        val all = held.sumOf { it.bytes }.coerceAtLeast(1)
        val parts = held.groupBy(::partOf).mapValues { (_, some) -> (some.sumOf { it.bytes }.toDouble() / all * file).toLong() } - DatabasePart.MUSIC
        // The music is what's left of the file, so the parts are the whole of it.
        DatabaseSize(file + plays, parts + mapOf(DatabasePart.MUSIC to file - parts.values.sum(), DatabasePart.PLAYS to plays))
    }

    /** Packs both files; how many bytes that freed. */
    suspend fun compact(): Long = one.withLock {
        withContext(Dispatchers.IO) {
            val started = System.currentTimeMillis()
            val freed = library.pack() + history.pack()
            AppLog.i("Database", "Compacted in ${System.currentTimeMillis() - started} ms: ${freed / 1024} KB freed, ${bytes() / 1024} KB on this phone")
            freed
        }
    }

    private fun partOf(held: Held): DatabasePart = when {
        held.isIndex || held.name in FOUND_BY -> DatabasePart.LISTS
        held.by == AnswerKind.LYRICS.key || held.by == AnswerKind.MEASURES.key -> DatabasePart.DOWNLOADS
        // A playlist's own answer belongs with its songs.
        held.by != null && held.by != AnswerKind.PLAYLIST.key -> DatabasePart.ARTISTS
        else -> DatabasePart.MUSIC
    }

    private companion object {
        /** Tables that are only there to find songs and albums by. */
        val FOUND_BY = setOf("song_titles", "album_credits")
    }
}
