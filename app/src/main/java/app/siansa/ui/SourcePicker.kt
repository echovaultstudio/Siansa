package app.siansa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import app.siansa.data.UserEntry
import app.siansa.data.Users
import app.siansa.log.AppLog
import app.siansa.net.SourceKind

/**
 * The first screen of a new setup (issue #113), and all there is of Siansa until a server is set ([SiansaRoot]): which
 * kind of music server your music is on, then the smart extras and the connection details; or everything back from a
 * backup on Siansa Beats ([RestoreConnectScreen]).
 */
@Composable
fun SourcePickerScreen(nav: NavController) {
    val context = LocalContext.current
    val others = remember { Users.all(context).filter { it.id != Users.active && it.connected } }
    Screen(title = "Where's your music?", nav = null) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(vertical = Space.Small),
        ) {
            SetupRows(
                onPick = { kind ->
                    AppLog.i("Setup", "Source picked: ${kind.name}")
                    nav.navigate(extrasRoute(kind))
                },
                // A restore replaces every login's settings: not beside others already set up.
                onRestore = if (BEATS_OFFERED && others.isEmpty()) {
                    {
                        AppLog.i("Setup", "Restoring from Siansa Beats picked")
                        nav.navigate(RESTORE_CONNECT)
                    }
                } else null,
            )
            SwitchBackButtons(others)
        }
    }
}

/** What the setup's first page says: a row for each kind of server, then the backup on Siansa Beats ([onRestore]; null: none). */
@Composable
internal fun SetupRows(onPick: (SourceKind) -> Unit, onRestore: (() -> Unit)?) {
    Column {
        SetupWords("Welcome to Siansa! Pick where your music lives. You can add smart extras on the next step.")
        SourceKind.entries.forEach { kind -> SourceRow(kind) { onPick(kind) } }
        if (onRestore != null) {
            Spacer(Modifier.height(Space.Section))
            SetupWords("Used Siansa before? Your backup brings your servers, logins and settings back.")
            BeatsBackupRow(onRestore)
        }
    }
}

@Composable
private fun SetupWords(text: String) {
    Text(text, style = TextStyles.Detail, modifier = Modifier.padding(horizontal = Space.Page, vertical = Space.Small))
}

/** One kind of server in the picker, in its own colour (issue #1678): its logo and name, with what it covers behind an "i". */
@Composable
internal fun SourceRow(kind: SourceKind, onPick: () -> Unit) {
    val colour = serverColour(kind, MaterialTheme.colorScheme.surface)
    SetupRow("source-${kind.name}", AnnotatedString(kind.label), colour, colour, kind.detail, onPick) { ServerLogo(kind, Modifier.size(IconSize.Normal)) }
}

/** The way back from a backup on Siansa Beats: its own round icon as the logo, its name with the S in amber as everywhere. */
@Composable
internal fun BeatsBackupRow(onPick: () -> Unit) {
    SetupRow("source-beatsBackup", beatsNamed("Siansa Beats backup"), MaterialTheme.colorScheme.onSurface, beatsAmber(), BEATS_RESTORE_INFO, onPick) { BeatsLogo(Modifier.fillMaxSize()) }
}

/** What a restore at setup needs and brings, behind its row's "i". */
internal const val BEATS_RESTORE_INFO =
    "If Siansa backed up to Siansa Beats on this phone or another, everything can come back from there: your servers and logins, " +
        "settings, vibes, mixes and play history.\n\nYou need Siansa Beats' address and your backup password."

/** A row of the setup's first page: a [logo] in a soft circle of [circle] (or filling it), [name], and [about] it behind an "i". */
@Composable
private fun SetupRow(
    tag: String, name: AnnotatedString, colour: Color, circle: Color, about: String, onPick: () -> Unit, logo: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onPick).padding(horizontal = Space.Page, vertical = Space.Medium).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(circle.copy(alpha = 0.18f)).testTag("$tag-icon"), contentAlignment = Alignment.Center) {
            logo()
        }
        // Just the name beside the logo, centred on it.
        Text(
            name, style = TextStyles.Heading, fontWeight = FontWeight.SemiBold, color = colour, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = Space.Medium).testTag("$tag-words"),
        )
        InfoButton(name.text, about, "$tag-info")
    }
}

internal fun extrasRoute(kind: SourceKind) = "welcome/extras/${kind.name}"

/** Where the connection details open after the extras step: for [kind], with or without the AI fields. */
internal fun connectionsRoute(kind: SourceKind, extras: Boolean) = "settings/connections?source=${kind.name}&extras=$extras"

/**
 * The second step of a new setup (issue #113): Siansa Beats where this build offers it, else AudioMuse-AI, and AI
 * titles, which the rest of Siansa works without. Either way the connection details come next.
 */
@Composable
fun SmartExtrasScreen(nav: NavController, sourceName: String) {
    val kind = SourceKind.parse(sourceName)
    Screen(title = "Smart extras", nav = nav) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(Space.Medium),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(Corner.Card)).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Text(
                    smartExtrasName(BEATS_OFFERED),
                    style = TextStyles.Heading,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = Space.Medium),
                )
            }
            Text(smartExtrasWords(BEATS_OFFERED, kind), style = TextStyles.Detail)
            Button(
                onClick = { AppLog.i("Setup", "Smart extras: yes"); nav.navigate(connectionsRoute(kind, extras = true)) },
                modifier = Modifier.focusRing().fillMaxWidth().testTag("extrasYes"),
            ) { Text("Add ${smartExtrasName(BEATS_OFFERED)}") }
            OutlinedButton(
                onClick = { AppLog.i("Setup", "Smart extras: not now"); nav.navigate(connectionsRoute(kind, extras = false)) },
                modifier = Modifier.focusRing().fillMaxWidth().testTag("extrasNo"),
            ) { Text("Not now") }
        }
    }
}

/** While a user is being added: a way back to the [others], already set up. */
@Composable
private fun SwitchBackButtons(others: List<UserEntry>) {
    val context = LocalContext.current
    others.forEach { user ->
        TextButton(onClick = { Users.switchTo(context, user.id) }, modifier = Modifier.padding(horizontal = Space.Small).focusRing()) {
            Text("Switch back to ${user.label}")
        }
    }
}

/** The service the Smart extras step offers: Siansa Beats where this build has a page for it, else AudioMuse-AI. */
internal fun smartExtrasName(beats: Boolean): String = if (beats) "Siansa Beats" else "AudioMuse-AI"

/** What that service gives, and that Siansa works without it. */
internal fun smartExtrasWords(beats: Boolean, kind: SourceKind): String =
    if (beats) {
        "Listens to your music on your server, for mixes made for you, Vibes, Song path, searching by sound, even " +
            "loudness and DJ blends. Needs Siansa Beats running next to your music server; AudioMuse-AI can be " +
            "added too, or used in its place. Everything else in Siansa works without it, and you can add it later in Settings."
    } else {
        "Listens to your music on your server, for mixes made for you, Vibes, Song path and searching by " +
            "sound. Needs an AudioMuse-AI server. Everything else in Siansa works without it, and you can " +
            "add it later in Settings." +
            if (kind.embyLike) " With ${ServerWords.name(kind)}, all of these come from AudioMuse-AI: set it up to read your ${ServerWords.name(kind)} library." else ""
    }
