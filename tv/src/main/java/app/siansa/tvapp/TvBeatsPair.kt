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
import app.siansa.pairing.Pairing
import app.siansa.ui.LocalGraph
import app.siansa.ui.Space
import app.siansa.ui.TvTextBox
import app.siansa.ui.TvTextKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
            when {
                !settings.beatsSetUp || changing -> BeatsAddress(settings.beatsUrl, onSaved = { changing = false; added = null; round++ })
                added != null -> {
                    Text("Added as $added. This TV now has a key of its own for Siansa Beats.", style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.testTag("tvBeatsAdded"))
                    TvButton("Add it again", Icons.Rounded.Refresh, onClick = { added = null; round++ })
                }
                else -> {
                    PairStep(1, "Scan the code with your phone, on the same home network as the TV.")
                    PairStep(2, "Siansa Beats' page opens. Sign in if it asks, then tap Add this TV.")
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
    val key = remember(round, beatsUrl) { Pairing.newKey() }
    val code = remember(round, beatsUrl) { BeatsPairing.newCode() }
    val url = remember(round, beatsUrl) { BeatsPairing.pageUrl(beatsUrl, code, BeatsPairing.tvName(android.os.Build.MODEL.orEmpty()), key) }
    var problem by remember(round, beatsUrl) { mutableStateOf<String?>(null) }
    LaunchedEffect(round, beatsUrl) {
        while (true) {
            delay(CLAIM_EVERY_MS)
            val answer = withContext(Dispatchers.IO) { runCatching { graph.beats.get(BeatsPairing.claimPath(code)) } }
            val sealed = answer.getOrNull()?.let { (it as? kotlinx.serialization.json.JsonObject)?.get("sealed") as? kotlinx.serialization.json.JsonPrimitive }?.content
            val failed = answer.exceptionOrNull()
            if (failed is kotlinx.coroutines.CancellationException) throw failed
            problem = failed?.let { "Siansa Beats isn't answering (${it.message}). Check its address on this page, and that it's 0.96 or newer." }
            if (sealed == null) continue
            val given = BeatsPairing.open(sealed, key)
            if (given == null) {
                AppLog.w("Beats", "Siansa Beats gave a key this code can't open")
                continue
            }
            // Said to Siansa Beats first, which otherwise removes the key after ten minutes: the TV keeps the key only
            // once it's told (Gitar's review of #1696). Asked again next time round when it doesn't get through (the key
            // is given again until then). The claim is open, so it needs no key of the TV's.
            val said = withContext(Dispatchers.IO) { runCatching { graph.beats.post(BeatsPairing.CLAIMED_PATH, BeatsPairing.claimedBody(code)) } }
            val notSaid = said.exceptionOrNull()
            if (notSaid is kotlinx.coroutines.CancellationException) throw notSaid
            if (notSaid != null) {
                AppLog.w("Beats", "Siansa Beats wasn't told the TV has its key: ${notSaid.message}")
                continue
            }
            // The TV's own key in place of any it had, and its listens sent there (the owner: "the tv app still to
            // scrobble"); the other switches stay as they are.
            graph.settings.save(graph.settings.current.copy(beatsKey = given.key, scrobbleBeats = true))
            AppLog.i("Beats", "This TV was added to Siansa Beats from its QR code (as ${given.name}, id ${given.id})")
            onAdded(given.name.ifBlank { "this TV" })
            break
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.Page)) {
        Box(
            Modifier.size(BEATS_QR_SIZE).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(Space.Page)).padding(Space.Section),
            contentAlignment = Alignment.Center,
        ) {
            QrCode(url, Modifier.fillMaxSize().testTag("tvBeatsQr"))
        }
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
/** How often the TV asks Siansa Beats for its key while the code shows. */
private const val CLAIM_EVERY_MS = 3_000L
private val PAIR_DOT = 32.dp
private val ADDRESS_WIDTH = 480.dp
/** A switch this Siansa Beats can't do yet: there, but quiet. */
private const val UNOFFERED_ALPHA = 0.5f
