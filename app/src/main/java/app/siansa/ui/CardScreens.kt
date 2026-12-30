package app.siansa.ui

import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ContentCopy
import kotlinx.coroutines.withContext
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material.icons.rounded.AmpStories
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.CropLandscape
import androidx.compose.material.icons.rounded.CropPortrait
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewDay
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.ViewArray
import androidx.compose.material.icons.rounded.ViewSidebar
import androidx.compose.material.icons.rounded.ViewWeek
import app.siansa.mix.CardKind
import app.siansa.mix.CustomCard
import app.siansa.mix.cardProblem
import kotlinx.coroutines.launch

/** A card of your own from Made for you (issue #274): today's songs for it, ready to play like an album. */
@Composable
fun CardScreen(nav: NavController, id: String) {
    val graph = LocalGraph.current
    var round by remember { mutableIntStateOf(0) }
    val card by loadState("card-$id") { graph.cards.get(id) ?: error("This card was removed") }
    val c = card.valueOrNull()
    val songs by loadStateFresh("card-songs-$id-$round-${c?.hashCode()}") {
        c?.let { graph.cards.songs(it, fresh = round > 0) }
    }
    val title = pageTitle(c?.title, card, "Made for you")
    val colors = tileColors(id)
    CollectionPage(
        nav = nav,
        title = title,
        color = CoverPaint.page(colors.first),
        songs = songs.valueOrNull(),
        error = (card as? Load.Err)?.message ?: (songs as? Load.Err)?.message,
        saveAsPlaylist = true,
        cover = { m -> GeneratedCover(title, colors, m) },
        // Its name is on its cover, and Play takes the cover's colour, as every page with a drawn cover.
        showTitle = false,
        coverColour = colors.first,
        tones = tonesOf(colors),
        header = {
            CollectionByline(null, null, null, listOfNotNull("Made for you", c?.detail, songs.valueOrNull()?.let { "${it.size} songs" }).joinToString(" · "))
        },
        // A card that was removed can't be pinned or picked again.
        pinRoute = if (c == null) "" else null,
        onNewPicks = if (c != null) ({ round++ }) else null,
    )
}

/**
 * Settings › Home › Cards: Made for you cards (issue #274) and custom cards pinned to Home (issue #622), each under its
 * own heading on one page.
 */
@Composable
fun CardsSettingsScreen(nav: NavController) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val cards by graph.cards.state.collectAsStateWithLifecycle()
    val pinned by graph.pinnedCards.state.collectAsStateWithLifecycle()
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<CustomCard?>(null) }
    LaunchedEffect(Unit) { graph.cards.all(); graph.pinnedCards.all() }

    Screen(title = "Cards", nav = nav) { padding ->
        Column(
            Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState()).endBehindBars().padding(Space.Page),
            verticalArrangement = Arrangement.spacedBy(Space.Medium),
        ) {
            Heading("Made for you")
            Hint("Cards shown on Home under Made for you, after the mixes. Each gets new songs every day; tap a name to change it.")
            val list = cards.orEmpty()
            if (list.isEmpty()) Hint("No cards yet.")
            list.forEachIndexed { i, card ->
                if (i > 0) HorizontalDivider()
                Row(Modifier.fillMaxWidth().testTag("card-${card.id}"), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable { renaming = card }) {
                        Text(card.title, style = TextStyles.Body)
                        Hint("${card.kind.label} · ${card.detail}")
                    }
                    IconButton(onClick = { renaming = card }) { Icon(Icons.Rounded.Edit, "Rename ${card.title}") }
                    IconButton(onClick = { scope.launch { graph.cards.move(card.id, -1) } }, enabled = i > 0) { Icon(Icons.Rounded.KeyboardArrowUp, "Move up") }
                    IconButton(onClick = { scope.launch { graph.cards.move(card.id, 1) } }, enabled = i < list.size - 1) { Icon(Icons.Rounded.KeyboardArrowDown, "Move down") }
                    IconButton(onClick = { scope.launch { graph.cards.remove(card.id) } }) { Icon(Icons.Rounded.Delete, "Remove ${card.title}") }
                }
            }
            Button(onClick = { adding = true }, modifier = Modifier.testTag("addCard")) {
                Icon(Icons.Rounded.Add, null)
                Text("Add a card", Modifier.padding(start = Space.Small))
            }

            Spacer(Modifier.height(Space.Medium))
            HorizontalDivider()
            Heading("Custom cards")
            Hint("Cards of your own on Home, in Your cards. A card lists songs or albums by a sound you describe, or by rules like a record label, years or a genre. Tap a card to change it.")
            // Your own notices (issue #1234) are kept with them, and listed under Notices.
            val pins = pinned.orEmpty().filter { !it.notice }
            if (pins.isEmpty()) Hint("No custom cards yet.")
            pins.forEachIndexed { i, card ->
                if (i > 0) HorizontalDivider()
                Row(Modifier.fillMaxWidth().testTag("pinned-${card.id}"), verticalAlignment = Alignment.CenterVertically) {
                    Icon(lookIcon(card.homeLook), null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f).padding(start = Space.Medium).clickable { nav.navigate("settings/cards/edit/${card.id}") }) {
                        Text(card.title, style = TextStyles.Body)
                        Hint("${card.homeLook.label} · ${card.detail}")
                    }
                    SiansaSwitch(checked = card.shown, onCheckedChange = { on -> scope.launch { graph.pinnedCards.setShown(card.id, on) } }, modifier = Modifier.testTag("pinnedShown-${card.id}"))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    IconButton(onClick = { nav.navigate("settings/cards/edit/${card.id}") }) { Icon(Icons.Rounded.Edit, "Change ${card.title}") }
                    // A copy under it with everything it has, opened to change.
                    IconButton(onClick = {
                        scope.launch {
                            val copy = graph.pinnedCards.duplicate(card.id) ?: return@launch
                            withContext(kotlinx.coroutines.Dispatchers.Main) { nav.navigate("settings/cards/edit/${copy.id}") }
                        }
                    }, modifier = Modifier.testTag("pinnedDuplicate-${card.id}")) { Icon(Icons.Rounded.ContentCopy, "Duplicate ${card.title}") }
                    IconButton(onClick = { scope.launch { graph.pinnedCards.move(card.id, -1) } }, enabled = i > 0) { Icon(Icons.Rounded.KeyboardArrowUp, "Move up") }
                    IconButton(onClick = { scope.launch { graph.pinnedCards.move(card.id, 1) } }, enabled = i < pins.size - 1) { Icon(Icons.Rounded.KeyboardArrowDown, "Move down") }
                    IconButton(onClick = { scope.launch { graph.pinnedCards.remove(card.id) } }) { Icon(Icons.Rounded.Delete, "Remove ${card.title}") }
                }
            }
            Button(onClick = { nav.navigate("settings/cards/edit/new") }, modifier = Modifier.testTag("addPinnedCard")) {
                Icon(Icons.Rounded.Add, null)
                Text("Add a custom card", Modifier.padding(start = Space.Small))
            }
        }
    }

    if (adding) AddCardDialog(onDismiss = { adding = false }) { card -> scope.launch { graph.cards.add(card) }; adding = false }
    renaming?.let { card ->
        var name by remember(card.id) { mutableStateOf(card.title) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename card") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name on Home") }, shape = FieldShape.Line) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    scope.launch { graph.cards.rename(card.id, name) }
                    renaming = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
}

/** The small picture for a look, in Settings and the editor. */
internal fun lookIcon(look: app.siansa.data.HomeLook) = when (look.now) {
    app.siansa.data.HomeLook.BANNER -> Icons.Rounded.ViewDay
    app.siansa.data.HomeLook.CAROUSEL -> Icons.Rounded.ViewCarousel
    app.siansa.data.HomeLook.STORIES -> Icons.Rounded.AmpStories
    app.siansa.data.HomeLook.SPOTLIGHT -> Icons.Rounded.CropPortrait
    app.siansa.data.HomeLook.WIDE -> Icons.Rounded.CropLandscape
    app.siansa.data.HomeLook.LIST -> Icons.Rounded.FormatListBulleted
    app.siansa.data.HomeLook.GRID -> Icons.Rounded.ViewAgenda
    app.siansa.data.HomeLook.COVER_GRID -> Icons.Rounded.GridView
    app.siansa.data.HomeLook.BROWSE -> Icons.Rounded.ViewWeek
    app.siansa.data.HomeLook.STRIP -> Icons.Rounded.ViewArray
    app.siansa.data.HomeLook.CENTRE -> Icons.Rounded.ViewSidebar
    app.siansa.data.HomeLook.LEAD -> Icons.Rounded.AutoAwesomeMosaic
    app.siansa.data.HomeLook.PLAIN -> Icons.Rounded.CropSquare
    else -> Icons.Rounded.ViewColumn
}

/** Picking what a new card shows: a kind, and a genre or years where it needs one. */
@Composable
private fun AddCardDialog(onDismiss: () -> Unit, onAdd: (CustomCard) -> Unit) {
    val graph = LocalGraph.current
    var kind by remember { mutableStateOf(CardKind.FORGOTTEN) }
    var genre by remember { mutableStateOf<String?>(null) }
    var from by remember { mutableStateOf("") }
    var to by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    val genres by loadState("card-genres") { if (graph.library.isSynced) graph.library.genres(40).map { it.name } else emptyList() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a card") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                CardKind.entries.forEach { k ->
                    Row(
                        Modifier.fillMaxWidth().selectable(kind == k, role = androidx.compose.ui.semantics.Role.RadioButton) { kind = k; problem = null },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PickMark(kind == k, roomy = true)
                        Column {
                            Text(k.label, style = TextStyles.Body)
                            Hint(k.hint)
                        }
                    }
                }
                when (kind) {
                    CardKind.GENRE -> {
                        val names = genres.valueOrNull().orEmpty()
                        if (names.isEmpty()) Hint("Sync your library first to pick a genre.")
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = Space.Small), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                            names.forEach { g -> SiansaChip(selected = genre == g, onClick = { genre = g }, label = { Text(g) }) }
                        }
                    }
                    CardKind.YEARS -> {
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = Space.Small), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                            listOf(1960, 1970, 1980, 1990, 2000, 2010, 2020).forEach { d ->
                                SiansaChip(
                                    selected = from == "$d" && to == "${d + 9}",
                                    onClick = { from = "$d"; to = "${d + 9}" },
                                    label = { Text("${d % 100}s".padStart(3, '0')) },
                                )
                            }
                        }
                        Row(Modifier.padding(top = Space.Small), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                            OutlinedTextField(from, { from = it.filter(Char::isDigit).take(4) }, label = { Text("From") }, singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), shape = FieldShape.Line)
                            OutlinedTextField(to, { to = it.filter(Char::isDigit).take(4) }, label = { Text("To") }, singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), shape = FieldShape.Line)
                        }
                    }
                    else -> Unit
                }
                problem?.let { ErrorText(it) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val card = CustomCard.new(kind, genre = genre.takeIf { kind == CardKind.GENRE }, fromYear = from.toIntOrNull().takeIf { kind == CardKind.YEARS }, toYear = to.toIntOrNull().takeIf { kind == CardKind.YEARS })
                problem = cardProblem(card)
                if (problem == null) onAdd(card)
            }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
