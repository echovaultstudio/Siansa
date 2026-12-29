package app.siansa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.siansa.data.HomeLook

/**
 * A row as a hero ([HomeLook.BANNER]): play this one now. [item]'s picture fills the top of the card and fades into it,
 * and on the fade stand [title] (the row's name) in small capitals, the item's name and line, and Play. [under] are the
 * row's next things, each on a line of its own with its name and line in full and a quiet Play.
 *
 * An artist's photo stays round, whole above the words. The card is in its picture's colour, as its Colour says. Its name stands on the card, so no picture here has one
 * written on it. [title] opens the whole row when [openAll] does; [extra] is one more button beside Play (Today's
 * mix's Make a new mix).
 */
@Composable
internal fun HomeHero(
    title: String,
    item: HomeItem,
    onPlay: (() -> Unit)?,
    playing: Boolean = false,
    under: List<HomeItem> = emptyList(),
    playback: RowPlayback = RowPlayback.IDLE,
    openAll: (() -> Unit)? = null,
    extra: (@Composable () -> Unit)? = null,
) {
    val cover = beatsCover(item.own) ?: topCover(item.mosaic, item.coverArt)
    // Its words stand on its picture's fade, an artist's round photo apart: that one keeps its box.
    val paint = cardPaint(item.colors, cover, item.songIds, melts = !item.round)
    val shape = glassCardShape
    val words = paint.text
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = Space.Page, end = Space.Page, top = bareGap())
            .clip(shape)
            .cardFill(paint, shape)
            .holdClickable(onClickLabel = "Open ${item.title}", onLongClick = item.hold, onClick = item.open)
            .testTag("homeHero"),
    ) {
        if (cover != null) { if (item.round) HeroPhoto(cover) else ItemPicture(item, Modifier.fillMaxWidth().height(HERO_PICTURE).heroFade(paint.shadesPicture()).testTag("homeHeroPicture")) }
        CompositionLocalProvider(LocalContentColor provides words) {
            Column(Modifier.padding(start = Space.Page, end = Space.Page, top = if (cover != null) HERO_WORDS_AT else Space.Page, bottom = if (under.isEmpty()) Space.Page else Space.Small)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.Medium), verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        // The row's name, where its title shows.
                        if (LocalSectionTitleShown.current) Text(
                            title.uppercase(), style = TextStyles.Small.copy(letterSpacing = HERO_KICKER, fontWeight = FontWeight.Bold), color = words.copy(alpha = 0.9f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.then(if (openAll != null) Modifier.clickable(onClickLabel = "Show all", onClick = openAll) else Modifier)
                                .padding(vertical = Space.Small).testTag("homeHeroTitle"),
                        )
                        WholeWordsText(item.title, TextStyles.Headline.copy(fontWeight = FontWeight.ExtraBold), color = words, maxLines = 3)
                        val line = listOf(item.subtitle, item.meta).filter { it.isNotBlank() }.joinToString(" · ")
                        if (line.isNotBlank()) Text(keepParts(line), style = TextStyles.Detail, color = paint.faint, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = Space.Tight))
                        item.progress?.let { ProgressLine(it, Modifier.fillMaxWidth().padding(top = Space.Small), track = words.copy(alpha = 0.2f)) }
                    }
                    extra?.invoke()
                    if (onPlay != null) GlassPlay(playing, if (playing) "Pause ${item.title}" else "Play ${item.title}", Modifier.testTag("homeHeroPlay"), onClick = onPlay)
                }
                if (under.isNotEmpty()) Column(Modifier.padding(top = Space.Page).testTag("homeHeroRows")) {
                    for (next in under) {
                        HorizontalDivider(color = words.copy(alpha = HERO_RULE))
                        HeroRow(next, paint, playback)
                    }
                }
            }
        }
    }
}

/**
 * [item]'s picture filling a part of a card of its own ([modifier], with the fade it goes out on), as its row's Pictures
 * says and with no name on it: the card has that. An artist's photo fills it too. [over] is drawn on it with the
 * picture's colours (a carousel's name on its own foot). [style]: a picture that goes out into its card is one cover
 * where Auto would choose ([plainStyle]); one that's whole (a carousel's, a Plain card's) has the row's own, Auto too.
 */
@Composable
internal fun ItemPicture(
    item: HomeItem, modifier: Modifier, style: app.siansa.data.PictureStyle = plainStyle(item.own),
    over: (@Composable androidx.compose.foundation.layout.BoxScope.(PicturePaint) -> Unit)? = null,
) {
    if (item.round && over != null) Box(modifier) {
        LocalCoverDraw.current(item.coverArt, LARGE_COVER, Modifier.matchParentSize(), RectangleShape, null)
        // A photo isn't one of a card's pictures: what's put over it takes the photo's own colour.
        val seed = item.coverArt?.let { coverSeed(it) } ?: item.colors.first
        over(PicturePaint.of(seed, seed))
    }
    else if (item.round) LocalCoverDraw.current(item.coverArt, LARGE_COVER, modifier, RectangleShape, null)
    else CardPicture(
        item.mosaic, item.coverArt, item.colors, item.title, modifier, RectangleShape, LARGE_COVER, names = false, style = style,
        songIds = item.songIds, artists = item.artists, own = item.own, content = over ?: {},
    )
}

/**
 * A hero's fade on the picture it's put on: a little darker first, so white words read on a pale cover too, then clear,
 * leaving the card itself. [shaded]: not on a card without a colour on a light page, whose words are dark.
 */
internal fun Modifier.heroFade(shaded: Boolean = true): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    if (shaded) drawRect(HERO_SHADE)
    drawRect(HERO_FADE, blendMode = BlendMode.DstIn)
}

/** An artist's photo on a hero: round, as everywhere, and whole above the words, on the card itself. */
@Composable
private fun HeroPhoto(cover: String) {
    Box(Modifier.fillMaxWidth().height(HERO_WORDS_AT), contentAlignment = Alignment.Center) {
        LocalCoverDraw.current(cover, 300, Modifier.size(HERO_PHOTO).testTag("homeHeroPhoto"), CircleShape, null)
    }
}

/** One of the next things under a hero: a small picture, its name and line, how far along it is, and Play where it can be played from here. */
@Composable
private fun HeroRow(item: HomeItem, paint: CardPaint, playback: RowPlayback) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = HERO_ROW).holdClickable(onClickLabel = "Open ${item.title}", onLongClick = item.hold, onClick = item.open)
            .padding(vertical = Space.Small).testTag("homeHeroRow"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ItemArt(item, Modifier.size(HERO_ROW_COVER))
        Column(Modifier.weight(1f).padding(start = Space.Medium)) {
            Text(item.title, style = TextStyles.Detail.copy(fontWeight = FontWeight.SemiBold), color = paint.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val line = listOf(item.subtitle, item.meta).filter { it.isNotBlank() }.joinToString(" · ")
            // Something part way through has more to say (a book's shelf, its author, the time left).
            if (line.isNotBlank()) Text(keepParts(line), style = TextStyles.Small, color = paint.faint, maxLines = if (item.progress != null) 2 else 1, overflow = TextOverflow.Ellipsis)
            item.progress?.let { ProgressLine(it, Modifier.fillMaxWidth().padding(top = Space.Tight), track = paint.text.copy(alpha = 0.2f)) }
        }
        if (item.play != null) QuietPlay(playback.playing(item), item.title, Modifier.testTag("homeHeroRowPlay")) { playback.press(item) }
    }
}

/** How far through something is, as a hairline bar. */
@Composable
internal fun ProgressLine(fraction: Float, modifier: Modifier = Modifier, track: Color) {
    Box(modifier.height(PROGRESS_LINE).clip(Corner.Round).background(track)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(PROGRESS_LINE).background(Accent).testTag("progressLine"))
    }
}

/** How tall a hero's picture is, and where the words on its fade start. */
private val HERO_PICTURE = 214.dp
private val HERO_WORDS_AT = 136.dp // spacing: exact (on the picture's fade)
private val HERO_PHOTO = 104.dp
private val HERO_ROW = 60.dp
private val HERO_ROW_COVER = 44.dp
private val HERO_KICKER = 1.3.sp // text: exact (letters set apart)
private const val HERO_RULE = 0.14f
private val PROGRESS_LINE = 4.dp

internal val HERO_SHADE_SHARES = listOf(0f to 0f, 0.3f to 0f, 0.72f to 0.42f, 1f to 0.42f)
internal val HERO_FADE_SHARES = listOf(0f to 1f, 0.36f to 1f, 0.5f to 0.72f, 0.64f to 0.34f, 0.78f to 0.12f, 0.92f to 0.03f, 1f to 0f)
private val HERO_SHADE = PictureFade(Color.Black, HERO_SHADE_SHARES)
private val HERO_FADE = PictureFade(Color.Black, HERO_FADE_SHARES)
