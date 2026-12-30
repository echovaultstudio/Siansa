package app.siansa.ui

import android.app.Application
import android.os.Looper
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.siansa.AppGraph
import app.siansa.data.AppJson
import app.siansa.data.Users
import app.siansa.mix.PinnedCard
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/** A card is on Home once, however often Add is tapped: two with one id stopped Home at every start. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h1600dp-xxhdpi", application = Application::class)
class CardAddedOnceTest {
    @get:Rule val compose = createComposeRule()
    private val app = RuntimeEnvironment.getApplication()
    private val graph = AppGraph(app)

    @After fun close() = graph.history.close()

    private fun ids() = runBlocking { graph.pinnedCards.all() }.map { it.id }

    @Test fun twoTapsOnAddMakeOneCardAndGoBackOnePage() {
        lateinit var nav: NavHostController
        compose.setContent {
            nav = rememberNavController()
            SiansaTheme {
                CompositionLocalProvider(LocalGraph provides graph) {
                    NavHost(nav, "home") {
                        composable("home") { Text("Home") }
                        composable("arrange") { Text("Arrange") }
                        composable("editor") { CardEditorScreen(nav, "new") }
                    }
                }
            }
        }
        compose.runOnUiThread { nav.navigate("arrange"); nav.navigate("editor") }
        compose.onNodeWithTag("pinnedTitle").performTextInput("Mine")
        compose.onNodeWithTag("kind-MIXES").fetchSemanticsNode().config[SemanticsActions.OnClick].action!!.let { compose.runOnUiThread { it() } }
        val top = compose.onNodeWithTag("cardEditorSave").fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        // Before the first tap's card is written, as two quick taps are.
        compose.runOnUiThread { top(); top() }
        compose.waitUntil(10_000) { shadowOf(Looper.getMainLooper()).idle(); nav.currentDestination?.route != "editor" }
        // Room for a second save, were there one, to be written and to go back once more.
        repeat(20) { Thread.sleep(10); shadowOf(Looper.getMainLooper()).idle() }
        assertEquals("arrange", nav.currentDestination?.route)
        assertEquals(1, ids().size)
    }

    @Test fun addingACardAgainKeepsOne() {
        val card = PinnedCard.new("Mine")
        val other = PinnedCard.new("Other")
        runBlocking { graph.pinnedCards.run { add(card); add(other); add(card.copy(title = "Mine now")) } }
        assertEquals(listOf(card.id, other.id), ids())
        assertEquals("Mine now", runBlocking { graph.pinnedCards.get(card.id) }?.title)
    }

    /** A phone that already has the card twice opens again: the first is kept, and the next change writes it so. */
    @Test fun aCardKeptTwiceIsReadOnce() {
        val card = PinnedCard.new("Mine")
        val other = PinnedCard.new("Other")
        val file = File(app.filesDir, Users.scoped("pinned_cards.json"))
        file.writeText(AppJson.encodeToString(ListSerializer(PinnedCard.serializer()), listOf(card, other, card)))
        assertEquals(listOf(card.id, other.id), ids())
        assertEquals(listOf(card.id, other.id), graph.pinnedCards.state.value?.map { it.id })
        runBlocking { graph.pinnedCards.setShown(other.id, false) }
        assertEquals(2, AppJson.decodeFromString(ListSerializer(PinnedCard.serializer()), file.readText()).size)
    }
}
