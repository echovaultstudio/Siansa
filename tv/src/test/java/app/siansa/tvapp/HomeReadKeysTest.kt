package app.siansa.tvapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import kotlinx.coroutines.launch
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

/** Home's read runs to the end, and changes during it make one more read after it (issue #1683, Gitar's review). */
class HomeReadsOnChangesTest {
    private fun keys(library: Int = 1, syncing: Boolean = false) =
        HomeReadKeys(library, listOf(listOf("QUICK")), null, emptySet<Int>(), listOf("30d"), emptyList<Any>(), syncing)

    @Test fun aChangeDuringAReadMakesOneMoreReadAfterIt() = kotlinx.coroutines.runBlocking {
        val source = kotlinx.coroutines.flow.MutableStateFlow(keys(library = 1))
        val reads = mutableListOf<String>()
        val firstMayEnd = kotlinx.coroutines.CompletableDeferred<Unit>()
        val started = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.UNLIMITED)
        val job = launch {
            readHomeOnChanges(source, rowsShown = { true }, pause = {}) { why ->
                reads += why
                started.send(Unit)
                if (reads.size == 1) firstMayEnd.await()
            }
        }
        started.receive()
        // Two changes while the first read runs: it isn't thrown away, and no read starts beside it.
        source.value = keys(library = 2)
        kotlinx.coroutines.yield()
        source.value = keys(library = 3)
        kotlinx.coroutines.yield()
        assertEquals(listOf("opened"), reads)
        firstMayEnd.complete(Unit)
        started.receive()
        repeat(3) { kotlinx.coroutines.yield() }
        // Exactly one more read, for both changes.
        assertEquals(listOf("opened", "the library"), reads)
        job.cancel()
    }

    @Test fun nothingIsReadWhileASyncRunsWithRowsShown() = kotlinx.coroutines.runBlocking {
        val source = kotlinx.coroutines.flow.MutableStateFlow(keys())
        val reads = mutableListOf<String>()
        val job = launch { readHomeOnChanges(source, rowsShown = { reads.isNotEmpty() }, pause = {}) { reads += it } }
        repeat(3) { kotlinx.coroutines.yield() }
        assertEquals(listOf("opened"), reads)
        // A sync starts, and changes the library: Home isn't read while it runs.
        source.value = keys(syncing = true)
        repeat(3) { kotlinx.coroutines.yield() }
        source.value = keys(library = 2, syncing = true)
        repeat(3) { kotlinx.coroutines.yield() }
        assertEquals(listOf("opened"), reads)
        // The sync ends: Home is read once, and the log says what changed since it was last read.
        source.value = keys(library = 2, syncing = false)
        repeat(3) { kotlinx.coroutines.yield() }
        assertEquals(listOf("opened", "the library"), reads)
        job.cancel()
    }

    @Test fun withNothingShownYetHomeIsReadEvenWhileASyncRuns() {
        assertEquals(true, readsHome(keys(syncing = true), rowsShown = false))
        assertEquals(false, readsHome(keys(syncing = true), rowsShown = true))
        assertEquals(true, readsHome(keys(), rowsShown = true))
    }
}
