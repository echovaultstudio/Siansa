package app.siansa.pairing

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import app.siansa.AppGraph
import app.siansa.data.AppSettings
import app.siansa.data.UserEntry
import app.siansa.log.AppLog
import kotlinx.coroutines.flow.MutableStateFlow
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
 */
object PhonePairing {
    private val pending_ = MutableStateFlow<Pairing.Link?>(null)

    /** The TV waiting to be set up from this phone, while Set up your TV shows. */
    val pending: StateFlow<Pairing.Link?> = pending_.asStateFlow()

    fun isPairing(intent: Intent?): Boolean =
        intent?.data?.let { it.scheme == Pairing.SCHEME && it.host == Pairing.HOST } == true

    /** Handles [intent] when it's a pairing link (Set up your TV comes up); does nothing otherwise. */
    fun handle(activity: Activity, graph: AppGraph, intent: Intent?) {
        if (!isPairing(intent)) return
        val raw = intent?.data?.toString()
        // Once only: coming back to the app mustn't ask again.
        intent?.data = null
        val link = Pairing.parse(raw)
        if (link == null) {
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
                Pairing.openReply(response.body?.string().orEmpty(), link.key)
                    ?: null.also { AppLog.w("Pairing", "The TV's answer wasn't sealed with its code") }
            }
        } catch (e: Exception) {
            AppLog.w("Pairing", "Couldn't reach the TV at ${link.tv}: ${e.javaClass.simpleName}: ${e.message}")
            null
        }
    }
}
