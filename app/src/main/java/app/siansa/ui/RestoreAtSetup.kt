package app.siansa.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.navigation.NavController
import app.siansa.AppGraph
import app.siansa.data.AddressException
import app.siansa.data.AppSettings
import app.siansa.data.Backups
import app.siansa.log.AppLog
import app.siansa.net.BeatsApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The two pages behind the setup's "Siansa Beats backup": where Siansa Beats is, then which of its backups. */
internal const val RESTORE_CONNECT = "welcome/restore"
internal const val RESTORE_PICK = "welcome/restore/backups"

/**
 * Everything back at setup, the first step: Siansa Beats' address, and this phone's key to it, typed or got by adding
 * the phone on its page. They're kept once Siansa Beats has answered with its backups, and which one comes next
 * ([RestorePickScreen]).
 */
@Composable
fun RestoreConnectScreen(nav: NavController) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf(graph.settings.current) }
    var asking by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    fun connect(typed: AppSettings) {
        if (asking) return
        asking = true
        problem = null
        scope.launch {
            val wrong = keepBeatsForRestore(graph, typed)
            withContext(Dispatchers.Main) {
                problem = wrong
                asking = false
                if (wrong == null) nav.navigate(RESTORE_PICK)
            }
        }
    }

    RestorePage("Siansa Beats backup", nav) {
        RestoreConnectParts(asking, problem, ready = draft.beatsUrl.isNotBlank(), onShow = { connect(draft) }) {
            BeatsLogin(graph, draft, { draft = it; problem = null }, onAdded = ::connect)
        }
    }
}

/** What [RestoreConnectScreen] says around Siansa Beats' [login]: the button waits for an address ([ready]). */
@Composable
internal fun RestoreConnectParts(asking: Boolean, problem: String?, ready: Boolean, onShow: () -> Unit, login: @Composable () -> Unit) {
    Text("Enter your Siansa Beats' address. Then add this phone on its page, or type its key here.", style = TextStyles.Detail)
    login()
    problem?.let { ErrorText(it, Modifier.testTag("restoreProblem")) }
    Button(onClick = onShow, enabled = ready && !asking, modifier = Modifier.focusRing().fillMaxWidth().testTag("restoreShow")) {
        Text(if (asking) "Asking Siansa Beats…" else "Show my backups")
    }
}

/**
 * The second step: the backups Siansa Beats has, the newest first. Restore asks for the backup password, and Siansa
 * starts again as it was. A new phone has no user yet, so Siansa Beats answers with those of who listens most there;
 * anyone else enters their user name.
 */
@Composable
fun RestorePickScreen(nav: NavController) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val backups = remember { Backups(context) }
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    var user by rememberSaveable { mutableStateOf("") }
    var again by remember { mutableIntStateOf(0) }
    var found by remember { mutableStateOf<BeatsBackups>(BeatsBackups.Asking) }
    var picked by remember { mutableStateOf<BeatsApi.KeptBackup?>(null) }
    LaunchedEffect(user, again) {
        found = BeatsBackups.Asking
        found = beatsBackups(graph.beats, graph.settings.current.beatsUrl, user)
    }

    RestorePage("Pick a backup", nav) {
        RestorePickParts(found, user, backups.deviceId, onUser = { user = it }, onAgain = { again++ }) { picked = it }
    }

    picked?.let { kept ->
        RestoreKeptDialog(
            kept, backups, user, known = "",
            what = "Your servers and logins, settings, vibes, mixes and history come back as they were then.",
        ) { say ->
            picked = null
            if (say != null) scope.launch { snack.showSnackbar(say) }
        }
    }
}

/** What [RestorePickScreen] shows: the backups [found] of [user] (the main listener's while it's empty), then a box to ask for someone else's. */
@Composable
internal fun RestorePickParts(
    found: BeatsBackups, user: String, thisDevice: String, onUser: (String) -> Unit, onAgain: () -> Unit, onPick: (BeatsApi.KeptBackup) -> Unit,
) {
    Text("Pick one to bring everything back. You need its backup password.", style = TextStyles.Detail)
    SettingsCard(tag = "restoreBackups") {
        when (found) {
            BeatsBackups.Asking -> Hint("Asking Siansa Beats…")
            is BeatsBackups.Ready -> KeptBackupRows(
                found.kept, thisDevice, enabled = true,
                none = if (user.isBlank()) "No backups here yet." else "No backups of $user here.", onRestore = onPick,
            )
            else -> {
                Hint(restoreProblem(found, picking = true).orEmpty())
                ActionRow("Ask again", "Ask", "restoreAsk", onClick = onAgain)
            }
        }
    }
    var typed by rememberSaveable { mutableStateOf(user) }
    Text("Not yours? Enter your user name on your music server.", style = TextStyles.Detail, modifier = Modifier.padding(top = Space.Medium))
    Field("User name", typed, keyboard = KeyboardType.Text) { typed = it }
    OutlinedButton(
        onClick = { onUser(typed.trim()) }, enabled = typed.trim() != user, modifier = Modifier.focusRing().fillMaxWidth().testTag("restoreUser"),
    ) { Text("Show my backups") }
}

/** One of the restore's pages, framed as the setup's others. */
@Composable
private fun RestorePage(title: String, nav: NavController, content: @Composable ColumnScope.() -> Unit) {
    Screen(title = title, nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().aboveKeyboard()
                .verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(Space.Medium),
            content = content,
        )
    }
}

/**
 * Asks the Siansa Beats [typed] for its backups, and keeps its address and key once it answers with them, so a wrong
 * address leaves nothing behind. What's wrong in words, or null.
 */
private suspend fun keepBeatsForRestore(graph: AppGraph, typed: AppSettings): String? {
    val clean = try {
        graph.settings.clean(typed)
    } catch (e: AddressException) {
        return e.message
    }
    restoreProblem(beatsBackups(BeatsApi(graph.http) { clean }, clean.beatsUrl, ""))?.let { return it }
    graph.settings.save(graph.settings.current.copy(beatsUrl = clean.beatsUrl, beatsKey = clean.beatsKey))
    AppLog.i("Setup", "Siansa Beats set up for a restore: ${AppLog.redact(clean.beatsUrl)}")
    return null
}

/**
 * Why Siansa Beats' backups can't be shown at setup, in words; null when they can. [picking]: said on the page of the
 * backups, where the key isn't entered: it's a step back.
 */
internal fun restoreProblem(found: BeatsBackups, picking: Boolean = false): String? = when (found) {
    BeatsBackups.Asking, is BeatsBackups.Ready -> null
    BeatsBackups.NotSetUp -> "Enter Siansa Beats' address first."
    BeatsBackups.TooOld -> "This Siansa Beats can't keep backups yet. Update it to 1.0 or newer."
    is BeatsBackups.Failed ->
        if (!found.wantsKey) "Siansa Beats didn't answer: ${found.why}"
        else if (picking) "Siansa Beats wants a key. Go back and add this phone, or type its API key or password there."
        else "Siansa Beats wants a key. Add this phone above, or type its API key or password."
}
