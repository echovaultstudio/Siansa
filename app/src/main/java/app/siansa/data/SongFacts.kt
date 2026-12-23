package app.siansa.data

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * What the server says of a song besides its tags: when it was liked, added and last played (ms), how often it was
 * played, and its stars. 0 is what it doesn't say, or never.
 */
data class SongFacts(val likedAt: Long = 0, val addedAt: Long = 0, val playedAt: Long = 0, val plays: Long = 0, val stars: Int = 0)

/**
 * The facts of the songs read since the app started (issue #257), so a list can be sorted by them and show them without
 * asking again. The library keeps them with its songs, so they're there from the first read ([kept]); what a server
 * says after that ([heard]) is kept with the library a moment later ([news]).
 */
object SongFactsCache {
    private val facts = ConcurrentHashMap<String, SongFacts>()
    private val news = ConcurrentHashMap.newKeySet<String>()
    private val told = AtomicBoolean()

    /** Told once there's news to keep, on whatever thread read it; again after it was taken ([takeNews]). */
    @Volatile var onNews: () -> Unit = {}

    operator fun get(id: String): SongFacts? = facts[id]

    /** The server says [now] of a song. */
    fun heard(id: String, now: SongFacts) {
        if (id.isEmpty() || facts.put(id, now) == now) return
        news += id
        if (told.compareAndSet(false, true)) onNews()
    }

    /**
     * Another shown user's login says [now] of a song: when they liked and played it. For a song that is the user in
     * use's as well, theirs stays.
     */
    fun heardFromAnother(id: String, now: SongFacts) {
        if (id.isNotEmpty()) facts.putIfAbsent(id, now)
    }

    /** The library has [saved] of a song; anything newer a server said stays. */
    fun kept(id: String, saved: SongFacts) {
        if (id !in news) facts[id] = saved
    }

    /** What servers said that the library doesn't have yet, by song; from now on it counts as kept. */
    fun takeNews(): Map<String, SongFacts> {
        told.set(false)
        val taken = HashMap<String, SongFacts>()
        for (id in news.toList()) if (news.remove(id)) facts[id]?.let { taken[id] = it }
        return taken
    }

    /** [ids] went into the library with what's known of them. */
    fun stored(ids: Collection<String>) {
        ids.forEach { news.remove(it) }
    }
}
