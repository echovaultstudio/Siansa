package app.siansa.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.siansa.data.NavTab
import kotlin.math.roundToInt
import app.siansa.data.cover
import app.siansa.playback.PlayerState

/**
 * The floating bar (Settings › Design lab › Navigation › Floating): the tabs in a rounded bar over the page,
 * the open one lit in a soft pill, [labels] under the icons or icons only, the open one's name in [name]. The mini
 * player floats just above it.
 */
@Composable
internal fun FloatingTabs(
    shown: List<NavTab>,
    current: String,
    labels: Boolean,
    onTab: (NavTab) -> Unit,
    modifier: Modifier = Modifier,
    /** How see-through it is, 0 to 1 (Settings › Design lab › Navigation › Opacity, as 100 % less this). */
    glass: Float = 0f,
    /** The page behind it, blurred, for the frosted glass; null draws it see-through only. */
    backdrop: Backdrop? = null,
    /** The colour of the open tab's name (Navigation's Chosen tab's name); its icon stays the accent. */
    name: app.siansa.data.TabNameColour = app.siansa.data.TabNameColour.ACCENT,
) {
    val scheme = MaterialTheme.colorScheme
    val chosenName = floatingTabNameColour(name)
    Row(
        modifier
            .floatingBarSurface(glass, backdrop)
            .padding(horizontal = Space.Tight)
            .testTag("floatingTabs"),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Each tab keeps its own motion, whichever place it's in: hiding or moving a tab moves no pill.
        shown.forEach { tab -> key(tab.route) {
            val selected = current == tab.route
            // A change of tab moves as Material's own bar does (the Classic one): the pill grows from its middle on
            // the tab chosen and shrinks away on the one left, fading as it goes, and the icons and names change colour
            // over the same moment.
            val grown = animateFloatAsState(if (selected) 1f else 0f, Motion.snappy(), label = "floatingTabPill")
            val lit = animateFloatAsState(if (selected) 1f else 0f, Motion.fast(), label = "floatingTabLit")
            val tint by animateColorAsState(if (selected) Accent else scheme.onSurfaceVariant, Motion.fast(), label = "floatingTabTint")
            val named by animateColorAsState(if (selected) chosenName else scheme.onSurfaceVariant, Motion.fast(), label = "floatingTabName")
            Column(
                Modifier
                    .weight(1f)
                    .height(FLOATING_ITEM_HEIGHT)
                    // No flash behind the tab on a tap: the pill growing on it is the tap's answer, as on the Classic
                    // bar, where the flash is in the pill alone.
                    .selectable(selected = selected, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab, onClick = { onTab(tab) })
                    .testTag("floatingTab-${tab.route}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                // The open tab's pill is behind its icon alone, so a long name is never cut by its round ends.
                Box(
                    Modifier
                        .size(FLOATING_PILL_WIDTH, if (labels) FLOATING_PILL_HEIGHT else FLOATING_PILL_HEIGHT_ALONE)
                        .testTag(if (selected) "floatingTabPill" else "floatingTabIcon"),
                    contentAlignment = Alignment.Center,
                ) {
                    // The pill itself, as wide as it has grown, in the middle of its place. Its width and fade are read
                    // where it's laid out and drawn; only the colours are set again while they change.
                    Box(
                        Modifier
                            .matchParentSize()
                            .layout { measurable, constraints ->
                                val wide = (constraints.maxWidth * grown.value.coerceAtLeast(0f)).roundToInt()
                                val pill = measurable.measure(Constraints.fixed(wide, constraints.maxHeight))
                                layout(constraints.maxWidth, constraints.maxHeight) { pill.place((constraints.maxWidth - wide) / 2, 0) }
                            }
                            .graphicsLayer { alpha = lit.value }
                            .clip(FloatingShape)
                            .background(Accent.copy(alpha = FLOATING_SELECTED_ALPHA))
                            .testTag("floatingTabPillFill-${tab.route}"),
                    )
                    Icon(tab.icon(), if (labels) null else tab.label, tint = tint)
                }
                if (labels) {
                    WholeWordsText(
                        tab.label,
                        TextStyles.Small.medium.copy(fontSize = 11.sp, letterSpacing = (-0.2).sp, fontWeight = FontWeight.SemiBold),  // text: exact
                        color = named,
                        maxLines = 1,
                    )
                }
            }
        } }
    }
}

/** The floating bar itself: its height, round ends, shadow and glass, whatever is on it (the tabs, or the ticked songs' buttons). */
@Composable
internal fun Modifier.floatingBarSurface(glass: Float, backdrop: Backdrop?): Modifier {
    val scheme = MaterialTheme.colorScheme
    val surface = floatingBarColor(scheme).copy(alpha = glassSurfaceAlpha(glass))
    val at = remember { floatArrayOf(0f, 0f) }
    return fillMaxWidth()
        .height(FLOATING_BAR_HEIGHT)
        // A see-through bar would show its own shadow through it: the shadow fades as the glass clears.
        .shadow(FLOATING_SHADOW * (1f - glass), FloatingShape)
        .clip(FloatingShape)
        .onGloballyPositioned { val p = it.positionInRoot(); at[0] = p.x; at[1] = p.y }
        .drawBehind {
            backdrop?.drawBehindAt(this, at[0], at[1])
            drawRect(surface)
            drawGlassSheen(glass, FLOATING_BORDER.toPx())
        }
        // Solid, it's a plain black bar with no rim, as the phone's own; the rim comes with the glass.
        .border(FLOATING_BORDER, scheme.outlineVariant.copy(alpha = FLOATING_BORDER_ALPHA * glass.coerceIn(0f, 1f)), FloatingShape)
}

/**
 * Held mini player's Up next: the next few songs in a card just above the mini player; tap one to
 * play it, tap outside to close. All of the queue is in now playing.
 */
@Composable
internal fun MiniUpNext(
    state: PlayerState,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    cover: @Composable (app.siansa.data.Song, Modifier) -> Unit = { song, m -> Cover(song.cover, 150, m, RoundedCornerShape(Corner.Piece)) },
) {
    val next = upNext(state, UP_NEXT_SHOWN)
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxWidth()
            .shadow(FLOATING_SHADOW, RoundedCornerShape(Corner.Card))
            .clip(RoundedCornerShape(Corner.Card))
            .background(scheme.surfaceContainerHigh)
            .padding(vertical = Space.Small)
            .testTag("miniUpNext"),
    ) {
        Text(
            if (next.isEmpty()) "Nothing after this song" else "Up next",
            style = TextStyles.Detail.medium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = Space.Page, vertical = Space.Small),
        )
        next.forEach { (index, song) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = UP_NEXT_ROW)
                    .clickable(onClickLabel = "Play ${song.title}") { onPick(index) }
                    .padding(horizontal = Space.Page, vertical = Space.Tight)
                    .testTag("miniUpNextRow"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                cover(song, Modifier.size(UP_NEXT_COVER))
                Spacer(Modifier.width(Space.Medium))
                Column(Modifier.weight(1f)) {
                    Text(song.title, style = TextStyles.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist, style = TextStyles.Small, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** The next [most] songs after the one playing, each with its place in the queue, in the order they'll play. */
internal fun upNext(state: PlayerState, most: Int): List<Pair<Int, app.siansa.data.Song>> =
    state.queue.withIndex().drop(state.index + 1).take(most).map { it.index to it.value }

/**
 * Whether the floating bar is folded after a page scrolled by [dy] px (negative: the page moves up, so the reader
 * goes down). [run] is how far it has gone the same way so far; a change of way starts a new run. It folds after
 * [foldPx] down and unfolds after [unfoldPx] up, so a little jitter doesn't flap it. Returns the new fold and run.
 */
internal fun foldAfter(folded: Boolean, run: Float, dy: Float, foldPx: Float, unfoldPx: Float): Pair<Boolean, Float> {
    if (dy == 0f) return folded to run
    val same = (run <= 0f && dy < 0f) || (run >= 0f && dy > 0f)
    val now = if (same) run + dy else dy
    return when {
        !folded && now <= -foldPx -> true to 0f
        folded && now >= unfoldPx -> false to 0f
        else -> folded to now
    }
}


/**
 * The page behind the floating bar, for its frosted glass: the page is drawn into [page] as it is
 * drawn anyway, and the strip the bar floats over into [glass], blurred on the graphics chip. The bar draws [glass]
 * under its tint. Android 12 and newer blur; before, there's no blur and the bar is only see-through.
 */
class Backdrop(val page: GraphicsLayer, val glass: GraphicsLayer) {
    /** The page's place on the screen, and the top of the strip kept in [glass], against the page. */
    var pageX = 0f
    var pageY = 0f
    var stripTop = 0f

    /** The floating bar's top on the screen (its mini player's, when one shows); NaN until measured. */
    var barTop = Float.NaN

    /** Whether there's a blurred strip to draw: only where the phone can blur. */
    var ready = false

    /** Draws the blurred strip into [scope], a bar whose top left is at ([x], [y]) on the screen. */
    fun drawBehindAt(scope: DrawScope, x: Float, y: Float) {
        if (!ready) return
        with(scope) { translate(pageX - x, pageY + stripTop - y) { drawLayer(glass) } }
    }
}

/** Whether this phone blurs what's behind the glass (Android 12 and newer). */
internal val canBlur: Boolean get() = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S

/**
 * The floating bar's tint at [glass] (0 to 1): nearly solid at 0, as it was; at 1 a thin tint over the blurred page,
 * still dark or light enough for its icons and names.
 */
internal fun glassSurfaceAlpha(glass: Float): Float = 1f - (1f - GLASS_CLEAREST) * glass.coerceIn(0f, 1f)

/**
 * The floating bar's colour: black in the dark theme, as the phone's own launcher bar when solid,
 * so at full opacity it's truly black and as glass it darkens the page rather than whitening it; the theme's light
 * surface in the light theme.
 */
internal fun floatingBarColor(scheme: androidx.compose.material3.ColorScheme): Color =
    if (scheme.background.luminance() < 0.5f) FLOATING_BAR_BLACK else scheme.surfaceContainerHigh

/** The floating bar's black. */
internal val FLOATING_BAR_BLACK = Color(0xFF0B0B0D)

/** The tint at the clearest glass. */
internal const val GLASS_CLEAREST = 0.35f

/** How much the page behind the glass is blurred. */
internal val GLASS_BLUR = 36.dp

/** The corners of the floating bar, its tabs' pills and the mini player above it: fully round. */
internal val FloatingShape = Corner.Round

internal val FLOATING_BAR_HEIGHT = 64.dp
private val FLOATING_ITEM_HEIGHT = 56.dp
private val FLOATING_PILL_WIDTH = 56.dp
private val FLOATING_PILL_HEIGHT = 30.dp
private val FLOATING_PILL_HEIGHT_ALONE = 40.dp
private val FLOATING_SHADOW = 8.dp
private val FLOATING_BORDER = 1.dp
private const val FLOATING_BORDER_ALPHA = 0.5f
private const val FLOATING_SELECTED_ALPHA = 0.14f
private const val UP_NEXT_SHOWN = 5
private val UP_NEXT_ROW = 56.dp
private val UP_NEXT_COVER = 40.dp

/** The mini player's cover corners. */
internal val MINI_COVER_CORNER: androidx.compose.ui.unit.Dp @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = Corner.Piece
/**
 * The frosted glass's light: a sheen from the top down and a bright rim, lit from above, over a bar or mini player
 * [glass] see-through (0 none, 1 clearest).
 */
internal fun DrawScope.drawGlassSheen(glass: Float, rimPx: Float) {
    if (glass <= 0f) return
    val g = glass.coerceIn(0f, 1f)
    drawRoundRect(
        androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = GLASS_SHEEN_TOP * g), Color.White.copy(alpha = GLASS_SHEEN_BOTTOM * g))),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f),
    )
    val half = rimPx / 2f
    drawRoundRect(
        androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = GLASS_RIM_TOP * g), Color.White.copy(alpha = GLASS_RIM_BOTTOM * g))),
        topLeft = androidx.compose.ui.geometry.Offset(half, half),
        size = androidx.compose.ui.geometry.Size(size.width - rimPx, size.height - rimPx),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius((size.height - rimPx) / 2f),
        style = androidx.compose.ui.graphics.drawscope.Stroke(rimPx),
    )
}

// A faint light on the glass, not a white wash (less white hue at full glass).
internal const val GLASS_SHEEN_TOP = 0.06f
internal const val GLASS_SHEEN_BOTTOM = 0.01f
internal const val GLASS_RIM_TOP = 0.25f
internal const val GLASS_RIM_BOTTOM = 0.06f

/**
 * The floating bar's mini player: swiped for songs ([swipe]), held for Up next ([onHold]), [leading] at its left;
 * [size] from slim (0) to the classic one's (1), and [glass] how see-through it is over the blurred [backdrop].
 */
internal class FloatingMini(
    val swipe: Boolean,
    val onHold: () -> Unit,
    val leading: @Composable () -> Unit,
    val size: Float = 0f,
    val glass: Float = 0f,
    val backdrop: Backdrop? = null,
)

/** The floating mini player's height, cover and buttons at [size] (0 slim, 1 the classic one's). */
internal class MiniSize(val height: Dp, val cover: Dp, val button: Dp, val big: Boolean)

internal fun miniSize(size: Float): MiniSize {
    val t = size.coerceIn(0f, 1f)
    fun between(a: Dp, b: Dp) = a + (b - a) * t
    return MiniSize(
        between(MINI_SLIM_HEIGHT, MINI_FULL_HEIGHT),
        between(MINI_SLIM_COVER, MINI_COVER),
        between(MINI_SLIM_BUTTON, MINI_BUTTON),
        big = t >= 0.5f,
    )
}

/** The floating mini player's background behind see-through [glass] (0 to 1): solid at 0, a thin tint at 1. */
internal fun miniGlassAlpha(glass: Float): Float = 1f - (1f - GLASS_CLEAREST) * glass.coerceIn(0f, 1f)

/** The mini player's background in its cover's [colour]: dark enough for white words, bright enough to stand out from the page. */
internal fun miniBackground(colour: Color): Color = CoverPaint.bar(colour)
