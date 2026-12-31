package app.siansa.log

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Base64

/**
 * What a report is: how the server knows it ([wire], which gives its issue the right label), its name on the page, what
 * it asks for and whether the log goes with it. Only a bug needs the log; an idea or feedback is words alone.
 */
enum class ReportKind(
    val wire: String,
    val label: String,
    val first: String,
    /** The second question; null when one answer is enough. */
    val second: String?,
    val send: String,
    val thanks: String,
    val needsLog: Boolean,
) {
    BUG("bug", "Bug", "What happened?", "What did you expect to happen?", "Send report", "Your bug report is in", true),
    IDEA("idea", "Feature request", "What would you like Siansa to do?", "Why would it help you?", "Send request", "Your feature request is in", false),
    FEEDBACK("feedback", "Feedback", "What would you like to tell us?", null, "Send feedback", "Your feedback is in", false),
}

/**
 * A report sent from the app (issue #414): a bug, a feature request or feedback ([ReportKind]). A bug carries the whole
 * diagnostics archive. It goes to the Siansa server, which keeps it privately under this phone's random key
 * ([MyReports]) and posts the words: a bug as a GitHub issue, and everything on the forum. A name and an email address,
 * if they gave them, are only for the Siansa team and its answers. The app never holds a key for GitHub or the forum.
 *
 * The request is the archive (a ZIP) as the body, empty without a log, and the words, app and phone details in one
 * header, [header], as base64 JSON: nothing in the URL, and the archive is streamed from disk.
 */
object Report {
    const val URL = "https://siansa.app/report"
    const val MIN_HAPPENED = 10
    const val MIN_EXPECTED = 3
    const val MAX_TEXT = 1000
    const val MAX_EMAIL = 254
    /** Where reports are talked about; the only place a topic's link may open. */
    const val FORUM = "https://forum.siansa.app/"
    private val EMAIL = Regex("(?=[^@]{1,64}@)[^@\\s.]+(\\.[^@\\s.]+)*@([\\p{L}\\p{N}-]{1,63}\\.)+[\\p{L}\\p{N}-]{2,63}")

    /** Tidies what the tester typed: trimmed, runs of blank lines squeezed, and no more than [MAX_TEXT] characters. */
    fun clean(text: String): String =
        text.trim().replace(Regex("[ \\t]+\\n"), "\n").replace(Regex("\\n{3,}"), "\n\n").take(MAX_TEXT).trim()

    /**
     * What's missing before the report can go, in plain words; null when it's ready. A bug always carries the log
     * (#567): debug logs must be on and have recorded something, and the tester confirms they repeated the problem a
     * few times with them on, so the log shows it more than once. An idea or feedback needs only its words.
     */
    fun problem(
        happened: String, expected: String, logging: Boolean = true, logBytes: Long = 1, repeated: Boolean = true, kind: ReportKind = ReportKind.BUG,
        email: String = "",
    ): String? = when (kind) {
        ReportKind.BUG -> bugProblem(happened, expected, logging, logBytes, repeated)
        ReportKind.IDEA -> when {
            clean(happened).length < MIN_HAPPENED -> "Say what you'd like, in a few words."
            clean(expected).length < MIN_EXPECTED -> "Say why it would help you."
            else -> null
        }
        ReportKind.FEEDBACK -> if (clean(happened).length < MIN_HAPPENED) "Say it in a few words." else null
    } ?: emailProblem(email)

    /** An address isn't needed, but a mistyped one would never get its answer. */
    private fun emailProblem(email: String): String? =
        if (email.isBlank() || email.trim().let { it.length <= MAX_EMAIL && EMAIL.matches(it) }) null else "That email address doesn't look right. Correct it, or leave it empty."

    private fun bugProblem(happened: String, expected: String, logging: Boolean, logBytes: Long, repeated: Boolean): String? = when {
        !logging -> "Turn on debug logs, repeat the problem a few times, then send the report."
        logBytes <= 0 -> "The log is empty. Repeat the problem a few times with debug logs on, then send the report."
        clean(happened).length < MIN_HAPPENED -> "Say what happened, in a few words."
        clean(expected).length < MIN_EXPECTED -> "Say what you expected to happen."
        !repeated -> "Repeat the problem a few times with debug logs on, then turn on the switch."
        else -> null
    }

    /** The words and details the server needs, as base64 (URL-safe) JSON for one HTTP header. */
    fun header(happened: String, expected: String, about: Map<String, Any?>, source: String, kind: ReportKind = ReportKind.BUG, name: String = "", email: String = "", account: Boolean = false): String {
        val json = JsonObject(
            linkedMapOf(
                "kind" to JsonPrimitive(kind.wire),
                "happened" to JsonPrimitive(clean(happened)),
                // What was typed under a question this kind doesn't ask stays on the phone.
                "expected" to JsonPrimitive(if (kind.second == null) "" else clean(expected)),
                "app" to JsonPrimitive(about["app_version"]?.toString().orEmpty()),
                "android" to JsonPrimitive(about["android"]?.toString().orEmpty()),
                "device" to JsonPrimitive(about["device"]?.toString().orEmpty()),
                "source" to JsonPrimitive(source),
                "name" to JsonPrimitive(MyReports.cleanName(name)),
                "email" to JsonPrimitive(email.trim()),
                "account" to JsonPrimitive(account),
                // This app's page says the words are posted; the server keeps an older app's until the team has read them.
                "public" to JsonPrimitive(true),
                "session" to JsonPrimitive(about["session_id"]?.toString().orEmpty()),
            ),
        )
        return Base64.getUrlEncoder().withoutPadding().encodeToString(json.toString().toByteArray())
    }

    /** What the server says back: the report's id, and its issue and its topic on the forum, each missing when it has none. */
    data class Result(val id: String, val issue: Int?, val url: String?, val topic: String? = null)

    /** A topic's address as short as it gets, to read off a TV and type elsewhere: its number is enough. */
    fun shortTopic(topic: String): String {
        val number = topic.trimEnd('/').substringAfterLast('/')
        return (if (number.toIntOrNull() != null) "${FORUM}t/$number" else FORUM.trimEnd('/')).removePrefix("https://")
    }

    /** A topic's address, when it is on Siansa's own forum. */
    fun topic(url: String?): String? = url?.takeIf { it.startsWith(FORUM) }

    fun parse(body: String): Result? = runCatching {
        val o = Json.parseToJsonElement(body).jsonObject
        val id = o["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val url = o["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("https://github.com/") }
        Result(id, o["issue"]?.jsonPrimitive?.intOrNull, url, topic(o["topic"]?.jsonPrimitive?.contentOrNull))
    }.getOrNull()

    /** A short explanation for a failed send, for the tester. */
    fun failure(code: Int): String = when (code) {
        413 -> "The log is too big to send. Use Save logs under Settings › Help and send the file to help@siansa.app."
        429 -> "Too many reports just now. Please try again in an hour."
        in 500..599 -> "Siansa's report server had a problem. Please try again later."
        else -> "The report couldn't be sent (error $code)."
    }
}
