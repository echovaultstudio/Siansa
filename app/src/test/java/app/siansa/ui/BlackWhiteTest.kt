package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.test.junit4.createComposeRule
import app.siansa.data.PictureColours
import app.siansa.mix.CardRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A row of Home set to black and white draws its pictures without colour, and no other row's. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BlackWhiteTest {
    @get:Rule val compose = createComposeRule()

    @Test fun onlyTheRowSetToItLosesItsPicturesColour() {
        val own = ColorFilter.tint(Color.Red)
        val drawn = mutableMapOf<String, ColorFilter?>()
        compose.setContent {
            LazyColumn {
                titledItem(CardRow(blackWhite = true), PictureColours.COVERS, "grey") {
                    drawn["grey"] = pictureFilter(null)
                    // A picture with a filter of its own keeps it.
                    drawn["own"] = pictureFilter(own)
                }
                titledItem(CardRow(), PictureColours.COVERS, "plain") { drawn["plain"] = pictureFilter(null) }
            }
        }
        compose.waitForIdle()
        assertNotNull(drawn["grey"])
        assertEquals(own, drawn["own"])
        assertEquals(setOf("grey", "own", "plain"), drawn.keys)
        assertNull(drawn["plain"])
    }
}
