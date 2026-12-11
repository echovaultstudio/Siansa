package app.siansa.ui

import androidx.compose.ui.platform.LocalContext

import app.siansa.scrobble.scrobblesFrom

import app.siansa.data.Users

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.FilterChip
import androidx.compose.ui.platform.testTag
import app.siansa.scrobble.SCROBBLE_PERCENTS
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.log.AppLog
import app.siansa.net.BeatsListens
import app.siansa.net.ListenBrainzApi
import app.siansa.net.beatsTakesListens
import app.siansa.scrobble.withListenServer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** The TV app's page adding it to Siansa Beats from a QR code (TvRoutes.BEATS_PAIR there, issue #1695). */
internal const val TV_BEATS_PAIR = "tv/beats-pair"

/** Where listens go: Navidrome, Last.fm and a ListenBrainz-compatible server such as Koito. */
@Composable
fun ScrobblingScreen(nav: NavController) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val settings by graph.settings.state.collectAsStateWithLifecycle()

    var lfmKey by remember { mutableStateOf(settings.lastFmApiKey) }
    var lfmSecret by remember { mutableStateOf(settings.lastFmSecret) }
    var lfmUser by remember { mutableStateOf(settings.lastFmUser) }
    var lfmPassword by remember { mutableStateOf("") }
    var lfmStatus by remember { mutableStateOf<String?>(null) }

    var lbUrl by remember { mutableStateOf(settings.listenBrainzUrl) }
    var lbToken by remember { mutableStateOf(settings.listenBrainzToken) }
    var lbStatus by remember { mutableStateOf<String?>(null) }

    fun result(set: (String) -> Unit, block: suspend () -> String) {
        set("Working…")
        scope.launch {
            set(
                try {
                    "✓ " + block()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AppLog.w("Scrobble", "Setup failed: ${e.message}")
                    "✗ " + (e.message ?: e.javaClass.simpleName)
                }
            )
        }
    }

    Screen(title = "Scrobbling", nav = nav) { padding ->
        Column(
            Modifier
                .padding(top = padding.calculateTopPadding())
                .fillMaxSize()
                .aboveKeyboard()
                .verticalScroll(rememberScrollState()).endBehindBars()
                .padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(SETTINGS_GROUP_GAP),
        ) {
            SettingsGroup("When a song counts") {
                ScrobblePercentChips(settings.scrobblePercent) { graph.settings.save(graph.settings.current.copy(scrobblePercent = it)) }
            }

            // The TV (issue #1695): Siansa Beats from a QR code, so nothing is typed with the remote.
            if (app.siansa.BuildConfig.TV_APP) {
                SettingsGroup("Siansa Beats on this TV", tag = "beats-on-tv") {
                    PageLink(
                        "Add this TV to Siansa Beats", "Scan a code with your phone: the TV gets a key of its own", "scrobbleBeatsQr",
                        value = if (settings.beatsKey.isNotBlank()) "Added" else null,
                    ) { nav.navigate(TV_BEATS_PAIR) }
                }
            }
            SettingsGroup("Where plays are sent", tag = "your-server") {
                SwitchRow(
                    "Your server",
                    "Keeps play counts and \"recently played\" there. If your server itself is linked to Last.fm or ListenBrainz, leave that one off below, or plays are counted twice.",
                    settings.scrobbleNavidrome, tag = "scrobbleServer",
                ) { graph.settings.save(graph.settings.current.copy(scrobbleNavidrome = it)) }
                // Siansa Beats' own listening history (0.29): offered once it's set up and says it takes listens.
                if (settings.beatsReady) {
                    if (settings.beatsTakesListens) {
                        val listener = BeatsListens.listener(settings)
                        SwitchRow(
                            "Siansa Beats",
                            "Keeps your listening history in Siansa Beats" + (if (listener.isNotBlank()) ", as $listener" else "") +
                                ": see it on its Listening page, and here in Time Machine and your month and year. Songs you skip are sent too, for its mixes. Siansa Beats can send your listens on to Last.fm; turn Last.fm off below then, or plays are counted twice.",
                            settings.scrobbleBeats, tag = "scrobbleBeats",
                        ) {
                            AppLog.i("Scrobble", "Scrobble to Siansa Beats: " + if (it) "on" else "off")
                            graph.settings.save(graph.settings.current.copy(scrobbleBeats = it))
                        }
                    } else {
                        Hint("Update Siansa Beats to 0.29 or newer to keep your listening history there.")
                    }
                }
                // Per user (issue #356): songs from a user switched off here aren't scrobbled anywhere.
                val context = LocalContext.current
                val users = remember { Users.all(context) }
                if (users.size > 1) {
                    PickSeveral(
                        "Users whose plays are sent", users.filter { scrobblesFrom(it.id, settings.scrobbleOffUsers) }.map { it.id }.toSet(), users.map { it.id }, "scrobbleUsers",
                        { id -> users.first { it.id == id }.let { it.label + if (it.id == Users.active) " (you)" else "" } },
                        hint = "Leave a user out and songs from their library aren't sent anywhere, while you listen as you.",
                        optionTag = { "$it" },
                    ) { id, scrobble ->
                        val off = graph.settings.current.scrobbleOffUsers.let { if (scrobble) it - id else it + id }
                        AppLog.i("Scrobble", "Songs from user ${id + 1}: " + if (scrobble) "scrobbled" else "not scrobbled")
                        graph.settings.save(graph.settings.current.copy(scrobbleOffUsers = off))
                    }
                }
            }

            SettingsGroup("Last.fm") {
                SwitchRow(
                    "Scrobble to Last.fm", "Hearts are sent to Last.fm as loved tracks.",
                    settings.lastFmEnabled, tag = "scrobbleLastFm",
                ) { graph.settings.save(graph.settings.current.copy(lastFmEnabled = it)) }
                Hint("Uses your own Last.fm API account: create one at last.fm/api/account/create and copy the API key and shared secret here.")
                // A key, so hidden like the secret (issue #957).
                Secret("API key", lfmKey) { lfmKey = it }
                Secret("Shared secret", lfmSecret) { lfmSecret = it }
                Field("Last.fm username", lfmUser) { lfmUser = it }
                Secret("Last.fm password (used once to sign in, not stored)", lfmPassword) { lfmPassword = it }
                val signedIn = settings.lastFmSession.isNotBlank()
                ActionRow(
                    if (signedIn) "Signed in as ${settings.lastFmUser}" else "Sign in to Last.fm", if (signedIn) "Again" else "Sign in", "lastFmSignIn",
                    kind = ActionKind.SAVES, result = lfmStatus,
                ) {
                    result({ lfmStatus = it }) {
                        val session = graph.lastFm.mobileSession(lfmKey.trim(), lfmSecret.trim(), lfmUser.trim(), lfmPassword)
                        graph.settings.save(
                            graph.settings.current.copy(
                                lastFmEnabled = true,
                                lastFmApiKey = lfmKey.trim(),
                                lastFmSecret = lfmSecret.trim(),
                                lastFmUser = lfmUser.trim(),
                                lastFmSession = session,
                            )
                        )
                        lfmPassword = ""
                        "Signed in as ${lfmUser.trim()}"
                    }
                }
                if (signedIn) {
                    ActionRow("Sign out of Last.fm", "Sign out", "lastFmSignOut", kind = ActionKind.REMOVES) {
                        graph.settings.save(graph.settings.current.copy(lastFmSession = "", lastFmEnabled = false))
                        lfmStatus = "Signed out"
                    }
                }
            }

            SettingsGroup("ListenBrainz / Koito", tag = "listenbrainz") {
                SwitchRow(
                    "Send listens",
                    if (settings.listenBrainzReady) "To " + ListenBrainzApi.apiRoot(settings.listenBrainzUrl).removePrefix("https://").removeSuffix("/") else "Once the address and key below are saved.",
                    settings.listenBrainzEnabled, tag = "scrobbleListenBrainz",
                ) {
                    AppLog.i("Scrobble", "Send listens to ListenBrainz / Koito: " + if (it) "on" else "off")
                    graph.settings.save(graph.settings.current.copy(listenBrainzEnabled = it))
                }
                Hint("For Koito, enter its address (e.g. https://koito.example.com) and an API key from Koito's settings → API Keys. Leave the address empty for listenbrainz.org.")
                Field("Server address", lbUrl, placeholder = "https://koito.example.com") { lbUrl = it }
                Secret("Token / API key", lbToken) { lbToken = it }
                val testListenBrainz = {
                    result({ lbStatus = it }) {
                        // An emptied token takes the server away, without asking it anything (the owner, 11 Nov: emptying
                        // the fields answered "HTTP 400" and nothing could be removed).
                        if (lbToken.isBlank()) {
                            graph.settings.save(graph.settings.current.withListenServer("", ""))
                            lbUrl = ""
                            AppLog.i("Scrobble", "ListenBrainz / Koito removed: nothing is sent there")
                            return@result "Removed: nothing is sent there"
                        }
                        val message = graph.listenBrainz.validate(lbUrl, lbToken.trim())
                        val saved = graph.settings.current.withListenServer(lbUrl, lbToken)
                        graph.settings.save(saved)
                        // Saving doesn't switch sending back on once it was switched off.
                        if (saved.listenBrainzEnabled) "$message · sending to ${ListenBrainzApi.apiRoot(lbUrl)}"
                        else "$message · saved, and Send listens is off"
                    }
                }
                ActionRow("Test and save", "Save", "listenBrainzSave", kind = ActionKind.SAVES, result = lbStatus) { testListenBrainz() }
                if (settings.listenBrainzToken.isNotBlank()) {
                    ActionRow("Remove this server", "Remove", "listenBrainzRemove", hint = "Nothing is sent there any more.", kind = ActionKind.REMOVES) {
                        graph.settings.save(graph.settings.current.withListenServer("", ""))
                        lbUrl = ""
                        lbToken = ""
                        lbStatus = "✓ Removed: nothing is sent there"
                        AppLog.i("Scrobble", "ListenBrainz / Koito removed: nothing is sent there")
                    }
                }
            }

            // Your listening's Time Machine (issue #780): its option was only on its own page; it stays there too.
            // The TV has no Time Machine (the owner, 12 Nov), so nothing to set.
            if (!app.siansa.BuildConfig.TV_APP) {
                SettingsGroup("Time Machine") {
                    SwitchRow(
                        "Show songs not in your library", "Songs you played back then that aren't in your library now are listed too, marked, so you can find them again.",
                        settings.timeMachineMissing, tag = "timeMachineMissing",
                    ) { graph.settings.setTimeMachineMissing(it) }
                }
            }
        }
    }
}

@Composable
private fun Status(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = if (text.startsWith("✗")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Field(label: String, value: String, placeholder: String? = null, onChange: (String) -> Unit) {
    if (app.siansa.BuildConfig.TV_APP) {
        TvTextBox(value, onChange, label, Modifier.fillMaxWidth(), placeholder = placeholder, kind = TvTextKind.ADDRESS)
        return
    }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = { if (placeholder != null) Text(placeholder) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Secret(label: String, value: String, onChange: (String) -> Unit) {
    if (app.siansa.BuildConfig.TV_APP) {
        TvTextBox(value, onChange, label, Modifier.fillMaxWidth(), kind = TvTextKind.SECRET)
        return
    }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** "25%" … "90%": how much of a song must be heard before it's sent (issue #270). */
@Composable
internal fun ScrobblePercentChips(selected: Int, onPick: (Int) -> Unit) {
    PickOne(
        "Played at least", selected, SCROBBLE_PERCENTS, "scrobblePercent", { "$it%" },
        hint = "A song is sent once this much of it has played, or four minutes, whichever comes first. Songs under 30 seconds never count. Listens made offline are sent later.",
        optionTag = { "$it" }, onPick = onPick,
    )
}
