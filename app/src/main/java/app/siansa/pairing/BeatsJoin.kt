package app.siansa.pairing

import app.siansa.AppGraph
import app.siansa.log.AppLog
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Adding the phone to Siansa Beats with one button (issue #1701; the owner, 11 Dec: "let users add the phone the same way
 * as tv but just by clicking a button to open siansa beats"): the button opens Siansa Beats' Add page in the phone's
 * browser ([BeatsPairing.phonePageUrl]); while you're there, the app asks Siansa Beats for the key in the background
 * ([BeatsPairing.waitForKey]) and keeps it once it comes, so coming back to the app it's set.
 */
object BeatsJoin {
    sealed interface State {
        data object Idle : State
        /** Waiting for Add on Siansa Beats' page, which shows [check] too. */
        data class Waiting(val check: String) : State
        data class Added(val name: String, val key: String) : State
        data class Problem(val words: String) : State
    }

    private val state_ = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = state_.asStateFlow()
    private var job: Job? = null

    /** Starts waiting for a new key and gives the page to open for it, or null with no Siansa Beats address saved. */
    fun start(graph: AppGraph, model: String): String? {
        val beatsUrl = graph.settings.current.beatsUrl.takeIf { it.isNotBlank() } ?: return null
        job?.cancel()
        // A key pair for this one link: the public half goes in it, the private half never leaves the phone.
        val keys = BeatsPairing.newKeys()
        val code = BeatsPairing.newCode()
        state_.value = State.Waiting(BeatsPairing.checkNumber(keys.public))
        AppLog.i("Beats", "Adding this phone to Siansa Beats: its page opens in the browser")
        job = graph.scope.launch {
            val given = BeatsPairing.waitForKey(
                get = { path -> graph.beats.getOpen(path) },
                post = { path, body, key -> graph.beats.postWithKey(path, body, key) },
                code = code, privateKey = keys.private,
                problem = { words -> if (words != null) AppLog.d("Beats", "Adding this phone: $words") },
            )
            if (given == null) {
                state_.value = State.Problem("No word from Siansa Beats for ten minutes: tap the button again.")
                AppLog.w("Beats", "This phone wasn't added to Siansa Beats: no key came in ten minutes")
                return@launch
            }
            // Only the key: what the phone uses Siansa Beats for stays as it is.
            graph.settings.save(graph.settings.current.copy(beatsKey = given.key))
            AppLog.i("Beats", "This phone was added to Siansa Beats (as ${given.name}, id ${given.id})")
            state_.value = State.Added(given.name, given.key)
        }
        return BeatsPairing.phonePageUrl(beatsUrl, code, BeatsPairing.phoneName(model), keys.public)
    }

    /**
     * What adding came to (added, or a problem), taken once: back to the button after, so the page applies an added
     * key once and a key typed later isn't replaced on the next visit (Gitar's review of #1702). Null while waiting
     * or with nothing to show.
     */
    fun take(): State? {
        val now = state_.value
        if (now !is State.Added && now !is State.Problem) return null
        state_.compareAndSet(now, State.Idle)
        return now
    }

    /** For the tests: as if adding had come to [state]. */
    internal fun cameTo(state: State) {
        state_.value = state
    }
}
