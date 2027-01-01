# Crossfade and DJ blends

How one song runs into the next. Set it under **Settings › Playback › Crossfade & DJ blends**:

- **Off**: songs play one after another.
- **Fixed**: every change fades over the length you choose, from 1 to 30 seconds.
- **Smart**: Siansa decides for each change. There's nothing to set.

An album playing in order always stays gapless.

## How Smart decides

It goes by how the songs really end and start, as [Siansa Beats](siansa-beats.md) measured them:

- A long fade-out starts blending early. A hard ending doesn't blend at all.
- A quiet intro comes in slowly. A song that starts loud comes in at once.
- When one song ends hard and the next starts hard, they don't overlap.
- Silence at the end of a song is skipped.
- A song that hasn't been measured gets a short, plain fade.

Without Siansa Beats, Smart uses a fixed length.

## Beat-matched blends

In a DJ mix, a DJ radio, or **Keep playing** set to **DJ**, songs are mixed as a DJ would. This needs Siansa Beats, which
knows every beat of your songs.

- **On the beat.** The next song starts on a phrase of the one playing, and plays a touch faster or slower so the beats line
  up. Its pitch moves a little with it, as on a turntable.
- **One bassline at a time.** Bass, mids and highs are swapped separately, so the two songs don't fight.
- **One voice at a time.** If you switch on **Find vocals** in Siansa Beats, two singers never overlap either.
- **Different every time.** Siansa picks the blend that suits the two songs: a long one when tempo and key match, a quick one
  when they clash, or an echo when the tempos are too far apart.

Some songs aren't blended this way:

- Songs without a steady beat, or too far apart in tempo, get a short fade.
- Tracks cut from a DJ's mixed album already have the next song in them, so they change over right at the end.
- Songs longer than 15 minutes are left out of DJ mixes, unless you start one from them.

**With Fixed**, you also choose how long these blends are: 4, 8 or 16 bars. Eight bars is about 15 seconds of dance music.

**Let AI pick close blends** lets an AI choose when several blends fit about as well. It needs an AI service set up in
Siansa Beats, and only gets numbers about the songs, never their names.

## A blend sounded wrong?

Turn on **Bad blend button** on the same page. During a blend, and for a minute after it, a **Bad blend** button shows on
now playing. Tapping it puts that blend on a list in Siansa Beats and in your log.

Siansa also listens along. If a song's beats turn out to be off, it tells Siansa Beats, which corrects them.

## Where blends don't work

- **On a TV or speaker**, songs play one after another, also in a DJ mix. Bluetooth is fine.
- With [Untouched playback](playback.md#untouched-playback) on. A DJ mix asks to pause it.
- With Repeat one, or while the sleep timer lets a song finish.
- With radio stations and podcasts.
