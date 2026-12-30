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
import app.siansa.mix.ruleAt
import app.siansa.mix.showing
import app.siansa.mix.withRule
import app.siansa.mix.withoutRule
import app.siansa.mix.words
import kotlinx.coroutines.launch

/**
 * Making or changing a custom card (issue #663), on a page of its own: its name, a line for each thing to set up with
 * what's chosen, its choices opening under it as in a row's cog ([ValueLine]), one at a time, and then its rules, each
 * read as a sentence and changed in a sheet of its own ([RuleSheet]), with how many they find. [id] "new" starts a new card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CardEditorScreen(nav: NavController, id: String) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    // "radio:<page>": a new card of that favourite radio, from the radio's page.
    val fromRadio = id.removePrefix("radio:").takeIf { id.startsWith("radio:") }?.let { android.net.Uri.decode(it) }
    // "notice": a new notice of your own (issue #1234), the pills at the top of Home.
    // "beats": a new card of Siansa Beats' mixes, from Arrange Home's Create a card.
    val isNew = id == "new" || id == "notice" || id == "beats" || fromRadio != null
    var card by remember {
        mutableStateOf<PinnedCard?>(
            if (fromRadio != null) {
                val title = graph.favouriteRadios.all.value.firstOrNull { it.route == fromRadio }?.title.orEmpty()
                PinnedCard.new(title).copy(source = app.siansa.mix.CardSource.RADIO, radio = fromRadio, radioTitle = title, look = app.siansa.mix.CardLook.GRID)
            } else if (id == "notice") PinnedCard.new().copy(notice = true, sort = app.siansa.mix.CardSort.NEWEST, size = PinnedCard.SIZE)
            else if (id == "beats") PinnedCard.new().copy(source = CardSource.BEATS, look = CardLook.CAROUSEL, beats = BeatsKind.FIRST.map { it.id })
            else if (isNew) PinnedCard.new() else null,
        )
    }
    LaunchedEffect(id) {
        // A card made before rules gets its single fields as rules here, so they can be changed one by one.
        if (!isNew) card = graph.pinnedCards.get(id)?.migrated() ?: PinnedCard.new()
    }
    var problem by remember { mutableStateOf<String?>(null) }
    // The group a rule is being added to: null inside for the card's own rules.
    var addingTo by remember { mutableStateOf<AddingTo?>(null) }
    var open by remember { mutableStateOf<RuleSpot?>(null) }
    var pickingAlbums by remember { mutableStateOf(false) }
    // The line whose choices show under it.
    var line by remember { mutableStateOf<EditorLine?>(null) }
    var looking by remember { mutableStateOf(false) }
    val audioMuseReady = graph.settings.current.wordsReady
    val library = remember { app.siansa.mix.RuleLibrary(graph) }
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val choices by loadState("card-choices") { ruleChoices(graph, library) }
    val count = rememberCardCount(card, library)

    // Once: the page is still there, and its buttons with it, while the card is written and the page fades out.
    var saving by remember { mutableStateOf(false) }

    fun save() {
        if (saving) return
        val done = card ?: return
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

    Screen(
        title = when {
            card?.notice == true -> if (isNew) "New notice" else "Change the notice"
            isNew -> "New custom card"
            else -> "Change the card"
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
                label = { Text(if (c.notice && c.noticeCount) "Words after the number" else if (c.notice) "Name" else "Name on Home") },
                placeholder = { if (c.notice) Text("new releases") },
                modifier = Modifier.fillMaxWidth().testTag("pinnedTitle"), shape = FieldShape.Line)
            if (c.notice) Hint(if (c.noticeCount) "The pill says how many songs or albums the rules find, then these words: \"12 new releases\". It shows while it finds any, and a tap opens them."
                else "The pill shows only these words: \"New releases\". It shows while the rules find any, and a tap opens them.")
            // Only the words, without the number.
            if (c.notice) SwitchRow("Show the number", "Off: only the words show on the pill", c.noticeCount, tag = "noticeCount") { change(c.copy(noticeCount = it)) }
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

            // A pinned page shows what's on that page: there's nothing to set up but its name and its look.
            val page = c.source == CardSource.PAGE
            if (page) Hint("${c.detail}: what's on its page, as it is now.")
            else {
                ValueLine("Shows", c.contents.label, line == EditorLine.SHOWS, "cardShowsLine") { toggle(EditorLine.SHOWS) }
                if (line == EditorLine.SHOWS) Choices {
                    // A notice counts songs or albums from the library: not books, a sound or a radio.
                    ChipRow(if (c.notice) listOf(CardContents.SONGS, CardContents.ALBUMS) else CardContents.entries, c.contents, { it.label }, "contents") { contents ->
                        // Albums come from the library, and only by rules that albums have. Books and episodes come from
                        // Audiobookshelf, without rules (issue #782).
                        change(c.showing(contents))
                        line = null
                    }
                }
            }
            if (c.contents == CardContents.SONGS && !c.notice && !page) {
                ValueLine("Comes from", c.source.label, line == EditorLine.SOURCE, "cardSourceLine") { toggle(EditorLine.SOURCE) }
                if (line == EditorLine.SOURCE) Choices {
                    ChipRow(CardSource.OFFERED, c.source, { it.label }, "source") { source ->
                        // A Siansa Beats card starts with your own sound's mixes, as a carousel.
                        change(if (source == CardSource.BEATS && c.source != CardSource.BEATS) c.copy(source = source, look = CardLook.CAROUSEL,
                            beats = c.beats.ifEmpty { BeatsKind.FIRST.map { it.id } }) else c.copy(source = source, look = if (c.look == CardLook.CAROUSEL) CardLook.TILES else c.look))
                        line = null
                    }
                    Hint(c.source.hint)
                }
            }
            if (c.takesPicks) {
                ValueLine("Always first", if (c.picks.isEmpty()) "Pick albums" else if (c.picks.size == 1) "1 album" else "${c.picks.size} albums", line == EditorLine.PICKS, "cardPicksLine") {
                    // With none yet there's nothing to put in order: straight to picking them.
                    if (c.picks.isEmpty()) { line = EditorLine.PICKS; pickingAlbums = true } else toggle(EditorLine.PICKS)
                }
                if (line == EditorLine.PICKS && c.picks.isNotEmpty()) Choices { PicksBox(c.picks, { change(c.copy(picks = it)) }) { pickingAlbums = true } }
            }

            // A page's order and how many are its own, a Siansa Beats mix's too; albums picked by hand alone are all there, in theirs.
            val radio = c.contents == CardContents.SONGS && c.source == CardSource.RADIO
            val ordered = c.contents.fromBooks || radio || (c.byRules && (c.hasRule || c.picks.isEmpty()))
            if (ordered && !page) {
                ValueLine("Order", if (radio) "At most ${c.size}" else "${c.sort.label}, at most ${c.size}", line == EditorLine.ORDER, "cardOrderLine") { toggle(EditorLine.ORDER) }
                if (line == EditorLine.ORDER) Choices {
                    if (!radio) ChipRow(if (c.contents.fromBooks) BOOK_SORTS else CardSort.entries, c.sort, { it.label }, "sort") { change(c.copy(sort = it)) }
                    NumberField(if (radio) "How many songs, at most" else "How many, at most", c.size.toString(), Modifier.fillMaxWidth().testTag("cardSize")) { v ->
                        change(c.copy(size = v.toIntOrNull()?.coerceIn(0, if (radio) PinnedCard.SIZE else MAX_SIZE) ?: 0))
                    }
                }
            }
            if (!c.notice) ValueLine("Look", c.homeRow.look.label, false, "cardLookLine") { looking = true }

            if (page) {
                // Nothing more to set up.
            } else if (c.contents.fromBooks) {
                if (!graph.settings.current.booksReady) Hint("Needs Audiobookshelf, set up in Settings › Services.")
            } else if (radio) {
                // One of the radios hearted on their page.
                val radios by graph.favouriteRadios.all.collectAsStateWithLifecycle()
                EditorHeading("Radio")
                if (radios.isEmpty()) Hint("No favourite radios yet: tap the heart on a radio's page first.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.Small), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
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
            } else if (c.source == CardSource.BEATS && c.contents == CardContents.SONGS) {
                // Which of Siansa Beats' mixes, each on or off.
                val beatsOn by app.siansa.net.BeatsSound.mixes.collectAsStateWithLifecycle()
                EditorHeading("Mixes")
                if (!beatsOn || !graph.settings.current.beatsFor(app.siansa.data.BeatsUse.MIXES)) Hint("Needs Siansa Beats making Home's mixes, set up in Settings › Services.")
                BeatsKind.entries.forEach { kind ->
                    SwitchRow(kind.label, kind.hint, kind.id in c.beats, tag = "beatsKind-${kind.id}") { on ->
                        change(c.copy(beats = BeatsKind.entries.filter { if (it == kind) on else it.id in c.beats }.map { it.id }))
                    }
                }
            } else if (c.source == CardSource.SOUND && c.contents == CardContents.SONGS) {
                EditorHeading("Sound")
                if (!audioMuseReady) Hint("Needs the search by words: Siansa Beats 0.26 or newer, or AudioMuse-AI (Settings › Services).")
                OutlinedTextField(c.sound, { change(c.copy(sound = it)) }, label = { Text("The sound") }, placeholder = { Text("rainy jazz piano") }, modifier = Modifier.fillMaxWidth().testTag("pinnedSound"), shape = FieldShape.Block)
            } else {
                RulesPart(c, count, ::change, onOpen = { open = it }) { addingTo = AddingTo(it) }
            }
        }
        }
        if (looking) CardRowSheet(c, settings.homeColour, onChange = { change(it) }, onDismiss = { looking = false })
        if (pickingAlbums) AlbumPickerSheet(c, ::change) { pickingAlbums = false }
        val known = choices.valueOrNull() ?: RuleChoices()
        addingTo?.let { to ->
            RulePickerSheet(c.contents, known, onDismiss = { addingTo = null }) { rule ->
                addingTo = null
                AppLog.d("Cards", "Rule added: ${rule.field.label}")
                val (with, spot) = c.adding(rule, to.group)
                change(with)
                // One that's whole already, such as a genre found by its name, needs nothing more.
                if (rule.problem != null) open = spot
            }
        }
        open?.let { spot ->
            val rule = c.ruleAt(spot) ?: return@let
            val without = rememberCardCount(c.withoutRule(spot), library)
            RuleSheet(
                rule, known, count?.let { ruleCount(c, it, without) }, names = { field, text -> namesFor(graph, field, text) },
                onChange = { change(c.withRule(spot, it)) }, onRemove = { open = null; change(c.withoutRule(spot)) },
                // Closed without a value, it says nothing: it goes, rather than stop the card from being saved.
                onDone = { open = null; card?.let { now -> if (now.ruleAt(spot)?.problem != null) change(now.withoutRule(spot)) } },
            )
        }
    }
}

private class AddingTo(val group: Int?)

/** The lines of the page whose choices open under them. */
private enum class EditorLine { ICON, COLOUR, SHOWS, SOURCE, PICKS, ORDER }

/** The choices under a line that's open. */
@Composable
private fun Choices(content: @Composable () -> Unit) =
    Column(Modifier.fillMaxWidth().padding(bottom = Space.Medium), verticalArrangement = Arrangement.spacedBy(Space.Small)) { content() }

/** The card's rules under their heading, which says whether all of them must match once there are two, and what they find. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RulesPart(card: PinnedCard, count: CardCount?, onChange: (PinnedCard) -> Unit, onOpen: (RuleSpot) -> Unit, onAdd: (group: Int?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.Small)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.Small), itemVerticalAlignment = Alignment.CenterVertically) {
            EditorHeading("Rules")
            if (card.rules.size + card.groups.size > 1) {
                // The heading has more room above it than below: as much lower, the chips are level with its word.
                val level = Modifier.padding(top = Space.Medium)
                SiansaChip(selected = card.matchAll, onClick = { onChange(card.copy(matchAll = true)) }, label = { Text("every rule") }, modifier = level.testTag("matchAll"))
                SiansaChip(selected = !card.matchAll, onClick = { onChange(card.copy(matchAll = false)) }, label = { Text("any rule") }, modifier = level.testTag("matchAny"))
            }
        }
        RulesBox(card, onOpen = onOpen, onRemove = { onChange(card.withoutRule(it)) }, onAdd = onAdd)
        count?.let { Text(it.words(card), style = TextStyles.Detail, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("cardCount")) }
    }
}

/** "38 albums match, 52 without this rule": what all of the card's rules leave, as they are now, and what the others would. */
internal fun ruleCount(card: PinnedCard, count: CardCount, without: CardCount? = null): String = count.matching.let { n ->
    "$n " + (if (card.contents == CardContents.ALBUMS) (if (n == 1) "album" else "albums") else if (n == 1) "song" else "songs") + (if (n == 1) " matches" else " match") + without?.takeIf { card.everyRule.size > 1 }?.let { ", ${it.matching} without this rule" }.orEmpty()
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

@Composable
private fun <T> ChipRow(items: List<T>, selected: T, label: (T) -> String, tag: String, onPick: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.Small), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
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
