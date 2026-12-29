package app.siansa.log

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

/**
 * Crashes, freezes and failures sent to the Siansa team's error tracker (GlitchTip), only while Send crashes is on
 * (Settings › Help, off at first). Each is written to [dir] first, so nothing is lost offline or in a crash:
 *
 * - a crash as it happens ([keep]), sent at the next start: a crashing app can't be trusted to finish a request;
 * - a freeze, or a crash in native code such as the audio decoder, as Android tells of it at the next start ([CrashExits]);
 * - a song, sync or download that failed ([failed], [Failures] says which), sent within the same run.
 *
 * What's sent is [CrashEvent]: what broke and where in the code, the app version, the device, the kind of music server
 * and the same random ID as this phone's reports ([MyReports.senderId]). No log, name, song or server address.
 */
class Crashes(
    private val context: Context,
    private val http: OkHttpClient,
    private val reports: MyReports,
    private val scope: CoroutineScope,
    private val url: String = URL,
    private val server: () -> String,
) {
    private val dir = File(context.filesDir, DIR)
    private val prefs by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    private val oneAtATime = Mutex()

    /** The failures already sent since the app started: the same one again says nothing new. */
    private val told = HashSet<String>()

    @Volatile
    private var on = false

    /** Counts each time it's switched: work begun before the last one is dropped, so what was forgotten stays so. */
    @Volatile
    private var period = 0

    /** The request under way. Written with [on] under one lock, so none starts once it's off. */
    private var sending: Call? = null

    /** Off also stops what's being sent and forgets what's waiting. What Android tells of counts from when it was switched on. */
    @Synchronized
    fun setOn(on: Boolean) {
        if (on != this.on) period++
        this.on = on
        if (on) {
            if (!prefs.contains(KEY_EXITS)) prefs.edit().putLong(KEY_EXITS, System.currentTimeMillis()).apply()
            return
        }
        sending?.cancel()
        dir.deleteRecursively()
        prefs.edit().remove(KEY_EXITS).apply()
    }

    /** Writes [error] down for the next start, on the crashing thread. */
    fun keep(error: Throwable) = write(period) { CrashEvent.of(error, it, server()) }

    /** A failure the app logged as [event] and got over: kept and sent when it's one of [Failures], once a run. */
    fun failed(event: String, fields: Map<String, Any?>, error: Throwable?) {
        val period = period
        if (!on) return
        val failure = Failures.of(event, fields, error) ?: return
        val new = synchronized(told) { told.size < MOST_A_RUN && told.add(failure.key) }
        if (!new) return
        scope.launch {
            withContext(Dispatchers.IO) { write(period) { CrashEvent.of(failure, it, server()) } }
            sendKept()
        }
    }

    /** At the app's start: what Android says about how it last closed, then everything that waits. */
    suspend fun start() = withContext(Dispatchers.IO) {
        val period = period
        if (!on) return@withContext
        runCatching {
            val since = prefs.getLong(KEY_EXITS, Long.MAX_VALUE)
            val exits = CrashExits.since(context, since)
            exits.forEach { exit -> write(period) { CrashEvent.of(exit, it, server()) } }
            exits.maxOfOrNull { it.timeMs }?.let { seen(period, it) }
        }.onFailure { AppLog.w("Crashes", "Couldn't read how the app last closed: ${it.message}") }
        sendKept()
    }

    @Synchronized
    private fun seen(period: Int, exitMs: Long) {
        if (on && period == this.period) prefs.edit().putLong(KEY_EXITS, exitMs).apply()
    }

    @Synchronized
    private fun write(period: Int, event: (senderId: String) -> JsonObject) {
        if (!on || period != this.period) return
        dir.mkdirs()
        // Nothing gathers without end while the tracker can't be reached: the oldest make room.
        waiting().dropLast(MOST_WAITING - 1).forEach { it.delete() }
        val json = event(reports.senderId())
        File(dir, "${System.currentTimeMillis()}-${CrashEvent.idOf(json)}.json").writeText(json.toString())
    }

    private fun waiting(): List<File> = dir.listFiles().orEmpty().sortedBy { it.name }

    /** Sends what's waiting. It stays for the next time only when the server couldn't be reached or take it. */
    suspend fun sendKept() = withContext(Dispatchers.IO) {
        oneAtATime.withLock { for (file in waiting()) if (!send(file)) break }
    }

    /** Whether the next one is worth trying. */
    private fun send(file: File): Boolean = runCatching {
        val call = request(file) ?: return false
        call.execute().use { response ->
            if (response.code >= 500 || response.code == TOO_MANY) return false
            file.delete()
            if (response.isSuccessful) AppLog.i("Crashes", "Sent what went wrong") else AppLog.w("Crashes", "Refused: HTTP ${response.code}")
        }
        true
    }.onFailure { AppLog.d("Crashes", "Not sent: ${it.message}") }.getOrDefault(false)

    @Synchronized
    private fun request(file: File): Call? {
        if (!on || !file.exists()) return null
        return http.newCall(Request.Builder().url(url).post(file.readText().toRequestBody(JSON)).build()).also { sending = it }
    }

    companion object {
        const val DIR = "logs/to-send"
        const val PREFS = "crashes"
        private const val KEY_EXITS = "exits_seen"
        private const val MOST_WAITING = 20
        private const val MOST_A_RUN = 10
        private const val TOO_MANY = 429
        /** Where the app may send errors. The key in it only allows sending, and is meant to be public. */
        private const val DSN = "https://d8d065c46b9046d9935dc0d6988c6303@errors.siansa.app/1"
        val URL: String = storeUrl(DSN)
        private val JSON = "application/json".toMediaType()

        /** The address events are posted to, from a project's DSN (`https://key@host/project`). */
        fun storeUrl(dsn: String): String = dsn.toHttpUrl().let { at ->
            at.newBuilder().username("").encodedPath("/api${at.encodedPath}/store/").addQueryParameter("sentry_key", at.username).build().toString()
        }
    }
}

/** Breaks Siansa on purpose, to see that Send crashes works; nothing while it is off, as the crash would be lost. */
fun testCrash(sendCrashes: Boolean) {
    if (sendCrashes) error("A test crash from Help")
}
