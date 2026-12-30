package app.siansa.ui

import android.app.Application
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.siansa.AppGraph
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A whole page whose songs couldn't be loaded: what its bar has, and that New picks (how to try again) is in reach. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h1600dp-xxhdpi", application = Application::class)
class PageBarTest {
    @get:Rule val compose = createComposeRule()
    private val graph = AppGraph(RuntimeEnvironment.getApplication())

    @After fun close() = graph.history.close()

    private fun page(heart: (@Composable () -> Unit)?, onNewPicks: (() -> Unit)?) = compose.setContent {
        val nav = rememberNavController()
        SiansaTheme {
            CompositionLocalProvider(LocalGraph provides graph, LocalSnack provides SnackbarHostState()) {
                NavHost(nav, "page") {
                    composable("page") {
                        CollectionPage(
                            nav = nav, title = "Rainy", color = Color.DarkGray, songs = null, error = "No answer",
                            cover = {}, header = {}, rowExtras = heart, onNewPicks = onNewPicks,
                        )
                    }
                }
            }
        }
    }

    @Test fun withoutAHeartNewPicksIsInThePlusAlsoAfterAnError() {
        var picked = 0
        page(heart = null, onNewPicks = { picked++ })
        compose.onAllNodesWithTag("newPicks").assertCountEquals(0)
        compose.onNodeWithTag("pagePlus").performClick()
        compose.onNodeWithTag("newPicks").performClick()
        compose.runOnIdle { assertEquals(1, picked) }
    }

    @Test fun withAHeartNewPicksIsOnTheBar() {
        var picked = 0
        page(heart = { DockHeart(false, "Favourite", "heart") {} }, onNewPicks = { picked++ })
        compose.onNodeWithTag("newPicks").performClick()
        compose.runOnIdle { assertEquals(1, picked) }
    }

    /** An album that couldn't be read: the heart keeps its place, and nothing can be tapped that has nothing to work on. */
    @Test fun anAlbumThatIsntReadHasAHeartThatDoesNothing() {
        page(heart = { FavouriteAlbumButton(null) }, onNewPicks = null)
        compose.onNodeWithTag("favouriteAlbum").assertIsNotEnabled()
        compose.onNodeWithTag("dockQueue").assertIsNotEnabled()
    }
}
