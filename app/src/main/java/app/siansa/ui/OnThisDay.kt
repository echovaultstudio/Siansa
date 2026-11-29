package app.siansa.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.siansa.data.picture
import app.siansa.mix.TimeCard
import app.siansa.mix.TimeCardList
import app.siansa.mix.TimeListKind
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/**
 * Home's On this day (the owner, 27 Nov: "similar to how photo apps show photos from the year before"): a row of tall
 * memory cards, each a collage of its covers, from the look back lists Your listening's card already keeps. A tap
 * opens its list, as Your listening's Look back does (the owner, 27 Nov); held, it plays. The day's card is new each
 * morning: it has a ring.
 */
object OnThisDay {
    /** The kinds it shows, in its order: the day first, as it's the one that's new every morning. */
    val KINDS = listOf(TimeListKind.DAY, TimeListKind.YEAR_AGO, TimeListKind.LAST_YEAR)

    /** [card]'s lists On this day shows, in [KINDS]' order; none without a card. */
    fun lists(card: TimeCard?): List<TimeCardList> {
        val lists = card?.lists.orEmpty()
        return KINDS.mapNotNull { kind -> lists.firstOrNull { it.kind == kind.id } }
    }

    /** What a card says: its big [title], the [line] under it, and the small [kicker] a Wide card has over them. */
    data class Words(val title: String, val line: String, val kicker: String = "")

    fun words(list: TimeCardList, locale: Locale = Locale.getDefault()): Words = when (list.kind) {
        // "27 Nov 2025": the month short, so the date fits the card whole.
        TimeListKind.DAY.id -> Words("A year ago today", list.line.split(' ').let { p -> if (p.size == 3) "${p[0]} ${p[1].take(3)} ${p[2]}" else list.line }, "1 YEAR AGO TODAY")
        TimeListKind.YEAR_AGO.id -> Words(
            list.month?.let { "${Month.of(it).getDisplayName(TextStyle.FULL, locale)}, last year" } ?: list.title,
            songCount(list.songIds.size), "1 YEAR AGO",
        )
        else -> Words(list.title, songCount(list.songIds.size), "LAST YEAR")
    }

    /**
     * What [list]'s card pictures: its artists' pictures when [artists] (the owner, 27 Nov: "allow choosing via toggle
     * to show artist or album images") and it has artists in the library, else its album covers.
     */
    fun pictures(list: TimeCardList, artists: Boolean): Pictures {
        val faces = if (artists) list.artists.filter { it.id != null || it.coverArt != null }
            .map { app.siansa.data.Artist(it.id ?: it.name, it.name, coverArt = it.coverArt, imageUrl = it.imageUrl).picture } else emptyList()
        return if (faces.isNotEmpty()) Pictures(faces, round = true) else Pictures(list.covers, round = false)
    }

    /** A card's pictures, and whether they're artists (round) or albums. */
    data class Pictures(val ids: List<String>, val round: Boolean)

    /** Spotlight's date, huge and faint behind its pictures: "27" for the day, "NOV" for a month, "2025" for a year. */
    fun backdrop(list: TimeCardList): String = list.tag.substringBefore(' ')

    /** Spotlight's small line over the title: "NEW · 27 NOV 2025" while the day's card is new, else what it is. */
    fun spotlightKicker(list: TimeCardList, seen: Boolean = false, locale: Locale = Locale.getDefault()): String {
        val words = words(list, locale)
        return if (isNew(list, seen)) "NEW · ${words.line.uppercase(locale)}" else words.kicker
    }

    /** Spotlight's line under the title: who's on it ("Deftones, Moderat and 2 more"), else its date or songs. */
    fun spotlightLine(list: TimeCardList, locale: Locale = Locale.getDefault()): String {
        val names = list.artists.map { it.name }.filter { it.isNotBlank() }
        return when (names.size) {
            // The day's kicker says its date already: here, how many songs.
            0 -> if (list.kind == TimeListKind.DAY.id) songCount(list.songIds.size) else words(list, locale).line
            1 -> names[0]
            2 -> "${names[0]} and ${names[1]}"
            else -> "${names[0]}, ${names[1]} and ${names.size - 2} more"
        }
    }

    /** The day's card: new each morning, so it has a ring. */
    fun isNew(list: TimeCardList, seen: Boolean = false): Boolean = list.kind == TimeListKind.DAY.id && !seen

    /**
     * Whether the day's card was opened or played today (the owner, 27 Nov: "new label should disappear once it has been
     * clicked on once"): [seenDay] is the day of the card last opened, [cardDay] the card's own; a new card is new again.
     */
    fun seen(seenDay: String?, cardDay: String?): Boolean = cardDay != null && seenDay == cardDay
}

/** The row: its title, then the cards side by side in its [style]. Nothing without a list. */
@Composable
fun OnThisDayRow(
    lists: List<TimeCardList>,
    onPlay: (TimeCardList) -> Unit,
    onOpen: (TimeCardList) -> Unit,
    style: MemoryStyle = MemoryStyle.STORIES,
    artists: Boolean = false,
    picture: MemoryPicture = MemoryPicture.COLLAGE,
    // The day's card was opened or played: no NEW, no ring.
    seen: Boolean = false,
) {
    if (lists.isEmpty()) return
    androidx.compose.runtime.CompositionLocalProvider(LocalMemoryArtists provides artists, LocalMemoryPicture provides picture, LocalMemorySeen provides seen) {
    Column(Modifier.fillMaxWidth().testTag("onThisDay")) {
        SectionTitle("On this day")
        LazyRow(
            contentPadding = PaddingValues(horizontal = Space.Page),
            horizontalArrangement = Arrangement.spacedBy(Space.Medium),
        ) {
            items(lists, key = { it.kind }) { list ->
                when (style) {
                    MemoryStyle.STORIES -> MemoryCard(list, { onPlay(list) }, { onOpen(list) })
                    MemoryStyle.SPOTLIGHT -> SpotlightCard(list, { onPlay(list) }, { onOpen(list) })
                    MemoryStyle.WIDE -> WideCard(list, { onPlay(list) }, { onOpen(list) })
                }
            }
        }
    }
    }
}

/** Whether On this day pictures its artists rather than its albums ([OnThisDay.pictures]). */
private val LocalMemoryArtists = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Whether today's card was opened or played already ([OnThisDay.seen]). */
private val LocalMemorySeen = androidx.compose.runtime.staticCompositionLocalOf { false }

/** How On this day lays out its pictures ([MemoryPicture]). */
private val LocalMemoryPicture = androidx.compose.runtime.staticCompositionLocalOf { MemoryPicture.COLLAGE }

/** A picture's shape: an artist's is round, an album's a rounded square. */
private fun pictureShape(round: Boolean): androidx.compose.ui.graphics.Shape =
    if (round) androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(MEMORY_COVER_CORNER)

/**
 * On this day's styles (the owner, 27 Nov: "the 3 types from the mockup"), picked under its cog: Stories, tall cards
 * with a collage; Spotlight, big cards with its artists or covers as circles; Wide, one wide card at a time, its covers fanned.
 */
enum class MemoryStyle(val id: String, val label: String, val blurb: String) {
    STORIES("stories", "Stories", "Tall cards, its covers small and tilted"),
    SPOTLIGHT("spotlight", "Spotlight", "Big cards, its top artists or covers in circles"),
    WIDE("wide", "Wide", "One wide card at a time, its covers at the right");

    companion object {
        // Prints, which Spotlight took the place of (the owner, 27 Nov: "the prints look terrible"), is Spotlight.
        fun of(id: String?): MemoryStyle = if (id == "prints") SPOTLIGHT else entries.firstOrNull { it.id == id } ?: STORIES
    }
}

/**
 * How a card's pictures are laid out (the owner, 27 Nov: "not just the mosaic pictures but some options"), for
 * covers and artists alike: [COLLAGE] scattered at small angles (a year's covers two by two), [GRID] four two by
 * two, [ONE] the most played alone and big, [FAN] three fanned out side by side.
 */
enum class MemoryPicture(val id: String, val label: String) {
    COLLAGE("collage", "Collage"),
    GRID("grid", "Grid"),
    ONE("one", "Top one"),
    FAN("fan", "Fan"),

    /** Each style's own (the owner, 29 Nov: "be creative"): Stories' Cascade, Spotlight's Orbit, Wide's Shelf. */
    OWN("own", "Its own");

    /**
     * Its name on [style]'s cards. Every layout is drawn its own way on each style (the owner, 29 Nov: "collage and
     * fan on wide look the same. The picture layout should always be unique for each card type").
     */
    fun label(style: MemoryStyle): String = if (this != OWN) label else when (style) {
        MemoryStyle.STORIES -> "Cascade"
        MemoryStyle.SPOTLIGHT -> "Orbit"
        MemoryStyle.WIDE -> "Shelf"
    }

    companion object {
        fun of(id: String?): MemoryPicture = entries.firstOrNull { it.id == id } ?: COLLAGE
    }
}

/**
 * Where one picture of a layout sits on its card, from the card's top left: which picture ([pic], 0 the most played),
 * its size ([height] when it isn't square), its lean, and whether it has a dark edge to stand off its neighbour.
 * Drawn in the list's order, the last on top.
 */
private data class Place(
    val pic: Int, val x: androidx.compose.ui.unit.Dp, val y: androidx.compose.ui.unit.Dp, val size: androidx.compose.ui.unit.Dp,
    val lean: Float = 0f, val edge: Boolean = false, val height: androidx.compose.ui.unit.Dp? = null,
)

/** Draws [ids] at their [places] in [shape]; a place without a picture is left out. */
@Composable
private fun BoxScope.Placed(ids: List<String>, places: List<Place>, shape: androidx.compose.ui.graphics.Shape) {
    val draw = LocalCoverDraw.current
    places.forEach { place ->
        val id = ids.getOrNull(place.pic) ?: return@forEach
        draw(id, if (place.size >= PLACE_BIG) COVER_PX else COVER_PX / 2,
            Modifier.align(Alignment.TopStart).offset(place.x, place.y).size(place.size, place.height ?: place.size).rotate(place.lean)
                .shadow(MEMORY_SHADOW, shape)
                .then(if (place.edge) Modifier.border(SPOT_EDGE, Color.Black.copy(alpha = 0.25f), shape) else Modifier),
            shape, null)
    }
}

private val PLACE_BIG = 100.dp

/** Fades a picture into whatever is behind it: it shows where [mask] is solid and not where it's clear. */
private fun Modifier.fadeIn(mask: Brush): Modifier =
    graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(mask, blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        }

// Stories (132 × 236): a hand of three fanned from the foot; three stepping down the card.
private val STORY_FAN = listOf(Place(1, 8.dp, 62.dp, 62.dp, -16f), Place(2, 62.dp, 62.dp, 62.dp, 16f), Place(0, 33.dp, 46.dp, 66.dp))
private val STORY_CASCADE = listOf(Place(2, 10.dp, 26.dp, 58.dp), Place(1, 38.dp, 56.dp, 58.dp), Place(0, 64.dp, 88.dp, 58.dp))
/** Stories' Top one: the most played fills the top of the card and fades into it. */
private val STORY_BLEED = 150.dp
private val STORY_BLEED_FADE = 92.dp

// Spotlight (262 × 360): a bento of tiles; one giant circle off the corner; an arc of three; an orbit.
private val SPOT_BENTO = listOf(Place(0, 22.dp, 34.dp, 140.dp), Place(1, 170.dp, 34.dp, 66.dp), Place(2, 170.dp, 108.dp, 66.dp))
private val SPOT_GIANT = listOf(Place(0, 70.dp, (-40).dp, 250.dp))
private val SPOT_ARC = listOf(Place(1, 14.dp, 96.dp, 88.dp), Place(2, 160.dp, 96.dp, 88.dp), Place(0, 76.dp, 48.dp, 110.dp, edge = true))
private val SPOT_ORBIT = listOf(Place(0, 71.dp, 54.dp, 120.dp), Place(1, 172.dp, 24.dp, 52.dp, edge = true),
    Place(2, 14.dp, 128.dp, 48.dp, edge = true), Place(3, 180.dp, 168.dp, 40.dp, edge = true))
private val SPOT_RING = Place(0, 31.dp, 14.dp, 200.dp)
private val SPOT_TILE_CORNER = 16.dp

// Wide (300 × 180): a loose pile; a strip of four along the top; a record shelf, one cover facing and the rest spines.
// Clear of the words at a larger text size too: nothing below 92 dp.
private val WIDE_PILE = listOf(Place(1, 156.dp, 38.dp, 52.dp, 6f), Place(0, 190.dp, 10.dp, 80.dp, -6f), Place(2, 240.dp, 46.dp, 44.dp, 9f))
private val WIDE_STRIP = (0..3).map { Place(it, 84.dp + 52.dp * it, 16.dp, 48.dp) }
private val WIDE_SHELF = listOf(Place(0, 108.dp, 16.dp, 72.dp)) + (0..7).map { Place(1 + it % 3, 186.dp + 13.dp * it, 16.dp, 10.dp, height = 72.dp) }
private val WIDE_SPINE_CORNER = 2.dp
/** Wide's Top one: the most played fills the card's right side and fades in from the left. */
private val WIDE_BLEED = 180.dp
private val WIDE_BLEED_FADE = 130.dp

/**
 * Spotlight (the owner, 27 Nov, in place of Prints: "sleek"): a big card at a time, the next peeking in. Its top
 * artists or covers as circles of three sizes, the most played biggest; its date huge and faint behind them; at its
 * foot what it is, its name, and who's on it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpotlightCard(list: TimeCardList, onPlay: () -> Unit, onOpen: () -> Unit) {
    val words = OnThisDay.words(list)
    val seen = LocalMemorySeen.current
    val new = OnThisDay.isNew(list, seen)
    val (light, dark) = timeListColours(list.kind)
    val shape = RoundedCornerShape(SPOT_CORNER)
    val pictures = OnThisDay.pictures(list, LocalMemoryArtists.current).ids.take(4)
    Box(
        Modifier.size(SPOT_WIDTH, SPOT_HEIGHT)
            .clip(shape)
            .then(if (new) Modifier.border(MEMORY_RING, MEMORY_ACCENT, shape) else Modifier)
            .memoryTap(words.title, onPlay, onOpen)
            .graphicsLayer {}
            .background(Brush.linearGradient(listOf(MEMORY_FOOT, dark, light)))
            .testTag("onThisDayCard"),
    ) {
        Text(
            OnThisDay.backdrop(list), fontSize = SPOT_BACKDROP_SIZE, fontWeight = FontWeight.Black, letterSpacing = (-8).sp, lineHeight = SPOT_BACKDROP_SIZE,
            color = Color.White.copy(alpha = 0.07f), maxLines = 1, softWrap = false,
            modifier = Modifier.align(Alignment.TopEnd).offset(x = Space.Small, y = -Space.Large),
        )
        // Its own shapes on every layout (the owner, 29 Nov): bubbles, a bento of tiles, one giant circle off the
        // corner, an arc, or an orbit round the most played.
        when (LocalMemoryPicture.current) {
            MemoryPicture.COLLAGE -> Placed(pictures, SPOT_CIRCLES, CircleShape)
            MemoryPicture.GRID -> Placed(pictures, SPOT_BENTO, RoundedCornerShape(SPOT_TILE_CORNER))
            MemoryPicture.ONE -> Placed(pictures, SPOT_GIANT, CircleShape)
            MemoryPicture.FAN -> Placed(pictures, SPOT_ARC, CircleShape)
            MemoryPicture.OWN -> {
                Box(Modifier.align(Alignment.TopStart).offset(SPOT_RING.x, SPOT_RING.y).size(SPOT_RING.size)
                    .border(SPOT_RING_WIDTH, Color.White.copy(alpha = 0.22f), CircleShape))
                Placed(pictures, SPOT_ORBIT, CircleShape)
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).size(SPOT_WIDTH, SPOT_FADE)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)))))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            Text(OnThisDay.spotlightKicker(list, seen), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                color = if (new) MEMORY_ACCENT else Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("onThisDayKicker"))
            Text(words.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("onThisDayTitle"))
            Text(OnThisDay.spotlightLine(list), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f), maxLines = 2,
                overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Spotlight's bubbles: the most played biggest, then two smaller. */
private val SPOT_CIRCLES = listOf(Place(0, 22.dp, 34.dp, 150.dp), Place(1, 150.dp, 108.dp, 92.dp, edge = true), Place(2, 96.dp, 168.dp, 60.dp, edge = true))
private val SPOT_RING_WIDTH = 1.5.dp

/** Wide: a wide card, its covers fanned at the right, the date at the top left, words and Play at its foot. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WideCard(list: TimeCardList, onPlay: () -> Unit, onOpen: () -> Unit) {
    val words = OnThisDay.words(list)
    val (light, dark) = timeListColours(list.kind)
    val shape = RoundedCornerShape(WIDE_CORNER)
    val new = OnThisDay.isNew(list, LocalMemorySeen.current)
    Box(
        Modifier.size(WIDE_WIDTH, WIDE_HEIGHT)
            .clip(shape)
            .then(if (new) Modifier.border(MEMORY_RING, MEMORY_ACCENT, shape) else Modifier)
            .memoryTap(words.title, onPlay, onOpen)
            .graphicsLayer {}
            .background(Brush.radialGradient(listOf(light, dark, MEMORY_FOOT), center = androidx.compose.ui.geometry.Offset(Float.POSITIVE_INFINITY, 0f), radius = 900f))
            .testTag("onThisDayCard"),
    ) {
        // Its own way on every layout (the owner, 29 Nov: "collage and fan on wide look the same"): a loose pile, a
        // strip along the top, the most played filling the right side, the fan, or a record shelf.
        val pictures = OnThisDay.pictures(list, LocalMemoryArtists.current)
        val covers = pictures.ids.take(4)
        val shape = pictureShape(pictures.round)
        val draw = LocalCoverDraw.current
        when (LocalMemoryPicture.current) {
            MemoryPicture.COLLAGE -> Placed(covers, WIDE_PILE, shape)
            MemoryPicture.GRID -> Placed(covers, WIDE_STRIP, shape)
            MemoryPicture.ONE -> covers.firstOrNull()?.let { top ->
                draw(top, COVER_PX, Modifier.align(Alignment.TopEnd).size(WIDE_BLEED).fadeIn(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), endX = with(LocalDensity.current) { WIDE_BLEED_FADE.toPx() })), RectangleShape, null)
            }
            MemoryPicture.FAN -> covers.take(3).let { fan ->
                fan.forEachIndexed { n, cover ->
                    val fromRight = (fan.size - 1 - n)
                    draw(cover, COVER_PX / 2,
                        Modifier.align(Alignment.TopEnd).padding(top = Space.Page, end = Space.Page).offset(x = -WIDE_FAN_STEP * fromRight)
                            .size(WIDE_COVER).rotate(WIDE_LEANS[(n + 3 - fan.size) % 3]).shadow(MEMORY_SHADOW, shape),
                        shape, null)
                }
            }
            // The facing cover square, the spines thin: records, whoever's on them.
            MemoryPicture.OWN -> {
                Placed(covers, WIDE_SHELF.drop(1), RoundedCornerShape(WIDE_SPINE_CORNER))
                Placed(covers, WIDE_SHELF.take(1), RoundedCornerShape(MEMORY_COVER_CORNER))
            }
        }
        // The date on a small chip: "27 NOV", "NOV 2025", "2025".
        Text(
            list.tag.replace(' ', '\n'), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = Color.White,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 14.sp,
            modifier = Modifier.align(Alignment.TopStart).padding(Space.Page).clip(RoundedCornerShape(MEMORY_COVER_CORNER))
                .background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = Space.Small, vertical = Space.Tight),
        )
        Box(Modifier.align(Alignment.BottomCenter).size(WIDE_WIDTH, WIDE_FADE)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)))))
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(Space.Page), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
            Column(Modifier.weight(1f)) {
                Text(words.kicker, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = Color.White.copy(alpha = 0.8f), maxLines = 1)
                Text(words.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("onThisDayTitle"))
                Text(words.line, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            RoundPlayButton(false, "Play ${words.title}", WIDE_PLAY, WIDE_PLAY_ICON, Modifier.testTag("onThisDayPlay"), onClick = onPlay)
        }
    }
}

/** The amber NEW on the day's card. */
@Composable
private fun NewTag(modifier: Modifier = Modifier) {
    Text(
        "NEW", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = MEMORY_ON_ACCENT, letterSpacing = 1.sp,
        modifier = modifier.clip(RoundedCornerShape(MEMORY_CORNER)).background(MEMORY_ACCENT)
            .padding(horizontal = Space.Small, vertical = Space.Tight).testTag("onThisDayNew"),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MemoryCard(list: TimeCardList, onPlay: () -> Unit, onOpen: () -> Unit) {
    val words = OnThisDay.words(list)
    val (light, dark) = timeListColours(list.kind)
    val shape = RoundedCornerShape(MEMORY_CORNER)
    val new = OnThisDay.isNew(list, LocalMemorySeen.current)
    Box(
        Modifier.size(MEMORY_WIDTH, MEMORY_HEIGHT)
            .clip(shape)
            .then(if (new) Modifier.border(MEMORY_RING, MEMORY_ACCENT, shape) else Modifier)
            .memoryTap(words.title, onPlay, onOpen)
            // Its own layer: the collage is drawn once and kept while the row scrolls.
            .graphicsLayer {}
            .background(Brush.verticalGradient(listOf(light, dark, MEMORY_FOOT)))
            .testTag("onThisDayCard"),
    ) {
        // Collage and Grid as they were; Top one fills the card's top, Fan is a hand of three, its own a cascade.
        val pictures = OnThisDay.pictures(list, LocalMemoryArtists.current)
        when (LocalMemoryPicture.current) {
            MemoryPicture.COLLAGE, MemoryPicture.GRID -> Collage(list, Modifier.align(Alignment.TopCenter).padding(top = Space.Large).size(MEMORY_COLLAGE), MEMORY_COLLAGE)
            MemoryPicture.ONE -> pictures.ids.firstOrNull()?.let { top ->
                val px = with(LocalDensity.current) { (STORY_BLEED - STORY_BLEED_FADE).toPx() to STORY_BLEED.toPx() }
                LocalCoverDraw.current(top, COVER_PX, Modifier.align(Alignment.TopCenter).size(MEMORY_WIDTH, STORY_BLEED)
                    .fadeIn(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = px.first, endY = px.second)), RectangleShape, null)
            }
            MemoryPicture.FAN -> Placed(pictures.ids, STORY_FAN, pictureShape(pictures.round))
            MemoryPicture.OWN -> Placed(pictures.ids, STORY_CASCADE, pictureShape(pictures.round))
        }
        if (new) NewTag(Modifier.align(Alignment.TopStart).padding(Space.Medium))
        // The words on a dark fade at the foot, so they read on any covers.
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().size(MEMORY_WIDTH, MEMORY_FADE)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)))))
        Column(Modifier.align(Alignment.BottomStart).padding(Space.Medium), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            Text(words.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 2,
                overflow = TextOverflow.Ellipsis, lineHeight = 20.sp, modifier = Modifier.testTag("onThisDayTitle"))
            Text(words.line, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * A memory's tap: it opens its list and plays when held, or the other way round with Play on tap on (the owner, 27 Nov).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.memoryTap(title: String, onPlay: () -> Unit, onOpen: () -> Unit): Modifier =
    if (LocalTapPlays.current) combinedClickable(onClickLabel = "Play $title", onClick = onPlay, onLongClickLabel = "Open $title", onLongClick = onOpen)
    else combinedClickable(onClickLabel = "Open $title", onClick = onOpen, onLongClickLabel = "Play $title", onLongClick = onPlay)

/**
 * Stories' Collage and Grid: a year's top four two by two, a day's or a month's scattered at small angles (all two
 * by two as a Grid); one cover alone sits big. Drawn through [LocalCoverDraw], small ones the phone already has.
 */
@Composable
private fun Collage(list: TimeCardList, modifier: Modifier, size: androidx.compose.ui.unit.Dp) {
    val pictures = OnThisDay.pictures(list, LocalMemoryArtists.current)
    val layout = LocalMemoryPicture.current
    val covers = pictures.ids.take(4)
    val shape = pictureShape(pictures.round)
    val draw = LocalCoverDraw.current
    Box(modifier) {
        when {
            covers.isEmpty() -> Unit
            covers.size == 1 -> draw(covers[0], COVER_PX, Modifier.align(Alignment.Center).size(size * 0.86f).shadow(MEMORY_SHADOW, shape), shape, null)
            // Four two by two: in a grid, round ones each in its corner.
            layout == MemoryPicture.GRID && covers.size == 4 && pictures.round -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
                for (row in 0..1) Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Space.Tight)) {
                    for (col in 0..1) draw(covers[row * 2 + col], COVER_PX / 2, Modifier.weight(1f).fillMaxSize().shadow(MEMORY_SHADOW, shape), shape, null)
                }
            }
            // Artists are round: scattered in a collage, never squared up.
            !pictures.round && covers.size == 4 && (layout == MemoryPicture.GRID || list.kind == TimeListKind.LAST_YEAR.id) -> Column(Modifier.fillMaxSize().shadow(MEMORY_SHADOW, RoundedCornerShape(MEMORY_COVER_CORNER)).clip(RoundedCornerShape(MEMORY_COVER_CORNER))) {
                for (row in 0..1) Row(Modifier.weight(1f)) {
                    for (col in 0..1) draw(covers[row * 2 + col], COVER_PX / 2, Modifier.weight(1f).fillMaxSize(), RectangleShape, null)
                }
            }
            else -> covers.forEachIndexed { i, cover -> Scattered(cover, i, covers.size, size, shape) }
        }
    }
}

/** One cover of a scattered collage: where it sits and how it leans, the same every time. */
@Composable
private fun BoxScope.Scattered(cover: String, i: Int, of: Int, collage: androidx.compose.ui.unit.Dp, shape: androidx.compose.ui.graphics.Shape) {
    val spot = SCATTER[of.coerceIn(2, 4) - 2][i]
    val size = collage * spot.size
    LocalCoverDraw.current(
        cover, COVER_PX / 2,
        Modifier.align(Alignment.TopStart).offset(collage * spot.x, collage * spot.y).size(size).rotate(spot.lean)
            .shadow(MEMORY_SHADOW, shape),
        shape, null,
    )
}

/** Where a scattered cover sits, as shares of the collage, its size as a share, and its lean in degrees. */
private data class Spot(val x: Float, val y: Float, val size: Float, val lean: Float)

/** For two, three and four covers. */
private val SCATTER = listOf(
    listOf(Spot(0.02f, 0.08f, 0.6f, -8f), Spot(0.38f, 0.3f, 0.6f, 6f)),
    listOf(Spot(0.0f, 0.04f, 0.55f, -8f), Spot(0.45f, 0.0f, 0.53f, 7f), Spot(0.2f, 0.45f, 0.54f, 3f)),
    listOf(Spot(0.0f, 0.04f, 0.52f, -8f), Spot(0.46f, 0.0f, 0.5f, 7f), Spot(0.04f, 0.5f, 0.48f, 5f), Spot(0.48f, 0.47f, 0.47f, -4f)),
)

private val MEMORY_WIDTH = 132.dp
private val MEMORY_HEIGHT = 236.dp
private val MEMORY_COLLAGE = 112.dp
private val MEMORY_FADE = 110.dp
private val MEMORY_CORNER = 18.dp
private val MEMORY_COVER_CORNER = 6.dp
private val MEMORY_RING = 2.dp
private val MEMORY_SHADOW = 8.dp
private const val COVER_PX = 300
private val SPOT_WIDTH = 262.dp
private val SPOT_HEIGHT = 360.dp
private val SPOT_CORNER = 22.dp
private val SPOT_FADE = 150.dp
private val SPOT_EDGE = 3.dp
private val SPOT_BACKDROP_SIZE = 190.sp
private val WIDE_WIDTH = 300.dp
private val WIDE_HEIGHT = 180.dp
private val WIDE_CORNER = 16.dp
private val WIDE_COVER = 84.dp
private val WIDE_FAN_STEP = 28.dp
private val WIDE_LEANS = listOf(-12f, -2f, 9f)
private val WIDE_FADE = 96.dp
private val WIDE_PLAY = 44.dp
private val WIDE_PLAY_ICON = 22.dp
/** Under the card's colours: near black, as Your listening's card is dark in both themes. */
private val MEMORY_FOOT = Color(0xFF141012)
/** The accent on it: Siansa's amber, in both themes, as the card is dark in both. */
private val MEMORY_ACCENT = Color(0xFFFFB547)
private val MEMORY_ON_ACCENT = Color(0xFF1A1206)
