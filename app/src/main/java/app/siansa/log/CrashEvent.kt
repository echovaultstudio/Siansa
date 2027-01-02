package app.siansa.log

import android.os.Build
import app.siansa.BuildConfig
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID

/** What went wrong, as the error tracker reads it (Sentry's event format), holding nothing that says who or what was playing. */
object CrashEvent {
    private const val MAX_CAUSES = 6
    private const val MAX_FRAMES = 100
    private const val MAX_MESSAGE = 300

    /** A crash of the app's own code. */
    fun of(error: Throwable, senderId: String, server: String, nowMs: Long = System.currentTimeMillis()): JsonObject =
        event("fatal", exceptions(error), senderId, server, nowMs, group = listOf(error.javaClass.name, place(error)), place = place(error))

    /** A freeze, or a crash in native code. */
    fun of(exit: CrashExit, senderId: String, server: String): JsonObject {
        val place = exit.frames.firstOrNull { it.inApp }?.name ?: exit.frames.firstOrNull()?.name.orEmpty()
        val exception = exception(exit.type, "", exit.message, exit.frames)
        return event("fatal", listOf(exception), senderId, server, exit.timeMs, group = listOf(exit.type, exit.message, place), place = place)
    }

    /** A failure the app got over. */
    fun of(failure: Failure, senderId: String, server: String, nowMs: Long = System.currentTimeMillis()): JsonObject {
        val about = failure.fields.entries.joinToString(", ") { "${it.key} ${it.value}" }
        val exceptions = failure.error?.let(::exceptions).orEmpty() + exception(failure.name, "", about, emptyList())
        return event("error", exceptions, senderId, server, nowMs, group = listOf(failure.key), place = failure.event)
    }

    /** Which kind of build [version] is, so a beta's crashes are told apart from the release's. */
    internal fun environment(version: String): String = when {
        version.endsWith("-dev") -> "dev"
        "-beta" in version -> "beta"
        else -> "release"
    }

    fun idOf(event: JsonObject): String = event.getValue("event_id").jsonPrimitive.content

    private fun event(
        level: String, exceptions: List<JsonObject>, senderId: String, server: String, timeMs: Long, group: List<String>, place: String,
    ): JsonObject = obj(
        "event_id" to text(UUID.randomUUID().toString().replace("-", "")),
        "timestamp" to text(LogEvent.utc(timeMs)),
        "platform" to text("java"),
        "level" to text(level),
        "release" to text("siansa@${BuildConfig.VERSION_NAME}"),
        "environment" to text(environment(BuildConfig.VERSION_NAME)),
        "transaction" to text(place),
        // One entry for each thing that breaks, whatever its message says this time.
        "fingerprint" to JsonArray(group.map(::text)),
        "user" to obj("id" to text(senderId)),
        "tags" to obj("app" to text(if (BuildConfig.TV_APP) "tv" else "phone"), "server" to text(server)),
        "contexts" to obj(
            "os" to obj("name" to text("Android"), "version" to text(Build.VERSION.RELEASE.orEmpty())),
            "device" to obj("manufacturer" to text(Build.MANUFACTURER.orEmpty()), "model" to text(Build.MODEL.orEmpty())),
        ),
        "exception" to obj("values" to JsonArray(exceptions)),
    )

    /** The app's own code nearest to where [error] was thrown, looking in what caused it first. */
    private fun place(error: Throwable): String {
        val chain = chain(error)
        val at = chain.firstNotNullOfOrNull { e -> e.stackTrace.firstOrNull { it.className.startsWith(OWN) } } ?: chain.first().stackTrace.firstOrNull()
        return at?.let { "${it.className}.${it.methodName}" }.orEmpty()
    }

    /** The first cause first, as the tracker wants it. */
    private fun chain(error: Throwable): List<Throwable> = generateSequence(error) { it.cause }.take(MAX_CAUSES).toList().asReversed()

    private fun exceptions(error: Throwable): List<JsonObject> = chain(error).map { e ->
        val name = e.javaClass.name
        exception(name.substringAfterLast('.'), name.substringBeforeLast('.', ""), message(e), e.stackTrace.map { CrashFrame.of(it) })
    }

    /** [frames] from the innermost call out; the tracker wants them the other way round. */
    private fun exception(type: String, module: String, value: String, frames: List<CrashFrame>) = obj(
        "type" to text(type), "module" to text(module), "value" to text(value),
        "stacktrace" to obj("frames" to JsonArray(frames.take(MAX_FRAMES).asReversed().map(::frame))),
    )

    private fun frame(at: CrashFrame) = JsonObject(
        buildMap {
            put("module", text(at.module))
            put("function", text(at.function))
            put("in_app", JsonPrimitive(at.inApp))
            at.file?.let { put("filename", text(it)) }
            if (at.line > 0) put("lineno", JsonPrimitive(at.line))
        },
    )

    private fun text(value: String) = JsonPrimitive(value)
    private fun obj(vararg fields: Pair<String, JsonElement>) = JsonObject(linkedMapOf(*fields))

    internal const val OWN = "app.siansa."
    private val FILES = Regex("""(?:file:)?/(?:data|storage|sdcard|mnt|system)/.*""")
    private val QUOTED = Regex(""""[^"]*"?|“[^”]*”?|(?<!\w)'[^']*'""")
    private val ADDRESS = Regex("""\b[a-zA-Z][a-zA-Z0-9+.-]*://\S+|\S+@\S+""")
    private val IP = Regex("""\b\d{1,3}(?:\.\d{1,3}){3}(?::\d+)?\b|\[?(?:[0-9a-fA-F]{0,4}:){2,}[0-9a-fA-F.]*]?""")
    private val HOST = Regex("""\b(?:[\w-]+\.)+[\w-]+(?::\d+)?""")
    private val HOST_AFTER = Regex("""(?i)\b(host|connect to|connection to)\s+[^\s/:,\[]+""")
    /** Names with dots that are code, not a server. */
    private val CODE = listOf("java.", "javax.", "kotlin.", "kotlinx.", "android.", "androidx.", "app.siansa.", "coil3.", "okhttp3.", "okio.", "com.google.")

    /** Errors whose message Android itself writes. Any other's could be a server's words, with a name or a song in them. */
    private val WRITTEN_BY_ANDROID = setOf(
        "NullPointerException", "IndexOutOfBoundsException", "ArrayIndexOutOfBoundsException", "StringIndexOutOfBoundsException",
        "ClassCastException", "ArithmeticException", "NegativeArraySizeException", "OutOfMemoryError", "StackOverflowError",
        "UnsatisfiedLinkError", "NoSuchMethodError", "NoClassDefFoundError",
    )
    private val HTTP_STATUS = Regex("""HTTP \d{3}""")

    /** [error]'s message when it can't say whose it is; empty otherwise: its type and place in the code tell enough. */
    fun message(error: Throwable): String {
        val message = error.message.orEmpty()
        return if (error.javaClass.name.substringAfterLast('.') in WRITTEN_BY_ANDROID || message.matches(HTTP_STATUS)) clean(message) else ""
    }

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
