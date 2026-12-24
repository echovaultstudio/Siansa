package app.siansa.mix

import app.siansa.data.Artist
import app.siansa.data.Song
import app.siansa.data.picture
import app.siansa.net.BeatsOnThisDay
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/**
 * Home's Time Machine card (issue #1341): which lists it can hold, in the order they're tried.
 */
enum class TimeListKind(val id: String) {
    YEAR_AGO("year_ago"),
    DAY("day"),
    LAST_MONTH("last_month"),
    LAST_YEAR("last_year"),
    TWO_YEARS("two_years"),
    FIVE_YEARS("five_years"),

    /** Not a look back, but a list all the same (issue #1347): the most played songs of one of the card's times. */
    RANGE("songs"),
}

/**
 * The times Your listening's card can be set to (issue #1347): the days back from today it covers, today among them, or everything.
 */
enum class ListenRange(val id: String, val label: String, val days: Int?) {
    WEEK("week", "Last 7 days", 7),
    MONTH("month", "Last 30 days", 30),
    YEAR("year", "Last year", 365),
    ALL("all", "All time", null);

    /** The kind its list of songs is kept under on the card, and opened by. */
    val listKind: String get() = "songs-$id"

    /** "in the last 7 days", "of all time": after "Nothing played". */
    val said: String get() = if (days == null) "yet" else "in the ${label.replaceFirstChar { it.lowercase() }}"

    companion object {
        val default = MONTH
        fun of(id: String?): ListenRange = entries.firstOrNull { it.id == id } ?: default
    }
}

/** The songs of [range] up to [today]. Asked again every day, so never kept for good. */
fun rangePlan(range: ListenRange, today: LocalDate): TimeListPlan {
    val from = range.days?.let { today.minusDays(it - 1L) } ?: LocalDate.of(TIME_MACHINE_FIRST_YEAR, 1, 1)
    return TimeListPlan(TimeListKind.RANGE, "Top songs", "", range.label, TimeWindow(from, today.plusDays(1), range.label.replaceFirstChar { it.lowercase() }),
        "${range.id}-$today", today.year, null, 1)
}

/** One of the card's times as kept on the phone: its songs (none played: null), artists and genres. */
@Serializable
data class RangeData(val range: String, val songs: TimeCardList? = null, val artists: List<CardArtist> = emptyList(), val genres: List<CardGenre> = emptyList()) {
    val empty: Boolean get() = songs == null && artists.isEmpty() && genres.isEmpty()
}

/** A song with how often it was played in a list's days. */
data class PlayedSong(val song: Song, val plays: Int)

/**
 * One list the card may show: its [title], the small date [tag] on its picture ("NOV 2025", "23 NOV"), the [line] that
 * says when it's from ("November 2025"), the days it covers and the [key] its plays are kept under on the phone.
 * [year] and [month] (null: the whole year) are where it opens in the Time Machine. [fewest]: with fewer songs in the
 * library than this it's left out.
 */
data class TimeListPlan(
    val kind: TimeListKind,
    val title: String,
    val tag: String,
    val line: String,
    val window: TimeWindow,
    val key: String,
    val year: Int,
    val month: Int?,
    val fewest: Int = TIME_LIST_FEWEST,
)

/** A list needs this many songs in the library to be on the card; a single day needs [TIME_DAY_FEWEST]. */
const val TIME_LIST_FEWEST = 5
const val TIME_DAY_FEWEST = 3

/** How many lists the card shows: one big, three at its foot. */
const val TIME_CARD_LISTS = 4

/** How many songs a list holds. */
const val TIME_LIST_SONGS = 50

/**
 * The lists to try on [today], in order: this month a year ago, this date a year ago, last month, last year, and two
 * to fall back on (this month two and five years ago). A month's and a year's [TimeListPlan.key] are the Time
 * Machine's own, so the card and the page share what's kept on the phone.
 */
fun timeCardPlans(today: LocalDate, locale: Locale = Locale.getDefault()): List<TimeListPlan> {
    fun short(date: LocalDate) = date.month.getDisplayName(TextStyle.SHORT, locale).trimEnd('.').uppercase(locale)
    fun month(kind: TimeListKind, title: String, first: LocalDate, tag: String = "${short(first)} ${first.year}"): TimeListPlan {
        val window = timeWindow(first.year, first.monthValue, locale)
        return TimeListPlan(kind, title, tag, window.label, window, "${first.year}-${first.monthValue}", first.year, first.monthValue)
    }
    val thisMonth = today.withDayOfMonth(1)
    val day = today.minusYears(1)
    val lastYear = today.year - 1
    return listOf(
        month(TimeListKind.YEAR_AGO, "This time last year", thisMonth.minusYears(1)),
        TimeListPlan(
            TimeListKind.DAY, "This day last year", "${day.dayOfMonth} ${short(day)}",
            "${day.dayOfMonth} ${day.month.getDisplayName(TextStyle.FULL, locale)} ${day.year}",
            TimeWindow(day, day.plusDays(1), day.toString()), day.toString(), day.year, day.monthValue, TIME_DAY_FEWEST,
        ),
        month(TimeListKind.LAST_MONTH, "Last month", thisMonth.minusMonths(1), short(thisMonth.minusMonths(1))),
        TimeListPlan(TimeListKind.LAST_YEAR, "Your $lastYear", "$lastYear", "$lastYear", timeWindow(lastYear, null, locale), "$lastYear-all", lastYear, null),
        month(TimeListKind.TWO_YEARS, "Two years ago", thisMonth.minusYears(2)),
        month(TimeListKind.FIVE_YEARS, "Five years ago", thisMonth.minusYears(5)),
    )
}

/** An artist on the card: its name and plays, and where its page and picture are when it's in the library. */
@Serializable
data class CardArtist(val name: String, val plays: Int, val id: String? = null, val coverArt: String? = null, val imageUrl: String? = null) {
    /**
     * What its picture is drawn by; null for one that isn't in the library. The server knows artists by their id only:
     * asked for a picture by a name it answered with an error, each time the card showed.
     */
    val picture: String? get() = id?.let { Artist(it, name, coverArt = coverArt).picture } ?: coverArt
}

/** A genre on the card, with its share of the year's plays in percent. */
@Serializable
data class CardGenre(val name: String, val share: Int)

/** How many artists and genres the card shows, and how many of the year's songs its genres are counted from. */
const val CARD_ARTISTS = 5
const val CARD_GENRES = 5
const val GENRE_SONGS = 200

/**
 * The genres of [songs] by their plays, most played first, each with its share in percent of the plays that have a
 * genre: [genresOf] says which genres a song is in (Siansa Beats' by its sound, else its tag), the first counted.
 */
fun topGenres(songs: List<PlayedSong>, most: Int = CARD_GENRES, genresOf: (Song) -> List<String>): List<CardGenre> {
    val plays = LinkedHashMap<String, Int>()
    for (p in songs) {
        val name = genresOf(p.song).firstOrNull { it.isNotBlank() }?.trim() ?: continue
        plays[name] = (plays[name] ?: 0) + p.plays.coerceAtLeast(1)
    }
    val all = plays.values.sum()
    if (all == 0) return emptyList()
    return plays.entries.sortedByDescending { it.value }.take(most).map { CardGenre(it.key, Math.round(it.value * 100f / all)) }
}

/** A song's genres from its tag: "Rock; Metal" is two. */
fun tagGenres(song: Song): List<String> = song.genre.orEmpty().split(';').map { it.trim() }.filter { it.isNotEmpty() }

/** One list as it's kept on the phone: what the card draws and plays, with no need to ask anyone again. */
@Serializable
data class TimeCardList(
    val kind: String,
    val title: String,
    val tag: String,
    val line: String,
    val songIds: List<String>,
    /** How often each of [songIds] was played in its days, in their order; empty from a card made before they were kept. */
    val plays: List<Int> = emptyList(),
    /** Its first few covers, for its picture. */
    val covers: List<String> = emptyList(),
    val year: Int,
    val month: Int? = null,
    /** Its most played artists, for On this day's pictures when it shows artists. */
    val artists: List<CardArtist> = emptyList(),
    /** The cover Siansa Beats drew for it (its id here, [app.siansa.net.BeatsCovers]); null for a list the phone made itself. */
    val cover: String? = null,
)

/** The card as kept on the phone: the [day] it was made for (ISO), and its lists, the big one first. */
@Serializable
data class TimeCard(
    val day: String,
    val lists: List<TimeCardList>,
    /** Which make of card this is: one of another make is made again ([TIME_CARD_MAKE]). */
    val make: Int = 0,
    /** Your listening's times (issues #1343, #1347): the songs, artists and genres of each [ListenRange]. */
    val ranges: List<RangeData> = emptyList(),
    /** Which history it was made from ([cardHistory]): made again when that changes. */
    val from: String = "",
    /** When it was made (epoch ms): made again after [CARD_FRESH_MS], so today's plays are counted. */
    val madeAt: Long = 0,
    /** Whose music was shown when it was made ([cardShown]): made again when that changes (issue #1788). */
    val shown: String = "",
) {
    fun range(range: ListenRange): RangeData? = ranges.firstOrNull { it.range == range.id }

    /** The list of [kind] (a look back's [TimeListKind.id], or a [ListenRange.listKind]), wherever on the card it is. */
    fun list(kind: String): TimeCardList? = (ranges.mapNotNull { it.songs } + lists).firstOrNull { it.kind == kind }

    /** Nothing to show: no history yet. */
    val empty: Boolean get() = lists.isEmpty() && ranges.all { it.empty }
}

/**
 * The make of card this version keeps: 2 had Your listening's pages and each song's plays, 3 has them for each time,
 * 4 has five artists and five genres,
 * 5 has each look back list's artists, for On this day.
 */
const val TIME_CARD_MAKE = 5

/**
 * Whose music is shown, as the card keeps it: the user in use's own (or hidden) and the other users shown with it
 * (issue #1788: a card made while your own music was hidden stayed empty after it was shown again).
 */
fun cardShown(ownHidden: Boolean, users: Set<Int>): String =
    (if (ownHidden) "own hidden" else "own") + users.sorted().joinToString("") { " +$it" }

/**
 * The looks back Siansa Beats makes itself (1.5): On this day's. The two older ones are the phone's own to count, to fill
 * the card where one of these has too few songs.
 */
val BEATS_LISTS: Set<TimeListKind> = setOf(TimeListKind.DAY, TimeListKind.YEAR_AGO, TimeListKind.LAST_MONTH, TimeListKind.LAST_YEAR)

/**
 * The lists Siansa Beats [made] as the card keeps them, by kind: each in its plan's words, with its songs that are on this
 * phone ([songsOf], in its order), its artists by a song of theirs in it, and its cover. One with fewer songs here than its
 * plan needs is left out.
 */
suspend fun beatsCardLists(
    made: List<BeatsOnThisDay.DayList>, plans: List<TimeListPlan>, songsOf: suspend (List<String>) -> List<Song>, artistOf: suspend (String) -> Artist?,
): Map<TimeListKind, TimeCardList> = made.mapNotNull { list ->
    val plan = plans.firstOrNull { it.kind.id == list.kind && it.kind in BEATS_LISTS } ?: return@mapNotNull null
    val here = songsOf(list.songs.map { it.first }).associateBy { it.id }
    val songs = list.songs.mapNotNull { (id, plays) -> here[id]?.let { PlayedSong(it, plays) } }
    if (songs.size < plan.fewest) return@mapNotNull null
    val artists = list.people.take(TIME_LIST_ARTISTS).map { person ->
        val id = here[person.song]?.artistId
        val artist = id?.let { artistOf(it) }
        CardArtist(person.name, person.plays, id, artist?.coverArt, artist?.imageUrl)
    }
    plan.kind to keptList(plan, songs).copy(artists = artists, cover = list.cover)
}.toMap()

/** What's in the card's file: nothing until it was first made. */
@Serializable
data class TimeCardKept(val card: TimeCard? = null)

/**
 * Whether the card must be made again: there's none, it was made for another day ("this day last year" moved on),
 * longer than [CARD_FRESH_MS] before [now], or from another history than [from] (with Siansa Beats off for a night, the card was made from the
 * phone's own history, with no look back, and stayed so all day after Siansa Beats was on again), or while other
 * music was shown than [shown] ([cardShown], issue #1788).
 */
fun timeCardStale(card: TimeCard?, today: LocalDate, from: String? = null, now: Long? = null, shown: String? = null): Boolean =
    card?.day != today.toString() || card.make != TIME_CARD_MAKE || (from != null && card.from != from) ||
        (shown != null && card.shown != shown) || (now != null && now - card.madeAt !in 0 until CARD_FRESH_MS)

/**
 * How long Your listening's card counts as up to date. It was made once a day, so what was played since didn't show
 * until the next day, and two installs made at different hours disagreed. Made again when Home opens after this long; the card there is stays until the new one is made.
 */
const val CARD_FRESH_MS = 2 * 3_600_000L

/**
 * Which history the card's plays come from, as [app.siansa.mix.Insights.topOnce] asks it: Siansa Beats' when that's on
 * (with its own [lists] or without, so the card is made again once it makes them), else Koito's, else the phone's own.
 */
fun cardHistory(beats: Boolean, koito: Boolean, lists: Boolean = false): String = when {
    beats -> if (lists) "beats, its lists" else "beats"
    koito -> "koito"
    else -> "phone"
}

/**
 * The card for [today] from [plans], asking [songsOf] for each list's songs in the library (null: its plays couldn't
 * be fetched) until [TIME_CARD_LISTS] have enough. With Siansa Beats' own lists ([made]) those are taken as they are, and
 * only what it doesn't make is asked for. Null when a list couldn't be fetched and the card would be short
 * of lists because of it: then the one already on the phone stays, and it's tried again later. A card with no lists
 * (no history yet) is a card: Home shows nothing for it.
 */
suspend fun buildTimeCard(
    today: LocalDate,
    plans: List<TimeListPlan>,
    // A list's artists, when they can be had: without them it shows its covers.
    artistsOf: suspend (TimeListPlan) -> List<CardArtist>? = { null },
    made: Map<TimeListKind, TimeCardList>? = null,
    songsOf: suspend (TimeListPlan) -> List<PlayedSong>?,
): TimeCard? {
    val lists = ArrayList<TimeCardList>()
    var failed = false
    for (plan in plans) {
        if (lists.size >= TIME_CARD_LISTS) break
        if (made != null && plan.kind in BEATS_LISTS) {
            made[plan.kind]?.let { lists += it }
            continue
        }
        val songs = songsOf(plan)
        if (songs == null) { failed = true; continue }
        if (songs.size < plan.fewest) continue
        lists += keptList(plan, songs).copy(artists = artistsOf(plan).orEmpty().take(TIME_LIST_ARTISTS))
    }
    return if (failed && lists.size < TIME_CARD_LISTS) null else TimeCard(today.toString(), lists, TIME_CARD_MAKE)
}

private fun keptList(plan: TimeListPlan, songs: List<PlayedSong>, kind: String = plan.kind.id): TimeCardList {
    val kept = songs.take(TIME_LIST_SONGS)
    return TimeCardList(kind, plan.title, plan.tag, plan.line, kept.map { it.song.id }, kept.map { it.plays },
        kept.mapNotNull { it.song.coverArt }.distinct().take(TIME_CARD_COVERS), plan.year, plan.month)
}

/**
 * Your listening's whole card for [today] (issues #1343, #1347): the look back lists ([buildTimeCard]), and for each
 * [ListenRange] its songs, artists ([artistsOf]) and genres (counted from its [GENRE_SONGS] most played, by
 * [genresOf]). [made] are the looks back Siansa Beats made. [songsOf] is asked with how many songs are wanted. Null when any of it couldn't be fetched: the card on
 * the phone stays, and it's tried again later.
 */
suspend fun buildListeningCard(
    today: LocalDate,
    plans: List<TimeListPlan>,
    songsOf: suspend (TimeListPlan, Int) -> List<PlayedSong>?,
    artistsOf: suspend (TimeWindow) -> List<CardArtist>?,
    genresOf: suspend (List<Song>) -> ((Song) -> List<String>),
    made: Map<TimeListKind, TimeCardList>? = null,
): TimeCard? {
    val back = buildTimeCard(today, plans, artistsOf = { artistsOf(it.window) }, made = made) { songsOf(it, TIME_LIST_SONGS) } ?: return null
    val ranges = ListenRange.entries.map { range ->
        val plan = rangePlan(range, today)
        val songs = songsOf(plan, GENRE_SONGS) ?: return null
        val artists = artistsOf(plan.window) ?: return null
        RangeData(range.id, songs.takeIf { it.isNotEmpty() }?.let { keptList(plan, it, range.listKind) }, artists.take(CARD_ARTISTS),
            topGenres(songs, genresOf = genresOf(songs.map { it.song })))
    }
    return back.copy(ranges = ranges)
}

/** How many artists a look back list keeps, for On this day's pictures. */
const val TIME_LIST_ARTISTS = 4

/** How many covers a list keeps for its picture. */
const val TIME_CARD_COVERS = 6

/** The page of one of the card's lists ([TimeListKind.id]): its songs, Play and Create memory. */
fun timeListRoute(kind: String): String = "timelist/$kind"

/** The Time Machine's page at a list's month or year: month 0 is the whole year. */
fun timeMachineRoute(year: Int, month: Int?): String = "timemachine?year=$year&month=${month ?: 0}"
