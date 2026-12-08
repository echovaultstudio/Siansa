package app.siansa.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Tapping Search while already in it (on the search page, or an artist or album opened from it) starts a new
 * search: back to the search page with an empty, focused box (issue #189). Coming to Search from another tab
 * keeps what was there.
 */
fun tabTapClearsSearch(currentTab: String?, tapped: String): Boolean = tapped == "search" && currentTab == "search"

/** Asks the search page to empty its box and focus it ([tabTapClearsSearch]). */
object SearchReset {
    private val _requests = MutableStateFlow(0)
    val requests: StateFlow<Int> = _requests
    fun request() { _requests.value++ }

    /** Search in the bottom bar was tapped from anywhere (issue #1612): Search opens on searching, not on Discover. */
    private val _opened = MutableStateFlow(0)
    val opened: StateFlow<Int> = _opened
    fun open() { _opened.value++ }

    /**
     * Search is to open on Discover (issue #1616): Home's "artists for you", or Discover's old address. A request
     * waits until Search takes it ([discoverHandled]), so one made before Search was ever opened still counts.
     */
    private val _discover = MutableStateFlow(false)
    val discover: StateFlow<Boolean> = _discover
    fun showDiscover() { _discover.value = true }
    fun discoverHandled() { _discover.value = false }
}

/** Whether the search page should act on reset request [latest], having handled [handled] (issue #189). */
fun searchResetPending(latest: Int, handled: Int): Boolean = latest > handled

/**
 * Whether a search is under way: typing in the box, something in it, or sound results showing. Then the back
 * arrow and the phone's back gesture return to the search page rather than leaving Search (issue #203).
 */
fun searchIsActive(focused: Boolean, query: String, soundResults: Boolean): Boolean =
    focused || query.isNotEmpty() || soundResults
