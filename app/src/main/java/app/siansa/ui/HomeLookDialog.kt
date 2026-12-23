package app.siansa.ui

import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.siansa.data.cardNames
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.Arrangement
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
    // Its look's own layout: wide shortcuts, a featured grid, a hero on its own.
    variant: app.siansa.data.LookVariant? = null,
    onVariant: (app.siansa.data.LookVariant) -> Unit = {},
    // How its cards' pictures show.
    picture: app.siansa.data.PictureStyle = app.siansa.data.PictureStyle.AUTO,
    onPicture: (app.siansa.data.PictureStyle) -> Unit = {},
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
    // Its cards' colour: its own, or null, which is Home's ([homeColour]).
    rowColour: app.siansa.data.PictureColours? = null,
    homeColour: app.siansa.data.PictureColours = app.siansa.data.PictureColours.COVERS,
    onRowColour: (app.siansa.data.PictureColours?) -> Unit = {},
    // Whether there's a service that knows songs' moods.
    moodKnown: Boolean = true,
    // Your cards: each card's look is its own, chosen in Settings; this opens it (null: the row's looks are listed).
    onOpenSettings: (() -> Unit)? = null,
    // As a carousel, each name and its details on the cover or under the row.
    // Where its cards show their names: the same choice for every look with pictures.
    names: app.siansa.data.CardNames = app.siansa.data.CardNames.AUTO,
    onNames: (app.siansa.data.CardNames) -> Unit = {},
    // As tiles, big or small.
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
    looks: List<HomeLook> = HomeLook.OFFERED,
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
    var cardNames by remember(stateKey) { mutableStateOf(names) }
    var size by remember(stateKey) { mutableStateOf(crateSize) }
    var colour by remember(stateKey) { mutableStateOf(rowColour) }
    var from by remember(stateKey) { mutableStateOf(artistsFrom ?: app.siansa.mix.ArtistsFrom.BOTH) }
    // One sheet in three parts (from the mockup): switches for what shows, then the look, then the
    // cards. Each choice is one line with what's chosen on it; a tap opens its options under it. Only what the chosen
    // look has is listed.
    var open by remember(stateKey) { mutableStateOf(opened) }
    fun toggle(part: String) { open = if (part in open) open - part else open + part }
    val variants = app.siansa.data.LookVariant.of(look)
    val style = app.siansa.data.LookVariant.shown(look, layout)
    // Only the choices that do something for this row as it's set. Your cards' row has its own few.
    val options = rowOptions(section, look, style, pictureStyle, beats, kind, cardNames)
    // As the row shows it: Siansa Beats' covers on a row of its mixes left as it came.
    val pictureShown = pictureStyle.shown(beats)
    val ownCards = onOpenSettings != null
    val contents: @Composable () -> Unit = {
        Column(Modifier.padding(horizontal = Space.Section).verticalScroll(rememberScrollState()).testTag("homeLookDialog")) {
            // What it is: a card in its colour, its name, and its look and pictures in a few words.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Medium), modifier = Modifier.padding(bottom = Space.Small)) {
                RowColourSample(colour ?: homeColour, Modifier.size(SHEET_SAMPLE))
                Column(Modifier.weight(1f)) {
                    Text(label, style = TextStyles.Title, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (onOpenSettings == null) {
                        Text(rowSummary(look, pictureShown), style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                if ("look" in open) LookCards(look, Modifier.padding(bottom = Space.Medium), looks) {
                    look = it
                    // A carousel has one size, so its tiles start big again after it.
                    if (it == HomeLook.CAROUSEL) size = app.siansa.data.CrateSize.BIG
                    onPick(it)
                }
                if (variants.size > 1 && style != null) {
                    SheetRule()
                    ValueLine("Layout", style.label, "style" in open, "rowStyle") { toggle("style") }
                    if ("style" in open) SegmentBar(variants, style, { it.label }, { "lookVariant-${it.id}" }, Modifier.padding(bottom = Space.Medium)) { layout = it; onVariant(it) }
                }
                // How many rows of shortcuts, for Shortcuts as its grid; any other row as Shortcuts has Tiles, below.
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
                // A row as one wide card is one card.
                if (look == HomeLook.GRID && shortcutRows == null && style != app.siansa.data.LookVariant.WIDE) {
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
                if (look == HomeLook.TILES) {
                    SheetRule()
                    ValueLine("Size", size.label, "size" in open, "rowSize") { toggle("size") }
                    if ("size" in open) {
                        SegmentBar(app.siansa.data.CrateSize.OFFERED, size, { it.label }, { "crateSize-" + it.name.lowercase() }, Modifier.padding(bottom = Space.Medium)) { size = it; onCrateSize(it) }
                    }
                }
            }

            val anyColour = !ownCards && options.colour
            if (options.pictures.isNotEmpty() || options.names || anyColour) SheetPart("Cards")
            // A rule between the lines that are there.
            var lined = false
            if (!ownCards) {
                if (options.pictures.isNotEmpty()) {
                    lined = true
                    ValueLine("Pictures", pictureShown.label, "picture" in open, "rowPicture") { toggle("picture") }
                    if ("picture" in open) PictureChips(pictureShown, "pictureStyle", options.pictures) { pictureStyle = it; onPicture(it) }
                }
                if (options.names) {
                    if (lined) SheetRule()
                    lined = true
                    // On a cover Siansa Beats drew: on it or under it ([CardNames.forPicture]).
                    val places = app.siansa.data.CardNames.forPicture(pictureShown)
                    val place = cardNames.shown(pictureShown)
                    ValueLine("Names", place.label, "names" in open, "rowNames") { toggle("names") }
                    if ("names" in open) {
                        SegmentBar(places, place, { it.label }, { "cardNames-${it.id}" }, Modifier.padding(bottom = Space.Medium)) { cardNames = it; onNames(it) }
                    }
                }
            }
            // One Colour for the row, its cards' and their pictures': as Home, or one of its own.
            if (anyColour) {
                if (lined) SheetRule()
                ValueLine("Colour", RowColour.of(colour).label, "colour" in open, "rowColour", swatch = { ColourDot(colour ?: homeColour) }) { toggle("colour") }
                if ("colour" in open) RowColourPicker(colour, homeColour, Modifier.padding(bottom = Space.Medium), moodKnown) { colour = it; onRowColour(it) }
            }

            if (onOpenSettings == null) {
                TextButton(
                    onClick = {
                        // As it came: the choices here first, so the sheet shows it at once.
                        look = defaultLook; layout = null; tiles = HomeLook.GRID_MOST; coverGridSize = app.siansa.data.CoverGridSize.DEFAULT
                        pictureStyle = app.siansa.data.PictureStyle.AUTO
                        cardNames = app.siansa.data.CardNames.AUTO
                        size = app.siansa.data.CrateSize.BIG; colour = null; shown = true; lines = true; open = emptySet()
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

/** A row's card type and pictures in a few words, under its name: "Hero · Siansa Beats". */
internal fun rowSummary(look: HomeLook, picture: app.siansa.data.PictureStyle): String =
    if (picture == app.siansa.data.PictureStyle.AUTO) look.label else "${look.label} · ${picture.label}"

/** Every picture style as a chip, and what the chosen one does. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PictureChips(
    style: app.siansa.data.PictureStyle,
    tag: String,
    // The styles that change this row ([rowOptions]).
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

/** A grid's columns and rows (#1263), each with − and +: two or three columns, which leave room for the names, and one to six rows. */
@Composable
internal fun CoverGridSteppers(size: app.siansa.data.CoverGridSize, modifier: Modifier = Modifier, onChange: (app.siansa.data.CoverGridSize) -> Unit) {
    Column(modifier.testTag("coverGridSize")) {
        GridStepper("Columns", size.columns, app.siansa.data.CoverGridSize.PHONE_COLUMNS, "coverGridColumns") { onChange(size.copy(columns = it)) }
        GridStepper("Rows", size.rows, app.siansa.data.CoverGridSize.ROWS, "coverGridRows") { onChange(size.copy(rows = it)) }
        Text(
"${size.count} covers.",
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
internal fun SpacingRow(gap: Int, onChange: (Int) -> Unit) =
    SheetSlider("Spacing", gap, 0..AppSettings.HOME_GAP_MAX, "homeSpacing", HOME_GAP_LABELS, ::homeGapLabel, Modifier.padding(horizontal = Space.Page), onChange = onChange)

/**
 * A slider on one line of a sheet: its [name], the slider in steps of [step], and where it's at in words ([label]). The
 * words have the room of the longest of [longest] at the phone's font size, on one line (issue #694), so the slider
 * keeps its length as they change. Tagged [tag], with "[tag]Slider" and "[tag]Label" inside. [onChange] as it moves,
 * [onDone] when the finger lets go.
 */
@Composable
internal fun SheetSlider(
    name: String, value: Int, range: IntRange, tag: String, longest: List<String>, label: (Int) -> String, modifier: Modifier = Modifier,
    step: Int = 1, onDone: () -> Unit = {}, onChange: (Int) -> Unit,
) {
    val style = TextStyles.Detail
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val labelWidth = androidx.compose.runtime.remember(style, density, longest) {
        with(density) { longest.maxOf { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width }.toDp() }
    }
    val places = (range.last - range.first) / step
    Row(modifier.fillMaxWidth().testTag(tag), verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = TextStyles.Body)
        Spacer(Modifier.width(Space.Page))
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(range.first + ((it - range.first) / step).roundToInt() * step) },
            onValueChangeFinished = onDone,
            valueRange = range.first.toFloat()..range.last.toFloat(),
            // A dot for each place only while they're few.
            steps = if (places <= SLIDER_MOST_TICKS) places - 1 else 0,
            colors = sliderColours(),
            modifier = Modifier.weight(1f).testTag("${tag}Slider").semantics { contentDescription = name; stateDescription = label(value) },
        )
        Spacer(Modifier.width(Space.Page))
        Text(
            label(value),
            style = style,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(labelWidth).testTag("${tag}Label"),
        )
    }
}

/** How many small tiles a row as Shortcuts has: 2, 4, 6 or 8, two to a row. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun GridSizeChips(size: Int, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(modifier.testTag("gridSize"), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Space.Small)) {
        HomeLook.GRID_SIZES.forEach { n ->
            SiansaChip(
                selected = size == n,
                onClick = { onPick(n) },
                label = { Text("$n tiles") },
                modifier = Modifier.testTag("gridSize-$n"),
            )
        }
    }
}
