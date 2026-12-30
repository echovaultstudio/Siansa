package app.siansa.screenshots

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import app.siansa.data.CoverGridSize
import app.siansa.data.Song
import app.siansa.ui.Corner
import app.siansa.ui.HomeCoverGrid
import app.siansa.ui.HomeFeaturedGrid
import app.siansa.ui.HomeItem
import app.siansa.ui.PlayerPage
import app.siansa.ui.Space
import app.siansa.ui.TitleRow
import app.siansa.ui.biggestSquare
import app.siansa.ui.playerSideBySide

/** A tablet on its side, in dp, and how much smaller it's drawn to fit a phone's picture. */
private const val TABLET_WIDTH = 1280
private const val TABLET_HEIGHT = 800
private const val TABLET_SCALE = 0.28f

/** [content] as a tablet on its side has it. */
@Composable
private fun OnTablet(content: @Composable () -> Unit) = WithCovers(TABLET_SCALE) {
    val tablet = Configuration(LocalConfiguration.current).apply { screenWidthDp = TABLET_WIDTH; screenHeightDp = TABLET_HEIGHT }
    CompositionLocalProvider(LocalConfiguration provides tablet, content = content)
}

/** Now playing on a tablet: the top row along the top, the cover beside the song and its buttons. */
@Composable
internal fun TabletPlayerScene() = ScreenshotTest.OnPlayer {
    OnTablet {
        PlayerPage(
            beside = playerSideBySide(TABLET_WIDTH, TABLET_HEIGHT),
            topGap = Space.Section,
            topRow = { Text("Playing from album", color = Color.White) },
            modifier = Modifier.fillMaxWidth().height(TABLET_HEIGHT.dp).padding(horizontal = Space.Section),
            cover = { place, _ ->
                Box(place.padding(vertical = Space.Page), contentAlignment = Alignment.Center) {
                    Box(Modifier.biggestSquare().clip(RoundedCornerShape(Corner.Piece)).background(Color(0xFF7A3B2E)))
                }
            },
        ) {
            TitleRow(Song(id = "s1", title = "Harbour Lights at the uncharacteristically long quay", artist = "The Quiet Tide"), liked = true, stars = 4, onArtist = {}) {}
        }
    }
}

/** Home's grids on a tablet: more across than a phone's, one featured with the small ones all beside it. */
@Composable
internal fun TabletGridsScene() = OnTablet {
    val covers = listOf("a", "b", "c", "d")
    val items = (1..15).map { i ->
        HomeItem("t$i", if (i == 2) "An Extraordinarily Long Album Name" else "Album $i", "Deftones", covers[i % covers.size], open = {})
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.Section)) {
        HomeCoverGrid("Recently added", items, CoverGridSize(3, 2))
        HomeFeaturedGrid("Made for you", items)
    }
}
