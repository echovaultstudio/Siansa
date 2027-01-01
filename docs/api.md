# API

What Siansa asks of each server. Useful if you run a proxy, read your server's logs, or build something next to
Siansa.

## Your music server

### Navidrome and other OpenSubsonic servers

The Subsonic API (`/rest/…`, version 1.16.1, JSON), with OpenSubsonic extensions where the server has them:

| Purpose | Calls |
|---|---|
| Connect and check | `ping`, `getOpenSubsonicExtensions`, `getMusicFolders`, `getScanStatus`, `tokenInfo` (with an API key) |
| Library sync and browsing | `getArtists`, `getArtist`, `getArtistInfo2`, `getAlbum`, `getAlbumList2`, `getSong`, `search3`, `getTopSongs`, `getRandomSongs`, `getStarred2` |
| Playback | `stream` (original with `format=raw`, or Opus with `format=opus&maxBitRate=…`), `getCoverArt` |
| Lyrics | `getLyricsBySongId` (with word timings when the server has them), `getLyrics` |
| Favourites, ratings and plays | `star`, `unstar`, `setRating` (star ratings, when they're switched on), `scrobble` |
| Playlists | `getPlaylists`, `getPlaylist`, `createPlaylist`, `updatePlaylist` |
| Similar music | `getSimilarSongs`, `getSimilarSongs2`, and `getSonicSimilarTracks` / `findSonicPath` when the AudioMuse-AI Navidrome plugin is installed |
| Radio stations | `getInternetRadioStations` (read only, for [Your Stations](stations.md)) |

Siansa logs in with a salted token (`u`, `t`, `s`), never the plain password. With an API key, on a server that
lists the `apiKeyAuthentication` extension, every request sends `apiKey` instead, and no `u`, `t` or `s`.

### Emby and Jellyfin

The two are nearly the same. `{user}` is your user's id. Where they differ, Jellyfin's call is in the last table.

| Purpose | Calls |
|---|---|
| Connect | `POST /Users/AuthenticateByName`, `GET /System/Info/Public` |
| Library | `/Users/{user}/Views`, `/Users/{user}/Items`, `/Artists/AlbumArtists`, `/Items/{id}/Similar`, `/Songs/{id}/InstantMix` |
| Playback | `/Audio/{id}/stream` (original with `Static=true`, or converted with `Static=false&Container=…&AudioCodec=…&AudioBitRate=…&PlaySessionId=…`: Opus for the phone, Opus, MP3 or FLAC for a TV or speaker, and `StartTimeTicks` after a seek), `/Items/{id}/Images/Primary`, lyrics from the item's subtitle stream |
| Favourites | `/Users/{user}/FavoriteItems/{id}` |
| Plays | `POST /Users/{user}/PlayedItems/{id}?DatePlayed=yyyyMMddHHmmss`, and `/Sessions/Playing`, `/Sessions/Playing/Progress`, `/Sessions/Playing/Stopped` for "now playing" |
| Playlists | `/Playlists`, `/Playlists/{id}/Items` |

Only on Jellyfin:

| Purpose | Calls |
|---|---|
| Quick Connect | `/QuickConnect/Enabled`, `/QuickConnect/Initiate`, `/QuickConnect/Connect`, `POST /Users/AuthenticateWithQuickConnect`, `/Users/Me` |
| Library | `/UserViews`, `/Items` and `/Items/{id}`, with `userId={user}` |
| Lyrics | `/Audio/{id}/Lyrics` |
| Favourites and plays | `/UserFavoriteItems/{id}`, `/UserPlayedItems/{id}`, with `userId={user}` |

## Siansa Beats

Every call Siansa makes to [Siansa Beats](siansa-beats.md), and nothing else goes there. The app asks and Siansa Beats
answers; Siansa Beats never contacts the app. Each call goes to the address in **Settings › Services › Siansa Beats**
(port 8090), with the key as `Authorization: Bearer <key>`.

- **What it can do** comes first (`capabilities`): a feature an older Siansa Beats doesn't have isn't offered, or the
  app says so.
- **Which music server**: a call names the one the songs belong to (`server=<id>`), so song ids are that server's own.
- **Every field** of each call and answer is described by Siansa Beats itself, in its
  [openapi.json](https://github.com/echovaultstudio/siansa-beats/blob/main/beats/beats/openapi.json) (also at
  `/api/v1/openapi.json` on yours). Within v1, fields are only added, never renamed or taken away.

A unit test of the app (`BeatsApiListTest`) fails when a
call is missing here, or is listed and no longer made.

### Songs: playing and blending

| Call | Used for | What's sent |
|---|---|---|
| `GET /api/v1/capabilities` | What it can do and how far it is; which music servers it reads | Nothing |
| `GET /api/v1/profiles` | Even volume, crossfades and DJ blends: loudness, fades, key, beats, bars and where someone sings | Song ids |
| `POST /api/v1/meet` | Where two songs' ends meet best in a DJ mix | Song ids |
| `POST /api/v1/blend-pick` | **Let AI pick close blends** | The blends to choose from, and numbers about the two songs; no names |
| `POST /api/v1/grid-reports` | Fixing a beat grid heard off in a blend | The two songs' ids, and how far off |
| `POST /api/v1/bad-blends` | A blend marked as bad, in Siansa Dev | The two songs' ids, the kind of blend and its numbers |

### Genres, similar music and search

| Call | Used for | What's sent |
|---|---|---|
| `GET /api/v1/genres` | The genre list | Nothing |
| `GET /api/v1/genre` | A genre's page and radio: its songs | The genre's name |
| `GET /api/v1/genre/about` | The few words about a genre, from Wikipedia | The genre's name |
| `GET /api/v1/songs/genres` | A mix's own sound dials: the genres of its songs | Song ids |
| `GET /api/v1/similar/albums` | Similar albums | A song's id |
| `GET /api/v1/similar/artists` | "Fans also like" | A song's id, or the artist's name |
| `GET /api/v1/sound/similar` | Song radio, similar songs, Keep playing, mood radios | A song's id, or a mood |
| `GET /api/v1/sound/path` | Song path | The songs or moods at both ends |
| `POST /api/v1/sound/blend` | The surprise part of mixes | Song ids to go near, and to stay away from |
| `GET /api/v1/sound/moods` | The moods there are | Nothing |
| `POST /api/v1/sound/yours` | Your sound | How many songs |
| `GET /api/v1/sound/songs` | Tempo, key, energy, moods and voice of songs: DJ order, Create a Vibe | Song ids |
| `POST /api/v1/sound/search` | Search by words, vibes, mood radios | The words, and what to steer by |
| `GET /api/v1/sound/concepts` | The sounds a search can be steered by | Nothing |

The `sound` calls answer what AudioMuse-AI's do ([below](#audiomuse-ai)). The app takes each one's address from the
capabilities.

### Mixes, the Portal and Discover

Each of these is for one listener: your user name on the music server is sent with it, and your time zone where the
time of day matters.

| Call | Used for | What's sent besides |
|---|---|---|
| `GET /api/v1/mixes` | Home's **For now**, **Made for you** and **More of you** | Where switched on in Use the moment, one word each: the weather, what you're doing, the room's light |
| `POST /api/v1/mixes/pick` | [Today's mix](mixes.md#todays-mix-from-siansa-beats) | The same words; on refresh the last mix's song ids, to leave them out |
| `POST /api/v1/mixes/again` | Making the mixes again now | Nothing |
| `GET /api/v1/mixes/settings`, `POST /api/v1/mixes/settings` | **Mix settings** | The settings you change |
| `GET /api/mixes/cover/{key}` | A mix's cover, drawn by Siansa Beats | The size wanted |
| `GET /api/v1/portal` | Portal › Your Sound | The stretch of time |
| `GET /api/v1/on-this-day` | On this day | The date |
| `GET /api/v1/discover` | Discover: artists like yours, new releases, missing albums | Nothing |
| `GET /api/v1/discover/preview` | A 30-second preview's address at Deezer | Deezer's number of the artist or album |
| `POST /api/v1/discover/hide` | An artist that isn't for you | The artist's name |
| `POST /api/v1/plan` | Names and sound searches of vibes, by the AI set up on Siansa Beats | What the playlist is for, as text: see [AI features](ai.md) |

### Your listening

Also for one listener, by your user name on the music server.

| Call | Used for | What's sent besides |
|---|---|---|
| `POST /api/v1/listens` | **Scrobble to Siansa Beats** | Each finished song: its id, title, artist, album, length, and when it started |
| `POST /api/v1/listens/now` | What's playing now | The song, the same way |
| `POST /api/v1/skips` | Songs left early, for the mixes | The song's id, when, and the seconds heard |
| `POST /api/v1/loves` | A heart, passed on to Last.fm | The song, and whether the heart was given or taken back |
| `GET /api/v1/listens/top` | Most played songs, artists and albums | The stretch of time |
| `GET /api/v1/listens/totals` | Your listening's numbers | The stretch of time |
| `GET /api/v1/listens/since` | Your whole play history, copied to the phone | Where the copy ends |

### Backups and new devices

| Call | Used for | What's sent |
|---|---|---|
| `GET /api/v1/backups`, `POST /api/v1/backups` | Backups kept on Siansa Beats | Your user name; for a new one the device's id and name, the app's version and the backup, locked with your backup password |
| `GET /api/v1/backups/file` | Restoring one | Your user name and the backup's id |
| `POST /api/tv/add` | This phone adding a TV it set up | The TV's code, public key and name |
| `GET /api/tv/claim`, `POST /api/tv/claimed` | A new TV or phone taking its own key, locked so only it can read it | Its code |

## AudioMuse-AI

Every call names the music server with `server=<name>` (in the address, and in the body for JSON requests) when
a server name is set. See [AudioMuse-AI](audiomuse.md#several-music-servers-in-one-audiomuse-ai).

| Call | Used for |
|---|---|
| `POST /api/clap/search` | Search by sound, vibes, mood radios, Create a Vibe |
| `GET /api/clap/concepts` | The sound concepts for steering and Create a Vibe's list of sounds |
| `GET /api/similar_tracks?item_id=…` | Song radio, similar songs, Keep playing |
| `GET /api/similar_tracks?mood=…&centroid_index=…` | Mood radios around AudioMuse-AI's mood centres |
| `GET /api/mood_centroids` | The mood centres |
| `GET /api/find_path` | Song path |
| `POST /api/alchemy` | The surprise part of mixes |
| `POST /api/sonic_fingerprint/generate` | Your Sound |
| `GET /api/sync?ids=…` | Each song's tempo, key, energy, moods and genres (DJ order, Create a Vibe's mood pad) |

## The Siansa Analysis plugin

This plugin still works but isn't developed any more: Siansa Beats does the same and more. Its calls are under
`/plugins/siansa_analysis/`, for a logged-in user or an API token. Song ids may be the music server's own
ids or AudioMuse-AI's. Every call also takes `server=<name>` (or `server_id`), like AudioMuse-AI itself.

| Call | Answer |
|---|---|
| `GET api/health` | `{"plugin": "siansa_analysis", "plugin_version", "status": "ok", "profiles", "similar"}` |
| `GET api/profiles?ids=a,b` (up to 500) | `{"schema_version": 1, "profiles": [{"track_id", "ref_lufs", "start_ramp", "end_ramp", "duration_ms", "intro_bpm", "intro_beat_ms", "intro_bar_ms", "intro_phrase_ms", "intro_phrase_bars", "intro_rhythm", "intro_steady", "outro_bpm", "outro_beat_ms", "outro_bar_ms", "outro_phrase_ms", "outro_phrase_bars", "outro_rhythm", "outro_steady"}], "pending": [ids]}`. The `intro_*` / `outro_*` fields are there once a song's beats are measured; an end without a beat has none, `*_bar_ms` only when the bars are clear, and `*_phrase_ms` with `*_phrase_bars` (4 or 8) only when the phrases are: a phrase start near that end, an intro's first and an outro's last. |
| `GET api/status` | Library counts and generations, and each part's status, counts and job |
| `GET api/similar/albums?track_id=…` | `{"name", "artist", "generation", "similar": [{"album", "artist", "track_id", "score"}]}` |
| `GET api/similar/artists?track_id=…` or `?artist=…` | `{"name", "generation", "similar": [{"artist", "track_id", "score"}]}` |

**Ramps** are base64 lists of 3-byte entries: a signed 8-bit level in dB relative to the song's loudness, and a
little-endian 16-bit count of 100 ms chunks (from the start for `start_ramp`, before the end for `end_ramp`).
Levels: −60, −48, −36, −30, −24, −21, −18, −15, −12, −9, −6, −3, 0, +3, +6 dB; a ramp stops at the first level the
song never reaches. In the similar lists, `track_id` is one song of that album or artist, so the app can open it on
its own server.

## Other services

| Service | When | What's sent |
|---|---|---|
| Audiobookshelf (your own server) | Set up in Settings › Services | Your login; which book you play and where you are in it (progress, bookmarks) |
| The AI service you pick: OpenRouter (`openrouter.ai`), OpenAI (`api.openai.com`), Anthropic (`api.anthropic.com`), Google Gemini (`generativelanguage.googleapis.com`), Mistral (`api.mistral.ai`), Groq (`api.groq.com`), or Ollama or another at the address you enter | AI on, for each vibe | See [AI features](ai.md) |
| Last.fm | Connected | Plays, now playing, loved tracks; top artists and songs this month for your taste (nothing else is read back) |
| ListenBrainz / Koito | Connected | Plays, now playing; top artists and songs |
| Open-Meteo | Weather in Use the moment on | Your location rounded to about 10 km |
| Siansa Beats | Weather, Movement or Light in Use the moment on, with its mixes on Home | One word each: the weather (rain, clear…), what you're doing (still, walking, running) and the room's light (dark, dim, bright). Never where you are |
| Siansa Beats | Today's mix, with its mixes on Home | Your listener name, your time zone and, where switched on in Use the moment, those same words (`POST /api/v1/mixes/pick`); on refresh also the ids of the last mix's songs, to leave them out |
| Siansa Beats | Discover: artists like yours, new releases, missing albums, previews | Your listener name; Siansa Beats asks Deezer (`api.deezer.com`) with artist names only |
| Siansa Beats | Every request to it | The app's name and version and your phone's model (like `Siansa/2.1.0 (Pixel 8)`), and a short id for the request, for Siansa Beats' log; the same id is in the app's log |
| Deezer's pictures (`*.dzcdn.net`) | Discover's artist photos and album covers | Nothing of yours |
| Deezer's preview files (`*.dzcdn.net`) | Discover's 30-second previews | Nothing of yours: the file is fetched when you tap Preview |
| Siansa's error tracker (`errors.siansa.app`) | Only with Send crashes on (Settings › Help) | What broke and where in the code, the app version, your device's model, the kind of music server and a random ID, after a crash, a freeze or a failed song, sync or download |
| Siansa's server (`siansa.app/report`) | Only when you send a report, and then now and then, and when you open **Report or suggest**, for news about it | Your words, the app version, your device's model, Android version, the kind of music server, a random ID, your name and email address if you typed them, and whether you want a forum account. A bug has its log too |
| Radio stations and podcast feeds you add, and your server's radio stations | You add a link, open a podcast, or play a station or episode | A normal web request to that address (your IP address and "Siansa (Android)" as the app); nothing about you or your music |
| Radio Browser (`all.api.radio-browser.info`, or one of its servers) | Once for each radio station without a picture | The station's stream address, then its name if that finds nothing ("Siansa/" and the app's version as the app) |
| A radio station's website | Once for each radio station without a picture, when its address is known | A normal request for the page, and for the logo it names, to check it's a picture |
