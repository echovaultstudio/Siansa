package app.siansa.ui

import app.siansa.net.soundReady
import androidx.compose.material.icons.rounded.AutoAwesome
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import app.siansa.data.PlaylistDuplicates
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.siansa.data.LocalPlaylists
import app.siansa.data.Users
import app.siansa.data.Playlist
import app.siansa.data.PlaylistEditor
import app.siansa.data.Song
import app.siansa.data.toPlaylist
import app.siansa.log.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Navidrome takes pictures up to 10 MB. */
private const val MAX_PICTURE_BYTES = 10 * 1024 * 1024

/**
 * Picks one of your playlists, or makes a new one, and adds [songs] to its end.
 * [onDone] gets the message to show, or null when nothing was done.
 */
@Composable
fun AddToPlaylistDialog(songs: List<Song>, onAdded: () -> Unit = {}, onDone: (String?) -> Unit) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    var naming by remember { mutableStateOf(false) }
    // One tap at a time, so a double tap doesn't add the songs twice.
    var busy by remember { mutableStateOf(false) }
    // Whose songs these are: a server playlist only takes its own user's songs (a phone playlist takes any).
    val songOwners = remember(songs) { songs.mapTo(HashSet()) { graph.guests.ownerOf(it.id) ?: Users.active } }
    val serverTakes = songOwners.all { it == Users.active }
    val playlists by loadState("editable-playlists") {
        val server = if (graph.connection.current.offline) graph.library.playlists()
        else runCatching { graph.source.playlists() }.getOrElse { graph.library.playlists() }
        val mine = editablePlaylists(graph.playlists.removed.visible(server).filter { graph.guests.ownerOf(it.id) == null }, graph.settings.current.navidromeUser)
        // Other shown users' playlists they can edit, for their own songs.
        val theirs = graph.library.playlists().filter { p ->
            val owner = graph.guests.ownerOf(p.id) ?: return@filter false
            PlaylistEditor.canEdit(p, graph.guests.settingsOf(owner).current.navidromeUser)
        }.sortedBy { it.name.lowercase() }
        val phone = graph.localPlaylists.all().map { it.toPlaylist() }.sortedBy { it.name.lowercase() }
        (mine + theirs + phone).map { p ->
            val owner = if (LocalPlaylists.isLocal(p.id)) null else graph.guests.ownerOf(p.id) ?: Users.active
            p to PlaylistEditor.takes(owner, songOwners)
        }.sortedBy { (_, ok) -> !ok }
    }
    // How many of the songs each playlist has already (issue #1235): read after the list shows, a few at a time, from
    // the playlists kept on the phone when they're unchanged. Another user's playlists aren't read.
    val already = remember { androidx.compose.runtime.mutableStateMapOf<String, List<String>>() }
    val loaded = playlists.valueOrNull()
    LaunchedEffect(loaded) {
        val list = loaded ?: return@LaunchedEffect
        val gate = kotlinx.coroutines.sync.Semaphore(4)
        kotlinx.coroutines.coroutineScope {
            list.filter { (p, takes) -> takes && p.songCount > 0 && (LocalPlaylists.isLocal(p.id) || graph.guests.ownerOf(p.id) == null) }.forEach { (p, _) ->
                launch {
                    gate.acquire()
                    try {
                        val ids = withContext(Dispatchers.IO) {
                            if (LocalPlaylists.isLocal(p.id)) graph.localPlaylists.get(p.id)?.songs?.map { it.id }
                            else graph.playlistCache.get(p.id).songs.map { it.id }
                        }
                        if (ids != null) already[p.id] = ids
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        AppLog.w("Playlist", "Couldn't read \"${p.name}\" to see what's in it already: ${e.message}")
                    } finally {
                        gate.release()
                    }
                }
            }
        }
        val found = list.mapNotNull { (p, _) -> already[p.id]?.let { ids -> PlaylistDuplicates.count(ids, songs).takeIf { it > 0 }?.let { "${p.name} ×$it" } } }
        if (found.isNotEmpty()) AppLog.i("Playlist", "Adding ${songs.size} song(s): already in ${found.joinToString()}")
    }
    // A playlist that has some of them already asks first: add them again, or only the new ones.
    var asking by remember { mutableStateOf<Playlist?>(null) }
    fun addTo(playlist: Playlist, adding: List<Song>) {
        if (busy) return
        busy = true
        scope.launch {
            val before = already[playlist.id]
            val result = graph.playlists.add(playlist.id, adding)
            val failure = result.exceptionOrNull()?.message?.takeIf { it == PlaylistEditor.OFFLINE }
            // Added again: some servers skip a song the playlist has already (an older Jellyfin), so it's read back and said.
            val skipped = if (result.isSuccess && before != null && PlaylistDuplicates.count(before, adding) > 0 && !LocalPlaylists.isLocal(playlist.id)) {
                runCatching { withContext(Dispatchers.IO) { graph.playlistCache.kept(playlist.id)?.songs?.map { it.id } } }.getOrNull()?.let { after ->
                    PlaylistDuplicates.notAddedAgain(before, after, adding, graph.settings.current.sourceKind.label, playlist.name)
                }
            } else null
            skipped?.let { AppLog.w("Playlist", it) }
            if (result.isSuccess) onAdded()
            onDone(skipped ?: if (result.isSuccess) "Added to ${playlist.name}" else failure ?: "Couldn't add it to ${playlist.name}")
        }
    }
    asking?.let { playlist ->
        val ids = already[playlist.id].orEmpty()
        val missing = PlaylistDuplicates.missing(ids, songs)
        AlertDialog(
            onDismissRequest = { asking = null },
            title = { Text("Already in ${playlist.name}") },
            text = { Text(PlaylistDuplicates.question(ids, songs)) },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        AppLog.i("Playlist", "Adding to \"${playlist.name}\" again, with ${songs.size - missing.size} already in it")
                        addTo(playlist, songs)
                    }, modifier = Modifier.testTag("addAgain")) { Text(if (songs.size == 1) "Add again" else "Add all") }
                    if (missing.isNotEmpty()) TextButton(onClick = {
                        AppLog.i("Playlist", "Adding only the ${missing.size} new of ${songs.size} to \"${playlist.name}\"")
                        addTo(playlist, missing)
                    }, modifier = Modifier.testTag("addNew")) { Text("Add ${missing.size} new") }
                }
            },
            dismissButton = { TextButton(onClick = { asking = null }) { Text("Cancel") } },
        )
        return
    }
    if (naming) {
        NewPlaylistDialog(
            serverAllowed = serverTakes,
            onDismiss = { naming = false },
            onCreate = { name, onPhone ->
                if (!busy) {
                    busy = true
                    scope.launch {
                        val result = graph.playlists.create(name, songs, onPhone)
                        if (result.isSuccess) onAdded()
                        onDone(result.fold({ "Added to $name" }, { it.message ?: "Couldn't make the playlist" }))
                    }
                }
            },
        )
        return
    }
    AlertDialog(
        onDismissRequest = { onDone(null) },
        title = { Text("Add to playlist") },
        text = {
            Column {
                PickerRow(onClick = { naming = true }) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(Corner.Piece)).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Add, null)
                    }
                    Spacer(Modifier.width(Space.Medium))
                    Text("New playlist", style = TextStyles.Body)
                }
                LoadBox(playlists) { list ->
                    if (list.isEmpty()) {
                        Text("You have no playlists of your own yet.", style = TextStyles.Detail, modifier = Modifier.padding(top = Space.Small))
                    } else {
                        LazyColumn(Modifier.height(320.dp)) {
                            items(list, key = { it.first.id }) { (playlist, takes) ->
                                val times = already[playlist.id]?.let { PlaylistDuplicates.count(it, songs) } ?: 0
                                PickerRow(enabled = takes, onClick = {
                                    if (!busy && takes) {
                                        if (times > 0) asking = playlist else addTo(playlist, songs)
                                    }
                                }) {
                                    Cover(playlist.coverArt, 150, Modifier.size(40.dp), RoundedCornerShape(Corner.Piece))
                                    Spacer(Modifier.width(Space.Medium))
                                    Column(Modifier.weight(1f)) {
                                        PlaylistNameWithBadge(playlist.name, times)
                                        Text(
                                            when {
                                                !takes -> "Only for songs from ${playlistOwnerName(playlist)}"
                                                LocalPlaylists.isLocal(playlist.id) -> "${playlist.songCount} songs · On this phone"
                                                else -> "${playlist.songCount} songs"
                                            },
                                            style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Cancel") } },
    )
}

/** A playlist's name in the picker, with [AlreadyBadge] beside it when the songs are in it [times] times already; a long name gives way to it. */
@Composable
internal fun PlaylistNameWithBadge(name: String, times: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = TextStyles.Body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (times > 0) {
            Spacer(Modifier.width(Space.Small))
            AlreadyBadge(times)
        }
    }
}

/**
 * How many times the songs are in a playlist already (issue #1235): a red circle with the number, beside its name.
 * Said in words for TalkBack.
 */
/** The badge's red, the same in light and dark (the dark theme's error colour is a pale pink); white on it is 5 to 1. */
private val ALREADY_RED = Color(0xFFD32F2F)

@Composable
private fun AlreadyBadge(times: Int) {
    val words = if (times == 1) "In it once already" else "In it $times times already"
    Box(
        Modifier.defaultMinSize(minWidth = 20.dp, minHeight = 20.dp).clip(CircleShape).background(ALREADY_RED)
            .padding(horizontal = Space.Tight).testTag("alreadyIn").semantics { contentDescription = words },
        contentAlignment = Alignment.Center,
    ) {
        Text(if (times > 99) "99+" else "$times", style = TextStyles.Small.medium, color = Color.White, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PickerRow(onClick: () -> Unit, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Piece)).clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.45f).padding(vertical = Space.Small),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

/** Whose a server playlist is, for "Only for songs from …": its owner on the server, when it says. */
internal fun playlistOwnerName(playlist: Playlist): String = playlist.owner?.takeIf { it.isNotBlank() } ?: "its owner"

/** Asks for a playlist's name; [onConfirm] gets it trimmed, and only when it isn't empty. */
@Composable
fun PlaylistNameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) =
    NameDialog(title, initial, confirm, askWhere = false, onDismiss = onDismiss, onConfirm = { name, _ -> onConfirm(name) })

/** Asks for a new playlist's name and where to keep it: on Navidrome (the default), or on this phone only. */
@Composable
fun NewPlaylistDialog(onDismiss: () -> Unit, serverAllowed: Boolean = true, onCreate: (name: String, onPhone: Boolean) -> Unit) =
    NameDialog("New playlist", "", "Create", askWhere = true, serverAllowed = serverAllowed, onDismiss = onDismiss, onConfirm = onCreate)

/**
 * "Save as playlist" on a mix, radio or card: its songs as a new playlist, named like the mix to start with, on
 * your server or on this phone. With another shown user's songs in it, only a phone playlist can hold them.
 */
@Composable
fun SaveAsPlaylistDialog(title: String, songs: List<Song>, onDone: () -> Unit) {
    val graph = LocalGraph.current
    val launcher = rememberPlayLauncher()
    val scope = rememberCoroutineScope()
    val serverTakes = remember(songs) { songs.all { graph.guests.ownerOf(it.id) == null } }
    var busy by remember { mutableStateOf(false) }
    NameDialog(
        "Save as playlist", title, "Save", askWhere = true, serverAllowed = serverTakes,
        onDismiss = onDone,
        onConfirm = { name, onPhone ->
            if (!busy) {
                busy = true
                scope.launch {
                    val result = graph.playlists.create(name, songs, onPhone)
                    result.onSuccess { AppLog.i("Playlist", "Saved \"$name\" with ${songs.size} songs" + if (onPhone) " on the phone" else "") }
                    launcher.notify(result.fold({ "Saved as playlist “$name”" }, { it.message ?: "Couldn't save the playlist" }))
                    onDone()
                }
            }
        },
    )
}

/** "Create memory" (issue #186): the playlist's name, ready filled in, and where to keep it. */
@Composable
fun MemoryDialog(initial: String, onDismiss: () -> Unit, onCreate: (name: String, onPhone: Boolean) -> Unit) =
    NameDialog("Create memory", initial, "Create", askWhere = true, onDismiss = onDismiss, onConfirm = onCreate)

@Composable
private fun NameDialog(
    title: String,
    initial: String,
    confirm: String,
    askWhere: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String, Boolean) -> Unit,
    /** False when the songs include another user's: only a phone playlist can hold them. */
    serverAllowed: Boolean = true,
) {
    val graph = LocalGraph.current
    var text by remember { mutableStateOf(initial) }
    // Offline, or with another user's songs, only a phone playlist can be made, so that's the one picked.
    var onPhone by remember { mutableStateOf(graph.connection.current.offline || !serverAllowed) }
    val name = PlaylistEditor.cleanName(text)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                // On the TV, Android's own text field, which a phone's keyboard can type into (issue #895).
                if (app.siansa.BuildConfig.TV_APP) {
                    TvTextBox(text, { text = it.take(PlaylistEditor.MAX_NAME) }, "Name", Modifier.fillMaxWidth().focusRequester(focus), opensOnFocus = true,
                        onDone = { name?.let { onConfirm(it, onPhone) } })
                } else OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(PlaylistEditor.MAX_NAME) },
                    label = { Text("Name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { name?.let { onConfirm(it, onPhone) } }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    shape = FieldShape.Line,
                )
                if (askWhere) {
                    Spacer(Modifier.height(Space.Medium))
                    WhereOption(
                        "On your server",
                        if (serverAllowed) "Syncs with your server and your other apps." else "Not for another user's songs. Keep it on this phone instead.",
                        selected = !onPhone, enabled = serverAllowed,
                    ) { onPhone = false }
                    WhereOption("On this phone only", "Its songs download to this phone so it works offline. Only this phone has it.", selected = onPhone) { onPhone = true }
                }
            }
        },
        confirmButton = { TextButton(onClick = { name?.let { onConfirm(it, onPhone) } }, enabled = name != null) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun WhereOption(label: String, detail: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Corner.Piece)).selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .alpha(if (enabled) 1f else 0.45f).padding(vertical = Space.Small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PickMark(selected)
        Spacer(Modifier.width(Space.Small))
        Column {
            Text(label, style = TextStyles.Body)
            Text(detail, style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * A playlist's own lines for the + sheet of its page ([PlaylistActionLines]), doing what each says: rename and change or
 * remove the picture (when it's [editable]), send a phone playlist to Navidrome, more like it, and remove it from
 * Siansa, which keeps a Navidrome playlist on the server. Their questions and the picture picker belong to the page, as
 * the sheet is closed by then. [onChanged] runs after a change (to load the page again), [onDeleted] after it's gone
 * from Siansa, and [onMoved] with the Navidrome playlist a phone playlist became.
 */
@Composable
fun playlistActions(
    playlist: Playlist,
    editable: Boolean,
    notify: (String) -> Unit,
    onChanged: () -> Unit,
    onDeleted: () -> Unit,
    onMoved: (Playlist?) -> Unit,
    // What a change runs in. A list's lasts longer than the playlist it was asked for, so asking for another doesn't stop it.
    scope: kotlinx.coroutines.CoroutineScope = rememberCoroutineScope(),
): @Composable ColumnScope.(close: () -> Unit) -> Unit {
    val onPhone = LocalPlaylists.isLocal(playlist.id)
    val graph = LocalGraph.current
    val context = LocalContext.current
    val nav = LocalNav.current
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    fun report(result: Result<Unit>, done: String, failed: String) {
        result.onSuccess { notify(done); onChanged() }
            .onFailure { notify(it.message?.takeIf { m -> m.isNotBlank() } ?: failed) }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val picture = withContext(Dispatchers.IO) {
                runCatching {
                    val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("The picture couldn't be read")
                    mime to bytes
                }
            }.getOrElse {
                AppLog.w("Playlist", "Picture not read: ${it.message}")
                notify("That picture couldn't be read")
                return@launch
            }
            if (picture.second.size > MAX_PICTURE_BYTES) {
                notify("That picture is too big. Pick one under 10 MB.")
                return@launch
            }
            report(graph.playlists.setPicture(playlist.id, picture.second, picture.first), "Picture changed", "Couldn't change the picture")
        }
    }

    if (renaming) {
        PlaylistNameDialog(
            title = "Rename playlist",
            initial = playlist.name,
            confirm = "Save",
            onDismiss = { renaming = false },
            onConfirm = { name ->
                renaming = false
                if (name != playlist.name) scope.launch { report(graph.playlists.rename(playlist.id, name), "Renamed to $name", "Couldn't rename it") }
            },
        )
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(if (onPhone) "Delete “${playlist.name}”?" else "Remove “${playlist.name}”?") },
            text = { Text(if (onPhone) "It's only on this phone, so it's gone for good. The songs stay in your library." else "It stays on your server. To get it back, use + then Import from your server in Your Library.") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    scope.launch {
                        graph.playlists.removeFromApp(playlist.id)
                        notify(if (onPhone) "Deleted ${playlist.name}" else "Removed ${playlist.name}")
                        onDeleted()
                    }
                }) { Text(if (onPhone) "Delete" else "Remove", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } },
        )
    }

    return { close ->
        PlaylistActionLines(
            onPhone = onPhone,
            onRename = if (editable) ({ close(); renaming = true }) else null,
            onPicture = if (editable) ({ close(); picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) else null,
            onNoPicture = if (editable) ({
                close()
                scope.launch { report(graph.playlists.removePicture(playlist.id), "Picture removed", "Couldn't remove the picture") }
            }) else null,
            onSend = if (onPhone) ({
                close()
                scope.launch {
                    graph.playlists.moveToServer(playlist.id)
                        .onSuccess { notify("Sent to your server"); onMoved(it) }
                        .onFailure { notify(it.message?.takeIf { m -> m.isNotBlank() } ?: "Couldn't send it") }
                }
            }) else null,
            // Song Alchemy (issue #208): new songs that sound like the whole playlist blended together.
            onMoreLike = if (graph.settings.current.soundReady) ({ close(); nav.navigate("blend/${Uri.encode(playlist.id)}") }) else null,
            onDelete = { close(); deleting = true },
        )
    }
}

/** A playlist's own lines in its page's + sheet; one that's null is left out. */
@Composable
internal fun ColumnScope.PlaylistActionLines(
    onPhone: Boolean,
    onRename: (() -> Unit)?,
    onPicture: (() -> Unit)?,
    onNoPicture: (() -> Unit)?,
    onSend: (() -> Unit)?,
    onMoreLike: (() -> Unit)?,
    onDelete: () -> Unit,
) {
    if (onMoreLike != null) ActionLine(Icons.Rounded.AutoAwesome, "More like this playlist", tag = "playlistMoreLike", more = true, onClick = onMoreLike)
    if (onRename != null) ActionLine(Icons.Rounded.Edit, "Rename", tag = "playlistRename", onClick = onRename)
    if (onPicture != null) ActionLine(Icons.Rounded.Image, "Change picture", tag = "playlistPicture", onClick = onPicture)
    if (onNoPicture != null) ActionLine(Icons.Rounded.HideImage, "Remove picture", tag = "playlistNoPicture", onClick = onNoPicture)
    if (onSend != null) ActionLine(Icons.Rounded.CloudUpload, "Send to your server", tag = "playlistSend", onClick = onSend)
    // Set apart at the foot, as an album's Clear all images.
    HorizontalDivider(Modifier.padding(horizontal = Space.Section, vertical = Space.Tight))
    ActionLine(Icons.Rounded.Delete, if (onPhone) "Delete playlist" else "Remove from Siansa", tag = "playlistDelete", onClick = onDelete)
}

/**
 * Navidrome playlists you removed from Siansa, to bring back. [onDone] gets the message to show, or null.
 */
@Composable
fun ImportPlaylistsDialog(onDone: (String?) -> Unit) {
    val graph = LocalGraph.current
    val removed by loadState("removed-playlists") {
        val ids = graph.playlists.removed.ids()
        graph.source.playlists().filter { it.id in ids }.sortedBy { it.name.lowercase() }
    }
    AlertDialog(
        onDismissRequest = { onDone(null) },
        title = { Text("Import from your server") },
        text = {
            LoadBox(removed) { list ->
                if (list.isEmpty()) {
                    Text("Every playlist on your server is already in Siansa. New ones show up by themselves.", style = TextStyles.Detail)
                } else {
                    LazyColumn(Modifier.height(320.dp)) {
                        items(list, key = { it.id }) { playlist ->
                            PickerRow(onClick = {
                                graph.playlists.restore(playlist.id)
                                onDone("Imported ${playlist.name}")
                            }) {
                                Cover(playlist.coverArt, 150, Modifier.size(40.dp), RoundedCornerShape(Corner.Piece))
                                Spacer(Modifier.width(Space.Medium))
                                Column(Modifier.weight(1f)) {
                                    Text(playlist.name, style = TextStyles.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(playlistSubtitle(playlist, fallbackOwner = ServerWords.name(LocalGraph.current.settings.current.sourceKind)), style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Close") } },
    )
}
