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
import app.siansa.data.AppSettings
import app.siansa.data.CoverGridSize
import app.siansa.data.HomeLook
import app.siansa.data.HomeSection
import app.siansa.data.SettingsRepository
import app.siansa.log.AppLog
import app.siansa.ui.LocalGraph
import app.siansa.ui.Space

/**
 * Arrange Home on the TV itself (issue #895): the order of Home's rows, which show, and each row's look, title and
 * lines, kept in the same settings the phone's Arrange Home uses (each server or user on the TV has its own). OK on a
 * row opens what can be done to it; Move up and Move down keep the list open, so a row can be moved several places.
 */
@Composable
fun TvArrangeHome() {
    val graph = LocalGraph.current
    val settings by graph.settings.state.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf<HomeSection?>(null) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = TV_EDGE).padding(top = Space.Small, bottom = Space.Large),
        verticalArrangement = Arrangement.spacedBy(Space.Small),
    ) {
        Text("Arrange Home", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
        Text("OK on a row to move it, hide it or choose its look.", style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = Space.Small))
        val notices = HomeSection.NOTICES !in settings.homeHidden
        // The remote starts at the top of the page, so everything on it is reached going down.
        TvSwitchRow("Notices at the top", "What needs you and what's new, as pills next to Shuffle and Sync.", on = notices, modifier = Modifier.initialFocus(), onChange = { on ->
            graph.settings.setHomeHidden(if (on) settings.homeHidden - HomeSection.NOTICES else settings.homeHidden + HomeSection.NOTICES)
            AppLog.i("Tv", "Arrange Home: notices ${if (on) "shown" else "hidden"}")
        })
        tvOrder(settings).forEach { section ->
            val hidden = section in settings.homeHidden
            TvSettingRow(
                section.label,
                rowSummary(section, settings),
                onClick = { open = section },
                icon = if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                modifier = Modifier.testTag("tvArrange-${section.id}"),
            )
        }
        TvSettingRow("Back to how it came", "Every row in its place, shown, in its own look", onClick = {
            graph.settings.setHomeOrder(HomeSection.default)
            graph.settings.setHomeHidden(emptySet())
            graph.settings.resetHomeLooks()
            TV_SECTIONS.forEach { graph.settings.setHomeTitleShown(it, true) }
            AppLog.i("Tv", "Arrange Home: back to how it came")
        }, modifier = Modifier.padding(top = Space.Section))
    }
    open?.let { section -> RowChoices(section, settings, graph.settings) { open = null } }
}

/** What can be done to [section]'s row: each press does it at once, and the list stays open to do more. */
@Composable
private fun RowChoices(section: HomeSection, s: AppSettings, store: SettingsRepository, onDismiss: () -> Unit) {
    val look = tvLook(section, s.homeLooks[section])
    val choices = buildList<Pair<String, () -> Unit>> {
        add("Move up" to { store.setHomeOrder(movedAmong(s.homeOrder, section, up = true, among = TV_SECTIONS)) })
        add("Move down" to { store.setHomeOrder(movedAmong(s.homeOrder, section, up = false, among = TV_SECTIONS)) })
        val hidden = section in s.homeHidden
        add((if (hidden) "Show on Home" else "Hide from Home") to { store.setHomeHidden(if (hidden) s.homeHidden - section else s.homeHidden + section) })
        // Your listening and On this day have a look of their own, as on the phone (HomeSection.lookable).
        if (section.lookable) add("Look: ${look.label}" to { store.setHomeLook(section, nextLook(look)) })
        if (section.lookable) when (look) {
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
    }
    // Every choice keeps the list open: it shows what each press did, and Back closes it.
    TvChoices(section.label, choices, onDismiss, keepOpen = choices.map { it.first }.toSet())
}

/** The TV's rows in Home's order. */
internal fun tvOrder(s: AppSettings): List<HomeSection> = s.homeOrder.filter { it in TV_SECTIONS }

/** "Shown · Tiles", "Shown · Cover grid 3×2 · no title", "Hidden". */
internal fun rowSummary(section: HomeSection, s: AppSettings): String {
    if (section in s.homeHidden) return "Hidden"
    val look = tvLook(section, s.homeLooks[section])
    val lookWords = when (look) {
        HomeLook.COVER_GRID -> "${look.label} ${(s.homeCoverGrids[section] ?: CoverGridSize.DEFAULT).label}"
        HomeLook.GRID -> "${look.label} of ${s.homeGridSizes[section] ?: TV_GRID_SIZE}"
        else -> look.label
    }
    return listOfNotNull("Shown", lookWords.takeIf { section.lookable }, "no title".takeIf { section in s.homeUntitled }, "no lines".takeIf { section in s.homeNoLines })
        .joinToString(" · ")
}

/** [order] with [section] swapped with the nearest one before (or after) it that's also in [among]; the same if none is. */
internal fun movedAmong(order: List<HomeSection>, section: HomeSection, up: Boolean, among: Collection<HomeSection>): List<HomeSection> {
    val from = order.indexOf(section)
    if (from < 0) return order
    val indices = if (up) (from - 1 downTo 0) else (from + 1 until order.size)
    val to = indices.firstOrNull { order[it] in among } ?: return order
    return order.toMutableList().apply { this[from] = order[to]; this[to] = section }
}

/** The TV look after [look], round again after the last. */
internal fun nextLook(look: HomeLook): HomeLook = TV_LOOKS[(TV_LOOKS.indexOf(look) + 1).mod(TV_LOOKS.size)]

private fun next(value: Int, range: IntRange): Int = if (value >= range.last) range.first else value + 1

private fun nextIn(value: Int, steps: List<Int>): Int = steps.firstOrNull { it > value } ?: steps.first()
