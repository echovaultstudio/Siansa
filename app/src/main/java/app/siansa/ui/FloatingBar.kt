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

    /** Whether the cover is on its way: the sheet between down and up, with both ends known. */
    val flying: Boolean get() = coverFlies(progress(), mini, big, layer != null)

    /** Records the mini player's cover at [coords], only while the sheet is down (it shrinks as the sheet comes up). */
    fun miniAt(coords: LayoutCoordinates) {
        val on = root?.takeIf { it.isAttached } ?: return
        if (progress() == 0f && coords.isAttached) mini = on.localBoundingBoxOf(coords)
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
 * Where the flying cover is at [progress] (the owner, 4 Dec: "Siansa separates the overlap and it looks sloppy"): it
 * rides in the sheet, at its place under the sheet's top edge, so cover and sheet move as one, and shrinks from now
 * playing's size to the mini player's as the sheet goes down. It reaches the mini player exactly when the sheet's top
 * edge does ([coverMeets]); below that it waits there while it hands over to the mini player's own cover.
 * [heightPx] is the screen's height.
 */
internal fun flightRect(mini: Rect, big: Rect, progress: Float, heightPx: Float): Rect {
    val meet = coverMeets(mini, heightPx)
    if (progress <= meet) return mini
    val u = ((progress - meet) / (1f - meet)).coerceIn(0f, 1f)
    fun mix(a: Float, b: Float) = a + (b - a) * u
    val sheetTop = (1f - progress) * heightPx
    val top = sheetTop + mix(mini.top - (1f - meet) * heightPx, big.top)
    val left = mix(mini.left, big.left)
    return Rect(left, top, left + mix(mini.width, big.width), top + mix(mini.height, big.height))
}

/** How far up the sheet is when its top edge reaches the mini player's cover: where the flying cover lands. */
internal fun coverMeets(mini: Rect, heightPx: Float): Float =
    (1f - mini.top / heightPx.coerceAtLeast(1f)).coerceIn(MEET_LEAST, MEET_MOST)

/** How far along the way the cover is between the mini player (0) and now playing (1), for its corners. */
internal fun flightShare(mini: Rect, progress: Float, heightPx: Float): Float {
    val meet = coverMeets(mini, heightPx)
    return ((progress - meet) / (1f - meet)).coerceIn(0f, 1f)
}

/**
 * The flying cover's opacity: while the sheet is below the mini player, the cover sits on the mini player's and fades
 * in over it (and out coming back), so it hands over to the mini player's still cover (an animated cover's first
 * frame) in place, without a jump.
 */
internal fun flightAlpha(progress: Float, mini: Rect, heightPx: Float): Float =
    (progress / coverMeets(mini, heightPx)).coerceIn(0f, 1f)

/** The mini player's own cover, which steps aside as the flying one takes over. */
internal fun miniCoverAlpha(progress: Float, flies: Boolean, mini: Rect?, heightPx: Float): Float =
    if (flies && mini != null) 1f - flightAlpha(progress, mini, heightPx) else 1f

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
internal val MINI_FOLDED_TAB = 44.dp
private const val UP_NEXT_SHOWN = 5
private val UP_NEXT_ROW = 56.dp
private val UP_NEXT_COVER = 40.dp

/** The flying cover lands between these shares of the sheet's way, whatever the mini player's place. */
private const val MEET_LEAST = 0.05f
private const val MEET_MOST = 0.6f

/** The mini player's cover corners, and now playing's: the flying cover's corners go from one to the other. */
internal val MINI_COVER_CORNER = 6.dp
internal val BIG_COVER_CORNER = 10.dp

/** The cover on its way between the mini player and now playing, for both ends to find ([CoverFlight]). */
val LocalCoverFlight = androidx.compose.runtime.staticCompositionLocalOf { CoverFlight() }

/** The floating bar's mini player: swiped for songs ([swipe]), held for Up next ([onHold]), [leading] at its left. */
internal class FloatingMini(val swipe: Boolean, val onHold: () -> Unit, val leading: @Composable () -> Unit)
