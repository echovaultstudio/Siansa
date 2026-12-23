package app.siansa.ui

import app.siansa.net.beatsScrobbleReady
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.drawBehind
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
 * Home's On this day: a row of tall
 * memory cards, each a collage of its covers, from the look back lists Your listening's card already keeps. A tap
 * opens its list, as Your listening's Look back does; held, it plays. The day's card is new each
 * morning: it has a ring.
 */
object OnThisDay {
    /**
     * The kinds it shows, in its order: the day first, as it's the one that's new every morning; then this month a
     * year ago, last month's recap and last year.
     */
    val KINDS = listOf(TimeListKind.DAY, TimeListKind.YEAR_AGO, TimeListKind.LAST_MONTH, TimeListKind.LAST_YEAR)

    /** What each card is called in the cog, where it's shown or hidden. */
    fun label(kind: TimeListKind): String = when (kind) {
        TimeListKind.DAY -> "A year ago today"
        TimeListKind.YEAR_AGO -> "This month last year"
        TimeListKind.LAST_MONTH -> "Last month"
        else -> "Last year"
    }

    /** The cards hidden in the cog, as saved ("day,last_month"); a kind it doesn't show is dropped. */
    fun hidden(saved: String?): Set<String> = saved.orEmpty().split(',').map { it.trim() }.filter { id -> KINDS.any { it.id == id } }.toSet()

    /** [hidden] with [kind] shown or not; the last card shown stays (hide the row itself with its eye). */
    fun withShown(hidden: Set<String>, kind: TimeListKind, shown: Boolean): Set<String> {
        val next = if (shown) hidden - kind.id else hidden + kind.id
        return if (KINDS.all { it.id in next }) hidden else next
    }

    /**
     * Whether there's a history On this day looks back on: Siansa Beats' or Koito's. Last.fm's and the phone's own are too slow or too short for a year back.
     */
    fun hasHistory(s: app.siansa.data.AppSettings): Boolean =
        s.beatsScrobbleReady || (s.listenBrainzReady && !app.siansa.net.ListenBrainzApi.apiRoot(s.listenBrainzUrl).contains("api.listenbrainz.org"))

    /** What its cog says when there's no such history. */
    const val NEEDS = "On this day needs Siansa Beats or Koito for your play history. Turn on Scrobble to Siansa Beats under Scrobbling & history."

    /**
     * [card]'s lists On this day shows, in [KINDS]' order, without those [hidden] in its cog; none without a card, or
     * without a [history] to look back on.
     */
    fun lists(card: TimeCard?, history: Boolean = true, hidden: Set<String> = emptySet()): List<TimeCardList> {
        if (!history) return emptyList()
        val lists = card?.lists.orEmpty()
        return KINDS.filter { it.id !in hidden }.mapNotNull { kind -> lists.firstOrNull { it.kind == kind.id } }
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
        // Last month's recap: its month under it, short so it fits a tall card in large text ("Nov 2026").
        TimeListKind.LAST_MONTH.id -> Words("Last month", list.line.split(' ').let { p -> if (p.size == 2) "${p[0].take(3)} ${p[1]}" else list.line }, "LAST MONTH")
        else -> Words(list.title, songCount(list.songIds.size), "LAST YEAR")
    }

    /**
     * What [list]'s card pictures: its artists' pictures when [artists] and it has artists in the library, else its album covers.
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

    /**
     * What [list]'s card shows for [of]: its covers, its artists when it has them in the library (else its covers),
     * or with Colour no pictures at all.
     */
    fun shown(list: TimeCardList, of: MemoryOf): Pictures =
        if (of == MemoryOf.COLOUR) Pictures(emptyList(), round = false) else pictures(list, artists = of == MemoryOf.ARTISTS)

    /** A kicker with the card's mood after it, when it's coloured by mood: "1 YEAR AGO · RELAXED". */
    fun withMood(kicker: String, mood: String?, moodFirst: Boolean = false): String = when {
        mood == null -> kicker
        // On a Wide card, short of room at a larger text size: the mood first, so it's what stays.
        moodFirst -> "${mood.uppercase()} · $kicker"
        else -> "$kicker · ${mood.uppercase()}"
    }

    /** The day's card: new each morning, so it has a ring. */
    fun isNew(list: TimeCardList, seen: Boolean = false): Boolean = list.kind == TimeListKind.DAY.id && !seen

    /**
     * Whether the day's card was opened or played today: [seenDay] is the day of the card last opened, [cardDay] the card's own; a new card is new again.
     */
    fun seen(seenDay: String?, cardDay: String?): Boolean = cardDay != null && seenDay == cardDay
}

/**
 * The row: its title, then the cards side by side in its [style]. Nothing without a list. [of] says whose pictures,
 * [picture] how they sit, [mood] colours each card by how its songs sound, [playButton] shows Wide's Play, [title]
 * the row's own title.
 */
@Composable
fun OnThisDayRow(
    lists: List<TimeCardList>,
    onPlay: (TimeCardList) -> Unit,
    onOpen: (TimeCardList) -> Unit,
    style: MemoryStyle = MemoryStyle.STORIES,
    of: MemoryOf = MemoryOf.ALBUMS,
    picture: MemoryPicture = MemoryPicture.PHOTO,
    // The day's card was opened or played: no NEW, no ring.
    seen: Boolean = false,
    mood: Boolean = false,
    playButton: Boolean = true,
    // Its title, "On this day": off leaves only the gap above the row, as every other row's.
    title: Boolean = true,
) {
    if (lists.isEmpty()) return
    androidx.compose.runtime.CompositionLocalProvider(LocalMemoryLook provides MemoryLook(of, picture, seen, mood, playButton), LocalSectionTitleShown provides title) {
    Column(Modifier.fillMaxWidth().testTag("onThisDay")) {
        SectionTitle("On this day")
        LazyRow(
            Modifier.keepTallest(lists.size, style),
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

/** How the row's cards look, as its cog says. */
private data class MemoryLook(val of: MemoryOf = MemoryOf.ALBUMS, val picture: MemoryPicture = MemoryPicture.PHOTO, val seen: Boolean = false,
    val mood: Boolean = false, val playButton: Boolean = true)

private val LocalMemoryLook = androidx.compose.runtime.staticCompositionLocalOf { MemoryLook() }

/**
 * A list's mood colours, for Colour by mood: read from its songs' sound and kept on the phone ([rememberMoodPaint]).
 * Screenshot scenes give their own.
 */
val LocalMemoryMoodPaint = androidx.compose.runtime.staticCompositionLocalOf<@Composable (TimeCardList) -> PicturePaint?> { { rememberMoodPaint(it.songIds) } }

/**
 * A card's colours and its mood's name. By mood from how
 * its songs sound, when that's known; else the colours of its kind, and no name. [glow] is a second bright colour, for
 * a card that's colour alone.
 */
private data class MemoryColours(val light: Color, val dark: Color, val glow: Color, val mood: String?)

@Composable
private fun memoryColours(list: TimeCardList): Triple<Color, Color, String?> = memoryPaint(list).let { Triple(it.light, it.dark, it.mood) }

@Composable
private fun memoryPaint(list: TimeCardList): MemoryColours {
    val paint = if (LocalMemoryLook.current.mood) LocalMemoryMoodPaint.current(list) else null
    val (light, dark) = timeListColours(list.kind)
    // Without a mood, the glow is the card's own colour a step round the wheel, so it isn't flat.
    return if (paint == null) MemoryColours(light, dark, hsl(light).let { (h, sat, l) -> hslColor(h + GLOW_TURN, sat, (l + 0.08f).coerceAtMost(0.75f)) }, null)
    else MemoryColours(paint.first, paint.deep, paint.second, moodName(paint))
}

private const val GLOW_TURN = 38f

/**
 * The card's paint in a strength being tried ([CardTrial]), null for the cards as they are: its mood's colours when
 * it's coloured by mood, else its picture's, else its kind's.
 */
@Composable
private fun memoryTried(list: TimeCardList, face: OnThisDay.Pictures): CardPaint? {
    if (!CardTrial.on) return null
    val own = memoryPaint(list)
    val top = face.ids.firstOrNull()
    return when {
        own.mood != null -> trialPaint(own.light, own.glow, glass = true)
        top != null -> trialPaint(rememberHeaderTint(top, "memory-tried"), glass = true)
        else -> trialPaint(own.light)
    }
}

/**
 * Colour alone: over the card's
 * own gradient, a soft light of its colour from the top left and of its second colour from the right.
 */
@Composable
private fun BoxScope.ColourGlow(list: TimeCardList) {
    val c = memoryPaint(list)
    Box(Modifier.matchParentSize().testTag("onThisDayGlow").drawBehind {
        val reach = maxOf(size.width, size.height)
        drawRect(Brush.radialGradient(listOf(c.light.copy(alpha = 0.9f), Color.Transparent), center = androidx.compose.ui.geometry.Offset(size.width * 0.12f, size.height * 0.08f), radius = reach * 0.75f))
        drawRect(Brush.radialGradient(listOf(c.glow.copy(alpha = 0.8f), Color.Transparent), center = androidx.compose.ui.geometry.Offset(size.width * 0.95f, size.height * 0.4f), radius = reach * 0.6f))
    })
}

/** A picture's shape: an artist's is round, an album's a rounded square. */
private fun pictureShape(round: Boolean): androidx.compose.ui.graphics.Shape =
    if (round) androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(MEMORY_COVER_CORNER)

/**
 * On this day's styles, picked under its cog: Stories, tall cards;
 * Spotlight, big cards; Wide, one wide card at a time.
 */
enum class MemoryStyle(val id: String, val label: String, val blurb: String) {
    STORIES("stories", "Stories", "Tall cards, side by side"),
    SPOTLIGHT("spotlight", "Spotlight", "Big cards, one at a time"),
    WIDE("wide", "Wide", "Wide cards, one at a time");

    companion object {
        // Prints, which Spotlight took the place of, is Spotlight.
        fun of(id: String?): MemoryStyle = if (id == "prints") SPOTLIGHT else entries.firstOrNull { it.id == id } ?: STORIES
    }
}

/**
 * How a card's pictures sit: [PHOTO], the most played alone, fading into the card; [COLLAGE], several, each style
 * its own way (Stories scattered, Spotlight as bubbles, Wide fanned).
 */
enum class MemoryPicture(val id: String, val label: String) {
    PHOTO("photo", "Photo"),
    COLLAGE("collage", "Collage");

    companion object {
        // The five there were for a day: Top one is Photo, the others a collage.
        fun of(id: String?): MemoryPicture = when (id) {
            "collage", "grid", "fan", "own" -> COLLAGE
            else -> PHOTO
        }
    }
}

/** What a card shows: its album covers, its artists, or its colour alone, a gradient of its mood or its kind. */
enum class MemoryOf(val id: String, val label: String) {
    ALBUMS("albums", "Albums"),
    ARTISTS("artists", "Artists"),
    COLOUR("colour", "Colour");

    companion object {
        // Both, there for an afternoon (the artists with a cover tile), is Artists.
        fun of(id: String?): MemoryOf = if (id == "both") ARTISTS else entries.firstOrNull { it.id == id } ?: ALBUMS
    }
}

/**
 * Where one picture of a collage sits on its card, from the card's top left: which picture ([pic], 0 the most played),
 * its size, and whether it has a dark edge to stand off its neighbour. Drawn in the list's order, the last on top.
 */
private data class Place(val pic: Int, val x: androidx.compose.ui.unit.Dp, val y: androidx.compose.ui.unit.Dp, val size: androidx.compose.ui.unit.Dp, val edge: Boolean = false)

/** Draws [ids] at their [places] in [shape]; a place without a picture is left out. */
@Composable
private fun BoxScope.Placed(ids: List<String>, places: List<Place>, shape: androidx.compose.ui.graphics.Shape) {
    val draw = LocalCoverDraw.current
    places.forEach { place ->
        val id = ids.getOrNull(place.pic) ?: return@forEach
        draw(id, if (place.size >= PLACE_BIG) COVER_PX else COVER_PX / 2,
            Modifier.align(Alignment.TopStart).offset(place.x, place.y).size(place.size)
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

/**
 * Photo: the most played picture across the card's top, [height] tall, whole at first and fading into the card from
 * [solid] of the way down.
 */
@Composable
private fun BoxScope.PhotoDown(id: String, width: androidx.compose.ui.unit.Dp, height: androidx.compose.ui.unit.Dp, solid: Float) {
    val px = with(LocalDensity.current) { height.toPx() }
    LocalCoverDraw.current(id, COVER_PX * 2, Modifier.align(Alignment.TopCenter).size(width, height)
        .then(if (CardTrial.on) Modifier.heroFade() else Modifier.fadeIn(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = px * solid, endY = px))), RectangleShape, null)
}

/** Stories' Photo: 170 of the card's 236 dp, whole for the first two fifths. */
private val STORY_PHOTO = 170.dp
/** Spotlight's Photo: 250 of the card's 360 dp. */
private val SPOT_PHOTO = 250.dp
private const val PHOTO_SOLID = 0.4f
/** Wide's Photo: the card's right 210 dp, fading in from the left. */
private val WIDE_PHOTO = 210.dp
private const val WIDE_PHOTO_SOLID = 0.6f
/** The hero's fade from the left: the picture whole at the card's right edge. */
private val HERO_FADE_ACROSS = Brush.horizontalGradient(*HERO_FADE_SHARES.reversed().map { (at, left) -> 1f - at to Color.Black.copy(alpha = left) }.toTypedArray())

/**
 * Spotlight: a big card at a time, the next peeking in. As a Photo,
 * the most played fills its top and fades into it (of the giant circle); as a Collage, bubbles of three sizes with its date huge and faint behind them. At its foot
 * what it is, its name, and who's on it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpotlightCard(list: TimeCardList, onPlay: () -> Unit, onOpen: () -> Unit) {
    val words = OnThisDay.words(list)
    val look = LocalMemoryLook.current
    val new = OnThisDay.isNew(list, look.seen)
    val (light, dark, moodName) = memoryColours(list)
    val shape = RoundedCornerShape(SPOT_CORNER)
    val face = OnThisDay.shown(list, look.of)
    val tried = memoryTried(list, face)
    Box(
        Modifier.size(SPOT_WIDTH, SPOT_HEIGHT)
            .clip(shape)
            .then(if (new) Modifier.border(MEMORY_RING, MEMORY_ACCENT, shape) else Modifier)
            .memoryTap(words.title, onPlay, onOpen)
            .graphicsLayer {}
            .then(if (tried != null) Modifier.cardFill(tried, shape) else Modifier.background(Brush.linearGradient(listOf(MEMORY_FOOT, dark, light))))
            .testTag("onThisDayCard"),
    ) {
        if (tried?.glass == true) GlassBackdrop(face.ids.firstOrNull())
        if (look.of == MemoryOf.COLOUR && tried == null) ColourGlow(list)
        val top = face.ids.firstOrNull()
        if ((look.picture == MemoryPicture.PHOTO || tried != null) && top != null) PhotoDown(top, SPOT_WIDTH, SPOT_PHOTO, PHOTO_SOLID)
        else {
            Text(
                OnThisDay.backdrop(list), fontSize = SPOT_BACKDROP_SIZE, fontWeight = FontWeight.Black, letterSpacing = (-8).sp, lineHeight = SPOT_BACKDROP_SIZE,
                color = Color.White.copy(alpha = 0.07f), maxLines = 1, softWrap = false,
                modifier = Modifier.align(Alignment.TopEnd).offset(x = Space.Small, y = -Space.Large),
            )
            Placed(face.ids, SPOT_CIRCLES, CircleShape)
        }
        if (tried == null) Box(Modifier.align(Alignment.BottomCenter).size(SPOT_WIDTH, SPOT_FADE)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)))))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(Space.Page), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            Text(OnThisDay.withMood(OnThisDay.spotlightKicker(list, look.seen), moodName), style = TextStyles.Small.medium, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                color = if (new) MEMORY_ACCENT else Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("onThisDayKicker"))
            Text(words.title, style = TextStyles.Headline, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("onThisDayTitle"))
            Text(OnThisDay.spotlightLine(list), style = TextStyles.Detail, color = Color.White.copy(alpha = 0.75f), maxLines = 2,
                overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Spotlight's bubbles: the most played biggest, then two smaller. */
private val SPOT_CIRCLES = listOf(Place(0, 22.dp, 34.dp, 150.dp), Place(1, 150.dp, 108.dp, 92.dp, edge = true), Place(2, 96.dp, 168.dp, 60.dp, edge = true))

/**
 * Wide: a wide card, the date at the top left, words at its foot and Play beside them (unless the cog hides it).
 * As a Photo, the most played fills its right side and fades in; as a Collage, three fanned there.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WideCard(list: TimeCardList, onPlay: () -> Unit, onOpen: () -> Unit) {
    val words = OnThisDay.words(list)
    val look = LocalMemoryLook.current
    val (light, dark, moodName) = memoryColours(list)
    val shape = RoundedCornerShape(WIDE_CORNER)
    val new = OnThisDay.isNew(list, look.seen)
    val face = OnThisDay.shown(list, look.of)
    val tried = memoryTried(list, face)
    Box(
        Modifier.size(WIDE_WIDTH, WIDE_HEIGHT)
            .clip(shape)
            .then(if (new) Modifier.border(MEMORY_RING, MEMORY_ACCENT, shape) else Modifier)
            .memoryTap(words.title, onPlay, onOpen)
            .graphicsLayer {}
            .then(if (tried != null) Modifier.cardFill(tried, shape)
                else Modifier.background(Brush.radialGradient(listOf(light, dark, MEMORY_FOOT), center = androidx.compose.ui.geometry.Offset(Float.POSITIVE_INFINITY, 0f), radius = 900f)))
            .testTag("onThisDayCard"),
    ) {
        if (tried?.glass == true) GlassBackdrop(face.ids.firstOrNull())
        if (look.of == MemoryOf.COLOUR && tried == null) ColourGlow(list)
        val covers = face.ids.take(3)
        val pictureShape = pictureShape(face.round)
        val draw = LocalCoverDraw.current
        if (look.picture == MemoryPicture.PHOTO || tried != null) covers.firstOrNull()?.let { top ->
            val solid = with(LocalDensity.current) { WIDE_PHOTO.toPx() } * WIDE_PHOTO_SOLID
            draw(top, COVER_PX * 2, Modifier.align(Alignment.TopEnd).size(WIDE_PHOTO, WIDE_HEIGHT)
                .fadeIn(if (tried != null) HERO_FADE_ACROSS else Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), endX = solid)), RectangleShape, null)
        } else covers.forEachIndexed { n, cover ->
            // Fanned at the right, the last on top.
            val fromRight = (covers.size - 1 - n)
            draw(cover, COVER_PX / 2,
                Modifier.align(Alignment.TopEnd).padding(top = Space.Page, end = Space.Page).offset(x = -WIDE_FAN_STEP * fromRight)
                    .size(WIDE_COVER).rotate(WIDE_LEANS[(n + 3 - covers.size) % 3]).shadow(MEMORY_SHADOW, pictureShape),
                pictureShape, null)
        }
        // The date on a small chip: "27 NOV", "NOV 2025", "2025".
        Text(
            list.tag.replace(' ', '\n'), style = TextStyles.Small.medium, fontWeight = FontWeight.ExtraBold, color = Color.White,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 14.sp,
            modifier = Modifier.align(Alignment.TopStart).padding(Space.Page).clip(RoundedCornerShape(MEMORY_COVER_CORNER))
                .background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = Space.Small, vertical = Space.Tight),
        )
        if (tried == null) Box(Modifier.align(Alignment.BottomCenter).size(WIDE_WIDTH, WIDE_FADE)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)))))
        // In a strength being tried the words stand on the card's own colour, not on black.
        val foot = if (tried != null) Modifier.trialFoot(tried.base, tried.base, Space.Page, WIDE_HEIGHT) else Modifier
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().then(foot).padding(Space.Page), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
            Column(Modifier.weight(1f)) {
                Text(OnThisDay.withMood(words.kicker, moodName, moodFirst = true), style = TextStyles.Small.medium, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = Color.White.copy(alpha = 0.8f), maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("onThisDayKicker"))
                Text(words.title, style = TextStyles.Heading, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("onThisDayTitle"))
                Text(words.line, style = TextStyles.Small.medium, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (look.playButton) RoundPlayButton(false, "Play ${words.title}", WIDE_PLAY, WIDE_PLAY_ICON, Modifier.testTag("onThisDayPlay"), onClick = onPlay)
        }
    }
}

/** The amber NEW on the day's card. */
@Composable
private fun NewTag(modifier: Modifier = Modifier) {
    Text(
        "NEW", style = TextStyles.Small.medium, fontWeight = FontWeight.ExtraBold, color = MEMORY_ON_ACCENT, letterSpacing = 1.sp,
        modifier = modifier.clip(RoundedCornerShape(MEMORY_CORNER)).background(MEMORY_ACCENT)
            .padding(horizontal = Space.Small, vertical = Space.Tight).testTag("onThisDayNew"),
    )
}

/** Stories: a tall card. As a Photo, the most played fills its top and fades into it; as a Collage, covers scattered. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MemoryCard(list: TimeCardList, onPlay: () -> Unit, onOpen: () -> Unit) {
    val words = OnThisDay.words(list)
    val look = LocalMemoryLook.current
    val (light, dark, moodName) = memoryColours(list)
    val shape = RoundedCornerShape(MEMORY_CORNER)
    val new = OnThisDay.isNew(list, look.seen)
    val face = OnThisDay.shown(list, look.of)
    val tried = memoryTried(list, face)
    Box(
        Modifier.size(MEMORY_WIDTH, MEMORY_HEIGHT)
            .clip(shape)
            .then(if (new) Modifier.border(MEMORY_RING, MEMORY_ACCENT, shape) else Modifier)
            .memoryTap(words.title, onPlay, onOpen)
            // Its own layer: the pictures are drawn once and kept while the row scrolls.
            .graphicsLayer {}
            .then(if (tried != null) Modifier.cardFill(tried, shape) else Modifier.background(Brush.verticalGradient(listOf(light, dark, MEMORY_FOOT))))
            .testTag("onThisDayCard"),
    ) {
        if (tried?.glass == true) GlassBackdrop(face.ids.firstOrNull())
        if (look.of == MemoryOf.COLOUR && tried == null) ColourGlow(list)
        val top = face.ids.firstOrNull()
        if ((look.picture == MemoryPicture.PHOTO || tried != null) && top != null) PhotoDown(top, MEMORY_WIDTH, STORY_PHOTO, PHOTO_SOLID)
        else Collage(list, face, Modifier.align(Alignment.TopCenter).padding(top = Space.Large).size(MEMORY_COLLAGE), MEMORY_COLLAGE)
        if (new) NewTag(Modifier.align(Alignment.TopStart).padding(Space.Medium))
        // The words on a dark fade at the foot, so they read on any covers.
        if (tried == null) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().size(MEMORY_WIDTH, MEMORY_FADE)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)))))
        Column(Modifier.align(Alignment.BottomStart).padding(Space.Medium), verticalArrangement = Arrangement.spacedBy(Space.Tight)) {
            if (moodName != null) Text(moodName.uppercase(), style = TextStyles.Small.medium, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp,
                color = Color.White.copy(alpha = 0.85f), maxLines = 1, modifier = Modifier.testTag("onThisDayKicker"))
            Text(words.title, style = TextStyles.Heading, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 2,
                overflow = TextOverflow.Ellipsis, lineHeight = 20.sp, modifier = Modifier.testTag("onThisDayTitle"))
            Text(words.line, style = TextStyles.Small.medium, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * A memory's tap: it opens its list and plays when held, or the other way round with Play on tap on.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.memoryTap(title: String, onPlay: () -> Unit, onOpen: () -> Unit): Modifier =
    if (LocalTapPlays.current) holdClickable(onClickLabel = "Play $title", onClick = onPlay, onLongClickLabel = "Open $title", onLongClick = onOpen)
    else holdClickable(onClickLabel = "Open $title", onClick = onOpen, onLongClickLabel = "Play $title", onLongClick = onPlay)

/**
 * Stories' Collage: a year's top four covers two by two, a day's or a month's scattered at small angles; one alone
 * sits big. Drawn through [LocalCoverDraw], small ones the phone already has.
 */
@Composable
private fun Collage(list: TimeCardList, pictures: OnThisDay.Pictures, modifier: Modifier, size: androidx.compose.ui.unit.Dp) {
    val covers = pictures.ids.take(4)
    val shape = pictureShape(pictures.round)
    val draw = LocalCoverDraw.current
    Box(modifier) {
        when {
            covers.isEmpty() -> Unit
            covers.size == 1 -> draw(covers[0], COVER_PX, Modifier.align(Alignment.Center).size(size * 0.86f).shadow(MEMORY_SHADOW, shape), shape, null)
            // Artists are round: scattered, never squared up.
            !pictures.round && covers.size == 4 && list.kind == TimeListKind.LAST_YEAR.id -> Column(Modifier.fillMaxSize().shadow(MEMORY_SHADOW, RoundedCornerShape(MEMORY_COVER_CORNER)).clip(RoundedCornerShape(MEMORY_COVER_CORNER))) {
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
private val MEMORY_CORNER = Corner.Card
private val MEMORY_COVER_CORNER = Corner.Piece
private val MEMORY_RING = 2.dp
private val MEMORY_SHADOW = 8.dp
private const val COVER_PX = 300
private val SPOT_WIDTH = 262.dp
private val SPOT_HEIGHT = 360.dp
private val SPOT_CORNER = Corner.Card
private val SPOT_FADE = 150.dp
private val SPOT_EDGE = 3.dp
private val SPOT_BACKDROP_SIZE = 190.sp  // text: exact
private val WIDE_WIDTH = 300.dp
private val WIDE_HEIGHT = 180.dp
private val WIDE_CORNER = Corner.Card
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
