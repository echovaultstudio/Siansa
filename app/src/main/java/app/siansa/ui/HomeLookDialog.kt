package app.siansa.ui

import app.siansa.data.cardNames
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.Arrangement
import app.siansa.data.CardLook
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import kotlin.math.roundToInt
import androidx.compose.ui.platform.testTag
import app.siansa.data.AppSettings
import androidx.compose.material3.Slider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.siansa.data.HomeLook
import app.siansa.data.HomeSection

/** The card types one of Home's rows can take (issue #655), [current] the one it shows ([HomeLook.of]). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun HomeLookDialog(
    section: HomeSection,
    current: HomeLook,
    titleShown: Boolean,
    onTitleShown: (Boolean) -> Unit,
    // Whether its cards show their lines.
    linesShown: Boolean = true,
    onLinesShown: (Boolean) -> Unit = {},
    onPick: (HomeLook) -> Unit,
    onDismiss: () -> Unit,
    gridSize: Int = HomeLook.GRID_MOST,
    onGridSize: (Int) -> Unit = {},
    coverGrid: app.siansa.data.CoverGridSize = app.siansa.data.CoverGridSize.DEFAULT,
    onCoverGrid: (app.siansa.data.CoverGridSize) -> Unit = {},
    // Its look's own layout: shortcut tiles, a featured cover grid, a hero banner.
    variant: app.siansa.data.LookVariant? = null,
    onVariant: (app.siansa.data.LookVariant) -> Unit = {},
    // How its cards' pictures show.
    picture: app.siansa.data.PictureStyle = app.siansa.data.PictureStyle.AUTO,
    onPicture: (app.siansa.data.PictureStyle) -> Unit = {},
    // And the cards at its hero's foot theirs, chosen apart.
    heroCardPicture: app.siansa.data.PictureStyle = app.siansa.data.PictureStyle.AUTO,
    onHeroCardPicture: (app.siansa.data.PictureStyle) -> Unit = {},
    // Where its pictures' colours come from.
    pictureColours: app.siansa.data.PictureColours = app.siansa.data.PictureColours.COVERS,
    onPictureColours: (app.siansa.data.PictureColours) -> Unit = {},
    // Shortcuts alone: how many rows of tiles it shows; null for every other row.
    shortcutRows: Int? = null,
    onShortcutRows: (Int) -> Unit = {},
    // Shortcuts alone: what's pinned to it, and what fills the rest; null for every other row.
    pinnedShortcuts: List<app.siansa.data.RecentPlay>? = null,
    onMovePin: (String, Int) -> Unit = { _, _ -> },
    onUnpin: (String) -> Unit = {},
    shortcutFill: app.siansa.data.ShortcutFill = app.siansa.data.ShortcutFill.RECENT,
    onShortcutFill: (app.siansa.data.ShortcutFill) -> Unit = {},
    // Artist radios: whose artists (null: not offered).
    artistsFrom: app.siansa.mix.ArtistsFrom? = null,
    onArtistsFrom: (app.siansa.mix.ArtistsFrom) -> Unit = {},
    // Its cards' colour: its own, or [CardLook.AS_HOME], which is [homeCardLook].
    cardLook: CardLook = CardLook.AS_HOME,
    homeCardLook: CardLook = CardLook.DEFAULT,
    onCardLook: (CardLook) -> Unit = {},
    // Your cards: each card's look is its own, chosen in Settings; this opens it (null: the row's looks are listed).
    onOpenSettings: (() -> Unit)? = null,
    // As a carousel, each name and its details on the cover or under the row.
    // Where its cards show their names: the same choice for every look with pictures.
    names: app.siansa.data.CardNames = app.siansa.data.CardNames.AUTO,
    onNames: (app.siansa.data.CardNames) -> Unit = {},
    // As a carousel, big, compact or small.
    crateSize: app.siansa.data.CrateSize = app.siansa.data.CrateSize.BIG,
    onCrateSize: (app.siansa.data.CrateSize) -> Unit = {},
    // Whether the row is on Home at all, and back to how it came.
    onHome: Boolean = true,
    onOnHome: (Boolean) -> Unit = {},
    // Siansa Beats fills this row: its mixes are drawn as the carousel, which decides what its cog offers ([rowOptions]).
    beats: Boolean = false,
    onReset: () -> Unit = {},
    // As a sheet over the page; false draws its contents alone, with [opened] of its lines open, for the screenshot test.
    sheet: Boolean = true,
    opened: Set<String> = emptySet(),
    // One of your cards: its
    // name in place of the section's, what its choices are kept by, what it's made of, the card types it can be, the
    // one it came in, and its own lines, drawn as a part under Show ([extras]: the open lines, and how one is opened).
    label: String = section.label,
    stateKey: Any = section,
    kind: RowKind = RowKind.of(section),
    looks: List<HomeLook> = HomeLook.offered(section, beats),
    defaultLook: HomeLook = HomeLook.default(section, beats),
    extras: (@Composable (Set<String>, (String) -> Unit) -> Unit)? = null,
) {
    // The switch shows its change at once: the dialog stays open for the look.
    var home by remember(stateKey) { mutableStateOf(onHome) }
    var shown by remember(stateKey) { mutableStateOf(titleShown) }
    var lines by remember(stateKey) { mutableStateOf(linesShown) }
    var rows by remember(stateKey) { mutableStateOf(shortcutRows ?: SHORTCUT_ROWS.last) }
    var fill by remember(stateKey) { mutableStateOf(shortcutFill) }
    var look by remember(stateKey) { mutableStateOf(current) }
    var tiles by remember(stateKey) { mutableStateOf(gridSize) }
    var coverGridSize by remember(stateKey) { mutableStateOf(coverGrid) }
    var layout by remember(stateKey) { mutableStateOf(variant) }
    var pictureStyle by remember(stateKey) { mutableStateOf(picture) }
    var heroCardStyle by remember(stateKey) { mutableStateOf(heroCardPicture) }
    var pictureColour by remember(stateKey) { mutableStateOf(pictureColours) }
    var cardNames by remember(stateKey) { mutableStateOf(names) }
    var size by remember(stateKey) { mutableStateOf(crateSize) }
    var colour by remember(stateKey) { mutableStateOf(cardLook) }
    var from by remember(stateKey) { mutableStateOf(artistsFrom ?: app.siansa.mix.ArtistsFrom.BOTH) }
    // One sheet in three parts (from the mockup): switches for what shows, then the look, then the
    // cards. Each choice is one line with what's chosen on it; a tap opens its options under it. Only what the chosen
    // look has is listed.
    var open by remember(stateKey) { mutableStateOf(opened) }
    fun toggle(part: String) { open = if (part in open) open - part else open + part }
    val asHome = asHomeCardLook(section, homeCardLook)
    val variants = app.siansa.data.LookVariant.of(look)
    val style = layout?.takeIf { it in variants } ?: variants.firstOrNull()
    val heroCards = look == HomeLook.BANNER && (style?.cardsUnder ?: 0) > 0
    // Only the choices that do something for this row as it's set. Your cards' row has its own few.
    val options = rowOptions(section, look, style, pictureStyle, beats, kind)
    val ownCards = onOpenSettings != null
    val contents: @Composable () -> Unit = {
        Column(Modifier.padding(horizontal = Space.Section).verticalScroll(rememberScrollState()).testTag("homeLookDialog")) {
            // What it is: a card in its colour, its name, and its look and pictures in a few words.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Medium), modifier = Modifier.padding(bottom = Space.Small)) {
                CardLookSample(if (colour == CardLook.AS_HOME) asHome else colour, Modifier.size(SHEET_SAMPLE))
                Column(Modifier.weight(1f)) {
                    Text(label, style = TextStyles.Title, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (onOpenSettings == null) {
                        Text(rowSummary(look, style, pictureStyle), style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("rowSummary"))
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.testTag("rowSettingsDone")) { Text("Done", fontWeight = FontWeight.Bold) }
            }

            SheetPart("Show")
            SwitchLine("On Home", "Show this row", home, "rowOnHome") { home = it; onOnHome(it) }
            if (ownCards || options.title) {
                SheetRule()
                // Its title on Home (issue #961): off leaves only the gap above the section.
                SwitchLine("Title", "The heading above it", shown, "homeTitleShown") { shown = it; onTitleShown(it) }
            }
            if (!ownCards && options.descriptions) {
                SheetRule()
                // Its cards' lines: what's in a mix, an album's artist, on the card or under it.
                SwitchLine("Descriptions", "The small line on or under each card", lines, "homeCardLines") { lines = it; onLinesShown(it) }
            }
            if (artistsFrom != null) {
                SheetRule()
                ValueLine("Artists from", from.label, "from" in open, "rowArtistsFrom") { toggle("from") }
                if ("from" in open) {
                    SegmentBar(app.siansa.mix.ArtistsFrom.entries, from, { it.label }, { "artistsFrom-${it.id}" }, Modifier.padding(bottom = Space.Medium)) { from = it; onArtistsFrom(it) }
                }
            }

            extras?.invoke(open) { toggle(it) }

            SheetPart("Look")
            if (onOpenSettings != null) {
                // Your cards: each is its own row in its own look, set where the card is made.
                Text("Each of your cards has its own look, set with the card.", style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = onOpenSettings, modifier = Modifier.testTag("homeLookCardsSettings")) { Text("Your cards in Settings") }
            } else {
                // Every card type for every row (#1261): Siansa Beats' rows and Shortcuts too. No "As it is": the row's own is one of them.
                ValueLine("Card type", look.label, "look" in open, "rowLook") { toggle("look") }
                if ("look" in open) LookCards(look, Modifier.padding(bottom = Space.Medium), looks) { look = it; onPick(it) }
                if (variants.size > 1 && style != null) {
                    SheetRule()
                    // Shortcuts' four shapes on a slider: a bar of four broke their names. Open, the
                    // chosen one's name stands under its stop only, so the line above doesn't say it twice.
                    val onSlider = look == HomeLook.GRID && section == HomeSection.QUICK
                    ValueLine(variantTitle(look), if (onSlider && "style" in open) "" else style.label, "style" in open, "rowStyle") { toggle("style") }
                    if ("style" in open) {
                        if (onSlider) {
                            StopSlider(variants, style, { it.label }, { "lookVariant-${it.id}" }, Modifier.padding(bottom = Space.Medium), sliderTag = "rowStyleSlider", onlyChosen = true) { layout = it; onVariant(it) }
                        } else {
                            SegmentBar(variants, style, { shortLabel(it) }, { "lookVariant-${it.id}" }, Modifier.padding(bottom = Space.Medium)) { layout = it; onVariant(it) }
                        }
                    }
                }
                // How many rows of shortcuts, for Shortcuts as its grid; any other row as a Shortcut grid has Tiles, below.
                if (shortcutRows != null && look == HomeLook.GRID) {
                    SheetRule()
                    ValueLine("Rows", "$rows", "rows" in open, "rowRows") { toggle("rows") }
                    if ("rows" in open) {
                        StopSlider(SHORTCUT_ROWS.toList(), rows, { "$it" }, { "shortcutRows-$it" }, Modifier.padding(bottom = Space.Medium), sliderTag = "rowRowsSlider") { rows = it; onShortcutRows(it) }
                    }
                }
                // Shortcuts: what's pinned, in its order, and what fills the rest, whatever its type.
                if (pinnedShortcuts != null) {
                    SheetRule()
                    ValueLine("Pinned", if (pinnedShortcuts.isEmpty()) "None" else "${pinnedShortcuts.size}", "pinned" in open, "rowPinned") { toggle("pinned") }
                    if ("pinned" in open) PinnedShortcutList(pinnedShortcuts, onMovePin, onUnpin, Modifier.padding(bottom = Space.Medium))
                    SheetRule()
                    ValueLine("Fill the rest with", fill.label, "fill" in open, "rowFill") { toggle("fill") }
                    if ("fill" in open) {
                        // Chips that wrap whole: four in one bar broke "Playlists" and "Nothing" in two at a large font.
                        androidx.compose.foundation.layout.FlowRow(
                            Modifier.padding(bottom = Space.Medium).testTag("shortcutFills"),
                            horizontalArrangement = Arrangement.spacedBy(Space.Small),
                        ) {
                            app.siansa.data.ShortcutFill.entries.forEach { f ->
                                SiansaChip(selected = f == fill, onClick = { fill = f; onShortcutFill(f) }, label = { Text(f.short) }, modifier = Modifier.testTag("shortcutFill-${f.id}"))
                            }
                        }
                    }
                }
                if (look == HomeLook.GRID && shortcutRows == null) {
                    SheetRule()
                    ValueLine("Tiles", "$tiles", "tiles" in open, "rowTiles") { toggle("tiles") }
                    if ("tiles" in open) GridSizeChips(tiles, Modifier.padding(bottom = Space.Medium)) { tiles = it; onGridSize(it) }
                }
                // One featured has its own six; the columns and rows are for an even grid.
                if (look == HomeLook.COVER_GRID && style != app.siansa.data.LookVariant.FEATURED) {
                    SheetRule()
                    ValueLine("Columns and rows", coverGridSize.label, "grid" in open, "rowCoverGrid") { toggle("grid") }
                    if ("grid" in open) CoverGridSteppers(coverGridSize, Modifier.padding(bottom = Space.Medium)) { coverGridSize = it; onCoverGrid(it) }
                }
                if (look in HomeLook.SIZED) {
                    SheetRule()
                    ValueLine("Size", size.label, "size" in open, "rowSize") { toggle("size") }
                    if ("size" in open) {
                        SegmentBar(app.siansa.data.CrateSize.entries, size, { it.label }, { "crateSize-" + it.name.lowercase() }, Modifier.padding(bottom = Space.Medium)) { size = it; onCrateSize(it) }
                    }
                }
            }

            val anyColour = ownCards || options.colour
            if (ownCards || options.pictures.isNotEmpty() || heroCards || options.names || anyColour) SheetPart("Cards")
            // A rule between the lines that are there.
            var lined = false
            if (!ownCards) {
                // A hero with cards under it: the hero's picture, and the cards' own.
                if (options.pictures.isNotEmpty()) {
                    lined = true
                    ValueLine(if (heroCards) "Picture of the big card" else "Pictures", pictureStyle.label, "picture" in open, "rowPicture") { toggle("picture") }
                    if ("picture" in open) PictureChips(pictureStyle, "pictureStyle", options.pictures) { pictureStyle = it; onPicture(it) }
                }
                if (heroCards) {
                    if (lined) SheetRule()
                    lined = true
                    ValueLine("Pictures of the cards under it", heroCardStyle.label, "cards" in open, "rowHeroCardPicture") { toggle("cards") }
                    if ("cards" in open) PictureChips(heroCardStyle, "heroCardPictureStyle") { heroCardStyle = it; onHeroCardPicture(it) }
                }
                if (options.names) {
                    if (lined) SheetRule()
                    lined = true
                    ValueLine("Names", cardNames.label, "names" in open, "rowNames") { toggle("names") }
                    if ("names" in open) {
                        SegmentBar(app.siansa.data.CardNames.entries, cardNames, { it.label }, { "cardNames-${it.id}" }, Modifier.padding(bottom = Space.Medium)) { cardNames = it; onNames(it) }
                    }
                }
            }
            // One Colour for the row: the card's colour and its pictures' in one choice, Your listening's swatches, As Home first and
            // the sets of colours last. Every row has one (#1261); Shortcuts' tiles stay plain until it has its own.
            val chosenColour = RowColour.of(colour, pictureColour)
            val colourOptions = rowColours(options.takeIf { !ownCards }, chosenColour)
            if (anyColour) {
                if (lined) SheetRule()
                ValueLine("Colour", chosenColour.label(asHome), "colour" in open, "rowColour", swatch = { RowColourDot(chosenColour, asHome) }) { toggle("colour") }
            }
            if (anyColour && "colour" in open) {
                ColourSwatches(
                    colourOptions, chosenColour, { it.fade(asHome) }, { it.label(asHome) },
                    { "rowColour-${it.id}" }, Modifier.padding(bottom = Space.Medium).testTag("rowColours"),
                ) {
                    colour = it.look; pictureColour = it.set
                    onCardLook(it.look); onPictureColours(it.set)
                }
            }

            if (onOpenSettings == null) {
                TextButton(
                    onClick = {
                        // As it came: the choices here first, so the sheet shows it at once.
                        look = defaultLook; layout = null; tiles = HomeLook.GRID_MOST; coverGridSize = app.siansa.data.CoverGridSize.DEFAULT
                        pictureStyle = app.siansa.data.PictureStyle.AUTO; heroCardStyle = app.siansa.data.PictureStyle.AUTO
                        pictureColour = app.siansa.data.PictureColours.COVERS; cardNames = app.siansa.data.CardNames.AUTO
                        size = app.siansa.data.CrateSize.BIG; colour = CardLook.AS_HOME; shown = true; lines = true; open = emptySet()
                        fill = app.siansa.data.ShortcutFill.RECENT
                        onReset()
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = Space.Page).testTag("rowReset"),
                ) { Text("Reset this row", color = MaterialTheme.colorScheme.error) }
            }
            Spacer(Modifier.height(Space.Section))
        }
    }
    if (sheet) {
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) { contents() }
    } else contents()
}

/** A row's look and pictures in a few words, under its name: "Hero and 3 cards · Stickers". */
internal fun rowSummary(look: HomeLook, style: app.siansa.data.LookVariant?, picture: app.siansa.data.PictureStyle): String {
    val shape = if (look == HomeLook.BANNER && style != null) style.label else look.label
    return if (picture == app.siansa.data.PictureStyle.AUTO) shape else "$shape · ${picture.label}"
}

/** What a look calls its own layouts. */
private fun variantTitle(look: HomeLook): String = when (look) {
    HomeLook.COVER_GRID -> "Layout"
    HomeLook.BANNER -> "Style"
    else -> "Tiles' shape"
}

/** A layout's name short enough for a bar of four: "Hero + 3". */
internal fun shortLabel(variant: app.siansa.data.LookVariant): String = when (variant) {
    app.siansa.data.LookVariant.HERO_THREE -> "Hero + 3"
    app.siansa.data.LookVariant.HERO_FOUR -> "Hero + 4"
    else -> variant.label
}

/** Every picture style as a chip, and what the chosen one does. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PictureChips(
    style: app.siansa.data.PictureStyle,
    tag: String,
    // The styles that change this row ([rowOptions]); every one for a hero's small cards.
    styles: List<app.siansa.data.PictureStyle> = app.siansa.data.PictureStyle.entries.filter { it.kept } - app.siansa.data.PictureStyle.BEATS,
    onPick: (app.siansa.data.PictureStyle) -> Unit,
) {
    Column(Modifier.padding(bottom = Space.Medium).testTag(tag), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
            for (option in styles) {
                SiansaChip(selected = style == option, onClick = { onPick(option) }, label = { Text(option.label) }, modifier = Modifier.testTag("$tag-${option.id}"))
            }
        }
        Text(style.blurb + ".", style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private val SHEET_SAMPLE = 44.dp

/**
 * A cover grid's columns and rows (#1263): each with − and +, columns 2 to 6, rows 1 to 6. Names show under the
 * pictures up to three columns.
 */
@Composable
internal fun CoverGridSteppers(size: app.siansa.data.CoverGridSize, modifier: Modifier = Modifier, onChange: (app.siansa.data.CoverGridSize) -> Unit) {
    Column(modifier.testTag("coverGridSize")) {
        GridStepper("Columns", size.columns, app.siansa.data.CoverGridSize.COLUMNS, "coverGridColumns") { onChange(size.copy(columns = it)) }
        GridStepper("Rows", size.rows, app.siansa.data.CoverGridSize.ROWS, "coverGridRows") { onChange(size.copy(rows = it)) }
        Text(
            if (size.named) "${size.count} covers, with their names." else "${size.count} covers; names show up to ${app.siansa.data.CoverGridSize.NAMED_COLUMNS} columns.",
            style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun GridStepper(label: String, value: Int, range: IntRange, tag: String, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, style = TextStyles.Body, modifier = Modifier.weight(1f))
        IconButton(onClick = { onChange(value - 1) }, enabled = value > range.first, modifier = Modifier.testTag("$tag-less")) {
            Icon(androidx.compose.material.icons.Icons.Rounded.Remove, contentDescription = "Fewer ${label.lowercase()}")
        }
        Text("$value", style = TextStyles.Heading, modifier = Modifier.testTag(tag))
        IconButton(onClick = { onChange(value + 1) }, enabled = value < range.last, modifier = Modifier.testTag("$tag-more")) {
            Icon(androidx.compose.material.icons.Icons.Rounded.Add, contentDescription = "More ${label.lowercase()}")
        }
    }
}

/**
 * The cards Arrange Home's Create a card makes; [id] is what the card editor starts from. A
 * Shortcuts card of your own (a second grid of pins) was one of them and is left out for the time being.
 */
enum class NewCard(val id: String, val label: String, val hint: String) {
    SONGS("new", "Songs or albums", "By rules like a genre, years or a record label, by a sound, or from a favourite radio"),
    BEATS("beats", "Siansa Beats mixes", "The mixes you pick, new as Siansa Beats makes them"),
}

/** Which card to create: each kind with a line on what it is. A new card shows on Home in Your cards. */
@Composable
internal fun CreateCardDialog(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create a card") },
        text = {
            Column(Modifier.testTag("createCardKinds")) {
                NewCard.entries.forEach { kind ->
                    Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Create a ${kind.label} card") { onPick(kind.id) }.padding(vertical = Space.Small).testTag("createCard-${kind.id}")) {
                        Text(kind.label, style = TextStyles.Body, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                        Text(kind.hint, style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text("It shows on Home in Your cards.", style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Space.Small))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** A small capital label over a part of the sheet ("CARDS"), with a quiet note after it when given. */
@Composable
internal fun SheetLabel(text: String, note: String? = null) {
    Row(Modifier.padding(start = Space.Page, end = Space.Page, top = Space.Page, bottom = Space.Small), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), style = TextStyles.Small.medium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = androidx.compose.ui.unit.TextUnit(0.08f, androidx.compose.ui.unit.TextUnitType.Em))
        if (note != null) Text(" · $note", style = TextStyles.Small.medium, color = MaterialTheme.colorScheme.outline)
    }
}

/** A hairline along the top of a row in a grouped list. */
@Composable
internal fun Modifier.hairlineAbove(): Modifier {
    val colour = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    return drawBehind { drawLine(colour, Offset.Zero, Offset(size.width, 0f), 1f) }  // spacing: exact (a hairline)
}

/**
 * One slider for the gaps between Home's sections (#554): five steps of the spacing scale, from tight to airy, so
 * every gap on Home grows or shrinks together.
 */
@Composable
internal fun SpacingRow(gap: Int, onChange: (Int) -> Unit) {
    // As wide as the longest step's name at the phone's font size, on one line (issue #694), so the slider keeps
    // its length as the name changes.
    val style = TextStyles.Detail
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val labelWidth = androidx.compose.runtime.remember(style, density) {
        with(density) { HOME_GAP_LABELS.maxOf { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width }.toDp() }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = Space.Page).testTag("homeSpacing"), verticalAlignment = Alignment.CenterVertically) {
        Text("Spacing", style = TextStyles.Body)
        Spacer(Modifier.width(Space.Page))
        Slider(
            value = gap.toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = 0f..AppSettings.HOME_GAP_MAX.toFloat(),
            steps = AppSettings.HOME_GAP_MAX - 1,
            colors = sliderColours(),
            modifier = Modifier.weight(1f).testTag("homeSpacingSlider"),
        )
        Spacer(Modifier.width(Space.Page))
        Text(
            homeGapLabel(gap),
            style = style,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(labelWidth).testTag("homeSpacingLabel"),
        )
    }
}

/** A small round swatch of [colours]: a wheel of its colours. */
@Composable
private fun ColoursSwatch(colours: app.siansa.data.PictureColours) {
    val swatch = remember(colours) { swatchOf(colours) }
    Box(
        Modifier.size(SWATCH).clip(androidx.compose.foundation.shape.CircleShape)
            .background(if (swatch.size > 2) androidx.compose.ui.graphics.Brush.sweepGradient(swatch + swatch.first()) else androidx.compose.ui.graphics.Brush.linearGradient(swatch)),
    )
}

private val SWATCH = 18.dp

/**
 * A row's one Colour: a card colour ([look], with pictures from the covers), or a set of colours
 * ([set]: By mood, Siansa, Mono) each card takes its own from, card and picture, with no card colour of its own.
 */
internal data class RowColour(val look: CardLook, val set: app.siansa.data.PictureColours) {
    val id: String get() = if (set != app.siansa.data.PictureColours.COVERS) set.id else look.id

    fun label(asHome: CardLook): String = when {
        set != app.siansa.data.PictureColours.COVERS -> set.label
        // Shortcuts' tiles are plain as Home: there is no colour to name.
        look == CardLook.AS_HOME -> if (asHome == CardLook.AS_HOME) "As Home" else "As Home (${asHome.label})"
        else -> look.label
    }

    /** Its swatch: the colour's fade, or a set's first two colours. */
    fun fade(asHome: CardLook): Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color> =
        if (set == app.siansa.data.PictureColours.COVERS) cardSwatchFade(look, asHome)
        else swatchOf(set).let { it.first() to it.getOrElse(1) { _ -> it.first() } }

    companion object {
        /** The choices the glass look keeps (docs/glass/states.md): As Home, From its cover, then By mood. */
        val all: List<RowColour> = CardLook.entries.filter { it.kept }.map { RowColour(it, app.siansa.data.PictureColours.COVERS) } +
            app.siansa.data.PictureColours.entries.filter { it.kept && it != app.siansa.data.PictureColours.COVERS }.map { RowColour(CardLook.AS_HOME, it) }

        /** What a row has: its own card colour first (it wins over a set chosen before the two were one), else its set. */
        fun of(look: CardLook, set: app.siansa.data.PictureColours): RowColour =
            // A retired colour or set chosen before is read as the kept one it's drawn as, so the row says what it shows.
            if (look.now != CardLook.AS_HOME) RowColour(look.now, app.siansa.data.PictureColours.COVERS) else RowColour(CardLook.AS_HOME, set.now)
    }
}

/**
 * The colours a row's cog offers: all of them, the card colours and the sets, for a row whose cards show a colour
 * ([options]; null for Your cards' row, which has the card colours alone), As Home always, and the one [chosen] so
 * it can be seen and changed.
 */
internal fun rowColours(options: RowOptions?, chosen: RowColour): List<RowColour> = RowColour.all.filter { c ->
    val set = c.set != app.siansa.data.PictureColours.COVERS
    when {
        c == chosen || (!set && c.look == CardLook.AS_HOME) -> true
        options == null -> !set
        // One list whatever the card type: every card that shows a colour takes every one of them ([cardPaint], [CardPicture]).
        else -> options.colour
    }
}

/** The small dot on a row's Colour line. */
@Composable
private fun RowColourDot(c: RowColour, asHome: CardLook) {
    if (c.set != app.siansa.data.PictureColours.COVERS) return ColoursSwatch(c.set)
    val (top, foot) = c.fade(asHome)
    Box(Modifier.size(SWATCH).clip(CircleShape).background(Brush.verticalGradient(listOf(top, foot))))
}

/** How many tiles a shortcut grid has: 2, 4, 6 or 8, two to a row. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun GridSizeChips(size: Int, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(modifier.testTag("gridSize"), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Space.Small)) {
        HomeLook.GRID_SIZES.forEach { n ->
            androidx.compose.material3.FilterChip(
                selected = size == n,
                onClick = { onPick(n) },
                label = { Text("$n tiles") },
                modifier = Modifier.testTag("gridSize-$n"),
            )
        }
    }
}
