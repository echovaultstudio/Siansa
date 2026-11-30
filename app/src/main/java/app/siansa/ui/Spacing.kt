package app.siansa.ui

import androidx.compose.ui.unit.dp

/**
 * The spacing scale: every gap and padding in the app is one of these six steps, so all pages share one
 * rhythm (the spacing policy, issue #160). Pick by what the space is for, not by how it looks today:
 *
 * - [Tight] 4 dp: a title and its subtitle, an icon and the text right against it.
 * - [Small] 8 dp: between chips, pills and buttons in a row; inside small things (a chip, a badge).
 * - [Medium] 12 dp: between cards and tiles; an icon or cover and the text beside it; inside small cards.
 * - [Page] 16 dp: a page's left and right edges; inside cards and sheets; a heading to what it heads.
 * - [Section] 24 dp: between the sections of a page.
 * - [Large] 32 dp: around empty states and loading, and big headers.
 *
 * One named place: [BelowPlayButton], the room under a row with the big round Play button before the songs it
 * plays, so the first song (marked when it's playing) never touches the button. That row is always
 * [PlayButtonRow], which leaves this room; `SpacingPolicyTest` fails on a big Play button drawn anywhere else.
 *
 * `SpacingPolicyTest` fails on a raw dp number in `padding`, `spacedBy`, `PaddingValues` or `Spacer` in the
 * UI code. Pixel-exact drawing that isn't spacing (a ring around a selected swatch, a hairline, a thumb's
 * offset) can say so with `// spacing: exact` on that line.
 */
object Space {
    val Tight = 4.dp
    val Small = 8.dp
    val Medium = 12.dp
    val Page = 16.dp
    val Section = 24.dp
    val Large = 32.dp

    /** Under a row with the big round Play button, before what it plays: [Page]. */
    val BelowPlayButton = Page
}

/**
 * Home's two corners (the owner, 30 Nov: one value each, after the sweep found big cards at 14, 16, 18 and 22 dp and
 * small pieces at 6, 8 and 10): a card that stands by itself, and a piece in a row (a cover, a tile, a slim card).
 */
object Corner {
    /** A big card: a banner, a hero, Today's mix, a book, Your listening, a memory. */
    val Card = 16.dp
    /** A piece of a row: a cover, a tile, a shortcut, a sleeve, a play button's slim card. */
    val Piece = 8.dp
}

/** A tile of a row on Home, wide: albums, playlists, artists, radios and genres alike (they were 150, 140 and 130). */
val HOME_TILE = 140.dp
