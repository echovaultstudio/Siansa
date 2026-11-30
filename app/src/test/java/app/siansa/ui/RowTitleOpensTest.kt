package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.siansa.data.HomeLook
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A row's title opens a list of what's in it (the owner, 30 Nov: "title tap should open a list of whatever items it
 * is"). It used to open the row's first item where the row had no page of its own, and did nothing as a carousel.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h1600dp-xxhdpi", application = Application::class)
class RowTitleOpensTest {
    @get:Rule val compose = createComposeRule()

    private val did = mutableListOf<String>()
    private fun items(n: Int) = (1..n).map { i -> HomeItem(key = "k$i", title = "Mix $i", subtitle = "40 tracks", open = { did += "open $i" }) }

    private fun row(look: HomeLook, count: Int = 4, openAll: (() -> Unit)? = null, listed: Boolean = true) {
        compose.setContent {
            SiansaTheme {
                CompositionLocalProvider(LocalOpenRow provides (if (listed) { title, items -> did += "list $title ${items.size}" } else null)) {
                    Column { HomeLookRow(look, "shortcuts", "Shortcuts", items(count), openAll = openAll) }
                }
            }
        }
    }

    @Test fun aListsTitleOpensEveryItem() {
        row(HomeLook.LIST)
        compose.onNodeWithText("Shortcuts").performClick()
        assertEquals(listOf("list Shortcuts 4"), did)
    }

    @Test fun aCarouselsTitleOpensThemToo() {
        row(HomeLook.CAROUSEL)
        compose.onNodeWithText("Shortcuts").performClick()
        assertEquals(listOf("list Shortcuts 4"), did)
    }

    /** Tiles show their first few; with more than fit, the title opens the rest (a short row is all there already). */
    @Test fun tilesTitleOpensThem() {
        row(HomeLook.TILES, count = 12)
        compose.onNodeWithText("Shortcuts").performClick()
        assertEquals(listOf("list Shortcuts 12"), did)
    }

    @Test fun coverRowsTitleOpensThem() {
        row(HomeLook.COVER_ROWS)
        compose.onNodeWithText("Shortcuts").performClick()
        assertEquals(listOf("list Shortcuts 4"), did)
    }

    @Test fun aPlayButtonOpensThem() {
        row(HomeLook.BUTTON)
        compose.onNodeWithTag("homeLookButton").performClick()
        assertEquals(listOf("list Shortcuts 4"), did)
    }

    @Test fun aRowWithItsOwnPageOpensThat() {
        row(HomeLook.LIST, openAll = { did += "its page" })
        compose.onNodeWithText("Shortcuts").performClick()
        assertEquals(listOf("its page"), did)
    }

    /** Today's mix is one thing: its title opens it, which is its songs. */
    @Test fun aRowOfOneThingOpensIt() {
        row(HomeLook.LIST, count = 1)
        compose.onNodeWithText("Shortcuts").performClick()
        assertEquals(listOf("open 1"), did)
    }

    /**
     * Home's own cards (For now, Your books, Your podcasts) too (the owner, 30 Nov: "when a card is set as it is the
     * title does not show the list. At least not for books and podcasts").
     */
    @Test fun homesOwnCardsTitleOpensThem() {
        compose.setContent {
            SiansaTheme {
                CompositionLocalProvider(LocalOpenRow provides { title, items -> did += "list $title ${items.size}" }) {
                    Column { RowListTitle("Your books", items(5)); RowListTitle("Your podcasts", items(1)) }
                }
            }
        }
        compose.onNodeWithText("Your books").performClick()
        // One thing has no list.
        compose.onNodeWithText("Your podcasts").performClick()
        assertEquals(listOf("list Your books 5"), did)
    }

    @Test fun itsLinesStillOpenTheirOwnItem() {
        row(HomeLook.LIST)
        compose.onNodeWithText("Mix 3").performClick()
        assertEquals(listOf("open 3"), did)
    }
}
