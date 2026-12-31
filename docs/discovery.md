# Discovery

## Song radio

Open a song's ⋮ menu and pick **Start a mix**, or slide from the play button in now playing (see
[Playback](playback.md#now-playing-and-the-mini-player)). The radio always starts with its song, then
adds songs that sound like it and share its mood, from other albums than its own (the rest of its album only when
nothing else is like it). It doesn't add another version of a song it already played or queued: a live,
remastered, acoustic or demo version ("Aozora (Live)" after "Aozora"); a remix counts as its own song. When only a
few are left, it finds more, so it keeps going.
Playing anything else ends the radio.

**Settings › Mixes › Radio wandering** sets how far it may wander:

| Choice | What happens |
|---|---|
| **Stay close** | Every song is like the one the radio started from. |
| **A little** (default) | Mostly like the first song, with a few steps away from it. |
| **Wander** | Each new batch follows the song playing, so the radio drifts. |

When you start a radio you pick **Steady** (the wave) or **DJ** (the turntable) order; Keep playing below says what each does.

### Shape the mix

While a DJ radio plays, the queue (pull up from now playing) has **Shape your mix**, folded under its heading with
what's set beside it ("Steady build · some surprises"). Tap it to open two bars like the DJ mix bar on now playing:
slide or tap along the first for what the energy does over the songs not yet played, and along **Surprises** for how
far the mix may stray. Each change picks the radio's next songs again, starting
with the very next one: from the ones queued and a fresh lot that sound like the song playing, so a wind down finds
calmer songs and a euphoric mix brighter ones at a tempo that still mixes. The queue keeps as many songs as before;
ones that don't fit the new shape go, and may come back later. The song playing and anything you queued yourself
stay where they are.

| Shape | What happens |
|---|---|
| **Steady vibes** (default) | Stays where the mix started: the same tempo and energy, song after song. See [Steady stays steady](#steady-stays-steady). |
| **Steady build** | The energy climbs song by song, from where it is now to the top in about eight songs. |
| **Euphoric** | Climbs to a high in three songs and stays there, with the brightest (happy, party) songs first. |
| **Wind down** | The energy falls song by song, to the calmest in about eight songs. |

The next song only changes when another song fits the new shape better and still mixes: a build's next song is only
a step livelier, and a radio with few songs at a tempo that mixes may have just the one. **Surprises** lets the mix
stray further.

#### Steady stays steady

A Steady vibes mix is held to the song it **started** from, not only to the last song, so it can't walk step by step
from a mellow house song into drum and bass, or jump to techno at the same tempo. With Surprises at None, a song may
play only when all of these hold; Surprises loosens them a place at a time:

| | None | A few | Some | Lots |
|---|---|---|---|---|
| **Tempo**, of the first song's | within 6 % | within 10 % | within 15 %, or half or double time | anywhere |
| **Energy**, of the first song's | within a quarter | within about half | further still | free |
| **How alike it sounds** | among the most alike half | a little less | less still | any |
| **Kind of music** | the first song's | shares one with it | any | any |

Within those, a DJ mix moves its tempo in little steps: a song more than 3 % faster or slower than the one before
counts against it, and once the tempo starts going up (or down) it keeps going that way rather than back and forth.
Little steps matter because blending matches the beats by changing a song's speed, and more than a few percent can be
heard as the pitch moving. Surprises loosen this too.

A DJ mix also never plays one song twice: not another version and not a remix, so "Free (Hoax Remix)" doesn't
follow "Free".

Tracks cut from a DJ's mixed album are kept to at most one in five songs. A track counts as one when its title or
album says so ("(Mixed)", "DJ Mix", "Mixed by", "Continuous Mix") or when Siansa Beats hears it at full volume at both
ends, with the DJ's blend baked in. Such a track can only be blended in its last two bars, which sounds rushed when
it happens often. When nothing else fits, the mix still takes them.
| **Held to the first song** | strongly | loosely | a little | not at all: the mix can travel |
| **Keys** | count most | a lift up a tone counts too | as before | count least |

- **Tempo:** half and double time don't count as the same tempo below Some (a song at 87 doesn't follow one at 174).
- **Kind of music** comes from Siansa Beats' genres (0.32 or newer): house, techno, trance, drum and bass, breaks and
  bass, hard dance, calm electronic and dance pop within electronic music, and each other genre (rock, hip hop,
  jazz…) as its own. A song that is clearly techno doesn't follow a house song. A song Siansa Beats isn't sure
  about, or has no genres for, is never held back for it.
- **Energy** is how energetic a song is to a listener (Siansa Beats 0.35 works it out for every song, on a scale of
  about 1 to 9), compared song with song: with no surprises a steady mix stays within half a point of where it
  started. It isn't loudness: a loud but slow, heavy song counts as calmer than a hard one mastered quieter. With an
  older Siansa Beats, or AudioMuse-AI alone, it's AudioMuse-AI's energy (a song's loudness), compared only between
  songs the same one measured.

A steady mix picks from four times as many similar songs as it plays, to find enough that fit, and prefers a shorter
mix to one that drifts. When hardly any fit, the nearest ones are let in so the music carries on (another kind of
music last), and the radio may queue fewer songs at a time. Halftime drum and bass (drums that feel like 87, played
in a 174 set) counts as 174 in a mix when Siansa Beats hears it clearly as drum and bass or halftime; a slow song
with only a trace of it stays slow. The other shapes (Steady build, Euphoric, Wind down) are as they were.

**Surprises** (None, A few, Some, Lots): at None every song is a close neighbour of the last in tempo and how
alike it is; the further right, the further a song may stray, though its key still has to go with the last
song's, so a surprise still mixes in. It starts at None. The shape and surprises also apply to Keep playing in DJ
mode, and are kept in Settings; each new song radio starts again from Steady vibes with no surprises. Energy and brightness come from your sound service's analysis (Siansa Beats, or AudioMuse-AI); a song it hasn't analysed counts as
middling.

Without Siansa Beats or AudioMuse-AI, song radio uses Navidrome's similar songs, or Emby's Instant Mix.

## Keep playing

**Settings › Playback › When the queue ends**: what happens when the queue is about to end.

| Choice | What happens |
|---|---|
| **Off** | The music stops when the queue ends. |
| **Steady** | Adds songs like the last one in the queue, so the music carries on in the same style. |
| **DJ** | Adds songs like the last one and orders them for smooth changes: close tempo and keys that go together, shaped as the mix is (see above). Needs Siansa Beats. |

Songs already in the queue or played lately aren't added again, and neither are other songs from the album the
last song is on: Keep playing carries on with music like it from elsewhere in your library. (Only when nothing else is
like it do that album's songs come.) Nor does it add another version (live, remastered and so on) of a song in the queue or played lately. Songs Siansa added by itself are marked in the queue.

## Similar songs, albums and artists

From a song's menu: **Similar songs** and **Similar albums**. On an artist's page: **Fans also like**.

On an album's page, the buttons under its name and details: the **+** and the album's **heart** (a favourite album) on the left,
**Play** in the middle, **Similar albums** (with Siansa Beats or AudioMuse-AI; without one, **Add to queue** stands there) and
**Shuffle** on the right.

- **Play** carries on where you stopped, when you left the album part way: a ring round it shows how far you got,
  and the details line says **Continue from 8**. Press and hold Play to start from the first song instead.
- The **+** opens the page's sheet: **Add to Shortcuts**, **Pin as a card**, **Download**, **Add to queue** and **Add to playlist**, then
  the album's own lines.
- **Shuffle** plays the album shuffled.

While you slide, the cover says **DJ mix**, as in now playing, and the rest of the page dims. Once your finger is on
Play, it turns into a record and the phone clicks; letting go starts the mix. Play stays a turning record while the
album's mix plays.

The same slide works on every list of songs: a playlist, a radio, a mix, a card, Liked songs and the others (not
search results). A list of more than 300 songs mixes a random 300 of them.

On an artist's page, the picture is at the top with the artist's name and how many releases and songs they have
on it. The number is every song on the releases shown, guests' songs included, and every song
they're on elsewhere (the albums under **Appears on**). An album you have in two formats counts with both. **Play** and
**Shuffle** play the same songs. The picture melts into its own colour, which runs on behind the buttons and into the page. An artist with no photo shows
their newest release's cover, blurred, or your theme's colour when there's no cover either. Straight under it are the buttons: the **heart** on the left makes the artist a favourite (in your server too);
**Radio**, **Shuffle** and **Play** on the right.

With more than one type of release, the releases have a heading that says what shows: **All releases ▾**, with the
grid / list switch at its end (with one type, its title and the switch are there instead). Tap it
for a list of the types the artist has (**Albums**, **EPs**, **Singles**, **Live**, **DJ-mixes**…), each with how many
there are, and pick one to see only those releases. **All releases** shows the whole page: popular songs, every
release (each type under its own title), **Appears on**, **About** and **Fans also like**. As you scroll down, the
artist's picture moves up with the page and fades, the buttons fade out as they reach the title bar, and the releases heading stays
pinned under the title bar once it gets there (with one type, its title scrolls away with the page). The artist's name, large at the foot of the picture with their releases and songs under it, moves
up with the picture and stays on the same spot of it; as the name goes under the
title bar it fades out and the bar comes in, in one step: a flat bar in the picture's colour with a thin line under it,
the name small in its middle; the page is cut clean at that line. Scroll back and it all goes the other way. The heart and Play stay on the
page, not in the bar.

An artist with no releases of their own in your library (one who only features on others' songs, or is on a
compilation) shows **Their songs**, the songs they're credited on, in place of popular songs, and **Play** and
**Shuffle** play those. **Appears on** lists the albums they're on.

**Go to artist** in a song's menu and an artist's page open from the library on the phone, so they're there straight away
and work without a connection, also for an artist who is only featured on songs. Only an artist no song in your library
credits is asked from your server. Their biography, similar artists and popular songs are kept on the phone too: they
show at once, and your server is asked again behind that when they're more than a day old (popular songs, three days).

- **Similar songs** come from the best source your setup has: Siansa Beats, once it has your songs' sound; else
  Navidrome's sonic similarity (if the AudioMuse-AI Navidrome plugin is installed), else AudioMuse-AI directly,
  else Navidrome's similar songs (or Emby's Instant Mix).
- **Similar albums and artists** come from the Siansa Analysis plugin: albums and artists that *sound* alike.
  "Fans also like" lists those first, then the artists your server suggests.
  An album you've only just added has none until its sound has been analysed: Siansa says so, and it works later.

## Song path

From a song's menu: **Song path…**. Pick a second song (or a mood) and Siansa builds a queue that moves smoothly
from the sound of one to the other. Choose how many songs. Play it, or save it as a playlist.

## Portal

The **Portal** tab holds what's yours to play, in three parts: **Your Sound**, **Create a Vibe** (below) and the **Time Machine** ([Your listening](your-listening.md#time-machine)). Swipe the page
sideways for the next one. The title says which one you're on, and the three small lines under it where that is: the long
one is this page. Both stay at the top while the page scrolls. A row that
scrolls sideways keeps its own swipe; once it's at its end, a new swipe on it turns the page.

### Your Sound

Your listening as mixes, read by Siansa Beats (1.3 or newer, with its mixes switched on). Pick what it's made from:
the last **90 days**, the last **Year** or **All time**.

- **Daily mixes**: Siansa Beats' Made for you.
- **On this day**: what you played a year ago today, this month last year, last month and last year, each a list to open and
  play. The same cards as [Home's On this day](home-and-mixes.md#arrange-home), and yours only. They come from your play
  history, so they're here with Koito too.
- **Sonic fingerprint**: what the music you play most sounds like, in numbers: its tempo and key, a bar for
  each mood and its main genres. Tap it for [its page](your-listening.md#sonic-fingerprint), or ▶ to play its songs. It's yours only,
  made once a day whatever the stretch, and needs Siansa Beats (any version with your songs' sound) or AudioMuse-AI.
- **Where you're heading**: how the last 30 days differ from the time before them (tempo, energy, mood), and **Next
  steps**, a mix one step further that way, mostly songs you've played little, with its cover and ▶.
- **Your sides**: the few kinds of music you play most, a card for each: its share of your plays, its two main genres,
  its tempo, its energy and when you mostly play it. Each side has a colour of its own, the same on its card and on
  its circle of the sound map. Tap a card to open its mix, or ▶ to play it.
- **Your sound map**: a circle for each of your sides, bigger the more you play it, sides that sound alike close
  together. Tap a circle to see the songs you play most in it, under the map, and ▶ to play its mix. A song tapped
  plays, and the side's mix goes on after it. The side you play most is picked to begin with.
- **Then and now**: this month beside the same month a year ago.
- **Forgotten favourites**: songs you played a lot and then left alone, with a mix for each part of the week you
  listen in most beside them.
- **Play from your charts**: your most played genres, each as a mix of it nearest your own sound.

Every mix here has the cover Siansa Beats drew for it, with its name on it (an older Siansa Beats' mixes have their albums'
covers). Each one opens as a mix page, with the same buttons as every mix: **+** has **Add to Shortcuts**, **Pin as a card**, Download, Add to queue
and Add to playlist. They're new each day and aren't saved to your music server.

**The pin beside a part's title** puts that whole part on Home as a row of its own, and takes it off again: Daily
mixes, On this day, Where you're heading, Your sides, Your sound map, Then and now, Forgotten favourites, and From
your charts. A filled pin means it's on Home. It's the same as the row's **×** under **Arrange Home**, where the row can
be moved, hidden with its eye, and a row of mixes given any look (Where you're heading and the sound map show as they do here). These
are made from the stretch picked here; the daily mixes and On this day are the day's, whatever the stretch.

Siansa Beats' daily mixes are on the Portal and not on Home until you pin them: the **Made for you** row
leaves Home once, when Siansa Beats 1.3 is first connected. **For now** and **More of you** stay on Home.

**With other users shown** beside yours ([Showing several users' music together](servers-and-users.md#showing-several-users-music-together)), a bar under the title picks whose Your Sound
you see. Each part of theirs can be pinned to Home too, as a row named with whose it is ("Kids' sides"). With several
users shown, a pinned part shows each of theirs in turn.

**Without Siansa Beats** this part has the mixes this phone makes as they can be made with your
setup: On repeat always; Your sound and Discover for you when AudioMuse-AI is connected, and Smooth run when it also has the
Siansa plugin (for the songs' keys and tempos) and isn't switched off. Tap one to make it. A line says what Siansa Beats would add. A Siansa Beats from
before 1.3 has its daily mixes here, with these.

### Create a Vibe

**Create a Vibe** is for vibes on the spot. Shape one, say one,
or both, then press the round arrow beside the words box: the mix starts playing and you stay on the page.

- **The mood pad**: drag its dot. Up is more energy, down is calmer; right is faster, left is slower. The pad, your
  picks and the arrow take the colour of the mood you're in, and its name is under the pad ("Easy groove",
  "Late-night drift", "Get moving"…). Let go and the dot settles on the nearest of its 25 places.
  The line under the pad says it: dragging it while a vibe plays changes the vibe.
- **Sounds and genres**: tap **+ Add a sound or genre** (**+ Add a sound, genre or mood** with Siansa Beats 0.51
  or newer) and pick from the list. Nothing is suggested: you choose,
  up to six. **Sounds** are the words your sound search understands (piano, vocals, dreamy…), its own list from
  Siansa Beats or AudioMuse-AI, without its genre words. **Genres** are the ones Siansa Beats hears in your music,
  or your songs' genre tags without it: the main ones (those with most songs) first, and the search box finds the
  rest. Each pick starts as **more** of it (filled). Tap it for **less** (dashed, struck through); tap again to
  take it off. A sound steers the search. A genre comes first: with **more** of a genre the mix is made of that
  genre's songs, the ones that fit the rest best first; **less** leaves that genre's songs out.
  With Siansa Beats (0.51 or newer) there's a third list, **Moods**, under four headings. **Voice**: **Vocals**,
  **Instrumental**, **Female vocals**, **Male vocals**. **Mood**: **Happy**, **Sad**, **Relaxed**, **Party**,
  **Aggressive**, **Cheerful**, **Bittersweet**, **Passionate**, **Intense**, **Quirky**. **Style**: **Danceable**,
  **Acoustic**, **Electronic**. **Tags**: **Beautiful**, **Chill**, **Mellow**, **Easy listening**, **Catchy**, **Sexy**,
  AudioMuse-AI's own mood words, from each song's strongest tags. Siansa Beats hears these in every song. With
  AudioMuse-AI and no Siansa Beats, Moods has what AudioMuse-AI's tags say: **Happy**, **Sad**, **Party** and the Tags.
  They come from one or the other, never both: Siansa Beats when it has your songs' sound. **More** of one puts the songs that have it first and adds
  its words to the search; **less** puts them last. Words you type ask for them too: "sad female vocals" picks
  **Female vocals** and **Sad** for you, unless you've picked or set them aside already.
- **Artists**: **Favourites** (the artists you play most), **A mix**, or **New to me** (artists you rarely play).
- **Or say it**: type what you want to hear ("tired but hopeful", "rainy Sunday", "need to focus"). With AI set
  up it reads your words; what you set on the pad and your picks are used with them. Words count when you press
  the arrow.

**One player.** Create a Vibe has no bar of its own: the mini player is the same as everywhere, and shows what's playing
on Create a Vibe too. The arrow beside the words starts a vibe, with words or with only what you set on the page.

**Steer it while it plays.** The Create a Vibe page stays in charge of its mix: move the dot, change a pick or Artists, and
the songs that come next change, while the one playing carries on. The mix keeps the name it started with. It ends
when you stop playback or play something else; pausing keeps it. While it plays:

- now playing says **Now playing from** and the mix's name at its top (tap it for the mix's own page), and the
  queue says it under **Up next**;
- **+** in the mini player and in now playing saves the whole mix as a playlist, under its name;
- the queue's **Shape your mix** is hidden, as the Create a Vibe page shapes this mix, unless a DJ mix is running.

**Reset** puts everything back. Every mix is kept under **Your vibes**, where it can be opened, renamed or
deleted. A vibe's own page has [the same buttons as every list](home-and-mixes.md#the-buttons-under-the-picture). **Shape
your sound**, in its **+**, opens the same shaping for that mix in a sheet: each
small dot on the pad is one of its songs, the list of genres starts with the ones in this mix, and the mix is made
again as soon as you change something. **Pin to Home** (among your mixes there), **Save as playlist**, **Rename** and
**Delete vibe** are in its **+**.

## Search

**Search** looks in two ways at once: by name (artists, albums, songs) as you type, and by sound once you pause
("dreamy synth pop", "energetic electronic"), where your sound service (Siansa Beats, or AudioMuse-AI) finds songs that sound like your words. Each kind
shows its top five; tap a section's title (**Artists**, **Albums**, **Songs**, **Sounds like …**) to see every
match on a page of its own, with Play and Shuffle at the top for songs.

Names are listed best first: the one called exactly what you typed, then names that start with it, then names with
a word that starts with it, and last the ones that only have the letters inside a word. Typing the artist too
("moderat gita") narrows it down.

Before you type, Search shows your genres to browse, the 30 with the most songs, then **All genres** for every one,
A to Z: type in **Find a genre…** at its top to narrow the list, or tap or drag the letters down its right edge to jump
to one (a long list has them). In
Siansa with Siansa Beats, they're the genres Siansa Beats hears in your music, most songs first: a song is in every genre
it sounds like (its tags play no part there), and a genre's page lists all its songs. The list is saved on your phone, so it shows at once, and it's brought up to date in the background every
half hour. When Siansa Beats is slow or away, the saved list stays. A genre whose songs are all in libraries you hide
(Home's filter) isn't listed, and each genre counts only its songs in the libraries you show. A genre's page shows the
first three lines of what it is, with **Show more** for the rest. Home's **Your genres** shows the same list. Without
Siansa Beats or AudioMuse-AI, or until Siansa Beats has heard enough songs, Search and Home show your library's genre
tags as always: Siansa Beats is never needed. The genre on an album's or an artist's page is still the one in its tags.

## Roll the dice

One song from your library you've never played, at random. "Never played" means your server has no play for it
and it isn't in Siansa's own history. With some music hidden or other users shown, it rolls only from what the
source filter shows.

Roll the dice is in Home's menu (the round button at the top of Home): tap it there, or slide along to it from the
button. While the song is found, the dice tumbles in the menu button and lands on a new face when the song starts.
With animations turned off on the phone, it only fades.

## Discover

<p>
<img src="screenshots/discover.png" alt="Discover: a map of artists like the one picked" width="220">
<img src="screenshots/discover-releases.png" alt="Discover, New releases, each with a preview button" width="220">
<br><sub>Artists like yours, and new releases. The artists and albums in the pictures are made up.</sub>
</p>

Finding music you don't have, on **Search**: tap **Discover** at the end of the search box, or swipe left. The
page follows your finger while the bar stays put, and the Discover pill grows and fills as you go. Tap the pill
again, tap the search box, or swipe right to go back. **Search** in the bottom bar always opens on searching, and Home's "artists for
you" opens Discover. The **Servers** chips below apply to every part.

Discover needs [Siansa Beats](siansa-beats.md). Siansa Beats works it out each night after 3 am from your listening,
so your phone doesn't: the artists you've played most in the last 30 days lead, and all your listening counts a
little. The first time you open Discover, Siansa Beats looks straight away; that takes a minute or two. Without
Siansa Beats, Discover says how to set it up.

**Artists like yours.** Artists you don't have yet, like the ones you play most this month. They're Deezer's related
artists, with Deezer's photo, number of albums and fans; an artist you play a lot leads to more of them.

- **Because you play**: a row of your artists. Pick one and it sits in the middle of the **Map**, with the artists
  like it around it. A thicker line is an artist that's like more of the artists you play. **List** shows the same
  artists as cards, with why each is there.
- Tap an artist for more and a link to Deezer. **Not for me** stops that artist being suggested again.
- **Servers**: when more than one user's music shows on the phone (Settings › Connections), each has a chip here.
  Turn one off and its artists no longer count towards what's suggested: the kids' music, for one. At least one
  stays on.

**New releases.** New albums, EPs and singles from the artists you play most (up to twelve of them) that came out
in the last three months and aren't in your library. Tap one to open it on Deezer. With
more than one kind in the list, chips narrow it to **Albums**, **EPs** or **Singles**.

**Missing albums.** Pick one of your artists (up to twenty, the most played first): Discover says how many of their albums and EPs you have, and lists
the ones you don't. An album counts as yours whatever its edition ("Deluxe", "Remastered", "Mixed") and whether
or not its name carries the artist's; remixes and live albums are their own. An EP named after a song you already
have is a single of it and isn't counted.

**Previews.** **Preview** on a suggested artist, a new release or a missing album plays 30 seconds of it in the app,
straight from Deezer. Your music (or book) pauses for it and stays paused after; a preview is never in your queue, your
history or a scrobble. While it plays it takes the mini player's place, in a light accent colour, and
the song comes back when it ends. **Stop** is on the button and in the mini player.

Artists, new releases and missing albums come from Deezer's public catalogue, asked by Siansa Beats with no
account: only artist names are sent. Your phone fetches the pictures from Deezer, and a preview's sound when you
tap Preview.

Discover has tabs for the parts that are on. Each can be turned off under **Settings › Discovery › Discover
page**: Discover altogether (its pill in Search's box goes, and nothing is asked of Siansa Beats for it), or
**Artists like yours**, **New releases**, **Missing albums** and **Previews** one by one.

## Rediscover

Albums you used to play a lot but not lately. Built from your server's play counts, Siansa's own history and
Koito (if you scrobble there).
