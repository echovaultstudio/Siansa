package app.siansa.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Issue #189: tapping Search again starts a new search; coming from another tab keeps the old one. */
class SearchResetTest {
    @Test fun searchTappedAgainClears() = assertTrue(tabTapClearsSearch("search", "search"))

    @Test fun comingFromAnotherTabKeepsTheSearch() {
        assertFalse(tabTapClearsSearch("home", "search"))
        assertFalse(tabTapClearsSearch("library", "search"))
        assertFalse(tabTapClearsSearch(null, "search"))
    }

    @Test fun otherTabsNeverClearIt() {
        assertFalse(tabTapClearsSearch("search", "home"))
        assertFalse(tabTapClearsSearch("library", "library"))
    }

    @Test fun eachRequestIsHandledOnce() {
        val before = SearchReset.requests.value
        SearchReset.request()
        assertEquals(before + 1, SearchReset.requests.value)
        assertTrue(searchResetPending(SearchReset.requests.value, before))
        assertFalse(searchResetPending(SearchReset.requests.value, SearchReset.requests.value))
        // After the app was restarted the count starts again from 0: an old, higher one isn't a new request.
        assertFalse(searchResetPending(0, 3))
    }

    /** Issue #203: back returns to the search page while a search is under way, and leaves Search otherwise. */
    @Test fun backReturnsToTheSearchPageWhileSearching() {
        assertTrue(searchIsActive(focused = true, query = "", soundResults = false))
        assertTrue(searchIsActive(focused = false, query = "phoeb", soundResults = false))
        assertTrue(searchIsActive(focused = false, query = "", soundResults = true))
        assertFalse(searchIsActive(focused = false, query = "", soundResults = false))
    }

    /** Issue #1616: a request to open on Discover waits until Search takes it, even if Search was never shown. */
    @Test fun aDiscoverRequestMadeBeforeSearchOpensWaitsForIt() {
        SearchReset.discoverHandled()
        assertFalse(SearchReset.discover.value)
        SearchReset.showDiscover()  // Home's "artists for you", before Search was ever shown
        assertTrue(SearchReset.discover.value)  // still there when Search first looks
        SearchReset.discoverHandled()
        assertFalse(SearchReset.discover.value)  // taken once
    }
}
