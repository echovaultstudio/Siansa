package app.siansa.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.playback.MiniSlot
import app.siansa.playback.PreviewPlayer
import coil3.compose.AsyncImage

/**
 * The mini player's place at the foot of the screen, holding one player at a time (the owner, 9 Dec: a preview stacked
 * over the mini player, with a gap that grew as the bar folded): what's in it changes with a short slide and fade, and
 * it grows or shrinks to fit. [content] draws [slot]; nothing for [MiniSlot.NONE].
 */
@Composable
internal fun MiniSlotBox(slot: MiniSlot, modifier: Modifier = Modifier, content: @Composable (MiniSlot) -> Unit) {
    AnimatedContent(
        slot,
        modifier,
        transitionSpec = {
            (fadeIn(tween(MINI_SWAP_MS)) + slideInVertically(tween(MINI_SWAP_MS)) { it / 2 }) togetherWith
                (fadeOut(tween(MINI_SWAP_MS)) + slideOutVertically(tween(MINI_SWAP_MS)) { it / 2 }) using
                SizeTransform(clip = false) { _, _ -> tween(MINI_SWAP_MS) }
        },
        label = "miniSlot",
    ) { shown -> if (shown != MiniSlot.NONE) content(shown) }
}

/**
 * A Deezer preview in the mini player's place, instead of the song (the owner, 9 Dec: "show the preview in the actual
 * mini player with a light accent colour"): its picture, what it is, how far it's got, and Stop. Never both: the song
 * waits, paused, and comes back when the preview ends.
 */
@Composable
internal fun PreviewMini(
    playing: PreviewPlayer.Playing,
    floating: FloatingMini? = null,
    /** How far it's got, set for a still picture (screenshots); null follows the clock. */
    at: Float? = null,
    onStop: () -> Unit,
) {
    val slim = floating != null
    val dims = miniSize(floating?.size ?: 1f)
    val shape = if (slim) FloatingShape else RoundedCornerShape(Space.Small)
    // A light wash of the accent over the page's raised colour, so the words keep the theme's own colour in light and dark.
    val background = Accent.copy(alpha = PREVIEW_TINT).compositeOver(MaterialTheme.colorScheme.surfaceContainerHighest)
    Box(if (slim) Modifier else Modifier.padding(horizontal = Space.Small, vertical = Space.Tight)) {
        Box(Modifier.clip(shape).background(background).testTag("previewMini")) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .then(
                        if (slim) Modifier.heightIn(min = dims.height).padding(start = if (dims.big) Space.Page else Space.Medium, end = Space.Small)
                        else Modifier.padding(Space.Small),
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val coverSize = if (slim) dims.cover else MINI_COVER
                Box(
                    Modifier.size(coverSize).clip(RoundedCornerShape(MINI_COVER_CORNER)).background(Accent.copy(alpha = PREVIEW_TINT)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.MusicNote, null, tint = Accent)
                    if (playing.picture != null) AsyncImage(model = playing.picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                Spacer(Modifier.width(if (slim && !dims.big) Space.Small else Space.Medium))
                Column(Modifier.weight(1f)) {
                    Text(
                        playing.label, style = if (slim && !dims.big) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (playing.loading) "Loading the preview" else "Preview from Deezer · your music is paused",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                val button = if (slim) dims.button else MINI_BUTTON
                Box(Modifier.size(button), contentAlignment = Alignment.Center) {
                    if (playing.loading) CircularProgressIndicator(Modifier.size(button - Space.Small), color = Accent, strokeWidth = 2.dp)  // spacing: exact (a ring round Stop)
                    IconButton(onClick = onStop, modifier = Modifier.size(button).testTag("previewStop")) {
                        Icon(Icons.Rounded.Stop, "Stop the preview", tint = Accent)
                    }
                }
            }
            Box(Modifier.align(Alignment.BottomCenter)) { PreviewProgress(playing, at, if (slim) Space.Section else Space.Small) }
        }
    }
}

/** The preview playing [now], and the [last] one, still drawn while it slides away after it ends (Gitar, #1634). */
internal class LastPreview(val now: PreviewPlayer.Playing?, val last: PreviewPlayer.Playing?)

@Composable
internal fun rememberLastPreview(): LastPreview {
    val now by LocalGraph.current.previews.playing.collectAsStateWithLifecycle()
    var last by remember { mutableStateOf(now) }
    if (now != null && now != last) last = now
    return LastPreview(now, last)
}

/** How far the preview has got, a line along the bottom like the song's; nothing while it loads. */
@Composable
private fun PreviewProgress(playing: PreviewPlayer.Playing, at: Float?, edge: Dp) {
    if (playing.loading || playing.lengthMs <= 0) return
    var ticked by remember(playing) { mutableFloatStateOf(0f) }
    if (at == null) LaunchedEffect(playing) {
        // Once a frame until it's done; a preview is 30 seconds at most.
        while (ticked < 1f) {
            withFrameMillis { }
            ticked = previewDone(android.os.SystemClock.elapsedRealtime(), playing.startedAt, playing.lengthMs)
        }
    }
    val fraction = at ?: ticked
    Box(Modifier.fillMaxWidth().padding(horizontal = edge).height(2.dp).clip(RoundedCornerShape(1.dp)).background(Accent.copy(alpha = PREVIEW_TINT))) {  // spacing: exact (a hairline)
        Box(Modifier.fillMaxWidth(fraction).height(2.dp).background(Accent))  // spacing: exact (a hairline)
    }
}

/** How much of a preview [lengthMs] long, started at [startedAt], has played at [now]: 0 to 1. */
internal fun previewDone(now: Long, startedAt: Long, lengthMs: Int): Float =
    if (lengthMs <= 0) 0f else ((now - startedAt).toFloat() / lengthMs).coerceIn(0f, 1f)

private const val MINI_SWAP_MS = 220
private const val PREVIEW_TINT = 0.28f
