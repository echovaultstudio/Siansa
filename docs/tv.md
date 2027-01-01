# Siansa on your TV

Siansa has its own app for Android TV and Google TV. It plays from your music server by itself, so your phone doesn't have
to cast.

> The TV app is in open beta. Something wrong, or an idea? Use **Settings › Help › Report or suggest** on the TV.

## Getting the TV app

- **Google Play:** [join the beta](https://play.google.com/apps/testing/app.siansa) with your TV's Google account. Then open
  [Siansa on Google Play](https://play.google.com/store/apps/details?id=app.siansa) on your phone or computer, tap Install
  and pick your TV.
- **F-Droid:** in an F-Droid app on the TV, add `https://siansa.app/fdroid/repo` and install Siansa. The TV app's versions
  end in **-tv**.

## Signing in

<p>
<img src="screenshots/tv-signin.png" alt="The TV's first screen: a QR code to scan with your phone" width="520">
<img src="screenshots/tv-setup.png" alt="Set up your TV on the phone: a switch for each server and each service" width="150">
<br><sub>The code on the TV, and what it opens on your phone</sub>
</p>

Your phone and TV must be on the same home network.

1. Scan the code on the TV with your phone's camera, and tap **Open in Siansa**.
2. Switch on the servers and services the TV should have.
3. Tap **Set up TV**. The TV signs in and syncs.

If you switched on Siansa Beats, your phone adds the TV there too. If its page opens on your phone instead, check that it
shows the same six digits as the TV, and tap **Add this TV**.

**Only go on if you just scanned the code on your own TV.** Otherwise tap **Cancel**. Your logins go straight to the TV,
encrypted with a key that's only in the code.

**No Siansa on your phone?** Pick **Type it in instead** and enter your server's address, user name and password with the
remote.

To add another server later, use **Settings › Add a server or user** on the TV. To sign out, use **Settings › Sign out**.

## Finding your way

<p>
<img src="screenshots/tv-home.png" alt="The TV app's Home: Siansa Beats' mixes with their covers, then your books" width="420">
<img src="screenshots/tv-now-playing.png" alt="Now playing on the TV, with the lyrics following the song" width="420">
<br><sub>Home and Now playing. Everything in the pictures is made up.</sub>
</p>

Use the arrows to move and the centre button to choose. The tabs at the top are **Home**, **Library**, **Search** and
**Settings**. The **Now playing** chip there takes you back to what's playing.

- **Home** has the same rows as on your phone, with Siansa Beats' mixes. **Sources** at the top syncs, and picks whose music
  you see. Change the rows under **Settings › Arrange Home**.
- **Library** has your albums, artists, playlists, genres, favourites and listening reports.
- **Search**: type, or press the microphone and say it. "Play … on Siansa" works from Google TV's own search too. With
  Siansa Beats, you can also describe a sound.
- The button at the end of each **song** has the rest: play next, add to a playlist, start a mix, similar songs and more.

To type, you can also use the keyboard in the Google TV app on your phone.

### The remote in Now playing

| Press | To |
|---|---|
| **OK** | Play or pause |
| **Left** or **right** | Go to the previous or next song. Hold to wind through the song. |
| **Down** | Open the menu: like, shuffle, repeat, lyrics, what's next, start a mix and more |

With a book, left and right skip back and forward, and down has the chapters, speed and bookmarks.

## Scrobbling

The TV sends what you play to your server, and to Siansa Beats, Last.fm or ListenBrainz if they're set up under **Settings ›
Scrobbling**.

To add the TV to Siansa Beats later, open **Settings › Siansa Beats** on the TV and scan its code with your phone, at home.
Check that both show the same six digits, then tap **Add this TV**. You can remove the TV on Siansa Beats' page, under
Settings › Access.

## Settings

They're the same as on your phone, by the same names, but fewer. Only the TV has:

- **Audio passthrough** (below)
- **Cover size**, for how many covers fit across the screen
- **Open Now playing when a song starts**

**Only on your phone:** Discover, the Portal, vibes, making cards and notices, downloads, backups, the sleep timer and the
light theme.

## What it keeps on the TV

Up to 512 MB of songs you've played and 200 MB of covers. It keeps less when the TV is nearly full, and cleans up after
itself.

## Audio passthrough

With an AV receiver or soundbar on HDMI (eARC or ARC), Siansa can send Dolby and DTS songs to it unchanged, Dolby Atmos
included.

It's on from the start. **Settings › Playback › Audio passthrough** lists the formats your receiver takes. If it lists none,
check that the receiver is on and connected by HDMI. Without one, these songs play in stereo.

- These songs play without crossfades, levelling or the equaliser. Use the receiver's volume.
- Dolby Atmos often sounds quieter than other music. The same page can play it 3 to 12 dB louder.
- Your server must send the files untouched. Navidrome does, unless you gave it a rule to convert them.
- If sending a song fails, Siansa plays it in stereo until you open the app again. The page then says so.

## Reporting a problem

Make the problem happen a few times, then go to **Settings › Help › Report or suggest** and pick **Bug**. The log goes with
it. If the TV feels slow, use it that way for a minute first, so the log shows where.
