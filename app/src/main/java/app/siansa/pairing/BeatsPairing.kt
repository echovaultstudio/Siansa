package app.siansa.pairing

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URLEncoder
import java.security.SecureRandom

/**
 * Adding a TV or a phone to Siansa Beats (issues #1695, #1701; the owner, 11 Dec: "make sure adding the devices over
 * network is 100% secure"). The device makes a key pair for one code ([newKeys], EC P-256; the private half never
 * leaves it) and opens or shows Siansa Beats' own page, `<beats>/add-tv?code=<claim code>&pk=<public key>&name=<name>`.
 * Signed in there, Add has Siansa Beats (0.97) make the device a key of its own, encrypted to that public key (an
 * ephemeral ECDH key, HKDF-SHA256, AES-GCM), and keep it for the device, which asks for it at [claimPath] and opens it
 * with its private key ([open]), then says it has it with the new key itself ([CLAIMED_PATH]). None of what crosses the
 * network is any good to someone listening: not the public key, not the claim code, not the sealed key. The device and
 * the page show the same six digits ([checkNumber]), so a request changed on the way doesn't match. Siansa Beats
 * connects to nothing, and lists each device to remove it.
 */
object BeatsPairing {
    private const val CODE_BYTES = 16
    private const val NONCE_BYTES = 12
    private const val TAG_BITS = 128
    private val KDF_INFO = "siansa-beats-device-key".toByteArray(Charsets.US_ASCII)
    private val b64 = java.util.Base64.getUrlEncoder().withoutPadding()
    private val unb64 = java.util.Base64.getUrlDecoder()

    private val json = Json { ignoreUnknownKeys = true }

    /** What Siansa Beats sends: the TV's key, its id there, and the name it's listed by. */
    @Serializable
    data class Added(val id: String = "", val key: String = "", val name: String = "")

    /** A new claim code: what the TV asks Siansa Beats for its key by. */
    fun newCode(random: SecureRandom = SecureRandom()): String = Pairing.encodeKey(ByteArray(CODE_BYTES).also { random.nextBytes(it) })

    /** A key pair for one code: its private half stays on the device; the public half goes in the code. */
    fun newKeys(): java.security.KeyPair = java.security.KeyPairGenerator.getInstance("EC").apply {
        initialize(java.security.spec.ECGenParameterSpec("secp256r1"))
    }.generateKeyPair()

    /** [publicKey] as the code says it: the uncompressed point (65 bytes), base64url. */
    fun encodePublic(publicKey: java.security.PublicKey): String = b64.encodeToString(point(publicKey as java.security.interfaces.ECPublicKey))

    /** The six digits the device and Siansa Beats' page both show for [publicKey]: "482 913". */
    fun checkNumber(publicKey: java.security.PublicKey): String = checkNumber(point(publicKey as java.security.interfaces.ECPublicKey))

    internal fun checkNumber(raw: ByteArray): String {
        val hash = java.security.MessageDigest.getInstance("SHA-256").digest(raw)
        val number = (((hash[0].toLong() and 0xFF) shl 24) or ((hash[1].toLong() and 0xFF) shl 16) or
            ((hash[2].toLong() and 0xFF) shl 8) or (hash[3].toLong() and 0xFF)) % 1_000_000
        val digits = number.toString().padStart(6, '0')
        return digits.take(3) + " " + digits.drop(3)
    }

    /** The page on Siansa Beats ([beatsUrl], as saved) the code opens, for the device asking by [code]. */
    fun pageUrl(beatsUrl: String, code: String, name: String, publicKey: java.security.PublicKey): String =
        beatsUrl.trim().trimEnd('/') + "/add-tv?code=" + URLEncoder.encode(code, "UTF-8") + "&pk=" + encodePublic(publicKey) +
            "&name=" + URLEncoder.encode(name, "UTF-8")

    /**
     * Where the device says it has its key (POST `{"code"}`, with the new key as Bearer, so only it can): until then
     * Siansa Beats keeps it, and removes it after ten minutes.
     */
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
    fun phonePageUrl(beatsUrl: String, code: String, name: String, publicKey: java.security.PublicKey): String =
        pageUrl(beatsUrl, code, name, publicKey) + "&kind=phone"

    /**
     * Asks Siansa Beats for the key added under [code] every [everyMs], up to [tries] times, and tells it the key arrived
     * (it removes one never confirmed after ten minutes). The key, once Siansa Beats knows it arrived; null when none
     * came. [problem] says what went wrong meanwhile (null when the last ask got an answer). Shared by the TV's QR code
     * and the phone's button (issue #1701).
     */
    suspend fun waitForKey(
        get: suspend (String) -> kotlinx.serialization.json.JsonElement,
        post: suspend (path: String, body: String, key: String) -> kotlinx.serialization.json.JsonElement,
        code: String,
        privateKey: java.security.PrivateKey,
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
                problem("Siansa Beats isn't answering (${e.message}). Check its address, and that it's 0.97 or newer.")
                return@repeat
            }
            problem(null)
            val offered = (answer as? kotlinx.serialization.json.JsonObject)?.takeIf { it["sealed"] != null } ?: return@repeat
            val given = open(offered, privateKey) ?: return@repeat
            // Siansa Beats told first: the key is kept only once it knows (Gitar's review of #1696). The key is given
            // again until then, so a failed telling is tried next round.
            try {
                post(CLAIMED_PATH, claimedBody(code), given.key)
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

    /** What Siansa Beats gave ([answer]: `{"epk", "sealed"}`), opened with [privateKey]; null when it isn't for it. */
    fun open(answer: kotlinx.serialization.json.JsonObject, privateKey: java.security.PrivateKey): Added? = runCatching {
        val epk = (answer["epk"] as kotlinx.serialization.json.JsonPrimitive).content
        val sealed = unb64.decode((answer["sealed"] as kotlinx.serialization.json.JsonPrimitive).content.trimEnd('='))
        val theirs = publicFrom(unb64.decode(epk.trimEnd('=')), (privateKey as java.security.interfaces.ECPrivateKey).params)
        val shared = javax.crypto.KeyAgreement.getInstance("ECDH").apply { init(privateKey); doPhase(theirs, true) }.generateSecret()
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.DECRYPT_MODE, javax.crypto.spec.SecretKeySpec(boxKey(shared), "AES"),
            javax.crypto.spec.GCMParameterSpec(TAG_BITS, sealed.copyOfRange(0, NONCE_BYTES)))
        json.decodeFromString(Added.serializer(), String(cipher.doFinal(sealed.copyOfRange(NONCE_BYTES, sealed.size)), Charsets.UTF_8))
    }.getOrNull()?.takeIf { it.key.isNotBlank() }

    /** HKDF-SHA256 with no salt, as Siansa Beats derives it: the AES key from the ECDH secret. */
    internal fun boxKey(shared: ByteArray): ByteArray {
        fun hmac(key: ByteArray, data: ByteArray) = javax.crypto.Mac.getInstance("HmacSHA256").apply { init(javax.crypto.spec.SecretKeySpec(key, "HmacSHA256")) }.doFinal(data)
        val prk = hmac(ByteArray(32), shared)
        return hmac(prk, KDF_INFO + byteArrayOf(1))
    }

    private fun point(key: java.security.interfaces.ECPublicKey): ByteArray {
        fun fixed(n: java.math.BigInteger) = n.toByteArray().let { b -> if (b.size > 32) b.copyOfRange(b.size - 32, b.size) else ByteArray(32 - b.size) + b }
        return byteArrayOf(4) + fixed(key.w.affineX) + fixed(key.w.affineY)
    }

    private fun publicFrom(raw: ByteArray, params: java.security.spec.ECParameterSpec): java.security.PublicKey {
        require(raw.size == 65 && raw[0] == 4.toByte())
        val w = java.security.spec.ECPoint(java.math.BigInteger(1, raw.copyOfRange(1, 33)), java.math.BigInteger(1, raw.copyOfRange(33, 65)))
        return java.security.KeyFactory.getInstance("EC").generatePublic(java.security.spec.ECPublicKeySpec(w, params))
    }
}
