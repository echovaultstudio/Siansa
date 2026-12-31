package app.siansa.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.BuildConfig
import app.siansa.log.MyReport
import app.siansa.log.ReportStatus
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** Your reports (Settings › Help): what was sent from this phone and what became of it. Opening it is having seen the news. */
@Composable
fun MyReportsScreen(nav: NavController) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reports by graph.myReports.list.collectAsStateWithLifecycle()
    var state by remember { mutableStateOf(MyReportsState.ASKING) }
    var deleting by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val answered = graph.myReports.refresh()
        // Deleting may have begun in the meantime: what became of that stays on the page.
        if (state == MyReportsState.ASKING) state = if (answered) MyReportsState.IDLE else MyReportsState.NO_ANSWER
        graph.myReports.seen(graph.myReports.list.value)
    }
    Screen(title = "Your reports", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().pageScroll().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(SETTINGS_GROUP_GAP),
        ) {
            MyReportsBody(
                reports, state, canDelete = graph.myReports.anySent,
                onOpen = { url -> openInBrowser(context, url) },
                onDelete = { deleting = true },
            )
        }
    }
    if (deleting) {
        ConfirmDelete(onDismiss = { deleting = false }) {
            deleting = false
            state = MyReportsState.DELETING
            scope.launch { state = if (graph.myReports.deleteAll()) MyReportsState.IDLE else MyReportsState.NOT_DELETED }
        }
    }
}

/** Asked first: it can't be undone, and what's already public stays there. */
@Composable
private fun ConfirmDelete(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete my reports?") },
        text = { Text("Everything you sent is deleted from Siansa's server, and we can't tell you what becomes of it any more. What was already posted on the forum or on GitHub stays there.") },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Delete") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** What the page is doing, or what didn't work. */
internal enum class MyReportsState { ASKING, IDLE, NO_ANSWER, DELETING, NOT_DELETED }

/** The list and its delete button ([canDelete]: something was sent from here), without the page around them (so they can be drawn and measured on their own). */
@Composable
internal fun MyReportsBody(reports: List<MyReport>, state: MyReportsState, canDelete: Boolean = true, installed: String = BuildConfig.VERSION_NAME, onOpen: (String) -> Unit = {}, onDelete: () -> Unit = {}) {
    if (state == MyReportsState.NO_ANSWER) Hint("Siansa's server didn't answer, so the newest may be missing here.")
    if (reports.isEmpty()) {
        // Without an answer nobody knows whether there are any.
        if (state == MyReportsState.ASKING) Hint("Looking for your reports…")
        else if (state != MyReportsState.NO_ANSWER) Hint("Nothing here yet. What you send with Report or suggest shows here, with what became of it.")
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
            reports.forEach { ReportCard(it, installed, onOpen) }
        }
    }
    // Also while the list can't be loaded: deleting may still work.
    if (!canDelete) return
    SettingsGroup("Delete") {
        ActionRow(
            "Delete my reports", "Delete", "deleteReports", kind = ActionKind.REMOVES, enabled = state != MyReportsState.DELETING,
            hint = "Deletes everything you sent from Siansa's server, with its logs.",
            result = if (state == MyReportsState.NOT_DELETED) "✗ It didn't work. Check your connection and try again." else null,
            onClick = onDelete,
        )
    }
}

@Composable
private fun ReportCard(report: MyReport, installed: String, onOpen: (String) -> Unit) {
    SettingsCard(tag = "myReport") {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                if (report.status == ReportStatus.FIXED) Icon(NoticeTone.DONE.icon, null, Modifier.size(IconSize.Small), tint = noticeColour(NoticeTone.DONE))
                Text(report.statusLine(installed), style = TextStyles.Heading, fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("myReport-status"))
            }
            Text(report.text, style = TextStyles.Detail, maxLines = REPORT_LINES, overflow = TextOverflow.Ellipsis)
            if (report.note.isNotEmpty()) Text("From Siansa: ${report.note}", style = TextStyles.Detail, fontWeight = FontWeight.Medium)
            Hint("${report.kind?.label ?: "Report"}, ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(report.time))} (id ${report.id})")
        }
        // A TV usually has no web browser to open it in (issue #860).
        report.topic?.takeIf { !BuildConfig.TV_APP }?.let { topic ->
            PageLink("Open it on the forum", null, "myReport-topic", leaves = true) { onOpen(topic) }
        }
        report.url?.takeIf { !BuildConfig.TV_APP }?.let { url ->
            PageLink("Follow it on GitHub", null, "myReport-issue", leaves = true) { onOpen(url) }
        }
    }
}

/** How much of a long report shows. */
private const val REPORT_LINES = 4
