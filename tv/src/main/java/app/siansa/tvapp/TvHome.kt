package app.siansa.tvapp

import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.AppGraph
import app.siansa.car.latestMixes
import app.siansa.data.Album
import app.siansa.data.Artist
import app.siansa.data.Genre
import app.siansa.data.Mix
import app.siansa.data.Playlist
import app.siansa.data.RecentPlay
import app.siansa.data.cover
import app.siansa.log.AppLog
import app.siansa.mix.MixGenerator
import app.siansa.mix.MixRules
import app.siansa.mix.MoodRadio
import app.siansa.mix.moodRadios
import app.siansa.net.soundReady
import app.siansa.net.wordsReady
import app.siansa.ui.browseGenres
import app.siansa.ui.LocalGraph
import app.siansa.ui.LocalNav
import app.siansa.ui.LocalSnack
import app.siansa.ui.Space
import app.siansa.ui.artistRadioArtists
import app.siansa.ui.rediscoverSubtitle
import app.siansa.ui.tileColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.siansa.data.HomeSection as Section

/** One thing in a row on Home or a grid in the Library: OK opens it, or plays it (a radio). */
sealed interface TvItem {
    val key: String
    data class OfAlbum(val album: Album, val subtitle: String? = album.artist) : TvItem { override val key get() = "al:" + album.id }
    data class OfArtist(val artist: Artist) : TvItem { override val key get() = "ar:" + artist.id }
    /** An artist's radio: the artist with similar ones, played at once. */
    data class OfArtistRadio(val artist: Artist) : TvItem { override val key get() = "arr:" + artist.id }
    data class OfPlaylist(val playlist: Playlist) : TvItem { override val key get() = "pl:" + playlist.id }
    data class OfMix(val mix: Mix) : TvItem { override val key get() = "mx:" + mix.id }
    data class OfMood(val radio: MoodRadio) : TvItem { override val key get() = "md:" + radio.id }
    data class OfGenre(val genre: Genre) : TvItem { override val key get() = "gn:" + genre.name }
    /** Something played lately as a whole (Home's shortcuts on the phone): an album, a playlist, a mix… */
    data class OfShortcut(val play: RecentPlay) : TvItem { override val key get() = "sc:" + play.route }
    /** Today's personal mix of a kind (Your sound, On repeat, Discover for you): made when picked, then played. */
    data class OfPersonal(val kind: MixGenerator.Personal) : TvItem { override val key get() = "pm:" + kind.id }
    /**
     * One of Siansa Beats' mixes (For now, Made for you, More of you), its songs from the library; [whose] for a shown
     * user's (issue #1624). OK keeps it, as the phone does, and opens its page.
     */
    data class OfBeatsMix(val mix: app.siansa.net.BeatsMixes.BeatsMix, val songs: List<app.siansa.data.Song>, val keepDays: Int, val whose: String? = null) : TvItem {
        override val key get() = "bm:" + mix.id + (whose?.let { "~$it" } ?: "")
    }
    /**
     * A list of what you played (Your listening's top songs of a time, or On this day's look back): its [title] and
     * [line] as the phone's card has them; OK plays its songs.
     */
    data class OfTimeList(val list: app.siansa.mix.TimeCardList, val title: String, val line: String) : TvItem {
        override val key get() = "tl:" + list.kind
    }
    /** A song of one of your cards ([songs] its card's, [index] this one): OK plays the card from it, as on the phone. */
    data class OfCardSong(val songs: List<app.siansa.data.Song>, val index: Int, val card: String) : TvItem {
        override val key get() = "cs:$card:$index:" + songs[index].id
    }
    /** One of Your listening's reports (the phone's page, `report/{id}`): OK opens it. */
    data class OfReport(val report: app.siansa.ui.ListeningReport) : TvItem { override val key get() = "rp:" + report.id }
    /** An audiobook or a podcast (Audiobookshelf), with what its card says ("Continue", "Up next", "New"): OK opens its page. */
    data class OfBook(val book: app.siansa.data.Book, val label: String) : TvItem { override val key get() = "bk:" + book.id }
    /** One of the day's mixes that isn't made yet (Morning, Daytime, Evening, Night, or a vibe of your own): made when picked, then played. */
    data class MakeVibe(val vibe: app.siansa.data.Selector) : TvItem { override val key get() = "mv:" + vibe.id }
}

/**
 * [landscape]: wide cards that scroll sideways, however many there are (Today's mix). On Home, each row also carries
 * what Arrange Home says of its section (issue #895): its [look] (one of [TV_LOOKS]), whether its title shows
 * ([titled]), whether its cards show their lines ([lines]), a cover grid's columns and rows ([coverGrid]), and how many
 * cards a shortcut grid holds ([gridSize]). [key] tells rows apart in the list.
 */
data class TvRow(
    val title: String,
    val items: List<TvItem>,
    val landscape: Boolean = false,
    val look: app.siansa.data.HomeLook? = null,
    val titled: Boolean = true,
    val lines: Boolean = true,
    val coverGrid: app.siansa.data.CoverGridSize = app.siansa.data.CoverGridSize.DEFAULT,
    val gridSize: Int = TV_GRID_SIZE,
    val key: String = title,
)

/**
 * The looks a Home row can take on the TV (issue #895), of the phone's: covers in a row ([HomeLook.TILES]), cards with
 * their details beside the cover ([HomeLook.COVER_ROWS]), covers in a grid across the screen ([HomeLook.COVER_GRID]),
 * and small cards in rows of three, as Shortcuts ([HomeLook.GRID]). The phone's others (big cards, the carousel, a
 * banner, a list, a play button) are for a touch screen.
 */
val TV_LOOKS = listOf(app.siansa.data.HomeLook.TILES, app.siansa.data.HomeLook.COVER_ROWS, app.siansa.data.HomeLook.COVER_GRID, app.siansa.data.HomeLook.GRID)

/** The look [section] shows on the TV for what's [saved]: that, when the TV draws it; else as it came (Today's mix as cards). */
fun tvLook(section: Section, saved: app.siansa.data.HomeLook?): app.siansa.data.HomeLook =
    saved?.takeIf { it in TV_LOOKS } ?: if (section == Section.TODAY) app.siansa.data.HomeLook.COVER_ROWS else app.siansa.data.HomeLook.TILES

/** The rows the TV's Home has (Notices are its pills at the top, not a row): what Arrange Home on the TV lists. */
val TV_SECTIONS: List<Section> = listOf(
    Section.QUICK, Section.TODAY, Section.CAROUSEL, Section.BOOKS, Section.PODCASTS, Section.MADE_FOR_YOU, Section.MORE_OF_YOU,
    Section.SHOWN_NOW, Section.SHOWN_MADE, Section.SHOWN_MORE, Section.TIME_MACHINE, Section.ON_THIS_DAY,
    Section.REDISCOVER, Section.RADIOS, Section.PLAYLISTS, Section.ARTIST_RADIOS, Section.ADDED, Section.GENRES, Section.RANDOM,
)

/**
 * The TV's rows in Home's order, as the phone's Arrange Home lists them ([app.siansa.data.HomeRow.of]): its sections the
 * TV has, and your [cards] (a card of books or podcasts isn't on the TV).
 */
fun tvRows(settings: app.siansa.data.AppSettings, cards: List<app.siansa.mix.PinnedCard>): List<app.siansa.data.HomeRow> {
    val books = cards.filter { it.contents.fromBooks }.map { it.id }.toSet()
    return app.siansa.data.HomeRow.of(settings.homeOrder, settings.homeRows, cards.filter { !it.notice }.map { it.id })
        .filter { row -> if (row.card != null) row.card !in books else row.section in TV_SECTIONS }
}

/**
 * One of your cards as a row (issue #622 on the phone): its songs (each playing the card from there) or albums, or the
 * Siansa Beats mixes it picked; its name, and its look, title, lines and sizes as its row's choices are
 * ([app.siansa.mix.PinnedCard.homeRow]), a look the TV doesn't draw as Tiles.
 */
private suspend fun cardRow(graph: AppGraph, card: app.siansa.mix.PinnedCard): TvRow? {
    if (card.contents.fromBooks) return null
    val items: List<TvItem> = if (card.source == app.siansa.mix.CardSource.BEATS) {
        val answer = refreshed { graph.beatsMixes.refresh() } ?: graph.beatsMixes.state.value ?: return null
        app.siansa.mix.BeatsKind.mixes(answer, card.beats).mapNotNull { mix ->
            graph.library.songs(mix.songIds).takeIf { it.isNotEmpty() }?.let { TvItem.OfBeatsMix(mix, it, answer.keepDays) }
        }
    } else {
        val content = graph.pinnedCards.content(card)
        if (card.showsAlbums) content.albums.map { TvItem.OfAlbum(it) }
        else content.songs.indices.map { i -> TvItem.OfCardSong(content.songs, i, card.id) }
    }
    val r = card.homeRow
    return TvRow(
        card.title, items,
        look = r.look.takeIf { it in TV_LOOKS } ?: app.siansa.data.HomeLook.TILES,
        titled = r.title, lines = r.lines,
        coverGrid = cardGrid(r),
        gridSize = r.gridSize, key = app.siansa.data.HomeRow.CARD + card.id,
    )
}

/** A card row's cover grid, its columns and rows kept in the phone's bounds. */
internal fun cardGrid(r: app.siansa.mix.CardRow): app.siansa.data.CoverGridSize = app.siansa.data.CoverGridSize(
    r.columns.coerceIn(app.siansa.data.CoverGridSize.COLUMNS), r.rows.coerceIn(app.siansa.data.CoverGridSize.ROWS))

/** A shortcut grid's cards on the TV when none is chosen: two rows of three. */
const val TV_GRID_SIZE = 6

/** [row] as Arrange Home says [section]'s is shown, under the phone's name for it (issue #895). */
internal fun arranged(row: TvRow, section: Section, settings: app.siansa.data.AppSettings): TvRow = row.copy(
    // A shown user's row keeps its own name ("Made for Kids"); every other row has the phone's.
    title = if (section in Section.SHOWN) row.title else section.label,
    look = tvLook(section, settings.homeLooks[section]),
    titled = section !in settings.homeUntitled,
    lines = section !in settings.homeNoLines,
    coverGrid = settings.homeCoverGrids[section] ?: app.siansa.data.CoverGridSize.DEFAULT,
    gridSize = settings.homeGridSizes[section] ?: TV_GRID_SIZE,
    key = if (section in Section.SHOWN) section.id + ":" + row.title else section.id,
)

/**
 * Today's mixes on the TV: a card for every mix of the day, in the vibes' order, the one already made today or one
 * that makes it. The TV showed only the mixes already made, and with none a single "Make today's mix"; the day's
 * other mixes couldn't be reached. Mixes made today from something else (a carousel's) follow.
 */
internal fun todayTiles(vibes: List<app.siansa.data.Selector>, made: List<Mix>, today: String = java.time.LocalDate.now().toString()): List<TvItem> {
    // With no vibe switched on, the day's four from the start (Morning, Daytime, Evening, Night), so there's always a mix to make.
    val mine = vibes.filter { it.enabled }.ifEmpty { app.siansa.data.DefaultSelectors.all }
    val byVibe = mine.map { vibe -> made.firstOrNull { it.id == "$today-${vibe.id}" }?.let { TvItem.OfMix(it) } ?: TvItem.MakeVibe(vibe) }
    val ids = mine.map { "$today-${it.id}" }.toSet()
    return byVibe + made.filter { it.id !in ids }.map { TvItem.OfMix(it) }
}

/** What Home's Sync pill shows: at rest, turning while a sync runs, red when the last one failed. */
enum class SyncPill(val label: String) { IDLE("Sync"), SYNCING("Syncing…"), FAILED("Sync failed") }

/** Failed only for a sync that was asked for: the quiet check at start says nothing. */
internal fun syncPill(sync: app.siansa.data.SyncProgress): SyncPill = when {
    sync.running -> SyncPill.SYNCING
    sync.error != null && !sync.quiet -> SyncPill.FAILED
    else -> SyncPill.IDLE
}

/** How many covers a row on Home holds. */
private const val ROW_SIZE = 24

/**
 * Home's rows (issue #860), the phone's Home for the TV: in the order Home has on the phone (Settings › Home there), the
 * sections hidden there left out, and the ones only a phone can show (notices, cards, books…) skipped. Each row is read
 * on its own, so one that fails leaves the others.
 */
suspend fun homeRows(graph: AppGraph, onRead: (List<TvRow>) -> Unit = {}): List<TvRow> {
    val settings = graph.settings.current
    val started = android.os.SystemClock.elapsedRealtime()
    // All at once (issue #1074): read one after another, Home waited for the sum of them, and a slow one (Rediscover
    // asking a listen server that doesn't answer, artist radios asking for similar artists) held up the rest.
    // Home's rows as the phone has them (HomeRow.of): its sections, and each of your cards a row of its own wherever
    // Arrange Home put it (the owner, 1 Dec), each shown or hidden by itself.
    val cards = runCatching { graph.pinnedCards.all() }.getOrDefault(emptyList()).filter { !it.notice }
    val shown = tvRows(settings, cards).filter { row ->
        if (row.card != null) cards.firstOrNull { it.id == row.card }?.shown == true else row.section !in settings.homeHidden
    }
    // Each row as it's read (issue #1666): [onRead] has the rows read so far, in Home's order, after each one, as the
    // phone's Home shows each part once it's read. The rows' reads run on the caller's dispatcher, so [done] is only
    // touched from one thread.
    val done = arrayOfNulls<List<TvRow>>(shown.size)
    var firstShown = false
    val rows = coroutineScope {
        // Your listening's card once for both rows that show it (Gitar's review of #1651), asked alongside the other
        // rows and waited for only by those two (Gitar's reviews of #1649 and #1657: a slow card held up all of Home).
        val timeCardNow = if (shown.any { it.card == null && it.section.usesTimeCard }) async { timeCard(graph) } else null
        shown.mapIndexed { i, row ->
            async {
                val read = try {
                    val card = row.card?.let { id -> cards.firstOrNull { it.id == id } }
                    if (card != null) listOfNotNull(cardRow(graph, card))
                    else homeSectionRows(graph, row.section, if (row.section.usesTimeCard) timeCardNow?.await() else null).map { arranged(it, row.section, settings) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AppLog.w("Tv", "Home row ${row.key} failed: ${e.message}")
                    emptyList()
                }
                done[i] = read
                val soFar = readSoFar(done.asList())
                if (!firstShown && soFar.isNotEmpty()) {
                    firstShown = true
                    AppLog.d("Tv", "Home: first rows read in ${android.os.SystemClock.elapsedRealtime() - started} ms")
                }
                onRead(soFar)
                read
            }
        }.awaitAll().flatten().filter { it.items.isNotEmpty() }
    }
    AppLog.d("Tv", "Home: ${rows.size} rows read in ${android.os.SystemClock.elapsedRealtime() - started} ms")
    return rows
}

/**
 * What Home shows while it's read ([current] now, [soFar] read): opened with nothing shown ([opening]), the rows read so
 * far once there are any; read again with rows shown, those rows, untouched until all are read (issue #1666).
 */
internal fun rowsWhileReading(opening: Boolean, current: List<TvRow>?, soFar: List<TvRow>): List<TvRow>? =
    if (opening && soFar.isNotEmpty()) soFar else current

/** The rows read so far ([done], in Home's order, null where a row isn't read yet), the empty ones left out. */
internal fun readSoFar(done: List<List<TvRow>?>): List<TvRow> = done.filterNotNull().flatten().filter { it.items.isNotEmpty() }

/**
 * Home's rows as last shown (issue #1074), kept while the app runs: Home is left and come back to all the time on the
 * TV (an album, now playing, Back), and each time it started empty, with a spinner for the second or more the rows
 * take to read. Coming back, the rows shown last are there at once, and are read again behind them. Kept for the
 * [AppGraph] they were read from, so nothing of another session shows.
 */
internal class HomeRowsKept {
    private var from: Any? = null
    private var rows: List<TvRow>? = null

    fun of(graph: Any): List<TvRow>? = rows.takeIf { from === graph }

    fun keep(graph: Any, shown: List<TvRow>) {
        from = graph
        rows = shown
    }
}

private val homeKept = HomeRowsKept()

/**
 * [section]'s rows: one, except a shown user's (issue #1624), one for each other user shown with this one. With
 * Siansa Beats making Home's mixes (as on the phone: BeatsSound.mixes and its use for mixes switched on), For now, Made
 * for you, More of you and the shown users' rows are its shelves; without it, the phone's own.
 */
private suspend fun homeSectionRows(graph: AppGraph, section: Section, card: app.siansa.mix.TimeCard? = null): List<TvRow> {
    val s = settings(graph)
    val beats = app.siansa.net.BeatsSound.mixes.value && s.beatsFor(app.siansa.data.BeatsUse.MIXES)
    val shelf = Section.shelfOf(section)
    return when (rowSource(beats, section)) {
        RowSource.BEATS -> listOfNotNull(beatsRow(graph, graph.beatsMixes, shelf!!, null))
        RowSource.SHOWN_USERS -> otherShownUsers(graph.guests.shown.value, app.siansa.data.Users.active).mapNotNull { user ->
            val whose = app.siansa.net.BeatsMixes.whoseName(graph.guests.settingsOf(user).current.navidromeUser)
            beatsRow(graph, graph.beatsMixesOf(user), shelf!!, whose)
        }
        RowSource.NONE -> emptyList()
        RowSource.PHONE -> listOfNotNull(homeRow(graph, section, card))
    }
}

/** Where a Home row's items come from. */
internal enum class RowSource { BEATS, SHOWN_USERS, PHONE, NONE }

/**
 * Where [section]'s row comes from: Siansa Beats' shelf when it makes Home's mixes ([beats]) and the section has one;
 * a shown user's rows only from Siansa Beats (none without it); otherwise the phone's own.
 */
internal fun rowSource(beats: Boolean, section: Section): RowSource {
    val shelf = Section.shelfOf(section)
    return when {
        section in Section.SHOWN -> if (beats && shelf != null) RowSource.SHOWN_USERS else RowSource.NONE
        beats && shelf != null -> RowSource.BEATS
        else -> RowSource.PHONE
    }
}

/** The users shown with this one ([active]), each a row of their own, in order. */
internal fun otherShownUsers(shown: Set<Int>, active: Int): List<Int> = (shown - active).sorted()

/**
 * Whether a Siansa Beats mix is a card: it has songs in the library, and a mix of forgotten artists stays out when
 * they're found in the library ([forgottenFound]: they're in Artist radios then) unless Artist radios are from your
 * listening only ([mine]), as on the phone.
 */
internal fun beatsMixShown(songCount: Int, hasPeople: Boolean, forgottenFound: Boolean, mine: Boolean): Boolean =
    songCount > 0 && (mine || !hasPeople || !forgottenFound)

/**
 * Siansa Beats' [shelf] ("now", "daily", "more") as a row, asked of [source] as the phone's Home asks it, its mixes'
 * songs from the library. A mix of forgotten artists found in the library stays out unless Artist radios are from your
 * listening only, as on the phone (they're in Artist radios). [whose]: a shown user's, named as theirs ("Made for Kids").
 */
private suspend fun beatsRow(graph: AppGraph, source: app.siansa.net.BeatsMixes, shelf: String, whose: String?): TvRow? {
    val answer = refreshed { source.refresh() } ?: source.state.value ?: return null
    val found = answer.shelves.firstOrNull { it.key == shelf } ?: return null
    val mine = app.siansa.mix.ArtistsFrom.of(settings(graph).artistRadiosFrom) == app.siansa.mix.ArtistsFrom.MINE
    val items = found.mixes.mapNotNull { mix ->
        val songs = graph.library.songs(mix.songIds)
        // Left out only when its forgotten artists are found in the library (they're in Artist radios then), as the
        // phone does (Gitar's review of #1647).
        val forgottenFound = !mine && songs.isNotEmpty() && mix.people.isNotEmpty() &&
            app.siansa.ui.forgottenArtists(mix, songs) { id -> graph.library.artist(id) }.isNotEmpty()
        if (!beatsMixShown(songs.size, mix.people.isNotEmpty(), forgottenFound, mine)) return@mapNotNull null
        TvItem.OfBeatsMix(mix, songs, answer.keepDays, whose)
    }
    val title = app.siansa.net.BeatsMixes.title(found).let { t -> whose?.let { app.siansa.net.BeatsMixes.titleFor(t, it) } ?: t }
    return TvRow(title, items)
}

private suspend fun homeRow(graph: AppGraph, section: Section, timeCard: app.siansa.mix.TimeCard? = null): TvRow? {
    val library = graph.library
    fun albums(list: List<Album>) = list.distinctBy { it.id }.take(ROW_SIZE).map { TvItem.OfAlbum(it) }
    return when (section) {
        Section.QUICK -> TvRow(Section.QUICK.label, graph.recentPlays.all().filter { shortcutOpens(it.route) }.take(ROW_SIZE).map { TvItem.OfShortcut(it) })
        // Today's personal mixes first (AudioMuse's need it set up), then the mixes made so far.
        // The daily mixes made today (Today's mix and the ones for each time of day, Settings › Auto Generated Mixes).
        Section.TODAY -> TvRow(Section.TODAY.label, todayTiles(graph.selectors.all(), todaysMixes(graph)), landscape = true)
        // Without Siansa Beats' mixes: the phone's own in each row (MixRules.personalIn), Your sound in Made for you
        // with the mixes made lately, On repeat, Discover for you and Smooth run in More of you (issue #895).
        Section.MADE_FOR_YOU -> TvRow(
            Section.MADE_FOR_YOU.label,
            personalTiles(graph, Section.MADE_FOR_YOU) +
                latestMixes(graph.mixes.all()).filter { mix -> MixGenerator.Personal.entries.none { mix.selectorId == it.id } && !madeToday(mix) }
                    .take(ROW_SIZE).map { TvItem.OfMix(it) },
        )
        Section.MORE_OF_YOU -> TvRow(Section.MORE_OF_YOU.label, personalTiles(graph, Section.MORE_OF_YOU))
        // Your books and Your podcasts from Audiobookshelf (issue #895), as the phone's carousel picks them: started
        // ones first, then Up next in a series, then new ones.
        Section.BOOKS, Section.PODCASTS -> if (settings(graph).booksReady) {
            val podcasts = section == Section.PODCASTS
            runCatching { graph.books.refreshShelves(podcasts) }.onFailure { if (it is CancellationException) throw it; AppLog.w("Tv", "Books' shelves: ${it.message}") }
            val shelved = graph.books.shelvesState.value[podcasts].orEmpty().flatMap { shelf -> shelf.books.map { shelf.id to it } }
            TvRow(section.label, app.siansa.ui.booksForCarousel(shelved, graph.books.progress.value).map { (label, book) -> TvItem.OfBook(book, label) })
        } else null
        // Your listening (issues #1341, #1343): the time chosen on the phone's card (Last 30 days at first), its top
        // songs to play and its most played artists; nothing without a listening history.
        Section.TIME_MACHINE -> timeCard?.let { card ->
            val range = app.siansa.mix.ListenRange.of(settings(graph).listenRange)
            val data = card.range(range)
            val songs = data?.songs?.takeIf { it.songIds.isNotEmpty() }?.let { TvItem.OfTimeList(it, "Your top songs", range.label) }
            val artists = data?.artists.orEmpty().mapNotNull { a -> a.id?.let { graph.library.artist(it) } }.map { TvItem.OfArtist(it) }
            TvRow(Section.TIME_MACHINE.label, listOfNotNull(songs) + artists)
        }
        // On this day (the owner, 27 Nov): a year ago today, last year this month, last month and last year, as the
        // phone's card has them (OnThisDay), those hidden in its cog left out.
        Section.ON_THIS_DAY -> timeCard?.let { card ->
            val s = settings(graph)
            TvRow(Section.ON_THIS_DAY.label, app.siansa.ui.OnThisDay.lists(card, app.siansa.ui.OnThisDay.hasHistory(s), app.siansa.ui.OnThisDay.hidden(s.onThisDayHidden))
                .map { list -> app.siansa.ui.OnThisDay.words(list).let { w -> TvItem.OfTimeList(list, w.title, w.line) } })
        }
        // For now without Siansa Beats: the phone's carousel for this hour and day, its mixes made today or made when
        // picked (AI mixes, so only with the search by words set up, as on the phone).
        Section.CAROUSEL -> if (app.siansa.mix.MixRules.showsAiMixes(settings(graph).wordsReady)) {
            TvRow(Section.CAROUSEL.label, carouselTiles(graph))
        } else null
        Section.REDISCOVER -> TvRow("Rediscover", graph.insights.rediscover().take(ROW_SIZE).map { TvItem.OfAlbum(it.album, rediscoverSubtitle(it)) })
        Section.RADIOS -> if (settings(graph).wordsReady) TvRow("Radios", moodRadios.map { TvItem.OfMood(it) }) else null
        Section.PLAYLISTS -> TvRow("Your playlists", graph.playlists.removed.visible(library.playlists()).take(ROW_SIZE).map { TvItem.OfPlaylist(it) })
        // Not on the TV (the owner, 14 Nov): Jump back in already has what was played lately, albums included.
        Section.RECENT -> null
        Section.ARTIST_RADIOS -> TvRow("Artist radios", artistRadioArtists(graph, ROW_SIZE).also { picked ->
            // Their photos as the phone's Home: Navidrome finds an artist's photo when they're looked up (ArtistPhotos).
            graph.scope.launch { graph.artistPhotos.refresh(picked) }
        }.map { TvItem.OfArtistRadio(it) })
        Section.ADDED -> TvRow("Recently added", albums(library.albums("newest")))
        // Siansa Beats' genres as last saved, or the songs' tags, as the phone's Home (app.siansa.ui.browseGenres).
        Section.GENRES -> TvRow("Your genres", graph.browseGenres(ROW_SIZE).map { TvItem.OfGenre(it) })
        Section.RANDOM -> TvRow(RANDOM_PICKS, albums(library.randomAlbums(ROW_SIZE)))
        // Notices, the carousel, cards, books and podcasts are the phone's.
        else -> null
    }
}

private fun settings(graph: AppGraph) = graph.settings.current

/** Your listening's card, brought up to date as the phone's Home does when it shows it; null with nothing played yet. */
private suspend fun timeCard(graph: AppGraph): app.siansa.mix.TimeCard? {
    if (!settings(graph).navidromeReady) return null
    val card = refreshed { graph.timeCards.refresh() } ?: graph.timeCards.current
    return card?.takeIf { !it.empty }
}

/**
 * [refresh]'s answer, or null when it failed: the answer kept from before is used then. A cancelled Home load stays
 * cancelled (Gitar's review of #1649: runCatching caught the cancel and finished the request for nothing).
 */
internal suspend fun <T> refreshed(refresh: suspend () -> T?): T? = try {
    refresh()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    AppLog.d("Tv", "Home: asking again failed (${e.message}); what was kept is shown")
    null
}

/** The phone's own mixes from your listening for [row] (MixRules.personalIn), each made when picked. */
private fun personalTiles(graph: AppGraph, row: Section): List<TvItem> =
    personalKinds(row, settings(graph).soundReady, settings(graph).phoneSmoothRun).map { TvItem.OfPersonal(it) }

/** The phone's own mixes from your listening in [row], those it shows with [soundReady] and Smooth run [smoothOn]. */
internal fun personalKinds(row: Section, soundReady: Boolean, smoothOn: Boolean): List<MixGenerator.Personal> =
    app.siansa.mix.MixRules.personalIn(row).filter { MixRules.showsPersonal(it, soundReady, smoothOn) }

/** For now's mixes for this hour and day (the phone's HomeCarousel): made today, or a card that makes it. */
private suspend fun carouselTiles(graph: AppGraph, today: String = java.time.LocalDate.now().toString()): List<TvItem> {
    val now = java.time.LocalDateTime.now()
    val carousel = app.siansa.data.carouselFor(graph.carousels.all(), now.hour, now.dayOfWeek.value) ?: return emptyList()
    return carouselItems(carousel, graph.mixes.all(), today)
}

/**
 * [carousel]'s tiles: none when it has fewer usable mixes than a carousel needs; each the mix [made] today for it, or a
 * card that makes it.
 */
internal fun carouselItems(carousel: app.siansa.data.Carousel, made: List<Mix>, today: String): List<TvItem> {
    if (carousel.usable.size < app.siansa.data.Carousel.MIN) return emptyList()
    return carousel.usable.indices.map { i ->
        val vibe = carousel.selectorFor(i)
        made.firstOrNull { it.id == "$today-${vibe.id}" }?.let { TvItem.OfMix(it) } ?: TvItem.MakeVibe(vibe)
    }
}

/** A mix made today: mixes are kept by date ("2026-11-05-…"). */
fun madeToday(mix: Mix, today: String = java.time.LocalDate.now().toString()): Boolean = mix.id.startsWith(today)

private suspend fun todaysMixes(graph: AppGraph): List<Mix> =
    graph.mixes.all().filter { madeToday(it) && MixGenerator.Personal.entries.none { p -> it.selectorId == p.id } }.sortedByDescending { it.id }

/** The shortcuts the TV can open: albums, playlists, mixes, artists and radios (books and cards are the phone's). */
fun shortcutOpens(route: String): Boolean =
    listOf("album/", "playlist/", "mix/", "artist/", "radio/").any { route.startsWith(it) }

@Composable
fun TvHome() {
    val graph = LocalGraph.current
    val version by graph.library.version.collectAsStateWithLifecycle()
    val sync by graph.sync.progress.collectAsStateWithLifecycle()
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    // The rows shown last time are there at once (issue #1074), and read again behind them.
    var rows by remember { mutableStateOf(homeKept.of(graph)) }
    var readHere by remember { mutableStateOf(false) }
    // Read again when the library changes, but only once it has stopped changing for a moment: a sync changes it many
    // times a minute, and reading Home again each time made the rows jump and the remote lose its place.
    // While a sync runs, nothing is read again (issue #953): Home is read once it's done, and rows that didn't change
    // stay as they are, so the TV doesn't redraw them.
    // Siansa Beats' mixes, asked again now and then (the phone asks every minute while Home shows them), redraw their rows.
    val beatsMixes by graph.beatsMixes.state.collectAsStateWithLifecycle()
    val shownUsers by graph.guests.shown.collectAsStateWithLifecycle()
    val cards by graph.pinnedCards.state.collectAsStateWithLifecycle()
    LaunchedEffect(version, settings.homeOrder, settings.homeHidden, settings.homeLooks, settings.homeUntitled, settings.homeNoLines,
        settings.homeCoverGrids, settings.homeGridSizes, beatsMixes?.askedAt, shownUsers, settings.listenRange, settings.onThisDayHidden, settings.homeRows, cards, sync.running) {
        if (rows != null) {
            if (sync.running) return@LaunchedEffect
            // Coming back to Home, the kept rows are read again straight away; after that, only once things settle.
            if (readHere) delay(RELOAD_PAUSE_MS)
        }
        // Opened with nothing to show yet, each row shows once it's read (issue #1666); with rows already shown, they're
        // replaced only once all are read, so a row isn't taken away and put back as Home is read again.
        val opening = rows == null
        val read = homeRows(graph) { soFar -> rows = rowsWhileReading(opening, rows, soFar) }
        val next = steadyRows(rows, read)
        readHere = true
        if (next !== rows) rows = next
        homeKept.keep(graph, next)
    }
    // Siansa Beats' genre list brought up to date now and then, as on the phone (Home reads the saved one).
    LaunchedEffect(Unit) { if (graph.library.isSynced && graph.beatsGenres.stale()) graph.beatsGenres.refresh() }
    val play = rememberTvPlay()
    val nav = LocalNav.current
    // The phone's notices (issue #784): what needs you, what you're partway through, what's new; shown or hidden in
    // Settings › Home › Notices, as on the phone.
    val notices = app.siansa.ui.rememberNotices(graph, settings, shown = app.siansa.data.HomeSection.NOTICES !in settings.homeHidden)
    val loaded = rows
    if (loaded == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = Space.Small, bottom = Space.Large),
        verticalArrangement = Arrangement.spacedBy(Space.Section),
    ) {
        // One bar of pills (issue #996): Shuffle, Liked songs and Sync, then the notices, side by side in one track
        // instead of a row of notices over a row of buttons. No Today's mix pill (the owner, 14 Nov): it played the
        // hour's mix, which is a card in Today's mixes.
        item("quick") {
            TvPillBar(Modifier.testTag("tvPillBar")) {
                item("shuffle") {
                    TvButton("Shuffle your library", Icons.Rounded.Shuffle, quiet = true, modifier = Modifier.initialFocus(),
                        onClick = { play.label("your library") { graph.library.randomSongs(SHUFFLE_SONGS) } })
                }
                item("liked") {
                    // Opens the list, as Liked songs does on the phone (the owner, 14 Nov: it started playing instead).
                    TvButton("Liked songs", Icons.Rounded.Favorite, quiet = true, onClick = { nav.navigate(TvRoutes.LIKED) })
                }
                // Sync, here on Home (the owner, 14 Nov): OK syncs the library and its covers; no page opens and
                // nothing pops up. The arrows turn while it runs and go red when it failed.
                item("sync") { SyncPillButton(sync) }
                if (notices.isNotEmpty()) {
                    item("divider") { TvPillDivider() }
                }
                items(notices, key = { "notice:" + it.key }) { notice ->
                    TvButton(notice.text, app.siansa.ui.noticeIcon(notice.kind), quiet = true, modifier = Modifier.testTag("tvNotice"), onClick = {
                        AppLog.i("Tv", "Notice opened: ${notice.kind.id}")
                        graph.notices.tap(notice.kind)
                        runCatching { nav.navigate(notice.route) }.onFailure { AppLog.w("Tv", "Couldn't open notice ${notice.route}: ${it.message}") }
                    })
                }
            }
        }
        if (showsSyncLine(sync)) {
            item("sync") {
                Text(
                    "Syncing your library: ${sync.albums} albums, ${sync.songs} songs so far.",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = TV_EDGE),
                )
            }
        }
        if (loaded.isEmpty()) {
            item("empty") {
                Text(
                    "Nothing here yet. Your albums, mixes and radios show here once your library has synced.",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = TV_EDGE),
                )
            }
        }
        // Each row's key apart from the column's own items (issue #1664): Shortcuts' key is its section's, "quick", the
        // same as the pill bar's, and two items with one key stopped the app as Home opened.
        items(loaded, key = { homeRowKey(it) }) { row -> TvItemRow(row) }
    }
}

/** A Home row's key in Home's column, apart from the column's own items (the pill bar, the sync line, the empty text). */
internal fun homeRowKey(row: TvRow): String = "row:" + row.key

/** How a row of [count] covers fills the screen (issue #996). */
enum class RowLook { WIDE_CARDS, FILLED, SCROLLING }

/**
 * Six covers fill a TV's width: a row with fewer used to leave the rest empty (issue #996). Up to [WIDE_SLOTS], they're
 * wide cards, a third of the width each; four or five, covers sharing the width; six or more, covers that scroll.
 */
internal fun rowLook(count: Int): RowLook = when {
    count <= WIDE_SLOTS -> RowLook.WIDE_CARDS
    count < GRID_COLUMNS -> RowLook.FILLED
    else -> RowLook.SCROLLING
}

/** A wide card is a third of the screen: one or two leave room for the rest, as a third card would. */
internal const val WIDE_SLOTS = 3

/** A titled row of covers that fills the screen, scrolling sideways as the remote moves along it when there are many. */
@Composable
fun TvItemRow(row: TvRow) {
    val look = row.look ?: if (row.landscape) app.siansa.data.HomeLook.COVER_ROWS else app.siansa.data.HomeLook.TILES
    Column(verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
        if (row.titled) Text(row.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = TV_EDGE))
        androidx.compose.runtime.CompositionLocalProvider(
            // A cover grid of more columns than [CoverGridSize.NAMED_COLUMNS] has no room for names, as on the phone.
            LocalTileNames provides (look != app.siansa.data.HomeLook.COVER_GRID || row.coverGrid.named),
            LocalTileLines provides row.lines,
        ) {
            when (look) {
                app.siansa.data.HomeLook.COVER_ROWS -> WholeTiles(Space.Page) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = TV_EDGE, vertical = Space.Small),
                        horizontalArrangement = Arrangement.spacedBy(Space.Page),
                        modifier = Modifier.testTag("tvLandscapeRow").tvRow(),
                    ) {
                        items(row.items, key = { it.key }) { item -> TvItemTile(item, Modifier.width(LANDSCAPE_CARD), wide = true) }
                    }
                }
                app.siansa.data.HomeLook.COVER_GRID -> TvGrid(row.items.take(row.coverGrid.count), row.coverGrid.columns, "tvCoverGrid") { item, m ->
                    TvItemTile(item, m, width = Dp.Unspecified)
                }
                app.siansa.data.HomeLook.GRID -> TvGrid(row.items.take(row.gridSize), WIDE_SLOTS, "tvShortcutGrid") { item, m ->
                    TvItemTile(item, m, wide = true)
                }
                else -> CoversRow(row.items)
            }
        }
    }
}

/** Covers in a row (Tiles): wide cards for a few, covers sharing the width for a handful, scrolling covers for more. */
@Composable
private fun CoversRow(items: List<TvItem>) {
    when (rowLook(items.size)) {
        RowLook.SCROLLING -> WholeTiles(Space.Page) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = TV_EDGE, vertical = Space.Small),
                horizontalArrangement = Arrangement.spacedBy(Space.Page),
                modifier = Modifier.testTag("tvScrollingRow").tvRow(),
            ) {
                items(items, key = { it.key }) { item -> TvItemTile(item) }
            }
        }
        RowLook.FILLED -> Row(
            Modifier.fillMaxWidth().padding(horizontal = TV_EDGE, vertical = Space.Small).tvRow(),
            horizontalArrangement = Arrangement.spacedBy(Space.Page),
        ) {
            items.forEach { item -> TvItemTile(item, Modifier.weight(1f), width = Dp.Unspecified) }
        }
        RowLook.WIDE_CARDS -> Row(
            Modifier.fillMaxWidth().padding(horizontal = TV_EDGE, vertical = Space.Small).testTag("tvWideRow").tvRow(),
            horizontalArrangement = Arrangement.spacedBy(Space.Page),
        ) {
            items.forEach { item -> TvItemTile(item, Modifier.weight(1f), wide = true) }
            repeat(WIDE_SLOTS - items.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/**
 * [items] in lines of [columns] across the screen, each as wide as its share (a cover grid, a shortcut grid). The remote
 * goes along a line and down to the next; a last line that isn't full keeps its cards the same width as the others.
 */
@Composable
private fun TvGrid(items: List<TvItem>, columns: Int, tag: String, tile: @Composable (TvItem, Modifier) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = TV_EDGE, vertical = Space.Small).testTag(tag), verticalArrangement = Arrangement.spacedBy(Space.Page)) {
        items.chunked(columns.coerceAtLeast(1)).forEach { line ->
            Row(Modifier.fillMaxWidth().tvRow(), horizontalArrangement = Arrangement.spacedBy(Space.Page)) {
                line.forEach { item -> tile(item, Modifier.weight(1f)) }
                repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** One item as a cover (or a [wide] card): OK opens it (an album, a playlist…) or plays it (a radio). */
@Composable
fun TvItemTile(item: TvItem, modifier: Modifier = Modifier, width: Dp = TILE_WIDTH, wide: Boolean = false) {
    val nav = LocalNav.current
    val play = rememberTvPlay()
    // Artists' photos looked up this run (ArtistPhotos): the library's picture id may still be Navidrome's placeholder.
    val freshCovers by LocalGraph.current.artistPhotos.covers.collectAsStateWithLifecycle()
    when (item) {
        is TvItem.OfAlbum -> TvTile(item.album.name, item.subtitle, item.album.coverArt, { nav.navigate(TvRoutes.album(item.album.id)) }, modifier, width = width, wide = wide)
        is TvItem.OfArtist -> TvTile(item.artist.name, null, freshCovers[item.artist.id] ?: item.artist.coverArt, { nav.navigate(TvRoutes.artist(item.artist.id)) }, modifier, width = width, round = true, wide = wide)
        is TvItem.OfArtistRadio -> TvTile("${item.artist.name} radio", "With similar artists", freshCovers[item.artist.id] ?: item.artist.coverArt, { play.artistRadio(item.artist) }, modifier, width = width, round = true, wide = wide)
        is TvItem.OfPlaylist -> TvTile(item.playlist.name, "${item.playlist.songCount} songs", item.playlist.coverArt, { nav.navigate(TvRoutes.playlist(item.playlist.id)) }, modifier, width = width, wide = wide)
        is TvItem.OfMix -> TvTile(item.mix.title, "${item.mix.songs.size} songs", item.mix.songs.firstOrNull()?.cover, { nav.navigate(TvRoutes.mix(item.mix.id)) }, modifier, width = width, wide = wide)
        is TvItem.OfMood -> TvTile(item.radio.name, "Sound radio", null, { play.moodRadio(item.radio) }, modifier, width = width,
            colors = Color(item.radio.colors.first) to Color(item.radio.colors.second), wide = wide)
        is TvItem.OfGenre -> TvTile(item.genre.name, "${item.genre.songCount} songs", null, { play.genreRadio(item.genre.name) }, modifier, width = width, colors = app.siansa.ui.genreColors(item.genre.name), wide = wide)
        // A radio's own cover in its colours, as on the phone's shortcuts, never one of its songs'.
        is TvItem.OfShortcut -> app.siansa.ui.generatedCoverColors(item.play.route).let { own ->
            TvTile(item.play.title, shortcutKind(item.play.route), if (own != null) null else item.play.cover, { nav.navigate(item.play.route) }, modifier,
                width = width, wide = wide, colors = own)
        }
        is TvItem.MakeVibe -> TvTile(item.vibe.name, "Make today's ${item.vibe.name} mix", null, { play.vibe(item.vibe) }, modifier, width = width,
            colors = tileColors(item.vibe.name), wide = wide)
        is TvItem.OfBeatsMix -> TvTile(item.mix.name, item.mix.caption, item.songs.firstOrNull()?.cover, { play.beatsMix(item) { nav.navigate(TvRoutes.mix(it)) } },
            modifier, width = width, wide = wide)
        is TvItem.OfTimeList -> TvTile(item.title, item.line, item.list.covers.firstOrNull(), { play.timeList(item.list) }, modifier, width = width, wide = wide)
        is TvItem.OfCardSong -> item.songs[item.index].let { song ->
            TvTile(song.title, song.artist, song.cover, { play.from(item.songs, item.index) }, modifier, width = width, wide = wide)
        }
        is TvItem.OfReport -> TvTile(item.report.title, "Your listening · ${item.report.period.lowercase().replaceFirstChar { it.uppercase() }}", null,
            { nav.navigate("report/${item.report.id}") }, modifier, width = width, colors = tileColors("report-${item.report.id}"), wide = wide)
        is TvItem.OfBook -> TvTile(item.book.title, listOf(item.label, item.book.author).filter { it.isNotBlank() }.joinToString(" · "), item.book.cover,
            { nav.navigate(if (item.book.podcast) "podcast/${item.book.id}" else "book/${item.book.id}") }, modifier, width = width, wide = wide)
        is TvItem.OfPersonal -> TvTile(item.kind.title, "Made for you today", null, { play.personal(item.kind) }, modifier, width = width, colors = tileColors(item.kind.title), wide = wide)
    }
}

private fun shortcutKind(route: String): String = when {
    route.startsWith("album/") -> "Album"
    route.startsWith("playlist/") -> "Playlist"
    route.startsWith("mix/") -> "Mix"
    route.startsWith("artist/") -> "Artist"
    else -> "Radio"
}

/**
 * Starting playback from the TV's pages: a list that takes a moment to build (a radio, Today's mix) says so while it
 * loads, and says why if it fails, the way the phone's Home does.
 */
class TvPlay(private val graph: AppGraph, private val launcher: app.siansa.ui.PlayLauncher, private val scope: kotlinx.coroutines.CoroutineScope, private val notify: (String) -> Unit) {
    fun label(what: String, shuffle: Boolean = false, songs: suspend () -> List<app.siansa.data.Song>) {
        scope.launch {
            val list = runCatching { songs() }.onFailure { AppLog.w("Tv", "Couldn't start $what: ${it.message}") }.getOrDefault(emptyList())
            if (list.isEmpty()) notify("Nothing to play in $what yet.") else graph.player.play(list, shuffle = shuffle)
        }
    }

    /** One of the day's mixes ([TvItem.MakeVibe]): made now, then played. */
    /**
     * Plays a list of what was played (Your listening, On this day). On this day's card of today is seen once played,
     * as on the phone (it isn't new any more).
     */
    fun timeList(list: app.siansa.mix.TimeCardList) {
        scope.launch {
            val day = graph.timeCards.current?.day
            if (app.siansa.ui.OnThisDay.isNew(list) && day != null && graph.settings.current.onThisDaySeen != day) {
                AppLog.i("Tv", "On this day: today's card seen")
                graph.settings.save(graph.settings.current.copy(onThisDaySeen = day))
            }
            // A cancel stays a cancel, and a library that couldn't be read isn't "not in your library" (Gitar's review
            // of #1649).
            val songs = try {
                withContext(Dispatchers.IO) { graph.library.songs(list.songIds) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w("Tv", "Your listening / On this day: songs not read: ${e.message}")
                notify("Couldn't read your library. Try again.")
                return@launch
            }
            if (songs.isEmpty()) notify("None of these songs are in your library now.") else graph.player.play(songs)
        }
    }

    /** Plays [songs] from the one at [index], as a card's song does on the phone. */
    fun from(songs: List<app.siansa.data.Song>, index: Int) {
        if (songs.isNotEmpty()) graph.player.play(songs, startIndex = index)
    }

    /** Keeps Siansa Beats' mix, as the phone does when one is opened, then opens its page ([open] with its id). */
    fun beatsMix(item: TvItem.OfBeatsMix, open: (String) -> Unit) {
        scope.launch {
            val kept = app.siansa.ui.keptBeatsMix(item.mix, item.songs, item.keepDays, item.whose)
            // Its page opens only once it's kept: a mix that wasn't has no page (Gitar's review of #1653).
            runCatching { graph.mixes.save(kept) }
                .onSuccess { open(kept.id) }
                .onFailure {
                    if (it is CancellationException) throw it
                    AppLog.w("Tv", "Siansa Beats' mix ${item.mix.name} wasn't kept: ${it.message}")
                    notify("Couldn't open ${item.mix.name}. Try again in a moment.")
                }
        }
    }

    fun vibe(vibe: app.siansa.data.Selector) {
        scope.launch {
            notify("Making ${vibe.name}…")
            val made = runCatching { graph.generator.ensure(vibe, force = false) }
                .onFailure { if (it is CancellationException) throw it; AppLog.w("Tv", "${vibe.name} mix failed: ${it.message}") }
            play(made, vibe.name)
        }
    }

    /** Plays a mix just made, or says why there is none: the reason the maker gave, not a guess at it. */
    private suspend fun play(made: Result<Mix?>, what: String) {
        val mix = made.getOrNull()
        if (mix == null || mix.songs.isEmpty()) {
            notify(noMixReason(what, made.exceptionOrNull()?.message))
            return
        }
        graph.player.play(mix.songs)
        graph.recentPlays.note("mix/${mix.id}", mix.title, mix.songs.firstOrNull()?.cover)
    }

    /** Today's personal mix of [kind], made if it isn't yet (it can take a moment with AudioMuse), then played. */
    fun personal(kind: MixGenerator.Personal) {
        scope.launch {
            notify("Making ${kind.title}…")
            val mix = runCatching { graph.generator.ensurePersonal(kind) }.onFailure { AppLog.w("Tv", "${kind.title} failed: ${it.message}") }
            val made = mix.getOrNull()
            if (made == null || made.songs.isEmpty()) {
                notify(mix.exceptionOrNull()?.message ?: "${kind.title} isn't ready yet.")
                return@launch
            }
            graph.player.play(made.songs)
            graph.recentPlays.note("mix/${made.id}", made.title, made.songs.firstOrNull()?.cover)
        }
    }

    fun artistRadio(artist: Artist) =
        launcher.progressivePicks("${artist.name} radio", { graph.radios.artistStart(artist) }) { graph.radios.artistMore(artist, it) }

    fun moodRadio(radio: MoodRadio) = launcher(radio.name) { graph.radios.mood(radio) }

    /** A genre's radio as on the phone (GenreRadio): 30 of its songs at random, more as they play, never all of them. */
    fun genreRadio(name: String) {
        scope.launch {
            val songs = runCatching { graph.genreRadio.songsOf(name) }.getOrDefault(emptyList())
            if (songs.isEmpty()) notify("No songs of $name on this TV") else {
                graph.genreRadio.start(name, songs)
                notify("$name radio: ${minOf(songs.size, app.siansa.mix.GenreRadio.PICKS)} songs, more as they play")
            }
        }
    }
}

@Composable
fun rememberTvPlay(): TvPlay {
    val graph = LocalGraph.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    return remember(graph, snack, scope) {
        TvPlay(graph, app.siansa.ui.PlayLauncher(graph, snack, scope), scope) { message -> scope.launch { snack.showSnackbar(message) } }
    }
}

/** Why a mix couldn't be made, for the TV: the maker's own [reason] when it gave one. */
internal fun noMixReason(what: String, reason: String?): String =
    if (reason.isNullOrBlank()) "$what has no songs yet. Try again once your library has synced." else "$what couldn't be made: $reason"

/** Home's Sync pill: the circle of arrows Sync all has on the phone, turning while a sync runs, red after one failed. */
@Composable
private fun SyncPillButton(sync: app.siansa.data.SyncProgress) {
    val graph = LocalGraph.current
    val state = syncPill(sync)
    val turn = if (state == SyncPill.SYNCING) {
        val turning = androidx.compose.animation.core.rememberInfiniteTransition(label = "sync")
        turning.animateFloat(
            0f, -FULL_TURN,
            androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(SYNC_TURN_MS, easing = androidx.compose.animation.core.LinearEasing)),
            label = "sync-turn",
        ).value
    } else {
        0f
    }
    TvButton(
        state.label, Icons.Rounded.Sync, quiet = true,
        iconTint = if (state == SyncPill.FAILED) MaterialTheme.colorScheme.error else null,
        iconTurn = turn,
        modifier = Modifier.testTag("tvSync"),
        onClick = {
            if (state == SyncPill.SYNCING) return@TvButton
            AppLog.i("Tv", "Sync from Home's pill")
            graph.refreshCovers(afterSync = true)
            graph.sync.start(full = true)
        },
    )
}

private const val FULL_TURN = 360f
private const val SYNC_TURN_MS = 1_400

/** A landscape card's width: three and a bit across the screen, so it shows there are more to the right. */
private val LANDSCAPE_CARD = 280.dp

private const val SHUFFLE_SONGS = 200
private const val RELOAD_PAUSE_MS = 4_000L

/** The row of random albums: they stay the same until Home is opened again (issue #953). */
internal const val RANDOM_PICKS = "Random picks"  // Section.RANDOM.label

/**
 * Home's rows read again ([new]) with what's shown ([old]) kept where nothing changed (issue #953): a row equal to the
 * one shown stays that same row, Random picks keeps its albums, and when nothing changed at all the old list comes
 * back, so the screen isn't drawn again for nothing.
 */
internal fun steadyRows(old: List<TvRow>?, new: List<TvRow>): List<TvRow> {
    if (old == null) return new
    val before = old.associateBy { it.key }
    val kept = new.map { row ->
        val was = before[row.key] ?: return@map row
        // Random picks keeps its albums, but takes what Arrange Home now says of it (Gitar's review of #1645).
        val next = if (row.title == RANDOM_PICKS) row.copy(items = was.items) else row
        if (was == next) was else next
    }
    return if (kept == old) old else kept
}

/**
 * Whether Home says the library is syncing: only while a sync runs, not the quiet check at start. Once one is done
 * (or failed) the line goes; it stayed before, "so far" and all, until the app was opened again.
 */
internal fun showsSyncLine(sync: app.siansa.data.SyncProgress): Boolean =
    !sync.quiet && sync.running
