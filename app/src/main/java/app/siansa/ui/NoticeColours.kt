package app.siansa.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/*
 * Notice colours (issue #1731, step 3 of the design set #1726; the owner, 14 Dec 2026: "icon colours for notices etc I
 * want full control over"). What the app says about itself is one of four kinds, each with its own icon shape and a
 * colour set under Settings › Theme › Notices. The colour marks the icon, or the line that says it; other words stay
 * text and buttons stay the accent.
 */

/** The four kinds of notice. */
enum class NoticeTone(val label: String, val hint: String, val icon: ImageVector) {
    TIP("Tip", "Something to know: a newer Siansa, a hint", Icons.Rounded.Info),
    DONE("Done", "It worked: connected, downloaded", Icons.Rounded.CheckCircle),
    WARNING("Warning", "Look at this: the sync failed, something isn't set up", Icons.Rounded.Warning),
    PROBLEM("Problem", "It went wrong", Icons.Rounded.Error),
}

/** A colour a kind of notice can have: its shade on a dark page and on a light one. Quiet is the hints' grey. */
enum class NoticeColour(val label: String, val dark: Long, val light: Long) {
    BLUE("Blue", 0xFF6CB0FF, 0xFF1F63C4),
    GREEN("Green", 0xFF7FD1A0, 0xFF1E7A46),
    ORANGE("Orange", 0xFFFF9A5C, 0xFFB4500A),
    RED("Red", 0xFFFF7A70, 0xFFC4322B),
    AMBER("Amber", 0xFFFFB547, 0xFF9A5700),
    VIOLET("Violet", 0xFFB9A3FF, 0xFF6A45D9),
    TEAL("Teal", 0xFF5CCFC4, 0xFF1B7A72),
    PINK("Pink", 0xFFF58AB6, 0xFFC2255F),
    QUIET("Quiet", 0xFFB3B3B3, 0xFF5C5C5C);

    /** This colour on [page], in a shade that can be read there as words. */
    fun on(page: Color): Color = shadeOn(Color(if (luminanceOf(page) > 0.18f) light else dark), page, ACCENT_WORDS_CONTRAST)
}

/** The colour of each kind of notice; orange for Warning, not amber, so it isn't taken for the accent. */
data class NoticeColours(
    val tip: NoticeColour = NoticeColour.BLUE,
    val done: NoticeColour = NoticeColour.GREEN,
    val warning: NoticeColour = NoticeColour.ORANGE,
    val problem: NoticeColour = NoticeColour.RED,
) {
    fun of(tone: NoticeTone): NoticeColour = when (tone) {
        NoticeTone.TIP -> tip
        NoticeTone.DONE -> done
        NoticeTone.WARNING -> warning
        NoticeTone.PROBLEM -> problem
    }

    fun with(tone: NoticeTone, colour: NoticeColour): NoticeColours = when (tone) {
        NoticeTone.TIP -> copy(tip = colour)
        NoticeTone.DONE -> copy(done = colour)
        NoticeTone.WARNING -> copy(warning = colour)
        NoticeTone.PROBLEM -> copy(problem = colour)
    }

    /** As it's saved: the four names in the kinds' order. */
    fun format(): String = NoticeTone.entries.joinToString(",") { of(it).name }

    companion object {
        /** [saved] read back; a kind whose name is missing or unknown keeps its own colour. */
        fun parse(saved: String?): NoticeColours {
            val names = saved.orEmpty().split(",").map { it.trim() }
            return NoticeTone.entries.foldIndexed(NoticeColours()) { i, all, tone ->
                NoticeColour.entries.firstOrNull { it.name == names.getOrNull(i) }?.let { all.with(tone, it) } ?: all
            }
        }
    }
}

/** A kind of notice's colour on this page. */
@Composable
@ReadOnlyComposable
fun noticeColour(tone: NoticeTone): Color = LocalChoice.current.notices.of(tone).on(noticePage)

/** The page a notice stands on: now playing's is see-through, and counts as dark. */
private val noticePage: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surface.let { if (it.alpha < 0.5f) Color.Black else it }

/**
 * A kind of notice's colours to pick from, under its icon and name: Settings › Theme › Notices. Nine circles across,
 * each a radio button; the chosen one has a ring.
 */
@Composable
internal fun NoticeColourRow(tone: NoticeTone, chosen: NoticeColour, onPick: (NoticeColour) -> Unit) {
    val page = MaterialTheme.colorScheme.surface
    Column(Modifier.fillMaxWidth().testTag("noticeColour-${tone.name}"), verticalArrangement = Arrangement.spacedBy(Space.Small)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Medium)) {
            Icon(tone.icon, null, tint = chosen.on(page))
            Column {
                Text(tone.label, style = MaterialTheme.typography.bodyLarge)
                Text(tone.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(Modifier.fillMaxWidth()) {
            NoticeColour.entries.forEach { option ->
                val on = option == chosen
                Box(
                    Modifier.weight(1f).height(NOTICE_SWATCH_TAP)
                        .selectable(on, role = Role.RadioButton) { onPick(option) }
                        .semantics { contentDescription = "${tone.label}: ${option.label}" }
                        .testTag("noticeColour-${tone.name}-${option.name}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(NOTICE_SWATCH)
                            .then(if (on) Modifier.border(NOTICE_SWATCH_RING, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                            .clip(CircleShape)
                            .background(option.on(page)),
                    )
                }
            }
        }
    }
}

/**
 * The colours a notice's icon can have, as circles in a row, each a radio button (issue #1733): Auto first, marked
 * "A" in the colour Auto gives ([auto]), then the accent, the Icon colour and the palette's nine. Under Settings ›
 * Home for each kind of notice, and beside a notice of your own's icon.
 */
@Composable
internal fun NoticeIconColourPicker(name: String, picked: String, auto: Color, tag: String, onPick: (String) -> Unit) {
    val chosen = noticeIconChoice(picked)
    Row(Modifier.fillMaxWidth().testTag(tag)) {
        NOTICE_ICON_CHOICES.forEach { option ->
            val on = option.key == chosen.key
            val colour = noticeIconColour(option.key, auto)
            Box(
                Modifier.weight(1f).height(NOTICE_SWATCH_TAP)
                    .selectable(on, role = Role.RadioButton) { onPick(option.key) }
                    .semantics { contentDescription = "$name: ${option.label}" }
                    .testTag("$tag-${option.key.ifEmpty { "AUTO" }}"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(NOTICE_ICON_SWATCH)
                        .then(if (on) Modifier.border(NOTICE_SWATCH_RING, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                        .clip(CircleShape)
                        .background(colour),
                    contentAlignment = Alignment.Center,
                ) {
                    if (option.key.isEmpty()) Text("A", style = MaterialTheme.typography.labelSmall, color = onSelectionColourOf(colour))
                }
            }
        }
    }
}

private val NOTICE_ICON_SWATCH = 20.dp
private val NOTICE_SWATCH = 24.dp
private val NOTICE_SWATCH_TAP = 48.dp
private val NOTICE_SWATCH_RING = 3.dp
