# Servers, users and libraries

## Server types

| Type | What works |
|---|---|
| **Navidrome** (OpenSubsonic) | Everything. Navidrome is what Siansa is tested on most. If your Navidrome has the AudioMuse-AI Navidrome plugin, "similar songs" and Song path can use Navidrome's own sonic similarity. |
| **Other OpenSubsonic servers** (Gonic, Airsonic, Ampache…) | Browsing, playback, playlists, favourites, scrobbling. Some extras depend on what the server supports (lyrics with timings, sonic similarity). |
| **Emby** | Browsing, playback, playlists, favourites, play history and "now playing" on Emby. The smart features come from Siansa Beats (or AudioMuse-AI). Without either, similar songs use Emby's Instant Mix. |
| **Jellyfin** (10.9 or later) | The same as Emby: browsing, playback, playlists, favourites, play history, "now playing" and lyrics (timed when Jellyfin has them). The smart features come from Siansa Beats (or AudioMuse-AI); without either, similar songs use Jellyfin's Instant Mix. |

Each type has its own colour in Siansa: OpenSubsonic yellow, Emby green and Jellyfin purple, and its own logo:
Jellyfin's and Emby's, and a yellow submarine for OpenSubsonic. The logo is beside each server in **Settings › Your
server**, on the types to pick from when you add a server, and on the first page of setup. The colour is on each server's
line in **Settings › Your server**, at the top of **Settings** beside your login, on the types to pick from when you
add a server, and on the first page of setup.

## Connecting

**Settings › Your server**, under **Servers**: open the server in use for its address, user name and password, with
**Test** and **Save**. The first time, Siansa asks for them when it starts.

- The address can include the port (`http://192.168.1.10:4533`) and a path if your server lives under one.
- **Server behind a login page?** If a reverse proxy asks for its own login before your server, tap **Add a proxy
  login** and enter that user name and password too. With Jellyfin this works up to Jellyfin 10.11: Jellyfin 12
  only takes its login in the same place the proxy's goes.
- **No password** (Emby and Jellyfin): if your account has none, leave the password empty. **Save** keeps the login once
  the server signs it in without one.
- **API key** (OpenSubsonic servers): if your server gives you an API key, enter it instead of the user name and
  password. Siansa uses it once the server says it takes API keys (the OpenSubsonic `apiKeyAuthentication`
  extension); every request then sends the key and no user name or password. **Test** and **Save** check the key:
  if your server doesn't take API keys, they say so, and you can clear the key and use your user name and password.
  With only a key, the user name fills itself in from the server. Changing a playlist's picture still needs the
  user name and password.
- **Quick Connect** (Jellyfin): sign in without typing your password. Enter the server's address, tap **Sign in with
  Quick Connect**, and Siansa shows a 6-digit code in a panel. In Jellyfin, on any device where you're signed in, open your
  profile, then **Quick Connect**, and enter the code. Siansa fills in your user name, and **Save** keeps the sign-in.
  Jellyfin gives this phone a sign-in of its own: no password is kept, and it lasts until it's removed in Jellyfin
  (the admin's Dashboard › Devices); Siansa then asks you to sign in again. Quick Connect must be switched on in
  Jellyfin (the admin's Dashboard › General); it is by default. **Sign out of Quick Connect** goes back to a user
  name and password.
- Passwords and API keys are stored encrypted with Android's keystore, and never written to the log or to backups.

## Several users

**Settings › Your server** holds every login on this phone, one card each. Each user has their own
library, play history and settings. A user can be on the same server or a different one, of either type.

- Open another user's card to change its server address, user name, password, proxy login, name and name in
  AudioMuse without switching to it; **Save** keeps the changes. **Switch to it** (Siansa restarts) saves them first.
- **Add a music server** for another login (on the same server or a different one): a **New server** card opens on
  the same page, with the server type (OpenSubsonic, Jellyfin or Emby), its address, user name, password and **Test**.
  Nothing is added until you tap **Save**, and the music keeps playing; **Cancel** or going back leaves nothing
  behind. Saved, it shows as another login: **Switch to it** there when you want to use it (Siansa restarts).
- **Name shown in Siansa**, in the card of the server in use, shows a name like "Home" instead of its address.
- **⋮** beside each server: **Remove…** takes that login off the phone with everything kept for it there: its library,
  downloads, phone-only playlists, likes, history and settings (Siansa asks first). Nothing changes on the server, and a
  login you add later starts empty. Songs you downloaded from it while its music showed next to yours go too, but a
  song your own login (or another one shown) can also play stays. Removing the server in use restarts Siansa with the next one;
  removing the only one restarts it in setup, to connect a server again. On another server's **⋮**, **Switch to it**
  does the same as the button in its card.
- **Name a server** with the pencil next to a user, for example "Home" or "Kids". That user then shows the name
  instead of the address ("max on Home"), here and in the source filter. The name is each user's own, so two
  logins on one server can be told apart, and it only changes what Siansa shows, nothing on the server. Leave the
  name empty to show the address again.

## Showing several users' music together

**Sources** in the menu at the top of Home opens the Sources sheet: a row per server, with a switch at the right that
shows or hides its music, a sync button beside it and its libraries under its name; **Sync all** is at the top. There you can:

- **Show other users' music next to yours**, for users on the **same server** as you (for example two logins on
  one Navidrome). Their albums, artists, songs and playlists appear in your library, and everything about their
  music (streaming, covers, lyrics, scrobbles) uses *their* login. Users on another server (another address, or
  Emby next to Navidrome) can't be shown together: switch to them in **Settings › Your server** instead.
  With Siansa Beats making Home's mixes, their mixes show on Home after yours, named as theirs, and what you play of
  their music counts as their listen in Siansa Beats ([Home and your mixes](home-and-mixes.md#mixes-from-siansa-beats)).
  Siansa recognises your server by its songs, so a user who reaches it at another address (a domain instead
  of an IP) still counts as the same server; while it checks, that user shows "Checking whether it's your server…".
- **Hide your own music** (its switch), to see only another user's.
- **Pick which libraries to show** (Navidrome's music folders, Emby's libraries).
- **Only downloaded music**: hides everything that isn't on the phone. Handy on a flight.
- **Sync** one server, or **Sync all** to sync every music library that's shown and Audiobookshelf at once. Each
  server shows how its sync is going on one small line under its name, with a tick once it's done. **Sync all**
  also checks the covers kept on the phone: one that was missing is fetched fresh, and one that changed on the
  server is replaced (see [Troubleshooting](troubleshooting.md#a-cover-is-missing-or-old)).

Every server set up in **Settings › Your server** is listed, Audiobookshelf too (with how many books and podcasts it
has after a sync). Audiobookshelf's books aren't hidden from here: Home's **Arrange** hides their rows.

Song radios, mixes, the dice and recently played only use what the filter shows.

**Playlists** follow the filter too: hiding your own music hides your own playlists. When you add songs to a
playlist, a playlist on your server only takes its own user's songs (Kids' playlists take Kids' songs), and a
playlist on this phone takes anyone's. Playlists that can't take the songs are greyed out.

**Scrobbling for other users**: in **Settings › Scrobbling › Users** you can turn a user off, so songs from their
library aren't sent anywhere while you listen as you.

## Playlists on your server

A playlist on your server opens straight away from the copy kept on the phone. While it's open, a turning cog at
the top shows Siansa asking your server whether it changed; new songs (for example from a playlist your server
rewrites every hour) show as soon as the answer comes. No library sync is needed.

**Songs already in a playlist.** When you add songs to a playlist, a red number beside each playlist says it has them
already: for one song, how many times it's there. Picking one of those asks first: **Add again** (**Add all** for
several songs) or, when some are new, **Add N new**. This works the same on Navidrome, Emby, Jellyfin and on playlists
kept on this phone. Another user's playlists aren't checked. Some servers (an older Jellyfin) keep each song only
once in a playlist; Siansa then says nothing was added again.

## Library sync

Siansa keeps a copy of each user's library list on the phone (**Settings › Your server**, in the card of the server
in use: **Library sync**):

- It checks for changes when the app starts. If your server hasn't scanned since the last sync, nothing is
  fetched again.
- **Sync now** runs a sync by hand.
- Every library on the server is kept on the phone, so turning one on or off is instant.
- Who is on which album is kept too, guests included, so an artist's page finds all their songs without searching
  through the library or asking your server.
- What your server says of each song besides its tags is kept as well: when it was added, liked and last played, how
  often, its stars and its file type. Lists sort by it, and **Liked songs** opens from the phone, newest liked first,
  also without a connection; your server is asked behind it for what you liked elsewhere.
- What your server said about artists (biography, similar artists, popular songs) and albums (the discs' names, the first
  year, every genre) is kept with it, and so are your playlists' songs. Pages show it at once and without a connection.
- An album that's in more than one library shows once for each, with the library's name.
- Duplicate albums from different libraries are merged.

## Tags

Siansa shows your music as your server reads its tags, so tag your files the way your server asks
(Navidrome's tagging guidelines, or Emby's music naming guide).

- **Album pictures on Emby and Jellyfin:** an album with no picture of its own (the art is in the song files, not
  in the album folder) shows its first song's picture, in lists as well as on its page. Siansa asks the server
  about such albums' songs once, a few at a time, so a library with many of them takes a moment longer to sync the
  first time.
- **Several artists on a song:** tag each one (Navidrome: `ARTISTS`; Emby: separate them with `; `). Every
  artist gets a page, and the song shows up there.
- **Several artists on an album:** tag each album artist (Navidrome: `ALBUMARTISTS`; Emby and Jellyfin: separate
  them with `; `). Tapping the artist on the album's page then offers each of them.
- **Compilations:** set the compilation tag (`COMPILATION=1`). An album by "Various Artists" (or "VA") counts as
  a compilation too, also on Emby, which has no such tag.
- **Song details** (⋮ › **Show details**) shows what the song's tags say, as far as your server passes them on:
  all its artists, album artist, composer, lyricist and other roles, genres, moods, release date, BPM, ISRC,
  explicit or clean, comment and MusicBrainz ID.
- **An album's page** shows its type and year under the artist ("Album · 2011"), with the year it first came out
  when this is a later release. At the foot of the page are its version (for example "Deluxe edition"), how many
  songs and how long, and its **genres** and **record labels** as tags: tap one for every album in your library with
  it. Navidrome has all of these; Emby has the genres and the label (its studio). The details need a connection:
  offline, the page shows what's on the phone. Labels are read during the library sync, so a label's page fills
  after the first sync on the new version.
