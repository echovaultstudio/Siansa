package app.siansa.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import app.siansa.data.CardLook
import app.siansa.data.HomeLook
import app.siansa.data.HomeSection
import app.siansa.mix.CardRow
import app.siansa.mix.CardSource
import app.siansa.mix.PinnedCard

/** The card types one of your cards can be: every one a row has; a book card is Cover rows. */
internal fun cardLooks(card: PinnedCard): List<HomeLook> =
    if (card.contents.fromBooks) listOf(HomeLook.COVER_ROWS) else HomeLook.offered(HomeSection.CARDS)

/** What a card's row is made of, for the choices its cog has: mixes (several covers each), or a cover each. */
internal fun cardKind(card: PinnedCard): RowKind = if (card.source == CardSource.BEATS) RowKind.MIXES else RowKind.ALBUMS

/**
 * One of your cards' cog (the owner, 1 Dec: "custom cards need the same design as normal cards plus the extras"): the
 * sheet every row of Home has (Show, Look, Cards), and a part of its own, Card: its name, and what's in it, which
 * opens the card's page ([onContents]; without it, on that page itself, the part is left out). Each choice is given to
 * [onChange] at once, as a row's is; a name when its line is closed or the sheet is.
 */
@Composable
internal fun CardRowSheet(
    card: PinnedCard,
    homeCardLook: CardLook,
    onChange: (PinnedCard) -> Unit,
    onDismiss: () -> Unit,
    onContents: (() -> Unit)? = null,
    sheet: Boolean = true,
    opened: Set<String> = emptySet(),
) {
    var c by remember(card.id) { mutableStateOf(card) }
    var name by remember(card.id) { mutableStateOf(card.title) }
    fun set(new: PinnedCard) { c = new; onChange(new) }
    fun row(change: (CardRow) -> CardRow) = set(c.copy(row = change(c.homeRow)))
    fun named() { if (name.trim() != c.title && name.isNotBlank()) set(c.copy(title = name.trim())) }
    val r = c.homeRow
    HomeLookDialog(
        HomeSection.CARDS, r.look,
        titleShown = r.title, onTitleShown = { on -> row { it.copy(title = on) } },
        linesShown = r.lines, onLinesShown = { on -> row { it.copy(lines = on) } },
        onPick = { look -> row { it.copy(look = look) } },
        onDismiss = { named(); onDismiss() },
        gridSize = r.gridSize, onGridSize = { n -> row { it.copy(gridSize = n) } },
        coverGrid = r.coverGrid, onCoverGrid = { g -> row { it.copy(columns = g.columns, rows = g.rows) } },
        variant = r.variant, onVariant = { v -> row { it.copy(variant = v) } },
        picture = r.picture, onPicture = { p -> row { it.copy(picture = p) } },
        heroCardPicture = r.heroCardPicture, onHeroCardPicture = { p -> row { it.copy(heroCardPicture = p) } },
        pictureColours = r.pictureColours, onPictureColours = { p -> row { it.copy(pictureColours = p) } },
        cardLook = CardLook.entries.firstOrNull { it.name == r.colour } ?: CardLook.AS_HOME, homeCardLook = homeCardLook,
        onCardLook = { look -> row { it.copy(colour = if (look == CardLook.AS_HOME) "" else look.name) } },
        names = r.names, onNames = { n -> row { it.copy(names = n) } },
        crateSize = r.size, onCrateSize = { size -> row { it.copy(size = size) } },
        onHome = c.shown, onOnHome = { set(c.copy(shown = it)) },
        beats = c.source == CardSource.BEATS,
        // As it came: the look it was made with.
        onReset = { set(c.copy(row = null)) },
        sheet = sheet, opened = opened,
        label = c.title.ifBlank { "Your card" }, stateKey = card.id, kind = cardKind(c), looks = cardLooks(c), defaultLook = c.copy(row = null).homeLook,
        extras = if (onContents == null) null else { open, toggle ->
            SheetPart("Card")
            ValueLine("Name", c.title, "name" in open, "cardName") { if ("name" in open) named(); toggle("name") }
            if ("name" in open) {
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name on Home") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { named(); toggle("name") }),
                    modifier = Modifier.fillMaxWidth().padding(bottom = Space.Medium).testTag("cardNameField"))
            }
            SheetRule()
            // What it shows and where from: on the card's own page.
            ValueLine("What's in it", c.detail, false, "cardContents") { named(); onContents() }
        },
    )
}
