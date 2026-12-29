package app.siansa.tvapp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.siansa.ui.TvTextBox
import app.siansa.ui.TvTextKind
import androidx.compose.ui.unit.dp
import app.siansa.AppGraph
import app.siansa.data.AppSettings
import app.siansa.log.AppLog
import app.siansa.net.SourceKind
import app.siansa.pairing.Pairing
import app.siansa.ui.LocalGraph
import app.siansa.ui.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.siansa.ui.Corner
import app.siansa.ui.TextStyles
import app.siansa.ui.medium

/**
 * Signing in on the TV (issue #860): a QR code the phone's Siansa reads to send the server and login, so nothing has to
 * be typed with the remote. Typing it in stays possible.
 */
@Composable
fun TvSignIn() {
    var typing by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.fillMaxSize().padding(horizontal = TV_EDGE * 2, vertical = Space.Large),
        horizontalArrangement = Arrangement.spacedBy(Space.Large * 2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
            Text("Welcome to Siansa", style = TextStyles.Display, fontWeight = FontWeight.Bold)
            if (!typing) {
                SignInProblem()
                Step(1, "Scan the code with your phone's camera.")
                Step(2, "Tap \"Open in Siansa\", pick your servers, libraries and services, then \"Set up TV\".")
                Step(3, "Your TV signs in with them. With Siansa Beats picked, its page opens on your phone to add the TV.")
                TvButton("Type it in instead", Icons.Rounded.Keyboard, onClick = { typing = true })
                // A server or user added from Settings that isn't wanted after all: back to one already signed in.
                val context = androidx.compose.ui.platform.LocalContext.current
                val others = remember { app.siansa.data.Users.all(context).filter { it.id != app.siansa.data.Users.active && it.connected } }
                for (u in others.take(MAX_OTHERS)) {
                    TvButton("Use ${u.label} instead", null, onClick = { app.siansa.data.Users.switchTo(context, u.id) })
                }
            } else {
                TypedSignIn(onBack = { typing = false })
            }
        }
        if (!typing) PairingCode()
    }
}

@Composable
private fun Step(n: Int, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.Page), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(STEP_DOT).background(MaterialTheme.colorScheme.primary, Corner.Round),
            contentAlignment = Alignment.Center,
        ) {
            Text(n.toString(), color = MaterialTheme.colorScheme.onPrimary, style = TextStyles.Heading, fontWeight = FontWeight.Bold)
        }
        Text(text, style = TextStyles.Title)
    }
}

/**
 * The QR code, with a server of its own behind it for as long as it shows (issue #1710: the phone picks the servers,
 * libraries and services to set up, [TvPhoneSetup]). A login the server turns down (it couldn't be reached) says why,
 * and the phone is told; the same code can be scanned again. A code closed after requests it turned away is replaced.
 */
@Composable
private fun PairingCode() {
    val graph = LocalGraph.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var round by remember { mutableIntStateOf(0) }
    var url by remember(round) { mutableStateOf<String?>(null) }
    var failed by remember(round) { mutableStateOf(false) }
    val server = remember(round) {
        PairingServer(Pairing.newKey()) { setup ->
            // A sign-in that fails is answered as failed, and the same code can be scanned again.
            TvPhoneSetup.take(context.applicationContext, graph, setup) { login, extra -> signIn(graph, login, extra) }.also { reply ->
                // Every server picked was already this TV's (brought up to date): this new user stays empty.
                if (reply != null && !graph.settings.current.navidromeReady) withContext(Dispatchers.Main) {
                    signInProblem = "This TV already has the servers you picked. Use one below, or pick another on your phone."
                }
            }
        }
    }
    LaunchedEffect(server) {
        url = withContext(Dispatchers.IO) { runCatching { server.open() }.getOrNull() }
        if (url == null) failed = true else {
            server.serve()
            // Closed without a setup (too many turned away): a fresh code.
            if (!server.taken) round++
        }
    }
    DisposableEffect(server) { onDispose { server.close() } }

    Box(
        Modifier.size(QR_SIZE).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(Corner.Card)).padding(Space.Section),
        contentAlignment = Alignment.Center,
    ) {
        val shown = url
        when {
            shown != null -> QrCode(shown, Modifier.fillMaxSize())
            failed -> Text(
                "This TV isn't on a home network the phone can reach. Type it in instead.",
                style = TextStyles.Heading,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> Unit
        }
    }
}

/**
 * The kind of server, its address and the login, typed with the remote's on-screen keyboard. The kind is asked first, as
 * in the phone's setup: each kind signs in its own way, so the login can't be tried without it.
 */
@Composable
internal fun TypedSignIn(onBack: () -> Unit) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    // After signing out, the kind this TV had.
    var kind by rememberSaveable { mutableStateOf(graph.settings.current.sourceKind) }
    var address by rememberSaveable { mutableStateOf("") }
    var user by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    Column(Modifier.width(FORM_WIDTH), verticalArrangement = Arrangement.spacedBy(Space.Page)) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            Text("Music server", style = TextStyles.Detail.medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TvPillBar(edge = 0.dp) {
                items(SourceKind.entries.size) { i ->
                    val k = SourceKind.entries[i]
                    TvButton(
                        k.label, null, onClick = { kind = k; signInProblem = null }, strong = k == kind, quiet = k != kind,
                        modifier = (if (i == 0) Modifier.initialFocus() else Modifier).semantics { selected = k == kind }.testTag("tvKind-${k.name}"),
                    )
                }
            }
            Text(kind.detail, style = TextStyles.Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // Android's own text boxes, so a phone's keyboard can type and paste into them.
        TvTextBox(address, { address = it }, "Server address", Modifier.fillMaxWidth(), placeholder = addressExample(kind), kind = TvTextKind.ADDRESS)
        TvTextBox(user, { user = it }, "Username", Modifier.fillMaxWidth())
        TvTextBox(password, { password = it }, "Password", Modifier.fillMaxWidth(), kind = TvTextKind.SECRET)
        // Above the buttons, where the remote is, so it's in sight however far the form is scrolled.
        SignInProblem()
        Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
            TvButton(if (busy) "Signing in…" else "Sign in", Icons.AutoMirrored.Rounded.Login, strong = true, onClick = {
                if (busy) return@TvButton
                val login = typedLogin(kind, address, user, password)
                if (login == null) {
                    signInProblem = typedLoginMissing(kind)
                    return@TvButton
                }
                busy = true
                scope.launch {
                    signIn(graph, login)
                    busy = false
                }
            })
            TvButton("Back", null, onClick = onBack)
        }
    }
}

/** The login typed on the TV for a server of [kind], or null while it lacks something that kind can't sign in without. */
internal fun typedLogin(kind: SourceKind, address: String, user: String, password: String): Pairing.Login? =
    Pairing.Login(
        source = kind.name, url = address.trim(), user = user.trim(), password = password.ifBlank { "" },
        // An Emby or Jellyfin account may have none: the server says whether it lets it in ([tryLogin]).
        noPassword = kind.embyLike && password.isBlank(),
    )
        .takeIf { it.into(AppSettings()).navidromeReady }

/** What to fill in, when [typedLogin] has too little to try. */
internal fun typedLoginMissing(kind: SourceKind): String =
    if (kind.embyLike) "Fill in the address and username, and the password if your account has one." else "Fill in the address, username and password."

/** An address as a server of [kind] has it, with its usual port. */
internal fun addressExample(kind: SourceKind): String = "192.168.1.10:" + if (kind.embyLike) "8096" else "4533"

/** Why the last sign-in didn't work, shown on the sign-in screen. */
private var signInProblem by mutableStateOf<String?>(null)

@Composable
private fun SignInProblem() {
    signInProblem?.let { Text(it, color = MaterialTheme.colorScheme.error, style = TextStyles.Heading) }
}

/**
 * A login being tried: its settings are saved before the server is asked, and the sign-in screen stays up until the
 * server answers (TvRoot), rather than Home showing for a moment.
 */
internal var signingIn by mutableStateOf(false)
    private set

/**
 * Saves [login] as this TV's server and starts the library sync. Returns the problem (also shown on the sign-in
 * screen), or null once signed in (the sign-in screen then gives way to Home).
 */
private suspend fun signIn(graph: AppGraph, login: Pairing.Login, extra: (AppSettings) -> AppSettings = { it }): String? {
    signInProblem = null
    signingIn = true
    try {
        return tryLogin(graph, login, extra)
    } finally {
        signingIn = false
    }
}

private suspend fun tryLogin(graph: AppGraph, login: Pairing.Login, extra: (AppSettings) -> AppSettings): String? {
    val before = graph.settings.current
    try {
        // The libraries picked on the phone too (issue #1710), before the first sync reads them.
        graph.settings.save(extra(login.into(before)))
    } catch (e: Exception) {
        signInProblem = e.message ?: "That address can't be used."
        return signInProblem
    }
    val reached = withContext(Dispatchers.IO) { runCatching { graph.source.ping() } }
    if (reached.isFailure) {
        AppLog.w("Tv", "Sign-in failed: ${reached.exceptionOrNull()?.message}")
        graph.settings.save(before)
        signInProblem = "Couldn't sign in: ${reached.exceptionOrNull()?.message ?: "the server didn't answer"}."
        return signInProblem
    }
    AppLog.i("Tv", "Signed in: ${reached.getOrNull()}" + (login.services?.names?.takeIf { it.isNotEmpty() }?.let { ", with ${it.joinToString()} from the phone" } ?: ""))
    graph.sync.start()
    return null
}

private val STEP_DOT = 36.dp
private const val MAX_OTHERS = 3
private val QR_SIZE = 340.dp
private val FORM_WIDTH = 520.dp
