package app.siansa.tvapp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.log.AppLog
import app.siansa.ui.Space
import kotlinx.coroutines.delay
import app.siansa.ui.Corner
import app.siansa.ui.TextStyles

/** What the TV shows full screen while it's being added to Siansa Beats from the phone's setup. */
data class TvBeatsNumberWords(val title: String, val number: String?, val line: String, val button: String)

/**
 * The words for [state] (issue #1710; the owner, 12 Dec: "the tv should also show the number first thing as a safety net
 * if beats doesnt get added during scan step"): the six digits Siansa Beats' page shows, when it opened on the phone.
 */
fun tvBeatsNumberWords(state: TvPhoneSetup.Beats): TvBeatsNumberWords = when (state) {
    is TvPhoneSetup.Beats.Waiting -> TvBeatsNumberWords(
        title = "Adding this TV to Siansa Beats",
        number = state.check,
        line = "If Siansa Beats' page opened on your phone, check it shows this number, sign in if it asks, and tap Add this TV." +
            (state.problem?.let { "\n$it" } ?: ""),
        button = "Hide",
    )
    is TvPhoneSetup.Beats.Added -> TvBeatsNumberWords("Siansa Beats is connected", null, "✓ This TV was added as ${state.name}.", "OK")
    is TvPhoneSetup.Beats.Failed -> TvBeatsNumberWords("Siansa Beats isn't connected", null, state.words, "OK")
}

/** Which showing of [state] this is: a hidden one stays hidden, a new one (added, failed) shows again. */
internal fun tvBeatsNumberKey(state: TvPhoneSetup.Beats): String = when (state) {
    is TvPhoneSetup.Beats.Waiting -> "waiting:${state.check}"
    is TvPhoneSetup.Beats.Added -> "added:${state.name}"
    is TvPhoneSetup.Beats.Failed -> "failed:${state.words}"
}

/** Whether the number shows for [state], when the showing [hidden] was closed: not when there's nothing, or it's that one. */
internal fun tvBeatsNumberShows(state: TvPhoneSetup.Beats?, hidden: String?): Boolean =
    state != null && tvBeatsNumberKey(state) != hidden

/** How long "Siansa Beats is connected" stays before it goes by itself. */
internal const val ADDED_SHOWS_MS = 4_000L

/**
 * Siansa Beats' number on the TV, first thing (issue #1710): as soon as the TV is set up from the phone with Siansa Beats
 * on, the six digits show full screen over whatever page is open, so they're there to compare when Siansa Beats' page
 * opens on the phone. It stays until the TV has its key (then says so for a moment), or Hide or Back closes it; the
 * digits are under Settings › Siansa Beats too.
 */
@Composable
fun TvBeatsNumber() {
    val state by TvPhoneSetup.beats.collectAsStateWithLifecycle()
    var hidden by rememberSaveable { mutableStateOf<String?>(null) }
    val now = state ?: return
    if (!tvBeatsNumberShows(now, hidden)) return
    val key = tvBeatsNumberKey(now)
    val words = tvBeatsNumberWords(now)
    val hide = { hidden = key; AppLog.i("Beats", "The TV's Siansa Beats number was closed (${key.substringBefore(':')})") }
    if (now is TvPhoneSetup.Beats.Added) LaunchedEffect(key) { delay(ADDED_SHOWS_MS); hidden = key }
    val button = remember { FocusRequester() }
    Dialog(onDismissRequest = hide, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.85f)).testTag("tvBeatsNumber"), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = NUMBER_WIDTH).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(Corner.Sheet)).padding(Space.Large),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Space.Page),
            ) {
                Text(words.title, style = TextStyles.Headline, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
                words.number?.let {
                    Text(
                        it,
                        style = TextStyles.Display.copy(fontSize = 57.sp, lineHeight = 64.sp, letterSpacing = 6.sp),  // text: exact
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("tvBeatsNumberDigits"),
                    )
                }
                Text(words.line, style = TextStyles.Heading, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                TvButton(words.button, icon = null, onClick = hide, modifier = Modifier.focusRequester(button), strong = true)
            }
        }
    }
    LaunchedEffect(key) { runCatching { button.requestFocus() } }
}

private val NUMBER_WIDTH = 720.dp
