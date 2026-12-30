package app.siansa.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import app.siansa.mix.canLose
import app.siansa.mix.withPicksFrom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The albums picked by hand, in their order, and the field that finds more: a tap puts one on the card. */
@Composable
internal fun PicksBox(card: PinnedCard, onChange: (PinnedCard) -> Unit) {
    val graph = LocalGraph.current
    PicksBox(card, onChange) { query -> delay(TYPING_MS); graph.library.search(query).albums }
}

@Composable
internal fun PicksBox(card: PinnedCard, onChange: (PinnedCard) -> Unit, find: suspend (String) -> List<Album>) {
    var query by remember { mutableStateOf("") }
    // The last answer stays while the next is looked for, so the list doesn't blink with each letter.
    var found by remember { mutableStateOf<List<Album>?>(null) }
    LaunchedEffect(query) { found = if (query.isBlank()) null else find(query) }
    BuilderBox(Modifier.testTag("picksBox")) {
        Column(Modifier.padding(vertical = Space.Small)) {
            if (card.picks.isNotEmpty()) PickedAlbums(card.picks) { onChange(card.copy(picks = it)) }
            BuilderSearch(query, "Add an album", "albumPickerSearch") { query = it }
            val more = found?.filter { album -> card.picks.none { it.holds(album) } }
            var most by remember(query) { mutableIntStateOf(FOUND_MOST) }
            if (more?.isEmpty() == true) Hint("Nothing found.", Modifier.padding(horizontal = Space.Page))
            more?.take(most)?.forEach { album -> key(album.id) { MediaRow(album.name, album.artist, album.coverArt, { onChange(card.withPick(album)) }) } }
            if (more != null && more.size > most) MoreFound { most += FOUND_MOST }
        }
    }
}

/** The search inside a box of the card's page: as tall as the page's other fields, where [FindField] is a list's own. */
@Composable
internal fun BuilderSearch(query: String, words: String, tag: String, onQuery: (String) -> Unit) = OutlinedTextField(
    query, onQuery, singleLine = true, shape = FieldShape.Line, leadingIcon = { Icon(Icons.Rounded.Search, null) },
    trailingIcon = if (query.isEmpty()) null else ({ IconButton(onClick = { onQuery("") }) { Icon(Icons.Rounded.Close, "Clear") } }),
    placeholder = { Text(words) }, modifier = Modifier.fillMaxWidth().padding(horizontal = Space.Medium, vertical = Space.Small).testTag(tag),
)

/** So many of what's found show at once, so the page stays short: typing more narrows it down, and [MoreFound] shows as many again. */
internal const val FOUND_MOST = 6

/** Under what's found, while there is more of it than shows. */
@Composable
internal fun MoreFound(onMore: () -> Unit) = TextButton(onMore, Modifier.padding(horizontal = Space.Small).testTag("moreFound")) { Text("More") }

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

    Column(Modifier.fillMaxWidth()) {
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
                    // Out of the list being dragged as well, which is what's written when that ends.
                    IconButton(onClick = { items = items.filterNot { it.id == pick.id }; change(saved.filterNot { it.id == pick.id }) }) {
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

private const val TYPING_MS = 200L

/**
 * Add to a card, from an album's +: one of the album cards made here, or a new one named on the spot. A card that has it
 * takes it off. [onDone] gets what to say, or null when nothing was done.
 */
@Composable
internal fun AddToCardDialog(opened: Album, onDone: (String?) -> Unit) {
    val graph = LocalGraph.current
    val all by graph.pinnedCards.state.collectAsStateWithLifecycle()
    // The album lists show for every id: a pick whose id changed, or became another library's copy, is still this album.
    var albums by remember { mutableStateOf<Map<String, Album>?>(null) }
    val album = albums?.get(opened.id) ?: opened
    LaunchedEffect(Unit) { graph.pinnedCards.all(); albums = graph.library.shownAlbumsById() }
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
            AddToCardChoices(albums?.let { known -> all.orEmpty().filter { it.takesPicks }.map { it.withPicksFrom(known) } }.orEmpty(), album, onNew = { naming = true }) { card ->
                val on = card.picks.any { it.holds(album) }
                if (on && !card.canLose(album)) return@AddToCardChoices onDone("It's all that's on ${card.title}. Delete the card on its own page.")
                AppLog.i("Cards", "${album.id} ${if (on) "taken off" else "put on"} \"${card.title}\" by hand")
                save(if (on) "Taken off ${card.title}" else "Added to ${card.title}") {
                    // As it is now, not as the list showed it.
                    graph.pinnedCards.get(card.id)?.migrated()?.withPicksFrom(albums.orEmpty())?.let {
                        if (!on) graph.pinnedCards.update(it.withPick(album)) else if (it.canLose(album)) graph.pinnedCards.update(it.withoutPick(album))
                    }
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
            ActionLine(Icons.Outlined.ViewDay, card.title, if (!on) card.detail else if (card.canLose(album)) "It's on this card. Tap to take it off." else "The only album on this card", tag = "addToCard", accent = on) { onPick(card) }
        }
    }
}
