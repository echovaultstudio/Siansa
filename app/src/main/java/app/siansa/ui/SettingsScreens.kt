package app.siansa.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.data.AppSettings
import app.siansa.data.ReplayGainMode
import app.siansa.data.Users
import app.siansa.log.AppLog
import app.siansa.mix.audioMuseCheck
import app.siansa.net.ApiException
import app.siansa.net.AudioMuseApi
import app.siansa.net.AudiobookshelfApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt
import app.siansa.net.SourceKind

@Composable
fun ConnectionsScreen(nav: NavController, sourceName: String? = null, mixes: SetupMixes? = null) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val firstRun = !graph.settings.current.navidromeReady
    // Picked on the first-run picker (issue #113), else the one in use.
    val kind = sourceName?.let { SourceKind.parse(it) } ?: graph.settings.current.sourceKind
    // From the picker there's a way back to it; a plain first run (an older flow) has none.
    val fromPicker = sourceName != null
    var draft by remember { mutableStateOf(graph.settings.current) }
    var showProxy by remember { mutableStateOf(graph.settings.current.proxyUser.isNotBlank()) }
    var problem by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    // How often Save was tapped: what's wrong is scrolled to each time, as the tick at the top saves too.
    var saves by remember { mutableIntStateOf(0) }
    var navidromeTest by remember { mutableStateOf<String?>(null) }
    var audioMuseTest by remember { mutableStateOf<String?>(null) }

    // Tests use what's typed, before it's saved.
    fun runTest(set: (String) -> Unit, block: suspend (AppSettings) -> String) {
        set("Testing…")
        scope.launch {
            set(
                try {
                    "✓ " + block(graph.settings.clean(draft))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    "✗ " + (e.message ?: e.javaClass.simpleName)
                }
            )
        }
    }

    /** Saves [d], the login as it was checked: the boxes can be typed in while the server is asked. */
    fun saveNow(d: AppSettings) {
        try {
            // Only the connection fields come from this page; everything else keeps its current value.
            graph.settings.save(graph.settings.current.withConnectionsFrom(d, kind))
            if (d.booksReady) AppLog.i("Settings", "Audiobookshelf saved: ${AppLog.redact(d.audiobookshelfUrl)}")
        } catch (e: Exception) {
            problem = e.message
            return
        }
        problem = null
        val ready = graph.settings.current.navidromeReady
        when {
            firstRun && ready -> {
                // First setup: start the library sync, with Home underneath; a smart setup's own pages come before
                // the sync's, which runs on behind them.
                graph.sync.start()
                // A player alone starts with cards made from its tags and plays (issue #1981).
                if (mixes == SetupMixes.PLAYER && !app.siansa.BuildConfig.TV_APP) graph.scope.launch { runCatching { graph.cards.addStartersAfterSync() } }
                if (mixes == SetupMixes.SMART) nav.homeThenSetupBeats() else nav.homeAfterSetup(asksAboutCrashes(graph.settings.current))
            }
            !firstRun -> nav.back()
        }
    }

    fun save() {
        // An API key is checked with the server first (issue #493).
        if (saving) return
        saves++
        if (firstRun) draft.copy(sourceKind = kind).withPasswordAsTyped().loginMissing?.let { problem = it; return }
        saving = true
        scope.launch {
            val checked: AppSettings
            try {
                checked = keyChecked(graph, draft, kind, graph.settings.current.takeIf { !firstRun })
                // The first server is asked before it's kept: a mistyped address or password stays on this page with
                // the reason, and doesn't end the setup on a sync that can't work. (Without a password, it was just asked.)
                if (firstRun && !checked.navidromeNoPassword) firstLoginProblem(checked.copy(sourceKind = kind)) { testServer(graph, graph.settings.clean(it), kind) }?.let { throw ApiException(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { problem = e.message ?: "That address can't be used" }
                return@launch
            } finally {
                saving = false
            }
            // The server's answer can come back on another thread; the page changes on the main one.
            withContext(Dispatchers.Main) { saveNow(checked) }
        }
    }

    // No server set up yet and none picked: ask which kind to add first, rather than opening one kind's form as if it
    // were already chosen.
    if (firstRun && !fromPicker) {
        NoServerYetScreen(nav)
        return
    }

    Screen(
        title = if (firstRun) "Connect your servers" else "Connections",
        nav = if (firstRun && !fromPicker) null else nav,
        actions = { IconButton(onClick = { save() }) { Icon(Icons.Rounded.Check, "Save") } },
    ) { padding ->
        Column(
            Modifier
                .padding(top = padding.calculateTopPadding())
                .fillMaxSize()
                .aboveKeyboard()
                .verticalScroll(rememberScrollState()).endBehindBars()
                .padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(Space.Medium),
        ) {
            if (firstRun) {
                Text(
                    if (fromPicker) "Enter your server's address and login. Test checks them before you save."
                    else "Welcome! Connect your server to get started. ${smartExtrasName(BEATS_OFFERED)} and an AI service can be added now or later.",
                    style = TextStyles.Detail,
                )
                // A user being added: a way back to the users already set up.
                val context = LocalContext.current
                val others = remember { Users.all(context).filter { it.id != Users.active && it.connected } }
                others.forEach { user ->
                    TextButton(onClick = { Users.switchTo(context, user.id) }, modifier = Modifier.tvFocusGroup().focusRing()) { Text("Switch back to ${user.label}") }
                }
            }

            Heading("${kind.label} server")
            Hint(kind.detail)
            Field("Server address", draft.navidromeUrl, if (kind.embyLike) "192.168.1.10:8096" else "192.168.1.10:4533") { draft = draft.copy(navidromeUrl = it) }
            Field("Username", draft.navidromeUser, keyboard = KeyboardType.Text) { draft = draft.copy(navidromeUser = it) }
            SecretField("Password", draft.navidromePassword) { draft = draft.copy(navidromePassword = it) }
            if (!kind.embyLike) ApiKeyField(draft) { draft = it }
            if (kind == SourceKind.JELLYFIN) QuickConnectField(graph, draft) { draft = it }
            if (showProxy) {
                Hint("Only for a reverse proxy that asks for its own login before your server.")
                Field("Proxy username", draft.proxyUser, keyboard = KeyboardType.Text) { draft = draft.copy(proxyUser = it) }
                SecretField("Proxy password", draft.proxyPassword) { draft = draft.copy(proxyPassword = it) }
            } else {
                TextButton(onClick = { showProxy = true }, modifier = Modifier.tvFocusGroup().focusRing()) { Text("Server behind a login page? Add a proxy login") }
            }
            TestRow(navidromeTest) {
                runTest({ navidromeTest = it }) { s -> testServer(graph, s, kind) }
            }
            // From the setup (issue #113) only the server: a player needs no more, and a smart setup's Siansa Beats
            // has the page after this one. Every box otherwise.
            val everything = !firstRun || mixes == null
            if (everything) {
                if (BEATS_OFFERED) {
                    HorizontalDivider()
                    Heading("Siansa Beats")
                    BeatsFields(graph, draft) { draft = it }
                }
                HorizontalDivider()
                Heading(if (BEATS_OFFERED) "AudioMuse-AI (optional)" else "AudioMuse-AI")
                Field("Server address", draft.audioMuseUrl, "192.168.1.10:8000") { draft = draft.copy(audioMuseUrl = it) }
                Hint("Leave the address empty if this user has no AudioMuse-AI.")
                Hint("If AudioMuse-AI has a login, use either an API token or its username and password.")
                SecretField("API token", draft.audioMuseToken) { draft = draft.copy(audioMuseToken = it) }
                Field("Username", draft.audioMuseUser, keyboard = KeyboardType.Text) { draft = draft.copy(audioMuseUser = it) }
                SecretField("Password", draft.audioMusePassword) { draft = draft.copy(audioMusePassword = it) }
                Field("Server name in AudioMuse-AI", draft.audioMuseServer, keyboard = KeyboardType.Text) { draft = draft.copy(audioMuseServer = it) }
                Hint(
                    if (kind.embyLike) "AudioMuse-AI reads your ${ServerWords.name(kind)} library for everything smart. If AudioMuse-AI has more than one music server, enter this ${ServerWords.name(kind)} server's name as it is in AudioMuse-AI. Each user keeps their own."
                    else "Only if AudioMuse-AI has more than one music server: this server's name as it is in AudioMuse-AI. Leave empty for its main one. Each user keeps their own."
                )
                TestRow(audioMuseTest) { runTest({ audioMuseTest = it }) { s -> testAudioMuse(graph, s) } }

                HorizontalDivider()
                Heading("AI (optional)")
                AiFields(graph, draft) { draft = it }
            }

            problem?.let { SaveProblem(it, saves) }
            Button(onClick = { save() }, enabled = !saving, modifier = Modifier.focusRing().fillMaxWidth()) { Text(if (saving) "Checking…" else "Save") }
        }
    }
}

/**
 * Why the first server's login in [draft] can't be kept, in words, or null when [ask] (the page's Test) gets an answer
 * from it. A login with nothing to ask with yet isn't asked about: the form says what's missing before it comes here.
 */
internal suspend fun firstLoginProblem(draft: AppSettings, ask: suspend (AppSettings) -> String): String? {
    if (!draft.navidromeReady) return null
    return try {
        ask(draft)
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        "Siansa couldn't sign in: " + (e.message ?: e.javaClass.simpleName)
    }
}

@Composable
internal fun Heading(text: String) {
    // A heading inside a page of boxes to fill in: the accent colour, as a group's heading (SettingsGroup).
    HubGroupLabel(text)
}

@Composable
internal fun Field(
    label: String,
    value: String,
    placeholder: String? = null,
    keyboard: KeyboardType = KeyboardType.Uri,
    onChange: (String) -> Unit,
) {
    // On the TV, Android's own text box, which a phone's keyboard can type into (issue #860).
    if (app.siansa.BuildConfig.TV_APP) {
        TvTextBox(value, onChange, label, Modifier.fillMaxWidth(), placeholder = placeholder,
            kind = if (keyboard == KeyboardType.Uri) TvTextKind.ADDRESS else TvTextKind.TEXT)
        return
    }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = { if (placeholder != null) Text(placeholder) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth(),
        shape = FieldShape.Line,
    )
}

@Composable
internal fun SecretField(label: String, value: String, onChange: (String) -> Unit) {
    if (app.siansa.BuildConfig.TV_APP) {
        TvTextBox(value, onChange, label, Modifier.fillMaxWidth(), kind = TvTextKind.SECRET)
        return
    }
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "Show or hide")
            }
        },
        modifier = Modifier.fillMaxWidth(),
        shape = FieldShape.Line,
    )
}

@Composable
internal fun TestRow(result: String?, onTest: () -> Unit) {
    // On the TV the whole row is what the remote stops on, so it isn't skipped (issue #978).
    TvActionRow(onClick = onTest) { button ->
        OutlinedButton(onClick = onTest, modifier = button) { Text("Test") }
        if (result != null) {
            Text(
                result,
                modifier = Modifier.weight(1f),
                style = TextStyles.Small,
                color = if (result.startsWith("✗")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Settings › Your server before any server is set up: the kinds of server to add, as at the start of setup. */
@Composable
internal fun NoServerYetScreen(nav: NavController) {
    Screen(title = "Connect your servers", nav = nav) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(vertical = Space.Small)
                .testTag("noServerYet"),
        ) {
            NoServerYetRows { kind ->
                AppLog.i("Settings", "Server to add picked: ${kind.name}")
                nav.navigate(connectionsRoute(kind, null))
            }
        }
    }
}

/** The words and server rows of [NoServerYetScreen], apart for the screenshot test. */
@Composable
internal fun NoServerYetRows(onPick: (SourceKind) -> Unit) {
    Column {
        Text(
            "No music server yet. Pick yours to add it.",
            style = TextStyles.Detail,
            modifier = Modifier.padding(horizontal = Space.Page, vertical = Space.Small),
        )
        SourceKind.entries.forEach { kind -> SourceRow(kind) { onPick(kind) } }
    }
}
