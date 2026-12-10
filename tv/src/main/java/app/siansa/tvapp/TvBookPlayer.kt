package app.siansa.tvapp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.log.AppLog
import app.siansa.ui.LocalGraph
import app.siansa.ui.LocalNav
import app.siansa.ui.LocalSnack
import app.siansa.ui.Space
import kotlinx.coroutines.launch

/**
 * The book player on the TV (issue #895): an audiobook or a podcast episode, as the phone's book player plays it
 * ([app.siansa.playback.BookPlayer]: its own session, progress kept by Audiobookshelf). Like Now playing, no buttons:
 * OK plays and pauses, left and right jump back and forward by the book skips (Settings › Playback › Books), holding
 * them winds, and ▼ opens chapters, speed, a bookmark, the book's page and Stop. No sleep timer (the owner).
 */
@Composable
fun TvBookPlayer() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val state by graph.bookPlayer.state.collectAsStateWithLifecycle()
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val book = state.book
    var menu by remember { mutableStateOf(false) }
    var windTo by remember(book?.id) { mutableStateOf<Double?>(null) }
    // Nothing to show once it's stopped: back to where it was opened from.
    LaunchedEffect(book == null) { if (book == null) nav.popBackStack() }
    if (book == null) return
    app.siansa.ui.TvRemoteStage(
        onAction = { action ->
            AppLog.d("Tv", "Book player: ${action.name.lowercase().replace('_', ' ')}")
            when (action) {
                app.siansa.ui.RemoteAction.PLAY_PAUSE -> graph.bookPlayer.togglePlay()
                app.siansa.ui.RemoteAction.PREVIOUS -> graph.bookPlayer.skipBack()
                app.siansa.ui.RemoteAction.NEXT -> graph.bookPlayer.skipForward()
                app.siansa.ui.RemoteAction.MENU -> menu = true
            }
        },
        modifier = Modifier.fillMaxSize().clipToBounds(),
        onWind = { deltaMs -> windTo = bookWind(windTo ?: state.positionSec, deltaMs, book.durationSec) },
        onWindDone = {
            windTo?.let { graph.bookPlayer.seekTo(it) }
            windTo = null
        },
    ) {
        TvBackdrop(book.cover, MaterialTheme.colorScheme.background)
        Row(
            Modifier.fillMaxSize().padding(horizontal = TV_EDGE * 2, vertical = Space.Large),
            horizontalArrangement = Arrangement.spacedBy(Space.Large * 2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(BOOK_COVER), contentAlignment = Alignment.Center) {
                app.siansa.ui.Cover(book.cover, app.siansa.ui.LARGE_COVER, Modifier.size(BOOK_COVER), RoundedCornerShape(Space.Page))
                if (!state.playing) {
                    Box(Modifier.size(BOOK_COVER).background(Color.Black.copy(alpha = PAUSED_SHADE), RoundedCornerShape(Space.Page)))
                    Icon(Icons.Rounded.Pause, "Paused", Modifier.size(PAUSE_SIGN).testTag("tvBookPaused"), tint = Color.White)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    Text(book.title, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (book.author.isNotBlank()) Text(book.author, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    state.chapter?.let { c ->
                        Text(c.title.ifBlank { "Chapter ${c.index + 1}" }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("tvBookChapter"))
                    }
                }
                val at = windTo ?: state.positionSec
                Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    LinearProgressIndicator(
                        progress = { if (book.durationSec > 0) (at / book.durationSec).toFloat().coerceIn(0f, 1f) else 0f },
                        modifier = Modifier.fillMaxWidth().height(BAR_HEIGHT),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color.White.copy(alpha = BAR_TRACK_ALPHA),
                        drawStopIndicator = {},
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(app.siansa.ui.formatDuration(at.toLong()), style = MaterialTheme.typography.titleMedium,
                            color = if (windTo != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(app.siansa.ui.speedLabel(state.speed), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(app.siansa.ui.formatDuration(book.durationSec.toLong()), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(
                    bookGuide(settings.bookSkipBackSec, settings.bookSkipForwardSec),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("tvBookGuide"),
                )
            }
        }
    }
    if (menu) {
        val choices = buildList<Pair<String, () -> Unit>> {
            if (book.chapters.isNotEmpty()) {
                add("Previous chapter" to { graph.bookPlayer.previousChapter() })
                add("Next chapter" to { graph.bookPlayer.nextChapter() })
            }
            add("Speed: ${app.siansa.ui.speedLabel(state.speed)}" to { graph.bookPlayer.setSpeed(app.siansa.ui.nextSpeed(state.speed)) })
            add("Bookmark this place" to { graph.bookPlayer.bookmark { said -> scope.launch { snack.showSnackbar(said) } } })
            add("Go to the ${if (book.podcast) "podcast" else "book"}" to { nav.navigate(if (book.podcast) "podcast/${book.id}" else "book/${book.id}") })
            add("Stop" to { graph.bookPlayer.stop() })
        }
        // Speed keeps the list open, to step through the speeds.
        TvChoices(book.title, choices, onDismiss = { menu = false }, keepOpen = choices.map { it.first }.filter { it.startsWith("Speed") }.toSet())
    }
}

/** Where holding left or right winds to, in the book's seconds: [deltaMs] from [fromSec], kept inside the book. */
internal fun bookWind(fromSec: Double, deltaMs: Long, durationSec: Int): Double {
    val to = (fromSec + deltaMs / 1000.0).coerceAtLeast(0.0)
    return if (durationSec > 0) to.coerceAtMost((durationSec - 1).coerceAtLeast(0).toDouble()) else to
}

/** What the remote does in the book player, under its bar: "OK play / pause · ◀ 10 s · 30 s ▶ · ▼ more". */
internal fun bookGuide(backSec: Int, forwardSec: Int): String = "OK  play / pause   ·   ◀  $backSec s back   ·   $forwardSec s forward  ▶   ·   ▼  more"

private val BOOK_COVER = 320.dp
private val PAUSE_SIGN = 72.dp
private val BAR_HEIGHT = 4.dp
private const val BAR_TRACK_ALPHA = 0.25f
private const val PAUSED_SHADE = 0.45f
