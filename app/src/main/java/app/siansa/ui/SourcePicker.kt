package app.siansa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.situation.SituationOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
import app.siansa.AppGraph
import app.siansa.data.AppSettings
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
            Modifier.padding(padding).fillMaxSize().pageScroll().padding(vertical = Space.Small),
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
        SetupWords("Welcome to Siansa! Pick where your music lives.")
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

/** What Siansa is set up as, picked on the setup's second page: what its next pages ask for. */
enum class SetupMixes(val arg: String) {
    /** A player: the music server alone, with the mixes that need nothing more (Today's mix, On repeat, the genre radios). */
    PLAYER("none"),
    /** With mixes by how the music sounds: the server, then Siansa Beats and what goes with it. */
    SMART("smart"),
    ;

    companion object {
        /**
         * From the connection page's address. Null for any other: every box on one page, as before the setup had pages
         * of its own for them (Settings with no server yet, and a build that offers no Siansa Beats).
         */
        fun parse(arg: String?): SetupMixes? = when (arg) {
            PLAYER.arg, "false" -> PLAYER
            SMART.arg -> SMART
            else -> null
        }
    }
}

internal fun mixesRoute(kind: SourceKind) = "welcome/mixes/${kind.name}"

/** Siansa Beats' page of the setup, the moment's after it, and crashes', the last of every setup: they open once the server is saved, over Home. */
internal const val SETUP_BEATS = "welcome/beats"
internal const val SETUP_MOMENT = "welcome/moment"
internal const val SETUP_CRASHES = "welcome/crashes"

/** Whether [route] is one of the setup's pages, which have no bar to leave them by. */
internal fun isSetupPage(route: String?): Boolean = route != null && (route == SETUP || route.startsWith("$SETUP/"))

/**
 * Where the connection details open after the setup's second page: for [kind], and what comes after them ([mixes];
 * null: every box on that one page).
 */
internal fun connectionsRoute(kind: SourceKind, mixes: SetupMixes?) = "settings/connections?source=${kind.name}&extras=${mixes?.arg ?: "true"}"

/** Smart mixes have pages of their own only where this build offers Siansa Beats; with AudioMuse-AI alone, its boxes are on the connection page. */
internal fun connectionsRouteFor(kind: SourceKind, mixes: SetupMixes, beats: Boolean = BEATS_OFFERED) =
    connectionsRoute(kind, mixes.takeIf { it == SetupMixes.PLAYER || beats })

/**
 * The second step of a new setup (issue #113): a player with what tags and plays can do, or smart, with mixes by how
 * the music sounds. Nothing is offered that the app can't do with what's picked.
 */
@Composable
fun SetupMixesScreen(nav: NavController, sourceName: String) {
    val kind = SourceKind.parse(sourceName)
    Screen(title = "Your mixes", nav = nav) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().pageScroll().padding(vertical = Space.Small),
        ) {
            SetupMixesRows(kind) { mixes ->
                AppLog.i("Setup", "Mixes picked: ${mixes.name}")
                nav.navigate(connectionsRouteFor(kind, mixes))
            }
        }
    }
}

/** What the second page says: a line of welcome, then the two ways to use Siansa. */
@Composable
internal fun SetupMixesRows(kind: SourceKind, beats: Boolean = BEATS_OFFERED, onPick: (SetupMixes) -> Unit) {
    Column {
        SetupWords("Pick how you want Siansa. You can change it later in Settings.")
        val plain = MaterialTheme.colorScheme.onSurface
        val accent = MaterialTheme.colorScheme.primary
        SetupMixes.entries.forEach { mixes ->
            val beatsRow = mixes == SetupMixes.SMART && beats
            SetupRow(
                "mixes-${mixes.name}", AnnotatedString(setupMixesName(mixes)), plain, if (beatsRow) beatsAmber() else accent,
                setupMixesInfo(mixes, beats, kind), { onPick(mixes) }, line = setupMixesLine(mixes, beats),
            ) {
                if (beatsRow) BeatsLogo(Modifier.fillMaxSize())
                else Icon(if (mixes == SetupMixes.SMART) Icons.Rounded.AutoAwesome else Icons.Rounded.MusicNote, null, Modifier.size(IconSize.Normal), tint = accent)
            }
        }
    }
}

internal fun setupMixesName(mixes: SetupMixes): String = when (mixes) {
    SetupMixes.PLAYER -> "Just my music"
    SetupMixes.SMART -> "Smart"
}

/** What picking [mixes] means, in a line under its name. */
internal fun setupMixesLine(mixes: SetupMixes, beats: Boolean): String = when (mixes) {
    SetupMixes.PLAYER -> "A player for your library. Nothing more to set up."
    SetupMixes.SMART ->
        (if (beats) "Mixes, DJ mixes, song radios and one play history for all your devices." else "Mixes by how your music sounds.") +
            " Needs ${smartExtrasName(beats)} on your server."
}

/** The rest about [mixes], behind its row's "i". */
internal fun setupMixesInfo(mixes: SetupMixes, beats: Boolean, kind: SourceKind): String = when (mixes) {
    SetupMixes.PLAYER ->
        "Your library, playlists, downloads and everything about playing. Today's mix, On repeat and the genre radios come from your " +
            "songs' tags and what you play. Mixes by sound, song radios and Wind down need ${smartExtrasName(beats)}: " +
            "add it any time in Settings › Services."
    SetupMixes.SMART -> smartExtrasWords(beats, kind)
}

/** After Siansa Beats' page of the setup: the moment's switches. */
internal fun NavController.setupMoment() = navigate(SETUP_MOMENT) { popUpTo("home") }

/** Whether the setup ends by asking about Send crashes: on a phone, while it's off. */
internal fun asksAboutCrashes(s: AppSettings, tv: Boolean = app.siansa.BuildConfig.TV_APP): Boolean = !tv && !s.sendCrashes

/** A smart setup's own pages are done: the question about crashes ([askCrashes]), or the library's first sync, with Home under it and none of them to go back to. */
internal fun NavController.setupDone(askCrashes: Boolean) = navigate(if (askCrashes) SETUP_CRASHES else "sync") { popUpTo("home") }

/**
 * Siansa Beats' page of a smart setup, once the server is saved: its address, and this phone added on its page or its
 * key typed. Continue asks Siansa Beats before it keeps them, so a wrong address isn't kept; Not now leaves it for
 * Settings. The library's first sync is already running behind it.
 */
@Composable
fun SetupBeatsScreen(nav: NavController) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf(graph.settings.current) }
    var asking by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    fun keep(typed: AppSettings) {
        if (asking) return
        asking = true
        problem = null
        scope.launch {
            val wrong = keepBeatsAtSetup(graph, typed)
            withContext(Dispatchers.Main) {
                asking = false
                problem = wrong
                if (wrong == null) nav.setupMoment()
            }
        }
    }

    // AudioMuse-AI in Siansa Beats' place is set up on its own page in Settings, over this one. Back here with it set
    // up, the setup goes on to the moment's page as it does after Siansa Beats; left unset, this page is here again.
    var toAudioMuse by rememberSaveable { mutableStateOf(false) }
    // Asked when this page is back in front, not as its button is tapped: set up before, its page would close at once.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (goesOnAfterAudioMuse(toAudioMuse, graph.settings.current.audioMuseReady)) {
            toAudioMuse = false
            AppLog.i("Setup", "AudioMuse-AI set up")
            nav.setupMoment()
        }
    }

    SetupStepPage("Siansa Beats", nav) {
        SetupBeatsParts(
            asking, problem, ready = draft.beatsUrl.isNotBlank(), onNext = { keep(draft) },
            onAudioMuse = { AppLog.i("Setup", "AudioMuse-AI in place of Siansa Beats"); toAudioMuse = true; nav.navigate("settings/connections/audiomuse") },
            onSkip = { AppLog.i("Setup", "Siansa Beats: not now"); nav.setupDone(asksAboutCrashes(graph.settings.current)) },
        ) {
            BeatsLogin(graph, draft, { draft = it; problem = null }, onAdded = ::keep)
        }
    }
}

/** Back on Siansa Beats' page from AudioMuse-AI's ([opened]) with it set up ([ready]): the setup goes on. */
internal fun goesOnAfterAudioMuse(opened: Boolean, ready: Boolean): Boolean = opened && ready

/** What [SetupBeatsScreen] says around Siansa Beats' [login]; Continue waits for an address ([ready]). */
@Composable
internal fun SetupBeatsParts(
    asking: Boolean, problem: String?, ready: Boolean, onNext: () -> Unit, onAudioMuse: () -> Unit, onSkip: () -> Unit, login: @Composable () -> Unit,
) {
    Text("Your music server is connected. Now Siansa Beats: enter its address, then add this phone on its page or type its key.", style = TextStyles.Detail)
    login()
    problem?.let { ErrorText(it, Modifier.testTag("setupBeatsProblem")) }
    Button(onClick = onNext, enabled = ready && !asking, modifier = Modifier.focusRing().fillMaxWidth().testTag("setupBeatsNext")) {
        Text(if (asking) "Asking Siansa Beats…" else "Continue")
    }
    OutlinedButton(onClick = onSkip, modifier = Modifier.focusRing().fillMaxWidth().testTag("setupBeatsSkip")) { Text("Not now") }
    TextButton(onClick = onAudioMuse, modifier = Modifier.focusRing().testTag("setupAudioMuse")) { Text("I use AudioMuse-AI") }
}

/**
 * Keeps the Siansa Beats [typed] once it answers ([testBeats]), so a wrong address or key leaves nothing behind.
 * What's wrong in words, or null.
 */
private suspend fun keepBeatsAtSetup(graph: AppGraph, typed: AppSettings): String? {
    return try {
        val clean = graph.settings.clean(typed)
        testBeats(graph, clean)
        graph.settings.save(graph.settings.current.copy(beatsUrl = clean.beatsUrl, beatsKey = clean.beatsKey))
        AppLog.i("Setup", "Siansa Beats set up: ${AppLog.redact(clean.beatsUrl)}")
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppLog.i("Setup", "Siansa Beats not kept: ${AppLog.redact(e.message.orEmpty())}")
        e.message ?: "Siansa Beats didn't answer"
    }
}

/**
 * A smart setup's page once Siansa Beats is connected: what of the moment the mixes may use, each on its
 * own, as in Settings ([SituationSwitches]), and a way to the phone's own AI where Siansa Beats names no mixes itself.
 */
@Composable
fun SetupMomentScreen(nav: NavController) {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val beatsNames by app.siansa.net.BeatsSound.plans.collectAsStateWithLifecycle()
    var note by remember { mutableStateOf<String?>(null) }
    val change = rememberSituationChange { note = it }
    SetupStepPage("Use the moment", nav) {
        SetupMomentParts(
            settings.situation, note, change,
            // Siansa Beats' own AI names the mixes where it has one: the phone's isn't used then.
            onAi = if (settings.beatsReady && beatsNames) null else { { nav.navigate("settings/connections/ai") } },
        ) {
            AppLog.i("Setup", "The moment: ${settings.situation}")
            nav.setupDone(asksAboutCrashes(graph.settings.current))
        }
    }
}

/** What [SetupMomentScreen] shows: what the moment changes, its switches, the AI for names ([onAi]; null: not offered), and the way on. */
@Composable
internal fun SetupMomentParts(options: SituationOptions, note: String?, onChange: (SituationOptions) -> Unit, onAi: (() -> Unit)?, onNext: () -> Unit) {
    Text(SETUP_MOMENT_WORDS, style = TextStyles.Detail)
    SituationSwitches(options, onChange = onChange)
    note?.let { ErrorText(it, Modifier.testTag("momentNote")) }
    if (onAi != null) PageLink("Names by AI", "Titles for your mixes from an AI service of your choice", "setupAi", onClick = onAi)
    Button(onClick = onNext, modifier = Modifier.focusRing().fillMaxWidth().testTag("momentNext")) { Text("Continue") }
}

/**
 * The last page of every setup: whether Siansa may tell its team when it breaks. Nothing is sent before a yes, and
 * leaving the page any other way is a no. The same setting as Send crashes in Settings › Help.
 */
@Composable
fun SetupCrashesScreen(nav: NavController) {
    val graph = LocalGraph.current
    SetupStepPage("Help fix problems", nav) {
        SetupCrashesParts { on ->
            if (on) {
                graph.settings.setSendCrashes(true)
                graph.crashes.setOn(true)
            }
            AppLog.i("Setup", "Send crashes ${if (on) "on" else "off"}")
            nav.setupDone(askCrashes = false)
        }
    }
}

/** What [SetupCrashesScreen] shows: what is sent and what never is, then yes and no, each as big as the other. */
@Composable
internal fun SetupCrashesParts(onAnswer: (Boolean) -> Unit) {
    Text("May Siansa tell its team when something breaks?", style = TextStyles.Body)
    Text(SEND_CRASHES_WORDS, style = TextStyles.Detail)
    Text("You can change this any time in Settings › Help.", style = TextStyles.Detail)
    Button(onClick = { onAnswer(true) }, modifier = Modifier.focusRing().fillMaxWidth().testTag("crashesYes")) { Text("Send crashes") }
    OutlinedButton(onClick = { onAnswer(false) }, modifier = Modifier.focusRing().fillMaxWidth().testTag("crashesNo")) { Text("Don't send") }
}

/** What the moment changes: the songs of the phone's mixes and, with Siansa Beats 1.7, of its mixes of now (issue #1982). */
internal const val SETUP_MOMENT_WORDS =
    "Your mixes can fit what's going on around you: brighter on a sunny morning, calmer in a dark room, livelier on " +
        "a run. Switch on what you like."

/** One of the setup's pages after the server is saved, framed as its others. */
@Composable
private fun SetupStepPage(title: String, nav: NavController, content: @Composable ColumnScope.() -> Unit) {
    Screen(title = title, nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().aboveKeyboard()
                .pageScroll().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(Space.Medium),
            content = content,
        )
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

/** The service the setup's smart mixes need: Siansa Beats where this build has a page for it, else AudioMuse-AI. */
internal fun smartExtrasName(beats: Boolean): String = if (beats) "Siansa Beats" else "AudioMuse-AI"

/** What that service gives, and that Siansa works without it. */
internal fun smartExtrasWords(beats: Boolean, kind: SourceKind): String =
    if (beats) {
        "Everything smart, in one package on your server: mixes made for you, DJ mixes, Vibes, song radios, searching by sound, genres, " +
            "even volume, new music to discover, and scrobbling with one play history for all your devices, once you turn on Scrobble to Siansa Beats " +
            "under Settings › Scrobbling & history. Needs Siansa Beats " +
            "running next to your music server; AudioMuse-AI can do some of it in its place. Everything else in Siansa works without it, and you can add it later in Settings."
    } else {
        "Listens to your music on your server, for mixes made for you, Vibes, Song path and searching by " +
            "sound. Needs an AudioMuse-AI server. Everything else in Siansa works without it, and you can " +
            "add it later in Settings." +
            if (kind.embyLike) " With ${ServerWords.name(kind)}, all of these come from AudioMuse-AI: set it up to read your ${ServerWords.name(kind)} library." else ""
    }
