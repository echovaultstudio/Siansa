package app.siansa.playback

import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.StuckPlayerException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource

/** How a song got stuck, without an error of its own: [words] for the log. */
internal enum class Stall(val words: String) {
    BUFFERING_NOT_LOADING("it needed more data but nothing was loading"),
    BUFFERING_NO_PROGRESS("it waited for data and none of it arrived"),
    PLAYING_NO_PROGRESS("it was ready to play but the sound didn't move"),
    PLAYING_NOT_ENDING("it went on past its stated length without ending"),
    HELD_BACK("Android held its sound back"),

    /** Found by Siansa's own watch (PlaybackService's progressWatch), the others by the player. */
    LOADED_BUT_SILENT("its data was loaded but no sound came"),
    ;

    companion object {
        /** The [Stall] the player stopped for, with after how many ms; null when [error] is about something else. */
        @OptIn(UnstableApi::class)
        fun of(error: Throwable?): Pair<Stall, Int>? {
            val stuck = causes(error).filterIsInstance<StuckPlayerException>().firstOrNull() ?: return null
            val stall = when (stuck.stuckType) {
                StuckPlayerException.STUCK_BUFFERING_NOT_LOADING -> BUFFERING_NOT_LOADING
                StuckPlayerException.STUCK_BUFFERING_NO_PROGRESS -> BUFFERING_NO_PROGRESS
                StuckPlayerException.STUCK_PLAYING_NO_PROGRESS -> PLAYING_NO_PROGRESS
                StuckPlayerException.STUCK_PLAYING_NOT_ENDING -> PLAYING_NOT_ENDING
                else -> HELD_BACK
            }
            return stall to stuck.timeoutMs
        }
    }
}

private fun causes(error: Throwable?) = generateSequence(error) { it.cause }.take(10)

/** The HTTP status the server refused the song with, if that's what stopped it. */
@OptIn(UnstableApi::class)
internal fun httpStatus(error: Throwable?): Int? = causes(error).filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()?.responseCode

/** Why [error] stopped a song, in words for the phone's own log. */
internal fun whyStopped(error: PlaybackException?): String {
    if (error == null) return "the player stopped without saying why"
    val stall = Stall.of(error)
    val http = httpStatus(error)
    val what = when {
        stall != null -> "${stall.first.words} for ${stall.second / 1000} s"
        http != null -> "the server answered HTTP $http"
        else -> when (errorCategory(error.errorCode)) {
            "network" -> "its file couldn't be loaded"
            "format" -> "its file couldn't be read"
            "decoder" -> "the phone couldn't decode it"
            "audio_output" -> "the phone's sound output failed"
            "drm" -> "its copy protection couldn't be opened"
            else -> "the player failed"
        }
    }
    val first = causes(error).last().message?.takeIf { stall == null && http == null && it.isNotBlank() }
    return "$what (${error.errorCodeName}${first?.let { ": $it" }.orEmpty()})"
}

/**
 * Why a song is given up. [words] say it in the phone's log and stay there. [reason] and [fields] also go into the
 * reports of Send crashes (Failures), so they hold only words of Siansa's own or the player's, nothing of the song.
 */
internal class GivenUp(
    val reason: String,
    val words: String,
    val fields: Map<String, Any?> = emptyMap(),
    val event: String = "playback.recovery_failed",
) {
    companion object {
        /** [error] stopped the song, and it was [tried] again [attempts] times. */
        fun after(error: PlaybackException?, tried: List<String>, attempts: Int) = GivenUp(
            error?.errorCodeName ?: "no_error", whyStopped(error),
            mapOf("stall" to Stall.of(error)?.first?.name?.lowercase(), "status" to httpStatus(error), "tried" to triedOf(tried), "attempts" to attempts),
        )

        /** The song made no sound though its data was there; [where] it was, for the log. */
        fun silent(where: String, tried: List<String>, state: String) = GivenUp(
            "stuck", "${Stall.LOADED_BUT_SILENT.words}, $where",
            mapOf("stall" to Stall.LOADED_BUT_SILENT.name.lowercase(), "tried" to triedOf(tried), "attempts" to tried.size, "state" to state),
        )

        private fun triedOf(tried: List<String>) = tried.distinct().joinToString(" + ").ifEmpty { "nothing" }
    }
}
