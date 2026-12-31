# Crossfade and DJ blends

How one song passes into the next: **Settings › Playback › Crossfade & DJ blends**. **Off**, **Fixed**, or **Smart**:

- **Smart** decides every change by itself: there's nothing to set. Fades are up to 20 seconds, and in DJ radio and DJ
  mixes, songs that keep a beat blend beat on beat (below).
- **Fixed** fades every change over the length you choose (1–30 seconds, 6 by default). With the Siansa plugin, in DJ
  radio and DJ mixes songs that keep a beat blend beat on beat over the **Blend length in DJ radio and DJ mixes** (4, 8 or
  16 bars), with the bass swapped halfway.
- An album playing in order stays gapless with either.

How Smart decides:

- Smart crossfades follow how songs end and start, measured by the Siansa plugin. A long fade-out starts blending
  early, a hard ending doesn't blend at all. A slow intro fades in slowly, a hard hit comes in at once.
- A song Siansa Beats hasn't analysed, or couldn't be asked about at that moment, blends quickly (1.5 seconds), so two
  beats it can't line up never run over each other. After Siansa Beats can't be reached, it's asked again after half a
  minute, then after longer waits if it still doesn't answer.
- **Cold ends**: when a song ends hard (loud to its last second) and the next one starts hard (loud straight away),
  they don't overlap at all: the old song plays to its very last sound, then a short pause (0.4 seconds, 0.6 when
  their tempos are far apart), then the next song from its start, as a radio DJ plays a cold end. Both songs stay
  whole. When both songs keep a beat (dance music, a DJ radio), there's no pause: the next song starts right as the
  old one's last sound ends, so the music doesn't stop. In DJ radio and DJ mixes there's never a pause. Only when both edges are hard: a soft ending or a soft start
  blends as above. A beat-matched DJ blend still
  comes first.
- Most fades are shorter than 20 seconds, as the songs decide. The full 20 seconds is used for songs the plugin hasn't
  measured yet, and in DJ blends for a quiet intro without a beat.
- Silence at the end of a song is left out: the next song comes straight in. A long fade-out is cut once it's quiet
  (at most the crossfade length of it), so the next song comes in while it's still fading. Only what runs to the very
  end counts: a silence or a quiet passage mid-song never starts the next song, a soft ending that stays at one low
  level is played, and nothing is left out before three quarters of the song. The log says what was left out.
- **After the last beat**: when a song's beat stops well before its end (a beatless outro of 6 seconds or more,
  measured by Siansa plugin 0.5.0), the next song comes in one beat after the last, and the outro plays out under it
  to the end of its sound, its own fade-out and all; only the silence after it is left out. There's no beat to
  clash with, so it needs no beat-matching and works however far apart the tempos are. It can be longer than the
  crossfade length: up to half a minute of outro (then the last half minute of it), and never more than a third of
  either song. Only an outro that winds down (quiet for its last 6 seconds or more) gets that long blend: a beatless
  outro that stays loud is blended only over its last 6 seconds, so two songs never play loud together for long.
- **After a quiet ending** (an old song quiet for its last 4 seconds or more, or a beatless outro that winds down), the
  next song builds up slowly rather than coming in at full level: it reaches its full level at its first change (its
  first phrase change, where its bass comes in, or its first drop, from Siansa Beats' readings), within the quiet
  ending and at most half a minute; without those readings, over the whole quiet ending.
- Songs that run straight on within one album aren't faded, so they stay gapless.
- Radio stations and podcast episodes ([Your Stations](stations.md)) are never faded into or out of.
- Without the plugin's measurements, Smart uses the fixed length. When the song going out keeps a beat but the
  next song hasn't been measured, the blend is short instead, so the two beats don't clash for the whole length.

## Beat-matched blends

A song that winds down at its end (its last five seconds or more well under its own loudness) fades into the next
one over that stretch, up to 12 seconds, where the two beats can't be laid on each other and the keys don't clash.
Whether two voices would clash isn't known: nothing measures where a song is sung.
Where the end isn't soft and the two beats can't be laid on each other, the old song's last bar echoes out on its
own beat and the next drops in on its first downbeat, as a DJ does it (it needs Siansa Beats' grid at the end).

A blend is planned early enough for the longest one (32 bars); when there's no time left for the one picked, because
you moved near the end of the song, a quick one is made instead, or a short blend of whatever is left.

DJ radio, Keep playing in DJ mode and a DJ mix leave out songs longer than 15 minutes (a
whole DJ set or a live recording in one file): they're mixes themselves. You can still start one from such a song.

In DJ playback only: DJ radio, songs Keep playing adds in DJ mode, and a DJ mix started from now playing. An album or
playlist playing on its own never beat-matches. Needs Siansa Beats, or the Siansa plugin
on AudioMuse-AI. Two songs that both keep a beat can clash at the changeover when their beats land at different moments,
like a bad DJ set. Siansa Beats (or the Siansa plugin on AudioMuse-AI) measures the beat grid at each end of every song, so Siansa can
blend them the way a DJ mixes:

- A song that keeps a beat blends into the next one the way a DJ mixes. With plugin 0.4.0, which also finds the phrases (the 4 or 8 bars a song is built from), the
  blend goes **phrase on phrase**: it starts where a phrase of the song going out starts, the next song comes in on
  its first phrase, it lasts whole phrases (as many as the **Blend length** below allows: 8 bars gives one 8-bar
  phrase, 16 bars two, 4 bars half of one), and the song going out is let go
  at the end of a phrase: a short last part-phrase (less than half a phrase) isn't played, so both songs' phrases
  end together. Without phrases, the blend starts on a bar of the song going out, the next song starts on its first
  downbeat, and the blend is the Blend length in whole bars. **With Siansa Beats' fingerprints** (0.78 or newer), the
  blend is laid where the two songs sound most alike: the moment of the old song's end and of the next song's start
  that match best are put on each other, each moved to its nearest phrase start (or bar), and the blend starts that
  many whole phrases earlier. When the Blend length doesn't reach back to the next song's first phrase, it comes in on
  a later phrase of its intro. A place too far from the old song's end for the Blend length, a drop swap, or a mixed
  CD's track is laid as above. Either way the next song plays a touch faster or slower (up
  to 8 %) so its beats keep time with the old song's, matched to the old song as it plays. After the blend the song
  keeps that speed to its end, as a DJ leaves the deck's tempo where it is: nothing glides. A song matched more than
  2 % off its own speed eases back to 2 % over about 25 seconds, in small steps, so a long mix never wanders off. A
  song you start yourself plays at its own speed. A shift of more than 4 % is kept to 8 bars, however long the Blend
  length.
- **Smart picks how to blend (with Siansa Beats' readings at both ends, and the songs' keys from your sound service):**
  - **Long blend**, 32 bars with the bass swapped in the middle: tempos within 2 %, keys that mix, both ends sure of
    their beat, and 8 bars or more without bass at one end. With Siansa Beats 0.60 or newer, only where the two
    songs' vocals won't meet in it.
  - **Drop swap**: the next song comes in 16 (or 8) bars before its first drop, so the drop lands where the old song
    goes; the old song keeps its bass until then. Not when the energy goes down.
  - **Filter fade**, 16 bars: the old song is swept out with a rising high-pass filter, when the next song starts 3 dB
    or more quieter, or the keys only half mix.
  - **Quick swap**, 4 bars: when the keys clash, a beat is under 90 % sure, both songs sing right up to the change
    (fewer than 4 bars without a voice between them), or you moved so near the end that the blend picked no longer fits. Moving in the song keeps the blend picked whenever it still fits.
  - **Echo out**: when the tempos are too far apart to match, the two never play together. The old song's last bar
    echoes out and it stops on the bar line; the next song drops in at full level on its first downbeat as it stops,
    under the last faint repeats. Only into a song whose beat starts right away: one with an intro without a beat
    slides in under the old song instead.
  - **Bass swap**, 16 bars: the usual. Never the same technique twice running when another fits as well.
  - Fixed always uses the bass swap over the bars set. The log says which was picked and why ("smart: …").
  - **Let AI pick close blends** (off by default; needs an AI service set up on Siansa Beats): when two or more ways
    fit about as well, the AI picks the one that sounds most natural. It's asked a minute ahead, told only numbers
    about where the songs meet (tempos, how well the keys mix, how sure the beat is, the bars without bass or voices,
    how loud each end is), never their names. Without an answer in time, Smart picks as above. The log says "(picked
    by AI)".
- **Siansa Beats**: each end of a song is read from where its beat locks onto its grid (the first and
  last 4 bars it all keeps to). A blend stays inside that, and an end needs 80 % of its beats on the grid there to be
  beat-matched, and 80 % of them sitting on the grid. A track cut from a mixed CD carries the DJ's own changeovers at
  its ends. Going out of one, the swap is at its very end, in its last 2 bars (1 when 2 don't fit): the next song comes
  in on its first downbeat on a downbeat of the old one, beat 1 on beat 1, since the CD already did the blending.
  Without a downbeat to trust at both ends (bars only assumed from a song's first beat), it's a cut on the beat
  instead: the old song to its last beat and the next on the very next one, so there's no gap and no bars laid on each
  other out of place. A next song that's a CD's track too starts at its lock, after the CD's last record. Into a CD's
  track from a normal song, the blend starts at its lock and is kept to 16 bars at most. Without a lock it gets a short
  blend.
  - Two songs are beat-matched only when Siansa Beats has a grid for both (or, without Siansa Beats, the plugin's
    readings for both): one with a grid and one without gets a short blend, never the two readings laid on each other.
  - **The drums are checked as they play.** While the two songs play together, Siansa listens for each one's kicks.
    If they land more than 30 ms apart (one song's grid is wrong, so the blend would sound like two drummers), the
    blend is handed over in about four beats in place of playing on. Decided once, in the first half of the blend,
    when enough kicks of both were heard; the log says "Drums apart".
  - **A wrong grid gets fixed, once.** A song whose kicks land more than 20 ms off its grid is reported to Siansa
    Beats. Once that's happened in blends with two different songs, Siansa Beats fixes that end of the song: it moves
    the grid when the reports agree, or analyses the song again when they don't. If it's still off after that, that
    end gets a short blend without beat-matching from then on. Each end is fixed only once, so nothing repeats.
  - A song whose beat comes in more than 8 seconds into it (an ambient intro) isn't beat-matched from there, which
    would skip its intro: it slides in under the old song from its start, and the old song is gone a bar before
    its beat comes in.
  - Siansa asks for a song's readings again after half an hour when Siansa Beats hadn't analysed it yet, so a
    song analysed since is blended on its grid.

In DJ playback, a blend where one end has no beat at all (a beatless
intro, an ambient outro) runs the whole crossfade length: there's nothing to clash with, so the next song comes in
under the old one as a DJ would, fading in over the first half. A song going out without a beat only gets that
when it winds down (quiet for its last 6 seconds or more); one that's still loud to its end, and two beatless songs
that are both loud where they meet, get a short blend of about 6 seconds, so the song isn't cut short.

Whatever the setting, two songs that both keep a beat but can't be matched (tempos more than 8 % apart, counting
double and half time as the same; a beat that isn't steady; a stream that can't jump to a point) get a short blend,
so their beats clash only for a moment. A beatless ending or start keeps the smart blend as before.

**Blend length** (4, 8 or 16 bars; 8 by default): how long a beat-matched blend is, counted in bars the way a DJ
counts it. It's apart from the crossfade length, so ordinary fades can stay short while DJ blends run long: 8 bars
is about 15 seconds at 128 BPM, 16 bars about 30. A blend starts on a bar, so it runs to the song's end a part-bar
longer, and it never takes more than a third of a song: into a short song it's laid over fewer bars, still beat
on beat.

**Three-band EQ** (always on, with no setting): each beat-matched blend rides the lows, mids and highs of both songs
separately, the way a DJ uses a mixer's EQ.
- **Lows:** the old song's bass is taken away (a filter sweeping up to about 200 Hz) while the new song's, fully cut
  at first, is let in, over the first half of the blend (the middle in a long blend, the end in a drop swap). Two
  kick drums or basslines never play at once, so a blend a few ms out of step is heard as a mix, not a flam.
- **Highs:** the new song's hats come in first, from 12 dB down to full over the first quarter; the old song's go down
  as much over the last quarter.
- **Mids** (where a voice is): the new song's come in over the first half and the old song's go over the second.
- **Never two vocals at once** (with Siansa Beats 0.60 or newer, which finds where each song sings; from 0.61 only
  once **Find vocals** is switched on under its Setup, as it makes the analysis much slower): when both songs
  would sing at the same moment of the blend, the mids and highs are swapped on a bar line instead. The old song's
  voice is cut over the bar before it and the new song's let in over the bar after it, so one voice is heard at a time.
  The bar is chosen to cut off the least singing, weighing each song by how loud it is then in the blend, a phrase
  line winning a near tie. Two vocal songs still blend; their voices just never overlap. Without the vocals known
  for both (a song not separated yet, or a blend outside the ends Siansa Beats separated), the EQ crosses over as
  above. The log says which it did ("EQ: mids swapped at bar 9 of 16 (both sing for 5.2 bars of it)").

**Each blend mixed a little differently:** a long blend, a bass swap or a quick swap that's on the bars, with its
phrases known, picks one of four ways to ride the EQ, never the same one twice in a row:
- **Glide:** as above, everything crossed over smoothly.
- **Bass swap on the bar:** both basslines swapped at once on the phrase line halfway, the new song's hats coming up
  over the 4 bars before it.
- **Tease, then swap:** the new song comes in on its hats alone, its mids later, and its bass at once on the last
  phrase line.
- **Bass, then mids, on the bar:** the basslines swapped at once on one phrase line and the mids (the voices) on the
  next.

A swap "at once" lands on the old song's own bar line to within a millisecond, over 8 ms so it doesn't click. Where
both songs would sing at once, the mids still swap where only one voice is heard. A filter fade, a drop swap and an
echo out keep their own way out, and a blend that isn't sure of its bars or phrases glides. The log names the style
("EQ: tease, then swap: …"), and **Mark the last blend** keeps it, so a style that doesn't suit your music shows up.

When a blend changes a song's speed, its pitch moves with it, like a DJ's pitch fader (by at most two thirds of a
semitone at 4 %). Echo at the end is off for now and not shown in Settings.

Tempos are counted the way a DJ counts: a beat the plugin read at half time (drum and bass at 87, house at 63)
is doubled, so a blend's bars are real bars. Tracks of a continuous mix ("(Mixed)", "[Mixed]", a "DJ Mix" or
"Mixed by" album) already hold the neighbouring tracks blended in, so they're never beat-matched: into and out of
one the blend is short, and within its album the tracks run straight on, gapless.

A quiet build-up that
keeps a steady beat with clear bars is laid on the old song's beats too, so when its drums come in they're in
step.

Downbeats are the hardest thing to hear in a recording. When the plugin couldn't hear a song's
bars or phrases but the song was made on a grid (a whole number of BPM, steady from start to end), its downbeats and
8-bar phrases are assumed to count from its first beat, as DJ software assumes, and the blend is laid phrase on phrase
all the same; the log says "assumed". When that doesn't hold either, the songs are laid beat on beat, and a mix can
land a beat off. The log says how each blend was planned and
how far the next song was out of step. Behind the scenes, a second copy of the song going out plays silently for
the last 14 seconds before a blend and is brought in step with the one you hear (a jump or two, then a short nudge
of speed, each judged only once the phone reports a real position, which takes a few seconds), so it can take the
song over without a hitch; a blend may start up to a bar late rather than out of
step. Songs the plugin measured before it measured beats keep their loudness and
fades and get their beats when the plugin measures them again: see the **Beat grids** section on the plugin's settings page
([AudioMuse-AI](audiomuse.md)).

Crossfades only happen on this phone: on a TV or speaker, songs play back to back. They're not used with Repeat
one, or while the sleep timer lets a song finish.

That goes for a DJ mix too: a TV or speaker plays each song by itself, so the mix's songs come in their order, without
blends. **Start a mix** says "No blends on" and the device's name under DJ then, and a short note says so when a DJ mix
starts or moves there, once for each device until Siansa is closed. On the phone the mix blends, over Bluetooth too.
