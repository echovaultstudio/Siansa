package app.siansa.pairing

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URLEncoder

/**
 * Adding the TV app to Siansa Beats from a QR code (issue #1695; the owner, 11 Dec: "scanning it, automatically adds the
 * tv app to beats… needs to be secure though and only work from LAN"). The TV shows a QR code that opens Siansa Beats'
 * own page, `<beats>/add-tv?tv=<tv>:<port>&name=<name>#<key>`, on the phone. The one-time key is after the `#`, which a
 * browser never sends to anyone. Signed in there, Add this TV has Siansa Beats (0.96) make the TV a key of its own and
 * send it to the TV at [PATH], sealed with that one-time key, as the phone's sign-in is ([Pairing]). Siansa Beats lists
 * each TV and can remove it; its own password never leaves it.
 */
object BeatsPairing {
    /** Where the TV takes its key from Siansa Beats. */
    const val PATH = "/beats"

    private val json = Json { ignoreUnknownKeys = true }

    /** What Siansa Beats sends: the TV's key, its id there, and the name it's listed by. */
    @Serializable
    data class Added(val id: String = "", val key: String = "", val name: String = "")

    /** The page on Siansa Beats ([beatsUrl], as saved) the QR code opens, for the TV at [tv] ("192.168.1.20:8123"). */
    fun pageUrl(beatsUrl: String, tv: String, name: String, key: ByteArray): String =
        beatsUrl.trim().trimEnd('/') + "/add-tv?tv=" + URLEncoder.encode(tv, "UTF-8") + "&name=" + URLEncoder.encode(name, "UTF-8") +
            "#" + Pairing.encodeKey(key)

    /** What the TV is listed as on Siansa Beats: "Siansa TV (SHIELD Android TV)". */
    fun tvName(model: String): String = model.trim().takeIf { it.isNotEmpty() }?.let { "Siansa TV ($it)" } ?: "Siansa TV"

    /** The key in [message], or null when it wasn't sealed with this code's [key] or has no key in it. */
    fun open(message: String, key: ByteArray): Added? = Pairing.openText(message, key)?.let { text ->
        runCatching { json.decodeFromString(Added.serializer(), text) }.getOrNull()
    }?.takeIf { it.key.isNotBlank() }
}
