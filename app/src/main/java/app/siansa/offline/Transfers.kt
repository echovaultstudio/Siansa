package app.siansa.offline

import android.os.SystemClock

/**
 * How fast downloads come: each one's speed by its key ([song], [book]) and all of them together, over the last
 * [WINDOW_MS]. It's worked out when it's asked for, so a download that stalls falls to nothing by itself.
 */
class Transfers(private val now: () -> Long = SystemClock::elapsedRealtime) {
    private class Meter(val since: Long) {
        /** When data came and how much, oldest first; what came within [STEP_MS] is one entry. */
        val came = ArrayDeque<Pair<Long, Long>>()

        fun got(at: Long, bytes: Long) {
            val last = came.lastOrNull()
            if (last != null && at - last.first < STEP_MS) came[came.size - 1] = last.first to last.second + bytes
            else came.addLast(at to bytes)
            while (came.first().first < at - WINDOW_MS) came.removeFirst()
        }

        fun speed(at: Long): Long? {
            val passed = at - since
            if (passed < SETTLE_MS) return null
            return came.filter { it.first >= at - WINDOW_MS }.sumOf { it.second } * 1000 / passed.coerceAtMost(WINDOW_MS)
        }
    }

    private val meters = HashMap<String, Meter>()
    /** All of them together, since the first began with none on its way. */
    private var all: Meter? = null

    @Synchronized fun begin(key: String) {
        if (meters.isEmpty()) all = Meter(now())
        meters[key] = Meter(now())
    }

    @Synchronized fun got(key: String, bytes: Int) {
        val at = now()
        meters[key]?.got(at, bytes.toLong()) ?: return
        all?.got(at, bytes.toLong())
    }

    @Synchronized fun ended(key: String) {
        meters.remove(key)
        if (meters.isEmpty()) all = null
    }

    /** Bytes a second of the download [key]; null when it isn't on its way, or only just began. */
    @Synchronized fun speed(key: String): Long? = meters[key]?.speed(now())

    /** Bytes a second of everything on its way; null when nothing is, or it only just began. */
    @Synchronized fun speed(): Long? = all?.speed(now())

    companion object {
        const val WINDOW_MS = 4_000L
        const val STEP_MS = 250L
        /** Before this has passed a speed would say little. */
        const val SETTLE_MS = 500L

        fun song(id: String) = "song:$id"
        fun book(id: String) = "book:$id"

        /** "58 MB in 5.3 s, 11.0 MB/s", for the log. */
        fun described(bytes: Long, ms: Long): String {
            val mb = bytes / 1_048_576.0
            val s = ms.coerceAtLeast(1) / 1000.0
            return String.format(java.util.Locale.ROOT, "%.1f MB in %.1f s, %.1f MB/s", mb, s, mb / s)
        }
    }
}
