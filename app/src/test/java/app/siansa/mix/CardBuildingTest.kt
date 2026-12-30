package app.siansa.mix

import app.siansa.data.Album
import app.siansa.data.Song
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/** Making a card: its groups, the albums picked by hand, the newer rules, and how it all reads (issue #2093). */
class CardBuildingTest {
    private val today = LocalDate.of(2026, 12, 29)
    private val albums = (1..6).map { Album("a$it", "Album $it", artist = "Artist $it", year = 2000 + it, genre = if (it % 2 == 0) "Jazz" else "Rock") }
    private val card = PinnedCard("c", "Mine", contents = CardContents.ALBUMS, sort = CardSort.NAME)
    private fun rule(field: RuleField, op: RuleOp, value: String = "", value2: String = "") = CardRule(field, op, value, value2)
    private val jazz = rule(RuleField.GENRE, RuleOp.IS, "Jazz")
    private fun ids(card: PinnedCard, all: List<Album> = albums) = pickRuleAlbums(all, card, Random(1)).map { it.id }

    @Test fun pickedAlbumsComeFirstInTheirOwnOrder() {
        val picked = card.withPick(albums[4]).withPick(albums[3])
        assertEquals("Alone, they are the card", listOf("a5", "a4"), ids(picked))
        assertEquals("Then what the rules find, none twice", listOf("a5", "a4", "a2", "a6"), ids(picked.copy(rules = listOf(jazz))))
        assertEquals("At most so many together", listOf("a5", "a4", "a2"), ids(picked.copy(rules = listOf(jazz), size = 3)))
        assertEquals("Every picked one stays", listOf("a5", "a4"), ids(picked.copy(rules = listOf(jazz), size = 1)))
        assertEquals("Put on once", picked, picked.withPick(albums[3]))
        assertEquals(listOf("a4"), ids(picked.withoutPick(albums[4])))
    }

    @Test fun aPickedAlbumIsFoundAgainByItsNameOrByACopy() {
        val picked = card.withPick(albums[0]).withPick(albums[1])
        val renumbered = listOf(albums[0].copy(id = "new"), albums[1].copy(id = "primary", ids = listOf("primary", "a2")))
        assertEquals(listOf("new", "primary"), ids(picked, renumbered))
        assertEquals("One that's gone is left out", emptyList<String>(), ids(picked, albums.drop(2)))
    }

    /** Another shown library has an album of the same name: the copy that was picked goes by the album standing for it, not by the name. */
    @Test fun aPickThatBecameACopyKeepsItsOwnAlbum() {
        val all = listOf(Album("main", "Blue", artist = "Joni"), Album("other", "Blue", artist = "Joni"))
        val card = PinnedCard("c", "Mine", contents = CardContents.ALBUMS, picks = listOf(CardPick("old", "Blue", "Joni"), CardPick("other", "Blue", "Joni")))
        assertEquals(listOf("main", "other"), pickedAlbums(all, card, mapOf("old" to "main")).map { it.id })
    }

    /** An album the server gave a new id is still the one picked: it isn't added twice, and comes off. */
    @Test fun aPickWithANewIdIsStillThatAlbum() {
        val now = Album("new", "Blue", artist = "Joni")
        val card = PinnedCard("c", "Mine", contents = CardContents.ALBUMS, picks = listOf(CardPick("old", "Blue", "Joni"), CardPick("gone", "Hejira", "Joni"))).withPicksFrom(mapOf("new" to now))
        assertEquals(listOf("new", "gone"), card.picks.map { it.id })
        assertEquals(card, card.withPick(now))
        assertEquals(listOf("gone"), card.withoutPick(now).picks.map { it.id })
        assertEquals("With no library to ask they stay as they are", card, card.withPicksFrom(emptyMap()))
    }

    /** Its id is still known, as another library's copy: it's the album standing for it that is added and taken off. */
    @Test fun aPickThatBecameACopyIsAddedAndTakenOffAsTheAlbumShown() {
        val shown = Album("main", "Blue", artist = "Joni")
        val elsewhere = Album("other", "Blue", artist = "Joni")
        val saved = PinnedCard("c", "Mine", contents = CardContents.ALBUMS, picks = listOf(CardPick("copy", "Blue", "Joni"), CardPick("other", "Blue", "Joni")))
        val card = saved.withPicksFrom(mapOf("main" to shown, "copy" to shown, "other" to elsewhere))
        assertEquals("The same name in another library is an album of its own", listOf("main", "other"), card.picks.map { it.id })
        assertEquals(card, card.withPick(shown))
        assertEquals(listOf("other"), card.withoutPick(shown).picks.map { it.id })
    }

    @Test fun theLastAlbumStaysWhereNothingElseSaysWhatsOnTheCard() {
        val blue = Album("b", "Blue")
        val alone = PinnedCard("c", "Mine", contents = CardContents.ALBUMS).withPick(blue)
        assertFalse(alone.canLose(blue))
        assertTrue(alone.withPick(Album("h", "Hejira")).canLose(blue))
        assertTrue(alone.copy(rules = listOf(rule(RuleField.GENRE, RuleOp.IS, "Folk"))).canLose(blue))
    }

    @Test fun aCardOfPickedAlbumsNeedsNoRule() {
        assertNull(pinnedCardProblem(card.withPick(albums[0]), audioMuseReady = false))
        assertTrue(pinnedCardProblem(card, audioMuseReady = false).orEmpty().startsWith("Pick an album"))
        assertFalse("Not a card of songs", card.copy(contents = CardContents.SONGS).takesPicks)
        assertFalse("Nor a notice", card.copy(notice = true).takesPicks)
    }

    @Test fun aGroupIsMetTheOtherWayRound() {
        val early = rule(RuleField.YEAR, RuleOp.AT_MOST, "2002")
        val late = rule(RuleField.YEAR, RuleOp.AT_LEAST, "2006")
        val every = card.copy(rules = listOf(jazz), groups = listOf(RuleGroup(listOf(early, late))))
        assertEquals("Jazz, and early or late", listOf("a2", "a6"), ids(every))
        val any = card.copy(rules = listOf(rule(RuleField.YEAR, RuleOp.IS, "2001")), matchAll = false, groups = listOf(RuleGroup(listOf(jazz, late))))
        assertEquals("2001, or both jazz and late", listOf("a1", "a6"), ids(any))
        assertEquals("A group alone is enough", listOf("a1", "a2", "a6"), ids(card.copy(groups = listOf(RuleGroup(listOf(early, late))))))
        assertEquals("Give year a value.", pinnedCardProblem(card.copy(groups = listOf(RuleGroup(listOf(rule(RuleField.YEAR, RuleOp.IS))))), false))
    }

    @Test fun theNewerRulesOnSongsAndAlbums() {
        val song = Song("s", "Song", albumId = "a1", suffix = "flac")
        val facts = RuleFacts(
            stars = mapOf("s" to 4, "a1" to 5), likedDays = mapOf("s" to today.toEpochDay() - 10, "a1" to today.toEpochDay() - 40),
            playlists = mapOf("p1" to setOf("s", "a1"), "p2" to emptySet()), downloaded = setOf("s"), fileTypes = mapOf("a1" to setOf("mp3", "flac")),
        )
        val s = SongSubject(song, null, null, today, facts)
        val a = AlbumSubject(albums[0], today = today, facts = facts)
        val none = SongSubject(Song("other", "Other"), null, null, today, facts)
        assertTrue(rule(RuleField.STARS, RuleOp.AT_LEAST, "4").matches(s))
        assertFalse(rule(RuleField.STARS, RuleOp.AT_LEAST, "5").matches(s))
        assertTrue(rule(RuleField.STARS, RuleOp.IS, "5").matches(a))
        assertTrue("None is 0", rule(RuleField.STARS, RuleOp.IS, "0").matches(none))
        assertTrue(rule(RuleField.LIKED, RuleOp.WITHIN, "30").matches(s))
        assertFalse(rule(RuleField.LIKED, RuleOp.WITHIN, "30").matches(a))
        assertFalse("Without a heart it was never given one", rule(RuleField.LIKED, RuleOp.WITHIN, "30").matches(none))
        assertTrue(rule(RuleField.PLAYLIST, RuleOp.IN, "p2,p1", "Two, One").matches(s))
        assertTrue(rule(RuleField.PLAYLIST, RuleOp.IN, "p1", "One").matches(a))
        assertFalse(rule(RuleField.PLAYLIST, RuleOp.NOT_IN, "p1", "One").matches(s))
        assertTrue(rule(RuleField.PLAYLIST, RuleOp.NOT_IN, "p1", "One").matches(none))
        assertTrue(rule(RuleField.DOWNLOADED, RuleOp.YES).matches(s))
        assertTrue(rule(RuleField.DOWNLOADED, RuleOp.NO).matches(a))
        assertTrue(rule(RuleField.FILE_TYPE, RuleOp.IS, "FLAC").matches(s))
        assertTrue(rule(RuleField.FILE_TYPE, RuleOp.IS, "mp3").matches(a))
        assertFalse("Nothing said is no match", rule(RuleField.FILE_TYPE, RuleOp.IS, "flac").matches(none))
        assertEquals("Pick a playlist.", rule(RuleField.PLAYLIST, RuleOp.IN).problem)
        assertEquals(RuleOp.AT_LEAST, CardRule.of(RuleField.STARS).op)
    }

    @Test fun rulesAreAddedChangedAndTakenOffWhereTheyStand() {
        val year = rule(RuleField.YEAR, RuleOp.IS, "2001")
        val (one, first) = card.adding(jazz)
        val (two, inGroup) = one.adding(year, group = 0)
        val (three, second) = two.adding(jazz, group = 0)
        assertEquals(listOf(RuleSpot(0), RuleSpot(0, 0), RuleSpot(1, 0)), listOf(first, inGroup, second))
        assertEquals(year, three.ruleAt(inGroup))
        val changed = three.withRule(inGroup, year.copy(value = "2002"))
        assertEquals("2002", changed.ruleAt(inGroup)?.value)
        assertEquals(two, three.withoutRule(second))
        assertEquals("A group's last rule takes it along", one, two.withoutRule(inGroup))
        assertEquals(card, one.withoutRule(first))
        assertEquals("One that's gone changes nothing", one, one.withRule(RuleSpot(3), year).withoutRule(RuleSpot(0, 4)))
    }

    @Test fun whatACardShowsKeepsOnlyWhatFits() {
        val title = rule(RuleField.TITLE, RuleOp.CONTAINS, "love")
        val songs = PinnedCard("s", "Songs", rules = listOf(jazz, title), groups = listOf(RuleGroup(listOf(title)), RuleGroup(listOf(title, jazz))))
        val asAlbums = songs.showing(CardContents.ALBUMS)
        assertEquals(listOf(jazz), asAlbums.rules)
        assertEquals(listOf(RuleGroup(listOf(jazz))), asAlbums.groups)
        assertEquals(emptyList<CardPick>(), asAlbums.withPick(albums[0]).showing(CardContents.SONGS).picks)
        val books = asAlbums.copy(sort = CardSort.NEWEST).showing(CardContents.BOOKS)
        assertEquals(CardLook.COVER_ROWS to CardSort.ADDED, books.look to books.sort)
        assertFalse(books.hasRule)
    }

    @Test fun whatACardIsMadeOfIsOneChoice() {
        for (from in CardMedia.entries) for (to in CardMedia.entries) assertEquals("$from to $to", to, card.madeOf(from).madeOf(to).media)
        val mixes = card.madeOf(CardMedia.MIXES)
        assertEquals(CardLook.CAROUSEL to BeatsKind.FIRST.map { it.id }, mixes.look to mixes.beats)
        assertEquals("Its own look back", CardLook.TILES, mixes.madeOf(CardMedia.RADIO).look)
        val ruled = card.copy(rules = listOf(jazz)).withPick(albums[0])
        assertEquals("The one it is changes nothing", ruled, ruled.madeOf(CardMedia.ALBUMS))
        assertEquals("Songs keep the rules they can have", listOf(jazz), ruled.madeOf(CardMedia.SONGS).rules)
        assertEquals("Pick what to pin.", pinnedCardProblem(card.madeOf(CardMedia.PIN), audioMuseReady = false))
    }

    @Test fun aRuleWithoutAValueGoesAsTheCardIsSaved() {
        val empty = rule(RuleField.YEAR, RuleOp.IS)
        val yes = rule(RuleField.FAVOURITE, RuleOp.YES)
        val c = card.copy(rules = listOf(jazz, empty, yes), groups = listOf(RuleGroup(listOf(empty)), RuleGroup(listOf(jazz, empty))))
        assertEquals(card.copy(rules = listOf(jazz, yes), groups = listOf(RuleGroup(listOf(jazz)))), c.withoutEmptyRules())
    }

    @Test fun aRuleReadsAsASentence() {
        fun said(rule: CardRule) = rule.sentence.joinToString(" ") { if (it.strong) "[${it.text}]" else it.text }
        assertEquals("[Genre] is [Jazz] or [Soul]", said(rule(RuleField.GENRE, RuleOp.IS, "Jazz, Soul")))
        assertEquals("[Played] not in the last [month]", said(rule(RuleField.PLAYED, RuleOp.NOT_WITHIN, "30")))
        assertEquals("[Added] in the last [12 days]", said(rule(RuleField.ADDED, RuleOp.WITHIN, "12")))
        assertEquals("[Year] between [1990] and [1999]", said(rule(RuleField.YEAR, RuleOp.BETWEEN, "1990", "1999")))
        assertEquals("[Stars] at least [4]", said(rule(RuleField.STARS, RuleOp.AT_LEAST, "4")))
        assertEquals("In [Gym] or [Run]", said(rule(RuleField.PLAYLIST, RuleOp.IN, "1,2", "Gym, Run")))
        assertEquals("[Downloaded] yes", said(rule(RuleField.DOWNLOADED, RuleOp.YES)))
        assertEquals("[Genre] is […]", said(rule(RuleField.GENRE, RuleOp.IS)))
    }

    @Test fun whatTheCardSaysOfItself() {
        assertEquals("Albums · 1 picked", card.withPick(albums[0]).detail)
        val grouped = card.copy(rules = listOf(jazz), groups = listOf(RuleGroup(listOf(rule(RuleField.STARS, RuleOp.AT_LEAST, "4"), rule(RuleField.FAVOURITE, RuleOp.YES)))))
        assertEquals("Albums · Genre is Jazz · (Stars at least 4 or Favourite: yes)", grouped.detail)
        assertEquals("40 albums · 2 picked · 118 match", CardCount(40, 2, 118).words(grouped.withPick(albums[0])))
        assertEquals("1 album", CardCount(1, 1, 0).words(card.withPick(albums[0])))
        assertEquals("12 songs", CardCount(12, 0, 12).words(PinnedCard("s", "S", rules = listOf(jazz))))
    }

    @Test fun aCardIsKeptWholeAndOneFromBeforeStillReads() {
        val whole = card.withPick(albums[0]).copy(groups = listOf(RuleGroup(listOf(rule(RuleField.PLAYLIST, RuleOp.IN, "p1", "Gym")))))
        val json = Json { ignoreUnknownKeys = true }
        assertEquals(whole, json.decodeFromString(PinnedCard.serializer(), json.encodeToString(PinnedCard.serializer(), whole)))
        val before = json.decodeFromString(PinnedCard.serializer(), """{"id":"c","title":"Old","contents":"ALBUMS","rules":[{"field":"GENRE","op":"IS","value":"Jazz"}]}""")
        assertEquals(listOf("a2", "a4", "a6"), ids(before.copy(sort = CardSort.NAME)))
    }
}
