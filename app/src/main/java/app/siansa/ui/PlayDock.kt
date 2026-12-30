package app.siansa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** The dock's slim bar, as tall as an icon button. */
internal val DOCK_BAR = 40.dp

/** The round bump round Play: Play's 56 dp with room for its ring, sticking out above and below the bar. */
internal val DOCK_BUMP = 72.dp

/** One button's place on the bar. */
internal val DOCK_SLOT = 44.dp

/** What can stand on the bar beside Play: the +, the heart, the page's own button ([DockButton]) and Shuffle. */
internal enum class DockPlace { PLUS, HEART, OWN, SHUFFLE }

/**
 * What stands on each side of Play, from left to right (style kit › Page buttons, docs/design-set.md): + always first on
 * the left, then the heart; the page's own button then Shuffle on the right, Shuffle always last. A bar never has an
 * empty place: the heart and the page's own button come together, one on each side of Play, or not at all, which is
 * up to who calls this (`DockGapTest`). So a page with no heart has its own button in the + ([ActionButtons]), and a
 * page with nothing for the right has its heart there.
 */
internal data class DockSides(val left: List<DockPlace>, val right: List<DockPlace>)

internal fun dockSides(heart: Boolean, own: Boolean, shuffle: Boolean): DockSides {
    // Nothing for the right (a genre: no Shuffle, no button of its own): the heart goes there, so + and the heart stand
    // one on each side of Play.
    val heartRight = heart && !own && !shuffle
    return DockSides(
        listOfNotNull(DockPlace.PLUS, DockPlace.HEART.takeIf { heart && !heartRight }),
        listOfNotNull(DockPlace.HEART.takeIf { heartRight }, DockPlace.OWN.takeIf { own }, DockPlace.SHUFFLE.takeIf { shuffle }),
    )
}

/**
 * The dock's outline: a bar [bar] tall with round ends, and a round bump [bump] wide in its middle where Play sits.
 * One outline, so glass is filled and edged once (no darker overlap where the bump meets the bar). No bump: a plain
 * bar (a page with nothing to play yet).
 */
internal class DockShape(private val bar: Dp, private val bump: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val barPx = with(density) { bar.toPx() }
        val bumpPx = with(density) { bump.toPx() }
        val top = (size.height - barPx) / 2f
        val path = Path().apply { addRoundRect(RoundRect(0f, top, size.width, top + barPx, CornerRadius(barPx / 2f))) }
        if (bumpPx <= 0f) return Outline.Generic(path)
        val disc = Path().apply { addOval(Rect(Offset(size.width / 2f, size.height / 2f), bumpPx / 2f)) }
        return Outline.Generic(Path.combine(PathOperation.Union, path, disc))
    }

    override fun equals(other: Any?) = other is DockShape && other.bar == bar && other.bump == bump
    override fun hashCode() = 31 * bar.hashCode() + bump.hashCode()
}

/**
 * The buttons of every page that plays a list (an artist, an album, a playlist, a mix; style kit › Page buttons): a
 * slim bar under the picture with Play in a round bump in its middle. + is always at the far left and opens the page's
 * sheet ([PageActionsSheet]: the pins, Download, Add to queue, Add to playlist); Shuffle is always at the far right;
 * the [heart] and the [similar] button stand beside Play where a page has both ([dockSides]: no empty place). The bar is glass or the theme's solid
 * box colour, as the Design lab's Surfaces says ([glassBoxFill], [glassBoxEdge]). [play] is the page's
 * [BigPlayButton]; null for none (a page with nothing to play), and the bar has no bump.
 */
@Composable
internal fun PlayDock(
    onPlus: () -> Unit,
    play: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    // The + on a page with no songs but lines of its own in the sheet (an empty playlist).
    plusEnabled: Boolean = enabled,
    dim: Float = 1f,
    heart: (@Composable () -> Unit)? = null,
    similar: (@Composable () -> Unit)? = null,
    onShuffle: (() -> Unit)? = null,
    below: Dp = Space.BelowPlayButton,
) {
    val sides = dockSides(heart != null, similar != null, onShuffle != null)
    val shape = remember(play != null) { DockShape(DOCK_BAR, if (play != null) DOCK_BUMP else 0.dp) }
    val ink = MaterialTheme.colorScheme.onSurface
    val place: @Composable (DockPlace) -> Unit = { which ->
        DockSlot {
            when (which) {
                DockPlace.PLUS -> IconButton(onClick = onPlus, enabled = plusEnabled, modifier = Modifier.alpha(dim).testTag("pagePlus")) {
                    Icon(Icons.Rounded.AddCircleOutline, "More for this page", tint = ink, modifier = Modifier.size(IconSize.Big))
                }
                DockPlace.HEART -> Box(Modifier.alpha(dim)) { heart?.invoke() }
                DockPlace.OWN -> Box(Modifier.alpha(dim)) { similar?.invoke() }
                DockPlace.SHUFFLE -> IconButton(onClick = { onShuffle?.invoke() }, enabled = enabled, modifier = Modifier.alpha(dim).testTag("shuffleAll")) {
                    // Plain: only Play takes the page's colour.
                    Icon(Icons.Rounded.Shuffle, "Shuffle", tint = ink, modifier = Modifier.size(IconSize.Big))
                }
            }
        }
    }
    PlayButtonRow(modifier, horizontalArrangement = Arrangement.Center, below = below) {
        Row(
            Modifier
                .height(if (play != null) DOCK_BUMP else DOCK_BAR)
                .background(glassBoxFill, shape)
                .glassBoxEdge(shape)
                .padding(horizontal = Space.Tight)
                .testTag("playDock"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            sides.left.forEach { place(it) }
            if (play != null) Box(Modifier.size(DOCK_BUMP).alpha(dim), contentAlignment = Alignment.Center) { play() }
            sides.right.forEach { place(it) }
        }
    }
}

/** One button's place on the dock's bar. */
@Composable
private fun DockSlot(content: @Composable () -> Unit) {
    Box(Modifier.width(DOCK_SLOT), contentAlignment = Alignment.Center) { content() }
}

/** The bar's ink for a button's picture: fainter while there's nothing for it to do. */
@Composable
private fun dockInk(enabled: Boolean) = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else DOCK_OFF)

private const val DOCK_OFF = 0.38f

/**
 * The heart on a page's dock, the same on every page (an artist's, an album's, a radio's, a genre's): as big as the
 * bar's other buttons, an outline in the bar's ink, filled red when [on]. A page says what its heart does and how it's
 * read out ([says]); its size and colours are the dock's, so no page's heart can differ from another's
 * (`DockHeartPolicyTest`). Not [enabled]: what it's for isn't read yet, and the heart keeps its place on the bar.
 */
@Composable
internal fun DockHeart(on: Boolean, says: String, tag: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier.testTag(tag)) {
        Icon(
            if (on) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, says,
            tint = if (on) HeartRed else dockInk(enabled),
            modifier = Modifier.size(IconSize.Big),
        )
    }
}

/**
 * A page's own button beside Play on the dock (Similar albums, an artist's Radio, New picks): as big as the bar's
 * other buttons and in the bar's ink. A page says which picture and what it does; its size and colour are the dock's.
 */
@Composable
internal fun DockButton(icon: androidx.compose.ui.graphics.painter.Painter, says: String, tag: String, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.testTag(tag)) {
        Icon(icon, says, tint = dockInk(enabled), modifier = Modifier.size(IconSize.Big))
    }
}
