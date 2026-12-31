# Siansa Beats

[Siansa Beats](https://github.com/echovaultstudio/siansa-beats) is the companion for Siansa, made for the app: a Docker container
next to your music server that listens to every song once and tells the app what it heard. Siansa works without it
as a plain player; with it, everything "smart" in the app comes from one place. Your music never leaves your
servers, and nothing is ever changed on them.

## What it gives the app

| In the app | From Siansa Beats |
|---|---|
| Even volume, smooth and smart crossfades | Each song's measured loudness and how it starts and ends |
| DJ mixes and DJ blends that keep to the beat | Every beat and bar of each song, its tempo and its key |
| Genre list, genre pages and genre radios | Each song's genres, heard from its sound |
| Song radio, Similar songs, Keep playing, Wind down | Songs that sound like a song |
| Similar albums and "Fans also like" | Albums and artists that sound alike |
| Song path and Create a Vibe | A run of songs from one sound to another, or to a mood |
| Mood radios, vibes, today's mix, cards made from a sound, "Songs that sound like…" in Search | Music found from a description in words |
| Your sound and the mixes made from it | What your most played songs sound like |
| Create a Vibe's **Moods** list, and vibes asked for in words ("female vocals") | Whether each song is sung, by a woman or a man, and how it feels (0.51) |
| DJ blends that never lay two voices over each other | Where each song sings at its ends (0.60; from 0.61 optional, off until you switch on **Find vocals** under Setup, as it's slow) |
| Your listening, Time Machine | Your listens, kept on your own server ("Scrobble to Siansa Beats"), and all of them on your phone too (1.4.6): see [Your play history](your-listening.md#your-play-history) |
| [Portal › Your Sound](discovery.md#your-sound): your sides, where you're heading, the sound map, then and now, forgotten favourites, your times and your charts | A stretch of your listening read as kinds of music, each a mix (1.3) |
| [On this day](home-and-mixes.md#arrange-home), on Home and the Portal | What you played a year ago today, this month last year, last month and last year, counted from your listens there, each with a cover it draws (1.5; an older one gives the plays, and the phone makes the lists) |
| Home's **For now**, **Made for you** and **More of you** | Mixes made from your listening, for the time of day and whether it's dark outside (0.53), with a few words on what's in each, kept 7 days or as long as you set (0.55); what goes into them chosen under **Mix settings** (0.56) |
| Home's [Today's mix](home-and-mixes.md#todays-mix-from-siansa-beats) | One mix for this part of the day and the moment, across the kinds of music you play then, with no vibe needed (1.8) |
| [Discover](discovery.md#discover): artists like yours, new releases, missing albums | Worked out each night from your listening, most of all this month (0.91); also on its own page under Listening › Discover |

Every call behind this, and what the app sends with it, is listed in [API › Siansa Beats](api.md#siansa-beats).

## Set it up

1. **Run Siansa Beats** on a Docker server that can reach your music server: one file and `docker compose up -d`.
   Its [quick start](https://github.com/echovaultstudio/siansa-beats#quick-start) has the three lines. It reads
   Navidrome, Emby and Jellyfin.
2. **On its page** (port 8090), the **Get started** card walks through adding your music server and choosing the
   libraries to analyse. A big library takes a while the first time; the app uses what's ready as it comes.
3. **In Siansa**, connect it: on first setup choose **Add Siansa Beats**, or later
   **Settings › Services › Siansa Beats**. Enter its address (for example `http://192.168.1.10:8090`) and, if you
   set one on its page, its API key or password. **Test** says what it can do, then **Save**.

**Settings › Services** shows whether it's working, and has a switch to turn it off without removing it.

## Choose what the app asks it for

Its page (**Settings › Services › Siansa Beats**) only connects it; under **Used for**, each thing it does opens the
page where it's switched:

- **Loudness and DJ blends**: Playback (the loudness source; **DJ blends** under Crossfade & DJ blends).
- **Home's mixes and Mix settings**: Mixes (**Home's mixes**: Siansa Beats or this phone). A row Siansa Beats fills
  has one more **Pictures** look, **Siansa Beats**: each mix's own cover, drawn by Siansa Beats from the mix's own
  albums and artists, with its name on it in large letters (1.4 or newer; an older one draws plainer covers). From
  1.4.3 the colour round and over it is the card's own, as on Home's other cards. Every
  other look is made of the albums' covers. See [Pictures and names](home-and-mixes.md#pictures-and-names).
- **Genres, similar music, moods**: Discovery (**Genres** by sound, off: your songs' tags; **Similar music & search
  by words**; **Moods in Create a Vibe**).
- **Your listens**: Scrobbling (**Scrobble to Siansa Beats**). Other players and tools (Navidrome, Jellyfin, Pano
  Scrobbler for Spotify and Apple Music, Web Scrobbler) can send theirs too, from Siansa Beats 1.1: see
  [Your listening](your-listening.md#scrobbling).
- **Discover**: Discovery › Discover page (each part on or off).

With an AI set up on its page (Setup › **AI**, 0.57 or newer), it also writes the names and sound searches of the app's
vibes, Today's mix when a vibe makes it, Create a Vibe's words and the mood radios, and the phone's own AI is switched off and left out of Settings ›
Services. See [AI features](ai.md).

A switch your Siansa Beats is too old for says which version it needs. Everything that worked by itself before
starts switched on.

## Several users

Each login of your music server is its own entry in Siansa Beats (add it under its **Setup › Music servers** with
that user's name). Siansa asks Siansa Beats under the login the songs belong to, also when another user's music is
shown beside your own, so a child's album is answered with that child's library and not yours. This needs Siansa
Beats 0.44.1 or newer for similar albums and artists. A question with no song in it (an artist by name, a search by
words) is asked under the user in use.

## Siansa Beats and AudioMuse-AI

Siansa Beats needs no other service. If you also have [AudioMuse-AI](audiomuse.md) set up in Siansa, Siansa Beats is
asked first, and AudioMuse-AI when Siansa Beats can't answer (a song whose sound it doesn't have yet). With Siansa
Beats working, AudioMuse-AI can be switched off under Settings › Services.

Without Siansa Beats, the smart parts come from AudioMuse-AI and its Siansa plugin where those are set up, and
otherwise from your songs' tags: see [AudioMuse-AI and the Siansa plugin](audiomuse.md). DJ mixes are only offered
with Siansa Beats.

## When something's wrong

- **"Needs Siansa Beats"** on a button or slide: it isn't set up, or isn't answering. Check Settings › Services.
- **Test fails**: is the address its port (8090), and is the key the one from its page (Setup › Access)?
- **Similar music is thin or empty**: its page's Overview shows how far each kind of analysis is; songs not heard
  yet can't be matched.
- **The wrong user's music comes back**: the entry in Siansa Beats must use that user's name on the music server.
