# The design set

How Siansa looks, written down once: the colours and what each one is for, the icons, the notices, the corners, the
icon sizes, the text, the spacing, how controls move and the page buttons. The phone app, the TV app and Siansa Beats' web pages all follow this page, so
they look like one product.

In the app's code the sizes live in `ui/DesignSet.kt` and `ui/Spacing.kt`, and tests fail on anything outside them
(`DesignSetPolicyTest`, `SpacingPolicyTest`). The colours live in `ui/Theme.kt`, `ui/IconColours.kt` and
`ui/NoticeColours.kt`. Siansa Beats' pages use the same values in CSS (in pixels and rem, 1 rem = 16 px).

## Colours: one job each

| Colour | Its job | Where you set it |
|---|---|---|
| **Theme** | Tints pages and boxes only. It never colours a button or a switch. | Settings › Design Lab › Colours |
| **Accent** | Everything you can press and everything that's on, chosen or focused: buttons, switches, the current tab, a focused search bar, sliders. | Settings › Design Lab › Colours |
| **Notices** | Four kinds, each with its own icon and colour (below). The colour marks the icon only: the words stay text, the buttons stay accent. | Settings › Design Lab › Text and icons › Status colours |

Siansa's own colours, used where nothing else is set: black and frost for the page, amber `#FFB547` for the accent.

## Icons

| Group | Colour |
|---|---|
| Normal icons: search, back, close, the three dots, arrows, a row's icon | **Icon colour**: soft grey to start with, one setting (Settings › Design Lab › Text and icons › Icons) |
| Switched on: shuffle, repeat, the timer, pinned, casting, the current tab | Accent |
| Hearts | Red, always. An empty heart takes the Icon colour. |
| Stars | Gold `#FFC93C`. An empty star takes the Icon colour. |
| Notices, sync failed, offline | The four notice colours |
| Remove, delete | The Problem colour |
| The downloaded mark | The Done colour (green) |
| The AI sparkle | Siansa's orange (amber), whatever the accent |
| On a filled button, a cover or a photo | Set by what's behind it (white on a cover, the button's own colour) |
| Icons that take their colour from a cover | Stay as they are |

Every colour is shaded where needed so it can be seen on the page behind it, in light and dark.

## Notices

| Kind | Icon colour (dark / light) | Used for |
|---|---|---|
| **Tip** | Blue `#6CB0FF` / `#1F63C4` | Something worth knowing, a hint |
| **Done** | Green `#7FD1A0` / `#1E7A46` | Something finished or saved |
| **Warning** | Orange `#FF9A5C` / `#B4500A` | Something to look at soon. Orange, not amber, so it isn't mistaken for the accent. |
| **Problem** | Red `#FF7A70` / `#C4322B` | Something went wrong, or can't work |

Each kind's colour can be changed under **Settings › Design Lab › Text and icons › Status colours**, and each of Home's notices can have
its own icon colour under **Settings › Home › Kinds of notice**.

## Corners

Four corners. Pick by what the thing is, not by how it looks today.

**Piece** and **Card** are the look's: **Settings › Design Lab › Shapes and surfaces › Corners** moves them together,
from nearly square (a card's 4 dp) to round (28 dp), a piece's always half a card's. The sizes below are what they are
as the look comes. In the app `Corner.Piece` and `Corner.Card` can only be read where something is drawn, so no page
can keep a corner of its own, and Material's own shapes (a menu, a card, a box to type in) are made from them. **Sheet**
and **Round** stay as they are. The web pages have the sizes as they come.

| Corner | Size | For |
|---|---|---|
| **Piece** | 8 dp / 8 px | A piece of a row or a small thing: a cover, a tile, a chip, a badge, a thumbnail, a small button |
| **Card** | 16 dp / 16 px | Something that stands by itself: a card, a banner, a hero, a box of settings, a box to type several lines in (`FieldShape.Block`) |
| **Sheet** | 24 dp / 24 px | Something that comes up over the page: a sheet, a big panel, a pad |
| **Round** | fully round (`50%` / `999px`) | Pills, the search bar and every other one-line box to type in (`FieldShape.Line`), thin bars and progress lines, round buttons |

## Icon sizes

| Size | | For |
|---|---|---|
| **Small** | 16 dp / 16 px | An icon inside text, a chip, a pill or a badge |
| **Normal** | 24 dp / 24 px | Every other icon: rows, top bars, buttons, menus |
| **Big** | 32 dp / 32 px | The main buttons of a player, big round buttons |
| **Tap area** | 48 dp / 48 px | The least a button with an icon may measure, so it's easy to hit |

A big glyph that works as a picture (a heart filling a tile, the TV's pause sign) isn't an icon size and may be
bigger.

## Text

Seven styles. Weight can change where the words need it (the words on buttons and chips are a little bolder);
the size comes from the style.

| Style | Size / line (sp, px) | Web | For |
|---|---|---|---|
| **Display** | 36 / 44 | 2.25 rem | The biggest words on a page: a hero's title, a big number |
| **Headline** | 24 / 32 | 1.5 rem | A page's or a card's big title |
| **Title** | 22 / 28 | 1.375 rem | A page title in the top bar, a sheet's or a dialog's title |
| **Heading** | 16 / 24, medium | 1 rem, 500 | A section heading, a row's main line, a card's name |
| **Body** | 16 / 24 | 1 rem | Normal reading text |
| **Detail** | 14 / 20 | 0.875 rem | A row's second line, the words on buttons and chips, notes |
| **Small** | 12 / 16 | 0.75 rem | The smallest words: a badge, a count, a hint under a field |

## Spacing

Six steps, picked by what the space is for.

| Step | Size | For |
|---|---|---|
| **Tight** | 4 | A title and its subtitle, an icon and the text right against it |
| **Small** | 8 | Between chips, pills and buttons in a row; inside small things |
| **Medium** | 12 | Between cards and tiles; a cover and the text beside it; inside small cards |
| **Page** | 16 | A page's left and right edges; inside cards and sheets; a heading to what it heads |
| **Section** | 24 | Between the sections of a page |
| **Large** | 32 | Around empty states and loading, and big headers |

The same gap above and below a row of chips, buttons or a badge.

## Wide screens

A tablet, an unfolded phone or a phone on its side is not a bigger phone. `ui/WideScreens.kt` has every size that goes by
the window; no page sizes a cover by the screen's width alone.

- **A page's cover** is most of an upright phone's width, never more than about a third of the window's height, and at
  most 360, so on a tablet the title and Play are on the screen with it.
- **A player** has its cover beside its buttons on a window wider than tall; upright it is at most 560 wide, in the middle.
  Buttons too tall for a low screen are drawn smaller together, never cut off.
- **A grid** is three across below 600 wide, then about one tile for every 160.

## Motion

How the controls move. Every toggle and every pill selector moves the same way. The lengths, curves and springs
everything else moves by are the motion kit's (docs/motion.md), and which control does which job is in the controls
kit (docs/controls.md).

| Control | How it moves |
|---|---|
| **Toggle** | The knob stretches as it slides across, longest halfway, then lands round. The track and knob take the accent's colours when on. |
| **Pill glide** (a row of choices with the chosen one filled, such as Levelling's Off · Smart · Track · Album) | The chosen pill's front edge, on the side it's moving to, sets off first. The back edge catches up, so the pill stretches across and settles on its choice. |
| **Playing bars** (the song playing in a list) | Four rounded bars grow up and down from the middle, each at its own pace, over the song's cover, or in place of its number where the list has no covers. Paused, they spring down into four dots. |

With Android's animations off (Settings › Accessibility › Remove animations), the toggle and the pill jump straight to
where they end, and the playing bars stand still at four heights.

In the phone app these are `SiansaSwitch` and the pill selectors `PickBar` and `MoodSegment` (`ui/Motion.kt`), and
`PlayingBars` (`ui/PlayingBars.kt`). A new
pill selector draws its chosen pill with `rememberPillGlide` and `drawPill`. `DesignSetPolicyTest` fails on a
Material switch or segmented button, so a new one can't move differently by mistake.

## Page buttons

Every page that plays a list (an artist, album, playlist, mix, radio, card or genre) has the same buttons, the **Play dock**,
under its picture and its name and details (an artist's name is on the picture), never over the picture:

| Place | What stands there |
|---|---|
| **Middle** | **Play**, in a round bump (72 dp) that sticks out above and below the bar. Play stays in the middle of the screen. |
| **Far left** | **+**, always. It opens the page's sheet. |
| **Beside Play, left** | The **heart**, where the page has one (an artist, an album, a radio). On a page with nothing for the right (a genre) the heart stands right of Play: **+ · Play · heart**. The heart is the bar's own (`DockHeart`), the same size and colours on every page. |
| **Beside Play, right** | The page's **similar** button (Similar albums, an artist's Radio), or **New picks** (⟳) on a radio. A page with a heart and neither of them (an album with no sound service to find similar ones) has **Add to queue** there. A page with no heart has nothing here: its **New picks** is in the **+** (a card, a mood playlist). |
| **Far right** | **Shuffle**, when the page has songs to play. |

A page's own button beside Play is the bar's `DockButton`, and its heart the bar's `DockHeart`: a page says what
they do, never their size or colour. The same holds for the back arrow (`BackButton`) and the three dots of a menu
(`MoreButton`), in `ui/Common.kt`: no page draws its own (`PageButtonsPolicyTest`, `DockHeartPolicyTest`).

What a page offers is on the bar or in its **+**, never a button of its own over or beside the bar: not in its head, not in
its title bar. `PageButtonsPolicyTest` fails on one.

**A bar never has an empty place.** The heart and the button facing it come together, one on each side of Play, or not at
all: what would stand alone goes in the **+**. So Play stays in the middle and + and Shuffle at the ends. `DockGapTest`
draws every bar with all it can have and fails on a gap. The bar is 40 dp tall with round ends. The bar is glass or the theme's
solid box colour, as the Design Lab's **Surfaces** says, filled and edged as one shape with its bump. An artist with
nothing to play shows the bar without its bump; an album, playlist or mix with no songs keeps Play, greyed out.

On an album, playlist, mix, radio, card or genre page, the head sits under the picture, centred: the name, the line under it (the artist, year and songs,
**Continue from 8**) and a description. The bar comes after it, then what belongs
to the list, at the left edge: the sort, the songs and the sections. As the page scrolls, the head
pushes the picture up while it shrinks and fades, with the same 16 between them all the way; on an artist's page the name
sits on the picture's foot and the two move up together. On every page, a book's too, the bar of buttons stays as it
is until it's near the title bar, so it leaves no empty place, then fades out as it goes under it (`ScrollingButtons`);
gone, it takes no taps.

Every other page has a title bar that isn't over a picture: Search, Your Library, the Portal, Settings and its pages, the lists.
What scrolls under it fades out over 36 dp before it reaches the bar, never at a straight line, and is whole with the page at
its top. The title tucks away as the page scrolls down and is back as soon as it's moved up again; what's used while you
scroll stays, just under the status bar: Search's box, Your Library's chips, the Portal's marks. A title bar with **Save** in it stays whole. In the phone
app that's `HeaderTuck` (`ui/HeaderTuck.kt`): a page's scroll is `pageScroll()`, a lazy list's modifier ends with `underHeader(state)`,
and `HeaderTuckPolicyTest` fails on a page with neither. Home has no title bar, so none of this.

An artist's release types are on their releases heading, not in the head: **All releases ▾** (or the type shown) with
the grid / list switch at its end. Tapped, it opens a pick list of the types, each with how many there are.

A playlist's row in a list ends in the three dots (`PlaylistMoreButton`), which open the **+** sheet of its page, never a
menu of their own. A tile in a grid has none.

The **+** sheet has the same lines in the same order on every page: **Add to Shortcuts** and **Pin as a card** (where the page can be pinned),
**Download** (when it has songs), **Add to queue**, **Add to playlist**. A genre's has only the two pins of these: its list
is too long to download, queue or add whole. What only one page has (an album's Play next, rating and images; **Save as playlist** on every
list Siansa put together: a mix, radio, card, vibe, song path, similar songs or a search's songs; a playlist's Rename,
pictures and Remove; a vibe's Shape your sound (its mix controls), Rename and Delete; a genre's Shuffle) comes after them. A vibe's second pin is **Pin to
Home**, in Pin as a card's place: it shows among Home's mixes, not as a card of its own.

In the phone app these are `PlayDock` (`ui/PlayDock.kt`) and `PageActions` and `PageActionsSheet`
(`ui/PageActions.kt`). A new page with a Play button uses them, with its own buttons in the heart and similar places.

## Exceptions

Drawing that has to be exact rather than a corner, an icon or text (a speech-bubble shape, a thin line, a giant letter
behind a card) is marked in the code with `// shape: exact`, `// icon: exact`, `// text: exact` or
`// spacing: exact`, so it's clear it was meant.
