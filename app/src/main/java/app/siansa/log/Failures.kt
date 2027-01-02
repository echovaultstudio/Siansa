package app.siansa.log

import app.siansa.net.ApiException
import java.io.InterruptedIOException
import java.net.SocketException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * A failure worth telling the team about: [name] in words, [key] tells it from others, [fields] say which kind, and
 * [more] what else helps to trace it, which doesn't make it another failure.
 */
class Failure(val event: String, val name: String, val fields: Map<String, String>, val error: Throwable?, val more: Map<String, String> = emptyMap()) {
    val key: String = (listOf(event) + fields.values + listOfNotNull(error?.javaClass?.name)).joinToString(" ")
}

/**
 * Which of the log's events ([AppLog]) are sent when Send crashes is on: songs that don't play, and syncs and downloads
 * that fail. Only fields that say what kind it is go along, never a song's id. A server that can't be reached isn't
 * Siansa's fault, and would drown the rest.
 */
object Failures {
    private val names = mapOf(
        "playback.error" to "Song didn't play",
        "playback.unsupported_format" to "Song's format isn't supported",
        "playback.recovery_failed" to "Song stayed stuck",
        "playback.decoder_error" to "Audio decoder error",
        "audio.output_error" to "Audio output error",
        "sync.failed" to "Library sync failed",
        "download.failed" to "Download failed",
    )
    private val sent = setOf("code", "category", "format", "full", "status", "error_type", "reason", "stall")
    private val alsoSent = setOf("action", "tried", "attempts", "state", "played_as", "codec")
    private val unreachable = setOf(
        "UnknownHostException", "ConnectException", "SocketException", "SocketTimeoutException", "NoRouteToHostException",
        "InterruptedIOException", "SSLException", "SSLHandshakeException", "SSLPeerUnverifiedException",
    )

    fun of(event: String, fields: Map<String, Any?>, error: Throwable?): Failure? {
        val name = names[event] ?: return null
        if (fields["code"].toString().startsWith("ERROR_CODE_IO_NETWORK") || fields["error_type"] in unreachable) return null
        if (generateSequence(error) { it.cause }.take(10).any(::isUnreachable)) return null
        fun only(names: Set<String>) = fields.filter { it.key in names && it.value != null }.mapValues { CrashEvent.clean(it.value.toString()) }
        val kinds = only(sent)
        // The server's words are left out (they can name the user or a song), its error number isn't.
        val answer = generateSequence(error) { it.cause }.take(10).filterIsInstance<ApiException>().firstNotNullOfOrNull { it.code }
        return Failure(event, name, if (answer == null) kinds else kinds + ("server_code" to "$answer"), error, only(alsoSent))
    }

    private fun isUnreachable(e: Throwable) = e is UnknownHostException || e is SocketException || e is InterruptedIOException || e is SSLException
}
