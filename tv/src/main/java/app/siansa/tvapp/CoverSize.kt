package app.siansa.tvapp

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.siansa.ui.Space

/**
 * How big covers are on the TV (issue #1687; the owner, 11 Dec: "on many screens the album cover is way to big or way too
 * small… everything is globally sized"): by how many fit across the screen, the one size of every cover and card in
 * Home's rows, the Library, Search and an artist's releases. A row of a few keeps that size and leaves the rest empty.
 * Medium is the six across the TV always had.
 */
enum class CoverSize(val label: String, val across: Int) {
    SMALLEST("Smallest", 8),
    SMALL("Small", 7),
    MEDIUM("Medium", 6),
    LARGE("Large", 5),
    LARGEST("Largest", 4);

    /** A cover's width: [across] of them, with the gaps between, fill the screen's width less its edges. */
    val tileWidth: Dp get() = tileWidthFor(across)

    /** A card's height (a cover beside its name): 112 dp at Medium, growing and shrinking with the covers. */
    val cardHeight: Dp get() = MEDIUM_CARD_HEIGHT * (tileWidth / MEDIUM_TILE_WIDTH)

    /** A landscape card's width (Arrange Home's cover rows): 280 dp at Medium, growing and shrinking with the covers. */
    val landscapeWidth: Dp get() = MEDIUM_LANDSCAPE_WIDTH * (tileWidth / MEDIUM_TILE_WIDTH)

    companion object {
        /** The size saved as [name], or Medium for none (or one this version doesn't know). */
        fun of(name: String?): CoverSize = entries.firstOrNull { it.name == name } ?: MEDIUM
    }
}

private val MEDIUM_TILE_WIDTH = 136.dp
private val MEDIUM_CARD_HEIGHT = 112.dp
private val MEDIUM_LANDSCAPE_WIDTH = 280.dp

/** A TV's width in dp: 1920 by 1080 pixels at its density, as every Android TV lays out. */
internal val TV_WIDTH = 960.dp

/** The width of each of [across] covers side by side across [screen], less its [edge]s, [gap] apart. */
internal fun tileWidthFor(across: Int, screen: Dp = TV_WIDTH, edge: Dp = TV_EDGE, gap: Dp = Space.Page): Dp =
    (screen - edge * 2 - gap * (across - 1)) / across

/** The cover size picked in Settings › Look, for the pages under it (TvRoot provides it). */
val LocalCoverSize = staticCompositionLocalOf { CoverSize.MEDIUM }
