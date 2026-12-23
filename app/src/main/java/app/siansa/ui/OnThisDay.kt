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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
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
 * memory cards, each with its most played picture, from the look back lists Your listening's card already keeps. A tap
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
 * [playButton] shows Wide's Play, [title] the row's own title. Coloured as every row is ([cardPaint]); with Mood a card
 * says how its songs sound.
 */
@Composable
fun OnThisDayRow(
    lists: List<TimeCardList>,
    onPlay: (TimeCardList) -> Unit,
    onOpen: (TimeCardList) -> Unit,
    style: MemoryStyle = MemoryStyle.STORIES,
    of: MemoryOf = MemoryOf.ALBUMS,
    // The day's card was opened or played: no NEW, no ring.
    seen: Boolean = false,
    playButton: Boolean = true,
    // Its title, "On this day": off leaves only the gap above the row, as every other row's.
    title: Boolean = true,
) {
    if (lists.isEmpty()) return
    androidx.compose.runtime.CompositionLocalProvider(LocalMemoryLook provides MemoryLook(of, seen, playButton), LocalSectionTitleShown provides title) {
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
private data class MemoryLook(val of: MemoryOf = MemoryOf.ALBUMS, val seen: Boolean = false, val playButton: Boolean = true)

private val LocalMemoryLook = androidx.compose.runtime.staticCompositionLocalOf { MemoryLook() }

/** The mood a card says when its Colour is Mood: from how its songs sound, when that's known. */
@Composable
private fun moodOf(list: TimeCardList): String? =
    if (LocalPictureColours.current == app.siansa.data.PictureColours.MOOD) rememberMoodPaint(list.songIds)?.let(::moodName) else null

/** The card's paint, as every card's: its picture's colour, or its kind's when it has no picture. */
@Composable
private fun memoryCardPaint(list: TimeCardList, face: OnThisDay.Pictures): CardPaint =
    cardPaint(timeListColours(list.kind), face.ids.firstOrNull(), list.songIds)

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

/** Fades a picture into whatever is behind it: it shows where [mask] is solid and not where it's clear. */
private fun Modifier.fadeIn(mask: Brush): Modifier =
    graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(mask, blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        }

/**
 * The most played picture across the card's top, [height] tall, whole at first and fading into the card from
 * [solid] of the way down.
 */
@Composable
private fun BoxScope.PhotoDown(id: String, width: androidx.compose.ui.unit.Dp, height: androidx.compose.ui.unit.Dp) {
    LocalCoverDraw.current(id, COVER_PX * 2, Modifier.align(Alignment.TopCenter).size(width, height)
        .heroFade(), RectangleShape, null)
}

/** Stories' picture: 170 of the card's 236 dp. */
private val STORY_PHOTO = 170.dp
/** Spotlight's picture: 250 of the card's 360 dp. */
private val SPOT_PHOTO = 250.dp
/** Wide's picture: the card's right 210 dp, fading in from the left. */
private val WIDE_PHOTO = 210.dp
/** The hero's fade from the left: the picture whole at the card's right edge. */
private val HERO_FADE_ACROSS = Brush.horizontalGradient(*HERO_FADE_SHARES.reversed().map { (at, left) -> 1f - at to Color.Black.copy(alpha = left) }.toTypedArray())

/**
 * Spotlight: a big card at a time, the next peeking in. The most played picture fills its top and fades into it; without
 * one, its date stands there huge and faint. At its foot what it is, its name, and who's on it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpotlightCard(list: TimeCardList, onPlay: () -> Unit, onOpen: () -> Unit) {
    val words = OnThisDay.words(list)
    val look = LocalMemoryLook.current
    val new = OnThisDay.isNew(list, look.seen)
    val moodName = moodOf(list)
    val shape = RoundedCornerShape(SPOT_CORNER)
    val face = OnThisDay.shown(list, look.of)
    val paint = memoryCardPaint(list, face)
    Box(
        Modifier.size(SPOT_WIDTH, SPOT_HEIGHT)
            .clip(shape)
            .then(if (new) Modifier.border(MEMORY_RING, MEMORY_ACCENT, shape) else Modifier)
            .memoryTap(words.title, onPlay, onOpen)
            .graphicsLayer {}
            .cardFill(paint, shape)
            .testTag("onThisDayCard"),
    ) {
        val top = face.ids.firstOrNull()
        if (top != null) PhotoDown(top, SPOT_WIDTH, SPOT_PHOTO)
        else {
            Text(
                OnThisDay.backdrop(list), fontSize = SPOT_BACKDROP_SIZE, fontWeight = FontWeight.Black, letterSpacing = (-8).sp, lineHeight = SPOT_BACKDROP_SIZE,
                color = Color.White.copy(alpha = 0.07f), maxLines = 1, softWrap = false,
                modifier = Modifier.align(Alignment.TopEnd).offset(x = Space.Small, y = -Space.Large),
            )
        }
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

/**
 * Wide: a wide card, the date at the top left, words at its foot and Play beside them (unless the cog hides it).
 * The most played picture fills its right side and fades in.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WideCard(list: TimeCardList, onPlay: () -> Unit, onOpen: () -> Unit) {
    val words = OnThisDay.words(list)
    val look = LocalMemoryLook.current
    val moodName = moodOf(list)
    val shape = RoundedCornerShape(WIDE_CORNER)
    val new = OnThisDay.isNew(list, look.seen)
    val face = OnThisDay.shown(list, look.of)
    val paint = memoryCardPaint(list, face)
    Box(
        Modifier.size(WIDE_WIDTH, WIDE_HEIGHT)
            .clip(shape)
            .then(if (new) Modifier.border(MEMORY_RING, MEMORY_ACCENT, shape) else Modifier)
            .memoryTap(words.title, onPlay, onOpen)
            .graphicsLayer {}
            .cardFill(paint, shape)
            .testTag("onThisDayCard"),
    ) {
        val draw = LocalCoverDraw.current
        face.ids.firstOrNull()?.let { top ->
            draw(top, COVER_PX * 2, Modifier.align(Alignment.TopEnd).size(WIDE_PHOTO, WIDE_HEIGHT).fadeIn(HERO_FADE_ACROSS), RectangleShape, null)
        }
        // The date on a small chip: "27 NOV", "NOV 2025", "2025".
        Text(
            list.tag.replace(' ', '\n'), style = TextStyles.Small.medium, fontWeight = FontWeight.ExtraBold, color = Color.White,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 14.sp,
            modifier = Modifier.align(Alignment.TopStart).padding(Space.Page).clip(RoundedCornerShape(MEMORY_COVER_CORNER))
                .background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = Space.Small, vertical = Space.Tight),
        )
        // The words stand on the card's own colour, not on black.
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().cardFoot(paint.base, paint.base, Space.Page, WIDE_HEIGHT).padding(Space.Page), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Space.Small)) {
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

/** Stories: a tall card. The most played picture fills its top and fades into it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MemoryCard(list: TimeCardList, onPlay: () -> Unit, onOpen: () -> Unit) {
    val words = OnThisDay.words(list)
    val look = LocalMemoryLook.current
    val moodName = moodOf(list)
    val shape = RoundedCornerShape(MEMORY_CORNER)
    val new = OnThisDay.isNew(list, look.seen)
    val face = OnThisDay.shown(list, look.of)
    val paint = memoryCardPaint(list, face)
    Box(
        Modifier.size(MEMORY_WIDTH, MEMORY_HEIGHT)
            .clip(shape)
            .then(if (new) Modifier.border(MEMORY_RING, MEMORY_ACCENT, shape) else Modifier)
            .memoryTap(words.title, onPlay, onOpen)
            // Its own layer: the pictures are drawn once and kept while the row scrolls.
            .graphicsLayer {}
            .cardFill(paint, shape)
            .testTag("onThisDayCard"),
    ) {
        val top = face.ids.firstOrNull()
        if (top != null) PhotoDown(top, MEMORY_WIDTH, STORY_PHOTO)
        if (new) NewTag(Modifier.align(Alignment.TopStart).padding(Space.Medium))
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

private val MEMORY_WIDTH = 132.dp
private val MEMORY_HEIGHT = 236.dp
private val MEMORY_CORNER = Corner.Card
private val MEMORY_COVER_CORNER = Corner.Piece
private val MEMORY_RING = 2.dp
private const val COVER_PX = 300
private val SPOT_WIDTH = 262.dp
private val SPOT_HEIGHT = 360.dp
private val SPOT_CORNER = Corner.Card
private val SPOT_BACKDROP_SIZE = 190.sp  // text: exact
private val WIDE_WIDTH = 300.dp
private val WIDE_HEIGHT = 180.dp
private val WIDE_CORNER = Corner.Card
private val WIDE_PLAY = 44.dp
private val WIDE_PLAY_ICON = 22.dp
/** The accent on it: Siansa's amber, in both themes, as the card is dark in both. */
private val MEMORY_ACCENT = Color(0xFFFFB547)
private val MEMORY_ON_ACCENT = Color(0xFF1A1206)
