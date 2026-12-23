package app.siansa.tvapp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import app.siansa.data.AppSettings
import app.siansa.data.CoverGridSize
import app.siansa.data.HomeLook
import app.siansa.data.HomeRow
import app.siansa.data.HomeSection
import app.siansa.data.PictureColours
import app.siansa.data.SettingsRepository
import app.siansa.data.moodKnown
import app.siansa.log.AppLog
import app.siansa.mix.CardRow
import app.siansa.mix.PinnedCard
import app.siansa.ui.HomeColourPart
import app.siansa.ui.LocalGraph
import app.siansa.ui.RowColour
import app.siansa.ui.Space
import app.siansa.ui.TextStyles
import app.siansa.ui.colourSamples

/**
 * Arrange Home on the TV itself (issue #895): the order of Home's rows (your cards among them), which show, and each
 * row's look, title, lines and colour, kept in the same settings the phone's Arrange Home uses (each server or user on the
 * TV has its own; a card's in the card). Above them, the Colour and Intensity of all of Home's cards, the phone's own part
 * ([HomeColourPart]). OK on a
 * row opens what can be done to it; Move up and Move down keep the list open, so a row can be moved several places.
 */
@Composable
fun TvArrangeHome() {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    val saved by graph.pinnedCards.state.collectAsStateWithLifecycle()
    val recent by graph.recentPlays.state.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { graph.pinnedCards.all(); graph.recentPlays.all() } }
    val cards = saved.orEmpty().filter { !it.notice }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var open by remember { mutableStateOf<HomeRow?>(null) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = TV_EDGE).padding(top = Space.Small, bottom = Space.Large),
        verticalArrangement = Arrangement.spacedBy(Space.Small),
    ) {
        // The phone's Home page for the TV (issue #895): its Top of Home and Arrange Home. Its Home menu and Play on tap
        // are for a touch screen; making your own notices is on the phone.
        Text(app.siansa.ui.SettingsTiles.HOME.title, style = TextStyles.Headline, color = MaterialTheme.colorScheme.onSurface)
        Text("Top of Home", style = TextStyles.Title, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Space.Small))
        val notices = HomeSection.NOTICES !in settings.homeHidden
        // The remote starts at the top of the page, so everything on it is reached going down.
        TvSwitchRow("Notices", "What needs you and what's new, as pills next to Shuffle and Sync.", on = notices, modifier = Modifier.initialFocus(), onChange = { on ->
            graph.settings.setHomeHidden(if (on) settings.homeHidden - HomeSection.NOTICES else settings.homeHidden + HomeSection.NOTICES)
            AppLog.i("Tv", "Home: notices ${if (on) "shown" else "hidden"}")
        })
        val rows = tvRows(settings, cards)
        Text("Cards", style = TextStyles.Title, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Space.Section))
        HomeColourPart(
            settings.homeColour, settings.homeIntensity,
            onColour = {
                AppLog.i("Tv", "Home: cards' colour ${it.label}")
                graph.settings.setHomeColour(it)
            },
            onIntensity = {
                AppLog.i("Tv", "Home: cards' intensity $it")
                graph.settings.setHomeIntensity(it)
            },
            samples = colourSamples(recent.orEmpty()),
            apart = rows.count { row -> (if (row.card != null) cards.firstOrNull { it.id == row.card }?.homeRow?.ownColour else settings.homeRowColours[row.section]) != null },
            onAllAsHome = {
                AppLog.i("Tv", "Home: every row in Home's colour")
                graph.settings.clearHomeRowColours()
                scope.launch { cards.filter { it.homeRow.ownColour != null }.forEach { graph.pinnedCards.update(it.copy(row = it.homeRow.withColour(null))) } }
            },
            moodKnown = settings.moodKnown,
        )
        Text("Arrange Home", style = TextStyles.Title, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Space.Section))
        Text("OK on a row to move it, hide it or choose its look.", style = TextStyles.Body,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = Space.Small))
        rows.forEach { row ->
            val card = row.card?.let { id -> cards.firstOrNull { it.id == id } }
            val hidden = if (card != null) !card.shown else row.section in settings.homeHidden
            TvSettingRow(
                card?.title ?: row.section.label,
                if (card != null) cardSummary(card) else rowSummary(row.section, settings),
                onClick = { open = row },
                icon = if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                modifier = Modifier.testTag("tvArrange-${row.key}"),
            )
        }
        TvSettingRow("Back to how it came", "Every row in its place, shown, in its own look", onClick = {
            graph.settings.resetHomeRows(HomeSection.default)
            graph.settings.setHomeHidden(emptySet())
            graph.settings.resetHomeLooks()
            TV_SECTIONS.forEach { graph.settings.setHomeTitleShown(it, true) }
            AppLog.i("Tv", "Arrange Home: back to how it came")
        }, modifier = Modifier.padding(top = Space.Section))
        // Each kind of notice and how it shows, the phone's own choices, at the foot: its choices go along a line, and
        // above the rows the remote went down through them and never on to the rows.
        if (notices) {
            Text("Kinds of notice (Top of Home)", style = TextStyles.Title, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Space.Section))
            app.siansa.ui.NoticeKinds(settings.notices) { kind, mode ->
                AppLog.i("Tv", "Notices › ${kind.label}: ${mode.label}")
                graph.settings.setNoticeMode(kind, mode)
            }
        }
    }
    open?.let { row ->
        val all = HomeRow.of(settings.homeOrder, settings.homeRows, cards.map { it.id })
        val listed = tvRows(settings, cards).toSet()
        val move: (Boolean) -> Unit = { up -> graph.settings.setHomeRows(movedAmong(all, row, up) { it in listed }) }
        val card = row.card?.let { id -> cards.firstOrNull { it.id == id } }
        if (card != null) {
            CardChoices(card, settings.moodKnown, move, { next -> scope.launch { graph.pinnedCards.update(next) } }, { shown -> scope.launch { graph.pinnedCards.setShown(card.id, shown) } }) { open = null }
        } else {
            RowChoices(row.section, settings, graph.settings, move) { open = null }
        }
    }
}

/** What can be done to [section]'s row: each press does it at once, and the list stays open to do more. */
@Composable
private fun RowChoices(section: HomeSection, s: AppSettings, store: SettingsRepository, move: (Boolean) -> Unit, onDismiss: () -> Unit) {
    val look = tvLook(section, s.homeLooks[section])
    val choices = buildList<Pair<String, () -> Unit>> {
        add("Move up" to { move(true) })
        add("Move down" to { move(false) })
        val hidden = section in s.homeHidden
        add((if (hidden) "Show on Home" else "Hide from Home") to { store.setHomeHidden(if (hidden) s.homeHidden - section else s.homeHidden + section) })
        // The same for every row, Your listening and On this day too.
        add("Look: ${look.label}" to { store.setHomeLook(section, nextLook(look)) })
        when (look) {
            HomeLook.COVER_GRID -> {
                val grid = s.homeCoverGrids[section] ?: CoverGridSize.DEFAULT
                add("Columns: ${grid.columns}" to { store.setHomeCoverGrid(section, grid.copy(columns = next(grid.columns, CoverGridSize.COLUMNS))) })
                add("Rows: ${grid.rows}" to { store.setHomeCoverGrid(section, grid.copy(rows = next(grid.rows, CoverGridSize.ROWS))) })
            }
            HomeLook.GRID -> {
                val size = s.homeGridSizes[section] ?: TV_GRID_SIZE
                add("Cards: $size" to { store.setHomeGridSize(section, nextIn(size, HomeLook.GRID_SIZES)) })
            }
            else -> Unit
        }
        val titled = section !in s.homeUntitled
        add("Title: ${if (titled) "shown" else "hidden"}" to { store.setHomeTitleShown(section, !titled) })
        val lines = section !in s.homeNoLines
        add("Lines under the covers: ${if (lines) "shown" else "hidden"}" to { store.setHomeLinesShown(section, !lines) })
        val colour = RowColour.of(s.homeRowColours[section])
        add("Colour: ${colour.label}" to { store.setHomeRowColour(section, nextColour(colour, s.moodKnown).own) })
    }
    // Every choice keeps the list open: it shows what each press did, and Back closes it.
    TvChoices(section.label, choices, onDismiss, keepOpen = choices.map { it.first }.toSet())
}

/**
 * The same for one of your cards: its row's choices are the card's own ([PinnedCard.row]), as under its cog on the
 * phone; [save] keeps the card with them, [show] shows or hides it.
 */
@Composable
private fun CardChoices(card: PinnedCard, moodKnown: Boolean, move: (Boolean) -> Unit, save: (PinnedCard) -> Unit, show: (Boolean) -> Unit, onDismiss: () -> Unit) {
    val r = card.homeRow
    val look = r.look.takeIf { it in TV_LOOKS } ?: HomeLook.TILES
    fun keep(row: CardRow) = save(card.copy(row = row))
    val choices = buildList<Pair<String, () -> Unit>> {
        add("Move up" to { move(true) })
        add("Move down" to { move(false) })
        add((if (card.shown) "Hide from Home" else "Show on Home") to { show(!card.shown) })
        add("Look: ${look.label}" to { keep(r.copy(look = nextLook(look))) })
        when (look) {
            HomeLook.COVER_GRID -> {
                val grid = cardGrid(r)
                add("Columns: ${grid.columns}" to { keep(r.copy(columns = next(grid.columns, CoverGridSize.COLUMNS))) })
                add("Rows: ${grid.rows}" to { keep(r.copy(rows = next(grid.rows, CoverGridSize.ROWS))) })
            }
            HomeLook.GRID -> add("Cards: ${r.gridSize}" to { keep(r.copy(gridSize = nextIn(r.gridSize, HomeLook.GRID_SIZES))) })
            else -> Unit
        }
        add("Title: ${if (r.title) "shown" else "hidden"}" to { keep(r.copy(title = !r.title)) })
        add("Lines under the covers: ${if (r.lines) "shown" else "hidden"}" to { keep(r.copy(lines = !r.lines)) })
        val colour = RowColour.of(r.ownColour)
        add("Colour: ${colour.label}" to { keep(r.withColour(nextColour(colour, moodKnown).own)) })
    }
    TvChoices(card.title, choices, onDismiss, keepOpen = choices.map { it.first }.toSet())
}

/** "Your card · Shown · Tiles", "Your card · Hidden". */
internal fun cardSummary(card: PinnedCard): String {
    if (!card.shown) return "Your card · Hidden"
    val r = card.homeRow
    val look = r.look.takeIf { it in TV_LOOKS } ?: HomeLook.TILES
    val lookWords = when (look) {
        HomeLook.COVER_GRID -> "${look.label} ${cardGrid(r).label}"
        HomeLook.GRID -> "${look.label} of ${r.gridSize}"
        else -> look.label
    }
    return listOfNotNull("Your card", "Shown", lookWords, "no title".takeIf { !r.title }, "no lines".takeIf { !r.lines }, ownColour(r.ownColour)).joinToString(" · ")
}

/** The TV's rows in Home's order. */
internal fun tvOrder(s: AppSettings): List<HomeSection> = s.homeOrder.filter { it in TV_SECTIONS }

/** "Shown · Tiles", "Shown · Cover grid 3×2 · no title", "Shown · List · its own colour: Glow", "Hidden". */
internal fun rowSummary(section: HomeSection, s: AppSettings): String {
    if (section in s.homeHidden) return "Hidden"
    val look = tvLook(section, s.homeLooks[section])
    val lookWords = when (look) {
        HomeLook.COVER_GRID -> "${look.label} ${(s.homeCoverGrids[section] ?: CoverGridSize.DEFAULT).label}"
        HomeLook.GRID -> "${look.label} of ${s.homeGridSizes[section] ?: TV_GRID_SIZE}"
        else -> look.label
    }
    return listOfNotNull("Shown", lookWords, "no title".takeIf { section in s.homeUntitled }, "no lines".takeIf { section in s.homeNoLines }, ownColour(s.homeRowColours[section]))
        .joinToString(" · ")
}

/** A row's [own] colour as its line says it; null for a row in Home's. */
private fun ownColour(own: PictureColours?): String? = own?.let { "its own colour: ${it.now.label}" }

/** [order] with [section] swapped with the nearest one before (or after) it that's also in [among]; the same if none is. */
internal fun movedAmong(order: List<HomeSection>, section: HomeSection, up: Boolean, among: Collection<HomeSection>): List<HomeSection> =
    movedAmong(order, section, up) { it in among }

/** [order] with [item] swapped with the nearest one before (or after) it that [listed] says is shown; the same if none is. */
internal fun <T> movedAmong(order: List<T>, item: T, up: Boolean, listed: (T) -> Boolean): List<T> {
    val from = order.indexOf(item)
    if (from < 0) return order
    val indices = if (up) (from - 1 downTo 0) else (from + 1 until order.size)
    val to = indices.firstOrNull { listed(order[it]) } ?: return order
    return order.toMutableList().apply { this[from] = order[to]; this[to] = item }
}

/** A row's colour after [colour], round again after the last: Mood only where something knows the songs' moods ([moodKnown]). */
internal fun nextColour(colour: RowColour, moodKnown: Boolean): RowColour {
    val offered = RowColour.entries.filter { moodKnown || it != RowColour.MOOD }
    return offered[(offered.indexOf(colour) + 1).mod(offered.size)]
}

/** The TV look after [look], round again after the last. */
internal fun nextLook(look: HomeLook): HomeLook = TV_LOOKS[(TV_LOOKS.indexOf(look) + 1).mod(TV_LOOKS.size)]

private fun next(value: Int, range: IntRange): Int = if (value >= range.last) range.first else value + 1

private fun nextIn(value: Int, steps: List<Int>): Int = steps.firstOrNull { it > value } ?: steps.first()
