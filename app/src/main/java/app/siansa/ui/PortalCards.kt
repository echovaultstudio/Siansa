package app.siansa.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.siansa.net.BeatsPortal

/**
 * A card of Your Sound about one mix ([item]): a pane in its picture's colour, as a hero on Home is, or in a colour [own]
 * to it, which opens the mix when tapped. In a row of Home it goes by the row's Colour, None too. Without a mix (its songs aren't on this phone) it only says what it says.
 */
@Composable
private fun MixPane(
    item: HomeItem?, name: String, inside: PaddingValues, modifier: Modifier = Modifier, own: Color? = null,
    content: @Composable ColumnScope.(CardPaint) -> Unit,
) {
    val cover = item?.let { beatsCover(it.own) ?: topCover(it.mosaic, it.coverArt) }
    val paint = if (own != null) sideCardPaint(own, LocalCardStrength.current) else cardPaint(item?.colors ?: tileColors(name), cover, item?.songIds.orEmpty())
    val shape = glassCardShape
    Box(
        modifier.fillMaxWidth().clip(shape).cardFill(paint, shape)
            .then(if (item != null) Modifier.holdClickable(onClickLabel = "Open $name", onLongClick = item.hold, onClick = item.open) else Modifier),
    ) {
        CompositionLocalProvider(LocalContentColor provides paint.text) { Column(Modifier.fillMaxWidth().padding(inside)) { content(paint) } }
    }
}

/**
 * Where you're heading: the move in a sentence, the cover of the mix one step further (Next steps) with each of the
 * move's numbers beside it, and Play; with its [pin] on the Portal.
 */
@Composable
internal fun HeadingCard(title: String, heading: BeatsPortal.Heading, mix: CrateRecord?, pin: PartPin?, own: Boolean = true) = BeatsPictures(listOfNotNull(mix)) {
    val item = notedMixes(listOfNotNull(mix)).firstOrNull()?.let { homeItemOf(it).tapped(LocalTapPlays.current) }
    val playback = rememberRowPlayback(listOfNotNull(item))
    // The pin is over the card's corner, so the title keeps its place with it or without.
    Box(Modifier.fillMaxWidth().padding(start = Space.Page, end = Space.Page, top = Space.Section)) {
        MixPane(item, heading.mix.name, PaddingValues(Space.Page), Modifier.testTag("portalHeading")) { paint ->
            // The row's name, where its title shows: on Home it can be hidden.
            if (LocalSectionTitleShown.current) Text(title.uppercase(), style = TextStyles.Small.copy(letterSpacing = CARD_KICKER, fontWeight = FontWeight.Bold), color = paint.text.copy(alpha = 0.9f),
                modifier = if (pin != null) Modifier.padding(end = Space.Large) else Modifier)
            Text(BeatsPortal.headingLine(heading.said, own), style = TextStyles.Title, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = Space.Tight, bottom = Space.Medium))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.Page), verticalAlignment = Alignment.CenterVertically) {
                if (item != null) {
                    CardPicture(item.mosaic, item.coverArt, item.colors, item.title, Modifier.size(HEADING_COVER).aspectRatio(1f).testTag("portalHeadingCover"),
                        songIds = item.songIds, artists = item.artists, own = item.own, names = true)
                }
                Column(Modifier.weight(1f)) { Moves(heading, paint) }
            }
            if (item != null) {
                Row(Modifier.fillMaxWidth().padding(top = Space.Medium), horizontalArrangement = Arrangement.spacedBy(Space.Medium), verticalAlignment = Alignment.CenterVertically) {
                    Text(item.subtitle.ifBlank { "One step further, mostly new" }, style = TextStyles.Detail, color = paint.faint, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    GlassPlay(playback.playing(item), if (playback.playing(item)) "Pause ${item.title}" else "Play ${item.title}", Modifier.testTag("portalHeadingPlay")) { playback.press(item) }
                }
            }
        }
        if (pin != null) CompositionLocalProvider(LocalContentColor provides Color.White) { Box(Modifier.align(Alignment.TopEnd)) { PinButton(title, pin, off = Color.White) } }
    }
}

/** The numbers of a move, each as before and after under what it is, with a line between them. */
@Composable
private fun Moves(heading: BeatsPortal.Heading, paint: CardPaint) {
    val moves = listOf("Tempo" to BeatsPortal.moveLine(heading.tempo, bpm = true), "Energy" to BeatsPortal.moveLine(heading.energy, bpm = false),
        "Mood" to BeatsPortal.moveLine(heading.mood, bpm = false)).mapNotNull { (name, said) -> said?.let { name to it } }
    moves.forEachIndexed { i, (name, said) ->
        if (i > 0) HorizontalDivider(Modifier.padding(vertical = Space.Small), color = paint.text.copy(alpha = CARD_RULE))
        Text(name, style = TextStyles.Small, color = paint.faint)
        Text(said, style = TextStyles.Detail, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * A side's card in the side's own [colour], as its circle on the map and its line in Siansa Beats have it: never its
 * picture's, which is often an artist's photo with hardly a colour, and would leave the card grey beside the others.
 */
internal fun sideCardPaint(colour: Color, strength: CardStrength = CardStrength.FULL): CardPaint = coverCardPaint(colour, strength = strength)

/** Your sides, a card each under one another ([SideCard]): each side whose mix is here ([mixes], in the sides' order), in its colour on the map. */
@Composable
internal fun SideCards(sides: List<BeatsPortal.Side>, mixes: List<CrateRecord?>, own: Boolean = true) = BeatsPictures(mixes.filterNotNull()) {
    val here = sides.indices.filter { mixes.getOrNull(it) != null }
    val items = notedMixes(here.map { mixes[it]!! }).map { homeItemOf(it).tapped(LocalTapPlays.current) }
    val playback = rememberRowPlayback(items)
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.Page).testTag("portalSides"), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
        here.forEachIndexed { n, i -> SideCard(sides[i], portalSideColour(i) ?: Accent, items[n], playback, own) }
    }
}

/**
 * One of your sides, in its [colour] on the sound map: its mix's picture, its share of your plays, its name and its two
 * main genres, with Play; under a line its tempo, its energy and when it's mostly played, what's known of them.
 */
@Composable
private fun SideCard(side: BeatsPortal.Side, colour: Color, item: HomeItem, playback: RowPlayback, own: Boolean) {
    MixPane(item, item.title, PaddingValues(Space.Medium), Modifier.testTag("portalSide"), own = colour) { paint ->
        Row(horizontalArrangement = Arrangement.spacedBy(Space.Medium), verticalAlignment = Alignment.CenterVertically) {
            ItemArt(item, Modifier.size(SIDE_COVER))
            Column(Modifier.weight(1f)) {
                Text(BeatsPortal.ofPlays(side.share, own), style = TextStyles.Small, fontWeight = FontWeight.SemiBold)
                Text(item.title, style = TextStyles.Heading, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val genres = side.mix.genres.take(2).joinToString(", ")
                if (genres.isNotEmpty()) Text(genres, style = TextStyles.Detail, color = paint.faint, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            GlassPlay(playback.playing(item), if (playback.playing(item)) "Pause ${item.title}" else "Play ${item.title}", Modifier.testTag("portalSidePlay")) { playback.press(item) }
        }
        val facts = BeatsPortal.sideFacts(side)
        if (facts.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(vertical = Space.Medium), color = paint.text.copy(alpha = CARD_RULE))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
                facts.forEachIndexed { i, (fact, what) ->
                    // The first as wide as the picture over it, so the next begins under the name; the last has the rest.
                    Column(if (i == facts.lastIndex) Modifier.weight(1f) else Modifier.widthIn(min = if (i == 0) SIDE_COVER else SIDE_FACT)) {
                        Text(fact, style = TextStyles.Detail, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(what, style = TextStyles.Small, color = paint.faint, maxLines = 1)
                    }
                }
            }
        }
    }
}

private val HEADING_COVER = 148.dp
private val CARD_KICKER = 1.3.sp // text: exact (letters set apart)
private const val CARD_RULE = 0.14f
private val SIDE_COVER = 76.dp
private val SIDE_FACT = 48.dp
