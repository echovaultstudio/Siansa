# Getting started

## What you need

| | |
|---|---|
| **Phone** | Android 8.0 or newer. |
| **Music server** | Navidrome (or another OpenSubsonic server: Gonic, Airsonic, Ampache…), Jellyfin (10.9 or later) or Emby, that your phone can reach. At home on Wi-Fi is fine. Away from home, use a VPN such as WireGuard or Tailscale, or your own secure address. |
| **Siansa Beats** (recommended) | [Siansa Beats](https://github.com/echovaultstudio/siansa-beats), the companion for Siansa, a service next to your music server. It powers the mixes, radios, search by sound, loudness levelling, smart crossfades, DJ blends that keep to the beat, genres by sound, similar albums and artists, and your listening history. One Docker container: start it, add your music server on its page, then connect it in the app (three steps, see [Siansa Beats](siansa-beats.md) and [siansa.app/beats](https://siansa.app/beats)). |
| **AudioMuse-AI** (optional) | [AudioMuse-AI](https://github.com/NeptuneHub/AudioMuse-AI) 3.6.4 or newer with text search (CLAP) on does the mixes, radios and search by sound when there's no Siansa Beats; with the [Siansa Analysis plugin](audiomuse.md#install-the-siansa-analysis-plugin) it also measures loudness and beats. See [AudioMuse-AI](audiomuse.md). |
| **An AI service** (optional) | For mix titles and sound searches written by an AI model: OpenRouter, OpenAI, Anthropic, Google Gemini, Mistral, Groq, or Ollama on your own network. See [AI features](ai.md). |
| **Last.fm or Koito** (optional) | Where Siansa sends your listens (scrobbling). [Last.fm](https://www.last.fm) with your own API key, or [Koito](https://github.com/gabehf/Koito), a ListenBrainz-compatible history server you run yourself. Siansa reads your history back from Koito, and from Siansa Beats when you scrobble there: that powers **Time Machine**, **Your month and year** and your history. From Last.fm it reads only this month's top artists and songs, for your mixes. Set them up in **Settings › Scrobbling**. See [Your listening](your-listening.md#scrobbling). |

Siansa works as a plain player with only a music server. Everything "smart" needs Siansa Beats (or AudioMuse-AI). Without Siansa Beats or Koito, Time Machine and your history use only what Siansa and your server have recorded.

## Install

Pick one. Both give you the same app, and both update it for you.

- **F-Droid**, open to everyone: in the F-Droid app, go to **Settings › Repositories › +** and add
  `https://siansa.app/fdroid/repo`. Then search for Siansa and install it. Each version is listed twice: the one
  ending in **-tv** (such as 1.11.0-tv) is the TV app, which your F-Droid app marks as not for your phone.
- **Google Play**: Siansa is coming to Google Play for everyone. If you don't find it there yet, get it early by joining
  the test, with the Google account on your phone:
  1. [Join the Siansa testers group](https://groups.google.com/g/siansa-testers).
  2. [Become a tester](https://play.google.com/apps/testing/app.siansa).
  3. Install Siansa from Google Play.

On a TV: see [Siansa on your TV](tv.md#getting-the-tv-app).

## First setup

1. **Where's your music?** Pick your server type: OpenSubsonic (Navidrome and others), Jellyfin or Emby. Each shows
   its logo and name; the **i** beside it says what it covers. Until a server is set, there's only this setup: the bar
   with Home, Search and the rest comes once you're connected.
2. **Your mixes.** Pick how you want Siansa. You can change it later in Settings.
   - **Just my music**: a player for your library, with Today's mix, On repeat and the genre radios from your songs'
     tags and what you play. Nothing more to set up. Once the first sync is done, Home also has a few ready-made cards:
     **Rediscover** (albums you played a lot, but not in the last two months), **Recently added**, and the one or two
     decades your library has most of ("Your 90s"). They're cards like any other (**Settings › Mixes › Your cards**).
   - **Smart**: mixes by how your music sounds, song radios, Wind down and the rest. Needs Siansa Beats next to your
     music server.
3. **Connect your servers.** Enter your server's address (for example `http://192.168.1.10:4533`), user name and
   password. An Emby or Jellyfin account without a password: leave it empty. **Test** checks them, and so does
   **Save**: a wrong address or password, or something you left out, is said on the page.
4. **Siansa Beats** (after Smart). Enter its address, then tap **Add** to add this phone on its page, or type its key
   if it asks for one. **Not now** leaves it for Settings › Services, and **I use AudioMuse-AI** opens that service's
   page instead; saved, the setup goes on from there.
5. **Use the moment** (after Siansa Beats or AudioMuse-AI). Switch on what your mixes may use: weather and movement,
   which ask for Android's permission, and light, charging and the listening device, which are on already. It steers
   which songs Today's mix and your vibes pick, and with Siansa Beats 1.7 which songs its mixes of now take from the
   weather, movement and light: brighter on a sunny morning, calmer in a dark room, livelier on a run.
   Pick **Just my music** and this page doesn't come: it's in **Settings › Mixes › Use the moment**.
   **Names by AI** sets up an AI service for mix titles, where Siansa Beats has no AI of its
   own. See [Situation](ai.md#situation).
6. **Help fix problems.** Siansa asks whether it may tell its team when it crashes or something fails, and says what is
   sent. Nothing is sent unless you pick **Send crashes**; you can change it in **Settings › Help**. See
   [Crashes](privacy-and-logs.md#crashes).
7. **Library sync.** Siansa copies your library's list of artists, albums and songs to the phone, so browsing
   and search are instant and mixes build quickly. The first sync of a large library takes a few minutes. Only
   the list is copied, never the music files.

That's it: Home fills with your mixes and recent music.

### Bring a backup back

Did Siansa back up to Siansa Beats, on this phone or another? Then skip the steps above and pick **Siansa Beats backup**
on the first page:

1. Enter your Siansa Beats' address. Tap **Add** to add this phone on its page, or type its key if it asks for one.
   Then tap **Show my backups**.
2. The newest is at the top. Tap **Restore** beside the one you want and enter its backup password.

Siansa starts again with your servers and logins, settings, vibes, mixes and history as they were, and copies your
library to the phone. The list is of whoever listens most on that Siansa Beats: if that isn't you, enter your user name
on your music server under it.

A backup file brings everything but your passwords and keys, so set your server up first, then restore it under
**Settings › Backup**. Your sign-in stays when the backup has the same server address; with another one you sign in
again. AudioMuse-AI's address isn't brought back either: set it up under **Settings › Services**.

## Updating

Google Play and F-Droid update Siansa by themselves. The first time you open Siansa after an update, **What's new**
comes up over Home: the biggest changes and fixes in a few lines, with a link to every version's changes. It shows once per update, never after a fresh install. **Settings › About › What's new** shows what
changed in the version you have; tap it to see every version's changes. Update Siansa Beats with `docker compose pull`
and `docker compose up -d` in its folder.

## Next

- Several servers or users? See [Servers, users and libraries](servers-and-users.md).
- Set up the smart parts: [Siansa Beats](siansa-beats.md), or [AudioMuse-AI and the Siansa plugin](audiomuse.md).
- Keep your history and use Time Machine: [Your listening](your-listening.md).
