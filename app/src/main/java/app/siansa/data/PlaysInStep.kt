package app.siansa.data

import app.siansa.log.AppLog
import app.siansa.net.BeatsHistory
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps this phone's play history in step with Siansa Beats (1.4.6). Siansa Beats is the main record: this phone's
 * listens go there as they happen ([app.siansa.net.BeatsListens]), and what it has besides, from a TV, another phone or a
 * file with years of listens, comes from there, so it's also on the phone without a connection. Without Siansa Beats the
 * phone's own history works alone.
 */
class PlaysInStep(
    private val beats: BeatsHistory,
    private val history: PlayHistory,
    /** The genres of these songs, as the library has them: Siansa Beats doesn't say. */
    private val genres: suspend (ids: List<String>) -> Map<String, String>,
) {
    private val one = Mutex()

    /** Reads what Siansa Beats has since the last time, or all of it the first time; how many plays that was. */
    suspend fun sync(): Int = one.withLock {
        if (!beats.tellsEach) return@withLock 0
        val whose = beats.whose
        // Another service's or listener's plays don't stay beside yours.
        var place = history.beatsPlace()?.takeIf { it.whose == whose }
        var read = 0
        while (true) {
            val page = beats.since(place?.after ?: 0, PAGE)
            if (place != null && page.takenAway != place.takenAway) {
                AppLog.i("History", "Listens were removed or joined in Siansa Beats: its plays are read again")
                place = null
                continue
            }
            val known = genres(page.plays.map { it.id }.filter { it.isNotEmpty() }.distinct())
            history.addFromBeats(page.plays.map { it.copy(genre = known[it.id]) }, BeatsPlace(whose, page.next, page.takenAway), afresh = place == null)
            place = BeatsPlace(whose, page.next, page.takenAway)
            read += page.plays.size
            if (!page.more) break
        }
        if (read > 0) AppLog.i("History", "$read listens read from Siansa Beats; ${history.count()} plays on this phone")
        read
    }

    private companion object {
        const val PAGE = 5000
    }
}
