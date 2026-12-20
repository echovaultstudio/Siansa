package app.siansa.ui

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

/** A plain pane's fill, for a card with no picture or colour of its own: the theme's box colour under [glassEdge]. */
@Composable
fun Modifier.glassPlain(shape: Shape): Modifier = background(MaterialTheme.colorScheme.surfaceContainerHigh, shape).glassEdge(shape)

/**
 * The picture [coverId] behind a card's content, blurred and dimmed as a pane has it: the first thing in the card's
 * box. Nothing where there's no picture or no blur (before Android 12): the card's own fill shows.
 */
@Composable
fun BoxScope.GlassBackdrop(coverId: String?) {
    if (coverId == null || !canBlur) return
    val look = LocalGlassLook.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Cover(coverId, GLASS_COVER_PX, Modifier.matchParentSize().graphicsLayer { scaleX = BEHIND_SCALE; scaleY = BEHIND_SCALE }.blur(look.blurDp.dp), RectangleShape)
    Box(Modifier.matchParentSize().background((if (dark) Color.Black else Color.White).copy(alpha = look.dim)))
}

/** The picture behind a pane is asked for this small: it's only ever seen blurred. */
private const val GLASS_COVER_PX = 64

/** The colour of a pane's second line: its words, a little softer. */
val glassSecondLine: Color @Composable @ReadOnlyComposable get() = LocalContentColor.current.copy(alpha = SECOND_LINE)

/**
 * Play, as the look has it: at the look's size and in its style, with a touch area of 48 dp at least however small
 * it's drawn. Solid is the accent's own circle; Glass a disc of glass with the mark and edge in the accent; Tinted
 * glass washed with the accent, the mark in the colour of the words around it.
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
        val glass = style == PlayStyle.GLASS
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
                    .background(if (glass) ink.copy(alpha = GLASS_BUTTON_FILL) else Accent.copy(alpha = PLAY_TINT))
                    .border(BorderStroke(PLAY_EDGE, Accent.copy(alpha = if (glass) PLAY_EDGE_GLASS else PLAY_EDGE_TINTED)), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, description, Modifier.size(size / 2),
                    tint = if (glass) Accent else ink,
                )
            }
        }
    }
}

/**
 * The disc of a Play drawn elsewhere (now playing's, which is slid from) in the look's style: its fill and edge here,
 * its mark in [playDiscMark].
 */
@Composable
internal fun Modifier.playDisc(): Modifier = when (LocalGlassLook.current.playStyle) {
    PlayStyle.SOLID -> background(Accent)
    PlayStyle.GLASS -> background(LocalContentColor.current.copy(alpha = GLASS_BUTTON_FILL)).border(BorderStroke(PLAY_EDGE, Accent.copy(alpha = PLAY_EDGE_GLASS)), CircleShape)
    PlayStyle.TINTED -> background(Accent.copy(alpha = PLAY_TINT)).border(BorderStroke(PLAY_EDGE, Accent.copy(alpha = PLAY_EDGE_TINTED)), CircleShape)
}

/** The colour of Play's mark on [playDisc]. */
internal val playDiscMark: Color
    @Composable @ReadOnlyComposable get() = when (LocalGlassLook.current.playStyle) {
        PlayStyle.SOLID -> OnAccent
        PlayStyle.GLASS -> Accent
        PlayStyle.TINTED -> LocalContentColor.current
    }

private const val PLAY_TINT = 0.32f
private const val PLAY_EDGE_GLASS = 0.9f
private const val PLAY_EDGE_TINTED = 0.7f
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

/**
 * The disc (or, round a word too, the pill) of glass behind a button that floats over a picture or a blurred page,
 * so its mark reads on any cover (docs/glass/rules.md › Buttons). Put it after the clip to [shape]. A button in a
 * list or a row on a plain page has none.
 */
fun Modifier.glassDisc(ink: Color = Color.White, shape: Shape = CircleShape): Modifier =
    background(ink.copy(alpha = GLASS_BUTTON_FILL), shape).border(BorderStroke(HAIRLINE, ink.copy(alpha = GLASS_BUTTON_EDGE)), shape)

/** A round button of glass with one mark, as wide as its touch area: for over a picture or a blurred page. */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    description: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    iconSize: Dp = IconSize.Normal,
    onClick: () -> Unit,
) {
    val ink = LocalContentColor.current
    Box(
        modifier
            .size(IconSize.TapArea)
            .clip(CircleShape)
            .glassDisc(ink)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .focusRing(CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, Modifier.size(iconSize), tint = ink.copy(alpha = if (enabled) 1f else GLASS_ICON_OFF))
    }
}

private const val GLASS_ICON_OFF = 0.38f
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
