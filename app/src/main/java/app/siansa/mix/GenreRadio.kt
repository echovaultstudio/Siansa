package app.siansa.mix

import app.siansa.AppGraph
import app.siansa.data.Song
import app.siansa.log.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

/**
 * A genre playing: never the whole genre in the queue (some have thousands of songs), but [PICKS] songs of it, and
 * [PICKS] more as the queue comes to its end, for as long as the queue is still the genre's: once you play something
 * else, or add your own songs after it, it stops adding. Its songs come in one of two ways: in the page's order from a
 * song on, until the list ends ([startInOrder], the page's Play and a tap on a song), or at random, for as long as you
 * listen ([start], the page's Shuffle and the TV's genres).
 *
 * The genre's songs are the ones Siansa Beats hears in it when it's there, the songs' genre tags otherwise ([songsOf]).
 * The picks prefer the songs the sound is sure of (a country album had crept into Electro House
 * on a faint score): each song's chance is its score squared ([weightedPicks]), so a sure song comes up many times
 * as often as a faint one, and by the tags (no scores) every song is as likely.
 */
class GenreRadio(private val graph: AppGraph) {
    private class Session(
        val name: String,
        val ids: List<String>,
        val weights: Map<String, Float>,
        val used: MutableSet<String>,
        var lastId: String,
        /** Playing the list in its order: where in [ids] the songs not queued yet begin; null for random picks. */
        var nextAt: Int? = null,
    ) {
        /** The player has the radio's songs (until then, the queue before it is still showing). */
        var seen = false

        /** The last song before the newest ones were added: the queue may still show it for a moment after they are. */
        var lastBefore: String? = null
    }

    @Volatile private var session: Session? = null

    /** Whether a genre radio is adding songs: Keep playing leaves the queue's end to it. */
    val active: Boolean get() = session != null

    /** The genre's name while its radio plays, for the queue and the log. */
    val name: String? get() = session?.name

    init {
        // On the main thread, like the player and [start]: the queue's end is compared with the songs added there.
        graph.scope.launch(Dispatchers.Main) {
            graph.player.state.map { Triple(it.left, it.queue.lastOrNull()?.id, it.hasMedia) }.distinctUntilChanged().collect { (left, lastId, hasMedia) ->
                val s = session ?: return@collect
                if (!hasMedia) return@collect
                if (!s.seen) {
                    if (lastId == s.lastId) s.seen = true else return@collect
                }
                // The queue isn't the radio's any more (something else plays, or songs were added after its picks).
                if (lastId == s.lastId) {
                    s.lastBefore = null
                } else if (lastId != s.lastBefore) {
                    AppLog.i("Radio", "Genre radio \"${s.name}\": the queue changed, so no more songs are added")
                    session = null
                    return@collect
                }
                if (left <= WHEN_LEFT) topUp(s)
            }
        }
    }

    /** Every song of genre [name] on the phone: the ones Siansa Beats hears in it, or the songs' genre tags. */
    suspend fun songsOf(name: String): List<Song> = withContext(Dispatchers.IO) {
        val heard = graph.beatsGenres.songIds(name, MOST_SONGS)?.let { ids ->
            graph.library.keepSyncedSongs(graph.library.songs(ids), "Genre").distinctBy { it.id }
        }
        BeatsGenres.pick(name, heard) { graph.library.songsOfGenre(name, MOST_SONGS) }
    }

    /**
     * Starts genre [name]'s radio from its [songs] (the page's list): [first] first when given, then random picks to
     * make [PICKS]. Must be called on the main thread (the player). Says how many songs it queued: 0 when none can play.
     */
    fun start(name: String, songs: List<Song>, first: Song? = null): Int {
        if (songs.isEmpty()) return 0
        // Without a connection only downloaded songs play, so they are what's picked from.
        val can = graph.player.playable(songs, say = true)
        if (can.isEmpty()) return 0
        val used = LinkedHashSet<String>()
        val weights = graph.beatsGenres.weightsOf(name)
        val picks = firstPicks(can, first?.takeIf { f -> can.any { it.id == f.id } }, PICKS, Random.Default, weights)
        picks.forEach { used += it.id }
        graph.songRadio.stop()
        session = Session(name, can.map { it.id }, weights, used, picks.last().id)
        graph.player.play(picks)
        AppLog.i("Radio", "Genre radio \"$name\": ${picks.size} of ${can.size} songs" + (first?.let { ", from \"${it.title}\"" } ?: "") + scoresLine(picks.map { it.id }, weights))
        return picks.size
    }

    /**
     * Plays genre [name]'s [songs] (the page's list) in their order, from [first] when given: [PICKS] of them, and the
     * next ones as the queue comes to its end. After the list's last song, Playback › When the queue ends decides. Must
     * be called on the main thread (the player).
     */
    fun startInOrder(name: String, songs: List<Song>, first: Song? = null) {
        val from = first?.let { f -> songs.indexOfFirst { it.id == f.id } } ?: 0
        // Not in the list (it changed meanwhile): the song alone.
        val list = if (from < 0) listOfNotNull(first) else songs.subList(from, songs.size)
        if (list.isEmpty()) return
        // Without a connection only downloaded songs play, so the batches are made of those.
        val run = graph.player.playable(list, say = true).distinctBy { it.id }
        if (run.isEmpty()) return
        graph.songRadio.stop()
        val batch = run.take(PICKS)
        // The whole rest of the list fits: nothing to add later.
        session = if (run.size <= PICKS) null else Session(name, run.map { it.id }, emptyMap(), LinkedHashSet(), batch.last().id, nextAt = PICKS)
        graph.player.play(batch)
        AppLog.i("Radio", "Genre \"$name\" in order: ${batch.size} of ${run.size} songs" + (first?.let { ", from \"${it.title}\"" } ?: ""))
    }

    /** Stops adding songs (something else was chosen to play). */
    fun stop() {
        session = null
    }

    @Volatile private var adding = false

    /** The library's songs with these [ids], in their order. */
    private suspend fun songsById(ids: List<String>): List<Song> {
        val songs = withContext(Dispatchers.IO) { graph.library.songs(ids) }.associateBy { it.id }
        return ids.mapNotNull { songs[it] }
    }

    private fun topUp(s: Session) {
        if (adding) return
        adding = true
        val queue = graph.player.queueGeneration
        graph.scope.launch {
            try {
                var at = s.nextAt
                var next = emptyList<Song>()
                if (at != null) {
                    // The list's next songs; past any that left the library meanwhile.
                    while (next.isEmpty() && at < s.ids.size) {
                        val ids = s.ids.subList(at, minOf(s.ids.size, at + PICKS))
                        next = songsById(ids)
                        at += ids.size
                    }
                } else {
                    next = songsById(nextPicks(s.ids, s.used, PICKS, Random.Default, s.weights))
                    if (next.isEmpty()) return@launch
                }
                val listEnds = at != null && at >= s.ids.size
                // The player only answers on the main thread; called from here, it refused and the radio ended.
                val added = withContext(Dispatchers.Main) {
                    // Another list was started meanwhile: the songs aren't its own, also while the radio hasn't noticed yet.
                    if (session !== s || graph.player.queueGeneration != queue) return@withContext false
                    // The list's end is queued: what follows it is Playback › When the queue ends' to say.
                    if (listEnds) session = null
                    if (next.isEmpty()) return@withContext false
                    if (at != null) s.nextAt = at else next.forEach { s.used += it.id }
                    s.lastBefore = s.lastId
                    s.lastId = next.last().id
                    graph.player.addAll(next)
                    true
                }
                if (!added) return@launch
                AppLog.i("Radio", "Genre radio \"${s.name}\": added ${next.size} more" + scoresLine(next.map { it.id }, s.weights))
            } finally {
                adding = false
            }
        }
    }

    companion object {
        /** Songs of a genre queued at a time. */
        const val PICKS = 30
        /** Songs left after the one playing when more are added. */
        const val WHEN_LEFT = 2
        /** The most songs of a genre read for its page and its radio: all of them, in any library there is. */
        const val MOST_SONGS = 50_000

        /** [first] (when given), then random songs of [songs] to make [count], the sure ones ([weights]) more often. */
        fun firstPicks(songs: List<Song>, first: Song?, count: Int, random: Random, weights: Map<String, Float> = emptyMap()): List<Song> {
            val rest = songs.filter { it.id != first?.id }.distinctBy { it.id }
            val byId = rest.associateBy { it.id }
            val picked = weightedPicks(rest.map { it.id }, weights, count, random).mapNotNull { byId[it] }
            return (listOfNotNull(first) + picked).distinctBy { it.id }.take(count)
        }

        /**
         * The next [count] song ids from [ids] not [used] yet, at random, the sure ones ([weights]) more often. Once every
         * song has been played, it starts over, leaving out the last few played so a song doesn't come straight back.
         */
        fun nextPicks(ids: List<String>, used: MutableSet<String>, count: Int, random: Random, weights: Map<String, Float> = emptyMap()): List<String> {
            var fresh = ids.filter { it !in used }
            if (fresh.isEmpty()) {
                val recent = used.toList().takeLast(minOf(ids.size / 2, PICKS * 2)).toSet()
                used.retainAll(recent)
                fresh = ids.filter { it !in used }
            }
            return weightedPicks(fresh, weights, count, random)
        }

        /**
         * [count] of [ids] at random without repeats, each one's chance its score in [weights] squared (a song without
         * a score counts as [NO_SCORE], so by the tags all are alike): a sure song at 0.6 comes up 16 times as often
         * as a faint one at 0.15. Efraimidis–Spirakis: a random key per song, raised to 1/weight, the highest kept.
         */
        fun weightedPicks(ids: List<String>, weights: Map<String, Float>, count: Int, random: Random): List<String> =
            ids.map { id -> id to Math.pow(random.nextDouble().coerceAtLeast(1e-12), 1.0 / weightOf(weights[id])) }
                .sortedByDescending { it.second }
                .take(count)
                .map { it.first }

        /** A song's chance against the others': its score squared, [NO_SCORE] without one. */
        internal fun weightOf(score: Float?): Double {
            val s = (score ?: NO_SCORE).toDouble().coerceIn(0.01, 1.0)
            return s * s
        }

        /** The score a song counts as when the genre came without scores (the tags, or Siansa Beats before 0.36). */
        const val NO_SCORE = 0.5f

        /** For the log: the picks' scores, lowest and highest, when there are any. */
        internal fun scoresLine(ids: List<String>, weights: Map<String, Float>): String {
            val scores = ids.mapNotNull { weights[it] }
            if (scores.isEmpty()) return ""
            return " · scores %.2f to %.2f, %d sure".format(java.util.Locale.ROOT, scores.min(), scores.max(), scores.count { it >= SURE })
        }

        /** A score the sound is sure of (Siansa Beats' own line). */
        const val SURE = 0.4f
    }
}
