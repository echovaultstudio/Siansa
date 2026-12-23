package app.siansa.ui

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import app.siansa.data.LookVariant
import app.siansa.data.PictureColours
import app.siansa.data.PictureStyle
import app.siansa.net.BeatsCovers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The picture on a shortcut: the cover the row's Pictures say, in every layout of the tiles. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-420dpi", application = Application::class)
class ShortcutPicturesTest {
    @get:Rule val compose = createComposeRule()

    // The row's own Colour is asked for, as it is without the try-out.
    @org.junit.Before fun rowsOwn() { CardTrial.coversOnly = false }
    @org.junit.After fun asItWas() { CardTrial.coversOnly = true }

    private val own = BeatsCovers.idOf("api/mixes/cover/k?user=max&v=1", named = true)!!
    private val tile = GridTile("k", "On repeat", "album", Color.Red to Color.Blue, onClick = {}, covers = listOf("album"), own = own)

    /** Every cover drawn for [tile], in turn in each layout, with [pictures] chosen. */
    private fun drawn(pictures: PictureStyle): Map<LookVariant?, Set<String?>> {
        val asked = (listOf(null) + LookVariant.WIDE).associateWith { mutableSetOf<String?>() }
        // Its colours read before, as on Home once it was drawn.
        CoverToneStore.put("album", CoverTones(Color.Red, Color.Red, emptyList()))
        compose.setContent {
            SiansaTheme {
                for ((variant, ids) in asked) {
                    val draw: CoverDraw = { id, _, _, _, _ -> ids += id }
                    CompositionLocalProvider(LocalCoverDraw provides draw, LocalPictureStyle provides pictures, LocalPictureColours provides PictureColours.GLOW) {
                        ShortcutTiles(listOf(tile), variant)
                    }
                }
            }
        }
        compose.waitForIdle()
        return asked
    }

    @Test fun siansaBeatsCoverInEveryLayout() {
        val drawn = drawn(PictureStyle.BEATS)
        val small = setOf<String?>(BeatsCovers.drawn(own, tiny = true, colour = "glow"))
        assertEquals(small, drawn[null])
        assertEquals(small, drawn[LookVariant.WIDE])
    }

    @Test fun itsAlbumsCoverWhenThatIsChosen() {
        for ((variant, ids) in drawn(PictureStyle.COVER)) assertEquals("$variant", setOf<String?>("album"), ids)
    }
}
