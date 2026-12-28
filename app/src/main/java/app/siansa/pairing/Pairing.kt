package app.siansa.pairing

import app.siansa.data.AiProvider
import app.siansa.data.AppSettings
import app.siansa.net.LanAddress
import app.siansa.net.SourceKind
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Signing in the TV app from the phone (issue #860). The TV shows a QR code with its address on the home network and
 * a one-time key; the phone's Siansa sends it the servers, logins, libraries and services picked there ([Setup], issue
 * #1710), sealed with that key (AES-GCM), so nothing on the network can read or change it, and the TV answers sealed the
 * same way ([Reply]). The key only ever travels in the QR code, on screen.
 *
 * The QR code opens a small page on the TV, `http://<tv>:<port>/#<key>`, in the phone's browser. The key is after the
 * `#`, which browsers never send, and the page's button opens `siansa://pair?tv=<tv>:<port>&k=<key>` in the app.
 */
object Pairing {
    const val SCHEME = "siansa"
    const val HOST = "pair"
    /** Where the TV takes the sealed login. */
    const val PATH = "/pair"
    private const val KEY_BYTES = 32
    private const val NONCE_BYTES = 12
    private const val TAG_BITS = 128

    private val json = Json { ignoreUnknownKeys = true }
    private val b64 = Base64.getUrlEncoder().withoutPadding()
    private val unb64 = Base64.getUrlDecoder()

    /**
     * The server and login a phone sends; only what the TV needs to play from it, and, when the phone's owner ticks it,
     * the phone's other services too ([services]).
     */
    @Serializable
    data class Login(
        val source: String = SourceKind.OPENSUBSONIC.name,
        val url: String,
        val user: String = "",
        val password: String = "",
        /** The account has no password ([AppSettings.navidromeNoPassword]); false from an older phone. */
        val noPassword: Boolean = false,
        val apiKey: String = "",
        val proxyUser: String = "",
        val proxyPassword: String = "",
        val services: Services? = null,
    ) {
        /** [settings] with this login in them, and the services that came with it. */
        fun into(settings: AppSettings): AppSettings = settings.copy(
            sourceKind = SourceKind.parse(source),
            navidromeUrl = url,
            navidromeUser = user,
            navidromePassword = password,
            navidromeNoPassword = noPassword,
            navidromeApiKey = apiKey,
            proxyUser = proxyUser,
            proxyPassword = proxyPassword,
        ).let { services?.into(it) ?: it }

        companion object {
            fun of(s: AppSettings, withServices: Boolean = false) = Login(
                source = s.sourceKind.name,
                url = s.navidromeUrl,
                user = s.navidromeUser,
                password = s.navidromePassword,
                noPassword = s.navidromeNoPassword,
                apiKey = s.navidromeApiKey,
                proxyUser = s.proxyUser,
                proxyPassword = s.proxyPassword,
                services = if (withServices) Services.of(s) else null,
            )
        }
    }

    /**
     * The phone's other services, sent with the login when asked (issue #860): AudioMuse, the AI service, Audiobookshelf
     * and scrobbling (Navidrome's, Last.fm and ListenBrainz). Only those set up on the phone are sent; on the TV each
     * one sent replaces its own, and the rest stay as they were.
     */
    @Serializable
    data class Services(
        val audioMuseUrl: String = "",
        val audioMuseToken: String = "",
        val audioMuseUser: String = "",
        val audioMusePassword: String = "",
        val audioMuseServer: String = "",
        val aiProvider: String = "",
        val aiKey: String = "",
        val aiModel: String = "",
        val aiAddress: String = "",
        val aiTitles: Boolean = true,
        val audiobookshelfUrl: String = "",
        val audiobookshelfToken: String = "",
        val audiobookshelfUser: String = "",
        val audiobookshelfPassword: String = "",
        val scrobbleNavidrome: Boolean = true,
        val scrobblePercent: Int = 50,
        val lastFmApiKey: String = "",
        val lastFmSecret: String = "",
        val lastFmUser: String = "",
        val lastFmSession: String = "",
        val listenBrainzUrl: String = "",
        val listenBrainzToken: String = "",
        /**
         * Siansa Beats' address, never its key (issue #1695): the TV is then added to Siansa Beats from its own QR code
         * (Settings › Scrobbling), with a key of its own.
         */
        val beatsUrl: String = "",
    ) {
        /** Which services these hold (each one set up on the phone it came from). */
        val parts: Set<Part>
            get() = buildSet {
                if (audioMuseUrl.isNotBlank()) add(Part.AUDIOMUSE)
                if (aiProvider.isNotBlank()) add(Part.AI)
                if (audiobookshelfUrl.isNotBlank()) add(Part.BOOKS)
                if (lastFmSession.isNotBlank()) add(Part.LASTFM)
                if (listenBrainzToken.isNotBlank()) add(Part.LISTENBRAINZ)
                if (beatsUrl.isNotBlank()) add(Part.BEATS)
            }

        /**
         * Only the services in [keep], the rest left out as if the phone had none of them (issue #1710): what isn't
         * picked on the phone never leaves it.
         */
        fun only(keep: Set<Part>): Services = copy(
            audioMuseUrl = if (Part.AUDIOMUSE in keep) audioMuseUrl else "",
            audioMuseToken = if (Part.AUDIOMUSE in keep) audioMuseToken else "",
            audioMuseUser = if (Part.AUDIOMUSE in keep) audioMuseUser else "",
            audioMusePassword = if (Part.AUDIOMUSE in keep) audioMusePassword else "",
            audioMuseServer = if (Part.AUDIOMUSE in keep) audioMuseServer else "",
            aiProvider = if (Part.AI in keep) aiProvider else "",
            aiKey = if (Part.AI in keep) aiKey else "",
            aiModel = if (Part.AI in keep) aiModel else "",
            aiAddress = if (Part.AI in keep) aiAddress else "",
            audiobookshelfUrl = if (Part.BOOKS in keep) audiobookshelfUrl else "",
            audiobookshelfToken = if (Part.BOOKS in keep) audiobookshelfToken else "",
            audiobookshelfUser = if (Part.BOOKS in keep) audiobookshelfUser else "",
            audiobookshelfPassword = if (Part.BOOKS in keep) audiobookshelfPassword else "",
            lastFmApiKey = if (Part.LASTFM in keep) lastFmApiKey else "",
            lastFmSecret = if (Part.LASTFM in keep) lastFmSecret else "",
            lastFmUser = if (Part.LASTFM in keep) lastFmUser else "",
            lastFmSession = if (Part.LASTFM in keep) lastFmSession else "",
            listenBrainzUrl = if (Part.LISTENBRAINZ in keep) listenBrainzUrl else "",
            listenBrainzToken = if (Part.LISTENBRAINZ in keep) listenBrainzToken else "",
            beatsUrl = if (Part.BEATS in keep) beatsUrl else "",
        )

        /** The services' names, as the phone lists what it would send ("AudioMuse, Last.fm"). */
        val names: List<String>
            get() = listOfNotNull(
                "AudioMuse-AI".takeIf { audioMuseUrl.isNotBlank() },
                "the AI service".takeIf { aiProvider.isNotBlank() },
                "Audiobookshelf".takeIf { audiobookshelfUrl.isNotBlank() },
                "Last.fm".takeIf { lastFmSession.isNotBlank() },
                "ListenBrainz".takeIf { listenBrainzToken.isNotBlank() },
                "Siansa Beats' address".takeIf { beatsUrl.isNotBlank() },
            )

        fun into(s: AppSettings): AppSettings {
            var out = s.copy(scrobbleNavidrome = scrobbleNavidrome, scrobblePercent = scrobblePercent)
            if (audioMuseUrl.isNotBlank()) {
                out = out.copy(
                    audioMuseUrl = audioMuseUrl, audioMuseToken = audioMuseToken, audioMuseUser = audioMuseUser,
                    audioMusePassword = audioMusePassword, audioMuseServer = audioMuseServer,
                )
            }
            if (aiProvider.isNotBlank()) {
                out = out.copy(
                    aiProvider = AiProvider.parse(aiProvider), aiKey = aiKey, aiModel = aiModel.ifBlank { out.aiModel },
                    aiAddress = aiAddress, aiTitles = aiTitles,
                )
            }
            if (audiobookshelfUrl.isNotBlank()) {
                out = out.copy(
                    audiobookshelfUrl = audiobookshelfUrl, audiobookshelfToken = audiobookshelfToken,
                    audiobookshelfUser = audiobookshelfUser, audiobookshelfPassword = audiobookshelfPassword,
                )
            }
            if (lastFmSession.isNotBlank()) {
                out = out.copy(lastFmEnabled = true, lastFmApiKey = lastFmApiKey, lastFmSecret = lastFmSecret, lastFmUser = lastFmUser, lastFmSession = lastFmSession)
            }
            if (listenBrainzToken.isNotBlank()) {
                out = out.copy(listenBrainzEnabled = true, listenBrainzUrl = listenBrainzUrl, listenBrainzToken = listenBrainzToken)
            }
            // Only where the TV has none: a Siansa Beats it already reaches keeps its address and key.
            if (beatsUrl.isNotBlank() && out.beatsUrl.isBlank()) out = out.copy(beatsUrl = beatsUrl)
            return out
        }

        companion object {
            fun of(s: AppSettings): Services {
                val ai = s.aiKey.isNotBlank() || s.aiAddress.isNotBlank()
                return Services(
                    audioMuseUrl = s.audioMuseUrl, audioMuseToken = s.audioMuseToken, audioMuseUser = s.audioMuseUser,
                    audioMusePassword = s.audioMusePassword, audioMuseServer = s.audioMuseServer,
                    aiProvider = if (ai) s.aiProvider.name else "",
                    aiKey = if (ai) s.aiKey else "", aiModel = if (ai) s.aiModel else "", aiAddress = if (ai) s.aiAddress else "",
                    aiTitles = s.aiTitles,
                    audiobookshelfUrl = s.audiobookshelfUrl, audiobookshelfToken = s.audiobookshelfToken,
                    audiobookshelfUser = s.audiobookshelfUser, audiobookshelfPassword = s.audiobookshelfPassword,
                    scrobbleNavidrome = s.scrobbleNavidrome, scrobblePercent = s.scrobblePercent,
                    // Only a scrobbling service that's switched on and signed in goes.
                    lastFmApiKey = if (s.lastFmReady) s.lastFmApiKey else "", lastFmSecret = if (s.lastFmReady) s.lastFmSecret else "",
                    lastFmUser = if (s.lastFmReady) s.lastFmUser else "", lastFmSession = if (s.lastFmReady) s.lastFmSession else "",
                    listenBrainzUrl = if (s.listenBrainzReady) s.listenBrainzUrl else "",
                    listenBrainzToken = if (s.listenBrainzReady) s.listenBrainzToken else "",
                    beatsUrl = s.beatsUrl,
                )
            }
        }
    }

    /** A service the phone can set up on the TV, a switch each on the phone (issue #1710). */
    enum class Part(val label: String) {
        AUDIOMUSE("AudioMuse-AI"), AI("AI service"), BOOKS("Audiobookshelf"), LASTFM("Last.fm"),
        LISTENBRAINZ("ListenBrainz / Koito"), BEATS("Siansa Beats"),
    }

    /**
     * One server or user the phone sends (issue #1710): its login (with the services picked, from that user's own
     * settings on the phone), the name the phone gives it, the libraries ticked (none: all of them), whether it's the
     * one to use, and whether its music shows with the one in use, as on the phone.
     */
    @Serializable
    data class Server(
        val login: Login,
        val name: String = "",
        val libraries: Set<String> = emptySet(),
        val inUse: Boolean = false,
        val shown: Boolean = false,
    )

    /**
     * Everything one scan of the TV's code sets up (issue #1710): the servers and users picked on the phone, each with
     * its libraries and services, and whether the TV is to be added to Siansa Beats (the phone then opens Siansa
     * Beats' Add this TV page for it, with [Reply]'s address).
     */
    @Serializable
    data class Setup(val servers: List<Server>, val beats: Boolean = false) {
        /** The server to use on the TV: the one marked so, or else the first. */
        val inUse: Server get() = servers.firstOrNull { it.inUse } ?: servers.first()
    }

    /**
     * The TV's answer to a [Setup], sealed with the same key so the phone knows it's from that TV: when it's to be added
     * to Siansa Beats, its claim code, public key and name there, for the phone to add it with its own key (Siansa
     * Beats 0.98), and Siansa Beats' page for adding it by hand with the six digits that page shows, if that can't be;
     * blank otherwise.
     */
    @Serializable
    data class Reply(
        val beatsPage: String = "",
        val check: String = "",
        val beatsCode: String = "",
        val beatsPublicKey: String = "",
        val beatsName: String = "",
    )

    /** The most servers one setup takes: more is no phone's. */
    const val MAX_SERVERS = 16

    /** [setup] sealed with [key], as [seal]. */
    fun sealSetup(setup: Setup, key: ByteArray, random: SecureRandom = SecureRandom()): String =
        sealText(json.encodeToString(Setup.serializer(), setup), key, random)

    /**
     * The setup in [message], or null when it wasn't sealed with [key], was changed on the way or holds no server.
     * A plain [Login] from a phone with an older Siansa is taken as a setup of that one server.
     */
    fun openSetup(message: String, key: ByteArray): Setup? {
        val text = openText(message, key) ?: return null
        val setup = runCatching { json.decodeFromString(Setup.serializer(), text) }.getOrNull()
            ?: runCatching { json.decodeFromString(Login.serializer(), text) }.getOrNull()?.let { Setup(listOf(Server(it, inUse = true))) }
            ?: return null
        return setup.takeIf { s -> s.servers.isNotEmpty() && s.servers.size <= MAX_SERVERS && s.servers.all { it.login.url.isNotBlank() } }
    }

    fun sealReply(reply: Reply, key: ByteArray, random: SecureRandom = SecureRandom()): String =
        sealText(json.encodeToString(Reply.serializer(), reply), key, random)

    /** The TV's answer in [message], or null when it isn't sealed with [key] (not from that TV). */
    fun openReply(message: String, key: ByteArray): Reply? = openText(message, key)?.let { text ->
        runCatching { json.decodeFromString(Reply.serializer(), text) }.getOrNull()
    }

    /** What a pairing link says: the TV's address ("192.168.1.20:8123") and the key. */
    data class Link(val tv: String, val key: ByteArray) {
        val host: String get() = tv.substringBeforeLast(':')
        val port: Int? get() = tv.substringAfterLast(':', "").toIntOrNull()
        override fun equals(other: Any?) = other is Link && other.tv == tv && other.key.contentEquals(key)
        override fun hashCode() = tv.hashCode() * 31 + key.contentHashCode()
    }

    fun newKey(random: SecureRandom = SecureRandom()): ByteArray = ByteArray(KEY_BYTES).also { random.nextBytes(it) }

    fun encodeKey(key: ByteArray): String = b64.encodeToString(key)

    /** The page the QR code opens on the TV: the key after the `#`, so the browser keeps it to itself. */
    fun pageUrl(address: String, port: Int, key: ByteArray): String = "http://$address:$port/#${encodeKey(key)}"

    /** The link that opens the phone's Siansa. */
    fun appLink(tv: String, key: ByteArray): String =
        "$SCHEME://$HOST?tv=${URLEncoder.encode(tv, "UTF-8")}&k=${encodeKey(key)}"

    /**
     * Reads a pairing link, or null when it isn't one or points anywhere but a home-network address: a QR code from
     * somewhere else mustn't be able to collect a login.
     */
    fun parse(link: String?): Link? {
        val uri = runCatching { URI(link ?: return null) }.getOrNull() ?: return null
        if (uri.scheme != SCHEME || uri.host != HOST) return null
        val params = uri.rawQuery.orEmpty().split('&').mapNotNull { part ->
            val name = part.substringBefore('=', "")
            if (name.isEmpty()) null else name to URLDecoder.decode(part.substringAfter('='), "UTF-8")
        }.toMap()
        val tv = params["tv"]?.trim().orEmpty()
        val key = runCatching { unb64.decode(params["k"].orEmpty()) }.getOrNull() ?: return null
        if (key.size != KEY_BYTES) return null
        val port = tv.substringAfterLast(':', "").toIntOrNull() ?: return null
        if (port !in 1..65535) return null
        val ip = LanAddress.ipv4(tv.substringBeforeLast(':')) ?: return null
        if (!LanAddress.usableAddress(ip) || !LanAddress.private(ip)) return null
        return Link("${LanAddress.text(ip)}:$port", key)
    }

    /** [login] sealed with [key]: nonce then ciphertext, as base64. */
    fun seal(login: Login, key: ByteArray, random: SecureRandom = SecureRandom()): String =
        sealText(json.encodeToString(Login.serializer(), login), key, random)

    /** The login in [message], or null when it wasn't sealed with [key] (or was changed on the way). */
    fun open(message: String, key: ByteArray): Login? = openText(message, key)?.let { text ->
        runCatching { json.decodeFromString(Login.serializer(), text) }.getOrNull()
    }?.takeIf { it.url.isNotBlank() }

    /** [text] sealed with [key] (AES-GCM): the nonce then the ciphertext, as base64url without padding. */
    fun sealText(text: String, key: ByteArray, random: SecureRandom = SecureRandom()): String {
        val nonce = ByteArray(NONCE_BYTES).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
        return b64.encodeToString(nonce + cipher.doFinal(text.toByteArray(Charsets.UTF_8)))
    }

    /**
     * The text in [message], or null when it wasn't sealed with [key] or was changed on the way. Siansa Beats seals a
     * TV's key the same way (issue #1695), so padding is taken either way.
     */
    fun openText(message: String, key: ByteArray): String? = runCatching {
        val bytes = unb64.decode(message.trim().trimEnd('='))
        if (bytes.size <= NONCE_BYTES) return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, bytes.copyOfRange(0, NONCE_BYTES)))
        String(cipher.doFinal(bytes.copyOfRange(NONCE_BYTES, bytes.size)), Charsets.UTF_8)
    }.getOrNull()
}
