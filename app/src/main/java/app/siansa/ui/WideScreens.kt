package app.siansa.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * How pages fit a screen that isn't an upright phone: a tablet, an unfolded phone, a phone on its side, half a split
 * screen. An upright phone looks as it always did. Sizes are in dp, of the app's own window.
 */

/** From this wide a window has room for more side by side than a phone does (Material's medium width). */
const val WIDE_SCREEN = 600

/** The widest now playing's cover and buttons get: past it they keep their size, in the middle. */
internal val PLAYER_WIDEST = 560.dp

private const val COVER_OF_WIDTH = 0.62f
private const val COVER_OF_HEIGHT = 0.36f
private const val COVER_MOST = 360f

private const val BOOK_OF_WIDTH = 0.48f
private const val BOOK_OF_COVER = 1.2f

private const val HERO_LEAST = 308f
private const val HERO_MOST = 360f
private const val HERO_OF_WIDTH = 0.45f
private const val HERO_OF_HEIGHT = 0.5f

private const val TILE_WIDTH = 160

/**
 * The side of the cover at the top of an album's, playlist's, mix's, radio's or podcast's page: most of an upright
 * phone's width, and never so tall that the title and Play under it are off the screen.
 */
fun pageCoverDp(width: Int, height: Int): Float = minOf(width * COVER_OF_WIDTH, height * COVER_OF_HEIGHT, COVER_MOST)

/** A book's cover, [ratio] times as tall as wide: its width. It may be a little taller than a square cover. */
fun bookCoverWidthDp(width: Int, height: Int, ratio: Float): Float =
    minOf(width * BOOK_OF_WIDTH, pageCoverDp(width, height) * BOOK_OF_COVER / ratio)

/**
 * How tall an artist's picture is: three quarters of a phone's width (shorter, faces lost their top; taller left too much
 * room above the songs), more on a wide screen, so it isn't a strip, and at most half the screen's height.
 */
fun heroHeightDp(width: Int, height: Int): Float =
    minOf((width * HERO_OF_WIDTH).coerceIn(HERO_LEAST, HERO_MOST), height * HERO_OF_HEIGHT)

/** Tiles across a grid on a window [width] wide: [GRID_COLUMNS] on a phone, then one for about every [TILE_WIDTH]. */
fun columnsFor(width: Int): Int = if (width < WIDE_SCREEN) GRID_COLUMNS else (width / TILE_WIDTH).coerceAtLeast(GRID_COLUMNS + 1)

/**
 * The columns of a Home row's cover grid set to [chosen] columns on a phone, on a window [width] wide with [items] to
 * show: as many times more as every grid has there, never more than there are items to fill a line with.
 */
fun coverGridColumns(chosen: Int, width: Int, items: Int): Int =
    (chosen * columnsFor(width) / GRID_COLUMNS).coerceAtMost(items).coerceAtLeast(chosen)

/** Whether a player has its cover beside its buttons, not over them: a window wider than tall, with room for both. */
fun playerSideBySide(width: Int, height: Int): Boolean = width >= WIDE_SCREEN && width > height

@Composable
@ReadOnlyComposable
internal fun pageCoverSize(): Dp = LocalConfiguration.current.run { pageCoverDp(screenWidthDp, screenHeightDp) }.dp

@Composable
@ReadOnlyComposable
internal fun heroHeight(): Dp = LocalConfiguration.current.run { heroHeightDp(screenWidthDp, screenHeightDp) }.dp

/** The biggest square the room allows, by its width and its height. */
internal fun Modifier.biggestSquare(): Modifier = layout { measurable, constraints ->
    val side = minOf(constraints.maxWidth, constraints.maxHeight)
    val placed = measurable.measure(Constraints.fixed(side, side))
    layout(side, side) { placed.place(0, 0) }
}

/**
 * A player's page, as an upright phone or a tablet has it: [cover] with the [topRow] over it, and the [controls] under
 * them, no wider than [PLAYER_WIDEST]. With [beside], the top row runs along the top and the cover and the controls stand
 * next to each other. [cover] gets the room to fill, and the top row to place over the cover, or none where it stands above.
 */
@Composable
internal fun PlayerPage(
    beside: Boolean,
    topGap: Dp,
    topRow: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    cover: @Composable (modifier: Modifier, topRow: (@Composable () -> Unit)?) -> Unit,
    controls: @Composable ColumnScope.() -> Unit,
) {
    if (!beside) {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = PLAYER_WIDEST).fillMaxHeight()) {
                cover(Modifier.weight(1f).fillMaxWidth(), topRow)
                controls()
            }
        }
        return
    }
    Column(modifier) {
        Spacer(Modifier.height(topGap))
        topRow()
        Row(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.Large, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // A cover swiped away goes out at the edge of its own half, not across the buttons.
            Box(Modifier.weight(1f, fill = false).widthIn(max = PLAYER_WIDEST).fillMaxHeight().clipToBounds()) {
                cover(Modifier.fillMaxHeight().fillMaxWidth(), null)
            }
            Column(Modifier.weight(1f, fill = false).widthIn(max = PLAYER_WIDEST).testTag("playerBeside"), content = controls)
        }
    }
}
