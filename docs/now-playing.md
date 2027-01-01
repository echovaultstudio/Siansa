# Now playing and casting

## Now playing and the mini player

Tap the mini player, or swipe up on it, to open now playing. Swipe down to close it.

| Do this | To |
|---|---|
| Swipe the mini player left or right | Go to the next or previous song |
| Hold the mini player | See what's next (with the Floating bar) |
| Swipe up on now playing | Open the queue |
| Drag left on the song's name | See more about the artist and the song |
| Hold the cover | Open the song's menu |
| Hold the play button | Stop |
| Tap the name at the top | Open the album, playlist or mix you're playing from |

### Slide from the play button

Press the play button and slide:

- **up** to start a DJ mix
- **down** for a radio of songs that sound alike
- **left** for a song path
- **right** for songs that sound like this one

The cover shows what you'll get. Let go to start it, or slide back to change your mind.

Sliding up opens the **DJ mix bar**. Slide along it to start or stop the mix, or to change its shape: **Steady vibes**,
**Steady build**, **Euphoric** or **Wind down**.

Change what each way does under **Settings › Player**.

DJ mixes need [Siansa Beats](siansa-beats.md). If a choice is greyed out, it says why.

## The queue

Swipe up on now playing, or tap the queue button. Tapping a song in an album or playlist queues the whole list and plays
from there.

- **Tap** a song to jump to it.
- **Swipe it left** to remove it, or **right** to play it next.
- **⋮** has the rest, such as **Remove songs up to here**.
- The filled circle saves the queue as a playlist.

### Several songs at once

**Hold a song** in any list to select it, then tap others or slide your finger over them. Then use the buttons at the bottom
to like them, queue them, add them to a playlist, download them and more. Tap **✕** to stop.

## How the song is playing

Drag left on the song's name to see **About this song**. **File → Playing** shows the file on your server beside what you
really hear: the same file, or a smaller Opus copy, and whether it comes from your server, the cache or a download. A line
below says what your phone does with the sound.

Switch it off under **Settings › Player**.

## Star ratings

Rate songs and albums from one to five stars. Tap your rating again to take it off. Ratings are kept on your server, so other
apps see them too.

**Settings › Player › Star ratings** turns them on or off and chooses where they show. Emby and Jellyfin have no star
ratings.

## Lyrics

Tap the speech bubble in now playing. Timed lyrics follow the song, and a tap on a line jumps there. Scroll them yourself and
they stay where you leave them, with the line being sung still lit. They follow again when you open them again, or when the
next song starts.

Lyrics come from your music server, and are saved with downloaded songs.

## Casting (Chromecast and DLNA)

Tap the device button in now playing, or **Play on…** in Home's menu, and pick a TV or speaker on your Wi-Fi: Chromecast,
Google TV, or DLNA (most smart TVs, Sonos and AV receivers). To stop, pick **This phone**.

They play straight from your music server, so they must be able to reach its address. If you leave the Wi-Fi, the music comes
back to your phone, paused.

There are no crossfades, DJ blends or equaliser on a TV or speaker.

On an Android TV or Google TV, you can also install [Siansa's own TV app](tv.md).

### Sound quality on a Chromecast

Tap the cog beside it in **Play on**:

- **Lossless** (as it comes): your files as they are, or converted to FLAC when the TV can't play them.
- **Opus**: smaller, for weak Wi-Fi.
- **MP3 320**: for old TVs and speakers.

If something can't be played, Siansa switches to a format that works.

### Sound quality on DLNA

Songs are converted to Opus or MP3 320, whichever the device plays. To send your files as they are, tap the cog beside the
device and turn on **Send the original file**.

How well a DLNA device plays without gaps depends on the device. Some always pause between songs.

### Adding the FLAC conversion to Navidrome

Recent versions have it. If Apple Lossless songs reach your Chromecast as MP3, look in Navidrome under **Settings ›
Transcodings** for **flac audio**. To add it:

1. Restart Navidrome with `ND_ENABLETRANSCODINGCONFIG=true`.
2. As an admin, create a transcoding there: name `flac audio`, target format `flac`, default bit rate `0`, and command
   `ffmpeg -ss %t -i %s -map 0:a:0 -v 0 -c:a flac -f flac -`
3. Take the setting out again and restart.
