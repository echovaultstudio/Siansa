# Siansa on your TV

Siansa has its own app for Android TV and Google TV (a Google TV Streamer, a Chromecast with Google TV, an NVIDIA
SHIELD, or a TV with Google TV built in). It plays from your server on its own, without a phone casting to it.

It's an app of its own, **Siansa** on the TV's home screen. It doesn't replace the phone app or change anything on
your phone: install it on the TV, and both keep their own settings, library and sign-ins.

> The TV app is in open beta, so anyone can use it: it does most of what the phone app does, and it's still growing. Problems and ideas are very
> welcome: **Settings › Help › Report or suggest** on the TV sends one with its log.
> If the TV feels slow, its log says where: how long each screen took to show and to settle, and each press of the
> remote to show, with what held it up. Use the TV the way that felt slow for a minute, then send a report.

## Getting the TV app

The TV app is the same Siansa as on your phone, in the same places: your TV gets the TV app, your phone the phone app.

- **F-Droid:** install an F-Droid app on the TV (F-Droid itself, or one made for TVs), add Siansa's repository
  `https://siansa.app/fdroid/repo` as for the phone, and install Siansa. On a TV it installs the TV app, whose
  versions end in **-tv** (such as 1.11.0-tv).
- **Google Play:** the TV app is an open beta, with no group to join.
  [Join the beta](https://play.google.com/apps/testing/app.siansa) with your TV's Google account. Then open [Siansa on Google Play](https://play.google.com/store/apps/details?id=app.siansa)
  on a phone or computer, tap Install and pick your TV (searching on the TV may not find it during the beta).

## Signing in

The first time you open it, the TV shows a QR code. One scan sets up everything from your phone.

<p>
<img src="screenshots/tv-signin.png" alt="The TV's first screen: a QR code to scan with your phone" width="520">
<img src="screenshots/tv-setup.png" alt="Set up your TV on the phone: a switch for each server and each service" width="150">
<br><sub>The code on the TV, and what it opens on your phone</sub>
</p>

1. Scan the code with your phone's camera.
2. Tap **Open in Siansa**. **Set up your TV** opens on the phone, with everything switched off:
   - **Servers**: every server and user on your phone. Switch on those the TV should have, and tick the libraries
     it should show under each one.
   - **Services**: once a server is on, each one it has on your phone (AudioMuse-AI, the AI service, Audiobookshelf, Last.fm, ListenBrainz /
     Koito and Siansa Beats). Switch on those the TV should have.
3. Tap **Set up TV**. The TV signs in with your phone's server in use (or the first one picked), adds the others as
   its other users, with their logins and libraries, and syncs. Users shown together on your phone are shown
   together on the TV.
4. With **Siansa Beats** on, the phone adds the TV to Siansa Beats itself, with the phone's own key: nothing to open
   or check, and the TV connects with a key of its own within a few seconds (see [Scrobbling](#scrobbling)). This
   needs Siansa Beats 0.98 or newer and the phone added to it (Settings › Services › Siansa Beats › Add this phone).
   Otherwise Siansa Beats' **Add this TV** page opens on the phone: check it shows the same six digits as the TV,
   sign in if it asks, and tap **Add this TV**. The TV shows the digits full screen as soon as it's set up, until it's
   connected (**Hide** or Back closes them; they're under Settings › Siansa Beats too). Siansa Beats' own
   key never leaves the phone.

**Only go on if you just scanned the code on your own TV.** A web page or a message can open **Set up your TV** too. If
you didn't scan a code, tap **Cancel**: nothing is sent until you switch something on and tap **Set up TV**.

Only what's switched on leaves the phone, with its passwords and keys. The phone and the TV must be on the same home network: the phone only sends
to a TV at a home-network address, and the TV only takes it from one. It's sealed with a key that's only in the QR
code (AES-256-GCM), so nothing else on the network can read or change it. The TV answers sealed with the same key, so
the phone knows it's that TV. The code takes one setup; after ten tries that weren't sealed with its key it closes
and a new code shows. Services the TV already has and the phone doesn't send stay as they are.

To add a server later, use **Settings › Add a server or user** on the TV: scan the new code and switch on what you
want. A server the TV already has is brought up to date instead of added twice.

No Siansa on your phone, or the TV isn't on Wi-Fi or Ethernet? Pick **Type it in instead**, choose
your music server (OpenSubsonic, which is Navidrome too, Jellyfin or Emby), and enter its address, username and
password with the remote. An Emby or Jellyfin account without a password signs in with the password left empty.

To sign out, go to **Settings › Sign out** on the TV. Your phone stays signed in.

## Finding your way

<p>
<img src="screenshots/tv-home.png" alt="The TV app's Home: Siansa Beats' mixes with their covers, then your books" width="420">
<img src="screenshots/tv-now-playing.png" alt="Now playing on the TV, with the lyrics following the song" width="420">
<br><sub>Home and Now playing. Everything in the pictures is made up.</sub>
</p>

Everything works with the remote's arrows and the centre button; what the remote is on is lit or ringed in the accent colour, buttons on the settings pages included. The tabs along the top (Home, Library, Search,
Settings) always open that tab's own page, wherever you are. Left and right move along the row you're on, bringing in
what's off the screen, and stop at its ends; up and down change rows. In Settings, a row of choices or a slider
answers at once: left and right move along the choices (OK picks one) or move the slider.

- **Home**: one bar of pills at the top: Shuffle your library, Liked songs (opens the list) and **Sources**, then your notices, as on
  the phone (what needs you, what you're partway through, what's new; shown or hidden in Arrange Home). **Sources**
  opens the same page as the phone's Sources: **Sync all**, then each server or user with its sync button, a switch to
  show or hide their music (users on the same server can be shown together, as on the phone) and their libraries to
  tick. Its circle of arrows turns while a sync runs, and goes red if the sync failed. Then the rows of Home, by the phone's names for them: Shortcuts (what you
  played lately, albums included), For now, Made for you, More of you,
  Your listening (your top songs of the time chosen on the phone's card, to play, and your most played artists), On
  this day (a year ago today, last year this month, last month and last year, with the covers Siansa Beats 1.5 draws for them: OK plays one), Rediscover, Radios, Your
  playlists, Artist radios, Recently added, Your genres and Random picks, Your books and Your podcasts (with
  Audiobookshelf set up under Services: started ones first, then Up next in a series, then new ones; OK opens the
  book's page), with your cards among them, each a row of
  its own where you put it (its songs, each playing the card from there, its albums, your favourite artists, or the Siansa Beats mixes it
  picked; cards of books and podcasts are on the phone only). The TV's mixes are Siansa Beats' only: For now, Made for
  you and More of you are its mixes (OK opens one), and the users shown with you have rows of theirs ("Made for Kids"),
  as on the phone. Without Siansa Beats, those rows aren't there. Today's mix, your vibes and the phone's own mixes
  (Your sound, On repeat, Discover for you, Smooth run) are on the phone only. A radio starts playing straight away.
  The cards have the phone's colours: a card with its words beside the cover (**List**, **Shortcuts**) is in the colour of
  that cover, and one of Siansa Beats' mixes or lists has its name on its cover, in large letters, running into its colour.
- **Arrange Home** (Settings › Look): the order of Home's rows, your cards among them (OK on one, then **Move up** or
  **Move down**), which show, and each row's look: **Tiles** (covers in a row), **List** (cards with the details beside the cover),
  **Grid** (covers in a grid across the screen, its columns and rows yours; names show up to three columns) or
  **Shortcuts** (small cards in rows of three, 2 to 8 of them), Your listening and On this day too; its title shown or
  hidden, the lines under its covers, and its **Colour** (**As Home**, or one of its own). Above the rows, **Colour** is the
  colour of all of Home's cards: **None**, **From the cover**, **Glow** or **Aura**, with an **Intensity** slider (left and right move
  it), as [on the phone](home-and-mixes.md#the-colour-of-homes-cards). **Notices at the top** shows or hides the notices' pills. **Back to how it came** puts it all back. They're
  the same settings as the phone's Arrange Home, kept on the TV for each server or user. Coming back to
  Home, its rows are there at once, and brought up to date a moment later.
- **Library**: the shelves in a bar of pills at the top; albums, artists, playlists and genres as covers, six across, your liked songs, favourite albums and
  favourite artists, and **Your listening**: this month, last month, this year and this time last year, each opening
  its report, as on the phone. Time machine is on the phone only for now. Similar albums and the other pages with many albums
  (a genre, a label, Appears on) are six across too.
- **Albums, playlists and mixes**: the cover (a playlist's own cover from the server) and what it is at the top, with the artists, genre and label in
  plain words to open, then Play, Shuffle and Add to favourites in line under them (an album also has **Similar albums**,
  and a playlist **More like this playlist**, with Siansa Beats or AudioMuse-AI); down from them goes straight to the songs. The button at the end of each
  song has Play next, Add to queue, Add to playlist, Like, Start (or Stop) a mix, Similar songs, Go to album or
  artist, and Song details. **Similar songs** is a list of songs under a small band in the colour of the song's cover,
  with Play and Shuffle.
- **Your playlists** (as on the phone): **New playlist** at the top of the Library's playlists makes one on your
  server (songs go in with **Add to playlist** in their actions); on a playlist of yours, **Rename**, **Remove from
  this playlist** in a song's actions, and **Remove from Siansa** (it stays on your server). A playlist kept on the
  device itself can be **Sent to your server** or **Deleted**. Its picture is changed on the phone.
- **Artists**: their photo (looked up again, so one Navidrome found since your library was read shows instead of a
  placeholder), Play, Shuffle, Artist radio and Add to favourites, then a row for each kind of release (Albums, EPs,
  Singles, DJ-mixes…) and similar artists. There are no top songs on the TV, so the albums are one press down.
- **Search**: type with the on-screen keyboard or press the microphone button and say it. "Play … on Siansa" from
  Google TV's own search opens it too. With nothing typed, it shows your recent searches (the phone's, kept when you
  search or go into the results; **Clear** forgets them), then radios (with Siansa Beats or AudioMuse-AI) and your genres, as on the phone:
  with Siansa Beats, the genres it heard in your music (Home's Your genres and Library's genres too),
  otherwise your genre tags.
- Search is only search on the TV: Discover (artists you may like, new releases, what's missing) is on the phone
  only.
- **The book player**: an audiobook or a podcast episode, as the phone's book player plays it (Audiobookshelf keeps
  your place). Like Now playing, no buttons: **OK** plays and pauses, **left** and **right** jump back and forward by
  the book skips (Settings › Playback › Books), holding them winds, and **▼** has the previous and next chapter, the
  speed, a bookmark, the book's page and Stop. The Now playing chip opens it while a book plays. There's no sleep
  timer on the TV.
- **Now playing**: as simple as Siansa's Chromecast screen: the cover, the song, its artist and album, a line saying
  whether it's liked, whether shuffle is on and what plays next, a thin line for the time, over the cover blurred as on the phone, and Siansa's logo in the corner (while a DJ mix plays, its half circles turn
  round the bars like a record). Under the time line, a short
  guide to the remote's keys on one line. There are no buttons: **OK**
  plays and pauses (paused, the cover darkens under a pause sign), **left** and **right** go to the previous and next
  song (hold them to wind back or forward through the song, faster the longer you hold; it plays from there when you
  let go), and **down** opens the menu: Like, Shuffle and Repeat (each saying how it's set), Lyrics, Up next, Start a mix
  (Stop the mix while one plays), Go to the artist, Go to the album, Song path (with Siansa Beats or AudioMuse-AI), Add to playlist,
  Similar songs and Song details. Lyrics and Up next open on the right: press right to move into them (up and down
  scroll the lyrics; OK on a song in Up next plays from it) and Back to close them. In Up next, songs Siansa added on its
  own (a radio, Keep playing) have a star, as in the phone's queue; synced lyrics follow the song. With the lyrics
  open, they sit in a soft dark box, and the remote's guide and Siansa's logo step aside. Covers don't move on the TV:
  it shows animated covers as stills, to save what the TV has. The **Now playing** chip at the top of the pages takes you here; its wave moves while the
  music plays. The TV app has no sleep timer: the TV's own sleep setting turns everything off.
- **Typing**: text fields are the TV's own, in the page: move to one (its border lights up) and press OK for the
  keyboard (in Search it comes up as soon as you open it). Type with the remote, say it with the microphone button, or
  type or paste on your phone with the Google TV app's keyboard. What you type shows straight away; Done (or Search)
  finishes.
- **Skipping within a song**: rewind and fast forward on the remote go back and forward 10 seconds anywhere in the
  app.

## Siansa Beats or AudioMuse-AI

With Siansa Beats or AudioMuse-AI set up (on the phone or under **Settings › Connections** on the TV), the TV has what it adds on
the phone:

- **Your sound** and **Discover for you** among Your mixes on Home, made when you pick them.
- **Radios** on Home: sound radios that play straight away.
- **Similar songs** in a song's actions, and **Start a mix** with DJ blends. A DJ mix is offered only when Siansa Beats
  answers with the songs' sound, as on the phone; otherwise its choice is greyed out with the reason, and Steady still plays.
- **Songs that sound like…** in Search: type or say a few words ("rainy sunday morning").
- **Your Sound** in the Library: how your library sounds, as on the phone.
- **Song path** in Now playing and in a song's actions: from that song to another, through songs that sound in between.
- **More like this playlist** on a playlist's page: songs that blend the sound of its songs.
- Loudness and fade shapes from Siansa Beats (or the Siansa plugin on AudioMuse-AI) for crossfades and levelling, as on the phone.

## Scrobbling

The TV sends what you play to your server, and to Siansa Beats, Last.fm or ListenBrainz / Koito once they're set up
under **Settings › Scrobbling** (each server or user on the TV has its own).

- **Siansa Beats, from the sign-in code**: switch on Siansa Beats in **Set up your TV** on the phone (see
  [Signing in](#signing-in)), and the phone adds the TV (or, with an older Siansa Beats, opens its Add this TV page). While the TV waits for its key, **Settings ›
  Siansa Beats** says so, with the six digits to check.
- **Siansa Beats, from its own QR code** (to add it again, or to a TV that was typed in): **Settings › Siansa Beats**
  (or **Siansa Beats on this TV** under Scrobbling) shows a code. Scan it with your phone on the same home network: Siansa Beats' own page opens (sign in if it asks),
  and **Add this TV** gives the TV a key of its own, which the TV picks up, encrypted, within a few seconds. Nothing
  is typed on the TV. Siansa Beats
  lists each TV under Setup › Access, where you can remove it. Check that Siansa Beats' page shows the same six-digit number as the TV under the code before you tap Add.
  Nothing secret crosses your network: the code holds only the TV's public key, and the key Siansa Beats gives is
  encrypted to it, so only the TV can open it. It needs Siansa Beats 0.97 or newer, and its address on
  the TV: a TV signed in from your phone has it; otherwise the page asks for it once. A TV is added only from your
  home network. The same page has a switch for each thing Siansa Beats does on the TV, as on the phone's Siansa Beats
  card: scrobbling and history, loudness and smooth fades, DJ blends, genres by sound, similar music and sound
  search, and mixes on Home.
- **Last.fm** and **ListenBrainz / Koito**: their boxes, filled in with the remote or a phone's keyboard, as on the
  phone.

## Settings

The TV keeps its settings few, so they're quick to get around with the remote. Each is the same page as on the phone, by
the same name:

- **Servers and users**: every server and user on the TV; pick one to switch (Siansa starts again as them). **Add a
  server or user** shows the code again: scan it with your phone and switch on the servers to add. Each keeps its own
  library and settings.
  **Sources**: whose music shows on the TV and which of their libraries, and syncing them, as Home's Sources pill
  and the phone's Sources. **Your
  server** (its address and login) and **Services** (AudioMuse, Last.fm, ListenBrainz, Audiobookshelf and more).
- **Siansa Beats**, a card of its own: the TV added from a code for your phone, its address, and a switch for each
  thing it does here (see [Scrobbling](#scrobbling)). It isn't among Services on the TV.
- **Audio**: **Library sync**; **Playback**: [Audio passthrough](#audio-passthrough), crossfades, DJ blends,
  levelling, the equaliser and keep playing; and **Scrobbling** (see [Scrobbling](#scrobbling)).
- **Look**: **Home**: Notices at the top on or off, Arrange Home (see Home above), and at the foot of the page the
  kinds of notice; and **Cover size**: one size for every cover and card in Home's rows, the Library, Search and an
  artist's releases, from Smallest (8 across the screen) to Largest (4 across). Medium (6 across) is what the TV starts
  with. A row with only a few covers shows them at that size and leaves the rest of the row empty; a grid from
  Arrange Home has at most as many columns as fit across.
- **Support**: **Help** (the phone's page: **Report or suggest**, debug logs, full requests and the log), What's new and
  About. **Show the log** is the TV's own page:
  **Clear the log**, **Everything** or **Problems**, and **Refresh** in one row, and the log below, newest first, a
  block of lines for each press down. There's nothing to copy or save on a TV: the log goes with a report.
- **This TV**: **Storage** (streaming quality),
  **Open Now playing when a song starts** (on from the start; picking a song, an album or a radio goes straight to the
  player) and **Sign out** of the server on the TV (your phone stays signed in).

Downloads, backups and the sleep timer are left off the TV, as it doesn't need them; mobile data, Android Auto, the
mini player and the nav bar don't exist on a TV; making cards and your own notices are on the phone. Mixes, Discovery
and Theme are set on the phone too: what's set for them on the TV stays as it is, and the TV is always dark.
All of them are on the phone only, and so are their settings: the TV's pages leave out what it can't use (the Time Machine's option, the mobile-data quality).

## What it keeps on the TV

The TV app plays from your server at home, so it keeps little on the TV, and nothing needs setting:

- up to 512 MB of songs it has played, so they start at once the next time;
- up to 200 MB of covers;
- up to 300 MB of animated covers kept from before: the TV no longer plays them, so this only goes down.

That's about 1 GB together. Siansa also leaves 1 GB of the TV's storage free: on a TV with less room it keeps less of
each, animated covers first. Each time the app starts it removes what was played longest ago until it's within these
sizes, and the log's first lines say what it keeps (`Storage: …`). The list of your library and the debug logs come
on top.

Siansa TV and Siansa TV Dev are two apps, and each keeps its own. To give the room back at once, remove the one you
don't use, or clear its cache in the TV's own **Settings › Apps**.

## Reporting a problem

Debug logs are on in the TV app from the start, so when something goes wrong the log already has it. Make the problem
happen a few times, then go to **Settings › Help › Report or suggest**, pick **Bug**, say what happened and what you expected, and send it.
The log goes with the report, the same way as from the phone, and the report says it came from the TV app. A feature
request or feedback goes from the same page, without a log. What you write is posted on the [Siansa forum](https://forum.siansa.app), see
[Reporting problems](privacy-and-logs.md#report-a-problem). Nothing
leaves the TV unless you send a report, and you can turn debug logs off under **Settings › Debug logs**.

## Audio passthrough

With an AV receiver or soundbar on the TV's HDMI (eARC or ARC), Siansa can send Dolby and DTS music to it unchanged,
so the receiver decodes it: Dolby Atmos (E-AC-3 JOC), Dolby Digital Plus, Dolby Digital, Dolby TrueHD, DTS and DTS-HD.

It's on from the start (**Settings › Playback › Audio passthrough › Dolby and DTS formats**), and only does something when the TV
says the receiver takes the format. The page lists the formats your receiver takes; if it lists none, check the
receiver is on and connected over HDMI. Without a receiver that takes them, Dolby and DTS songs are decoded on the TV
and play in stereo, with the centre and surround channels folded in.

- Only those songs go to the receiver as they are. All other music plays as usual.
- Those songs play without crossfades, DJ blends, levelling, the equaliser or Siansa's volume: the receiver decides
  how they sound. Use the receiver's volume.
- Dolby Atmos songs often play quieter than FLACs or the TV's own sound at the same volume, because the receiver turns
  them down to the level they're marked with. **Settings › Playback › Audio passthrough** has them played
  3 to 12 dB louder: Siansa marks them nearer the receiver's full level on their way, without changing the sound. A
  song can't go past full level, so one already marked near it gets less. It works for Dolby Atmos and Dolby Digital
  Plus, not for Dolby TrueHD, DTS or plain Dolby Digital. If a song doesn't seem louder, send a report after playing
  it (Settings › Help › Report or suggest): the log says for every Dolby song how much louder it was sent, or why not.
- Songs in the same format play one after another without a gap, a DJ mix or a live album included: the output to the
  receiver stays open from one song to the next. A file that says it's longer than it is (some DJ mixes do) plays to
  its real last frame, read from the file's own audio, so the next one still follows straight on. Most Atmos files
  start with a short priming frame; it goes to the receiver with the rest of the song, as Kodi sends it, so the output
  doesn't stop for it.
- They always stream as the original file, whatever the streaming quality under **Storage** says, since a converted song can't go to the
  receiver.

Your server must send these files untouched. Navidrome does, unless a transcoding rule of its own applies to them.
Siansa plays Dolby and DTS songs in `.m4a`, `.mp4`, `.mka`, `.mkv`, `.eac3` and `.ac3` files, and always streams
those as the original file while passthrough is on. An `.m4a` or `.mp4` with Dolby audio is known as one once it has
played, and from then on it doesn't blend with the songs around it.

If sending a song to the receiver fails, Siansa plays it decoded on the TV instead, and keeps doing that until it's
opened again. The passthrough page then says so; a report sent then has the reason in its log.

Passthrough is only for the TV app. Phones and casting to a Chromecast decode as before.

## Casting from your phone

Casting to the TV from the phone still works as before, with or without the TV app installed.
