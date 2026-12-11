package app.siansa.pairing

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URLEncoder
import java.security.SecureRandom

/**
 * Adding the TV app to Siansa Beats from a QR code (issue #1695; the owner, 11 Dec: "scanning it, automatically adds the
 * tv app to beats… needs to be secure though and only work from LAN"). The TV shows a QR code that opens Siansa Beats'
 * own page, `<beats>/add-tv?code=<claim code>&name=<name>#<key>`, on the phone. The one-time key is after the `#`, which
 * a browser never sends to anyone. Signed in there, Add this TV has Siansa Beats (0.96) make the TV a key of its own,
 * sealed with that one-time key as the phone's sign-in is ([Pairing]), and keep it for the TV, which asks for it at
 * [claimPath] while its code shows. Siansa Beats connects to nothing, and the TV needs no server of its own. Siansa
 * Beats lists each TV and can remove it; its own password never leaves it.
 */
object BeatsPairing {
    private const val CODE_BYTES = 16

    private val json = Json { ignoreUnknownKeys = true }

    /** What Siansa Beats sends: the TV's key, its id there, and the name it's listed by. */
    @Serializable
    data class Added(val id: String = "", val key: String = "", val name: String = "")

    /** A new claim code: what the TV asks Siansa Beats for its key by. */
    fun newCode(random: SecureRandom = SecureRandom()): String = Pairing.encodeKey(ByteArray(CODE_BYTES).also { random.nextBytes(it) })

    /** The page on Siansa Beats ([beatsUrl], as saved) the QR code opens, for the TV asking by [code]. */
    fun pageUrl(beatsUrl: String, code: String, name: String, key: ByteArray): String =
        beatsUrl.trim().trimEnd('/') + "/add-tv?code=" + URLEncoder.encode(code, "UTF-8") + "&name=" + URLEncoder.encode(name, "UTF-8") +
            "#" + Pairing.encodeKey(key)

    /** Where the TV says it has its key (POST `{"code"}`): until then Siansa Beats keeps it, and removes it after ten minutes. */
    const val CLAIMED_PATH = "/api/tv/claimed"

    /** The body saying the TV has its key. */
    fun claimedBody(code: String): String = kotlinx.serialization.json.buildJsonObject {
        put("code", kotlinx.serialization.json.JsonPrimitive(code))
    }.toString()

    /** Where the TV asks Siansa Beats for its key: `{"sealed"}` once it's added, `{"waiting": true}` until then. */
    fun claimPath(code: String): String = "/api/tv/claim?code=" + URLEncoder.encode(code, "UTF-8")

    /** What the TV is listed as on Siansa Beats: "Siansa TV (SHIELD Android TV)". */
    fun tvName(model: String): String = model.trim().takeIf { it.isNotEmpty() }?.let { "Siansa TV ($it)" } ?: "Siansa TV"

    /** The key in [message], or null when it wasn't sealed with this code's [key] or has no key in it. */
    fun open(message: String, key: ByteArray): Added? = Pairing.openText(message, key)?.let { text ->
        runCatching { json.decodeFromString(Added.serializer(), text) }.getOrNull()
    }?.takeIf { it.key.isNotBlank() }
}
