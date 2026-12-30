package app.siansa.ui

import android.app.Application
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import android.os.Looper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.siansa.AppGraph
import app.siansa.data.Album
import app.siansa.data.LibraryRepository
import app.siansa.data.Song
import app.siansa.mix.CardContents
import app.siansa.mix.CardCount
import app.siansa.mix.CardRule
import app.siansa.mix.CardSort
import app.siansa.mix.PinnedCard
import app.siansa.mix.RuleField
import app.siansa.mix.RuleGroup
import app.siansa.mix.RuleLibrary
import app.siansa.mix.RuleOp
import app.siansa.mix.matches
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A card's page and Add to a card, over a small library: what's tapped is what the card then holds (issue #2093). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h2400dp-xxhdpi", application = Application::class)
class CardBuilderTest {
    @get:Rule val compose = createComposeRule()
    private val graph = AppGraph(RuntimeEnvironment.getApplication())

    @Before fun library() = runBlocking {
        val albums = (1..6).map { Album("a$it", "Album $it", artist = "Artist $it", artistId = "r$it", genre = if (it % 2 == 0) "Jazz" else "Rock", year = 2000 + it, songCount = 1) }
        val songs = albums.map { a -> Song("s-${a.id}", "Song of ${a.name}", artist = a.artist, artistId = a.artistId, album = a.name, albumId = a.id, genre = a.genre, year = a.year, durationSec = 200, starred = a.id == "a2", suffix = if (a.id == "a4") "mp3" else "flac") }
        graph.library.putAlbumsAndSongs(albums, songs, emptyList(), emptyList())
        graph.library.showFolders(emptySet())
        graph.library.putMeta(LibraryRepository.META_SYNCED_AT, "1")
        graph.library.refreshStatus()
    }

    @After fun close() = graph.history.close()

    private fun card(vararg rules: CardRule) = PinnedCard("c", "Mine", contents = CardContents.ALBUMS, rules = rules.toList(), sort = CardSort.NAME)
    private fun albumsOf(card: PinnedCard) = runBlocking { graph.pinnedCards.content(card) }.albums.map { it.id }

    private fun settle(tag: String, there: Boolean = true) = compose.waitUntil(10_000) {
        shadowOf(Looper.getMainLooper()).idle()
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() == there
    }
    private fun says(tag: String, text: String) = compose.waitUntil(10_000) {
        shadowOf(Looper.getMainLooper()).idle()
        compose.onAllNodes(hasTestTag(tag).and(hasText(text))).fetchSemanticsNodes().isNotEmpty()
    }
    private fun tap(tag: String) { settle(tag); compose.onAllNodesWithTag(tag).onFirst().performSemanticsAction(SemanticsActions.OnClick) }

    private fun editor(id: String) = compose.setContent {
        val nav = rememberNavController()
        SiansaTheme {
            CompositionLocalProvider(LocalGraph provides graph) {
                NavHost(nav, "editor") { composable("editor") { CardEditorScreen(nav, id) } }
            }
        }
    }

    @Test fun theRulesAreAnsweredFromTheLibrary() {
        assertEquals(listOf("a2"), albumsOf(card(CardRule(RuleField.FAVOURITE, RuleOp.YES))))
        assertEquals(listOf("a4"), albumsOf(card(CardRule(RuleField.FILE_TYPE, RuleOp.IS, "mp3"))))
        assertEquals("Nothing is downloaded", emptyList<String>(), albumsOf(card(CardRule(RuleField.DOWNLOADED, RuleOp.YES))))
        val list = runBlocking { graph.localPlaylists.create("Gym", graph.library.songs(listOf("s-a1", "s-a4"))) }
        val inGym = card(CardRule(RuleField.PLAYLIST, RuleOp.IN, list.id, "Gym"))
        assertEquals(listOf("a1", "a4"), albumsOf(inGym))
        assertEquals("Its songs, on a card of songs", setOf("s-a1", "s-a4"),
            runBlocking { graph.pinnedCards.content(inGym.copy(contents = CardContents.SONGS)) }.songs.map { it.id }.toSet())
        runBlocking { graph.localPlaylists.delete(list.id) }
        assertEquals("A playlist that's gone has nothing on it, at once", emptyList<String>(), albumsOf(inGym))
    }

    @Test fun theCountIsWhatHomeShows() {
        val picked = card(CardRule(RuleField.GENRE, RuleOp.IS, "Jazz")).copy(size = 3, sort = CardSort.RANDOM, picks = runBlocking { graph.library.album("a5") }.let { card().withPick(it!!).picks })
        val on = albumsOf(picked)
        assertEquals("a5", on.first())
        assertEquals(CardCount(on.size, 1, 3), runBlocking { RuleLibrary(graph).count(picked) })
    }

    /** What the card looks like comes right under its name, ahead of what's in it. */
    @Test fun lookIsRightUnderTheName() {
        editor("new")
        settle("pinnedTitle")
        fun top(tag: String) = compose.onNodeWithTag(tag).getBoundsInRoot().top
        assertTrue(top("pinnedTitle") < top("rowLook"))
        assertTrue(top("rowLook") < top("kind-SONGS"))
    }

    /** Delete card is at the foot of a card's own page, asks first, and isn't there on a new one. */
    @Test fun aCardIsDeletedOnItsPage() {
        runBlocking { graph.pinnedCards.add(card(CardRule(RuleField.GENRE, RuleOp.IS, "Jazz"))) }
        editor("c")
        settle("takeOff")
        compose.onNodeWithTag("takeOff").performScrollTo()
        compose.onNodeWithText("Delete card").assertExists()
        tap("takeOff")
        settle("takeOffHome")
        compose.onNodeWithText("Keep").performSemanticsAction(SemanticsActions.OnClick)
        settle("takeOffHome", there = false)
        assertEquals("Kept", 1, runBlocking { graph.pinnedCards.all() }.size)
        tap("takeOff")
        tap("takeOffHome")
        compose.waitUntil(10_000) { shadowOf(Looper.getMainLooper()).idle(); runBlocking { graph.pinnedCards.all() }.isEmpty() }
    }

    @Test fun aNewCardHasNothingToDelete() {
        editor("new")
        settle("rowLook")
        compose.onNodeWithTag("takeOff").assertDoesNotExist()
    }

    @Test fun aCardIsBuiltFromARuleAGroupAndPickedAlbums() {
        editor("new")
        settle("pinnedTitle")
        compose.onNodeWithTag("pinnedTitle").performTextInput("Mine")
        tap("kind-ALBUMS")
        // A genre by its name is a whole rule at once.
        tap("addRule")
        settle("ruleSearch")
        compose.onNodeWithTag("ruleSearch").performTextInput("jazz")
        tap("ruleNamed")
        says("cardCount", "3 albums")
        tap("addGroup")
        tap("field-YEAR")
        settle("ruleValue")
        compose.onNodeWithTag("ruleValue").performTextInput("2002")
        says("ruleCount", "1 album · 3 without")
        // A tap on the rule's own line closes it as Done does.
        tap("group-0-rule-0")
        settle("ruleEditor", there = false)
        tap("addToGroup-0")
        tap("field-FILE_TYPE")
        settle("ruleValue")
        compose.onNodeWithTag("ruleValue").performTextInput("mp3")
        says("ruleCount", "2 albums · 1 without")
        tap("ruleDone")
        settle("ruleEditor", there = false)
        compose.onNodeWithTag("albumPickerSearch").performTextInput("Album 5")
        settle("mediaRow")
        tap("mediaRow")
        settle("pickedAlbum")
        says("cardCount", "3 albums · 1 picked")
        tap("sort-NAME")
        compose.onNodeWithTag("rowLook").performScrollTo().performScrollToNode(hasTestTag("homeLook-list"))
        tap("homeLook-list")
        tap("cardEditorSave")
        compose.waitUntil(10_000) { shadowOf(Looper.getMainLooper()).idle(); runBlocking { graph.pinnedCards.all() }.isNotEmpty() }
        val saved = runBlocking { graph.pinnedCards.all() }.single()
        assertEquals(listOf("a5"), saved.picks.map { it.id })
        assertEquals(CardSort.NAME to app.siansa.data.HomeLook.LIST, saved.sort to saved.homeLook)
        assertEquals(listOf(CardRule(RuleField.GENRE, RuleOp.IS, "Jazz")), saved.rules)
        assertEquals(listOf(RuleGroup(listOf(CardRule(RuleField.YEAR, RuleOp.IS, "2002"), CardRule(RuleField.FILE_TYPE, RuleOp.CONTAINS, "mp3")))), saved.groups)
        assertEquals(setOf("a5", "a2", "a4"), albumsOf(saved).toSet())
    }

    /** Nothing shows in between: Arrange Home isn't left first, and is there again on the way back. */
    @Test fun arrangeHomeOpensACardsPageStraightAway() {
        runBlocking { graph.pinnedCards.add(card(CardRule(RuleField.GENRE, RuleOp.IS, "Jazz"))) }
        // First, so its cog is the first one on the page.
        graph.settings.setHomeRows(listOf(app.siansa.data.HomeRow.card("c")) + app.siansa.data.HomeSection.default.map(app.siansa.data.HomeRow::of))
        lateinit var nav: androidx.navigation.NavHostController
        val seen = mutableListOf<String?>()
        compose.setContent {
            nav = rememberNavController()
            SiansaTheme {
                CompositionLocalProvider(LocalGraph provides graph) {
                    NavHost(nav, "home") {
                        composable("home") { }
                        composable("arrange") { ArrangeHomePage(nav) }
                        composable("settings/cards/edit/{id}") { CardEditorScreen(nav, it.arguments?.getString("id")!!) }
                    }
                }
            }
        }
        compose.runOnIdle {
            nav.navigate("arrange")
            nav.addOnDestinationChangedListener { _, to, _ -> seen += to.route }
        }
        for ((cog, page) in listOf("createCard" to "new", "homeLookCog" to "c")) {
            seen.clear()
            tap(cog)
            settle("cardEditor")
            assertEquals(listOf("settings/cards/edit/{id}"), seen.filter { it != "arrange" })
            assertEquals(page, nav.currentBackStackEntry?.arguments?.getString("id"))
            compose.runOnIdle { nav.popBackStack() }
            settle("arrangeHomePage")
        }
    }

    @Test fun aRuleLeftWithoutAValueGoes() {
        editor("new")
        tap("addRule")
        tap("field-YEAR")
        settle("ruleEditor")
        tap("ruleDone")
        settle("ruleEditor", there = false)
        settle("rule-0", there = false)
    }

    @Test fun aPlaylistIsPinnedFromTheSamePage() {
        runBlocking { graph.localPlaylists.create("Gym", graph.library.songs(listOf("s-a1"))) }
        editor("new")
        tap("kind-PIN")
        settle("cardPageSearch")
        compose.onNodeWithTag("cardPageSearch").performTextInput("gym")
        compose.waitUntil(10_000) { shadowOf(Looper.getMainLooper()).idle(); compose.onAllNodesWithTag("mediaRow").fetchSemanticsNodes().size == 1 }
        tap("mediaRow")
        settle("cardPageSearch", there = false)
        tap("cardEditorSave")
        compose.waitUntil(10_000) { shadowOf(Looper.getMainLooper()).idle(); runBlocking { graph.pinnedCards.all() }.isNotEmpty() }
        val saved = runBlocking { graph.pinnedCards.all() }.single()
        assertEquals("Gym", saved.title)
        assertEquals(app.siansa.mix.PinnedPage.PLAYLIST, saved.pinnedPage)
    }

    @Test fun anAlbumIsPutOnACardAndTakenOff() {
        val album = runBlocking { graph.library.album("a3") }!!
        runBlocking { graph.pinnedCards.add(card(CardRule(RuleField.GENRE, RuleOp.IS, "Jazz"))); graph.pinnedCards.add(PinnedCard("songs", "Songs")) }
        val said = mutableListOf<String?>()
        compose.setContent { SiansaTheme { CompositionLocalProvider(LocalGraph provides graph) {
            androidx.compose.runtime.key(said.size) { AddToCardDialog(album) { said += it } }
        } } }
        settle("addToCard")
        assertEquals("Only cards of albums", 1, compose.onAllNodesWithTag("addToCard").fetchSemanticsNodes().size)
        tap("addToCard")
        compose.waitUntil(10_000) { shadowOf(Looper.getMainLooper()).idle(); said.isNotEmpty() }
        assertEquals("Added to Mine", said.single())
        assertEquals(listOf("a3", "a2", "a4", "a6"), albumsOf(runBlocking { graph.pinnedCards.get("c") }!!))
        assertTrue(runBlocking { graph.pinnedCards.get("songs") }!!.picks.isEmpty())
    }

    /** Without its one album a card with no rule would be the whole library. */
    @Test fun aCardsOnlyAlbumIsntTakenOffFromTheAlbumsMenu() {
        val album = runBlocking { graph.library.album("a3") }!!
        runBlocking { graph.pinnedCards.add(card().withPick(album)) }
        val said = mutableListOf<String?>()
        compose.setContent { SiansaTheme { CompositionLocalProvider(LocalGraph provides graph) { AddToCardDialog(album) { said += it } } } }
        tap("addToCard")
        compose.waitUntil(10_000) { shadowOf(Looper.getMainLooper()).idle(); said.isNotEmpty() }
        assertTrue(said.single()!!.contains("Delete the card"))
        assertEquals(listOf("a3"), albumsOf(runBlocking { graph.pinnedCards.get("c") }!!))
    }

    @Test fun moreOfWhatsFoundIsATapAway() {
        editor("new")
        tap("kind-ALBUMS")
        runBlocking { graph.library.putAlbumsAndSongs((1..8).map { Album("b$it", "Blue $it", artist = "Joni") }, emptyList(), emptyList(), emptyList()) }
        settle("albumPickerSearch")
        compose.onNodeWithTag("albumPickerSearch").performTextInput("Blue")
        settle("moreFound")
        assertEquals(FOUND_MOST, compose.onAllNodesWithTag("mediaRow").fetchSemanticsNodes().size)
        tap("moreFound")
        settle("moreFound", there = false)
        assertEquals(8, compose.onAllNodesWithTag("mediaRow").fetchSemanticsNodes().size)
    }

    @Test fun oneGroupLeftAloneStillSaysAllOrAny() {
        val group = RuleGroup(listOf(CardRule(RuleField.YEAR, RuleOp.IS, "2002"), CardRule(RuleField.YEAR, RuleOp.IS, "2004")))
        runBlocking { graph.pinnedCards.add(card().copy(groups = listOf(group))) }
        editor("c")
        settle("matchAny")
    }

    @Test fun aNameWithACommaIsOneNameInItsRule() {
        val rule = RuleChoices(labels = listOf("Foo Records, Inc.")).named("foo", CardContents.ALBUMS).single()
        assertEquals("Foo Records  Inc.", rule.value)
        assertTrue(rule.matches(app.siansa.mix.AlbumSubject(Album("x", "X", labels = listOf("Foo Records, Inc.")), false, null)))
    }
}
