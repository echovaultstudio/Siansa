# Siansa

<p align="center"><img src="docs/brand/siansa-banner.png" alt="Siansa" width="720"></p>

A music player for your own music server (**Navidrome** or another **OpenSubsonic** server, **Emby** or **Jellyfin**), with mixes made for the moment: for the time of day, the weather or a mood you describe. The smart parts come from [**Siansa Beats**](https://github.com/echovaultstudio/siansa-beats) on your own server; **AudioMuse-AI** works too. Audiobooks and podcasts from **Audiobookshelf** play alongside.

Siansa is **open source** under the GNU GPL, version 3 or later ([LICENSE](LICENSE)): the code is here to read, build and improve. Website: [siansa.app](https://siansa.app). Docs: the [docs folder](docs/README.md).

<p align="center"><img src="docs/screenshots/hero.png" alt="Siansa: Your year, Home and now playing" width="900"></p>

> 💬 **The forum is open, and everyone is invited!** Ask a question, share an idea or show your setup at
> [forum.siansa.app](https://forum.siansa.app).

<p align="center"><img src="docs/screenshots/themes.webp" alt="Home in Siansa's own colours, then Ocean, Forest, Rose and Sunset" width="600"><br><sub>Your colours: pick one in <b>Settings › Design Lab › Colours</b></sub></p>

> ⭐ **Like Siansa? Give it a star.** Navidrome lists open-source apps on its website once they have 15 stars on
> GitHub, so every star helps more people find Siansa. It takes one click, at the top of this page. Thank you!

## Get Siansa

**Help bring Siansa to Google Play, free for everyone.** Before a new developer can publish an app for everyone, Google
asks for a closed test: 12 testers who keep it installed for 14 days in a row. Siansa isn't there yet, so every tester
counts. Joining takes a minute, with no waiting: [three steps](https://siansa.app/#join).

<p align="center">
<a href="https://siansa.app/#join"><img src="docs/brand/play-beta.svg" alt="Join the test on Google Play" width="220" height="66"></a>
&nbsp;
<a href="https://siansa.app/fdroid/repo"><img src="docs/brand/get-fdroid.svg" alt="Get it on F-Droid" width="140" height="42"></a>
</p>

- **Google Play**: the closed test above. Siansa updates on its own, and your feedback shapes the app.
- **F-Droid**, open to everyone, no sign-up, if you'd rather not use Google Play: in the F-Droid app, go to
  **Settings › Repositories › +** and add `https://siansa.app/fdroid/repo`, then search for Siansa.
- **On your TV**: Siansa for Android TV and Google TV, in beta. See [Siansa on your TV](docs/tv.md).

More in [Getting started](docs/getting-started.md).

## What it does

- **Mixes made for the moment**: today's mix for the time of day, vibes, mood radios, and **For now**, **Made for you**
  and **More of you** made from your own listening, each with a cover Siansa Beats draws for it. See
  [Home and your mixes](docs/home-and-mixes.md).
- **DJ mixes**: slide up from the play button for a DJ mix, a radio, a song path or songs that sound like the one
  playing, with blends that keep to the beat.
- **Discovery**: song radio, Keep playing, similar albums and artists, Song path, Roll the dice, and the **Portal**:
  Your Sound (your sides, where you're heading and a sound map of what you play), Create a Vibe (describe a sound, set
  the dials) and Time Machine. **Discover**, on Search, shows music you don't have yet: artists like the ones you play,
  their new releases and the albums you're missing, with 30-second previews. See [Discovery](docs/discovery.md).
- **Playback**: gapless, even volume, smooth crossfades, an equaliser, synced lyrics, downloads and a song cache,
  a sleep timer, Android Auto, and Siansa's own screen on a Chromecast or Google TV. See [Playback](docs/playback.md).
- **Your listening**: your month and your year, Time Machine, your sound, your whole play history on your phone, and scrobbling to Siansa Beats,
  Last.fm or Koito. See [Your listening](docs/your-listening.md).
- **Audiobooks and podcasts** from Audiobookshelf, and **internet radio and podcast feeds** in Your Stations.
- **On your TV**: Siansa for Android TV and Google TV ([in beta](docs/tv.md)). Scan one code with your phone and
  your servers, libraries and services come across. Home with Siansa Beats' mixes, playlists, lyrics, books and
  podcasts, and audio passthrough.
- **Yours to arrange**: a **Design Lab** for the whole look (glass or solid surfaces, corners, fonts, the Play button
  and colours part by part), two bottom bars to pick from (Classic, or a Floating one the page shows through), Home's
  rows with fourteen card types and one colour for all, several servers and users, and a source filter.

The smart parts come from [Siansa Beats](docs/siansa-beats.md), which runs next to your music server: your music
never leaves your servers, and nothing is changed on them. Without it, Siansa is a plain player.

## A look around

<table align="center">
<tr>
<td align="center" width="33%"><img src="docs/screenshots/home.png" alt="Home in the morning: shortcuts and Today's mix" width="240"><br><sub><b>Home</b>: a mix for each part of the day</sub></td>
<td align="center" width="33%"><img src="docs/screenshots/flow.png" alt="Create a Vibe on the Portal: rainy jazz piano described, with the energy and tempo dials" width="240"><br><sub><b>Create a Vibe</b>: describe a sound, set the dials</sub></td>
<td align="center" width="33%"><img src="docs/screenshots/vibe.png" alt="The vibe made from it, named by the AI" width="240"><br><sub><b>The vibe</b> it makes, named by AI</sub></td>
</tr>
<tr>
<td align="center"><img src="docs/screenshots/now-playing.png" alt="Now playing" width="240"><br><sub><b>Now playing</b></sub></td>
<td align="center"><img src="docs/screenshots/lyrics.png" alt="Synced lyrics" width="240"><br><sub><b>Synced lyrics</b>, line by line</sub></td>
<td align="center"><img src="docs/screenshots/album.png" alt="An album page" width="240"><br><sub><b>An album</b></sub></td>
</tr>
<tr>
<td align="center"><img src="docs/screenshots/listening.png" alt="Your year: minutes, plays and top artists" width="240"><br><sub><b>Your year</b> in numbers</sub></td>
<td align="center"><img src="docs/screenshots/listening-clock.png" alt="Your listening clock and how your taste moved" width="240"><br><sub><b>Listening clock</b>, how your taste moved</sub></td>
<td align="center"><img src="docs/screenshots/library.png" alt="Your Library: albums as a grid" width="240"><br><sub><b>Your Library</b></sub></td>
</tr>
<tr>
<td align="center"><img src="docs/screenshots/search.png" alt="Search, with a radio for each mood" width="240"><br><sub><b>Search</b>: a sound, or a mood radio</sub></td>
<td align="center"><img src="docs/screenshots/arrange.png" alt="Arrange Home: show, hide and style each section" width="240"><br><sub><b>Arrange Home</b> your way</sub></td>
<td align="center"><img src="docs/screenshots/home-more.png" alt="More of Home: recently added, your genres and random picks" width="240"><br><sub><b>More of Home</b>: genres, random picks</sub></td>
</tr>
<tr>
<td align="center"><img src="docs/screenshots/dj-start.png" alt="Sliding up from the play button: Start a DJ mix" width="240"><br><sub><b>Slide up</b> for a DJ mix</sub></td>
<td align="center"><img src="docs/screenshots/dj-bar.png" alt="The DJ mix bar: steady, a build, stop, euphoric or a wind down" width="240"><br><sub><b>Shape the mix</b> while it plays</sub></td>
<td align="center"><img src="docs/screenshots/services.png" alt="Services: Siansa Beats and the others, each with whether it's working" width="240"><br><sub><b>Your services</b>, Siansa Beats first</sub></td>
</tr>
</table>

### Two bottom bars

Every picture in the grid above has the **Classic** bar. Under **Settings › Navigation** you can switch to the **Floating** one: a
rounded bar over the page, with the mini player just above it and the page showing through both.

<table align="center">
<tr>
<td align="center" width="33%"><img src="docs/screenshots/floating-bar.png" alt="Home with the Floating bar: a rounded bar over the page, the mini player floating above it" width="240"><br><sub><b>Floating bar</b> on Home</sub></td>
<td align="center" width="33%"><img src="docs/screenshots/floating-library.png" alt="Your Library under the Floating bar: the covers run on behind it" width="240"><br><sub>The page <b>runs on behind it</b></sub></td>
<td align="center" width="33%"><img src="docs/screenshots/navigation.png" alt="Settings, Navigation: Classic or Floating, names under the icons, Shrink while scrolling and Opacity" width="240"><br><sub><b>Settings › Navigation</b>: yours to tune</sub></td>
</tr>
</table>

### Discover, and your TV from your phone

<table align="center">
<tr>
<td align="center" width="33%"><img src="docs/screenshots/discover.png" alt="Discover: a map of artists like Glass Harbour, the artist picked" width="240"><br><sub><b>Discover</b>: artists like yours</sub></td>
<td align="center" width="33%"><img src="docs/screenshots/discover-releases.png" alt="Discover, New releases: albums, EPs and singles from the artists you play, each with a preview button" width="240"><br><sub><b>New releases</b>, with previews</sub></td>
<td align="center" width="33%"><img src="docs/screenshots/tv-setup.png" alt="Set up your TV on the phone: a switch for each server and each service to bring over" width="240"><br><sub><b>Set up your TV</b> from your phone</sub></td>
</tr>
</table>

### On the TV

<table align="center">
<tr>
<td align="center" width="50%"><img src="docs/screenshots/tv-home.png" alt="The TV app's Home: Siansa Beats' mixes with their covers, then your books" width="420"><br><sub><b>Home</b>, with Siansa Beats' mixes</sub></td>
<td align="center" width="50%"><img src="docs/screenshots/tv-now-playing.png" alt="Now playing on the TV, with the lyrics following the song" width="420"><br><sub><b>Now playing</b>, with lyrics</sub></td>
</tr>
<tr>
<td align="center"><img src="docs/screenshots/tv-signin.png" alt="The TV's first screen: a QR code to scan with your phone" width="420"><br><sub><b>One code</b> sets it up</sub></td>
<td align="center"><img src="docs/screenshots/tv-library.png" alt="The Library on the TV: albums as a grid of covers" width="420"><br><sub><b>Your Library</b></sub></td>
</tr>
</table>

<p align="center"><sub>The covers, artist pictures and names in these screenshots are made up; in the app you see your own library.</sub></p>

## What you need

- An Android phone (8.0 or newer), or an Android TV or Google TV.
- A music server your phone can reach: Navidrome (or another OpenSubsonic server), Jellyfin (10.9 or later) or Emby.
- For the mixes, radios, levelling and DJ blends: [Siansa Beats](https://github.com/echovaultstudio/siansa-beats), one
  Docker container. [AudioMuse-AI](docs/audiomuse.md) works too.
- Optional: an AI service for mix titles ([AI features](docs/ai.md)), Last.fm or Koito for scrobbling, and
  Audiobookshelf.

[Getting started](docs/getting-started.md) walks through it. Everything else is in the [docs](docs/README.md).

## Contributing and reporting

Bug reports and feature requests go in this repository's [issues](https://github.com/echovaultstudio/Siansa/issues),
or **Settings › Help › Report or suggest** in the app: a bug (the log goes along), a feature request or feedback. Pull requests are welcome: how the
app is built, tested and released is in [CONTRIBUTING.md](CONTRIBUTING.md).

## Licence

Siansa is free software under the [GNU General Public License, version 3 or later](LICENSE). The AudioMuse-AI plugin, in the [siansa-beats](https://github.com/echovaultstudio/siansa-beats) repository, is under the AGPL 3, as AudioMuse-AI is. The libraries the app is built on and their licences are listed at [siansa.app/licenses](https://siansa.app/licenses).
