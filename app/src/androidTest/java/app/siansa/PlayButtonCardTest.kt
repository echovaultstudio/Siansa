package app.siansa

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siansa.ui.SiansaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A play button card (issue #730): the card opens, only its ▶ plays, and there's no arrow. */
@RunWith(AndroidJUnit4::class)
class PlayButtonCardTest {
    @get:Rule val compose = createComposeRule()

    /** A wide card: the card opens, only its ▶ plays. */
    @Test fun onlyThePlayOfASlimCardPlays() {
        var opened = 0
        var played = 0
        val items = (1..6).map { app.siansa.ui.HomeItem("a$it", "Album $it", "Artist", open = {}) }
        compose.setContent {
            SiansaTheme {
                Column {
                    androidx.compose.runtime.CompositionLocalProvider(app.siansa.ui.LocalLookVariant provides app.siansa.data.LookVariant.WIDE) {
                        app.siansa.ui.HomeLookRow(app.siansa.data.HomeLook.GRID, "added", "Recently added", items, openAll = { opened++ }, play = { played++ })
                    }
                }
            }
        }
        compose.onNodeWithText("Recently added").performClick()
        assertEquals("a tap on the name opens the row", 1 to 0, opened to played)
        compose.onNodeWithTag("slimCardPlay", useUnmergedTree = true).performClick()
        assertEquals("a tap on ▶ plays", 1 to 1, opened to played)
    }

    /** A list (issue #789): a line opens its album and its ▶ plays it; a radio, which plays when it's opened, has no ▶. */
    @Test fun aListsLineOpensAndItsPlayPlays() {
        var opened = 0
        var played = 0
        var radioOpened = 0
        val items = listOf(
            app.siansa.ui.HomeItem("a1", "Album one", "Artist", open = { opened++ }, play = { played++ }, meta = "11 songs"),
            app.siansa.ui.HomeItem("r1", "Melancholy radio", open = { radioOpened++ }),
        )
        compose.setContent {
            SiansaTheme { Column { app.siansa.ui.HomeLookRow(app.siansa.data.HomeLook.LIST, "recent", "Recently played", items, openAll = {}) } }
        }
        compose.onNodeWithText("Album one").performClick()
        assertEquals("a tap on the line opens the album", 1 to 0, opened to played)
        assertEquals("one ▶, the album's", 1, compose.onAllNodesWithTag("listLinePlay").fetchSemanticsNodes().size)
        compose.onAllNodesWithTag("listLinePlay")[0].performClick()
        assertEquals("a tap on ▶ plays it", 1 to 1, opened to played)
        compose.onNodeWithText("Melancholy radio").performClick()
        assertEquals(1, radioOpened)
    }
}
