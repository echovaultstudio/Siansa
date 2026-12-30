package app.siansa.pairing

import app.siansa.AppGraph
import app.siansa.log.AppLog
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Adding the phone to Siansa Beats with one button (issue #1701): the button opens Siansa Beats' Add page in the phone's
 * browser ([BeatsPairing.phonePageUrl]); while you're there, the app asks Siansa Beats for the key in the background
 * ([BeatsPairing.waitForKey]) and keeps it once it comes, so coming back to the app it's set.
 */
object BeatsJoin {
    sealed interface State {
        data object Idle : State

        /**
         * Ready to open Siansa Beats' page ([page]), which will show [check]: shown on the phone first, so it can be
         * compared there (issue #1703.
         */
        data class Ready(val check: String, val page: String) : State

        /** Waiting for Add on Siansa Beats' page, which shows [check] too; [page] opens it again. */
        data class Waiting(val check: String, val page: String) : State
        data class Added(val name: String, val key: String) : State
        data class Problem(val words: String) : State
    }

    private val state_ = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = state_.asStateFlow()
    private var job: Job? = null

    /** A key that came and isn't in the page's key box yet ([takeKey]). */
    @Volatile private var keyToShow: String? = null

    /** What [prepare] made for [open]: the graph, the claim code and the key pair, until the page is opened. */
    private var pending: Triple<AppGraph, String, java.security.KeyPair>? = null

    /**
     * Gets a new add ready: a key pair and a claim code, and the number Siansa Beats' page will show, shown on the phone
     * before the browser opens ([State.Ready]). Nothing is asked of Siansa Beats until [open]. False with no Siansa
     * Beats address saved.
     */
    fun prepare(graph: AppGraph, model: String): Boolean {
        val beatsUrl = graph.settings.current.beatsUrl.takeIf { it.isNotBlank() } ?: return false
        job?.cancel()
        keyToShow = null
        // A key pair for this one link: the public half goes in it, the private half never leaves the phone.
        val keys = BeatsPairing.newKeys()
        val code = BeatsPairing.newCode()
        val check = BeatsPairing.checkNumber(keys.public)
        pending = Triple(graph, code, keys)
        state_.value = State.Ready(check, BeatsPairing.phonePageUrl(beatsUrl, code, BeatsPairing.phoneName(model), keys.public))
        AppLog.i("Beats", "Adding this phone to Siansa Beats: its page will show $check")
        return true
    }

    /**
     * The page to open now ([State.Ready] or [State.Waiting]); from the first open, the phone asks Siansa Beats for the
     * key, for ten minutes from then (Gitar's review of #1704: from Add, a slow Open ran out of time unasked). Null with
     * none ready.
     */
    fun open(): String? = when (val now = state_.value) {
        is State.Ready -> now.page.also {
            state_.value = State.Waiting(now.check, now.page)
            pending?.let { (graph, code, keys) -> wait(graph, code, keys) }
            pending = null
        }
        is State.Waiting -> now.page
        else -> null
    }

    /** Stops waiting for a key: the address it would come from is about to change. */
    fun stop() {
        job?.cancel()
        job = null
        pending = null
        keyToShow = null
        state_.value = State.Idle
    }

    private fun wait(graph: AppGraph, code: String, keys: java.security.KeyPair) {
        job?.cancel()
        job = graph.scope.launch {
            val given = BeatsPairing.waitForKey(
                get = { path -> graph.beats.getOpen(path) },
                post = { path, body, key -> graph.beats.postWithKey(path, body, key) },
                code = code, privateKey = keys.private,
                problem = { words -> if (words != null) AppLog.d("Beats", "Adding this phone: $words") },
            )
            if (given == null) {
                state_.value = State.Problem("No word from Siansa Beats for ten minutes: tap Add again.")
                AppLog.w("Beats", "This phone wasn't added to Siansa Beats: no key came in ten minutes")
                return@launch
            }
            // Only the key: what the phone uses Siansa Beats for stays as it is.
            graph.settings.save(graph.settings.current.copy(beatsKey = given.key))
            AppLog.i("Beats", "This phone was added to Siansa Beats (as ${given.name}, id ${given.id})")
            keyToShow = given.key
            state_.value = State.Added(given.name, given.key)
            // Services checked again, so its card says the key works at once, wherever the app is.
            app.siansa.ui.ServiceHealth.refreshInBackground(graph, force = true)
        }
    }

    /**
     * The key that came, once: for the page's key box, so Save doesn't put the old one back and a key typed later isn't
     * replaced on the next visit (Gitar's review of #1702). The row keeps saying it was added.
     */
    fun takeKey(): String? = keyToShow.also { keyToShow = null }

    /** For the tests: as if adding had come to [state], with [key] waiting for the box. */
    internal fun cameTo(state: State, key: String? = null) {
        state_.value = state
        keyToShow = key
    }
}
