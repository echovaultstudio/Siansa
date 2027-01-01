# Playback

## Streaming quality

**Settings › Playback › Streaming** sets the quality on Wi-Fi and on mobile data:

- **Original**: the file as it is on your server.
- **Opus**, 96 to 320 kbit/s: made smaller by your server, to save data.

A change applies from the next song. Siansa never changes the quality by itself.

## Untouched playback

**Settings › Playback › Untouched playback** sends each song to your phone's sound output at its own sample rate and bit
depth. Without it, everything is played at 44.1 kHz, which is what most music is anyway.

While it's on:

- crossfades, DJ blends and the equaliser are off
- levelling still works, as it only changes the volume
- starting a DJ mix asks to pause it, for that mix only

Set the streaming quality to **Original** too. What happens after Siansa is up to your phone: Bluetooth always compresses
the sound, and a wired output or USB DAC stays closest to the file.

## Song cache and loading ahead

- **Load songs ahead** (**Settings › Playback › Streaming**) fetches the next songs early, so a bad connection doesn't stop
  the music.
- **Song cache** (**Settings › Storage**) keeps songs you've played, so they start at once the next time. It's off to
  begin with.
- **Covers** are kept on the phone too. **Download all covers** fetches every one, so they all show without a connection.

## Downloads

To play without a connection, tap **+ › Download** on an artist, album, playlist or mix. Lyrics come along, and so does what
levelling and blends need.

**Settings › Storage › Downloads** has the rest:

- **Your downloads** lists what's on the phone. Tap **✕** to remove something.
- **Downloading now** shows what's on its way.
- **Download on Wi-Fi only**, the quality, and a limit on how much room music may take.

A download that fails is tried again by itself.

**Only downloaded music**, in [Sources](servers-and-users.md#showing-several-users-music-together) on Home, hides everything
else. Siansa offers it when you're offline.

## Gapless playback

Songs that belong together, such as a live album, play without a gap.

## Levelling (even loudness)

Levelling keeps songs at the same volume. Under **Settings › Playback › Loudness**:

- **Smart** decides by itself. An album in order keeps its own loud and quiet songs, and songs from different albums are
  brought to one level.
- **Track** brings every song to the same level.
- **Album** keeps the differences within an album.
- **Off** leaves songs as they are.

**Measured by** is where the loudness comes from: Siansa Beats, or your files' ReplayGain tags. **Target** is how loud:
−14 LUFS is like most streaming services, and −18 leaves more room for loud songs.

## Fades

A short fade when you press play, pause, skip or jump, so the music eases in and out. Set both under **Settings › Playback ›
Fades**, from Off to 600 ms.

## Crossfade

One song can run into the next. See [Crossfade and DJ blends](crossfade.md).

## Equaliser

**Settings › Playback › Equaliser** has ten bands, presets and a pre-amp. It isn't used while casting, or with Untouched
playback.

## Sleep timer and Wind down

Set the sleep timer from now playing: pick a time, or let the song finish.

**Wind down** makes the music calmer until the timer ends. Without a timer, it plays 10, 20 or 30 calm songs and stops: you
set how many under **Settings › Mixes › Wind down**. It needs Siansa Beats or AudioMuse-AI.

## Headphones, cars and the resume card

The buttons on headphones, a car or a watch work as usual. Pressing play picks up your last song, even when Siansa was
closed. After a restart, your phone's media card offers it too.

Only Siansa's own buttons change repeat and shuffle, so a car can't switch them on by accident.

## Android Auto

You can browse Home, playlists, albums and artists in the car, and search by typing or by voice: "Play Radiohead on Siansa".
The player has **Like**, **Shuffle** and **Repeat**.

**Siansa isn't there?** Android Auto hides apps that aren't from Google Play. If yours is from F-Droid, do this once:

1. On the phone, open Android Auto's settings. Search your phone's settings for "Android Auto".
2. Tap **Version** about ten times, until it offers developer settings, and say **OK**.
3. Open **⋮ › Developer settings** and turn on **Unknown sources**.
4. Unplug the phone and plug it in again.
