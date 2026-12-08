package app.siansa.mix

import android.content.Context
import app.siansa.AppGraph
import app.siansa.data.AppJson
import app.siansa.data.Users
import app.siansa.data.normalizeKey
import app.siansa.log.AppLog
import app.siansa.net.DeezerArtist
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import java.time.LocalDate

/** An artist you don't have yet, suggested because it's like artists you play. */
@Serializable
data class SuggestedArtist(
    val name: String,
    val photo: String,
    val albums: Int = 0,
    val fans: Int = 0,
    /** Deezer page, to listen or read more. */
    val link: String? = null,
    /** The artists you like that it's similar to, most liked first. */
    val because: List<String> = emptyList(),
)

/** [servers]: the users left out when these were made ("2,3"), so a change there makes them again. */
@Serializable
private data class SavedSuggestions(val date: String, val artists: List<SuggestedArtist>, val servers: String = "")

/** What Discover's server chips decide (issue #1600): which of your artists suggestions are made from. */
object SuggestionSeeds {
    /** The ids in a stored "2,3". */
    fun parse(stored: String): Set<Int> = stored.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()

    fun format(off: Set<Int>): String = off.sorted().joinToString(",")

    /**
     * [seeds] without the artists whose music is a left-out user's ([off]). [ownerOf] says whose an artist is, null
     * when the library doesn't have them (heard elsewhere, say): those stay, as no server is theirs to turn off.
     */
    fun kept(seeds: List<String>, off: Set<Int>, ownerOf: (String) -> Int?): List<String> =
        if (off.isEmpty()) seeds else seeds.filter { seed -> ownerOf(seed).let { it == null || it !in off } }

    /** [off] with [user] turned off or back on; never every one of [shown] off, as nothing would be left to go on. */
    fun toggled(off: Set<Int>, user: Int, shown: Collection<Int>): Set<Int> {
        val next = if (user in off) off - user else off + user
        return if (shown.all { it in next }) off else next.intersect(shown.toSet())
    }
}

/**
 * "Artists you might like": artists outside the library that are similar to the ones you play most.
 *
 * Similar artists come from Navidrome (its Last.fm agent, asked to include artists you don't have), and
 * from Deezer when Navidrome has too few. Deezer also gives each one a photo, its number of albums and
 * fans; artists without a photo are left out. Made once a day and kept on the phone.
 */
class ArtistSuggestions(private val graph: AppGraph) {
    private val lock = Mutex()
    private val prefs by lazy { graph.app.getSharedPreferences(app.siansa.data.Users.scoped("artist_suggestions"), Context.MODE_PRIVATE) }
    @Volatile private var memory: SavedSuggestions? = null

    /**
     * Today's artists, made once a day; again when the users left out ([serversOff], Discover's chips) changed.
     * Without those the listener said aren't for them ([hide]).
     */
    suspend fun today(serversOff: Set<Int> = emptySet()): List<SuggestedArtist> = lock.withLock {
        val date = LocalDate.now().toString()
        val servers = SuggestionSeeds.format(serversOff)
        val saved = memory ?: load()
        if (saved != null && saved.date == date && saved.servers == servers) return wanted(saved.artists)
        try {
            val artists = build(serversOff)
            SavedSuggestions(date, artists, servers).also { memory = it; save(it) }
            wanted(artists)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Suggest", "Couldn't find new artists: ${e.message}")
            wanted(saved?.takeIf { it.servers == servers }?.artists.orEmpty())
        }
    }

    /** Today's artists if they were already found today, without looking for new ones; for Home's notices (issue #784). */
    fun savedToday(): List<SuggestedArtist> {
        val saved = memory ?: load()
        return if (saved != null && saved.date == LocalDate.now().toString()) wanted(saved.artists) else emptyList()
    }

    /** "Not for me" (issue #1600): [name] isn't suggested again on this phone. */
    fun hide(name: String) {
        val hidden = prefs.getStringSet(KEY_HIDDEN, null).orEmpty() + normalizeKey(name)
        prefs.edit().putStringSet(KEY_HIDDEN, hidden).apply()
        AppLog.i("Suggest", "Not for me: $name (${hidden.size} left out)")
    }

    private fun wanted(artists: List<SuggestedArtist>): List<SuggestedArtist> {
        val hidden = prefs.getStringSet(KEY_HIDDEN, null).orEmpty()
        return if (hidden.isEmpty()) artists else artists.filter { normalizeKey(it.name) !in hidden }
    }

    /**
     * The artists you play most, the most played first, without those whose music is a left-out user's
     * ([serversOff]): what Discover goes on, for its artists (issue #1600) and its albums (#1603).
     */
    suspend fun yourArtists(serversOff: Set<Int>, limit: Int): List<String> {
        val top = graph.taste.profile().topArtists
        // Whose an artist of yours is: the other user's whose music it shows with, else the user in use's.
        val owners = HashMap<String, Int?>()
        if (serversOff.isNotEmpty()) top.forEach { name -> owners[name] = graph.library.artistByName(name)?.let { graph.guests.ownerOf(it.id) ?: Users.active } }
        return SuggestionSeeds.kept(top, serversOff, owners::get).take(limit)
    }

    private suspend fun build(serversOff: Set<Int>): List<SuggestedArtist> {
        if (!graph.library.isSynced) return emptyList()
        val seeds = yourArtists(serversOff, SEEDS)
        if (serversOff.isNotEmpty()) AppLog.i("Suggest", "Going on ${seeds.size} of your artists, ${serversOff.size} users left out")
        if (seeds.isEmpty()) return emptyList()

        // Navidrome first: it already knows these artists and asks Last.fm for similar ones.
        val similar = ArrayList<Pair<String, List<String>>>()
        val inLibrary = HashSet<String>()
        var fromNavidrome = 0
        for (seed in seeds) {
            val local = graph.library.artistByName(seed) ?: continue
            val info = runCatching { graph.source.artistInfo(local.id, includeNotPresent = true) }
                .onFailure { AppLog.d("Suggest", "No similar artists for $seed from Navidrome: ${it.message}") }
                .getOrNull() ?: continue
            for (a in info.similar) {
                val known = a.id?.let { graph.library.artist(it) } ?: graph.library.artistByName(a.name)
                if (known != null) inLibrary.add(normalizeKey(a.name))
            }
            similar.add(seed to info.similar.map { it.name })
            fromNavidrome += info.similar.size
        }

        // Deezer as well when Navidrome found little outside the library (no Last.fm agent, say).
        val deezer = HashMap<String, DeezerArtist>()
        var fromDeezer = 0
        if (SuggestionRanking.rank(similar, seeds, inLibrary::contains, LIMIT).size < LIMIT / 2) {
            for (seed in seeds.take(DEEZER_SEEDS)) {
                val related = runCatching { graph.deezer.findArtist(seed)?.let { graph.deezer.related(it.id) } }
                    .onFailure { AppLog.d("Suggest", "No similar artists for $seed from Deezer: ${it.message}") }
                    .getOrNull().orEmpty()
                related.forEach { a ->
                    deezer.putIfAbsent(normalizeKey(a.name), a)
                    if (graph.library.artistByName(a.name) != null) inLibrary.add(normalizeKey(a.name))
                }
                if (related.isNotEmpty()) similar.add(seed to related.map { it.name })
                fromDeezer += related.size
            }
        }

        val ranked = SuggestionRanking.rank(similar, seeds, inLibrary::contains, LOOKUPS)
        val result = ArrayList<SuggestedArtist>()
        val shown = HashSet<Long>()
        for (c in ranked) {
            if (result.size >= LIMIT) break
            val found = deezer[normalizeKey(c.name)] ?: runCatching { graph.deezer.findArtist(c.name) }.getOrNull()
            val photo = found?.photo ?: continue
            // Two spellings can lead to the same Deezer artist; Home needs each one once.
            if (!shown.add(found.id) || result.any { normalizeKey(it.name) == normalizeKey(found.name) }) continue
            if (graph.library.artistByName(found.name) != null) continue
            result.add(SuggestedArtist(found.name, photo, found.albums, found.fans, found.link, c.because))
        }
        AppLog.i(
            "Suggest",
            "${result.size} artists you might like, from ${seeds.size} you play most " +
                "(similar: $fromNavidrome from Navidrome, $fromDeezer from Deezer; ${inLibrary.size} already in the library)",
        )
        return result
    }

    private fun load(): SavedSuggestions? = runCatching {
        prefs.getString(KEY, null)?.let { AppJson.decodeFromString(SavedSuggestions.serializer(), it) }
    }.getOrNull()?.also { memory = it }

    private fun save(s: SavedSuggestions) {
        prefs.edit().putString(KEY, AppJson.encodeToString(SavedSuggestions.serializer(), s)).apply()
    }

    private companion object {
        const val KEY = "today"
        const val KEY_HIDDEN = "hidden"
        const val SEEDS = 6
        const val DEEZER_SEEDS = 4
        /** More than before Discover showed one of your artists at a time (issue #1600: it was 12), so each has a few. */
        const val LIMIT = 18
        /** Candidates looked up on Deezer for a photo: more than shown, since some have none. */
        const val LOOKUPS = 30
    }
}

/** Ranks similar artists across the artists you like. Pure, so it can be tested. */
object SuggestionRanking {
    data class Candidate(val name: String, val because: List<String>, val score: Double)

    /**
     * [similar]: for each artist you like (most liked first), the artists similar to it, most similar first.
     * Artists you like and artists [inLibrary] (by normalised name) are left out. An artist similar to
     * several you like comes first; then the more you like the artist, and the more similar, the higher.
     */
    fun rank(
        similar: List<Pair<String, List<String>>>,
        seeds: List<String>,
        inLibrary: (String) -> Boolean,
        limit: Int,
    ): List<Candidate> {
        val seedKeys = seeds.map(::normalizeKey).toSet()
        val seedRank = seeds.withIndex().associate { normalizeKey(it.value) to it.index }
        val names = HashMap<String, String>()
        val scores = HashMap<String, Double>()
        val because = HashMap<String, LinkedHashSet<String>>()
        for ((seed, list) in similar) {
            val seedWeight = 1.0 / (1 + 0.25 * (seedRank[normalizeKey(seed)] ?: seeds.size))
            list.withIndex().forEach { (i, name) ->
                val key = normalizeKey(name)
                if (key.isEmpty() || key in seedKeys || inLibrary(key)) return@forEach
                // The same seed listing an artist twice (Navidrome and Deezer) counts once, at its best.
                val reasons = because.getOrPut(key) { LinkedHashSet() }
                val closeness = 1.0 - i.coerceAtMost(19) / 20.0
                if (!reasons.add(seed)) return@forEach
                names.putIfAbsent(key, name)
                scores[key] = (scores[key] ?: 0.0) + seedWeight * closeness
            }
        }
        return scores.entries
            .sortedWith(compareByDescending<Map.Entry<String, Double>> { because[it.key]!!.size }.thenByDescending { it.value })
            .take(limit)
            .map { e ->
                val reasons = because[e.key]!!.sortedBy { seedRank[normalizeKey(it)] ?: Int.MAX_VALUE }
                Candidate(names[e.key]!!, reasons, e.value)
            }
    }
}
