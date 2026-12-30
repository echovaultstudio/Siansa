package app.siansa.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.ArrowCircleDown
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.outlined.ViewDay
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ViewDay
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.data.RecentPlay
import app.siansa.data.Song
import app.siansa.log.AppLog
import app.siansa.mix.PinnedCard
import app.siansa.mix.PinnedPage
import app.siansa.mix.holdsPage
import app.siansa.offline.OfflineItem
import app.siansa.offline.OfflineKind
import app.siansa.offline.offlineItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.IOException

/** A page as Home takes it: [route] ([app.siansa.data.shortcutRoute]: a mix by its kind), and what its shortcut or card shows. */
internal data class PagePin(val route: String, val title: String, val cover: String?)

/**
 * One way a page is pinned to Home: whether it is ([on]), and a tap that pins it or takes it off, with a word to say so.
 * [words] is what the + sheet's card line says.
 */
class PinToggle(val on: Boolean, val words: CardPinWords = CardPinWords.CARD, val toggle: () -> Unit)

/** What the second pin in the + sheet is: a card of its own on Home, or one more among the mixes there (a vibe). */
enum class CardPinWords(val pin: String, val note: String, val pinned: String) {
    CARD("Pin as a card", "A row of its own on Home", "On Home as a card"),
    AMONG_MIXES("Pin to Home", "Among your mixes there", "On Home"),
}

/** [pin] in Home's Shortcuts; null when there's nothing to pin. */
@Composable
internal fun rememberShortcutPin(pin: PagePin?): PinToggle? {
    val graph = LocalGraph.current
    val launcher = rememberPlayLauncher()
    val pinned by graph.pinnedShortcuts.state.collectAsStateWithLifecycle()
    // Read from the phone when first asked for: until then it would say "not pinned".
    LaunchedEffect(Unit) { graph.pinnedShortcuts.all() }
    if (pin == null) return null
    val on = pinned.orEmpty().any { it.route == pin.route }
    return PinToggle(on) {
        graph.scope.launch {
            if (on) graph.pinnedShortcuts.unpin(pin.route) else graph.pinnedShortcuts.pin(RecentPlay(pin.route, pin.title, pin.cover, System.currentTimeMillis()))
        }
        AppLog.i("Home", "Shortcuts: ${if (on) "unpinned" else "pinned"} ${pin.route}")
        launcher.notify(if (on) "Taken out of Shortcuts" else "Added to Shortcuts")
    }
}

/** [pin] on Home as a card of its own, first there; null when the page can't be one ([PinnedPage]). */
@Composable
internal fun rememberCardPin(pin: PagePin?): PinToggle? {
    val graph = LocalGraph.current
    val snack = LocalSnack.current
    // In the app's own scope, as the save is: a sheet closes as its line is tapped, before the save is done.
    val say: (String) -> Unit = { message -> graph.scope.launch(Dispatchers.Main) { snack.showSnackbar(message) } }
    val cards by graph.pinnedCards.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { graph.pinnedCards.all() }
    if (pin == null || PinnedPage.of(pin.route) == null) return null
    val on = cards.orEmpty().any { it.holdsPage(pin.route) }
    return PinToggle(on) {
        graph.scope.launch {
            val done = cardSaved(say) {
                if (on) graph.pinnedCards.removePage(pin.route)
                // Asked again: tapped before the cards were read, it may be there already.
                else if (graph.pinnedCards.all().none { it.holdsPage(pin.route) }) PinnedCard.ofPage(pin.route, pin.title, pin.cover)?.let { graph.pinnedCards.addFirst(it) }
            }
            if (done) say(if (on) "Card taken off Home" else "Pinned to Home as a card")
        }
    }
}

/** Whether [save], a change to Home's cards, was kept; [say] tells when the phone couldn't write it. */
internal suspend fun cardSaved(say: (String) -> Unit, save: suspend () -> Unit): Boolean = try {
    save()
    true
} catch (e: IOException) {
    AppLog.w("Cards", "Couldn't save the cards: ${e.message}")
    say("Couldn't save the card. The phone's storage may be full.")
    false
}

/**
 * The sheet behind a page's + (style kit › Page buttons): the same lines in the same order on every page — Add to
 * Shortcuts, Pin as a card, Download, Add to queue, Add to playlist — then what only this page has ([extras]: an album's Play next, rating
 * and images; [SaveAsPlaylistLine] on a mix; a playlist's Rename and picture; a genre's Shuffle). [shortcut] and [card] null leave out theirs, [download] null leaves out Download.
 */
@Composable
internal fun PageActions(
    title: String,
    details: String,
    cover: String?,
    roundCover: Boolean,
    shortcut: PinToggle?,
    card: PinToggle?,
    download: AlbumDownload?,
    onDownload: () -> Unit,
    onQueue: () -> Unit,
    onPlaylist: () -> Unit,
    // False for a list too long to take whole (a genre), or with no songs: no Add to queue or Add to playlist.
    wholeList: Boolean = true,
    extras: @Composable ColumnScope.() -> Unit = {},
) {
    Column(Modifier.navigationBarsPadding().padding(bottom = Space.Small).testTag("pageActions")) {
        Row(Modifier.padding(horizontal = Space.Section), verticalAlignment = Alignment.CenterVertically) {
            LocalCoverDraw.current(cover, 120, Modifier.size(48.dp), if (roundCover) CircleShape else RoundedCornerShape(Corner.Piece), null)
            Spacer(Modifier.width(Space.Medium))
            Column(Modifier.weight(1f)) {
                Text(title, style = TextStyles.Heading, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (details.isNotBlank()) Text(
                    details, style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(Space.Medium))
        HorizontalDivider()
        if (shortcut != null) {
            if (shortcut.on) ActionLine(Icons.Rounded.PushPin, "In Shortcuts", "Tap to take it out", tag = "pagePin", accent = true, onClick = shortcut.toggle)
            else ActionLine(Icons.Outlined.PushPin, "Add to Shortcuts", "A small tile among Home's Shortcuts", tag = "pagePin", onClick = shortcut.toggle)
        }
        if (card != null) {
            if (card.on) ActionLine(Icons.Rounded.ViewDay, card.words.pinned, "Tap to take it off", tag = "pageCard", accent = true, onClick = card.toggle)
            else ActionLine(Icons.Outlined.ViewDay, card.words.pin, card.words.note, tag = "pageCard", onClick = card.toggle)
        }
        if (download != null) when {
            !download.chosen -> ActionLine(Icons.Outlined.ArrowCircleDown, "Download", "For listening without a connection", tag = "pageDownload", onClick = onDownload)
            download.all -> ActionLine(Icons.Rounded.DownloadForOffline, "Downloaded", "${songsWord(download.total)} on this phone. Tap to remove.", tag = "pageDownload", accent = true, onClick = onDownload)
            else -> ActionLine(null, "Downloading", "${download.done} of ${download.total}. Tap to remove.", tag = "pageDownload", progress = download.done.toFloat() / download.total.coerceAtLeast(1), onClick = onDownload)
        }
        if (wholeList) {
            ActionLine(Icons.AutoMirrored.Rounded.QueueMusic, "Add to queue", tag = "pageQueue", onClick = onQueue)
            ActionLine(Icons.AutoMirrored.Rounded.PlaylistAdd, "Add to playlist", tag = "pagePlaylist", more = true, onClick = onPlaylist)
        }
        extras()
    }
}

/** Save as playlist in the + sheet of a page whose songs Siansa put together (a mix, a radio, a vibe, a song path). */
@Composable
internal fun SaveAsPlaylistLine(onClick: () -> Unit) =
    ActionLine(Icons.Rounded.AddCircle, "Save as playlist", "A new playlist named like this one", tag = "saveAsPlaylist", onClick = onClick)

/** New picks in the + sheet of a page with no heart (a card, a mood playlist); on a radio's page it's on the bar, facing the heart. */
@Composable
internal fun NewPicksLine(onClick: () -> Unit) =
    ActionLine(Icons.Rounded.Refresh, "New picks", "Other songs in place of these", tag = "newPicks", onClick = onClick)

/** This, closing the sheet it's on after a tap. */
internal fun PinToggle.closing(close: () -> Unit) = PinToggle(on, words) { toggle(); close() }

internal fun songsWord(n: Int) = if (n == 1) "1 song" else "$n songs"

/**
 * Where a list's download is when it has no item of its own (a mix): each of its songs chosen on its own, so it is
 * "chosen" once they all are.
 */
internal fun songsDownload(songIds: List<String>, chosenKeys: Set<String>, done: Set<String>): AlbumDownload {
    val chosen = songIds.isNotEmpty() && songIds.all { songKey(it) in chosenKeys }
    return AlbumDownload.of(chosen, songIds, done)
}

private fun songKey(id: String) = OfflineItem.key(OfflineKind.SONG, id)

/** What a page says after adding [n] of its songs to the queue, from its sheet or from its buttons. */
internal fun queuedWords(n: Int): String = if (n == 0) "Nothing to add: none of its songs are downloaded" else "${songsWord(n)} added to the queue"

/**
 * [PageActions] as a sheet over a page, doing what each line says, for [songs]. [offline] is what Download keeps on
 * the phone (an album, a playlist, an artist); null for a list that has none of its own (a mix), whose songs are then
 * downloaded one by one. [extras] gets a close for its own lines.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PageActionsSheet(
    title: String,
    details: String,
    cover: String?,
    pin: PagePin?,
    offline: OfflineItem?,
    songs: List<Song>,
    onDismiss: () -> Unit,
    // Every song of it, where [songs] are only the downloaded ones: what Download goes by.
    wholeSongs: List<Song> = songs,
    roundCover: Boolean = false,
    logTag: String = "Page",
    // False for a genre or an empty list: no Add to queue or Add to playlist (see [PageActions]).
    wholeList: Boolean = true,
    // A page with a Home pin of its own (a vibe, shown among Home's mixes), in the card's place in the sheet.
    homePin: PinToggle? = null,
    extras: @Composable ColumnScope.(close: () -> Unit) -> Unit = {},
) {
    val graph = LocalGraph.current
    val snack = LocalSnack.current
    val scope = rememberCoroutineScope()
    val ids by graph.downloads.ids.collectAsStateWithLifecycle()
    val songIds = remember(wholeSongs) { wholeSongs.map { it.id } }
    val download = if (offline != null) AlbumDownload.of(offline.key in ids.items, songIds, ids.done) else songsDownload(songIds, ids.items, ids.done)
    val shortcut = rememberShortcutPin(pin)?.closing(onDismiss)
    val card = (homePin ?: rememberCardPin(pin))?.closing(onDismiss)
    var picking by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    val say: (String) -> Unit = { message -> scope.launch { snack.showSnackbar(message) } }
    if (picking) {
        AddToPlaylistDialog(songs) { message ->
            picking = false
            onDismiss()
            if (message != null) say(message)
        }
        return
    }
    if (removing) {
        RemoveDialog(title, onDismiss = { removing = false }) {
            if (offline != null) graph.downloads.drop(offline.key) else wholeSongs.forEach { graph.downloads.drop(it.offlineItem().key) }
            removing = false
            onDismiss()
        }
        return
    }
    SiansaSheet(onDismiss = onDismiss) {
        // A page with many lines of its own (a playlist) scrolls on a small screen.
        Column(Modifier.verticalScroll(rememberScrollState())) {
            PageActions(
                title, details, cover, roundCover,
                shortcut = shortcut,
                card = card,
                download = if (wholeSongs.isNotEmpty() || download.chosen) download else null,
                onDownload = {
                    if (download.chosen) removing = true else {
                        AppLog.i(logTag, "$title: download chosen from its +")
                        if (offline != null) graph.downloads.choose(offline, wholeSongs)
                        else wholeSongs.forEach { graph.downloads.choose(it.offlineItem(), listOf(it)) }
                        onDismiss()
                        say("Downloading $title")
                    }
                },
                onQueue = {
                    val n = graph.player.addToQueue(songs)
                    AppLog.i(logTag, "$title: $n songs added to the queue")
                    onDismiss()
                    say(queuedWords(n))
                },
                onPlaylist = { picking = true },
                extras = { extras(onDismiss) },
                wholeList = wholeList,
            )
        }
    }
}
