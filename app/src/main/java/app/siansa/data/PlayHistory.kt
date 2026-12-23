package app.siansa.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.withTransaction
import app.siansa.data.db.HeardEntity
import app.siansa.data.db.PlayEntity
import app.siansa.data.db.PlayMarkEntity
import app.siansa.data.db.PlayRow
import app.siansa.data.db.PlaysDao
import app.siansa.data.db.PlaysDatabase
import app.siansa.data.db.bytes
import app.siansa.data.db.pack
import app.siansa.log.AppLog
import app.siansa.net.Played
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import kotlin.math.abs

/** A song's plays: how many counted, how many were skipped, when the last that counted began (0: none), and the last of either. */
data class SongPlayed(val plays: Int = 0, val skips: Int = 0, val heardAt: Long = 0, val startedAt: Long = 0)

/**
 * How far Siansa Beats' history has been read into the phone's: [whose] (the service and the listener), the number of the
 * last listen read ([after]), and its count of times listens were taken away there ([takenAway]).
 */
@Serializable
data class BeatsPlace(val whose: String, val after: Long, val takenAway: Long)

/**
 * What you played, and when: every play on this phone, and those Siansa Beats knows of from elsewhere ([PlaysInStep]).
 * Taste, habits and mixes go by the newest few thousand ([lately]); reports, play counts and "last played" by all of them.
 *
 * It has a database of its own: the library's comes back with a sync and may start over, and this may not. In a backup
 * it's the file it used to be in ([OLD_FILE]), which is read in here when there is one: after an update, or a restore.
 */
class PlayHistory(context: Context, private val user: Int = Users.active, private val now: () -> Long = System::currentTimeMillis) {
    private val app = context.applicationContext
    private val db = PlaysDatabase.open(app, UserFiles.scoped(UserFiles.PLAYS, user))
    private val old = File(app.filesDir, UserFiles.scoped(OLD_FILE, user))

    /** One change after another, in the order they were asked for: a song's end before the next one's start. */
    private val changing = Mutex()
    @Volatile private var ready = false

    // What's asked for most, until the next change.
    @Volatile private var changes = 0
    @Volatile private var lately: List<PlayEvent>? = null
    @Volatile private var bySong: Map<String, SongPlayed>? = null

    private suspend fun dao(): PlaysDao {
        if (!ready) changing.withLock { if (!ready) { moveIn(); ready = true } }
        return db.dao()
    }

    private suspend fun <T> change(what: suspend PlaysDao.() -> T): T {
        dao()
        return changing.withLock { write(what) }
    }

    private suspend fun <T> write(what: suspend PlaysDao.() -> T): T = db.withTransaction { db.dao().what() }.also {
        changes++
        lately = null
        bySong = null
    }

    // ---- while a song plays ----

    /**
     * A song started on this phone. The same one right after itself is one play, as when it's come back to, unless it had
     * been heard far enough by then ([durationSec] is its length): that's a song on repeat.
     */
    suspend fun add(event: PlayEvent, durationSec: Int = 0) = change {
        val last = newestHere()?.takeIf { it.songId == event.id }
        if (last != null && !heardEnough(last.heardMs ?: 0, durationSec)) deletePlays(listOf(last.at))
        put(listOf(event), here = true)
    }

    /** Adds plays on this phone from before, such as a file's. */
    suspend fun addAll(plays: List<PlayEvent>) = change { put(plays, here = true) }

    /** Records how long a song was heard; under 30 s (and under 40% of it) counts as a skip. */
    suspend fun finish(id: String, startedAt: Long, listenedMs: Long, durationSec: Int) = change {
        val play = nearest(id, startedAt)?.takeIf { abs(it.at - startedAt) < 120_000 } ?: return@change
        setHeard(play.at, listenedMs, skipped = listenedMs < 30_000 && (durationSec <= 0 || listenedMs < durationSec * 400L))
    }

    // ---- reading ----

    /** The plays taste, habits and mixes go by, the newest first: about two months of steady listening. */
    suspend fun lately(): List<PlayEvent> {
        lately?.let { return it }
        val dao = dao()
        val asked = changes
        return dao.newest(LATELY).map { it.event() }.also { if (asked == changes) lately = it }
    }

    suspend fun recent(count: Int): List<PlayEvent> = if (count <= LATELY) lately().take(count) else dao().newest(count).map { it.event() }

    /** The plays that began from [fromMs] up to [toMs], the newest first. */
    suspend fun between(fromMs: Long, toMs: Long = Long.MAX_VALUE): List<PlayEvent> = dao().between(fromMs, toMs).map { it.event() }

    /** The songs heard since [sinceMs], skipped ones too; without it, every song ever heard. */
    suspend fun playedSince(sinceMs: Long? = null): Set<String> = dao().let { if (sinceMs == null) it.ids() else it.idsSince(sinceMs) }.toSet()

    /** Every song's plays, by its id. */
    suspend fun bySong(): Map<String, SongPlayed> {
        bySong?.let { return it }
        val dao = dao()
        val asked = changes
        return dao.bySong().associate { it.songId to SongPlayed(it.plays, it.skips, it.heardAt, it.startedAt) }.also { if (asked == changes) bySong = it }
    }

    suspend fun of(songId: String): SongPlayed = dao().ofSong(songId)?.let { SongPlayed(it.plays, it.skips, it.heardAt, it.startedAt) } ?: SongPlayed()

    /** The songs heard most from [fromMs] up to [toMs], by name, as Siansa Beats lists them; those your server doesn't have too. */
    suspend fun mostHeard(fromMs: Long, toMs: Long, count: Int): List<Played> = dao().mostHeard(fromMs, toMs, count).map { Played(it.artist, it.title, it.plays) }

    suspend fun count(): Int = dao().count()

    // ---- in step with Siansa Beats ----

    suspend fun beatsPlace(): BeatsPlace? = dao().mark(BEATS)?.let { runCatching { AppJson.decodeFromString(BeatsPlace.serializer(), it) }.getOrNull() }

    /** Whether it has plays Siansa Beats told of. */
    suspend fun hasBeats(): Boolean = dao().countFromElsewhere() > 0

    /**
     * Adds what Siansa Beats told of, up to [place]; one heard on this phone is here already. [afresh]: what it told of
     * before goes first. What was played before the history was cleared stays away.
     */
    suspend fun addFromBeats(plays: List<PlayEvent>, place: BeatsPlace, afresh: Boolean) = change {
        if (afresh) deleteFromElsewhere()
        val cleared = mark(CLEARED)?.toLongOrNull() ?: 0
        put(plays.filter { it.at > cleared }, here = false)
        if (afresh) deleteUnheard()
        putMark(PlayMarkEntity(BEATS, AppJson.encodeToString(BeatsPlace.serializer(), place)))
    }

    // ---- backups, and starting over ----

    /**
     * What a backup has of it, as [OLD_FILE] was: the plays on this phone, the newest first; null when there are none.
     * What Siansa Beats told of comes back from there.
     */
    suspend fun export(): String? = dao().here().ifEmpty { null }
        ?.let { rows -> withContext(Dispatchers.Default) { AppJson.encodeToString(ListSerializer(PlayEvent.serializer()), rows.map { it.event() }) } }

    /** Forgets every play. Siansa Beats keeps its own, and only what's played from now on comes from there again. */
    suspend fun clear() {
        change {
            deletePlays()
            deleteUnheard()
            putMark(PlayMarkEntity(CLEARED, now().toString()))
        }
        AppLog.i("History", "The play history on this phone was cleared")
    }

    /** What it takes on the phone. */
    fun bytes(): Long = db.bytes()

    /** Packs its database; how many bytes that freed. */
    fun pack(): Long = db.pack()

    fun close() = db.close()

    /** Reads in the file the history used to be in, or a backup brought back, once: it's gone after that. */
    private suspend fun moveIn() = withContext(Dispatchers.IO) {
        if (!old.exists()) return@withContext
        val plays = runCatching { AppJson.decodeFromString(ListSerializer(PlayEvent.serializer()), old.readText()) }.getOrElse {
            AppLog.w("History", "The play history's file couldn't be read, and is put aside: ${it.message}")
            old.renameTo(File(old.path + ".unread"))
            return@withContext
        }
        write { put(plays, here = true) }
        old.delete()
        AppLog.i("History", "${plays.size} plays read in from the file they were in")
    }

    /**
     * Puts in [plays], [here] on this phone or as Siansa Beats told of them. A play both know of, of one song at nearly
     * one time, is this phone's, which knows how long it was heard.
     */
    private suspend fun PlaysDao.put(plays: List<PlayEvent>, here: Boolean) {
        if (plays.isEmpty()) return
        val around = between(plays.minOf { it.at } - SAME_MS, plays.maxOf { it.at } + SAME_MS + plays.size)
        val others = Near(around.filter { it.here != here })
        val (known, new) = plays.map { it to others.like(it) }.partition { it.second != null }
        val replaced = if (here) known.mapNotNullTo(HashSet()) { it.second?.at } else emptySet()
        replaced.chunked(CHUNK).forEach { deletePlays(it) }
        val toPut = (if (here) known + new else new).map { it.first }
        val numbers = numbers(toPut)
        val taken = around.filter { it.at !in replaced }.associateTo(HashMap()) { it.at to it.n }
        putPlays(
            toPut.mapNotNull { play ->
                val n = numbers.getValue(play.song())
                var at = play.at
                while (taken[at].let { it != null && it != n }) at++
                if (taken.put(at, n) != null) null else PlayEntity(at, n, play.listenedMs, play.skipped, here)
            },
        )
    }

    /** The numbers of the songs these [plays] are of; those not heard before are added. */
    private suspend fun PlaysDao.numbers(plays: List<PlayEvent>): Map<List<String>, Long> {
        val numbers = HashMap<List<String>, Long>()
        val songs = plays.distinctBy { it.song() }
        for (some in songs.chunked(CHUNK)) {
            heard(some.map { it.id }.distinct(), some.filter { it.id.isEmpty() }.map { it.title }).forEach { numbers.putIfAbsent(listOf(it.songId, it.title, it.artist), it.n) }
        }
        val new = songs.filter { it.song() !in numbers }
        putHeard(new.map { HeardEntity(songId = it.id, title = it.title, artist = it.artist, genre = it.genre) }).forEachIndexed { i, n -> numbers[new[i].song()] = n }
        return numbers
    }

    /** What tells one song from another here. */
    private fun PlayEvent.song() = listOf(id, title, artist)

    /** Plays by their song, to look for one of the same song at nearly the same time. */
    private class Near(plays: List<PlayRow>) {
        private val byId = plays.filter { it.songId.isNotEmpty() }.groupBy { it.songId }
        private val byName = plays.groupBy { name(it.title, it.artist) }

        fun like(play: PlayEvent): PlayRow? =
            (byId[play.id].orEmpty() + byName[name(play.title, play.artist)].orEmpty()).filter { abs(it.at - play.at) <= SAME_MS }.minByOrNull { abs(it.at - play.at) }

        private fun name(title: String, artist: String) = SearchKey.compact(title) + SearchKey.MARK + SearchKey.compact(artist)
    }

    companion object {
        /** The file it was in until it got a database, and what a backup still has it as. */
        const val OLD_FILE = "history.json"
        private const val LATELY = 3000
        /** Two plays of one song that began this close are one: the phone and Siansa Beats note the start a moment apart. */
        private const val SAME_MS = 60_000L
        /** The most values in one question to the database, for each of its lists. */
        private const val CHUNK = 400
        private const val BEATS = "beats"
        private const val CLEARED = "cleared"

        /** Heard as far as a listen counts with most services: half of it, or four minutes. */
        private fun heardEnough(ms: Long, durationSec: Int): Boolean = durationSec > 0 && (ms >= durationSec * 500L || ms >= 240_000)

        /** Whether [user] has a play history on this phone. */
        fun exists(context: Context, user: Int): Boolean =
            context.getDatabasePath(UserFiles.scoped(UserFiles.PLAYS, user)).exists() || File(context.filesDir, UserFiles.scoped(OLD_FILE, user)).exists()

        /** Reads in what's still in [user]'s old file, before a backup's takes its place. */
        suspend fun settle(context: Context, user: Int) {
            if (!File(context.filesDir, UserFiles.scoped(OLD_FILE, user)).exists()) return
            val history = PlayHistory(context, user)
            try {
                history.count()
            } finally {
                history.close()
            }
        }

        /** Empties [user]'s history before a backup of another login's takes its place; it's opened again when the app starts again. */
        fun empty(context: Context, user: Int) {
            File(context.filesDir, UserFiles.scoped(OLD_FILE, user)).delete()
            val file = context.getDatabasePath(UserFiles.scoped(UserFiles.PLAYS, user))
            if (!file.exists()) return
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
                for (table in listOf("plays", "heard", "marks")) db.execSQL("DELETE FROM $table")
            }
        }
    }
}

private fun PlayRow.event() = PlayEvent(songId, title, artist, genre, at, heardMs, skipped)
