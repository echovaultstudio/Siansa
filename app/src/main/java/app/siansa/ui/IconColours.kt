package app.siansa.ui

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import app.siansa.mix.Notice

/*
 * Icon colours (issue #1729, step 2 of the design set #1726). Every icon belongs to a group, and the group sets its
 * colour (the owner, 14 Dec 2026: "a global icon colour for things, hearts always red", "Stars should be gold",
 * "Done green", the AI sparkle "siansa orange", "some icons have dynamci colours and that should remain"):
 *
 * - Normal icons (search, back, the three dots, a row's icon): the Icon colour, one setting under Settings › Design lab › Colours.
 *   These are the icons written with no colour of their own, drawn by [Icon] below.
 * - On, chosen or pressed: [Accent], said where the icon is written.
 * - Hearts [HeartRed], stars [StarGold], the downloaded mark [DoneGreen], the AI sparkle [SparkleOrange], remove
 *   and delete [RemoveRed]: the same wherever they are.
 * - On a filled button, on a cover or a picture, or coloured from a cover: as they are. [Icon] leaves alone
 *   whatever isn't in the page's own text colours.
 */

/** The colour of normal icons, chosen under Settings › Design lab › Colours. */
enum class IconShade(val label: String) {
    SOFT("Soft"), TEXT("As text"), ACCENT("Accent");

    companion object {
        fun parse(value: String?): IconShade = entries.firstOrNull { it.name == value } ?: SOFT
    }
}

/** The Icon colour, and the page's two text colours: an icon that would be drawn in either takes [icon] instead. */
internal class IconColours(val icon: Color, val text: Color, val soft: Color)

/** Null where icons keep the colour around them: now playing and the pages over a cover, coloured from the cover. */
internal val LocalIconColours = staticCompositionLocalOf<IconColours?> { null }

/** The Icon colour for [shade] on a page with these text colours. */
internal fun iconColoursOf(shade: IconShade, text: Color, soft: Color, accent: Color) = IconColours(
    icon = when (shade) { IconShade.SOFT -> soft; IconShade.TEXT -> text; IconShade.ACCENT -> accent },
    text = text, soft = soft,
)

/**
 * The colour of an icon written without one, where [content] is the colour around it: the Icon colour on the page
 * itself, and [content] wherever something else set it (white on a cover, the colour on a filled button, a faded
 * one for a button that can't be pressed).
 */
internal fun normalIconColour(content: Color, colours: IconColours?): Color =
    if (colours != null && (content == colours.text || content == colours.soft)) colours.icon else content

@Composable
@ReadOnlyComposable
internal fun iconColour(): Color = normalIconColour(LocalContentColor.current, LocalIconColours.current)

/**
 * The app's icon: Material's, with the Icon colour when no [tint] is given. Files of this package draw it by
 * leaving out Material's import; the TV app imports this one.
 */
@Composable
fun Icon(imageVector: ImageVector, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = iconColour()) =
    androidx.compose.material3.Icon(imageVector, contentDescription, modifier, tint)

@Composable
fun Icon(painter: Painter, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = iconColour()) =
    androidx.compose.material3.Icon(painter, contentDescription, modifier, tint)

@Composable
fun Icon(bitmap: ImageBitmap, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = iconColour()) =
    androidx.compose.material3.Icon(bitmap, contentDescription, modifier, tint)

/** A page over a cover with its own colours (now playing): icons keep the colour around them. */
@Composable
internal fun CoverPageTheme(colorScheme: androidx.compose.material3.ColorScheme, typography: androidx.compose.material3.Typography, content: @Composable () -> Unit) =
    androidx.compose.runtime.CompositionLocalProvider(LocalIconColours provides null) {
        MaterialTheme(colorScheme = colorScheme, typography = typography, content = content)
    }

/** The page an icon stands on, for its shade: now playing's is see-through, and counts as dark. */
private val iconPage: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surface.let { if (it.alpha < 0.5f) Color.Black else it }

/** A liked song, album or artist: red in every theme, in a shade that can be seen on the page. */
val HeartRed: Color
    @Composable @ReadOnlyComposable get() = shadeOn(FavouriteRed, iconPage, ACCENT_MIN_CONTRAST)

internal val Gold = Color(0xFFFFC93C)

/** A star of a rating: gold in every theme. */
val StarGold: Color
    @Composable @ReadOnlyComposable get() = shadeOn(Gold, iconPage, ACCENT_MIN_CONTRAST)

/** Done, and kept on the phone: the Done colour of the notices (green until it's set, issue #1731). */
val DoneGreen: Color
    @Composable @ReadOnlyComposable get() = noticeColour(NoticeTone.DONE)

/** Made by Siansa: Siansa's own orange, whatever the accent. */
val SparkleOrange: Color
    @Composable @ReadOnlyComposable get() = shadeOn(Brand.Amber, iconPage, ACCENT_MIN_CONTRAST)

/** What a notice's icon is, for its colour. */
enum class NoticeIconGroup { HEART, STAR, PROBLEM, TIP, NEW, FIRE, BOLT, MOON, PARTY, EXPLORE, PLAIN }

/**
 * A notice's icon's group, for the colour it has on Auto: a heart red, a star gold, what went wrong red, a newer Siansa
 * blue, what's new green, and fire, bolt, moon, party and compass each a colour that suits it. The rest take the accent.
 */
fun noticeIconGroup(notice: Notice): NoticeIconGroup {
    val icon = noticeIcon(notice)
    return when {
        icon == NoticeIcons.of("heart") -> NoticeIconGroup.HEART
        icon == NoticeIcons.of("star") -> NoticeIconGroup.STAR
        notice.kind == app.siansa.mix.NoticeKind.NEEDS_YOU -> NoticeIconGroup.PROBLEM
        notice.kind == app.siansa.mix.NoticeKind.UPDATE -> NoticeIconGroup.TIP
        notice.kind == app.siansa.mix.NoticeKind.NEW_ALBUMS || notice.kind == app.siansa.mix.NoticeKind.NEW_ARTISTS -> NoticeIconGroup.NEW
        icon == NoticeIcons.of("new") -> NoticeIconGroup.NEW
        icon == NoticeIcons.of("fire") -> NoticeIconGroup.FIRE
        icon == NoticeIcons.of("bolt") -> NoticeIconGroup.BOLT
        icon == NoticeIcons.of("moon") -> NoticeIconGroup.MOON
        icon == NoticeIcons.of("party") -> NoticeIconGroup.PARTY
        icon == NoticeIcons.of("explore") -> NoticeIconGroup.EXPLORE
        else -> NoticeIconGroup.PLAIN
    }
}

/** What a notice's icon can be coloured: Auto, the accent, the Icon colour, or one of the palette's colours. */
class NoticeIconChoice(val key: String, val label: String)

/** Every choice, Auto first. Its key is what's saved; "" is Auto. */
val NOTICE_ICON_CHOICES: List<NoticeIconChoice> =
    listOf(NoticeIconChoice("", "Auto"), NoticeIconChoice("ACCENT", "Accent"), NoticeIconChoice("ICON", "Icon colour")) +
        NoticeColour.entries.map { NoticeIconChoice(it.name, it.label) }

/** The choice saved as [key]; what can't be read is Auto. */
fun noticeIconChoice(key: String?): NoticeIconChoice = NOTICE_ICON_CHOICES.firstOrNull { it.key == key?.trim() } ?: NOTICE_ICON_CHOICES.first()

/**
 * The colour of a notice's icon (issue #1733; the owner, 14 Dec 2026: "I want colour picker for the icons"): the one
 * picked for it under Settings › Home, or, on Auto, the one that suits its icon. The colours themselves are the
 * theme's: change the accent, the Icon colour or what Blue is there, and every notice that wears it follows.
 */
@Composable
@ReadOnlyComposable
fun noticeIconColour(notice: Notice): Color = noticeIconColour(notice.colour, autoNoticeIconColour(notice))

/** [picked] as a colour on this page; [auto] when it's Auto. */
@Composable
@ReadOnlyComposable
fun noticeIconColour(picked: String?, auto: Color): Color = when (val key = noticeIconChoice(picked).key) {
    "" -> auto
    "ACCENT" -> Accent
    "ICON" -> LocalIconColours.current?.icon ?: MaterialTheme.colorScheme.onSurfaceVariant
    else -> NoticeColour.valueOf(key).on(iconPage)
}

/** Auto: the colour that suits a notice's icon (the owner, 14 Dec 2026: "the heart symbol on notices is not red"). */
@Composable
@ReadOnlyComposable
fun autoNoticeIconColour(notice: Notice): Color = when (noticeIconGroup(notice)) {
    NoticeIconGroup.HEART -> HeartRed
    NoticeIconGroup.STAR -> StarGold
    NoticeIconGroup.PROBLEM -> noticeColour(NoticeTone.PROBLEM)
    NoticeIconGroup.TIP -> noticeColour(NoticeTone.TIP)
    NoticeIconGroup.NEW -> noticeColour(NoticeTone.DONE)
    NoticeIconGroup.FIRE -> NoticeColour.ORANGE.on(iconPage)
    NoticeIconGroup.BOLT -> NoticeColour.AMBER.on(iconPage)
    NoticeIconGroup.MOON -> NoticeColour.VIOLET.on(iconPage)
    NoticeIconGroup.PARTY -> NoticeColour.PINK.on(iconPage)
    NoticeIconGroup.EXPLORE -> NoticeColour.TEAL.on(iconPage)
    NoticeIconGroup.PLAIN -> Accent
}
