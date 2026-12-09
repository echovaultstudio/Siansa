package app.siansa.mix

import android.content.Context
import app.siansa.AppGraph
import app.siansa.data.AppJson
import app.siansa.data.Users
import app.siansa.data.normalizeKey
import app.siansa.log.AppLog
import app.siansa.net.TicketmasterBusyException
import app.siansa.net.TicketmasterEvent
import app.siansa.net.TicketmasterKeyException
import app.siansa.situation.FoundPlace
import app.siansa.situation.OpenMeteoPlaces
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.Request
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** A concert near you by an artist you play, or one suggested to you (issue #1607). */
@Serializable
data class Concert(
    val id: String,
    val artist: String,
    /** What Ticketmaster calls the evening, when it's more than the artist's name; else "". */
    val name: String,
    val date: String,
    val time: String = "",
    val venue: String = "",
    val city: String = "",
    val country: String = "",
    val link: String? = null,
    /** The artist of yours they're like, for one suggested to you; "" for an artist you play. */
    val like: String = "",
    /** In your town: Siansa Beats looks across a continent too (0.93.1), and says which are the town's. */
    val near: Boolean = true,
    /** The artist's picture (Siansa Beats 0.93.3, from Deezer); null when there's none. */
    val photo: String? = null,
)

/**
 * One artist's concerts, as Discover shows them (the owner, 9 Dec: "group artists so all concerts fall under the one
 * group after expanding. With a special mark if the artist is performing in your home town"): the soonest first;
 * [home], one of them is in your town.
 */
data class ConcertGroup(val artist: String, val concerts: List<Concert>, val home: Boolean) {
    val next: Concert get() = concerts.first()
    val photo: String? get() = concerts.firstNotNullOfOrNull { it.photo }
}

/**
 * What Discover shows of concerts: where it looked, what it found, and what went wrong if something did. [beats]: found
 * by Siansa Beats in Google's listings (0.93), not by Ticketmaster; [setUp]: nothing can look yet, so it says what's
 * needed.
 */
data class ConcertsFound(val place: String, val concerts: List<Concert>, val problem: String? = null, val beats: Boolean = false, val setUp: Boolean = false, val area: String = "")

/** Siansa Beats' answer of `GET /api/v1/concerts` (0.93): on while a town and a key are set there. */
@Serializable
internal data class BeatsConcertsAnswer(val on: Boolean = false, val town: String = "", val area: String = "", val concerts: List<Concert> = emptyList())

/** An artist to look for concerts by: [like] the artist of yours they're like, "" for one you play. */
data class ConcertArtist(val name: String, val like: String = "")

@Serializable
private data class SavedConcerts(val date: String, val ask: String, val place: String, val concerts: List<Concert>)

@Serializable
private data class SavedPlace(val asked: String, val name: String, val country: String, val latitude: Double, val longitude: Double)

/** What Discover says of concerts (issue #1607). Pure, so it's tested. */
object ConcertRules {
    /** How far to look, in km; the first is the one a new listener gets. */
    val DISTANCES = listOf(50, 100, 250, 500)
    const val DISTANCE = 100

    /** A distance that isn't one of [DISTANCES] (an older or a broken setting) is the usual one. */
    fun km(saved: Int): Int = if (saved in DISTANCES) saved else DISTANCE

    /** Whether Concerts can ask at all: it needs a key and a town. */
    fun ready(key: String, town: String): Boolean = key.isNotBlank() && town.isNotBlank()

    /**
     * Who to look for: the artists you play first, then the ones suggested to you that aren't among them, each once.
     */
    fun artists(yours: List<String>, suggested: List<SuggestedArtist>, most: Int): List<ConcertArtist> {
        val seen = HashSet<String>()
        val out = ArrayList<ConcertArtist>()
        yours.forEach { if (seen.add(normalizeKey(it))) out += ConcertArtist(it) }
        suggested.forEach { s -> if (seen.add(normalizeKey(s.name))) out += ConcertArtist(s.name, s.because.firstOrNull().orEmpty().ifBlank { "your artists" }) }
        return out.take(most)
    }

    /**
     * The events that are [artist]'s own: Ticketmaster looks for the name as a word anywhere, so only the ones that
     * name the artist among who plays are kept (a search for "Air" finds much else).
     */
    fun of(artist: ConcertArtist, events: List<TicketmasterEvent>, today: LocalDate): List<Concert> {
        val key = normalizeKey(artist.name)
        return events.filter { e -> e.date >= today.toString() && e.artists.any { normalizeKey(it) == key } }.map { e ->
            Concert(e.id, artist.name, e.name.takeIf { normalizeKey(it) != key }.orEmpty(), e.date, e.time, e.venue, e.city, e.country, e.link, artist.like)
        }
    }

    /** Each concert once, in the order given (Siansa Beats': the town's first), no more than [most]. */
    fun asGiven(found: List<Concert>, most: Int): List<Concert> = found.distinctBy { it.id }.take(most)

    /** Each concert once (two of your artists can share an evening), the soonest first, no more than [most]. */
    fun listed(found: List<Concert>, most: Int): List<Concert> = found.distinctBy { it.id }.sortedWith(compareBy({ it.date }, { it.time })).take(most)

    /** The month and the day for a concert's date tile: "MAR" and "14". */
    fun tile(date: String): Pair<String, String> = runCatching {
        val day = LocalDate.parse(date)
        day.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).uppercase(Locale.ROOT) to day.dayOfMonth.toString()
    }.getOrDefault("" to "")

    /**
     * [concerts] by artist: those with an evening in your town first ([marksHome]: only Siansa Beats says which are),
     * then the soonest; each artist's soonest first.
     */
    fun groups(concerts: List<Concert>, marksHome: Boolean): List<ConcertGroup> =
        concerts.groupBy { it.artist }.map { (artist, list) ->
            ConcertGroup(artist, list.sortedWith(compareBy({ it.date }, { it.time })), marksHome && list.any { it.near })
        }.sortedWith(compareBy({ !it.home }, { it.next.date }, { it.next.time }))

    /** "3 concerts · next Sat 14 Mar, Berlin". */
    fun groupLine(group: ConcertGroup): String {
        val n = group.concerts.size
        val next = group.next
        val day = runCatching { LocalDate.parse(next.date) }.getOrNull()
            ?.let { "${it.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} ${it.dayOfMonth} ${it.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)}" }
        val where = next.city.ifBlank { next.venue }
        return (if (n == 1) "1 concert" else "$n concerts") + (day?.let { " · next $it" + if (where.isNotBlank()) ", $where" else "" } ?: "")
    }

    /** "Sat · 20:00 · 3Arena, Dublin", with the year when it isn't this one: "Sat · 2028 · …". */
    fun line(concert: Concert, today: LocalDate): String = buildList {
        runCatching { LocalDate.parse(concert.date) }.getOrNull()?.let { day ->
            add(day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH))
            if (day.year != today.year) add(day.year.toString())
        }
        if (concert.time.isNotBlank()) add(concert.time)
        // Its country too when it isn't in your town (Siansa Beats' area, 0.93.1): "Columbiahalle, Berlin, Germany".
        listOf(concert.venue, concert.city, if (concert.near) "" else concert.country).filter { it.isNotBlank() }.joinToString(", ").takeIf { it.isNotBlank() }?.let(::add)
    }.joinToString(" · ")

    /** Why it's shown: "You play them", or "Like Hozier". */
    fun why(concert: Concert): String = if (concert.like.isBlank()) "You play them" else "Like ${concert.like}"

    /**
     * Why Siansa Beats' concerts weren't read, as Discover says it (Gitar, #1627): one older than 0.93 has none to give;
     * else it couldn't be reached.
     */
    fun beatsProblem(message: String?): String =
        if (message.orEmpty().let { it.contains("doesn't have this yet") || it.contains("404") }) "Concerts need Siansa Beats 0.93 or newer, or a Ticketmaster key in Discover settings."
        else "Couldn't reach Siansa Beats for concerts. Try again later."

    /** "Dublin, Ireland". */
    fun placeName(place: FoundPlace): String = listOf(place.name, place.country).filter { it.isNotBlank() }.joinToString(", ")
}

/**
 * Concerts near a town by the artists you play and the ones suggested to you (issue #1607; the owner, 8 Dec:
 * "upcoming concerts", "I want something that's free"). From Ticketmaster with the listener's own key, asked once a
 * day; the town is typed and found with Open-Meteo, so no position is read from the phone.
 */
class Concerts(private val graph: AppGraph) {
    private val lock = Mutex()
    private val prefs by lazy { graph.app.getSharedPreferences(Users.scoped("discover_concerts"), Context.MODE_PRIVATE) }

    /**
     * The concerts by [yours] (the artists Discover goes on, from Siansa Beats) and [suggested] (the artists like
     * them), with the servers [serversOff] left out.
     */
    suspend fun near(serversOff: Set<Int>, yours: List<String>, suggested: List<SuggestedArtist>): ConcertsFound = lock.withLock {
        val settings = graph.settings.current
        // Siansa Beats' first, while it looks for them (0.93; for now, the owner, 9 Dec): Ticketmaster stays for a key here.
        val beats = fromBeats()
        if (beats.found != null) return beats.found
        // Nothing to ask here either: what's needed, or why Siansa Beats' weren't read (Gitar: not "set them up" again).
        if (!ConcertRules.ready(settings.concertKey, settings.concertTown)) return ConcertsFound("", emptyList(), beats.problem, setUp = beats.problem == null)
        val town = settings.concertTown.trim()
        val km = ConcertRules.km(settings.concertKm)
        val date = LocalDate.now().toString()
        // The key isn't part of what's kept: only that there was one.
        val ask = listOf(SuggestionSeeds.format(serversOff), normalizeKey(town), km, settings.discoverArtists).joinToString("|")
        val saved = runCatching { prefs.getString(KEY, null)?.let { AppJson.decodeFromString(SavedConcerts.serializer(), it) } }.getOrNull()
        if (saved != null && saved.date == date && saved.ask == ask) return ConcertsFound(saved.place, saved.concerts)
        try {
            val place = place(town) ?: return ConcertsFound(town, emptyList(), "No town called “$town” was found. Check its name in Discover settings.")
            val where = ConcertRules.placeName(place)
            val artists = ConcertRules.artists(yours.take(YOURS), if (settings.discoverArtists) suggested.take(SUGGESTED) else emptyList(), YOURS + SUGGESTED)
            val found = ArrayList<Concert>()
            val today = LocalDate.now()
            var stopped = false
            for ((i, artist) in artists.withIndex()) {
                // Ticketmaster takes five questions a second: these go one at a time, slower than that.
                if (i > 0) delay(PAUSE_MS)
                try {
                    found += ConcertRules.of(artist, graph.ticketmaster.events(settings.concertKey, artist.name, place.latitude, place.longitude, km), today)
                } catch (e: TicketmasterBusyException) {
                    AppLog.w("Discover", "Ticketmaster is asked too often: stopped after $i of ${artists.size} artists")
                    stopped = true
                    break
                }
            }
            val concerts = ConcertRules.listed(found, MOST)
            // Stopped early (Gitar, #1608): shown, but not kept for the day, so the next visit asks again.
            if (stopped) return ConcertsFound(where, concerts, if (concerts.isEmpty()) "Ticketmaster is busy. Try again in a minute." else null)
            prefs.edit().putString(KEY, AppJson.encodeToString(SavedConcerts.serializer(), SavedConcerts(date, ask, where, concerts))).apply()
            AppLog.i("Discover", "${concerts.size} concerts within $km km of $where by ${artists.size} artists")
            ConcertsFound(where, concerts)
        } catch (e: CancellationException) {
            throw e
        } catch (e: TicketmasterKeyException) {
            AppLog.w("Discover", "Ticketmaster didn't accept the key")
            ConcertsFound(town, emptyList(), "Ticketmaster didn't accept the key. Check it in Discover settings.")
        } catch (e: Exception) {
            AppLog.w("Discover", "Couldn't look for concerts: ${e.message}")
            val kept = saved?.takeIf { it.ask == ask }
            ConcertsFound(kept?.place ?: town, kept?.concerts.orEmpty().filter { it.date >= date }, if (kept == null) "Couldn't reach Ticketmaster. Try again later." else null)
        }
    }

    /**
     * Siansa Beats' concerts for this listener (0.93), while it has a town and a key; null when it isn't set up, has
     * none set, or can't be reached (Ticketmaster then, if its key is here).
     */
    private suspend fun fromBeats(): FromBeats {
        val s = graph.settings.current
        if (!s.beatsReady) return FromBeats()
        return try {
            val path = "/api/v1/concerts?user=" + java.net.URLEncoder.encode(app.siansa.net.BeatsListens.listener(s), "UTF-8") +
                "&tz=" + java.net.URLEncoder.encode(java.time.ZoneId.systemDefault().id, "UTF-8")
            val answer = AppJson.decodeFromJsonElement(BeatsConcertsAnswer.serializer(), graph.beats.get(path))
            // In Siansa Beats' order: the town's first, then the rest of the area (0.93.1).
            if (!answer.on) FromBeats() else FromBeats(ConcertsFound(answer.town, ConcertRules.asGiven(answer.concerts, BEATS_MOST), beats = true, area = answer.area))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Discover", "Siansa Beats' concerts weren't read: ${e.message}")
            FromBeats(problem = ConcertRules.beatsProblem(e.message))
        }
    }

    /** What Siansa Beats gave: its concerts, or why they couldn't be read; neither while it has none set up. */
    private data class FromBeats(val found: ConcertsFound? = null, val problem: String? = null)

    /** Where [town] is: kept once found, so Open-Meteo is asked again only when the town typed changes. */
    private suspend fun place(town: String): FoundPlace? {
        val asked = normalizeKey(town)
        runCatching { prefs.getString(PLACE, null)?.let { AppJson.decodeFromString(SavedPlace.serializer(), it) } }.getOrNull()
            ?.takeIf { it.asked == asked }?.let { return FoundPlace(it.name, it.country, it.latitude, it.longitude) }
        val answer = withContext(Dispatchers.IO) {
            graph.http.newCall(Request.Builder().url(OpenMeteoPlaces.url(town)).build()).execute().use { r ->
                if (!r.isSuccessful) error("Open-Meteo answered HTTP ${r.code}")
                r.body?.string().orEmpty()
            }
        }
        val found = OpenMeteoPlaces.parse(answer) ?: return null
        prefs.edit().putString(PLACE, AppJson.encodeToString(SavedPlace.serializer(), SavedPlace(asked, found.name, found.country, found.latitude, found.longitude))).apply()
        AppLog.i("Discover", "Concerts are looked for around ${ConcertRules.placeName(found)}")
        return found
    }

    private companion object {
        const val KEY = "concerts"
        const val PLACE = "place"
        /** How many of your artists, and of the ones suggested to you, are looked up; and how many concerts are kept. */
        const val YOURS = 15
        const val SUGGESTED = 10
        const val MOST = 40
        /** All Siansa Beats gives (its own cap): grouped by artist, many evenings fit (9 Dec). */
        const val BEATS_MOST = 150
        const val PAUSE_MS = 300L
    }
}
