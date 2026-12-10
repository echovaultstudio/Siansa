package app.siansa.net

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * What the app says about itself to Siansa Beats (its request log, 0.95): its name and version and the phone
 * ("Siansa/1.4.2 (Pixel 8)"), and an id for each request, which the app's own log line has too, so one request can
 * be found on both sides. Only to Siansa Beats' address: the music server is told nothing new.
 */
object BeatsHeaders {
    const val ID = "X-Request-Id"

    /** Whether [url] is at Siansa Beats' address ([beatsUrl]): the same host and port. */
    fun isBeats(beatsUrl: String, url: HttpUrl): Boolean {
        val beats = beatsUrl.trim().takeIf { it.isNotEmpty() }?.toHttpUrlOrNull() ?: return false
        return beats.host == url.host && beats.port == url.port
    }

    /** "Siansa/1.4.2 (Pixel 8)", or "SiansaTV/…" from the TV ([tv]); without a device's name, "Siansa/1.4.2". */
    fun userAgent(version: String, phone: String?, tv: Boolean = false): String {
        // Printable ASCII only, without brackets: OkHttp refuses any other character in a header, so a phone named
        // in Chinese would make every request to Siansa Beats throw (Gitar, #1639).
        val name = phone.orEmpty().map { if (it in ' '..'~' && it != '(' && it != ')') it else ' ' }
            .joinToString("").replace(Regex(" +"), " ").trim()
        val app = if (tv) "SiansaTV" else "Siansa"
        return if (name.isEmpty()) "$app/$version" else "$app/$version ($name)"
    }

    /** A short id for one request: 6 letters and digits, enough to tell a few minutes' requests apart. */
    fun newId(random: kotlin.random.Random = kotlin.random.Random.Default): String =
        (1..6).map { "abcdefghijkmnpqrstuvwxyz23456789"[random.nextInt(32)] }.joinToString("")
}
