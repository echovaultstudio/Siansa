package app.siansa.mix

import android.content.Context
import app.siansa.AppGraph
import app.siansa.data.Album
import app.siansa.data.JsonFile
import app.siansa.data.Song
import app.siansa.data.Users
import app.siansa.data.isoMillis
import app.siansa.log.AppLog
import app.siansa.net.soundSetUp
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** What a card of your own on Home's Made for you shows (issue #274), from what Navidrome can sort and group by. */
enum class CardKind(val label: String, val hint: String) {
    FORGOTTEN("Not played in a while", "Songs from albums you played a lot, but not in the last two months"),
    RANDOM("Random songs", "A different handful from your whole library each day"),
    GENRE("A genre", "Random songs of one genre"),
    YEARS("Years", "Random songs from a stretch of years, like the 90s"),
    NEWEST("Recently added", "Songs from the albums added last"),
    TOP_RATED("Top rated", "Songs from the albums you rated highest"),
    MOST_PLAYED("Most played", "Songs from the albums you play most"),
    FAVOURITE_ALBUMS("From favourite albums", "Songs from your favourite (starred) albums");
}

/** One card of your own: what it shows and the name you gave it. */
@Serializable
data class CustomCard(
    val id: String,
    val kind: CardKind,
    val title: String,
    val genre: String? = null,
    val fromYear: Int? = null,
    val toYear: Int? = null,
) {
    /** "Rock", "1990–1999", or the kind's own description. */
    val detail: String
        get() = when (kind) {
            CardKind.GENRE -> genre ?: kind.hint
            CardKind.YEARS -> "${fromYear ?: "?"}–${toYear ?: "?"}"
            else -> kind.hint
        }

    companion object {
        fun new(kind: CardKind, genre: String? = null, fromYear: Int? = null, toYear: Int? = null) = CustomCard(
            id = "card-" + UUID.randomUUID().toString().take(8),
            kind = kind,
            title = when (kind) {
                CardKind.GENRE -> genre?.let { "Your $it" } ?: kind.label
                CardKind.YEARS -> if (fromYear != null && toYear != null && fromYear % 10 == 0 && toYear == fromYear + 9) "Your %02ds".format(fromYear % 100) else kind.label
                else -> kind.label
            },
            genre = genre,
            fromYear = fromYear,
            toYear = toYear,
        )
    }
}

/**
 * The cards a player without a sound service starts with (issue #1981): made from tags and play counts alone, so they
 * work with a music server and nothing else. Rediscover, Recently added, and the decades the library has most of
 * ([songsByYear]: how many songs each year has), at most [StarterCards.DECADES], each with enough songs to fill a card.
 */
object StarterCards {
    const val DECADES = 2
    const val MIN_SONGS = 30

    fun of(songsByYear: Map<Int, Int>, thisYear: Int = LocalDate.now().year): List<CustomCard> =
        listOf(
            CustomCard.new(CardKind.FORGOTTEN).copy(title = "Rediscover"),
            CustomCard.new(CardKind.NEWEST),
        ) + decades(songsByYear, thisYear).map { from ->
            CustomCard.new(CardKind.YEARS, fromYear = from, toYear = from + 9).copy(title = "Your %02ds".format(from % 100))
        }

    /** The first years of the decades with the most songs, the fullest first; years no calendar has are left out. */
    fun decades(songsByYear: Map<Int, Int>, thisYear: Int = LocalDate.now().year): List<Int> =
        songsByYear.filterKeys { it in 1900..thisYear }.entries
            .groupBy({ it.key / 10 * 10 }, { it.value }).mapValues { it.value.sum() }
            .filterValues { it >= MIN_SONGS }.entries
            .sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenByDescending { it.key })
            .take(DECADES).map { it.key }

    /** Those of [starters] that [have] has no card like: the same kind, and for years the same first year. */
    fun missing(have: List<CustomCard>, starters: List<CustomCard>): List<CustomCard> =
        starters.filter { s -> have.none { it.kind == s.kind && (s.kind != CardKind.YEARS || it.fromYear == s.fromYear) } }
}

/** The last year of [year]'s decade: a card of a decade still running ends there, so it has the next years' songs too. */
private fun decadeEnd(year: Int) = year / 10 * 10 + 9

/** What a card needs before it can be added, or null when it's fine. */
fun cardProblem(card: CustomCard, thisYear: Int = LocalDate.now().year): String? = when {
    card.title.isBlank() -> "Give the card a name."
    card.kind == CardKind.GENRE && card.genre.isNullOrBlank() -> "Pick a genre."
    card.kind == CardKind.YEARS && (card.fromYear == null || card.toYear == null) -> "Fill in both years."
    card.kind == CardKind.YEARS && card.fromYear!! !in 1900..thisYear -> "The first year is from 1900 to $thisYear."
    card.kind == CardKind.YEARS && card.toYear!! !in 1900..decadeEnd(thisYear) -> "The second year is from 1900 to ${decadeEnd(thisYear)}."
    card.kind == CardKind.YEARS && card.fromYear!! > card.toYear!! -> "The first year comes before the second."
    else -> null
}

/** Albums played a lot but not since [cutoffMs] (ISO "played" dates from Navidrome); never-played ones don't count. */
fun forgottenAlbums(frequent: List<Album>, cutoffMs: Long): List<Album> =
    frequent.filter { a -> isoMillis(a.played)?.let { it < cutoffMs } ?: false }

/** At most [perAlbum] songs from each album, mixed together, at most [size] in all. */
fun spreadOverAlbums(byAlbum: List<List<Song>>, perAlbum: Int, size: Int, random: kotlin.random.Random = kotlin.random.Random.Default): List<Song> =
    byAlbum.flatMap { it.shuffled(random).take(perAlbum) }.distinctBy { it.id }.shuffled(random).take(size)

/**
 * Your own cards on Home's Made for you (issue #274), kept per user, and the songs for each. A card's songs
 * are made once a day (kept while the app runs), so opening it twice shows the same list.
 */
class MadeForYouCards(private val graph: AppGraph, context: Context) {
    private val json = JsonFile(File(context.filesDir, Users.scoped("made_for_you_cards.json")), ListSerializer(CustomCard.serializer())) { emptyList() }
    private val made = ConcurrentHashMap<String, List<Song>>()

    val state: StateFlow<List<CustomCard>?> = json.state

    suspend fun all(): List<CustomCard> = json.read()

    suspend fun get(id: String): CustomCard? = all().firstOrNull { it.id == id }

    suspend fun add(card: CustomCard) {
        json.update { it + card }
        AppLog.i("Cards", "Added card \"${card.title}\" (${card.kind.name.lowercase()})")
    }

    /** The starter cards this library has none like yet ([StarterCards]). */
    suspend fun missingStarters(): List<CustomCard> {
        val byYear = runCatching { graph.library.allSongs() }.getOrDefault(emptyList()).mapNotNull { it.year }.groupingBy { it }.eachCount()
        return StarterCards.missing(all(), StarterCards.of(byYear))
    }

    /** Adds the starter cards that aren't there yet; how many were added. */
    suspend fun addStarters(): Int {
        val add = missingStarters()
        if (add.isNotEmpty()) json.update { have -> have + StarterCards.missing(have, add) }
        AppLog.i("Cards", "Starter cards: ${add.size} added" + if (add.isEmpty()) "" else " (" + add.joinToString { it.title } + ")")
        return add.size
    }

    /**
     * A new player's cards, once its first sync has the library: the decades come from the songs' years. Nothing is
     * added when a sound service was set up meanwhile, which brings mixes of its own.
     */
    suspend fun addStartersAfterSync() {
        graph.sync.progress.first { it.phase == app.siansa.data.SyncPhase.DONE }
        if (graph.settings.current.soundSetUp) return
        addStarters()
    }

    suspend fun rename(id: String, title: String) {
        json.update { list -> list.map { if (it.id == id) it.copy(title = title.trim()) else it } }
    }

    suspend fun remove(id: String) {
        json.update { list -> list.filterNot { it.id == id } }
    }

    suspend fun move(id: String, by: Int) {
        json.update { list ->
            val i = list.indexOfFirst { it.id == id }
            val j = i + by
            if (i < 0 || j !in list.indices) list else list.toMutableList().apply { add(j, removeAt(i)) }
        }
    }

    /** Today's songs for [card]; [fresh] makes them again. */
    suspend fun songs(card: CustomCard, fresh: Boolean = false): List<Song> {
        val key = "${LocalDate.now()}-${card.id}-${card.kind}-${card.genre}-${card.fromYear}-${card.toYear}"
        if (!fresh) made[key]?.let { return it }
        val started = System.currentTimeMillis()
        val songs = when (card.kind) {
            CardKind.RANDOM -> graph.source.randomSongs(SIZE)
            CardKind.GENRE -> graph.source.randomSongs(SIZE, genre = card.genre)
            CardKind.YEARS -> graph.source.randomSongs(SIZE, fromYear = card.fromYear, toYear = card.toYear)
            CardKind.NEWEST -> fromAlbums(graph.source.albums("newest", 20, 0))
            CardKind.TOP_RATED -> fromAlbums(graph.source.albums("highest", 20, 0))
            CardKind.MOST_PLAYED -> fromAlbums(graph.source.albums("frequent", 20, 0))
            CardKind.FAVOURITE_ALBUMS -> fromAlbums(graph.source.albums("starred", 40, 0).shuffled().take(20))
            CardKind.FORGOTTEN -> {
                val cutoff = System.currentTimeMillis() - FORGOTTEN_DAYS * 24L * 60 * 60 * 1000
                fromAlbums(forgottenAlbums(graph.source.albums("frequent", 100, 0), cutoff).shuffled().take(20))
            }
        }
        AppLog.i("Cards", "\"${card.title}\": ${songs.size} songs in ${System.currentTimeMillis() - started}ms")
        made.keys.removeAll { !it.startsWith(LocalDate.now().toString()) }
        made[key] = songs
        return songs
    }

    /** A few songs from each album, from the synced library when it has the album, otherwise from Navidrome. */
    private suspend fun fromAlbums(albums: List<Album>): List<Song> {
        val byAlbum = albums.map { a ->
            (graph.library.album(a.id)?.let { graph.library.songsOf(it) }).orEmpty()
                .ifEmpty { runCatching { graph.source.album(a.id).songs }.getOrDefault(emptyList()) }
        }
        return spreadOverAlbums(byAlbum, perAlbum = 4, size = SIZE)
    }

    private companion object {
        const val SIZE = 50
        const val FORGOTTEN_DAYS = 60
    }
}
