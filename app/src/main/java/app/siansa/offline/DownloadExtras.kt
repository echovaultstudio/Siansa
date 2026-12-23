package app.siansa.offline

import app.siansa.data.AnswerKind
import app.siansa.data.AppJson
import app.siansa.data.KeptAnswers
import app.siansa.data.LibraryRepository
import app.siansa.data.Lyrics
import app.siansa.data.Song
import app.siansa.data.db.AnswerEntity
import app.siansa.log.AppLog
import app.siansa.net.MusicSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** A downloaded song's lyrics as they're kept: that it has none is an answer too. */
@Serializable
data class KeptLyrics(val lyrics: Lyrics? = null)

/**
 * What goes with a downloaded song besides its file: its lyrics (unless that's off) and how it sounds (its loudness,
 * beats and key, from Siansa Beats or the Siansa plugin). With them lyrics, levelling and smooth fades work without a
 * connection. They're kept with the library ([AnswerKind.LYRICS], [AnswerKind.MEASURES]) for as long as the song is
 * downloaded, and never of songs that aren't: a whole library's lyrics would take more room than all the rest.
 */
class DownloadExtras(
    private val library: LibraryRepository,
    private val answers: KeptAnswers,
    private val source: MusicSource,
    /** The downloaded songs, from the app's list of them, so it's cheap to ask; null while that hasn't been read yet. */
    private val downloaded: () -> Map<String, Song>?,
    /** Whether lyrics are saved with downloads (Settings › Storage › Database). */
    private val lyricsOn: () -> Boolean,
    /** Whether the network may be used for downloads now. */
    private val mayFetch: () -> Boolean,
    /** Asks for the measures of these songs, which come back through [keepMeasures]; false when it can't be asked now. */
    private val measure: suspend (ids: List<String>) -> Boolean,
    private val scope: CoroutineScope,
) {
    @Volatile private var job: Job? = null
    /** Something is still to be looked for ([catchUp]). */
    @Volatile private var again = false

    /** The lyrics kept of [songId] and when they were asked for; null when nothing is kept. */
    suspend fun lyrics(songId: String): KeptAnswers.Kept<KeptLyrics>? = answers.read(AnswerKind.LYRICS, songId, KeptLyrics.serializer())

    /** The server's lyrics of [song] now; kept when it's a downloaded song. */
    suspend fun askLyrics(song: Song): Lyrics? = source.lyrics(song).also { found ->
        if (lyricsOn() && song.id in downloaded().orEmpty()) answers.keep(AnswerKind.LYRICS, song.id, KeptLyrics(found), KeptLyrics.serializer())
    }

    /**
     * [song]'s lyrics as they come: those kept of a downloaded song first, there without a connection too, then the
     * server's once the kept ones are a day old. Another song's are the server's. Null says it has none.
     */
    fun lyricsOf(song: Song): Flow<Lyrics?> = flow {
        val kept = lyrics(song.id)
        if (kept != null) {
            emit(kept.value.lyrics)
            if (answers.isNew(AnswerKind.LYRICS, kept)) return@flow
        }
        val now = try {
            askLyrics(song)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            kept ?: throw e
            AppLog.d("Lyrics", "Lyrics of ${song.id} not asked again (${e.message}): those kept with the download show")
            return@flow
        }
        if (kept == null || now != kept.value.lyrics) emit(now)
    }

    /**
     * Measures just asked for ([found]: song id → what was answered of it, null when that was nothing): those of
     * downloaded songs are kept. That there were none is kept too, so the song isn't asked for at every turn, and takes
     * nothing away that was measured before.
     */
    suspend fun keepMeasures(found: Map<String, JsonObject?>, at: Long) {
        val here = downloaded().orEmpty()
        val asked = found.filterKeys { it in here }
        if (asked.isEmpty()) return
        val before = library.answers(AnswerKind.MEASURES, asked.filterValues { it == null }.keys).associate { it.id to it.value }
        library.putAnswers(
            asked.map { (id, json) ->
                AnswerEntity(AnswerKind.MEASURES.key, id, json?.toString() ?: before[id] ?: NONE, if (json != null) at else at - MEASURE_AGAIN_MS + NONE_AGAIN_MS)
            },
        )
    }

    /** The measures kept of the songs [ids], as they were answered and when. */
    suspend fun measures(ids: List<String>): List<Pair<JsonObject, Long>> = library.answers(AnswerKind.MEASURES, ids).filter { it.value != NONE }
        .mapNotNull { row -> (runCatching { AppJson.parseToJsonElement(row.value) }.getOrNull() as? JsonObject)?.let { it to row.at } }

    /** Songs that aren't downloaded any more: what was kept of them goes with their files. */
    suspend fun forget(ids: Collection<String>) {
        library.deleteAnswers(AnswerKind.LYRICS, ids)
        library.deleteAnswers(AnswerKind.MEASURES, ids)
    }

    /**
     * Gets what downloaded songs don't have yet, in the background: after downloads finish, at the start, and when
     * lyrics are turned on; turned off, the lyrics kept go. Asked for while that's going on, it's done once more after.
     */
    fun catchUp(why: String) {
        again = true
        if (job?.isActive == true) return
        job = scope.launch {
            try {
                while (again) {
                    again = false
                    fetchMissing(why)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.d("Downloads", "Lyrics and measures of downloads stopped ($why): ${e.message}; they carry on at the next start")
            }
        }
    }

    /** Waits for what [catchUp] is getting. */
    internal suspend fun settled() = job?.join()

    private suspend fun fetchMissing(why: String) {
        // Not known yet: nothing is told apart from what went with its download.
        val songs = downloaded() ?: return
        // Of songs whose download went while something was being asked for them. A list with nothing in it isn't taken at
        // its word, as one that couldn't be read is empty too: what goes with a download goes when it's removed.
        if (songs.isNotEmpty()) forget((library.answerIds(AnswerKind.MEASURES) + library.answerIds(AnswerKind.LYRICS)).filter { it !in songs })
        if (!lyricsOn()) library.deleteAnswers(AnswerKind.LYRICS)
        if (songs.isEmpty() || !mayFetch()) return
        val measured = library.answerIds(AnswerKind.MEASURES, since = answers.now() - MEASURE_AGAIN_MS)
        val unmeasured = songs.keys.filter { it !in measured }
        for (some in unmeasured.chunked(MEASURES_AT_ONCE)) if (!mayFetch() || !measure(some)) break
        var lyrics = 0
        val have = library.answerIds(AnswerKind.LYRICS)
        for (some in songs.values.filter { it.id !in have }.chunked(LYRICS_AT_ONCE)) {
            if (!lyricsOn() || !mayFetch()) break
            coroutineScope { some.map { song -> async { askLyrics(song) } }.awaitAll() }
            lyrics += some.size
        }
        if (unmeasured.isNotEmpty() || lyrics > 0) AppLog.i("Downloads", "Beside ${songs.size} downloaded songs ($why): lyrics asked for $lyrics, measures for ${unmeasured.size}")
    }

    private companion object {
        /** Songs whose measures are asked for in one go; more is only more requests of the same size. */
        const val MEASURES_AT_ONCE = 500
        /** Measures are asked for again after a week: Siansa Beats may have analysed the song since. */
        const val MEASURE_AGAIN_MS = 7 * 24 * 60 * 60_000L
        /** Those of a song that had none, after a day. */
        const val NONE_AGAIN_MS = 24 * 60 * 60_000L
        /** What's kept of a song that had no measures. */
        const val NONE = "{}"
        /** Lyrics asked for side by side: a request each, so the server isn't flooded. */
        const val LYRICS_AT_ONCE = 3
    }
}
