package app.siansa.pairing

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import app.siansa.AppGraph
import app.siansa.data.AppSettings
import app.siansa.data.UserEntry
import app.siansa.log.AppLog
import app.siansa.net.LanAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * The phone's side of setting up the TV app (issues #860, #1710): a `siansa://pair` link, opened from the page the TV's
 * QR code shows, brings up Set up your TV ([app.siansa.ui.TvSetupSheet]), where every server and user on this phone,
 * their libraries and the services are switched on or off. Nothing leaves the phone until Set up TV is tapped; then
 * what's picked goes to the TV, sealed with the key from the QR code, and only to a TV on the home network.
 *
 * Any web page or app can open such a link with an address and a key of its own, and nothing in it tells the two apart.
 * So everything starts switched off, this phone's own address is refused (another app could be listening there), and
 * the answer is used only for what was switched on ([answerFor]).
 */
object PhonePairing {
    private val pending_ = MutableStateFlow<Pairing.Link?>(null)

    /** The TV waiting to be set up from this phone, while Set up your TV shows. */
    val pending: StateFlow<Pairing.Link?> = pending_.asStateFlow()

    fun isPairing(intent: Intent?): Boolean =
        intent?.data?.let { it.scheme == Pairing.SCHEME && it.host == Pairing.HOST } == true

    /** Handles [intent] when it's a pairing link (Set up your TV comes up); does nothing otherwise. */
    fun handle(activity: Activity, graph: AppGraph, intent: Intent?, ownAddress: (Long) -> Boolean = LanAddress::own) {
        if (!isPairing(intent)) return
        val raw = intent?.data?.toString()
        // Once only: coming back to the app mustn't ask again.
        intent?.data = null
        val link = Pairing.parse(raw)
        if (link == null || LanAddress.ipv4(link.host)?.let(ownAddress) != false) {
            AppLog.w("Pairing", "A pairing link that isn't for a TV on the home network was ignored")
            Toast.makeText(activity, "This code isn't from a Siansa TV on your home network.", Toast.LENGTH_LONG).show()
            return
        }
        if (!graph.settings.current.navidromeReady) {
            Toast.makeText(activity, "Sign in to your music server on this phone first.", Toast.LENGTH_LONG).show()
            return
        }
        AppLog.i("Pairing", "Set up your TV: the TV at ${link.host}")
        pending_.value = link
    }

    /** Set up your TV closed, sent or not. */
    fun done() {
        pending_.value = null
    }

    /**
     * What goes to the TV: each server in [picked] (a user's id and the libraries ticked; none ticked is all of them)
     * with its own login and its own services in [parts], from [settingsOf]. The phone's user in use is the TV's when
     * picked, else the first; [shown] are those whose music shows with it on the phone.
     */
    fun setupOf(
        users: List<UserEntry>,
        picked: Map<Int, Set<String>>,
        parts: Set<Pairing.Part>,
        active: Int,
        shown: Set<Int>,
        settingsOf: (Int) -> AppSettings,
    ): Pairing.Setup? {
        val chosen = users.filter { it.id in picked && it.connected }
        if (chosen.isEmpty()) return null
        val inUse = chosen.firstOrNull { it.id == active } ?: chosen.first()
        return Pairing.Setup(
            servers = chosen.map { u ->
                val login = Pairing.Login.of(settingsOf(u.id), withServices = true)
                Pairing.Server(
                    login = login.copy(services = login.services?.only(parts)),
                    name = u.serverName.orEmpty(),
                    libraries = picked[u.id].orEmpty(),
                    inUse = u.id == inUse.id,
                    shown = u.id == inUse.id || u.id in shown,
                )
            },
            beats = Pairing.Part.BEATS in parts,
        )
    }

    /** How the TV got onto Siansa Beats after its setup: added by this phone, its page opened instead, or not asked. */
    enum class BeatsAdd { ADDED, PAGE, NONE }

    /**
     * The request for this phone to add the TV to Siansa Beats with its own key (Siansa Beats 0.98; it should connect automatically), as `POST /api/tv/add`'s body: the TV's claim code, public key and name from its
     * sealed [reply]. Null when there's nothing to add, this phone has no key of its own for Siansa Beats ([phoneKey]),
     * or the TV is to be added to another Siansa Beats than this phone's ([phoneBeatsUrl]).
     */
    fun beatsAddBody(reply: Pairing.Reply, phoneBeatsUrl: String, phoneKey: String): String? {
        if (reply.beatsCode.isBlank() || reply.beatsPublicKey.isBlank() || phoneKey.isBlank()) return null
        if (sameBeats(reply.beatsPage.substringBefore("/add-tv"), phoneBeatsUrl).not()) return null
        return kotlinx.serialization.json.buildJsonObject {
            put("code", kotlinx.serialization.json.JsonPrimitive(reply.beatsCode))
            put("pk", kotlinx.serialization.json.JsonPrimitive(reply.beatsPublicKey))
            put("name", kotlinx.serialization.json.JsonPrimitive(reply.beatsName))
            put("kind", kotlinx.serialization.json.JsonPrimitive("tv"))
        }.toString()
    }

    /** Whether two Siansa Beats addresses are the same one, written with or without `http://` and a last `/`. */
    internal fun sameBeats(a: String, b: String): Boolean {
        fun clean(s: String) = s.trim().trimEnd('/').substringAfter("://").lowercase()
        return a.isNotBlank() && clean(a) == clean(b)
    }

    /**
     * Adds the TV to Siansa Beats after its setup: with this phone's own key when it can ([beatsAddBody]), else by
     * opening Siansa Beats' Add this TV page ([openPage]), as before Siansa Beats 0.98.
     */
    suspend fun addTvToBeats(graph: AppGraph, reply: Pairing.Reply, openPage: (String) -> Unit): BeatsAdd {
        val s = graph.settings.current
        return addTvToBeats(reply, s.beatsUrl, s.beatsKey, post = { path, body, key -> graph.beats.postWithKey(path, body, key) }) { page ->
            withContext(Dispatchers.Main) { openPage(page) }
        }
    }

    /** [addTvToBeats] with the request to Siansa Beats ([post]) and the page's opening ([openPage]) given, for tests. */
    internal suspend fun addTvToBeats(
        reply: Pairing.Reply,
        phoneBeatsUrl: String,
        phoneKey: String,
        post: suspend (path: String, body: String, key: String) -> Unit,
        openPage: suspend (String) -> Unit,
    ): BeatsAdd {
        if (reply.beatsPage.isBlank()) return BeatsAdd.NONE
        val body = beatsAddBody(reply, phoneBeatsUrl, phoneKey)
        if (body != null) {
            try {
                post(TV_ADD_PATH, body, phoneKey)
                AppLog.i("Pairing", "This phone added the TV to Siansa Beats with its own key")
                return BeatsAdd.ADDED
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: app.siansa.net.ApiException) {
                // Added already: it picks its key up all the same.
                if (e.code == 409) return BeatsAdd.ADDED
                AppLog.w("Pairing", "Siansa Beats didn't take the TV from this phone (${e.code}: ${e.message}); opening its page instead")
            } catch (e: Exception) {
                AppLog.w("Pairing", "Couldn't reach Siansa Beats to add the TV (${e.message}); opening its page instead")
            }
        } else {
            AppLog.i("Pairing", "This phone can't add the TV to Siansa Beats itself (no key of its own, or another Siansa Beats): opening its page")
        }
        openPage(reply.beatsPage)
        return BeatsAdd.PAGE
    }

    /** Where a phone adds a TV it set up (Siansa Beats 0.98). */
    const val TV_ADD_PATH = "/api/tv/add"

    /**
     * What of [reply] is used: Siansa Beats' part only when it was switched on in [setup]. Otherwise whoever answered
     * could have itself added there, or open a page on this phone, without being asked to.
     */
    internal fun answerFor(setup: Pairing.Setup, reply: Pairing.Reply): Pairing.Reply = if (setup.beats) reply else Pairing.Reply()

    /** Whether [page], from the TV's answer, is a web page: anything else could start another app. */
    internal fun isWebPage(page: String): Boolean =
        page.startsWith("http://", ignoreCase = true) || page.startsWith("https://", ignoreCase = true)

    /**
     * Sends [setup] to the TV; the TV's sealed answer once it has put it in place, or null when it couldn't be reached,
     * couldn't sign in with it (the TV says why) or didn't answer as that TV.
     */
    fun send(http: OkHttpClient, link: Pairing.Link, setup: Pairing.Setup): Pairing.Reply? {
        // The TV answers once it has signed in with the setup (asking the server first), so give it time.
        val client = http.newBuilder().connectTimeout(5, TimeUnit.SECONDS).readTimeout(45, TimeUnit.SECONDS).build()
        val request = Request.Builder()
            .url("http://${link.tv}${Pairing.PATH}")
            .post(Pairing.sealSetup(setup, link.key).toRequestBody("text/plain".toMediaType()))
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                AppLog.i("Pairing", "The TV at ${link.tv} answered ${response.code}")
                if (!response.isSuccessful) return null
                // Sealed with the code's key: only that TV could have written it.
                Pairing.openReply(response.body?.string().orEmpty(), link.key)?.let { answerFor(setup, it) }
                    ?: null.also { AppLog.w("Pairing", "The TV's answer wasn't sealed with its code") }
            }
        } catch (e: Exception) {
            AppLog.w("Pairing", "Couldn't reach the TV at ${link.tv}: ${e.javaClass.simpleName}: ${e.message}")
            null
        }
    }
}
