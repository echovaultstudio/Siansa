package app.siansa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.CarouselItemDrawInfo
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.HorizontalUncontainedCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.siansa.data.CardNames
import app.siansa.data.PictureColours
import app.siansa.data.PictureStyle

/*
 * Three card types that are Material 3's own, as they come (issue #1953): its two carousels and its card. They take
 * nothing from Home's Colour: a carousel is its pictures, and a plain card is in the theme's own surface colours, so a
 * row in one of them shows how Home looks with Material's defaults beside the rows in Siansa's coloured cards.
 */

/** How high Browse's pictures are, and how wide its large one would like to be: Material fits the rest. */
private val BROWSE_HEIGHT = 208.dp
private val BROWSE_ITEM = 188.dp

/** A Strip's pictures: squares side by side. */
private val STRIP_ITEM = 148.dp

/** How wide a Plain card is. */
private val PLAIN_CARD = 156.dp

/** How dark the foot of a carousel's picture gets under its name. */
private const val NAME_SHADE = 0.7f

/**
 * Browse: Material's multi-browse carousel. One large picture with a medium and a small one beside it, each growing as
 * it's swiped to the front; a picture's name is on it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BrowseCarousel(title: String, items: List<HomeItem>, onOpenAll: (() -> Unit)?) = AsMaterial {
    Column {
        RowTitle(title, onOpenAll)
        // A carousel keeps how many it has: a row that grows or shrinks starts a new one.
        key(items.size) {
            HorizontalMultiBrowseCarousel(
                rememberCarouselState { items.size }, preferredItemWidth = BROWSE_ITEM,
                modifier = Modifier.fillMaxWidth().height(BROWSE_HEIGHT).testTag("browseCarousel"),
                itemSpacing = Space.Small, contentPadding = PaddingValues(horizontal = Space.Page),
            ) { i -> CarouselPicture(items[i], Modifier.fillMaxSize().maskClip(MaterialTheme.shapes.extraLarge), nameAt(carouselItemDrawInfo)) }
        }
    }
}

/** Strip: Material's uncontained carousel. Pictures of one size side by side, the one leaving squeezed at the edge. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StripCarousel(title: String, items: List<HomeItem>, onOpenAll: (() -> Unit)?) = AsMaterial {
    Column {
        RowTitle(title, onOpenAll)
        key(items.size) {
            HorizontalUncontainedCarousel(
                rememberCarouselState { items.size }, itemWidth = STRIP_ITEM,
                modifier = Modifier.fillMaxWidth().height(STRIP_ITEM).testTag("stripCarousel"),
                itemSpacing = Space.Small, contentPadding = PaddingValues(horizontal = Space.Page),
            ) { i -> CarouselPicture(items[i], Modifier.fillMaxSize().maskClip(MaterialTheme.shapes.extraLarge), nameAt(carouselItemDrawInfo)) }
        }
    }
}

/**
 * Where a carousel's picture has its name: at the start of what's seen of it (a carousel shows a part of a picture that
 * isn't at the front, and a name written at the picture's own start was cut), fading out as the picture gets small.
 */
@OptIn(ExperimentalMaterial3Api::class)
private fun nameAt(info: CarouselItemDrawInfo): Modifier = Modifier.graphicsLayer {
    translationX = info.maskRect.left
    val grows = info.maxSize - info.minSize
    alpha = if (grows <= 0f) 1f else ((info.size - info.minSize) / grows).coerceIn(0f, 1f)
}

/**
 * What's drawn in it takes nothing from Home's Colour, its Intensity or a row's picture and names: a thing's picture is
 * as it is (a radio with no cover in its own colours at full strength), whatever the row had as another type.
 */
@Composable
private fun AsMaterial(content: @Composable () -> Unit) = CompositionLocalProvider(
    LocalPictureColours provides PictureColours.COVERS, LocalCardStrength provides CardStrength.FULL,
    LocalPictureStyle provides PictureStyle.AUTO, LocalCardNames provides CardNames.AUTO, content = content,
)

/** A tap opens it (or plays it, as Home's Play on tap says) and held it does the other ([HomeItem.tapped]). */
private fun Modifier.tapAndHold(item: HomeItem): Modifier =
    holdClickable(onClickLabel = "Open ${item.title}", onLongClick = item.hold, onClick = item.open)

/** A carousel's picture: all of it the thing's cover, its name ([named]: where) at the foot on a shade, opened by a tap. */
@Composable
private fun CarouselPicture(item: HomeItem, modifier: Modifier, named: Modifier) {
    Box(modifier.tapAndHold(item).testTag("carouselPicture")) {
        ItemPicture(item, Modifier.fillMaxSize())
        Text(
            item.title, style = TextStyles.Detail, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = NAME_SHADE))))
                .then(named).testTag("carouselName")
                .padding(start = Space.Medium, end = Space.Medium, top = Space.Section, bottom = Space.Medium),
        )
    }
}

/**
 * Plain: Material's elevated card as it comes, in the theme's surface colours. The cover across its top, its name and
 * line under it in the theme's own inks.
 */
@Composable
internal fun PlainCards(title: String, items: List<HomeItem>, onOpenAll: (() -> Unit)?) = AsMaterial {
    Column {
        RowTitle(title, onOpenAll)
        LazyRow(
            Modifier.fillMaxWidth().testTag("plainCards"), contentPadding = PaddingValues(horizontal = Space.Page),
            horizontalArrangement = Arrangement.spacedBy(Space.Medium),
        ) {
            items(items, key = { it.key }) { item ->
                // Material's card takes a tap alone: the tap and the hold are on what's in it, cut to the card's shape.
                ElevatedCard(Modifier.width(PLAIN_CARD).clip(CardDefaults.elevatedShape).tapAndHold(item).testTag("plainCard")) {
                    ItemPicture(item, Modifier.fillMaxWidth().aspectRatio(1f))
                    Column(Modifier.padding(Space.Medium), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                        Text(item.title, style = TextStyles.Detail, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (item.subtitle.isNotBlank()) {
                            Text(item.subtitle, style = TextStyles.Small, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
