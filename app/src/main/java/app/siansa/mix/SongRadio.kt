package app.siansa.mix

import app.siansa.AppGraph
import app.siansa.data.Song
import app.siansa.log.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * How far a song radio may wander from the song it started from (issue #256), set in Settings › Radios & mixes.
 */
enum class RadioDrift(val label: String, val hint: String) {
    CLOSE("Stay close", "Every song is like the one the radio started from."),
    SOME("A little", "Mostly like the first song, with a few steps away from it."),
    FREE("Wander", "Each new batch follows the song playing, so the radio drifts.");

    companion object {
        fun parse(name: String?): RadioDrift = entries.firstOrNull { it.name == name } ?: SOME
    }
}

/**
 * How alike each song is to the one playing, for a reshape (issue #786): by its place in AudioMuse's list of songs
 * like the one playing ([likePlaying], the most alike first), as a top-up ranks them; a song not on it (queued from
 * further away) counts as fairly alike, so it neither wins nor loses on that alone.
 */
fun reshapeLikeness(likePlaying: List<String>): (String) -> Double {
    val at = likePlaying.withIndex().associate { (i, id) -> id to i }
    return { id -> at[id]?.let { likenessByRank(it, likePlaying.size) } ?: NOT_LISTED_LIKENESS }
}

/** The likeness of a queued song AudioMuse didn't list as like the one playing. */
const val NOT_LISTED_LIKENESS = 0.5

/** The radio's queued songs a reshape left out, so a later top-up may bring them back (issue #786). */
fun reshapeLeftOut(queued: List<String>, picked: List<String>): List<String> = queued.filter { it !in picked.toSet() }

/** Where a top-up looks for songs: like the first song, like the one playing, or like the one playing but kept near the first. */
enum class RadioAnchor { SEED, CURRENT, CURRENT_NEAR_SEED }

/** The anchor for the [topUp]th top-up (0 first): "A little" alternates, starting from the first song. */
fun radioAnchor(drift: RadioDrift, topUp: Int): RadioAnchor = when (drift) {
    RadioDrift.CLOSE -> RadioAnchor.SEED
    RadioDrift.SOME -> if (topUp % 2 == 0) RadioAnchor.SEED else RadioAnchor.CURRENT_NEAR_SEED
    RadioDrift.FREE -> RadioAnchor.CURRENT
}

/**
 * Songs like the one playing that are also among the songs like the first one, in the order they're like the one
 * playing, leaving out ones already heard. Null when fewer than [atLeast] are left, so the caller goes back to the
 * first song.
 */
fun nearSeed(likeCurrent: List<String>, likeSeed: Collection<String>, heard: Set<String>, count: Int, atLeast: Int = 5): List<String>? {
    val seedSet = likeSeed.toHashSet()
    val kept = likeCurrent.filter { it in seedSet && it !in heard }.distinct().take(count)
    return kept.takeIf { it.size >= atLeast }
}

/**
 * A song radio that keeps going: AudioMuse finds songs that sound like the seed and share its mood. The
 * seed always plays first. Whenever only a few songs are left, more are found, from the seed or the song
 * playing, as far as [RadioDrift] allows. Without AudioMuse, Navidrome's similar songs are used. Playing
 * anything else ends the radio.
 */
/**
 * [hits] without songs from the albums of [songs] (the owner, 2 Dec, issue #1512): a radio from a song carries on with
 * music like it from elsewhere, not the rest of its album. All of [hits] when nothing else is left.
 */
fun otherAlbums(hits: List<app.siansa.net.ClapHit>, songs: List<Song>): List<app.siansa.net.ClapHit> =
    hits.filter { h -> songs.none { onAlbumOf(it, h.album, h.artist) } }.ifEmpty { hits }

class SongRadio(private val graph: AppGraph) {
    private val _seed = MutableStateFlow<Song?>(null)
    /** The song the radio started from, or null when no radio is on. */
    val seed: StateFlow<Song?> = _seed.asStateFlow()

    /** How the radio picks (issue #337): Steady, songs in the order they're alike; DJ, ordered for smooth changes. */
    @Volatile var mode: ContinuousMode = ContinuousMode.STEADY
        private set

    private var watcher: Job? = null
    /** The reshape being worked out; a newer one replaces it, so the last shape picked is the one that lands. */
    private var reshaping: Job? = null
    private val heard = LinkedHashSet<String>()
    /** The songs heard or queued as songs, not copies ([SongVersions], issue #1516): a live version isn't another song. */
    private val heardSongs = HashSet<String>()
    private var topping = false
    private var topUps = 0

    init {
        graph.player.onNewQueue = { stop() }
    }

    /**
     * Starts from [song] in [mode] (Steady or DJ, issue #337): if it's playing, it keeps playing and the radio
     * follows; otherwise it plays first. Only the radio's songs follow it, marked in the queue as added by the
     * radio, and more are added as it nears the end, so the music doesn't stop.
     */
    fun start(song: Song, mode: ContinuousMode = ContinuousMode.STEADY, shape: MixShape? = null, onError: (String) -> Unit = {}) {
        stop()
        // Each new radio starts as Steady vibes with no surprises; a shape picked for the last one doesn't carry over.
        if (graph.settings.resetMixShape()) AppLog.i("SongRadio", "Mix shape back to Steady vibes, no surprises, for the new radio")
        // Started from the DJ mix bar on a shape (issue #1035): the mix has that shape from its first songs.
        if (shape != null && mode == ContinuousMode.DJ) {
            graph.settings.setMixShape(shape)
            AppLog.i("SongRadio", "Starts as ${shape.label}")
        }
        // Versions of the last radio's songs don't count against this one.
        heardSongs.clear()
        val picked = if (mode == ContinuousMode.OFF) ContinuousMode.STEADY else mode
        graph.scope.launch {
            val started = System.currentTimeMillis()
            // A steady DJ mix picks its songs from a wider lot (the owner, 12 Nov): on its rails, only the ones near
            // the first song in tempo and energy may play, and 30 alike held too few of them.
            val wide = steadyDj(picked)
            val similar = runCatching { arrange(picked, song, find(song, if (wide) START * DJ_WIDER else START, seed = song), count = START, start = song) }
                .onFailure { AppLog.w("SongRadio", "Couldn't find similar songs: ${it.message}") }
                .getOrDefault(emptyList())
            if (similar.isEmpty()) {
                withContext(Dispatchers.Main) { onError("No similar songs found for ${song.title}") }
                return@launch
            }
            AppLog.i(
                "SongRadio",
                "Started (${picked.label}) from ${song.id} \"${song.title}\" with ${similar.size} songs in ${System.currentTimeMillis() - started}ms",
            )
            withContext(Dispatchers.Main) {
                val playingSeed = graph.player.state.value.current?.id == song.id
                if (playingSeed) {
                    graph.player.replaceUpcoming(similar, auto = true)
                } else {
                    // The first song as chosen, then the radio's picks, marked as such in the queue.
                    graph.player.play(listOf(song))
                    graph.player.addAll(similar, auto = true)
                }
                this@SongRadio.mode = picked
                heard.clear()
                heardSongs.clear()
                heardSongs += SongVersions.key(song.title, song.artist)
                heardSongs += similar.map { SongVersions.key(it.title, it.artist) }
                topUps = 0
                heard += song.id
                heard += similar.map { it.id }
                _seed.value = song
                watch()
            }
        }
    }

    /**
     * The mix's shape or surprise changed (issue #649): the radio's songs not yet played are picked again from the
     * one playing, so the new shape starts with the next song. Only in DJ mode, and only the songs the radio added;
     * anything you queued yourself stays where it is, first.
     *
     * The picks come from the radio's queued songs and a fresh lot like the one playing (issue #786): with only the
     * queued ones there was often nothing calmer, brighter or more surprising at a tempo that mixes, so the next
     * song stayed the same and only later ones moved. As many are queued as before; ones that don't fit the new
     * shape go, and may come back later.
     */
    fun reshape() {
        if (_seed.value == null || mode != ContinuousMode.DJ) return
        val state = graph.player.state.value
        val current = state.current ?: return
        val upcoming = state.queue.withIndex().filter { it.index > state.index }
        val mine = upcoming.filter { it.index in state.auto }.map { it.value }
        val yours = upcoming.filter { it.index !in state.auto }.map { it.value }
        if (mine.size < 2) return
        reshaping?.cancel()
        reshaping = graph.scope.launch {
            val started = System.currentTimeMillis()
            val reshaped = try {
                reshapePicks(current, yours.lastOrNull() ?: current, mine)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e  // a newer shape was picked
            } catch (e: Exception) {
                AppLog.w("SongRadio", "Couldn't reshape the mix: ${e.message}")
                null
            } ?: return@launch
            val (arranged, fresh) = reshaped
            val s = graph.settings.current
            val kept = arranged.count { a -> mine.any { it.id == a.id } }
            AppLog.i(
                "SongRadio",
                "Reshaped (${s.mixShape.label.lowercase()}, surprise ${s.mixSurprise} %): ${arranged.size} songs, $kept kept, " +
                    "${arranged.size - kept} new of $fresh found, ${mine.size - kept} left out, next \"${arranged.firstOrNull()?.title}\" " +
                    "in ${System.currentTimeMillis() - started}ms",
            )
            withContext(Dispatchers.Main) {
                // Still the same radio and song: otherwise the queue has moved on and the order would be stale.
                val now = graph.player.state.value
                if (_seed.value != null && now.current?.id == current.id) {
                    graph.player.replaceUpcoming(yours, arranged)
                    // Songs left out may come back in a later top-up; the new ones count as heard.
                    heard -= reshapeLeftOut(mine.map { it.id }, arranged.map { it.id }).toSet()
                    heard += arranged.map { it.id }
                    heardSongs += arranged.map { SongVersions.key(it.title, it.artist) }
                }
            }
        }
    }

    /**
     * The songs for a reshape after [after] (the playing song, or the last one you queued): from [queued] and a
     * fresh lot like [playing], each by how alike AudioMuse says it is to [playing]. Returns them and how many new
     * ones were found.
     */
    private suspend fun reshapePicks(playing: Song, after: Song, queued: List<Song>): Pair<List<Song>, Int> {
        val like = graph.sonic.similar(playing.id, (RESHAPE_POOL + heard.size).coerceAtMost(MAX_POOL))
        val queuedIds = queued.map { it.id }.toSet()
        val fresh = graph.generator.resolveHits(otherAlbums(like, listOfNotNull(playing, _seed.value)).filter { it.id != playing.id && it.id !in heard && it.id !in queuedIds })
            .filter { it.id != playing.id && it.id !in heard && it.id !in queuedIds }
            .let { newSongs(it, queued + playing) }
            .distinctBy { it.id }
            .take(RESHAPE_POOL)
        val rank = reshapeLikeness(like.map { it.id })
        val arranged = graph.continuousPlay.djArrange(after, queued + fresh, count = queued.size, start = _seed.value) { id -> rank(id) }
        return arranged to fresh.size
    }

    fun stop() {
        if (_seed.value != null) AppLog.i("SongRadio", "Stopped")
        watcher?.cancel()
        watcher = null
        reshaping?.cancel()
        reshaping = null
        _seed.value = null
    }

    /** Tops the queue up when three or fewer songs are left. */
    private fun watch() {
        watcher?.cancel()
        watcher = graph.scope.launch {
            graph.player.state
                .map { it.queue.size - it.index - 1 to it.current }
                .distinctUntilChanged()
                .collectLatest { (left, current) ->
                    if (left > 3 || current == null || topping || _seed.value == null) return@collectLatest
                    topping = true
                    try {
                        val seed = _seed.value ?: return@collectLatest
                        val drift = graph.settings.current.radioDrift
                        val anchor = radioAnchor(drift, topUps++)
                        val found = newSongs(topUp(seed, current, anchor, if (steadyDj(mode)) TOP_UP * DJ_WIDER else TOP_UP).filter { it.id !in heard })
                        // DJ carries on from the last song queued, for a smooth change into the new ones.
                        val tail = graph.player.state.value.queue.lastOrNull() ?: current
                        val more = arrange(mode, tail, found, count = TOP_UP, start = seed)
                        AppLog.i(
                            "SongRadio",
                            "Topped up with ${more.size} songs (${drift.label.lowercase()}, ${anchor.name.lowercase()}) " +
                                "like \"${if (anchor == RadioAnchor.SEED) seed.title else current.title}\"",
                        )
                        heard += more.map { it.id }
                        heardSongs += more.map { SongVersions.key(it.title, it.artist) }
                        if (more.isNotEmpty()) withContext(Dispatchers.Main) { graph.player.addAll(more, auto = true) }
                    } catch (e: Exception) {
                        AppLog.w("SongRadio", "Top-up failed: ${e.message}")
                    } finally {
                        topping = false
                    }
                }
        }
    }

    /** The next songs, by [anchor]; when the playing song has little left near the first, the first song's. */
    private suspend fun topUp(seed: Song, current: Song, anchor: RadioAnchor, count: Int = TOP_UP): List<Song> = when (anchor) {
        RadioAnchor.CURRENT -> find(current, count)
        // Everything like the first song heard already: carry on from the one playing rather than stop.
        RadioAnchor.SEED -> find(seed, count).ifEmpty { find(current, count) }
        RadioAnchor.CURRENT_NEAR_SEED -> {
            // Wide enough around the first song to still find new ones after a long listen.
            val likeSeed = graph.sonic.similar(seed.id, (heard.size + 200).coerceAtMost(MAX_POOL))
            val likeCurrent = graph.sonic.similar(current.id, maxOf(80, count * 2))
            val byId = (likeSeed + likeCurrent).associateBy { it.id }
            val albums = listOf(seed, current)
            val ids = nearSeed(otherAlbums(likeCurrent, albums).map { it.id }, otherAlbums(likeSeed, albums).map { it.id }, heard + current.id, count)
            if (ids != null) graph.generator.resolveHits(ids.mapNotNull { byId[it] }) else find(seed, count)
        }
    }

    /**
     * At most [count] of [songs], in DJ order after [after] when the radio is in DJ mode, held to [start] (the radio's
     * first song) while the mix is Steady vibes; otherwise as found (most alike first).
     */
    private suspend fun arrange(mode: ContinuousMode, after: Song, songs: List<Song>, count: Int = songs.size, start: Song? = null): List<Song> =
        if (mode == ContinuousMode.DJ) graph.continuousPlay.djArrange(after, songs, count, start) else songs.take(count)

    /** Whether the radio is a DJ mix in Steady vibes: the one that stays on its rails, and so picks from more songs. */
    private fun steadyDj(mode: ContinuousMode): Boolean = mode == ContinuousMode.DJ && graph.settings.current.mixShape == MixShape.STEADY

    private suspend fun find(song: Song, count: Int, seed: Song? = _seed.value): List<Song> {
        // Asks for enough to have [count] left after leaving out what's been heard (the seed's list repeats), and
        // the albums it carries on from.
        val albums = listOfNotNull(song, seed).distinctBy { it.id }
        val all = graph.sonic.similar(song.id, (count + 10 + heard.size + ALBUM_ROOM).coerceAtMost(MAX_POOL))
            .filter { it.id != song.id && it.id !in heard }
        val hits = otherAlbums(all, albums)
        // Matched by name (AudioMuse on another server), a song has this server's id only once resolved.
        return graph.generator.resolveHits(hits)
            .filter { it.id != song.id && it.id !in heard }
            .let { found -> if (hits.size < all.size) found.filter { f -> albums.none { onAlbumOf(it, f.album, f.artist, f.albumId) } } else found }
            .let { newSongs(it, listOf(song)) }
            .take(count)
    }

    /**
     * [songs] without other versions of a song heard, queued, or among [also] (issue #1516), and each song once: of
     * "Aozora" and "Aozora (Live)" only the first.
     */
    private fun newSongs(songs: List<Song>, also: List<Song> = emptyList()): List<Song> {
        val out = HashSet(heardSongs).apply { addAll(also.map { SongVersions.key(it.title, it.artist) }) }
        return songs.filter { out.add(SongVersions.key(it.title, it.artist)) }
    }

    private companion object {
        /** Songs a radio starts with, and adds each time it's running low. */
        const val START = 30
        const val TOP_UP = 20
        /** A steady DJ mix looks at this many times as many songs as it adds, to find enough on its rails. */
        const val DJ_WIDER = 4
        const val MAX_POOL = 500
        /** New songs a reshape looks at, beside the ones queued (issue #786). */
        const val RESHAPE_POOL = 30
        /** More asked for, as the albums it carries on from are left out of the answer. */
        const val ALBUM_ROOM = 20
    }
}
