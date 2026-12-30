package app.siansa.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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

/**
 * How a card of your own looks, on its page: the card types to swipe through, drawn with [covers], and the lines a row's cog
 * has ([RowSheet]), without those the card type settles by itself.
 */
@Composable
internal fun CardLookLines(card: PinnedCard, homeColour: PictureColours, covers: List<String>, onChange: (PinnedCard) -> Unit) {
    val of = RowOf(HomeSection.CARDS, card.title, cardKind(card), beats = card.source == CardSource.BEATS, key = card.id)
    val row = card.homeRow
    var open by remember { mutableStateOf<String?>(null) }
    fun set(new: CardRow) = onChange(card.copy(row = new))
    fun toggle(line: String) { open = if (open == line) null else line }
    LookStrip(row.look, covers, row.blackWhite, Space.Page, Modifier.padding(bottom = Space.Small).testTag("cardLook")) { set(row.withLook(it)) }
    val lines = rowLines(of, row)
    Column(Modifier.testTag("cardLookLines")) {
        if (lines.layout == null) LayoutLine(of, row, null, open == "layout", { toggle("layout") }, ::set)
        if (lines.amount == null) AmountLine(row, null, open == "amount", { toggle("amount") }, ::set)
        if (lines.pictures == null) PicturesLine(of, row, null, open == "pictures", { toggle("pictures") }, ::set)
        if (lines.names == null) NamesLine(of, row, null, open == "names", { toggle("names") }, ::set)
        if (lines.colour == null || lines.blackWhite == null) ColourLine(of, row, homeColour, lines, open == "colour", { toggle("colour") }, ::set)
        if (lines.title == null) SwitchLine("Title", "", row.title, "homeTitleShown") { set(row.copy(title = it)) }
        if (lines.descriptions == null) SwitchLine("Descriptions", "", row.lines, "homeCardLines") { set(row.copy(lines = it)) }
    }
}
