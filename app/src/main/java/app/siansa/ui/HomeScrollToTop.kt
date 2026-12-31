package app.siansa.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * Tapping Home while on the Home page itself goes back to the top of it. From an album or mix opened from Home, or
 * from another tab, the tap only goes back to Home and keeps the spot it was left at.
 */
fun tabTapScrollsHomeToTop(currentRoute: String?, tapped: String): Boolean = tapped == "home" && currentRoute == "home"

/** Asks the Home page to scroll back to the top ([tabTapScrollsHomeToTop]). */
object HomeScrollToTop {
    private val _requests = MutableStateFlow(0)
    val requests: StateFlow<Int> = _requests
    fun request() { _requests.value++ }
}

/** Whether the Home page should act on request [latest], having handled [handled]. */
fun homeScrollPending(latest: Int, handled: Int): Boolean = latest > handled

/**
 * The same for the other tabs: tapping Your Library or Flow while on that page itself goes back to its top. Search has
 * its own answer to the tap (it clears the search).
 */
fun tabTapScrollsToTop(currentRoute: String?, tapped: String): Boolean = tapped == currentRoute && tapped in TabScrollToTop.tabs

/** Asks a tab's page to scroll back to its top ([tabTapScrollsToTop]). */
object TabScrollToTop {
    val tabs = setOf("library", "dscvr")
    private val _requests = MutableStateFlow(emptyMap<String, Int>())
    val requests: StateFlow<Map<String, Int>> = _requests
    fun request(tab: String) { _requests.value = _requests.value + (tab to (_requests.value[tab] ?: 0) + 1) }
}

/** Whether the page being drawn is the one in view: false on a page a pager only keeps ready beside it (the Portal's). */
val LocalPageInView = androidx.compose.runtime.staticCompositionLocalOf<() -> Boolean> { { true } }

/**
 * Takes the page of [tab] back to its top when its tab is tapped again: [toTop] is asked once per tap, and not for a
 * tap made before the page was last opened, nor on a page that isn't in view ([LocalPageInView]), which stays where it was.
 */
@androidx.compose.runtime.Composable
fun OnTabTappedAgain(tab: String, toTop: suspend () -> Unit) {
    val requests = androidx.compose.runtime.produceState(TabScrollToTop.requests.value[tab] ?: 0) {
        TabScrollToTop.requests.collect { value = it[tab] ?: 0 }
    }.value
    // Not kept across a restart of the app: the count starts at 0 again then, and a kept one would swallow the first taps.
    var handled by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(requests) }
    val inView = LocalPageInView.current
    // Its title too, which can have tucked away with the list still at its top.
    val header = LocalHeaderTuck.current
    androidx.compose.runtime.LaunchedEffect(requests) {
        val pending = homeScrollPending(requests, handled)
        handled = requests
        if (pending && inView()) {
            header?.show()
            toTop()
        }
    }
}
