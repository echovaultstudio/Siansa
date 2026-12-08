package app.siansa.net

import app.siansa.data.AppJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

/** A concert as Ticketmaster lists it (issue #1607). */
data class TicketmasterEvent(
    val id: String,
    val name: String,
    /** Who plays, as Ticketmaster names them. */
    val artists: List<String>,
    /** The day there, "2027-03-14". */
    val date: String,
    /** The time there, "20:00", or "" when it isn't set yet. */
    val time: String,
    val venue: String,
    val city: String,
    val country: String,
    /** Its page on Ticketmaster. */
    val link: String?,
)

/** Ticketmaster said no to the key (HTTP 401). */
class TicketmasterKeyException : ApiException("Ticketmaster didn't accept the key")

/** Ticketmaster has had enough questions for now (HTTP 429). */
class TicketmasterBusyException : ApiException("Ticketmaster is asked too often")

/**
 * Ticketmaster's Discovery API (developer.ticketmaster.com; issue #1607): concerts by an artist near a place. Free,
 * with a key of the listener's own (5,000 questions a day). Sent: the key, an artist's name and a place rounded to
 * about 5 km. The key is in the address, where the log hides it ([app.siansa.log.Redactor]).
 */
class TicketmasterApi(private val http: OkHttpClient) {
    /** The music events Ticketmaster finds for [artist] within [km] of a place, the soonest first. */
    suspend fun events(key: String, artist: String, latitude: Double, longitude: Double, km: Int): List<TicketmasterEvent> =
        withContext(Dispatchers.IO) {
            http.newCall(Request.Builder().url(url(key, artist, latitude, longitude, km)).build()).execute().use { response ->
                when {
                    response.code == 401 -> throw TicketmasterKeyException()
                    response.code == 429 -> throw TicketmasterBusyException()
                    !response.isSuccessful -> throw ApiException("Ticketmaster answered HTTP ${response.code}")
                }
                parse(response.body?.string().orEmpty())
            }
        }

    companion object {
        const val BASE = "https://app.ticketmaster.com/discovery/v2/"

        fun url(key: String, artist: String, latitude: Double, longitude: Double, km: Int): String =
            BASE + "events.json?apikey=${URLEncoder.encode(key.trim(), "UTF-8")}&keyword=${URLEncoder.encode(artist, "UTF-8")}" +
                "&classificationName=music&geoPoint=${geohash(latitude, longitude)}&radius=$km&unit=km&sort=date,asc&size=20"

        /**
         * A place as Ticketmaster wants it: a geohash. Five letters, a square about 5 km wide, so the town is sent and
         * no more.
         */
        fun geohash(latitude: Double, longitude: Double, length: Int = 5): String {
            var south = -90.0
            var north = 90.0
            var west = -180.0
            var east = 180.0
            val out = StringBuilder()
            var bits = 0
            var value = 0
            var even = true
            while (out.length < length) {
                if (even) {
                    val mid = (west + east) / 2
                    if (longitude >= mid) { value = value * 2 + 1; west = mid } else { value *= 2; east = mid }
                } else {
                    val mid = (south + north) / 2
                    if (latitude >= mid) { value = value * 2 + 1; south = mid } else { value *= 2; north = mid }
                }
                even = !even
                if (++bits == 5) {
                    out.append(LETTERS[value])
                    bits = 0
                    value = 0
                }
            }
            return out.toString()
        }

        private const val LETTERS = "0123456789bcdefghjkmnpqrstuvwxyz"
        private val DAY = Regex("\\d{4}-\\d{2}-\\d{2}")

        /** The events in an answer that have a day and aren't called off; none when nothing was found. */
        fun parse(json: String): List<TicketmasterEvent> {
            val root = runCatching { AppJson.parseToJsonElement(json).jsonObject }.getOrNull()
                ?: throw ApiException("Ticketmaster sent something unreadable")
            return root.obj("_embedded")?.arr("events").orEmpty().mapNotNull { e ->
                val id = e.str("id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val name = e.str("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val dates = e.obj("dates")
                if (dates?.obj("status")?.str("code")?.lowercase() in CALLED_OFF) return@mapNotNull null
                val start = dates?.obj("start")
                val date = start?.str("localDate")?.takeIf { DAY.matches(it) } ?: return@mapNotNull null
                val inside = e.obj("_embedded")
                val venue = inside?.arr("venues")?.firstOrNull()
                TicketmasterEvent(
                    id = id,
                    name = name,
                    artists = inside?.arr("attractions").orEmpty().mapNotNull { it.str("name")?.takeIf(String::isNotBlank) },
                    date = date,
                    time = start.str("localTime")?.take(5)?.takeIf { Regex("\\d{2}:\\d{2}").matches(it) }.orEmpty(),
                    venue = venue?.str("name").orEmpty(),
                    city = venue?.obj("city")?.str("name").orEmpty(),
                    country = venue?.obj("country")?.str("countryCode").orEmpty(),
                    link = e.str("url")?.takeIf { it.startsWith("https://") },
                )
            }
        }

        private val CALLED_OFF = setOf("cancelled", "canceled")
    }
}
