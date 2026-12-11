package app.siansa.tvapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** What Home is read from, and what the log says started a read (issue #1683). */
class HomeReadKeysTest {
    private fun keys(
        library: Int = 1,
        mixes: Any? = listOf("For now"),
        shown: Set<Int> = emptySet(),
        cards: Any? = emptyList<Any>(),
        syncing: Boolean = false,
        hidden: Set<String> = emptySet(),
    ) = HomeReadKeys(
        library = library,
        arrangement = listOf(listOf("QUICK", "ADDED"), hidden),
        beatsMixes = mixes,
        shownUsers = shown,
        listening = listOf("30d", emptySet<String>()),
        cards = cards,
        syncing = syncing,
    )

    @Test fun theFirstReadIsOpeningHome() {
        assertEquals("opened", keys().changedFrom(null))
    }

    @Test fun theLogNamesWhatChanged() {
        assertEquals("the library", keys(library = 2).changedFrom(keys()))
        assertEquals("Siansa Beats' mixes", keys(mixes = listOf("Made for you")).changedFrom(keys()))
        assertEquals("Arrange Home, a sync", keys(hidden = setOf("RANDOM"), syncing = true).changedFrom(keys()))
        assertEquals("the users shown, your cards", keys(shown = setOf(1), cards = listOf("card")).changedFrom(keys()))
    }

    @Test fun theSameValuesAreTheSameKeys() {
        // Equal lists made again (a new settings object, the same mixes asked again) don't read Home again.
        assertEquals(keys(), keys())
        assertEquals("nothing changed", keys().changedFrom(keys()))
        assertNotEquals(keys(), keys(library = 2))
    }

    @Test fun theSameMixesAskedAgainAreTheSameKeys() {
        // Home counts Siansa Beats' mixes by their shelves, which don't hold when they were asked (askedAt).
        val shelves = listOf(app.siansa.net.BeatsMixes.Shelf("now", "For now", "", emptyList()))
        val first = app.siansa.net.BeatsMixes.Shelves("early", "", "", "", null, shelves, askedAt = 1_000L)
        val again = first.copy(askedAt = 1_000L + 15 * 60_000L)
        assertEquals(keys(mixes = first.shelves), keys(mixes = again.shelves))
    }
}
