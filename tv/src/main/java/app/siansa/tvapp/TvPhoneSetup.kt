package app.siansa.tvapp

import android.content.Context
import app.siansa.AppGraph
import app.siansa.data.AppSettings
import app.siansa.data.SettingsRepository
import app.siansa.data.Users
import app.siansa.log.AppLog
import app.siansa.pairing.BeatsPairing
import app.siansa.pairing.Pairing
import app.siansa.pairing.TvSetup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A setup sent from the phone put in place on the TV (issue #1710): the server for the user in use (signed in as
 * before), the TV's other users brought up to date or added, each with the libraries and services picked on the phone,
 * the users shown together as on the phone, and, with Siansa Beats picked, the TV added to it with a key of its own:
 * the phone adds it with its own key (Siansa Beats 0.98), or else opens Siansa Beats' Add this TV page ([Pairing.Reply]),
 * and the TV picks the key up here.
 */
object TvPhoneSetup {
    /** Where adding the TV to Siansa Beats from a phone's setup has got to. */
    sealed interface Beats {
        data class Waiting(val check: String, val problem: String? = null) : Beats
        data class Added(val name: String) : Beats
        data class Failed(val words: String) : Beats
    }

    private val beats_ = MutableStateFlow<Beats?>(null)
    val beats: StateFlow<Beats?> = beats_.asStateFlow()

    /** Sets where adding to Siansa Beats has got to, for the TV's number to be tested on an emulator. */
    @androidx.annotation.VisibleForTesting
    fun showForTest(state: Beats?) {
        beats_.value = state
    }

    /**
     * Puts [setup] in place, then answers it (Gitar's review of #1713: the phone is told it worked only once it has):
     * null when the user in use couldn't be signed in, so the phone says it failed and opens no Siansa Beats page.
     * [signIn] signs the user in use in with a login and what goes with it, and says what went wrong (null: signed in).
     */
    suspend fun take(
        context: Context,
        graph: AppGraph,
        setup: Pairing.Setup,
        signIn: suspend (Pairing.Login, (AppSettings) -> AppSettings) -> String?,
    ): Pairing.Reply? = withContext(kotlinx.coroutines.NonCancellable) {
        // Not cut short when the sign-in screen gives way to Home part-way: the other users and the answer still come.
        val now = graph.settings.current
        val users = Users.all(context).map { TvSetup.TvUser(it.id, it.kind, it.server, it.user) }
        val plan = TvSetup.plan(setup, users, Users.active, activeSignedIn = now.navidromeReady)
        AppLog.i("Pairing", "Setup on the TV: ${if (plan.active != null) "signs in, " else ""}${plan.updates.size} updated, ${plan.adds.size} added")
        if (!withContext(Dispatchers.Main) { apply(context, graph, plan, signIn) }) return@withContext null
        // Siansa Beats' address as the TV has it now, or else the phone's, kept on the TV so it can ask for its key there
        // (Gitar's review of #1713: a TV already signed in took no address from the sign-in).
        val phoneBeats = (plan.active ?: setup.inUse).login.services?.beatsUrl.orEmpty()
        val beatsUrl = beatsAddress(graph.settings.current.beatsUrl, phoneBeats)
        if (setup.beats && beatsUrl.isNotBlank() && graph.settings.current.beatsUrl.isBlank()) {
            withContext(Dispatchers.Main) { graph.settings.save(graph.settings.current.copy(beatsUrl = beatsUrl)) }
        }
        val claim = if (setup.beats && beatsUrl.isNotBlank()) Claim.new(beatsUrl) else null
        claim?.let { graph.scope.launch { waitForBeats(graph, it) } }
        claim?.let { Pairing.Reply(beatsPage = it.page, check = it.check, beatsCode = it.code, beatsPublicKey = it.publicKey, beatsName = it.name) }
            ?: Pairing.Reply()
    }

    /** The Siansa Beats address to add the TV to: the TV's own when it has one, else the one from the phone. */
    internal fun beatsAddress(tv: String, phone: String): String = tv.ifBlank { phone }

    /** One code for Siansa Beats: its key pair, the page the phone opens and the six digits both show. */
    private class Claim(val code: String, val keys: java.security.KeyPair, val name: String, val page: String, val check: String) {
        val publicKey: String get() = BeatsPairing.encodePublic(keys.public)

        companion object {
            fun new(beatsUrl: String): Claim {
                val keys = BeatsPairing.newKeys()
                val code = BeatsPairing.newCode()
                val name = BeatsPairing.tvName(android.os.Build.MODEL.orEmpty())
                return Claim(code, keys, name, BeatsPairing.pageUrl(beatsUrl, code, name, keys.public), BeatsPairing.checkNumber(keys.public))
            }
        }
    }

    /** Puts [plan] in place; false when the user in use couldn't be signed in (then nothing else changes). */
    private suspend fun apply(
        context: Context,
        graph: AppGraph,
        plan: TvSetup.Plan,
        signIn: suspend (Pairing.Login, (AppSettings) -> AppSettings) -> String?,
    ): Boolean {
        plan.active?.let { s ->
            if (signIn(s.login) { it.copy(syncFolders = s.libraries) } != null) return false
            named(context, Users.active, s)
        }
        val shown = mutableListOf<Int>()
        withContext(Dispatchers.IO) {
            for ((id, s) in plan.updates) {
                runCatching { save(context, id, s) }
                    .onSuccess { graph.guests.reloadSettings(id); named(context, id, s); if (s.shown) shown += id }
                    .onFailure { AppLog.w("Pairing", "Couldn't update user ${id + 1}: ${it.message}") }
            }
            for (s in plan.adds) {
                runCatching { Users.add(context) { id -> save(context, id, s) } }
                    .onSuccess { id -> named(context, id, s); if (s.shown) shown += id; AppLog.i("Pairing", "Added user ${id + 1}: ${AppLog.redact(s.login.url)}") }
                    .onFailure { AppLog.w("Pairing", "Couldn't add ${AppLog.redact(s.login.url)}: ${it.message}") }
            }
            // Shown together as on the phone: only users on the same server as the one in use can be.
            graph.guests.reloadSettings(Users.active)
            if (shown.isNotEmpty()) graph.guests.checkSameServers(shown)
        }
        for (id in shown) graph.guests.setShown(id, true)
        return true
    }

    private fun save(context: Context, id: Int, s: Pairing.Server) {
        val store = SettingsRepository(context, id)
        store.save(s.login.into(store.current).copy(syncFolders = s.libraries))
    }

    private fun named(context: Context, id: Int, s: Pairing.Server) {
        if (s.name.isNotBlank()) Users.setServerName(context, id, s.name)
    }

    /** Asks Siansa Beats for the TV's key while the phone adds it, then keeps it, as the TV's own QR code does. */
    private suspend fun waitForBeats(graph: AppGraph, claim: Claim) {
        beats_.value = Beats.Waiting(claim.check)
        val given = BeatsPairing.waitForKey(
            get = { path -> withContext(Dispatchers.IO) { graph.beats.getOpen(path) } },
            post = { path, body, key -> withContext(Dispatchers.IO) { graph.beats.postWithKey(path, body, key) } },
            code = claim.code, privateKey = claim.keys.private,
            problem = { p -> beats_.value = Beats.Waiting(claim.check, p) },
        )
        if (given == null) {
            beats_.value = Beats.Failed("No word from Siansa Beats for ten minutes. Add the TV from Settings › Siansa Beats.")
            AppLog.w("Beats", "The TV wasn't added to Siansa Beats from the phone's setup in time")
            return
        }
        withContext(Dispatchers.Main) {
            graph.settings.save(graph.settings.current.copy(beatsKey = given.key, scrobbleBeats = true))
        }
        AppLog.i("Beats", "This TV was added to Siansa Beats from the phone's setup (as ${given.name}, id ${given.id})")
        beats_.value = Beats.Added(given.name.ifBlank { "this TV" })
    }
}
