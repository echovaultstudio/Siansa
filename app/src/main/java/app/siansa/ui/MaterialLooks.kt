package app.siansa.ui

import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.CarouselItemDrawInfo
import androidx.compose.material3.carousel.CarouselItemScope
import androidx.compose.material3.carousel.HorizontalCenteredHeroCarousel
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.HorizontalUncontainedCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.siansa.data.CardNames
import app.siansa.data.HomeLook
import app.siansa.data.PictureColours
import app.siansa.data.PictureStyle

/*
 * Five card types for any row of Home (issue #1953): Browse, Strip, Centre and Lead, Material 3's carousels, and Plain,
 * a card with its cover across the top. Each takes its row's Pictures, Names, Descriptions and Colour as Siansa's own types
 * do: a name is on its picture or under it, and the colour is the card's own (Plain), or the foot under a name on a
 * picture, as a tile's is.
 */

/** How high Browse's, Centre's and Lead's pictures are, and how wide Browse's large one would like to be: Material fits the rest. */
private val BROWSE_HEIGHT = 208.dp
private val BROWSE_ITEM = 188.dp

/**
 * How wide Centre's large picture would like to be at most, twice its height: a phone's is narrower, and on a wide
 * screen Material shows two or three large ones rather than one long band that cuts most of a cover away. Material
 * fits whole pictures to the row, so one can come out a little wider than this.
 */
private val CENTRE_ITEM = BROWSE_HEIGHT * 2

/** How wide the small picture after Lead's large one is. */
private val LEAD_SMALL = 56.dp

/** How high a Strip's pictures are, and how wide where they all fit and stand still: squares side by side. */
private val STRIP_ITEM = 148.dp

/** A Strip picture's place in its carousel: a picture a gap wider than [STRIP_ITEM], and the gap after it. */
private val STRIP_PLACE = STRIP_ITEM + Space.Small + Space.Small

/** Less than a pixel: two places that differ by rounding alone are the same place. */
private const val HALF_A_PIXEL = 0.5f

/** How wide a Plain card is. */
private val PLAIN_CARD = 156.dp

/** Any words, to measure how high a line of them is. */
private const val A_LINE = "Ag"

/**
 * Whether the names of a row in [look] are on its pictures: where its Names says, and as each type comes with Auto, on
 * a carousel's pictures and under a Plain card's.
 */
internal fun namesOn(look: HomeLook, names: CardNames): Boolean = when (names) {
    CardNames.ON -> true
    CardNames.UNDER -> false
    CardNames.AUTO -> look != HomeLook.PLAIN
}

/**
 * Browse: Material's multi-browse carousel. One large picture with a medium and a small one beside it, each growing as
 * it's swiped to the front.
 */
@Composable
internal fun BrowseCarousel(title: String, items: List<HomeItem>, onOpenAll: (() -> Unit)?) = PictureCarousel(HomeLook.BROWSE, title, items, onOpenAll)

/** Strip: Material's uncontained carousel. Pictures of one size side by side, the one leaving squeezed at the edge. */
@Composable
internal fun StripCarousel(title: String, items: List<HomeItem>, onOpenAll: (() -> Unit)?) = PictureCarousel(HomeLook.STRIP, title, items, onOpenAll)

/**
 * Centre: Material's centre-aligned hero carousel. One large picture in the middle, as wide as the row leaves it (up to
 * [CENTRE_ITEM]), with the ones beside it peeking in at its sides; a swipe brings the next one to the middle.
 */
@Composable
internal fun CentreCarousel(title: String, items: List<HomeItem>, onOpenAll: (() -> Unit)?) = PictureCarousel(HomeLook.CENTRE, title, items, onOpenAll)

/**
 * Lead: Material's start-aligned hero carousel. One large picture from the row's edge, with a small one after it up to
 * the other edge; a swipe brings the next one to the front. Compose has none by that name: its multi-browse carousel
 * lays its pictures out so when the large one asks for all the room but the small one's ([leadWidth]).
 */
@Composable
internal fun LeadCarousel(title: String, items: List<HomeItem>, onOpenAll: (() -> Unit)?) = PictureCarousel(HomeLook.LEAD, title, items, onOpenAll)

/**
 * How wide Lead's large picture is, of [count] in a row with [room] between its edges: all of it but the small
 * one's. Where that would be wider than Centre's may be ([CENTRE_ITEM]) there are two or more large ones, and with no
 * more pictures than that, no small one after them.
 */
internal fun leadWidth(count: Int, room: Dp): Dp {
    fun wide(large: Int): Dp {
        val rest = if (large < count) LEAD_SMALL + Space.Small else 0.dp
        return (room - rest - Space.Small * (large - 1)) / large
    }
    var large = 1
    while (large < count && wide(large) > CENTRE_ITEM) large++
    return wide(large)
}

/** What a carousel of each type is tagged, for the tests to find it. */
internal fun carouselTag(look: HomeLook): String = when (look) {
    HomeLook.BROWSE -> "browseCarousel"
    HomeLook.STRIP -> "stripCarousel"
    HomeLook.CENTRE -> "centreCarousel"
    HomeLook.LEAD -> "leadCarousel"
    else -> error("$look is no carousel")
}

/** How a carousel sets a name and its line under a picture: one line each, so the row is as high whatever is at its front. */
@Composable
private fun carouselWords(): TileWordsLook = TileWordsLook(TextStyles.Detail.medium, 1, TextStyles.Small, 1)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PictureCarousel(look: HomeLook, title: String, items: List<HomeItem>, onOpenAll: (() -> Unit)?) {
    val strip = look == HomeLook.STRIP
    val on = namesOn(look, LocalCardNames.current)
    // A line under a name where the row shows them and one of its things has one.
    val lined = !on && LocalCardLines.current && items.any { it.subtitle.isNotBlank() }
    val high = if (strip) STRIP_ITEM else BROWSE_HEIGHT
    val words = if (on) 0.dp else Space.Small + tileWordsHeight(listOf(TileWords(A_LINE, if (lined) A_LINE else "")), if (strip) STRIP_ITEM else BROWSE_ITEM, carouselWords())
    val shape = glassCardShape
    Column {
        RowTitle(title, onOpenAll)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val place = Modifier.fillMaxWidth().height(high + words).testTag(carouselTag(look))
            val inset = LocalRowInset.current
            // A Strip whose pictures all fit has nothing to swipe: they stand side by side as they are.
            if (strip && stripFits(items.size, maxWidth)) Row(place.padding(horizontal = Space.Page), horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
                for (item in items) CarouselCard(item, on, lined, Modifier.width(STRIP_ITEM), Modifier.fillMaxWidth().height(high).clip(shape), Modifier)
            }
            // A carousel keeps how many it has, and where it starts: a row that grows or shrinks, or whose Edge is
            // changed in Arrange Home with Home behind it, starts a new one.
            else key(items.size, inset) {
                val state = rememberCarouselState { items.size }
                val edges = PaddingValues(horizontal = inset)
                // A Strip's gap is inside each picture's place ([gap]): the picture and its words have what the gap
                // leaves, and the picture is cut to what's seen of its place less the gap, so the gap is always at
                // the right of what's seen, squeezed at an edge or whole. At the right whichever way the phone
                // reads: the app is laid out left to right only (it doesn't ask for right-to-left layouts).
                val gap = if (strip) Space.Small else 0.dp
                val card: @Composable CarouselItemScope.(Int) -> Unit = { i ->
                    val cut = if (strip) Modifier.clip(seenLess(gap, shape)) else Modifier.maskClip(shape)
                    CarouselCard(
                        items[i], on, lined, Modifier.fillMaxSize().maskClip(RectangleShape).absolutePadding(right = gap),
                        Modifier.fillMaxWidth().height(high).then(cut), seenFrom(carouselItemDrawInfo),
                    )
                }
                when (look) {
                    HomeLook.BROWSE -> HorizontalMultiBrowseCarousel(state, preferredItemWidth = BROWSE_ITEM, modifier = place, itemSpacing = Space.Small, contentPadding = edges, content = card)
                    HomeLook.CENTRE -> HorizontalCenteredHeroCarousel(state, modifier = place, maxItemWidth = CENTRE_ITEM, itemSpacing = Space.Small, contentPadding = edges, content = card)
                    // Between the row's edges ([inset]), so that whichever is at the front starts where the row does:
                    // with the edges as the carousel's own, only the first one would.
                    HomeLook.LEAD -> HorizontalMultiBrowseCarousel(
                        state, preferredItemWidth = leadWidth(items.size, this@BoxWithConstraints.maxWidth - inset * 2), modifier = place.padding(edges),
                        itemSpacing = Space.Small, minSmallItemWidth = LEAD_SMALL, maxSmallItemWidth = LEAD_SMALL, content = card,
                    )
                    // With a gap of the carousel's own between its pictures, Material's Strip is wrong at its end: let
                    // go there while still moving, the row jumped back and forth for a moment and came to rest short
                    // of its end. So the carousel has none: each place is a picture and its gap ([STRIP_PLACE]), and
                    // the last one's gap is part of the page's edge after it.
                    HomeLook.STRIP -> HorizontalUncontainedCarousel(
                        // In line, the page's edge is wider than a gap, so what's left of it after the last picture's
                        // gap is too. Edge to edge there's no edge to take the gap from: the carousel is a gap wider
                        // than the screen instead, so the last picture ends at the screen's edge and its gap is past it.
                        state, itemWidth = STRIP_PLACE, modifier = if (inset < gap) place.widerAtTheRight(gap - inset) else place,
                        contentPadding = PaddingValues(start = inset, end = (inset - gap).coerceAtLeast(0.dp)), content = card,
                    )
                    else -> error("$look is no carousel")
                }
            }
        }
    }
}

/**
 * [shape] over what's seen of a carousel's item, with a [gap] kept after a picture that starts where its item does and
 * is the item's width less the gap: Material's own cut for an item (maskClip) with room left for the gap after it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CarouselItemScope.seenLess(gap: Dp, shape: Shape): Shape {
    val density = LocalDensity.current
    val info = carouselItemDrawInfo
    // One shape for the item: what's seen of it is read each time the shape is drawn, as Material's own cut does, so
    // it follows the item as the row moves without being made again.
    return remember(info, density, gap, shape) {
        GenericShape { size, direction ->
            val seen = info.maskRect
            val gapPx = with(density) { gap.toPx() }
            // What's seen of a whole item is in the item's middle, as wide as Material's largest ([info]'s maxSize).
            val item = size.width + gapPx
            val wholeFrom = (item - info.maxSize) / 2f
            val wholeTo = (item + info.maxSize) / 2f
            // Going out at the row's start an item is cut from its left, and its gap stays after what's left of it.
            // Whole, or coming in at the row's end (cut by the row from its right), a picture ends where a whole
            // one's gap begins at the latest.
            val leaving = seen.left > wholeFrom + HALF_A_PIXEL
            val right = (if (leaving) seen.right - gapPx else minOf(seen.right, wholeTo - gapPx)).coerceIn(0f, size.width)
            val rect = Rect(seen.left.coerceIn(0f, right), 0f, right, size.height)
            addOutline(shape.createOutline(rect.size, direction, density))
            translate(rect.topLeft)
        }
    }
}

/**
 * This, [by] wider than its place and starting where it does, so its last [by] is past its place's right edge: a Strip's
 * last gap, edge to edge. At the right whichever way the phone reads, as the gap is.
 */
private fun Modifier.widerAtTheRight(by: Dp): Modifier = layout { measurable, constraints ->
    val more = by.roundToPx()
    val wide = if (constraints.hasBoundedWidth) constraints.maxWidth + more else constraints.maxWidth
    val placed = measurable.measure(constraints.copy(minWidth = (constraints.minWidth + more).coerceAtMost(wide), maxWidth = wide))
    layout((placed.width - more).coerceAtLeast(0), placed.height) { placed.place(0, 0) }
}

/**
 * Whether a Strip of [count] pictures fits a row [wide] with the page's edges, so that none is off the screen: two on a
 * phone, more on a wide screen. Material's carousel squeezes the last of them there, as if more followed.
 */
internal fun stripFits(count: Int, wide: Dp): Boolean = STRIP_ITEM * count + Space.Small * (count - 1).coerceAtLeast(0) + Space.Page * 2 <= wide

/**
 * Where a carousel's words stand: at the start of what's seen of their picture (a carousel shows a part of a picture
 * that isn't at the front, and words at the picture's own start were cut), fading out as the picture gets small.
 */
@OptIn(ExperimentalMaterial3Api::class)
private fun seenFrom(info: CarouselItemDrawInfo): Modifier = Modifier.graphicsLayer {
    translationX = info.maskRect.left
    val grows = info.maxSize - info.minSize
    alpha = if (grows <= 0f) 1f else ((info.size - info.minSize) / grows).coerceIn(0f, 1f)
}

/** A tap opens it (or plays it, as Home's Play on tap says) and held it does the other ([HomeItem.tapped]). */
private fun Modifier.tapAndHold(item: HomeItem): Modifier =
    holdClickable(onClickLabel = "Open ${item.title}", onLongClick = item.hold, onClick = item.open)

/**
 * One thing in a carousel: its [picture] (its place, cut to its shape), its name [on] it or under it, with its line when
 * the row is [lined]. A carousel lays every one out [whole] and shows a part of some, so what's seen of it is what takes
 * the tap and the hold (the picture where its name is on it, the picture with its words where they're under it, as a
 * tile does), and its words stand where it's [seen] from.
 */
@Composable
private fun CarouselCard(item: HomeItem, on: Boolean, lined: Boolean, whole: Modifier, picture: Modifier, seen: Modifier) {
    Column(if (on) whole else whole.tapAndHold(item)) {
        CarouselPicture(item, picture, seen.takeIf { on })
        if (!on) Column(seen.padding(top = Space.Small).testTag("carouselWords")) {
            val look = carouselWords()
            Text(item.title, style = look.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (lined) Text(item.subtitle, style = look.line, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * A carousel's picture: all of it the thing's picture, as its row's Pictures says. Its name ([named]: where it stands;
 * null: it's under the picture) is at its foot on the row's Colour, as a tile's name on its picture is: its cover's
 * colour, or with none the picture goes out into the page under it. Something without a picture (a radio, a genre) is
 * its colours, and with no colour a box of the page's.
 */
@Composable
private fun CarouselPicture(item: HomeItem, modifier: Modifier, named: Modifier?) {
    val picture = beatsCover(item.own) ?: topCover(item.mosaic, item.coverArt)
    val none = LocalPictureColours.current == PictureColours.NONE
    val boxed = none && picture == null && !item.round
    @Composable fun BoxScope.Name(ink: Color, foot: Modifier) {
        if (named != null) Text(
            item.title, style = TextStyles.Detail, fontWeight = FontWeight.Bold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().then(foot).then(named).testTag("carouselName")
                .padding(start = Space.Medium, end = Space.Medium, top = Space.Section, bottom = Space.Medium),
        )
    }
    // Its name's foot is cut out of the picture where there's no colour, in a layer of the picture's own.
    Box(modifier.meltLayer(none && named != null && !boxed).then(if (named != null) Modifier.tapAndHold(item) else Modifier).testTag("carouselPicture")) {
        if (boxed) {
            val paint = plainCardPaint(open = false)
            Box(Modifier.fillMaxSize().background(paint.base))
            Name(paint.text, Modifier)
        } else {
            // The artists Siansa Beats drew for a mix stand on the card's colour, which a picture that isn't square leaves
            // to its card: here that's the picture's own place.
            if (beatsDiscs(item.own) && LocalPictureStyle.current == PictureStyle.BEATS) {
                Box(Modifier.fillMaxSize().cardColour(cardPaint(item.colors, picture, item.songIds, melts = true), RectangleShape))
            }
            // Whole, so in the row's own Pictures: with Auto a mix has its four covers where they sit well together.
            ItemPicture(item, Modifier.fillMaxSize(), LocalPictureStyle.current) { paint -> Name(nameInk(), Modifier.nameFoot(paint, Space.Section)) }
        }
    }
}

/**
 * Plain: a card for each thing, its cover across the top and its name and line under it, in the row's Colour as every
 * card is: its cover's colour, a glow, or with none a box as the Design lab's Surfaces has them. With the row's Names
 * on the picture the card is its picture, its name at the foot as a tile has it.
 */
@Composable
internal fun PlainCards(title: String, items: List<HomeItem>, onOpenAll: (() -> Unit)?) {
    val on = namesOn(HomeLook.PLAIN, LocalCardNames.current)
    val lined = LocalCardLines.current && items.any { it.subtitle.isNotBlank() }
    Column {
        RowTitle(title, onOpenAll)
        LazyRow(
            Modifier.fillMaxWidth().testTag("plainCards"), contentPadding = PaddingValues(horizontal = LocalRowInset.current),
            horizontalArrangement = Arrangement.spacedBy(Space.Medium),
        ) {
            items(items, key = { it.key }) { item -> if (on) PlainPicture(item, lined) else PlainCard(item, lined) }
        }
    }
}

@Composable
private fun PlainCard(item: HomeItem, lined: Boolean) {
    val shape = glassCardShape
    val picture = beatsCover(item.own) ?: topCover(item.mosaic, item.coverArt)
    val paint = cardPaint(item.colors, picture, item.songIds)
    Column(Modifier.width(PLAIN_CARD).clip(shape).cardFill(paint, shape).tapAndHold(item).testTag("plainCard")) {
        val top = Modifier.fillMaxWidth().aspectRatio(1f)
        // Something without a picture (a radio, a genre) has its colours there; with no colour, a lighter step of its box.
        if (picture != null || item.round || !paint.plain) ItemPicture(item, top, LocalPictureStyle.current) else Box(top.background(NO_COVER))
        Column(Modifier.padding(Space.Medium), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            Text(item.title, style = TextStyles.Detail, fontWeight = FontWeight.Bold, color = paint.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // Every card of the row has the line's room, so they're one height.
            if (lined) Text(item.subtitle, style = TextStyles.Small, color = paint.faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A Plain card with its name on it: its picture alone, in the row's Pictures, the name and line at its foot. */
@Composable
private fun PlainPicture(item: HomeItem, lined: Boolean) {
    val shape = glassCardShape
    CardPicture(
        item.mosaic, item.coverArt, item.colors, item.title, Modifier.width(PLAIN_CARD).aspectRatio(1f).clip(shape).tapAndHold(item).testTag("plainCard"), shape, LARGE_COVER,
        names = true, line = if (lined) item.subtitle else "", songIds = item.songIds, artists = item.artists, round = item.round, own = item.own,
    )
}
