package app.siansa.ui

import android.app.Application
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import app.siansa.data.NavTab
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Floating bar's tabs are tapped without a flash behind them. A flash isn't drawn off a phone, so that it's gone
 * can't be checked here: this keeps what must stay, a tap opens the tab, and the open one says it's chosen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h900dp-420dpi")
class FloatingBarTapTest {
    @get:Rule val compose = createComposeRule()

    @Test fun aTapStillOpensTheTabAndTheOpenOneIsChosen() {
        val opened = mutableListOf<NavTab>()
        compose.setContent { SiansaTheme { FloatingTabs(NavTab.default, NavTab.HOME.route, labels = true, onTab = { opened += it }) } }
        compose.onNodeWithTag("floatingTab-${NavTab.HOME.route}").assertIsSelected()
        compose.onNodeWithTag("floatingTab-${NavTab.SEARCH.route}").performClick()
        assertEquals(listOf(NavTab.SEARCH), opened)
    }
}
