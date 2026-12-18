package app.siansa.mix

import app.siansa.data.Song

/**
 * How an artist radio is put together when AudioMuse-AI is there: songs that sound like the artist (AudioMuse's
 * blend of their songs), with one of the artist's own songs every [ownEvery] songs, so it stays their radio and
 * doesn't turn into only their songs or only other people's.
 */
object ArtistRadioMix {
    /** One in this many songs is the artist's own. */
    const val OWN_EVERY = 4
    /** The artist's own songs AudioMuse blends into "their sound". */
    const val SEEDS = 12
    /** At most this many songs of any one other artist. */
    const val PER_ARTIST = 3

    /** How many songs the artist page's radio starts with: the artist's most played. */
    const val MOST_PLAYED = 15

    /**
     * How long the artist page's radio waits for the server's play counts before it plays without them: on Navidrome
     * they take a call per album, which a slow server or an artist with many albums can make long.
     */
    const val COUNTS_WAIT_MS = 4_000L

    /**
     * The play counts the artist page's radio orders by, from [fetch] (the server): none [offline] (without asking), none
     * when it fails or takes longer than [waitMs], with [onMissing] told why. Then the radio plays the artist's songs at
     * random rather than nothing, or nothing for a long while.
     */
    suspend fun playCounts(
        offline: Boolean,
        waitMs: Long = COUNTS_WAIT_MS,
        onMissing: (String) -> Unit = {},
        fetch: suspend () -> List<SongPlays>,
    ): List<SongPlays> {
        if (offline) return emptyList()
        return try {
            kotlinx.coroutines.withTimeoutOrNull(waitMs) { fetch() } ?: emptyList<SongPlays>().also { onMissing("no answer in $waitMs ms") }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            onMissing(e.message ?: e.javaClass.simpleName)
            emptyList()
        }
    }

    /**
     * The radio from an artist's page: [count] of the artist's [own] songs, the most played first by [plays] (how often
     * this user played each, from the server). Copies of one song (alike by [keyOf], in two libraries) add up. When
     * fewer than [count] were ever played, the rest of their songs follow, shuffled. What plays after is up to
     * Playback › When the queue ends.
     */
    fun mostPlayed(
        own: List<Song>,
        plays: List<SongPlays>,
        count: Int = MOST_PLAYED,
        random: kotlin.random.Random = kotlin.random.Random.Default,
        keyOf: (Song) -> String = { it.id },
    ): List<Song> {
        val byKey = HashMap<String, Long>()
        plays.distinctBy { it.song.id }.forEach { p -> keyOf(p.song).let { k -> byKey[k] = (byKey[k] ?: 0L) + p.playCount } }
        fun countOf(s: Song): Long = byKey[keyOf(s)] ?: 0L
        val songs = own.distinctBy { keyOf(it) }
        val played = songs.filter { countOf(it) > 0 }.sortedByDescending { countOf(it) }
        val rest = songs.filter { countOf(it) <= 0 }.shuffled(random)
        return (played + rest).take(count)
    }

    /** Which of [songs] AudioMuse picked: all but the artist's [own], marked in the queue as a radio's picks are. */
    fun picked(songs: List<Song>, own: List<Song>): Set<String> {
        val mine = own.mapTo(HashSet()) { it.id }
        return songs.mapNotNullTo(HashSet()) { s -> s.id.takeIf { it !in mine } }
    }

    /**
     * [size] songs from [alike] (sound-alikes, best first) and [own] (the artist's songs), leaving out [already]
     * (what's queued) and repeats; the artist's own songs come in every [ownEvery]. When there's too little of
     * one, the other fills in.
     */
    fun mix(own: List<Song>, alike: List<Song>, already: Set<String>, size: Int, ownEvery: Int = OWN_EVERY, artistOf: (Song) -> String = { it.artist }): List<Song> {
        val used = HashSet(already)
        val ownIds = own.map { it.id }.toSet()
        val perArtist = HashMap<String, Int>()
        val others = alike.filter { s ->
            if (s.id in ownIds || s.id in used) return@filter false
            val key = artistOf(s).lowercase()
            val n = perArtist[key] ?: 0
            if (n >= PER_ARTIST) return@filter false
            perArtist[key] = n + 1
            used.add(s.id)
        }.iterator()
        val mine = own.filter { used.add(it.id) }.iterator()
        val out = ArrayList<Song>()
        while (out.size < size && (others.hasNext() || mine.hasNext())) {
            val ownTurn = (out.size + 1) % ownEvery == 0
            out += when {
                ownTurn && mine.hasNext() -> mine.next()
                others.hasNext() -> others.next()
                else -> mine.next()
            }
        }
        return out
    }
}
