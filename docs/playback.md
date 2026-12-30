# Playback

## Streaming quality

**Settings › Playback › Streaming**, the quality set separately **on Wi-Fi** and **on mobile data**:

- **Original**: the file as it is on your server. Best on Wi-Fi.
- **Opus 96–320 kbit/s**: converted by your server, to save data. Navidrome uses its "opus" transcoding profile;
  Emby and Jellyfin convert with their own ffmpeg (your user there must be allowed audio transcoding, which is the
  default).
- A file that is Opus already is played as it is, whatever you choose: it's small, and the servers don't convert it
  again.

Moving to another spot in a converted song has the server start a new conversion from there, so it takes a moment.

Siansa always plays the quality you chose; it never switches by itself. Changes apply from the next song.

## Untouched playback

**Settings › Playback › Untouched playback** (off as it comes) plays each song as its file is: at its own sample rate
(44.1, 48, 96 kHz and so on) and its full bit depth, straight to your phone's sound output.

Without it, every song goes through Siansa's own mixer, which runs at 44.1 kHz. That's what lets two songs sound at
once, so it's needed for crossfades and DJ blends. Most music is 44.1 kHz and passes through it unchanged; a 48 kHz or
hi-res song is converted to 44.1 kHz there (you won't hear it, but it isn't the file as it is).

While Untouched playback is on:

- **Crossfades and DJ blends are off**, as nothing can be blended on the way out. Songs play back to back, and albums
  stay gapless. **Crossfade & DJ blends** can still be set: they're what a DJ mix uses once it has paused Untouched
  playback (below). Its summary says "DJ mixes only" meanwhile. With crossfade **Off**, a DJ mix isn't blended either.
- **Starting a DJ mix asks first**: "DJ mix pauses Untouched playback", with **Pause it and start**. Say yes and
  Untouched playback is set aside for that mix only: the song stops for a moment and the mix starts, blended. The
  switch stays on (it says "Paused for the DJ mix that's playing" under it), and when you play something that isn't a
  DJ mix, Untouched playback is on again by itself, from that song. Say **Not now** and nothing changes.
  The DJ mix bar in now playing is drawn fainter meanwhile, and **Start a mix** says "Pauses Untouched playback for
  the mix" under DJ. Keep playing in DJ mode, which adds songs by itself, doesn't ask: its songs play without blends.
  Nor does a DJ mix you start while music plays on a TV or speaker, where nothing is blended: that one asks when it
  comes back to the phone.
- **The equaliser is off**, since it changes the sound.
- **Levelling still works**: it only turns the volume of a song up or down.
- Set **Streaming quality** to **Original** to get the file itself: Opus is a conversion made by your server.

Switching it pauses the song for a moment and carries on from the same place.

What happens after Siansa is up to Android and what you listen on. Bluetooth runs at the rate the phone and the
headphones agree on (you can see and set it in Android's developer options), and Android converts whatever doesn't
match it; Bluetooth then compresses the sound. A USB DAC or a wired output gets the closest to the file.

## Song cache and loading ahead

- **Song cache** (**Settings › Storage**, off on [a new install](settings.md#what-a-new-install-starts-with)): songs are kept on the phone as they play, so replays
  and skips start at once and survive a bad connection. Only original-quality streams are cached. **Off** keeps
  no song once it has played (the songs already cached are removed); it applies from the next song.
- **Load songs ahead** (**Settings › Playback › Streaming**): while a song plays, Siansa loads the next ones, one at a time, so
  they start at once and keep playing if the connection drops. 2 on Wi-Fi and 1 on mobile data by default, up to
  5. Only original files are loaded ahead. This works with the song cache off too, for up to 3 songs: each is held
  only until it has played.
- **Image cache** (1 GB on [a new install](settings.md#what-a-new-install-starts-with)): covers and artist photos, so they show at once and offline. **Download all
  covers** fetches every cover in the background (Wi-Fi only by default).

## Downloads

**Settings › Storage › Downloads** (or **Download** in the **+** of an artist, album, playlist or mix): music you download stays on the phone
and plays without a connection. It isn't part of the song cache and is never removed by itself. Each song's lyrics are
saved with it, and so is what Siansa Beats (or the Siansa plugin) knows of its sound, so lyrics, levelling and smooth
blends work offline too. Songs downloaded before get theirs in the background. To leave the lyrics out, switch off
**Save lyrics with downloads** under **Settings › Storage › [Database](settings.md#database)**.

- **Your downloads** lists everything on the phone: your audiobooks first, each with its author and size, then your music.
  **✕** beside one removes it from the phone. **Remove all downloads** removes music and audiobooks.
- **Downloading now**, under it, shows every song and audiobook on its way with how much is here and how fast it comes,
  the speed of all of them together, and the songs still waiting. **Pause songs** pauses the songs; an audiobook that has
  begun goes on to its end.
- Three songs download at once, or one while music plays, so the music keeps its share of the connection.
- **Download on Wi-Fi only** (on by default) is for music.
- **Download quality**: the original file, or Opus to save space.
- **Storage limit**: music stops downloading when it's reached. Audiobooks don't count.
- **When a download fails**, because your server can't be reached or your phone is full, Siansa tries again by itself:
  after a minute, then less and less often, up to once an hour, and soon after your server answers again while Siansa is
  running. A song your server can't send doesn't hold up the others; after five tries it's left alone until you tap
  **Resume** on the Downloads page. Only a song your server no longer has is taken off the list.
- **Only downloaded music** (in the source filter on Home) hides everything that isn't on the phone. Mixes, playlists,
  On this day and your cards have just their downloaded songs, and one with none isn't shown. Audiobooks are the
  downloaded ones. Radio stations, podcast feeds and radios by mood need a connection, so they're hidden. While it's
  on, an **Only downloaded** pill takes the place of the notices at the top of Home: tap it to open the source filter
  and switch it off. When you're offline, Siansa offers to switch it on.

## Gapless playback

Songs play back to back with no gap when they're meant to (live albums, DJ mixes). Some Dolby (E-AC3) files
claim to be far longer than they are; Siansa uses your server's length for those and loads the next song ahead by
size, so they stay gapless too.

## Levelling (even loudness)

**Settings › Playback**:

- **Levelling**: **Smart** (as it comes) decides for itself: an album playing in order keeps one level for the run, so
  a DJ mix or live album never jumps in volume between tracks; one album shuffled gets the album's level; songs from
  different albums each get their own. **Track** plays every song at the same level. **Album** keeps an album's loud
  and quiet songs apart. **Off** plays songs as they are. A level you chose before stays.
- **Where loudness comes from**: song tags (ReplayGain), or the **Siansa plugin**, which measures the audio itself
  (useful when your files have no ReplayGain tags). Songs the plugin hasn't measured yet use their tags.
- **Target**: how loud songs are brought to, by the plugin's measurement or by ReplayGain tags alone. −18 LUFS is
  ReplayGain's own level and leaves room for loud songs. −14 is louder, as many streaming services play: tagged songs play 4 dB louder
  than their tags say, but never louder than the file itself or past their peak, so quiet songs can't be raised to it.

Details: [How it works › Levelling](how-it-works.md#levelling).

## Fades

A short fade for what you start and stop yourself, so music eases in and dips away instead of being cut
(**Settings › Playback › Fades**):

- **Fade in** when you press play, and after you seek or skip: 150 ms on [a new install](settings.md#what-a-new-install-starts-with).
- **Fade out** when you pause or stop, and before you seek or skip: 175 ms on [a new install](settings.md#what-a-new-install-starts-with).

Each is a slider, from Off up to 600 ms in steps of 25 ms. A skip doesn't take longer for it: the old song fades while the next one loads.

Fades are only for what you do yourself. Songs that follow on by themselves play as before: gapless albums run on
without a gap, and crossfades and DJ blends aren't touched.

With [Untouched playback](#untouched-playback) on, the fades work too: the song itself stays as it is, and only the
output's volume moves for that moment. There a skip or a seek waits for the fade out to finish before the next song
loads. Where a phone's output plays bit for bit and ignores the volume (some USB DACs), there's no fade.

## Crossfade

Same page. **Off**, **Fixed**, or **Smart**:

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

### Beat-matched blends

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

## Equaliser

**Settings › Playback › Equaliser**: ten bands, presets, and a pre-amp. Songs stay as loud as with the equaliser
off; the pre-amp makes everything louder or quieter on top, and peaks that would distort are smoothed. Moving a
band saves it as your Custom preset. Not used while casting.

## Now playing and the mini player

Tap the mini player, or swipe up on it, to open now playing; swipe down on now playing, or tap ⌄, to close it.
Both follow your finger, and let go wherever you like: a hard swipe finishes quickly, a gentle one settles, and
a short pull springs back. Closing takes less: a small pull down or a light flick is enough. The player is one card
that comes up from the bottom of the screen with its top edge under your finger, turning gently from see-through to
solid over the first part of the way, so it fades in over the mini player and the bar as it passes them, while the page
behind dims. Swipe down and it goes back off the bottom the same way, and the mini player comes up from behind the
tabs at the speed you swiped, with the Floating bar and the Classic one alike. The book and podcast player open and close
the same way; with the floating bar their mini player is a floating glass one too.

On a tablet, or a phone on its side, the cover stands beside the song and its buttons, in now playing and in the book
player alike. On an upright tablet the player keeps a phone's shape, in the middle of the screen.

At the top, now playing says what you're playing from: **Playing from mix** and the mix's name (a Siansa Beats mix or
one made on the phone), **Playing from playlist**, **Playing from radio**, **Playing from artist**, or **Playing from
album** and the song's album. Tap the name to open its page.

A **DJ mix** (from the play button, the DJ mix bar, Start a mix, or Keep playing in DJ
mode) is only offered when **Siansa Beats** answers with everything it needs: the beat grids its blends follow, and
each song's tempo, key and energy to put the songs in order (Siansa Beats 0.25 or newer, with the songs' sound taken
over on its page). The tempo is always the one Siansa Beats finds from the song's beats; AudioMuse-AI's is never used
for a DJ mix, and AudioMuse-AI on its own (or with the old Siansa plugin, which isn't kept up any more) doesn't make
one possible. Siansa checks at the start, every half hour after that, and every two minutes while Siansa Beats
doesn't answer. Until then the DJ choices are greyed out with the reason ("Needs Siansa Beats", "Needs Siansa Beats
0.25"), and Keep playing in DJ mode adds songs as Steady does. Steady radio,
shuffle and crossfades work without it, with AudioMuse-AI or your server's similar songs as before.

Slide a finger from the play button to start something from the song playing: **up** for a DJ mix, **down** for a
Steady radio, **left** for its song path and **right** for songs that sound like it. Only the way you slide shows its
choice: its icon beside the button, and its name in the middle of the cover, which blurs behind it so your thumb never
hides it. Until you're far enough the name is faint and says "Slide a little further"; then it lights up in your
colour, says "Let go to start" and the phone clicks, and letting go there starts it. Everything else on the page dims while you
slide, and going down, Play on makes way. Slide back to the middle to change your mind. A tap still plays and pauses, and pressing
and holding still stops. What each way does can be changed, or the slides switched off, under **Settings › Player ›
Play button**. While a DJ mix plays, the play button has record grooves in its colour, with a glint that turns as it
plays.

Sliding **up** from the play button opens the **DJ mix bar** (when up is set to DJ mix): the seek bar's line opens
into a slim, see-through bar with five symbols, **Steady vibes**, **Steady build**, the mix in the middle, **Euphoric**
and **Wind down**, and closes back into the line when you let go. With no DJ mix playing, the middle is **Start**: let go
there for a DJ mix from the song playing, or on a shape to start one in that shape. While a DJ mix plays, the middle is
**Stop** (the songs left in the queue play on, without blends), and a shape changes the mix as **Shape your mix** in the
queue does: the next songs change; the mix's shape now has a ring in your colour. Slide up onto the bar, then along it:
the place under your finger lights up (Stop in white, the rest in your colour) and the phone clicks at each one, while
the cover shows its name, what it does and "Let go to start", "Let go to stop" or "Let go to reshape". Slide back down
to change your mind. An album's or playlist's DJ mix plays its own songs, so its bar has only **Stop**. Put the places
in your own order under **Settings › Player › DJ mix bar**.

Swipe the mini player left for the next song or right for the one before: the title and artist follow your finger
while the cover stays, and changes with the song. The phone gives a short buzz as the song
changes, and when you press **Repeat** or **Add to playlist** in now playing (if touch vibration is on in your
phone's settings). With no song after this one, a swipe left springs back and the song plays on; with none before
it, a swipe right starts it again.

The song playing in any list (an album, a playlist, a genre, Your listening, the queue) has moving bars over its
cover, or in place of its number when the list has no covers, and its title in the accent colour. Paused, the bars settle into four dots. Tap them to pause or play
on. With Android's animations off they stand still.

Tap a song's **⋮** in any list for its card: your rating, **Play next**, **Add to queue**, liked songs,
**Add to playlist**, **Start a mix**, **Song path** and **Similar songs** and **Similar albums** (with Siansa Beats),
its download, and the way to its album, artist and details. It looks like an album's **+** card. The queue and your
playlists add their own lines to it, such as **Remove from queue**.

### Several songs at once

**Hold a song** in any list (the phone buzzes) to select it, then tap others to select them too, or **Select all** at
the top. To select many in one go, keep your finger down after the hold and slide over the songs: near the top or bottom
the list moves along, and sliding back lets go of the last ones. Hold a selected song and slide to take songs out of the
selection the same way. While you select, buttons for all of them stand in place of the tabs:

- **Like**: adds them to your liked songs. When you like them all already, it's **Unlike**.
- **Queue**: adds them to the queue, in the list's order.
- **Playlist**: picks a playlist to add them to.
- **More**: **Play now** (only these songs), **Play next**, **Download** and, in your own playlists, **Remove from this
  playlist**.

In the queue the buttons are **Remove**, **Play next**, **Like** and **More** (**Add to playlist**, **Download**). After an
action the selection ends. To stop without one, tap **✕**, press Back or tap the last selected song again. A genre's list is
too long to take whole, so it has no Select all.

Pull up from now playing, or tap the queue button, for the queue. Tapping a song in an album, a playlist or any list
plays the whole list from that song: the songs before it are queued above it, in order, so **Shuffle** in now playing
shuffles the whole album or playlist. Shuffle reorders the queue itself: the song playing stays first and plays on, the
rest of the list follows in a random order, and the queue and Up next show that order. Turning Shuffle off puts the
list back in its order. Songs that Keep playing adds come after all of the list, shuffled or not. Tap a
song in the queue to jump to it. Swipe a song to the
left to take it out of the queue, behind a red strip whose bin gives a little shake; swipe it to the right to play it
next, straight after the song playing, behind an amber strip. Each gives a buzz. Its card (tap ⋮) has **Remove from queue**
and **Play next** too, and **Remove songs up to here**,
which clears every song before that one so it comes next (if one of them was playing, that song starts). **Save
queue as playlist** (the filled circle) keeps the whole queue.

Now playing has a second page, in the cover's place. **Drag left on the song's name** and the cover slides out as
the page slides in, following your finger: the artist (picture, what of them is in your library, the start of the
biography, **Open artist**), a thin line, then the song (your rating, how it's playing, and what the server knows of
the file). It sits on the player's own background, with no boxes, and scrolls when there's more than fits. The name,
the seek bar and the buttons don't move. Drag right on the name or on the page, or press Back, for the cover again;
**About this song** in the ⋮ menu opens the page too. A radio station or a podcast has no second page. The cover's
corners follow **Corners** in the Design Lab.

**Swipe up** on now playing and the queue comes up under your finger, as its button brings it; a short swipe is
enough, it carries on up when you let go. Swipe the queue down to close it. On the second page a swipe up on the page
itself scrolls it, and a pull down there moves now playing slowly, so it takes a long pull to close it from that page.

**Press and hold the cover** for the song's menu, the same one as ⋮. Wherever you press and hold in Siansa, a short buzz
tells you it took (when your phone's touch feedback is on).

## How the song is playing

**About this song**, on now playing's second page, shows **File → Playing**: the file as it is on your server (its
format and bit rate) and, beside it, what is really playing and where it comes from:

- **Same as the file**, streamed as it is (on Wi-Fi or mobile data), from the song cache, or from its download.
- **Opus** with its bit rate when your server converts the song for the connection you're on, or when the song was
  downloaded as Opus. It's written in the accent colour then, so a converted song shows at a glance.
- **On** a TV or speaker's name while you cast.

A last line says what the phone then does with the sound:

- **Unchanged at 44.1 kHz**: a 44.1 kHz song passes Siansa's mixer as it is.
- **Resampled to 44.1 kHz**, in the accent colour as the first line, with the rate it came from under it: a song at
  any other rate (48 kHz, hi-res) is converted to the mixer's rate. An Opus conversion, always 48 kHz, says
  **Resampled from 48 kHz to 44.1 kHz** as its last line.
- **Blended at song changes (DJ mix** or **crossfade)**: the song is the file only between its blends, and the first
  line says **Same as the file between blends**.
- **Untouched** with the song's own rate, while [Untouched playback](#untouched-playback) is on.

Offline, a downloaded song still shows how it plays, with the file type the library knows. Turn it off in **Settings ›
Player › About this song**.

## Star ratings

Turn on **Settings › Player › Star ratings** to rate songs from one to five stars. Tap a star to give that many;
tap the rating again to take it off. The stars show in **About this song**, on now playing's second page, and
under the title as well if you switch that on. A song's card (tap its **⋮**) has your rating too, in every list, and now playing's **⋮** has **Rate**.
Albums can be rated as well, from the **+** on an album's page ([An album's page](home-and-mixes.md#an-albums-page)).

Ratings are kept on your server with `setRating`, so other apps see them, and Siansa shows what the server has (a copy
on the phone shows at once and offline). A rating needs the connection: if the server can't be reached, the stars go
back and Siansa says so. Stars are separate from the heart: a song can have both. Navidrome and other Subsonic servers
keep ratings; Emby and Jellyfin have no five-star rating, so stars aren't offered there.

## Lyrics

Lyrics come from your server (Navidrome's lyrics, or the lyrics file or tags it reads). Synced lyrics light up line
by line, and word by word when your server sends word timings (Navidrome 0.63 or newer). A downloaded song's lyrics are
on the phone with it.

Open them with the speech bubble bottom left in now playing. The lines take the cover's place; the song's name, the
seek bar and the buttons stay where they are. Tap a line to jump to it. To bring the cover back, tap the same button
(lit while the lyrics show), press Back, or pull the lines down.

## Sleep timer and Wind down

From now playing. Pick a time, or let the current song finish. **Wind down** swaps everything after the current
song for a path from that song to calmer music, long enough to fill the timer, so the music gets calmer and quieter
as you fall asleep. Without a timer, Wind down queues a number of calm songs (**Settings › Mixes › Wind down**:
10, 20 or 30) and the music ends with them.

## Casting (Chromecast and DLNA)

The device button in now playing shows TVs and speakers on the same Wi-Fi: Chromecast and Google TV, and DLNA
ones (most smart TVs, Sonos, AV receivers). They play straight from your server: a Chromecast gets your music
lossless (see **Chromecast sound quality** below), a DLNA one Opus 320 kbit/s if it lists Opus among the formats it
plays, otherwise MP3 320, unless you ask for the original files.
Stopping the cast brings the music back to the phone, paused. If the TV's Siansa screen closes by itself, the phone
joins the TV again straight away and the music carries on there (at most once in two minutes; if it keeps closing,
the music comes back to the phone). In **Play on**, each Chromecast shows its own name with
"Chromecast" under it ("Chromecast · speaker" or "Chromecast · speaker group" for speakers and groups); DLNA ones show
"DLNA" and their model.

On an Android TV or Google TV, [Siansa's TV app](tv.md) can also play from your server on its own, and send Dolby
and DTS music unchanged to your AV receiver (audio passthrough).

**Out of reach.** When the phone leaves the Wi-Fi a DLNA TV or speaker is on (you leave the house), the music comes
back to the phone, paused, within a few seconds. A device that stops answering on the same Wi-Fi is let go after
about 15 seconds. A short note says which device was lost. The device itself plays from your server, so it may
finish the song it has (and the next one, if it was handed that ahead) before it falls silent.

**DLNA without gaps.** Siansa hands a DLNA TV or speaker the next song while the current one plays, so devices
that support it go straight on to the next song. Devices that don't get the next song when the current one ends,
with a short gap. How well a device does this is up to the device: some speakers (the JBL Bar 800, for example)
pause for a few seconds between songs whichever way they get them.

**Jumping in a song on DLNA.** A song your server converts starts again from the place you pick, which takes a TV or
speaker a second or two. In an original file, or an MP3, it goes there by itself, and some need a few seconds for that
(the JBL Bar 800 about three). The seek bar waits at the new place until the music is there. A device that can't play a
song from part-way in gets the whole song and is asked to jump in it.

**The TV screen.** Casting to a Chromecast or Google TV shows Siansa on the TV: a Siansa screen while it connects
(also when you pick the TV before playing anything: it then says "Connected. Pick a song on your phone.", and the
music goes to the TV when you start it), then the song's cover (Siansa's icon for a song without one), title, artist and album with a progress bar, and whether it's paused. The TV remote's
play/pause, next and previous buttons work, and so does the phone. When the queue ends, the TV says so and waits for
the next song. A TV that can't show Siansa's screen still plays: it gets Google's plain screen instead (always as MP3
320), by itself, and the next time you cast, Siansa tries its own screen again.

**Chromecast sound quality.** Tap the cog beside a Chromecast in **Play on** and pick **Sound quality**, for every
Chromecast:

- **Lossless** (the default): FLAC, MP3, Ogg, WAV and AAC files go to the TV as they are. Lossless files the TV
  can't play, such as Apple Lossless (ALAC) and other .m4a files, Monkey's Audio, WavPack, AIFF and DSD, are
  converted to FLAC by your server on the way. Other files (WMA, for example) go as Opus 320. If the TV can't play a
  song this way, it switches to Opus by itself, then to MP3 320 if Opus doesn't play either, and so do the songs of
  the same kind after it.
- **Opus**: every song is converted to Opus 320 kbit/s by your server. Uses less Wi-Fi.
- **MP3 320**: every song is converted to MP3 320 kbit/s by your server, for older TVs and speakers that can't play
  Opus.

It applies to music you start playing after you change it. Siansa asks your server for each song's file type just
before the songs go to the TV (the library doesn't keep it), which can take a moment for a long queue. Converting to
FLAC needs Navidrome (or another Subsonic server) with a **flac** transcoding, and Opus its **opus** transcoding (both
come with Navidrome). Jellyfin and Emby convert to FLAC, Opus and MP3 with their own ffmpeg, nothing to set up. A file
that is in the format already (an MP3 as MP3, say) is sent as it is.

**Adding the FLAC conversion to Navidrome.** Recent Navidrome versions come with it (**Settings › Transcodings**
lists **flac audio**). If yours doesn't, ALAC songs fall back to MP3 320 on the TV. To add it, sign in to Navidrome as
an admin, open **Settings › Transcodings**, choose **Create**, and fill in:

- **Name**: `flac audio`
- **Target format**: `flac`
- **Default bit rate**: `0` (FLAC has none)
- **Command**: `ffmpeg -ss %t -i %s -map 0:a:0 -v 0 -c:a flac -f flac -`

Navidrome only lets you edit transcodings when it runs with `ND_ENABLETRANSCODINGCONFIG=true`; set it, restart
Navidrome, add the transcoding, then set it back. Navidrome needs `ffmpeg` (its Docker image has it).

**Chromecast without gaps.** The queue stays on the phone: a Chromecast, Google TV or speaker with Chromecast built in
gets the song playing, the one before it and the next four, with more sent as it plays, and it's asked to load the
next song about 20 seconds before the current one ends, so it can go straight on. You can change or jump anywhere in
the queue on the phone as usual. Songs that go as MP3 can leave a very short pause between songs that run into each
other; FLAC usually doesn't.

**Original files on DLNA.** Tap the cog beside a DLNA TV or speaker in **Play on** and turn on **Send the original
file**. It then gets your music as it is (for example FLAC) instead of converted, whenever it says it plays that
format; other songs are still converted. Better sound, and no tiny gap between songs, but it uses more Wi-Fi. The
setting is kept for each device, shows which formats the device says it plays, and isn't offered when it only
plays MP3. It applies from the next song.

**Opus on DLNA.** Songs converted for a DLNA TV or speaker go as Opus 320 kbit/s (in Ogg) when the device lists Opus
among the formats it plays, and as MP3 320 when it doesn't. A device that lists only Ogg gets MP3: many play only
Vorbis in Ogg, and some (a JBL Bar 800) say they're playing an Opus song with no sound. If it doesn't start an Opus song after all, Siansa
sends that song again as MP3 320, and that device gets MP3 until you restart the app.

## Headphones, cars and the resume card

Play and pause on headphones, a car or a watch work like the buttons in the app. Pressing play starts Siansa again
even when Android has closed it in the background: it picks up the last song where you left it. Headphones that
start the music by themselves when you put them back on do the same. When your server can't be reached, Siansa keeps
trying for a while. If there's no last song (you only played radio or podcasts), pressing play with Siansa closed does
nothing.

Siansa also shows up in Android's own media card (in the quick settings) after the phone restarts, with the last
song, so you can carry on from there.

Repeat and shuffle are only changed in Siansa: a car or headset that tries to switch them is ignored, so repeat
never turns itself on.

## Android Auto

Siansa shows up in Android Auto as a music app. On the car's screen you can browse and play:

- **Home**: your newest mix of each vibe, the mood radios (when Siansa Beats or AudioMuse-AI is set up) and **Recently played**,
  the albums, playlists, mixes and artists you last played on the phone.
- **Playlists** and **Albums**: each opens to its songs; tapping one never starts it by itself.
- **Artists**: each opens to **Play all** (its songs album by album), **Shuffle**, then its albums, each opening to
  its songs.
- **Search**, by typing (when parked) or by voice: "Play Radiohead on Siansa". A name that matches an artist or
  album exactly plays that artist or album; otherwise the songs found play. "Play music on Siansa" plays your newest
  mix.

The car's player has **Like**, **Shuffle** and **Repeat** beside play, previous and next, each showing how it's set.
Repeat goes round as in the app: off, all, this song. A radio station has no heart. The same buttons show in the
phone's own notification and on the lock screen, as many as Android has room for there.

Picking a song plays its whole list from that song, the same as tapping it on the phone. Mood radios play straight
away. Albums, playlists and mixes played from the car show up in **Recently played** on the phone's Home too.

With more than 200 albums or artists, **Albums** and **Artists** open to a folder for each letter (**123** for names
that start with a number), so every one of them can be reached; a letter with more than 200 is in parts. Other very
long lists, such as a playlist of many hundred songs, show only their first few hundred in the car, as much as a car
takes in one list. Picking a song still plays the whole list from it; search for anything further down. Covers are
loaded by the phone and handed to the car, so the car never needs to reach your server.

**Siansa not in Android Auto?** Android Auto only lists apps installed from Google Play, unless you allow others.
Siansa from F-Droid, or Siansa Dev, needs this once:

1. On the phone, open Android Auto's settings (**Settings › Connected devices › Connection preferences › Android
   Auto**, or search the phone's settings for "Android Auto").
2. Scroll down and tap **Version** about ten times, until it asks to turn on developer settings. Say **OK**.
3. Open the **⋮** menu at the top, then **Developer settings**, and turn on **Unknown sources**.
4. Unplug and plug the phone in again (or restart the car's screen). Siansa now shows up among the music apps.

**Trying it without a car.** Google's Desktop Head Unit shows a car screen on a computer:

1. In Android Auto's **⋮** menu (with developer settings on, as above), choose **Start head unit server**.
2. On the computer, in Android Studio, open **SDK Manager › SDK Tools** and install **Android Auto Desktop Head Unit
   Emulator**.
3. Connect the phone by USB with USB debugging on, then run `adb forward tcp:5277 tcp:5277` and start
   `desktop-head-unit` from the SDK's `extras/google/auto` folder.
4. On Samsung phones, turn off **Auto Blocker** while testing (it blocks USB commands), and back on afterwards.

Google's guide: [Test with the Desktop Head Unit](https://developer.android.com/training/cars/testing/dhu).
