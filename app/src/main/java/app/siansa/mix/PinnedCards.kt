package app.siansa.mix

import app.siansa.offline.keep
import android.content.Context
import app.siansa.AppGraph
import app.siansa.data.Album
import app.siansa.data.Artist
import app.siansa.data.HomeRow
import app.siansa.data.Mix
import app.siansa.net.Episode
import app.siansa.data.BookSort
import app.siansa.data.Book
import app.siansa.data.BookProgress
import app.siansa.data.JsonFile
import app.siansa.data.Song
import app.siansa.data.Users
import app.siansa.log.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/**
 * Custom cards (issue #622): cards of your own pinned to Home, in its "Your cards" section. Each has a name you
 * give it, a look (how it sits on Home) and contents (where its songs come from): a sound described to
 * AudioMuse, or songs from your library picked by what their tags say.
 */

/** How a custom card sat on Home before its row had every choice ([PinnedCard.row]): what a card saved then came as. */
enum class CardLook { TILES, ALBUMS, BANNER, LIST, BUTTON, COVER_ROWS, GRID, CAROUSEL }

/**
 * Everything the cog of a row of Home sets, the same for every row: kept with one of your cards ([PinnedCard.row]), and
 * read from the settings for the others ([app.siansa.data.homeRow]). Its colour is [ownColour]: [pictureColours], and
 * [colour], which says that From the cover is its own; a card kept before may name a card colour there that's gone
 * ("EMBER").
 */
@Serializable
data class CardRow(
    val look: app.siansa.data.HomeLook = app.siansa.data.HomeLook.TILES,
    val variant: app.siansa.data.LookVariant? = null,
    val title: Boolean = true,
    val lines: Boolean = true,
    val gridSize: Int = PinnedCard.GRID_MOST,
    val columns: Int = app.siansa.data.CoverGridSize.DEFAULT.columns,
    val rows: Int = app.siansa.data.CoverGridSize.DEFAULT.rows,
    val picture: app.siansa.data.PictureStyle = app.siansa.data.PictureStyle.AUTO,
    val pictureColours: app.siansa.data.PictureColours = app.siansa.data.PictureColours.COVERS,
    val names: app.siansa.data.CardNames = app.siansa.data.CardNames.AUTO,
    val size: app.siansa.data.CrateSize = app.siansa.data.CrateSize.BIG,
    val colour: String = "",
    /** How many cards it has at most in a type that's swiped. */
    val most: Int = app.siansa.data.HomeLook.MOST,
    /** Its covers and photos in black and white; its cards keep the colour they're painted in. */
    val blackWhite: Boolean = false,
) {
    val coverGrid: app.siansa.data.CoverGridSize get() = app.siansa.data.CoverGridSize(columns, rows)

    /** Its layout as [section]'s row is drawn: the one chosen, else the one its card type comes in. */
    fun layout(section: app.siansa.data.HomeSection): app.siansa.data.LookVariant? = app.siansa.data.LookVariant.shown(look, variant, section)

    /** Its cards' own colour, or null: they follow Home's. */
    val ownColour: app.siansa.data.PictureColours?
        get() = pictureColours.now.takeIf { it != app.siansa.data.PictureColours.COVERS || colour == app.siansa.data.PictureColours.COVERS.id }

    /**
     * The colour its cards are drawn in where Home's is [home]: its own, else Home's. A row of colour alone is never
     * without one: with None its cards would have neither a picture nor a colour, so they take their cover's.
     */
    fun colourDrawn(home: app.siansa.data.PictureColours): app.siansa.data.PictureColours = (ownColour ?: home).now.let {
        if (it == app.siansa.data.PictureColours.NONE && picture == app.siansa.data.PictureStyle.PLAIN) app.siansa.data.PictureColours.COVERS else it
    }

    /** This row in [own] colour, or in Home's (null). */
    fun withColour(own: app.siansa.data.PictureColours?): CardRow =
        copy(pictureColours = own ?: app.siansa.data.PictureColours.COVERS, colour = own?.id.orEmpty())

    /** This row with the card type, layout and size it was saved with as Home has them now ([app.siansa.data.HomeCard]). */
    val now: CardRow get() = app.siansa.data.HomeCard.of(look, variant, size).let { copy(look = it.look ?: look, variant = it.variant, size = it.size) }

    /** This row as [chosen]. A carousel has one size: the tiles' would be read as a smaller carousel from before. */
    fun withLook(chosen: app.siansa.data.HomeLook): CardRow =
        copy(look = chosen, size = if (chosen == app.siansa.data.HomeLook.CAROUSEL) app.siansa.data.CrateSize.BIG else size)
}

/** Where a custom card's songs come from. */
enum class CardSource(val label: String, val hint: String) {
    LIBRARY("From your library", "Songs whose tags match: a genre, years, an artist, an album, words in the title, your favourites"),
    SOUND("By sound", "Describe a sound, like \"rainy jazz piano\", to get the songs that match"),
    // A radio you hearted, its songs on Home.
    RADIO("A favourite radio", "A radio you hearted on its page: its songs, new each day"),
    // Siansa Beats' mixes you pick, in a card of your own.
    BEATS("Siansa Beats", "Siansa Beats' mixes you pick, new as it makes them"),
    // A page pinned as a card, or picked under Create a card: what's on it, as it is now ([PinnedPage]).
    PAGE("Something from your library", "A playlist, an album, an artist or your favourites, as they are now");

    companion object {
        /** The ones a card made by rules can be changed to: a page is pinned, not set up. */
        val OFFERED: List<CardSource> get() = entries - PAGE
    }
}

/**
 * One custom card: its name, look and contents. Its songs or albums ([contents]) come from a sound or from [rules]
 * on the library (issue #663). The single fields from genre to favourites are the rules of cards made before
 * that, read as rules ([allRules]) and turned into them when the card is changed ([migrated]); empty text fields
 * and null years mean "no rule".
 */
@Serializable
data class PinnedCard(
    val id: String,
    val title: String,
    val look: CardLook = CardLook.TILES,
    val source: CardSource = CardSource.LIBRARY,
    /** The sound described to AudioMuse ([CardSource.SOUND]). */
    val sound: String = "",
    /** Siansa Beats' kinds of mix ([CardSource.BEATS], [BeatsKind] ids). */
    val beats: List<String> = emptyList(),
    val genre: String = "",
    val fromYear: Int? = null,
    val toYear: Int? = null,
    /** Part of an artist's name, ignoring case. */
    val artist: String = "",
    /** Part of an album's name, ignoring case. */
    val album: String = "",
    /** Words that must all be in the title, ignoring case. */
    val words: String = "",
    /** Only favourite (starred) songs. */
    val favourites: Boolean = false,
    /** Shown on Home; a card can be kept but taken off Home. */
    val shown: Boolean = true,
    /** Songs, or whole albums (issue #663). Albums come from the library only. */
    val contents: CardContents = CardContents.SONGS,
    /** What the songs or albums must be, or mustn't be (issue #663). */
    val rules: List<CardRule> = emptyList(),
    /** Keep what matches every rule; off, what matches any of them. */
    val matchAll: Boolean = true,
    /** The order they come in. */
    val sort: CardSort = CardSort.RANDOM,
    /** At most this many songs or albums. */
    val size: Int = SIZE,
    /** The favourite radio's page ([CardSource.RADIO]), "radio/mood/happy", and its name. */
    val radio: String = "",
    val radioTitle: String = "",
    /** Tiles of a [CardLook.GRID] card: 2 to [GRID_MOST], two to a row. */
    val gridSize: Int = GRID_MOST,
    /**
     * A notice of your own (issue #1234): a pill at the top of Home saying how many songs or albums
     * its rules find ("12 new releases"), opening them, instead of a card in Your cards. Shown while it finds any.
     */
    val notice: Boolean = false,
    /**
     * A notice's icon, one of [NOTICE_ICONS] by
     * its key; empty: by what it shows ([noticeIconKey]).
     */
    val noticeIcon: String = "",
    /** The colour of that icon as it was picked (issue #1733), by its name; empty: Auto, the colour that suits the icon. */
    val noticeColour: String = "",
    /** Whether a notice says how many it found before its words; off, only its words show. */
    val noticeCount: Boolean = true,
    /**
     * Its row on Home as any row's: its card type and that type's own choices, set under its cog. Null until something there is chosen:
     * the row is then as [look] says ([homeLook]).
     */
    val row: CardRow? = null,
    /** The page it holds ([CardSource.PAGE]): "playlist/12", "liked", a mix by its kind ("latest/beats-new"). */
    val page: String = "",
    /** That page's picture as it was pinned, for when the page has none to give. */
    val pageCover: String? = null,
) {
    /** What the page it holds is, or null for a card made another way. */
    val pinnedPage: PinnedPage? get() = if (source == CardSource.PAGE) PinnedPage.of(page) else null

    /** The card type its row shows ([homeRow]). */
    val homeLook: app.siansa.data.HomeLook get() = homeRow.look

    /** The card type its [look] was, before a card's row had every choice. */
    private val cameAs: app.siansa.data.HomeLook
        get() = when (look) {
            CardLook.TILES, CardLook.ALBUMS -> app.siansa.data.HomeLook.TILES
            CardLook.BANNER -> app.siansa.data.HomeLook.BANNER
            CardLook.LIST -> app.siansa.data.HomeLook.LIST
            CardLook.BUTTON -> app.siansa.data.HomeLook.BUTTON
            CardLook.COVER_ROWS -> app.siansa.data.HomeLook.COVER_ROWS
            CardLook.GRID -> app.siansa.data.HomeLook.GRID
            // A song card never had the carousel: it showed tiles.
            CardLook.CAROUSEL -> if (source == CardSource.BEATS) app.siansa.data.HomeLook.CAROUSEL else app.siansa.data.HomeLook.TILES
        }

    /**
     * Whether its row shows albums, each opening its album: an album card's, and an old Album row card's (its songs'
     * albums); else its songs, each playing the card from there. One rule for the phone's Home and the TV's (#895).
     */
    val showsAlbums: Boolean get() = contents == CardContents.ALBUMS || (look == CardLook.ALBUMS && row == null)

    /** Its row's choices, as Home has them now: those made under its cog, else as it came (its old grid size kept). */
    val homeRow: CardRow get() = (row ?: CardRow(cameAs, gridSize = gridSize)).now

    /**
     * What it's made of, whatever its row looks like: its songs are made again only when this changes. An old Album row
     * card's albums are found with its songs, so that look counts.
     */
    val contentKey: Int get() = copy(row = null, title = "", shown = true, look = if (look == CardLook.ALBUMS) look else CardLook.TILES, gridSize = GRID_MOST).hashCode()

    /** The icon a notice of this card shows: the one chosen, else an album for albums and a note for songs. */
    val noticeIconKey: String
        get() = noticeIcon.takeIf { it in NOTICE_ICONS } ?: if (contents == CardContents.ALBUMS) "album" else "song"
    /** Every rule: [rules], and the single fields of a card made before rules, as rules. */
    val allRules: List<CardRule>
        get() = rules + buildList {
            if (genre.isNotBlank()) add(CardRule(RuleField.GENRE, RuleOp.CONTAINS, genre.trim()))
            when {
                fromYear != null && toYear != null -> add(CardRule(RuleField.YEAR, RuleOp.BETWEEN, "$fromYear", "$toYear"))
                fromYear != null -> add(CardRule(RuleField.YEAR, RuleOp.AT_LEAST, "$fromYear"))
                toYear != null -> add(CardRule(RuleField.YEAR, RuleOp.AT_MOST, "$toYear"))
            }
            if (artist.isNotBlank()) add(CardRule(RuleField.ARTIST, RuleOp.CONTAINS, artist.trim()))
            if (album.isNotBlank()) add(CardRule(RuleField.ALBUM, RuleOp.CONTAINS, album.trim()))
            words.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.forEach { add(CardRule(RuleField.TITLE, RuleOp.CONTAINS, it)) }
            if (favourites) add(CardRule(RuleField.FAVOURITE, RuleOp.YES))
        }

    /** The card with its single fields turned into [rules], as the editor keeps it. */
    fun migrated(): PinnedCard = copy(rules = allRules, genre = "", fromYear = null, toYear = null, artist = "", album = "", words = "", favourites = false)

    /** The rules as one line: "Rock · 1990–1999 · favourites", "Albums · Record label contains Ninja Tune", or "Sound: rainy jazz piano". */
    val detail: String
        get() = when {
            source == CardSource.PAGE -> pinnedPage?.label.orEmpty()
            contents.fromBooks -> "${contents.label} · ${sort.label}"
            source == CardSource.SOUND -> "Sound: ${sound.trim()}"
            source == CardSource.RADIO -> "Radio: ${radioTitle.ifBlank { radio }}"
            source == CardSource.BEATS -> "Siansa Beats: " + beats.mapNotNull { BeatsKind.byId(it)?.label }.joinToString(", ").ifEmpty { "no mixes yet" }
            rules.isNotEmpty() -> (if (contents == CardContents.ALBUMS) "Albums · " else "") +
                allRules.take(3).joinToString(if (matchAll) " · " else " or ") { it.text } + (if (allRules.size > 3) " …" else "")
            else -> (if (contents == CardContents.ALBUMS) "Albums · " else "") + buildList {
                if (genre.isNotBlank()) add(genre.trim())
                if (fromYear != null || toYear != null) add("${fromYear ?: "…"}–${toYear ?: "…"}")
                if (artist.isNotBlank()) add("artist \"${artist.trim()}\"")
                if (album.isNotBlank()) add("album \"${album.trim()}\"")
                if (words.isNotBlank()) add("title \"${words.trim()}\"")
                if (favourites) add("favourites")
            }.joinToString(" · ").ifEmpty { "Every song" }
        }

    /** Whether any library rule is set; a card from the library needs at least one. */
    val hasRule: Boolean
        get() = allRules.isNotEmpty()

    companion object {
        /** [list] with a copy of card [id] under it, as [newId] named "<name> (copy)", and the copy; [list] as it is without it. */
        fun duplicated(list: List<PinnedCard>, id: String, newId: String): Pair<List<PinnedCard>, PinnedCard?> {
            val i = list.indexOfFirst { it.id == id }
            if (i < 0) return list to null
            val copy = list[i].copy(id = newId, title = "${list[i].title} (copy)")
            return list.toMutableList().apply { add(i + 1, copy) } to copy
        }

        fun new(title: String = "") = PinnedCard(id = "pin-" + UUID.randomUUID().toString().take(8), title = title)

        /** The page at [route] as a card of its own, or null when it can't be one. */
        fun ofPage(route: String, title: String, cover: String?): PinnedCard? = PinnedPage.of(route)?.let { page ->
            new(title).copy(source = CardSource.PAGE, page = route, pageCover = cover, contents = page.contents, look = page.look)
        }

        /** At most this many songs on a card. */
        const val SIZE = 50

        /** The most tiles a [CardLook.GRID] card shows: four rows of two, as Shortcuts. */
        const val GRID_MOST = 8
        val GRID_SIZES = listOf(2, 4, 6, 8)
    }
}

/** The orders a card of books or episodes can come in (issue #782): the others need song tags. */
val BOOK_SORTS = listOf(CardSort.ADDED, CardSort.NAME, CardSort.RANDOM)

/** What a card needs before it can be saved, or null when it's fine. */
fun pinnedCardProblem(card: PinnedCard, audioMuseReady: Boolean, thisYear: Int = LocalDate.now().year, booksReady: Boolean = true): String? = when {
    card.notice && card.title.isBlank() -> "Give the notice its words, like \"new releases\"."
    card.title.isBlank() -> "Give the card a name."
    card.source == CardSource.PAGE -> null
    // Books and episodes come from Audiobookshelf, in their own look, without rules (issue #782).
    card.contents.fromBooks && !booksReady -> "Set up Audiobookshelf in Settings › Services first."
    card.contents.fromBooks && card.look != CardLook.COVER_ROWS -> "Books and episodes show as Cover rows."
    card.contents.fromBooks -> if (card.size !in 1..MAX_SIZE) "A card holds 1 to $MAX_SIZE." else null
    card.contents == CardContents.ALBUMS && card.source == CardSource.SOUND -> "Albums come from your library: pick From your library."
    card.source == CardSource.SOUND && !audioMuseReady -> "A card by sound needs the search by words: Siansa Beats 0.26 or newer, or AudioMuse-AI (Settings › Services)."
    card.source == CardSource.SOUND && card.sound.isBlank() -> "Describe the sound."
    card.contents == CardContents.ALBUMS && card.source == CardSource.RADIO -> "Albums come from your library: pick From your library."
    card.source == CardSource.RADIO && card.radio.isBlank() -> "Pick one of your favourite radios."
    card.look == CardLook.GRID && card.gridSize !in 2..PinnedCard.GRID_MOST -> "A grid has 2 to ${PinnedCard.GRID_MOST} tiles."
    card.source == CardSource.LIBRARY && !card.hasRule -> "Set at least one rule, so the card isn't your whole library."
    card.fromYear != null && card.fromYear !in 1900..thisYear -> "Years run from 1900 to $thisYear."
    card.toYear != null && card.toYear !in 1900..thisYear -> "Years run from 1900 to $thisYear."
    card.fromYear != null && card.toYear != null && card.fromYear > card.toYear -> "The first year comes before the second."
    card.source == CardSource.LIBRARY -> card.allRules.firstNotNullOfOrNull { rule ->
        rule.problem ?: if (card.contents == CardContents.ALBUMS && !rule.field.albums) "${rule.field.label} is for songs, not albums." else null
    } ?: if (card.size !in 1..MAX_SIZE) "A card holds 1 to $MAX_SIZE." else null
    else -> null
}

/** At most this many songs or albums on a card. */
const val MAX_SIZE = 500

/** Whether [song] matches a library [card]'s rules ([album]: the album it's on, for its label and the like). */
fun matchesRules(song: Song, card: PinnedCard, album: Album? = null, stats: PlayStats? = null): Boolean =
    matchesAll(card.allRules, card.matchAll, SongSubject(song, album, stats))

/**
 * The songs of a library card: those matching its rules, at most [size]. In random order (the default) each artist
 * is limited to a few and the same artist twice in a row is avoided; the same [random] seed gives the same list, so
 * a card looks the same all day. [albums] by id gives each song its album's details, [stats] its plays.
 */
fun pickRuleSongs(
    all: List<Song>,
    card: PinnedCard,
    random: Random,
    size: Int = card.size,
    perArtist: Int = 5,
    albums: Map<String, Album> = emptyMap(),
    stats: Map<String, PlayStats> = emptyMap(),
): List<Song> {
    val matching = all.filter { matchesRules(it, card, it.albumId?.let(albums::get), stats[it.id]) }.distinctBy { it.id }
    if (card.sort != CardSort.RANDOM) return sortSongs(matching, card.sort, albums, stats).take(size)
    val counts = HashMap<String, Int>()
    val picked = matching.shuffled(random).filter { s ->
        val n = counts.getOrDefault(s.artist, 0)
        if (n >= perArtist) false else { counts[s.artist] = n + 1; true }
    }.take(size)
    return spreadArtists(picked)
}

private fun sortSongs(songs: List<Song>, sort: CardSort, albums: Map<String, Album>, stats: Map<String, PlayStats>): List<Song> = when (sort) {
    CardSort.RANDOM -> songs
    CardSort.NEWEST -> songs.sortedByDescending { it.year ?: Int.MIN_VALUE }
    CardSort.OLDEST -> songs.sortedBy { it.year ?: Int.MAX_VALUE }
    CardSort.ADDED -> songs.sortedByDescending { it.albumId?.let(albums::get)?.created.orEmpty() }
    // The song's own plays first (issue #678), its album's for songs played as often.
    CardSort.PLAYED -> songs.sortedWith(compareByDescending<Song> { stats[it.id]?.plays ?: 0 }.thenByDescending { it.albumId?.let(albums::get)?.playCount ?: 0 })
    CardSort.NAME -> songs.sortedBy { it.title.lowercase() }
}

/**
 * The albums of a library card (issue #663): those matching its rules, at most [size], in its order (random: the
 * same all day for one [random] seed). [favourites]: albums with a favourite song; [stats]: their songs' plays.
 */
fun pickRuleAlbums(
    all: List<Album>,
    card: PinnedCard,
    random: Random,
    size: Int = card.size,
    favourites: Set<String> = emptySet(),
    stats: Map<String, PlayStats> = emptyMap(),
): List<Album> {
    val matching = all.filter { a -> matchesAll(card.allRules, card.matchAll, AlbumSubject(a, a.id in favourites, stats[a.id])) }.distinctBy { it.id }
    return when (card.sort) {
        CardSort.RANDOM -> matching.shuffled(random)
        CardSort.NEWEST -> matching.sortedByDescending { it.year ?: Int.MIN_VALUE }
        CardSort.OLDEST -> matching.sortedBy { it.year ?: Int.MAX_VALUE }
        CardSort.ADDED -> matching.sortedByDescending { it.created.orEmpty() }
        CardSort.PLAYED -> matching.sortedByDescending { it.playCount }
        CardSort.NAME -> matching.sortedBy { it.name.lowercase() }
    }.take(size)
}

/** Fields whose rules need each song's album (its label, release type, when it was added…). */
private val ALBUM_FIELDS = setOf(RuleField.LABEL, RuleField.RELEASE_TYPE, RuleField.COMPILATION, RuleField.ADDED)

/** Fields whose rules need what's known of each song's plays (issue #678). */
private val PLAY_FIELDS = setOf(RuleField.PLAYS, RuleField.SKIPS, RuleField.PLAYED)

/** The albums the songs come from, in the order they first appear. */
fun albumIdsOf(songs: List<Song>): List<String> = songs.mapNotNull { it.albumId }.distinct()

/** A day's seed for [cardId], so the songs stay the same until tomorrow; [round] asks for a new set. */
fun daySeed(cardId: String, day: LocalDate, round: Int = 0): Long = (day.toString() + cardId).hashCode().toLong() * 31 + round

/**
 * A custom card's songs and the albums they come from; or, for a card of books or episodes (issue #782), its
 * [books] and [episodes] (each with its podcast).
 */
data class CardContent(
    val songs: List<Song>,
    val albums: List<Album>,
    val books: List<Book> = emptyList(),
    val episodes: List<Pair<Book, Episode>> = emptyList(),
    /** Each episode's own progress, by episode id (issue #782); a podcast's progress is only its latest episode's. */
    val episodeProgress: Map<String, BookProgress> = emptyMap(),
    /** A pinned page's own ([CardSource.PAGE]): favourite artists, its picture, whose it is, and the mix it is. */
    val artists: List<Artist> = emptyList(),
    val cover: String? = null,
    val by: String = "",
    val mix: Mix? = null,
    /** [mix] with all its songs, where [mix] has only the downloaded ones: what is kept on the phone. */
    val wholeMix: Mix? = mix,
) {
    val isEmpty: Boolean get() = songs.isEmpty() && albums.isEmpty() && books.isEmpty() && episodes.isEmpty() && artists.isEmpty()

    /** What of it is on the phone, while only downloaded music shows. Podcast episodes are streamed: none of them is. */
    fun onPhone(only: app.siansa.offline.OnlyDownloaded, hasBook: (String) -> Boolean): CardContent = copy(
        songs = only.songs(songs), albums = only.albums(albums), books = books.filter { hasBook(it.id) }, episodes = emptyList(),
        artists = only.artists(artists), mix = mix?.let { only.shelf.keep(it) },
    )

    /**
     * How many things the card shows, as its page counts them (a notice of 2026's albums said 491 for
     * 103 albums, its albums and the songs of the first ten added together): its albums when it has any (the songs are
     * only what Play plays), else its songs; books and episodes for a card of them.
     */
    val shownCount: Int get() = when {
        books.isNotEmpty() || episodes.isNotEmpty() -> books.size + episodes.size
        artists.isNotEmpty() -> artists.size
        albums.isNotEmpty() -> albums.size
        else -> songs.size
    }
}

/** Custom cards kept per user, and the songs of each (made once a day, kept while the app runs). */
class PinnedCards(private val graph: AppGraph, context: Context) {
    // Each card once: Home's rows are told apart by their card's id, and two with one id stop it as it opens.
    private val json = JsonFile(
        File(context.filesDir, Users.scoped("pinned_cards.json")), ListSerializer(PinnedCard.serializer()),
        tidy = { cards -> cards.distinctBy { it.id } },
    ) { emptyList() }
    private val made = ConcurrentHashMap<String, CardContent>()

    val state: StateFlow<List<PinnedCard>?> = json.state

    suspend fun all(): List<PinnedCard> = json.read()

    suspend fun get(id: String): PinnedCard? = all().firstOrNull { it.id == id }

    /** Adds [card] after the others; one that's there already is replaced where it is, never there twice. */
    suspend fun add(card: PinnedCard) {
        var there = false
        json.update { list ->
            there = list.any { it.id == card.id }
            if (there) list.map { if (it.id == card.id) card.trimmed() else it } else list + card.trimmed()
        }
        AppLog.i("Cards", "${if (there) "Changed" else "Added"} custom card \"${card.title}\" (${card.look.name.lowercase()}, ${card.source.name.lowercase()}: ${card.detail})")
    }

    /** Adds [card] and puts its row first on Home, after the notices. */
    suspend fun addFirst(card: PinnedCard) {
        val others = all().filter { !it.notice }.map { it.id }
        add(card)
        withContext(Dispatchers.Main) {
            val s = graph.settings.current
            graph.settings.setHomeRows(HomeRow.withFirst(HomeRow.of(s.homeOrder, s.homeRows, others), listOf(HomeRow.card(card.id))))
        }
        AppLog.i("Cards", "\"${card.title}\" is first on Home")
    }

    /** Takes every card of the page at [route] off Home. */
    suspend fun removePage(route: String) {
        json.update { list -> list.filterNot { it.holdsPage(route) } }
        AppLog.i("Cards", "Removed the card of $route")
    }

    /**
     * Replaces the card with [card]'s id; its songs are made again next time it shows, when what it's made of changed
     * ([PinnedCard.contentKey]): not for its name, or its row's look.
     */
    suspend fun update(card: PinnedCard) {
        var same = false
        json.update { list -> list.map { if (it.id == card.id) card.trimmed().also { new -> same = new.contentKey == it.contentKey } else it } }
        if (!same) made.keys.removeAll { it.contains("-${card.id}-") }
        AppLog.i("Cards", "Changed custom card \"${card.title}\" (${card.look.name.lowercase()}, ${card.detail})")
    }

    suspend fun setShown(id: String, shown: Boolean) {
        json.update { list -> list.map { if (it.id == id) it.copy(shown = shown) else it } }
    }

    suspend fun remove(id: String) {
        json.update { list -> list.filterNot { it.id == id } }
        AppLog.i("Cards", "Removed custom card $id")
    }

    /**
     * A copy of card [id] with everything it has, as "<name> (copy)", right under it on Home; null when there's no such card.
     */
    suspend fun duplicate(id: String): PinnedCard? {
        var copy: PinnedCard? = null
        json.update { list -> PinnedCard.duplicated(list, id, PinnedCard.new().id).let { (changed, made) -> copy = made; changed } }
        copy?.let { AppLog.i("Cards", "Duplicated custom card $id as \"${it.title}\"") }
        return copy
    }

    suspend fun move(id: String, by: Int) {
        json.update { list ->
            val i = list.indexOfFirst { it.id == id }
            val j = i + by
            if (i < 0 || j !in list.indices) list else list.toMutableList().apply { add(j, removeAt(i)) }
        }
    }

    /** Today's songs for [card] and their albums; [round] above 0 makes a new set. */
    suspend fun content(card: PinnedCard, round: Int = 0): CardContent {
        val only = graph.library.onlyDownloaded() ?: return contentOf(card, round, "")
        // Kept apart from the whole card, and picked again as downloads come and go; a radio or a sound search, which a
        // server answers from everything there is, once a day as ever. A genre's songs are looked for on the phone.
        val radio = when {
            card.source == CardSource.RADIO -> card.radio
            card.pinnedPage == PinnedPage.RADIO -> card.page
            else -> null
        }
        val asked = card.source == CardSource.SOUND || (radio != null && !radio.startsWith("radio/genre/"))
        val shown = DOWNLOADED + if (asked) "" else only.shelf.songs.hashCode().toString()
        // Only the latest pick is kept, not one for each song that was downloaded.
        made.keys.removeAll { "-${card.id}-" in it && DOWNLOADED in it && !it.endsWith(shown) }
        return contentOf(card, round, shown).onPhone(only, graph.bookDownloads::isDownloaded)
    }

    private suspend fun contentOf(card: PinnedCard, round: Int, shown: String): CardContent {
        // A Siansa Beats card shows its mixes, not songs of its own.
        if (card.source == CardSource.BEATS) return CardContent(emptyList(), emptyList())
        val day = LocalDate.now()
        val key = "$day-${card.id}-${card.contentKey}-$round$shown"
        made[key]?.let { return it }
        val started = System.currentTimeMillis()
        if (card.source == CardSource.PAGE) {
            val content = pageContent(graph, card.page)
            AppLog.i("Cards", "Pinned ${card.page} \"${card.title}\": ${content.shownCount} in ${System.currentTimeMillis() - started}ms")
            // Read again each time, so a playlist changed shows at once. A radio is new songs each time: those are the day's.
            if (card.pinnedPage == PinnedPage.RADIO && !content.isEmpty) made[key] = content
            return content
        }
        val random = Random(daySeed(card.id, day, round))
        if (card.contents.fromBooks) {
            val (content, whole) = bookContent(card, random)
            AppLog.i("Cards", "Custom card \"${card.title}\": ${content.books.size} books, ${content.episodes.size} episodes in ${System.currentTimeMillis() - started}ms" +
                if (whole) "" else " (some requests failed: read again next time)")
            // Kept for the day only when it's whole and not Keep listening, which follows what you play (issue #782):
            // a failed or partial load, or what you're partway through, is read again next time.
            if (bookCardKeptForTheDay(card.contents, whole, content.isEmpty)) {
                made.keys.removeAll { !it.startsWith(day.toString()) }
                made[key] = content
            }
            return content
        }
        val (songs, albums) = when {
            card.source == CardSource.RADIO -> {
                val found = graph.radios.ofRoute(card.radio).take(card.size.coerceIn(1, PinnedCard.SIZE))
                found to if (card.look == CardLook.ALBUMS) albumIdsOf(found).take(ALBUMS).mapNotNull { graph.library.album(it) } else emptyList()
            }
            card.source == CardSource.SOUND -> {
                val found = graph.generator.soundSearch(card.sound.trim(), card.size.coerceAtMost(PinnedCard.SIZE))
                found to if (card.look == CardLook.ALBUMS) albumIdsOf(found).take(ALBUMS).mapNotNull { graph.library.album(it) } else emptyList()
            }
            !graph.library.isSynced -> throw IllegalStateException("Sync your library first (Settings › Your server, under your server)")
            card.contents == CardContents.ALBUMS -> {
                val needsFavourites = card.allRules.any { it.field == RuleField.FAVOURITE }
                val favourites = if (needsFavourites) graph.library.starredSongs().mapNotNullTo(HashSet()) { it.albumId } else emptySet()
                val stats = if (card.allRules.any { it.field in PLAY_FIELDS }) {
                    playStats().let { albumPlayStats(it, graph.library.albumIdsOf(it.keys)) }
                } else emptyMap()
                val picked = pickRuleAlbums(graph.library.albums("name"), card, random, favourites = favourites, stats = stats)
                // Playing the card plays its first albums in turn.
                picked.take(PLAY_ALBUMS).flatMap { graph.library.songsOf(it) } to picked
            }
            else -> {
                val needsAlbums = card.allRules.any { it.field in ALBUM_FIELDS } || card.sort in setOf(CardSort.ADDED, CardSort.PLAYED)
                val albumsById = if (needsAlbums) graph.library.albumsById() else emptyMap()
                val stats = if (card.allRules.any { it.field in PLAY_FIELDS } || card.sort == CardSort.PLAYED) playStats() else emptyMap()
                val all = graph.library.songsForRules(artists = card.allRules.any { it.field == RuleField.ARTIST })
                val picked = graph.library.songs(pickRuleSongs(all, card, random, albums = albumsById, stats = stats).map { it.id })
                picked to if (card.look == CardLook.ALBUMS) albumIdsOf(picked).take(ALBUMS).mapNotNull { graph.library.album(it) } else emptyList()
            }
        }
        AppLog.i("Cards", "Custom card \"${card.title}\": ${songs.size} songs, ${albums.size} albums in ${System.currentTimeMillis() - started}ms" +
            (if (card.source == CardSource.LIBRARY) " · ${card.contents.label.lowercase()} where ${if (card.matchAll) "all" else "any"} of: ${card.allRules.joinToString("; ") { it.text }}" else ""))
        made.keys.removeAll { !it.startsWith(day.toString()) }
        val content = CardContent(songs, albums)
        made[key] = content
        return content
    }

    /**
     * A card of books or episodes from Audiobookshelf (issue #782): the audiobooks in the card's order, the newest
     * episodes of the podcasts played or added most lately, or what's in progress, the most recent first.
     */
    /** The content, and whether every request for it worked (a partial one isn't kept for the day). */
    private suspend fun bookContent(card: PinnedCard, random: Random): Pair<CardContent, Boolean> {
        if (!graph.settings.current.booksReady) throw IllegalStateException("Set up Audiobookshelf in Settings › Services first")
        val size = card.size.coerceIn(1, MAX_SIZE)
        var whole = true
        /** One podcast's episodes; a failure leaves it out and marks the content partial. A cancel goes on up. */
        suspend fun episodesOf(podcast: Book): List<Episode> = try {
            graph.audiobookshelf.episodes(podcast.id)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            whole = false
            AppLog.w("Cards", "Episodes of \"${podcast.title}\" couldn't be read: ${e.message}")
            emptyList()
        }
        try {
            graph.books.refreshProgress()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            whole = false
        }
        val progress = graph.books.progress.value
        val content = when (card.contents) {
            CardContents.BOOKS -> {
                val all = graph.books.all(podcasts = false, sort = if (card.sort == CardSort.NAME) BookSort.TITLE else BookSort.ADDED)
                CardContent(emptyList(), emptyList(), books = if (card.sort == CardSort.RANDOM) all.shuffled(random).take(size) else all.take(size))
            }
            CardContents.EPISODES -> {
                val podcasts = graph.books.all(podcasts = true, sort = BookSort.RECENT).take(EPISODE_PODCASTS)
                val episodes = podcasts.flatMap { podcast -> episodesOf(podcast).take(EPISODES_EACH).map { podcast to it } }
                val ordered = when (card.sort) {
                    CardSort.NAME -> episodes.sortedBy { it.second.title.lowercase() }
                    CardSort.RANDOM -> episodes.shuffled(random)
                    else -> episodes.sortedByDescending { it.second.publishedAt }
                }
                CardContent(emptyList(), emptyList(), episodes = ordered.take(size), episodeProgress = episodeProgress())
            }
            else -> {
                // Keep listening: books part-way through, and the episode each podcast in progress was left on.
                val started = graph.books.inProgress()
                val books = started.filter { !it.podcast }
                val episodes = started.filter { it.podcast }.mapNotNull { podcast ->
                    val episodeId = progress[podcast.id]?.episodeId ?: return@mapNotNull null
                    episodesOf(podcast).firstOrNull { it.id == episodeId }?.let { podcast to it }
                }
                val byEpisode = episodeProgress()
                // "How many" counts books and episodes together: the most recently listened first, then cut once.
                val (keptBooks, keptEpisodes) = keepListening(books, episodes, size) { item ->
                    when (item) {
                        is Book -> progress[item.id]?.updatedAt ?: 0L
                        is Episode -> byEpisode[item.id]?.updatedAt ?: progress[item.podcastId]?.takeIf { it.episodeId == item.id }?.updatedAt ?: 0L
                        else -> 0L
                    }
                }
                CardContent(emptyList(), emptyList(), books = keptBooks, episodes = keptEpisodes, episodeProgress = byEpisode)
            }
        }
        return content to whole
    }

    /** Each episode's own progress (issue #782), or none when it can't be read: the podcast's latest is used then. */
    private suspend fun episodeProgress(): Map<String, BookProgress> = try {
        episodeProgressById(graph.audiobookshelf.progressList())
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        AppLog.w("Cards", "Episode progress couldn't be read: ${e.message}")
        emptyMap()
    }

    /** What the play history and the server's counts say about each song's plays. */
    private suspend fun playStats(): Map<String, PlayStats> =
        playStats(graph.history.bySong(), serverPlays(graph.library.songPlays(), graph.playCounts.latest()))

    private fun PinnedCard.trimmed() = copy(
        title = title.trim(), sound = sound.trim(), genre = genre.trim(), artist = artist.trim(), album = album.trim(), words = words.trim(),
        rules = rules.map { it.copy(value = it.value.trim(), value2 = it.value2.trim()) },
    )

    private companion object {
        const val ALBUMS = 20
        /** A podcast episodes card looks at this many podcasts, and their newest few episodes each. */
        const val EPISODE_PODCASTS = 12
        const val EPISODES_EACH = 4
        /** In the key of a card kept while only downloaded music showed. */
        const val DOWNLOADED = "-downloaded"
    }
}

/** Whether this card is the page at [route], pinned. */
fun PinnedCard.holdsPage(route: String): Boolean = source == CardSource.PAGE && page == route

/**
 * Whether a card of books or episodes is kept for the day (issue #782): only a whole, non-empty load, and never
 * Keep listening, which follows what you play. Anything else is read again next time the card shows.
 */
fun bookCardKeptForTheDay(contents: CardContents, whole: Boolean, empty: Boolean): Boolean =
    whole && !empty && contents != CardContents.LISTENING

/** Each podcast episode's own progress, by episode id (issue #782); books, which have no episode, are left out. */
fun episodeProgressById(all: List<BookProgress>): Map<String, BookProgress> =
    all.filter { it.episodeId != null }.groupBy { it.episodeId!! }.mapValues { (_, list) -> list.maxBy { it.updatedAt } }

/**
 * Keep listening's [books] and [episodes] together, the most recently listened first ([lastListened], epoch ms),
 * and at most [size] of them in all (issue #782: each was cut to [size] on its own, so a card could hold twice).
 */
fun keepListening(
    books: List<Book>,
    episodes: List<Pair<Book, Episode>>,
    size: Int,
    lastListened: (Any) -> Long,
): Pair<List<Book>, List<Pair<Book, Episode>>> {
    val merged = (books.map { it as Any to lastListened(it) } + episodes.map { it as Any to lastListened(it.second) })
        .sortedByDescending { it.second }
        .take(size.coerceAtLeast(0))
        .map { it.first }
    @Suppress("UNCHECKED_CAST")
    return merged.filterIsInstance<Book>() to merged.filterIsInstance<Pair<*, *>>().map { it as Pair<Book, Episode> }
}

/** The icons a notice of your own can have, by key, in the order they're offered. */
val NOTICE_ICONS = listOf(
    "album", "song", "new", "star", "heart", "fire", "bolt", "headphones",
    "mic", "piano", "calendar", "history", "explore", "party", "moon", "list",
)
