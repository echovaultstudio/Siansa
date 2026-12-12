package app.siansa.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.data.Users
import app.siansa.log.AppLog
import app.siansa.pairing.Pairing
import app.siansa.pairing.PhonePairing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Set up your TV, whenever a TV's QR code has opened the phone's Siansa (issue #1710). */
@Composable
fun TvSetupHost() {
    val link by PhonePairing.pending.collectAsStateWithLifecycle()
    link?.let { TvSetupSheet(it, onDone = PhonePairing::done) }
}

/** Where sending the setup has got to. */
private sealed interface TvSending {
    data object Not : TvSending
    data object Busy : TvSending
    data class Done(val reply: Pairing.Reply, val beats: PhonePairing.BeatsAdd? = null) : TvSending
    data object Failed : TvSending
}

/**
 * Set up your TV (issue #1710; the owner, 12 Dec: "scan qr code on tv and be able to toggle libraries, services on phone
 * on/off and they get added to the tv automatically with their passwords and addresses from the phone"): every server
 * and user on this phone with a switch and its libraries to tick, then each service it has with a switch. Set up TV
 * sends what's on, sealed with the TV's code, and with Siansa Beats on opens Siansa Beats' Add this TV page for it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TvSetupSheet(link: Pairing.Link, onDone: () -> Unit) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val links = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val users = remember { Users.all(context).filter { it.connected } }
    val shownOnPhone = remember { Users.shown(context) }
    fun settingsOf(id: Int) = if (id == Users.active) graph.settings.current else graph.guests.settingsOf(id).current
    // Every server on (one step); each one's libraries as they're chosen on the phone (none: all of them).
    var on by remember { mutableStateOf(users.map { it.id }.toSet()) }
    var libraries by remember { mutableStateOf(users.associate { it.id to settingsOf(it.id).syncFolders }) }
    // The services any picked server has, each on until switched off.
    val offered = remember(on) { tvSetupParts(users.filter { it.id in on }.map { Pairing.Services.of(settingsOf(it.id)) }) }
    var partsOff by remember { mutableStateOf(emptySet<Pairing.Part>()) }
    var sending by remember { mutableStateOf<TvSending>(TvSending.Not) }

    ModalBottomSheet(onDismissRequest = onDone, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = Space.Page).testTag("tvSetup")) {
            Column(Modifier.padding(horizontal = Space.Page)) {
                Text("Set up your TV", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "Siansa on the TV at ${link.host} gets what's switched on, with the logins from this phone. " +
                        "It goes straight to the TV on your home network, locked with the TV's code.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when (val now = sending) {
                is TvSending.Done -> {
                    SetUpDone(now.reply, now.beats, onOpenBeats = { page -> openBeats(links, page) }, onDone = onDone)
                    return@Column
                }
                else -> Unit
            }
            Spacer(Modifier.height(Space.Small))
            PanelLabel("SERVERS")
            for (u in users) {
                val picked = u.id in on
                val folders by loadState("tvSetup-folders-${u.id}") {
                    if (u.id == Users.active) graph.source.musicFolders() else graph.guests.apiOf(u.id).musicFolders()
                }
                val all = folders.valueOrNull().orEmpty()
                val chosen = chosenLibraries(libraries[u.id].orEmpty(), all.map { it.id })
                TvSetupServerRow(
                    name = u.title,
                    line = u.serverLine + if (u.id == Users.active) " · In use on this phone" else "",
                    picked = picked,
                    libraries = all.map { it.name to (it.id in chosen) },
                    onToggle = { now -> on = if (now) on + u.id else on - u.id },
                    onLibrary = { i ->
                        val f = all[i]
                        // At least one library stays, as in Sources.
                        val next = if (f.id in chosen) chosen - f.id else chosen + f.id
                        if (next.isNotEmpty()) libraries = libraries + (u.id to (if (next.size == all.size) emptySet() else next))
                    },
                )
            }
            if (offered.isNotEmpty()) {
                PanelLabel("SERVICES")
                for (part in offered) {
                    TvSetupServiceRow(part, picked = part !in partsOff) { now -> partsOff = if (now) partsOff - part else partsOff + part }
                }
            }
            if (sending == TvSending.Failed) {
                Text(
                    "The TV couldn't be set up. Check it's on the same Wi-Fi as this phone and still shows its code; if it says why, fix that and try again.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = Space.Page, vertical = Space.Small),
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Space.Page, vertical = Space.Small),
                horizontalArrangement = Arrangement.spacedBy(Space.Small, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDone) { Text("Cancel") }
                Button(
                    enabled = on.isNotEmpty() && sending != TvSending.Busy,
                    modifier = Modifier.testTag("tvSetupSend"),
                    onClick = {
                        val parts = offered.toSet() - partsOff
                        val setup = PhonePairing.setupOf(users, on.associateWith { libraries[it].orEmpty() }, parts, Users.active, shownOnPhone, ::settingsOf)
                            ?: return@Button
                        sending = TvSending.Busy
                        AppLog.i("Pairing", "Setting up the TV at ${link.host}: ${setup.servers.size} server(s), ${parts.joinToString { it.label }.ifEmpty { "no services" }}")
                        scope.launch {
                            val reply = withContext(Dispatchers.IO) { PhonePairing.send(graph.http, link, setup) }
                            sending = if (reply == null) TvSending.Failed else TvSending.Done(reply)
                            // Siansa Beats: the phone adds the TV with its own key, or else opens its page, once.
                            if (reply != null && reply.beatsPage.isNotBlank()) {
                                // On the app's scope (Gitar's review of #1714): tapping Done mustn't cut the add off halfway.
                                val how = graph.scope.async { PhonePairing.addTvToBeats(graph, reply) { page -> openBeats(links, page) } }.await()
                                sending = TvSending.Done(reply, how)
                            }
                        }
                    },
                ) { Text(if (sending == TvSending.Busy) "Setting up…" else "Set up TV") }
            }
        }
    }
}

/**
 * A server or user to set up on the TV: a switch, and while it's on, its libraries to tick (when it has more than one).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TvSetupServerRow(
    name: String,
    line: String,
    picked: Boolean,
    libraries: List<Pair<String, Boolean>>,
    onToggle: (Boolean) -> Unit,
    onLibrary: (Int) -> Unit,
) {
    SourceRow(
        name = name,
        status = line,
        icon = null,
        dimmed = !picked,
        modifier = Modifier.toggleable(picked, role = Role.Switch, onValueChange = onToggle).testTag("tvSetupServer"),
        trailing = { Switch(checked = picked, onCheckedChange = null) },
        under = if (!picked || libraries.size < 2) null else {
            {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.Small), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
                    libraries.forEachIndexed { i, (library, on) -> LibraryChip(library, on, enabled = true) { onLibrary(i) } }
                }
            }
        },
    )
}

/** A service to set up on the TV: its name, what it brings, and a switch. */
@Composable
internal fun TvSetupServiceRow(part: Pairing.Part, picked: Boolean, onToggle: (Boolean) -> Unit) {
    SourceRow(
        name = part.label,
        status = partLine(part),
        icon = null,
        dimmed = !picked,
        modifier = Modifier.toggleable(picked, role = Role.Switch, onValueChange = onToggle).testTag("tvSetupService"),
        trailing = { Switch(checked = picked, onCheckedChange = null) },
    )
}

/**
 * Sent: what happens on the TV now, and Siansa Beats: being added ([beats] null), added by this phone, or its page
 * opened to add it by hand (then offered again).
 */
@Composable
internal fun SetUpDone(reply: Pairing.Reply, beats: PhonePairing.BeatsAdd?, onOpenBeats: (String) -> Unit, onDone: () -> Unit) {
    Column(Modifier.padding(horizontal = Space.Page, vertical = Space.Page).testTag("tvSetupDone"), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
        Text("✓ Your TV is set up. It's syncing its library.", style = MaterialTheme.typography.bodyLarge)
        beatsDoneLine(reply, beats)?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("tvSetupBeats"))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.Small, Alignment.End)) {
            if (beats == PhonePairing.BeatsAdd.PAGE) TextButton(onClick = { onOpenBeats(reply.beatsPage) }) { Text("Open Siansa Beats") }
            Button(onClick = onDone) { Text("Done") }
        }
    }
}

/** What Set up your TV says about Siansa Beats once sent; null when it wasn't to be added. */
internal fun beatsDoneLine(reply: Pairing.Reply, beats: PhonePairing.BeatsAdd?): String? = when {
    reply.beatsPage.isBlank() || beats == PhonePairing.BeatsAdd.NONE -> null
    beats == null -> "Siansa Beats: adding the TV…"
    beats == PhonePairing.BeatsAdd.ADDED -> "✓ Siansa Beats: the TV is added, with a key of its own. It connects in a few seconds."
    else -> "Siansa Beats: check its page shows ${reply.check}, then tap Add this TV. Sign in there if it asks. " +
        "The TV shows the same number under Settings › Siansa Beats."
}

private fun openBeats(links: androidx.compose.ui.platform.UriHandler, page: String) {
    runCatching { links.openUri(page) }.onFailure { AppLog.w("Pairing", "No browser to open Siansa Beats' page: ${it.message}") }
}

/** What a service brings to the TV, under its name. */
internal fun partLine(part: Pairing.Part): String = when (part) {
    Pairing.Part.AUDIOMUSE -> "Radios, similar songs and sound search"
    Pairing.Part.AI -> "Names mixes and writes sound searches"
    Pairing.Part.BOOKS -> "Your audiobooks and podcasts"
    Pairing.Part.LASTFM -> "Scrobbling to Last.fm"
    Pairing.Part.LISTENBRAINZ -> "Scrobbling to ListenBrainz or Koito"
    Pairing.Part.BEATS -> "Its address, then its page opens to add the TV with a key of its own"
}

/** The services the picked servers have between them, in the order they're listed. */
internal fun tvSetupParts(services: List<Pairing.Services>): List<Pairing.Part> {
    val have = services.flatMap { it.parts }.toSet()
    return Pairing.Part.entries.filter { it in have }
}

/** The libraries ticked: those [chosen] that the server has, or all of them when none is. */
internal fun chosenLibraries(chosen: Set<String>, all: List<String>): Set<String> =
    chosen.filter { it in all }.toSet().ifEmpty { all.toSet() }
