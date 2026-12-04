package app.siansa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.siansa.data.NavTab
import app.siansa.data.cover
import app.siansa.playback.PlayerState

/**
 * The floating bar (Settings › Navigation › Floating; the owner, 4 Dec): the tabs in a rounded bar over the page,
 * the open one lit in a soft pill, [labels] under the icons or icons only. The mini player floats just above it.
 */
@Composable
internal fun FloatingTabs(
    shown: List<NavTab>,
    current: String,
    labels: Boolean,
    onTab: (NavTab) -> Unit,
    modifier: Modifier = Modifier,
    /** How see-through it is, 0 to 1 (Settings › Navigation › Glass). */
    glass: Float = 0f,
    /** The page behind it, blurred, for the frosted glass; null draws it see-through only. */
    backdrop: Backdrop? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val surface = scheme.surfaceContainerHigh.copy(alpha = glassSurfaceAlpha(glass))
    val at = androidx.compose.runtime.remember { floatArrayOf(0f, 0f) }
    Row(
        modifier
            .fillMaxWidth()
            .height(FLOATING_BAR_HEIGHT)
            // A see-through bar would show its own shadow through it: the shadow fades as the glass clears.
            .shadow(FLOATING_SHADOW * (1f - glass), FloatingShape)
            .clip(FloatingShape)
            .onGloballyPositioned { val p = it.positionInRoot(); at[0] = p.x; at[1] = p.y }
            .drawBehind {
                backdrop?.drawBehindAt(this, at[0], at[1])
                drawRect(surface)
            }
            .border(FLOATING_BORDER, scheme.outlineVariant.copy(alpha = FLOATING_BORDER_ALPHA), FloatingShape)
            .padding(horizontal = Space.Tight)
            .testTag("floatingTabs"),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        shown.forEach { tab ->
            val selected = current == tab.route
            val tint = if (selected) Accent else scheme.onSurfaceVariant
            Column(
                Modifier
                    .weight(1f)
                    .height(FLOATING_ITEM_HEIGHT)
                    .clip(RoundedCornerShape(Corner.Card))
                    .selectable(selected = selected, role = Role.Tab, onClick = { onTab(tab) })
                    .testTag("floatingTab-${tab.route}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                // The open tab's pill is behind its icon alone, so a long name is never cut by its round ends.
                Box(
                    Modifier
                        .size(FLOATING_PILL_WIDTH, if (labels) FLOATING_PILL_HEIGHT else FLOATING_PILL_HEIGHT_ALONE)
                        .clip(FloatingShape)
                        .background(if (selected) Accent.copy(alpha = FLOATING_SELECTED_ALPHA) else Color.Transparent)
                        .testTag(if (selected) "floatingTabPill" else "floatingTabIcon"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(tab.icon(), if (labels) null else tab.label, tint = tint)
                }
                if (labels) {
                    WholeWordsText(
                        tab.label,
                        MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = (-0.2).sp, fontWeight = FontWeight.SemiBold),
                        color = tint,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * The open page's icon at the left of the folded mini player: tap it and the bar unfolds. Same height as the mini
 * player's cover, so the folded pill keeps its size.
 */
@Composable
internal fun FoldedTab(tab: NavTab?, onUnfold: () -> Unit) {
    if (tab == null) return
    Box(
        Modifier
            .size(MINI_FOLDED_TAB)
            .clip(FloatingShape)
            .background(Color.White.copy(alpha = FOLDED_TAB_ALPHA))
            .clickable(onClickLabel = "Show the tabs", onClick = onUnfold)
            .testTag("foldedTab"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(tab.icon(), tab.label, tint = Color.White)
    }
}

/**
 * Held mini player's Up next (the owner, 4 Dec): the next few songs in a card just above the mini player; tap one to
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
            style = MaterialTheme.typography.titleSmall,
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
                    Text(song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
 * The playing song's cover on its way between the mini player and now playing (the owner, 4 Dec): one picture that
 * grows from the mini player's cover into now playing's big cover as the sheet comes up, and shrinks back as it goes
 * down, following the finger. It's now playing's own cover, drawn again here from the same [layer]: an animated cover
 * keeps moving on its way, and nothing is loaded or decoded twice. Now playing's look doesn't change: its cover only
 * steps aside while this one is on its way.
 */
class CoverFlight {
    /** The screen's own place, which both covers are measured against. */
    var root: LayoutCoordinates? = null

    /** Now playing's place inside its sheet: where its cover sits when the sheet is all the way up. */
    var sheet: LayoutCoordinates? = null

    /** The mini player's cover at rest, on the screen; null while no music mini player shows. */
    var mini by mutableStateOf<Rect?>(null)

    /** Now playing's cover, the sheet all the way up; null while it isn't drawn. */
    var big by mutableStateOf<Rect?>(null)

    /** Now playing's cover as last drawn. */
    var layer by mutableStateOf<GraphicsLayer?>(null)

    /** How far up the sheet is (0 down … 1 up); set by the screen that has the sheet. */
    var progress: () -> Float = { 0f }

    /** The screen's height, which the sheet travels. */
    var heightPx: () -> Float = { 1f }

    /**
     * How far the player's panel has grown (0 the mini player … 1 the whole screen): it follows [progress] a moment
     * behind, so the cover leads and the panel comes after it, both ways (the owner, 4 Dec).
     */
    var panel: () -> Float = { 0f }

    /** The whole mini player at rest, on the screen, and its corners: where the panel grows from. */
    var miniCard by mutableStateOf<Rect?>(null)
    var miniCardCorner = 0f

    /** Whether the cover is on its way: the sheet or its panel between down and up, with both ends known. */
    val flying: Boolean get() = coverFlies(progress(), mini, big, layer != null) || coverFlies(panel(), mini, big, layer != null)

    /** Records the mini player's cover at [coords], only while the sheet is down (it shrinks as the sheet comes up). */
    fun miniAt(coords: LayoutCoordinates) {
        val on = root?.takeIf { it.isAttached } ?: return
        if (progress() == 0f && panel() == 0f && coords.isAttached) mini = on.localBoundingBoxOf(coords)
    }

    /** Records the whole mini player at [coords] and its corners ([cornerPx]; below 0, half its height: a pill). */
    fun miniCardAt(coords: LayoutCoordinates, cornerPx: Float) {
        val on = root?.takeIf { it.isAttached } ?: return
        if (progress() == 0f && panel() == 0f && coords.isAttached) {
            val r = on.localBoundingBoxOf(coords)
            miniCard = r
            miniCardCorner = if (cornerPx < 0f) r.height / 2f else cornerPx
        }
    }

    /** Records now playing's cover at [coords], against the sheet, so the sheet's own movement doesn't count. */
    fun bigAt(coords: LayoutCoordinates) {
        val on = sheet?.takeIf { it.isAttached } ?: return
        if (coords.isAttached) big = on.localBoundingBoxOf(coords)
    }
}

/** Whether the cover flies at [progress]: between the ends, with both covers' places and a picture to draw. */
internal fun coverFlies(progress: Float, mini: Rect?, big: Rect?, drawn: Boolean): Boolean =
    drawn && mini != null && big != null && progress > 0f && progress < 1f && !mini.isEmpty && !big.isEmpty

/**
 * The player's panel at [panel] (0 … 1): it grows out of the whole mini player ([miniCard]) into the whole screen
 * ([screen]), so the colour comes from where the mini player is, not from the bottom of the screen (the owner, 4 Dec).
 */
internal fun panelRect(miniCard: Rect, screen: Rect, panel: Float): Rect {
    val t = panelEase(panel)
    fun mix(a: Float, b: Float) = a + (b - a) * t
    return Rect(mix(miniCard.left, screen.left), mix(miniCard.top, screen.top), mix(miniCard.right, screen.right), mix(miniCard.bottom, screen.bottom))
}

/** The panel's corners at [panel]: the mini player's at first, square once it fills the screen. */
internal fun panelCorner(miniCorner: Float, panel: Float): Float = miniCorner * (1f - panelEase(panel))

/** The panel's growth: soft at both ends, so it settles behind the cover rather than racing it. */
internal fun panelEase(panel: Float): Float {
    val p = panel.coerceIn(0f, 1f)
    return p * p * (3f - 2f * p)
}

/**
 * Where the flying cover is at [progress]: from the mini player's cover ([mini]) to now playing's ([big], moved down
 * by [shift] while now playing slides in from the bottom). It follows the finger, quick at first, so its size changes
 * first and the panel, a moment behind, opens around it (the owner, 4 Dec).
 */
internal fun flightRect(mini: Rect, big: Rect, progress: Float, shift: Float): Rect {
    val t = coverEase(progress)
    val target = big.translate(0f, shift)
    fun mix(a: Float, b: Float) = a + (b - a) * t
    return Rect(mix(mini.left, target.left), mix(mini.top, target.top), mix(mini.right, target.right), mix(mini.bottom, target.bottom))
}

/** The cover's way: quick at first, landing softly. */
internal fun coverEase(progress: Float): Float {
    val p = progress.coerceIn(0f, 1f)
    return 1f - (1f - p) * (1f - p)
}

/**
 * The panel's opacity at [panel]: it fades in as it starts to open out of the mini player (which fades out as it
 * does), and out as it closes back into it, so the two hand over without a hard edge.
 */
internal fun panelAlpha(panel: Float): Float {
    val p = (panel / PANEL_FADE).coerceIn(0f, 1f)
    return p * p * (3f - 2f * p)
}

/** How much of the panel's way it takes to fade in. */
internal const val PANEL_FADE = 0.25f

/**
 * The flying cover's opacity: it fades in over the first steps away from the mini player (and out over the last
 * coming back), so it hands over to the mini player's still cover (an animated cover's first frame) without a jump.
 */
internal fun flightAlpha(progress: Float): Float = (progress / FLIGHT_FADE).coerceIn(0f, 1f)

/** The mini player's own cover, which steps aside as the flying one takes over. */
internal fun miniCoverAlpha(progress: Float, flies: Boolean): Float = if (flies) 1f - flightAlpha(progress) else 1f

/** Draws the flying cover: [layer] scaled from [big]'s size into [at], its corners rounded by [cornerPx]. */
internal fun DrawScope.drawFlight(layer: GraphicsLayer, big: Rect, at: Rect, cornerPx: Float) {
    val sx = at.width / big.width.coerceAtLeast(1f)
    val sy = at.height / big.height.coerceAtLeast(1f)
    val clip = Path().apply { addRoundRect(RoundRect(at, CornerRadius(cornerPx))) }
    clipPath(clip) {
        withTransform({
            translate(at.left, at.top)
            scale(sx, sy, pivot = Offset.Zero)
        }) { drawLayer(layer) }
    }
}

/**
 * The page behind the floating bar, for its frosted glass (the owner, 4 Dec): the page is drawn into [page] as it is
 * drawn anyway, and the strip the bar floats over into [glass], blurred on the graphics chip. The bar draws [glass]
 * under its tint. Android 12 and newer blur; before, there's no blur and the bar is only see-through.
 */
class Backdrop(val page: GraphicsLayer, val glass: GraphicsLayer) {
    /** The page's place on the screen, and the top of the strip kept in [glass], against the page. */
    var pageX = 0f
    var pageY = 0f
    var stripTop = 0f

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
internal fun glassSurfaceAlpha(glass: Float): Float = FLOATING_SURFACE_ALPHA - (FLOATING_SURFACE_ALPHA - GLASS_CLEAREST) * glass.coerceIn(0f, 1f)

/** The tint at the clearest glass. */
internal const val GLASS_CLEAREST = 0.4f

/** How much the page behind the glass is blurred. */
internal val GLASS_BLUR = 24.dp

/** The corners of the floating bar, its tabs' pills and the mini player above it: fully round. */
internal val FloatingShape = RoundedCornerShape(percent = 50)

internal val FLOATING_BAR_HEIGHT = 64.dp
private val FLOATING_ITEM_HEIGHT = 56.dp
private val FLOATING_PILL_WIDTH = 56.dp
private val FLOATING_PILL_HEIGHT = 30.dp
private val FLOATING_PILL_HEIGHT_ALONE = 40.dp
private val FLOATING_SHADOW = 8.dp
private val FLOATING_BORDER = 1.dp
internal const val FLOATING_SURFACE_ALPHA = 0.94f
private const val FLOATING_BORDER_ALPHA = 0.5f
private const val FLOATING_SELECTED_ALPHA = 0.14f
private const val FOLDED_TAB_ALPHA = 0.16f
internal val MINI_FOLDED_TAB = 32.dp
private const val UP_NEXT_SHOWN = 5
private val UP_NEXT_ROW = 56.dp
private val UP_NEXT_COVER = 40.dp

/** How much of the way the flying cover takes to fade in, and out coming back. */
internal const val FLIGHT_FADE = 0.06f

/** How the panel follows the cover: a moment behind, settling softly. */
internal val PanelFollow = androidx.compose.animation.core.spring<Float>(dampingRatio = 1f, stiffness = 500f)

/** The mini player's cover corners, and now playing's: the flying cover's corners go from one to the other. */
internal val MINI_COVER_CORNER = 6.dp
internal val BIG_COVER_CORNER = 10.dp

/** The cover on its way between the mini player and now playing, for both ends to find ([CoverFlight]). */
val LocalCoverFlight = androidx.compose.runtime.staticCompositionLocalOf { CoverFlight() }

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

/**
 * The mini player's background from its cover's [tone]: darkened so white text stays readable, but never near black,
 * so a dark cover still gives a coloured bar that stands out from the page (the owner, 4 Dec).
 */
internal fun miniBackground(tone: Color): Color {
    val c = androidx.compose.ui.graphics.lerp(tone, Color.Black, 0.45f)
    val max = maxOf(c.red, c.green, c.blue)
    val min = minOf(c.red, c.green, c.blue)
    val light = (max + min) / 2f
    if (light >= MINI_LEAST_LIGHT) return c
    val d = max - min
    val saturation = if (d == 0f) 0f else d / (1f - kotlin.math.abs(2f * light - 1f))
    val hue = when {
        d == 0f -> 0f
        max == c.red -> 60f * (((c.green - c.blue) / d).mod(6f))
        max == c.green -> 60f * ((c.blue - c.red) / d + 2f)
        else -> 60f * ((c.red - c.green) / d + 4f)
    }
    return Color.hsl(hue, saturation.coerceIn(0f, 1f), MINI_LEAST_LIGHT)
}

/** The least lightness of the mini player's background. */
internal const val MINI_LEAST_LIGHT = 0.2f
