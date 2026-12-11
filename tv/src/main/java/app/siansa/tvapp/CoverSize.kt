package app.siansa.tvapp

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.siansa.ui.Space

/**
 * How big covers are in rows and grids on the TV (issue #1687; the owner, 11 Dec: "on many screens the album cover is way
 * to big or way too small"): by how many fit across the screen, in Home's rows, the Library, Search and an artist's
 * releases. Medium is the six across the TV always had.
 */
enum class CoverSize(val label: String, val across: Int) {
    SMALLEST("Smallest", 8),
    SMALL("Small", 7),
    MEDIUM("Medium", 6),
    LARGE("Large", 5),
    LARGEST("Largest", 4);

    /** A cover's width: [across] of them, with the gaps between, fill the screen's width less its edges. */
    val tileWidth: Dp get() = tileWidthFor(across)

    companion object {
        /** The size saved as [name], or Medium for none (or one this version doesn't know). */
        fun of(name: String?): CoverSize = entries.firstOrNull { it.name == name } ?: MEDIUM
    }
}

/** A TV's width in dp: 1920 by 1080 pixels at its density, as every Android TV lays out. */
internal val TV_WIDTH = 960.dp

/** The width of each of [across] covers side by side across [screen], less its [edge]s, [gap] apart. */
internal fun tileWidthFor(across: Int, screen: Dp = TV_WIDTH, edge: Dp = TV_EDGE, gap: Dp = Space.Page): Dp =
    (screen - edge * 2 - gap * (across - 1)) / across

/** The cover size picked in Settings › Look, for the pages under it (TvRoot provides it). */
val LocalCoverSize = staticCompositionLocalOf { CoverSize.MEDIUM }
