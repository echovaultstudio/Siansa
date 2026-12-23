package app.siansa.data

import app.siansa.data.db.AnswerEntity
import app.siansa.log.AppLog
import app.siansa.net.AlbumInfo
import app.siansa.net.MusicSource
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable

/**
 * What's asked of a server and kept: its [key] in the database and for how long an answer counts as new. [lasts]: it's
 * kept for as long as what it's about; the others go once nobody has asked for months.
 */
enum class AnswerKind(val key: String, val freshMs: Long, val lasts: Boolean = false) {
    /** An artist's biography, links and similar artists, from the music server. */
    ARTIST("artist", DAY_MS),
    /** Artists that sound like one, from Siansa Beats or the Siansa plugin. */
    ALIKE("alike", DAY_MS),
    /** An artist's popular songs ([TopSongs]). */
    POPULAR("popular", TOP_SONGS_FRESH_MS),
    /** An artist's picture id, found by looking them up ([ArtistPhotos]). */
    PHOTO("photo", DAY_MS),
    /** What an album's page shows that the library's list of albums doesn't have ([AlbumExtra]); asked for with its stars and plays. */
    ALBUM("album", HOUR_MS),
    /** A server's playlist, whose songs are beside it ([PlaylistCache]). */
    PLAYLIST("playlist", 0, lasts = true),
    /** A downloaded song's lyrics ([app.siansa.offline.DownloadExtras]). */
    LYRICS("lyrics", DAY_MS, lasts = true),
    /** A downloaded song's loudness, beats and key, as Siansa Beats or the plugin answered ([app.siansa.offline.DownloadExtras]). */
    MEASURES("measures", 0, lasts = true),
}

private const val HOUR_MS = 60L * 60 * 1000
private const val DAY_MS = 24 * HOUR_MS

/** What a server says of an album besides what the library's list of albums has: its discs' names, version, first year, every genre and artist. */
@Serializable
data class AlbumExtra(val discTitles: Map<Int, String> = emptyMap(), val info: AlbumInfo = AlbumInfo(), val artists: List<ArtistRef> = emptyList()) {
    /** This, with what it doesn't say as [older] had it: a server's list of albums can say less than an album's own answer. */
    fun over(older: AlbumExtra): AlbumExtra = AlbumExtra(
        discTitles.ifEmpty { older.discTitles },
        AlbumInfo(
            info.version ?: older.info.version, info.originalYear ?: older.info.originalYear, info.labels.ifEmpty { older.info.labels },
            info.genres.ifEmpty { older.info.genres }, info.moods.ifEmpty { older.info.moods }, info.explicit ?: older.info.explicit,
        ),
        artists.ifEmpty { older.artists },
    )
}

/**
 * What servers answered about artists, albums and playlists, kept with the library: a page has it from its first moment,
 * also without a connection, and asks again behind that once it's no longer new.
 */
class KeptAnswers(private val library: LibraryRepository, internal val now: () -> Long = System::currentTimeMillis) {
    /** An answer and when it was asked. */
    class Kept<T>(val value: T, val at: Long)

    /** The answer of [kind] about [id] that's kept, however old; null when there's none (or it can't be read any more). */
    suspend fun <T : Any> read(kind: AnswerKind, id: String, serializer: KSerializer<T>): Kept<T>? {
        val row = library.answer(kind.key, id) ?: return null
        return valueOf(row, serializer)?.let { Kept(it, row.at) }
    }

    suspend fun <T> keep(kind: AnswerKind, id: String, value: T, serializer: KSerializer<T>, at: Long = now()) = library.putAnswers(listOf(entity(kind, id, value, serializer, at)))

    fun isNew(kind: AnswerKind, kept: Kept<*>): Boolean = now() - kept.at in 0 until kind.freshMs

    /**
     * The answer of [kind] about [id]: the kept one while it's new, else what [ask] says now, which is kept in its place.
     * When it can't be asked, or says nothing any more ([says]), the kept one is it, however old.
     */
    suspend fun <T : Any> answer(kind: AnswerKind, id: String, serializer: KSerializer<T>, says: (T) -> Boolean = { true }, ask: suspend () -> T): T {
        val kept = read(kind, id, serializer)?.takeIf { says(it.value) }
        if (kept != null && isNew(kind, kept)) return kept.value
        val asked = try {
            ask()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            kept ?: throw e
            AppLog.d("Library", "${kind.key} $id not asked again (${e.message}): what was kept shows")
            return kept.value
        }
        if (!says(asked)) return kept?.value ?: asked
        keep(kind, id, asked, serializer)
        return asked
    }

    /** An artist's biography and similar artists, as kept; null when they were never asked for. */
    suspend fun artistInfoHere(id: String): ArtistInfo? = read(AnswerKind.ARTIST, id, ArtistInfo.serializer())?.value

    /** An artist's biography and similar artists: the kept ones while they're new, else asked of [source]. */
    suspend fun artistInfo(id: String, source: MusicSource): ArtistInfo =
        answer(AnswerKind.ARTIST, id, ArtistInfo.serializer(), says = { it.saysSomething }) { source.artistInfo(id) }

    /** Answers nobody has asked for again in half a year go. */
    suspend fun tidy() = library.deleteOldAnswers(now() - MOST_AGE_MS)

    companion object {
        /** Answers nobody has asked for again in this long go, unless they [AnswerKind.lasts]. */
        const val MOST_AGE_MS = 180 * DAY_MS

        /** What a kept answer says; null when it can't be read any more. */
        fun <T : Any> valueOf(row: AnswerEntity, serializer: KSerializer<T>): T? = runCatching { CacheJson.decodeFromString(serializer, row.value) }
            .onFailure { AppLog.w("Library", "What was kept of ${row.kind} ${row.id} couldn't be read: ${it.message}") }.getOrNull()

        fun <T> entity(kind: AnswerKind, id: String, value: T, serializer: KSerializer<T>, at: Long) = AnswerEntity(kind.key, id, CacheJson.encodeToString(serializer, value), at)
    }
}
