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

How one song passes into the next: off, a fixed length, or Smart, which decides every change by itself and blends DJ
mixes beat on beat. It has a page of its own: [Crossfade and DJ blends](crossfade.md).

## Equaliser

**Settings › Playback › Equaliser**: ten bands, presets, and a pre-amp. Songs stay as loud as with the equaliser
off; the pre-amp makes everything louder or quieter on top, and peaks that would distort are smoothed. Moving a
band saves it as your Custom preset. Not used while casting.

## Sleep timer and Wind down

From now playing. Pick a time, or let the current song finish. **Wind down** swaps everything after the current
song for a path from that song to calmer music, long enough to fill the timer, so the music gets calmer and quieter
as you fall asleep. Without a timer, Wind down queues a number of calm songs (**Settings › Mixes › Wind down**:
10, 20 or 30) and the music ends with them.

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
