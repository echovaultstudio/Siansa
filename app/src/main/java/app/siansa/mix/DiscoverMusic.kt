package app.siansa.mix

import android.content.Context
import app.siansa.AppGraph
import app.siansa.data.AppJson
import app.siansa.data.Users
import app.siansa.data.normalizeKey
import app.siansa.log.AppLog
import app.siansa.net.DeezerAlbum
import app.siansa.net.DeezerApi
import app.siansa.net.DeezerPreview
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Something new from an artist you play: who, and what (issue #1603). */
@Serializable
data class NewRelease(val artist: String, val id: Long, val title: String, val released: String, val kind: String, val cover: String? = null, val link: String? = null)

/** An artist's albums you don't have: how many of theirs the library has, of how many, and the ones it lacks. */
data class MissingAlbums(val have: Int, val total: Int, val albums: List<DeezerAlbum>)

@Serializable
private data class SavedReleases(val date: String, val servers: String, val releases: List<NewRelease>)

/**
 * What Discover says of albums (issue #1603; the owner, 8 Dec: "new albums and singles from artists you already play
 * that aren't in your library yet", "for an artist you play, the albums you don't have"). Pure, so it's tested.
 */
object DiscoverAlbums {
    /** How long something counts as new. */
    const val NEW_DAYS = 90L

    private val EXTRA = Regex("\\s*[(\\[][^)\\]]*[)\\]]")

    /**
     * An album's name for telling whether the library has it: without what's in brackets ("(Deluxe Edition)",
     * "[2019 Remaster]"), case, accents and marks, as two releases of one album are one album to have.
     */
    fun key(title: String): String = normalizeKey(title.replace(EXTRA, "").ifBlank { title })

    /** The albums and EPs of [theirs] the library ([mine], its albums' names by that artist) lacks, the newest first. */
    fun missing(theirs: List<DeezerAlbum>, mine: Collection<String>): MissingAlbums {
        val owned = mine.map(::key).toSet()
        val albums = theirs.filter { it.kind == "album" || it.kind == "ep" }.sortedByDescending { it.released }.distinctBy { key(it.title) }
        val lacking = albums.filter { key(it.title) !in owned }
        return MissingAlbums(albums.size - lacking.size, albums.size, lacking)
    }

    /** What of [theirs] came out in the last [NEW_DAYS] days and the library lacks: singles too, the newest first. */
    fun fresh(theirs: List<DeezerAlbum>, mine: Collection<String>, today: LocalDate): List<DeezerAlbum> {
        val owned = mine.map(::key).toSet()
        return theirs.filter { a -> daysAgo(a.released, today)?.let { it in 0..NEW_DAYS } == true && a.kind != "compile" }
            .sortedByDescending { it.released }
            .distinctBy { key(it.title) }
            .filter { key(it.title) !in owned }
    }

    private fun daysAgo(released: String, today: LocalDate): Long? =
        runCatching { ChronoUnit.DAYS.between(LocalDate.parse(released), today) }.getOrNull()

    /** "Album", "EP", "Single". */
    fun kindWord(kind: String): String = when (kind) {
        "ep" -> "EP"
        "single" -> "Single"
        else -> "Album"
    }

    /** "today", "yesterday", "5 days ago", "3 weeks ago", "2 months ago"; "" when the day isn't known. */
    fun ago(released: String, today: LocalDate): String {
        val days = daysAgo(released, today) ?: return ""
        return when {
            days <= 0 -> "today"
            days == 1L -> "yesterday"
            days < 14 -> "$days days ago"
            days < 60 -> "${days / 7} weeks ago"
            else -> "${days / 30} months ago"
        }
    }

    /** The year an album came out, or "" when Deezer doesn't say. */
    fun year(released: String): String = released.take(4).takeIf { it.length == 4 && it.all(Char::isDigit) }.orEmpty()
}

/**
 * Discover's new releases and missing albums (issue #1603), from Deezer's public catalogue: only artist names are
 * sent. New releases are looked for once a day and kept on the phone; an artist's missing albums once a day when
 * they're picked.
 */
class DiscoverMusic(private val graph: AppGraph) {
    private val lock = Mutex()
    private val prefs by lazy { graph.app.getSharedPreferences(Users.scoped("discover_music"), Context.MODE_PRIVATE) }
    private val missing = HashMap<String, MissingAlbums>()
    private val deezerIds = HashMap<String, Long?>()
    private var missingDay = ""

    /** What the artists you play most put out lately that the library lacks, the newest first. */
    suspend fun releases(serversOff: Set<Int>): List<NewRelease> = lock.withLock {
        val date = LocalDate.now().toString()
        val servers = SuggestionSeeds.format(serversOff)
        val saved = runCatching { prefs.getString(KEY, null)?.let { AppJson.decodeFromString(SavedReleases.serializer(), it) } }.getOrNull()
        if (saved != null && saved.date == date && saved.servers == servers) return saved.releases
        try {
            val found = ArrayList<NewRelease>()
            val artists = graph.suggestions.yourArtists(serversOff, ARTISTS)
            for (name in artists) {
                val id = deezerId(name) ?: continue
                val theirs = runCatching { graph.deezer.albums(id) }.onFailure { AppLog.d("Discover", "No albums of $name from Deezer: ${it.message}") }.getOrNull() ?: continue
                DiscoverAlbums.fresh(theirs, mine(name), LocalDate.now()).forEach { a -> found += NewRelease(name, a.id, a.title, a.released, a.kind, a.cover, a.link) }
            }
            val releases = found.sortedByDescending { it.released }.take(MOST)
            prefs.edit().putString(KEY, AppJson.encodeToString(SavedReleases.serializer(), SavedReleases(date, servers, releases))).apply()
            AppLog.i("Discover", "${releases.size} new releases from ${artists.size} of your artists")
            releases
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Discover", "Couldn't look for new releases: ${e.message}")
            saved?.takeIf { it.servers == servers }?.releases.orEmpty()
        }
    }

    /** The albums of [artist], one of yours, that the library lacks; null when Deezer doesn't know the artist. */
    suspend fun missing(artist: String): MissingAlbums? = lock.withLock {
        val date = LocalDate.now().toString()
        if (missingDay != date) { missing.clear(); missingDay = date }
        missing[normalizeKey(artist)]?.let { return it }
        val id = deezerId(artist) ?: return null
        val found = DiscoverAlbums.missing(graph.deezer.albums(id), mine(artist))
        AppLog.i("Discover", "$artist: ${found.have} of ${found.total} albums in the library")
        missing[normalizeKey(artist)] = found
        found
    }

    /** Thirty seconds of a suggested artist's most played song. */
    suspend fun artistPreview(artist: SuggestedArtist): DeezerPreview? =
        (DeezerApi.artistIdOf(artist.link) ?: deezerId(artist.name))?.let { graph.deezer.artistPreview(it) }

    private suspend fun deezerId(name: String): Long? =
        deezerIds.getOrPut(normalizeKey(name)) { runCatching { graph.deezer.findArtist(name)?.id }.getOrNull() }

    /** The names of the library's albums by [artist]. */
    private suspend fun mine(artist: String): List<String> =
        graph.library.artistByName(artist)?.let { graph.library.albumsOf(it) }.orEmpty().map { it.name }

    private companion object {
        const val KEY = "releases"
        /** How many of your artists are looked up, and how many releases are kept. */
        const val ARTISTS = 12
        const val MOST = 30
    }
}
