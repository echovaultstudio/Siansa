package app.siansa.tvapp

import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import app.siansa.ui.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Switch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.siansa.data.PictureStyle
import app.siansa.net.BeatsCovers
import app.siansa.ui.CardPicture
import app.siansa.ui.Corner
import app.siansa.ui.LocalCardStrength
import app.siansa.ui.LocalCoverDraw
import app.siansa.ui.LocalPictureColours
import app.siansa.ui.SMALL_COVER
import app.siansa.ui.Space
import app.siansa.ui.TextStyles
import app.siansa.ui.cardFill
import app.siansa.ui.cardPaint
import app.siansa.ui.tileColors

/**
 * Focus on a TV (issue #860): what the remote is on grows a little and gets the accent's ring, so it can be seen from
 * the sofa. Everything the remote can reach is one of these, and OK (the centre button) presses it.
 */
@Composable
fun Modifier.tvFocus(shape: Shape, onClick: () -> Unit, grow: Float = FOCUS_GROW): Modifier {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) grow else 1f, app.siansa.ui.Motion.snappy(), label = "tvFocus")
    val ring = if (focused) MaterialTheme.colorScheme.primary else Color.Transparent
    // Drawn over its neighbours while it's grown, so it never looks merged into the button beside it.
    return this
        .zIndex(if (focused) 1f else 0f)
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .onFocusChanged { focused = it.isFocused }
        .border(FOCUS_RING, ring, shape)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
}

/**
 * A cover with a title and a line under it, for Home's rows and the Library's grids. [width] unspecified: as wide as
 * [modifier] makes it (a share of a row that fills the screen). [wide]: a card instead, the cover at its left and the
 * words beside it, for a row of only a few (issue #996), so they fill the screen instead of leaving it half empty.
 *
 * What it's painted in is the phone's ([cardPaint]): a card is in the colour of its cover, or the way Home's Colour says
 * ([LocalPictureColours], how strong: [LocalCardStrength]), [songIds]' moods with Mood. A cover Siansa Beats drew has its
 * name on it in large letters, as on the phone.
 */
@Composable
fun TvTile(
    title: String,
    subtitle: String?,
    coverId: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = LocalCoverSize.current.tileWidth,
    round: Boolean = false,
    /** A radio or genre has no cover: its two colours instead, with its name on them. */
    colors: Pair<Color, Color>? = null,
    wide: Boolean = false,
    songIds: List<String> = emptyList(),
) {
    val shape: Shape = if (round) CircleShape else RoundedCornerShape(TILE_CORNER)
    if (wide) {
        WideTile(title, subtitle, coverId, onClick, modifier, round, colors, songIds)
        return
    }
    val names = LocalTileNames.current
    // Its name is on it: a radio or genre in its colours, or a cover Siansa Beats drew.
    val named = colors != null || names && BeatsCovers.canName(coverId)
    Column(if (width != Dp.Unspecified) modifier.width(width) else modifier, verticalArrangement = Arrangement.spacedBy(Space.Small)) {
        val art = Modifier.fillMaxWidth().aspectRatio(1f).tvFocus(shape, onClick)
        if (colors != null) {
            val paint = cardPaint(colors, songIds = songIds)
            Box(art.cardFill(paint, shape).padding(Space.Medium), contentAlignment = Alignment.BottomStart) {
                Text(title, style = TextStyles.Heading, fontWeight = FontWeight.Bold, color = paint.text, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        } else {
            TvCover(coverId, SMALL_COVER, art, shape, songIds, name = title.takeIf { named })
        }
        // Names and lines as the row's Arrange Home settings say (issue #895), each on its own: a cover grid of many
        // columns has no names, and its lines still show when they're on (Gitar's review of #1651).
        val lines = LocalTileLines.current && !subtitle.isNullOrBlank()
        if (names || lines) Column(verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            // A tile with its name on it has only its line under it, not the name again (issue #895).
            if (names && !named) Text(title, style = TextStyles.Heading, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (lines && subtitle != null) {
                Text(
                    subtitle,
                    style = TextStyles.Detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Whether [TvTile]s show their names under the cover, and their lines (an album's artist, a playlist's songs). */
val LocalTileNames = androidx.compose.runtime.staticCompositionLocalOf { true }
val LocalTileLines = androidx.compose.runtime.staticCompositionLocalOf { true }

/** [TvTile] as a card in its colour: the cover at the left, the title and its line beside it; with [colors], those words alone. */
@Composable
private fun WideTile(
    title: String, subtitle: String?, coverId: String?, onClick: () -> Unit, modifier: Modifier, round: Boolean, colors: Pair<Color, Color>?, songIds: List<String>,
) {
    val shape = RoundedCornerShape(TILE_CORNER)
    val paint = cardPaint(colors ?: tileColors(title), coverId.takeIf { colors == null }, songIds)
    val card = modifier.height(LocalCoverSize.current.cardHeight).tvFocus(shape, onClick, grow = BUTTON_GROW).cardFill(paint, shape)
    val line = subtitle?.takeIf { LocalTileLines.current && it.isNotBlank() }
    if (colors != null) {
        Box(card.padding(Space.Page), contentAlignment = Alignment.BottomStart) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                Text(title, style = TextStyles.Title, fontWeight = FontWeight.Bold, color = paint.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (line != null) Text(line, style = TextStyles.Detail, color = paint.faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        return
    }
    Row(card, verticalAlignment = Alignment.CenterVertically) {
        TvCover(coverId, SMALL_COVER, Modifier.fillMaxHeight().aspectRatio(1f), if (round) CircleShape else shape, songIds, onCard = true)
        Column(Modifier.weight(1f).padding(horizontal = Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            Text(title, style = TextStyles.Heading, fontWeight = FontWeight.SemiBold, color = paint.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (line != null) Text(line, style = TextStyles.Detail, color = paint.faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * A cover on the TV. One Siansa Beats drew comes as its pictures alone, so it's drawn as the phone draws it
 * ([CardPicture]): with [name] on it in large letters on the card's own colour, and a group of artists standing on that
 * colour, or straight on the card it's [onCard].
 */
@Composable
internal fun TvCover(coverId: String?, px: Int, modifier: Modifier, shape: Shape, songIds: List<String> = emptyList(), name: String? = null, onCard: Boolean = false) {
    if (!BeatsCovers.handles(coverId)) LocalCoverDraw.current(coverId, px, modifier, shape, null)
    else CardPicture(listOf(coverId), coverId, tileColors(name ?: coverId.orEmpty()), name.orEmpty(), modifier, shape, px, names = name != null,
        style = PictureStyle.BEATS, songIds = songIds, own = coverId, onCard = onCard)
}

/**
 * A pill-shaped button: an icon and a word. [quiet]: no background of its own, for a pill inside a bar of pills (Home's
 * notices, issue #996); the bar is the background, and the remote's ring shows which one it's on.
 */
@Composable
fun TvButton(
    text: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    strong: Boolean = false,
    quiet: Boolean = false,
    // The icon in a colour of its own (red for something that failed) and turned by this many degrees (Home's Sync).
    iconTint: Color? = null,
    iconTurn: Float = 0f,
) {
    val shape = Corner.Round
    val back = when {
        strong -> MaterialTheme.colorScheme.primary
        quiet -> Color.Transparent
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fore = if (strong) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Row(
        // Closer in a bar of pills, so the Library's seven shelves fit across the TV (issue #895).
        modifier.tvFocus(shape, onClick, grow = BUTTON_GROW).background(back, shape)
            .padding(horizontal = if (LocalInPillBar.current) Space.Page else Space.Section, vertical = Space.Medium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.Small),
    ) {
        if (icon != null) Icon(icon, null, tint = iconTint ?: fore, modifier = Modifier.graphicsLayer { rotationZ = iconTurn })
        Text(text, color = fore, style = TextStyles.Heading)
    }
}

/** A row of a list of settings: what it is, a line on what it does or is set to, and what OK does. */
@Composable
fun TvSettingRow(title: String, detail: String?, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, trailing: (@Composable () -> Unit)? = null) {
    val shape = RoundedCornerShape(Corner.Card)
    Row(
        modifier.fillMaxWidth().tvFocus(shape, onClick, grow = ROW_GROW).background(MaterialTheme.colorScheme.surfaceVariant, shape)
            .padding(horizontal = Space.Section, vertical = Space.Page),
        horizontalArrangement = Arrangement.spacedBy(Space.Page),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            Text(title, style = TextStyles.Heading, color = MaterialTheme.colorScheme.onSurface)
            if (!detail.isNullOrBlank()) Text(detail, style = TextStyles.Detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing?.invoke()
    }
}

/** A setting that's on or off: OK switches it. */
@Composable
fun TvSwitchRow(title: String, detail: String?, on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    TvSettingRow(title, detail, onClick = { onChange(!on) }, modifier = modifier, trailing = {
        Switch(checked = on, onCheckedChange = null)
    })
}

/**
 * A short list of choices over the page (a song's actions, the sources to show): OK picks one, Back closes it. The first
 * choice has the focus when it opens.
 */
@Composable
fun TvChoices(
    title: String,
    choices: List<Pair<String, () -> Unit>>,
    onDismiss: () -> Unit,
    /** Choices that open something of their own (a playlist picker) instead of closing the list. */
    keepOpen: Set<String> = emptySet(),
) {
    val first = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            // Scrolls when the choices are more than a TV's height holds (a row's in Arrange Home: issue #895).
            Modifier.widthIn(max = CHOICES_WIDTH).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(Corner.Card))
                .verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(Space.Section),
            verticalArrangement = Arrangement.spacedBy(Space.Small),
        ) {
            Text(title, style = TextStyles.Title, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = Space.Small))
            choices.forEachIndexed { i, (label, action) ->
                // Pills, as every button on the TV, one under the other.
                TvChoicePill(label, onClick = { if (label !in keepOpen) onDismiss(); action() }, modifier = if (i == 0) Modifier.focusRequester(first) else Modifier)
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
}

/** One choice of [TvChoices]: a pill as wide as the list, its words at the start. */
@Composable
private fun TvChoicePill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = Corner.Round
    Text(
        text,
        style = TextStyles.Heading,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.fillMaxWidth().tvFocus(shape, onClick, grow = BUTTON_GROW).background(MaterialTheme.colorScheme.surfaceVariant, shape)
            .padding(horizontal = Space.Section, vertical = Space.Medium).testTag("tvChoice"),
    )
}

/**
 * A row the remote moves along (going right along Today's mixes, the focus jumped to the top of
 * Home). Left and right stay in the row: the remote looks for the next one among the row's own first, and a row that
 * scrolls brings in the next card that isn't on screen yet, where before the nearest thing to the right anywhere on
 * the page was taken (a pill in the bar at the top). At the row's ends, left and right do nothing; up and down leave it.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun Modifier.tvRow(): Modifier = this
    .focusProperties {
        exit = { direction ->
            if (direction == FocusDirection.Left || direction == FocusDirection.Right) FocusRequester.Cancel else FocusRequester.Default
        }
    }
    .focusGroup()

/**
 * Where the remote starts on a page: the main button (Play on an album, the first row of a list). Without it nothing has
 * the focus when a page opens, and the first press only finds a place to start.
 */
@Composable
fun Modifier.initialFocus(): Modifier {
    val requester = remember { FocusRequester() }
    val page = LocalStartFocus.current
    LaunchedEffect(Unit) {
        // Once for each time the page is opened (going right along Today's mixes, Home jumped to
        // its top). The button this is on sits in a list that scrolls: when it scrolled out of sight and came back,
        // even by the few pixels a focused card moves the page, it took the focus again, from wherever the remote was.
        if (page != null && page.given) return@LaunchedEffect
        page?.given = true
        runCatching { requester.requestFocus() }
    }
    return focusRequester(requester)
}

/** Whether a page has put the remote where it starts yet: once for each time the page is opened ([TvPage]). */
class StartFocus { var given = false }

val LocalStartFocus = androidx.compose.runtime.staticCompositionLocalOf<StartFocus?> { null }

/** One of the TV's pages: where the remote starts on it is set once, when it opens, not again as it scrolls. */
@Composable
fun TvPage(content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(
        LocalStartFocus provides remember { StartFocus() },
        // The page's lists keep still while the remote moves along a row (issue #1716). Rows of covers set their own (WholeTiles).
        androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides SteadyPivot,
        content = content,
    )
}

/**
 * How a TV page's list follows the remote: as the TV's own lists do (the focused part brought about [PIVOT] of the way
 * down), but never for a nudge of a few pixels. A focused cover grows a little ([FOCUS_GROW]), and the list measured it
 * grown: going along a row, each cover taking the focus grew while the last one shrank, and the page moved up and down
 * by that much each time. A move smaller than [NUDGE] of the focused part's size is a cover growing, not the remote
 * going somewhere, so the page keeps still.
 */
private object SteadyPivot : androidx.compose.foundation.gestures.BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        steadyPivotScroll(offset, size, containerSize)
}

/**
 * How far to scroll a list so the part at [offset] ([size] long, in a list [containerSize] long) sits about [PIVOT] of
 * the way along (as Compose's own TV lists), unless that's only a nudge ([NUDGE] of [size] or less) and the part is in
 * sight: then not at all.
 */
internal fun steadyPivotScroll(offset: Float, size: Float, containerSize: Float): Float {
    if (containerSize <= 0f) return 0f
    val pivot = PIVOT * containerSize
    // A part that fits but wouldn't end before the list does is brought to end with it instead.
    val target = if (size <= containerSize && containerSize - pivot < size) containerSize - size else pivot
    val distance = offset - target
    // A part hanging past either end of the list is always brought in, however small the move (Gitar's review of
    // #1718): its ring and its edge mustn't stay cut off. A cover that grew past the edge moves the page once, and the
    // next one, at its own size, is in sight: no going back and forth.
    val hangsOver = size <= containerSize && (offset < 0f || offset + size > containerSize)
    return if (!hangsOver && kotlin.math.abs(distance) <= size * NUDGE) 0f else distance
}

/** A move this small, as a share of the focused part's size, is a cover growing: more than [FOCUS_GROW] makes it move. */
internal const val NUDGE = 0.08f

/**
 * A value as plain words that opens something (issue #996): an artist's name, a genre, a label, on an album's page.
 * The remote's ring goes round it; [strong] for the main one (the artist), the rest a little quieter, both easy to read.
 */
@Composable
fun TvTextLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, strong: Boolean = false) {
    Text(
        text,
        style = TextStyles.Heading,
        fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Normal,
        color = if (strong) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = LINK_QUIET_ALPHA),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.tvFocus(RoundedCornerShape(Corner.Piece), onClick, grow = BUTTON_GROW).padding(horizontal = Space.Tight),
    )
}

/**
 * Pills side by side in one track, like a selector (issue #996): Home's Today's mix, Shuffle, Liked songs and notices, and
 * the Library's shelves. The pills inside are [TvButton]s with `quiet = true`, the chosen or main one `strong`.
 * [edge]: the room at its sides, none for a bar inside a form.
 */
@Composable
fun TvPillBar(modifier: Modifier = Modifier, edge: Dp = TV_EDGE, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(LocalInPillBar provides true) {
        androidx.compose.foundation.lazy.LazyRow(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(Space.Tight),
            horizontalArrangement = Arrangement.spacedBy(Space.Tight),
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier.padding(horizontal = edge).background(MaterialTheme.colorScheme.surfaceVariant, Corner.Round).tvRow(),
            content = content,
        )
    }
}

/** Whether a [TvButton] is in a [TvPillBar]: its pills sit closer. */
private val LocalInPillBar = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * A row of covers moved by the remote keeps whole covers in sight (issue #895): the focused cover is brought to about a
 * third of the way across, as the TV's own rows do, but onto the row's grid, so the first cover on screen starts at the
 * page's edge ([edge], the row's start padding) instead of being cut in half. All a row's covers are one width, [gap]
 * apart.
 */
@Composable
fun WholeTiles(gap: Dp, edge: Dp = TV_EDGE, content: @Composable () -> Unit) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val gapPx = with(density) { gap.toPx() }
    val edgePx = with(density) { edge.toPx() }
    val spec = remember(gapPx, edgePx) {
        object : androidx.compose.foundation.gestures.BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
                wholeTileScroll(offset, size, containerSize, gapPx, edgePx)
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides spec, content = content)
}

/**
 * How far to scroll a row so the cover at [offset] ([size] wide, in a row [containerSize] wide, both from the row's
 * visible start) lands on the row's grid (covers [gap] apart from [edge]) about [PIVOT] of the way across. On the grid
 * whatever was scrolled before: after the row's end stopped a scroll short, the next press lines it up again.
 */
internal fun wholeTileScroll(offset: Float, size: Float, containerSize: Float, gap: Float, edge: Float): Float {
    val step = size + gap
    if (step <= 0f || containerSize <= 0f) return 0f
    // The slot on the grid nearest the pivot, then one nearer the start while the cover would end past the row.
    var slot = kotlin.math.round((PIVOT * containerSize - edge) / step).coerceAtLeast(0f)
    while (slot > 0f && edge + slot * step + size > containerSize) slot -= 1f
    return offset - (edge + slot * step)
}

/** Where along a row the focused cover is brought (the TV's own rows use about a third). */
internal const val PIVOT = 0.3f

/** A thin line between groups of pills in a [TvPillBar]. */
@Composable
fun TvPillDivider() {
    Box(Modifier.padding(horizontal = Space.Small).size(width = PILL_DIVIDER_WIDTH, height = PILL_DIVIDER_HEIGHT).background(MaterialTheme.colorScheme.outline))
}

/** The room at a TV page's left and right edges: TVs may cut off the edge of the picture (overscan). */
val TV_EDGE = Space.Large

private const val FOCUS_GROW = 1.06f
private const val ROW_GROW = 1.02f
private val CHOICES_WIDTH = 520.dp
/** Buttons sit close together: they grow less than covers, so a grown one stays clear of the next. */
private const val BUTTON_GROW = 1.04f
private val FOCUS_RING = 3.dp
/** The Library's covers across at the Medium [CoverSize]; [LocalCoverSize] has the size picked. */
const val GRID_COLUMNS = 6
private val TILE_CORNER: androidx.compose.ui.unit.Dp @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable get() = Corner.Piece
/** Genres and labels on an album's page: quieter than the artist, still well above what accessibility asks. */
private const val LINK_QUIET_ALPHA = 0.82f
private val PILL_DIVIDER_WIDTH = 1.dp
private val PILL_DIVIDER_HEIGHT = 24.dp
