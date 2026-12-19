# Glass: the rules

**Status: a proposal. See [Glass](README.md).** Sizes are in dp. Where a number may still change in the Design lab,
it says *(lab)*.

## The idea

Everything that stands by itself is a pane of frosted glass over its own picture. A card of a mix shows that mix's
cover, blurred, behind the glass; the bars at the bottom show the page behind them. One frame, and only what's in it
changes.

## The pane

| Part | Rule |
|---|---|
| **Behind it** | The item's own picture, enlarged and blurred. No picture (a setting, a genre, a radio): the item's own colour, else the box colour of the theme. |
| **Dim** | A dark layer over the blur, strong enough that white text on it always reads (4.5 : 1 at least, 3 : 1 for big titles). *(lab)* |
| **Edge** | A 1 dp line, white at 10 %. |
| **Top light** | A 1 dp lighter line along the top edge only, white at 18 %. |
| **Corner** | Card (16) for a card, banner, hero, box of settings or dialog body. Piece (8) for a tile, a small card, a cover. Round for a pill. Sheet (24) for a sheet's top corners. |
| **Inside** | Page (16) to every edge. Medium (12) between a cover and its text. |

The blur is made once per picture, from a small copy of it, and kept: a list never blurs while it scrolls. Before
Android 12 there is no blur: the pane is the picture's main colour, darkened, as now playing does today.

## Type

One family, **Poppins**, in four weights (400, 500, 600, 700). The sizes are the design set's; only the face and
weights change.

| Style | Size / line | Weight | Used for |
|---|---|---|---|
| Display | 36 / 44 | 700 | A big number |
| Tab title | 28 / 36 | 700 | Search, Your Library and Flow at the top of their tab |
| Headline | 24 / 32 | 700 | An album's or artist's name on its page |
| Card title | 22 / 28 | 700 | A hero's or big card's name |
| Section | 20 / 28 | 600 | A section heading on a page |
| Heading | 16 / 24 | 600 | A bar's title, a dialog's title, a small card's name |
| Row | 14 / 20 | 600 | A row's or tile's first line |
| Detail | 13 / 18 | 400 | A card's line under its name |
| Small | 12 / 16 | 400 | A row's or tile's second line |
| Kicker | 11 / 16 | 600, capitals, spaced 1.3 | The small line over a card's name, a group's heading |

## Buttons

| Button | Rule |
|---|---|
| **Play** | An accent circle with the dark play mark. 72 on now playing, 56 on a page of songs, 52 on a hero, 44 on a card and the mini player, 32 as glass on a tile. Bottom right of whatever it plays, always. |
| **Second buttons** | Glass: a pill 40 high with icon and word (Shuffle, Artist radio), or a circle 44 with an icon (like, download, more). |
| **Text button** | A word in the accent, no box (See all, Undo, Cancel). |
| **Removes something** | The same glass pill, its word and edge in the Problem colour. Every Remove, Delete, Clear and Sign out. |
| **Touch area** | 48 at least, whatever the drawn size. |

## What's chosen is the accent

The tab you're on, the chip that's on, the picked choice in a bar, a switch that's on, the playing song's name and
its bars, a slider's filled part. Nothing else is filled with the accent except Play.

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

Every content page has the title bar. Home, Search, Flow and Your Library have their tab title instead. Settings and its pages have the title bar
too.

## Rows, tiles and sections

- **A song row**: 56 high at least, a 48 cover with the Piece corner, its name and a second line, then the time and
  the three dots. The playing song's name is in the accent, with the bars.
- **An album, playlist or artist row** (Your Library, lists): 68 high, a 56 cover. An artist's picture is round.
- **A tile**: a cover with the Piece corner, the name and one line under it. An artist's is round, its words centred.
- **A section**: its heading, 12 under it, then its content; 24 between sections.
- **A page's top**, on an album, playlist, artist, mix or book page: the picture large and centred over the page's own
  soft colour, the name, one line of details, then the second buttons at the left and Play at the right.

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
| The accent | Whatever Settings › Theme says. Amber is only the start. |
| Hearts | Red |
| Stars | Gold |
| The downloaded mark, a finished tick | The Done colour |
| Notices and status | The four status colours of Settings › Theme |
| Siansa Beats' name | Its S in amber |
| A server's name and logo | Its own: OpenSubsonic yellow, Emby green, Jellyfin purple |
| Dynamic colours | Where the switch is on, Play and the seek bar take the cover's colour, as today |

## Motion

Three lengths, in `Motion.kt`, used everywhere a length is given: **Fast** 120 ms (a press, a colour), **Normal**
240 ms (something appears, moves or changes size), **Slow** 400 ms (a page's colours, a cover's fade). Sheets rise on
Siansa's own spring. Pill selectors glide and switches stretch, as today.

## Now playing

Today's layout, in the one look:

1. The top row: close, what it's playing from, more.
2. The cover.
3. The name and artist, with the heart. Two small dots under them show there is a second page.
4. The seek bar.
5. Repeat, previous, Play, next, add to playlist.
6. Lyrics, where it's playing, the queue.

The six parts are spaced evenly down the screen, whatever its height.

- **A swipe left on the name and artist** brings in the info page: About the artist and About this song, filling the
  room between the name and the seek bar. Parts 4 to 6 stay where they are. A swipe right goes back.
- **A swipe up** brings the queue over the player.
- **A swipe on the cover** still changes the song. Slides from Play are unchanged.

## What isn't redrawn

- **On this day**: its cards keep their own look. Only the corner, the Play button and the kicker follow these rules.
- **Home's top row**: the notices and the round menu button. The button shows the login's picture, with the accent
  ring while the source filter hides music.
- **The mini player's choices**: its buttons and their order, its size, its opacity, swipes.
- **Every setting**: none is removed. [Settings and states](states.md) lists them.

## Decisions still open

1. **Card colours and pictures.** Arrange Home has seven card colours, three colour sets and ten picture styles.
   Glass can frame them (the pane and buttons the same, the picture inside as chosen), or replace some. See
   [states](states.md#decisions-still-open).
2. **Light theme.** Glass over a light page: a light frosted pane with dark text, or always a dark pane.
3. **Theme › Boxes.** Colour, Brightness and Outline set how boxes look today. With glass they would set the dim and
   the edge of panes that have no picture.
4. **Siansa Beats' drawn covers.** One frame with a few fillings (in Siansa Beats), or the nine styles it draws today.
5. **Play on now playing.** The accent, or the cover's colour only when Dynamic colours is on (as today).
6. **Poppins.** It adds roughly 0.6 MB to the app (four weights) and has no Cyrillic or Greek letters: names in those scripts fall back
   to the phone's own font.
