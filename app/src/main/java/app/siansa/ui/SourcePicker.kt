package app.siansa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import app.siansa.data.Users
import app.siansa.log.AppLog
import app.siansa.net.SourceKind

/**
 * The first screen of a new setup (issue #113): where your music is. Only sources Siansa can already use can be
 * picked; the rest say "Coming soon". Next come the smart extras, then the connection details.
 */
@Composable
fun SourcePickerScreen(nav: NavController) {
    Screen(title = "Where's your music?", nav = null) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(vertical = Space.Small),
        ) {
            Text(
                "Welcome to Siansa! Pick where your music lives. You can add smart extras on the next step.",
                style = TextStyles.Detail,
                modifier = Modifier.padding(horizontal = Space.Page, vertical = Space.Small),
            )
            SourceKind.entries.forEach { kind ->
                SourceRow(kind) {
                    AppLog.i("Setup", "Source picked: ${kind.name}")
                    nav.navigate(extrasRoute(kind))
                }
            }
            SwitchBackButtons()
        }
    }
}

/** One source in the picker: its logo and name, what it covers behind an "i", dimmed and not tappable until it's ready. */
@Composable
internal fun SourceRow(kind: SourceKind, onPick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = kind.ready, onClick = onPick)
            .alpha(if (kind.ready) 1f else 0.45f)
            .padding(horizontal = Space.Page, vertical = Space.Medium)
            .testTag("source-${kind.name}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Each kind of server in its own colour (issue #1678): its name, and its icon on a soft circle of it.
        val colour = serverColour(kind, MaterialTheme.colorScheme.surface)
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(colour?.copy(alpha = 0.18f) ?: MaterialTheme.colorScheme.primaryContainer)
                .testTag("source-${kind.name}-icon"),
            contentAlignment = Alignment.Center,
        ) {
            // The server's own logo (ServerLogos.kt); files on this phone keep their plain icon.
            if (hasServerLogo(kind)) {
                ServerLogo(kind, Modifier.size(IconSize.Normal))
            } else {
                Icon(sourceIcon(kind), null, tint = colour ?: MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
        // Just the name beside the logo, centred on it; what the server covers is behind the "i" at the end.
        Text(
            kind.label, style = TextStyles.Heading, fontWeight = FontWeight.SemiBold,
            color = colour ?: androidx.compose.ui.graphics.Color.Unspecified,
            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = Space.Medium).testTag("source-${kind.name}-words"),
        )
        if (kind.ready) {
            InfoButton(kind.label, kind.detail, "source-${kind.name}-info")
        } else {
            // Nothing more to tell yet: its "Coming soon" stands where the "i" would, as tall as one.
            Box(Modifier.height(IconSize.TapArea).testTag("source-${kind.name}-info"), contentAlignment = Alignment.Center) {
                Text(kind.detail, style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** The plain icon for a source with no logo of its own (files on this phone); servers show their logos instead. */
internal fun sourceIcon(kind: SourceKind): ImageVector = when (kind) {
    SourceKind.LOCAL -> Icons.Rounded.PhoneAndroid
    else -> Icons.Rounded.Dns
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

/** While a user is being added: a way back to the users already set up. */
@Composable
private fun SwitchBackButtons() {
    val context = LocalContext.current
    val others = remember { Users.all(context).filter { it.id != Users.active && it.connected } }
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
