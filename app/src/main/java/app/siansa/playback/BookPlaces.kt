package app.siansa.playback

import app.siansa.data.BookProgress
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Where each book or episode was last known to be, on Audiobookshelf and on this phone, to tell which place is the
 * newest when a book is carried on with. Another device may have listened on since, and its place is only on the
 * server; or the phone listened while the server was out of reach, and its place is only here.
 *
 * It looks at whether the server's place changed since this phone last knew it, not at the times of the two: the
 * phone's clock and the server's needn't agree.
 */
class BookPlaces {
    private class Place(val onServer: Double, val here: Double)

    private val places = ConcurrentHashMap<String, Place>()

    /**
     * Where to start, now that the server has said where the listener was ([server]): the place they [chose] (a
     * chapter, a bookmark), or else the newest one. That's the server's, unless it's still what this phone last knew
     * it to be: then the phone's own, which may not have reached the server yet.
     */
    fun start(key: String, server: Double, chose: Double?): Double {
        val known = places[key]
        val from = chose ?: known?.takeIf { same(server, it.onServer) }?.here ?: server
        places[key] = Place(onServer = server, here = from)
        return from
    }

    /** The phone got to [sec], not yet on the server. */
    fun reached(key: String, sec: Double) {
        places.computeIfPresent(key) { _, p -> Place(p.onServer, sec) }
    }

    /** Whether this phone has a place the server isn't known to have. */
    fun unsent(key: String): Boolean = places[key]?.let { it.here != it.onServer } == true

    /** The server has [sec] now. */
    fun saved(key: String, sec: Double) {
        places.computeIfPresent(key) { _, p -> Place(sec, p.here) }
    }

    /**
     * Whether another device moved the place on [server] since this phone last knew it. A record that's gone or
     * finished isn't a place to carry on from, so it doesn't count.
     */
    fun movedElsewhere(key: String, server: BookProgress?): Boolean {
        val known = places[key] ?: return false
        return server != null && !server.finished && !same(server.currentSec, known.onServer)
    }

    private fun same(a: Double, b: Double) = abs(a - b) <= SAME_SEC

    companion object {
        /** Two places this close are the same one. */
        const val SAME_SEC = 2.0
    }
}
