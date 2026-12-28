package app.siansa.playback

import android.content.SharedPreferences
import app.siansa.data.AppJson
import app.siansa.data.BookProgress
import kotlinx.serialization.Serializable
import kotlin.math.abs

/**
 * Where each book or episode was last known to be, on Audiobookshelf and on this phone, to tell which place is the
 * newest when a book is carried on with. Another device may have listened on since, and its place is only on the
 * server; or the phone listened while the server was out of reach, and its place is only here.
 *
 * It looks at whether the server's place changed since this phone last knew it, not at the times of the two: the
 * phone's clock and the server's needn't agree. Only when both have moved do the times decide ([newerThere]).
 *
 * Kept in [prefs], so a book listened to without a connection carries on from there after Siansa was closed, and its
 * place still reaches the server ([waiting]). [login] is whose places they are: another login's are left alone.
 */
class BookPlaces(private val prefs: SharedPreferences? = null, private val login: () -> Int = { 0 }) {
    /**
     * [here] is 0 once finished: a finished book starts over. [at] is when the phone got there, epoch ms. [onServer] is
     * [NOT_HEARD] until the server has said something about it.
     */
    @Serializable
    private data class Place(
        val login: Int, val onServer: Double, val here: Double, val durationSec: Double = 0.0,
        val finished: Boolean = false, val sent: Boolean = true, val at: Long = 0L,
    )

    private val places: HashMap<String, Place> by lazy {
        val kept = HashMap<String, Place>()
        prefs?.all?.forEach { (key, value) ->
            runCatching { AppJson.decodeFromString<Place>(value as String) }.onSuccess { kept[key] = it }
        }
        kept
    }

    /** What the player has loaded: it sends that one's place itself. */
    @Volatile var loaded: String? = null

    private fun of(key: String): Place? = places[key]?.takeIf { it.login == login() }

    private fun put(key: String, place: Place) {
        if (places.put(key, place) != place) prefs?.edit()?.putString(key, AppJson.encodeToString(Place.serializer(), place))?.apply()
    }

    /**
     * Where to start, now that the server has said where the listener was ([server]): the place they [chose] (a
     * chapter, a bookmark), or else the newest one. That's the server's, unless it's still what this phone last knew
     * it to be: then the phone's own, which may not have reached the server yet.
     */
    @Synchronized fun start(key: String, server: Double, chose: Double?): Double {
        val known = of(key)
        val from = chose ?: known?.takeIf { same(server, it.onServer) }?.here ?: server
        put(key, Place(login(), onServer = server, here = from, durationSec = known?.durationSec ?: 0.0, sent = same(from, server), at = System.currentTimeMillis()))
        return from
    }

    /** Where to start when the server can't be asked: the place they [chose], or the last one this phone knows of. */
    @Synchronized fun startHere(key: String, chose: Double?): Double {
        val known = of(key) ?: Place(login(), onServer = NOT_HEARD, here = 0.0)
        val from = chose ?: known.here
        if (from != known.here) put(key, known.copy(here = from, finished = false, sent = false, at = System.currentTimeMillis())) else put(key, known)
        return from
    }

    /** The phone got to [sec], or to the end ([finished]), not yet on the server. */
    @Synchronized fun reached(key: String, sec: Double, durationSec: Double = 0.0, finished: Boolean = false) {
        val p = of(key) ?: return
        val here = if (finished) 0.0 else sec
        // Said again, as when it's stopped after a pause: it was reached the first time.
        if (p.finished == finished && abs(here - p.here) < 0.5) return put(key, p.copy(durationSec = durationSec))
        put(key, p.copy(here = here, durationSec = durationSec, finished = finished, sent = false, at = System.currentTimeMillis()))
    }

    /** [reached], for a book marked finished or not from its page, which this phone may never have played. */
    @Synchronized fun marked(key: String, sec: Double, durationSec: Double, finished: Boolean) {
        if (of(key) == null) put(key, Place(login(), onServer = NOT_HEARD, here = 0.0))
        reached(key, sec, durationSec, finished)
    }

    /** Whether this phone has a place the server isn't known to have. */
    @Synchronized fun unsent(key: String): Boolean = of(key)?.sent == false

    /** The server has [sec] now, or knows it's [finished]. */
    @Synchronized fun saved(key: String, sec: Double, finished: Boolean = false) {
        val p = of(key) ?: return
        // It may have gone on while this was on its way.
        put(key, p.copy(onServer = sec, sent = p.sent || (p.finished == finished && (finished || same(sec, p.here)))))
    }

    /** The server won't ever take this one: the book is gone from it. */
    @Synchronized fun dropped(key: String) {
        of(key)?.let { put(key, it.copy(sent = true)) }
    }

    /**
     * Whether another device moved the place on [server] since this phone last knew it. A record that's gone or
     * finished isn't a place to carry on from, so it doesn't count.
     */
    @Synchronized fun movedElsewhere(key: String, server: BookProgress?): Boolean {
        val known = of(key) ?: return false
        return server != null && !server.finished && !same(server.currentSec, known.onServer)
    }

    /** Whether the server has a place further on that this phone never knew of: it wasn't left behind on purpose. */
    @Synchronized fun unheardOf(key: String, server: BookProgress): Boolean = of(key)?.onServer == NOT_HEARD && newerThere(key, server)

    /** Whether another device moved on after this phone did: its place counts, not the one waiting here. */
    @Synchronized fun newerThere(key: String, server: BookProgress): Boolean {
        val known = of(key) ?: return true
        if (known.onServer == NOT_HEARD) return !known.finished && server.currentSec > known.here
        return !same(server.currentSec, known.onServer) && server.updatedAt > known.at
    }

    /** What the server says about books that aren't loaded and have nothing waiting: kept for when it can't be asked. */
    @Synchronized fun heard(all: List<BookProgress>) {
        val edit = prefs?.edit()
        for (server in all) {
            val key = keyOf(server)
            if (key == loaded || unsent(key)) continue
            val place = placeOf(server)
            if (places.put(key, place) != place) edit?.putString(key, AppJson.encodeToString(Place.serializer(), place))
        }
        edit?.apply()
    }

    /** The server's place is the one that counts now. */
    @Synchronized fun take(server: BookProgress) = put(keyOf(server), placeOf(server))

    private fun placeOf(server: BookProgress) = Place(
        login(), server.currentSec, if (server.finished) 0.0 else server.currentSec, server.durationSec, server.finished, sent = true, at = server.updatedAt,
    )

    /** The place in [key] that the server doesn't have yet, or null. */
    @Synchronized fun waitingFor(key: String): BookProgress? = if (unsent(key)) progressOf(key) else null

    /** Places the server doesn't have yet, but for the one the player has loaded. */
    @Synchronized fun waiting(): List<BookProgress> = places.keys.filter { it != loaded }.mapNotNull(::waitingFor)

    /** Every place this phone knows of, for the pages while the server hasn't answered. */
    @Synchronized fun all(): List<BookProgress> = places.keys.mapNotNull(::progressOf)

    private fun progressOf(key: String): BookProgress? = of(key)?.let { p ->
        val sec = if (p.finished) p.durationSec else p.here
        BookProgress(
            bookId = key.substringBefore('/'),
            currentSec = sec,
            durationSec = p.durationSec,
            fraction = if (p.durationSec > 0) (sec / p.durationSec).coerceIn(0.0, 1.0) else 0.0,
            finished = p.finished,
            updatedAt = p.at,
            episodeId = key.substringAfter('/', "").ifEmpty { null },
        )
    }

    private fun same(a: Double, b: Double) = abs(a - b) <= SAME_SEC

    companion object {
        /** Two places this close are the same one. */
        const val SAME_SEC = 2.0
        private const val NOT_HEARD = -1.0

        /** A book, or a podcast's episode, as Audiobookshelf's progress addresses name it. */
        fun keyOf(bookId: String, episodeId: String?): String = if (episodeId == null) bookId else "$bookId/$episodeId"
        fun keyOf(progress: BookProgress): String = keyOf(progress.bookId, progress.episodeId)
    }
}
