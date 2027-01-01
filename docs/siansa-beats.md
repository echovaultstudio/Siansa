# Siansa Beats

[Siansa Beats](https://github.com/echovaultstudio/siansa-beats) is the companion for Siansa, and the complete
package for everything smart: mixes, DJ mixes, radios, discovery, scrobbling and your listening history. It's one Docker
container next to your music server. There's no account to make and nothing to pay.

It listens to every song once, and remembers what you play. Your music and your listening stay on your own server, and your
files are never changed. Siansa plays your music without it too, as a plain player.

## What it gives the app

| In the app | More about it |
|---|---|
| Mixes from your listening and for the moment, each with its own cover, and Today's mix | [Mixes](mixes.md) |
| Song radio, similar songs, albums and artists, song paths | [Discovery](discovery.md) |
| Search by describing a sound, mood radios, Create a Vibe | [Discovery](discovery.md#search) |
| Genres by how songs sound | [Radios](mixes.md#radios) |
| DJ mixes that stay on the beat, and smooth crossfades | [Crossfade and DJ blends](crossfade.md) |
| Even volume | [Levelling](playback.md#levelling-even-loudness) |
| Scrobbling, with **Scrobble to Siansa Beats** on: every play from your phone and TV, sent on to Last.fm and ListenBrainz if you like | [Scrobbling](your-listening.md#scrobbling) |
| Your listening history, Time Machine, On this day and Your Sound | [Your listening](your-listening.md) |
| Artists, releases and albums you don't have yet | [Discover](discovery.md#discover) |
| Backups of the app | [Backup](settings-look.md#backup) |

It does things without the app too: it has [a web page of its own](https://siansa.app/docs/beats-page), takes
[scrobbles from other apps](https://siansa.app/docs/beats-scrobbling), and gives
[other music apps](https://siansa.app/docs/beats-other-apps) your mixes and similar songs.

## Set it up

1. **Start Siansa Beats** on a machine with Docker that can reach your music server. It's one file and one command:
   [Set up Siansa Beats](https://siansa.app/docs/beats-set-up).
2. **Open its page**, on port 8090. The **Get started** card helps you add your music server and pick libraries. A big library
   takes a while the first time, but the app uses what's ready as it comes.
3. **Connect the app**: go to **Settings › Services › Siansa Beats** and enter its address, for example
   `http://192.168.1.10:8090`. Tap **Add** to add this phone on its page. Check that both show the same number.

You can also type a key or password instead of adding the phone. **Test** says whether it works.

Keep it up to date. When your Siansa Beats is too old for something, the app says which version it needs.

## Choose what it does

Open **Settings › Services › Siansa Beats**. Under **Used for** is everything it does, and each line opens the page where you
switch it on or off. The switch at the top turns it off altogether, and keeps your login.

## Several users

Add each person's music server login in Siansa Beats, under **Settings › Servers**, with the user name they have on the music
server. Each then gets their own mixes, history and library.

## When something's wrong

- **"Needs Siansa Beats"**: it isn't set up, or it isn't answering. Look in **Settings › Services**.
- **Test fails**: check the address and its port, 8090. Is the key one from its page (**Settings › Access**)?
- **Little or no similar music**: it's still analysing. The Overview on its page shows how far it is.
- **The wrong person's music comes back**: that person's login is missing in Siansa Beats, or has another user name.

If you also have [AudioMuse-AI](audiomuse.md), Siansa asks Siansa Beats first. You can switch AudioMuse-AI off.
