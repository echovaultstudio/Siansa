package app.siansa.ui

import app.siansa.data.PictureStyle
import app.siansa.mix.TimeCard
import app.siansa.mix.TimeCardList
import app.siansa.mix.TimeListKind
import app.siansa.mix.timeListRoute
import app.siansa.net.beatsScrobbleReady
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/**
 * On this day, a row of Home and of the Portal: this day, this month and last year as cards ([item]), from the look back
 * lists Your listening's card already keeps. Siansa Beats makes them, each with a cover it drew (1.5); without it the phone
 * counts them from Koito's history, and their pictures are their albums' covers. It comes as Stories and can be any card type, as
 * every row. A tap opens a card's list, as Your listening's Look back does; held, it plays. The day's card is new each morning.
 */
object OnThisDay {
    /**
     * The kinds it shows, in its order: the day first, as it's the one that's new every morning; then this month a
     * year ago, last month's recap and last year.
     */
    val KINDS = listOf(TimeListKind.DAY, TimeListKind.YEAR_AGO, TimeListKind.LAST_MONTH, TimeListKind.LAST_YEAR)

    /** What each card is called in the cog, where it's shown or hidden. */
    fun label(kind: TimeListKind): String = when (kind) {
        TimeListKind.DAY -> "A year ago today"
        TimeListKind.YEAR_AGO -> "This month last year"
        TimeListKind.LAST_MONTH -> "Last month"
        else -> "Last year"
    }

    /** The cards hidden in the cog, as saved ("day,last_month"); a kind it doesn't show is dropped. */
    fun hidden(saved: String?): Set<String> = saved.orEmpty().split(',').map { it.trim() }.filter { id -> KINDS.any { it.id == id } }.toSet()

    /** [hidden] with [kind] shown or not; the last card shown stays (hide the row itself with its eye). */
    fun withShown(hidden: Set<String>, kind: TimeListKind, shown: Boolean): Set<String> {
        val next = if (shown) hidden - kind.id else hidden + kind.id
        return if (KINDS.all { it.id in next }) hidden else next
    }

    /**
     * Whether there's a history On this day looks back on: Siansa Beats' or Koito's. Last.fm's and the phone's own are too slow or too short for a year back.
     */
    fun hasHistory(s: app.siansa.data.AppSettings): Boolean =
        s.beatsScrobbleReady || (s.listenBrainzReady && !app.siansa.net.ListenBrainzApi.apiRoot(s.listenBrainzUrl).contains("api.listenbrainz.org"))

    /** What its cog says when there's no such history. */
    const val NEEDS = "On this day needs Siansa Beats or Koito for your play history. Turn on Scrobble to Siansa Beats under Scrobbling & history."

    /**
     * [card]'s lists On this day shows, in [KINDS]' order, without those [hidden] in its cog; none without a card, or
     * without a [history] to look back on.
     */
    fun lists(card: TimeCard?, history: Boolean = true, hidden: Set<String> = emptySet()): List<TimeCardList> {
        if (!history) return emptyList()
        val lists = card?.lists.orEmpty()
        return KINDS.filter { it.id !in hidden }.mapNotNull { kind -> lists.firstOrNull { it.kind == kind.id } }
    }

    /** What a card says: its big [title], the [line] under it, and the small [kicker] over them. */
    data class Words(val title: String, val line: String, val kicker: String = "")

    fun words(list: TimeCardList, locale: Locale = Locale.getDefault()): Words = when (list.kind) {
        // "27 Nov 2025": the month short, so the date fits a tall card whole.
        TimeListKind.DAY.id -> Words("A year ago today", list.line.split(' ').let { p -> if (p.size == 3) "${p[0]} ${p[1].take(3)} ${p[2]}" else list.line }, "1 YEAR AGO TODAY")
        TimeListKind.YEAR_AGO.id -> Words(
            list.month?.let { "${Month.of(it).getDisplayName(TextStyle.FULL, locale)}, last year" } ?: list.title,
            songCount(list.songIds.size), "1 YEAR AGO",
        )
        // Last month's recap: its month under it, short so it fits a tall card in large text ("Nov 2026").
        TimeListKind.LAST_MONTH.id -> Words("Last month", list.line.split(' ').let { p -> if (p.size == 2) "${p[0].take(3)} ${p[1]}" else list.line }, "LAST MONTH")
        else -> Words(list.title, songCount(list.songIds.size), "LAST YEAR")
    }

    /** [list]'s most played artist in the library, for its picture; null when there's none (a card made before it kept them). */
    fun face(list: TimeCardList): String? = list.artists.firstNotNullOfOrNull { it.picture }

    /** Who's on [list]: "Deftones, Moderat and 2 more"; "" when that isn't known. */
    fun who(list: TimeCardList): String {
        val names = list.artists.map { it.name }.filter { it.isNotBlank() }
        return when (names.size) {
            0 -> ""
            1 -> names[0]
            2 -> "${names[0]} and ${names[1]}"
            else -> "${names[0]}, ${names[1]} and ${names.size - 2} more"
        }
    }

    /**
     * [list] as a card any card type can draw: what it is, its date or how many songs, who's on it, and the picture its
     * row's [pictures] says: the cover Siansa Beats drew for it, its albums' covers, its most played artist (else its
     * covers), or none, its colour alone. [seen]: the day's card was opened or played, so it isn't new any more.
     */
    fun item(list: TimeCardList, pictures: PictureStyle, seen: Boolean, open: () -> Unit, play: () -> Unit, locale: Locale = Locale.getDefault()): HomeItem {
        val words = words(list, locale)
        val face = if (pictures == PictureStyle.ARTISTS) face(list) else null
        val covers = if (face != null || pictures == PictureStyle.PLAIN) emptyList() else list.covers
        return HomeItem(
            list.kind, words.title, words.line, face ?: covers.firstOrNull(), timeListColours(list.kind), round = face != null, open = open, play = play,
            meta = who(list), mosaic = covers, songIdList = list.songIds, page = timeListRoute(list.kind),
            kicker = words.kicker, tag = list.tag, fresh = isNew(list, seen), own = list.cover,
        )
    }

    /** Whether Siansa Beats made any of [lists]: their row then comes with the covers it drew, as every row it fills. */
    fun byBeats(lists: List<TimeCardList>): Boolean = lists.any { it.cover != null }

    /**
     * Whether a row Siansa Beats made ([beats]) shows the covers it drew, with [pictures] chosen: not with the artist
     * played most or the colour alone, which are a picture, or none, of the row's own choosing. A card hands its row
     * those as nothing chosen ([PictureStyle.drawn]), and that must not be read as the covers the row comes with.
     */
    fun drawnByBeats(beats: Boolean, pictures: PictureStyle): Boolean = beats && pictures !in PictureStyle.MEMORIES

    /** What [list]'s own page shows at its top: the cover Siansa Beats drew where its row's [pictures] show that, else a few of its albums'. */
    fun pagePictures(list: TimeCardList, pictures: PictureStyle): List<String> =
        list.cover?.takeIf { pictures.shown(beats = true) == PictureStyle.BEATS }?.let { listOf(it) } ?: list.covers.take(PAGE_COVERS)

    private const val PAGE_COVERS = 4

    /** The day's card: new each morning, so it has a ring and NEW. */
    fun isNew(list: TimeCardList, seen: Boolean = false): Boolean = list.kind == TimeListKind.DAY.id && !seen

    /**
     * Whether the day's card was opened or played today: [seenDay] is the day of the card last opened, [cardDay] the card's own; a new card is new again.
     */
    fun seen(seenDay: String?, cardDay: String?): Boolean = cardDay != null && seenDay == cardDay
}
