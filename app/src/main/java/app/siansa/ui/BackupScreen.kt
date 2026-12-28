package app.siansa.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.navigation.NavController
import app.siansa.data.BackupException
import app.siansa.data.Backups
import app.siansa.log.AppLog
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Save and restore a backup of your settings and on-phone data: to a file by hand, or to Siansa Beats as often as you choose. */
@Composable
fun BackupScreen(nav: NavController) {
    val context = LocalContext.current
    val backups = remember { Backups(context) }
    val scope = rememberCoroutineScope()
    val snack = LocalSnack.current
    var busy by remember { mutableStateOf(false) }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    // Re-reads the backup to Siansa Beats' state after a change.
    var refresh by remember { mutableIntStateOf(0) }
    // Backups on Siansa Beats (issue #1735): what it can do and has, asked when the page opens and after a change.
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val listener = app.siansa.net.BeatsListens.listener(settings)
    var onBeats by remember { mutableStateOf<BeatsBackups>(BeatsBackups.Asking) }
    var newPassword by remember { mutableStateOf("") }
    var newPasswordAgain by remember { mutableStateOf("") }
    // While a restore works (issue #1744): what it's at, shown over the page until Siansa starts again.
    var restoring by remember { mutableStateOf<RestoreStep?>(null) }
    var restoreKept by remember { mutableStateOf<app.siansa.net.BeatsApi.KeptBackup?>(null) }
    // Battery optimisation on for Siansa (Android's default): read again each time the page is back on screen, so the
    // note goes once it's turned off in Android's settings.
    val shown by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val batteryLimited = remember(shown.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) { batteryOptimised(context) }
    androidx.compose.runtime.LaunchedEffect(settings.beatsUrl, settings.beatsKey, listener, refresh) {
        onBeats = beatsBackups(graph.beats, settings.beatsUrl, listener)
    }
    suspend fun sendToBeats(): Boolean = backups.backUpToBeats { locked, device, name, version ->
        graph.beats.keepBackup(listener, device, "phone", name, version, locked)
    }

    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val result = runCatching { backups.saveTo(uri) }
            result.exceptionOrNull()?.let { AppLog.w("Backup", "Saving a backup failed: ${it.message}") }
            busy = false
            snack.showSnackbar(if (result.isSuccess) "Backup saved" else "Couldn't save the backup")
        }
    }
    val opener = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) restoreUri = uri
    }
    Screen(title = "Backup", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(SETTINGS_GROUP_GAP),
        ) {
            SettingsGroup("Backup file", tag = "backup-file", info = BACKUP_FILE_INFO) {
                ActionRow("Save a backup", "Save", "backupSave", hint = "To a file you choose", kind = ActionKind.SAVES, enabled = !busy) { saver.launch("siansa-backup-${stamp()}.json") }
                ActionRow("Restore a backup", "Restore", "backupRestore", hint = "Replaces what's on this phone, then Siansa restarts", enabled = !busy) {
                    opener.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
                }
            }

            // On Siansa Beats (issue #1735): locked with a backup password, with the passwords and keys in it.
            SettingsGroup("Siansa Beats", tag = "beats-backup", info = BEATS_BACKUP_INFO) {
                when (val state = onBeats) {
                    BeatsBackups.Asking -> Hint("Asking Siansa Beats…")
                    BeatsBackups.NotSetUp -> Hint("Siansa Beats can keep your backups, with your passwords and keys in them. Set it up under Settings › Services first.")
                    BeatsBackups.TooOld -> Hint("This Siansa Beats can't keep backups yet. Update it to 1.0 or newer.")
                    is BeatsBackups.Failed -> {
                        Hint("Siansa Beats didn't answer: ${state.why}")
                        ActionRow("Ask again", "Ask", "beatsBackupAsk", enabled = !busy) { refresh++ }
                    }
                    is BeatsBackups.Ready -> {
                        val on = remember(refresh) { backups.beatsOn }
                        // Android's battery saving can stop a backup in the night: a small note while it's on for Siansa.
                        if (on && batteryLimited) BatteryNotice()
                        // When it runs (issue #1744): how often, around which time, only while charging. Set before or after it's on.
                        var plan by remember(refresh) { mutableStateOf(backups.plan) }
                        fun change(next: app.siansa.data.BackupPlan) {
                            plan = next
                            backups.setPlan(next)
                        }
                        BackupPlanRows(plan, ::change)
                        if (!on) {
                            SecretField("Backup password", newPassword) { newPassword = it }
                            // Twice: one typed wrong would lock every backup with a password nobody knows.
                            SecretField("The same again", newPasswordAgain) { newPasswordAgain = it }
                            Hint("${app.siansa.data.BackupLock.SHORTEST} characters or more. Keep it somewhere safe: a forgotten backup password can't be reset, and its backups can't be opened.")
                            val differ = newPasswordAgain.isNotEmpty() && newPassword != newPasswordAgain
                            ActionRow(
                                "Back up to Siansa Beats", "Turn on", "beatsBackupOn", hint = if (differ) "The two aren't the same" else "The first backup is sent now",
                                enabled = !busy && newPassword.length >= app.siansa.data.BackupLock.SHORTEST && newPassword == newPasswordAgain,
                            ) {
                                backups.setBeats(newPassword)
                                newPassword = ""
                                newPasswordAgain = ""
                                busy = true
                                scope.launch {
                                    val sent = sendToBeats()
                                    busy = false
                                    refresh++
                                    snack.showSnackbar(if (sent) "Backups on. The first one is on Siansa Beats." else "Couldn't send the backup to Siansa Beats")
                                }
                            }
                        } else {
                            val lastAt = remember(refresh) { backups.beatsLastAt }
                            val lastError = remember(refresh) { backups.beatsLastError }
                            val last = if (lastAt > 0) "Last backup " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(lastAt)) else "No backup yet"
                            ActionRow("Back up now", "Back up", "beatsBackupNow", hint = last, enabled = !busy, result = lastError?.let { "✗ Last try failed: $it" }) {
                                busy = true
                                scope.launch {
                                    val sent = sendToBeats()
                                    busy = false
                                    refresh++
                                    snack.showSnackbar(if (sent) "Backup sent to Siansa Beats" else "Couldn't send the backup to Siansa Beats")
                                }
                            }
                            ActionRow("Stop backing up to Siansa Beats", "Turn off", "beatsBackupOff", kind = ActionKind.REMOVES, enabled = !busy) {
                                backups.setBeats(null)
                                refresh++
                            }
                        }
                        // What Siansa Beats has, this phone's and other devices': any of them restores here.
                        KeptBackupRows(state.kept, backups.deviceId, enabled = !busy) { restoreKept = it }
                    }
                }
            }
        }
    }

    restoring?.let { RestoringOverlay(it) }

    restoreKept?.let { kept ->
        RestoreKeptDialog(
            kept, backups, listener, known = remember(refresh) { backups.beatsPassword() },
            what = "Your current settings, vibes, mixes and history are replaced by the backup's, and its passwords and keys come back with it.",
        ) { say ->
            restoreKept = null
            if (say != null) scope.launch { snack.showSnackbar(say) }
        }
    }

    restoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { restoreUri = null },
            title = { Text("Restore this backup?") },
            text = { Text("Your current settings, vibes, mixes and history are replaced by the backup's. Siansa then restarts.") },
            confirmButton = {
                TextButton(onClick = {
                    restoreUri = null
                    busy = true
                    scope.launch {
                        try {
                            restoreSteps({ restoring = it }) { backups.restoreFrom(uri) }
                            if (!restartAfterRestore(context)) {
                                restoring = null
                                busy = false
                                snack.showSnackbar("Restored. Close Siansa and open it again to use it.")
                            }
                        } catch (e: BackupException) {
                            busy = false
                            restoring = null
                            snack.showSnackbar(e.message ?: "Couldn't restore the backup")
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            AppLog.w("Backup", "Restoring a backup failed: ${e.message}")
                            busy = false
                            restoring = null
                            snack.showSnackbar("Couldn't restore the backup")
                        }
                    }
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { restoreUri = null }) { Text("Cancel") } },
        )
    }
}

/** The Backup file group's notes, behind its "i". */
internal const val BACKUP_FILE_INFO =
    "A backup holds your settings, vibes, mixes, play history and layout. Passwords, tokens and API keys are never in a file: " +
        "enter them again under Settings › Your server and Settings › Services after restoring.\n\n" +
        "The ones on this phone stay where the backup has the same address. Where it has another, sign in again, so a password never goes to a " +
        "server you didn't choose. AudioMuse-AI stays as it's set up on this phone."

/** The Siansa Beats group's notes, behind its "i". */
internal const val BEATS_BACKUP_INFO =
    "Siansa sends a backup to Siansa Beats as often as you choose, and it keeps the last 7 of this phone. Unlike a backup file, it holds your " +
        "passwords, tokens and API keys too. It's locked on this phone with your backup password before it leaves, so Siansa Beats can't read it.\n\n" +
        "Turning it off leaves the backups it has on Siansa Beats; remove them on Siansa Beats' page. Turn it on again to set a new password."

/** Whether Android's battery optimisation is on for Siansa, which can hold back a backup set for the night. */
internal fun batteryOptimised(context: Context): Boolean =
    context.getSystemService(android.os.PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == false

/** A small note with a link: how to keep the phone's battery saving from stopping backups. */
@Composable
internal fun BatteryNotice() {
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    PageLink("Backups may not run on time", "Battery saving can stop them. How to let Siansa run", "beatsBackupBattery", leaves = true) {
        runCatching { uri.openUri(AboutLinks.DONT_KILL) }.onFailure { AppLog.w("Backup", "Couldn't open dontkillmyapp.com: ${it.message}") }
    }
}

/**
 * Bringing one backup back from Siansa Beats: where it is ([step]; null before it starts and once it stops) and why it
 * stopped ([problem]). [known] is the backup password this phone has, or empty; the rest is done from outside.
 */
internal class KeptRestore(
    private val known: String, private val fetch: suspend () -> ByteArray, private val putBack: suspend (opened: String) -> Unit, private val restart: () -> Boolean,
) {
    var step by mutableStateOf<RestoreStep?>(null)
        private set
    var problem by mutableStateOf<String?>(null)
        private set

    /** The password has to be typed: this phone has none, or the one it has didn't open this backup. */
    var asks by mutableStateOf(known.isEmpty())
        private set

    /**
     * Fetches it, opens it with [typed] where it [asks], and puts it back; then Siansa starts again, or [onDone] is told
     * that it couldn't by itself.
     */
    suspend fun run(typed: String, onDone: (say: String) -> Unit) {
        if (step != null) return  // tapped twice
        step = RestoreStep.FETCHING
        problem = null
        try {
            val locked = fetch()
            step = RestoreStep.OPENING
            // Opened first and once (it takes about a second), so a wrong password is said in the dialog and nothing
            // is changed.
            val opened = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                app.siansa.data.BackupLock.unlock(locked, if (asks) typed else known)
            }
            restoreSteps({ step = it }) { putBack(opened) }
            if (!restart()) onDone("Restored. Close Siansa and open it again to use it.")
        } catch (e: BackupException) {
            step = null
            problem = e.message ?: "Couldn't restore the backup"
            // Only then, not after a failure of another kind.
            if (e.message == app.siansa.data.BackupLock.WRONG_PASSWORD) asks = true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Backup", "Restoring a backup from Siansa Beats failed: ${e.message}")
            step = null
            problem = "Couldn't restore the backup: ${e.message ?: "no details"}"
        }
    }
}

/**
 * Restoring [kept], one of [listener]'s backups on Siansa Beats: a confirm that says [what] it does, then the steps over
 * the page until Siansa starts again. One tap where this phone knows the backup password ([known]); where it doesn't, or
 * the backup was locked with another one, it's asked for here. [onClose]: given up (null), or restored with something to
 * say.
 */
@Composable
internal fun RestoreKeptDialog(
    kept: app.siansa.net.BeatsApi.KeptBackup, backups: Backups, listener: String, known: String, what: String, onClose: (say: String?) -> Unit,
) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val restore = remember(kept.id) {
        KeptRestore(
            known, fetch = { graph.beats.backupFile(listener, kept.id) },
            putBack = { opened -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { backups.restore(opened, withSecrets = true) } },
            restart = { restartAfterRestore(context) },
        )
    }
    var password by remember(kept.id) { mutableStateOf("") }
    val busy = restore.step != null
    AlertDialog(
        onDismissRequest = { if (!busy) onClose(null) },
        title = { Text("Restore this backup?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                Text("${beatsBackupName(kept, backups.deviceId)}, ${beatsBackupLine(kept)}. $what Siansa then restarts.")
                if (restore.asks) SecretField("Backup password", password) { password = it }
                restore.problem?.let { Text(it, color = MaterialTheme.colorScheme.error, style = TextStyles.Small) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && (!restore.asks || password.isNotEmpty()),
                onClick = { scope.launch { restore.run(password, onDone = onClose) } },
            ) { Text("Restore") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = { onClose(null) }) { Text("Cancel") } },
    )
    restore.step?.let { RestoringOverlay(it) }
}

/** Where a restore is: shown with a turning ring, then a tick, before Siansa starts again (issue #1744). */
internal enum class RestoreStep(val words: String) {
    FETCHING("Fetching the backup…"),
    OPENING("Opening it…"),
    PUTTING_BACK("Putting your settings back…"),
    DONE("Restored. Siansa starts again…"),
}

/** The least each step shows, so a quick restore can still be followed. */
private const val RESTORE_STEP_MS = 700L

/** How long "Restored" shows before Siansa starts again: a moment, kept short for the reason above. */
private const val RESTORE_DONE_MS = 600L

/**
 * Runs [restore], saying each step through [show]: putting back, long enough to be read, then done. The longer pause
 * is before the restore: once it's written, the app still running could write its old settings over it, so done is
 * only shown for a moment (and said again when Siansa is back).
 */
internal suspend fun restoreSteps(show: (RestoreStep) -> Unit, restore: suspend () -> Unit) {
    show(RestoreStep.PUTTING_BACK)
    kotlinx.coroutines.delay(RESTORE_STEP_MS)
    restore()
    show(RestoreStep.DONE)
    kotlinx.coroutines.delay(RESTORE_DONE_MS)
}

/** Over the whole page while a restore works: nothing can be tapped, and Back doesn't leave it half done. */
@Composable
internal fun RestoringOverlay(step: RestoreStep) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = {},
        properties = androidx.compose.ui.window.DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
    ) { RestoringBox(step) }
}

/** What the box over a restore shows: the ring or the tick, the step, and the steps as dots. */
@Composable
internal fun RestoringBox(step: RestoreStep) {
    androidx.compose.material3.Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(Corner.Card), modifier = Modifier.testTag("restoring")) {
        Column(
            Modifier.padding(Space.Section).width(RESTORE_BOX_WIDTH),
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.Page),
        ) {
            androidx.compose.animation.Crossfade(step == RestoreStep.DONE, animationSpec = Motion.medium(), label = "restoring") { done ->
                androidx.compose.foundation.layout.Box(Modifier.size(RESTORE_MARK), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    if (done) Icon(Icons.Rounded.CheckCircle, null, tint = DoneGreen, modifier = Modifier.size(RESTORE_MARK))
                    else androidx.compose.material3.CircularProgressIndicator(Modifier.size(RESTORE_MARK), color = Accent, trackColor = ProgressTrack)
                }
            }
            Text(step.words, style = TextStyles.Body, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.testTag("restoringStep"))
            // The steps as dots: done, now, still to come.
            Row(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                RestoreStep.entries.forEach { one ->
                    androidx.compose.foundation.layout.Box(
                        Modifier.size(RESTORE_DOT).clip(androidx.compose.foundation.shape.CircleShape).background(if (one.ordinal <= step.ordinal) Accent else MaterialTheme.colorScheme.surfaceContainerHighest),
                    )
                }
            }
        }
    }
}

private val RESTORE_BOX_WIDTH = 260.dp
private val RESTORE_MARK = 48.dp  // icon: exact
private val RESTORE_DOT = 8.dp

/** When the backup to Siansa Beats runs: how often, around which time, only while charging. */
@Composable
internal fun BackupPlanRows(plan: app.siansa.data.BackupPlan, change: (app.siansa.data.BackupPlan) -> Unit) {
    PickOne("How often", plan.every, app.siansa.data.BackupEvery.entries, "beatsBackupEvery", { it.label }, optionTag = { it.name }) {
        change(plan.copy(every = it))
    }
    PickOne(
        "Around", plan.time, app.siansa.data.BackupTime.entries, "beatsBackupTime", { it.label }, optionTag = { it.name },
        hint = "From about ${"%02d".format(plan.time.hour)}:00, when the phone is on a network. Android picks the moment.",
    ) { change(plan.copy(time = it)) }
    SwitchRow("Only while charging", "The backup waits until the phone is charging", plan.charging, tag = "beatsBackupCharging") {
        change(plan.copy(charging = it))
    }
}

/** The backups Siansa Beats has, each with Restore: whose device, when and how big; [none] when there aren't any. */
@Composable
internal fun KeptBackupRows(
    kept: List<app.siansa.net.BeatsApi.KeptBackup>, thisDevice: String, enabled: Boolean, none: String = "No backups on Siansa Beats yet.",
    onRestore: (app.siansa.net.BeatsApi.KeptBackup) -> Unit,
) {
    if (kept.isEmpty()) Hint(none)
    kept.forEach { one ->
        ActionRow(beatsBackupName(one, thisDevice), "Restore", "beatsRestore-${one.id}", hint = beatsBackupLine(one), enabled = enabled) { onRestore(one) }
    }
}

/** What Siansa Beats says about backups, for the Backup page. */
internal sealed interface BeatsBackups {
    data object Asking : BeatsBackups
    data object NotSetUp : BeatsBackups
    data object TooOld : BeatsBackups
    /** It said no, or nothing: [why]. [wantsKey]: only for want of its key or password. */
    data class Failed(val why: String, val wantsKey: Boolean = false) : BeatsBackups
    data class Ready(val kept: List<app.siansa.net.BeatsApi.KeptBackup>) : BeatsBackups
}

/** Asks Siansa Beats at [url] whether it keeps backups and which it has of [listener]. */
internal suspend fun beatsBackups(beats: app.siansa.net.BeatsApi, url: String, listener: String): BeatsBackups {
    if (url.isBlank()) return BeatsBackups.NotSetUp
    return try {
        if (!beats.capabilities().backups) BeatsBackups.TooOld else BeatsBackups.Ready(beats.backups(listener))
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        BeatsBackups.Failed(e.message ?: "no details", wantsKey = (e as? app.siansa.net.ApiException)?.code in setOf(401, 403))
    }
}

/** "This phone", or the device's name as it said it ("SM-S937B"), or what it is. */
internal fun beatsBackupName(kept: app.siansa.net.BeatsApi.KeptBackup, thisDevice: String): String = when {
    kept.device == thisDevice -> "This phone"
    kept.name.isNotBlank() -> kept.name
    kept.kind == "tv" -> "A TV"
    else -> "Another phone"
}

/** "14 Dec 2026, 18:02 · 1.2 MB": when it was kept and how big it is. */
internal fun beatsBackupLine(kept: app.siansa.net.BeatsApi.KeptBackup, locale: Locale = Locale.getDefault(), zone: java.util.TimeZone = java.util.TimeZone.getDefault()): String {
    val at = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale).apply { timeZone = zone }.format(Date(kept.atSec * 1000))
    val size = if (kept.size < 1024 * 1024) "${maxOf(1, kept.size / 1024)} kB" else String.format(Locale.ROOT, "%.1f MB", kept.size / 1024.0 / 1024.0)
    return "$at · $size"
}

private fun stamp(): String = SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.ROOT).format(Date())

/** Settings and stores are kept in memory, so the app starts again to load the restored ones; false when it can't. */
private fun restartAfterRestore(context: Context): Boolean {
    val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return false
    val component = launch.component ?: return false
    context.startActivity(Intent.makeRestartActivityTask(component))
    Runtime.getRuntime().exit(0)
    return true
}
