package app.siansa.playback

import app.siansa.log.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Song ends whose kicks the grid check heard off their grid ([GridCheck.Side.off]) go to Siansa Beats (0.80, the
 * owner, 5 Dec), which fixes each end once: after blends with two songs it moves the grid or analyses the song again,
 * and if it's still off after that, sends that end as not steady so it isn't beat-matched. Never more, so no loop.
 * Sent as the blend ends, in the background; one that can't be sent is let go (the log has it).
 */
object GridReports {
    /** One end of [id] heard [offMs] off its grid (over [kicks] kicks) in a blend with [partner], on the grid at [beatMs]. */
    data class Report(val id: String, val partner: String, val end: String, val offMs: Long, val kicks: Int, val beatMs: Double)

    private val waiting = ConcurrentLinkedQueue<Report>()
    private var scope: CoroutineScope? = null
    private var send: (suspend (String) -> Unit)? = null

    /** Sends with [send] (Siansa Beats' POST of a body to [PATH]) on [scope]. */
    fun start(scope: CoroutineScope, send: suspend (String) -> Unit) {
        this.scope = scope
        this.send = send
    }

    /**
     * The reports of one blend from [fromId] into [toId]: the song going out at its outro, the next at its intro, each
     * only when it was heard off its grid. Empty when neither was.
     */
    fun of(fromId: String?, from: GridCheck.Side, fromGrid: BeatEnd, toId: String?, to: GridCheck.Side, toGrid: BeatEnd): List<Report> {
        if (fromId == null || toId == null) return emptyList()
        return listOfNotNull(
            Report(fromId, toId, "outro", from.offMs ?: 0L, from.kicks, fromGrid.beatMs).takeIf { from.off },
            Report(toId, fromId, "intro", to.offMs ?: 0L, to.kicks, toGrid.beatMs).takeIf { to.off },
        )
    }

    /** What Siansa Beats takes: `{"reports": […], "song_ids": […]}` (the ids also say which server the songs are on). */
    fun body(reports: List<Report>): String = buildJsonObject {
        put("reports", JsonArray(reports.map { r ->
            buildJsonObject {
                put("id", r.id)
                put("partner", r.partner)
                put("end", r.end)
                put("off_ms", r.offMs)
                put("kicks", r.kicks)
                put("beat_ms", r.beatMs)
            }
        }))
        put("song_ids", JsonArray(reports.flatMap { listOf(it.id, it.partner) }.distinct().map { JsonPrimitive(it) }))
    }.toString()

    /** Sends [reports] in the background. */
    fun add(reports: List<Report>) {
        if (reports.isEmpty()) return
        waiting.addAll(reports)
        val scope = scope ?: return
        val send = send ?: return
        scope.launch {
            val batch = generateSequence { waiting.poll() }.take(MOST).toList()
            if (batch.isEmpty()) return@launch
            try {
                send(body(batch))
                AppLog.i("Crossfade", "Grid of ${batch.joinToString { "${it.id} (${it.end}, ${if (it.offMs >= 0) "+" else ""}${it.offMs} ms)" }} sent to Siansa Beats to fix")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.d("Crossfade", "Couldn't send the grid check to Siansa Beats: ${e.message}")
            }
        }
    }

    const val PATH = "/api/v1/grid-reports"
    /** Reports in one request, as Siansa Beats allows. */
    const val MOST = 50
}
