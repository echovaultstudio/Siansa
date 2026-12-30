package app.siansa.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.LayoutCoordinates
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

/** An upright phone's window is at least this many times as tall as wide, its bars left out: a short one (16:9) too. */
private const val UPRIGHT = 1.45f

private fun uprightPhone(width: Int, height: Int): Boolean = width < WIDE_SCREEN && height >= width * UPRIGHT

/** The narrowest a player's buttons get beside the cover: the five in the middle row (276 dp) and a little air. */
private val CONTROLS_LEAST = 288.dp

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

/** The fewest columns a featured grid has room for on a wide screen: the featured card's two, and three small ones a line. */
private const val FEATURED_LEAST = 5

/**
 * The side of the cover at the top of an album's, playlist's, mix's, radio's or podcast's page: most of an upright
 * phone's width, and never so tall that the title and Play under it are off the screen.
 */
fun pageCoverDp(width: Int, height: Int): Float =
    if (uprightPhone(width, height)) width * COVER_OF_WIDTH else minOf(width * COVER_OF_WIDTH, height * COVER_OF_HEIGHT, COVER_MOST)

/** A book's cover, [ratio] times as tall as wide: its width. It may be a little taller than a square cover. */
fun bookCoverWidthDp(width: Int, height: Int, ratio: Float): Float =
    if (uprightPhone(width, height)) width * BOOK_OF_WIDTH else minOf(width * BOOK_OF_WIDTH, pageCoverDp(width, height) * BOOK_OF_COVER / ratio)

/**
 * How tall an artist's picture is: three quarters of a phone's width (shorter, faces lost their top; taller left too much
 * room above the songs), more on a wide screen, so it isn't a strip, and at most half the screen's height.
 */
fun heroHeightDp(width: Int, height: Int): Float =
    if (uprightPhone(width, height)) HERO_LEAST else minOf((width * HERO_OF_WIDTH).coerceIn(HERO_LEAST, HERO_MOST), height * HERO_OF_HEIGHT)

/** How much of its usual way an artist's picture [height] dp tall thins out over: all of it at a phone's height or more. */
internal fun heroFadeShare(height: Float): Float = (height / HERO_LEAST).coerceAtMost(1f)

/** Tiles across a grid on a window [width] wide: [GRID_COLUMNS] on a phone, then one for about every [TILE_WIDTH]. */
fun columnsFor(width: Int): Int = if (width < WIDE_SCREEN) GRID_COLUMNS else (width / TILE_WIDTH).coerceAtLeast(GRID_COLUMNS + 1)

/** The fewest columns a Home row of few cards spreads over, where [most] have room: bigger tiles, but not giant ones. */
internal fun fewestColumns(most: Int): Int = (most * 2 + 2) / 3

/**
 * The columns of a Home row's cover grid, and how many of its [items] it shows, on a window [width] wide: [chosen] columns
 * and [rows] on a phone. On a wide screen as many times more columns as every grid has there, in whole lines, and never
 * fewer cards than a phone shows: a column or two more where that takes it.
 */
fun coverGridFit(chosen: Int, rows: Int, width: Int, items: Int): Pair<Int, Int> {
    val onPhone = minOf(items, chosen * rows)
    if (width < WIDE_SCREEN) return chosen to onPhone
    val most = maxOf(chosen, chosen * columnsFor(width) / GRID_COLUMNS)
    if (items <= most) return maxOf(items, fewestColumns(most)) to items
    fun whole(columns: Int) = minOf(items / columns, rows) * columns
    val columns = (most..most + most / 2).firstOrNull { whole(it) >= onPhone } ?: return most to minOf(items, most * rows)
    return columns to whole(columns)
}

/**
 * The columns of a featured cover grid on a window [width] wide, and how many small squares each line beside the featured one
 * has: one on a phone (the rest go under). On a wide screen all of them stand beside it in two lines, as many as there's room
 * for or as [items] fill, but room for the six cards a phone shows; with few cards the squares are bigger, so the row is
 * filled.
 */
internal fun featuredFit(width: Int, items: Int): Pair<Int, Int> {
    if (width < WIDE_SCREEN) return GRID_COLUMNS to 1
    val most = maxOf(columnsFor(width), FEATURED_LEAST)
    val beside = (items / 2).coerceIn(1, most - 2)
    return (beside + 2).coerceAtLeast(fewestColumns(most)) to beside
}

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

/** Cuts off what goes further than [room] past its edges. */
private fun Modifier.clipAround(room: Dp): Modifier = drawWithContent {
    val past = room.toPx()
    clipRect(-past, -past, size.width + past, size.height + past) { this@drawWithContent.drawContent() }
}

/** As tall as it likes to be, and all of it drawn smaller where the room is lower than that (a small phone on its side). */
internal fun Modifier.shrinkToFit(): Modifier = layout { measurable, constraints ->
    val placed = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    val height = minOf(placed.height, constraints.maxHeight)
    val scale = height / placed.height.coerceAtLeast(1).toFloat()
    layout(placed.width, height) {
        placed.placeWithLayer(0, (height - placed.height) / 2) {
            scaleX = scale
            scaleY = scale
        }
    }
}

/** The middle of this, from the screen's top, whatever it's drawn at. */
internal fun LayoutCoordinates.middleInRoot(): Float = localToRoot(Offset(0f, size.height / 2f)).y

/** How many times its own size this is drawn at ([shrinkToFit]). */
internal fun LayoutCoordinates.scaleInRoot(): Float =
    if (size.height == 0) 1f else ((localToRoot(Offset(0f, size.height.toFloat())).y - localToRoot(Offset.Zero).y) / size.height).takeIf { it > 0f } ?: 1f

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
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // Half each, but never so narrow that the five buttons in a row don't fit: then the cover gives way.
            val half = ((maxWidth - Space.Large) / 2).coerceIn(CONTROLS_LEAST, PLAYER_WIDEST)
            Row(
                Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(Space.Large, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // A cover swiped away goes out at the edge of its own half, not across the buttons; its shadow has room there.
                Box(Modifier.weight(1f, fill = false).widthIn(max = PLAYER_WIDEST).fillMaxHeight().clipAround(Space.Section)) {
                    cover(Modifier.fillMaxHeight().fillMaxWidth(), null)
                }
                Column(Modifier.width(half).shrinkToFit().testTag("playerBeside"), content = controls)
            }
        }
    }
}
