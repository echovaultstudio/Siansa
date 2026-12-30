package app.siansa.ui

import androidx.compose.material3.MaterialTheme
import app.siansa.net.wordsReady
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.navigation.NavController
import app.siansa.log.AppLog
import app.siansa.mix.CardContents
import app.siansa.mix.withoutEmptyRules
import app.siansa.mix.madeOf
import app.siansa.mix.media
import app.siansa.mix.CardRule
import app.siansa.mix.CardMedia
import app.siansa.mix.CardLook
import app.siansa.mix.BeatsKind
import app.siansa.mix.BOOK_SORTS
import app.siansa.mix.CardSort
import app.siansa.mix.CardSource
import app.siansa.mix.MAX_SIZE
import app.siansa.mix.PinnedCard
import app.siansa.mix.RuleField
import app.siansa.mix.CardCount
import app.siansa.mix.RuleSpot
import app.siansa.mix.adding
import app.siansa.mix.pinnedCardProblem
import app.siansa.mix.withPicksFrom
import app.siansa.mix.withRule
import app.siansa.mix.withoutRule
import app.siansa.mix.words
import kotlinx.coroutines.launch

/**
 * Making or changing a custom card (issue #663), all of it on one page: its name, what it's made of ([CardMedia]), then
 * what that has to set (rules, picked albums, mixes, a radio, a page to pin), its order and its look. Nothing opens over
 * the page: a rule is changed under its own line, and a search shows what it finds under its field. [id] "new" starts a
 * new card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CardEditorScreen(nav: NavController, id: String) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    // "radio:<page>": a new card of that favourite radio, from the radio's page.
    val fromRadio = id.removePrefix("radio:").takeIf { id.startsWith("radio:") }?.let { android.net.Uri.decode(it) }
    // "notice": a new notice of your own (issue #1234), the pills at the top of Home.
    val isNew = id == "new" || id == "notice" || fromRadio != null
    var card by remember {
        mutableStateOf<PinnedCard?>(
            if (fromRadio != null) {
                val title = graph.favouriteRadios.all.value.firstOrNull { it.route == fromRadio }?.title.orEmpty()
                PinnedCard.new(title).copy(source = app.siansa.mix.CardSource.RADIO, radio = fromRadio, radioTitle = title, look = app.siansa.mix.CardLook.GRID)
            } else if (id == "notice") PinnedCard.new().copy(notice = true, sort = app.siansa.mix.CardSort.NEWEST, size = PinnedCard.SIZE)
            else if (isNew) PinnedCard.new()
            // There from the first moment where the cards are read already, as Arrange Home has: the page comes in whole.
            else graph.pinnedCards.state.value?.firstOrNull { it.id == id }?.migrated(),
        )
    }
    LaunchedEffect(id) {
        // A card made before rules gets its single fields as rules here, so they can be changed one by one.
        if (!isNew && card == null) card = graph.pinnedCards.get(id)?.migrated() ?: PinnedCard.new()
        if (card?.picks?.isNotEmpty() == true) {
            val albums = graph.library.shownAlbumsById()
            card = card?.withPicksFrom(albums)
        }
    }
    var problem by remember { mutableStateOf<String?>(null) }
    var addingTo by remember { mutableStateOf<AddingTo?>(null) }
    var open by remember { mutableStateOf<RuleSpot?>(null) }
    // The page a new card pins, by the name it was picked by.
    var pin by remember { mutableStateOf<PagePin?>(null) }
    // The line whose choices show under it.
    var line by remember { mutableStateOf<EditorLine?>(null) }
    val audioMuseReady = graph.settings.current.wordsReady
    val library = remember { app.siansa.mix.RuleLibrary(graph) }
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val choices by loadState("card-choices") { ruleChoices(graph, library) }
    val count = rememberCardCount(card, library)

    // Once: the page is still there, and its buttons with it, while the card is written and the page fades out.
    var saving by remember { mutableStateOf(false) }

    fun save() {
        if (saving) return
        // A rule added and never given a value says nothing: it goes, rather than stop the card from being saved.
        val done = (card ?: return).withoutEmptyRules()
        card = done
        open = null
        problem = pinnedCardProblem(done, audioMuseReady, booksReady = graph.settings.current.booksReady)
        if (problem != null) return
        saving = true
        scope.launch {
            // A new card is a row of its own, first on Home.
            val saved = cardSaved({ problem = it }) {
                if (!isNew) graph.pinnedCards.update(done) else if (done.notice) graph.pinnedCards.add(done) else graph.pinnedCards.addFirst(done)
            }
            if (saved) nav.back() else saving = false
        }
    }

    // Asked before a card goes; its page goes with it.
    var takingOff by remember { mutableStateOf(false) }
    val takeOff = if (card?.source == CardSource.PAGE) TakeOff.PAGE else TakeOff.CARD
    if (takingOff) TakeOffHomeDialog(card?.title?.ifBlank { null } ?: "Your card", takeOff, onDismiss = { takingOff = false }) {
        if (!saving) {
            saving = true
            AppLog.i("Cards", "Card taken off Home on its page")
            graph.scope.launch { graph.pinnedCards.remove(id) }
            nav.back()
        }
    }

    Screen(
        title = when {
            card?.notice == true -> if (isNew) "New notice" else "Edit notice"
            isNew -> "New card"
            else -> "Edit card"
        },
        nav = nav,
        actions = { TextButton(onClick = ::save, modifier = Modifier.testTag("cardEditorSave")) { Text(if (isNew) "Add" else "Save") } },
    ) { padding ->
        val c = card ?: return@Screen
        fun change(new: PinnedCard) { card = new; problem = null }
        fun toggle(which: EditorLine) { line = if (line == which) null else which }
        // What's missing stays in view under the title bar, wherever the page is, as Save is there.
        Column(Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize()) {
        problem?.let { ErrorText(it, Modifier.testTag("cardProblem")) }
        Column(
            Modifier
                .weight(1f)
                .imePadding()
                .verticalScroll(rememberScrollState()).endBehindBars()
                .padding(horizontal = Space.Page)
                .padding(bottom = Space.Section)
                .navigationBarsPadding()
                .testTag("cardEditor"),
        ) {
            OutlinedTextField(c.title, { change(c.copy(title = it)) }, singleLine = true,
                label = { Text("Name") }, placeholder = { if (c.notice) Text("new releases") },
                modifier = Modifier.fillMaxWidth().testTag("pinnedTitle"), shape = FieldShape.Line)
            if (c.notice) {
                val words = c.title.ifBlank { "new releases" }
                Hint("Shows as \"${if (c.noticeCount) "12 $words" else words}\"", Modifier.padding(horizontal = Space.Page, vertical = Space.Tight))
                // Off, only the words are on the pill.
                SwitchRow("Number", c.noticeCount, tag = "noticeCount") { change(c.copy(noticeCount = it)) }
            }
            if (c.notice) {
                // Its icon on the pill: Auto is an album for albums and a note for songs.
                ValueLine("Icon", NoticeIcons.all.firstOrNull { it.first == c.noticeIcon }?.third ?: "Auto", line == EditorLine.ICON, "cardIconLine") { toggle(EditorLine.ICON) }
                if (line == EditorLine.ICON) Choices { NoticeIconPicker(c.noticeIcon) { change(c.copy(noticeIcon = it)) } }
                // Its colour (issue #1733): Auto is the colour that suits the icon, a heart red, a star gold.
                ValueLine("Icon colour", noticeIconChoice(c.noticeColour).label, line == EditorLine.COLOUR, "cardColourLine") { toggle(EditorLine.COLOUR) }
                if (line == EditorLine.COLOUR) Choices {
                    NoticeIconColourPicker(
                        c.title.ifBlank { "Notice" }, c.noticeColour,
                        autoNoticeIconColour(app.siansa.mix.Notice(app.siansa.mix.NoticeKind.CUSTOM, "", "", "", c.noticeIconKey)),
                        "ownNoticeIconColour",
                    ) { change(c.copy(noticeColour = it)) }
                }
            }

            // What a page pinned before shows is that page: only its name and its look can change.
            val page = c.source == CardSource.PAGE && !isNew
            if (page) Hint(c.detail, Modifier.padding(horizontal = Space.Page, vertical = Space.Small))
            // Right under its name: how the card looks on Home.
            if (!c.notice) {
                EditorHeading("Look")
                CardLookLines(c, settings.homeColour, ::change)
            }
            if (!page) {
                EditorHeading("Media")
                // A notice counts songs or albums from the library.
                val kinds = when {
                    c.notice -> listOf(CardMedia.SONGS, CardMedia.ALBUMS)
                    settings.booksReady || c.contents.fromBooks -> CardMedia.entries
                    else -> CardMedia.entries.filterNot { it.contents.fromBooks }
                }
                ChipRow(kinds, c.media, { it.label }, "kind") { open = null; addingTo = null; pin = null; change(c.madeOf(it)) }
            }
            val ruled = c.byRules
            when (c.media) {
                CardMedia.PIN -> if (!page) Column(Modifier.padding(top = Space.Medium)) {
                    PinBox(pin) { picked ->
                        pin = picked
                        val pinned = picked?.let { PinnedCard.ofPage(it.route, it.title, it.cover) }
                        change(if (pinned == null) c.copy(page = "", pageCover = null)
                            else c.copy(title = c.title.ifBlank { pinned.title }, page = pinned.page, pageCover = pinned.pageCover, contents = pinned.contents, look = pinned.look))
                    }
                }
                // Which of Siansa Beats' mixes.
                CardMedia.MIXES -> {
                    val beatsOn by app.siansa.net.BeatsSound.mixes.collectAsStateWithLifecycle()
                    EditorHeading("Mixes")
                    if (!beatsOn || !settings.beatsFor(app.siansa.data.BeatsUse.MIXES)) Hint("Needs Siansa Beats' mixes: Settings › Services.")
                    Wrapped {
                        BeatsKind.entries.forEach { kind ->
                            val on = kind.id in c.beats
                            SiansaChip(selected = on, onClick = { change(c.copy(beats = BeatsKind.entries.filter { if (it == kind) !on else it.id in c.beats }.map { it.id })) },
                                label = { Text(kind.label) }, modifier = Modifier.testTag("beatsKind-${kind.id}"))
                        }
                    }
                }
                // One of the radios hearted on their page.
                CardMedia.RADIO -> {
                    val radios by graph.favouriteRadios.all.collectAsStateWithLifecycle()
                    EditorHeading("Radio")
                    if (radios.isEmpty()) Hint("Heart a radio on its page first.")
                    Wrapped {
                        radios.forEach { r ->
                            SiansaChip(
                                selected = c.radio == r.route,
                                onClick = { change(c.copy(radio = r.route, radioTitle = r.title, title = c.title.ifBlank { r.title })) },
                                label = { Text(r.title) },
                                leadingIcon = { Icon(Icons.Rounded.Radio, null, Modifier.size(IconSize.Small)) },
                                modifier = Modifier.testTag("cardRadio"),
                            )
                        }
                    }
                }
                CardMedia.SOUND -> {
                    EditorHeading("Sound")
                    if (!audioMuseReady) Hint("Needs Siansa Beats 0.26 or newer, or AudioMuse-AI: Settings › Services.")
                    OutlinedTextField(c.sound, { change(c.copy(sound = it)) }, placeholder = { Text("rainy jazz piano") }, modifier = Modifier.fillMaxWidth().testTag("pinnedSound"), shape = FieldShape.Block)
                }
                CardMedia.BOOKS, CardMedia.PODCASTS, CardMedia.PROGRESS -> if (!settings.booksReady) Hint("Needs Audiobookshelf: Settings › Services.")
                CardMedia.SONGS, CardMedia.ALBUMS -> {
                    if (c.takesPicks) {
                        EditorHeading("Picks")
                        PicksBox(c, ::change)
                    }
                    val known = choices.valueOrNull() ?: RuleChoices()
                    RulesPart(
                        c, count, ::change, open, addingTo,
                        // A tap on the open one closes it.
                        onOpen = { spot -> addingTo = null; open = spot.takeIf { it != open } },
                        onRemove = { open = null; addingTo = null; change(c.withoutRule(it)) },
                        editor = { spot, rule ->
                            val without = rememberCardCount(c.withoutRule(spot), library)
                            RuleEditor(rule, known, count?.let { ruleCount(c, it, without) }, names = { field, text -> namesFor(graph, field, text) },
                                onChange = { change(c.withRule(spot, it)) }) { open = null; card?.let { change(it.withoutEmptyRules()) } }
                        },
                        picker = {
                            RulePicker(c.contents, known, onClose = { addingTo = null }) { rule ->
                                AppLog.d("Cards", "Rule added: ${rule.field.label}")
                                val (with, spot) = c.adding(rule, addingTo?.group)
                                addingTo = null
                                change(with)
                                // One that's whole already, such as a genre found by its name, needs nothing more.
                                if (rule.problem != null) open = spot
                            }
                        },
                    ) { open = null; addingTo = AddingTo(it) }
                }
            }

            // A page's order and how many are its own, a Siansa Beats mix's too; albums picked by hand alone are all there, in theirs.
            val radio = c.media == CardMedia.RADIO
            if (radio || c.contents.fromBooks && !page || ruled && (c.hasRule || c.picks.isEmpty())) {
                EditorHeading("Order")
                if (!radio) SwipeChoice(if (c.contents.fromBooks) BOOK_SORTS else CardSort.entries, c.sort, { it.label }, { "sort-$it" }) { change(c.copy(sort = it)) }
                ValueLine("Max", "${c.size}", line == EditorLine.MAX, "cardMaxLine") { toggle(EditorLine.MAX) }
                if (line == EditorLine.MAX) Choices {
                    NumberField("Max", c.size.toString(), Modifier.fillMaxWidth().testTag("cardSize")) { v ->
                        change(c.copy(size = v.toIntOrNull()?.coerceIn(0, if (radio) PinnedCard.SIZE else MAX_SIZE) ?: 0))
                    }
                }
            }
            // Last, as Reset is in a row's cog. A notice of your own goes from Notices, where they're listed.
            if (!isNew && !c.notice) TakeOffButton(takeOff, Modifier.padding(top = Space.Page)) { takingOff = true }
        }
        }
    }
}

/** The lines of the page whose choices open under them. */
private enum class EditorLine { ICON, COLOUR, MAX }

/** The choices under a line that's open. */
@Composable
private fun Choices(content: @Composable () -> Unit) =
    Column(Modifier.fillMaxWidth().padding(bottom = Space.Medium), verticalArrangement = Arrangement.spacedBy(Space.Small)) { content() }

/** The card's rules under their heading, which says whether all of them must match once there are two, and what they find ([RulesBox]). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RulesPart(
    card: PinnedCard, count: CardCount?, onChange: (PinnedCard) -> Unit, open: RuleSpot? = null, adding: AddingTo? = null,
    onOpen: (RuleSpot) -> Unit = {}, onRemove: (RuleSpot) -> Unit = {},
    editor: @Composable (RuleSpot, CardRule) -> Unit = { _, _ -> }, picker: @Composable () -> Unit = {}, onAdd: (group: Int?) -> Unit = {},
) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.Small), itemVerticalAlignment = Alignment.CenterVertically) {
            EditorHeading("Rules")
            // One group left alone has a mode too: all of its rules, or any.
            if (card.rules.size + card.groups.size > 1 || card.groups.any { it.rules.size > 1 }) {
                // The heading has more room above it than below: as much lower, the chips are level with its word.
                val level = Modifier.padding(top = Space.Medium)
                SiansaChip(selected = card.matchAll, onClick = { onChange(card.copy(matchAll = true)) }, label = { Text("All") }, modifier = level.testTag("matchAll"))
                SiansaChip(selected = !card.matchAll, onClick = { onChange(card.copy(matchAll = false)) }, label = { Text("Any") }, modifier = level.testTag("matchAny"))
            }
        }
        RulesBox(card, onOpen, onRemove, open, adding, editor, picker, onAdd)
        count?.let { Text(it.words(card), style = TextStyles.Detail, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("cardCount")) }
    }
}

/** "38 albums · 52 without": what all of the card's rules leave, as they are now, and what the others would without this one. */
internal fun ruleCount(card: PinnedCard, count: CardCount, without: CardCount? = null): String = count.matching.let { n ->
    "$n " + (if (card.contents == CardContents.ALBUMS) (if (n == 1) "album" else "albums") else if (n == 1) "song" else "songs") + without?.takeIf { card.everyRule.size > 1 }?.let { " · ${it.matching} without" }.orEmpty()
}

private suspend fun ruleChoices(graph: app.siansa.AppGraph, library: app.siansa.mix.RuleLibrary): RuleChoices {
    val lists = graph.library.whole { graph.library.playlists() }.map { it.id to it.name } + graph.localPlaylists.all().map { it.id to it.name }
    val stars = graph.settings.current.stars.on && graph.ratings.kept
    if (!graph.library.isSynced) return RuleChoices(playlists = lists, stars = stars)
    return RuleChoices(graph.library.genres(GENRES).map { it.name }, graph.library.labels(LABELS), library.allFileTypes(), lists, stars)
}

/** The library's artists or albums that [text] finds, for a rule on one. */
private suspend fun namesFor(graph: app.siansa.AppGraph, field: RuleField, text: String): List<String> = when (field) {
    RuleField.ARTIST -> graph.library.search(text).artists.map { it.name }
    RuleField.ALBUM -> graph.library.search(text).albums.map { it.name }
    else -> emptyList()
}

private const val GENRES = 500
private const val LABELS = 500

/**
 * How many are on [card], counted again a moment after each change; the last answer stays until the next is there. Null
 * for a card that isn't made by rules or picks, or while it has none.
 */
@Composable
private fun rememberCardCount(card: PinnedCard?, library: app.siansa.mix.RuleLibrary): CardCount? {
    val graph = LocalGraph.current
    var count by remember { mutableStateOf<CardCount?>(null) }
    val asks = card != null && card.byRules && (card.hasRule || card.picks.isNotEmpty())
    // Not its name or its look: those change nothing of what's on it.
    LaunchedEffect(card?.contentKey, asks) {
        if (card == null || !asks || !graph.library.isSynced) { count = null; return@LaunchedEffect }
        kotlinx.coroutines.delay(COUNT_MS)
        // A rule just added has no value yet: the others say what's there until it has one.
        val whole = card.copy(rules = card.rules.filter { it.problem == null }, groups = card.groups.map { g -> g.copy(rules = g.rules.filter { it.problem == null }) }.filter { it.rules.isNotEmpty() })
        count = try {
            library.count(whole)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Cards", "What's on the card couldn't be counted: ${e.message}")
            null
        }
    }
    return count
}

private const val COUNT_MS = 200L

/** Whether what's on it is up to rules and picked albums. */
private val PinnedCard.byRules: Boolean get() = source == CardSource.LIBRARY && !contents.fromBooks

/** A part of the page, as a row's sheet has them (the same design). */
@Composable
private fun EditorHeading(text: String) = SheetPart(text)

@OptIn(ExperimentalLayoutApi::class)
/** The icons a notice can have, as chips ([NoticeIcons]); [chosen] "" is Auto. */
@Composable
internal fun NoticeIconPicker(chosen: String, onPick: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.Small), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
        SiansaChip(selected = chosen.isBlank() || NoticeIcons.of(chosen) == null, onClick = { onPick("") }, label = { Text("Auto") },
            modifier = Modifier.testTag("noticeIcon-auto"))
        NoticeIcons.all.forEach { (key, icon, name) ->
            SiansaChip(selected = chosen == key, onClick = { onPick(key) }, label = { Icon(icon, name, Modifier.size(IconSize.Normal)) },
                modifier = Modifier.testTag("noticeIcon-$key"))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Wrapped(chips: @Composable () -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.Small), verticalArrangement = Arrangement.spacedBy(Space.Small)) { chips() }

@Composable
private fun <T> ChipRow(items: List<T>, selected: T, label: (T) -> String, tag: String, onPick: (T) -> Unit) {
    Wrapped {
        items.forEach { item ->
            SiansaChip(selected = item == selected, onClick = { onPick(item) }, label = { Text(label(item)) }, modifier = Modifier.testTag("$tag-$item"))
        }
    }
}

@Composable
internal fun NumberField(label: String, value: String, modifier: Modifier = Modifier, suffix: String = "", onChange: (String) -> Unit) {
    OutlinedTextField(
        value,
        { onChange(it.filter { ch -> ch.isDigit() || ch == '.' }.take(7)) },
        label = { Text(label) },
        suffix = if (suffix.isNotEmpty()) ({ Text(suffix) }) else null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
        shape = FieldShape.Line,
    )
}
