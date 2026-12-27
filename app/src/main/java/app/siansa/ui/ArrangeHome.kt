package app.siansa.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import app.siansa.data.came
import app.siansa.data.homeRow
import app.siansa.mix.CardRow
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import app.siansa.data.PictureColours
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.testTag
import app.siansa.data.AppSettings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.zIndex
import app.siansa.data.HomeLook
import app.siansa.data.HomeSection
import app.siansa.data.HomeRow
import androidx.compose.material3.OutlinedButton
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import app.siansa.log.AppLog
import app.siansa.data.moved
import app.siansa.data.movesFirstVisible

/**
 * Home's settings panel with the saved settings, from Home's button or Settings › Home (issue #780): Sources
 * ([startOnSources]) or Arrange. A card's cog closes it and opens the card's own page.
 */
@Composable
fun HomeSettingsSheet(nav: androidx.navigation.NavController, startOnSources: Boolean, asPage: Boolean = false, onDismiss: () -> Unit) {
    // Sources is a sheet of its own: Arrange isn't part of it.
    if (startOnSources) {
        SourcesSheet(onDismiss)
        return
    }
    val s by LocalGraph.current.settings.state.collectAsStateWithLifecycle()
    // Its sample cards, and a row's in its cog, are as strong as Home's own.
    androidx.compose.runtime.CompositionLocalProvider(LocalCardStrength provides CardStrength.of(s.homeIntensity)) { SavedArrangeHome(nav, s, asPage, onDismiss) }
}

/** Arrange Home with the saved settings ([s]): each change is saved as it's made. */
@Composable
private fun SavedArrangeHome(nav: androidx.navigation.NavController, s: AppSettings, asPage: Boolean, onDismiss: () -> Unit) {
    val graph = LocalGraph.current
    // A row set to another look here is that size at once: Home doesn't keep the height it had (keepRowHeight).
    androidx.compose.runtime.LaunchedEffect(s) { HomeRowHeights.clear() }
    // The pins are read from the phone when first asked for: until then Shortcuts' cog would list none.
    androidx.compose.runtime.LaunchedEffect(Unit) { graph.pinnedShortcuts.all() }
    // What you played last, to try the cards' colour on.
    androidx.compose.runtime.LaunchedEffect(Unit) { graph.recentPlays.all() }
    val beatsMakesMixes by app.siansa.net.BeatsSound.mixes.collectAsStateWithLifecycle()
    // The notices are the top of Home (issue #872), not a section to move: shown or not in Settings › Home › Top of Home.
    val beatsOn = beatsMakesMixes && s.beatsFor(app.siansa.data.BeatsUse.MIXES)
    // The users shown with the one in use: their Siansa Beats mixes are rows of their own (issue #1624).
    val shownUsers by graph.guests.shown.collectAsStateWithLifecycle()
    val others = (shownUsers - app.siansa.data.Users.active).sorted().map { app.siansa.net.BeatsMixes.whoseName(graph.guests.settingsOf(it).current.navidromeUser) }
    // On this day is Siansa Beats' whoever makes Home's mixes: it goes by where your listens are.
    val memories = app.siansa.net.BeatsOnThisDay.byBeats(s, app.siansa.net.BeatsSound.onThisDay.collectAsStateWithLifecycle().value)
    val beatsRows = beatsRows(beatsOn, memories, today = beatsOn && app.siansa.net.BeatsSound.today.collectAsStateWithLifecycle().value) + shownRows(beatsOn && others.isNotEmpty())
    val whose = rowOwners(beatsRows.keys, app.siansa.net.BeatsMixes.whoseName(s.navidromeUser), others)
    // More of you is listed whoever makes Home's mixes (issue #1353): Siansa Beats', or this phone's On repeat and
    // Discover for you.
    val offered = setOf(HomeSection.NOTICES)
    // Your cards, each a row of its own; a notice of your own is a pill at the top, not a row.
    val cardsAll by graph.pinnedCards.state.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(Unit) { graph.pinnedCards.all() }
    val cards = cardsAll?.filter { !it.notice }
    if (cards == null) return
    val rows = HomeRow.of(s.homeOrder, s.homeRows, cards.map { it.id })
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var cardCog by remember { mutableStateOf<String?>(null) }
    // The row being taken off Home, asked about before it goes.
    var takingOff by remember { mutableStateOf<HomeRow?>(null) }
    takingOff?.let { row ->
        val card = cards.firstOrNull { it.id == row.card }
        when {
            card != null -> TakeOffHomeDialog(card.title.ifBlank { "Your card" }, if (card.source == app.siansa.mix.CardSource.PAGE) TakeOff.PAGE else TakeOff.CARD, onDismiss = { takingOff = null }) {
                graph.scope.launch { graph.pinnedCards.remove(card.id) }
            }
            row.card == null -> TakeOffHomeDialog(shownNames(others)[row.section] ?: row.section.label, TakeOff.PORTAL, onDismiss = { takingOff = null }) {
                AppLog.i("Home", "Taken off: ${row.section.id}")
                graph.settings.takeOffHome(row.section)
            }
        }
    }
    cards.firstOrNull { it.id == cardCog }?.let { card ->
        CardRowSheet(card, s.homeColour, onChange = { scope.launch { graph.pinnedCards.update(it) } }, onDismiss = { cardCog = null },
            onContents = {
                cardCog = null
                onDismiss()
                nav.navigate("settings/cards/edit/${card.id}")
            },
            onRemove = {
                cardCog = null
                takingOff = HomeRow.card(card.id)
            })
    }
    // The Portal's parts are rows here only while Siansa Beats makes a Portal: without it they have nothing to show.
    val portalRows = beatsOn && app.siansa.net.BeatsSound.portal.collectAsStateWithLifecycle().value
    // What Siansa Beats fills comes with its covers, the Portal's rows too.
    fun beats(section: HomeSection) = section in beatsRows || section.portal
    ArrangeHomeSheet(rows.filter { it.section != HomeSection.NOTICES && (!it.section.shown || it.section in beatsRows) && (!it.section.portal || portalRows) && !(portalRows && it.section in s.homeTakenOff) }, s.homeHidden, holds = beatsRows,
        names = shownNames(others), whose = whose,
        sections = HomeRow.of(s.came.homeOrder, "", cards.map { it.id }).filter { it.section !in offered && !(portalRows && it.section in s.homeTakenOff && it.section in s.came.homeHidden) },
        cardTitles = cards.associate { it.id to it.title.ifBlank { "Your card" } },
        hiddenCards = cards.filter { !it.shown }.map { it.id }.toSet(),
        onCardShown = { id, shown ->
            val card = cards.firstOrNull { it.id == id } ?: return@ArrangeHomeSheet
            AppLog.i("Home", "Card \"${card.title}\": ${if (shown) "shown" else "hidden"}")
            scope.launch { graph.pinnedCards.update(card.copy(shown = shown)) }
        },
        // A card's cog: the same sheet as any row's.
        onOpenCard = { id -> cardCog = id },
        // Your cards, and what the Portal has a pin for while there is a Portal to pin it on again.
        pinned = (cards.map { HomeRow.card(it.id) } + if (portalRows) HomeSection.PINNED_ON_PORTAL.map(HomeRow::of) else emptyList()).toSet(),
        onTakeOff = { row -> takingOff = row },
        gap = s.homeGap, onGapChange = {
        AppLog.i("Home", "Spacing: ${homeGapLabel(it)}")
        graph.settings.setHomeGap(it)
    }, onChange = {
        // The shown users' rows, not listed while nobody else is shown, keep their places (issue #1624).
        val arranged = keepUnlisted(listOf(HomeRow.of(HomeSection.NOTICES)) + it.filter { r -> r.section != HomeSection.NOTICES }, rows)
        AppLog.i("Home", "Arranged: ${HomeRow.format(arranged)}")
        graph.settings.setHomeRows(arranged)
    }, onHiddenChange = {
        AppLog.i("Home", "Hidden: ${HomeSection.formatHidden(it).ifEmpty { "none" }}")
        graph.settings.setHomeHidden(it)
    }, onDismiss = onDismiss, asPage = asPage,
        rowOf = { section -> s.homeRow(section, beats(section)) },
        onRowChange = { section, row ->
            AppLog.i("Home", "${section.label}: ${rowChanges(section, graph.settings.current.homeRow(section, beats(section)), row)}")
            graph.settings.setHomeRow(section, row, beats(section))
        },
        onResetRow = { section ->
            AppLog.i("Home", "${section.label}: reset to how it came")
            graph.settings.resetHomeRow(section)
        },
        own = RowOwn(
            pinned = graph.pinnedShortcuts.state.collectAsStateWithLifecycle().value.orEmpty(),
            onMovePin = { route, by -> graph.scope.launch { graph.pinnedShortcuts.move(route, by) } },
            onUnpin = { route ->
                AppLog.i("Home", "Shortcuts: unpinned $route")
                graph.scope.launch { graph.pinnedShortcuts.unpin(route) }
            },
            fill = app.siansa.data.ShortcutFill.of(s.shortcutsFill),
            onFill = {
                AppLog.i("Home", "Shortcuts: the rest filled with ${it.label}")
                graph.settings.setShortcutsFill(it)
            },
            // Artist radios' artists: yours, Siansa Beats', or both, while Siansa Beats makes Home's mixes.
            artistsFrom = app.siansa.mix.ArtistsFrom.of(s.artistRadiosFrom).takeIf { beatsOn },
            onArtistsFrom = {
                AppLog.i("Home", "Artist radios from: ${it.label}")
                graph.settings.setArtistRadiosFrom(it)
            },
            hiddenMemories = OnThisDay.hidden(s.onThisDayHidden),
            onHiddenMemories = {
                AppLog.i("Home", "On this day: hidden cards ${it.ifEmpty { "none" }}")
                graph.settings.setHiddenMemories(it)
            },
            history = OnThisDay.hasHistory(s),
            range = app.siansa.mix.ListenRange.of(s.listenRange),
            onRange = { graph.settings.setListenRange(it.id) },
        ),
        cardColours = cards.mapNotNull { card -> card.homeRow.ownColour?.let { card.id to it } }.toMap(),
        homeColour = s.homeColour,
        onHomeColour = {
            AppLog.i("Home", "Cards' colour: ${it.label}")
            graph.settings.setHomeColour(it)
        },
        homeIntensity = s.homeIntensity,
        onHomeIntensity = {
            AppLog.i("Home", "Cards' intensity: $it")
            graph.settings.setHomeIntensity(it)
        },
        onAllAsHome = {
            AppLog.i("Home", "Every row in Home's colour")
            graph.settings.clearHomeRowColours()
            scope.launch { cards.filter { it.homeRow.ownColour != null }.forEach { graph.pinnedCards.update(it.copy(row = it.homeRow.withColour(null))) } }
        },
       
        colourSamples = colourSamples(graph.recentPlays.state.collectAsStateWithLifecycle().value.orEmpty()),
        came = s.came,
        onResetLooks = {
            AppLog.i("Home", "Every row back in its own look, every card in its cover's colour")
            graph.settings.resetHomeLooks()
        },
        onCreateCard = { kind ->
            AppLog.i("Home", "Create a card: $kind")
            onDismiss()
            NewCard.entries.firstOrNull { it.id == kind }?.let { nav.navigate(it.route) }
        },
    )
}

/**
 * Arrange Home, from Home's menu (Sources has a sheet of its own, [SourcesSheet]).
 *
 * Arrange is a short list of Home's sections to drag into a new order: hold a row, or grab its handle, and move it.
 * Only the row being dragged follows the finger; the others slide out of the way. The order is saved
 * when a row is let go. The eye on each row hides the section from Home, or shows it again.
 */
@Composable
fun ArrangeHomeSheet(
    order: List<HomeRow>,
    hidden: Set<HomeSection>,
    onChange: (List<HomeRow>) -> Unit,
    onHiddenChange: (Set<HomeSection>) -> Unit,
    onDismiss: () -> Unit,
    // Drawn as a page of its own (Settings › Home › Arrange Home) rather than a sheet.
    asPage: Boolean = false,
    // What another service puts in a row instead of its own (Siansa Beats' mixes), said under it.
    holds: Map<HomeSection, String> = emptyMap(),
    // A row's name in place of its section's (the shown users' rows: "Made for Kids", issue #1624).
    names: Map<HomeSection, String> = emptyMap(),
    // Whose mixes a row of Siansa Beats' holds, while several users are shown: its tag says so ("Siansa Beats | Kids").
    whose: Map<HomeSection, String> = emptyMap(),
    // The gap between Home's sections, a step of the spacing scale (#554).
    gap: Int = AppSettings.HOME_GAP_DEFAULT,
    onGapChange: (Int) -> Unit = {},
    // How each row is set (issue #655), what its cog does to that, and back to how it came. The same for every row; a
    // card of yours has the same sheet, opened by [onOpenCard].
    rowOf: (HomeSection) -> CardRow = { cameAs(RowOf(it)) },
    // The settings Home came with, which Reset goes back to.
    came: AppSettings = AppSettings(),
    onRowChange: (HomeSection, CardRow) -> Unit = { _, _ -> },
    onResetRow: (HomeSection) -> Unit = {},
    // What single rows have of their own under their cogs.
    own: RowOwn = RowOwn(),
    onResetLooks: () -> Unit = {},
    // Create a card: opens a new card of the kind picked ([NewCard.id]); null shows no button.
    onCreateCard: ((String) -> Unit)? = null,
    // The rows listed here, in Reset's order: all but the notices, which are the top of Home (issue #872), your cards
    // where Your cards was.
    sections: List<HomeRow> = (HomeSection.default - HomeSection.NOTICES - HomeSection.CARDS).map(HomeRow::of),
    // Your cards, each a row: their names, the hidden ones, and their cogs (the card's own page).
    cardTitles: Map<String, String> = emptyMap(),
    hiddenCards: Set<String> = emptySet(),
    onCardShown: (String, Boolean) -> Unit = { _, _ -> },
    onOpenCard: (String) -> Unit = {},
    // The rows that were pinned or made, which can be taken off Home; the others can only be hidden.
    pinned: Set<HomeRow> = emptySet(),
    onTakeOff: (HomeRow) -> Unit = {},
    // Where Home's cards take their colour from and how strong it is, set at the top; and the cards of yours (by their ids)
    // with a colour of their own, set in their cogs. [colourSamples] are what the colour is tried on.
    homeColour: PictureColours = PictureColours.COVERS,
    onHomeColour: (PictureColours) -> Unit = {},
    homeIntensity: Int = AppSettings.HOME_INTENSITY_MAX,
    onHomeIntensity: (Int) -> Unit = {},
    cardColours: Map<String, PictureColours> = emptyMap(),
    onAllAsHome: () -> Unit = {},
    colourSamples: List<ColourSample> = emptyList(),
    // Its Colour open at first, for the screenshot test.
    colourOpened: Boolean = false,
) {
    var picking by remember { mutableStateOf<HomeSection?>(null) }
    // The hidden rows by their keys: sections' and cards'.
    var hiddenItems by remember(hiddenCards, hidden) { mutableStateOf(hidden.map { it.id }.toSet() + hiddenCards.map { HomeRow.CARD + it }) }
    fun hiddenSections() = HomeSection.entries.filter { it.id in hiddenItems }.toSet()
    // The Portal's rows are Siansa Beats' mixes too.
    fun of(section: HomeSection) = RowOf(section, names[section] ?: section.label, beats = section in holds || section.portal)
    picking?.let { section ->
        // The sheet stays open: a look's own choices are in it too.
        RowSheet(
            of(section), rowOf(section), onRow = { onRowChange(section, it) }, onDismiss = { picking = null },
            onHome = section.id !in hiddenItems,
            onOnHome = { hiddenItems = if (it) hiddenItems - section.id else hiddenItems + section.id; onHiddenChange(hiddenSections()) },
            homeColour = homeColour, onReset = { onResetRow(section) }, needs = own.needsOf(section), own = own.linesOf(section),
            came = cameAs(of(section), came),
        )
    }
    // The colour of its own a row or a card of yours has; null: Home's.
    fun ownColour(row: HomeRow): PictureColours? = if (row.card != null) cardColours[row.card] else rowOf(row.section).ownColour
    var items by remember { mutableStateOf(order) }
    // A row taken off Home while this is open leaves the list too.
    LaunchedEffect(order) { items = items.filter { it in order } }
    var dragging by remember { mutableStateOf<HomeRow?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val list = rememberLazyListState()
    val buzz = rememberBuzz()

    fun start(section: HomeRow) {
        dragging = section
        offset = 0f
        buzz.hold()
    }

    fun dragBy(dy: Float) {
        val section = dragging ?: return
        val info = list.layoutInfo
        val visible = info.visibleItemsInfo
        val current = visible.firstOrNull { it.key == section.key } ?: return
        // Kept inside the list's box (dragged too far up it vanished, cut off by the box's edge);
        // at an edge the list scrolls under it instead.
        offset = clampDrag(offset + dy, current.offset, current.size, info.viewportStartOffset, info.viewportEndOffset)
        // Only past the next row's middle, that row being the one beside it in the way it's going: rows of different
        // heights (a Siansa Beats tag makes one taller) no longer swap back and forth on one spot.
        val down = offset > 0f
        val target = visible.firstOrNull { it.index == current.index + if (down) 1 else -1 } ?: return
        if (!passesMiddle(current.offset + offset, current.size, target.offset, target.size, down)) return
        // Within its own group: the rows on Home, or the hidden ones under them; not onto the heading.
        val over = items.firstOrNull { it.key == target.key } ?: return
        if ((over.key in hiddenItems) != (section.key in hiddenItems)) return
        // Moving to or from the top row: stay at the same position, not with the row that was first, or the moved
        // row ends up above the screen and seems to vanish (#614).
        if (movesFirstVisible(current.index, target.index, list.firstVisibleItemIndex)) {
            list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        }
        items = items.moved(items.indexOf(section), items.indexOf(over))
        // The row is laid out at its new place next frame; keep it under the finger meanwhile. Its new place is where
        // the other row began going up, and under it going down: the two needn't be one height.
        offset += current.offset - offsetAfterSwap(current.size, target.offset, target.size, down)
        buzz.tick()
    }

    fun end() {
        if (dragging == null) return
        dragging = null
        offset = 0f
        onChange(items)
    }

    // A held row near the list's top or bottom edge scrolls it (issue #701), so a row can go anywhere, not only
    // where the list was when it was picked up. The row stays under the finger as the list moves.
    val edgePx = with(androidx.compose.ui.platform.LocalDensity.current) { AUTO_SCROLL_EDGE.toPx() }
    LaunchedEffect(dragging) {
        val section = dragging ?: return@LaunchedEffect
        var before = androidx.compose.runtime.withFrameNanos { it }
        while (dragging == section) {
            val frame = androidx.compose.runtime.withFrameNanos { it }
            val took = frame - before
            before = frame
            val info = list.layoutInfo
            val current = info.visibleItemsInfo.firstOrNull { it.key == section.key } ?: continue
            val top = current.offset + offset
            val speed = autoScrollSpeed(top, top + current.size, info.viewportStartOffset.toFloat(), info.viewportEndOffset.toFloat(), edgePx)
            if (speed == 0f) continue
            val moved = list.scrollBy(autoScrollStep(speed, took))
            if (moved != 0f) {
                offset += moved
                dragBy(0f)
            }
        }
    }

    // What Reset puts back: a row's title and how many shortcuts there are stay as they were set.
    val relooked = homeColour != came.homeColour || homeIntensity != came.homeIntensity || items.any { row ->
        row.card == null && row.section.lookable && rowOf(row.section).let { now ->
            val first = cameAs(of(row.section), came)
            now != first.copy(title = now.title, gridSize = if (row.section == HomeSection.QUICK) now.gridSize else first.gridSize)
        }
    }
    // The rows listed here that came hidden, and whether others are hidden now.
    val listed = sections.filter { it.card == null }.map { it.key }.toSet()
    val hiddenAtFirst = came.homeHidden.map { it.id }.toSet() intersect listed
    val rehidden = (hiddenItems intersect listed) != hiddenAtFirst
    SheetOrPage(asPage, onDismiss) {
        androidx.compose.foundation.layout.BoxWithConstraints {
        // With Colour open, or in large letters, what's above the list scrolls by itself: the list keeps its room.
        val topMost = maxHeight * ABOVE_LIST_MOST
        Column(Modifier.navigationBarsPadding().padding(bottom = Space.Small)) {
            Row(Modifier.fillMaxWidth().padding(start = Space.Page, end = Space.Small), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    // As a page, its title is the page's (Arrange Home has its own page in Home page).
                    if (!asPage) Text("Arrange Home", style = TextStyles.Title, fontWeight = FontWeight.Bold)
                    Text(
                        "What's on Home, in what order, and how its cards look.",
                        style = TextStyles.Small,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = {
                        if (items != sections) {
                            list.requestScrollToItem(0)  // the reset order shows from its top (#614)
                            items = sections
                            onChange(items)
                        }
                        // Only what's listed here shows or hides as it came: notices hidden in Settings stay hidden; your
                        // cards stay as you set them.
                        if (rehidden) {
                            hiddenItems = hiddenItems - listed + hiddenAtFirst
                            onHiddenChange(hiddenSections())
                        }
                        if (gap != came.homeGap) onGapChange(came.homeGap)
                        if (relooked) onResetLooks()
                    },
                    enabled = items != sections || rehidden || gap != came.homeGap || relooked,
                ) { Text("Reset") }
            }
            Column(Modifier.heightIn(max = topMost).verticalScroll(rememberScrollState()).testTag("arrangeAbove")) {
            SheetLabel("Cards")
            HomeColourPart(
                homeColour, homeIntensity, onHomeColour, onHomeIntensity, Modifier.padding(horizontal = Space.Page),
                samples = colourSamples, apart = items.count { ownColour(it) != null }, onAllAsHome = onAllAsHome, opened = colourOpened,
            )
            // A card of your own.
            if (onCreateCard != null) {
                var creating by remember { mutableStateOf(false) }
                OutlinedButton(onClick = { creating = true }, modifier = Modifier.fillMaxWidth().padding(start = Space.Page, end = Space.Page, top = Space.Small).testTag("createCard")) {
                    Icon(Icons.Rounded.Add, null)
                    Text("Create a card", Modifier.padding(start = Space.Small))
                }
                if (creating) CreateCardDialog(onPick = { creating = false; onCreateCard(it) }) { creating = false }
            }
            SheetLabel("Spacing")
            SpacingRow(gap, onGapChange)
            }
            @Composable
            fun androidx.compose.foundation.lazy.LazyItemScope.SectionLine(row: HomeRow, first: Boolean) {
                    val section = row.section
                    // One of your cards: its own name.
                    val label = row.card?.let { cardTitles[it] ?: "Your card" } ?: names[section] ?: section.label
                    val lifted = row == dragging
                    val isHidden = row.key in hiddenItems
                    // Plain rows: only the one being held is a lifted card.
                    Surface(
                        color = if (lifted) MaterialTheme.colorScheme.surfaceContainerHighest else androidx.compose.ui.graphics.Color.Transparent,
                        shape = RoundedCornerShape(Corner.Card),
                        modifier = Modifier
                            .then(
                                if (lifted) Modifier.animateItem(fadeInSpec = null, placementSpec = null, fadeOutSpec = null) // motion: exact (the lifted row follows the finger)
                                else Modifier.animateItem(fadeInSpec = null, placementSpec = Motion.drag(), fadeOutSpec = null)
                            )
                            .zIndex(if (lifted) 1f else 0f)
                            .graphicsLayer { translationY = if (lifted) offset else 0f }
                            .then(if (lifted) Modifier.shadow(6.dp, RoundedCornerShape(Corner.Card)) else Modifier)
                            .fillMaxWidth()
                            .pointerInput(row) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { start(row) },
                                    onDrag = { change, amount -> change.consume(); dragBy(amount.y) },
                                    onDragEnd = { end() },
                                    onDragCancel = { end() },
                                )
                            },
                    ) {
                        // At least a row's height, taller when the line under the name wraps (it was cut off).
                        Row(Modifier.heightIn(min = 52.dp).padding(start = Space.Small).then(if (!lifted && !first) Modifier.hairlineAbove() else Modifier), verticalAlignment = Alignment.CenterVertically) {
                            // The handle moves straight away, without the hold.
                            Icon(
                                Icons.Rounded.DragIndicator,
                                contentDescription = "Move $label",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .pointerInput(row) {
                                        detectDragGestures(
                                            onDragStart = { start(row) },
                                            onDrag = { change, amount -> change.consume(); dragBy(amount.y) },
                                            onDragEnd = { end() },
                                            onDragCancel = { end() },
                                        )
                                    }
                                    .padding(horizontal = Space.Small, vertical = Space.Page)
                                    .size(IconSize.Normal),
                            )
                            // Hidden rows stay in the list, dimmed, so they keep their place and can come back.
                            Column(Modifier.weight(1f).padding(start = Space.Tight, top = Space.Small, bottom = Space.Small).alpha(if (isHidden) 0.6f else 1f)) {
                                Text(
                                    label,
                                    style = TextStyles.Body,
                                    // A page's name can be long: two lines of it at most.
                                    maxLines = if (row.card != null) 2 else Int.MAX_VALUE, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    color = if (isHidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                )
                                // Rows Siansa Beats fills carry a small tag, and Today's mix, empty then, says so.
                                val who = whose[section]
                                if (row.card == null && who != null && section in holds) WhoseRowTag(arrangeTag(section, holds) ?: "Siansa Beats", who)
                                else (if (row.card != null) "Your card" else arrangeTag(section, holds))?.let { RowTag(it) }
                                // A row that doesn't follow Home's Colour says which one it has.
                                ownColour(row)?.let { OwnColour(it) }
                            }
                            // Before the eye, so the eyes and cogs stay under each other.
                            if (row in pinned) {
                                IconButton(onClick = { onTakeOff(row) }, modifier = Modifier.testTag("arrangeTakeOff")) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Take $label off Home", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            IconButton(onClick = {
                                hiddenItems = if (isHidden) hiddenItems - row.key else hiddenItems + row.key
                                if (row.card != null) onCardShown(row.card, isHidden) else onHiddenChange(hiddenSections())
                            }) {
                                Icon(
                                    if (isHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (isHidden) "Show $label" else "Hide $label",
                                    tint = if (isHidden) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f) else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            // Every row's cog opens the same choices (#1261), Your cards' too.
                            IconButton(onClick = { if (row.card != null) onOpenCard(row.card) else picking = section }, modifier = Modifier.testTag("homeLookCog")) {
                                Icon(
                                    Icons.Rounded.Settings,
                                    contentDescription = "Look of $label",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
            }
            SheetLabel("Sections", "hold to move")
            // One grouped list: the rows on a raised surface, a hairline between them.
            LazyColumn(
                state = list, userScrollEnabled = dragging == null,
                modifier = Modifier.padding(horizontal = Space.Page).glassBox(glassCardShape).testTag("arrangeSections"),
                // As a page, it runs on behind the mini player and the tabs, its last row scrolling clear of them (issue
                // #1674); as a sheet, it's above them already and stays as it was.
                contentPadding = if (asPage) androidx.compose.foundation.layout.PaddingValues(bottom = LocalBottomBarPadding.current)
                else androidx.compose.foundation.layout.PaddingValues(),
            ) {
                // The rows on Home in their order, then the hidden ones under their own heading. Each keeps its place in the order, so one
                // shown again goes back where it was.
                val onHome = items.filter { it.key !in hiddenItems }
                val off = items.filter { it.key in hiddenItems }
                items(onHome, key = { it.key }) { row -> SectionLine(row, first = row == onHome.firstOrNull()) }
                if (off.isNotEmpty()) {
                    item(key = "hiddenHeading") {
                        Text(
                            "Hidden".uppercase(), style = TextStyles.Small.medium, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = androidx.compose.ui.unit.TextUnit(0.08f, androidx.compose.ui.unit.TextUnitType.Em),
                            modifier = Modifier.animateItem(fadeInSpec = null, placementSpec = Motion.drag(), fadeOutSpec = null).fillMaxWidth().hairlineAbove()
                                .padding(start = Space.Page, end = Space.Page, top = Space.Page, bottom = Space.Small).testTag("arrangeHiddenHeading"),
                        )
                    }
                    items(off, key = { it.key }) { row -> SectionLine(row, first = row == off.first()) }
                }
            }
        }
        }
    }
}

/** How much of the page what's above the list of rows may take, at most. */
private const val ABOVE_LIST_MOST = 0.55f

/** What Home's Colour is tried on: what you played last that has a cover, each cover once. */
internal fun colourSamples(recent: List<app.siansa.data.RecentPlay>): List<ColourSample> =
    recent.filter { it.cover != null }.distinctBy { it.cover }.take(COLOUR_SAMPLES).map { ColourSample(it.title, it.cover) }

private const val COLOUR_SAMPLES = 3

/** Under a row's name: the colour of its own it has, as a dot and its name. */
@Composable
private fun OwnColour(colour: PictureColours) {
    Row(Modifier.padding(top = Space.Tight).testTag("arrangeRowColour"), horizontalArrangement = Arrangement.spacedBy(Space.Small), verticalAlignment = Alignment.CenterVertically) {
        ColourDot(colour, OWN_DOT)
        Text("Its own colour: ${colour.label}", style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private val OWN_DOT = 12.dp

/**
 * The rows of Arrange Home that show Siansa Beats' mixes while they're on (their look is the row's),
 * and which of them: said under each row, so it's clear which cog changes them.
 */
/**
 * The small tag on a row in Arrange Home's list:
 * the rows Siansa Beats fills ([holds]); null for the others, Today's mix too (made on the phone).
 */
internal fun arrangeTag(section: HomeSection, holds: Map<HomeSection, String>): String? = when {
    section in holds -> "Siansa Beats"
    // Today's mix is the phone's own with a Siansa Beats from before 1.8.
    else -> null
}

/** A small tag under a row's name. */
@Composable
private fun RowTag(text: String) {
    Text(
        text, style = TextStyles.Small.medium, color = MaterialTheme.colorScheme.primary,
        // Tagged before its inner room, so a test measures the tag as seen, like the two-part one's (#1633).
        modifier = Modifier.padding(top = Space.Tight).clip(RoundedCornerShape(Corner.Piece)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
            .testTag("arrangeRowTag").padding(horizontal = Space.Small, vertical = 2.dp),  // spacing: exact (a tag's inner)
    )
}

/**
 * A row tag in two tones: where the mixes come from,
 * then whose they are, for Siansa Beats' rows while several users are shown (issue #1624).
 */
@Composable
private fun WhoseRowTag(from: String, who: String) {
    val accent = MaterialTheme.colorScheme.primary
    Row(Modifier.padding(top = Space.Tight).clip(RoundedCornerShape(Corner.Piece)).testTag("arrangeRowTag")) {
        // One line each: a long name ends in "…" rather than wrapping the tag.
        Text(from, style = TextStyles.Small.medium, color = accent, maxLines = 1, softWrap = false,
            modifier = Modifier.background(accent.copy(alpha = 0.12f)).padding(horizontal = Space.Small, vertical = 2.dp))  // spacing: exact (a tag's inner)
        Text(who, style = TextStyles.Small.medium, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false).background(accent).testTag("arrangeRowWhose").padding(horizontal = Space.Small, vertical = 2.dp))  // spacing: exact (a tag's inner)
    }
}

/** The shown users' rows (issue #1624), while another user is shown and Siansa Beats makes Home's mixes. */
internal fun shownRows(on: Boolean): Map<HomeSection, String> =
    if (!on) emptyMap() else (HomeSection.SHOWN + HomeSection.SHOWN_PORTAL.values).associateWith { "Siansa Beats" }

/** The shown users' rows' names: "For now", "Made for Kids", "More of Kids" (several: "Kids and Anna"). */
internal fun shownNames(others: List<String>): Map<HomeSection, String> {
    if (others.isEmpty()) return emptyMap()
    val who = if (others.size == 1) others[0] else others.dropLast(1).joinToString(", ") + " and " + others.last()
    return mapOf(HomeSection.SHOWN_NOW to "For now", HomeSection.SHOWN_MADE to "Made for $who", HomeSection.SHOWN_MORE to "More of $who") +
        HomeSection.SHOWN_PORTAL.map { (part, row) -> row to portalTitle(part, who, several = others.size > 1) }
}

/**
 * Whose music each of the [rows] Siansa Beats fills holds, said on its tag while several users are shown (issue #1624): the
 * user in use's ([me]) on their own rows, the [others]' on theirs. Empty with one user, as the tag then needn't say.
 */
internal fun rowOwners(rows: Set<HomeSection>, me: String, others: List<String>): Map<HomeSection, String> {
    if (others.isEmpty()) return emptyMap()
    val them = others.joinToString(", ")
    val theirs = HomeSection.SHOWN + HomeSection.SHOWN_PORTAL.values
    return rows.associateWith { if (it in theirs) them else me }
}

/** The rows Siansa Beats fills: its mixes' while it makes Home's ([on]), On this day where it makes its lists ([memories]), and Today's mix where it makes that ([today]). */
internal fun beatsRows(on: Boolean, memories: Boolean = false, today: Boolean = false): Map<HomeSection, String> = buildMap {
    // The rows are named as on Siansa Beats' own pages, so this only says where they come from.
    if (on) {
        put(HomeSection.CAROUSEL, "From Siansa Beats")
        put(HomeSection.MADE_FOR_YOU, "From Siansa Beats")
        put(HomeSection.MORE_OF_YOU, "From Siansa Beats: On repeat, Rediscover, New for you")
    }
    if (memories) put(HomeSection.ON_THIS_DAY, "From Siansa Beats")
    if (today) put(HomeSection.TODAY, "From Siansa Beats")
}

/**
 * [arranged] with the sections it doesn't list (More of you while Siansa Beats' mixes are off) back where they were in
 * [before], after the same section, so a row hidden from the list keeps its place for when it's back.
 */
internal fun <T> keepUnlisted(arranged: List<T>, before: List<T>): List<T> {
    val out = arranged.toMutableList()
    for (section in before) {
        if (section in out) continue
        val after = before.subList(0, before.indexOf(section)).lastOrNull { it in out }
        out.add(if (after == null) 0 else out.indexOf(after) + 1, section)
    }
    return out
}

/** A sheet over the page, or the same as a page of its own ([asPage]). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SheetOrPage(asPage: Boolean, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    if (asPage) content()
    else ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) { content() }
}

/**
 * Settings › Home › Arrange Home (a page of its own in Home settings, not a link): the same as
 * the sheet behind Home's button, the order, what shows, each row's look and title, the cards' colours and the spacing.
 */
@Composable
fun ArrangeHomePage(nav: androidx.navigation.NavController) {
    Screen(title = "Arrange Home", nav = nav) { padding ->
        Box(Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().testTag("arrangeHomePage")) {
            HomeSettingsSheet(nav, startOnSources = false, onDismiss = { nav.popBackStack() }, asPage = true)
        }
    }
}
