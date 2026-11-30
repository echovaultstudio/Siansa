package app.siansa.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A row of cards that's swiped sideways keeps one height (the owner, 29 Nov: Artist radios with a long name made "the
 * card below jump to make space. Make sure no card does this ever"). A lazy row is only as tall as the cards in view,
 * so a taller one swiped in pushed everything under it down, and back up when it left.
 *
 * Two parts: a row whose words are known measures the tallest of them first ([tileWordsHeight], through
 * [LocalTileWordsMin]), so it's the right height from the start; and every row keeps the tallest it has been
 * ([keepTallest]), so one that can't know never shrinks back.
 */
val LocalTileWordsMin = compositionLocalOf { 0.dp }

/** What a tile says under its picture: its name and its line. */
data class TileWords(val name: String, val line: String)

/** How a tile sets those: each one's style and the most lines it takes. */
data class TileWordsLook(val name: TextStyle, val nameLines: Int, val line: TextStyle, val lineLines: Int)

/**
 * The height of the tallest words among [tiles], each [width] wide: what every tile of the row keeps free under its
 * picture, so the row is as tall as its tallest tile whichever are in view.
 */
@Composable
fun tileWordsHeight(tiles: List<TileWords>, width: Dp, look: TileWordsLook): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(tiles, width, look, density) {
        val wide = Constraints(maxWidth = with(density) { width.roundToPx() }.coerceAtLeast(1))
        fun tall(text: String, style: TextStyle, lines: Int) =
            if (text.isBlank()) 0 else measurer.measure(text, style, overflow = TextOverflow.Ellipsis, maxLines = lines, constraints = wide).size.height
        val tallest = tiles.maxOfOrNull { tall(it.name, look.name, look.nameLines) + tall(it.line, look.line, look.lineLines) } ?: 0
        with(density) { tallest.toDp() }
    }
}

/**
 * Takes [bottom] less room than it draws: its last line's own room below (for the finger) lies in the gap that follows,
 * so a list ends where its last picture's row would, as every other row on Home does. Nothing is cut off.
 */
fun Modifier.overhang(bottom: Dp): Modifier = layout { measurable, constraints ->
    val placed = measurable.measure(constraints)
    layout(placed.width, (placed.height - bottom.roundToPx()).coerceAtLeast(0)) { placed.place(0, 0) }
}

/** The tallest of [heights] so far: a row never gets shorter than it has been. */
fun tallestSoFar(tallest: Int, height: Int): Int = maxOf(tallest, height)

/**
 * Keeps the tallest this has been as its least height, so a swiped row or a pager doesn't shrink when a tall card
 * leaves and grow when it returns. Starts over when [reset] changes (other cards, another look or text size).
 */
fun Modifier.keepTallest(vararg reset: Any?): Modifier = composed {
    val density = LocalDensity.current
    // A plain holder, not state: the layout only reads what it wrote itself, so writing it never asks for another
    // layout, and the row inside is measured as it is (the height isn't handed back to it), so nothing can feed on it.
    val tallest = remember(density, *reset) { IntArray(1) }
    layout { measurable, constraints ->
        val placed = measurable.measure(constraints)
        tallest[0] = tallestSoFar(tallest[0], placed.height)
        val height = tallest[0].coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(placed.width, height) { placed.place(0, 0) }
    }
}
