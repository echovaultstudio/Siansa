package app.siansa.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ViewDay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.siansa.data.Album
import app.siansa.data.moved
import app.siansa.log.AppLog
import app.siansa.mix.CardContents
import app.siansa.mix.CardPick
import app.siansa.mix.PinnedCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The albums picked by hand, in their order, and the button for more. */
@Composable
internal fun PicksBox(picks: List<CardPick>, onChange: (List<CardPick>) -> Unit, onAdd: () -> Unit) {
    BuilderBox(Modifier.testTag("picksBox")) {
        Column(Modifier.padding(vertical = Space.Medium)) {
            if (picks.isEmpty()) {
                Text("Albums you pick stay at the front, in the order you drag them into.", style = TextStyles.Small,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = Space.Medium, end = Space.Medium, bottom = Space.Small))
            } else {
                PickedAlbums(picks, onChange)
            }
            Row(Modifier.padding(horizontal = Space.Medium)) { AddButton("Pick albums", "pickAlbums", onAdd) }
        }
    }
}

/** The picked albums to drag into order: hold one, or grab its handle; the others make room, and the order is given when it's let go. */
@Composable
private fun PickedAlbums(picks: List<CardPick>, onChange: (List<CardPick>) -> Unit) {
    val buzz = rememberBuzz()
    val rowPx = with(LocalDensity.current) { PICK_ROW.toPx() }
    val saved by rememberUpdatedState(picks)
    val change by rememberUpdatedState(onChange)
    // One state for the list's whole life, as each row's drag keeps reading it ([ArrangeList]).
    var items by remember { mutableStateOf(picks) }
    var dragging by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(picks, dragging) { if (dragging == null) items = picks }

    fun start(id: String) {
        dragging = id
        offset = 0f
        buzz.hold()
    }
    fun dragBy(dy: Float) {
        val from = items.indexOfFirst { it.id == dragging }
        if (from < 0) return
        offset += dy
        val to = dragTarget(from, offset, rowPx, items.size)
        if (to != from) {
            items = items.moved(from, to)
            offset -= (to - from) * rowPx
            buzz.tick()
        }
    }
    fun end() {
        if (dragging == null) return
        dragging = null
        offset = 0f
        if (items != saved) change(items)
    }

    Column(Modifier.fillMaxWidth().padding(bottom = Space.Small)) {
        items.forEachIndexed { index, pick ->
            key(pick.id) {
                val lifted = pick.id == dragging
                // One pushed aside glides to its new place.
                var last by remember { mutableIntStateOf(index) }
                val glide = remember { Animatable(0f) }
                LaunchedEffect(index) {
                    val moved = last - index
                    last = index
                    if (moved != 0 && !lifted) {
                        glide.snapTo(moved * rowPx)
                        glide.animateTo(0f, Motion.drag())
                    }
                }
                Row(
                    Modifier.zIndex(if (lifted) 1f else 0f)
                        .graphicsLayer { translationY = if (lifted) offset else glide.value; alpha = if (lifted) LIFTED else 1f }
                        .fillMaxWidth().height(PICK_ROW)
                        .pointerInput(pick.id) {
                            detectDragGesturesAfterLongPress(onDragStart = { start(pick.id) }, onDrag = { c, by -> c.consume(); dragBy(by.y) }, onDragEnd = { end() }, onDragCancel = { end() })
                        }
                        .semantics {
                            customActions = listOfNotNull(
                                CustomAccessibilityAction("Move up") { change(saved.moved(index, index - 1)); true }.takeIf { index > 0 },
                                CustomAccessibilityAction("Move down") { change(saved.moved(index, index + 1)); true }.takeIf { index < items.lastIndex },
                            )
                        }
                        .testTag("pickedAlbum"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.DragIndicator, "Move ${pick.title}", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.pointerInput(pick.id) {
                            detectDragGestures(onDragStart = { start(pick.id) }, onDrag = { c, by -> c.consume(); dragBy(by.y) }, onDragEnd = { end() }, onDragCancel = { end() })
                        }.padding(Space.Medium).size(IconSize.Normal),
                    )
                    LocalCoverDraw.current(pick.cover, 150, Modifier.size(PICK_COVER), RoundedCornerShape(Corner.Piece), null)
                    Column(Modifier.weight(1f).padding(start = Space.Medium)) {
                        Text(pick.title, style = TextStyles.Heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (pick.by.isNotBlank()) Text(pick.by, style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { change(saved.filterNot { it.id == pick.id }) }) {
                        Icon(Icons.Rounded.Close, "Take ${pick.title} off", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

private val PICK_ROW = 56.dp
private val PICK_COVER = 40.dp
private const val LIFTED = 0.85f

/** Picking albums for a card, several in one go: a tap puts one on it, another takes it off. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AlbumPickerSheet(card: PinnedCard, onChange: (PinnedCard) -> Unit, onDismiss: () -> Unit) {
    val graph = LocalGraph.current
    var query by remember { mutableStateOf("") }
    // The newest before anything is typed.
    val albums by loadState("card-albums-$query") {
        if (query.isBlank()) graph.library.albums("newest").take(NEWEST) else { delay(TYPING_MS); graph.library.search(query).albums }
    }
    // The last answer stays while the next is looked for, so the list doesn't blink with each letter.
    var shown by remember { mutableStateOf<List<Album>?>(null) }
    LaunchedEffect(albums) { albums.valueOrNull()?.let { shown = it } }
    SiansaSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxHeight(PICKER_HEIGHT).imePadding()) {
            Row(Modifier.padding(start = Space.Page, end = Space.Small), verticalAlignment = Alignment.CenterVertically) {
                Text(if (card.picks.isEmpty()) "Pick albums" else "${card.picks.size} picked", style = TextStyles.Title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss, modifier = Modifier.testTag("albumPickerDone")) { Text("Done") }
            }
            OutlinedTextField(
                query, { query = it }, singleLine = true, shape = FieldShape.Line, leadingIcon = { Icon(Icons.Rounded.Search, null) },
                placeholder = { Text("Find an album or artist") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = Space.Page, vertical = Space.Small).testTag("albumPickerSearch"),
            )
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = Space.Section)) {
                if (shown?.isEmpty() == true) item { Text("No album found.", style = TextStyles.Detail, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(Space.Page)) }
                items(shown.orEmpty(), key = { it.id }) { album ->
                    val on = card.picks.any { it.holds(album) }
                    MediaRow(album.name, if (on) "On the card. Tap to take it off." else album.artist, album.coverArt,
                        { onChange(if (on) card.withoutPick(album) else card.withPick(album)) })
                }
            }
        }
    }
}

private const val NEWEST = 40
private const val TYPING_MS = 200L
private const val PICKER_HEIGHT = 0.9f

/**
 * Add to a card, from an album's +: one of the album cards made here, or a new one named on the spot. A card that has it
 * takes it off. [onDone] gets what to say, or null when nothing was done.
 */
@Composable
internal fun AddToCardDialog(album: Album, onDone: (String?) -> Unit) {
    val graph = LocalGraph.current
    val all by graph.pinnedCards.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { graph.pinnedCards.all() }
    var naming by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    // In the app's own scope: the dialog goes before the card is written.
    fun save(said: String, write: suspend () -> Unit) {
        if (busy) return
        busy = true
        graph.scope.launch {
            var problem: String? = null
            cardSaved({ problem = it }, write)
            launch(Dispatchers.Main) { onDone(problem ?: said) }
        }
    }
    if (naming) {
        PlaylistNameDialog("New card", "", "Create", onDismiss = { naming = false }) { name ->
            save("\"$name\" is on Home") { graph.pinnedCards.addFirst(PinnedCard.new(name).copy(contents = CardContents.ALBUMS).withPick(album)) }
        }
        return
    }
    AlertDialog(
        onDismissRequest = { onDone(null) },
        title = { Text("Add to a card") },
        text = {
            AddToCardChoices(all.orEmpty().filter { it.takesPicks }, album, onNew = { naming = true }) { card ->
                val on = card.picks.any { it.holds(album) }
                AppLog.i("Cards", "${album.id} ${if (on) "taken off" else "put on"} \"${card.title}\" by hand")
                save(if (on) "Taken off ${card.title}" else "Added to ${card.title}") {
                    // As it is now, not as the list showed it.
                    graph.pinnedCards.get(card.id)?.migrated()?.let { graph.pinnedCards.update(if (on) it.withoutPick(album) else it.withPick(album)) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Cancel") } },
    )
}

@Composable
internal fun AddToCardChoices(cards: List<PinnedCard>, album: Album, onNew: () -> Unit, onPick: (PinnedCard) -> Unit) {
    LazyColumn {
        item(key = "new") { ActionLine(Icons.Rounded.Add, "New card", "A row of its own on Home", tag = "addToNewCard", onClick = onNew) }
        items(cards, key = { it.id }) { card ->
            val on = card.picks.any { it.holds(album) }
            ActionLine(Icons.Outlined.ViewDay, card.title, if (on) "It's on this card. Tap to take it off." else card.detail, tag = "addToCard", accent = on) { onPick(card) }
        }
    }
}
