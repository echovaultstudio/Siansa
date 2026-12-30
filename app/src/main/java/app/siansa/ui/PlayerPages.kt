package app.siansa.ui

import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import app.siansa.data.cover
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.zIndex
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import app.siansa.data.Song

/**
 * The big cover. Swipe it left for the next song and right for the previous one: it follows the finger,
 * slides out, and the new cover slides in from the other side. Tap opens the album. [roomPx] is how wide its room is: where
 * the cover is narrower than that, it still goes all the way out.
 */
@Composable
internal fun SwipeCover(song: Song?, onTap: () -> Unit, slideLabel: SlideLabel? = null, onHold: (() -> Unit)? = null, roomPx: Float = 0f) {
    val fade = LocalCoverFade.current
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    val currentId by rememberUpdatedState(song?.id)
    val blur by androidx.compose.animation.core.animateDpAsState(slideBlur(slideLabel), Motion.fast(), label = "coverBlur")
    // The cover's corners follow the look's (the Design lab's Corners), as a card's do.
    val coverShape = glassCardShape
    BoxWithConstraints(Modifier.biggestSquare()) {
        val width = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val away by rememberUpdatedState(maxOf(width * 1.15f, roomPx))

        suspend fun change(forward: Boolean) {
            val before = currentId
            offset.animateTo(if (forward) -away else away, Motion.exit())
            if (forward) graph.player.next() else graph.player.previousTrack()
            // Wait for the new song before bringing a cover back in, so the old one doesn't flash.
            withTimeoutOrNull(600) { snapshotFlow { currentId }.first { it != before } }
            offset.snapTo(if (forward) away else -away)
            offset.animateTo(0f, Motion.enter())
        }

        val coverModifier = Modifier
                .fillMaxSize()
                // No shadow under the cover: it lies flat on the background, so when the lyrics take its place
                // ([CoverOrLyrics]) only the picture fades and nothing around it changes.
                .graphicsLayer {
                    translationX = offset.value
                    alpha = (1f - (kotlin.math.abs(offset.value) / width).coerceIn(0f, 1f) * 0.5f) * fade()
                    shape = coverShape
                    clip = true
                }
                .then(if (blur > 0.dp) Modifier.blur(blur, androidx.compose.ui.draw.BlurredEdgeTreatment(coverShape)) else Modifier)
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                val v = offset.value
                                when {
                                    v < -width * 0.25f && graph.player.hasNext() -> change(forward = true)
                                    v > width * 0.25f -> change(forward = false)
                                    else -> offset.animateTo(0f, Motion.drag())
                                }
                            }
                        },
                        onDragCancel = { scope.launch { offset.animateTo(0f, Motion.drag()) } },
                    ) { change, dx ->
                        change.consume()
                        scope.launch { offset.snapTo(offset.value + dx) }
                    }
                }
                // A tap opens the album; held, the cover opens the song's menu (the ⋮'s).
                .holdClickable(
                    enabled = song != null,
                    onClick = { if (song?.albumId != null) onTap() },
                    onLongClick = onHold,
                    onLongClickLabel = "More for this song",
                )
        BigCover(song?.cover, song?.albumId, coverModifier, coverShape)
        SlideCoverLabel(slideLabel, Modifier.fillMaxSize().clip(coverShape))
    }
}

/**
 * Whether the queue, brought up with the finger, opens when it's let go: the finger has gone a little way up ([upPx])
 * and didn't leave going quickly down ([speed] px a second, up above zero). So a short swipe up is enough: the queue
 * never slides back for not being pulled far.
 */
internal fun swipeOpensQueue(upPx: Float, speed: Float): Boolean = upPx > QUEUE_PULL_PX && speed > -QUEUE_FLICK

/** How fast downward the finger has to leave for a queue brought part way up to go back down (px a second). */
private const val QUEUE_FLICK = 1200f

/** How the queue carries on up, or goes back down, once let go: quick, with no bounce. */

/**
 * Which of now playing's two pages a drag ends on: where it was let go ([position], 0 the cover to 1 the second page)
 * unless it was flicked ([velocity] px a second, to the left below zero), which goes that way from anywhere.
 */
internal fun pageAfterDrag(position: Float, velocity: Float): Int = when {
    velocity < -PAGE_FLICK -> 1
    velocity > PAGE_FLICK -> 0
    else -> if (position >= 0.5f) 1 else 0
}

private const val PAGE_FLICK = 600f

/** How a page comes to rest once let go: quick, with no bounce past its place. */

/**
 * Where now playing's two pages are: [at] runs from 0, the cover, to 1, the second page, and follows a finger between
 * them. They are moved by hand and not by a pager, which cuts what it holds at its own edges: the cover's shadow, cut
 * there, showed as a dark frame round it.
 *
 * The finger moves [at] there and then, and only the glide after it runs in [scope], one at a time. Moves that were
 * launched instead could arrive after the finger had let go and stop the glide part way, with both pages half in view.
 * [scope] is the player's own: the second page leaves the screen as the cover comes back, and would take the glide along.
 */
@Stable
internal class PlayerPages(private val scope: CoroutineScope) {
    /** The second page is being pulled down from its top: the player gives way slowly, and closes only by distance. */
    var readingPull = false
    var at by mutableFloatStateOf(0f)
        private set
    var moves = true
    var slidePx = 1f

    /** Where [at] is headed: a page while it glides there, else where it is. */
    private var headed by mutableFloatStateOf(0f)
    private var glide: Job? = null

    /** Whether the second page is the one shown, or the nearer. */
    val onSecond: Boolean by derivedStateOf { headed >= 0.5f }

    /** The finger moved [dx] px: the pages move with it, out of a glide too. */
    fun dragBy(dx: Float) = place(at - dx / slidePx)

    /** The finger let go at [velocity] (px a second): on to one of the two pages ([pageAfterDrag]), never between them. */
    fun letGo(velocity: Float) = show(pageAfterDrag(at, velocity), velocity)

    /** Glides to [page], carrying the finger's [velocity] (px a second) along. */
    fun show(page: Int, velocity: Float = 0f) {
        if (!moves) return place(page.toFloat())
        glide?.cancel()
        headed = page.toFloat()
        glide = scope.launch {
            animate(at, page.toFloat(), -velocity / slidePx, Motion.drag()) { value, _ -> at = value.coerceIn(0f, 1f) }
        }
    }

    /** Back on the cover at once: there's no second page any more. */
    fun reset() = place(0f)

    private fun place(to: Float) {
        glide?.cancel()
        at = to.coerceIn(0f, 1f)
        headed = at
    }
}

/**
 * A drag here moves now playing's two pages with the finger, and lets go onto the nearer one ([pageAfterDrag]): on the
 * name, and on the second page itself. A screen reader gets the same as an action. Drawn smaller ([shrinkToFit]), a drag
 * is measured on what it's on, so it's brought back to the screen's own pixels: the pages stay under the finger.
 */
@Composable
internal fun Modifier.pageDrag(pages: PlayerPages): Modifier {
    var drawnAt by remember { mutableFloatStateOf(1f) }
    val drag = rememberDraggableState { dx -> pages.dragBy(dx * drawnAt) }
    return this
        .onGloballyPositioned { drawnAt = it.scaleInRoot() }
        .draggable(drag, Orientation.Horizontal, onDragStopped = { velocity -> pages.letGo(velocity * drawnAt) })
        .semantics {
            customActions = listOf(
                CustomAccessibilityAction(if (pages.onSecond) "Show the cover" else "About the artist and this song") {
                    pages.show(if (pages.onSecond) 0 else 1)
                    true
                },
            )
        }
}

/**
 * The cover's place on now playing, holding the [cover] and the second page ([info]) side by side, a screen's width
 * apart. On the cover a sideways swipe changes the song, so the pages only move from the name; on the second page a
 * drag on it moves them too.
 */
@Composable
internal fun CoverPages(pages: PlayerPages, cover: @Composable () -> Unit, info: @Composable () -> Unit) {
    // The second page is only there once it starts to come in.
    val infoShown by remember { derivedStateOf { pages.at > 0f } }
    Box(Modifier.biggestSquare().testTag("playerPages")) {
        Box(Modifier.fillMaxSize().graphicsLayer { translationX = -pages.at * pages.slidePx }) { cover() }
        if (infoShown) {
            Box(Modifier.fillMaxSize().graphicsLayer { translationX = (1f - pages.at) * pages.slidePx }.pageDrag(pages)) { info() }
        }
    }
}

/**
 * Whether a panel over the player (the queue, the lyrics) closes when it's let go, pulled down [pulledPx] of its
 * [heightPx] at [speed] px a second: a fifth of the way, or a quick flick.
 */
internal fun pullCloses(pulledPx: Float, heightPx: Float, speed: Float): Boolean =
    pulledPx > heightPx * 0.2f || (pulledPx > 30f && speed > 1200f)

/** How far up the queue button has to be pulled to open the queue. */
internal const val QUEUE_PULL_PX = 40f

/**
 * How much of the cover's side of [CoverOrLyrics] shows, 1 to 0, read while drawing. The cover ([SwipeCover]) and
 * the About page take it as their alpha.
 */
internal val LocalCoverFade = androidx.compose.runtime.staticCompositionLocalOf<() -> Float> { { 1f } }

/**
 * The cover's place on now playing: the [cover] or the [lyrics], changing in one fade. Both stay where they are and
 * cross at Fast: the one comes in as the other goes, with no moment where neither shows. The lyrics are made [ready]
 * behind the cover before they are asked for, so they open with their lines already there. The cover is always there and keeps
 * the slot its own size (a square, centred as before); the lyrics lie over it at that size. The cover has no shadow
 * and fades itself through [LocalCoverFade], so nothing around it changes while it goes. Whichever side is more than half shown lies on top and takes every touch; the other is
 * hidden from TalkBack.
 */
@Composable
internal fun CoverOrLyrics(open: Boolean, ready: Boolean, lyrics: @Composable (shown: Boolean) -> Unit, cover: @Composable () -> Unit) {
    val shown = androidx.compose.animation.core.animateFloatAsState(if (open) 1f else 0f, Motion.fast(), label = "coverOrLyrics")
    val lyricsLead = shown.value >= 0.5f
    val coverShown = remember(shown) { { 1f - shown.value } }
    Box {
        Box(
            Modifier
                .zIndex(if (lyricsLead) 0f else 1f)
                .then(if (lyricsLead) Modifier.clearAndSetSemantics { } else Modifier),
        ) { androidx.compose.runtime.CompositionLocalProvider(LocalCoverFade provides coverShown) { cover() } }
        if (ready || open || shown.value > 0f) {
            Box(
                Modifier
                    .matchParentSize()
                    .zIndex(if (lyricsLead) 1f else 0f)
                    .graphicsLayer { alpha = shown.value }
                    // On top, it takes every touch in its square, so none reaches the cover under it.
                    .then(if (lyricsLead) Modifier.pointerInput(Unit) { } else Modifier.clearAndSetSemantics { })
                    .testTag("coverOrLyricsLyrics"),
            ) { lyrics(open) }
        }
    }
}
