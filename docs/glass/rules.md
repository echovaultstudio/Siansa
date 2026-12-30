# Glass: the rules

**Status: a proposal. See [Glass](README.md).** Sizes are in dp. Where a number may still change in the Design Lab,
it says *(lab)*.

## The idea

Everything that stands by itself is a pane of glass with the same edge and top light. A card of a mix shows that mix's
cover going out into the cover's own colour; the bars at the bottom show the page behind them. One frame, and only what's
in it changes.

## The pane

| Part | Rule |
|---|---|
| **Behind it** | A card: its colour (below). The bars: the page, blurred. Anything else: the box colour of the theme. |
| **Dim** | A dark layer over the blur, strong enough that white text on it always reads (4.5 : 1 at least, 3 : 1 for big titles). *(lab)* |
| **Edge** | A 1 dp line, white at 13 % as Siansa comes. *(lab)* |
| **Top light** | A 1 dp lighter line along the top edge only, white at 18 %. |
| **Corner** | Card (16) for a card, banner, hero, box of settings or dialog body. Piece (8) for a tile, a small card, a cover. Round for a pill. Sheet (24) for a sheet's top corners. |
| **Inside** | Page (16) to every edge. Medium (12) between a cover and its text. |

No card shows its picture blurred behind it: how strong such a card looked depended on its cover, so no two matched. Before
Android 12 there is no blur, so the bars are solid.

## Type

One family at a time, in four weights (400, 500, 600, 700): **Original** (the phone's own font) as Siansa's own, or **Rubik**, **Nunito**,
**Geologica**, **Manrope** or **Poppins** from the Design Lab. The sizes are the design set's; only the face and weights change.

| Style | Size / line | Weight | Used for |
|---|---|---|---|
| Display | 36 / 44 | 700 | A big number |
| Tab title | 28 / 36 | 700 | Search and Your Library at the top of their tab |
| Headline | 24 / 32 | 700 | An album's or artist's name on its page |
| Card title | 22 / 28 | 700 | A hero's or big card's name |
| Section | 20 / 28 | 600 | A section heading on a page |
| Heading | 16 / 24 | 600 | A bar's title, a dialog's title, a small card's name |
| Row | 14 / 20 | 600 | A row's or tile's first line |
| Detail | 13 / 18 | 400 | A card's line under its name |
| Small | 12 / 16 | 400 | A row's or tile's second line |
| Kicker | 11 / 16 | 600, capitals, spaced 1.3 | The small line over a card's name, a group's heading |

## The card colour

Every card has one colour rule: a hero, a tile, a shortcut, a list's pane, a radio, a genre, a cover Siansa Beats drew, Your
listening, On this day.

| Part | Rule |
|---|---|
| **Whose colour** | The picture on the card. No picture (a radio, a genre): the card's own. A list's pane: its first line with a colour, else that of the list's first eight; it's grey only when all of those are. Home's Colour, or the row's own, can make it Glow or Aura (the picture's colours as three soft lights) or None: a box of the page's, glass or solid as Surfaces says (`glassBoxFill`, `glassBoxEdge`), under the theme's inks, and no box at all where the words stand on the picture's fade (`plainCardPaint`). The square of a shortcut without a cover keeps its own colours there, as a cover would (`NoCoverSquare`). |
| **How it's found** | `CoverPaint.read`, with Material Color Utilities (the tool behind Android's dynamic colours), for every page of the phone and the TV: the colour seen most, a lively one counting for more. No page reads or mixes a picture's colour itself (`CoverPaintPolicyTest`). |
| **How it's painted** | The colour's hue at a set brightness and strength: tone 48 at the top left, 24 at the bottom right, chroma 52. Tone is brightness as the eye sees it, so a yellow card is as bright as a blue one. A grey cover gives a grey card, tone 34 at most. |
| **Glow** | Its lights at the same tone and chroma as any other card, on the card's deep end. |
| **Aura** | Soft lights as Glow's, calmer (`CoverPaint.aura`): the main colour over most of the card, no colour much fuller than on the picture, dark ones darker, and none made up. Never brighter than a card. |
| **Home's Intensity** | Home's cards alone go down from there to tone 24 and 8, chroma 16 (`CardStrength`). 100 is the most: any stronger and small white words can't be read. |
| **Words** | White, on every card, 4.5 to 1 at least. |
| **The picture's fade** | A hero's, on every card with its picture at its top: into the card's own colour, at the same height over the words (`cardFoot`, `heroFade`). With Colour None into the page: the picture is cut out there, not painted over (`meltLayer`), so the page's top colour shows, and nothing is made darker under dark words. |
| **Theme** | The same on a light page as on a dark one. |

In code: `CoverPaint`, `CardStrength`, `cardPaint`, `cardFill`.

## Buttons

| Button | Rule |
|---|---|
| **Play** | A disc of glass with its mark and its edge in the accent; on now playing and on a page of songs, in the cover's colour (below). 72 on now playing, 56 on a page of songs, 52 on a hero, 44 on a card and the mini player, 32 on a tile. Bottom right of whatever it plays, always. On a line of a list it's quiet: the mark alone in the colour of the words, in a list as on a hero's lines, so the one filled Play stands out. The Design Lab can draw it Solid (filled with the accent) or Tinted instead. |
| **Second buttons** | Glass: a pill 40 high with icon and word (Shuffle, Artist radio), or an icon alone (like, download, more). |
| **An icon button** | Its mark alone, with no disc or ring behind it, over a picture too: now playing's close, more, lyrics, where it plays and queue, and back and more over an album's or artist's picture. Play is the only button on a disc. |
| **Text button** | A word in the accent, no box (See all, Undo, Cancel). |
| **Removes something** | The same glass pill, its word and edge in the Problem colour. Every Remove, Delete, Clear and Sign out. |
| **Touch area** | 48 at least, whatever the drawn size. |

## What's chosen is the accent

The tab you're on, the chip that's on, the picked choice in a bar, a switch that's on, the playing song's name and
its bars, a slider's filled part. Nothing else is filled with the accent.

- **Pick one**: a glass bar, the picked choice an accent pill that glides. Up to four choices.
- **Pick several, or filter**: glass chips 36 high, the ones that are on filled.
- **Switch**: `SiansaSwitch`, unchanged.
- **Slider**: a 4 dp line, filled in the accent, a round knob.

## Bars that float

One shape for all of them, a glass pill:

| Bar | Height |
|---|---|
| A content page's title bar (back, the title in the middle, more) | 56 |
| The search box, on every page that has one | 52 |
| The mini player | As set under Navigation › Mini player › Size |
| The tabs | 60 |

Every content page has the title bar. Home, Search, the Portal and Your Library have their tab title instead. Settings and its pages have the title bar
too.

The Portal's three parts are pages side by side. Its title is the name of the page shown, at the Headline size, and only
that: each name goes with its page as it's swiped. Under it stands a short mark for each page, the one you're on long and in
the accent, the others softer, changing over with the finger. It's only for whole pages; a choice on a page is a bar.

## Rows, tiles and sections

- **A song row**: 56 high at least, a 48 cover with the Piece corner, its name and a second line, then the time and
  the three dots. The playing song's name is in the accent, with the bars.
- **An album, playlist or artist row** (Your Library, lists): 68 high, a 56 cover. An artist's picture is round.
- **A tile**: a cover with the Piece corner, the name and one line under it. An artist's is round, its words centred.
- **A section**: its heading, 12 under it, then its content; 24 between sections.
- **A page's top**, on an album, playlist, artist, mix, radio, card or book page: the picture large and centred over the
  page's own soft colour, then the name, the line of details and a description, centred, then the Play
  bar (Play in its middle; on a radio, New picks right of it; never an empty place). The sort stays at the left, under the bar; an artist's release types are on the releases
  heading. As the page scrolls, the head pushes the picture up while it shrinks and fades, 16 between them all the way.
  A genre has the same; a book page keeps its own layout, and its cover moves the same way.

## Sheets, dialogs and messages

- **Sheet**: glass, 24 at its top corners, a handle, the page behind it dimmed. The same on every page, now playing's
  included.
- **Dialog**: a glass card with a 24 corner: a Heading, a line or two, and its buttons at the right, the one that acts
  last.
- **Message**: a glass strip with an icon in its status colour, a line, and at most one text button.
- **Empty page**: an icon, a Heading, one line and at most one glass button, centred, with Large (32) around it.
- **Loading**: grey shapes where the rows will be. A spinner only for something you pressed.

## Colours that stay as they are

| What | Its colour |
|---|---|
| The accent | Whatever Settings › Design Lab › Colours says. Amber is only the start. |
| Hearts | Red (on now playing, the cover's colour, as above) |
| Stars | Gold |
| The downloaded mark, a finished tick | The Done colour |
| Notices and status | The four status colours of Settings › Design Lab › Text and icons |
| Siansa Beats' name | Its S in amber |
| A server's name and logo | Its own: OpenSubsonic yellow, Emby green, Jellyfin purple |
| The cover's colour | Always: now playing's seek bar, Play and heart, and Play on every page of songs, take a soft colour from the cover, worked out as today. There is no switch for it |

## Motion

Three lengths, in `Motion.kt`, used everywhere a length is given: **Fast** 120 ms (a press, a colour), **Normal**
240 ms (something appears, moves or changes size), **Slow** 400 ms (a page's colours, a cover's fade). Sheets rise on
Siansa's own spring. Pill selectors glide and switches stretch, as today.

## Now playing

Today's layout, in the one look:

1. The top row: close, what it's playing from, more.
2. The cover.
3. The name and artist, with the heart.
4. The seek bar.
5. Repeat, previous, Play, next, add to playlist.
6. Lyrics, where it's playing, the queue.

The six parts are spaced evenly down the screen, whatever its height.

- **A drag left on the name and artist** slides the cover out and the second page in, in the cover's place, with the
  finger, as Search and Discover move (moved by hand, not by a pager, which would cut the cover off at its edges). The page is the artist, a thin line, then the song, on the player's own
  background with no panes; it scrolls when there's more than fits. Every other part stays where it is, the name
  included. A drag right on the name or on the page goes back. There is no page indicator: About this song in the
  menu opens the page too.
- The cover's corners are a card's, from the look.
- **A swipe up** brings the queue up over the player with the finger. Let go after a little way and it carries on up:
  it only goes back down when the finger leaves going quickly down. On the second page itself a swipe up scrolls the page.
- **A pull down on the second page** moves the player less than the finger (four tenths), and closes it by how far it
  went, not how fast; a drag that scrolled the page never moves the player. So reading it doesn't close now playing.
- **Held, the cover** opens the song's menu, the ⋮'s.
- **Lyrics** take the cover's place in one soft change (`LyricsInPlace`); nothing else on the page moves. A pull down
  on them closes the lyrics, never the player.
- **Press and hold buzzes once, everywhere**, as its action starts (`ui/Hold.kt`): anything tapped and held is
  `holdClickable`, and `HoldPolicyTest` fails on a hold without the buzz.
- **A swipe on the cover** still changes the song. Slides from Play are unchanged.

## Album, playlist, mix and artist pages

- **The title bar** that comes in as the page scrolls is one flat colour, the page's own, down to its lower edge, with a
  hairline under it (Material's top app bar once a page has scrolled). What scrolls is cut at that edge: nothing shows
  through the bar. It comes and goes with the page's title, in one step.
- The page is in the look's font, its name included (the name is measured in that font, so it fits its line).
- The picture at the top has a card's corner, from the look; an artist's stays round.
- Play is in the look's Play style, as now playing's. The second buttons are their marks alone.
- The glass Play's ring and mark are the accent made light enough to stand out on a dark page (its hue kept), so a
  page whose own colour comes from a dull picture still has a Play that reads as the button.
- **Surfaces are one choice** (the Design Lab's Surfaces, Glass or Solid) for every box, tile, pill and chip: a box is
  `glassBoxFill` with `glassBoxEdge` (or `Modifier.glassBox`), a pill `glassPillFill`, a chip `SiansaChip`.
  `SurfacePolicyTest` fails on one filled by hand. **The font** is set once, at the app's root.
- **Every pill that isn't chosen is glass** (`glassPillFill`, `glassPillEdge`): Your Library's filters, Home's notices
  and the Only downloaded pill. A row with more than fits fades out at its end; there is no arrow.
- **Release types** are a heading, not pills: what shows (**All releases ▾**) in the heading's own words, with the grid
  / list switch at its end; tapped, a pick list of the types with their counts. "Show more" stays a word.
- **A row of pills that goes on off the right edge** fades itself out there (`fadesOutAtEnd`). Never a strip of the
  page's colour laid over it: the page behind is rarely one colour.
- **Every cover**, in a row, a tile or a list, has a piece's corner from the look: Corners in the Design Lab moves them
  all. A caller that gives a cover its own shape (round for an artist) keeps it.
- **Every Piece and every Card corner is the look's** (`Corner.Piece`, `Corner.Card`): a card, a tile, a badge, a small
  button, a box to type several lines in, and what Material draws by itself (`lookShapes`). Pills, the search bars and
  sheets keep their shape. `CornersTest` keeps it so.

## Pages with no picture of their own

- **Home, Your Library, Search (Discover too) and every Settings page** have a soft wash at their top (`PageTopWash`): three solid colours,
  strongest at the top, out into the page. Its colour is the playing song's cover's, the theme's accent, or there is
  none, as the Design Lab's Page tops says; one choice for every page.
- **A box on these pages** (a settings group's card, a tile of Settings' first page, the search box) is glass
  (`glassBoxFill`, `glassBoxEdge`): a faint fill in the colour of the words with a thin edge that follows the look's
  Edge. Cards and tiles have a card's corner from the look; the two search boxes keep their own round shape. Search's radio tiles and Your Library's coloured tiles keep their colours under the glass edge.
- **An artist's page** carries its picture's colour on down the page under it (three solid colours again), fading as the
  picture scrolls away. The Design Lab can turn it off.
- **An album's, playlist's, mix's or radio's page** has its cover's colour running down into it (`pageWash`), or with the
  Design Lab's Aura two more of the cover's colours on it as soft lights (`pageAura`), each on the same fade, so words
  read on them as on the one colour.
- **Now playing's background** is one of four (`PlayingBackdrop`): Glow, Aura, Blur or Gradient, with one amount. Each is
  made of the cover's own colours: its main one and up to two more it has a lot of (`CoverTones.others`).
- **Brightness is set, not mixed down.** Each colour is brought to the brightness the amount asks for
  (`toBrightness`, `playingBrightness`), so a dark cover and a bright one give the same light. No layer of black lies
  over the background, and nothing but Gradient's foot goes to black. Up to half, white words keep 4.5 to 1 on it;
  above that it shines and they keep 3 to 1.
- **Lyrics and the cover change places** in one crossfade (`CoverOrLyrics`): both stay in place, one comes in as the
  other goes, with no gap. The cover on now playing has no shadow, so only the picture fades and nothing
  around it changes.

## What isn't redrawn

- **Home's top row**: the notices and the round menu button. The button shows the login's picture, with the accent
  ring while the source filter hides music.
- **The mini player's choices**: its buttons and their order, its size, its opacity, swipes.
- **Every setting**: none is removed. [Settings and states](states.md) lists them.

## Light and dark

Both. In dark, a pane is its picture blurred and dimmed, with white text. In light, the same picture blurred and
lightened, with dark text; the edge is black at 8 % and the top light is white. Now playing and the pages with a
picture at their top (album, artist, mix) keep their picture's colours in both, as today. Every piece is drawn and
screenshot-tested in both.

## Theme › Boxes

A pane with a picture behind it takes its colour from the picture, so **Colour** and **Brightness** don't change it.
They keep setting the panes that have no picture: the boxes of the settings pages, sheets, dialogs and menus.
**Outline** becomes the glass edge, on every pane: on draws it, off leaves only the top light.

## Decided

1. **Fewer picture and colour choices**: the ones that don't sit in a pane are retired. Which, in
   [states](states.md#pictures-and-colours-what-stays).
2. **Light and dark**, both (above).
3. **Theme › Boxes**: as above.
4. **Now playing** is the one layout here, with the info page a swipe away. The earlier look of
   Settings › Player › Buttons is retired.
5. **Dynamic colours are always on.** The switch in Settings › Design Lab › Colours goes.

6. **The font is the phone's own**, as Siansa always had, and **Play is Solid**; the Design Lab also offers Rubik,
   Nunito, Geologica, Manrope and Poppins (Latin only), and the Glass Play. Each is one file for every weight, with Latin and Cyrillic letters; Geologica and Manrope have Greek
   too, and with the others a Greek name shows in the phone's own font. A font's script list is checked before it
   goes in.
7. **Siansa Beats' drawn covers** get one frame with a few fillings, drawn by Siansa Beats.

## The Design Lab

Settings › Design Lab holds every setting of the look, by what it changes: the whole app (Colours; Text and icons;
Shapes and surfaces; Play button), then what belongs to one kind of page (Now playing, Home, an artist's colour, Page
tops, the status bar). Shapes and surfaces and Play button have a live preview and a few sliders, each held to a range in which text still reads and touch areas stay 48:

| Slider | Sets |
|---|---|
| Corner | Card and Piece together, from square to round, wherever either is drawn |
| Edge | The line around a pane, from none to clear |
| Play size | Play on cards and pages, within its sizes |
| Play style | Solid or Glass (a choice, not a slider) |

**Back to Siansa's look** puts every slider back. What's set is kept with the login's settings, so a backup brings it
back.

Later: a look (these sliders with the theme's colours) saved as a short code or file to pass on, and brought in the
same way. A look brought in can only hold values the sliders allow.
