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

    /** What a phone is listed as on Siansa Beats (issue #1701): "Siansa (Pixel 8)". */
    fun phoneName(model: String): String = model.trim().takeIf { it.isNotEmpty() }?.let { "Siansa ($it)" } ?: "Siansa"

    /**
     * The page's address for a phone (issue #1701): as a TV's, with `kind=phone` so Siansa Beats says "this phone". The
     * phone opens it in its own browser; nothing is scanned.
     */
    fun phonePageUrl(beatsUrl: String, code: String, name: String, key: ByteArray): String =
        pageUrl(beatsUrl, code, name, key).replaceFirst("#", "&kind=phone#")

    /**
     * Asks Siansa Beats for the key added under [code] every [everyMs], up to [tries] times, and tells it the key arrived
     * (it removes one never confirmed after ten minutes). The key, once Siansa Beats knows it arrived; null when none
     * came. [problem] says what went wrong meanwhile (null when the last ask got an answer). Shared by the TV's QR code
     * and the phone's button (issue #1701).
     */
    suspend fun waitForKey(
        get: suspend (String) -> kotlinx.serialization.json.JsonElement,
        post: suspend (String, String) -> kotlinx.serialization.json.JsonElement,
        code: String,
        key: ByteArray,
        everyMs: Long = CLAIM_EVERY_MS,
        tries: Int = CLAIM_TRIES,
        problem: (String?) -> Unit = {},
    ): Added? {
        repeat(tries) {
            kotlinx.coroutines.delay(everyMs)
            val answer = try {
                get(claimPath(code))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                problem("Siansa Beats isn't answering (${e.message}). Check its address, and that it's 0.96 or newer.")
                return@repeat
            }
            problem(null)
            val sealed = ((answer as? kotlinx.serialization.json.JsonObject)?.get("sealed") as? kotlinx.serialization.json.JsonPrimitive)?.content
                ?: return@repeat
            val given = open(sealed, key) ?: return@repeat
            // Siansa Beats told first: the key is kept only once it knows (Gitar's review of #1696). The key is given
            // again until then, so a failed telling is tried next round.
            try {
                post(CLAIMED_PATH, claimedBody(code))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                problem("Siansa Beats wasn't told the key arrived (${e.message}): trying again.")
                return@repeat
            }
            return given
        }
        return null
    }

    /** How often the key is asked for, and for how long in all: Siansa Beats keeps it ten minutes. */
    const val CLAIM_EVERY_MS = 3_000L
    const val CLAIM_TRIES = 200

    /** The key in [message], or null when it wasn't sealed with this code's [key] or has no key in it. */
    fun open(message: String, key: ByteArray): Added? = Pairing.openText(message, key)?.let { text ->
        runCatching { json.decodeFromString(Added.serializer(), text) }.getOrNull()
    }?.takeIf { it.key.isNotBlank() }
}
