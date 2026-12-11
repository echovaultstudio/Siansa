package app.siansa.log

/**
 * Counts the pictures asked for while the log is on, and writes one line for them every [EVERY_MS] instead of one
 * each (the owner, 30 Nov: three minutes of the log were 50,000 entries, nearly all covers, and what he was looking
 * for had been pushed out). A picture that fails is still written by itself, and Full requests lists every one.
 */
object RequestTally {
    const val EVERY_MS = 10_000L

    private var since = 0L
    private var count = 0
    private var fromPhone = 0
    private var slowest = 0L

    /** Whether [path] is a picture's: a Subsonic cover, or an Emby, Jellyfin or Audiobookshelf image. */
    fun isPicture(path: String): Boolean {
        val p = path.substringBefore('?')
        return p.substringAfterLast('/').substringBefore('.') == "getCoverArt" || "/Images/" in p || p.endsWith("/cover")
    }

    /** One picture answered in [ms]; [local] when Siansa answered it from the phone. Writes the count when it's due. */
    fun add(ms: Long, local: Boolean, now: Long = System.currentTimeMillis()) {
        SpeedLog.picture()
        val line = synchronized(this) {
            if (count == 0) since = now
            count++
            if (local) fromPhone++
            if (ms > slowest) slowest = ms
            if (now - since >= EVERY_MS) take(now) else null
        }
        line?.let { AppLog.i("Http", it) }
    }

    /** Writes what's counted so far: before the log is shown, saved or sent, so its last pictures are in it. */
    fun flush(now: Long = System.currentTimeMillis()) {
        synchronized(this) { take(now) }?.let { AppLog.i("Http", it) }
    }

    /** The line for what's counted, and starts over; null with nothing counted. */
    internal fun take(now: Long): String? {
        if (count == 0) return null
        val line = line(count, fromPhone, slowest, now - since)
        count = 0
        fromPhone = 0
        slowest = 0
        return line
    }

    fun line(count: Int, fromPhone: Int, slowestMs: Long, overMs: Long): String =
        "$count picture${if (count == 1) "" else "s"} asked for in ${(overMs / 1000).coerceAtLeast(1)}s" +
            (if (fromPhone > 0) " ($fromPhone from the phone)" else "") + " · slowest ${slowestMs}ms"
}
