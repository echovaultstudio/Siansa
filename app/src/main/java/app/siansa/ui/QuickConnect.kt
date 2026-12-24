package app.siansa.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import app.siansa.AppGraph
import app.siansa.data.AppSettings
import app.siansa.log.AppLog
import app.siansa.net.ApiException
import app.siansa.net.EmbyApi
import app.siansa.net.EmbyLogins
import app.siansa.net.SourceKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How long a Quick Connect code is waited on before it's given up (Jellyfin keeps one for ten minutes). */
private const val QUICK_CONNECT_WAIT_MS = 5 * 60_000L

/** How often Jellyfin is asked whether the code has been approved. */
private const val QUICK_CONNECT_ASK_MS = 3_000L

/**
 * Signing in to Jellyfin with Quick Connect: Siansa shows a code, which is approved in Jellyfin on a device that's
 * already signed in (its profile › Quick Connect). Jellyfin then gives this phone a token of its own for that user,
 * kept in [draft] with the user's name and no password; saving the page keeps it.
 */
@Composable
internal fun QuickConnectField(graph: AppGraph, draft: AppSettings, onChange: (AppSettings) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(draft)
    val change by rememberUpdatedState(onChange)
    var code by remember { mutableStateOf<String?>(null) }
    var state by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(Unit) { onDispose { job?.cancel() } }

    fun start() {
        val login = try {
            graph.settings.clean(latest).copy(sourceKind = SourceKind.JELLYFIN)
        } catch (e: Exception) {
            state = "✗ " + (e.message ?: "That address can't be used")
            return
        }
        if (login.navidromeUrl.isBlank()) {
            state = "✗ Enter the server address first"
            return
        }
        AppLog.i("Settings", "Quick Connect: started")
        job = scope.launch {
            val api = EmbyApi(graph.http, { login }, deviceId = { EmbyLogins.deviceId(context) }, jellyfin = true)
            try {
                state = "Asking Jellyfin for a code…"
                if (!api.quickConnectOn()) throw ApiException(EmbyApi.QUICK_CONNECT_OFF)
                val asked = api.quickConnectStart()
                code = asked.code
                state = "Waiting for it to be approved…"
                val until = System.currentTimeMillis() + QUICK_CONNECT_WAIT_MS
                while (!api.quickConnectApproved(asked.secret)) {
                    if (System.currentTimeMillis() > until) throw ApiException("The code wasn't approved in time: start again")
                    delay(QUICK_CONNECT_ASK_MS)
                }
                val signedIn = api.quickConnectFinish(asked.secret)
                code = null
                // The token is that server's: kept only if the address wasn't changed while the code waited.
                val now = runCatching { graph.settings.clean(latest).navidromeUrl }.getOrDefault(latest.navidromeUrl)
                if (!sameServer(now, login.navidromeUrl)) throw ApiException("The server address changed while waiting: start again")
                state = "✓ Signed in as ${signedIn.user}. Save to keep it."
                change(latest.copy(navidromeUser = signedIn.user, jellyfinToken = signedIn.token, navidromePassword = ""))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                code = null
                state = "✗ " + (e.message ?: e.javaClass.simpleName)
                AppLog.i("Settings", "Quick Connect: ${AppLog.redact(state.orEmpty())}")
            } finally {
                job = null
            }
        }
    }

    QuickConnectView(
        signedInAs = if (draft.hasQuickConnect) draft.navidromeUser else null,
        code = code,
        state = state,
        waiting = job != null,
        onStart = ::start,
        onCancel = { job?.cancel(); job = null; code = null; state = null },
        onSignOut = { state = null; change(latest.copy(jellyfinToken = "")) },
    )
}

/** Whether [now] (the form's address, cleaned) is still the server [asked] (the address a code was asked of). */
internal fun sameServer(now: String, asked: String): Boolean {
    fun plain(url: String) = url.trim().trimEnd('/').lowercase()
    return plain(now).isNotEmpty() && plain(now) == plain(asked)
}

/** The panel's code, big and in the middle, and where to enter it. */
@Composable
internal fun QuickConnectCode(code: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.Section)) {
        Text(
            code,
            style = TextStyles.Display.copy(fontWeight = FontWeight.Bold, letterSpacing = 4.sp),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().testTag("quickConnectCode"),
        )
        Text("In Jellyfin, open your profile, choose Quick Connect and enter this code. Siansa signs in once it's approved.", style = TextStyles.Body)
    }
}

/** What [QuickConnectField] shows, apart from the work, so it can be drawn on its own (screenshot tests). */
@Composable
internal fun QuickConnectView(
    signedInAs: String?,
    code: String?,
    state: String?,
    waiting: Boolean,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onSignOut: () -> Unit,
) {
    Column(Modifier.testTag("quickConnect"), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
        if (signedInAs != null) {
            Hint("Signed in with Quick Connect as $signedInAs. No password is kept on this phone.")
            TvActionRow(onClick = onSignOut) { button ->
                TextButton(onClick = onSignOut, modifier = button.testTag("quickConnectSignOut")) { Text("Sign out of Quick Connect") }
            }
        } else {
            Hint("Or sign in without your password: Quick Connect shows a code to approve in Jellyfin on a device that's signed in.")
        }
        TvActionRow(onClick = if (waiting) onCancel else onStart) { button ->
            OutlinedButton(onClick = if (waiting) onCancel else onStart, modifier = button.testTag("quickConnectStart")) {
                // Signed in already: the same button gets a new sign-in, for when Jellyfin no longer takes the old one.
                Text(if (waiting) "Cancel" else if (signedInAs != null) "Sign in again with Quick Connect" else "Sign in with Quick Connect")
            }
        }
        // The code in a panel of its own over the page, as Jellyfin's own apps show it; closing it cancels.
        if (code != null) {
            AlertDialog(
                onDismissRequest = onCancel,
                title = { Text("Quick Connect") },
                text = { QuickConnectCode(code) },
                confirmButton = {
                    TextButton(onClick = onCancel, modifier = Modifier.focusRing().testTag("quickConnectCancel")) { Text("Cancel") }
                },
            )
        }
        if (state != null && code == null) {
            Text(
                state,
                style = TextStyles.Small,
                color = if (state.startsWith("✗")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
