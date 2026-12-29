package app.siansa.playback

import android.content.SharedPreferences
import app.siansa.data.AppJson
import app.siansa.data.AppSettings
import app.siansa.data.BookProgress
import app.siansa.data.UserFiles
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.Serializable
import kotlin.math.abs

/**
 * Which Audiobookshelf login [BookPlaces] keeps places for: the server and who signs in there. Not the token of someone
 * with a name, so a new one keeps their places; without a name the token is all there is to tell logins apart by.
 */
internal fun booksLogin(s: AppSettings): Int =
    listOf(UserFiles.serverKey(s.audiobookshelfUrl) ?: s.audiobookshelfUrl.trim(), s.audiobookshelfUser.trim().lowercase().ifEmpty { s.audiobookshelfToken }).hashCode()

/**
 * Where each book or episode was last known to be, on Audiobookshelf and on this phone, to tell which place is the
 * newest when a book is carried on with. Another device may have listened on since, and its place is only on the
 * server; or the phone listened while the server was out of reach, and its place is only here.
 *
 * It looks at whether the server's place changed since this phone last knew it, not at the times of the two: the
 * phone's clock and the server's needn't agree. Only when both have moved is it the later one ([newerThere]).
 *
 * Kept in [prefs], so a book listened to without a connection carries on from there after Siansa was closed, and its
 * place still reaches the server ([waiting]). [login] is whose places they are: each login has its own.
 */
class BookPlaces(private val prefs: SharedPreferences? = null, private val login: () -> Int = { 0 }) {
    /**
     * [here] is 0 once finished: a finished book starts over. [at] is when the phone got there, epoch ms. Not [asked]:
     * it was started from the phone's own place, without knowing whether the server had another. [before] is when the
     * phone had got to that place, when it was one the server didn't have.
     */
    @Serializable
    private data class Place(
        val onServer: Double, val here: Double, val durationSec: Double = 0.0,
        val finished: Boolean = false, val sent: Boolean = true, val at: Long = 0L, val asked: Boolean = true,
        val before: Long? = null,
    )

    private val places: HashMap<String, Place> by lazy {
        val kept = HashMap<String, Place>()
        prefs?.all?.forEach { (key, value) ->
            runCatching { AppJson.decodeFromString<Place>(value as String) }.onSuccess { kept[key] = it }
        }
        kept
    }

    /** Held while a place is sent: one at a time, so an older one never arrives after a newer one. */
    val sending = Mutex()

    /** When each was last saved on the server, epoch ms, while the app runs. */
    private val savedAt = HashMap<String, Long>()

    /** The place last sent for each, until the server answers: it may have it although its answer never came. */
    private val tried = HashMap<String, Double>()

    /** What the player has loaded: it sends that one's place itself. */
    @Volatile var loaded: String? = null

    /** What [key] is kept under for this login. */
    private fun ours(key: String) = "${login()}:$key"

    /** Whose places they are now: said with an answer ([heard]) that was asked for before the login may have changed. */
    fun whose(): Int = login()

    /** The books this login has a place in. */
    private fun keys(): List<String> = ours("").let { mine -> places.keys.filter { it.startsWith(mine) }.map { it.removePrefix(mine) } }

    private fun of(key: String): Place? = places[ours(key)]

    private fun put(key: String, place: Place) {
        val own = ours(key)
        if (places.put(own, place) != place) prefs?.edit()?.putString(own, AppJson.encodeToString(Place.serializer(), place))?.apply()
    }

    /**
     * Where to start, now that the server has said where the listener was ([server]): the place they [chose] (a
     * chapter, a bookmark), or else the newest one. That's the server's, unless it's still what this phone last knew
     * it to be: then the phone's own, which may not have reached the server yet.
     */
    @Synchronized fun start(key: String, server: Double, chose: Double?): Double {
        val known = of(key)
        if (chose == null && known?.sent == false && !leftAsIs(key, known, server)) {
            // Both moved, and the two couldn't be compared before this: it goes on from here until they are.
            put(key, known.copy(asked = false, before = if (known.asked) known.at else known.before))
            return known.here
        }
        val from = chose ?: known?.takeIf { leftAsIs(key, it, server) }?.here ?: server
        tried -= ours(key)
        put(key, Place(onServer = server, here = from, durationSec = known?.durationSec ?: 0.0, sent = same(from, server), at = System.currentTimeMillis()))
        return from
    }

    /** Where to start when the server can't be asked: the place they [chose], or the last one this phone knows of. */
    @Synchronized fun startHere(key: String, chose: Double?): Double {
        val known = of(key) ?: Place(onServer = 0.0, here = 0.0)
        val from = chose ?: known.here
        if (from != known.here) put(key, known.copy(here = from, finished = false, sent = false, at = System.currentTimeMillis(), asked = true))
        else put(key, known.copy(asked = chose != null || (!known.sent && known.asked)))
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

    /** The listener moved to [sec] themselves: it stays, whatever the server has had until now. */
    @Synchronized fun chosen(key: String, sec: Double, durationSec: Double) {
        reached(key, sec, durationSec)
        of(key)?.let { put(key, it.copy(asked = true)) }
    }

    /** Whether it was started without knowing the server's place, which hasn't been looked at since. */
    @Synchronized fun unasked(key: String): Boolean = of(key)?.asked == false

    /** [reached], for a book marked finished or not from its page, which this phone may never have played. */
    @Synchronized fun marked(key: String, sec: Double, durationSec: Double, finished: Boolean) {
        if (of(key) == null) put(key, Place(onServer = 0.0, here = 0.0))
        reached(key, sec, durationSec, finished)
    }

    /** Whether this phone has a place the server isn't known to have. */
    @Synchronized fun unsent(key: String): Boolean = of(key)?.sent == false

    /** [sec] is about to be sent. */
    @Synchronized fun trying(key: String, sec: Double) { tried[ours(key)] = sec }

    /** Whether the server is still where this phone last knew it to be, or put it. */
    private fun leftAsIs(key: String, known: Place, server: Double) =
        same(server, known.onServer) || tried[ours(key)]?.let { same(server, it) } == true

    /** The server has [sec] now, or knows it's [finished]. */
    @Synchronized fun saved(key: String, sec: Double, finished: Boolean = false) {
        val p = of(key) ?: return
        // It may have gone on while this was on its way.
        savedAt[ours(key)] = System.currentTimeMillis()
        tried -= ours(key)
        put(key, p.copy(onServer = sec, asked = true, before = null, sent = p.sent || (p.finished == finished && (finished || same(sec, p.here)))))
    }

    /** The server won't ever take this one: the book is gone from it. */
    @Synchronized fun dropped(key: String) {
        of(key)?.let { put(key, it.copy(sent = true, before = null)) }
    }

    /**
     * Whether another device moved the place on [server] since this phone last knew it. A record that's gone or
     * finished isn't a place to carry on from, so it doesn't count.
     */
    @Synchronized fun movedElsewhere(key: String, server: BookProgress?): Boolean {
        val known = of(key) ?: return false
        return server != null && !server.finished && !leftAsIs(key, known, server.currentSec)
    }

    /**
     * Whether another device's place counts, not the one waiting here: it moved on after this phone did, or it was
     * further on all along when the book was started here without asking (unless this phone's was the later one even
     * then). This phone got there at [since], when given,
     * rather than where it is by now.
     */
    @Synchronized fun newerThere(key: String, server: BookProgress, since: Long? = null): Boolean {
        val known = of(key) ?: return true
        if (leftAsIs(key, known, server.currentSec)) return false
        val furtherOn = !known.finished && !server.finished && server.currentSec > known.here
        val notOlder = known.before == null || server.updatedAt > known.before
        return server.updatedAt > (since ?: known.at) || (!known.asked && furtherOn && notOlder)
    }

    /**
     * What the server says about books that aren't loaded and have nothing waiting: kept for when it can't be asked.
     * It was [asked] then (epoch ms): a place saved since is newer than its answer. With another login set up since it
     * was asked for by [whose], it says nothing about this one. Whether it was this login's.
     */
    @Synchronized fun heard(all: List<BookProgress>, asked: Long = System.currentTimeMillis(), whose: Int = login()): Boolean {
        if (whose != login()) return false
        val edit = prefs?.edit()
        for (server in all) {
            val key = keyOf(server)
            val own = ours(key)
            if (key == loaded || unsent(key) || (savedAt[own] ?: 0L) >= asked) continue
            val place = placeOf(server)
            tried -= own
            if (places.put(own, place) != place) edit?.putString(own, AppJson.encodeToString(Place.serializer(), place))
        }
        edit?.apply()
        return true
    }

    /** The server's place is the one that counts now. */
    @Synchronized fun take(key: String, server: BookProgress) {
        tried -= ours(key)
        put(key, placeOf(server))
    }

    private fun placeOf(server: BookProgress) = Place(
        server.currentSec, if (server.finished) 0.0 else server.currentSec, server.durationSec, server.finished, sent = true, at = server.updatedAt,
    )

    /** The place in [key] that the server doesn't have yet, or null. */
    @Synchronized fun waitingFor(key: String): BookProgress? = if (unsent(key)) progressOf(key) else null

    /** Places the server doesn't have yet, but for the one the player has loaded. */
    @Synchronized fun waiting(): List<BookProgress> = keys().filter { it != loaded }.mapNotNull(::waitingFor)

    /** Every place this phone knows of, for the pages while the server hasn't answered. */
    @Synchronized fun all(): List<BookProgress> = keys().mapNotNull(::progressOf)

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

        /** A book, or a podcast's episode, as Audiobookshelf's progress addresses name it. */
        fun keyOf(bookId: String, episodeId: String?): String = if (episodeId == null) bookId else "$bookId/$episodeId"
        /** The episode a key of [keyOf] names, or null for a book. */
        fun episodeOf(key: String): String? = key.substringAfter('/', "").ifEmpty { null }
        fun keyOf(progress: BookProgress): String = keyOf(progress.bookId, progress.episodeId)
    }
}
