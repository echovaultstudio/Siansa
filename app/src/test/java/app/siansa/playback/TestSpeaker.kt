package app.siansa.playback

import android.net.Uri
import app.siansa.playback.dlna.Upnp
import java.io.IOException

/**
 * A DLNA speaker on the test's clock [now]: it takes the phone's commands and tells what it does. It starts a song
 * after [startMs] and, like a JBL Bar 800, needs [jumpMs] to get to another place in one and doesn't take the next song
 * ahead. [lengthMs] is how long each song lasts.
 */
internal class TestSpeaker(private val now: () -> Long, private val lengthMs: Long) {
    /** What it does when it's asked to go to another place in the song it has. */
    enum class Jumps {
        /** Plays on where it was, then from there. */
        AFTER_A_WHILE,
        /** Says it stopped, then plays from there. */
        AFTER_A_STOP,
        /** Stops, and stays so. */
        STOPS,
        /** Says yes, and plays on where it was. */
        IGNORES,
        REFUSES,
        /** Refuses until it plays, as many do. */
        ONLY_PLAYING,
    }

    /** What it does with a song the server starts part-way in: one that DOESNT_COUNT plays it and says 0:00:00 all along. */
    enum class PartWay { PLAYS, DOESNT_COUNT, REFUSES, NEVER_STARTS, STAYS_LOADING, STOPS_SOON }

    var jumps = Jumps.AFTER_A_WHILE
    var partWay = PartWay.PLAYS
    /** Whether it plays Opus; one that lists it and can't says it stopped. */
    var startsOpus = true
    var startMs = 1_000L
    var jumpMs = 3_300L
    /** Doesn't answer a load this many times, as on busy Wi-Fi. */
    var lostLoads = 0
    /** Says it stopped for this long, half a second after a song started. */
    var hiccupMs = 0L
    /** Whether it tells where it is; some always say 0:00:00. */
    var tellsPlace = true
    /** Goes on telling that it plays the song before, this long after it was told to stop it. */
    var oldNewsMs = 0L

    /** What the phone asked, in order: "load 0", "load 79" (started there by the server), "play", "jump 79", "pause". */
    val asked = ArrayList<String>()
    /** The address of each song it was given. */
    val urls = ArrayList<String>()

    var state = "NO_MEDIA_PRESENT"
        private set
    private var time = 0L
    private var from = 0L
    private var since = 0L
    private val due = ArrayList<Pair<Long, () -> Unit>>()
    private var before: Triple<Long, String, Long>? = null

    /** Where it is in what it plays. */
    val place: Long get() = if (state == "PLAYING") from + (time - since) else from
    private val url: String get() = urls.lastOrNull().orEmpty()
    private val left: Long get() = lengthMs - Streaming.offsetMs(Uri.parse(url))

    /** Where in the song it plays, counting what the server left out. */
    val songPlace: Long get() { catchUp(); return Streaming.offsetMs(Uri.parse(url)) + place }

    private fun become(to: String, at: Long = place) {
        from = at
        since = time
        state = to
    }

    private fun later(ms: Long, what: () -> Unit) { due += (time + ms) to what }

    private fun catchUp() {
        while (true) {
            val next = due.filter { it.first <= now() }.minByOrNull { it.first } ?: break
            due -= next
            time = next.first
            next.second()
        }
        time = now()
        if (state == "PLAYING" && place >= left) become("STOPPED", 0)
    }

    private fun playFrom(at: Long) {
        become("PLAYING", at)
        if (hiccupMs > 0) {
            val pause = hiccupMs
            hiccupMs = 0
            later(500) { become("STOPPED"); later(pause) { become("PLAYING") } }
        }
    }

    /** Its answer to a command of the phone's, or why it refuses. */
    fun answer(action: String, arg: Map<String, String>): String {
        catchUp()
        when (action) {
            "SetAVTransportURI" -> {
                val given = arg.getValue("CurrentURI")
                val at = Streaming.offsetMs(Uri.parse(given))
                if (lostLoads > 0) { lostLoads--; throw IOException("timeout") }
                asked += "load ${at / 1000}"
                if (at > 0 && partWay == PartWay.REFUSES) throw IOException("SetAVTransportURI refused: 716 Resource not found")
                due.clear()
                urls += given
                become("STOPPED", 0)
            }
            "Play" -> {
                asked += "play"
                val at = place
                val served = Streaming.offsetMs(Uri.parse(url)) > 0
                when {
                    !startsOpus && Streaming.formatOf(Uri.parse(url)) == "opus" -> become("STOPPED")
                    served && partWay == PartWay.NEVER_STARTS -> become("STOPPED")
                    served && partWay == PartWay.STAYS_LOADING -> become("TRANSITIONING", 0)
                    state != "PLAYING" -> {
                        become("TRANSITIONING")
                        later(startMs) { playFrom(at) }
                        if (served && partWay == PartWay.STOPS_SOON) later(startMs + 1_500) { become("STOPPED", 0) }
                    }
                }
            }
            "Pause" -> { asked += "pause"; due.clear(); become("PAUSED_PLAYBACK") }
            "Stop" -> {
                if (oldNewsMs > 0 && state == "PLAYING") before = Triple(time + oldNewsMs, url, place)
                due.clear()
                become("STOPPED", 0)
            }
            "Seek" -> seek(Upnp.parseTime(arg["Target"])!!)
            "SetNextAVTransportURI" -> throw IOException("SetNextAVTransportURI refused: 401 Invalid Action")
            "GetTransportInfo" -> {
                val old = before?.takeIf { time < it.first }
                return "<r><CurrentTransportState>${if (old != null) "PLAYING" else state}</CurrentTransportState></r>"
            }
            "GetPositionInfo" -> {
                val old = before?.takeIf { time < it.first }
                val counts = tellsPlace && !(partWay == PartWay.DOESNT_COUNT && Streaming.offsetMs(Uri.parse(url)) > 0)
                val at = if (counts) old?.third ?: place else 0
                return "<r><TrackDuration>${Upnp.time(left)}</TrackDuration><TrackURI>${Upnp.escape(old?.second ?: url)}</TrackURI><RelTime>${Upnp.time(at)}</RelTime></r>"
            }
        }
        return "<r/>"
    }

    private fun seek(to: Long) {
        asked += "jump ${to / 1000}"
        val playing = state == "PLAYING"
        when (jumps) {
            Jumps.REFUSES -> throw IOException("Seek refused: 710 Seek mode not supported")
            Jumps.ONLY_PLAYING -> if (!playing) throw IOException("Seek refused: 701 Transition not available") else afterAWhile(to)
            Jumps.IGNORES -> {}
            Jumps.STOPS -> { due.clear(); become("STOPPED", 0) }
            Jumps.AFTER_A_STOP -> { due.clear(); become("STOPPED"); later(jumpMs) { become("PLAYING", to) } }
            Jumps.AFTER_A_WHILE -> if (playing) afterAWhile(to) else from = to
        }
    }

    private fun afterAWhile(to: Long) {
        due.clear()
        later(jumpMs) { become("PLAYING", to) }
    }
}
