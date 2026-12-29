# How it works

How Siansa works things out, for the curious. Everything here runs on your phone, except where it asks your own
servers.

## Your taste

Many features start from a picture of what you like, built **on the phone** from:

- Siansa's own history: what you played, at what time of day, and what you skipped;
- Koito or ListenBrainz top artists and songs this month (if you scrobble there);
- Last.fm top artists and songs this month (if you're signed in);
- your server's most played albums.

From that, each artist gets a weight from 0 to 1 (how much you play them lately), and songs you skipped more than
once lately, or in the last few days, are marked as skipped. Only small summaries ever leave the phone: a few
artist names in the AI prompt, never your history.

## Today's mix and vibes

**Without a sound service, or with Home's mixes set to This phone**, the mix is picked from your library by genre: genres the
vibe's words name first, or the moment leans to (rain to acoustic, folk and jazz; a run to dance and techno), then genres
you usually play at this hour, then the rest, with a little chance. Songs you played lately, skip or play most stay out
while there's enough else. It's named after the vibe, and no AI is asked. With a sound service it goes as follows.

This is how this phone makes them. While Siansa Beats (1.8 or newer) makes Home's mixes it makes Today's mix as well, from
your listening and with no vibe: see [Today's mix from Siansa Beats](home-and-mixes.md#todays-mix-from-siansa-beats).

1. **The search.** With AI on, the AI turns the vibe's guidance (and the moment, if allowed) into a title, a sound
   search and up to three sound concepts. Without AI, the vibe's fallback sound search is used, nudged by the
   moment.
2. **Your sound service** runs that search over your library by sound (text-to-audio search), and its "alchemy" finds a
   second pool: the vibe's sound, pulled away from your most played songs.
3. **Picking** the day's songs:
   - your most played songs and songs you skip never come in; songs played in the last few days only when nothing
     else is left;
   - the **Surprise** share comes from the second pool, from artists you don't play much;
   - artists you play a lot, and artists in yesterday's mix, weigh less;
   - each artist appears only a few times, and a little randomness makes sure two days never come out the same.
4. **Matching.** The songs it found are looked up in your library by id, or by title and artist when they're known
   under another server. Songs not in the music the source filter shows are left out.
5. **From the library.** When fewer than half of those songs are in the music shown, the rest of the mix
   comes from the music shown: songs whose genre is one of the words of the vibe's search,
   then genres you usually play at this hour, then the rest, with the same rules for recent, skipped and most
   played songs, and two or three songs per artist.

A mix is made once per vibe per day and kept. **Make a mix now** makes it again.

## Song radio

The first song always plays first. Your sound service finds songs that sound like it and share its mood. Whenever only a
few songs are left, more are found:

- **Stay close**: always like the first song.
- **A little**: every other batch looks like the song playing, but keeps only songs that are also like the first
  song; when too few are left, it goes back to the first song.
- **Wander**: each batch is like the song playing, so the radio drifts.

Songs already heard on the radio aren't added again.

## DJ order

DJ mode (Keep playing, song radio) orders songs for smooth changes. From the last song, each next song is the best
change from the one before:

- **how alike** it is to the starting song (the sound service's ranking),
- **tempo**: the closer the better; half and double time count as the same (a 70 BPM song mixes into a 140 BPM
  one),
- **key**: on the Camelot wheel DJs use, the same key is best, then its neighbours,
- and a **new artist** is better than the same one again.

Tempo and key are taken **where the songs meet**: the end of one song against the start of the next, as Siansa
Beats measures them (the first and last 30 seconds). A song with a slow intro or a calm outro is matched by those,
not by its middle. How the two ends sound counts too. With Siansa Beats 0.78 or newer, each end has a neural fingerprint of
its sound, second by second, and Siansa asks which of the songs that could come next starts most like this one ends.
The same answer says where in the two ends they sound most alike, and a beat-matched blend is laid there
([Playback](playback.md)).
Without fingerprints, the ends' overall sound (bass-heavy, bright, full or thin) is compared instead. A song still going at full level into one that starts quiet counts against the change, as the
mix would seem to drop there. Without those measures, the whole songs' tempo and key are used.

Once the songs are picked, a steady mix is made better where it's weakest: songs, or runs of up to three, are moved
to another place when that mends a poor change, the first song staying first. An album's or playlist's DJ mix does
the same (up to 60 songs).

When the sound service doesn't know a song's tempo or key, that part counts as neutral.

## Levelling

Each song gets one volume, from **one** source, never two at once:

- With **Track** levelling, the song's loudness is brought towards the target: −18 LUFS (close to what ReplayGain
  aims for) or −14 LUFS.
- The loudness is the Siansa plugin's measurement of the audio (EBU R128, in LUFS) when that's the chosen source
  and the song is measured; otherwise the song's ReplayGain tags. The tags bring a song to −18 LUFS, so with the −14
  target their gain is raised by 4 dB.
- **Album** levelling keeps the album's tags when the song has them, since the plugin measures songs one by one.
- **Smart** levelling looks at the songs around the one playing. When it runs straight on from the one before in the
  same album (the next track, or track 1 of the next disc), or into the next, the run gets one level: the album's
  ReplayGain tags when it has them, else the level of the run's first song, carried on (a measurement that arrives
  later doesn't change it). When the whole queue is one album, shuffled, each song gets the album's level: its tags,
  or the album's songs measured so far taken together. Otherwise each song gets its own level, as with Track.
- Like ReplayGain, levelling works through the player's volume, so it can only **turn songs down**. That's why −14
  can't raise quiet songs to it.

## Smart crossfades

The Siansa plugin measures how each song starts and ends (the MixRamp idea from the MPD player): for a range of
levels, how long after the start the song first gets that loud, and how long before the end it's last that loud.

For each change of song, the **overlap** is the current song's quiet tail plus the time the next song takes to get
going, up to your crossfade length:

- a long fade-out starts blending early; a hard ending doesn't blend at all;
- a slow intro fades in slowly; a hard hit comes in at once;
- the next track of the same album (same or next disc) isn't faded, so live albums and DJ mixes stay gapless.

The current song fades out over the whole overlap and the next one fades in, both "equal power" so the loudness
doesn't dip in the middle. Without measurements, the fixed length is used, except after a song that ends on a beat: then the blend is short, since the next song's beat can't be followed. Siansa fetches the measurements of the
next few songs whenever the queue changes, so a radio or a reshaped DJ mix has them before its first blend.

## When a song counts (scrobbling)

A play counts once you've heard the chosen share of the song (50% by default, from 10% to 100%) **or four
minutes**, whichever comes first. Songs of 30 seconds or less never count, and neither does anything heard for
under 10 seconds. Counted plays wait in a queue on the phone and are sent when there's a connection.

## Song length

Some files carry a wrong length in their header (some Dolby E-AC3 .m4a files claim over 30 minutes). When the
player's length is more than 1.5 times, or less than half, what your server says, the server's length is used for
the seek bar and the time left. While such a song plays, the next song is loaded ahead by size rather than by time,
so playback stays gapless.

## Roll the dice

A random song you've never played: your server has no play for it, and it isn't in Siansa's history. Siansa asks
your server for random songs, a batch at a time, until it finds one. With libraries or users hidden, or other
users shown, it rolls from the synced library instead, so it only picks from what's shown.

## Shape your sound

Moving the pad's dot or a dial doesn't ask the AI again. It re-runs the sound search (three times as many songs
as the vibe plays) and re-ranks the results:

- **The sound pad** (energy up and down, speed left and right, five steps each) moves songs up or down by their
  energy and tempo, compared with the rest of the results. A vibe's songs are drawn on it by their own tempo
  (60 to 180 beats a minute, left to right) and energy (bottom to top).
- **Niche ↔ Familiar** moves songs by how often you play their artist.
- **The AI's sound dials** steer the search towards (+) or away from (−) a sound concept, with the sound service's
  steering weights 1, 2, 3, 5 and 10.
- **The mix's own sound dials** come from Siansa Beats (0.32 or newer), which says the genres each of the vibe's
  songs is in by its sound. A genre becomes a dial when the songs differ in it: at least 3 songs have it, and
  between about an eighth and four fifths of them. The ones that split the mix most evenly come first; up to
  five dials show at once. These dials don't steer the search: they move each song found by how much it is of
  that genre.

## Time Machine counts

Plays come from Siansa Beats or Koito, with Siansa's own history, merged by artist and title. The same listen usually
reached each of them, so a song's count is the **highest** of them, never the sum. Last.fm isn't read for these.

## Discover's artists

Siansa Beats works them out each night (Siansa Beats' own README says more). It takes your 25 most played artists:
each one's plays in the last 30 days count most, and all your plays add up to a little more, so this month's
favourites lead and old ones still come. For the first 15 of them it asks Deezer for related artists. An artist is
scored by how much you play the artists it's like, and how near it is to each (Deezer's first is nearest). Artists
you already have, and the ones you said aren't for you, are left out; up to 18 are kept.

Each artist says which of Siansa Beats' music servers the artists it's like are on. On Discover, a server chip
that's off leaves out what came only from that user's server; an artist your library doesn't have at all (heard
elsewhere) is on no server and stays.

**Whether you have an album** (Missing albums, New releases): the two names are compared by their words, without
what's in brackets (unless it says remix, live, acoustic, instrumental or demo), without the artist's own name and
without words that only say which release it is (deluxe, edition, remastered, mixed, EP…). The same words, or all
the words of the shorter name (two at least) in the longer, is the same album. A release named after a song of
theirs you have is a single of that song.
