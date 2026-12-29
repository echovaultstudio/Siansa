package app.siansa.offline

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import app.siansa.data.Song
import java.io.IOException
import java.util.concurrent.TimeUnit

/** What stood in the way of a download, which decides what happens next. */
enum class DownloadTrouble {
    /** The server didn't answer, or something in front of it said it's down: no other song would come either. */
    SERVER,

    /** The server answered, but this song didn't come (whole): the next one may. */
    SONG,

    /** The server wants a sign-in, or a sign-in page came in its place: not this song's fault, but another login's may still come. */
    SIGN_IN,

    /** The song came, but couldn't be saved, usually because the phone is full. */
    PHONE,
}

/** A download that failed for a known reason. Any other [IOException] while asking for a song is [DownloadTrouble.SERVER]. */
class DownloadFailure(val trouble: DownloadTrouble, message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * When a download that failed is tried again. Never at once: having a network doesn't mean the server answers, so
 * each round of tries in which nothing came is followed by a longer pause, up to an hour. A song the server
 * can't send goes to the back, so the others still come, and is left alone after [MAX_TRIES] tries until you tap
 * Resume or choose it again.
 */
object DownloadRetry {
    const val MAX_TRIES = 5

    /** This many songs failing one after another is the server's trouble, not the songs': the round ends. */
    const val FAILED_IN_A_ROW = 3

    private val pauses = listOf(1L, 5L, 15L, 30L, 60L)

    /** Minutes to wait after [failedRounds] rounds in a row in which nothing was downloaded. */
    fun pauseMinutes(failedRounds: Int): Long = pauses[(failedRounds - 1).coerceIn(pauses.indices)]

    /** The next song to try: not one that failed already in this round ([failed]), nor one that was given up. */
    fun next(list: DownloadList, failed: Set<String> = emptySet()): Song? =
        list.waiting.firstOrNull { it.id !in failed && (list.tries[it.id] ?: 0) < MAX_TRIES }

    /** [list] after [song] failed: it goes to the back, and the try only counts against it when the song was to blame. */
    fun failed(list: DownloadList, song: Song, trouble: DownloadTrouble): DownloadList {
        val waiting = list.waiting.firstOrNull { it.id == song.id } ?: return list
        val tries = if (trouble == DownloadTrouble.SONG) list.tries + (song.id to (list.tries[song.id] ?: 0) + 1) else list.tries
        return list.copy(waiting = list.waiting.filterNot { it.id == song.id } + waiting, tries = tries)
    }

    /** [list] with every waiting song as if it had never failed (Resume). */
    fun afresh(list: DownloadList): DownloadList = list.copy(tries = emptyMap(), failedRounds = 0)

    fun troubleOf(e: IOException): DownloadTrouble = (e as? DownloadFailure)?.trouble ?: DownloadTrouble.SERVER

    /**
     * What an HTTP error of the server's says: a gateway's (502 to 504, Cloudflare's 520 and up) means the server is
     * away, 408 and 429 (too slow, too many requests) that it wants a rest, and 401 and 407 that it wants a sign-in.
     */
    fun troubleOf(status: Int): DownloadTrouble = when (status) {
        in 502..504, in 520..530, 408, 429 -> DownloadTrouble.SERVER
        401, 407 -> DownloadTrouble.SIGN_IN
        else -> DownloadTrouble.SONG
    }

    /** What a message of [type] saying [answer] in place of a song means: a web page is a sign-in page, and Subsonic's 40 to 44 a refused login. */
    fun troubleOf(type: String, answer: String): DownloadTrouble =
        if (type.startsWith("text/html", ignoreCase = true) || SUBSONIC_LOGIN.containsMatchIn(answer)) DownloadTrouble.SIGN_IN else DownloadTrouble.SONG

    private val SUBSONIC_LOGIN = Regex("""\bcode"?\s*[:=]\s*"?4[0-4]\b""")

    /** Whether [status] says the server doesn't have the song: no point asking again. Any other refusal (a sign-in, say) may pass. */
    fun gone(status: Int): Boolean = status == 404 || status == 410

    /** Whether Subsonic's [answer] of [type] in place of a song, in JSON or XML, says it isn't there (error 70). A web page may say anything. */
    fun gone(type: String, answer: String): Boolean = !type.startsWith("text/html", ignoreCase = true) && SUBSONIC_NOT_FOUND.containsMatchIn(answer)

    private val SUBSONIC_NOT_FOUND = Regex("""\bcode"?\s*[:=]\s*"?70\b""")

    /** Whether an answer of [type] is a message or a web page, never a song. */
    fun notAudio(type: String): Boolean = listOf("application/json", "text/xml", "application/xml", "text/html").any { type.startsWith(it, ignoreCase = true) }

    /** What the Downloads page says while it waits to try again. */
    fun note(trouble: DownloadTrouble): String = when (trouble) {
        DownloadTrouble.SERVER -> "Couldn't reach your server, will try again"
        DownloadTrouble.SONG -> "Your server couldn't send them, will try again"
        DownloadTrouble.SIGN_IN -> "Your server refused the sign-in, will try again"
        DownloadTrouble.PHONE -> "Couldn't save on your phone, its storage may be full. Will try again"
    }

    const val GIVEN_UP = "Your server couldn't send them. Tap Resume to try again"
}

/** Starts the downloads again later, also when the app was closed meanwhile. */
interface DownloadAlarm {
    /** Once the phone has the right [network], and not before [minutes] have passed. */
    fun set(network: NetworkType, minutes: Long)

    fun cancel()
}

class WorkAlarm(private val context: Context) : DownloadAlarm {
    override fun set(network: NetworkType, minutes: Long) {
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
            .setInitialDelay(minutes, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, request)
    }

    override fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }

    private companion object {
        const val WORK = "song-downloads"
    }
}
