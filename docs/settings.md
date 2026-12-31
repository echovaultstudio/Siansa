# Settings: servers, playback and mixes

The Settings tab. Its start page puts you first: a search box, who's signed in on what, your services with a dot
each (green when it answers, red when it doesn't), then twelve pages in four groups:

| Group | Pages |
|---|---|
| Audio | [Playback](#playback) · [Mixes](#mixes) · [Discovery](#discovery) · [Scrobbling](#scrobbling) |
| Phone | [Storage](#storage) · [Backup](settings-look.md#backup) |
| Look | [Design Lab](settings-look.md#design-lab) · [Home](settings-look.md#home) · [Player](settings-look.md#player) · [Navigation](settings-look.md#navigation) |
| Support | [Help](settings-look.md#help) · [About](settings-look.md#about) |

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
| **Home's mixes** | Who makes For now, Made for you and More of you: **Siansa Beats** (from your listening) or **This phone** (what it can make without Siansa Beats, from your songs' tags and what you play: Today's mix, On repeat and the genre radios). While Siansa Beats makes them, the phone makes none of its own. Under it, the settings of who makes them, one panel at a time. With Siansa Beats: **Mix settings** (what goes into its mixes), **Use the moment** and **Today's mix** (from Siansa Beats 1.8 it makes that too, and your vibes wait, kept as they are; with an older one it's **Today's mix and vibes**, made on this phone). With this phone: **Today's mix and vibes** and **Use the moment** (and **Smooth run in More of you** with AudioMuse-AI and no Siansa Beats). **Use the moment** is a page of its own, the same switches for both (weather, movement, light, charging, the listening device), its line saying how many are on; see [Situation](ai.md#situation). See [Mixes, cards and radios](mixes.md#mixes-from-siansa-beats). |
| **Your cards** | Opens the cards' page: **Made for you** (cards of your own on Home's Made for you; each gets new songs every day; tap a name to change it) and **Custom cards** (cards pinned to Home's **Your cards** section, each with a name, a look and its songs, from your library by rules, albums picked by hand, or a sound described in words; the switch takes it off Home without removing it). See [Your cards](mixes.md#your-cards). |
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
| **Library** | **Database**: what Siansa keeps of your music and your plays, and how much room that takes. It opens a page of its own, below. The log is under [Help](settings-look.md#help). |

The downloads themselves are also in Your Library (the download button at the top), with **Add music**,
**Downloaded songs** and a link to these settings.

### Database

What Siansa knows of your music and what you played is in a database on the phone, so pages open at once and offline.

- **What it holds**: how much room it takes, and about how much of that is your songs, albums and artists; what search
  and the lists find them by; artists' biographies and similar artists; the lyrics and sound of downloaded songs; and
  your [play history](your-listening.md#your-play-history).
- **Save lyrics with downloads** (on at first): each downloaded song has its [lyrics](now-playing.md#lyrics) on the phone. Switched off, the
  saved ones go; switched on again, they come back in the background, on a connection downloads may use.
- **Compact database**: writes it anew without the room that changes left in it. It says how much that freed.
- **Clear play history**: forgets what you played on this phone, so last played, play counts and what your mixes go by
  start again. Siansa Beats keeps its own history, and only what you play from then on comes to the phone from there.
- **Rebuild database**: reads your whole library from the server again and builds the database anew, for when something
  in it looks wrong. The library you have stays until everything has been read, also when it's stopped or the connection
  goes. Your play history, downloads and playlists on this phone stay.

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

## Scrobbling

**When a song counts**; **Where plays are sent**: your server, Siansa Beats (when it's set up) and, with more than one login, the users whose plays are sent; then **Last.fm** and **ListenBrainz / Koito**, each with its sign-in. See
[Your listening](your-listening.md#scrobbling). **Time Machine**: whether it also lists songs you played that aren't
in your library now (the same switch is on the Time Machine page).
