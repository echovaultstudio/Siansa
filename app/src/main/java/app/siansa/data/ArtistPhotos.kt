package app.siansa.data

import app.siansa.log.AppLog
import app.siansa.net.MusicSource
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.builtins.serializer
import java.util.concurrent.ConcurrentHashMap

/**
 * Artist photos for Home's artist radios (beta report 95a30366). Navidrome only fetches an artist's photo when the
 * artist is looked up (as their page does), and its picture id changes then; the library keeps the id from its last
 * sync, so Home showed the grey placeholder that id stands for while the artist's page had the photo. Each artist
 * shown is looked up the same way and their new picture id kept ([AnswerKind.PHOTO]): once a day for those with a
 * photo, and once per app run while they have none.
 *
 * Home reads [covers] for the new ids at once, without reloading (a reload would pick its artists again).
 */
class ArtistPhotos(private val source: MusicSource, private val library: LibraryRepository, private val answers: KeptAnswers) {
    private val done = ConcurrentHashMap.newKeySet<String>()
    private val _covers = MutableStateFlow<Map<String, String>>(emptyMap())
    /**
     * Artist id → their new picture id: for the artists refreshed this run, and those an earlier one found a photo of
     * who aren't in the library's list, which keeps the others' ([load]).
     */
    val covers: StateFlow<Map<String, String>> = _covers.asStateFlow()

    private val answered = ConcurrentHashMap.newKeySet<String>()

    private companion object {
        /** Up to this many artists asked for: each new photo shows as it's found. */
        const val AT_ONCE = 25
        /** More than that: new photos are handed over this many at a time. */
        const val TOGETHER = 200
    }

    /** The photos found of artists the library only knows by the songs they're featured on, before anything asks for one. */
    suspend fun load() {
        val found = library.answers(AnswerKind.PHOTO).associate { it.id to decode(it.value) }.filterValues(::isPhoto)
        val listed = library.artistIds(found.keys)
        _covers.update { found.filterKeys { it !in listed } + it }
    }

    private fun decode(value: String): String = runCatching { CacheJson.decodeFromString(String.serializer(), value) }.getOrDefault("")

    /** Whether [artistId]'s photo lookup has ended this run (it's looked up once): its picture won't change again. */
    fun lookedUp(artistId: String): Boolean = artistId in answered

    /**
     * Looks up [artists] not looked up yet this run; true when any picture id changed. [onProgress] hears how many of
     * them are done, of how many (Download all covers, which looks every artist up first).
     */
    suspend fun refresh(artists: List<Artist>, onProgress: (done: Int, of: Int) -> Unit = { _, _ -> }): Boolean = coroutineScope {
        val permits = Semaphore(3)
        val todo = artists.filter { done.add(it.id) }
        val finished = java.util.concurrent.atomic.AtomicInteger()
        // New ids are handed to the screens together: one at a time, a run over the whole library copied the map and
        // woke every screen that shows an artist 12,000 times (a log from use). A few artists (a row of Home)
        // still show at once.
        val found = ConcurrentHashMap<String, String>()
        val together = if (todo.size <= AT_ONCE) 1 else TOGETHER
        fun hand(all: Boolean) {
            if (found.isEmpty() || (!all && found.size < together)) return
            val batch = HashMap(found)
            batch.keys.forEach { found.remove(it) }
            _covers.update { it + batch }
        }
        val changed = todo.map { artist ->
            async {
                permits.withPermit {
                    runCatching {
                        val fresh = lookUp(artist)
                        if (newCover(artist.coverArt, fresh)) {
                            library.setArtistCover(artist.id, fresh!!)
                            found[artist.id] = fresh
                            hand(all = false)
                            true
                        } else {
                            false
                        }
                    }.onFailure {
                        if (it is kotlinx.coroutines.CancellationException) throw it
                        AppLog.d("Covers", "Artist photo for \"${artist.name}\" not refreshed: ${it.message}")
                    }.getOrDefault(false).also { answered.add(artist.id); onProgress(finished.incrementAndGet(), todo.size) }
                }
            }
        }.awaitAll().count { it }
        hand(all = true)
        if (changed > 0) {
            AppLog.i("Covers", "New photos for $changed of ${todo.size} artist(s) looked up")
        }
        changed > 0
    }

    /** [artist]'s picture id now: found earlier today, or asked of the server. */
    private suspend fun lookUp(artist: Artist): String? {
        val kept = answers.read(AnswerKind.PHOTO, artist.id, String.serializer())
        if (kept != null && isPhoto(kept.value) && answers.isNew(AnswerKind.PHOTO, kept)) return kept.value
        // Asking for the artist's info is what makes Navidrome fetch their photo; their page shows it, so it's kept.
        runCatching { source.artistInfo(artist.id) }.onSuccess { if (it.saysSomething) answers.keep(AnswerKind.ARTIST, artist.id, it, ArtistInfo.serializer()) }
        val now = source.artist(artist.id).artist.coverArt
        answers.keep(AnswerKind.PHOTO, artist.id, now.orEmpty(), String.serializer())
        return now
    }

    /** A picture id with a version is a photo the server has; without one it stands for its placeholder. */
    private fun isPhoto(coverId: String): Boolean = '_' in coverId && !coverId.endsWith("_0")
}

/**
 * [coverId] as an artist's newest picture id when it's an artist's (`ar-<id>`, with or without its `_<version>`) and a
 * newer one was looked up ([fresh]: artist id → picture id); any other id as it is.
 */
fun freshArtistCover(coverId: String, fresh: Map<String, String>): String {
    if (!coverId.startsWith("ar-") || fresh.isEmpty()) return coverId
    return fresh[coverId.removePrefix("ar-").substringBefore('_')] ?: coverId
}

/**
 * The picture id to keep for an artist when the library is read again: the server's ([incoming]), unless it carries no
 * version (`_<…>`) while the one kept does, for the same artist: then the kept one, which [ArtistPhotos] found by
 * looking the artist up (a sync would otherwise put back the id that stands for Navidrome's placeholder).
 */
fun keptArtistCover(incoming: String?, kept: String?): String? {
    if (kept == null || !kept.contains('_')) return incoming
    if (incoming != null && incoming.contains('_')) return incoming
    val base = kept.substringBefore('_')
    return if (incoming == null || incoming == base) kept else incoming
}

/** Whether the server's [fresh] picture id for an artist differs from the one kept ([kept]). */
internal fun newCover(kept: String?, fresh: String?): Boolean = !fresh.isNullOrBlank() && fresh != kept
