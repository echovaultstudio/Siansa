package app.siansa.ui

import app.siansa.data.Album
import app.siansa.data.HomeLook
import app.siansa.data.PictureStyle
import app.siansa.data.Song
import app.siansa.mix.CardContent
import app.siansa.mix.CardContents
import app.siansa.mix.CardLook
import app.siansa.mix.CardRow
import app.siansa.mix.CardSource
import app.siansa.mix.CoverRow
import app.siansa.mix.PinnedCard
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * One of your cards is a row of Home like any other.
 */
class CardRowTest {
    private val card = PinnedCard("c1", "Your Sound")

    @Test fun aCardMadeBeforeKeepsItsLookAsACardType() {
        assertEquals(HomeLook.TILES, card.homeLook)
        assertEquals(HomeLook.BANNER, card.copy(look = CardLook.BANNER).homeLook)
        assertEquals(HomeLook.GRID, card.copy(look = CardLook.GRID, gridSize = 4).homeLook)
        assertEquals(4, card.copy(look = CardLook.GRID, gridSize = 4).homeRow.gridSize)
        // The carousel was Siansa Beats' cards' alone: a song card showed tiles.
        assertEquals(HomeLook.CAROUSEL, card.copy(look = CardLook.CAROUSEL, source = CardSource.BEATS).homeLook)
        assertEquals(HomeLook.TILES, card.copy(look = CardLook.CAROUSEL).homeLook)
    }

    @Test fun theOneChosenUnderItsCogWinsWhateverTheCardHolds() {
        val chosen = card.copy(look = CardLook.BANNER, row = CardRow(HomeLook.COVER_GRID))
        assertEquals(HomeLook.COVER_GRID, chosen.homeLook)
        // Books and episodes come as a List, whose lines say how far you are, and can be any type too.
        assertEquals(HomeLook.LIST, card.copy(contents = CardContents.BOOKS, look = CardLook.COVER_ROWS).homeLook)
        assertEquals(HomeLook.COVER_GRID, chosen.copy(contents = CardContents.BOOKS).homeLook)
        assertEquals(RowKind.MIXES, cardKind(card.copy(source = CardSource.BEATS)))
        assertEquals(RowKind.ALBUMS, cardKind(card))
    }

    @Test fun itsLookAndNameDontMakeItsSongsAgain() {
        val key = card.contentKey
        assertEquals(key, card.copy(title = "Another name", shown = false, row = CardRow(HomeLook.LIST, picture = PictureStyle.GLOW), look = CardLook.BUTTON).contentKey)
        assertNotEquals(key, card.copy(sound = "rainy jazz piano").contentKey)
        assertNotEquals(key, card.copy(size = 12).contentKey)
        // An old Album row card's albums are found with its songs.
        assertNotEquals(key, card.copy(look = CardLook.ALBUMS).contentKey)
    }

    @Test fun itsRowIsKeptWithTheCard() {
        val json = Json { ignoreUnknownKeys = true }
        val chosen = card.copy(row = CardRow(HomeLook.CAROUSEL, title = false, colour = "EMBER", columns = 2, rows = 3))
        assertEquals(chosen, json.decodeFromString(PinnedCard.serializer(), json.encodeToString(PinnedCard.serializer(), chosen)))
        // A card kept before has none.
        assertEquals(null, json.decodeFromString(PinnedCard.serializer(), """{"id":"c1","title":"Old"}""").row)
        assertEquals(2, chosen.homeRow.coverGrid.columns)
    }

    @Test fun itsSongsOrAlbumsAreTheRowsCards() {
        val content = CardContent(listOf(Song("s1", "One", artist = "A"), Song("s2", "Two", artist = "B")), listOf(Album("al1", "Album", "A")))
        var played = -1
        var opened = ""
        val songs = pinnedItems(card, content, { played = it }) { opened = it }
        assertEquals(listOf("One" to "A", "Two" to "B"), songs.map { it.title to it.subtitle })
        songs[1].open()
        assertEquals(1, played)
        val albums = pinnedItems(card.copy(contents = CardContents.ALBUMS), content, { played = it }) { opened = it }
        assertEquals(listOf("Album"), albums.map { it.title })
        albums[0].open()
        assertEquals("al1", opened)
    }

    /** The next things under a card's hero each have a ▶, which pauses the one that's playing. */
    @Test fun aHerosLinesPlayAndPause() {
        val songs = listOf(Song("s1", "One", albumId = "al1"), Song("s2", "Two", albumId = "al2"))
        val content = CardContent(songs, listOf(Album("al1", "First", "A"), Album("al2", "Second", "A")))
        val did = mutableListOf<String>()
        fun lines(of: PinnedCard, current: Song?, running: Boolean = true) = heroLines(of, content, pinnedItems(of, content, {}) {}, current, running,
            { did += "toggle" }, { did += "album ${it.name}" }) { did += "song $it" }

        val albums = lines(card.copy(contents = CardContents.ALBUMS), songs[1])
        assertEquals(listOf(false, true), albums.map { it.playing })
        albums.forEach { it.play!!() }
        assertEquals(listOf("album First", "toggle"), did)

        did.clear()
        val tracks = lines(card, songs[0], running = false)
        assertEquals("paused, so ▶", listOf(false, false), tracks.map { it.playing })
        tracks.forEach { it.play!!() }
        assertEquals(listOf("toggle", "song 1"), did)

        did.clear()
        lines(card, null).forEach { it.play!!() }
        assertEquals(listOf("song 0", "song 1"), did)
    }

    /** A book or an episode as any card type draws it: how far along it is, ▶ to carry on, and what holding it does. */
    @Test fun aBookIsAThingLikeAnyOtherRows() {
        val did = mutableListOf<String>()
        val line = CoverRowAction(CoverRow("book-1", CoverRow.Kind.BOOK, "li-1", "An author", "A book", "3 h left", 0.4f), playing = true, open = { did += "open" }, play = { did += "play" }, menu = emptyList(), hold = { did += "hold" })
        val book = itemOf(line)
        assertEquals(listOf("book-1", "A book", "An author", "3 h left", "li-1"), listOf(book.key, book.title, book.subtitle, book.meta, book.coverArt))
        assertEquals(Triple(0.4f, true, false), Triple(book.progress, book.playing, book.round))
        book.open(); book.play!!(); book.hold!!()
        assertEquals(listOf("open", "play", "hold"), did)
    }

    /** A card set to a smaller look kept its old height, a big gap under it, for a while. */
    @Test fun aChangedCardsHeightStartsOver() {
        assertEquals(cardHeightKey(card), cardHeightKey(card.copy()))
        assertNotEquals(cardHeightKey(card), cardHeightKey(card.copy(row = CardRow(HomeLook.LIST))))
        assertNotEquals(cardHeightKey(card), cardHeightKey(card.copy(beats = listOf("sound"))))
    }

    @Test fun oneThingAloneIsAHero() {
        for (look in listOf(HomeLook.TILES, HomeLook.CAROUSEL, HomeLook.STORIES, HomeLook.COVER_GRID, HomeLook.GRID)) {
            assertTrue("$look", standsAlone(look, 1))
            assertFalse("$look", standsAlone(look, 2))
        }
        // A list, a hero and a slim card are whole with one, and a big or a wide card is as wide as the page then.
        for (look in listOf(HomeLook.LIST, HomeLook.BANNER, HomeLook.SPOTLIGHT, HomeLook.WIDE)) assertFalse("$look", standsAlone(look, 1))
        assertFalse(standsAlone(HomeLook.GRID, 1, slim = true))
    }
}
