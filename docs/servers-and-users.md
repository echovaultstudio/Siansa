# Servers, users and libraries

## Server types

| Server | What works |
|---|---|
| **Navidrome** | Everything. It's the server Siansa is tested on most. |
| **Other OpenSubsonic servers** (Gonic, Airsonic, Ampache…) | Browsing, playing, playlists, favourites and scrobbling. Extras such as timed lyrics depend on the server. |
| **Jellyfin** (10.9 or later) and **Emby** | Browsing, playing, playlists, favourites, play history and lyrics. There are no star ratings, as these servers don't keep them. |

The smart parts, such as mixes, song radios and your listening history, come from [Siansa Beats](siansa-beats.md) and work with all of
them. Without it, similar songs are the ones your server suggests.

## Connecting

Go to **Settings › Your server** and open the server in use. Enter its address, user name and password, then **Test** and
**Save**. The address can have a port and a path, such as `http://192.168.1.10:4533`.

- **A proxy with its own login:** tap **Add a proxy login** and enter that login too. This doesn't work with Jellyfin 12,
  which needs the same place for its own login.
- **No password** (Emby and Jellyfin): leave the password empty.
- **An API key** (OpenSubsonic): enter it instead of the user name and password, if your server supports keys. Changing a
  playlist's picture still needs the user name and password.
- **Quick Connect** (Jellyfin): enter the address and tap **Sign in with Quick Connect**. Siansa shows a 6-digit code. In
  Jellyfin, on a device where you're signed in, open your profile, then **Quick Connect**, and enter it. Then tap **Save**
  in Siansa.

Passwords and keys are stored encrypted on your phone. They're never in the log or in a backup file.

## Several users

You can add several logins, on the same server or on different ones. Each has its own library, history and settings.

- **Add a music server** adds another login. Nothing is added until you tap **Save**.
- **Switch to it** changes to another login. Siansa restarts.
- **Name shown in Siansa** gives a server a name such as "Home" or "Kids" instead of its address.
- **⋮ › Remove…** takes a login off the phone, with its downloads, history and settings. Nothing changes on the server.

## Showing several users' music together

Tap the round button at the top of Home, then **Sources**. There you can:

- **Show other users' music next to yours**, when they're on the same server as you. Their songs play with their login, and
  with Siansa Beats their mixes come on Home too, with their name. Users on another server can't be shown together: switch
  to them instead.
- **Hide your own music**, to see only another user's.
- **Pick libraries** to show or hide.
- Turn on **Only downloaded music**, which hides everything that isn't on the phone. Handy on a flight.
- **Sync all**, or sync one server.

Mixes, radios, playlists and the dice only use what's shown here. A playlist on your server only takes songs from its own
user, while a playlist kept on this phone takes anyone's.

To stop another user's songs from being scrobbled while you listen, switch them off under **Settings › Scrobbling**.

## Playlists on your server

A playlist opens at once from the copy on your phone, while Siansa checks the server for changes.

When you add songs to a playlist, a red number beside it says how many of them it already has. Siansa asks before adding
them again. Some servers, such as an older Jellyfin, keep each song only once.

## Library sync

Siansa keeps a copy of your library's list on the phone: songs, albums, artists, favourites and playlists. That's why
pages open at once, also without a connection.

It checks for changes when the app starts. To sync by hand, press and hold the round button at the top of Home, or use
**Sync now** under **Settings › Your server › Library sync**.

An album that's in more than one library shows once for each. Duplicate copies of an album are merged.

## Tags

Siansa shows your music as your server reads its tags, so tag your files the way your server asks. A few that matter:

- **Several artists on a song:** tag each one (Navidrome: `ARTISTS`; Emby: separate them with `; `). Each gets a page.
- **Several artists on an album:** tag each album artist (Navidrome: `ALBUMARTISTS`; Emby and Jellyfin: `; `).
- **Compilations:** set `COMPILATION=1`. An album by "Various Artists" counts as one too.

**⋮ › Show details** on a song shows what its tags say. At the foot of an album's page are its version, genres and record
labels: tap one to see every album with it.
