package app.siansa.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.clickable
import app.siansa.net.wordsReady
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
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
import app.siansa.mix.CardPreview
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
 * Making or changing a custom card (issue #663), on a page of its own: the card as Home will have it at the top, then its
 * name, whether it lists songs or whole albums, where they come from, the albums picked by hand, the rules the others
 * must match, each read as a sentence and changed in a sheet of its own ([RuleSheet]), and their order and how many. The
 * card at the top and the count beside a rule follow every change. [id] "new" starts a new card.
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
    var ordering by remember { mutableStateOf(false) }
    var looking by remember { mutableStateOf(false) }
    val audioMuseReady = graph.settings.current.wordsReady
    val library = remember { app.siansa.mix.RuleLibrary(graph) }
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val choices by loadState("card-choices") { ruleChoices(graph, library) }
    val preview = rememberCardPreview(card, library)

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
        Column(
            Modifier
                .padding(top = padding.calculateTopPadding())
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState()).endBehindBars(),
        ) {
        if (!c.notice) CardAsItLooks(nav, c, preview, settings) { looking = true }
        Column(
            Modifier
                .padding(horizontal = Space.Page)
                .padding(bottom = Space.Section)
                .navigationBarsPadding()
                .testTag("cardEditor"),
            verticalArrangement = Arrangement.spacedBy(Space.Medium),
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
                EditorHeading("Icon")
                NoticeIconPicker(c.noticeIcon) { change(c.copy(noticeIcon = it)) }
                // Its colour (issue #1733): Auto is the colour that suits the icon, a heart red, a star gold.
                EditorHeading("Icon colour: ${noticeIconChoice(c.noticeColour).label}")
                NoticeIconColourPicker(
                    c.title.ifBlank { "Notice" }, c.noticeColour,
                    autoNoticeIconColour(app.siansa.mix.Notice(app.siansa.mix.NoticeKind.CUSTOM, "", "", "", c.noticeIconKey)),
                    "ownNoticeIconColour",
                ) { change(c.copy(noticeColour = it)) }
            }

            // A pinned page shows what's on that page: there's nothing to set up but its name and its look.
            val page = c.source == CardSource.PAGE
            EditorHeading("Shows")
            if (page) Hint("${c.detail}: what's on its page, as it is now.")
            // A notice counts songs or albums from the library: not books, a sound or a radio.
            if (!page) ChipRow(if (c.notice) listOf(CardContents.SONGS, CardContents.ALBUMS) else CardContents.entries, c.contents, { it.label }, "contents") { contents ->
                // Albums come from the library, and only by rules that albums have. Books and episodes come from
                // Audiobookshelf, without rules (issue #782).
                change(c.showing(contents))
            }
            if (!page) Hint(if (c.takesPicks) "Whole albums: the ones you pick, the ones that match your rules, or both" else c.contents.hint)

            if (c.contents == CardContents.SONGS && !c.notice && !page) {
                EditorHeading("Comes from")
                ChipRow(CardSource.OFFERED, c.source, { it.label }, "source") { source ->
                    // A Siansa Beats card starts with your own sound's mixes, as a carousel.
                    change(if (source == CardSource.BEATS && c.source != CardSource.BEATS) c.copy(source = source, look = CardLook.CAROUSEL,
                        beats = c.beats.ifEmpty { BeatsKind.FIRST.map { it.id } }) else c.copy(source = source, look = if (c.look == CardLook.CAROUSEL) CardLook.TILES else c.look))
                }
                Hint(c.source.hint)
            }

            if (page) {
                // Its order and how many are the page's own.
            } else if (c.contents.fromBooks) {
                if (!graph.settings.current.booksReady) Hint("Needs Audiobookshelf, set up in Settings › Services.")
                EditorHeading("Order")
                ChipRow(BOOK_SORTS, c.sort, { it.label }, "sort") { change(c.copy(sort = it)) }
                NumberField("How many, at most", c.size.toString(), Modifier.fillMaxWidth().testTag("cardSize")) { v ->
                    change(c.copy(size = v.toIntOrNull()?.coerceIn(0, MAX_SIZE) ?: 0))
                }
            } else if (c.source == CardSource.RADIO && c.contents == CardContents.SONGS) {
                // One of the radios hearted on their page.
                val radios by graph.favouriteRadios.all.collectAsStateWithLifecycle()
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
                NumberField("How many songs, at most", c.size.toString(), Modifier.fillMaxWidth().testTag("cardSize")) { v ->
                    change(c.copy(size = v.toIntOrNull()?.coerceIn(0, PinnedCard.SIZE) ?: 0))
                }
            } else if (c.source == CardSource.BEATS && c.contents == CardContents.SONGS) {
                // Which of Siansa Beats' mixes, each on or off.
                val beatsOn by app.siansa.net.BeatsSound.mixes.collectAsStateWithLifecycle()
                if (!beatsOn || !graph.settings.current.beatsFor(app.siansa.data.BeatsUse.MIXES)) Hint("Needs Siansa Beats making Home's mixes, set up in Settings › Services.")
                EditorHeading("Mixes")
                BeatsKind.entries.forEach { kind ->
                    SwitchRow(kind.label, kind.hint, kind.id in c.beats, tag = "beatsKind-${kind.id}") { on ->
                        change(c.copy(beats = BeatsKind.entries.filter { if (it == kind) on else it.id in c.beats }.map { it.id }))
                    }
                }
            } else if (c.source == CardSource.SOUND && c.contents == CardContents.SONGS) {
                if (!audioMuseReady) Hint("Needs the search by words: Siansa Beats 0.26 or newer, or AudioMuse-AI (Settings › Services).")
                OutlinedTextField(c.sound, { change(c.copy(sound = it)) }, label = { Text("The sound") }, placeholder = { Text("rainy jazz piano") }, modifier = Modifier.fillMaxWidth().testTag("pinnedSound"), shape = FieldShape.Block)
            } else {
                if (c.takesPicks) {
                    EditorHeading("Always first")
                    PicksBox(c.picks, { change(c.copy(picks = it)) }) { pickingAlbums = true }
                }
                val things = if (c.contents == CardContents.ALBUMS) "album" else "song"
                EditorHeading(if (c.picks.isEmpty()) "Every $things where" else "Then every $things where")
                if (c.rules.size + c.groups.size > 1) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.Small), verticalArrangement = Arrangement.spacedBy(Space.Small), itemVerticalAlignment = Alignment.CenterVertically) {
                        Text("It matches", style = TextStyles.Detail)
                        SiansaChip(selected = c.matchAll, onClick = { change(c.copy(matchAll = true)) }, label = { Text("every rule") }, modifier = Modifier.testTag("matchAll"))
                        SiansaChip(selected = !c.matchAll, onClick = { change(c.copy(matchAll = false)) }, label = { Text("any rule") }, modifier = Modifier.testTag("matchAny"))
                    }
                }
                RulesBox(c, onOpen = { open = it }, onRemove = { change(c.withoutRule(it)) }, onAdd = { addingTo = AddingTo(it) })
                if (c.notice) preview?.let { Text(it.words(c), style = TextStyles.Heading, modifier = Modifier.testTag("cardCount")) }

                // Albums picked by hand alone are all there, in their own order.
                if (c.hasRule) {
                    EditorHeading("Order")
                    BuilderBox(Modifier.testTag("orderBox")) {
                        Sentence(
                            listOf(c.sort.label to true, "at most" to false, "${c.size}" to true),
                            Modifier.fillMaxWidth().clickable(onClickLabel = "Change the order and how many") { ordering = true }.padding(Space.Medium),
                        )
                    }
                }
            }

            problem?.let { ErrorText(it, Modifier.testTag("cardProblem")) }
            Button(onClick = ::save, modifier = Modifier.fillMaxWidth().testTag("cardEditorSaveBottom")) {
                Text(if (!isNew) "Save" else if (c.notice) "Add the notice" else "Add the card")
            }
        }
        }
        if (looking) CardRowSheet(c, settings.homeColour, onChange = { change(it) }, onDismiss = { looking = false })
        if (pickingAlbums) AlbumPickerSheet(c, ::change) { pickingAlbums = false }
        if (ordering) OrderSheet(c, ::change) { ordering = false }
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
            val without = rememberCardPreview(c.withoutRule(spot), library)
            RuleSheet(
                rule, known, preview?.let { ruleCount(c, it, without) }, names = { field, text -> namesFor(graph, field, text) },
                onChange = { change(c.withRule(spot, it)) }, onRemove = { open = null; change(c.withoutRule(spot)) },
                // Closed without a value, it says nothing: it goes, rather than stop the card from being saved.
                onDone = { open = null; card?.let { now -> if (now.ruleAt(spot)?.problem != null) change(now.withoutRule(spot)) } },
            )
        }
    }
}

private class AddingTo(val group: Int?)

/** "38 albums match, 52 without this rule": what all of the card's rules leave, as they are now, and what the others would. */
internal fun ruleCount(card: PinnedCard, preview: CardPreview, without: CardPreview? = null): String = preview.matching.let { n ->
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
 * What [card] comes to, worked out again a moment after each change; the last answer stays until the next is there. Null
 * while nothing says what's on it, and for one by sound: a server would be asked at every letter.
 */
@Composable
private fun rememberCardPreview(card: PinnedCard?, library: app.siansa.mix.RuleLibrary): CardPreview? {
    val graph = LocalGraph.current
    var preview by remember { mutableStateOf<CardPreview?>(null) }
    val ruled = card != null && card.byRules
    val asks = card != null && if (ruled) card.hasRule || card.picks.isNotEmpty() else
        card.source != CardSource.SOUND && card.source != CardSource.BEATS && !(card.source == CardSource.RADIO && card.radio.isBlank())
    // Not its name or its look: those change nothing of what's on it.
    LaunchedEffect(card?.contentKey, asks) {
        if (card == null || !asks || (ruled && !graph.library.isSynced)) { preview = null; return@LaunchedEffect }
        kotlinx.coroutines.delay(PREVIEW_MS)
        // A rule just added has no value yet: the others say what's there until it has one.
        val whole = card.copy(rules = card.rules.filter { it.problem == null }, groups = card.groups.map { g -> g.copy(rules = g.rules.filter { it.problem == null }) }.filter { it.rules.isNotEmpty() })
        preview = try {
            if (ruled) graph.pinnedCards.preview(whole, library) else graph.pinnedCards.content(card).let { CardPreview(it, it.shownCount, 0, 0) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("Cards", "The card couldn't be shown while it's made: ${e.message}")
            null
        }
    }
    return preview
}

private const val PREVIEW_MS = 200L

/** Whether what's on it is up to rules and picked albums, so there's a count of what they find. */
private val PinnedCard.byRules: Boolean get() = source == CardSource.LIBRARY && !contents.fromBooks

/** The card at the top of its page as Home will draw it, with how many are on it; a tap changes how it looks ([onLook]). */
@Composable
private fun CardAsItLooks(nav: NavController, card: PinnedCard, preview: CardPreview?, settings: app.siansa.data.AppSettings, onLook: () -> Unit) {
    val named = card.copy(title = card.title.ifBlank { "Your card" })
    CardOnHome(card, preview, onLook) {
        CompositionLocalProvider(LocalCardStrength provides CardStrength.of(settings.homeIntensity)) {
            RowChoices(card.homeRow, settings.homeColour) {
                if (card.source == CardSource.BEATS) BeatsCardRow(nav, named)
                else if (preview != null && !preview.content.isEmpty) PinnedCardLook(named, preview.content, {}, { _, _, _ -> }, nav)
            }
        }
    }
}

/** The frame around the card as it looks: [drawn], only to look at, then the count and Change look. */
@Composable
internal fun CardOnHome(card: PinnedCard, preview: CardPreview?, onLook: () -> Unit, drawn: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().testTag("cardPreview")) {
        Box(Modifier.fillMaxWidth().heightIn(max = PREVIEW_MOST).clipToBounds()) {
            Column(Modifier.clearAndSetSemantics {}) { drawn() }
            Box(Modifier.matchParentSize().clickable(onClickLabel = "Change its look", onClick = onLook))
        }
        Row(Modifier.fillMaxWidth().padding(start = Space.Page, end = Space.Small), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (!card.byRules) "" else preview?.words(card) ?: if (card.takesPicks) "Pick albums or add a rule to see the card here" else "Add a rule to see the card here",
                style = TextStyles.Detail, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f).testTag("cardCount"),
            )
            TextButton(onClick = onLook, modifier = Modifier.testTag("cardLookLine")) { Text("Change look") }
        }
    }
}

/** A grid of covers can be taller than the phone: the top of it is enough to see how it looks. */
private val PREVIEW_MOST = 320.dp

/** The order what the rules find comes in, and how many there are at most. */
@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun OrderSheet(card: PinnedCard, onChange: (PinnedCard) -> Unit, onDone: () -> Unit) {
    SiansaSheet(onDismiss = onDone) {
        Column(
            Modifier.imePadding().verticalScroll(rememberScrollState()).padding(horizontal = Space.Page).padding(bottom = Space.Page),
            verticalArrangement = Arrangement.spacedBy(Space.Medium),
        ) {
            Text("Order", style = TextStyles.Title, fontWeight = FontWeight.Bold)
            ChipRow(CardSort.entries, card.sort, { it.label }, "sort") { onChange(card.copy(sort = it)) }
            NumberField("How many, at most", card.size.toString(), Modifier.fillMaxWidth().testTag("cardSize")) { v ->
                onChange(card.copy(size = v.toIntOrNull()?.coerceIn(0, MAX_SIZE) ?: 0))
            }
            if (card.picks.isNotEmpty()) Hint("Your picked albums always stay, in their own order.")
            Button(onClick = onDone, modifier = Modifier.fillMaxWidth().testTag("orderDone")) { Text("Done") }
        }
    }
}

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
