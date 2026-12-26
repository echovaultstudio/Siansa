package app.siansa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.siansa.data.HomeLook
import app.siansa.data.LookVariant
import app.siansa.data.PictureColours

/*
 * Three card types for any row of Home: Stories, tall cards side by side; Spotlight, big cards one at a time; Wide, wide
 * cards one at a time, with Play. Each thing has a card in its picture's colour. The picture fills a part of it and goes
 * out into that colour as a hero's does, and its words stand there.
 */

/**
 * [items] as cards of [look], side by side, the next one peeking in; the [title] over them opens the whole row
 * ([openAll]). One thing alone has a card as wide as the page.
 */
@Composable
internal fun PictureCards(look: HomeLook, title: String, items: List<HomeItem>, openAll: (() -> Unit)?) {
    // Only Wide has a Play, unless its layout leaves it out.
    val plays = look == HomeLook.WIDE && variantOf(look) != LookVariant.NO_PLAY
    val playback = if (plays) rememberRowPlayback(items) else RowPlayback.IDLE
    @Composable fun card(item: HomeItem, width: Modifier) = when (look) {
        HomeLook.STORIES -> StoryCard(item, width)
        HomeLook.SPOTLIGHT -> SpotlightCard(item, width)
        else -> WideCard(item, width, if (plays) playStart(item, null)?.let { start -> { playback.press(item, start) } } else null, playback.playing(item))
    }
    Column(Modifier.fillMaxWidth().testTag("pictureCards")) {
        RowTitle(title, openAll)
        if (items.size == 1) Box(Modifier.padding(horizontal = Space.Page)) { card(items.first(), Modifier.fillMaxWidth()) }
        else LazyRow(
            Modifier.keepTallest(items.size, look),
            contentPadding = PaddingValues(horizontal = LocalRowInset.current),
            horizontalArrangement = Arrangement.spacedBy(Space.Medium),
        ) {
            items(items, key = { it.key }) { item -> card(item, Modifier.width(widthOf(look))) }
        }
    }
}

private fun widthOf(look: HomeLook): Dp = when (look) { HomeLook.STORIES -> STORY_WIDTH; HomeLook.SPOTLIGHT -> SPOT_WIDTH; else -> WIDE_WIDTH }

/** The picture on [item]'s card, in its row's Pictures; null where it has none, and its colour alone stands there. */
@Composable
private fun pictureOf(item: HomeItem): String? = beatsCover(item.own) ?: topCover(item.mosaic, item.coverArt)

/** A card [high], in its [picture]'s colour, with a ring while it's new. A tap opens it, or plays it, and held it does the other. */
@Composable
private fun PictureCard(item: HomeItem, picture: String?, high: Dp, modifier: Modifier, content: @Composable BoxScope.(CardPaint) -> Unit) {
    val paint = cardPaint(item.colors, picture, item.songIds, melts = true)
    val shape = glassCardShape
    Box(
        modifier.height(high).clip(shape)
            .then(if (item.fresh) Modifier.border(FRESH_RING, FRESH, shape) else Modifier)
            .holdClickable(onClickLabel = "Open ${item.title}", onLongClick = item.hold, onClick = item.open)
            // Its own layer: the pictures are drawn once and kept while the row scrolls. A card without a box has its
            // picture cut out of it under its words.
            .meltLayer(paint.open)
            .cardFill(paint, shape)
            .testTag("pictureCard"),
    ) { CompositionLocalProvider(LocalContentColor provides paint.text) { content(paint) } }
}

/** What [item] is and more about it, as a hero has them on one line. */
private fun lineOf(item: HomeItem): String = keepParts(listOf(item.subtitle, item.meta).filter { it.isNotBlank() }.joinToString(" · "))

/** The small capitals over a name: what it is, and that it's new. */
internal fun kickerOf(item: HomeItem): String = if (item.fresh && item.kicker.isNotBlank()) "NEW · ${item.kicker}" else item.kicker

@Composable
private fun Kicker(text: String, colour: Color) {
    if (text.isBlank()) return
    Text(text, style = TextStyles.Small.medium, fontWeight = FontWeight.Bold, letterSpacing = KICKER_SPREAD, color = colour, maxLines = 1,
        overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("pictureCardKicker"))
}

/** Stories: a tall card, its picture across the top. */
@Composable
private fun StoryCard(item: HomeItem, modifier: Modifier) {
    val picture = pictureOf(item)
    PictureCard(item, picture, STORY_HEIGHT, modifier) { paint ->
        if (picture != null) ItemPicture(item, Modifier.align(Alignment.TopCenter).fillMaxWidth().height(STORY_PICTURE).heroFade(paint.shadesPicture()))
        if (item.fresh) NewTag(Modifier.align(Alignment.TopStart).padding(Space.Medium))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().then(pageFoot(paint, Space.Medium, STORY_HEIGHT)).padding(Space.Medium), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            WholeWordsText(item.title, TextStyles.Heading.copy(fontWeight = FontWeight.ExtraBold), Modifier.testTag("pictureCardTitle"), color = paint.text, maxLines = 3)
            // What it is alone: a narrow card has no room for more.
            item.subtitle.ifBlank { item.meta }.takeIf { it.isNotBlank() }?.let { Text(it, style = TextStyles.Small, color = paint.faint, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            item.progress?.let { ProgressLine(it, Modifier.fillMaxWidth(), track = paint.text.copy(alpha = PROGRESS_TRACK)) }
        }
    }
}

/** Spotlight: a big card, its picture over most of it. One without a picture has its date there instead, huge and faint. */
@Composable
private fun SpotlightCard(item: HomeItem, modifier: Modifier) {
    val picture = pictureOf(item)
    PictureCard(item, picture, SPOT_HEIGHT, modifier) { paint ->
        if (picture != null) ItemPicture(item, Modifier.align(Alignment.TopCenter).fillMaxWidth().height(SPOT_PICTURE).heroFade(paint.shadesPicture()))
        else if (item.tag.isNotBlank()) {
            Text(
                item.tag.substringBefore(' '), fontSize = SPOT_DATE, fontWeight = FontWeight.Black, letterSpacing = (-8).sp, lineHeight = SPOT_DATE,
                color = paint.text.copy(alpha = 0.07f), maxLines = 1, softWrap = false,
                modifier = Modifier.align(Alignment.TopEnd).offset(x = Space.Small, y = -Space.Large),
            )
        }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().then(pageFoot(paint, Space.Page, SPOT_HEIGHT)).padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            Kicker(kickerOf(item), if (item.fresh) FRESH else paint.text.copy(alpha = KICKER_INK))
            WholeWordsText(item.title, TextStyles.Headline.copy(fontWeight = FontWeight.ExtraBold), Modifier.testTag("pictureCardTitle"), color = paint.text, maxLines = 3)
            lineOf(item).takeIf { it.isNotBlank() }?.let { Text(it, style = TextStyles.Detail, color = paint.faint, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            item.progress?.let { ProgressLine(it, Modifier.fillMaxWidth(), track = paint.text.copy(alpha = PROGRESS_TRACK)) }
        }
    }
}

/**
 * Under the words of a card without a box: the picture is cut out there, so that a long name reaching up the picture
 * is still on the page, in the page's ink. Nothing on a card with a colour, whose words are white on its fade.
 */
@Composable
private fun pageFoot(paint: CardPaint, wordsAt: Dp, high: Dp): Modifier = if (paint.open) Modifier.cardFoot(paint.base, paint.base, wordsAt, high, clear = true) else Modifier

/** How dark the shade under a glowing wide card's words gets at its foot. */
private const val GLOW_WORDS_SHADE = 0.5f

/** Wide: a wide card, its picture on the right going out to the left, its words at the foot and Play beside them ([onPlay]). */
@Composable
private fun WideCard(item: HomeItem, modifier: Modifier, onPlay: (() -> Unit)?, playing: Boolean) {
    val picture = pictureOf(item)
    PictureCard(item, picture, WIDE_HEIGHT, modifier) { paint ->
        if (picture != null) ItemPicture(item, Modifier.align(Alignment.TopEnd).size(WIDE_PICTURE, WIDE_HEIGHT).fadeAcross())
        // The words stand on the card's own colour, wherever they reach the picture. A glowing card has no one colour:
        // a foot in its ground's would cover its lights, so its words stand on a shade that lets the glow through and
        // keeps them readable where a bright picture is under them.
        // One without a colour has no foot to paint: its picture is cut out under the words, or with no picture there's
        // none to cover.
        val foot = when {
            paint.plain -> pageFoot(paint, Space.Page, WIDE_HEIGHT)
            paint.lights.isEmpty() -> Modifier.cardFoot(paint.base, paint.base, Space.Page, WIDE_HEIGHT)
            else -> Modifier.background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = GLOW_WORDS_SHADE))))
        }
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().then(foot).padding(Space.Page),
            verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
            Column(Modifier.weight(1f)) {
                Kicker(kickerOf(item), paint.text.copy(alpha = KICKER_INK))
                WholeWordsText(item.title, TextStyles.Heading.copy(fontWeight = FontWeight.ExtraBold), Modifier.testTag("pictureCardTitle"), color = paint.text, maxLines = 2)
                item.subtitle.ifBlank { item.meta }.takeIf { it.isNotBlank() }?.let { Text(it, style = TextStyles.Small, color = paint.faint, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                item.progress?.let { ProgressLine(it, Modifier.fillMaxWidth().padding(top = Space.Tight), track = paint.text.copy(alpha = PROGRESS_TRACK)) }
            }
            if (onPlay != null) GlassPlay(playing, if (playing) "Pause ${item.title}" else "Play ${item.title}", Modifier.testTag("pictureCardPlay"), onClick = onPlay)
        }
        // Its date on a chip: "27 NOV", "NOV 2025", "2025". Over the words' fade, which reaches it in large text.
        if (item.tag.isNotBlank()) Text(
            item.tag.replace(' ', '\n'), style = TextStyles.Small.medium, fontWeight = FontWeight.ExtraBold, color = Color.White, textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.TopStart).padding(Space.Page).clip(RoundedCornerShape(Corner.Piece))
                .background(Color.Black.copy(alpha = CHIP_SCRIM)).padding(horizontal = Space.Small, vertical = Space.Tight),
        )
    }
}

/** The amber NEW on a card that's new today. */
@Composable
private fun NewTag(modifier: Modifier) {
    Text(
        "NEW", style = TextStyles.Small.medium, fontWeight = FontWeight.ExtraBold, color = ON_FRESH, letterSpacing = KICKER_SPREAD,
        modifier = modifier.clip(glassCardShape).background(FRESH).padding(horizontal = Space.Small, vertical = Space.Tight).testTag("pictureCardNew"),
    )
}

/** A hero's fade from the left: the picture whole at the card's right edge. */
private fun Modifier.fadeAcross(): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    drawRect(FADE_ACROSS, blendMode = BlendMode.DstIn)
}

private val FADE_ACROSS = Brush.horizontalGradient(*HERO_FADE_SHARES.reversed().map { (at, left) -> 1f - at to Color.Black.copy(alpha = left) }.toTypedArray())

private val STORY_WIDTH = 132.dp
private val STORY_HEIGHT = 236.dp
private val STORY_PICTURE = 170.dp
private val SPOT_WIDTH = 262.dp
private val SPOT_HEIGHT = 360.dp
private val SPOT_PICTURE = 250.dp
private val SPOT_DATE = 190.sp  // text: exact
private val WIDE_WIDTH = 300.dp
private val WIDE_HEIGHT = 180.dp
private val WIDE_PICTURE = 210.dp
private val FRESH_RING = 2.dp
private val KICKER_SPREAD = 1.sp  // text: exact (letters set apart)
private const val KICKER_INK = 0.8f
private const val CHIP_SCRIM = 0.35f
private const val PROGRESS_TRACK = 0.2f
/** What's new today is Siansa's amber, in both themes, as a card is dark in both. */
private val FRESH = Color(0xFFFFB547)
private val ON_FRESH = Color(0xFF1A1206)
