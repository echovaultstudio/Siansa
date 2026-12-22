package app.siansa.ui

import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import app.siansa.data.cover
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** A square cover with a title and subtitle under it, as in a streaming app's shelves. */
@Composable
fun AlbumTile(
    name: String,
    subtitle: String,
    coverArt: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    round: Boolean = false,
    // Held: an artist's radio opens the artist.
    onLongClick: (() -> Unit)? = null,
) {
    @Suppress("NAME_SHADOWING")
    val subtitle = if (LocalCardLines.current) subtitle else ""
    // An artist's name and line sit centred under its round photo, whole on two lines; an album's stay at the left, one line each.
    val align = if (round) androidx.compose.ui.text.style.TextAlign.Center else null
    val lines = if (round) 2 else 1
    val tap = if (onLongClick == null) Modifier.clickable(onClick = onClick)
        else Modifier.holdClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "Open the artist")
    // The name sits a step under the cover, and the subtitle straight under the name, as one block (issue #338):
    // an even gap between all three left the artist floating away from the album name.
    Column(modifier.then(tap).padding(LocalTileInset.current), horizontalAlignment = if (round) Alignment.CenterHorizontally else Alignment.Start) {
        // Through LocalCoverDraw (the app's covers, a sample in the screenshot test).
        LocalCoverDraw.current(
            coverArt,
            300,
            Modifier.fillMaxWidth().aspectRatio(1f).testTag("albumTileCover"),
            if (round) androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(Corner.Piece),
            null,
        )
        Spacer(Modifier.height(Space.Small))
        // As tall as the row's tallest words: a long name swiped in doesn't push the page down.
        Column(Modifier.fillMaxWidth().heightIn(min = LocalTileWordsMin.current).testTag("albumTileWords")) {
            Text(name, style = albumTileWords(round).name, maxLines = lines,
                overflow = TextOverflow.Ellipsis, textAlign = align, modifier = Modifier.fillMaxWidth().testTag("albumTileName"))
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    style = albumTileWords(round).line,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = lines,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = align,
                    modifier = Modifier.fillMaxWidth().testTag("albumTileLine"),
                )
            }
        }
    }
}

/** How an [AlbumTile] sets its name and line: two lines each under a round photo, one each under a cover. */
@Composable
fun albumTileWords(round: Boolean): TileWordsLook = TileWordsLook(
    TextStyles.Detail.copy(fontWeight = if (round) FontWeight.SemiBold else FontWeight.Medium), if (round) 2 else 1,
    TextStyles.Small, if (round) 2 else 1,
)

/** Two colours picked from a name, so generated tiles keep the same look every day. */
fun tileColors(seed: String): Pair<Color, Color> {
    val palette = listOf(
        0xFF2E8B9A to 0xFF143A52, 0xFFE8572A to 0xFF7A1530, 0xFF4B5FD6 to 0xFF1C1F55,
        0xFFF2B33D to 0xFFD9542B, 0xFFD6338A to 0xFF4A1470, 0xFF5D6B8A to 0xFF1E2433,
        0xFF3A9A5B to 0xFF0F3B2A, 0xFF8E44AD to 0xFF2C0F3D, 0xFFC2416B to 0xFF4D0F2A,
        0xFF00897B to 0xFF0B2E3A,
    )
    // The remainder first, then its size: abs(Int.MIN_VALUE) is still negative, and a name can hash to it.
    val (a, b) = palette[abs(seed.hashCode() % palette.size)]
    return Color(a) to Color(b)
}

/**
 * A generated tile in the style of "Made for you" and radio tiles: a colour gradient with a bold
 * title, an optional cover peeking in the corner, and a label underneath.
 */
@Composable
fun GradientTile(
    title: String,
    colors: Pair<Color, Color>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    caption: String? = null,
    coverArt: String? = null,
    size: Dp = 160.dp,
    busy: Boolean = false,
    // Its songs, for a row coloured by Mood; none for a radio or a genre.
    songIds: List<String> = emptyList(),
) {
    @Suppress("NAME_SHADOWING")
    val caption = caption.takeIf { LocalCardLines.current }
    // In the look chosen for Home's cards: its own colours, softened, plain, or its cover's.
    val paint = cardPaint(colors, coverArt, "tile-$title", songIds = songIds)
    Column(modifier.width(size).clickable(onClick = onClick)) {
        Box(
            Modifier
                .size(size)
                .testTag("gradientTileArt")
                .clip(glassPieceShape)
                .cardFill(paint, glassPieceShape),
        ) {
            if (coverArt != null) {
                Cover(
                    coverArt,
                    300,
                    Modifier.size(size * 0.45f).align(Alignment.BottomEnd).padding(Space.Small),
                    RoundedCornerShape(Corner.Piece),
                )
            }
            // Whole words only (issue #697): "Melancholy" shrinks a little rather than breaking.
            WholeWordsText(
                title,
                style = TextStyles.Title.copy(fontWeight = FontWeight.ExtraBold),
                color = paint.text,
                maxLines = 3,
                modifier = Modifier.align(Alignment.TopStart).padding(Space.Medium).testTag("gradientTileTitle"),
            )
            if (busy) {
                CircularProgressIndicator(
                    Modifier.size(22.dp).align(Alignment.BottomStart).padding(2.dp),  // spacing: exact (the badge's inset)
                    color = paint.text,
                    strokeWidth = 2.dp,
                )
            }
        }
        // The same step under the tile whichever line comes first (issue #338: Made for you shows only the count).
        if (subtitle != null || caption != null) Spacer(Modifier.height(Space.Small))
        if (subtitle != null) {
            Text(subtitle, style = TextStyles.Detail, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (caption != null) {
            Text(
                caption,
                style = TextStyles.Small,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A quick access tile's height and corners: Home's menu takes them too, so it lies on the tiles. */
val QUICK_TILE_HEIGHT = 56.dp
val QUICK_TILE_CORNER = Corner.Piece

/** A compact "quick access" tile: small cover on the left, name on the right. */
@Composable
fun QuickTile(
    title: String,
    coverArt: String?,
    colors: Pair<Color, Color>?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    // The tile's height: [QUICK_TILE_SMALL] three a row, [QUICK_TILE_BIG] with [subtitle] under the name.
    tall: Dp = QUICK_TILE_HEIGHT,
    subtitle: String? = null,
    // A mix's songs and their covers, for its row's Colours (Mood) and Pictures.
    songIds: List<String> = emptyList(),
    covers: List<String?> = emptyList(),
    // The cover Siansa Beats drew for it, for its row's Pictures.
    own: String? = null,
) {
    // Plain, unless its row has a colour of its own (#1261), in the colours its row's Colours say.
    val chosen = shortcutColours(title, songIds)
    val paint = LocalShortcutLook.current?.let { look -> shortcutPaint(colors ?: tileColors(title), chosen, coverArt, title, look) }
    // With no cover, its square is in its row's colours too, the other way round so it stands off the tile.
    val square = chosen?.let { it.second to it.first } ?: colors
    val style = LocalPictureStyle.current
    val small = tall < QUICK_TILE_HEIGHT
    val big = tall > QUICK_TILE_HEIGHT
    Row(
        modifier
            .height(tall)
            .clip(RoundedCornerShape(QUICK_TILE_CORNER))
            .then(if (paint != null) Modifier.cardFill(paint, RoundedCornerShape(QUICK_TILE_CORNER)) else Modifier.glassPlain(RoundedCornerShape(QUICK_TILE_CORNER)))
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if ((coverArt != null || beatsDraws(own)) && style != app.siansa.data.PictureStyle.AUTO) {
            // Its picture in the row's Pictures (every setting for every card), without its name:
            // the tile says that beside it.
            CardPicture(covers, coverArt, colors ?: tileColors(title), title, Modifier.size(tall),
                RoundedCornerShape(topStart = QUICK_TILE_CORNER, bottomStart = QUICK_TILE_CORNER), if (big) 300 else TINY_PICTURE, names = false, style = style, songIds = songIds, own = own)
        } else if (coverArt != null) {
            Cover(coverArt, if (big) 300 else 150, Modifier.size(tall), RoundedCornerShape(topStart = QUICK_TILE_CORNER, bottomStart = QUICK_TILE_CORNER))
        } else {
            Box(
                Modifier.size(tall).background(
                    Brush.linearGradient(listOf(square?.first ?: Color.Gray, square?.second ?: Color.DarkGray))
                ),
                contentAlignment = Alignment.Center,
            ) {
                if (icon != null) Icon(icon, null, tint = if (chosen != null && wordsDarkOn(square!!)) Color(0xFF14181C) else Color.White, modifier = Modifier.size(if (small) IconSize.Normal else if (big) IconSize.Big else IconSize.Normal))
            }
        }
        Column(Modifier.padding(horizontal = if (small) Space.Small else Space.Medium), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            if (small || big) {
                // Every tile's name the same size: a word too long for a narrow tile is hyphenated
                // where it may be, and a name too long for two lines ends with "…".
                Text(
                    title,
                    style = (if (small) TextStyles.Small.medium else TextStyles.Detail.medium).copy(
                        fontWeight = if (big) FontWeight.Bold else FontWeight.SemiBold,
                        hyphens = androidx.compose.ui.text.style.Hyphens.Auto,
                        lineBreak = androidx.compose.ui.text.style.LineBreak.Paragraph,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = paint?.text ?: androidx.compose.ui.graphics.Color.Unspecified,
                )
            } else {
                Text(
                    title,
                    style = TextStyles.Detail,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = paint?.text ?: androidx.compose.ui.graphics.Color.Unspecified,
                )
            }
            if (big && !subtitle.isNullOrBlank()) {
                Text(subtitle, style = TextStyles.Small, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = paint?.faint ?: MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Shortcut tiles three a row: the space of four holds six. */
val QUICK_TILE_SMALL = 44.dp
/** Big shortcut tiles, two a row with what each is under its name. */
val QUICK_TILE_BIG = 76.dp

/**
 * A shortcut as a pill: a round picture (its cover, else its colours and icon) and its name, as
 * wide as the name; the pills flow on to as many lines as they need.
 */
@Composable
fun ShortcutChip(
    title: String, coverArt: String?, colors: Pair<Color, Color>?, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null,
    songIds: List<String> = emptyList(),
    // The cover Siansa Beats drew for it, for its row's Pictures.
    own: String? = null,
) {
    val chosen = shortcutColours(title, songIds)
    val paint = LocalShortcutLook.current?.let { look -> shortcutPaint(colors ?: tileColors(title), chosen, coverArt, title, look) }
    val square = chosen?.let { it.second to it.first } ?: colors
    val picture = beatsCover(own, songIds, tiny = true) ?: coverArt
    val shape = Corner.Round
    Row(
        modifier
            .height(QUICK_CHIP_HEIGHT)
            .clip(shape)
            .then(if (paint != null) Modifier.cardFill(paint, shape) else Modifier.glassPlain(shape))
            .clickable(onClick = onClick)
            .padding(start = Space.Tight, end = Space.Medium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.Small),
    ) {
        if (picture != null) {
            LocalCoverDraw.current(picture, 100, Modifier.size(QUICK_CHIP_PICTURE), androidx.compose.foundation.shape.CircleShape, null)
        } else {
            Box(
                Modifier.size(QUICK_CHIP_PICTURE).clip(androidx.compose.foundation.shape.CircleShape)
                    .background(Brush.linearGradient(listOf(square?.first ?: Color.Gray, square?.second ?: Color.DarkGray))),
                contentAlignment = Alignment.Center,
            ) {
                if (icon != null) Icon(icon, null, tint = if (chosen != null && wordsDarkOn(square!!)) Color(0xFF14181C) else Color.White, modifier = Modifier.size(IconSize.Small))
            }
        }
        Text(title, style = TextStyles.Detail, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = paint?.text ?: androidx.compose.ui.graphics.Color.Unspecified)
    }
}

/** A shortcut pill's height and its picture: a touch target, the picture inside it with room round it. */
val QUICK_CHIP_HEIGHT = 44.dp
val QUICK_CHIP_PICTURE = 32.dp

/**
 * A horizontal shelf of tiles under a section title. With [onOpenAll], a shelf with more than a handful of
 * items gets a tappable title that opens the full list (no arrow, issue #268).
 */
@Composable
fun <T> Shelf(
    title: String,
    items: List<T>,
    key: (T) -> Any,
    onOpenAll: (() -> Unit)? = null,
    content: @Composable (T) -> Unit,
) {
    if (items.isEmpty()) return
    Column {
        if (!LocalSectionTitleShown.current) {
            HiddenTitleGap()
        } else if (onOpenAll != null && homeRowOpensFullList(items.size)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = "Show all", onClick = onOpenAll)
                    .padding(start = Space.Page, end = Space.Page, top = LocalSectionGap.current, bottom = Space.Medium),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    style = TextStyles.Title,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                // No arrow beside the title (issue #268); tapping the title still opens the full list.
            }
        } else {
            SectionTitle(title)
        }
        // Every row the same (#560): tiles start at the page's edge, a medium gap apart, with nothing added around them.
        CompositionLocalProvider(LocalTileInset provides 0.dp) {
            LazyRow(contentPadding = PaddingValues(horizontal = Space.Page), horizontalArrangement = Arrangement.spacedBy(Space.Medium),
                modifier = Modifier.keepTallest(items.size, LocalCardLines.current).testTag("shelfRow")) {
                items(items, key = key) { content(it) }
            }
        }
    }
}
