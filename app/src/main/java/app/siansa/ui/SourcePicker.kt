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
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.situation.SituationOptions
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
                    nav.navigate(mixesRoute(kind))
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
        SetupWords("Welcome to Siansa! Pick where your music lives. How your mixes are made comes next.")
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

/**
 * A row of the setup's pages: a [logo] in a soft circle of [circle] (or filling it), [name], and [about] it behind an
 * "i". [line]: what picking it means in a few words, under the name (the mixes' page); the first page has the name alone.
 */
@Composable
private fun SetupRow(
    tag: String, name: AnnotatedString, colour: Color, circle: Color, about: String, onPick: () -> Unit, line: String? = null,
    logo: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onPick).padding(horizontal = Space.Page, vertical = Space.Medium).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(circle.copy(alpha = 0.18f)).testTag("$tag-icon"), contentAlignment = Alignment.Center) {
            logo()
        }
        // The name beside the logo, centred on it, with its line under it where it has one.
        Column(Modifier.weight(1f).padding(start = Space.Medium).testTag("$tag-words")) {
            Text(name, style = TextStyles.Heading, fontWeight = FontWeight.SemiBold, color = colour, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (line != null) Text(line, style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        InfoButton(name.text, about, "$tag-info")
    }
}

/** How the mixes are made, as picked at setup: what the setup's next pages ask for. */
enum class SetupMixes(val arg: String) {
    /** By genre, on the phone: only the music server. */
    SIMPLE("none"),
    /** The phone's mixes with titles from an AI service: the server and the AI. */
    AI("ai"),
    /** By how the music sounds: the server, Siansa Beats and whatever else is smart. */
    SMART("smart"),
    ;

    /** Whether the moment can change anything: it reaches the AI's titles and the search by sound, nothing of a simple mix but its description. */
    val usesMoment: Boolean get() = this != SIMPLE

    companion object {
        /** From a page's address; "false" and "true" are the addresses from before the choice had three answers. */
        fun parse(arg: String?): SetupMixes = when (arg) {
            SIMPLE.arg, "false" -> SIMPLE
            AI.arg -> AI
            else -> SMART
        }
    }
}

internal fun mixesRoute(kind: SourceKind) = "welcome/mixes/${kind.name}"

internal fun momentRoute(kind: SourceKind, mixes: SetupMixes) = "welcome/moment/${kind.name}/${mixes.arg}"

/** Where the connection details open after the mixes are picked: for [kind], with the boxes [mixes] needs. */
internal fun connectionsRoute(kind: SourceKind, mixes: SetupMixes) = "settings/connections?source=${kind.name}&extras=${mixes.arg}"

/** The page after the mixes are picked: the moment's switches where they change anything, else the connection details. */
internal fun afterMixesRoute(kind: SourceKind, mixes: SetupMixes) = if (mixes.usesMoment) momentRoute(kind, mixes) else connectionsRoute(kind, mixes)

/**
 * The second step of a new setup (issue #113): how the mixes are made. The phone makes simple ones by itself, an AI
 * service can name them, and the smart ones need Siansa Beats (AudioMuse-AI where this build offers no Siansa Beats).
 */
@Composable
fun SetupMixesScreen(nav: NavController, sourceName: String) {
    val kind = SourceKind.parse(sourceName)
    Screen(title = "Your mixes", nav = nav) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(vertical = Space.Small),
        ) {
            SetupMixesRows(kind) { mixes ->
                AppLog.i("Setup", "Mixes picked: ${mixes.name}")
                nav.navigate(afterMixesRoute(kind, mixes))
            }
        }
    }
}

/** What the mixes' page says: a line of welcome, then a row for each way they can be made. */
@Composable
internal fun SetupMixesRows(kind: SourceKind, beats: Boolean = BEATS_OFFERED, onPick: (SetupMixes) -> Unit) {
    Column {
        SetupWords("Siansa makes mixes for you. Pick how. You can change it later in Settings.")
        val plain = MaterialTheme.colorScheme.onSurface
        val accent = MaterialTheme.colorScheme.primary
        SetupMixes.entries.forEach { mixes ->
            val smart = mixes == SetupMixes.SMART
            SetupRow(
                "mixes-${mixes.name}", AnnotatedString(setupMixesName(mixes)), plain, if (smart && beats) beatsAmber() else accent,
                setupMixesInfo(mixes, beats, kind), { onPick(mixes) }, line = setupMixesLine(mixes, beats),
            ) {
                when {
                    smart && beats -> BeatsLogo(Modifier.fillMaxSize())
                    else -> Icon(if (mixes == SetupMixes.AI) Icons.Rounded.AutoAwesome else Icons.Rounded.PhoneAndroid, null, Modifier.size(IconSize.Normal), tint = accent)
                }
            }
        }
    }
}

internal fun setupMixesName(mixes: SetupMixes): String = when (mixes) {
    SetupMixes.SIMPLE -> "Simple"
    SetupMixes.AI -> "Named by AI"
    SetupMixes.SMART -> "Smart"
}

/** What picking [mixes] means, in a line under its name. */
internal fun setupMixesLine(mixes: SetupMixes, beats: Boolean): String = when (mixes) {
    SetupMixes.SIMPLE -> "By genre, made on this phone. Nothing to set up."
    SetupMixes.AI -> "The same mixes, with titles that fit your day. Needs an AI key."
    SetupMixes.SMART -> "By how your music sounds. Needs ${smartExtrasName(beats)} on your server."
}

/** The rest about [mixes], behind its row's "i". */
internal fun setupMixesInfo(mixes: SetupMixes, beats: Boolean, kind: SourceKind): String = when (mixes) {
    SetupMixes.SIMPLE ->
        "Siansa picks songs by their genre tags and by what you play and skip. It can't tell how a song sounds, so a mix is " +
            "a good shuffle of the right genres. Everything else in Siansa works as it is."
    SetupMixes.AI ->
        "An AI service you choose (OpenRouter, OpenAI, Anthropic, Gemini, Ollama on your own network and others) writes each " +
            "mix's title and description. The songs are still picked by genre on this phone. Only the vibe's guidance, " +
            "the time and your last 20 plays are sent, never your library."
    SetupMixes.SMART -> smartExtrasWords(beats, kind)
}

/**
 * The step after the mixes are picked, where the moment can change them ([SetupMixes.usesMoment]): what of the moment
 * they may use, each on its own, as in Settings ([SituationPanel]). The connection details come next either way.
 */
@Composable
fun SetupMomentScreen(nav: NavController, sourceName: String, mixesArg: String?) {
    val graph = LocalGraph.current
    val kind = SourceKind.parse(sourceName)
    val mixes = SetupMixes.parse(mixesArg)
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    var note by remember { mutableStateOf<String?>(null) }
    val change = rememberSituationChange { note = it }
    Screen(title = "Use the moment", nav = nav) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(Space.Medium),
        ) {
            SetupMomentParts(mixes, settings.situation, note, change) {
                AppLog.i("Setup", "The moment: ${settings.situation}")
                nav.navigate(connectionsRoute(kind, mixes))
            }
        }
    }
}

/** What [SetupMomentScreen] shows: what the moment changes for [mixes], its switches, and the way on. */
@Composable
internal fun SetupMomentParts(mixes: SetupMixes, options: SituationOptions, note: String?, onChange: (SituationOptions) -> Unit, onNext: () -> Unit) {
    Text(setupMomentWords(mixes), style = TextStyles.Detail)
    SituationSwitches(options, onChange)
    note?.let { ErrorText(it, Modifier.testTag("momentNote")) }
    Button(onClick = onNext, modifier = Modifier.focusRing().fillMaxWidth().testTag("momentNext")) { Text("Continue") }
}

/** What the moment changes, which depends on who picks the songs. */
internal fun setupMomentWords(mixes: SetupMixes, beats: Boolean = BEATS_OFFERED): String =
    if (mixes == SetupMixes.SMART) {
        "Today's mix and your vibes can fit what's going on around you: calmer in the rain, livelier on a run. Switch on what you like." +
            if (beats) " Siansa Beats' own mixes use only the weather, for their names." else ""
    } else {
        "Your mixes' titles can fit what's going on around you. Switch on what you like. The AI never learns where you are."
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

/** The service the setup's smart mixes need: Siansa Beats where this build has a page for it, else AudioMuse-AI. */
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
