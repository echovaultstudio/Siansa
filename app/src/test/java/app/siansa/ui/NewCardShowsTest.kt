package app.siansa.ui

import app.siansa.data.HomeSection
import app.siansa.mix.CardSource
import app.siansa.mix.PinnedCard
import org.junit.Assert.assertEquals
import org.junit.Test

/** The owner, 1 Dec: "I created a card few times but it doesn't actually show": Your cards was hidden on Home. */
class NewCardShowsTest {
    private val hidden = setOf(HomeSection.CARDS, HomeSection.GENRES)
    private val card = PinnedCard.new().copy(source = CardSource.BEATS, beats = listOf("deep"))

    @Test fun aNewCardShowsYourCards() {
        assertEquals(setOf(HomeSection.GENRES), sectionsWithNewCard(hidden, card, isNew = true))
    }

    @Test fun aChangedCardOrOneKeptOffHomeOrANoticeLeavesHomeAsItIs() {
        assertEquals(hidden, sectionsWithNewCard(hidden, card, isNew = false))
        assertEquals(hidden, sectionsWithNewCard(hidden, card.copy(shown = false), isNew = true))
        assertEquals(hidden, sectionsWithNewCard(hidden, card.copy(notice = true), isNew = true))
    }
}
