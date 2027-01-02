# Troubleshooting

Something wrong? Update Siansa first. If it still happens, turn on **Debug logs** (**Settings › Help**), make it happen a
few times, and send a [report](privacy-and-logs.md#report-a-problem).

## Can't connect to my server

- **Test** in **Settings › Your server** shows what the server answered.
- Try the address in your phone's browser. If it doesn't open there either, check your Wi-Fi or VPN.
- Use the whole address, with `http://` or `https://` and the port: `:4533` for Navidrome, `:8096` for Emby and Jellyfin.
- Is there a login page in front of it (Authelia, Authentik…)? Add a **proxy login**.
- **"Your server doesn't take API keys"**: clear the key and use your user name and password.
- **"Your server doesn't know this API key"**: the key is wrong or was revoked. Make a new one on your server.

## "Not found on Navidrome. It may have been removed."

The album, artist or song isn't on the server any more, or it belongs to a user you've hidden. Sync your library, or show
that user again in [Sources](servers-and-users.md#showing-several-users-music-together).

## "Needs Siansa Beats", or similar music is thin

- **Settings › Services** shows whether Siansa Beats answers. **Test** on its page says what's wrong.
- Its address ends in its port, `:8090`.
- Songs it hasn't analysed yet can't be matched. The Overview on its own page shows how far it is.

## Mixes or Create a Vibe come out empty

- Check that Siansa Beats (or AudioMuse-AI) works, under **Settings › Services**.
- The songs it found may be in libraries you've hidden. Look in **Sources** on Home.

## AudioMuse doesn't know this song

Only if you use AudioMuse-AI instead of Siansa Beats.

1. New songs need its analysis first. Run one in AudioMuse-AI.
2. Does your AudioMuse-AI serve several music servers? Then check the
   [server's name](audiomuse.md#several-music-servers-in-one-audiomuse-ai) in Siansa.
3. For songs on a second server, run **Align** in AudioMuse-AI's setup, or an analysis.
4. Similar albums and artists need the [Siansa Analysis plugin](audiomuse.md#install-the-siansa-analysis-plugin) too.

To ask AudioMuse-AI itself, replace `TOKEN`, `NAME` and `ID`:

```bash
# The servers it knows, by name
curl -s -H "Authorization: Bearer TOKEN" http://AUDIOMUSE:8000/api/servers
# Does it know this song? An empty "tracks" list means no.
curl -s -H "Authorization: Bearer TOKEN" "http://AUDIOMUSE:8000/api/sync?server=NAME&ids=ID&include_embeddings=false&limit=1"
```

## A cover is missing or old

- **An empty grey square, or Navidrome's blue disc or star:** the picture wasn't ready yet. Siansa asks again by itself
  while it's on the screen.
- **You changed a cover on the server:** use **Sync all** in **Sources** on Home.
- **One album is wrong:** open it, hold its cover and tap **Clear all images**.
- **Still wrong:** **Settings › Storage › Clear image cache** starts over.

A song that has no cover in Navidrome's own web page either needs a full scan there.

## Something in the library looks wrong or old

Use **Sync now** under **Settings › Your server › Library sync**. If that doesn't help, **Settings › Storage › Database ›
Rebuild database** reads everything again. Your play history and downloads stay.

## The music stops, or skips a song by itself

- **The connection is gone:** the song waits and carries on when the connection is back, for up to ten minutes. After that,
  press play.
- **A song can't be played** (deleted, a broken file, or stuck without a sound): Siansa skips it and says which one. After three in a row the music
  stops, so check your server.

For bad connections, load more songs ahead under **Settings › Playback › Streaming**, or
[download](playback.md#downloads) your music.

## Songs show the wrong length, or the seek bar jumps

Some files say they're longer than they are, often Dolby ones. Siansa then goes by your server's length. If it's still
wrong, rescan the file on your server and send a report.

## Plays don't show up on my server, Last.fm or ListenBrainz

- Check in **Settings › Scrobbling** that the service and the user are switched on.
- A song only counts once enough of it has played. Songs of 30 seconds or less never count.
- Plays without a connection are sent later.

## Crossfades or levelling don't seem to do anything

- Both work best with Siansa Beats. Songs it hasn't analysed yet get plainer fades.
- **Untouched playback** switches crossfades off.
- There are no crossfades on a TV or speaker, with Repeat one, or while the sleep timer lets a song finish.

## Repeat or shuffle doesn't change from my car or headset

That's on purpose, as some cars switch repeat on by themselves. Use the buttons in Siansa, its notification or Android Auto.

## Nothing on a TV or speaker when casting

The TV or speaker must be on the same Wi-Fi as your phone. It plays straight from your music server, so it must be able to
reach that address too.

## Siansa doesn't show up in Android Auto

Android Auto hides apps that didn't come from Google Play, unless you allow them. See
[Playback › Android Auto](playback.md#android-auto).
