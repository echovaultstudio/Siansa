package app.siansa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siansa.ui.PortalPages
import app.siansa.ui.PortalPanel
import app.siansa.ui.SiansaTheme
import app.siansa.ui.Space
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The Portal's pages on a real screen: swiped, with only the name of the page shown as its title, and a row on a page keeping its swipe until its end. */
@RunWith(AndroidJUnit4::class)
class PortalSwipeTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var pager: PagerState

    private fun portal() = compose.setContent {
        SiansaTheme {
            pager = rememberPagerState { PortalPanel.entries.size }
            PortalPages(pager) { panel, top ->
                Column(Modifier.fillMaxSize().padding(top = top)) {
                    if (panel == PortalPanel.SOUND) LazyRow(Modifier.fillMaxWidth().testTag("row")) { items(8) { Box(Modifier.size(150.dp)) } }
                    Box(Modifier.fillMaxWidth().height(200.dp).testTag("page-${panel.id}"))
                }
            }
        }
    }

    private fun on(panel: PortalPanel, what: String) {
        compose.waitForIdle()
        assertEquals(what, panel.ordinal, pager.currentPage)
        for (each in PortalPanel.entries) compose.onNodeWithTag("portalTitle-${each.id}").run { if (each == panel) assertIsDisplayed() else assertIsNotDisplayed() }
        assertEquals("$what: its name at the page's edge", Space.Page.value, compose.onNodeWithTag("portalTitle-${panel.id}").getBoundsInRoot().left.value, 1f)
    }

    @Test fun pagesAreSwipedAndTheTitleSaysWhich() {
        portal()
        on(PortalPanel.SOUND, "to begin with")
        compose.onNodeWithTag("page-sound").performTouchInput { swipeLeft() }
        on(PortalPanel.VIBE, "swiped on")
        compose.onNodeWithTag("page-vibe").performTouchInput { swipeLeft() }
        on(PortalPanel.TIME, "swiped on again")
        compose.onNodeWithTag("page-time").performTouchInput { swipeRight() }
        on(PortalPanel.VIBE, "swiped back")
        compose.onNodeWithTag("portalTop").performTouchInput { swipeRight() }
        on(PortalPanel.SOUND, "the title swiped back")
    }

    @Test fun aRowKeepsItsSwipeUntilItsEnd() {
        portal()
        compose.onNodeWithTag("row").performTouchInput { swipeLeft() }
        on(PortalPanel.SOUND, "the row was swiped")
        compose.onNodeWithTag("row").performScrollToIndex(7)
        compose.onNodeWithTag("row").performTouchInput { swipeLeft() }
        on(PortalPanel.VIBE, "the row was at its end")
    }
}
