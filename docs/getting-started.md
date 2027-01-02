# Getting started

## What you need

- **A phone** with Android 8.0 or newer.
- **A music server** your phone can reach: Navidrome (or another OpenSubsonic server, such as Gonic, Airsonic or
  Ampache), Jellyfin 10.9 or later, or Emby. At home, Wi-Fi is enough. Away from home, use a VPN such as WireGuard or
  Tailscale, or your own secure address.

That's all Siansa needs to play your music. These make it better, and you can add them later:

| Optional | What it adds |
|---|---|
| [Siansa Beats](siansa-beats.md) (recommended) | The complete package for everything smart, in one Docker container next to your music server: mixes made from your listening, DJ mixes, song radios, search by sound, genres, even volume and new music to discover. It's also your own scrobbler, with your full listening history, and keeps backups of the app. [All it does](siansa-beats.md#what-it-gives-the-app). |
| [AudioMuse-AI](audiomuse.md) | Another way to get some of the smart parts, if you already use it. |
| [An AI service](ai.md) | Nicer names for your mixes. |
| [Last.fm or Koito](your-listening.md#scrobbling) | Somewhere else to send what you listen to. |
| [Audiobookshelf](books.md) | Your audiobooks and podcasts in the same app. |

## Install

Pick one. It's the same app, and both keep it up to date.

- **F-Droid**, open to everyone: in the F-Droid app, go to **Settings › Repositories › +** and add
  `https://siansa.app/fdroid/repo`. Then search for Siansa and install it. A version ending in **-tv** is the TV app, not
  the one for your phone.
- **Google Play**: Siansa is coming to Google Play for everyone. If you don't find it there yet, join the test with the
  Google account on your phone:
  1. [Join the Siansa testers group](https://groups.google.com/g/siansa-testers).
  2. [Become a tester](https://play.google.com/apps/testing/app.siansa).
  3. Install Siansa from Google Play.

For a TV, see [Siansa on your TV](tv.md#getting-the-tv-app).

### Try the next version early

Betas are the next version of Siansa, out a while before everyone gets it. They come through F-Droid, for the phone and the
TV, and your settings, servers and downloads stay as they are. Something may still be wrong in one: please tell us under
**Settings › Help › Report or suggest**.

1. In the F-Droid app, go to **Settings › Repositories › +** and add `https://siansa.app/fdroid/beta/repo`.
2. Open Siansa's page in F-Droid. In the box at the top, pick **Siansa Beta** as its repository.
3. Update Siansa there.

When the version is finished you get it as a normal update, and later the next betas. To stop, pick **Siansa** in that box
again and wait for the next finished version. Going back to an older version at once means uninstalling Siansa, which
removes its settings, so make a [backup](settings-look.md#backup) first.

This needs Siansa from F-Droid. A Siansa from Google Play has another signature, so you'd have to uninstall that one first.

## First setup

Siansa asks for one thing at a time:

1. **Where's your music?** Pick OpenSubsonic (Navidrome and others), Jellyfin or Emby.
2. **Your mixes.** You can change this later.
   - **Just my music**: a player for your library, with a few mixes made from your songs' tags and what you play. Nothing
     more to set up.
   - **Smart**: mixes made from your listening, DJ mixes, song radios, one play history for all your
     devices and more. Needs Siansa Beats.
3. **Connect your servers.** Enter your server's address (for example `http://192.168.1.10:4533`), your user name and your
   password. **Test** tells you if something's wrong.
4. **Siansa Beats** (with Smart). Enter its address and tap **Add** to add this phone on its page. **Not now** skips it, and
   **I use AudioMuse-AI** sets that up instead.
5. **Use the moment** (with Smart). Choose what your mixes may go by, such as the weather or whether you're moving. See
   [Use the moment](ai.md#situation).
6. **Help fix problems.** Choose whether Siansa may tell its team when it crashes. Nothing is sent unless you pick
   **Send crashes**. See [Crashes](privacy-and-logs.md#crashes).
7. **Library sync.** Siansa copies the list of your music to the phone, so browsing and search are instant. Only the list is
   copied, not the music. A large library takes a few minutes the first time.

### Bring a backup back

**From Siansa Beats:** on the first page of the setup, pick **Siansa Beats backup**. Enter its address, tap **Add** (or type
its key), then **Show my backups**. Tap **Restore** beside the one you want and enter your backup password. Everything
comes back, your logins too. If the list isn't yours, enter your music server's user name under it.

**From a file:** set your server up first, then restore the file under **Settings › Backup**. A file holds no passwords,
so you may have to sign in again.

## Updating

Google Play and F-Droid update Siansa by themselves. After an update, **What's new** shows the biggest changes once. You
can find it again under **Settings › About**.

To update Siansa Beats, run `docker compose pull && docker compose up -d` in its folder. Keep the two up to date together:
when your Siansa Beats is too old for something, Siansa says so.

## Next

- [Servers, users and libraries](servers-and-users.md): several servers, or a login for each person.
- [Siansa Beats](siansa-beats.md): set up the smart parts.
- [Home and your library](home-and-mixes.md): find your way around.
