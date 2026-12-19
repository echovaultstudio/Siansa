# Glass: settings and states

**Status: a proposal. See [Glass](README.md).**

Every setting and situation that changes what a screen shows. Each Glass piece is built and screenshot-tested for the
ones in its row, so no option is lost and none breaks the look. The settings are named as in
[Settings](../settings.md) and [Home and your mixes](../home-and-mixes.md); nothing here removes one.

**Kept** means it works as today inside the new frame. **Decide** means Glass and the setting pull different ways:
see the end of the page.

## Theme (every page)

| Setting | What it changes | For Glass |
|---|---|---|
| Light or dark: Auto, Light, Dark | Every page | Decide: the pane on a light page |
| Colour scheme, Your colour, wallpaper colours | Every colour role | Kept: panes take the scheme's box colour where they have no picture |
| Background: Grey, Warm grey, Blue grey, Match theme, Pure black | The page behind everything | Kept. On Pure black a pane must still stand out: the edge and top light carry it |
| Boxes: Colour, Brightness, Outline | Cards, sheets, menus, bars | Decide: what they set on a pane |
| Accent | Play, switches, anything on | Kept. Every accent must read on its own dark mark (Play) and as text on glass |
| Text: Strength, What's set now | Names, hints, values | Kept |
| Icons: Soft, As text, Accent | Plain icons | Kept. Icons on glass over a picture use the same choice, lightened to read |
| Status colours: Tip, Done, Warning, Problem | Dots, notices, messages | Kept |
| Dynamic colours | Play, seek bar, heart on cover pages and now playing | Kept |
| Status bar: See-through, Black, Hidden | The top of every page | Kept: the title bar sits below it in all three |
| Animated covers | Album page, now playing | Kept: the pane behind uses the first frame |

## Home

| Setting | What it changes | For Glass |
|---|---|---|
| Notices: shown or not; each Pinned, Automatic or Off; icon colours; Your own notices | The chips at the top | Kept. None, one, or more than fit (they scroll under a fade) |
| Home menu: order of Roll the dice, Play on…, Sources, Arrange Home | The pill the round button opens | Kept |
| The round button | Ring while the source filter hides music, dot while casting, spinning while syncing, red when a sync failed, the dice while rolling | Kept, drawn around the login's picture (a photo, or letters on a colour) |
| Shortcuts: 2 to 8; Rows 1 to 4; Tiles: Two a row, Three a row, Big tiles, Pill chips | The Shortcuts grid | Kept: every one a glass piece |
| Play on tap | Tap plays or opens | Kept (no look) |
| Arrange › Spacing: Tight to Airy | The gap between sections | Kept |
| Arrange › Sections: order, hidden, Title on or off, Descriptions on or off | Each row | Kept. A card with no line under its name keeps its height |
| Card type: Big cards, Tiles, Banner, List, Play button, Cover rows, Shortcut grid, Carousel, Cover grid | Each row's shape | Kept: all nine in the frame |
| Per type: Style or Layout (Card, Hero, Hero and 3 or 4 cards), Size (Big, Compact, Small), Tiles (2, 4, 6, 8), Columns 2 to 6, Rows 1 to 6, One featured | The row's layout | Kept |
| Names: Auto, Under the picture, On the picture | Tiles, Carousel, Cover grid | Kept. On the picture: on a glass strip at its foot |
| Pictures: Auto, Mosaic, One cover, Glow, Aura, Frost, Poster, Stickers, Taped, Cut-outs, Siansa Beats | What a card's picture is | Decide |
| Picture colours: From covers, By mood, Siansa, Mono | A picture's colours | Decide |
| Colour (Home's and each row's): As Home, Vivid, Teal, Plum, Ink, Ember, Moss, From its cover, By mood, Siansa, Mono | A card's fill | Decide |
| A row with one thing in it | One big card | Kept |
| Your listening: four pages, time drop-down, its colour | The card | Kept in the frame; its colour follows the Colour decision |
| On this day | Its cards | Not redrawn |
| Home's mixes: Siansa Beats or This phone | Which rows there are, the small Siansa Beats tag | Kept |
| Your cards and Custom cards | Rows of their own, any card type | Kept |

## Now playing and the player

| Setting | What it changes | For Glass |
|---|---|---|
| Buttons: the lyrics, device and queue buttons, or the earlier look | The bottom row | Decide: the earlier look had the lyrics card peeking in from below, which the info page replaces |
| How the song is playing | A line in About this song | Kept, on the info page |
| Star ratings; Stars under the title; Stars in About this song | A row of stars under the name, and in About this song | Kept. Under the title adds a row: the six parts still space evenly |
| Slide from the play button; what each way does; Record grooves | Play's slides, the label over the cover | Kept |
| DJ mix bar: order of its places | The bar over the seek bar | Kept, as a glass bar |
| Fades, crossfade, DJ blends, Untouched playback | The ask to pause Untouched playback for a mix | Kept, as a dialog |
| Bad blend button | A button over now playing | Kept, as a second button |
| Books: skip lengths | The book player's ↺ and ↻ | Kept. The book player follows the same rules |

## Navigation

| Setting | What it changes | For Glass |
|---|---|---|
| Style: Classic or Floating | The bar | Kept. Classic is a pane fixed along the bottom, not a pill |
| Names under the icons | The tabs' height | Kept |
| Shrink while scrolling | Tabs hide, the mini player slides down | Kept |
| Bar opacity, 0 to Solid | How clear the bar is | Kept. Solid is black in dark, as today |
| Tabs: order, shown or hidden | One to five tabs: Home, Search, Flow, Library and Settings, which always stays | Kept |
| Mini player buttons: Play or pause, Next song, Add to playlist, Like, Lyrics, Cast; order; shown or hidden | None to six buttons | Kept. With many, the name gives way first |
| Mini player Size: Slim to Full | Its height | Kept |
| Mini player Opacity | How clear it is | Kept |
| Swipe for songs; hold for Up next | Gestures, the five-song list | Kept |

## Other settings pages

Playback, Mixes, Discovery, Storage, Scrobbling, Backup, Help and About change what Siansa does, not how a page
outside Settings looks. Their own pages get the frame, with every row they have today, in these shapes: a switch row,
a slider row, a bar of two to four choices, a pick-from-a-list row, chips with a tick, a row with a one-word button,
a row with an arrow, and a box of text behind an **i**.

| Setting | What it shows elsewhere | For Glass |
|---|---|---|
| Discovery: Discover and its four parts | The Discover pill in Search, its page's sections | Kept |
| Discovery: Genres by sound | Search › Genres | Kept |
| Storage: downloads | The downloaded mark, progress on a row or page | Kept |
| Backup, restore | A progress box | Kept, as a dialog |
| Help: Debug logs | Nothing on a page | n/a |

## Situations

| Situation | What it changes | For Glass |
|---|---|---|
| No music server yet | Settings' top card, Home empty | The empty page piece |
| Offline | The offline prompt on Home | Kept |
| Only downloaded music, or users or libraries hidden | The round button's ring, the source chips | Kept |
| Syncing, sync done, sync failed | The round button, a line under a source | Kept |
| No Siansa Beats | No On this day, no beats or key in About this song, no Siansa Beats tag, no DJ mixes | Every piece without them leaves no hole |
| No AI | Mix names are plain | Kept |
| Emby or Jellyfin | No star ratings; the server's own colour and logo | Kept |
| Several logins shown together | A user's name on its mixes | Kept |
| Something has no picture | A mix with no covers, an artist with no photo, a radio, a genre | The pane takes the item's colour; the picture is the drawn stand-in |
| Something is playing, paused, loading or failed | The bars on a row, Play or pause, a spinner in Play, a Problem message | All four drawn |
| A DJ mix or radio is playing | Grooves on Play, the DJ mix bar, the queue's mix panel | Kept |
| Casting | The device's name, the dot on the round button | Kept |
| Sleep timer on | Its mark on now playing | Kept |
| A live radio station or podcast | No seek bar (a live bar), no swipe for songs | Kept |
| A book is playing | The book player and its mini player | Same frame |
| The TV app | Focus rings, bigger type, no touch | Its own slice, same rules, focus drawn on the pane's edge |

## Worst cases every piece is drawn in

- A name of 60 letters with no spaces, and a second line just as long.
- A name in a script Poppins doesn't have.
- The phone's font size at its largest, and its display size at its largest.
- A narrow phone (320 wide) and a wide one (a tablet or an unfolded phone).
- Light and dark, Pure black, and the palest and darkest accents on offer.
- A white cover, a black cover, and no cover.
- Every option of the row on, and every option off.
- Android 11 (no blur).

## Decisions still open

1. **Pictures, Picture colours and Colour.** These three give a card ten picture styles and ten fills. They are why
   cards can look unrelated. Three ways to go:
   - **Frame only.** The pane, type and buttons are Glass on every card; the picture inside stays whatever is chosen.
     Nothing is removed. Rows set to different styles still look different inside.
   - **Glass as the default.** As above, and every row starts on one picture style and From its cover; the other
     styles stay as choices.
   - **Fewer choices.** Keep the styles that sit well in a pane and retire the rest, with rows set to a retired one
     moved to the default.
2. **Light theme**: a light pane with dark text, or a dark pane on a light page.
3. **Theme › Boxes** on a pane: keep all three, or keep Outline and drop Colour and Brightness for panes with a
   picture.
4. **Player › Buttons › the earlier look**: keep it as it is, or let the info page replace it.
