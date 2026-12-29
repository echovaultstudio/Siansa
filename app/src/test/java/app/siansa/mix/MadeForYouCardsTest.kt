package app.siansa.mix

import app.siansa.data.Album
import app.siansa.data.AppJson
import app.siansa.data.Song
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Cards of your own on Made for you (issue #274). */
class MadeForYouCardsTest {
    @Test fun newCardsGetASensibleName() {
        assertEquals("Not played in a while", CustomCard.new(CardKind.FORGOTTEN).title)
        assertEquals("Your Jazz", CustomCard.new(CardKind.GENRE, genre = "Jazz").title)
        assertEquals("Your 90s", CustomCard.new(CardKind.YEARS, fromYear = 1990, toYear = 1999).title)
        assertEquals("Your 00s", CustomCard.new(CardKind.YEARS, fromYear = 2000, toYear = 2009).title)
        assertEquals("Years", CustomCard.new(CardKind.YEARS, fromYear = 1985, toYear = 1995).title)
        assertEquals("1985–1995", CustomCard.new(CardKind.YEARS, fromYear = 1985, toYear = 1995).detail)
    }

    @Test fun aCardNeedsWhatItsKindNeeds() {
        assertNull(cardProblem(CustomCard.new(CardKind.RANDOM)))
        assertEquals("Give the card a name.", cardProblem(CustomCard.new(CardKind.RANDOM).copy(title = " ")))
        assertEquals("Pick a genre.", cardProblem(CustomCard.new(CardKind.GENRE)))
        assertEquals("Fill in both years.", cardProblem(CustomCard.new(CardKind.YEARS, fromYear = 1990)))
        assertEquals("The first year comes before the second.", cardProblem(CustomCard.new(CardKind.YEARS, fromYear = 2000, toYear = 1990), 2026))
        assertTrue(cardProblem(CustomCard.new(CardKind.YEARS, fromYear = 1800, toYear = 1990), 2026)!!.startsWith("The first year is from"))
    }

    @Test fun forgottenMeansPlayedBeforeButNotLately() {
        val cutoff = 1_760_000_000_000L // mid-October 2025
        val albums = listOf(
            Album("old", "Old favourite", played = "2025-01-01T10:00:00Z"),
            Album("new", "Played last week", played = "2026-10-12T10:00:00Z"),
            Album("never", "Never played"),
        )
        assertEquals(listOf("old"), forgottenAlbums(albums, cutoff).map { it.id })
    }

    @Test fun songsAreSpreadOverAlbums() {
        val byAlbum = (1..5).map { a -> (1..10).map { s -> Song("$a-$s", "Song $s", albumId = "$a") } }
        val picked = spreadOverAlbums(byAlbum, perAlbum = 4, size = 50, random = Random(1))
        assertEquals(20, picked.size)
        assertTrue(picked.groupBy { it.albumId }.values.all { it.size <= 4 })
        assertEquals(12, spreadOverAlbums(byAlbum, perAlbum = 4, size = 12, random = Random(1)).size)
    }

    @Test fun cardsAreSavedAndReadBack() {
        val cards = listOf(CustomCard.new(CardKind.GENRE, genre = "Rock"), CustomCard.new(CardKind.FORGOTTEN).copy(title = "Old gold"))
        val serializer = ListSerializer(CustomCard.serializer())
        assertEquals(cards, AppJson.decodeFromString(serializer, AppJson.encodeToString(serializer, cards)))
    }

    /** Issue #1981: what a player without a sound service starts with. */
    @Test fun starterCardsAreRediscoverRecentlyAddedAndTheFullestDecades() {
        // 1994 and 1997 make the 90s the fullest; the 2020s come second; the 80s have too few to fill a card.
        val years = mapOf(1994 to 200, 1997 to 150, 2021 to 120, 2025 to 60, 1985 to 10, 2003 to 100, 0 to 500, 2999 to 500)
        assertEquals(listOf(1990, 2020), StarterCards.decades(years, thisYear = 2026))
        val cards = StarterCards.of(years, thisYear = 2026)
        assertEquals(listOf("Rediscover", "Recently added", "Your 90s", "Your 20s"), cards.map { it.title })
        assertEquals(listOf(CardKind.FORGOTTEN, CardKind.NEWEST, CardKind.YEARS, CardKind.YEARS), cards.map { it.kind })
        // A decade still running has the years to come too, so the card needs no change on New Year's Day.
        assertEquals(listOf(1990 to 1999, 2020 to 2029), cards.filter { it.kind == CardKind.YEARS }.map { it.fromYear to it.toYear })
        cards.forEach { assertNull(it.title, cardProblem(it, thisYear = 2026)) }
        // The 2000s read "Your 00s"; a library without years has no decade card.
        assertEquals("Your 00s", StarterCards.of(mapOf(2004 to 90), thisYear = 2026).last().title)
        assertEquals(2, StarterCards.of(emptyMap(), thisYear = 2026).size)
    }

    @Test fun aCardOfYearsMayGoToTheEndOfThisDecade() {
        assertNull(cardProblem(CustomCard.new(CardKind.YEARS, fromYear = 2020, toYear = 2029), 2026))
        assertTrue(cardProblem(CustomCard.new(CardKind.YEARS, fromYear = 2020, toYear = 2030), 2026)!!.startsWith("The second year is from 1900 to 2029"))
        assertTrue(cardProblem(CustomCard.new(CardKind.YEARS, fromYear = 2027, toYear = 2029), 2026)!!.startsWith("The first year is from 1900 to 2026"))
    }

    @Test fun starterCardsAreAddedOnceEach() {
        val starters = StarterCards.of(mapOf(1994 to 200, 2021 to 120), thisYear = 2026)
        assertEquals(starters, StarterCards.missing(emptyList(), starters))
        // A card of the same kind counts, whatever it's called; for years, the same decade.
        val have = listOf(CustomCard.new(CardKind.FORGOTTEN).copy(title = "Old gold"), CustomCard.new(CardKind.YEARS, fromYear = 1990, toYear = 1999), CustomCard.new(CardKind.GENRE, genre = "Rock"))
        assertEquals(listOf("Recently added", "Your 20s"), StarterCards.missing(have, starters).map { it.title })
        assertEquals(emptyList<CustomCard>(), StarterCards.missing(starters, starters))
    }
}
