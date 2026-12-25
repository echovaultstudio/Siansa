package app.siansa.log

import android.content.Context
import android.os.Build
import app.siansa.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.UUID

/**
 * Crashes sent to the Siansa team's error tracker (GlitchTip), only while Send crashes is on (Settings › Help, off at
 * first). The crash is written down as it happens ([keep]) and sent at the next start ([sendKept]): a crashing app
 * can't be trusted to finish a request. Only the last one is kept.
 *
 * What's sent is [CrashEvent]: where in the code it broke, the app version, the device, and the same random ID as this
 * phone's reports ([MyReports.senderId]). No log, name, song or server address.
 */
class Crashes(context: Context, private val http: OkHttpClient, private val reports: MyReports, private val url: String = URL) {
    private val file = File(context.filesDir, "logs/$FILE")

    @Volatile
    private var on = false

    /** The request under way. Written with [on] under one lock, so none starts once it's off. */
    private var sending: Call? = null

    /** Off also stops a crash that's being sent and forgets one that's waiting. */
    @Synchronized
    fun setOn(on: Boolean) {
        this.on = on
        if (on) return
        sending?.cancel()
        file.delete()
    }

    /** The request with the crash waiting from last time; null when there's none or it's off. */
    @Synchronized
    private fun start(): Pair<String, Call>? {
        if (!on || !file.exists()) return null
        val body = file.readText()
        return body to http.newCall(Request.Builder().url(url).post(body.toRequestBody(JSON)).build()).also { sending = it }
    }

    @Synchronized
    private fun sent(body: String) {
        // The one sent is the one deleted: a crash meanwhile wrote a new one.
        if (file.exists() && file.readText() == body) file.delete()
    }

    /** Writes [error] down for the next start, on the crashing thread. */
    fun keep(error: Throwable) {
        if (!on) return
        file.parentFile?.mkdirs()
        file.writeText(CrashEvent.of(error, reports.senderId()).toString())
    }

    /** Sends the crash waiting from last time, if any. Kept for the next start only when the server couldn't be reached. */
    suspend fun sendKept() = withContext(Dispatchers.IO) {
        runCatching {
            val (body, call) = start() ?: return@withContext
            call.execute().use { response ->
                if (response.code < 500 && response.code != TOO_MANY) sent(body)
                if (response.isSuccessful) AppLog.i("Crashes", "The last crash was sent") else AppLog.w("Crashes", "The last crash was refused: HTTP ${response.code}")
            }
        }.onFailure { AppLog.d("Crashes", "The last crash wasn't sent: ${it.message}") }
        Unit
    }

    companion object {
        const val FILE = "crash-to-send.json"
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

/** A crash as the error tracker reads it (Sentry's event format), holding nothing that says who or what was playing. */
object CrashEvent {
    private const val MAX_CAUSES = 6
    private const val MAX_FRAMES = 100
    private const val MAX_MESSAGE = 300

    fun of(error: Throwable, senderId: String, nowMs: Long = System.currentTimeMillis()): JsonObject {
        // The tracker wants the first cause first, and each stack from its outermost call in.
        val chain = generateSequence(error) { it.cause }.take(MAX_CAUSES).toList().asReversed()
        return obj(
            "event_id" to JsonPrimitive(UUID.randomUUID().toString().replace("-", "")),
            "timestamp" to JsonPrimitive(LogEvent.utc(nowMs)),
            "platform" to JsonPrimitive("java"),
            "level" to JsonPrimitive("fatal"),
            "release" to JsonPrimitive("siansa@${BuildConfig.VERSION_NAME}"),
            "environment" to JsonPrimitive(if (BuildConfig.VERSION_NAME.endsWith("-dev")) "dev" else "release"),
            "user" to obj("id" to JsonPrimitive(senderId)),
            "tags" to obj("app" to JsonPrimitive(if (BuildConfig.TV_APP) "tv" else "phone")),
            "contexts" to obj(
                "os" to obj("name" to JsonPrimitive("Android"), "version" to JsonPrimitive(Build.VERSION.RELEASE.orEmpty())),
                "device" to obj("manufacturer" to JsonPrimitive(Build.MANUFACTURER.orEmpty()), "model" to JsonPrimitive(Build.MODEL.orEmpty())),
            ),
            "exception" to obj("values" to JsonArray(chain.map(::exception))),
        )
    }

    private fun exception(error: Throwable) = obj(
        "type" to JsonPrimitive(error.javaClass.name.substringAfterLast('.')),
        "module" to JsonPrimitive(error.javaClass.name.substringBeforeLast('.', "")),
        "value" to JsonPrimitive(clean(error.message.orEmpty())),
        "stacktrace" to obj("frames" to JsonArray(error.stackTrace.take(MAX_FRAMES).asReversed().map(::frame))),
    )

    private fun frame(at: StackTraceElement) = JsonObject(
        buildMap {
            put("module", JsonPrimitive(at.className))
            put("function", JsonPrimitive(at.methodName))
            put("in_app", JsonPrimitive(at.className.startsWith("app.siansa.")))
            at.fileName?.let { put("filename", JsonPrimitive(it)) }
            if (at.lineNumber > 0) put("lineno", JsonPrimitive(at.lineNumber))
        },
    )

    private fun obj(vararg fields: Pair<String, kotlinx.serialization.json.JsonElement>) = JsonObject(linkedMapOf(*fields))

    private val FILES = Regex("""(?:file:)?/(?:data|storage|sdcard|mnt|system)/.*""")
    private val QUOTED = Regex(""""[^"]*"?|“[^”]*”?|(?<!\w)'[^']*'""")
    private val ADDRESS = Regex("""\b[a-zA-Z][a-zA-Z0-9+.-]*://\S+|\S+@\S+""")
    private val IP = Regex("""\b\d{1,3}(?:\.\d{1,3}){3}(?::\d+)?\b|\[?(?:[0-9a-fA-F]{0,4}:){2,}[0-9a-fA-F.]*]?""")
    private val HOST = Regex("""\b(?:[\w-]+\.)+[\w-]+(?::\d+)?""")
    private val HOST_AFTER = Regex("""(?i)\b(host|connect to|connection to)\s+[^\s/:,\[]+""")
    /** Names with dots that are code, not a server. */
    private val CODE = listOf("java.", "javax.", "kotlin.", "kotlinx.", "android.", "androidx.", "app.siansa.", "coil3.", "okhttp3.", "okio.", "com.google.")

    /** An error's message without what could say whose it is: its first line, with addresses, file names and quoted words taken out. */
    fun clean(message: String): String {
        var text = Redactor.text(message.lineSequence().firstOrNull().orEmpty())
        text = FILES.replace(text, "[file]")
        text = QUOTED.replace(text, "[text]")
        text = ADDRESS.replace(text, "[address]")
        text = IP.replace(text, "[address]")
        text = HOST.replace(text) { m -> if (CODE.any { m.value.startsWith(it) } || m.value.all { it.isDigit() || it == '.' }) m.value else "[address]" }
        text = HOST_AFTER.replace(text) { "${it.groupValues[1]} [address]" }
        return text.take(MAX_MESSAGE)
    }
}
