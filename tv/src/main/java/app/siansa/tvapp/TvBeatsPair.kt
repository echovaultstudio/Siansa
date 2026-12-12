package app.siansa.tvapp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.log.AppLog
import app.siansa.pairing.BeatsPairing
import app.siansa.ui.LocalGraph
import app.siansa.ui.Space
import app.siansa.ui.TvTextBox
import app.siansa.ui.TvTextKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Siansa Beats on this TV (issue #1695; the owner, 11 Dec: "ideally users dont need to set it up though because its
 * difficult with a tv keyboard… qr code for all things siansa beats via toggles on tv not just the scrobbling"): a QR
 * code the phone scans on the home network, which opens Siansa Beats' own page, where Add this TV makes the TV a key of
 * its own, which the TV then picks up ([BeatsPairing]); and a switch for each thing Siansa Beats does on the TV (scrobbling, loudness, DJ blends,
 * genres, similar music, Home's mixes), as on the phone's Siansa Beats card. Without Siansa Beats' address yet (a TV
 * signed in from a phone brings it), it's asked for first.
 */
@Composable
fun TvBeatsPair() {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    // What this Siansa Beats can do, as it says (each switch is offered by it).
    app.siansa.net.BeatsSound.traits.collectAsStateWithLifecycle().value
    app.siansa.net.BeatsSound.mixes.collectAsStateWithLifecycle().value
    var round by remember { mutableIntStateOf(0) }
    var added by remember { mutableStateOf<String?>(null) }
    // Siansa Beats' address, changed here: the TV has no Siansa Beats in Services (issue #1699). A new address shows a
    // new code, even after the TV was added to the old one on this page (Gitar's review of #1700).
    var changing by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxSize().padding(horizontal = TV_EDGE),
        horizontalArrangement = Arrangement.spacedBy(Space.Large),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = Space.Large), verticalArrangement = Arrangement.spacedBy(Space.Page)) {
            Text("Siansa Beats on this TV", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
            // Being added from the phone's setup (issue #1710): the phone opened Siansa Beats' page for it.
            TvPhoneSetup.beats.collectAsStateWithLifecycle().value?.let { fromPhone ->
                Note(tvBeatsFromPhoneLine(fromPhone))
            }
            when {
                !settings.beatsSetUp || changing -> BeatsAddress(settings.beatsUrl, onSaved = { changing = false; added = null; round++ })
                added != null -> {
                    Text("Added as $added. This TV now has a key of its own for Siansa Beats.", style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.testTag("tvBeatsAdded"))
                    TvButton("Add it again", Icons.Rounded.Refresh, onClick = { added = null; round++ })
                }
                else -> {
                    PairStep(1, "Scan the code with your phone, on the same home network as the TV.")
                    PairStep(2, "Siansa Beats' page opens. Sign in if it asks, check it shows the number under the code, then tap Add this TV.")
                    PairStep(3, "In a few seconds the TV has a key of its own: nothing to type.")
                    Note(
                        if (settings.beatsKey.isNotBlank()) "This TV already has a key for Siansa Beats. Adding it again gives it a new one."
                        else "Siansa Beats lists each TV under Setup › Access, where you can remove it.",
                    )
                }
            }
            if (settings.beatsSetUp && !changing) {
                TvSettingRow("Siansa Beats' address", AppLog.redact(settings.beatsUrl), onClick = { changing = true },
                    modifier = Modifier.testTag("tvBeatsAddress"))
            }
            // What Siansa Beats does here, a switch each (the owner: "via toggles on tv").
            if (settings.beatsSetUp) {
                Text("What Siansa Beats does on this TV", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = Space.Small))
                for (use in app.siansa.ui.beatsSwitchesOnTv(graph, settings)) {
                    TvSwitchRow(use.label, use.line, on = use.on, onChange = use.set,
                        modifier = Modifier.testTag(use.tag).then(if (use.offered) Modifier else Modifier.alpha(UNOFFERED_ALPHA)))
                }
            }
        }
        if (settings.beatsSetUp && added == null && !changing) {
            BeatsCode(settings.beatsUrl, round, onAdded = { name -> added = name })
        }
    }
}

/**
 * The QR code, and the TV asking Siansa Beats for its key every few seconds while it shows ([BeatsPairing]): sealed
 * with this code's one-time key, so only this TV can open it.
 */
@Composable
private fun BeatsCode(beatsUrl: String, round: Int, onAdded: (String) -> Unit) {
    val graph = LocalGraph.current
    // A key pair for this code (issue #1701): the public half in the code, the private half never leaves the TV.
    val keys = remember(round, beatsUrl) { BeatsPairing.newKeys() }
    val code = remember(round, beatsUrl) { BeatsPairing.newCode() }
    val url = remember(round, beatsUrl) { BeatsPairing.pageUrl(beatsUrl, code, BeatsPairing.tvName(android.os.Build.MODEL.orEmpty()), keys.public) }
    val check = remember(keys) { BeatsPairing.checkNumber(keys.public) }
    var problem by remember(round, beatsUrl) { mutableStateOf<String?>(null) }
    LaunchedEffect(round, beatsUrl) {
        val given = BeatsPairing.waitForKey(
            get = { path -> withContext(Dispatchers.IO) { graph.beats.getOpen(path) } },
            post = { path, body, key -> withContext(Dispatchers.IO) { graph.beats.postWithKey(path, body, key) } },
            code = code, privateKey = keys.private, problem = { problem = it },
        ) ?: run {
            problem = "No word from Siansa Beats for ten minutes. Add it again for a new code."
            return@LaunchedEffect
        }
        // The TV's own key in place of any it had, and its listens sent there (the owner: "the tv app still to
        // scrobble"); the other switches stay as they are.
        graph.settings.save(graph.settings.current.copy(beatsKey = given.key, scrobbleBeats = true))
        AppLog.i("Beats", "This TV was added to Siansa Beats from its QR code (as ${given.name}, id ${given.id})")
        onAdded(given.name.ifBlank { "this TV" })
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.Page)) {
        Box(
            Modifier.size(BEATS_QR_SIZE).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(Space.Page)).padding(Space.Section),
            contentAlignment = Alignment.Center,
        ) {
            QrCode(url, Modifier.fillMaxSize().testTag("tvBeatsQr"))
        }
        // The same six digits as Siansa Beats' page: a request changed on the way wouldn't match.
        Text("Siansa Beats shows $check", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("tvBeatsCheck"))
        problem?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error, modifier = Modifier.width(BEATS_QR_SIZE)) }
    }
}

/**
 * Siansa Beats' address, typed once when the TV has none (a TV signed in from a phone brings it), or changed from
 * [now]; [onSaved] once it's kept.
 */
@Composable
private fun BeatsAddress(now: String, onSaved: () -> Unit) {
    val graph = LocalGraph.current
    var address by rememberSaveable { mutableStateOf(now) }
    var problem by remember { mutableStateOf<String?>(null) }
    Note(
        if (now.isBlank()) "First, Siansa Beats' address on your home network: the one your phone's Siansa has under Settings › Services › Siansa Beats."
        else "Siansa Beats' address on your home network. A new address needs this TV added again with the code.",
    )
    TvTextBox(address, { address = it }, "Siansa Beats' address", Modifier.width(ADDRESS_WIDTH), placeholder = "192.168.1.10:8090", kind = TvTextKind.ADDRESS)
    problem?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleMedium) }
    TvButton("Next", Icons.Rounded.CheckCircle, strong = true, onClick = {
        if (address.isBlank()) { problem = "Type Siansa Beats' address."; return@TvButton }
        problem = runCatching { graph.settings.save(graph.settings.current.copy(beatsUrl = address.trim())) }
            .fold({ AppLog.i("Beats", "Siansa Beats' address set on the TV: ${AppLog.redact(graph.settings.current.beatsUrl)}"); onSaved(); null }, { it.message ?: "That address can't be used." })
    })
}

@Composable
private fun PairStep(n: Int, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.Page), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(PAIR_DOT).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(percent = 50)), contentAlignment = Alignment.Center) {
            Text(n.toString(), color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleMedium)
        }
        Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.fillMaxWidth())
    }
}

private val BEATS_QR_SIZE = 320.dp
private val PAIR_DOT = 32.dp
private val ADDRESS_WIDTH = 480.dp
/** A switch this Siansa Beats can't do yet: there, but quiet. */
private const val UNOFFERED_ALPHA = 0.5f

/** What the Siansa Beats page says about adding the TV from the phone's setup (issue #1710). */
internal fun tvBeatsFromPhoneLine(state: TvPhoneSetup.Beats): String = when (state) {
    is TvPhoneSetup.Beats.Waiting -> "Adding this TV from your phone. If Siansa Beats' page opened there, check it shows ${state.check} and tap Add this TV." +
        (state.problem?.let { " $it" } ?: "")
    is TvPhoneSetup.Beats.Added -> "Added from your phone as ${state.name}."
    is TvPhoneSetup.Beats.Failed -> state.words
}
