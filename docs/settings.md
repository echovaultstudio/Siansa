# Settings

The Settings tab. Its start page puts you first: a search box, who's signed in on what, your services with a dot
each (green when it answers, red when it doesn't), then twelve pages in four groups:

| Group | Pages |
|---|---|
| Audio | [Playback](#playback) · [Mixes](#mixes) · [Discovery](#discovery) · [Scrobbling](#scrobbling) |
| Phone | [Storage](#storage) · [Backup](#backup) |
| Look | [Design Lab](#design-lab) · [Home](#home) · [Player](#player) · [Navigation](#navigation) |
| Support | [Help](#help) · [About](#about) |

Above the groups: tap your name to open [Your server](#your-server) (your servers and logins), tap a service to go
straight to its own page, and **All services** beside the services to open [Services](#services), the list of them
all. The services shown are the ones that are on; one switched off isn't.

**Find a setting**: the box at the top. It matches a setting's name, its page and the words people use for it, so
"battery" finds Pure black and "loud" finds Levelling. Tap a result and its page opens at that group, lit for a
moment.

**How a page reads.** Each page is in groups: a heading in the accent colour, and that group's settings in one
card under it, always in view (nothing folds). A setting's name is in white, what it does in grey under it, and
what's set now in blue-grey at the right.

**The controls** are the same on every page, so what a setting looks like says what it is:

| It looks like | It is |
|---|---|
| A switch | On or off. The whole row is the switch. |
| A slider | An amount. What's set is at the right, in words where that helps (Off, Slim, Solid). |
| A bar of two to four choices | Pick one. They're all in view, the picked one filled. |
| A row with what's picked and ⌃⌄ | Pick one of many: tap it and the list comes up from the bottom. |
| Chips with a tick | Pick several. Chips are used for nothing else. |
| A row with a one-word button | Something that happens when you press it. A filled button saves; a red one removes. |
| A row with an arrow | Opens another page. |

Each setting is in one place, on the page for what it does: what a service does is set there, and the service's own
page links to it. Where people look for a setting on another page, that page ends with **Related**: a link straight
to it.

## Your picture

The round picture at the top of **Settings** is this login's picture. Tap it to change it: pick a **Photo** from your
phone (cropped round and turned upright as the camera saved it; **Rotate** turns it a quarter turn more), or **Letters and colour**: one or two letters (empty uses your name's first letter) on one of
eight colours. **Done** saves it. Each login has its own picture, and it shows at the top of Settings and in Your
Library. It's only changed here; tapping it in Your Library opens Settings. It's kept with the login's settings, so a
backup brings it back.

## Your server

The card at the top opens your music servers and logins. With only Audiobookshelf set up it says **No music server yet**,
and opens the server types to pick from (OpenSubsonic, Jellyfin, Emby), each with an **i** for what it covers. Each server login is a card: tap it, or its arrow, to fold
it open. **Save** keeps every change on the page, and **Test** uses what's typed, before you save.

- **Each music server login** (a "user": its own library, history and settings). The one in use has its address,
  user name, password or an API key (OpenSubsonic), an optional proxy login, its **Name shown in Siansa**, its **Server name in AudioMuse-AI** and
  its **Library sync**. Another one has **Switch to it** (Siansa restarts) and **Remove**. See
  [Servers, users and libraries](servers-and-users.md).
- **Add a music server**: another login on a server, or another server. Its type is picked from a row each
  (OpenSubsonic, Jellyfin, Emby), with what each covers. It's filled in on the page and added when you save it,
  without restarting Siansa; switch to it from its card. Each server's type shows in its own colour.

## Services

**All services** on the Services card opens the list: each service with its dot and what it's doing, and each opens
its own page. A service's page has its switch (off: left alone and shown nowhere, its login kept), how to reach it
(address, key, **Test**, **Save**) and **Used for**: what it does, each line opening the page where that's set.

- **Siansa Beats** (its name in Settings has its S in amber, as in its logo): its address (port 8090) and, if it asks for one, its API key or password. Or no key to type: **Add this phone to Siansa Beats › Add** shows a six-digit number, and **Open** opens Siansa Beats' page in your browser on your home network. Check it shows the same number, and **Add this phone** there gives the phone a key of its own, which the app picks up and puts in the box; the row then says it was added. Nothing secret crosses your network: the link holds only the phone's public key, and the key Siansa Beats gives is encrypted to it. Needs Siansa Beats 0.97 or newer; Siansa Beats lists the phone under Setup › Access with when it was last used, and it can be removed there. A key typed in the box works as before; one made on Siansa Beats' page is listed and removed there the same way. Used for loudness and DJ
  blends (Playback), Home's mixes (Mixes), genres, similar music and moods (Discovery) and your
  listens (Scrobbling). See [Siansa Beats](siansa-beats.md).
- **AudioMuse-AI**: address, and an API token or user name and password. Not listed while Siansa Beats is on: Beats
  does all it did. See [AudioMuse-AI](audiomuse.md).
- **Audiobookshelf**: address, API token or user name and password, and **Scan for new books**. See
  [Audiobooks and podcasts](books.md).
- **Last.fm** and **ListenBrainz / Koito**: set on [Scrobbling](#scrobbling).
- **AI** (optional): which service writes Today's mix, Create a Vibe and the mood radios (OpenRouter, OpenAI,
  Anthropic, Google Gemini, Mistral, Groq, Ollama or another, such as Hetzner), its key and its model. Not listed while Siansa Beats'
  own AI does this (Siansa Beats 0.57 or newer, with AI set up on its page). See [AI features](ai.md).

**For the best Siansa**, under the list: a line per service, ✓ when it's on and answers, ✕ when it doesn't (with
what the check said), – when it's not needed, ○ when it's off or optional.

## Playback

How music sounds and plays.

| Setting | What it does |
|---|---|
| **Streaming** | The quality, Original or Opus 96–320 kbit/s, on Wi-Fi and on mobile data; and **Load ahead**, how many songs load ahead on each (None to 5), each on a slider. With the song cache off (under [Storage](#storage)), up to 3. |
| **Untouched playback** | Plays each song at its own sample rate and bit depth, straight to the phone's sound output. Crossfades and the equaliser are off while it's on. A DJ mix asks to pause it for the mix, then blends as set under Crossfade & DJ blends, which can be changed either way. See [Playback](playback.md#untouched-playback). |
| **Equaliser** | Ten bands, presets and a pre-amp, on its own page. |
| **Loudness** | **Levelling**: Smart, Track, Album or Off; the **Target** (−18 or −14 LUFS); and **Measured by**: the songs' tags, or Siansa Beats (the Siansa plugin on AudioMuse-AI before it). |
| **Fades** | A short fade in (when you press play, and after you seek or skip) and fade out (when you pause or stop, and before you seek or skip): a slider each, Off to 600 ms; 150 ms in and 175 ms out on a new install. Only for what you start and stop yourself; with Untouched playback too. See [Playback](playback.md#fades). |
| **Crossfade & DJ blends** | Off, Fixed or Smart, and **DJ blends** on Siansa Beats' beat grids. Smart has nothing to set: the phone decides every change. Fixed has its length (1–30 s) and, with Siansa Beats, the blend length in bars for DJ radio and DJ mixes. At the bottom, **How mixing works** opens these docs on crossfades and blends. **Bad blend button** shows a **Bad blend** button over the cover on now playing during a DJ blend and for a minute after it; tap it when a change between two songs sounded wrong, and it's written to the log and sent to Siansa Beats' list of bad blends. Off unless you turn it on (on in Siansa Dev). |
| **When the queue ends** | **Keep playing**: Off, Steady or DJ, when the queue is about to end. A DJ mix's shape and surprises are set in the queue while a DJ radio plays (see [Discovery](discovery.md#shape-the-mix)). |
| **Books** | How far the book player's ↺ and ↻ skip, 10–90 s each. |
| **Audio passthrough** | On the TV app only: Dolby and DTS songs sent unchanged to your receiver (see [the TV app](tv.md#audio-passthrough)), and with it on, how much louder Dolby songs are sent. |

See [Playback](playback.md).

## Mixes

| Setting | What it does |
|---|---|
| **Home's mixes** | Who makes For now, Made for you and More of you: **Siansa Beats** (from your listening) or **This phone** (what it can make without Siansa Beats, from your songs' tags and what you play: Today's mix, On repeat and the genre radios). While Siansa Beats makes them, the phone makes none of its own. Under it, the settings of who makes them, one panel at a time. With Siansa Beats: **Mix settings** (what goes into its mixes), **Use the moment** and **Today's mix** (from Siansa Beats 1.8 it makes that too, and your vibes wait, kept as they are; with an older one it's **Today's mix and vibes**, made on this phone). With this phone: **Today's mix and vibes** and **Use the moment** (and **Smooth run in More of you** with AudioMuse-AI and no Siansa Beats). **Use the moment** is a page of its own, the same switches for both (weather, movement, light, charging, the listening device), its line saying how many are on; see [Situation](ai.md#situation). See [Home and your mixes](home-and-mixes.md#mixes-from-siansa-beats). |
| **Your cards** | Opens the cards' page: **Made for you** (cards of your own on Home's Made for you; each gets new songs every day; tap a name to change it) and **Custom cards** (cards pinned to Home's **Your cards** section, each with a name, a look and its songs, from your library by rules, albums picked by hand, or a sound described in words; the switch takes it off Home without removing it). See [Your cards](home-and-mixes.md#your-cards). |
| **Radios** | **Radio wandering**: how far a song radio may wander: Stay close, A little, Wander. |
| **Wind down** | How many calm songs Wind down plays without a sleep timer: 10, 20 or 30. |

Without Siansa Beats or AudioMuse-AI, Siansa is a player: **Home's mixes** says what it makes from your songs' tags
and what you play (Today's mix, On repeat and the genre radios) and has **Set up Siansa Beats**, **Today's mix and vibes**, **Use the moment**, and **Add ready-made cards**
while Home has no card like them: Rediscover, Recently added and your biggest decades, each a card under **Your
cards** afterwards; the settings for mixes by sound,
and **Radios** and **Wind down**, show once one of them is set up. The AI's page under Services says the same: it
names mixes made by sound, so it does nothing before.

What plays when the queue ends is under [Playback](#playback).

## Discovery

**Discover page** (needs Siansa Beats, which works it out each night): **Discover** turns the whole [Discover](discovery.md#discover) page on or off: off, its pill in
Search's box is gone. **Artists like yours**, **New releases**, **Missing albums** and
**Previews** each turn only that part off.

With Siansa Beats set up: **Genres** by sound (off: your songs' tags), **Similar music & search by words**, and
**Moods in Create a Vibe** (vocals, a woman's or a man's voice, how songs feel). Without it, what AudioMuse-AI does.

## Storage

What Siansa keeps on the phone, and how well it plays on without a connection. The streaming quality and how many
songs load ahead are under [Playback](#playback).

| Setting | What it does |
|---|---|
| **Downloads** | **Your downloads** (the music and audiobooks on the phone, with how much room they take, opening the list to add or remove them), **Downloading now** (what's on its way and how fast), **Download on Wi-Fi only**, the download quality, the storage limit and **Remove all downloads**. See [Playback](playback.md#downloads). |
| **Song cache** | Keeps songs as they play, up to the size chosen, with **Clear song cache**. **Off** keeps no song once it has played (from the next song); then up to 3 songs are loaded ahead, each held only until it plays. A new size applies after a restart. |
| **Covers** | Covers and artist photos are kept on the phone as you see them, and when Siansa finds new albums on your server it fetches their covers, their songs' covers and their artists' photos (only those; where covers may not be downloaded then, they come when you see them). **Download all covers** fetches every one now, when you press it: every album, artist, playlist, song and disc cover, at the small size lists use and the big one now playing shows, and albums' animated covers whole while **Animated covers** is on, which can be 100 MB each; it looks each artist up first, also artists who are only credited on songs (a compilation, a featured singer), and at the end asks again every half minute, for up to ten minutes, for photos the server is still fetching (Navidrome gets them from Apple Music or Deezer a few at a time; those it has none for yet are counted apart, and pressing it again asks again), so their photo is downloaded even when Navidrome found it after your library was last read; with a limit on the image cache, give it room for them all. Two switches say where it may run: on Wi-Fi only, and on any Wi-Fi or only at home. And the **Image cache** (its size on a slider, 100 MB to 5 GB or no limit, and **Clear image cache**; a new size applies after a restart). |
| **Library** | **Database**: what Siansa keeps of your music and your plays, and how much room that takes. It opens a page of its own, below. The log is under [Help](#help). |

The downloads themselves are also in Your Library (the download button at the top), with **Add music**,
**Downloaded songs** and a link to these settings.

### Database

What Siansa knows of your music and what you played is in a database on the phone, so pages open at once and offline.

- **What it holds**: how much room it takes, and about how much of that is your songs, albums and artists; what search
  and the lists find them by; artists' biographies and similar artists; the lyrics and sound of downloaded songs; and
  your [play history](your-listening.md#your-play-history).
- **Save lyrics with downloads** (on at first): each downloaded song has its [lyrics](playback.md#lyrics) on the phone. Switched off, the
  saved ones go; switched on again, they come back in the background, on a connection downloads may use.
- **Compact database**: writes it anew without the room that changes left in it. It says how much that freed.
- **Clear play history**: forgets what you played on this phone, so last played, play counts and what your mixes go by
  start again. Siansa Beats keeps its own history, and only what you play from then on comes to the phone from there.
- **Rebuild database**: reads your whole library from the server again and builds the database anew, for when something
  in it looks wrong. The library you have stays until everything has been read, also when it's stopped or the connection
  goes. Your play history, downloads and playlists on this phone stay.

## Home

The source filter (whose music shows, and **Only downloaded music**) is in the menu behind the round button at the
top of Home.

- **Top of Home**: how many shortcuts the top of Home shows, 2 to 8 (6 on a new install; they're what you played last,
  newest first); **Notices**, the row of chips at the top of Home, shown or not, and each kind **Pinned** (always
  first, in the order you pin them), **Automatic** (the default: ordered by what needs you and what you tap) or
  **Off**, with the colour of its icon under it; and **Your own notices**. See [Notices](home-and-mixes.md#notices).
- **Arrange Home**: the order of Home's rows, which are hidden, their looks and titles, the cards' **Colour** and **Intensity**, and the
  spacing; the same as Arrange Home in the menu behind Home's round button.
- **Home menu**: the order of the options along Home's menu, the pill the round button opens (Roll the dice, Play
  on…, Sources, Arrange Home): hold a row and drag it.
- **Related**: **Your cards** and **Home's mixes** are under [Mixes](#mixes).

## What a new install starts with

A phone where Siansa is new, and a login you add later, starts with the values below. A phone that had Siansa before this
version keeps what it had, its untouched settings included, and so does a backup made there; the TV app has starts of its
own. Where these pages say how something is "at first" or what it's "by default" and it's in this list, this list is what a
new install has.

| Where | Starts as |
|---|---|
| **Home** | On this day first, then Shortcuts (6, one cover each), Today's mix, For now, Your cards, Your listening (last 7 days), Made for you, More of you, Rediscover, Recently played and Artist radios, with Your podcasts between them. Your books, Radios, Your playlists, Recently added, Your genres and Random picks are hidden: show them in Arrange Home. New in your library and Liked songs are pinned notices. |
| **Colours** | Dark, on Pure black, with grey boxes at 80 %. |
| **Text and icons, shapes** | What's set now and icons in the accent; Tip and Done green, Warning orange, Problem red; Solid surfaces, corners 80 %, edge 15 %; a Glass Play button at 25 %. |
| **Player** | The Glow background at 75 %, star ratings on. |
| **Navigation** | The Floating bar at 80 % opacity, its chosen tab Plain, with the mini player at 20 %. |
| **Playback** | −14 LUFS, measured by Siansa Beats (the songs' tags without it); fades of 150 ms in and 175 ms out; Crossfade Smart; Keep playing on Steady. |
| **Mixes** | Use the moment has Light and Charging on; Weather and Movement wait until you switch them on. |
| **Storage** | No song cache, and up to 1 GB of covers and artist photos. |
| **Scrobbling** | A song counts after 40 %; plays go to Siansa Beats once it's set up. |
| **Help** | Debug logs on (they stay on the phone unless you send a report or share them); Send crashes off until you say yes, in the setup or here. |

**Reset**, wherever a page has one, goes back to what that phone started with.

## Design Lab

Everything about how Siansa looks is in the Design Lab, by what it changes. A row with much to set opens its own page;
one with a single choice is set right there.

| Section | Rows |
|---|---|
| **Whole app** | **Colours** (below) · **Text and icons** (below) · **Shapes and surfaces** (below) · **Play button**: its **Style** (**Solid**, filled with the accent, at first; or **Glass**, a disc of glass with its mark in the accent) on now playing, album and artist pages and cards, and its **Size** on cards, tried on a card at the top of the page |
| **Pages** | **Now playing**: the **Background** behind the player (**Glow**, the cover's colours as lights that drift, still when your phone's animations are off; **Aura**, the same lights but calmer: the cover's main colour leads, and quiet colours stay quiet; **Blur**, the cover enlarged and soft, at first; **Gradient**, its colours mixed at the top, running down into black) with its **Intensity** (how bright and strong it is: at 100 it shines, and words are easiest to read up to 50) · **Home** opens Arrange Home, where the colour of its cards and how strong it is, and each row's look and pictures, are set · **Artist's colour down the page** (on at first) lets an artist's picture carry its colour on under the buttons and the first rows · **Page tops**: a soft colour at the top of Home, Your Library, Search, the Portal's Your Sound and Settings: **None** (at first), from the **Playing song**'s cover (the theme's colour when nothing plays), or always the **Theme colour** · **Album and playlist pages**: what's behind the cover and the first songs of an album, a playlist, a mix or a radio: **Colour** (at first), the cover's main colour, or **Aura**, that colour with more of the cover's own as soft lights · **Status bar** (the clock and battery): **See-through** (the app shows behind it), **Black**, or **Hidden** for full screen. When it's hidden, swipe down from the top of the screen to see it for a moment; on phones with a camera hole at the top, pages stay just below it |
| **Advanced** | **Back to Siansa's look** puts the font, shapes and surfaces, the Play button, now playing's background, the artist's colour, Page tops and the album and playlist pages back; colours, text strength, icons and the status bar are kept. It shows once something is changed |

### Colours

The theme is one scheme in parts, and every page follows it. These are Android's own colour jobs (Material 3),
each with one plain choice:

| Part | Where you see it | What you choose |
|---|---|---|
| **Colour scheme** | Sets every part below at once | A scheme, **Your colour** (pick one colour and Siansa makes the rest, in light and dark; the picker's buttons change to it as you pick; white, black or a grey makes white, black or grey buttons, as near to it as can still be seen on each page), or colours from your wallpaper. Siansa starts on its own **Siansa** colours. **Back to the scheme's own** undoes what you changed under Boxes and under Text (in Text and icons): they're as they came again. |
| **Background** | The page behind everything | **Grey** to start with, **Warm grey**, **Blue grey**, or **Match theme** for the scheme's own tint. **Pure black** when dark (saves battery on OLED screens): on from the start on a phone where Siansa is new; a phone that had it before keeps what it had. |
| **Boxes** | Cards, sheets, menus and the bars | **Colour**: the same as the background, grey, warm grey, blue grey, or a touch of the accent. **Brightness**: how far the boxes stand out from the background, from **Barely** to **Bright**. A new install starts grey, at 80 %; a phone that had Siansa before keeps what it had. On Pure black the boxes are nearly black too: raise it to bring them back. **Outline**: a thin line around the boxes on the settings pages. |
| **Accent** | Buttons, switches, group headings, the playing song, anything that's on | A colour, or **Match theme** (Siansa's amber at first). |

- **Light or dark**: Auto (follows your phone, including its dark-mode schedule), Light or Dark. Album, artist and
  now playing pages keep their colours from the cover.
- **Dynamic colours**, always on (there is no switch): now playing's seek bar, Play button, the heart of
  a liked song and where it plays, and the Play button on every page of songs (albums, playlists, artists, radios, mixes,
  cards, books and podcasts), and the book player's seek bar and buttons, take a soft colour from
  the cover (an artist's picture; a radio's or mix's own drawn cover; a book's or podcast's) instead of your theme's
  (the same colour the page's top is painted in; each cover's colours are kept on the phone, so a page seen before, or
  shown in a list, opens in its colours and they don't change while it's open),
  fading from song to song. On those pages only Play takes it;
  Shuffle and the other buttons keep your theme's, and an artist's heart is red once they're a favourite. It's the colour you see most on the
  cover, where a lively colour counts for more than a dull one, and the same one the page's top has: a sepia
  cover with a red light in it gets tan, not red; a cover in black and white gets
  silver, and so does one with a few small spots of different colours. The colour is light on a dark page and deep on a
  light one, so it stands out on both. Siansa finds it with Material Color Utilities, the tool behind Android's own dynamic
  colours.


### Text and icons

| Part | Where you see it | What you choose |
|---|---|---|
| **Font** | The letters of every page | **Original** (the phone's own font, at first), **Rubik**, **Nunito**, **Geologica**, **Manrope** or **Poppins**; letters a font doesn't have (Greek in Rubik and Nunito; Greek and Cyrillic in Poppins) show in the phone's own font. |
| **Text** | Names and hints; what's set now at the right of a setting | **Strength**: Soft, Normal or Strong. **What's set now**: Frost (blue-grey), the accent, or grey. |
| **Icons** | Search, back, the three dots and other plain icons | **Soft** (grey, to start with), **As text**, or **Accent**. Some icons keep a colour of their own whatever you pick: hearts are red, stars gold, the downloaded mark green, and anything that's on takes the accent. |
| **Status colours** | What Siansa says about itself: a service's dot, a line that says something worked or went wrong. A notice on Home can wear one too (Settings › Home) | A colour for each of four kinds: **Tip** (blue to start), **Done** (green), **Warning** (orange) and **Problem** (red). Nine colours to pick from, **Quiet** among them for a grey. **Back to their own colours** undoes it. |

### Shapes and surfaces

One card as Siansa draws them, with what's playing on it (a sample picture when nothing plays), and what shapes it.
**Surfaces**: **Glass** (see-through with a thin edge, at first) or **Solid** (the theme's own box colours) for every
box, tile, pill and chip on every page. **Corners** (from nearly square to round, 50 % at first; every card, cover, tile, badge, small button and box to type several lines in follows it, on every page; pills, the search bars and sheets keep their shape)
and **Edge** (the thin line around a card, down to none; 45 % at first). How strong Home's cards are is set in
[Arrange Home](home-and-mixes.md#arrange-home). What's set is kept with this login's settings, so a backup brings it
back.

## Player

- **About this song**: **How the song is playing** (on at first) shows the file and what really plays side by side in
  the lower part of now playing. See [Playback](playback.md#how-the-song-is-playing).
- **Star ratings** (off at first): rate songs, and albums from their **+**, from one to five stars. Pick where the stars show: **Stars under the
  title**, **Stars in About this song** (the lower part of now playing), or both; one of the two always stays on. Only
  with a server that keeps ratings (Navidrome and other Subsonic servers): on Emby and Jellyfin this section isn't
  there. See [Playback](playback.md#star-ratings).
- **Play button**: whether sliding from the play button does anything, what each way does (DJ mix, Steady radio,
  Song path, Sonic match, Start a mix… or Nothing), and **Record grooves** on the play button while a DJ mix plays.
- **DJ mix bar**: the order of the places on the bar that opens over the seek bar when you slide up from the play
  button (Steady vibes, Steady build, Start or stop the mix, Euphoric, Wind down to start with): hold a row and drag it;
  top to bottom is left to right on the bar. See [Playback](playback.md).
- **Animated covers**: when an album folder has an animated cover (cover.gif or cover.webp), it moves on the album
  page and in now playing. Lists and the Library show its first frame, read from the start of the file, so a big
  animation is only downloaded where it plays.
- **Related**: the mini player, with its buttons, is under [Navigation](#navigation).

## Navigation

- **Taps and holds**: **Play on tap** sets whether a tap on a card on Home plays it (hold to open) or opens it (hold to play).

<p>
<img src="screenshots/home.png" alt="Home with the Floating bar: a rounded bar over the page, the mini player above it" width="220">
<img src="screenshots/classic-bar.png" alt="Home with the Classic bar, fixed along the bottom" width="220">
<img src="screenshots/navigation.png" alt="Settings, Navigation, with Floating chosen and its settings" width="220">
<br><sub>Floating, Classic, and the Floating bar's settings</sub>
</p>

**Bar**: its **Style**, **Classic**, fixed along the bottom as before, or **Floating**, a rounded bar over the page
with a one-line mini player (the progress line along its bottom) floating just above it.

Classic has two settings. **Opacity** (90 % at first): how solid the bar is, from **Solid** (100 %), where nothing of
the page shows behind the tabs, down to 0 %, where a thin tint stays so the tabs still read. Lower, and the page shows
through it, as it is, not blurred. The bar always fades out softly at its top edge. Classic is Material Design's own
navigation bar: the chosen tab stands on a small pill.

**Chosen tab's name** (Theme at first) is the colour of the chosen tab's name: **Theme** (a colour of the theme, violet
in Siansa's own), **Accent** (your accent) or **Plain** (the colour of the page's words). Each bar keeps its own
choice.

In both, a change of tab moves the same way: the pill grows from its middle on the tab you chose and shrinks away on
the one you left, and the icons and names change colour with it.

Floating has these settings:

- **Names under the icons** (on at first): off shows the icons alone.
- **Chosen tab's name** (Accent at first; shown while the names are on): the colour of the chosen tab's name, the same
  three as on the Classic bar: **Theme**, **Accent** or **Plain**. Its icon stays your accent.
- **Shrink while scrolling** (on at first): scrolling down a page hides the tabs and the mini player slides down into
  their place, looking just as it did; scrolling up brings the tabs back.
- **Opacity** (70 % at first): how solid the bar is, from **Solid** (100 %, black in the dark theme) down to 0 %, the
  clearest glass. Lower, and on Android 12 and newer the page behind it shows through blurred like frosted glass, lit
  faintly along its top edge; on older phones the bar is only
  see-through.

**Tabs**: the tabs, in their order on the bar: hold a row and drag it; tap the eye to show or hide it. Settings
always stays. **Reset** puts them back.

Tapping the tab of the page you're on takes it back to its top: Home, Your Library and Portal. On Search it clears
the search.

**Mini player**: its buttons, in order: hold a row and drag it; tap the eye to show or hide it. It starts with
**Play or pause**, **Next song** and **Add to playlist**. With the Floating bar it also has:

- **Size** (50 % at first): from **Slim**, a third less tall than the classic mini player, to **Full**, as tall as it.
- **Opacity** (**Solid** at first): how solid the mini player is. Lower, and the page shows through it, blurred like
  the bar.
- **Swipe for songs** (on at first): left for the next song, right for the one before.

The mini player takes the colour of the song's cover. A very dark cover gives a dark, but never black, mini player.

With Floating, hold the mini player for **Up next**: the next five songs just above it; tap one to play it.

## Scrobbling

**When a song counts**; **Where plays are sent**: your server, Siansa Beats (when it's set up) and, with more than one login, the users whose plays are sent; then **Last.fm** and **ListenBrainz / Koito**, each with its sign-in. See
[Your listening](your-listening.md#scrobbling). **Time Machine**: whether it also lists songs you played that aren't
in your library now (the same switch is on the Time Machine page).

## Backup

A backup file holds your settings, vibes, mixes, play history, Home and library layout and more, **without passwords,
tokens or API keys**. **Save backup** writes a file you pick; **Restore** brings one back (Siansa then restarts). The
plays in it are added to the ones on your phone, so an older backup takes none away; those that came from Siansa Beats
aren't in it, as they come back from there. The passwords and keys on your phone stay where the backup has the same
address for them. Where it has another address, Siansa forgets that login and you sign in again, so a backup someone else
made can't send your passwords to their server. AudioMuse-AI's address and login stay as they are on the phone.

Each group's notes are behind the **i** beside its title.

**Siansa Beats** (it needs Siansa Beats 1.0 or newer, set up under Settings › Services): set a **backup
password** and turn it on, and Siansa sends a backup to Siansa Beats, which keeps the last 7 of this phone. Choose
**How often** (every day, every 3 days or every week), **Around** which time (night, from about 3:00; morning, 8:00;
afternoon, 14:00; evening, 20:00: Android picks the moment after it, once the phone is on a network) and **Only while
charging**. Unlike a backup file, this one **holds your passwords, tokens and API keys too**: it is locked on the phone
with your backup password before it leaves, so Siansa Beats can't read it. The backups Siansa Beats has are listed
below, yours from this phone and from other devices; **Restore** brings one back, on this phone or another, and
Siansa restarts. On a phone that knows the backup password that's a tap and a confirm; otherwise you're asked for
it. While a restore works, a box says where it is (fetching, opening, putting back), then that it's done; Siansa
starts again and says which backup came back. While Android's battery optimisation is on for Siansa, a note says backups may not run on time and links to
[dontkillmyapp.com](https://dontkillmyapp.com/), which shows how to let Siansa run on each make of phone. Keep the password somewhere safe: **a forgotten backup password can't be reset**, and its backups can't be
opened. To change it, turn the backup off and on again with a new one (older backups keep the old password). A
restore never changes this phone's own link to Siansa Beats. On a new phone, pick **Siansa Beats backup** on the setup's
first page: see [Bring a backup back](getting-started.md#bring-a-backup-back).

## Help

**Report or suggest**: a bug (with the steps to a useful report), a feature request or feedback, posted on the [Siansa forum](https://forum.siansa.app) (a bug on GitHub too), with an email address if you want to hear of answers. **Your reports**: what you sent and what became of it. **Send crashes** (off unless you turn it on, here or when the setup asks): if Siansa crashes or freezes, or a song, sync or download fails, the Siansa team is told what broke, see [Crashes](privacy-and-logs.md#crashes). Under **Logs**: **Debug logs** on or off, **Full requests** (every
request written in full, for a network problem; off unless you turn it on) and **Show the log** (with its size). See [Privacy, logs and reporting problems](privacy-and-logs.md).

The **Bad blend button** is under [Playback](#playback), with the blends it's about.

## About

The version (and in the test build, Siansa Dev, its build number and the experiment it was made for, as on its
download page), **What's new** (the changes in the version you have; tap it to see every version's changes), and links
to the **open-source licences** of the libraries Siansa is built on (<https://siansa.app/licenses>), these docs and
the [privacy policy](https://siansa.app/privacy).
