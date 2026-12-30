package app.siansa.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.siansa.data.AppSettings
import app.siansa.data.CardNames
import app.siansa.data.CrateSize
import app.siansa.data.HomeLook
import app.siansa.data.LookVariant
import app.siansa.data.PictureColours
import app.siansa.data.homeRow
import app.siansa.mix.CardRow

/** The lines only one row has, for the last part of its cog: told which lines are open, and how one is opened or closed. */
internal typealias RowOwnLines = @Composable (open: Set<String>, toggle: (String) -> Unit) -> Unit

/** How [of]'s row comes, with nothing chosen yet. */
internal fun cameAs(of: RowOf, came: AppSettings = AppSettings()): CardRow = came.homeRow(of.section, of.beats)

/**
 * A row's settings under its cog in Arrange Home: one sheet for every row, with the same lines in the same places. **Show**
 * is what's there, **Look** its card type and how that's laid out, **Cards** what's on them; each choice is one line with
 * what's chosen on it, and a tap opens its options under it. A line the row's card type settles by itself says how, and
 * can't be pressed ([rowLines]). What only this row has comes last, under **This row** ([own]).
 *
 * [row] is how it's set and [onRow] is given each change as it's made. [came] is how it came, for Reset this row
 * ([onReset]); [needs] says what the row can't do without, while that's missing. As a sheet over the page, or with
 * [sheet] off its contents alone with [opened] of its lines open, for the screenshot tests.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RowSheet(
    of: RowOf,
    row: CardRow,
    onRow: (CardRow) -> Unit,
    onDismiss: () -> Unit,
    onHome: Boolean = true,
    onOnHome: (Boolean) -> Unit = {},
    homeColour: PictureColours = PictureColours.COVERS,
    // Whether there's a service that knows songs' moods.
    came: CardRow = cameAs(of),
    onReset: () -> Unit = {},
    needs: String? = null,
    own: RowOwnLines? = null,
    sheet: Boolean = true,
    opened: Set<String> = emptySet(),
) {
    // A change shows at once here: what's saved comes back a moment later.
    var home by remember(of.key, onHome) { mutableStateOf(onHome) }
    var now by remember(of.key, row) { mutableStateOf(row) }
    var open by remember(of.key) { mutableStateOf(opened) }
    fun toggle(line: String) { open = if (line in open) open - line else open + line }
    fun set(new: CardRow) { now = new; onRow(new) }
    val lines = rowLines(of, now)
    val contents: @Composable () -> Unit = {
        Column(Modifier.padding(horizontal = Space.Section).verticalScroll(rememberScrollState()).testTag("rowSheet")) {
            RowSheetHead(of, now, homeColour, onDismiss)
            if (needs != null) Text(needs, style = TextStyles.Detail, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("rowNeeds"))

            SheetPart("Show")
            SwitchLine("On Home", "Show this row", home, "rowOnHome") { home = it; onOnHome(it) }
            SheetRule()
            // Off leaves only the gap above the row (issue #961), and a hero without the row's name on it.
            SwitchLine("Title", "The row's name", now.title, "homeTitleShown", lines.title) { set(now.copy(title = it)) }
            SheetRule()
            // What's in a mix, an album's artist.
            SwitchLine("Descriptions", "Each card's small line", now.lines, "homeCardLines", lines.descriptions) { set(now.copy(lines = it)) }

            SheetPart("Look")
            // Every card type for every row (#1261). No "As it is": the one the row comes in is one of them.
            ValueLine("Card type", now.look.label, "look" in open, "rowLook") { toggle("look") }
            if ("look" in open) LookCards(now.look, Modifier.padding(bottom = Space.Medium)) { set(now.withLook(it)) }
            SheetRule()
            LayoutLine(of, now, lines.layout, "layout" in open, { toggle("layout") }, ::set)
            SheetRule()
            AmountLine(now, lines.amount, "amount" in open, { toggle("amount") }, ::set)

            SheetPart("Cards")
            PicturesLine(of, now, lines.pictures, "pictures" in open, { toggle("pictures") }, ::set)
            SheetRule()
            // The pictures alone: a card's colour is Colour's.
            SwitchLine("Black and white", "Covers and photos", now.blackWhite, "rowBlackWhite", lines.blackWhite) { set(now.copy(blackWhite = it)) }
            SheetRule()
            NamesLine(of, now, lines.names, "names" in open, { toggle("names") }, ::set)
            SheetRule()
            ColourLine(of, now, homeColour, lines.colour, "colour" in open, { toggle("colour") }, ::set)

            if (own != null) {
                SheetPart("This row")
                own(open) { toggle(it) }
            }

            TextButton(
                // As it came, here first, so the sheet shows it at once.
                onClick = { now = came; open = emptySet(); onReset() },
                modifier = Modifier.fillMaxWidth().padding(top = Space.Page).testTag("rowReset"),
            ) { Text("Reset this row", color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(Space.Section))
        }
    }
    if (sheet) SiansaSheet(onDismiss = onDismiss) { contents() }
    else contents()
}

/** What it is: a card in its colour, its name, and its card type and pictures in a few words; and Done. */
@Composable
private fun RowSheetHead(of: RowOf, row: CardRow, homeColour: PictureColours, onDismiss: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Medium), modifier = Modifier.padding(bottom = Space.Small)) {
        RowColourSample(row.colourDrawn(homeColour), Modifier.size(SHEET_SAMPLE))
        Column(Modifier.weight(1f)) {
            // On one line, a little smaller where it's long, so the lines under it are where every cog has them.
            WholeWordsText(of.label, TextStyles.Title.copy(fontWeight = FontWeight.ExtraBold), maxLines = 1, minScale = NAME_SMALLEST)
            Text(rowSummary(row.look, row.picture.shown(of.beats)), style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("rowSummary"))
        }
        TextButton(onClick = onDismiss, modifier = Modifier.testTag("rowSettingsDone")) { Text("Done", fontWeight = FontWeight.Bold) }
    }
}

/** The card type's own ways to be laid out: tiles big or small, a hero with the next three, wide cards with Play. */
@Composable
internal fun LayoutLine(of: RowOf, row: CardRow, fixed: String?, open: Boolean, onToggle: () -> Unit, onRow: (CardRow) -> Unit) {
    val layout = row.layout(of.section)
    val under = Modifier.padding(bottom = Space.Medium)
    ValueLine("Layout", if (row.look == HomeLook.TILES) row.size.label else layout?.labelFor(of.section).orEmpty(), open, "rowLayout", fixed = fixed, onClick = onToggle)
    when {
        !open || fixed != null -> Unit
        row.look == HomeLook.TILES -> SegmentBar(CrateSize.OFFERED, row.size, { it.label }, { "crateSize-" + it.name.lowercase() }, under) { onRow(row.copy(size = it)) }
        layout != null -> SegmentBar(LookVariant.of(row.look, of.section), layout, { it.labelFor(of.section) }, { "lookVariant-${it.id}" }, under) { onRow(row.copy(variant = it)) }
    }
}

/** How many of its things it shows: the most a row that's swiped has, rows of shortcuts, or a grid's columns and rows. */
@Composable
internal fun AmountLine(row: CardRow, fixed: String?, open: Boolean, onToggle: () -> Unit, onRow: (CardRow) -> Unit) {
    val grid = row.look == HomeLook.COVER_GRID
    val swipes = swiped(row.look)
    val rows = shortcutRows(row.gridSize)
    val under = Modifier.padding(bottom = Space.Medium)
    ValueLine("How many", when { swipes -> "Up to ${row.most}"; grid -> row.coverGrid.onPhone.label; rows == 1 -> "1 row"; else -> "$rows rows" }, open, "rowAmount", fixed = fixed, onClick = onToggle)
    if (!open || fixed != null) return
    if (swipes) StopSlider(HomeLook.MOST_STOPS, row.most, { "$it" }, { "rowMost-$it" }, under, sliderTag = "rowAmountSlider") { onRow(row.copy(most = it)) }
    else if (grid) CoverGridSteppers(row.coverGrid.onPhone, under) { onRow(row.copy(columns = it.columns, rows = it.rows)) }
    else StopSlider(SHORTCUT_ROWS.toList(), rows, { "$it" }, { "shortcutRows-$it" }, under, sliderTag = "rowAmountSlider") { onRow(row.copy(gridSize = it * 2)) }
}

/** Which pictures its cards show. */
@Composable
internal fun PicturesLine(of: RowOf, row: CardRow, fixed: String?, open: Boolean, onToggle: () -> Unit, onRow: (CardRow) -> Unit) {
    val picture = row.picture.shown(of.beats)
    ValueLine("Pictures", picture.label, open, "rowPicture", fixed = fixed, onClick = onToggle)
    if (open && fixed == null) Column(Modifier.padding(bottom = Space.Medium), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
        PillChoice(pictureChoices(of, row), picture, { it.label }, { "pictureStyle-${it.id}" }, Modifier.testTag("pictureStyle")) { onRow(row.copy(picture = it)) }
        Text(picture.blurb + ".", style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Where its cards' names are. On a cover Siansa Beats drew a name is on it or under it ([CardNames.forPicture]). */
@Composable
internal fun NamesLine(of: RowOf, row: CardRow, fixed: String?, open: Boolean, onToggle: () -> Unit, onRow: (CardRow) -> Unit) {
    val picture = row.picture.shown(of.beats)
    ValueLine("Names", row.names.shown(picture).label, open, "rowNames", fixed = fixed, onClick = onToggle)
    if (open && fixed == null) SegmentBar(CardNames.forPicture(picture), row.names.shown(picture), { it.label }, { "cardNames-${it.id}" }, Modifier.padding(bottom = Space.Medium)) { onRow(row.copy(names = it)) }
}

/** Its cards' colour: as Home, or one of its own. */
@Composable
internal fun ColourLine(of: RowOf, row: CardRow, homeColour: PictureColours, fixed: String?, open: Boolean, onToggle: () -> Unit, onRow: (CardRow) -> Unit) {
    ValueLine("Colour", RowColour.of(rowColourShown(row)).label, open, "rowColour", swatch = { ColourDot(row.colourDrawn(homeColour)) }, fixed = fixed, onClick = onToggle)
    if (open && fixed == null) RowColourPicker(rowColourShown(row), homeColour, Modifier.padding(bottom = Space.Medium), rowColours(of, row)) { onRow(row.withColour(it)) }
}

private val SHEET_SAMPLE = 44.dp

/** How small a long name may get at the top of its cog. */
private const val NAME_SMALLEST = 0.75f
