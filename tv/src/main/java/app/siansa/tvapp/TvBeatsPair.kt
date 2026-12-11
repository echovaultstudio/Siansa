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
import androidx.compose.runtime.DisposableEffect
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
import app.siansa.pairing.Pairing
import app.siansa.ui.LocalGraph
import app.siansa.ui.Space
import app.siansa.ui.TvTextBox
import app.siansa.ui.TvTextKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Siansa Beats on this TV (issue #1695; the owner, 11 Dec: "ideally users dont need to set it up though because its
 * difficult with a tv keyboard… qr code for all things siansa beats via toggles on tv not just the scrobbling"): a QR
 * code the phone scans on the home network, which opens Siansa Beats' own page, where Add this TV sends the TV a key of
 * its own ([BeatsPairing]); and a switch for each thing Siansa Beats does on the TV (scrobbling, loudness, DJ blends,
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
    Row(
        Modifier.fillMaxSize().padding(horizontal = TV_EDGE),
        horizontalArrangement = Arrangement.spacedBy(Space.Large),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = Space.Large), verticalArrangement = Arrangement.spacedBy(Space.Page)) {
            Text("Siansa Beats on this TV", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
            when {
                !settings.beatsSetUp -> BeatsAddress()
                added != null -> {
                    Text("Added as $added. This TV now has a key of its own for Siansa Beats.", style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.testTag("tvBeatsAdded"))
                    TvButton("Add it again", Icons.Rounded.Refresh, onClick = { added = null; round++ })
                }
                else -> {
                    PairStep(1, "Scan the code with your phone, on the same home network as the TV.")
                    PairStep(2, "Siansa Beats' page opens. Sign in if it asks, then tap Add this TV.")
                    PairStep(3, "The TV gets a key of its own: nothing to type.")
                    Note(
                        if (settings.beatsKey.isNotBlank()) "This TV already has a key for Siansa Beats. Adding it again gives it a new one."
                        else "Siansa Beats lists each TV under Setup › Access, where you can remove it.",
                    )
                }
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
        if (settings.beatsSetUp && added == null) {
            BeatsCode(settings.beatsUrl, round, onAdded = { name -> added = name }, onAgain = { round++ })
        }
    }
}

/** The QR code, with the TV's small server behind it while it shows: it takes the key Siansa Beats sends. */
@Composable
private fun BeatsCode(beatsUrl: String, round: Int, onAdded: (String) -> Unit, onAgain: () -> Unit) {
    val graph = LocalGraph.current
    val key = remember(round, beatsUrl) { Pairing.newKey() }
    var url by remember(round, beatsUrl) { mutableStateOf<String?>(null) }
    var failed by remember(round, beatsUrl) { mutableStateOf(false) }
    val server = remember(round, beatsUrl) {
        PairingServer(key, path = BeatsPairing.PATH, page = false) { body, from ->
            val given = BeatsPairing.open(body, key) ?: return@PairingServer false
            graph.scope.launch {
                withContext(Dispatchers.Main) {
                    // The TV's own key in place of any it had, and its listens sent there (the owner: "the tv app still to
                    // scrobble"); the other switches stay as they are.
                    graph.settings.save(graph.settings.current.copy(beatsKey = given.key, scrobbleBeats = true))
                    AppLog.i("Beats", "This TV was added to Siansa Beats from its QR code (from $from, as ${given.name}, id ${given.id})")
                    onAdded(given.name.ifBlank { "this TV" })
                }
            }
            true
        }
    }
    LaunchedEffect(server) {
        val opened = withContext(Dispatchers.IO) { runCatching { server.open() }.getOrNull() }
        val tv = server.address
        if (opened == null || tv == null) failed = true
        else {
            url = BeatsPairing.pageUrl(beatsUrl, tv, BeatsPairing.tvName(android.os.Build.MODEL.orEmpty()), key)
            server.serve()
        }
    }
    DisposableEffect(server) { onDispose { server.close() } }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.Page)) {
        Box(
            Modifier.size(BEATS_QR_SIZE).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(Space.Page)).padding(Space.Section),
            contentAlignment = Alignment.Center,
        ) {
            val shown = url
            when {
                shown != null -> QrCode(shown, Modifier.fillMaxSize().testTag("tvBeatsQr"))
                failed -> Text("This TV isn't on a home network the phone can reach.", style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> Unit
            }
        }
        if (failed) TvButton("Try again", Icons.Rounded.Refresh, onClick = onAgain)
    }
}

/** Siansa Beats' address, typed once when the TV has none (a TV signed in from a phone brings it). */
@Composable
private fun BeatsAddress() {
    val graph = LocalGraph.current
    var address by rememberSaveable { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    Note("First, Siansa Beats' address on your home network: the one your phone's Siansa has under Settings › Services › Siansa Beats.")
    TvTextBox(address, { address = it }, "Siansa Beats' address", Modifier.width(ADDRESS_WIDTH), placeholder = "192.168.1.10:8090", kind = TvTextKind.ADDRESS)
    problem?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleMedium) }
    TvButton("Next", Icons.Rounded.CheckCircle, strong = true, onClick = {
        if (address.isBlank()) { problem = "Type Siansa Beats' address."; return@TvButton }
        problem = runCatching { graph.settings.save(graph.settings.current.copy(beatsUrl = address.trim())) }
            .fold({ AppLog.i("Beats", "Siansa Beats' address set on the TV: ${AppLog.redact(graph.settings.current.beatsUrl)}"); null }, { it.message ?: "That address can't be used." })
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
