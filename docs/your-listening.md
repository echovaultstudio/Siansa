# Your listening

## Your month and your year

Wrapped-style pages for this month, last month, this year and this month a year ago: your top songs, albums and
artists, artists rising into your rotation and dropping out, genres you played more or less than before, and the
time of day you listen most. The top of the page shows the period in big letters on a soft picture of the artist you played
most, with chips for the four periods under it. Built from Siansa Beats (if you scrobble there; it needs Siansa Beats 0.33 or newer),
else Koito, your server's play counts and Siansa's own history. They don't need a sound service (Siansa Beats or AudioMuse-AI) or AI.

## Time Machine

A part of the **Portal** tab (swipe to it); Home's Time Machine card opens it too. It opens at the current
month each time you come to the Portal from another tab. Opening an artist or album from it and going back keeps the month you picked.

Any month or year you played music, laid out like Your month: minutes, plays, artists and songs at the top, your
top artists with their plays, your top songs, top albums, your listening clock and how your taste moved against
the month or year before. The top shows the month or year in big letters (tap it for the list of years), what you played and who you played most,
on a soft picture of that artist. The page opens at once and the picture
fades in; going to another month keeps the last one on the page, dimmed, until the new one is there. It all comes from Siansa Beats or Koito (whichever you scrobble to),
otherwise Siansa's own history. Last.fm isn't read for these: Siansa only takes this month's top artists and songs from it, for the taste your mixes are made from. With **Scrobble to Siansa Beats** on, nothing else needs
setting up: Siansa Beats keeps the history, including what you imported there from Koito or Last.fm. A song counts as in your library when its title and artist match, on any album: a remastered, mono, single
or "feat." version, a title with or without its apostrophe ("I'm", "Im"), and "The Beatles" for "Beatles" all
count. Songs not in your library are listed too, marked "Not in your library" (you can hide them). **Create memory** saves the list as a playlist, named like "Time Machine - March 2019".

Home has a **Your listening** card with your top songs, artists and genres of the last 7 days, 30 days, year or all
time, and this time last year, this day last year, last month and last year, ready to play: see [Home and mixes](home-and-mixes.md).
Its plays come from Siansa Beats when you scrobble there, else Koito, else Siansa's own history.

When you scrobble to more than one of them, the same listen usually reached each, so a song's count is the
highest of them, never the sum. Months and years that are over are kept on the phone, so they open at once;
the current one shows what the phone had and then updates with your latest plays (within 15 minutes).

## Your play history

Siansa keeps every play on your phone: which song, when, and how long you heard it. Recently played, Last played, the
play counts of your own cards, your taste and your mixes come from it.

With **Scrobble to Siansa Beats** on and Siansa Beats 1.4.6 or newer, it's in step with Siansa Beats: your listens go
there, and what Siansa Beats has besides comes to the phone, half a minute after a start and then every half hour. That's
what you played on your TV or another phone, and the years you brought in there from Last.fm or Koito. So Time Machine
and Your listening also work without a connection, from the history on this phone. Listens you remove in Siansa Beats
leave the phone too. Without Siansa Beats, the phone's own history works alone.

## Your Sound

The page in Your Library, under **Your listening**, of what the music you play most sounds like: average moods and genres, typical tempo and the most common scale,
with the songs themselves. Its numbers are also a card on [Portal › Your Sound](discovery.md#your-sound), which opens it. They come
from Siansa Beats' (or AudioMuse-AI's) analysis of the songs closest to the sound of your most played ones.
AudioMuse-AI calls this your **sonic fingerprint**: without Siansa Beats, or when it can't answer, Siansa asks AudioMuse-AI for it, and the page says so.
It's made once a day; the round arrow makes it again. It goes by the songs you've played most of all time, so it changes slowly: when it comes
out the same, Siansa says it's up to date. The top of the page is a soft blend of the covers of the first few songs.

All three pages share one look: only the picture at the top changes with the music; the tiles with the big numbers are the
same faint, see-through white everywhere, so they read on any picture.

## Scrobbling

**Settings › Scrobbling**:

- **When a song counts**: once more than the chosen share of it has played (40% on [a new install](settings.md#what-a-new-install-starts-with)), or four minutes,
  whichever comes first. Songs under 30 seconds never count. Listens made offline are sent later.
- **Your server** (**Record plays in Navidrome**, also used for Emby): keeps play counts and "recently played" there, and shows
  what's playing. If your server itself is linked to Last.fm or ListenBrainz, leave the matching option below off,
  or plays count twice.
- **Siansa Beats** (**Scrobble to Siansa Beats**; shown when Siansa Beats 0.29 or newer is set up in Settings ›
  Services, and on from then on on a new install): keeps your listening history in Siansa Beats, under the name you sign in to your music server with.
  Siansa reads it back from there for **Time Machine**, **Your month and your year**, **Rediscover** and the taste
  your mixes are made from, so Koito needn't be set up for those.
  A listen reaches it by the same rules as everywhere else: **When a song counts**, and **Users**.
  **Skips** go to it too (Siansa Beats 0.64 or newer): a song you leave for another one, with Next, Previous or a pick
  from the queue, after hearing a second or more of it and before it counts. Siansa Beats keeps which song and when.
  Its mixes then weigh a song you skip less, and don't bring it back as a new find for a while (see
  [Home and mixes](home-and-mixes.md)). A song that ends by itself, or that you leave by playing something else
  entirely, is no skip. Skips go nowhere else.
  Its **Listening** page shows any month or year: your top songs, artists and albums, hours, when you listen. You
  can bring in an export of Koito or Last.fm there, and have it send your listens on to Last.fm; turn **Last.fm**
  off here then, or plays count twice.
- **Last.fm**: uses your own Last.fm API account (create one at last.fm/api/account/create and copy the API key
  and shared secret). Hearts are sent to Last.fm as loved tracks. Each listen carries the song's artist, title, album
  and the album's artist, so Last.fm finds the album and its cover for songs credited to several artists and for
  compilations; Last.fm takes no pictures from Siansa itself, so a song it doesn't know under those names shows
  none. Through Siansa Beats the same goes, from Siansa Beats 0.37.
- **ListenBrainz / Koito**: for Koito, its address and an API key from Koito's settings. Leave the address empty
  for listenbrainz.org. **Send listens** switches it off without forgetting it; **Remove** (or saving with the
  token emptied) takes it away. If listens still arrive there with it off, your music server may be sending them
  itself (Navidrome can be linked to ListenBrainz or Koito): see **Your server** above.
- **Users**: turn a user off, and songs from their library aren't sent anywhere while you listen as you.

**Listens from other apps.** Siansa Beats 1.1 and newer also takes listens from other players and tools, through an
address that works like a ListenBrainz server: Navidrome, Jellyfin, Pano Scrobbler on Android (which picks up
Spotify, Apple Music and any other app on the phone) and Web Scrobbler in a browser. Make a token for each listener
on Siansa Beats' page (**Listening › Settings › Other apps**) and paste it with the address into the tool. They then
count in **Your listening** and **Time Machine** too; a song that isn't in your library counts there but isn't picked
for mixes. One play sent by both Siansa and a scrobbler on the same phone is kept once. Set-ups for each tool:
[Siansa Beats' README](https://github.com/echovaultstudio/siansa-beats/blob/main/beats/README.md#scrobbling-from-other-apps-listenbrainz).

Hearts (favourites) sync to your server and, if connected, to Last.fm. With **Scrobble to Siansa Beats** on, they
also go to Siansa Beats, which loves the song on Last.fm when it sends your listens on there.
