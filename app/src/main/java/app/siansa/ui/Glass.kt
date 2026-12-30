package app.siansa.ui

import androidx.compose.runtime.State
import app.siansa.data.cover
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.siansa.R
import app.siansa.data.GlassFont
import app.siansa.data.GlassLook
import app.siansa.data.PlayStyle

/**
 * The glass look's shared pieces (docs/glass/rules.md): a pane of frosted glass over a picture or a colour, Play, and
 * the second button. Every size that can be tuned comes from [LocalGlassLook], which the Design lab sets.
 */
val LocalGlassLook = compositionLocalOf { GlassLook.Default }

/** A card's corner and a piece's (a tile, a small card), as the look has them. */
val glassCardShape: Shape @Composable @ReadOnlyComposable get() = RoundedCornerShape(LocalGlassLook.current.cardCornerDp.dp)
val glassPieceShape: Shape @Composable @ReadOnlyComposable get() = RoundedCornerShape(LocalGlassLook.current.pieceCornerDp.dp)

/** How far the picture behind a pane is drawn past its edges, so the blur has no hard border. */
private const val BEHIND_SCALE = 1.4f

/** The lighter line along a pane's top edge, where light would catch the glass. */
private const val TOP_LIGHT = 0.18f
private val HAIRLINE = 1.dp

/** Words on a pane: the first line, and the line under it. */
private const val SECOND_LINE = 0.9f

/**
 * A pane of glass. [behind] is what shows through it, blurred and dimmed: a cover, most often ([GlassCoverPane]).
 * With none, the pane is [tint], dimmed the same way. On a dark page the dim is black and the words on the pane light;
 * on a light page it is white and the words dark. Before Android 12 nothing can be blurred, so [behind] isn't drawn and
 * the pane is its [tint].
 */
@Composable
fun GlassPane(
    modifier: Modifier = Modifier,
    shape: Shape = glassCardShape,
    tint: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    behind: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val look = LocalGlassLook.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val dim = (if (dark) Color.Black else Color.White).copy(alpha = look.dim)
    val edge = (if (dark) Color.White else Color.Black).copy(alpha = look.edgeAlpha)
    val words = if (dark) Color.White else Color(0xFF14121B)
    Box(
        modifier
            .clip(shape)
            .background(tint)
            .then(if (look.edgeAlpha > 0f) Modifier.border(BorderStroke(HAIRLINE, edge), shape) else Modifier),
    ) {
        if (behind != null && canBlur) {
            Box(
                Modifier.matchParentSize().graphicsLayer { scaleX = BEHIND_SCALE; scaleY = BEHIND_SCALE }.blur(look.blurDp.dp),
                content = behind,
            )
        }
        Box(
            Modifier.matchParentSize().background(dim).drawWithContent {
                drawContent()
                // The top light: one hairline, fading out towards both corners.
                val line = HAIRLINE.toPx()
                drawRect(
                    Brush.horizontalGradient(0f to Color.Transparent, 0.15f to Color.White.copy(alpha = TOP_LIGHT), 0.85f to Color.White.copy(alpha = TOP_LIGHT), 1f to Color.Transparent),
                    topLeft = Offset(0f, 0f),
                    size = Size(size.width, line),
                )
            },
        )
        CompositionLocalProvider(LocalContentColor provides words) { content() }
    }
}

/** A pane over a cover: the cover itself, small, blurred behind it. With no cover it's a plain [GlassPane]. */
@Composable
fun GlassCoverPane(
    coverId: String?,
    modifier: Modifier = Modifier,
    shape: Shape = glassCardShape,
    content: @Composable BoxScope.() -> Unit,
) {
    GlassPane(
        modifier, shape,
        behind = if (coverId == null) null else { { Cover(coverId, GLASS_COVER_PX, Modifier.matchParentSize(), RectangleShape) } },
        content = content,
    )
}

/**
 * A pane's edge and top light alone, in [shape], for a card that fills itself (Home's cards, in their picture's
 * colour): put it after the fill, on a card already clipped to [shape].
 */
@Composable
fun Modifier.glassEdge(shape: Shape): Modifier {
    val look = LocalGlassLook.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val edge = (if (dark) Color.White else Color.Black).copy(alpha = look.edgeAlpha)
    return this
        .then(if (look.edgeAlpha > 0f) Modifier.border(BorderStroke(HAIRLINE, edge), shape) else Modifier)
        .drawWithContent {
            drawContent()
            drawRect(
                Brush.horizontalGradient(0f to Color.Transparent, 0.15f to Color.White.copy(alpha = TOP_LIGHT), 0.85f to Color.White.copy(alpha = TOP_LIGHT), 1f to Color.Transparent),
                topLeft = Offset(0f, 0f),
                size = Size(size.width, HAIRLINE.toPx()),
            )
        }
}

/** The picture behind a pane is asked for this small: it's only ever seen blurred. */
private const val GLASS_COVER_PX = 64

/** The colour of a pane's second line: its words, a little softer. */
val glassSecondLine: Color @Composable @ReadOnlyComposable get() = LocalContentColor.current.copy(alpha = SECOND_LINE)

/**
 * Play, as the look has it: at the look's size and in its style, with a touch area of 48 dp at least however small
 * it's drawn. Every card's Play is this one, at this size: a hero's, a wide card's, one of your sides', Your
 * listening's. Solid is the accent's own circle; Glass a disc of glass with the mark and edge in the accent.
 */
@Composable
fun GlassPlay(playing: Boolean, description: String, modifier: Modifier = Modifier, size: Dp = LocalGlassLook.current.playDp.dp, onClick: () -> Unit) {
    val style = LocalGlassLook.current.playStyle
    if (style == PlayStyle.SOLID) {
        Box(modifier.defaultMinSize(IconSize.TapArea, IconSize.TapArea), contentAlignment = Alignment.Center) {
            RoundPlayButton(playing, description, size, size / 2, onClick = onClick)
        }
    } else {
        val ink = LocalContentColor.current
        // The whole 48 dp (or the disc, when that's larger) takes the press, not only the disc drawn in it.
        Box(
            modifier
                .defaultMinSize(IconSize.TapArea, IconSize.TapArea)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClickLabel = description, onClick = onClick)
                .focusRing(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(ink.copy(alpha = PLAY_GLASS_FILL))
                    .border(BorderStroke(PLAY_EDGE, playBright(Accent, ink)), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, description, Modifier.size(size / 2),
                    tint = playBright(Accent, ink),
                )
            }
        }
    }
}

/**
 * Play on a line of a list: its mark alone, in the colour of the words, so a list of them doesn't shout over the one big
 * Play above. It takes the press over 48 dp. A card's own Play is [GlassPlay].
 */
@Composable
fun QuietPlay(playing: Boolean, name: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val said = if (playing) "Pause $name" else "Play $name"
    Box(
        modifier.size(IconSize.TapArea).clip(CircleShape).clickable(role = Role.Button, onClickLabel = said, onClick = onClick).focusRing(CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, said, Modifier.size(IconSize.Normal), tint = LocalContentColor.current)
    }
}

/**
 * The disc of a Play drawn elsewhere (now playing's, which is slid from) in the look's style: its fill and edge here,
 * its mark in [playDiscMark].
 */
@Composable
internal fun Modifier.playDisc(): Modifier = when (LocalGlassLook.current.playStyle) {
    PlayStyle.SOLID -> background(Accent)
    PlayStyle.GLASS -> background(LocalContentColor.current.copy(alpha = PLAY_GLASS_FILL)).border(BorderStroke(PLAY_EDGE, playBright(Accent, LocalContentColor.current)), CircleShape)
}

/** The colour of Play's mark on [playDisc]. */
internal val playDiscMark: Color
    @Composable @ReadOnlyComposable get() = when (LocalGlassLook.current.playStyle) {
        PlayStyle.SOLID -> OnAccent
        PlayStyle.GLASS -> playBright(Accent, LocalContentColor.current)
    }

/**
 * The glass Play's ring and mark: [accent], made light enough to stand out where the words around it ([ink]) are light,
 * so a page whose own Play colour is a dull one (taken from a dark picture) still has a Play that reads as the button.
 * Its hue and how strong it is are kept. On a light page the accent is left as it is.
 */
internal fun playBright(accent: Color, ink: Color): Color {
    if (ink.luminance() < 0.5f) return accent
    val (hue, saturation, lightness) = hslOf(accent)
    if (lightness >= PLAY_BRIGHT_LIGHTNESS) return accent
    return Color.hsl(hue, saturation, PLAY_BRIGHT_LIGHTNESS)
}

private const val PLAY_BRIGHT_LIGHTNESS = 0.62f
private const val PLAY_GLASS_FILL = 0.16f
private val PLAY_EDGE = 1.5.dp

/**
 * A second button on glass (Shuffle, Artist radio): a pill with an icon and a word, in [ink]: the colour of the words
 * around it, or the Problem colour for a button that removes something.
 */
@Composable
fun GlassButton(text: String, icon: ImageVector?, modifier: Modifier = Modifier, ink: Color = LocalContentColor.current, onClick: () -> Unit) {
    Row(
        modifier
            .minimumInteractiveComponentSize()
            .clip(Corner.Round)
            .background(ink.copy(alpha = GLASS_BUTTON_FILL))
            .border(BorderStroke(HAIRLINE, ink.copy(alpha = GLASS_BUTTON_EDGE)), Corner.Round)
            .clickable(role = Role.Button, onClick = onClick)
            .focusRing(Corner.Round)
            .defaultMinSize(minHeight = GLASS_BUTTON_HEIGHT)
            .padding(horizontal = Space.Page),
        horizontalArrangement = Arrangement.spacedBy(Space.Small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(IconSize.Small), tint = ink)
        Text(text, style = TextStyles.Detail.medium, color = ink, maxLines = 1)
    }
}

private const val GLASS_BUTTON_FILL = 0.10f
private const val GLASS_BUTTON_EDGE = 0.22f
private val GLASS_BUTTON_HEIGHT = 40.dp

/** One of the glass look's families: a single file that holds every weight. */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun family(file: Int): FontFamily = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold).map { weight ->
        Font(file, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
    },
)

private val Families: Map<GlassFont, FontFamily> = mapOf(
    GlassFont.RUBIK to family(R.font.rubik),
    GlassFont.NUNITO to family(R.font.nunito),
    GlassFont.GEOLOGICA to family(R.font.geologica),
    GlassFont.MANROPE to family(R.font.manrope),
    GlassFont.ORIGINAL to FontFamily.Default,
    // Poppins has a file for each weight.
    GlassFont.POPPINS to FontFamily(
        Font(R.font.poppins_regular, FontWeight.Normal), Font(R.font.poppins_medium, FontWeight.Medium),
        Font(R.font.poppins_semibold, FontWeight.SemiBold), Font(R.font.poppins_bold, FontWeight.Bold),
        Font(R.font.poppins_extrabold, FontWeight.ExtraBold),
    ),
)

/** The family the look's font is drawn in. */
fun GlassFont.family(): FontFamily = Families.getValue(this)

/** The theme's text styles, each in the look's font ([GlassLook.font]): sizes and weights as they were. */
@Composable
fun GlassType(content: @Composable () -> Unit) {
    val now = MaterialTheme.typography
    val face = LocalGlassLook.current.font.family()
    val set = remember(now, face) {
        Typography(
            displayLarge = now.displayLarge.copy(fontFamily = face), displayMedium = now.displayMedium.copy(fontFamily = face),
            displaySmall = now.displaySmall.copy(fontFamily = face), headlineLarge = now.headlineLarge.copy(fontFamily = face),
            headlineMedium = now.headlineMedium.copy(fontFamily = face), headlineSmall = now.headlineSmall.copy(fontFamily = face),
            titleLarge = now.titleLarge.copy(fontFamily = face), titleMedium = now.titleMedium.copy(fontFamily = face),
            titleSmall = now.titleSmall.copy(fontFamily = face), bodyLarge = now.bodyLarge.copy(fontFamily = face),
            bodyMedium = now.bodyMedium.copy(fontFamily = face), bodySmall = now.bodySmall.copy(fontFamily = face),
            labelLarge = now.labelLarge.copy(fontFamily = face), labelMedium = now.labelMedium.copy(fontFamily = face),
            labelSmall = now.labelSmall.copy(fontFamily = face),
        )
    }
    MaterialTheme(typography = set, content = content)
}


/** The cover of what's playing, for a page's top colour ([PageTopWash]); none with nothing playing. Given at the app's root. */
val LocalPlayingCover = compositionLocalOf<String?> { null }

/**
 * The colour at the top of a page with no picture of its own (Home, Your Library, Search, Settings): a soft wash that runs
 * out into the page, in the colour of the cover of what's playing, or the theme's accent, or not at all, as the Design
 * lab's Page tops says. With nothing playing, Playing song is the accent too. Goes behind the page's content.
 */
@Composable
internal fun PageTopWash(modifier: Modifier = Modifier) {
    val choice = LocalGlassLook.current.pageTop
    if (choice == app.siansa.data.PageTop.NONE) return
    val cover = if (choice == app.siansa.data.PageTop.SONG) LocalPlayingCover.current else null
    // A cover's colour is asked of the app only when there is a cover: a page drawn by itself has none.
    val target = if (cover != null) rememberCoverColor(cover) else Accent
    val colour by animateColorAsState(target, Motion.slow(), label = "pageTop")
    val surface = MaterialTheme.colorScheme.surface
    PageTopWashDrawn(colour, surface, modifier)
}

/** [PageTopWash] as it's drawn, in [colour] over [surface]: three solid colours, strongest at the top. */
@Composable
internal fun PageTopWashDrawn(colour: Color, surface: Color, modifier: Modifier = Modifier) {
    val light = surface.luminance() > 0.5f
    val top = lerp(surface, colour.copy(alpha = 1f), if (light) PAGE_TOP_LIGHT else PAGE_TOP_DARK)
    Box(
        modifier.fillMaxWidth().height(PAGE_TOP_HEIGHT)
            .background(Brush.verticalGradient(0f to top, 0.5f to lerp(surface, top, PAGE_TOP_HALF), 1f to surface))
            .testTag("pageTopWash"),
    )
}

private val PAGE_TOP_HEIGHT = 360.dp
private const val PAGE_TOP_DARK = 0.42f
private const val PAGE_TOP_LIGHT = 0.16f
private const val PAGE_TOP_HALF = 0.4f

/**
 * What's behind now playing, in the Design lab's [style] and [amount] (0 to 1). Every style is made of the cover's own
 * colours ([tones]: its main one and up to two more), each set to a brightness that [amount] alone decides
 * ([playingBrightness]), so a dark cover and a bright one give the same light and white words read the same on both.
 * No style goes to black except Gradient's foot, which is meant to.
 */
@Composable
internal fun PlayingBackdrop(coverId: String?, tint: Color, style: app.siansa.data.PlayingBackground, amount: Float, modifier: Modifier = Modifier, tones: CoverTones? = rememberCoverTones(coverId)) {
    val lights = playingLights(tones, tint, amount)
    when (style) {
        app.siansa.data.PlayingBackground.BLUR -> Box(modifier.fillMaxSize().background(lights[0])) {
            // The cover itself: softer at less, sharper and brighter at more.
            Cover(
                coverId, 300,
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { scaleX = BLUR_SCALE; scaleY = BLUR_SCALE; alpha = if (canBlur) 1f else 0.45f }
                    .then(if (canBlur) Modifier.blur((BLUR_SOFT - (BLUR_SOFT - BLUR_SHARP) * amount).dp) else Modifier),
                RectangleShape,
            )
            // As much shade as this cover needs to come down to the brightness asked for, and no more.
            val average = tones?.average?.takeIf { it != Color.Unspecified }
            // A phone that can't blur shows the cover sharp and dimmed: its bright spots need shade all the more.
            val shade by androidx.compose.animation.core.animateFloatAsState(blurShade(average, amount, sharp = !canBlur), Motion.slow(), label = "blurShade")
            Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black.copy(alpha = shade)) })
        }
        app.siansa.data.PlayingBackground.GRADIENT -> Box(
            modifier.fillMaxSize().drawBehind {
                // The colours side by side and run together at the top, then down into black.
                drawRect(Brush.horizontalGradient(listOf(lights[1], lights[0], lights[2])))
                drawRect(Brush.radialGradient(listOf(lights[0], Color.Transparent), center = Offset(size.width * 0.5f, 0f), radius = size.width * 0.9f))
                val reach = GRADIENT_REACH_LEAST + (GRADIENT_REACH_MOST - GRADIENT_REACH_LEAST) * amount
                drawRect(Brush.verticalGradient(0f to Color.Transparent, reach * 0.35f to Color.Transparent, reach to Color.Black.copy(alpha = 0.92f), 1f to Color.Black))
            },
        )
        app.siansa.data.PlayingBackground.GLOW, app.siansa.data.PlayingBackground.AURA -> {
            val aura = style == app.siansa.data.PlayingBackground.AURA
            // One slow turn, round and back; still when the phone's animations are off.
            // Read while drawing, so a frame of the drift redraws the lights and composes nothing again.
            val moving: State<Float>? = if (motionOn()) {
                rememberInfiniteTransition(label = "glow")
                    .animateFloat(0f, 1f, Motion.ambient(GLOW_TURN_MS, back = true), label = "glowDrift")
            } else null
            val drawn = if (aura) playingAura(tones, tint, amount) else lights
            val ground = if (aura) auraGround(drawn) else glowGround(drawn, amount)
            Box(
                modifier.fillMaxSize().background(ground).drawBehind {
                    drawLights(drawn, moving?.value ?: 0.5f, amount, aura)
                },
            )
        }
    }
}

/** What a glow's three [lights] lie on: the first of them, much darker. */
internal fun glowGround(lights: List<Color>, amount: Float): Color = CoverPaint.asBrightAs(lights[0], playingBrightness(amount) * GLOW_GROUND)

/** The three [lights] of a glow, soft and running together: where they are at [drift] (0 to 1), as wide as [amount] says. */
internal fun DrawScope.drawGlow(lights: List<Color>, drift: Float, amount: Float) {
    val reach = size.maxDimension * (GLOW_REACH_LEAST + (GLOW_REACH_MOST - GLOW_REACH_LEAST) * amount)
    val at = listOf(
        Offset(size.width * (0.1f + 0.5f * drift), size.height * (0.12f + 0.1f * drift)),
        Offset(size.width * (0.95f - 0.5f * drift), size.height * (0.5f - 0.12f * drift)),
        Offset(size.width * (0.25f + 0.3f * drift), size.height * (0.98f - 0.15f * drift)),
    )
    lights.forEachIndexed { i, light ->
        drawRect(Brush.radialGradient(0f to light, 0.45f to light.copy(alpha = 0.75f), 1f to Color.Transparent, center = at[i], radius = reach))
    }
}

/** What Aura's three [lights] lie on: the first of them, darker. */
internal fun auraGround(lights: List<Color>): Color = CoverPaint.asBrightAs(lights[0], brightnessOf(lights[0]) * AURA_GROUND)

/**
 * The three [lights] of Aura: the first, the cover's main colour, over most of it, the other two smaller and see-through
 * at the right and at the foot, so it leads wherever they are at [drift] (0 to 1). As wide as [amount] says.
 */
internal fun DrawScope.drawAura(lights: List<Color>, drift: Float, amount: Float) {
    val wide = size.maxDimension * (AURA_REACH_LEAST + (AURA_REACH_MOST - AURA_REACH_LEAST) * amount)
    fun light(colour: Color, x: Float, y: Float, reach: Float, much: Float) = drawRect(
        Brush.radialGradient(
            0f to colour.copy(alpha = much), 0.4f to colour.copy(alpha = much * 0.7f), 1f to colour.copy(alpha = 0f),
            center = Offset(size.width * x, size.height * y), radius = wide * reach,
        ),
    )
    light(lights[0], 0.2f + 0.3f * drift, 0.2f + 0.1f * drift, 0.8f, 1f)
    light(lights[1], 1f - 0.25f * drift, 0.55f - 0.12f * drift, 0.42f, 0.78f)
    light(lights[2], 0.05f + 0.25f * drift, 0.95f - 0.12f * drift, 0.32f, 0.55f)
}

/** Three [lights] as [aura] has them, or as a glow. */
internal fun DrawScope.drawLights(lights: List<Color>, drift: Float, amount: Float, aura: Boolean) =
    if (aura) drawAura(lights, drift, amount) else drawGlow(lights, drift, amount)

/**
 * The three colours of a glow: [main] and two [others]. Those it lacks are made from its main one: turned in hue, or for a
 * grey the same grey again.
 */
private fun glowColours(main: Color, others: List<Color>): List<Color> {
    fun made(by: Double): Color = if (CoverPaint.isGrey(main)) main else CoverPaint.turned(main, by)
    return listOf(main, others.getOrNull(0) ?: made(GLOW_HUE), others.getOrNull(1) ?: made(-GLOW_HUE))
}

/** The three lights of a glowing card in [strength]: as bright and as full of colour as every other card, a grey's in three shades. */
internal fun cardLights(main: Color, others: List<Color>, strength: CardStrength): List<Color> {
    val shares = if (CoverPaint.isGrey(main)) GREY_LIGHTS else listOf(1.0, 1.0, 1.0)
    return glowColours(main, others).mapIndexed { i, c -> CoverPaint.cardLight(c, strength, shares[i]) }
}

/** What a glowing card's [lights] lie on: the deep end of the first of them. */
internal fun cardGround(lights: List<Color>, strength: CardStrength): Color = CoverPaint.card(lights[0], strength = strength).second

/** How far a card's lights reach, of now playing's range. */
internal const val CARD_GLOW = 0.44f
private val GREY_LIGHTS = listOf(0.82, 1.0, 0.63)

/**
 * The three lights of now playing's background at [amount]: the cover's main colour and its two others, each at the
 * brightness [amount] asks for and stronger in colour as it rises. A cover with fewer colours gets the missing ones
 * from its main one: turned in hue, or for a grey cover a step lighter and a step darker.
 */
internal fun playingLights(tones: CoverTones?, tint: Color, amount: Float): List<Color> {
    val three = glowColours(tones?.main?.takeIf { it != Color.Unspecified } ?: tint.copy(alpha = 1f), tones?.others.orEmpty())
    val grey = CoverPaint.isGrey(three[0])
    val bright = playingBrightness(amount)
    // A grey cover's lights differ in brightness alone: its lightest is as bright as a colour would be, the other two
    // steps under it. None is ever brighter than the amount asks for, so words read on all of them.
    val steps = if (grey) listOf(0.68f, 1f, 0.42f) else listOf(1f, 1f, 1f)
    val chroma = LIGHT_CHROMA_LEAST + (LIGHT_CHROMA_MOST - LIGHT_CHROMA_LEAST) * amount
    return three.mapIndexed { i, c -> CoverPaint.light(c, bright * steps[i], chroma) }
}

/** The three lights of now playing's background with Aura at [amount]: no brighter and no fuller of colour than [playingLights]. */
internal fun playingAura(tones: CoverTones?, tint: Color, amount: Float): List<Color> = CoverPaint.aura(
    tones?.main?.takeIf { it != Color.Unspecified } ?: tint.copy(alpha = 1f), tones?.others.orEmpty(),
    playingBrightness(amount), LIGHT_CHROMA_LEAST + (LIGHT_CHROMA_MOST - LIGHT_CHROMA_LEAST) * amount,
)

/** How bright now playing's background is at [amount], as the eye sees it (0 black, 1 white). */
internal fun playingBrightness(amount: Float): Float = PLAYING_BRIGHT_LEAST + (PLAYING_BRIGHT_MOST - PLAYING_BRIGHT_LEAST) * amount.coerceIn(0f, 1f)

/** A colour's brightness as the eye sees it, 0 to 1, with the screen's curve taken out. */
internal fun brightnessOf(c: Color): Float {
    fun lin(v: Float): Float = if (v <= 0.04045f) v / 12.92f else Math.pow(((v + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
    return 0.2126f * lin(c.red) + 0.7152f * lin(c.green) + 0.0722f * lin(c.blue)
}

/**
 * How much black lies over the blurred cover at [amount]: what brings a cover of [average] colour down to the
 * brightness asked for, a little at least so words have something to stand on, none more for a dark cover. [sharp]:
 * on a phone that can't blur.
 */
internal fun blurShade(average: Color?, amount: Float, sharp: Boolean = false): Float {
    // Not blurred, a picture's bright spots stay as bright as they are: never less than a fair shade over them.
    val least = maxOf(BLUR_SHADE_LEAST * (1f - amount), if (sharp) BLUR_SHADE_SHARP else 0f)
    // A cover not read yet: the least, as for a dark one. The shade then eases to what the cover needs.
    val has = average?.let { brightnessOf(it) } ?: return least
    val want = playingBrightness(amount) * BLUR_HEADROOM
    if (has <= want) return least
    return maxOf(least, 1f - Math.pow((want / has).toDouble(), 1 / 2.2).toFloat()).coerceIn(0f, 0.9f)
}

// The eye's brightness of the background: under 0.183 white words have 4.5 to 1, which the middle (0.18) keeps.
private const val PLAYING_BRIGHT_LEAST = 0.07f
private const val PLAYING_BRIGHT_MOST = 0.29f
private const val LIGHT_CHROMA_LEAST = 24.0
private const val LIGHT_CHROMA_MOST = 64.0
private const val GLOW_HUE = 38.0
private const val GLOW_TURN_MS = 14_000
private const val GLOW_GROUND = 0.3f
private const val GLOW_REACH_LEAST = 0.5f
private const val GLOW_REACH_MOST = 0.85f
private const val AURA_GROUND = 0.6f
private const val AURA_REACH_LEAST = 0.85f
private const val AURA_REACH_MOST = 1.15f
private const val BLUR_SCALE = 1.4f
private const val BLUR_SOFT = 90f
private const val BLUR_SHARP = 28f
private const val BLUR_SHADE_LEAST = 0.2f
private const val BLUR_SHADE_SHARP = 0.3f
// A blurred picture has lighter and darker parts: its average may sit this far above the plain styles'.
private const val BLUR_HEADROOM = 1.25f
private const val GRADIENT_REACH_LEAST = 0.6f
private const val GRADIENT_REACH_MOST = 0.98f


/**
 * A box on a page (a settings group's card, a tile of Settings' first page, a search box): glass, so the page's top
 * colour shows through it, or the theme's solid box colour, as the Design lab's Surfaces says. Every box is filled
 * with this and edged with [glassBoxEdge]; `SurfacePolicyTest` fails on one that isn't.
 */
internal val glassBoxFill: Color
    @Composable @ReadOnlyComposable get() =
        if (surfacesSolid) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.onSurface.copy(alpha = GLASS_BOX_FILL)

/** Whether boxes, tiles, pills and chips are the theme's solid colours, not glass (the Design lab's Surfaces). */
internal val surfacesSolid: Boolean
    @Composable @ReadOnlyComposable get() = LocalGlassLook.current.pills == app.siansa.data.PillStyle.SOLID

/**
 * The thin edge of a glass box ([glassBoxFill]) in [shape]: stronger with the look's Edge, none when that's None; the
 * theme's outline in its place when Boxes › Outline is on.
 */
@Composable
internal fun Modifier.glassBoxEdge(shape: Shape): Modifier {
    // The theme's own outline (Colours › Boxes › Outline) when that is on, and the only line a solid box has.
    if (LocalChoice.current.outline || surfacesSolid) return boxOutline(shape)
    val edge = LocalGlassLook.current.edgeAlpha
    return if (edge <= 0f) this else border(BorderStroke(HAIRLINE, MaterialTheme.colorScheme.onSurface.copy(alpha = GLASS_BOX_EDGE + edge)), shape)
}

/** The colour of a glass box's edge, for a piece that takes a colour and no modifier (a text field): clear when the look's Edge is None. */
internal val glassBoxEdgeColour: Color
    @Composable @ReadOnlyComposable get() {
        if (LocalChoice.current.outline) return MaterialTheme.colorScheme.outline
        if (surfacesSolid) return Color.Transparent
        val edge = LocalGlassLook.current.edgeAlpha
        return if (edge <= 0f) Color.Transparent else MaterialTheme.colorScheme.onSurface.copy(alpha = GLASS_BOX_EDGE + edge)
    }

private const val GLASS_BOX_FILL = 0.07f
private const val GLASS_BOX_EDGE = 0.08f


/** A box filled and edged as the Design lab's Surfaces says, in [shape]: [glassBoxFill] under [glassBoxEdge]. */
@Composable
internal fun Modifier.glassBox(shape: Shape): Modifier = clip(shape).background(glassBoxFill).glassBoxEdge(shape)
