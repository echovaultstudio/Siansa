package app.siansa.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.siansa.data.HomeSection
import app.siansa.data.PictureColours
import app.siansa.mix.CardSource
import app.siansa.mix.PinnedCard

/** What a card's row is made of, for the choices its cog has: mixes (several covers each), or a cover each. */
internal fun cardKind(card: PinnedCard): RowKind = if (card.source == CardSource.BEATS) RowKind.MIXES else RowKind.ALBUMS

/**
 * One of your cards' cog: the sheet every row of Home has ([RowSheet]), with its name and its contents under This row;
 * its contents open the card's page ([onContents]; without it, on that page itself, the part is left out). [onRemove] takes the card off
 * Home for good, without it there's no line for that. Each choice is
 * given to [onChange] at once, as a row's is; a name when its line is closed or the sheet is.
 */
@Composable
internal fun CardRowSheet(
    card: PinnedCard,
    homeColour: PictureColours,
    onChange: (PinnedCard) -> Unit,
    onDismiss: () -> Unit,
    onContents: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
    sheet: Boolean = true,
    opened: Set<String> = emptySet(),
) {
    var c by remember(card.id) { mutableStateOf(card) }
    var name by remember(card.id) { mutableStateOf(card.title) }
    fun set(new: PinnedCard) { c = new; onChange(new) }
    fun named() { if (name.trim() != c.title && name.isNotBlank()) set(c.copy(title = name.trim())) }
    RowSheet(
        RowOf(HomeSection.CARDS, c.title.ifBlank { "Your card" }, cardKind(c), beats = c.source == CardSource.BEATS, key = card.id),
        c.homeRow, onRow = { set(c.copy(row = it)) },
        onDismiss = { named(); onDismiss() },
        onHome = c.shown, onOnHome = { set(c.copy(shown = it)) },
        homeColour = homeColour,
        // The look it was made with.
        came = c.copy(row = null).homeRow, onReset = { set(c.copy(row = null)) },
        own = if (onContents == null) null else { open, toggle ->
            CardLines(name, { name = it }, c.title, c.detail, "name" in open, { toggle("name") }, ::named, onContents, onRemove)
        },
        sheet = sheet, opened = opened,
    )
}
