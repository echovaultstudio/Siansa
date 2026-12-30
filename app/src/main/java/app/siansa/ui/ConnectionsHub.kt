package app.siansa.ui

import app.siansa.net.soundSetUp
import app.siansa.net.beatsPlansReady
import androidx.compose.material3.HorizontalDivider
import app.siansa.data.Service
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.AppGraph
import app.siansa.BuildConfig
import app.siansa.data.AiProvider
import app.siansa.data.AppSettings
import app.siansa.data.BeatsUse
import app.siansa.data.SettingsRepository
import app.siansa.data.UserEntry
import app.siansa.data.UserFiles
import app.siansa.data.Users
import app.siansa.log.AppLog
import app.siansa.mix.audioMuseCheck
import app.siansa.net.ApiException
import app.siansa.net.AudioMuseApi
import app.siansa.net.AudiobookshelfApi
import app.siansa.net.BeatsApi
import app.siansa.net.BeatsSound
import app.siansa.net.ChatApi
import app.siansa.net.EmbyApi
import app.siansa.net.SourceKind
import app.siansa.net.SubsonicApi
import app.siansa.net.beatsTakesListens
import app.siansa.playback.LoudnessSource
import app.siansa.playback.ProfileStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Settings › Your server (issue #665, Connections before): everything Siansa connects to, on one page, where Users and Connections were
 * two. **Servers**: each music server login (a "user": its own library, history and settings), with its address,
 * login, its name in AudioMuse-AI and its library sync, then Audiobookshelf. **Services**: AudioMuse-AI and the AI
 * service that writes mix titles and sound searches. Each folds open with its arrow, folded to start with; [open]
 * ("server", "books", "audiomuse", "ai") opens one. One Save keeps every change on the page.
 */
@Composable
fun ConnectionsHub(nav: NavController, open: String? = null, only: String? = null) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf(graph.settings.current) }
    var problem by remember { mutableStateOf<String?>(null) }
    // Where Save was last tapped (a card's key, or the top of the page) and how often: what's wrong is said there.
    var savedFrom by remember { mutableStateOf(SAVE_TOP) }
    var saves by remember { mutableIntStateOf(0) }
    var opened by rememberSaveable { mutableStateOf(setOfNotNull(open)) }
    val scroll = rememberScrollState()
    var changes by remember { mutableIntStateOf(0) }
    val users = remember(changes) { Users.all(context) }
    val inUse = users.firstOrNull { it.id == Users.active }
    var serverName by remember(changes) { mutableStateOf(inUse?.serverName.orEmpty()) }
    var removing by remember { mutableStateOf<UserEntry?>(null) }
    // The other logins' server settings, to change without switching to them first (issue #687).
    val othersSaved = remember(changes) { users.filter { it.id != Users.active }.associate { it.id to SettingsRepository(context, it.id).current } }
    var others by remember(changes) { mutableStateOf(othersSaved) }
    var otherNames by remember(changes) { mutableStateOf(users.filter { it.id != Users.active }.associate { it.id to it.serverName.orEmpty() }) }
    // A server being added (issue #828): only on this page until it's saved, so nothing is added, switched to or
    // restarted before then, and the music plays on.
    var adding by rememberSaveable { mutableStateOf(false) }
    var newServer by remember { mutableStateOf(AppSettings()) }
    var newName by remember { mutableStateOf("") }
    fun toggle(key: String) { opened = if (key in opened) opened - key else opened + key }

    /** Keeps the server being added as another login; false (with [problem] set) when it can't be. */
    fun saveNew(): Boolean {
        newServer.loginMissing?.let {
            problem = "New server: $it"
            return false
        }
        val id = try {
            Users.add(context) { id ->
                val store = SettingsRepository(context, id)
                store.save(store.current.withServerFrom(newServer).copy(sourceKind = newServer.sourceKind))
            }
        } catch (e: Exception) {
            problem = "New server: ${e.message}"
            return false
        }
        if (newName.isNotBlank()) Users.setServerName(context, id, newName)
        AppLog.i("Settings", "Server added as another login: ${newServer.sourceKind.label} ${AppLog.redact(newServer.navidromeUrl)} as ${newServer.navidromeUser}")
        adding = false
        newServer = AppSettings()
        newName = ""
        problem = null
        opened = opened + "user-$id"
        changes++
        return true
    }

    /** Keeps another login's changed server settings and name; false (with [problem] set) when they can't be. */
    fun saveOther(user: UserEntry): Boolean {
        val edited = others[user.id] ?: return true
        val saved = othersSaved[user.id] ?: return true
        if (saved.serverDiffers(edited)) {
            try {
                val store = SettingsRepository(context, user.id)
                store.save(store.current.withServerFrom(edited))
            } catch (e: Exception) {
                problem = "${user.label}: ${e.message}"
                return false
            }
            graph.guests.reloadSettings(user.id)
            AppLog.i("Settings", "Server login changed for another user: ${AppLog.redact(edited.navidromeUrl)} as ${edited.navidromeUser}")
        }
        val name = otherNames[user.id] ?: return true
        if (UserFiles.cleanServerName(name) != user.serverName.orEmpty()) Users.setServerName(context, user.id, name)
        return true
    }

    /**
     * API keys checked with their servers before anything is kept (issue #493): false (with [problem] set) when a
     * server doesn't take keys or doesn't know the key, or when a box holds an address that can't be used. A key's
     * user fills an empty username.
     */
    suspend fun keysChecked(): Boolean {
        val label = users.associate { it.id to it.label }
        var step = "New server"
        return try {
            if (adding) newServer = keyChecked(graph, newServer, newServer.sourceKind, null)
            for ((id, other) in others) {
                step = label[id].orEmpty()
                others = others + (id to keyChecked(graph, other, other.sourceKind, othersSaved[id]))
            }
            step = ""
            draft = keyChecked(graph, draft, graph.settings.current.sourceKind, graph.settings.current)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Whatever it is, it's said on the page: nothing catches it after this, and it would close Siansa.
            val reason = e.message ?: "That address can't be used"
            problem = if (step.isEmpty()) reason else "$step: $reason"
            false
        }
    }

    fun saveNow() {
        // A server being added, then the other logins: each save writes the shared AudioMuse and AI settings too, and
        // the page's own come last.
        if (adding && !saveNew()) return
        for (user in users) if (user.id != Users.active && !saveOther(user)) return
        val before = graph.settings.current
        try {
            graph.settings.save(before.withConnectionsFrom(draft))
        } catch (e: Exception) {
            problem = e.message
            return
        }
        problem = null
        val now = graph.settings.current
        if (inUse != null && UserFiles.cleanServerName(serverName) != inUse.serverName.orEmpty()) {
            Users.setServerName(context, inUse.id, serverName)
            changes++
        }
        if (now.audiobookshelfUrl != before.audiobookshelfUrl || now.audiobookshelfUser != before.audiobookshelfUser ||
            now.audiobookshelfToken != before.audiobookshelfToken
        ) {
            AppLog.i("Settings", "Audiobookshelf ${if (now.booksReady) "saved: " + AppLog.redact(now.audiobookshelfUrl) else "cleared"}")
            scope.launch { graph.books.forget() }
        }
        AppLog.i("Settings", "Connections saved · AI: ${if (now.aiReady) "${now.aiProvider.label} ${now.aiModel}" else "off"}")
        nav.back()
    }

    fun save(from: String = SAVE_TOP, then: () -> Unit = ::saveNow) {
        savedFrom = from
        saves++
        scope.launch { if (keysChecked()) then() }
    }

    @Composable
    fun ProblemAt(place: String) {
        if (savedFrom == place) problem?.let { SaveProblem(it, saves) }
    }

    Screen(
        title = only?.let { serviceOf(it)?.label } ?: "Your server",
        nav = nav,
        actions = { IconButton(onClick = { save() }, modifier = Modifier.testTag("connectionsSave")) { Icon(Icons.Rounded.Check, "Save") } },
    ) { padding ->
        Column(
            Modifier
                .padding(top = padding.calculateTopPadding())
                .fillMaxSize()
                .aboveKeyboard()
                .verticalScroll(scroll).endBehindBars()
                .padding(Space.Page)
                .testTag("connections"),
            verticalArrangement = Arrangement.spacedBy(Space.Small),
        ) {
            ProblemAt(SAVE_TOP)
            // One page per service: opened from Settings › Services, its settings alone.
            val service = only?.let(::serviceOf)
            if (service != null) {
                ServicePage(graph, service, draft, { draft = it; problem = null }, { save("service") }, nav) { ProblemAt("service") }
                return@Column
            }
            Hint("Your music servers and logins. Services (Siansa Beats, Audiobookshelf and the rest) are under Settings › Services.")

            SectionHeading("Servers")
            users.forEach { user ->
                val key = if (user.id == Users.active) "server" else "user-${user.id}"
                FoldCard(
                    icon = if (user.id == Users.active) Icons.Rounded.CheckCircle else Icons.Rounded.Dns,
                    title = user.title,
                    subtitle = user.serverLine + if (user.id == Users.active) " · In use" else "",
                    accent = user.id == Users.active,
                    // The kind of server in its own colour (issue #1678), once it's set up.
                    subtitleColour = if (user.connected) serverColour(user.kind) else null,
                    logo = if (user.connected) user.kind else null,
                    expanded = key in opened,
                    onToggle = { toggle(key) },
                    tag = "fold-$key",
                    menu = {
                        ServerMenu(
                            title = user.title,
                            inUse = user.id == Users.active,
                            onSwitch = { save { if (saveOther(user)) Users.switchTo(context, user.id) } },
                            onRemove = { removing = user },
                            tag = "serverMenu-${user.id}",
                        )
                    },
                ) {
                    if (user.id == Users.active) {
                        ServerFields(graph, draft, { draft = it; problem = null }, serverName, { serverName = it }, nav)
                        ProblemAt(key)
                        Button(onClick = { save(key) }, modifier = Modifier.focusRing().fillMaxWidth()) { Text("Save") }
                    } else {
                        Hint("Another login, with its own library, history and settings. Change it here; switch to it to use it (Siansa restarts).")
                        others[user.id]?.let { other ->
                            ServerFields(
                                graph, other, { others = others + (user.id to it); problem = null },
                                otherNames[user.id].orEmpty(), { otherNames = otherNames + (user.id to it) }, nav, inUse = false,
                            )
                        }
                        ProblemAt(key)
                        Button(onClick = { save(key) }, modifier = Modifier.focusRing().fillMaxWidth().testTag("saveUser-${user.id}")) { Text("Save") }
                        Button(onClick = { save(key) { if (saveOther(user)) Users.switchTo(context, user.id) } }, modifier = Modifier.focusRing()) { Text("Switch to it") }
                    }
                }
            }
            if (adding) {
                FoldCard(
                    icon = Icons.Rounded.Add,
                    title = "New server",
                    subtitle = "Not saved yet",
                    accent = false,
                    expanded = true,
                    onToggle = {},
                    tag = "fold-newServer",
                ) {
                    ServerKindChips(newServer.sourceKind) { newServer = newServer.copy(sourceKind = it); problem = null }
                    ServerFields(graph, newServer, { newServer = it; problem = null }, newName, { newName = it }, nav, inUse = false, kindHint = false)
                    NewServerButtons(onSave = { save("new") { saveNew() } }, onCancel = { adding = false; newServer = AppSettings(); newName = ""; problem = null }) { ProblemAt("new") }
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().clickable { adding = true }.padding(vertical = Space.Medium).testTag("addServer"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f).padding(start = Space.Page)) {
                        Text("Add a music server", style = TextStyles.Body)
                        Hint("Another login on a server, or another server, with its own library. Nothing is added until you save it, and the music keeps playing. To show several together, use the filter button on Home.")
                    }
                }
            }
        }
    }

    removing?.let { user ->
        val inUse = user.id == Users.active
        val next = users.firstOrNull { it.id != user.id }
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove ${user.label}?") },
            text = { Text(removeWords(inUse, next?.label)) },
            confirmButton = {
                TextButton(modifier = Modifier.focusRing().testTag("removeServerConfirm"), onClick = {
                    removing = null
                    if (inUse) {
                        Users.removeInUse(context)  // Siansa restarts as the next one
                    } else {
                        graph.guests.remove(user.id)
                        changes++
                    }
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { removing = null }, modifier = Modifier.focusRing()) { Text("Cancel") } },
        )
    }
}

private const val SAVE_TOP = "top"

/** Room for the Save button under the message, so both are seen. */
private val SAVE_UNDER = 72.dp

/**
 * Why Save kept nothing, beside the Save that was tapped ([tap] counts the taps): scrolled to where it's seen with
 * the button under it, clear of the mini player and the tabs, which are drawn over the page's end ([endBehindBars]).
 */
@Composable
internal fun SaveProblem(reason: String, tap: Int = 0) {
    val place = remember { BringIntoViewRequester() }
    val under = with(LocalDensity.current) { (LocalBottomBarPadding.current + SAVE_UNDER).toPx() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(reason, tap, size) {
        if (size != IntSize.Zero) place.bringIntoView(Rect(0f, 0f, size.width.toFloat(), size.height + under))
    }
    LaunchedEffect(reason, tap) { AppLog.i("Settings", "Not saved, and said so on the page: ${AppLog.redact(reason)}") }
    ErrorText(reason, Modifier.bringIntoViewRequester(place).onSizeChanged { size = it }.testTag("saveProblem"))
}

@Composable
private fun SectionHeading(text: String) {
    Text(text, style = TextStyles.Heading, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = Space.Medium).testTag("section-$text"))
}

/**
 * A server or service as a card that folds (issue #665): its icon, name and one line about it, with an arrow that
 * turns as it opens. Folded, only the header shows.
 */
@Composable
internal fun FoldCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    tag: String,
    accent: Boolean = false,
    jumpTo: ScrollState? = null,
    // The second line's colour, when it has one of its own (a server's kind, issue #1678).
    subtitleColour: androidx.compose.ui.graphics.Color? = null,
    // A ⋮ button with the card's own actions, beside its arrow (a server's Remove).
    menu: (@Composable () -> Unit)? = null,
    // A server's kind, to show its logo (ServerLogos.kt) in place of the icon.
    logo: SourceKind? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val turn by animateFloatAsState(if (expanded) 180f else 0f, Motion.medium(), label = "fold")
    // The card a service's tile asked for: the page
    // opens with this card at its top, at once and only once, so coming back or turning the phone leaves the page
    // where it was. [jumpTo] is the scroll of the column this card sits in.
    var jumped by rememberSaveable { mutableStateOf(false) }
    var top by remember { mutableIntStateOf(-1) }
    if (jumpTo != null) LaunchedEffect(top) {
        if (!jumped && top >= 0) { jumpTo.scrollTo(top); jumped = true }
    }
    val place = if (jumpTo != null && !jumped) Modifier.onGloballyPositioned { top = it.positionInParent().y.toInt() } else Modifier
    Surface(color = glassBoxFill, shape = glassCardShape, modifier = Modifier.fillMaxWidth().glassBoxEdge(glassCardShape).testTag(tag).then(place)) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = if (expanded) "Fold" else "Open", onClick = onToggle)
                    .padding(start = Space.Page, end = Space.Small, top = Space.Medium, bottom = Space.Medium)
                    .testTag("$tag-header"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (logo != null) {
                    ServerLogo(logo, Modifier.size(IconSize.Normal).testTag("$tag-logo"))
                } else {
                    Icon(icon, null, tint = if (accent) Accent else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(Modifier.weight(1f).padding(start = Space.Page)) {
                    Text(title, style = TextStyles.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(subtitle, style = TextStyles.Small, color = subtitleColour ?: if (accent) Accent else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                menu?.invoke()
                Icon(Icons.Rounded.ExpandMore, if (expanded) "Fold $title" else "Open $title", Modifier.rotate(turn), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            AnimatedVisibility(expanded, enter = Motion.expandIn(), exit = Motion.expandOut()) {
                Column(
                    Modifier.fillMaxWidth().padding(start = Space.Page, end = Space.Page, bottom = Space.Page).testTag("$tag-body"),
                    verticalArrangement = Arrangement.spacedBy(Space.Medium),
                    content = content,
                )
            }
        }
    }
}

/**
 * Runs a Test with what's typed, before it's saved, and shows "✓ …" or "✗ …". Each Test and its result is logged
 * (which card, not what's typed), so a report shows which one didn't work and why (the TV app, 0.52.0-dev).
 */
private fun test(graph: AppGraph, draft: AppSettings, scope: kotlinx.coroutines.CoroutineScope, set: (String) -> Unit, what: String = "connection", block: suspend (AppSettings) -> String) {
    set("Testing…")
    AppLog.i("Settings", "Testing $what")
    scope.launch {
        val result = try {
            "✓ " + block(graph.settings.clean(draft))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "✗ " + (e.message ?: e.javaClass.simpleName)
        }
        AppLog.i("Settings", "Test of $what: ${AppLog.redact(result)}")
        set(result)
    }
}

/**
 * The music server in use: its address and login, a proxy login when it's behind one, its name in Siansa and in
 * AudioMuse-AI, and its library sync.
 */
@Composable
private fun ServerFields(
    graph: AppGraph,
    draft: AppSettings,
    onChange: (AppSettings) -> Unit,
    serverName: String,
    onServerName: (String) -> Unit,
    nav: NavController,
    // Another login's server (issue #687): no Library sync row, which is for the login in use.
    inUse: Boolean = true,
    // What the kind of server covers: not for a new server, whose type rows say it (issue #1678).
    kindHint: Boolean = true,
) {
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<String?>(null) }
    var showProxy by remember { mutableStateOf(draft.proxyUser.isNotBlank()) }
    val kind = draft.sourceKind
    if (kindHint) Hint(kind.detail)
    Field("Server address", draft.navidromeUrl, if (kind.embyLike) "192.168.1.10:8096" else "192.168.1.10:4533") { onChange(draft.copy(navidromeUrl = it)) }
    Field("Username", draft.navidromeUser, keyboard = KeyboardType.Text) { onChange(draft.copy(navidromeUser = it)) }
    SecretField("Password", draft.navidromePassword) { onChange(draft.copy(navidromePassword = it)) }
    if (!kind.embyLike) ApiKeyField(draft, onChange)
    if (kind == SourceKind.JELLYFIN) QuickConnectField(graph, draft, onChange)
    if (showProxy) {
        Hint("Only for a reverse proxy that asks for its own login before your server.")
        Field("Proxy username", draft.proxyUser, keyboard = KeyboardType.Text) { onChange(draft.copy(proxyUser = it)) }
        SecretField("Proxy password", draft.proxyPassword) { onChange(draft.copy(proxyPassword = it)) }
    } else {
        Box(Modifier.tvFocusGroup()) { TextButton(onClick = { showProxy = true }, modifier = Modifier.focusRing()) { Text("Server behind a login page? Add a proxy login") } }
    }
    TestRow(result) {
        test(graph, draft, scope, { result = it }, "the music server") { s -> testServer(graph, s, kind) }
    }
    Field("Name shown in Siansa", serverName, "Like Home or Kids", keyboard = KeyboardType.Text) { onServerName(it.replace("\n", " ").take(UserFiles.SERVER_NAME_MAX)) }
    Hint("Shown instead of the address, so two logins can be told apart. Leave empty to show the address.")
    Field("Server name in AudioMuse-AI", draft.audioMuseServer, keyboard = KeyboardType.Text) { onChange(draft.copy(audioMuseServer = it)) }
    Hint(
        if (kind.embyLike) "AudioMuse-AI reads your ${ServerWords.name(kind)} library for everything smart. If AudioMuse-AI has more than one music server, enter this ${ServerWords.name(kind)} server's name as it is in AudioMuse-AI."
        else "Only if AudioMuse-AI has more than one music server: this server's name as it is in AudioMuse-AI. Leave empty for its main one.",
    )
    if (!inUse) return
    val progress by graph.sync.progress.collectAsStateWithLifecycle()
    val library by graph.library.status.collectAsStateWithLifecycle()
    Row(
        Modifier.fillMaxWidth().clickable { nav.navigate("sync") }.padding(vertical = Space.Small).testTag("librarySync"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Sync, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(start = Space.Page)) {
            Text("Library sync", style = TextStyles.Body)
            Text(syncSummary(progress, library), style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The OpenSubsonic API key (issue #493), with what it's for. */
@Composable
internal fun ApiKeyField(draft: AppSettings, onChange: (AppSettings) -> Unit) {
    Hint("API key, if your server gives you one, instead of a username and password.")
    Box(Modifier.testTag("apiKey")) { SecretField("API key", draft.navidromeApiKey) { onChange(draft.copy(navidromeApiKey = it)) } }
}

/**
 * The music server's Test with what's typed: whether it answers, and with an API key (issue #493) whether the server
 * takes keys and whose this one is.
 */
internal suspend fun testServer(graph: AppGraph, s: AppSettings, kind: SourceKind): String {
    if (kind.embyLike) return "Connected to " + EmbyApi(graph.http, { s }, jellyfin = kind == SourceKind.JELLYFIN).ping()
    val login = s.copy(sourceKind = kind)
    val api = SubsonicApi(graph.http) { login }
    val connected = "Connected to " + api.ping()
    if (!login.hasApiKey) return connected
    // With a password too, the ping logged in with it: say plainly that the key isn't used.
    if (!api.takesApiKey()) throw ApiException(SubsonicApi.NO_API_KEYS, 42)
    val who = try {
        api.keyUser()
    } catch (e: ApiException) {
        null
    }
    AppLog.i("Settings", "Server test: the API key works" + (who?.let { " (user $it)" } ?: ""))
    return "$connected with the API key" + (who?.let { " as $it" } ?: "")
}

/**
 * A server login checked before it's saved (issue #493). With an API key that's new or changed since [saved]:
 * refused with a plain message when the server doesn't take keys (42) or doesn't know this one (44), and an empty
 * username gets the key's user. Unchanged without a key, or when the server can't be reached or answers otherwise
 * (saving doesn't need the server).
 *
 * An Emby or Jellyfin login with its password left empty is asked for too, as the account may have none: kept as one
 * without a password ([AppSettings.navidromeNoPassword]) only when the server signs it in, else refused with the reason
 * (unless [saved] had no password either).
 */
internal suspend fun keyChecked(graph: AppGraph, s: AppSettings, kind: SourceKind, saved: AppSettings?): AppSettings {
    val login = graph.settings.clean(s).copy(sourceKind = kind)
    if (kind.embyLike) {
        if (saved != null && !saved.serverDiffers(s)) return s
        val typed = s.copy(sourceKind = kind).withPasswordAsTyped()
        val sameAccount = saved != null && saved.navidromeUrl == login.navidromeUrl && saved.navidromeUser == login.navidromeUser
        // Already known to have none: like any saved login, its other settings are kept without asking the server.
        if (typed.navidromeNoPassword && !(sameAccount && saved?.navidromeNoPassword == true)) {
            val refused = firstLoginProblem(typed) { testServer(graph, login, kind) }
            // Its password was missing before (lost with a restored backup, or a Quick Connect sign-out): it stays so,
            // and doesn't keep the page's other changes from being saved.
            if (refused != null && sameAccount && saved?.navidromePassword.isNullOrBlank()) return s.copy(navidromeNoPassword = false)
            if (refused != null) throw ApiException(refused)
            AppLog.i("Settings", "${kind.label} signed in without a password")
        }
        return s.copy(navidromeNoPassword = typed.navidromeNoPassword)
    }
    if (!login.hasApiKey) return s
    val same = saved != null && saved.navidromeApiKey == login.navidromeApiKey && saved.navidromeUrl == login.navidromeUrl
    if (same && login.navidromeUser.isNotBlank()) return s
    val api = SubsonicApi(graph.http) { login }
    try {
        api.ping()
        if (!api.takesApiKey()) throw ApiException(SubsonicApi.NO_API_KEYS, 42)
    } catch (e: ApiException) {
        if (e.code == 42 || e.code == 44) throw e
        AppLog.w("Settings", "API key not checked: ${e.message}")
        return s
    } catch (e: java.io.IOException) {
        AppLog.w("Settings", "API key not checked, the server can't be reached: ${e.message}")
        return s
    }
    if (login.navidromeUser.isNotBlank()) return s
    val who = try {
        api.keyUser()
    } catch (e: ApiException) {
        null
    } catch (e: java.io.IOException) {
        null
    }
    AppLog.i("Settings", "API key checked" + (who?.let { "; its user is $it" } ?: ""))
    return if (who != null) s.copy(navidromeUser = who) else s
}

/** Audiobookshelf: its address and login, Test, and with an admin login a scan for new books. */
@Composable
private fun AudiobookshelfFields(graph: AppGraph, draft: AppSettings, onChange: (AppSettings) -> Unit) {
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<String?>(null) }
    var scan by remember { mutableStateOf<String?>(null) }
    var scanning by remember { mutableStateOf(false) }
    val saved by graph.settings.state.collectAsStateWithLifecycle()
    Hint("Audiobooks and podcasts from your Audiobookshelf server, next to your music. One login for the whole app; leave the address empty for no books.")
    Field("Server address", draft.audiobookshelfUrl, "192.168.1.10:13378") { onChange(draft.copy(audiobookshelfUrl = it)) }
    Hint("Use either an API token (Audiobookshelf › your user › API token) or the username and password.")
    SecretField("API token", draft.audiobookshelfToken) { onChange(draft.copy(audiobookshelfToken = it)) }
    Field("Username", draft.audiobookshelfUser, keyboard = KeyboardType.Text) { onChange(draft.copy(audiobookshelfUser = it)) }
    SecretField("Password", draft.audiobookshelfPassword) { onChange(draft.copy(audiobookshelfPassword = it)) }
    TestRow(result) {
        test(graph, draft, scope, { result = it }, "Audiobookshelf") { s ->
            if (!s.booksReady) throw ApiException("Enter the server address and a token, or a username and password")
            val api = AudiobookshelfApi(graph.http) { s }
            val who = api.ping()
            val libraries = api.libraries()
            val books = libraries.count { !it.podcasts }
            val podcasts = libraries.size - books
            "Connected to $who · " + listOfNotNull(
                "$books book ${if (books == 1) "library" else "libraries"}".takeIf { books > 0 },
                "$podcasts podcast ${if (podcasts == 1) "library" else "libraries"}".takeIf { podcasts > 0 },
            ).joinToString(", ").ifEmpty { "no libraries this user can see" }
        }
    }
    // A scan with the login that's saved, as it's the server's own job.
    if (saved.booksReady) {
        Row(
            Modifier.fillMaxWidth().clickable(enabled = !scanning) {
                scanning = true
                scan = "Asking Audiobookshelf to scan…"
                scope.launch {
                    scan = try {
                        if (!graph.audiobookshelf.isAdmin()) {
                            "Only an admin login can ask for a scan. Scan from Audiobookshelf's own page, or log Siansa in as an admin."
                        } else {
                            val n = graph.audiobookshelf.scanLibraries()
                            graph.books.forget()
                            graph.books.refreshShelves(podcasts = false, force = true)
                            graph.books.refreshShelves(podcasts = true, force = true)
                            AppLog.i("Books", "Scan asked for $n libraries; books read again")
                            "Scanning $n ${if (n == 1) "library" else "libraries"} on the server. New books show once it's done."
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        AppLog.w("Books", "Scan not asked: ${e.message}")
                        "Couldn't ask for a scan: ${e.message}"
                    }
                    scanning = false
                }
            }.padding(vertical = Space.Small).testTag("absScan"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Sync, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f).padding(start = Space.Page)) {
                Text("Scan for new books", style = TextStyles.Body)
                Text(scan ?: "Asks Audiobookshelf to look for new and changed books (an admin login only).", style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** AudioMuse-AI: its address and login, and Test, which also checks AudioMuse knows this server's songs. */
@Composable
internal fun AudioMuseFields(graph: AppGraph, draft: AppSettings, onChange: (AppSettings) -> Unit) {
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<String?>(null) }
    Hint("The sound analysis behind mixes, radios, similar music and sound search. One for every server; leave the address empty for none.")
    Field("Server address", draft.audioMuseUrl, "192.168.1.10:8000") { onChange(draft.copy(audioMuseUrl = it)) }
    Hint("If AudioMuse-AI has a login, use either an API token or its username and password.")
    SecretField("API token", draft.audioMuseToken) { onChange(draft.copy(audioMuseToken = it)) }
    Field("Username", draft.audioMuseUser, keyboard = KeyboardType.Text) { onChange(draft.copy(audioMuseUser = it)) }
    SecretField("Password", draft.audioMusePassword) { onChange(draft.copy(audioMusePassword = it)) }
    Hint("With several music servers in AudioMuse-AI, each server's own name there is under Servers.")
    TestRow(result) { test(graph, draft, scope, { result = it }, "AudioMuse-AI") { s -> testAudioMuse(graph, s) } }
}

/** Whether Siansa Beats' card shows: in every build now ([app.siansa.data.Offered]). */
internal val BEATS_OFFERED: Boolean = app.siansa.data.Offered.beats

/**
 * One thing the app can ask Siansa Beats for, as its card lists it: [offered] when this Siansa Beats has it (else [needs] says which one does); [on]
 * reads, and [set] writes, the setting its own page uses too, so the two always agree.
 */
internal class BeatsUseRow(
    val tag: String,
    val label: String,
    val hint: String,
    val on: Boolean,
    val offered: Boolean,
    val needs: String,
    val set: (BeatsUseStore, Boolean) -> Unit,
)

/** Where the switches write: the settings each page reads ([SettingsRepository] in the app). */
internal interface BeatsUseStore {
    val current: AppSettings
    fun scrobbleBeats(on: Boolean)
    fun loudness(source: LoudnessSource)
    fun use(id: String, on: Boolean)
}

internal fun SettingsRepository.beatsUseStore(): BeatsUseStore = object : BeatsUseStore {
    override val current: AppSettings get() = this@beatsUseStore.current
    override fun scrobbleBeats(on: Boolean) = save(this@beatsUseStore.current.copy(scrobbleBeats = on))
    override fun loudness(source: LoudnessSource) = setLoudness(source = source)
    override fun use(id: String, on: Boolean) = setBeatsUse(id, on)
}

/**
 * The TV's switches for Siansa Beats (issue #1695): what [beatsUses] has, less Moods in Flow (the TV has no Flow, issue #1670).
 */
internal fun tvBeatsUses(s: AppSettings): List<BeatsUseRow> = beatsUses(s).filter { it.tag != "beatsUse-${BeatsUse.MOODS}" }

/** One of the TV's switches for Siansa Beats: [on] only where this Siansa Beats has it ([offered]; else [line] says what's needed). */
class BeatsSwitch(val tag: String, val label: String, val line: String, val on: Boolean, val offered: Boolean, val set: (Boolean) -> Unit)

/** The TV's switches for Siansa Beats in [s], each writing where its own page would ([tvBeatsUses]). */
fun beatsSwitchesOnTv(graph: AppGraph, s: AppSettings): List<BeatsSwitch> = tvBeatsUses(s).map { r ->
    BeatsSwitch(r.tag, r.label, if (r.offered) r.hint else r.needs, r.on && r.offered, r.offered) { on ->
        if (r.offered) {
            AppLog.i("Beats", "On the TV, ${r.label}: " + if (on) "on" else "off")
            r.set(graph.settings.beatsUseStore(), on)
        }
    }
}

/** What the app can ask Siansa Beats for, in [s]: the same settings as Scrobbling, Crossfade and the rest. */
internal fun beatsUses(s: AppSettings): List<BeatsUseRow> {
    fun use(id: String, label: String, hint: String, offered: Boolean = true, needs: String = "") =
        BeatsUseRow("beatsUse-$id", label, hint, s.beatsFor(id), offered, needs) { r, on -> r.use(id, on) }
    return listOf(
        BeatsUseRow("beatsUse-scrobble", "Scrobbling and history", "Your listens, kept by Siansa Beats: Listening, reports and its mixes.",
            s.scrobbleBeats, s.beatsTakesListens, "Needs Siansa Beats 0.29") { r, on -> r.scrobbleBeats(on) },
        BeatsUseRow("beatsUse-loudness", "Loudness and smooth fades", "Each song measured, for even volume and fades that fit.",
            s.loudnessSource == LoudnessSource.PLUGIN, true, "") { r, on ->
            r.loudness(if (on) LoudnessSource.PLUGIN else LoudnessSource.TAGS)
        },
        use(BeatsUse.DJ, "DJ blends", "Beats and phrases, so DJ mixes blend on the beat."),
        use(BeatsUse.GENRES, "Genres by sound", "Genres heard in the music. Off: your songs' tags."),
        use(BeatsUse.SOUND, "Similar music and sound search", "Songs like a song, radios, blends and the search by words.",
            BeatsSound.available, "Needs Siansa Beats 0.25"),
        use(BeatsUse.MOODS, "Moods in Create a Vibe", "Vocals, a woman's or a man's voice, and how songs feel.",
            BeatsSound.traits.value, "Needs Siansa Beats 0.51"),
        use(BeatsUse.MIXES, "Mixes on Home", "Made from your listening, for the time of day. " +
            // The TV has no mixes of its own (issue #1670): off, Home has none.
            if (app.siansa.BuildConfig.TV_APP) "Off: none on Home." else "Off: your phone makes what it can without Siansa Beats.",
            BeatsSound.mixes.value, "Needs Siansa Beats 0.53"),
    )
}

/**
 * Siansa Beats (Siansa Dev): its address and API key, and Test. Once set, the app asks it for each
 * song's loudness, fades, key and beat grid and for the genres, instead of the plugin on AudioMuse.
 */
@Composable
internal fun BeatsFields(graph: AppGraph, draft: AppSettings, onChange: (AppSettings) -> Unit) {
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<String?>(null) }
    Hint("Siansa's own server: it measures your music, keeps your listening and makes mixes from it. Below, choose what the app asks it for.")
    BeatsLogin(graph, draft, onChange)
    TestRow(result) { test(graph, draft, scope, { result = it }, "Siansa Beats") { s -> testBeats(graph, s) } }
}

/** Siansa Beats' address, and its key: typed, or got by adding the phone on its page ([onAdded] then, once). */
@Composable
internal fun BeatsLogin(graph: AppGraph, draft: AppSettings, onChange: (AppSettings) -> Unit, onAdded: (AppSettings) -> Unit = {}) {
    Field("Server address", draft.beatsUrl, "192.168.1.10:8090") { onChange(draft.copy(beatsUrl = it)) }
    SecretField("API key or password", draft.beatsKey) { onChange(draft.copy(beatsKey = it)) }
    Hint("Only if Siansa Beats asks for one (BEATS_API_KEY or BEATS_PASSWORD).")
    // Or no key typed at all: the phone added from Siansa Beats' own page, as the TV is from its code (issue #1701).
    if (!app.siansa.BuildConfig.TV_APP) AddPhoneToBeats(graph, draft, onChange, onAdded)
}

/**
 * Adding this phone to Siansa Beats (issue #1701): Add shows the number Siansa Beats' page will show (issue #1703),
 * Open opens that page in the browser, Add this phone there gives the phone a key of its own, and the app picks it up
 * ([app.siansa.pairing.BeatsJoin]) and puts it in the box above. Needs an address in the box, which Add keeps by itself
 * (issue #1737): it used to wait for a Save.
 */
@Composable
private fun AddPhoneToBeats(graph: AppGraph, draft: AppSettings, onChange: (AppSettings) -> Unit, onAdded: (AppSettings) -> Unit) {
    val saved by graph.settings.state.collectAsStateWithLifecycle()
    val join by app.siansa.pairing.BeatsJoin.state.collectAsStateWithLifecycle()
    val links = androidx.compose.ui.platform.LocalUriHandler.current
    val address = beatsAddressToAdd(draft.beatsUrl)
    // The key that came, in the box too, once; not beside another address typed since, as it's the kept one's.
    val itsAddress = address != null && address == saved.beatsUrl
    LaunchedEffect(join, itsAddress) {
        if (join !is app.siansa.pairing.BeatsJoin.State.Added || !itsAddress) return@LaunchedEffect
        app.siansa.pairing.BeatsJoin.takeKey()?.let { key ->
            val added = draft.copy(beatsKey = key)
            if (draft.beatsKey != key) onChange(added)
            onAdded(added)
        }
    }
    // The number shown is for the address kept when it was made: a box changed since makes a new one, so Open never
    // takes the browser to another Siansa Beats' page.
    val stale = address != null && address != saved.beatsUrl
    AddPhoneRow(address != null, if (stale) app.siansa.pairing.BeatsJoin.State.Idle else join) {
        // First the number, on the phone (issue #1703); the browser on the next press.
        if (!stale && (join is app.siansa.pairing.BeatsJoin.State.Ready || join is app.siansa.pairing.BeatsJoin.State.Waiting)) {
            val page = app.siansa.pairing.BeatsJoin.open() ?: return@AddPhoneRow
            runCatching { links.openUri(page) }.onFailure { AppLog.w("Beats", "No browser to open Siansa Beats' page: ${it.message}") }
        } else {
            // The address in the box is the one asked: kept now, so no Save is needed first.
            if (address != null && address != saved.beatsUrl) {
                val oldKey = saved.beatsKey
                // No longer waiting for a key from the old address, which would be kept beside the new one.
                app.siansa.pairing.BeatsJoin.stop()
                graph.settings.setBeatsAddress(address)
                // The old server's key goes from the box too, or a Save before the new one comes would bring it back.
                if (draft.beatsKey == oldKey && graph.settings.current.beatsKey != oldKey) onChange(draft.copy(beatsKey = ""))
                AppLog.i("Beats", "Siansa Beats' address kept, to add this phone: $address")
            }
            app.siansa.pairing.BeatsJoin.prepare(graph, android.os.Build.MODEL.orEmpty())
        }
    }
}

/** The address in Siansa Beats' box as it's kept ("192.168.1.10:8090" → "http://192.168.1.10:8090"); null when none can be. */
internal fun beatsAddressToAdd(typed: String): String? =
    runCatching { app.siansa.data.parseAddress(typed).url }.getOrNull()?.takeIf { it.isNotBlank() }

/** The row itself: Add shows the number Siansa Beats will show, then Open opens its page ([onPress] either way). */
@Composable
internal fun AddPhoneRow(ready: Boolean, join: app.siansa.pairing.BeatsJoin.State, onPress: () -> Unit) {
    val opens = join is app.siansa.pairing.BeatsJoin.State.Ready || join is app.siansa.pairing.BeatsJoin.State.Waiting
    ActionRow(
        "Add this phone to Siansa Beats", if (opens) "Open" else "Add", "beatsAddPhone",
        hint = if (ready) "A key of its own for this phone, with none to type: Siansa Beats' page opens in your browser on your home network. Tap Add this phone there and come back."
        else "Enter Siansa Beats' address above, then the phone can be added from its page.",
        enabled = ready,
        result = beatsJoinWords(join),
        kind = if (join is app.siansa.pairing.BeatsJoin.State.Ready) ActionKind.SAVES else ActionKind.PLAIN,
        onClick = onPress,
    )
}

/** What adding the phone came to, under its button; nothing before it's pressed. */
internal fun beatsJoinWords(state: app.siansa.pairing.BeatsJoin.State): String? = when (state) {
    app.siansa.pairing.BeatsJoin.State.Idle -> null
    is app.siansa.pairing.BeatsJoin.State.Ready -> "Siansa Beats' page will show ${state.check}. Check it's the same there, then tap Add this phone."
    is app.siansa.pairing.BeatsJoin.State.Waiting -> "Waiting for Add this phone in Siansa Beats, which shows ${state.check}…"
    is app.siansa.pairing.BeatsJoin.State.Added -> "✓ Added as ${state.name}: the phone has a key of its own"
    is app.siansa.pairing.BeatsJoin.State.Problem -> "✗ ${state.words}"
}

/** Siansa Beats' Test: what it can do, said as the DJ check says it. */
internal suspend fun testBeats(graph: AppGraph, s: AppSettings): String {
    if (!s.beatsReady) throw ApiException("Enter Siansa Beats' address first")
    val caps = BeatsApi(graph.http) { s }.capabilities()
    val result = ProfileStore.beatsResult(caps, s.sourceKind)
    if (!result.ok) throw ApiException(result.message)
    return result.message
}

/** AudioMuse's Test: a sound search, and whether its songs are this server's (only known once it's synced). */
internal suspend fun testAudioMuse(graph: AppGraph, s: AppSettings): String {
    val hits = AudioMuseApi(graph.http) { s }.textSearch("calm piano", 10)
    val now = graph.settings.current
    val otherServer = s.sourceKind != now.sourceKind || s.navidromeUrl != now.navidromeUrl || s.navidromeUser != now.navidromeUser
    val match = graph.generator.libraryMatch(hits)
    AppLog.i("Settings", "AudioMuse test: $match, other server=$otherServer")
    val (ok, words) = audioMuseCheck(match, otherServer)
    if (!ok) throw ApiException(words)
    return words
}

/**
 * The AI service that writes mix titles and sound searches (issue #665): which one, its address when it's on your
 * network or another service, the key, the model, the switch, and Test. Picking a provider fills in its usual model.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AiFields(graph: AppGraph, draft: AppSettings, onChange: (AppSettings) -> Unit) {
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<String?>(null) }
    Hint("Optional: writes the mix titles and sound searches. Only the vibe's guidance, the time and your last 20 plays are sent.")
    // The mixes it names are made by sound: without a sound service there are none to name.
    if (!draft.soundSetUp) Hint(AI_NEEDS_SOUND)
    PickOne("Service", draft.aiProvider, AiProvider.entries, "ai", { it.label }, hint = draft.aiProvider.hint, optionTag = { it.name }) { p ->
        // One service's model means nothing to another: its usual one instead.
        onChange(draft.copy(aiProvider = p, aiModel = aiModelFor(p, draft.aiModel)))
        result = null
    }
    if (draft.aiProvider.ownAddress) {
        Field("Address", draft.aiAddress, if (draft.aiProvider == AiProvider.OLLAMA) "192.168.1.10:11434" else "192.168.1.10:1234/v1") { onChange(draft.copy(aiAddress = it)) }
    }
    SecretField(if (draft.aiProvider.needsKey) "API key" else "API key (if it asks for one)", draft.aiKey) { onChange(draft.copy(aiKey = it)) }
    Field("Model", draft.aiModel, draft.aiProvider.defaultModel.ifEmpty { null }, keyboard = KeyboardType.Text) { onChange(draft.copy(aiModel = it)) }
    SwitchRow("AI titles and sound searches", draft.aiTitles, tag = "aiTitles") { onChange(draft.copy(aiTitles = it)) }
    TestRow(result) {
        test(graph, draft, scope, { result = it }, "the AI service") { s ->
            val answer = ChatApi(graph.http) { s }.complete("Reply with one word.", "Say hello.")
            "${s.aiProvider.label} answered: ${answer.trim().take(40)}"
        }
    }
}

/** Said on the AI's page while no sound service is set up. */
internal val AI_NEEDS_SOUND = "It names mixes made by how your music sounds, so it does nothing until ${app.siansa.data.Offered.soundServices} is set up."

/** The model when switching to [provider]: its usual one, or what's typed when it has none (another service). */
internal fun aiModelFor(provider: AiProvider, typed: String): String = provider.defaultModel.ifEmpty { typed }

/** Save or cancel the server being added (issue #828): switching to it is a separate step, once it's saved. */
@Composable
internal fun NewServerButtons(onSave: () -> Unit, onCancel: () -> Unit, problem: @Composable () -> Unit = {}) {
    Hint("Saved, it shows above as another login. Switch to it there when you want to use it (Siansa restarts).")
    problem()
    Row(Modifier.tvFocusGroup(), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
        Button(onClick = onSave, modifier = Modifier.focusRing().testTag("saveNewServer")) { Text("Save") }
        OutlinedButton(onClick = onCancel, modifier = Modifier.focusRing()) { Text("Cancel") }
    }
}

/**
 * One thing the app asks Siansa Beats for, as a switch on the page that owns it (every setting in
 * one place; the Beats page only connects and links here). Shown only once Siansa Beats is set up; greyed with what it
 * needs when this Siansa Beats can't do it yet.
 */
@Composable
internal fun BeatsUseSwitch(graph: AppGraph, id: String) {
    val s by graph.settings.state.collectAsStateWithLifecycle()
    BeatsSound.traits.collectAsStateWithLifecycle().value
    BeatsSound.mixes.collectAsStateWithLifecycle().value
    if (!s.beatsReady) return
    val row = beatsUses(s).firstOrNull { it.tag == "beatsUse-$id" } ?: return
    SwitchRow(row.label, if (row.offered) row.hint else row.needs, row.on && row.offered,
        modifier = if (row.offered) Modifier else Modifier.alpha(0.5f), tag = row.tag) { on -> if (row.offered) row.set(graph.settings.beatsUseStore(), on) }
}

/** The service pages Settings › Services opens, by the key in their address (`settings/connections/beats`). */
internal val SERVICE_PAGES = setOf("books", "audiomuse", "beats", "ai")

internal fun serviceOf(key: String): Service? = when (key) {
    "books" -> Service.BOOKS
    "audiomuse" -> Service.AUDIOMUSE
    "beats" -> Service.BEATS
    "ai" -> Service.AI
    else -> null
}

/**
 * What a service is used for, each line opening the page where that job is set; on the TV, only the
 * pages it shows ([OnTv], issues #1684 and #1686).
 */
internal fun usedFor(service: Service, tv: Boolean = app.siansa.BuildConfig.TV_APP): List<Triple<String, String, String>> =
    usedForEverywhere(service).filter { (_, _, route) -> OnTv.opens(route, tv) }

private fun usedForEverywhere(service: Service): List<Triple<String, String, String>> = when (service) {
    Service.BEATS -> listOf(
        Triple("Loudness and DJ blends", "Playback", "settings/sound"),
        // Its AI names the phone's playlists too (0.57), when it's set up there: they're on the same page.
        Triple("Home's mixes, Mix settings and playlist names", "Mixes", "settings/radios"),
        Triple("Genres, similar music, moods", "Discovery", "settings/discovery"),
        Triple("Your listens", "Scrobbling", "settings/scrobbling"),
    )
    Service.AUDIOMUSE -> listOf(Triple("Similar music and search by words", "Discovery", "settings/discovery"))
    Service.BOOKS -> listOf(Triple("Book skips", "Playback", "settings/sound"))
    Service.AI -> listOf(Triple("Today's mix, Create a Vibe and the mood radios", "Mixes", "settings/radios"))
    Service.LASTFM, Service.LISTENBRAINZ -> listOf(Triple("Your listens", "Scrobbling", "settings/scrobbling"))
}

/**
 * One service's page (one page per service, which only connects): on or off, how to reach it and
 * its Test, and what it's used for, each line opening the page that sets it.
 */
@Composable
private fun ServicePage(graph: AppGraph, service: Service, draft: AppSettings, onChange: (AppSettings) -> Unit, save: () -> Unit, nav: NavController, problem: @Composable () -> Unit) {
    val s by graph.settings.state.collectAsStateWithLifecycle()
    val on = Service.on(s, service)
    SwitchRow("Use ${service.label}", service.gives, on, tag = "serviceOn-${service.id}") { want ->
        AppLog.i("Settings", "Services: ${service.label} ${if (want) "on" else "off"}")
        graph.settings.setServiceOn(service, want)
    }
    if (service == Service.AUDIOMUSE && s.beatsReady && Service.on(s, Service.BEATS)) {
        Hint("Siansa Beats does all of this now, so AudioMuse-AI isn't used while Siansa Beats is on.")
    }
    if (service == Service.AI && s.beatsPlansReady) {
        Hint("Siansa Beats' AI does this now, so the phone's AI isn't used while it's on. It's needed with AudioMuse-AI and no Siansa Beats, or when Siansa Beats has no AI set up.")
    }
    if (on) {
        HorizontalDivider()
        when (service) {
            Service.BOOKS -> AudiobookshelfFields(graph, draft, onChange)
            Service.AUDIOMUSE -> AudioMuseFields(graph, draft, onChange)
            Service.BEATS -> BeatsFields(graph, draft, onChange)
            Service.AI -> AiFields(graph, draft, onChange)
            else -> Unit
        }
        problem()
        Button(onClick = save, modifier = Modifier.focusRing().fillMaxWidth().testTag("serviceSave")) { Text("Save") }
    }
    // Only with something to show: on the TV, AudioMuse's one line is Discovery, which it doesn't have (Gitar's review
    // of #1689).
    val uses = usedFor(service)
    if (uses.isNotEmpty()) {
        HorizontalDivider()
        Heading("Used for")
        uses.forEach { (what, where, route) ->
            PageLink(what, where, "usedFor-${route.substringAfterLast('/')}") { nav.navigate(route) }
        }
    }
}

/** What removing a server says first: what goes, and for the one in use, what Siansa does next. */
internal fun removeWords(inUse: Boolean, next: String?): String {
    val goes = "Its downloads, phone-only playlists, likes, history and settings are removed from this phone. Nothing changes on the server."
    return when {
        !inUse -> goes
        next != null -> "$goes Siansa restarts with $next."
        else -> "$goes It's the only server, so Siansa restarts and asks for a server to connect."
    }
}

/** A server card's ⋮: Switch to it (another one), and Remove. */
@Composable
internal fun ServerMenu(title: String, inUse: Boolean, onSwitch: () -> Unit, onRemove: () -> Unit, tag: String) {
    MoreMenu(
        "$title: more",
        tag,
        listOfNotNull(
            if (inUse) null else MenuAction("Switch to it", Icons.Rounded.SwapHoriz, "$tag-switch", onClick = onSwitch),
            MenuAction("Remove…", Icons.Rounded.Delete, "$tag-remove", danger = true, onClick = onRemove),
        ),
    )
}
