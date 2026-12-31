package app.siansa.log

import android.content.Context
import app.siansa.update.VersionNumbers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** Where a report is, as the Siansa server says it ([wire]). */
enum class ReportStatus(val wire: String) {
    RECEIVED("received"), READ("read"), OPEN("open"), FIXED("fixed"), DECLINED("declined");

    /** Nothing more follows: worth telling the person about. */
    val finished: Boolean get() = this == FIXED || this == DECLINED

    companion object {
        /** An answer this app doesn't know yet counts as received. */
        fun of(wire: String?): ReportStatus = entries.firstOrNull { it.wire == wire } ?: RECEIVED
    }
}

/** One report sent from this phone. [news]: it's finished and hasn't been shown yet. [time] is in milliseconds. */
data class MyReport(
    val id: String,
    val kind: ReportKind?,
    val text: String,
    val time: Long,
    val status: ReportStatus,
    val version: String = "",
    val note: String = "",
    val url: String? = null,
    val topic: String? = null,
    val news: Boolean = false,
) {
    /** Where it is, in plain words. [installed] is this app's version: a fix in a newer one says to update. */
    fun statusLine(installed: String): String = when (status) {
        ReportStatus.RECEIVED -> "Received"
        ReportStatus.READ -> "Read, thank you"
        ReportStatus.OPEN -> "Taken up"
        ReportStatus.DECLINED -> "Not planned"
        ReportStatus.FIXED -> when {
            version.isEmpty() -> doneWord
            VersionNumbers.isNewer(version, installed) -> "$doneWord in Siansa $version. Update to get it."
            else -> "$doneWord in Siansa $version"
        }
    }

    /** A bug is fixed; a feature request or feedback is done. */
    private val doneWord: String get() = if (kind == ReportKind.IDEA || kind == ReportKind.FEEDBACK) "Done" else "Fixed"
}

/**
 * The reports sent from this phone and what became of them. The Siansa server knows them by [key], a random one made
 * with the first report: it says nothing about the phone or the person, and nothing is asked before there is one. Kept
 * on this phone only (not in backups: two phones with one key would be one sender).
 */
class MyReports(context: Context, private val http: OkHttpClient) {
    private val prefs by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    private val _list by lazy { MutableStateFlow(parse(prefs.getString(KEY_LIST, null).orEmpty()).orEmpty()) }

    /** The reports as last heard, newest first. */
    val list: StateFlow<List<MyReport>> get() = _list

    /** The name to send with a report; empty when none was given. */
    var name: String
        get() = prefs.getString(KEY_NAME, null).orEmpty()
        set(value) = prefs.edit().putString(KEY_NAME, cleanName(value)).apply()

    /** The email address to be answered at; empty when none was given. */
    var email: String
        get() = prefs.getString(KEY_EMAIL, null).orEmpty()
        set(value) = prefs.edit().putString(KEY_EMAIL, value.trim().take(Report.MAX_EMAIL)).apply()

    /** Whether they asked to use a forum account; the choice is kept until the account is connected. */
    var wantsAccount: Boolean
        get() = prefs.getBoolean(KEY_WANTS_ACCOUNT, false)
        set(value) = prefs.edit().putBoolean(KEY_WANTS_ACCOUNT, value).apply()

    private val _account by lazy { MutableStateFlow(prefs.getString(KEY_ACCOUNT, null).orEmpty()) }

    /** The address of the forum account this phone is connected to, as last heard; empty without one. */
    val account: StateFlow<String> get() = _account

    private val key: String? get() = prefs.getString(KEY_KEY, null)

    /** One at a time: a report sent while everything is being deleted would go with a key that's about to be lost. */
    private val sendOrDelete = Mutex()

    /** Runs [send] with this phone's key, once no deleting is under way, and keeps what they said about themselves for the next report. */
    suspend fun <T> sending(name: String, email: String = "", wantsAccount: Boolean = false, send: suspend (key: String) -> T): T = sendOrDelete.withLock {
        this.name = name
        this.email = email
        this.wantsAccount = wantsAccount
        send(keyForSending())
    }

    /** Whether something may have been sent from here, so there may be something to delete, also while the list can't be loaded. */
    val anySent: Boolean get() = key != null

    /** Seen here, and not yet said to the server. */
    private var unsaid: Set<String>
        get() = prefs.getStringSet(KEY_UNSAID, null).orEmpty().toSet()
        set(value) = prefs.edit().putStringSet(KEY_UNSAID, value).apply()

    /** This phone's key, made now if there is none. */
    @Synchronized
    fun keyForSending(): String = key ?: newKey().also { prefs.edit().putString(KEY_KEY, it).commit() }

    /** The random ID the Siansa server keeps for this phone's reports: a scrambled form of the key, which opens nothing. */
    fun senderId(): String = MessageDigest.getInstance("SHA-256").digest(keyForSending().toByteArray()).joinToString("") { "%02x".format(it) }

    /** Home's look for news: asks the server now and then ([CHECK_EVERY_MS]), whether or not it answered, and never without a report. */
    suspend fun check() {
        if (key == null) return
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(KEY_CHECKED, 0L) in 0..CHECK_EVERY_MS) return
        prefs.edit().putLong(KEY_CHECKED, now).apply()
        refresh()
    }

    /** Asks the server for this phone's reports; whether it answered. True without asking when nothing was ever sent. */
    suspend fun refresh(): Boolean {
        val key = key ?: return true
        saySeen(key)
        val body = ask(Request.Builder().url("${Report.URL}/mine").header(HEADER, key).build()) ?: return false
        val fresh = parse(body) ?: return false
        if (this.key != key) return false  // deleted meanwhile
        prefs.edit().putLong(KEY_CHECKED, System.currentTimeMillis()).apply()
        keep(withoutNews(fresh, unsaid))
        parseAccount(body).let {
            _account.value = it
            prefs.edit().putString(KEY_ACCOUNT, it).apply()
        }
        AppLog.d("Report", "Reports: ${fresh.size}, ${fresh.count { it.news }} with news")
        return true
    }

    /** [shown] have been seen: they aren't news any more, here at once, and on the server now or with the next look. */
    suspend fun seen(shown: List<MyReport>) {
        val key = key ?: return
        val ids = shown.filter { it.news }.map { it.id }.toSet()
        if (ids.isEmpty()) return
        unsaid = unsaid + ids
        keep(withoutNews(_list.value, ids))
        saySeen(key)
    }

    private suspend fun saySeen(key: String) {
        val ids = unsaid
        if (ids.isEmpty()) return
        val json = JsonObject(mapOf("ids" to JsonArray(ids.map { JsonPrimitive(it) }))).toString()
        ask(Request.Builder().url("${Report.URL}/seen").header(HEADER, key).post(json.toRequestBody(JSON)).build()) ?: return
        unsaid = unsaid - ids
    }

    private fun withoutNews(reports: List<MyReport>, ids: Set<String>) = reports.map { if (it.id in ids) it.copy(news = false) else it }

    private fun keep(reports: List<MyReport>) {
        _list.value = reports
        prefs.edit().putString(KEY_LIST, format(reports)).apply()
    }

    /**
     * Deletes everything sent from this phone on the server, then the key and the list here; false when it didn't answer.
     * Finishes also when the page that asked is left: the server's half alone would leave the rest on the phone.
     */
    suspend fun deleteAll(): Boolean = withContext(NonCancellable) { sendOrDelete.withLock { deleteNow() } }

    private suspend fun deleteNow(): Boolean {
        val key = key ?: return true
        ask(Request.Builder().url("${Report.URL}/forget").header(HEADER, key).post(ByteArray(0).toRequestBody()).build()) ?: return false
        prefs.edit().clear().apply()
        _list.value = emptyList()
        _account.value = ""
        AppLog.i("Report", "Reports sent from this phone deleted")
        return true
    }

    /** A report was sent: the next look asks the server again. */
    fun sent() = prefs.edit().remove(KEY_CHECKED).apply()

    private suspend fun ask(request: Request): String? = withContext(Dispatchers.IO) {
        runCatching {
            http.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.body?.string().orEmpty()
                else null.also { AppLog.d("Report", "Reports: HTTP ${response.code}") }
            }
        }.onFailure { AppLog.d("Report", "Reports: no answer (${it.message})") }.getOrNull()
    }

    companion object {
        const val PREFS = "my_reports"
        const val HEADER = "X-Reporter"
        const val MAX_NAME = 40
        /** How often Home asks for news, once something was sent. */
        const val CHECK_EVERY_MS = 6 * 60 * 60_000L
        private const val KEY_KEY = "key"
        private const val KEY_NAME = "name"
        private const val KEY_EMAIL = "email"
        private const val KEY_WANTS_ACCOUNT = "wants_account"
        private const val KEY_ACCOUNT = "account"
        private const val KEY_LIST = "list"
        private const val KEY_UNSAID = "unsaid"
        private const val KEY_CHECKED = "checked"
        private const val KEY_BYTES = 32
        private val JSON = "application/json".toMediaType()

        fun newKey(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(KEY_BYTES).also { SecureRandom().nextBytes(it) })

        /** One line, no more than [MAX_NAME] characters. */
        fun cleanName(name: String): String = name.trim().replace(Regex("\\s+"), " ").take(MAX_NAME).trim()

        /** The address of the connected forum account in the server's answer; empty without one, or from an older server. */
        fun parseAccount(body: String): String =
            runCatching { (Json.parseToJsonElement(body).jsonObject["account"] as? JsonPrimitive)?.contentOrNull }.getOrNull().orEmpty()

        /** The server's list; null when it can't be read. */
        fun parse(body: String): List<MyReport>? = runCatching {
            (Json.parseToJsonElement(body).jsonObject["reports"] as JsonArray).mapNotNull { item ->
                val o = item.jsonObject
                fun words(name: String) = (o[name] as? JsonPrimitive)?.contentOrNull.orEmpty()
                val id = words("id").ifBlank { return@mapNotNull null }
                val status = ReportStatus.of(words("status"))
                MyReport(
                    id = id,
                    kind = ReportKind.entries.firstOrNull { it.wire == words("kind") },
                    text = words("text"),
                    time = (o["time"]?.jsonPrimitive?.longOrNull ?: 0L) * 1000,
                    status = status,
                    version = words("version"),
                    note = words("note"),
                    url = words("url").takeIf { it.startsWith("https://github.com/") },
                    topic = Report.topic(words("topic")),
                    news = status.finished && o["news"]?.jsonPrimitive?.booleanOrNull == true,
                )
            }
        }.getOrNull()

        /** [reports] as the server writes them, so what's kept is read back by [parse]. */
        fun format(reports: List<MyReport>): String = JsonObject(mapOf("reports" to JsonArray(reports.map { r ->
            JsonObject(
                mapOf(
                    "id" to JsonPrimitive(r.id), "kind" to JsonPrimitive(r.kind?.wire.orEmpty()), "text" to JsonPrimitive(r.text),
                    "time" to JsonPrimitive(r.time / 1000), "status" to JsonPrimitive(r.status.wire), "version" to JsonPrimitive(r.version),
                    "note" to JsonPrimitive(r.note), "url" to (r.url?.let { JsonPrimitive(it) } ?: JsonNull),
                    "topic" to (r.topic?.let { JsonPrimitive(it) } ?: JsonNull), "news" to JsonPrimitive(r.news),
                ),
            )
        }))).toString()
    }
}
