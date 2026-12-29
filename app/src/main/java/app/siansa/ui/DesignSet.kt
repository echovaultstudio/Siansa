package app.siansa.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * The design set's sizes (issue #1726, step 4): corners, icon sizes and text styles, each a short fixed list so every
 * page and the TV look like one app. Spacing has its own scale in Spacing.kt. The whole set, colours included, is
 * written up in docs/design-set.md.
 *
 * DesignSetPolicyTest (app/src/test/java/app/siansa/ui/) fails on any corner, icon size or text size outside these
 * lists. Drawing that must be exact rather than a corner, an icon or text (a speech-bubble shape, a glyph used as a
 * picture, a giant letter behind a card) can say `// shape: exact`, `// icon: exact` or `// text: exact` on its line.
 * A corner or icon call may also carry its mark on the line where the call starts.
 */

/**
 * The four corners. Pick by what the thing is, not by how it looks today:
 *
 * - [Piece] 8 dp: a piece of a row or a small thing: a cover, a tile, a chip, a badge, a thumbnail, a small button.
 * - [Card] 16 dp: something that stands by itself: a card, a banner, a hero, a box of settings, a dialog's content,
 *   a box to type several lines in ([FieldShape.Block]).
 * - [Sheet] 24 dp: something that comes up over the page: a sheet, a big panel, a pad.
 * - [Round]: fully round ends: pills, the search bar and every other one-line box to type in ([FieldShape.Line]),
 *   thin bars and progress lines, round buttons.
 */
object Corner {
    /**
     * [Piece] and [Card] are the look's (Settings › Design lab › Shapes and surfaces › Corners): 8 and 16 dp as they
     * come, both moved by that one slider, from nearly square to round, a piece's always half a card's. They can only be
     * read where something is drawn, so nothing can keep a corner of its own by mistake.
     */
    val Piece: Dp @Composable @ReadOnlyComposable get() = LocalGlassLook.current.pieceCornerDp.dp
    val Card: Dp @Composable @ReadOnlyComposable get() = LocalGlassLook.current.cardCornerDp.dp
    val Sheet = 24.dp

    /** Fully round ends, whatever the size. */
    val Round = RoundedCornerShape(percent = 50)
}

/**
 * A box to type in:
 *
 * - [Line] for one line: fully round ends, as the bars and the pills have them.
 * - [Block] for several lines, where round ends would cut into the words: a card's corners.
 */
object FieldShape {
    val Line = Corner.Round
    val Block: Shape @Composable @ReadOnlyComposable get() = RoundedCornerShape(Corner.Card)
}

/**
 * The three icon sizes, and the smallest place to tap:
 *
 * - [Small] 16 dp: an icon inside text, a chip, a pill or a badge.
 * - [Normal] 24 dp: every other icon: rows, top bars, buttons, menus.
 * - [Big] 32 dp: the main buttons of a player and big round buttons.
 * - [TapArea] 48 dp: the least a button that holds an icon may measure, so it's easy to hit.
 */
object IconSize {
    val Small = 16.dp
    val Normal = 24.dp
    val Big = 32.dp
    val TapArea = 48.dp
}

/**
 * The seven text styles. Pick by what the words are:
 *
 * - [Display]: the biggest words on a page: a hero's title, a big number.
 * - [Headline]: a page's or a card's big title.
 * - [Title]: a page title in the top bar, a sheet's or a dialog's title.
 * - [Heading]: a section heading, a row's main line, a card's name.
 * - [Body]: normal reading text.
 * - [Detail]: a row's second line, a button's or chip's words, notes.
 * - [Small]: the smallest words: a badge, a count, a hint under a field.
 *
 * Weight and colour may change where the words need it (`fontWeight =`, `.copy(fontWeight = …)`); the size comes
 * from the style.
 */
object TextStyles {
    val Display: TextStyle @Composable @ReadOnlyComposable get() = MaterialTheme.typography.displaySmall
    val Headline: TextStyle @Composable @ReadOnlyComposable get() = MaterialTheme.typography.headlineSmall
    val Title: TextStyle @Composable @ReadOnlyComposable get() = MaterialTheme.typography.titleLarge
    val Heading: TextStyle @Composable @ReadOnlyComposable get() = MaterialTheme.typography.titleMedium
    val Body: TextStyle @Composable @ReadOnlyComposable get() = MaterialTheme.typography.bodyLarge
    val Detail: TextStyle @Composable @ReadOnlyComposable get() = MaterialTheme.typography.bodyMedium
    val Small: TextStyle @Composable @ReadOnlyComposable get() = MaterialTheme.typography.bodySmall
}

/** The same style a little bolder, for the words on buttons, chips and labels. */
val TextStyle.medium: TextStyle get() = copy(fontWeight = FontWeight.Medium)
