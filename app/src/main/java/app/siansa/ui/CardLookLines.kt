package app.siansa.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.testTag
import app.siansa.data.HomeSection
import app.siansa.data.PictureColours
import app.siansa.mix.CardRow
import app.siansa.mix.CardSource
import app.siansa.mix.PinnedCard

/** Choices in one line to swipe through, where a page has no room for them to wrap. */
@Composable
internal fun <T> SwipeChoice(options: List<T>, chosen: T, label: (T) -> String, tag: (T) -> String, onPick: (T) -> Unit) {
    // The one chosen as the page opened comes first, so it's in sight; they stay where they are from then on.
    val first = remember { chosen }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
        options.sortedBy { it != first }.forEach { option ->
            SiansaChip(selected = option == chosen, onClick = { onPick(option) }, label = { Text(label(option)) }, modifier = Modifier.testTag(tag(option)))
        }
    }
}

/** What a card's row is made of, for the choices its look has: mixes (several covers each), or a cover each. */
internal fun cardKind(card: PinnedCard): RowKind = if (card.source == CardSource.BEATS) RowKind.MIXES else RowKind.ALBUMS

/** How a card of your own looks, on its page: what a row's cog has ([LookLines]), one line open at a time. */
@Composable
internal fun CardLookLines(card: PinnedCard, homeColour: PictureColours, onChange: (PinnedCard) -> Unit) {
    val of = RowOf(HomeSection.CARDS, card.title, cardKind(card), beats = card.source == CardSource.BEATS, key = card.id)
    var open by remember { mutableStateOf<String?>(null) }
    LookLines(of, card.homeRow, homeColour, Space.Page, setOfNotNull(open), { open = if (open == it) null else it }) { onChange(card.copy(row = it)) }
}

/**
 * The look of [of] while it's set as [row]: its card types to swipe through, then a line for each other choice, those in
 * [open] with their options under them. A line is there only where it changes something ([rowLines]).
 */
@Composable
internal fun LookLines(of: RowOf, row: CardRow, homeColour: PictureColours, margin: Dp, open: Set<String>, onToggle: (String) -> Unit, onRow: (CardRow) -> Unit) {
    LookStrip(row.look, margin, Modifier.padding(bottom = Space.Small).testTag("rowLook"), cardTypes(of)) { onRow(row.withLook(it)) }
    val lines = rowLines(of, row)
    if (lines.layout == null) LayoutLine(of, row, "layout" in open, { onToggle("layout") }, onRow)
    if (lines.amount == null) AmountLine(row, "amount" in open, { onToggle("amount") }, onRow)
    if (lines.pictures == null) PicturesLine(of, row, "pictures" in open, { onToggle("pictures") }, onRow)
    if (lines.names == null) NamesLine(of, row, "names" in open, { onToggle("names") }, onRow)
    if (lines.colour == null || lines.blackWhite == null) ColourLine(of, row, homeColour, lines, "colour" in open, { onToggle("colour") }, onRow)
    // Off leaves only the gap above the row (issue #961), and a hero without the row's name on it.
    if (lines.title == null) SwitchLine("Title", "", row.title, "homeTitleShown") { onRow(row.copy(title = it)) }
    // What's in a mix, an album's artist.
    if (lines.descriptions == null) SwitchLine("Descriptions", "", row.lines, "homeCardLines") { onRow(row.copy(lines = it)) }
}
