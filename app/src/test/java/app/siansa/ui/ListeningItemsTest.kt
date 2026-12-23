package app.siansa.ui

import app.siansa.mix.CardArtist
import app.siansa.mix.ListenRange
import app.siansa.mix.RangeData
import app.siansa.mix.TimeCard
import app.siansa.mix.TimeCardList
import app.siansa.mix.timeListRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Your listening as any other card type than its own card: its top songs, then the artists played most. */
class ListeningItemsTest {
    private val did = mutableListOf<String>()
    private fun songs(range: ListenRange, n: Int) = TimeCardList(range.listKind, "Your top songs", "TAG", range.label, (1..n).map { "s$it" }, covers = listOf("al-1", "al-2"), year = 2026)
    private val artists = listOf(CardArtist("Low", 40, "ar1"), CardArtist("Not in the library", 30), CardArtist("Feist", 12, "ar2", coverArt = "ar-2_x"), CardArtist("Low", 3, "ar1"))
    private val card = TimeCard("2026-12-23", emptyList(), ranges = listOf(
        RangeData(ListenRange.MONTH.id, songs(ListenRange.MONTH, 50), artists), RangeData(ListenRange.WEEK.id, null, artists), RangeData(ListenRange.YEAR.id, songs(ListenRange.YEAR, 0))))

    private fun items(range: ListenRange) = listeningItems(card, range, { did += "list $it" }, { did += "artist $it" }) { did += "play ${it.kind}" }

    @Test fun itsTopSongsThenItsArtistsInTheLibrary() {
        val items = items(ListenRange.MONTH)
        assertEquals(listOf("Your top songs" to "Last 30 days", "Low" to "40 plays", "Feist" to "12 plays"), items.map { it.title to it.subtitle })
        assertEquals(listOf(false, true, true), items.map { it.round })
        assertEquals(listOf("al-1", "ar-ar1", "ar-2_x"), items.map { it.coverArt })
        assertEquals("50 songs", items[0].meta)
        assertEquals(timeListRoute(ListenRange.MONTH.listKind), items[0].page)
        // A card is drawn by its key: each once.
        assertEquals(items.size, items.map { it.key }.toSet().size)
    }

    @Test fun aTapOpensAndOnlyTheSongsPlay() {
        val items = items(ListenRange.MONTH)
        items.forEach { it.open() }
        items[0].play!!()
        assertEquals(listOf("list songs-month", "artist ar1", "artist ar2", "play songs-month"), did)
        assertTrue(items.drop(1).all { it.play == null })
    }

    @Test fun aTimeWithNothingPlayedHasNothing() {
        assertEquals(listOf("Low", "Feist"), items(ListenRange.WEEK).map { it.title })
        assertEquals(emptyList<HomeItem>(), items(ListenRange.YEAR))
        assertEquals(emptyList<HomeItem>(), items(ListenRange.ALL))
    }
}
