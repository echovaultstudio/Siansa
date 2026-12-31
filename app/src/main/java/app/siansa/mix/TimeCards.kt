package app.siansa.mix

import app.siansa.AppGraph
import app.siansa.data.JsonFile
import app.siansa.data.Users
import app.siansa.log.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.time.LocalDate

/**
 * Home's Time Machine card, kept on the phone (issue #1341): Home draws it from its file at once, and
 * it's made again every two hours ([CARD_FRESH_MS]) and for each new day, when Home opens or by the
 * background work that prepares the day's mixes; the card there is stays until the new one is made. Its plays come
 * from Siansa Beats' history when that's set up, else Koito, else Siansa's own history ([Insights.topOnce]). On this day's
 * lists are Siansa Beats' own where it makes them (1.5, [app.siansa.net.BeatsOnThisDay]), each with the cover it drew.
 */
class TimeCards(private val graph: AppGraph) {
    private val file = JsonFile(File(graph.app.filesDir, Users.scoped("time_card.json")), TimeCardKept.serializer()) { TimeCardKept() }
    private val asking = Mutex()
    @Volatile private var triedAt = 0L

    /** The card on the phone: null until read ([refresh] reads it) or while there's none. */
    val card: Flow<TimeCard?> = file.state.map { it?.card }

    /**
     * The card as last read, at once: what Home draws first when it comes back, so Your listening and On this day are
     * there from its first frame and Home lands where it was (going back "randomly goes back to some
     * other spot").
     */
    val current: TimeCard? get() = file.state.value?.card

    /**
     * Reads the card, and makes it again when it's from another day (or [force]: Home was pulled down), once the library
     * is on the phone. A try that couldn't reach the history keeps the card there is, and isn't repeated for [RETRY_MS].
     */
    suspend fun refresh(today: LocalDate = LocalDate.now(), force: Boolean = false): TimeCard? = asking.withLock {
        val kept = file.read().card
        val s = graph.settings.current
        val listed = graph.beatsOnThisDay.on
        val from = cardHistory(graph.beatsHistory.on, s.listenBrainzReady && graph.historyApi.isKoito(s.listenBrainzUrl), listed)
        val shown = cardShown(graph.library.ownHidden.value, graph.guests.shown.value)
        val now = System.currentTimeMillis()
        if (!force && !timeCardStale(kept, today, from, now, shown)) return@withLock kept
        if (!s.navidromeReady) return@withLock kept
        // Its songs, artists and genres are the library's. On a new phone, or right after a backup was restored, the
        // plays are there before the library is: a card made then had no songs and only artists' names, and stayed for
        // two hours. This isn't a try: it's asked for again as soon as the library is there.
        if (!graph.library.isSynced) {
            AppLog.d("TimeCard", "Not made yet: it waits for the library")
            return@withLock kept
        }
        // A new history, or other music shown, isn't a try that failed: it's made again now, not after the wait.
        val newHistory = kept != null && kept.day == today.toString() && kept.from != from
        val newShown = kept != null && kept.day == today.toString() && kept.shown != shown
        if (!force && !newHistory && !newShown && now - triedAt < RETRY_MS) return@withLock kept
        if (newHistory) AppLog.i("TimeCard", "Made again: its history is now ${from} (was ${kept?.from?.ifEmpty { "unknown" }})")
        if (newShown) AppLog.i("TimeCard", "Made again: the music shown is now $shown (was ${kept?.shown?.ifEmpty { "unknown" }})")
        triedAt = now
        val plans = timeCardPlans(today)
        val lists = if (listed) beatsLists(today, plans) ?: return@withLock kept else null
        val made = buildListeningCard(
            today, plans, made = lists,
            songsOf = { plan, limit ->
                // Only a finished month or year is kept for good: a day and the card's times move on every day.
                val lasting = plan.kind != TimeListKind.DAY && plan.kind != TimeListKind.RANGE
                runCatching { graph.insights.topOnce(plan.window, plan.key, limit, lasting) }
                    .onFailure { AppLog.w("TimeCard", "\"${plan.title}\" not made: ${it.message}") }
                    .getOrNull()?.takeIf { it.complete || it.songs.isNotEmpty() }
                    ?.tracks?.mapNotNull { t -> t.song?.let { PlayedSong(it, t.plays.toInt()) } }
            },
            artistsOf = { window ->
                runCatching { graph.insights.topArtistsOnce(window, CARD_ARTISTS * 2) }
                    .onFailure { AppLog.w("TimeCard", "The artists of ${window.label} not made: ${it.message}") }.getOrNull()
                    ?.map { CardArtist(it.name, it.plays.toInt(), it.artist?.id, it.artist?.coverArt, it.artist?.imageUrl) }
            },
            // Siansa Beats' genres by each song's sound where it has them, else the song's tag.
            genresOf = { songs ->
                val bySound = runCatching { graph.beatsGenres.ofSongs(songs.map { it.id }) }.getOrNull().orEmpty()
                val of: (app.siansa.data.Song) -> List<String> = { song -> bySound[song.id]?.map { it.name }?.takeIf { it.isNotEmpty() } ?: tagGenres(song) }
                of
            },
        )
        if (made == null) {
            AppLog.w("TimeCard", "Not made for $today: the history couldn't be reached; ${if (kept == null) "no card yet" else "keeping the one from ${kept.day}"}")
            return@withLock kept
        }
        file.update { TimeCardKept(made.copy(from = from, madeAt = now, shown = shown)) }
        AppLog.i("TimeCard", "Made for $today in ${System.currentTimeMillis() - now}ms: " +
            made.lists.joinToString { "${it.title} (${it.songIds.size})" }.ifEmpty { "no look back has enough plays" } + " · " +
            made.ranges.joinToString { "${it.range}: ${it.songs?.songIds?.size ?: 0} songs, ${it.artists.size} artists, ${it.genres.size} genres" })
        made
    }

    /** Siansa Beats' lists of [today] as the card keeps them; null when it couldn't be asked: the card on the phone stays, and it's tried again later. */
    private suspend fun beatsLists(today: LocalDate, plans: List<TimeListPlan>): Map<TimeListKind, TimeCardList>? = try {
        beatsCardLists(graph.beatsOnThisDay.of(today), plans, graph.library::songs, graph.library::artist)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppLog.w("TimeCard", "On this day not read from Siansa Beats: ${e.message}")
        null
    }

    private companion object {
        const val RETRY_MS = 15 * 60_000L
    }
}
