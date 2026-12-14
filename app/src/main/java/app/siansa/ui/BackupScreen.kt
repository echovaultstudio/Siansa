package app.siansa.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import app.siansa.data.BackupException
import app.siansa.data.Backups
import app.siansa.log.AppLog
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Save and restore a backup of your settings and on-phone data, by hand or once a day to a folder. */
@Composable
fun BackupScreen(nav: NavController) {
    val context = LocalContext.current
    val backups = remember { Backups(context) }
    val scope = rememberCoroutineScope()
    val snack = LocalSnack.current
    var busy by remember { mutableStateOf(false) }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    // Re-reads the automatic backup's state after a change.
    var refresh by remember { mutableIntStateOf(0) }
    // Backups on Siansa Beats (issue #1735): what it can do and has, asked when the page opens and after a change.
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val listener = app.siansa.net.BeatsListens.listener(settings)
    var onBeats by remember { mutableStateOf<BeatsBackups>(BeatsBackups.Asking) }
    var newPassword by remember { mutableStateOf("") }
    var newPasswordAgain by remember { mutableStateOf("") }
    // The backup wasn't opened by the password tried: asked for then, and not after a failure of another kind.
    var restoreAsks by remember { mutableStateOf(false) }
    var restoreKept by remember { mutableStateOf<app.siansa.net.BeatsApi.KeptBackup?>(null) }
    var restorePassword by remember { mutableStateOf("") }
    var restoreError by remember { mutableStateOf<String?>(null) }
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
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = runCatching { backups.setFolder(uri) }
            .onFailure { AppLog.w("Backup", "Couldn't use the chosen folder: ${it.message}") }
            .isSuccess
        refresh++
        if (ok) {
            busy = true
            scope.launch {
                val saved = backups.backUpToFolder()
                busy = false
                refresh++
                snack.showSnackbar(if (saved) "Backups on. The first one is saved." else "Couldn't write to that folder")
            }
        } else {
            scope.launch { snack.showSnackbar("Couldn't use that folder") }
        }
    }

    Screen(title = "Backup", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(SETTINGS_GROUP_GAP),
        ) {
            SettingsGroup("Backup file") {
                Hint("A backup holds your settings, vibes, mixes, play history and layout. Passwords, tokens and API keys are never included: enter them again under Settings › Your server and Settings › Services after restoring.")
                ActionRow("Save a backup", "Save", "backupSave", hint = "To a file you choose", kind = ActionKind.SAVES, enabled = !busy) { saver.launch("siansa-backup-${stamp()}.json") }
                ActionRow("Restore a backup", "Restore", "backupRestore", hint = "Replaces what's on this phone, then Siansa restarts", enabled = !busy) {
                    opener.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
                }
            }

            SettingsGroup("Automatic", tag = "automatic-backup") {
                Hint(
                    "Once a day, Siansa saves a backup to a folder you choose and keeps the last 7. " +
                        "To back up to your NAS, choose a folder from an app that shows it in the file picker " +
                        "(for example an SMB, Nextcloud or Syncthing app).",
                )
                val folder = remember(refresh) { backups.folder }
                val lastAt = remember(refresh) { backups.lastAutoAt }
                val lastError = remember(refresh) { backups.lastAutoError }
                if (folder != null) {
                    val last = if (lastAt > 0) "Last backup " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(lastAt)) else "No backup yet"
                    ActionRow("Back up now", "Back up", "backupNow", hint = last, enabled = !busy, result = lastError?.let { "✗ Last try failed: $it" }) {
                        busy = true
                        scope.launch {
                            val saved = backups.backUpToFolder()
                            busy = false
                            refresh++
                            snack.showSnackbar(if (saved) "Backup saved" else "Couldn't save the backup")
                        }
                    }
                    ActionRow("Folder", "Change", "backupFolder", hint = folderName(context, folder), enabled = !busy) { folderPicker.launch(null) }
                    ActionRow("Turn off automatic backup", "Turn off", "backupOff", hint = "The backups already saved stay in the folder", kind = ActionKind.REMOVES, enabled = !busy) {
                        backups.setFolder(null)
                        refresh++
                    }
                } else {
                    ActionRow("Automatic backup", "Choose", "backupFolder", hint = "Off. Choose a folder to turn it on.", enabled = !busy) { folderPicker.launch(null) }
                }
            }

            // On Siansa Beats (issue #1735; the owner, 14 Dec 2026: "add siansa beats as a backup location", "the backup
            // would be protected by a password and restoration would be a one click action").
            SettingsGroup("Siansa Beats", tag = "beats-backup") {
                when (val state = onBeats) {
                    BeatsBackups.Asking -> Hint("Asking Siansa Beats…")
                    BeatsBackups.NotSetUp -> Hint("Siansa Beats can keep your backups, with your passwords and keys in them. Set it up under Settings › Services first.")
                    BeatsBackups.TooOld -> Hint("This Siansa Beats can't keep backups yet. Update it to 0.102 or newer.")
                    is BeatsBackups.Failed -> {
                        Hint("Siansa Beats didn't answer: ${state.why}")
                        ActionRow("Ask again", "Ask", "beatsBackupAsk", enabled = !busy) { refresh++ }
                    }
                    is BeatsBackups.Ready -> {
                        val on = remember(refresh) { backups.beatsOn }
                        Hint(
                            "Once a day, Siansa sends a backup to Siansa Beats, which keeps the last 7 of this phone. Unlike a backup file, it holds your " +
                                "passwords, tokens and API keys too. It's locked on this phone with your backup password before it leaves, so Siansa Beats can't read it.",
                        )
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
                            ActionRow(
                                "Stop backing up to Siansa Beats", "Turn off", "beatsBackupOff", kind = ActionKind.REMOVES, enabled = !busy,
                                hint = "The backups it has stay there; remove them on Siansa Beats' page. Turn it on again to set a new password.",
                            ) {
                                backups.setBeats(null)
                                refresh++
                            }
                        }
                        // What Siansa Beats has, this phone's and other devices': any of them restores here.
                        KeptBackupRows(state.kept, backups.deviceId, enabled = !busy) { kept ->
                            restorePassword = ""
                            restoreError = null
                            restoreAsks = false
                            restoreKept = kept
                        }
                    }
                }
            }
        }
    }

    restoreKept?.let { kept ->
        // One tap and a confirm on a phone that knows the backup password; where it doesn't, or the backup was locked
        // with another one, the password is asked for here.
        val known = remember(refresh) { backups.beatsPassword() }
        val asks = known.isEmpty() || restoreAsks
        AlertDialog(
            onDismissRequest = { if (!busy) restoreKept = null },
            title = { Text("Restore this backup?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Space.Medium)) {
                    Text("${beatsBackupName(kept, backups.deviceId)}, ${beatsBackupLine(kept)}. Your current settings, vibes, mixes and history are replaced by the backup's, and its passwords and keys come back with it. Siansa then restarts.")
                    if (asks) SecretField("Backup password", restorePassword) { restorePassword = it }
                    restoreError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(enabled = !busy && (!asks || restorePassword.isNotEmpty()), onClick = {
                    busy = true
                    scope.launch {
                        try {
                            val locked = graph.beats.backupFile(listener, kept.id)
                            backups.restoreLocked(locked, if (asks) restorePassword else known)
                            restartAfterRestore(context)
                        } catch (e: BackupException) {
                            busy = false
                            restoreError = e.message ?: "Couldn't restore the backup"
                            if (e.message == app.siansa.data.BackupLock.WRONG_PASSWORD) restoreAsks = true
                        } catch (e: Exception) {
                            AppLog.w("Backup", "Restoring a backup from Siansa Beats failed: ${e.message}")
                            busy = false
                            restoreError = "Couldn't restore the backup: ${e.message ?: "no details"}"
                        }
                    }
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { restoreKept = null }) { Text("Cancel") } },
        )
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
                            backups.restoreFrom(uri)
                            restartAfterRestore(context)
                        } catch (e: BackupException) {
                            busy = false
                            snack.showSnackbar(e.message ?: "Couldn't restore the backup")
                        } catch (e: Exception) {
                            AppLog.w("Backup", "Restoring a backup failed: ${e.message}")
                            busy = false
                            snack.showSnackbar("Couldn't restore the backup")
                        }
                    }
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { restoreUri = null }) { Text("Cancel") } },
        )
    }
}

/** The backups Siansa Beats has, each with Restore: whose device, when and how big. */
@Composable
internal fun KeptBackupRows(kept: List<app.siansa.net.BeatsApi.KeptBackup>, thisDevice: String, enabled: Boolean, onRestore: (app.siansa.net.BeatsApi.KeptBackup) -> Unit) {
    if (kept.isEmpty()) Hint("No backups on Siansa Beats yet.")
    kept.forEach { one ->
        ActionRow(beatsBackupName(one, thisDevice), "Restore", "beatsRestore-${one.id}", hint = beatsBackupLine(one), enabled = enabled) { onRestore(one) }
    }
}

/** What Siansa Beats says about backups, for the Backup page. */
internal sealed interface BeatsBackups {
    data object Asking : BeatsBackups
    data object NotSetUp : BeatsBackups
    data object TooOld : BeatsBackups
    data class Failed(val why: String) : BeatsBackups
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
        BeatsBackups.Failed(e.message ?: "no details")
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

/** The folder's name as the file picker shows it. */
private fun folderName(context: Context, tree: Uri): String = runCatching {
    val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    context.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
        ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
}.getOrNull() ?: "the chosen folder"

/** Settings and stores are kept in memory, so the app starts again to load the restored ones. */
private fun restartAfterRestore(context: Context) {
    val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
    val component = launch.component ?: return
    context.startActivity(Intent.makeRestartActivityTask(component))
    Runtime.getRuntime().exit(0)
}
