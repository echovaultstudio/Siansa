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
    private val WORD = Regex("[^\\p{L}\\p{N}]+")
    private val OTHER_MUSIC = Regex("\\b(remix\\w*|live|acoustic|instrumental\\w*|demo\\w*|unplugged|sessions?)\\b", RegexOption.IGNORE_CASE)

    /** Words that say which release of an album it is, not which album: left out when two names are compared. */
    private val EDITION = setOf(
        "ep", "lp", "the", "a", "an", "and", "deluxe", "edition", "version", "remaster", "remastered", "expanded", "bonus", "anniversary",
        "mixed", "mix", "dj", "single", "album", "original", "explicit", "clean", "special", "collectors", "complete", "feat", "ft", "featuring",
    )

    /**
     * An album's name for telling whether the library has it: without what's in brackets ("(Deluxe Edition)",
     * "[2019 Remaster]"), case, accents and marks, as two releases of one album are one album to have.
     */
    fun key(title: String): String = normalizeKey(title.replace(EXTRA, "").ifBlank { title })

    /**
     * The words that tell an album apart (issue #1605; the owner, 8 Dec: "some show missing even though I have them,
     * maybe the names are slightly different"): its name without brackets, without its [artist]'s own name and without
     * the words that only say which release it is. Deezer's "fabric presents Chase & Status RTRN II FABRIC (Mixed)"
     * and a library's "Fabric Presents RTRN II Fabric" are the same words.
     */
    fun words(title: String, artist: String = ""): Set<String> {
        fun split(text: String) = WORD.split(normalizeKey(text.replace("&", " and "))).filter { it.isNotBlank() }
        val own = split(artist).toSet()
        // What's in brackets says which release it is ("(Deluxe)") and goes, unless it says it's other music: remixes,
        // a concert, an acoustic or instrumental take.
        val all = split(EXTRA.replace(title) { m -> if (OTHER_MUSIC.containsMatchIn(m.value)) " " + m.value else "" }.ifBlank { title })
        return (all.filter { it !in EDITION && it !in own }.ifEmpty { all.filter { it !in own }.ifEmpty { all } }).toSet()
    }

    /**
     * Whether the library has [title] by [artist]: one of its albums ([mine]) is the same words, or all of the
     * shorter name's words (two at least) are in the longer; or it's named after a song of theirs the library has
     * ([songs]): a single or an EP of a song on an album you own ("LOTUS", from "LOVE IS GOD") isn't missing.
     */
    fun had(title: String, artist: String, mine: Collection<String>, songs: Collection<String> = emptyList()): Boolean {
        val theirs = words(title, artist)
        if (theirs.isEmpty()) return false
        if (mine.any { m ->
                val own = words(m, artist)
                // The words one has and the other lacks mustn't say it's other music ("Count On Me" isn't its remixes).
                val apart = (own - theirs) + (theirs - own)
                own == theirs || (minOf(own.size, theirs.size) >= 2 && (own.containsAll(theirs) || theirs.containsAll(own)) && apart.none { OTHER_MUSIC.containsMatchIn(it) })
            }) return true
        return songs.any { words(it, artist) == theirs }
    }

    /**
     * The albums and EPs of [theirs] the library lacks, the newest first: [mine] are its albums' names by that
     * [artist], [songs] its songs' names by them.
     */
    fun missing(theirs: List<DeezerAlbum>, mine: Collection<String>, artist: String = "", songs: Collection<String> = emptyList()): MissingAlbums {
        val albums = theirs.filter { it.kind == "album" || it.kind == "ep" }.sortedByDescending { it.released }.distinctBy { words(it.title, artist) }
        // An EP named after a song you have is a single of it, not an album to count at all.
        val counted = albums.filter { a -> a.kind == "album" || !songs.any { words(it, artist) == words(a.title, artist) } || mine.any { words(it, artist) == words(a.title, artist) } }
        val lacking = counted.filter { !had(it.title, artist, mine, songs) }
        return MissingAlbums(counted.size - lacking.size, counted.size, lacking)
    }

    /** What of [theirs] came out in the last [NEW_DAYS] days and the library lacks: singles too, the newest first. */
    fun fresh(theirs: List<DeezerAlbum>, mine: Collection<String>, today: LocalDate, artist: String = "", songs: Collection<String> = emptyList()): List<DeezerAlbum> =
        theirs.filter { a -> daysAgo(a.released, today)?.let { it in 0..NEW_DAYS } == true && a.kind != "compile" }
            .sortedByDescending { it.released }
            .distinctBy { words(it.title, artist) }
            .filter { !had(it.title, artist, mine, songs) }

    /** The kinds a list can be narrowed to (issue #1605: "allow filtering new releases by single or album"). */
    enum class Kind(val label: String, val kinds: Set<String>) {
        ALL("All", emptySet()), ALBUMS("Albums", setOf("album")), EPS("EPs", setOf("ep")), SINGLES("Singles", setOf("single"))
    }

    /** Whether a release of the kind [kind] ("album", "ep", "single") shows under [filter]. */
    fun shows(filter: Kind, kind: String): Boolean = filter.kinds.isEmpty() || kind in filter.kinds

    /** The filters worth offering for releases of [kinds]: none when they're all one kind. */
    fun filters(kinds: Collection<String>): List<Kind> {
        val some = Kind.entries.filter { it != Kind.ALL && kinds.any { k -> k in it.kinds } }
        return if (some.size < 2) emptyList() else listOf(Kind.ALL) + some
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
                DiscoverAlbums.fresh(theirs, mine(name), LocalDate.now(), name, songs(name)).forEach { a -> found += NewRelease(name, a.id, a.title, a.released, a.kind, a.cover, a.link) }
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
        val found = DiscoverAlbums.missing(graph.deezer.albums(id), mine(artist), artist, songs(artist))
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

    /** The names of the library's songs by [artist]. */
    private suspend fun songs(artist: String): List<String> =
        graph.library.artistByName(artist)?.let { graph.library.songsOf(it) }.orEmpty().map { it.title }.distinct()

    private companion object {
        /** "releases2": what was kept before albums were matched by their words (issue #1605) is looked for again. */
        const val KEY = "releases2"
        /** How many of your artists are looked up, and how many releases are kept. */
        const val ARTISTS = 12
        const val MOST = 30
    }
}
