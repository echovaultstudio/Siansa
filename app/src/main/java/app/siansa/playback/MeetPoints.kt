package app.siansa.playback

import app.siansa.log.AppLog
import app.siansa.net.BeatsApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * Where each song's end and the next song's start sound most alike, by Siansa Beats' fingerprints (0.78,
 * `POST /api/v1/meet`), kept for each pair so a DJ blend is laid there ([BeatMatch.fingerprinted]; the owner, 5 Dec).
 *
 * The DJ mixes already ask for the pairs they choose from ([remember]); a pair that wasn't asked (the queue changed, a
 * playlist's DJ mix of more songs than are asked at once) is asked of Siansa Beats well ahead of its blend ([ahead]),
 * like the AI's pick. Without an answer in time, or without Siansa Beats' fingerprints, the blend is laid as before.
 */
class MeetPoints(
    private val scope: CoroutineScope,
    /** Whether to ask at all: Siansa Beats connected, for DJ blends, with its fingerprints. */
    private val on: () -> Boolean,
    /** Asks Siansa Beats ([BeatsApi.meet]). */
    private val ask: suspend (List<String>, List<String>) -> List<BeatsApi.Meet>,
) {
    private val found = ConcurrentHashMap<String, BeatMatch.MeetPoint>()
    private val asked: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Keeps what the DJ mixes were told, for their blends. */
    fun remember(meets: List<BeatsApi.Meet>) {
        if (found.size + meets.size > MOST_KEPT) found.clear()
        meets.forEach { found[key(it.from, it.to)] = BeatMatch.MeetPoint(it.outMs, it.inMs, it.score) }
    }

    /** Where the blend from [from] into [to] is best laid, when known; null while it's off. */
    fun of(from: String, to: String): BeatMatch.MeetPoint? = if (on()) found[key(from, to)] else null

    /** Asks for the pair ahead of its blend, once, when it isn't known yet. */
    fun ahead(from: String, to: String) {
        if (!on() || from == to) return
        val key = key(from, to)
        if (found.containsKey(key)) return
        if (asked.size > MOST_KEPT) asked.clear()
        if (!asked.add(key)) return
        scope.launch {
            try {
                val got = withTimeoutOrNull(WAIT_MS) { ask(listOf(from), listOf(to)) }
                got?.firstOrNull { it.from == from && it.to == to }?.let { remember(listOf(it)) }
                    ?: AppLog.d("Crossfade", "No fingerprints of where $from meets $to: laid as before")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.d("Crossfade", "Couldn't ask where $from meets $to: ${e.message}")
            }
        }
    }

    private fun key(from: String, to: String) = "$from>$to"

    companion object {
        const val MOST_KEPT = 5_000
        const val WAIT_MS = 15_000L
    }
}
