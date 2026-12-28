# Troubleshooting

First steps for any problem: update Siansa, turn on **Debug logs** (**Settings › Help**), make the problem happen a
few times, then use **Report or suggest** there, with **Bug** picked. See [Reporting problems](privacy-and-logs.md#report-a-problem).

## Can't connect to my server

- Use **Test** in **Settings › Your server**. It shows what the server answered.
- Try the address in the phone's browser. If that doesn't load either, it's the network: are you on the same
  Wi-Fi, or on your VPN when away from home?
- Include the port (`:4533` for Navidrome, `:8096` for Emby) and `http://` or `https://`.
- Behind a login page (Authelia, Authentik, a proxy's basic auth)? Add the **proxy login**.
- "Your server doesn't take API keys": your server doesn't support OpenSubsonic API keys yet. Clear the **API key**
  and use your user name and password. "Your server doesn't know this API key": the key is wrong or was revoked;
  make a new one on your server.

## "Not found on Navidrome. It may have been removed."

The album, artist or song isn't on the server Siansa asked. Common reasons:

- It was removed or moved on the server. **Sync now** in Library sync.
- It belongs to another user's server that you've since hidden in the source filter. Show that user again.

## "Needs Siansa Beats", or similar music is thin

- **Settings › Services** shows whether Siansa Beats answers; **Test** on its page says why when it doesn't. Its address
  ends in its port, `:8090`.
- Songs it hasn't analysed yet can't be matched: the Overview on its own page shows how far it is.
- More in [Siansa Beats › When something's wrong](siansa-beats.md#when-somethings-wrong).

## AudioMuse doesn't know this song

Only with AudioMuse-AI in place of Siansa Beats.

Song radio, similar songs or similar albums say "AudioMuse doesn't know this song".

1. **Has AudioMuse-AI analysed it?** New songs need its analysis first. Check in AudioMuse-AI, or run an analysis.
2. **Several music servers in AudioMuse-AI?** Each server's name must be set in **Settings › Your server**, in the
   card of that music server (Server name in AudioMuse-AI), exactly as AudioMuse-AI shows it. See
   [Several music servers](audiomuse.md#several-music-servers-in-one-audiomuse-ai).
3. **Does AudioMuse-AI know the song on that server?** It links a second server's songs by analysis or by
   **Align** in its setup. To check, ask AudioMuse-AI directly, replacing `TOKEN`, `NAME` and `ID`:
   ```bash
   # The servers AudioMuse-AI knows, with their exact names
   curl -s -H "Authorization: Bearer TOKEN" http://AUDIOMUSE:8000/api/servers
   # Does it know this song on that server? An empty "tracks" list means no.
   curl -s -H "Authorization: Bearer TOKEN" "http://AUDIOMUSE:8000/api/sync?server=NAME&ids=ID&include_embeddings=false&limit=1"
   ```
   If it doesn't know the song, run **Align** for that server in AudioMuse-AI's setup, or an analysis.
4. **Similar albums and artists** also need the Siansa Analysis plugin, up to date (**Plugins** in AudioMuse-AI).
   Without it, Similar albums says so: "The Siansa Analysis plugin isn't installed on this AudioMuse", and Home's
   artist radios and "Fans also like" quietly do without (the log says why, once an hour).

## Mixes or Create a Vibe come out empty

- Is Siansa Beats (or AudioMuse-AI) set up under **Settings › Services**, and does **Test** work?
- With AudioMuse-AI: do the songs it finds belong to music you're showing? With your own music hidden in the source filter,
  searches use the other shown user's server; make sure its server name is set.
- The log line "Left out N songs that aren't in the libraries you sync" means songs were found, but not in
  the music shown.

## An album's cover shows while it plays but not on its page (Emby, Jellyfin)

Emby and Jellyfin keep a cover on the album, and one on each song (from the file's own art). When the album has
none of its own, Siansa shows the first song's on the album page, so the page and the player agree. In album lists
a grey square means Emby or Jellyfin has no cover on that album: give the album one there (Identify, or a
`cover.jpg` in its folder) and it shows everywhere.

## A cover is missing or old

Siansa shows the picture your server sends, and keeps it on the phone so it shows at once the next time.

A page that shows the picture always asks your server for it. **Download all covers** (Settings › Storage) asks for
every picture at once, when you press it.

- **A blue disc or a star** (Navidrome) is Navidrome's own stand-in for a cover it doesn't have right now: the
  library is still being scanned, an artist's photo hasn't been fetched yet, or the song has no picture. Siansa
  shows it but never keeps it, and asks again 5 seconds later, then after 30 seconds, then every two minutes while
  it's on screen, so the real cover appears by itself once Navidrome has it (Navidrome sometimes sends the stand-in
  for a picture it does have, when many covers are asked for at once), in lists, the mini player, Now playing and the
  notification alike. A song whose picture stays a disc everywhere, in Navidrome's own web page too, needs a full
  scan there (Navidrome only re-reads a file whose modification time changed).
- **An empty grey card or square** is a picture that couldn't be had just then: the server was busy or away, or
  Siansa Beats hadn't its mix's cover. Siansa asks again by itself while it's on screen, after the same 5 and 30
  seconds, then every two minutes. Nothing needs refreshing.
- **A cover you replaced on the server** shows after the next sync. **Sync all** (the music source at the top of
  Home) checks every cover kept on the phone: stand-ins kept by older versions are removed, and a cover that changed
  on Navidrome, Emby or Jellyfin is fetched fresh. Nothing else in the image cache is thrown away.
- **One album wrong?** Open its page, hold its cover and tap **Clear all images**: every picture kept of that album,
  its songs' own and its shortcut's included, is cleared and fetched fresh, on its page, in Shortcuts, recent plays,
  the mini player and Now playing.
- Still wrong? **Settings › Storage › Covers › Clear image cache** starts over, and the log (lines marked `Covers`) says
  what was removed and replaced.

## Something in the library looks wrong or old

**Sync now** under **Settings › Your server › Library sync** reads your whole library again. If that doesn't help, **Settings ›
Storage › Database › Rebuild database** builds what Siansa keeps of it anew, artists' biographies and playlists' songs
too. Your play history and downloads stay.

## The music stops, or skips a song by itself

- **No connection:** what's already loaded plays on. When that runs out and your server can't be reached, Siansa says so
  within a few seconds, and the song waits and carries on from the same spot once the
  connection is back, for up to ten minutes. After that, or when another app has started playing meanwhile, press play.
- **A song that can't be played** (deleted on the server, or a broken file) is passed over, and Siansa says which one.
  After three in a row the music stops: then look at your server first.
- To keep playing without a connection, turn up **Load songs ahead** or [download](playback.md#downloads) the music.

## Songs show the wrong length, or the seek bar jumps

Some files carry a wrong length in their header (often Dolby E-AC3 .m4a). Siansa uses your server's length when
the file's is far off. If it's still wrong, rescan the file on your server and send a report.

## Plays don't show up on my server, Last.fm or ListenBrainz

- Check **Settings › Scrobbling**: is the service on, and is the user switched on under **Users**?
- A song counts only after the chosen share of it, or four minutes. Songs of 30 seconds or less never count.
- Offline plays wait and are sent later.

## "unexpected end of stream" in the log

A request to AudioMuse-AI or your server was cut off, usually a kept-alive connection the server had already
closed. Siansa tries once more by itself; it's only a problem if the second try fails too.

## Crossfades or levelling don't seem to do anything

- Levelling needs Siansa Beats (or the Siansa plugin on AudioMuse-AI), or ReplayGain tags in your files: pick which under
  **Settings › Playback › Loudness**.
- Smart crossfades need the same measurements; until a song is measured, the fixed length is used.
- **Untouched playback** switches crossfades off.
- Crossfades don't happen while casting, with Repeat one, or while the sleep timer lets a song finish.
- Repeat and shuffle are changed in Siansa only, in the app or with Siansa's own Shuffle and Repeat buttons in
  Android Auto and the notification: a car's or a headset's own repeat or shuffle button doesn't change them (some
  cars switched repeat on by themselves when the song changed). The log says when one asked.

## Nothing on a TV or speaker when casting

The TV or speaker must be on the same Wi-Fi as the phone, and able to reach your music server's address. It plays
straight from your server.

If a Chromecast or Google TV shows Google's black **Default Media Receiver** screen instead of Siansa's, that copy of
Siansa was built without Siansa's TV screen (it needs to be registered with Google first). Songs still play the same;
use the phone for the controls. The log says which screen casting uses.

## Siansa doesn't show up in Android Auto

Android Auto hides apps that weren't installed from Google Play. Turn on **Unknown sources** in Android Auto's
developer settings, as [Playback › Android Auto](playback.md#android-auto) shows, then connect the phone again.
