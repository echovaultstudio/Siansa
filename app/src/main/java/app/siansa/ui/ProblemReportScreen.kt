package app.siansa.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.log.AppLog
import app.siansa.log.LogCleaner
import app.siansa.log.MyReports
import app.siansa.log.Report
import app.siansa.log.ReportKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.concurrent.TimeUnit

/** Where a report is: being written, on its way, sent, or failed (issue #414). */
private sealed interface Sending {
    data object Idle : Sending
    data object Busy : Sending
    data class Sent(val result: Report.Result, val answers: Answers) : Sending
    data class Failed(val why: String) : Sending
}

/** How its sender hears of answers: not at all, by email, by email and with a forum account to come, or as their own post. */
internal enum class Answers { NONE, EMAIL, ACCOUNT_ASKED, CONNECTED }

/** Where a sent report can be followed: its topic on the forum, or its issue on GitHub, on the phone and the TV alike. */
internal fun reportFollowUp(issue: Int?, topic: String? = null, answers: Answers = Answers.NONE): String = when {
    topic != null -> "It's on the Siansa forum: ${Report.shortTopic(topic)}. " +
        when (answers) {
            Answers.NONE -> "Sign up there to follow it and join in."
            Answers.EMAIL -> "You'll get an email when someone answers. To write back, sign up there."
            Answers.ACCOUNT_ASKED -> "We've emailed you a link to your forum account. Open it, and what you send is yours there."
            Answers.CONNECTED -> "It's posted under your name there, and you'll get an email when someone answers."
        }
    issue != null -> "It's issue #$issue in the Siansa repository on GitHub, where you can follow it."
    else -> "You'll see what becomes of it under Your reports, and on Home when it's done."
}

/** What the report page holds: what it is, its words, and where it is. */
internal data class ReportForm(
    val kind: ReportKind,
    val happened: String,
    val expected: String,
    val logging: Boolean,
    val repeated: Boolean,
    val name: String = "",
    val email: String = "",
    val account: Boolean = false,
    /** The address of the forum account this phone is connected to; empty without one. */
    val connected: String = "",
    /** Whether a cleaned copy of a bug's log ([LogCleaner]) goes to the error tracker too. */
    val shareLog: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val ready: Boolean = true,
) {
    /** What's written here is posted as that account's: only with its own address. */
    val isConnected: Boolean get() = connected.isNotEmpty() && email.trim().equals(connected, ignoreCase = true)

    val answers: Answers
        get() = when {
            email.isBlank() -> Answers.NONE
            isConnected -> Answers.CONNECTED
            account -> Answers.ACCOUNT_ASKED
            else -> Answers.EMAIL
        }
}

/** What the report page's controls do. */
internal class ReportActions(
    val onKind: (ReportKind) -> Unit = {},
    val onHappened: (String) -> Unit = {},
    val onExpected: (String) -> Unit = {},
    val onLogging: (Boolean) -> Unit = {},
    val onRepeated: (Boolean) -> Unit = {},
    val onName: (String) -> Unit = {},
    val onEmail: (String) -> Unit = {},
    val onAccount: (Boolean) -> Unit = {},
    val onShareLog: (Boolean) -> Unit = {},
    val onSend: () -> Unit = {},
)

/**
 * Sends [form] and says how it went. A bug's log goes along as a ZIP; anything else has an empty body. The ZIP holds
 * [cleaner]'s copy for the error tracker only when they switched that on.
 */
private fun sendReport(http: OkHttpClient, form: ReportForm, source: String, cache: File, key: String, cleaner: () -> LogCleaner): Sending = runCatching {
    val zip = "application/zip".toMediaType()
    val archive = if (form.kind.needsLog) AppLog.exportArchive(File(cache, "logs/siansa-report.zip"), if (form.shareLog) cleaner() else null) else null
    val request = Request.Builder()
        .url(Report.URL)
        .header("X-Report", Report.header(form.happened, form.expected, AppLog.about, source, form.kind, form.name, form.email, account = form.answers == Answers.ACCOUNT_ASKED))
        .header(MyReports.HEADER, key)
        .post(archive?.asRequestBody(zip) ?: ByteArray(0).toRequestBody(zip))
        .build()
    val client = http.newBuilder().callTimeout(5, TimeUnit.MINUTES).writeTimeout(2, TimeUnit.MINUTES).build()
    client.newCall(request).execute().use { response ->
        val body = response.body?.string().orEmpty()
        archive?.delete()
        if (response.isSuccessful) {
            Report.parse(body)?.let { Sending.Sent(it, form.answers) } ?: Sending.Failed("The server's answer wasn't understood.")
        } else {
            AppLog.w("Report", "Report refused: HTTP ${response.code}")
            Sending.Failed(Report.failure(response.code))
        }
    }
}.getOrElse { e ->
    AppLog.w("Report", "Report not sent", e)
    Sending.Failed("It couldn't be sent. Check your connection and try again.")
}

/**
 * Report or suggest: a bug, a feature request or feedback to the Siansa team. A bug takes two short answers and the whole
 * log, kept private on the Siansa server; the others are words alone. The words are posted where they can be answered.
 */
@Composable
fun ProblemReportScreen(nav: NavController) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var kind by rememberSaveable { mutableStateOf(ReportKind.BUG) }
    // One set of words for every kind: picking another keeps what's typed.
    var happened by rememberSaveable { mutableStateOf("") }
    var expected by rememberSaveable { mutableStateOf("") }
    var repeated by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf(graph.myReports.name) }
    var email by rememberSaveable { mutableStateOf(graph.myReports.email) }
    var account by rememberSaveable { mutableStateOf(graph.myReports.wantsAccount) }
    val connected by graph.myReports.account.collectAsStateWithLifecycle()
    // The account is connected from an email, so the app only hears of it by asking.
    LifecycleResumeEffect(Unit) {
        val asking = scope.launch { graph.myReports.refresh() }
        onPauseOrDispose { asking.cancel() }
    }
    // Asked with every report, never remembered.
    var shareLog by rememberSaveable { mutableStateOf(false) }
    var sending by remember { mutableStateOf<Sending>(Sending.Idle) }
    val logBytes = AppLog.sizeBytes()
    val problem = Report.problem(happened, expected, settings.logging, logBytes, repeated, kind, email)
    val state = sending
    val form = ReportForm(
        kind, happened, expected, settings.logging, repeated, name, email, account, connected, shareLog,
        busy = state is Sending.Busy, error = (state as? Sending.Failed)?.why, ready = problem == null,
    )

    fun send() {
        sending = Sending.Busy
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                graph.myReports.sending(form.name, form.email, form.account) { key ->
                    sendReport(graph.http, form, settings.sourceKind.name, context.cacheDir, key) {
                        LogCleaner.of(context, LogCleaner.private(settings) + form.name + form.email)
                    }
                }
            }
            if (result is Sending.Sent) graph.myReports.sent()
            sending = result
            (result as? Sending.Sent)?.let { AppLog.i("Report", "Report sent (${form.kind.wire}, id ${it.result.id}, issue ${it.result.issue})") }
        }
    }

    Screen(title = "Report or suggest", nav = nav) { padding ->
        Column(
            // Ends above the keyboard, so the box being typed in scrolls into view (beta testers #10).
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().aboveKeyboard()
                .pageScroll()
                .padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(Space.Medium),
        ) {
            if (state is Sending.Sent) {
                ReportSent(kind, state, nav)
            } else {
                ReportBody(
                    form,
                    ReportActions(
                        // A report on its way stays what it is.
                        onKind = { if (sending !is Sending.Busy) { kind = it; sending = Sending.Idle } },
                        onHappened = { happened = it.take(Report.MAX_TEXT) },
                        onExpected = { expected = it.take(Report.MAX_TEXT) },
                        onLogging = { on ->
                            graph.settings.setLogging(on)
                            AppLog.setEnabled(on)
                        },
                        onRepeated = { repeated = it },
                        onName = { name = it.take(MyReports.MAX_NAME) },
                        onEmail = { email = it },  // never cut: a shorter address could be somebody else's
                        onAccount = { account = it },
                        onShareLog = { shareLog = it },
                        onSend = ::send,
                    ),
                )
                // A bug's log comes first: what's missing there shows straight away; the words once some are typed.
                val logMissing = kind.needsLog && (!settings.logging || logBytes <= 0)
                problem?.let { if (logMissing || happened.isNotEmpty() || expected.isNotEmpty()) Hint(it) }
            }
        }
    }
}

/** The page once a report is in: its id, and where to follow it. */
@Composable
private fun ReportSent(kind: ReportKind, sent: Sending.Sent, nav: NavController) {
    val context = LocalContext.current
    Text("Thank you", style = TextStyles.Title)
    val result = sent.result
    Hint("${kind.thanks} (id ${result.id}). " + reportFollowUp(result.issue, result.topic, sent.answers))
    // A TV usually has no web browser to open it in (issue #860).
    (result.topic ?: result.url)?.takeIf { !app.siansa.BuildConfig.TV_APP }?.let { url ->
        OutlinedButton(modifier = Modifier.focusRing(), onClick = {
            openInBrowser(context, url)
        }) { Text(if (result.topic != null) "Open it on the forum" else "Open the issue") }
    }
    if (result.issue == null && result.topic == null) {
        OutlinedButton(onClick = { nav.navigate("settings/my-reports") }, modifier = Modifier.focusRing()) { Text("Your reports") }
    }
    OutlinedButton(onClick = { nav.back() }, modifier = Modifier.tvFocusGroup().focusRing()) { Text("Done") }
}

/** The report form itself, without the page around it (so spacing can be checked on its own). */
@Composable
internal fun ReportBody(form: ReportForm, actions: ReportActions) {
    val kind = form.kind
    Column(verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
        PickOne(null, kind, ReportKind.entries, "reportKind", { it.label }, optionTag = { it.wire }, onPick = actions.onKind)
        if (kind.needsLog) {
            // Before the words (#567): a bug always carries the log, and one that shows the problem a few times.
            Text(
                "Before you send: turn on debug logs, then make the problem happen a few times. The log goes with a bug " +
                    "report, so we can see exactly what went wrong.",
                style = TextStyles.Detail,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.testTag("report-steps"),
            )
            SwitchRow("Debug logs", form.logging, onChange = actions.onLogging)
        }
        Hint(reportPrivacy(kind))
        ReportField(form.happened, actions.onHappened, kind.first, "report-happened", lines = if (kind.second == null) 5 else 3)
        kind.second?.let { ReportField(form.expected, actions.onExpected, it, "report-expected", lines = 2) }
        WhoField(form.name, actions.onName, "Your name (optional)", "Only the Siansa team sees it", "report-name")
        WhoField(
            form.email, actions.onEmail, "Your email (optional)",
            "So we can ask you about it. You get an email when someone answers on the forum. It's never shown there.",
            "report-email", KeyboardType.Email,
        )
        if (form.isConnected) {
            Hint("Your forum account is connected: this is posted under your name there.", Modifier.testTag("report-connected"))
        } else if (form.email.isNotBlank()) {
            SwitchRow(
                "Use a forum account", "To write back. We email you a link to make one, or to connect the one you have.",
                form.account, tag = "report-account", onChange = actions.onAccount,
            )
        }
        if (kind.needsLog) {
            ShareLogRow(form.shareLog, actions.onShareLog)
            RepeatedRow(form, actions.onRepeated)
        }
        form.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = TextStyles.Detail) }
        Row(Modifier.tvFocusGroup(), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = actions.onSend, enabled = form.ready && !form.busy, modifier = Modifier.focusRing().testTag("report-send")) { Text(kind.send) }
            if (form.busy) {
                Spacer(Modifier.width(Space.Medium))
                CircularProgressIndicator(Modifier.size(Space.Section))
                Spacer(Modifier.width(Space.Small))
                Text("Sending…", style = TextStyles.Detail)
            }
        }
    }
}

/** What becomes of what's sent: who sees the words, that a bug's log stays private, and that nothing else has a log. */
internal fun reportPrivacy(kind: ReportKind): String =
    (if (kind == ReportKind.BUG) "What you write is posted on GitHub and on the Siansa forum" else "What you write is posted on the Siansa forum") +
        ", where anyone can read it, with the app and Android version, your device's model and your kind of music server. " +
        "The name and email you type here aren't. " +
        "A random ID goes to the Siansa team with it, so we can tell you when it's done. " +
        if (kind.needsLog) {
            "The log stays private: it holds your server's address and what you played, with passwords, tokens and API keys removed, and may be read with AI tools."
        } else {
            "No log is sent."
        }

/** Who it's from, if they want to say: a line with what it's for ([why]) under it. */
@Composable
private fun WhoField(text: String, onText: (String) -> Unit, label: String, why: String, tag: String, keyboard: KeyboardType = KeyboardType.Text) {
    if (app.siansa.BuildConfig.TV_APP) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            TvTextBox(text, onText, label, Modifier.fillMaxWidth(), kind = if (keyboard == KeyboardType.Email) TvTextKind.EMAIL else TvTextKind.TEXT)
            Hint(why)
        }
    } else {
        OutlinedTextField(
            text, onText,
            label = { Text(label) },
            singleLine = true,
            supportingText = { Text(why) },
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            modifier = Modifier.fillMaxWidth().testTag(tag),
            shape = FieldShape.Line,
        )
    }
}

/** One of the report's questions, with how much of its room is used. */
@Composable
private fun ReportField(text: String, onText: (String) -> Unit, question: String, tag: String, lines: Int) {
    val used = "${text.length} / ${Report.MAX_TEXT}"
    if (app.siansa.BuildConfig.TV_APP) {
        // On the TV, Android's own text box, which a phone's keyboard can type and paste into (issue #860).
        TvTextBox(text, onText, "$question ($used)", Modifier.fillMaxWidth(), kind = TvTextKind.LONG_TEXT)
    } else {
        OutlinedTextField(
            text, onText,
            label = { Text(question) },
            minLines = lines, maxLines = lines + 3,
            supportingText = { Text(used) },
            modifier = Modifier.fillMaxWidth().testTag(tag),
            shape = FieldShape.Block,
        )
    }
}

/** The switch that lets a cleaned copy of the log ([LogCleaner]) go to the error tracker. */
@Composable
internal fun ShareLogRow(on: Boolean, onShareLog: (Boolean) -> Unit) {
    SwitchRow(
        "Add the log to our error tracker",
        "It helps us find the problem faster. Only a copy goes there, without addresses, names, song titles and searches, and it's deleted after 30 days.",
        on, tag = "report-share-log", onChange = onShareLog,
    )
}

/** The switch that says the problem was made to happen again with the log on. */
@Composable
private fun RepeatedRow(form: ReportForm, onRepeated: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = form.repeated, enabled = form.logging, role = Role.Switch, onValueChange = onRepeated)
            .focusRing(MaterialTheme.shapes.small).testTag("report-repeated"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("I made the problem happen a few times with debug logs on", style = TextStyles.Detail, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(Space.Small))
        SiansaSwitch(checked = form.repeated, onCheckedChange = null, enabled = form.logging)
    }
}
