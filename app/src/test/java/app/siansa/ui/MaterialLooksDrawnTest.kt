package app.siansa.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import app.siansa.data.HomeLook
import app.siansa.data.PictureStyle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Browse, Strip, Centre, Lead and Plain draw a thing's picture whole, so in the row's own Pictures: Auto is a mix's four covers where
 * they sit well together and one cover on its own light where they don't, as on a tile; the others are what they say.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h900dp-420dpi")
class MaterialLooksDrawnTest {
    @get:Rule val compose = createComposeRule()

    /** A mix of four covers in [colours]: close to each other, or a white one beside a black one. */
    private fun mix(key: String, colours: List<Long>): HomeItem {
        val covers = colours.mapIndexed { i, c -> "$key-$i".also { CoverToneStore.put(it, CoverTones(Color(c), Color(c))) } }
        return HomeItem(key, "Mix $key", "50 songs", covers.first(), open = {}, mosaic = covers)
    }

    /** How many pictures of each kind are drawn for the five types, with the row's Pictures set to [style]. */
    private fun drawn(style: PictureStyle): Map<String, Int> {
        val well = mix("well", listOf(0xFF203F80, 0xFF24468A, 0xFF1E3A78, 0xFF284C92))
        val apart = mix("apart", listOf(0xFFFFFFFF, 0xFF000000, 0xFFC02020, 0xFF20C040))
        // No server to ask for a cover: a place for it is enough.
        val cover: CoverDraw = { _, _, modifier, _, _ -> Box(modifier) }
        compose.setContent {
            SiansaTheme {
                CompositionLocalProvider(LocalCoverDraw provides cover, LocalPictureStyle provides style) {
                    Column { for (look in HomeLook.MATERIAL) HomeLookRow(look, look.id, look.label, listOf(well, apart)) }
                }
            }
        }
        compose.waitForIdle()
        return listOf("mosaic", "glow", "cover").associateWith { compose.onAllNodesWithTag("cardPicture-$it", useUnmergedTree = true).fetchSemanticsNodes().size }
    }

    @Test fun withAutoAMixHasItsFourCoversWhereTheySitWellTogether() {
        // One of each in every one of the five types: neither is made one cover before the picture can choose.
        assertEquals(mapOf("mosaic" to 5, "glow" to 5, "cover" to 0), drawn(PictureStyle.AUTO))
    }

    @Test fun oneCoverAndFourCoversAreWhatTheySay() {
        assertEquals(mapOf("mosaic" to 0, "glow" to 0, "cover" to 10), drawn(PictureStyle.COVER))
    }
}
