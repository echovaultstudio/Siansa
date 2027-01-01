# How it works

How Siansa works things out, for the curious. It all happens on your phone, except where it asks your own servers.

"Sound service" below means Siansa Beats, or AudioMuse-AI if you use that instead.

## Your taste

Many features start from a picture of what you like. Your phone builds it from:

- what you played in Siansa, when, and what you skipped;
- your top artists and songs this month on Koito, ListenBrainz or Last.fm, if you use one;
- the most played albums on your server.

Each artist gets a weight for how much you play them lately. Songs you skipped in the last few days, or more than once
lately, are marked as skipped. Your history never goes to an AI: at most, a few artist names do.

## Today's mix and vibes

With Siansa Beats making Home's mixes, it also makes Today's mix, from your listening
([more](mixes.md#todays-mix-from-siansa-beats)). Otherwise your phone makes it, the same way it makes a vibe:

1. **The search.** With AI on, the AI turns the vibe into a title and a sound to search for. Without AI, the vibe has a
   search of its own, nudged by the time of day and whatever else you allow in Use the moment.
2. **The songs.** Your sound service finds songs with that sound. It also finds a second group, further from what you
   play most, for the **Surprise** share.
3. **The pick.** Songs you skip and your most played songs stay out. Songs from the last few days only come in when
   nothing else is left. Artists you play a lot, or that were in yesterday's mix, count for less, and each artist
   appears only a few times. A little chance keeps two days from being the same.
4. **The rest.** When too few of the songs are in the music you show, the mix is filled up from your library by genre.

**Without a sound service**, or with Home's mixes set to **This phone**, the whole mix is picked by genre: first the ones
that fit the vibe or the moment, then the ones you usually play at this hour.

A mix is made once a day for each vibe. **Make a mix now** makes it again.

## Song radio

The first song plays first. Your sound service then finds songs that sound like it, and more whenever only a few are left:

- **Stay close**: always like the first song.
- **A little**: every other batch follows the song playing, but still has to be like the first one.
- **Wander**: each batch follows the song playing, so the radio drifts.

A radio never plays the same song twice.

## DJ order

A DJ mix puts songs in an order that makes each change smooth. It looks at:

- **how alike** the songs sound;
- **tempo**: the closer the better. Half and double count as the same, so 70 BPM goes into 140 BPM;
- **key**: the same key is best, then its neighbours on the Camelot wheel that DJs use;
- **the artist**: a new one is better than the same one again.

With Siansa Beats, tempo, key and sound are compared **where the songs meet**: the end of one against the start of the
next. So a song with a slow intro is matched by its intro, not by its middle. A loud ending into a quiet start counts
against a change.

Then the weakest changes are mended by moving songs around. The first song stays first. Playing an album or playlist as
a DJ mix works the same way, for up to 60 songs.

## Levelling

Each song gets one volume, from one source: the loudness your sound service measured, or the song's ReplayGain tags.
It's brought to −18 LUFS (what ReplayGain aims for) or −14 LUFS, whichever you set.

- **Track** gives every song its own level.
- **Album** uses the album's tags when a song has them, so quiet songs on an album stay quieter.
- **Smart** gives an album played in order, or shuffled by itself, one level. Everything else is levelled song by song.

Levelling can only **turn songs down**, never up. That's why −14 can't make a quiet song louder.

## Smart crossfades

Siansa Beats measures how each song starts and ends. The blend is as long as the first song's quiet tail plus the time
the next one takes to get going, up to the length you set:

- a long fade-out starts blending early, and a hard ending doesn't blend at all;
- a slow intro fades in slowly, and a hard hit comes in at once;
- the next track of the same album isn't faded, so live albums stay gapless.

Without measurements, the length you set is used, and a shorter one after a song that ends on a beat.

## When a song counts (scrobbling)

A play counts once you've heard the share you set (40% to begin with) **or four minutes**, whichever comes first. Songs of
30 seconds or less never count, and neither does anything you heard for under 10 seconds. Plays wait on your phone until
there's a connection.

## Song length

Some files say the wrong length: a few Dolby .m4a files claim over 30 minutes. When the file and your server are far
apart, Siansa goes by your server.

## Roll the dice

The dice play a random song you've never played: your server has no play for it, and neither has Siansa. It only picks
from the libraries and users you show.

## Shape your sound

Moving the dot or a dial doesn't ask the AI again. It repeats the sound search and sorts what it finds:

- **The sound pad** goes by energy (up and down) and tempo (left and right). The vibe's songs are drawn on it.
- **Niche ↔ Familiar** goes by how often you play the artist.
- **The AI's sound dials** steer the search towards a sound, or away from it.
- **The mix's own sound dials** are genres that Siansa Beats hears in some of the songs, but not in all of them. Up to
  five show at once.

## Time Machine counts

Plays come from Siansa's own history and from Siansa Beats or Koito. The same play often reached more than one of them, so
a song shows the **highest** count, not the sum. Last.fm isn't read for this.

## Discover's artists

Siansa Beats works these out each night. It takes the artists you play most, this month's above all, and asks Deezer who
is like them. The more you play an artist, and the closer the match, the higher a suggestion comes. Artists you already have,
or said aren't for you, are left out.

**Missing albums** and **New releases** compare names by their words. "Deluxe", "Remastered" and the like are ignored, so
a new edition of an album you have doesn't show as missing. "Live", "Remix" and "Acoustic" do count as a different one.
