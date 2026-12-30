package app.siansa.ui

import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.currentStateAsState

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.siansa.data.PictureStyle
import app.siansa.net.BeatsCovers
import kotlin.math.max
import kotlin.math.min

/** How the card pictures of the row being drawn show, from its cog in Arrange Home. */
val LocalPictureStyle = compositionLocalOf { PictureStyle.AUTO }

/**
 * Whether the row's cards show their line (what's in a mix, an album's artist), on the card or under it. Names always show.
 */
val LocalCardLines = compositionLocalOf { true }

/** Whether the row's covers and photos show in black and white, from its cog; the colour its cards are painted in stays. */
val LocalBlackWhite = compositionLocalOf { false }

/**
 * What a picture is drawn with: a filter of its [own], which already gives it its colours (a Poster's wash), else no colour in a
 * row in black and white ([LocalBlackWhite]). The row's Colour, Glow too, is painted round the picture and is no filter.
 */
@Composable
internal fun pictureFilter(own: ColorFilter?): ColorFilter? = own ?: BLACK_WHITE.takeIf { LocalBlackWhite.current }

private val BLACK_WHITE = ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) })

/** Draws one cover: its id, size in pixels, where, its shape and an optional colour filter. */
typealias CoverDraw = @Composable (String?, Int, Modifier, Shape, ColorFilter?) -> Unit

/** The app's [Cover]; screenshot scenes, which have no server, draw their own. */
val LocalCoverDraw = staticCompositionLocalOf<CoverDraw> { { id, px, modifier, shape, filter -> Cover(id, px, modifier, shape, filter) } }

/**
 * A card's picture in its row's [PictureStyle]:
 * four covers, its top album, its colours and name, one cover on its own light, its cover in two tones, three covers
 * fanned out, or its covers as stickers. [AUTO][PictureStyle.AUTO] shows a mix's mosaic only when its covers sit well
 * together ([mosaicSitsWell]), and Glow when they don't; an album keeps its cover.
 *
 * Its colours come from where its row says ([LocalPictureColours]): its covers' own, or its songs' moods ([songIds]).
 * [covers] are its songs' covers, in order and with repeats (the most repeated is its top album);
 * [cover] stands in when there are none. [showName] puts [title] on it where the style has room for it and the card
 * doesn't already show it. [modifier] sizes it; [content] is drawn over it with its colours (a name on its own fade).
 */
@Composable
fun CardPicture(
    covers: List<String?>,
    cover: String?,
    colors: Pair<Color, Color>,
    title: String,
    modifier: Modifier,
    shape: Shape = RoundedCornerShape(Corner.Piece),
    px: Int = 300,
    showName: Boolean = false,
    // The card draws its name over the picture itself ([content]): Ink, Frost and Line then leave theirs out.
    nameOver: Boolean = false,
    // Where its name goes (the Names choice): true on it (each picture its own way, a name on a
    // fade where the picture has none), false nowhere on it (the card puts it under), null as the picture does.
    names: Boolean? = null,
    // Its line under its name, where its name is on it.
    line: String = "",
    style: PictureStyle = LocalPictureStyle.current,
    songIds: List<String> = emptyList(),
    // Its main artists, for Frost's glass and the Poster ("Sleep Token, Deftones, Loathe"): [artistLine].
    artists: String = "",
    // An artist's picture (issue #1355): its photo round, centred on
    // the card's own colours, whatever the row's Pictures say.
    round: Boolean = false,
    // The cover Siansa Beats drew for it (a mix of its own): shown by the Siansa Beats look, and by no other.
    own: String? = null,
    // The colour it's painted in where its row's Colour is the covers' own, when it isn't its top cover's.
    tone: Color? = null,
    // It's on a card painted in its colour already: Siansa Beats' artists stand straight on that, not on a square of their own.
    onCard: Boolean = false,
    content: @Composable androidx.compose.foundation.layout.BoxScope.(PicturePaint) -> Unit = {},
) {
    if (style == PictureStyle.BEATS && own != null) {
        // Siansa Beats' cover as every other card is: its pictures, with the card's own colour, fade and name.
        val small = px <= TINY_PICTURE
        val drawn = beatsCover(own, tiny = small) ?: own
        val main = coverSeed(drawn)
        // Its name in Siansa Beats' own large letters, where Siansa Beats would have written it.
        val written = (names == true || nameOver) && BeatsCovers.canName(own)
        val over: @Composable androidx.compose.foundation.layout.BoxScope.(PicturePaint) -> Unit = if (written) { paint -> BeatsName(title, paint) } else content
        @Composable fun whole(modifier: Modifier) = CardPicture(listOf(drawn), drawn, colors, title, modifier, shape, px, showName && !written, nameOver && !written,
            if (written) false else names, line, PictureStyle.COVER, songIds, artists, round, null, main, content = over)
        if (beatsDiscs(own)) BoxWithConstraints(modifier) {
            // A picture that isn't square is a part of a card (a hero's top): the discs stand on that card, painted already.
            val square = small || kotlin.math.abs(maxWidth.value - maxHeight.value) <= 1f
            val paint = main.let { PicturePaint.of(it, it) }
            // A small picture's one disc is enlarged out of the cover, so the cover is asked for a size up.
            BeatsDiscs(drawn, cardPaint(colors, drawn, songIds, melts = names == true || nameOver).takeIf { square && !onCard }, named = names == true || nameOver, if (small) TINY_PICTURE * 2 else px, Modifier.fillMaxSize().clip(shape).testTag("cardPicture-discs"), small) {
                if (names == true && !written && !nameOver) NameOnPicture(title, line, paint)
                over(paint)
            }
        } else whole(modifier)
        return
    }
    if (style == PictureStyle.BEATS) {
        // No cover of its own: as Auto shows it.
        CardPicture(covers, cover, colors, title, modifier, shape, px, showName, nameOver, names, line, PictureStyle.AUTO, songIds, artists, round, null, tone, onCard, content)
        return
    }
    val draw = LocalCoverDraw.current
    val glowing = LocalPictureColours.current.lights
    val aura = LocalPictureColours.current == app.siansa.data.PictureColours.AURA
    // With no colour nothing here is painted in the cover's: a cover has no light of its own to stand on, and fills its
    // picture; a photo stands on nothing; and something without a cover is a box of the page's.
    val none = LocalPictureColours.current == app.siansa.data.PictureColours.NONE
    val ownName = names != false && !nameOver
    val distinct = remember(covers) { covers.filterNotNull().distinct() }
    val top = remember(covers, cover) { topCover(covers, cover) }
    val mix = covers.isNotEmpty()
    // Decided once for these covers, so a card doesn't change while it's on screen.
    val shown = remember(style, distinct, top, mix, none) {
        pictureShown(style, distinct.size, top != null, mix) { distinct.take(4).map { CoverToneStore.get(it)?.main } }
            .let { if (none && it == PictureStyle.GLOW) PictureStyle.COVER else it }
    }
    // Where its colours come from, by one rule (pictureGround, issue #1672): the covers it shows.
    val chosen: PicturePaint? = null
    val strength = LocalCardStrength.current
    @Suppress("NAME_SHADOWING")
    val tone = tone ?: top?.let { coverSeed(it) }
    val paint = remember(glowing, chosen, distinct, top, colors, tone, strength) {
        if (tone != null && chosen == null) PicturePaint.of(tone, tone) else pictureGround(chosen, top, distinct, colors)
            // With Glow a name's fade is the cover's colour lit up, not its deep shade.
            .let { if (glowing) it.copy(deep = CoverPaint.card(it.first, strength = strength).first) else it }
    }
    // With Glow a painted picture is painted as the row's cards are: its colours as three soft lights.
    // Aura's are made of the colours as the picture has them, not lifted first: a quiet one stays quiet.
    val lights = remember(glowing, aura, paint, distinct, top, colors, tone, strength) {
        when {
            aura -> pictureColors(top, distinct, colors).let { own ->
                CoverPaint.cardAura(tone ?: own.first, if (top != null) CoverToneStore.get(top)?.others.orEmpty() else listOf(own.second), strength)
            }
            glowing -> cardLights(paint.first, listOf(paint.second), strength)
            else -> emptyList()
        }
    }
    // Its own layer: drawn once and reused while a row scrolls, stickers and shadows too. With no colour a name's foot is
    // cut out of it, so the page shows under the name.
    Box(modifier.clip(shape).meltLayer(LocalPictureColours.current == app.siansa.data.PictureColours.NONE).testTag("cardPicture-${shown.id}")) {
        if (round && top != null) {
            if (!none) Box(Modifier.fillMaxSize().glowFill(paint, lights, strength, aura))
            draw(top, px, Modifier.align(Alignment.Center).fillMaxSize(ROUND_PHOTO).aspectRatio(1f).shadow(GLOW_SHADOW, CircleShape).testTag("cardPictureRound"), CircleShape, null)
        } else when (shown) {
            PictureStyle.MOSAIC -> Column(Modifier.fillMaxSize()) {
                for (row in 0..1) Row(Modifier.weight(1f).fillMaxWidth()) {
                    for (col in 0..1) draw(distinct[row * 2 + col], px / 2, Modifier.weight(1f).fillMaxSize(), RectangleShape, null)
                }
            }
            // Siansa Beats' own cover comes here as One cover (above), and On this day's own two as Auto ([PictureStyle.drawn]).
            PictureStyle.COVER, PictureStyle.AUTO, PictureStyle.BEATS, PictureStyle.ARTISTS, PictureStyle.PLAIN -> draw(top, px, Modifier.fillMaxSize(), RectangleShape, null)
            PictureStyle.AURA -> AuraPicture(paint, title, ownName, lights, strength, aura, plain = none)
            PictureStyle.FROST -> FrostPicture(paint, top, title, artists, ownName, px)
            PictureStyle.POSTER -> PosterPicture(paint, distinct.ifEmpty { listOfNotNull(top) }, title, artists, ownName, px)
            PictureStyle.GLOW -> {
                // Its light is its colours, not the cover blurred, so a dull cover glows too.
                Box(Modifier.fillMaxSize().glowFill(paint, lights, strength, aura))
                draw(top, px, Modifier.align(Alignment.Center).fillMaxSize(GLOW_COVER).shadow(GLOW_SHADOW, RoundedCornerShape(Corner.Piece)), RoundedCornerShape(Corner.Piece), null)
            }
            PictureStyle.PILE, PictureStyle.TAPED, PictureStyle.CUTOUTS -> Stickers(shown, distinct, paint, title, names ?: showName, px)
        }
        // A picture with no name of its own gets one on a fade of its own colour, when names go on the picture.
        if (names == true && !nameOver && shown in UNNAMED) NameOnPicture(title, line, paint)
        content(paint)
        // Whose it is, on a shown user's mixes (issue #1624; the mockup: "Kids" in the corner).
        LocalWhose.current?.let { WhoseTag(it) }
    }
}

/** Whose the cards being drawn are: a shown user's name on their Siansa Beats mixes (issue #1624), else null. */
val LocalWhose = androidx.compose.runtime.compositionLocalOf<String?> { null }

/** A small tag with whose a card is, in its top corner; left off a card too small for it. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.WhoseTag(name: String) {
    BoxWithConstraints(Modifier.align(Alignment.TopStart)) {
        if (maxWidth < COLOUR_SMALLEST) return@BoxWithConstraints
        Text(
            name, style = TextStyles.Small.medium, color = MaterialTheme.colorScheme.tertiary, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(Space.Small).clip(Corner.Round).background(Color.Black.copy(alpha = WHOSE_SCRIM))
                .padding(horizontal = Space.Small, vertical = 2.dp).testTag("whoseTag"),  // spacing: exact (a tag's inner)
        )
    }
}

private const val WHOSE_SCRIM = 0.72f

/**
 * Whether a card's picture in [style] puts its name on itself (Aura, Frost, Poster), with the row's Names on Auto: its
 * card then shows just its line under it, not the name a second time (names under were cut off and
 * said twice).
 */
internal fun pictureNamesItself(style: PictureStyle, covers: List<String?>, cover: String?): Boolean {
    val distinct = covers.filterNotNull().distinct()
    return pictureShown(style, distinct.size, topCover(covers, cover) != null, covers.isNotEmpty()) { emptyList() } in SELF_NAMED
}

private val SELF_NAMED = setOf(PictureStyle.AURA, PictureStyle.FROST, PictureStyle.POSTER)

private val UNNAMED = setOf(PictureStyle.AUTO, PictureStyle.MOSAIC, PictureStyle.COVER, PictureStyle.GLOW)

@Composable
private fun androidx.compose.foundation.layout.BoxScope.NameOnPicture(title: String, line: String, paint: PicturePaint) {
    BoxWithConstraints(Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
        val wide = maxWidth
        if (wide < COLOUR_SMALLEST) return@BoxWithConstraints
        val roomy = wide >= COLOUR_MEDIUM
        Column(
            Modifier.fillMaxWidth().nameFoot(paint, if (roomy) Space.Large else Space.Section)
                .padding(start = Space.Small, end = Space.Small, top = if (roomy) Space.Large else Space.Section, bottom = Space.Small),
            verticalArrangement = Arrangement.spacedBy(Space.Tight),
        ) {
            WholeWordsText(title, (if (wide >= COLOUR_BIG) TextStyles.Heading else TextStyles.Detail.medium).copy(fontWeight = FontWeight.ExtraBold),
                color = nameInk(), maxLines = 3)
            if (roomy && line.isNotBlank()) Text(line, style = TextStyles.Small, color = nameInk().copy(alpha = 0.82f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Where the cards of the row being drawn show their names. */
val LocalCardNames = androidx.compose.runtime.compositionLocalOf { app.siansa.data.CardNames.AUTO }

/** Its colours as soft light: the first from the top left, the second from the foot, on its deep shade. */
internal fun Modifier.meshFill(paint: PicturePaint): Modifier = drawBehind {
    drawRect(paint.deep)
    drawRect(Brush.radialGradient(listOf(paint.first, paint.first.copy(alpha = 0f)), Offset(size.width * 0.2f, size.height * 0.15f), size.width * 0.85f))
    drawRect(Brush.radialGradient(listOf(paint.second, paint.second.copy(alpha = 0f)), Offset(size.width * 0.95f, size.height * 0.85f), size.width * 0.7f))
}

/** The card's own colour, for a round photo to stand on; with the row's Colour on Glow or Aura, its three [lights]. */
private fun Modifier.glowFill(paint: PicturePaint, lights: List<Color>, strength: CardStrength, aura: Boolean): Modifier = drawBehind {
    if (lights.isNotEmpty()) {
        drawRect(if (aura) auraGround(lights) else cardGround(lights, strength))
        drawLights(lights, GLOW_STILL, CARD_GLOW, aura)
        return@drawBehind
    }
    drawRect(Brush.linearGradient(CoverPaint.card(paint.first, strength = strength).toList()))
}

/**
 * The fade under a name over a picture: to [shade], its own deep colour, not black, easing in so there's no line where
 * it starts. Drawn with [seeThrough]: a page shows many of these at once.
 */
internal fun nameFade(shade: Color): Brush = PictureFade(shade, NAME_SHADES)

/**
 * [shade], there as much as [shares] say on the way down (how far down, 0 to 1, to how much of it), drawn with
 * [seeThrough]. Equal for the same shade and shares, so a card shown again with it isn't drawn again.
 */
internal data class PictureFade(private val shade: Color, private val shares: List<Pair<Float, Float>>) : ShaderBrush() {
    override fun createShader(size: Size): Shader = seeThrough(0f, size.height, shade) { shareAt(shares, it) }
}

/** How much of the shade there is [t] of the way down the fade under a name (0 to 1). */
internal fun nameShade(t: Float): Float = shareAt(NAME_SHADES, t)

internal fun shareAt(shares: List<Pair<Float, Float>>, t: Float): Float {
    val next = shares.indexOfFirst { it.first >= t }
    if (next < 0) return shares.last().second
    if (next == 0) return shares.first().second
    val (from, before) = shares[next - 1]
    val (to, after) = shares[next]
    return before + (after - before) * (t - from) / (to - from)
}

private val NAME_SHADES = listOf(0f to 0f, 0.15f to 0.08f, 0.3f to 0.25f, 0.48f to 0.5f, 0.66f to 0.74f, 0.84f to 0.9f, 1f to 0.96f)

/**
 * Whether the cards may move now: Home says no while it scrolls ([LocalPictureMotion]), and Android's "remove
 * animations" says no for good.
 */
val LocalPictureMotion = androidx.compose.runtime.compositionLocalOf { true }


/**
 * A slow clock for a moving card, 0 to 1 every [periodMs]: it starts where [seed] says, so cards beside each other
 * don't move together, and only runs while the card may move ([LocalPictureMotion]). Read it only while drawing, so
 * the card is redrawn, not composed again, at about 30 frames a second.
 */
@Composable
private fun rememberDrift(periodMs: Int, seed: Int): androidx.compose.runtime.State<Float> {
    val phase = remember { androidx.compose.runtime.mutableFloatStateOf(Math.floorMod(seed, 1000) / 1000f) }
    // Only while Siansa is on screen: a frame clock keeps ticking behind it, and Android stopped Siansa for using
    // too much CPU after an hour in the background with drifting cards on Home (a log from use).
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val onScreen by lifecycle.currentStateAsState()
    val moving = LocalPictureMotion.current && motionOn() && driftsWhen(onScreen)
    androidx.compose.runtime.LaunchedEffect(moving, periodMs) {
        if (!moving) return@LaunchedEffect
        var last = androidx.compose.animation.core.withInfiniteAnimationFrameNanos { it }
        while (true) {
            val now = androidx.compose.animation.core.withInfiniteAnimationFrameNanos { it }
            if (now - last >= DRIFT_FRAME_NANOS) {
                phase.floatValue = (phase.floatValue + (now - last) / 1_000_000f / periodMs) % 1f
                last = now
            }
        }
    }
    return phase
}

/** Whether a moving card moves in this state of the screen: only while it's started (shown), never behind other apps. */
internal fun driftsWhen(state: androidx.lifecycle.Lifecycle.State): Boolean = state.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)

/** A mix's main artists, most songs first: "Sleep Token, Deftones, Loathe". */
fun artistLine(songs: List<app.siansa.data.Song>, most: Int = 3): String =
    songs.map { it.artist }.filter { it.isNotBlank() }.groupingBy { it }.eachCount().entries
        .sortedByDescending { it.value }.take(most).joinToString(", ") { it.key }

/** Fine grain over a moving card, so its soft colours never show steps. */
private val GRAIN: androidx.compose.ui.graphics.ImageBitmap by lazy {
    val size = 96
    val random = java.util.Random(7)
    val pixels = IntArray(size * size) { if (random.nextBoolean()) 0x22FFFFFF else 0x22000000 }
    android.graphics.Bitmap.createBitmap(pixels, size, size, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.grain() {
    drawRect(androidx.compose.ui.graphics.ShaderBrush(androidx.compose.ui.graphics.ImageShader(GRAIN, androidx.compose.ui.graphics.TileMode.Repeated, androidx.compose.ui.graphics.TileMode.Repeated)), alpha = GRAIN_ALPHA)
}

/**
 * Aura (after Apple Music's moving mixes): layers of its colours drifting like light through water,
 * slow for a calm mix and quicker for a loud one ([PicturePaint.energy]), fine grain over them, its name big and tight
 * at the foot. [plain]: where its row has no colour, a box of the page's, still, with its name in the theme's ink.
 */
@Composable
private fun AuraPicture(paint: PicturePaint, title: String, named: Boolean, lights: List<Color>, strength: CardStrength, aura: Boolean, plain: Boolean = false) {
    val period = (AURA_SLOW_MS - (AURA_SLOW_MS - AURA_QUICK_MS) * paint.energy).toInt()
    val drift = rememberDrift(period, title.hashCode())
    val box = glassBoxFill
    val ink = if (plain) androidx.compose.material3.MaterialTheme.colorScheme.onSurface else Color.White
    BoxWithConstraints(
        Modifier.fillMaxSize().drawBehind {
            if (plain) { drawRect(box); return@drawBehind }
            val a = drift.value * 2f * Math.PI.toFloat()
            val w = size.width
            val h = size.height
            if (lights.isNotEmpty()) {
                drawRect(if (aura) auraGround(lights) else cardGround(lights, strength))
                drawLights(lights, 0.5f + 0.5f * kotlin.math.sin(a), CARD_GLOW, aura)
                return@drawBehind
            }
            drawRect(Brush.linearGradient(CoverPaint.card(paint.first, strength = strength).toList()))
        },
    ) {
        val roomy = maxWidth >= COLOUR_MEDIUM
        val inset = if (roomy) Space.Medium else Space.Small
        // No "SIANSA" over it: the name alone.
        if (named && maxWidth >= COLOUR_SMALLEST) {
            val type = if (maxWidth >= COLOUR_BIG) TextStyles.Headline else if (roomy) TextStyles.Title else TextStyles.Detail.medium
            WholeWordsText(title, type.copy(fontWeight = FontWeight.Black, letterSpacing = androidx.compose.ui.unit.TextUnit(-0.4f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = type.fontSize * 1.02f),
                Modifier.align(Alignment.BottomStart).padding(inset), color = ink, maxLines = 3)
        }
    }
}

/**
 * Frost: its cover blurred to fill the card and slowly breathing, the sleeve floating on it with a
 * slight tilt, its name and main artists on a pane of glass.
 */
@Composable
private fun FrostPicture(paint: PicturePaint, top: String?, title: String, artists: String, named: Boolean, px: Int) {
    val draw = LocalCoverDraw.current
    val drift = rememberDrift(FROST_BREATH_MS, title.hashCode())
    BoxWithConstraints(Modifier.fillMaxSize().background(paint.deep)) {
        val wide = maxWidth
        val roomy = wide >= COLOUR_MEDIUM
        draw(top, FROST_LIGHT_PX, Modifier.fillMaxSize().graphicsLayer {
            val breath = 1.25f + 0.1f * kotlin.math.sin(drift.value * 2f * Math.PI.toFloat())
            scaleX = breath; scaleY = breath; alpha = 0.9f
        }.then(if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) Modifier.blur(FROST_BLUR) else Modifier), RectangleShape, null)
        // A soft light from the top, and the foot a little darker for the glass.
        Box(Modifier.fillMaxSize().drawBehind {
            drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.1f), Color.Transparent), Offset(size.width / 2f, 0f), size.width))
            drawRect(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.45f)))
            grain()
        })
        draw(top, px / 2, Modifier.align(Alignment.TopCenter).offset(y = maxHeight * FROST_SLEEVE_TOP).fillMaxSize(if (named && roomy) FROST_SLEEVE else FROST_SLEEVE_ALONE)  // spacing: exact (where the sleeve floats)
            .graphicsLayer { rotationX = 6f; cameraDistance = 12f * density }.shadow(FROST_SHADOW, RoundedCornerShape(Corner.Piece)), RoundedCornerShape(Corner.Piece), null)
        if (named && maxWidth >= COLOUR_SMALLEST) {
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(Space.Small).clip(RoundedCornerShape(Corner.Piece))
                    .background(GLASS).border(GLASS_EDGE, Color.White.copy(alpha = 0.18f), RoundedCornerShape(Corner.Piece))
                    .padding(horizontal = Space.Small, vertical = Space.Tight + Space.Tight / 2),
            ) {
                Text(title, style = (if (wide >= COLOUR_BIG) TextStyles.Detail.medium else TextStyles.Small.medium).copy(fontWeight = FontWeight.ExtraBold),
                    color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (wide >= ARTISTS_FROM && artists.isNotBlank()) Text(artists, style = TextStyles.Small.medium, color = Color.White.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * Poster (after Tidal's mixes): three of its covers washed in one bold colour of it, its name in
 * heavy type on that colour below, and its main artists.
 */
@Composable
private fun PosterPicture(paint: PicturePaint, covers: List<String>, title: String, artists: String, named: Boolean, px: Int) {
    val draw = LocalCoverDraw.current
    val accent = paint.first
    val ink = if (accent.luminance() > POSTER_DARK_TEXT) POSTER_INK else Color.White
    val wash = remember(accent) { wash(CoverPaint.ground(accent), CoverPaint.band(accent, dark = false)) }
    fun cover(i: Int) = covers.getOrNull(i % covers.size.coerceAtLeast(1))
    BoxWithConstraints(Modifier.fillMaxSize().background(accent)) {
        val wide = maxWidth
        val roomy = wide >= COLOUR_MEDIUM
        Box(Modifier.fillMaxWidth().fillMaxHeight(if (named) POSTER_IMAGE else 1f)) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(POSTER_HAIRLINE)) {  // spacing: exact (a hairline between covers)
                // Three covers when it has them; fewer fill the space rather than show one twice (issue #1518).
                draw(cover(0), px / 2, Modifier.weight(1.3f).fillMaxHeight(), RectangleShape, wash)
                if (covers.size >= 2) Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(POSTER_HAIRLINE)) {  // spacing: exact (a hairline between covers)
                    draw(cover(1), px / 3, Modifier.weight(1f).fillMaxWidth(), RectangleShape, wash)
                    if (covers.size >= 3) draw(cover(2), px / 3, Modifier.weight(1f).fillMaxWidth(), RectangleShape, wash)
                }
            }
            if (named) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to accent)))
        }
        if (named && wide >= COLOUR_SMALLEST) {
            Column(Modifier.align(Alignment.BottomStart).padding(horizontal = if (roomy) Space.Medium else Space.Small, vertical = Space.Small)) {
                val type = if (wide >= COLOUR_BIG) TextStyles.Headline else if (roomy) TextStyles.Heading else TextStyles.Detail.medium
                WholeWordsText(title, type.copy(fontWeight = FontWeight.Black, letterSpacing = androidx.compose.ui.unit.TextUnit(-0.4f, androidx.compose.ui.unit.TextUnitType.Sp), lineHeight = type.fontSize * 1.02f),
                    color = ink, maxLines = 3)
                if (wide >= ARTISTS_FROM && artists.isNotBlank()) Text(artists, style = TextStyles.Small.medium, fontWeight = FontWeight.SemiBold,
                    color = ink.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A cover in grey, its shadows [dark] and its lights [light]: washed in one colour. */
internal fun wash(dark: Color, light: Color): ColorFilter {
    fun row(d: Float, l: Float) = floatArrayOf((l - d) * 0.299f, (l - d) * 0.587f, (l - d) * 0.114f, 0f, d * 255f)
    return ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(row(dark.red, light.red) + row(dark.green, light.green) + row(dark.blue, light.blue) + floatArrayOf(0f, 0f, 0f, 1f, 0f)))
}

/** Where one sticker sits: its left and top as a share of the picture, its width (and height), its angle, round or not. */
internal class StickerSpot(val x: Float, val y: Float, val w: Float, val h: Float, val angle: Float, val round: Boolean = false)

/**
 * The stickers of [kind] for a card:
 * where each sits and its angle come from the card itself ([seed]), so no two cards look the same and one always looks
 * the same.
 */
internal fun stickerSpots(kind: PictureStyle, seed: Int): List<StickerSpot> {
    val jitter = { i: Int -> (Math.floorMod(seed * 31 + i * 17, 9) - 4).toFloat() }
    val base = when (kind) {
        PictureStyle.PILE -> listOf(
            StickerSpot(-0.08f, 0.04f, 0.52f, 0.52f, -12f), StickerSpot(0.42f, -0.06f, 0.52f, 0.52f, 9f), StickerSpot(0.18f, 0.30f, 0.52f, 0.52f, -4f),
            StickerSpot(-0.10f, 0.52f, 0.52f, 0.52f, 14f), StickerSpot(0.50f, 0.46f, 0.52f, 0.52f, -10f),
        )
        PictureStyle.TAPED -> listOf(
            StickerSpot(0.06f, 0.06f, 0.5f, 0.5f, -6f), StickerSpot(0.46f, 0.04f, 0.5f, 0.5f, 5f),
            StickerSpot(0.10f, 0.44f, 0.5f, 0.5f, 4f), StickerSpot(0.48f, 0.42f, 0.5f, 0.5f, -7f),
        )
        else -> listOf(
            StickerSpot(-0.10f, -0.08f, 0.62f, 0.62f, 0f, round = true), StickerSpot(0.52f, 0.06f, 0.40f, 0.52f, 7f),
            StickerSpot(0.30f, 0.46f, 0.34f, 0.34f, -9f), StickerSpot(0.64f, 0.58f, 0.30f, 0.30f, 0f, round = true),
        )
    }
    // The pile's order turns with the card, so its top sticker differs from card to card.
    val turn = if (kind == PictureStyle.PILE) Math.floorMod(seed, base.size) else 0
    return base.indices.map { i -> base[(i + turn) % base.size].let { StickerSpot(it.x, it.y, it.w, it.h, if (it.round) 0f else it.angle + jitter(i), it.round) } }
}

/** Each sticker of [kind] with its cover: as many as there are [covers], each cover once (issue #1518). */
internal fun stickerCovers(kind: PictureStyle, seed: Int, covers: List<String>): List<Pair<StickerSpot, String>> {
    val distinct = covers.distinct()
    if (distinct.isEmpty()) return emptyList()
    return stickerSpots(kind, seed).take(distinct.size).mapIndexed { i, spot -> spot to distinct[Math.floorMod(i + seed, distinct.size)] }
}

@Composable
private fun Stickers(kind: PictureStyle, covers: List<String>, paint: PicturePaint, title: String, showName: Boolean, px: Int) {
    val draw = LocalCoverDraw.current
    val seed = title.hashCode()
    // As many stickers as it has covers, never one cover twice (issue #1518): a pile has five places, a card of three
    // albums shows three.
    val placed = remember(kind, seed, covers) { stickerCovers(kind, seed, covers) }
    val taped = kind == PictureStyle.TAPED
    BoxWithConstraints(Modifier.fillMaxSize().then(if (taped) Modifier.background(Brush.linearGradient(listOf(PAPER_LIGHT, PAPER_DARK))) else Modifier.meshFill(paint))) {
        val edge = max(STICKER_EDGE_LEAST.value, maxWidth.value / STICKER_EDGE_SHARE).dp
        val wide = maxWidth
        val high = maxHeight
        placed.forEach { (spot, id) ->
            val shape = if (spot.round) androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(Corner.Piece)
            Box(
                Modifier.offset(x = maxWidth * spot.x, y = maxHeight * spot.y).size(maxWidth * spot.w, maxHeight * spot.h)  // spacing: exact (a sticker's place)
                    .graphicsLayer { rotationZ = spot.angle },
            ) {
                val stuck = Modifier.fillMaxSize().shadow(STICKER_SHADOW, shape)
                draw(id, px / 2, if (taped) stuck else stuck.border(edge, STICKER_EDGE, shape), shape, null)
                if (taped) {
                    // A strip of tape over its top edge.
                    Box(
                        Modifier.align(Alignment.TopCenter).offset(y = -(high * TAPE_HEIGHT) / 2).size(wide * spot.w * TAPE_WIDTH, high * TAPE_HEIGHT)  // spacing: exact (the tape)
                            .graphicsLayer { rotationZ = spot.angle * 2 - 8f }.background(TAPE),
                    )
                }
            }
        }
        if (showName && maxWidth >= COLOUR_SMALLEST) {
            if (taped) {
                // Its name on a label stuck on the paper.
                Text(title, style = (if (maxWidth >= COLOUR_BIG) TextStyles.Detail.medium else TextStyles.Small.medium).copy(hyphens = androidx.compose.ui.text.style.Hyphens.None),
                    fontWeight = FontWeight.Black, color = accentFor(Accent, LABEL),  // the accent, in the shade for the label, which is always dark (#1727)
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart).padding(Space.Small).graphicsLayer { rotationZ = -2f }.background(LABEL).padding(horizontal = Space.Small, vertical = Space.Tight))
            } else {
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(nameFade(paint.deep)).padding(start = Space.Small, end = Space.Small, top = Space.Section, bottom = Space.Small)) {
                    WholeWordsText(title, TextStyles.Detail.medium.copy(fontWeight = FontWeight.Black), color = Color.White, maxLines = 2)
                }
            }
        }
    }
}

/**
 * What [style] draws for a card with [distinct] different covers: a style it hasn't the covers for falls back to one
 * cover, and to its colours when it has none. [AUTO][PictureStyle.AUTO] gives an album ([mix] false) its cover, and a
 * mix its mosaic only when [tones] (the first four covers' main colours, null where not known yet) sit well together,
 * else Glow (one flat cover looked poor).
 */
internal fun pictureShown(
    style: PictureStyle, distinct: Int, hasCover: Boolean, mix: Boolean = true,
    tones: () -> List<Color?>,
): PictureStyle {
    val one = if (hasCover) PictureStyle.COVER else PictureStyle.AURA
    return when (style) {
        PictureStyle.AUTO, PictureStyle.ARTISTS, PictureStyle.PLAIN -> when {
            !hasCover -> PictureStyle.AURA
            !mix -> PictureStyle.COVER
            distinct >= 4 && mosaicSitsWell(tones()) -> PictureStyle.MOSAIC
            else -> PictureStyle.GLOW
        }
        PictureStyle.MOSAIC -> if (distinct >= 4) PictureStyle.MOSAIC else one
        PictureStyle.PILE, PictureStyle.TAPED, PictureStyle.CUTOUTS -> if (distinct >= 2) style else one
        PictureStyle.COVER, PictureStyle.GLOW, PictureStyle.FROST, PictureStyle.POSTER -> if (hasCover) style else PictureStyle.AURA
        PictureStyle.AURA -> style
        PictureStyle.BEATS -> one  // shown as its own cover before it gets here (CardPicture)
    }
}

/**
 * Whether four covers look good two by two: not one very light beside one very dark, and their colours close on the
 * colour wheel (black, white and grey go with anything). Covers whose colours aren't known yet don't count against it.
 */
internal fun mosaicSitsWell(tones: List<Color?>): Boolean {
    val known = tones.filterNotNull().filter { it != Color.Unspecified }
    if (known.size < 2) return true
    val light = known.map { it.luminance() }
    if (light.max() - light.min() > MOSAIC_LIGHT_SPREAD) return false
    val hues = known.filter { chroma(it) >= MOSAIC_COLOURFUL }.map { hue(it) }
    return hues.size < 2 || hueRange(hues) <= MOSAIC_HUE_SPREAD
}

/** The cover most of its songs have (its top album), or [fallback] when none has one. */
internal fun topCover(covers: List<String?>, fallback: String?): String? {
    val counts = covers.filterNotNull().groupingBy { it }.eachCount()
    val most = counts.maxOfOrNull { it.value } ?: return fallback
    return covers.firstOrNull { it != null && counts[it] == most } ?: fallback
}

/** A cover's main colour, where it's known (CoverToneStore); null until it's read. */
internal fun coverMain(id: String): Color? = CoverToneStore.get(id)?.main?.takeIf { it != Color.Unspecified }

/**
 * Its colours from its covers' own, where known; else [fallback] (the card's colours). Both from the covers (issue
 * #1672): with one colour among them, the second is a deeper shade of it, never the card's own colour mixed in.
 */
internal fun pictureColors(top: String?, distinct: List<String>, fallback: Pair<Color, Color>, tone: (String) -> Color? = ::coverMain): Pair<Color, Color> {
    val mains = (listOfNotNull(top) + distinct).distinct().mapNotNull(tone)
    val first = mains.firstOrNull() ?: return fallback
    return first to (mains.drop(1).firstOrNull { colourDistance(it, first) > 0.15f } ?: CoverPaint.deeper(first))
}

/**
 * The one rule for what a card's picture is painted in (issue #1672):
 * 1. its songs' moods, when that's its Colour ([chosen]);
 * 2. else, a picture made of covers ([top], [distinct]): those covers' own colours ([pictureColors]);
 * 3. else the card's own colours ([fallback]).
 * A mix's page takes the colour of the picture it shows from the same rule ([mixPageColour]).
 */
internal fun pictureGround(
    chosen: PicturePaint?,
    top: String?,
    distinct: List<String>,
    fallback: Pair<Color, Color>,
    tone: (String) -> Color? = ::coverMain,
): PicturePaint = chosen
    ?: pictureColors(top, distinct, fallback, tone).let { PicturePaint.of(it.first, it.second) }

internal fun chroma(c: Color): Float = max(c.red, max(c.green, c.blue)) - min(c.red, min(c.green, c.blue))

/** [c]'s hue, 0 to 360. */
internal fun hue(c: Color): Float {
    val hi = max(c.red, max(c.green, c.blue))
    val d = chroma(c)
    if (d == 0f) return 0f
    val h = when (hi) {
        c.red -> ((c.green - c.blue) / d).mod(6f)
        c.green -> (c.blue - c.red) / d + 2f
        else -> (c.red - c.green) / d + 4f
    }
    return h * 60f
}

/** How far round the colour wheel [hues] spread: 360 less the widest gap between two of them. */
internal fun hueRange(hues: List<Float>): Float {
    val sorted = hues.sorted()
    val gaps = sorted.zipWithNext { a, b -> b - a } + (sorted.first() + 360f - sorted.last())
    return 360f - gaps.max()
}

private fun colourDistance(a: Color, b: Color): Float = max(kotlin.math.abs(a.red - b.red), max(kotlin.math.abs(a.green - b.green), kotlin.math.abs(a.blue - b.blue)))

private const val MOSAIC_LIGHT_SPREAD = 0.45f
private const val MOSAIC_COLOURFUL = 0.18f
private const val MOSAIC_HUE_SPREAD = 110f
private const val GLOW_COVER = 0.56f
/** How much of the picture an artist's round photo fills. */
private const val ROUND_PHOTO = 0.62f
private val GLOW_SHADOW = 12.dp
private val COLOUR_BIG = 160.dp
private val COLOUR_MEDIUM = 96.dp
private val COLOUR_SMALLEST = 64.dp
private val STICKER_SHADOW = 5.dp
private val STICKER_EDGE_LEAST = 2.dp
private const val STICKER_EDGE_SHARE = 60f
private val STICKER_EDGE = Color(0xFFF6F3EC)
private const val TAPE_WIDTH = 0.36f
private const val TAPE_HEIGHT = 0.07f
private val TAPE = Color(0xA6FFECAA)
private val PAPER_LIGHT = Color(0xFFEFE6D2)
private val PAPER_DARK = Color(0xFFD9CBAE)
private val LABEL = Color(0xFF1A1206)
private const val FROST_LIGHT_PX = 64
private val FROST_BLUR = 18.dp
private val FROST_SHADOW = 8.dp
private const val DRIFT_FRAME_NANOS = 33_000_000L
private const val GRAIN_ALPHA = 0.22f
private const val AURA_SLOW_MS = 22_000f
private const val AURA_QUICK_MS = 8_000f
private const val FROST_BREATH_MS = 14_000
private const val FROST_SLEEVE = 0.48f
private const val FROST_SLEEVE_ALONE = 0.6f
private const val FROST_SLEEVE_TOP = 0.11f
private val GLASS = Color(0x61141418)
private val GLASS_EDGE = 0.5.dp
private const val POSTER_IMAGE = 0.62f
private val POSTER_HAIRLINE = 2.dp
private const val POSTER_DARK_TEXT = 0.4f
private val POSTER_INK = Color(0xFF0B0B0C)
// Its artists under its name only where there's room for them to be read.
private val ARTISTS_FROM = 136.dp
