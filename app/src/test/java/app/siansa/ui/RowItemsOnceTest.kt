package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.siansa.data.HomeLook
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A Home row handed the same thing twice shows it once: two cards with one key stopped Home as it drew them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h1600dp-xxhdpi", application = Application::class)
class RowItemsOnceTest {
    @get:Rule val compose = createComposeRule()

    private fun item(key: String) = HomeItem(key, "Album $key", "Artist", "cover-$key", open = {})
    private val twice = listOf(item("a"), item("a"), item("b"))

    @Test fun everyCardTypeDrawsARowWithADouble() {
        var look by mutableStateOf(HomeLook.entries.first())
        compose.setContent {
            SiansaTheme { CompositionLocalProvider(LocalCoverDraw provides { _, _, _, _, _ -> }) { Column { HomeLookRow(look, "row", "A row", twice) } } }
        }
        for (one in HomeLook.entries) {
            look = one
            compose.waitForIdle()
        }
    }

    /** The page the row's title opens lists what it's given, by the same keys. */
    @Test fun theRowsOwnListHasItOnce() {
        var listed = emptyList<HomeItem>()
        compose.setContent {
            SiansaTheme {
                CompositionLocalProvider(LocalCoverDraw provides { _, _, _, _, _ -> }, LocalOpenRow provides { _, items -> listed = items }) {
                    Column { HomeLookRow(HomeLook.LIST, "row", "A row", twice) }
                }
            }
        }
        compose.onNodeWithText("A row").performClick()
        assertEquals(listOf("a", "b"), listed.map { it.key })
    }
}
