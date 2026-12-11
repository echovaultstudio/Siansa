package app.siansa.log

import android.os.Looper
import android.os.SystemClock
import java.util.concurrent.atomic.AtomicInteger

/**
 * The speed log (issue #1676; the owner, 10 Dec: "Switching screens and navigation felt laggy" on the TV): what each
 * screen switch and each press of the remote costs, written to the log while it's on, so a report says where the time
 * goes instead of that it's slow.
 *
 * - A screen switch: from the remote's press (or the switch itself, with no press just before) to the first frame
 *   after it and to when the main thread has settled (500 ms with nothing over [BUSY_MS] on it). Its frames, the slow
 *   ones (over [SLOW_FRAME_MS]) and the worst, how long the main thread was busy, the longest piece of work on it and
 *   what it was, the pictures asked for, the app's memory and how often it was cleared.
 * - Moving around: each press of the remote, from the key to the end of the next frame drawn after it. A line for each
 *   screen's presses, and one of its own for a press over [SLOW_PRESS_MS], with what held it up.
 *
 * Everything here runs on the main thread (the Looper's printer, the remote's keys, the screen changes), so its state
 * needs no locks; only the picture count comes from other threads.
 */
object SpeedLog {
    const val BUSY_MS = 4L
    const val SETTLED_AFTER_MS = 500L
    const val GIVE_UP_MS = 10_000L
    const val SLOW_FRAME_MS = 34L
    const val SLOW_PRESS_MS = 200L
    /** A frame this long after a press isn't the press's own: it changed nothing, and this is something else's. */
    const val PRESS_GIVE_UP_MS = 3_000L
    /** A press before a screen switch started it when it's this recent. */
    const val PRESS_STARTS_SWITCH_MS = 1_000L
    /** A screen's presses are summed up after this long, or when the screen changes. */
    const val PRESSES_EVERY_MS = 15_000L

    private val pictures = AtomicInteger()
    private var started = false

    private var switch: SwitchTiming? = null
    private var presses = Presses("")
    private var pendingKey: PendingKey? = null
    private var lastKeyAt = 0L
    private var lastKeyName = ""
    private var messageStart = 0L
    private var messageName = ""

    /** A picture was asked for (RequestTally): counted for the screen switch it falls in. */
    fun picture() {
        pictures.incrementAndGet()
    }

    private var printing = false

    /** The main thread's messages as they start and finish: what each took and what it was. */
    private val printer = android.util.Printer { line ->
        val now = SystemClock.uptimeMillis()
        if (line.startsWith(">")) {
            messageStart = now
            messageName = line
        } else if (line.startsWith("<") && messageStart != 0L) {
            finished(now, now - messageStart, messageName)
            messageStart = 0L
        }
    }

    /** Starts it on the main thread: once, for the TV app. */
    fun start(device: String) {
        if (started) return
        started = true
        AppLog.i("Speed", "Speed log on: $device")
        followLog()
    }

    /**
     * The main thread's messages are read only while the log is on (Gitar's review of #1677): Android writes a line of
     * text for each one while something reads them, a cost on the very thread being measured. Checked as it starts and
     * at each press and screen, so it follows the log being switched on or off.
     */
    private fun followLog() {
        val on = AppLog.enabled
        if (on == printing) return
        printing = on
        Looper.getMainLooper().setMessageLogging(if (on) printer else null)
        if (!on) {
            switch = null
            pendingKey = null
            messageStart = 0L
        }
    }

    /** A press of the remote ([keyCode], at [eventTime] on the uptime clock). */
    fun key(keyCode: Int, eventTime: Long) {
        if (!started) return
        followLog()
        if (!AppLog.enabled) return
        lastKeyAt = eventTime
        lastKeyName = keyName(keyCode)
        pendingKey = PendingKey(lastKeyName, eventTime)
    }

    /** The screen changed to [route]. */
    fun screen(route: String) {
        if (!started) return
        followLog()
        if (!AppLog.enabled) return
        val now = SystemClock.uptimeMillis()
        // Settled already when nothing has run since (Gitar's review of #1677): a quiet main thread finishes no message
        // to say so.
        switch?.let { finish(it, now, replaced = !it.settled(now)) }
        presses.line()?.let { AppLog.i("Speed", it) }
        presses = Presses(route)
        val fromKey = lastKeyAt != 0L && now - lastKeyAt in 0..PRESS_STARTS_SWITCH_MS
        switch = SwitchTiming(
            route = route,
            startedAt = if (fromKey) lastKeyAt else now,
            by = if (fromKey) lastKeyName else null,
            picturesAtStart = pictures.get(),
            gcsAtStart = gcCount(),
        )
    }

    private fun finished(end: Long, ms: Long, line: String) {
        val frame = isFrame(line)
        val name = if (ms >= BUSY_MS) messageName(line) else ""
        switch?.let { s ->
            s.message(end, ms, frame, name)
            if (s.settled(end) || end - s.startedAt > GIVE_UP_MS) finish(s, end, replaced = false)
        }
        pendingKey?.let { k ->
            k.message(ms, name)
            if (frame) {
                // A press that changed nothing has no frame of its own: a later frame (an animation, the progress)
                // isn't its, once it's older than a press could take (Gitar's review of #1677).
                val took = end - k.at
                if (k.counts(end)) {
                    presses.add(k.key, took, end)
                    if (took > SLOW_PRESS_MS) AppLog.i("Speed", k.slowLine(took, presses.route))
                }
                pendingKey = null
            }
        }
        presses.lineIfDue(end)?.let { AppLog.i("Speed", it) }
    }

    private fun finish(s: SwitchTiming, now: Long, replaced: Boolean) {
        val rt = Runtime.getRuntime()
        val used = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)
        val max = rt.maxMemory() / (1024 * 1024)
        AppLog.i("Speed", s.line(now, pictures.get() - s.picturesAtStart, (gcCount() - s.gcsAtStart).coerceAtLeast(0), used, max, replaced))
        switch = null
    }

    private fun gcCount(): Int = android.os.Debug.getRuntimeStat("art.gc.gc-count")?.toIntOrNull() ?: 0

    /** Whether a main-thread message was a frame being drawn (Compose's recomposition, layout and drawing are in it). */
    internal fun isFrame(line: String): Boolean = "Choreographer\$FrameDisplayEventReceiver" in line || "Choreographer\$FrameHandler" in line

    /**
     * What a main-thread message was, short: "a frame" or the code it ran (its callback's class, without the package
     * and the lambda's number), from the Looper's ">>>>> Dispatching to Handler (…) {…} callback: what" line.
     */
    internal fun messageName(line: String): String {
        if (isFrame(line)) return "a frame (layout and drawing)"
        val callback = line.substringAfter("} ", "").substringBefore(":").trim()
            .ifEmpty { line.substringAfter("(", "").substringBefore(")") }
        val cls = callback.substringBefore('@').substringAfterLast('.')
        // "[$]" for a dollar sign: in a raw string "$" before a name is a template.
        return cls.replace(Regex("""[$]\d+$"""), "").replace(Regex("""[$][$]ExternalSyntheticLambda\d+"""), " (lambda)").ifEmpty { "something" }
    }

    internal fun keyName(code: Int): String = when (code) {
        19 -> "Up"
        20 -> "Down"
        21 -> "Left"
        22 -> "Right"
        23, 66, 160 -> "OK"
        4 -> "Back"
        else -> android.view.KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_").lowercase()
    }

    /** A press waiting for its frame: the longest piece of work in between, to say what held it up. */
    internal class PendingKey(val key: String, val at: Long) {
        /** Whether a frame ending at [end] is this press's: within [PRESS_GIVE_UP_MS] of it. */
        fun counts(end: Long): Boolean = end - at <= SpeedLog.PRESS_GIVE_UP_MS

        var longest = 0L
        var longestName = ""
        fun message(ms: Long, name: String) {
            if (ms > longest && name.isNotEmpty()) {
                longest = ms
                longestName = name
            }
        }
        fun slowLine(took: Long, route: String) =
            "Slow press: $key on '$route' took $took ms to show" + if (longest > 0) " (longest: $longestName, $longest ms)" else ""
    }
}

/** One screen switch, measured as the main thread's messages finish. Times on the uptime clock, in ms. */
internal class SwitchTiming(
    val route: String,
    val startedAt: Long,
    val by: String?,
    val picturesAtStart: Int = 0,
    val gcsAtStart: Int = 0,
) {
    var firstFrameAt = 0L
    var lastBusyEnd = startedAt
    var frames = 0
    var slowFrames = 0
    var worstFrame = 0L
    var busy = 0L
    var longest = 0L
    var longestName = ""

    fun message(end: Long, ms: Long, frame: Boolean, name: String) {
        busy += ms
        if (ms >= SpeedLog.BUSY_MS) lastBusyEnd = end
        if (ms > longest && name.isNotEmpty()) {
            longest = ms
            longestName = name
        }
        if (frame) {
            frames++
            if (firstFrameAt == 0L) firstFrameAt = end
            if (ms > SpeedLog.SLOW_FRAME_MS) slowFrames++
            if (ms > worstFrame) worstFrame = ms
        }
    }

    /** Settled: a first frame drawn, then [SpeedLog.SETTLED_AFTER_MS] with nothing over [SpeedLog.BUSY_MS]. */
    fun settled(now: Long): Boolean = firstFrameAt != 0L && now - lastBusyEnd >= SpeedLog.SETTLED_AFTER_MS

    fun line(now: Long, pictures: Int, gcs: Int, usedMb: Long, maxMb: Long, replaced: Boolean): String {
        val first = if (firstFrameAt != 0L) "${firstFrameAt - startedAt} ms" else "none"
        val settledMs = (if (replaced) now else lastBusyEnd) - startedAt
        return "Screen '$route'" + (if (by != null) " from $by" else "") +
            ": first frame $first, " + (if (replaced) "left before settling, after $settledMs ms" else "settled $settledMs ms") +
            " · $frames frames, $slowFrames slow" + (if (worstFrame > 0) " (worst $worstFrame ms)" else "") +
            " · main thread busy $busy ms" + (if (longest > 0) ", longest $longestName $longest ms" else "") +
            " · $pictures picture${if (pictures == 1) "" else "s"}" +
            " · memory $usedMb/$maxMb MB, cleared $gcs time${if (gcs == 1) "" else "s"}"
    }
}

/** The presses of the remote on one screen: how long each took to show. */
internal class Presses(val route: String) {
    private val times = mutableListOf<Long>()
    private var slowestKey = ""
    private var firstAt = 0L

    fun add(key: String, ms: Long, now: Long = 0L) {
        if (times.isEmpty()) firstAt = now
        if (times.isEmpty() || ms > times.max()) slowestKey = key
        times += ms
    }

    /** The line for this screen's presses, once [SpeedLog.PRESSES_EVERY_MS] has passed since the first; starts over. */
    fun lineIfDue(now: Long): String? = if (times.isNotEmpty() && firstAt != 0L && now - firstAt >= SpeedLog.PRESSES_EVERY_MS) line() else null

    /** The line for this screen's presses so far, and starts over; null with none. */
    fun line(): String? {
        if (times.isEmpty()) return null
        val sorted = times.sorted()
        val median = sorted[sorted.size / 2]
        val over = times.count { it > 100 }
        val line = "Presses on '$route': ${times.size}, to show median $median ms, slowest ${sorted.last()} ms ($slowestKey)" +
            (if (over > 0) ", $over over 100 ms" else "")
        times.clear()
        firstAt = 0L
        return line
    }
}
