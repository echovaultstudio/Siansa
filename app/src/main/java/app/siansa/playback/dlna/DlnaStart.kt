package app.siansa.playback.dlna

/**
 * The place a DLNA TV or speaker was last asked to play from, and what to make of its word until it plays from there.
 * Kept apart from the player so it's tested without a device.
 *
 * A device needs a few seconds to get to another place in a song (a JBL Bar 800 about three). Meanwhile it goes on
 * telling its old place, and some say they stopped for a moment. So the phone stays on the place asked for until the
 * device is there, and a stop just after a start or a jump isn't taken as the song's end: the app then went on to the
 * next song by itself.
 *
 * [again] is the second try, after a device that didn't manage the first.
 */
internal class DlnaStart(val toMs: Long, private var askedAt: Long, val by: By, val again: Boolean = false) {
    /** Who gets the song to that place. */
    enum class By {
        /** Nobody has to: a song from its beginning, or one that plays on after a pause. */
        NOBODY,
        /**
         * The server, which converts the song as it plays and starts it from there. Not every device can jump in such a
         * song (a Chromecast went back to its start, issue #901). The device counts from there.
         */
        SERVER,
        /** The device itself, in an original file. */
        DEVICE,
    }

    /** What the phone does next. */
    enum class Step {
        /** The device isn't there yet: stay on the place asked for. */
        WAIT,
        /** Go by what the device says. */
        FOLLOW,
        /** It started the song and took no notice of the place it was given before that: ask once more. */
        ASK_AGAIN,
        /** It stopped, or doesn't get going from there: load the song once more. */
        LOAD_AGAIN,
        /** It won't go there: go by what the device says from now on. */
        GIVE_UP,
    }

    /** When the device said it plays from there; 0 until then. */
    private var thereAt = 0L
    val there: Boolean get() = thereAt > 0

    /** How long it has been playing from there, as far as anyone knows. */
    fun playedMs(now: Long): Long = if (there) now - thereAt else 0

    /** Whether it got going from there for good: a stop from now on is the song's own. */
    fun settled(now: Long): Boolean = playedMs(now) > SOON_MS

    /** Whether the phone stays on the place asked for: until the device is there, and while it says it stopped just after. */
    var waiting = by != By.NOBODY
        private set

    /** The device was given the place before it started the song, which many don't take. */
    private var beforeSong = false
    private var stoppedAt = 0L

    /** How long ago the device was asked, for the log. */
    fun tookMs(now: Long): Long = now - askedAt

    /** The device has the command now, or plays on after a pause; [beforeSong] when the song hasn't started yet. */
    fun asked(now: Long, beforeSong: Boolean = false) {
        askedAt = now
        this.beforeSong = beforeSong
    }

    /**
     * The device says [transport], [relMs] into what it plays (null when it doesn't say). [songMs] is the song's length
     * (0 when it isn't known), [playing] whether it should be playing, and [tellsPlace] whether it ever told a place
     * other than 0:00:00: some never do.
     */
    fun step(transport: String?, relMs: Long?, songMs: Long, playing: Boolean, now: Long, tellsPlace: Boolean = true): Step =
        next(transport, relMs, songMs, playing, now, tellsPlace).also { waiting = it != Step.FOLLOW && it != Step.GIVE_UP }

    private fun next(transport: String?, relMs: Long?, songMs: Long, playing: Boolean, now: Long, tellsPlace: Boolean): Step {
        if (isStop(transport)) return if (playing) afterStop(songMs, now) else if (there || by == By.NOBODY) Step.FOLLOW else Step.WAIT
        stoppedAt = 0
        if (there) return Step.FOLLOW
        val since = now - askedAt
        // Paused, a device can go there by itself; one that starts there shows it by playing.
        if (transport == "PLAYING" || (transport == "PAUSED_PLAYBACK" && by == By.DEVICE)) {
            if (isThere(relMs, since, tellsPlace)) {
                thereAt = now
                return Step.FOLLOW
            }
        }
        return when {
            by == By.NOBODY -> Step.FOLLOW
            // Paused: it goes there when it plays on.
            !playing -> Step.WAIT
            transport == "PLAYING" && beforeSong -> Step.ASK_AGAIN
            since < GIVE_UP_MS -> Step.WAIT
            by == By.SERVER && !again -> Step.LOAD_AGAIN
            // Still busy with it.
            transport == "TRANSITIONING" -> Step.WAIT
            else -> Step.GIVE_UP
        }
    }

    private fun isThere(relMs: Long?, since: Long, tellsPlace: Boolean): Boolean = when (by) {
        By.NOBODY -> true
        // It counts from there; further on than it can be, it still tells of what it had before.
        By.SERVER -> relMs == null || relMs <= since + NEAR_MS
        // One that doesn't tell its place is taken at its word, once it was asked in the song.
        By.DEVICE -> if (relMs == null || !tellsPlace) !beforeSong else relMs in (toMs - NEAR_MS)..(toMs + since + NEAR_MS)
    }

    private fun afterStop(songMs: Long, now: Long): Step {
        // A song that doesn't start at all: that's not about the place.
        if (by == By.NOBODY && toMs == 0L && !there) return Step.FOLLOW
        if (stoppedAt == 0L) stoppedAt = now
        return when {
            // Well into the song, in its last seconds, or no telling where those are: the song ended.
            settled(stoppedAt) -> Step.FOLLOW
            songMs <= 0 || toMs + playedMs(stoppedAt) >= songMs - END_MS -> Step.FOLLOW
            now - stoppedAt < STOP_LASTS_MS || now - askedAt < STOP_WAIT_MS -> Step.WAIT
            again -> Step.FOLLOW
            else -> Step.LOAD_AGAIN
        }
    }

    companion object {
        /** A place closer to the song's beginning than this is its beginning. */
        const val LEAST_MS = 1_000L
        /** A song isn't started closer to its end than this, so there's always something to play. */
        const val LAST_MS = 3_000L
        /** Devices tell whole seconds, and the answer takes a moment. */
        const val NEAR_MS = 2_500L
        /** A device that isn't there after this long won't get there. */
        const val GIVE_UP_MS = 10_000L
        /** How long a stop lasts, and how long after the device was asked, before the song is loaded again. */
        const val STOP_LASTS_MS = 2_000L
        const val STOP_WAIT_MS = 5_000L
        /** A stop within this long of the start is the start's doing. */
        const val SOON_MS = 10_000L
        /** A stop this close to the song's end is its end. */
        const val END_MS = 6_000L

        fun isStop(transport: String?): Boolean = transport == "STOPPED" || transport == "NO_MEDIA_PRESENT"

        /** Where to start a song of [songMs] (0 when unknown) that's asked for from [positionMs]. */
        fun startAt(positionMs: Long, songMs: Long): Long {
            val at = if (songMs > 0) positionMs.coerceAtMost((songMs - LAST_MS).coerceAtLeast(0)) else positionMs
            return if (at < LEAST_MS) 0 else at
        }
    }
}
