package app.siansa.log

import android.content.Context
import app.siansa.data.AppSettings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.time.Instant

/**
 * Makes the copy of the log that goes to the error tracker, when somebody lets it go with their bug report.
 *
 * It works the other way round from [Redactor], which looks for secrets and leaves the rest: here a word stays only when
 * Siansa's own code wrote it ([words], the asset log-words.txt made by the build), or when it's a plain number. Anything
 * else came from outside, a server's name, a person's, a song's or a search, and becomes a number in brackets, the same one
 * each time in this log: "[3] answered HTTP 500" still shows that it's always the same server. What stands between
 * quotes goes whole, as that is how the log writes titles. [private] are names that go even when the code has that word too.
 */
class LogCleaner(words: Set<String>, private: Collection<String> = emptyList()) {
    private val hidden = private.flatMap { tokens(it).toList() + it }.mapTo(HashSet()) { it.lowercase() }
    private val known = (words + ALWAYS).filterTo(HashSet()) { it.lowercase() !in hidden }
    private val numbers = HashMap<String, Int>()

    fun clean(text: String): String = Redactor.text(text).lines().joinToString("\n") { line -> if (FRAME.matches(line)) line else line(line) }

    private fun line(line: String): String {
        val quoted = QUOTED.replace(line) { " ${number(it.value)} " }
        val plain = ADDRESS.replace(quoted) { number(it.value) }
        return WORD.replace(plain) { m ->
            val word = TRIM.replace(m.value, "")
            if (word.isEmpty() || stays(word)) m.value else m.value.replace(word, number(word))
        }.replace(SPACES, " ").trimEnd()
    }

    private fun stays(word: String): Boolean {
        if (word.lowercase() in hidden) return false
        return word in known || word.removeSuffix(".view") in known || NUMBER.matches(word) || ERROR.matches(word) || CODE.matches(word)
    }

    private fun number(what: String): String = "[${numbers.getOrPut(what.trim('"', '“', '”', ' ')) { numbers.size + 1 }}]"

    /** One line of events.jsonl as the tracker gets it; null when it can't be read. No thread: its name can hold a server's. */
    fun event(json: String): JsonObject? = runCatching {
        val from = Json.parseToJsonElement(json).jsonObject
        fun text(key: String) = (from[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val stack = (from["error"] as? JsonObject)?.get("stack")?.let { (it as? JsonPrimitive)?.contentOrNull }
        JsonObject(
            linkedMapOf<String, JsonElement>(
                "timestamp" to JsonPrimitive(Instant.parse(text("timestamp")).toEpochMilli() / 1000.0),
                "level" to JsonPrimitive(text("level").lowercase()),
                "component" to JsonPrimitive(clean(text("component"))),
                "event" to JsonPrimitive(clean(text("event"))),
                "message" to JsonPrimitive(clean(listOfNotNull(text("message"), stack).joinToString("\n")).take(MAX_MESSAGE)),
                "trace" to JsonPrimitive(clean(text("trace_id"))),
                "fields" to ((from["fields"] as? JsonObject)?.let(::value) ?: JsonObject(emptyMap())),
            ),
        )
    }.getOrNull()

    private fun value(of: JsonElement): JsonElement = when (of) {
        is JsonObject -> JsonObject(of.entries.associate { (name, inner) -> clean(name) to value(inner) })
        is JsonArray -> JsonArray(of.map(::value))
        JsonNull -> of
        is JsonPrimitive -> if (!of.isString && !of.content.contains(LONG_NUMBER)) of else JsonPrimitive(clean(of.content))
    }

    /** Writes the cleaned copy of the newest entries in [events] (oldest file first) to [target], one JSON line each. */
    fun write(target: File, events: List<File>, now: Long = System.currentTimeMillis()): File {
        val newest = ArrayDeque<String>()
        for (file in events.filter { it.exists() }) file.forEachLine { line ->
            if (LEFT_OUT.none { it in line }) {
                newest.addLast(line)
                if (newest.size > MAX_ENTRIES) newest.removeFirst()
            }
        }
        val since = (now - MAX_AGE_MS) / 1000.0
        target.bufferedWriter().use { out ->
            newest.asSequence().mapNotNull(::event).filter { (it["timestamp"] as JsonPrimitive).content.toDouble() >= since }
                .forEach { out.write(it.toString()); out.newLine() }
        }
        return target
    }

    companion object {
        /** The cleaned copy's name in a report's archive: the server passes on this file and no other. */
        const val FILE = "for-error-tracker.jsonl"
        const val ASSET = "log-words.txt"
        const val MAX_ENTRIES = 10_000
        private const val MAX_MESSAGE = 8_000
        /** The tracker refuses entries over a day old; an hour is left for the sending. */
        private const val MAX_AGE_MS = 23 * 3_600_000L

        /** Every request in full, and the finest detail: whole addresses and headers, thousands of them. */
        private val LEFT_OUT = listOf("\"component\":\"Net\"", "\"level\":\"TRACE\"")

        /** The same split as the build's list of words (buildSrc, LogWords). */
        private val WORD = Regex("""[\p{L}\p{N}._'’@%~$-]+""")
        private val TRIM = Regex("""(?:^[.'’_%~$-]+)|(?:[.'’_%~$-]+$)""")
        private val SPACES = Regex("(?<=\\S) {2,}")
        /** From the first quote to the last, or to the end when one is left open: a title can have quotes of its own. */
        private val QUOTED = Regex("""["“].*["”]|["“].*""")
        /** Emails and IPv4, IPv6 and Bluetooth addresses. */
        private val ADDRESS = Regex("""\S+@\S+|\b\d{1,3}(?:\.\d{1,3}){3}\b|(?:[0-9a-fA-F]{0,4}:){2,}[0-9a-fA-F.]*""")
        private val NUMBER = Regex("""-?\d{1,9}(?:\.\d{1,3}){0,2}(?:ms|s|min|h|d|B|KB|MB|GB|Hz|kHz|kbps|dB|px|dp|ch|bit|fps|x|%)?""")
        private val LONG_NUMBER = Regex("""\d{10}|\.\d{4}""")
        private val ERROR = Regex("""[A-Z][A-Za-z]*(?:Exception|Error)""")
        private const val PACKAGES = "app\\.siansa|java|javax|kotlin|kotlinx|android|androidx|okhttp3|okio|coil3|dalvik|com\\.android"
        /** A class of the app, Android or a library it uses. */
        private val CODE = Regex("""(?:$PACKAGES)(?:\.[a-z]\w*)*\.[A-Z][\w$]*(?:\.[\w$<>]+)?""")
        /** A line of a stack trace. */
        private val FRAME = Regex("""\s*(?:at )?[\w$.<>-]+\.[\w$<>-]+\((?:[\w$-]+\.(?:kt|java)(?::\d+)?|Unknown Source(?::\d+)?|Native Method|SourceFile(?::\d+)?|r8-map-id-\w+(?::\d+)?)\)|\s*\.{3} \d+ more""")

        /** Words of Android, Java and the network library, which the code itself doesn't write. */
        private val ALWAYS = (
            "GET POST PUT DELETE HEAD HTTP http https h2 rest Caused by Suppressed Unable to resolve host No address associated with hostname " +
                "Failed connect from port after failed Connection reset peer refused closed Socket socket timeout timed out Read Canceled canceled " +
                "unexpected end of stream on Software caused connection abort Network is unreachable Permission denied Chain validation " +
                "Trust anchor for certification path not found null true false INFO WARN ERROR DEBUG FATAL song bytes"
            ).split(' ')

        /** Set up with the build's list of words. [private]: this phone's logins and servers. */
        fun of(context: Context, private: Collection<String>): LogCleaner =
            LogCleaner(context.assets.open(ASSET).bufferedReader().useLines { it.toSet() }, private.filter { it.isNotBlank() })

        /** The names in [settings] that say whose phone this is: servers and logins. */
        fun private(settings: AppSettings): List<String> = with(settings) {
            listOf(navidromeUrl, audioMuseUrl, beatsUrl, audiobookshelfUrl, listenBrainzUrl, aiAddress).map { it.substringAfter("://") } +
                listOf(navidromeUser, proxyUser, audioMuseUser, audioMuseServer, audiobookshelfUser, lastFmUser)
        }

        fun tokens(text: String): Sequence<String> = WORD.findAll(text).map { TRIM.replace(it.value, "") }.filter { it.isNotEmpty() }
    }
}
