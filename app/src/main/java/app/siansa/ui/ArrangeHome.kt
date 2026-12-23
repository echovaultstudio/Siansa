package app.siansa.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import app.siansa.data.carouselSize
import app.siansa.data.cardNames
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import app.siansa.data.PictureColours
import app.siansa.data.moodKnown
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
    val beatsRows = beatsRows(beatsOn) + shownRows(beatsOn && others.isNotEmpty())
    val whose = rowOwners(beatsOn, app.siansa.net.BeatsMixes.whoseName(s.navidromeUser), others)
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
    cards.firstOrNull { it.id == cardCog }?.let { card ->
        CardRowSheet(card, s.homeColour, onChange = { scope.launch { graph.pinnedCards.update(it) } }, onDismiss = { cardCog = null }, moodKnown = s.moodKnown,
            onContents = {
                cardCog = null
                onDismiss()
                nav.navigate("settings/cards/edit/${card.id}")
            })
    }
    // The Portal's parts are rows here only while Siansa Beats makes a Portal: without it they have nothing to show.
    val portalRows = beatsOn && app.siansa.net.BeatsSound.portal.collectAsStateWithLifecycle().value
    ArrangeHomeSheet(rows.filter { it.section != HomeSection.NOTICES && (!it.section.shown || it.section in beatsRows) && (!it.section.portal || portalRows) }, s.homeHidden, holds = beatsRows,
        names = shownNames(others), whose = whose,
        sections = HomeRow.of(HomeSection.default, "", cards.map { it.id }).filter { it.section !in offered },
        cardTitles = cards.associate { it.id to it.title.ifBlank { "Your card" } },
        hiddenCards = cards.filter { !it.shown }.map { it.id }.toSet(),
        onCardShown = { id, shown ->
            val card = cards.firstOrNull { it.id == id } ?: return@ArrangeHomeSheet
            AppLog.i("Home", "Card \"${card.title}\": ${if (shown) "shown" else "hidden"}")
            scope.launch { graph.pinnedCards.update(card.copy(shown = shown)) }
        },
        // A card's cog: the same sheet as any row's, with the card's own lines.
        onOpenCard = { id -> cardCog = id },
        memoryStyle = MemoryStyle.of(s.onThisDayStyle),
        onMemoryStyle = {
            AppLog.i("Home", "On this day's style: ${it.label}")
            graph.settings.save(graph.settings.current.copy(onThisDayStyle = it.id))
        },
        memoryLook = MemoryChoices(MemoryOf.of(s.onThisDayOf), s.onThisDayPlay, s.homeRowColours[HomeSection.ON_THIS_DAY],
            moodKnown = s.moodKnown, history = OnThisDay.hasHistory(s), title = HomeSection.ON_THIS_DAY !in s.homeUntitled,
            hidden = OnThisDay.hidden(s.onThisDayHidden)),
        onMemoryLook = {
            AppLog.i("Home", "On this day: ${it.of.label}, colour ${it.colour?.label ?: "as Home"}, Play ${it.play}, title ${if (it.title) "shown" else "hidden"}, hidden cards ${it.hidden.ifEmpty { "none" }}")
            graph.settings.save(graph.settings.current.copy(onThisDayOf = it.of.id, onThisDayPlay = it.play,
                onThisDayHidden = OnThisDay.KINDS.map { k -> k.id }.filter { id -> id in it.hidden }.joinToString(",")))
            if (it.colour != graph.settings.current.homeRowColours[HomeSection.ON_THIS_DAY]) graph.settings.setHomeRowColour(HomeSection.ON_THIS_DAY, it.colour)
            if (it.title != (HomeSection.ON_THIS_DAY !in graph.settings.current.homeUntitled)) graph.settings.setHomeTitleShown(HomeSection.ON_THIS_DAY, it.title)
        },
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
        looks = s.homeLooks,
        onResetRow = { section ->
            AppLog.i("Home", "${section.label}: reset to how it came")
            graph.settings.resetHomeRow(section)
        },
        // Artist radios' artists: yours, Siansa Beats', or both, while Siansa Beats makes Home's mixes.
        artistsFrom = app.siansa.mix.ArtistsFrom.of(s.artistRadiosFrom).takeIf { beatsMakesMixes && s.beatsFor(app.siansa.data.BeatsUse.MIXES) },
        onArtistsFrom = {
            AppLog.i("Home", "Artist radios from: ${it.label}")
            graph.settings.save(graph.settings.current.copy(artistRadiosFrom = it.id))
        },
        shortcutRows = shortcutRows(s.homeShortcuts),
        onShortcutRows = { rows ->
            AppLog.i("Home", "Shortcuts: $rows ${if (rows == 1) "row" else "rows"}")
            graph.settings.setHomeShortcuts(rows * 2)
        },
        // What's pinned to Shortcuts, and what fills the rest.
        pinnedShortcuts = graph.pinnedShortcuts.state.collectAsStateWithLifecycle().value.orEmpty(),
        onMovePin = { route, by -> graph.scope.launch { graph.pinnedShortcuts.move(route, by) } },
        onUnpin = { route ->
            AppLog.i("Home", "Shortcuts: unpinned $route")
            graph.scope.launch { graph.pinnedShortcuts.unpin(route) }
        },
        shortcutFill = app.siansa.data.ShortcutFill.of(s.shortcutsFill),
        onShortcutFill = {
            AppLog.i("Home", "Shortcuts: the rest filled with ${it.label}")
            graph.settings.setShortcutsFill(it)
        },
        noLines = s.homeNoLines,
        onLinesShownChange = { section, shown ->
            AppLog.i("Home", "${section.label}: its cards' lines ${if (shown) "shown" else "hidden"}")
            graph.settings.setHomeLinesShown(section, shown)
        },
        untitled = s.homeUntitled,
        onTitleShownChange = { section, shown ->
            AppLog.i("Home", "${section.label}: title ${if (shown) "shown" else "hidden"}")
            graph.settings.setHomeTitleShown(section, shown)
        },
        onLookChange = { section, look ->
            AppLog.i("Home", "${section.label} looks: ${look.label}")
            graph.settings.setHomeLook(section, look)
        },
        gridSizes = s.homeGridSizes,
        cardNames = HomeSection.entries.associateWith { s.cardNames(it) },
        carouselSizes = HomeSection.entries.associateWith { s.carouselSize(it) },
        onCarouselSizeChange = { section, size ->
            AppLog.i("Home", "${section.id} tiles: ${size.label}")
            graph.settings.setHomeCarouselSize(section, size)
        },
        onCardNamesChange = { section, names ->
            AppLog.i("Home", "${section.label}: names ${names.label}")
            graph.settings.setHomeNames(section, names)
        },
        onGridSizeChange = { section, size ->
            AppLog.i("Home", "${section.label}: $size tiles in its grid")
            graph.settings.setHomeGridSize(section, size)
        },
        coverGrids = s.homeCoverGrids,
        pictures = s.homePictures,
        rowColours = s.homeRowColours,
        onRowColourChange = { section, colour ->
            AppLog.i("Home", "${section.label}: colour ${colour?.label ?: "as Home"}")
            graph.settings.setHomeRowColour(section, colour)
        },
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
        moodKnown = s.moodKnown,
        colourSamples = colourSamples(graph.recentPlays.state.collectAsStateWithLifecycle().value.orEmpty()),
        onPictureChange = { section, style ->
            AppLog.i("Home", "${section.label}: pictures as ${style.label}")
            graph.settings.setHomePicture(section, style)
        },
        variants = s.homeVariants,
        onVariantChange = { section, variant ->
            AppLog.i("Home", "${section.label}: ${variant.look.label} as ${variant.label}")
            graph.settings.setHomeVariant(section, variant)
        },
        onCoverGridChange = { section, size ->
            AppLog.i("Home", "${section.label}: a cover grid of ${size.columns} columns and ${size.rows} rows")
            graph.settings.setHomeCoverGrid(section, size)
        },
        onResetLooks = {
            AppLog.i("Home", "Every row back in its own look, every card in its cover's colour")
            graph.settings.resetHomeLooks()
        },
        onOpenSettings = { section ->
            onDismiss()
            nav.navigate(if (section == HomeSection.NOTICES) "settings/home" else "settings/cards")
        },
        onCreateCard = { kind ->
            AppLog.i("Home", "Create a card: $kind")
            onDismiss()
            nav.navigate("settings/cards/edit/$kind")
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
    // Each row's look (issue #655), changed with its cog; a card's cog opens its own page ([onOpenCard]), and
    // Notices' cog Settings › Home › Top of Home (issue #784).
    looks: Map<HomeSection, HomeLook> = emptyMap(),
    // Each row's title shown or hidden (issue #961), in the same dialog as its look.
    onResetRow: (HomeSection) -> Unit = {},
    // How many rows of tiles Shortcuts shows, set in its cog.
    shortcutRows: Int = SHORTCUT_ROWS.last,
    onShortcutRows: (Int) -> Unit = {},
    // Create a card: opens a new card of the kind picked ([NewCard.id]); null shows no button.
    onCreateCard: ((String) -> Unit)? = null,
    pinnedShortcuts: List<app.siansa.data.RecentPlay> = emptyList(),
    onMovePin: (String, Int) -> Unit = { _, _ -> },
    onUnpin: (String) -> Unit = {},
    shortcutFill: app.siansa.data.ShortcutFill = app.siansa.data.ShortcutFill.RECENT,
    onShortcutFill: (app.siansa.data.ShortcutFill) -> Unit = {},
    artistsFrom: app.siansa.mix.ArtistsFrom? = null,
    onArtistsFrom: (app.siansa.mix.ArtistsFrom) -> Unit = {},
    memoryStyle: MemoryStyle = MemoryStyle.STORIES,
    onMemoryStyle: (MemoryStyle) -> Unit = {},
    memoryLook: MemoryChoices = MemoryChoices(),
    onMemoryLook: (MemoryChoices) -> Unit = {},
    noLines: Set<HomeSection> = emptySet(),
    onLinesShownChange: (HomeSection, Boolean) -> Unit = { _, _ -> },
    untitled: Set<HomeSection> = emptySet(),
    onTitleShownChange: (HomeSection, Boolean) -> Unit = { _, _ -> },
    onLookChange: (HomeSection, HomeLook) -> Unit = { _, _ -> },
    onResetLooks: () -> Unit = {},
    // Small tiles of a row shown as Shortcuts, picked in its look's dialog.
    gridSizes: Map<HomeSection, Int> = emptyMap(),
    cardNames: Map<HomeSection, app.siansa.data.CardNames> = emptyMap(),
    onCardNamesChange: (HomeSection, app.siansa.data.CardNames) -> Unit = { _, _ -> },
    carouselSizes: Map<HomeSection, app.siansa.data.CrateSize> = emptyMap(),
    onCarouselSizeChange: (HomeSection, app.siansa.data.CrateSize) -> Unit = { _, _ -> },
    onGridSizeChange: (HomeSection, Int) -> Unit = { _, _ -> },
    // Each cover grid's columns and rows (#1263).
    coverGrids: Map<HomeSection, app.siansa.data.CoverGridSize> = emptyMap(),
    onCoverGridChange: (HomeSection, app.siansa.data.CoverGridSize) -> Unit = { _, _ -> },
    variants: Map<HomeSection, app.siansa.data.LookVariant> = emptyMap(),
    onVariantChange: (HomeSection, app.siansa.data.LookVariant) -> Unit = { _, _ -> },
    // How each row's card pictures show.
    pictures: Map<HomeSection, app.siansa.data.PictureStyle> = emptyMap(),
    // How the cards at a hero's foot show theirs.
    onPictureChange: (HomeSection, app.siansa.data.PictureStyle) -> Unit = { _, _ -> },
    onOpenSettings: (HomeSection) -> Unit = {},
    // The rows listed here, in Reset's order: all but the notices, which are the top of Home (issue #872), your cards
    // where Your cards was.
    sections: List<HomeRow> = (HomeSection.default - HomeSection.NOTICES - HomeSection.CARDS).map(HomeRow::of),
    // Your cards, each a row: their names, the hidden ones, and their cogs (the card's own page).
    cardTitles: Map<String, String> = emptyMap(),
    hiddenCards: Set<String> = emptySet(),
    onCardShown: (String, Boolean) -> Unit = { _, _ -> },
    onOpenCard: (String) -> Unit = {},
    // Where Home's cards take their colour from and how strong it is, set at the top; and the rows, and cards of yours (by
    // their ids), with a colour of their own, set in their cogs. [colourSamples] are what the colour is tried on.
    homeColour: PictureColours = PictureColours.COVERS,
    onHomeColour: (PictureColours) -> Unit = {},
    homeIntensity: Int = AppSettings.HOME_INTENSITY_MAX,
    onHomeIntensity: (Int) -> Unit = {},
    rowColours: Map<HomeSection, PictureColours> = emptyMap(),
    onRowColourChange: (HomeSection, PictureColours?) -> Unit = { _, _ -> },
    cardColours: Map<String, PictureColours> = emptyMap(),
    onAllAsHome: () -> Unit = {},
    moodKnown: Boolean = true,
    colourSamples: List<ColourSample> = emptyList(),
    // Its Colour open at first, for the screenshot test.
    colourOpened: Boolean = false,
) {
    var picking by remember { mutableStateOf<HomeSection?>(null) }
    // Your listening's colour, under its cog (issue #1347).
    var colouring by remember { mutableStateOf(false) }
    if (colouring) ListenColourDialog(rowColours[HomeSection.TIME_MACHINE], homeColour, moodKnown, onPick = { onRowColourChange(HomeSection.TIME_MACHINE, it) }) { colouring = false }
    var styling by remember { mutableStateOf(false) }
    var memory by remember(memoryStyle) { mutableStateOf(memoryStyle) }
    var look by remember(memoryLook) { mutableStateOf(memoryLook) }
    if (styling) MemoryStyleDialog(memory, onPick = { memory = it; onMemoryStyle(it) }, look = look, onLook = { look = it; onMemoryLook(it) }, home = homeColour) { styling = false }
    // The hidden rows by their keys: sections' and cards'.
    var hiddenItems by remember(hiddenCards) { mutableStateOf(hidden.map { it.id }.toSet() + hiddenCards.map { HomeRow.CARD + it }) }
    fun hiddenSections() = HomeSection.entries.filter { it.id in hiddenItems }.toSet()
    picking?.let { section ->
        HomeLookDialog(
            section, HomeLook.of(section, looks[section], beats = section in holds),
            // The Portal's rows are Siansa Beats' mixes too.
            beats = section in holds || section.portal,
            label = names[section] ?: section.label,
            linesShown = section !in noLines,
            onLinesShown = { onLinesShownChange(section, it) },
            titleShown = section !in untitled,
            onTitleShown = { onTitleShownChange(section, it) },
            // The sheet stays open: the look's own choices are under it.
            onPick = { onLookChange(section, it) },
            onHome = section.id !in hiddenItems,
            onOnHome = { hiddenItems = if (it) hiddenItems - section.id else hiddenItems + section.id; onHiddenChange(hiddenSections()) },
            onReset = { onResetRow(section) },
            shortcutRows = shortcutRows.takeIf { section == HomeSection.QUICK },
            onShortcutRows = onShortcutRows,
            pinnedShortcuts = pinnedShortcuts.takeIf { section == HomeSection.QUICK },
            onMovePin = onMovePin, onUnpin = onUnpin,
            shortcutFill = shortcutFill, onShortcutFill = onShortcutFill,
            artistsFrom = artistsFrom.takeIf { section == HomeSection.ARTIST_RADIOS },
            onArtistsFrom = onArtistsFrom,
            onDismiss = { picking = null },
            // Your cards each have their own look, chosen in Settings › Home › Cards: a way there.
            onOpenSettings = if (section.lookable) null else { { picking = null; onOpenSettings(section) } },
            gridSize = gridSizes[section] ?: HomeLook.GRID_MOST,
            onGridSize = { onGridSizeChange(section, it) },
            coverGrid = (coverGrids[section] ?: app.siansa.data.CoverGridSize.DEFAULT).onPhone,
            onCoverGrid = { onCoverGridChange(section, it) },
            variant = variants[section],
            onVariant = { onVariantChange(section, it) },
            picture = pictures[section] ?: app.siansa.data.PictureStyle.AUTO,
            onPicture = { onPictureChange(section, it) },
            names = cardNames[section] ?: app.siansa.data.CardNames.AUTO,
            onNames = { onCardNamesChange(section, it) },
            crateSize = carouselSizes[section] ?: app.siansa.data.CrateSize.BIG,
            onCrateSize = { onCarouselSizeChange(section, it) },
            rowColour = rowColours[section],
            homeColour = homeColour,
            onRowColour = { onRowColourChange(section, it) },
            moodKnown = moodKnown,
        )
    }
    var items by remember { mutableStateOf(order) }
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
        while (dragging == section) {
            androidx.compose.runtime.withFrameNanos { }
            val info = list.layoutInfo
            val current = info.visibleItemsInfo.firstOrNull { it.key == section.key } ?: continue
            val top = current.offset + offset
            val speed = autoScrollSpeed(top, top + current.size, info.viewportStartOffset.toFloat(), info.viewportEndOffset.toFloat(), edgePx)
            if (speed == 0f) continue
            val moved = list.scrollBy(speed)
            if (moved != 0f) {
                offset += moved
                dragBy(0f)
            }
        }
    }

    val recoloured = homeColour != PictureColours.COVERS || homeIntensity != AppSettings.HOME_INTENSITY_MAX || rowColours.isNotEmpty()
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
                        // Only what's listed here shows again: notices hidden in Settings stay hidden; your cards stay as
                        // you set them.
                        val listed = sections.filter { it.card == null }.map { it.key }.toSet()
                        if (hiddenItems.any { it in listed }) {
                            hiddenItems = hiddenItems - listed
                            onHiddenChange(hiddenSections())
                        }
                        if (gap != AppSettings.HOME_GAP_DEFAULT) onGapChange(AppSettings.HOME_GAP_DEFAULT)
                        if (looks.isNotEmpty() || recoloured) onResetLooks()
                    },
                    enabled = items != sections || hiddenItems.any { key -> sections.any { it.card == null && it.key == key } } || gap != AppSettings.HOME_GAP_DEFAULT || looks.isNotEmpty() || recoloured,
                ) { Text("Reset") }
            }
            Column(Modifier.heightIn(max = topMost).verticalScroll(rememberScrollState()).testTag("arrangeAbove")) {
            SheetLabel("Cards")
            HomeColourPart(
                homeColour, homeIntensity, onHomeColour, onHomeIntensity, Modifier.padding(horizontal = Space.Page),
                samples = colourSamples, apart = items.count { if (it.card != null) it.card in cardColours else it.section in rowColours }, onAllAsHome = onAllAsHome, moodKnown = moodKnown, opened = colourOpened,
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
                                    color = if (isHidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                )
                                // Rows Siansa Beats fills carry a small tag, and Today's mix, empty then, says so.
                                val who = whose[section]
                                if (row.card == null && who != null && section in holds) WhoseRowTag(arrangeTag(section, holds) ?: "Siansa Beats", who)
                                else (if (row.card != null) "Your card" else arrangeTag(section, holds))?.let { RowTag(it) }
                                // A row that doesn't follow Home's Colour says which one it has.
                                (if (row.card != null) cardColours[row.card] else rowColours[section])?.let { OwnColour(it) }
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
                            // A card of the Portal's has nothing to set: the cog's place stays empty, so the eyes line up.
                            if (section.card) Spacer(Modifier.size(IconSize.TapArea))
                            else IconButton(
                                // Every row's cog opens the same choices (#1261), Your cards' too. Your listening's
                                // look is fixed: its cog has its colour alone (issue #1347); On this day's, its styles.
                                onClick = {
                                    when {
                                        row.card != null -> onOpenCard(row.card)
                                        section == HomeSection.ON_THIS_DAY -> styling = true
                                        section.fixed -> colouring = true
                                        section != HomeSection.NOTICES -> picking = section
                                        else -> onOpenSettings(section)
                                    }
                                },
                                modifier = Modifier.testTag("homeLookCog"),
                            ) {
                                Icon(
                                    Icons.Rounded.Settings,
                                    contentDescription = if (row.card != null) "Change $label" else if (section == HomeSection.NOTICES) "Notices in Settings" else if (section.fixed) "Colour of $label" else "Look of $label",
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
    // Today's mix is the phone's own, whoever makes the others.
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
 * Whose mixes each of Siansa Beats' rows holds, said on its tag while several users are shown (issue #1624): the user
 * in use's ([me]) on their own rows, the [others]' on theirs. Empty with one user, as the tag then needn't say.
 */
internal fun rowOwners(on: Boolean, me: String, others: List<String>): Map<HomeSection, String> {
    if (!on || others.isEmpty()) return emptyMap()
    val them = others.joinToString(", ")
    return listOf(HomeSection.CAROUSEL, HomeSection.MADE_FOR_YOU, HomeSection.MORE_OF_YOU).associateWith { me } +
        (HomeSection.SHOWN + HomeSection.SHOWN_PORTAL.values).associateWith { them }
}

internal fun beatsRows(on: Boolean): Map<HomeSection, String> =
    if (!on) emptyMap() else mapOf(
        // The rows are named as on Siansa Beats' Mixes page, so this only says where they come from.
        HomeSection.CAROUSEL to "From Siansa Beats",
        HomeSection.MADE_FOR_YOU to "From Siansa Beats",
        HomeSection.MORE_OF_YOU to "From Siansa Beats: On repeat, Rediscover, New for you",
    )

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
