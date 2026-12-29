# Changelog

Every version of Siansa, newest first. Each section is also shown as the notes on its GitHub release.
Changes add a note in `changelog.d/` instead of editing this file; the release adds the section here.

## 2.1.0 — 2026-12-29

### Fixed
- **An audiobook could stay on "Downloading" until Siansa was restarted.** It happened when you left the book's page right after tapping Download. The book now downloads to the end, also when you leave its page.
- **Downloading two audiobooks at once could mix them up.** The first book's page went back to showing Download while it was still coming, and tapping it again could damage the book. Each book now shows its own progress.
- **A finished audiobook download could put you back to where you were when it began.** Your place now stays as it is.
- **Audiobooks and podcasts carry on from the newest place.** After you listened on another device, Continue could start
  from where this phone had left off and save that older place on Audiobookshelf, for every device. It now starts where you
  were last, also when you press Play on a book that was paused here.
- **Downloaded audiobooks play without a connection.** In airplane mode or away from home, a downloaded book couldn't be opened or started. It now plays from where you were, and the place you get to is sent to Audiobookshelf once it can be reached again. For books you've already downloaded, open Siansa once at home first.
- **A backup file made by someone else could get your passwords.** Restoring a file kept the passwords on your phone but
  took the server addresses from the file, so they could be sent to a server you didn't choose. Now a password stays only
  where the backup has the same address as your phone; with another one, Siansa asks you to sign in again. AudioMuse-AI
  stays as it's set up on your phone. Your own older backups restore as before.
- **Many Siansa Beats mixes had a grey card.** A mix with a group of artists took its colour from the photo in the middle
  alone, so a black and white or pale photo made the card grey, whatever its Colour was set to. It now takes the colour of
  an artist beside it instead. The card is grey only when all three photos are without colour.
- **Where you're heading ignored Colour: None.** On Home it's now a plain box when its row or Home is set to None.
- **A book's page that can't be loaded says why, where you can read it.** The message was hidden behind the clock at the top of the screen, and showed the server's address instead of saying that Audiobookshelf can't be reached.
- **Tapping Add twice on a new card could stop Siansa each time it opened.** The card was saved twice and Home couldn't show both. A second tap now does nothing, and a phone that already has a card twice opens again.
- **An audiobook's download ring stood still until a whole file was there.** For a book that is one big file that meant nothing moved until the end. The ring now follows how much of the book has come.
- **Downloads that failed were tried again without a pause, which drained the battery.** When your server can't be reached or your phone is full, Siansa now waits a minute, then longer each time, up to an hour, and carries on soon after your server answers again. One song your server can't send no longer holds up the others, and the Downloads page says when your phone couldn't save a song.
- **Paused downloads could start again by themselves.** They now stay paused until you tap Resume, download something else or open Siansa afresh.
- **Some colourful covers had a grey page.** A dark or dull cover with a bright second colour (dark teal with yellow, say)
  was taken for a black and white one, so its page, mini player, now playing and card were grey. They now have the
  cover's colour. Black and white covers stay grey.
- **A cover that couldn't load stayed blank until you refreshed.** Siansa now asks for it again by itself while it's on the screen: after a few seconds, then less often.
- **A genre stopped after its first 30 songs.** It now adds more as the queue comes to its end, for as long as you listen.
- **Play on a headset could crash Siansa.** With Siansa closed and your server out of reach, pressing play on
  headphones or in a car could close the app a few seconds later. It now waits for the server. With nothing to carry on
  with, the press does nothing.
- **Your location stays out of the log.** When the weather couldn't be fetched, the log kept the rounded location Siansa
  had asked for. It's now left out.
- **On this day showed pictures with Pictures set to Colour alone.** Where Siansa Beats makes the row, Colour alone
  and Artists now replace the covers it drew, as they do when the phone makes it. Colour alone always has a colour: its
  Colour has no None, which would leave the cards empty.
- **A carousel showed one cover with Pictures set to Mosaic.** A mix in a carousel now has its four covers.
- **Artist radios lost their names in a grid with Names on the picture.** A round photo keeps its name under it.
- **Shortcuts' Colour could be greyed out** though the shortcuts without a cover take it.
- **A row's cog no longer offers choices that change nothing**: Descriptions for radios and genres, With or
  without Play where a tap plays, Names for a row of round photos, and the colour Glow where a cover fills
  its card with the name on it, which looked the same as From the cover.
- **Home could stop when a row held the same album or artist twice.** Rediscover could list an album by two artists twice, and Your listening on the TV an artist spelled two ways. Each now shows once.
- **"Siansa … is out" could open Google Play with nothing to update.** It showed before Google Play had the new version. The notice is gone from Home: Google Play and F-Droid update Siansa by themselves. (#1945)
- **Glow looked like From the cover on wide cards.** On this day's wide cards now show their glow. (#1951)
- **The Corners slider now reaches every corner.** Design Lab › Shapes and surfaces › Corners moved some cards and
  covers and left others as they were: Shortcuts, the pictures of tiles and grids, badges, small buttons and menus.
  They all follow it now. Pills, the search bars and sheets keep their shape. (#1959)
- **Flow's old name is gone.** Settings, a mix's description and the docs now say Create a Vibe, as the Portal does. Searching Settings for "flow" still finds its moods.
- **A security update for a library inside Siansa.** Guava, which the player is built on, is at a release without a known fault (GHSA-xxph-c9ww-hj94). (#1994)
- **An album's buttons no longer have an empty place beside Play.** With no sound service there's no Find similar
  albums, and its place was empty. Add to queue stands there now, and Play stays in the middle.
- **A genre's Play follows the Play button's style.** With Glass chosen in the Design Lab, a genre's page still had a
  solid Play. It's glass there too now, in the genre's colour.
- **Settings rows no longer cut a sliver off a line's first letter.** In rows that open a page, a description's line
  that began with an I or an A could lose its left edge.
- **The right name for who finds your songs.** Messages, mix lines and the log said AudioMuse-AI even when Siansa
  Beats had answered. They now name the one that answered. When nobody can, the reason is said as it is: nothing set
  up, a service switched off, Siansa Beats without your songs' sound yet or too old for it, or both asked and both
  failing. An AudioMuse-AI you switched off is no longer asked when Siansa Beats can't answer.
- **Downloads could drop songs without a word.** When your server refused a song for a moment, after a password change or when it was busy, the song left the list for good. It now stays and is tried again, and only a song your server no longer has is taken off. A Wi-Fi sign-in page is no longer saved as a song.
- **A podcast's Play could start the newest episode instead of the one you were in.** It now carries on with the episode you played last.
- **Next on the last song started the album again on a speaker, or the song again on a TV.** It now does nothing there, as on your phone.
- **Two quick taps on Back could leave an empty screen.**
- **Open the issue closed Siansa on a phone without a browser.**
- **Your Last.fm key in backup files.** A backup file you save no longer has your Last.fm API key in it. One you saved
  earlier may still have it, so keep that file private or save a new one. Earlier backups restore as before.
- **Mixes in Your Library had the wrong covers.** Each showed one album from the mix. It now has the same cover as the
  mix's own page, also when you open the mix from Your Library first.
- **Weather and movement in your mixes.** With Weather or Movement on but not allowed by Android, as after bringing back a
  backup, mixes went without them and nothing said so. Use the moment now says it, with a button to allow it.
- **The queue no longer moves songs by itself.** After a few swipes to play next on the last song of a short queue, its songs kept moving each other to the front, over and over, with nobody touching them.
- **Your server's login stays inside Siansa.** Other apps on the phone could read the address of the song that's
  playing and of its cover, and those addresses hold your login for the music server (for a book, your Audiobookshelf
  key). They now get an address of Siansa's own for the cover, and none for the song.
- **Radios in Shortcuts were grey with Colour set to None.** The square with the radio's icon now keeps the radio's own
  colours, as a cover does; the rest of the shortcut stays plain. Turn on **Black and white** for Shortcuts with no colour at all.
- **Rediscover showed an album twice** when the server keeps a few of its songs as an album of their own. It's there once now, as the full album.
- **Arranging Home scrolled too fast on some phones.** Holding a row near the top or bottom edge now scrolls the list
  at the same speed on every screen, also on fast ones (90 or 120 Hz).
- **Less needless work.** With logging off, Siansa no longer wakes for every frame of the screen.
- **Removing a song from a playlist could take out a different one.** Removing two songs quickly after each other, or one
  while the playlist was still loading again, could remove the song next to the one you picked. It's always the one you
  picked now, on the phone and on the TV.
- **A removed login left its files on the phone.** Removing a server in Settings › Connections now takes everything kept
  for it: downloads, phone-only playlists, likes, ratings, searches and the rest, which also gives back their space. A
  login added later starts empty instead of finding them. What logins you removed earlier left behind is cleared too.
  Songs you downloaded while its music showed next to yours go as well, unless your own login has them too.
- **Saving a mistyped address closed Siansa.** In Settings › Your server and Settings › Services, an address with a space
  in it or a port that isn't a number now shows what's wrong on the page, and nothing is saved until it's right.
- **Emby and Jellyfin accounts without a password can sign in.** Leave the password empty and tap Save. Before, Test said
  it was connected, but Save did nothing.
- **Setting up your first server says what's missing.** With the address, username or password left out, Save now tells
  you which one instead of doing nothing.
- **The next songs are on your phone in time.** Load ahead often didn't finish the next song, or start on the ones after it, so the music could stop soon after your connection dropped.
- **The music comes back after a gap.** When the connection drops in the middle of a song, Siansa now waits for it and
  carries on from the same spot, for up to ten minutes. When it can't reach your server it tells you within seconds.
- **Messages show over Now playing.** With Now playing or the book player open, Siansa's messages were hidden behind it.
- **The seek bar and the sound stay together without a connection.** After moving the seek bar while your server was out
  of reach, an earlier part of the song could play at the new spot.
- **One broken song no longer stops the queue.** A song that can't be played is passed over, and Siansa says which one.
  After three in a row the music stops.
- **A link on a web page could get your logins with one tap.** It could open Set up your TV with every server and service
  switched on. Now everything starts switched off, and you switch on what your TV should get. The page also says where it
  goes, and to cancel if you didn't just scan your TV's code.
- **Typing your login on the TV works with Jellyfin and Emby too.** **Type it in instead** now asks which music server you
  have, and takes an Emby or Jellyfin account without a password. Before, it only worked with Navidrome and other
  Subsonic servers.
- **Home when your vibes are off.** Home showed a red error with a Try again that couldn't help, for example after
  restoring a backup made with the vibes off. It now says which vibe is off, and Turn on switches it on and makes
  Today's mix.
- **Titles with text running through them.** On Today's mix and vibes, Downloads, Add music and What's new, the page
  no longer scrolls behind its title.

### Added
- **Covers and artist photos in black and white.** Every row of Home has a **Black and white** switch under its cog in
  Arrange Home (**Cards**). The cards keep their colour; with the row's **Colour** on **None** too, no colour of the cover
  is left. Off until you turn it on.
- **See what's downloading, and how fast.** The new page Settings › Storage › Downloading now shows every song and audiobook on its way with how much is here and its speed, the speed of all of them together, and what's still waiting.
- **Downloaded audiobooks are listed with your downloads.** Settings › Storage › Your downloads shows each one with its size, and you can remove it there. Remove all downloads now removes audiobooks too.
- **Five more card types: Browse, Strip, Centre, Lead and Plain.** In a row's cog on Arrange Home. Browse, Strip, Centre
  and Lead are Material Design's carousels: Centre is one large picture with the ones beside it peeking in at its sides,
  and a swipe brings the next one to the middle. Lead is one large picture from the page's edge with a small one after
  it. Plain is a card with the cover on top. They have the choices the other types have: Pictures, Names on the picture
  or under it, Descriptions and Colour. With Colour None, the carousels' pictures fade out into the page under their
  names. (#1953, #1980, #2010)
- **Colour: None.** In Arrange Home, and in each row's cog, a card can now have no colour from its cover. Shortcuts become
  boxes like every other box in the app, glass or solid as the Design Lab's Surfaces says, and come that way. A card with its name on its picture has no box: the picture
  fades out into the page under its name. For a grid of covers that fade out at the bottom, set a row's Names to On
  the picture and its Colour to None. (#1955)
- **Shortcuts with a small picture.** A new layout for Shortcuts, Two a row, small picture: the cover small on its
  tile, with room round it. (#1955)
- **Ready-made cards for a player without Siansa Beats or AudioMuse-AI.** A new setup that picks Just my music starts with Rediscover (albums you played a lot, but not lately), Recently added and the one or two decades your library has most of, on Home once the first sync is done. Anyone else without a sound service can add them in one tap: Settings › Mixes › Add ready-made cards. They are cards like any other: rename, move or remove them under Your cards.
- **Siansa Beats' mixes fit the moment.** With Weather, Movement or Light switched on under Use the moment, the app tells Siansa Beats the weather in a word, whether you're sitting, walking or running and whether the room is dark or bright. Its mixes of now then lead with what fits and pick their songs by it: brighter on a sunny morning, calmer in a dark room, livelier on a run. Needs Siansa Beats 1.7. Nothing about where you are is sent.
- **A colour for the chosen tab's name.** Settings › Navigation has **Chosen tab's name** for the bar you use:
  **Theme**, **Accent** or **Plain**. The Classic bar comes with Theme, the Floating bar with Accent.
- **Pin anything to Home as its own card.** The + of a playlist, album, artist, mix, radio, genre or Liked songs now has
  **Pin as a card** next to **Add to Shortcuts** (which was Pin to Home). A pinned card is a row of its own with Play,
  always up to date with its page, and you can move it, rename it, change its look or take it off (**×**) under Arrange Home. Books, Favourite albums and
  Favourite artists have both under the pin at the top of their page, and **Create a card** has **Something from your
  library**.
- **Send crashes.** Say yes at the end of the setup, or turn it on in Settings › Help, and the Siansa team is told what broke when Siansa crashes or freezes, or
  when a song, sync or download fails. It's off unless you turn it on, and never sends your name, your music or your server's
  address.
- **See what became of your reports.** Settings › Help › **Your reports** lists what you sent from this phone and whether
  it's taken up, fixed (and in which version) or not planned. When something you reported is done, a notice on Home says so.
  You can add your name to a report, or delete everything you sent.

### Changed
- **Design Lab** is now spelled with a capital L, in Settings and wherever Siansa names it.
- **Three songs download at once.** That helps most when your server is far away. While music plays they still come one at a time, so the music doesn't stop.
- **Play on a genre's page plays its songs in order.** The first 30, then the next 30 each time the queue comes to its end. **Shuffle** is in the page's **+**.
- **Mood is no longer one of Home's colours.** Where Mood was Home's colour, Home has From the cover; a row or a card
  that had it follows Home's colour again. (#1951)
- **Settings › Mixes shows only what works.** Without Siansa Beats or AudioMuse-AI it says what Siansa makes from your tags and plays, and has a row to set Siansa Beats up. Today's mix and vibes, Smooth run, Radio wandering and Wind down show once one of them is set up, since they pick songs by how they sound. The AI's page says it does nothing before then.
- **The Floating bar's tabs move as the Classic bar's do.** On a change of tab the pill grows from its middle on the tab
  you chose and shrinks away on the one you left, and the icons and names change colour with it, instead of jumping.
  A tap no longer flashes a grey box behind the tab.
- **Mixes settings, sorted by who makes the mixes.** Settings › Mixes › Home's mixes shows one panel: Siansa Beats' (Mix
  settings, Use the moment, Today's mix and vibes) or this phone's (Today's mix and vibes, Use the moment, Smooth run).
  **Use the moment** is now a page of its own with one set of switches for both, and says what Siansa Beats does with
  each. Change Weather, Movement or Light and Siansa Beats' mixes of now are asked for again as you leave the page.
- **Mix settings: How often.** How often Siansa Beats makes new mixes has its own line under For all mixes (it was at
  the bottom under More): at most every so many hours, and only when you're back to listening after a break.
- **Siansa Beats makes Today's mix too.** With Siansa Beats 1.8 or newer making Home's mixes, it picks Today's mix from
  what you play at this time of day, your Mix settings and the moment. Your vibes aren't needed for it any more: they're
  hidden while Siansa Beats makes the mix, and back as you left them when this phone does. Refresh brings other songs than
  the mix before, and with Siansa Beats 1.8.2 a name for how they sound.
- **This phone means without Siansa Beats.** With Home's mixes set to This phone, your phone makes what it can by itself,
  from your songs' genres and what you play: Today's mix, On repeat and the genre radios. Mixes that go by how songs sound
  are hidden then.
- **Today's mix without Siansa Beats or AudioMuse-AI.** It used to be hidden; now your phone makes one from your songs'
  genres, what you play at that hour and the moment.
- **Material Design's newer pieces (Material 3 1.4).** The few parts of Siansa that are Material's own look a little different: in the Classic bar the chosen tab's pill is narrower and its name takes a colour of the theme, the words on outlined buttons (Cancel, Create a card) are a quiet grey, and sliders sit a few pixels differently. Siansa's own pills, switches, pick bars and cards are as they were.
- **A new start for new installs.** Siansa now begins dark, with grey boxes, solid surfaces, rounder corners, the Floating bar and a shorter Home. Songs are evened out to a louder level and blend into each other, and more like the last one follows when the queue ends. If you already use Siansa, nothing changes for you.
- **Reset goes back to what your phone started with**, on Home and in the Design Lab.
- **"Only downloaded music" hides everything that isn't on your phone.** Home, Your Library, Search, the Portal and
  Android Auto now narrow mixes, On this day, your cards, shortcuts and playlists to their downloaded songs, and leave
  out any that have none. Audiobooks are the downloaded ones, and radio stations, podcast feeds and radios by mood are
  hidden, as they need a connection. Everything is back when you switch it off.
- **The "Only downloaded" pill is in Home's top row.** It takes the place of the notices while only downloaded music
  shows, so nothing on Home moves down for it, and no empty gap stays behind when you switch it off.
- **Take anything you pinned off Home in Arrange Home.** Your own cards and the rows pinned on the Portal (such as Your sides or On this day) have an **×** now. It asks first, and a row from the Portal can be pinned there again.
- **Forgotten favourites and your times** is called **Forgotten favourites** now, on the Portal and on Home.
- **A playlist's options are in its +.** Rename, the picture, More like this playlist and Remove from Siansa moved there from the three dots at the top.
- **Portal › Your Sound looks as Home does.** Its cards take Home's Colour and Intensity, and its rows are spaced as Home's are: the same gap between cards, from the page's edge, and the gap between parts you set with Spacing in Arrange Home. Your sides keep their own colours.
- **A clearer first setup.** After picking your server you choose **Just my music** or **Smart**. Smart connects Siansa Beats on a page of its own once your server is in, then offers Use the moment and AI names for your mixes. Nothing is offered that can't work with what you picked.
- **Save checks your server login** at setup: a mistyped address or password is said on the page, in place of a sync that fails afterwards.
- Siansa asks to show notifications once your server is set up, not the moment it first opens.
- **Time Machine opens at the current month.** It opened at the same month a year ago, and after that at the month you
  picked last.
- **Reports are private at first.** What you send goes to the Siansa team, not straight to GitHub. Only what we take up is
  posted there, without your name.
- **The Sonic fingerprint page is now called Your sound**, in Your Library and on the TV.

## 2.0.1 — 2026-12-25

### Fixed
- Continue listening showed the old server's books for a minute after a new Audiobookshelf login. (#1932)
- Another user's Siansa Beats mixes could be made of your songs. (#1936, #1935)
- A genre's buttons were bunched on the left: now +, Play, heart. (#1938, #1937)
- The heart on a radio's or genre's page was smaller than on an album's. (#1938, #1937)

## 2.0.0 — 2026-12-24

**Siansa 2.0** brings a lot of changes to the design, the functionality and the longevity of the app. It's our biggest update yet.

### Highlights
- **Design lab.** One place for how Siansa looks: glass or solid surfaces, corners, fonts, the Play button, now playing's background and the colour at the top of pages.
- **Portal.** The Flow tab is now Portal: Your Sound (your sides, where you're heading, a sound map), Create a Vibe and Time Machine.
- **A new Home.** Nine card types for every row, one Colour and Intensity for all of Home, and covers drawn by Siansa Beats.
- **A new now playing.** A second page about the artist and the song, lyrics in the cover's place, and a swipe up for the queue.
- **The same buttons on every page.** One Play bar and one + sheet on artists, albums, playlists, mixes, radios and genres.
- **Much more is kept on your phone.** Your whole play history, lyrics of downloads, artists' pages and Liked songs open at once, also without a connection.
- **An easier start.** A setup of its own, Jellyfin Quick Connect, and everything back from a Siansa Beats backup on a new phone.

### Fixed
- **Now playing disappeared as it opened on Android 12 and older.** (#1885; reported from the app, #1883)
- **An artist's number of songs was too low**, and now playing called their singles and EPs albums. (#1868, #1897; thanks to @BernoldM for reporting it, #1839)
- **The seek bar works when you go back to a song.** (#1892; reported from the app, #1884)
- **Small stutters with a very long queue.** (#1891, #1804)
- **The scroll bar's handle sits right under your finger**, and Your Library's quick scroll glides. (#1816, #1815)
- **Jumping in a song on a DLNA TV or speaker.** It could take no notice, or go on to the next song. A speaker that stopped for a moment no longer skips the song, and Play works after the last song has ended. (#1916)
- **Back with now playing open changed the page behind it.** (#1888)
- **A short swipe on now playing no longer stops halfway.** (#1881)
- **"Artist", "Album" and "Playlist" no longer flash when you open one**, and no spinner shows for a blink. (#1901)
- **Your Library's Songs opens much faster** and is where you left it when you come back. (#1912)
- **A genre spelled in two ways is one again.** (#1912)
- **Sorting by Date added or Last played works right after a start, and without a connection.** Your stars show on every song from the start. (#1908)
- **Emby: play counts and when you last played a song are read again.** (#1908)
- **Cards with your own rules know every song's plays.** (#1908)
- **Your listening and On this day came nearly empty on a new phone or after a restore.** (#1919)
- **Your listening, Time Machine and your mixes no longer read your whole library to find a song.** (#1905)
- **Playing an album or a playlist from Home starts from your phone**, and playlists open quicker. (#1910)
- **Downloaded songs keep their even loudness and smooth blends when you're offline.** (#1911)
- **Your books and Your podcasts on Home show all you have**, not five. (#1902)
- **No more line under an artist's picture**, and names on light pages are easy to read. (#1874)
- **Home and Discover follow Page tops.** (#1894)
- **No dark block at the end of a row of pills**, on Home and in Your Library. (#1851, #1853)
- **Camera photos as your picture stand upright.** (#1822)
- **A rare crash on a tile's colours.** (#1861)
- **Settings before a server is set up** says so, and asks which kind to add. (#1821)
- **Ready for newer Android**: Siansa and Siansa TV draw behind the clock and the navigation buttons the way Android 15 and later ask for. (#1878)
- **A new Audiobookshelf login no longer shows the old server's books for a while.** It could, when the login changed just as Home was reading your books. (#1931)

### Added
- **Design lab**, under Settings › Look: sliders for the corners and edge of the glass, a choice of fonts, and the Play button's style and size. (#1823)
- **Glass or solid surfaces**: one choice for every box, tile, pill and chip on every page. (#1847, #1849)
- **Three backgrounds for now playing**: Glow, Blur or Gradient, with an Intensity slider. (#1847, #1853)
- **A soft colour at the top of pages**, from the cover of what's playing or your theme: Design lab › Page tops. (#1847)
- **Portal**, in place of the Flow tab, with three parts you swipe between: **Your Sound**, **Create a Vibe** and **Time Machine**. (#1871, #1882)
- **Your Sound** (needs Siansa Beats 1.3): your sides, where you're heading with a Next steps mix, a sound map you can tap, then and now, forgotten favourites, your times of the week and your charts. Each part can be pinned to Home, and with other users shown you pick whose it is. (#1871, #1882)
- **On this day is on the Portal too**, and Siansa Beats 1.5 makes it, with a cover for each card. (#1909)
- **New covers for your mixes, drawn by Siansa Beats** (1.4 or newer), with the name on the cover. (#1876, #1907)
- **Nine card types for every row of Home**: Hero, Carousel, Tiles, Grid, List, Shortcuts, Stories, Spotlight and Wide. Your own cards too. (#1880, #1900)
- **One Colour for all of Home**: From the cover, Glow or Mood, with an **Intensity** slider. A row can still have its own. On the TV too. (#1898, #1915)
- **Pick how many cards a row of Home has**, from 5 to 50. (#1900)
- **Your phone has your whole play history from Siansa Beats** (1.4.6 or newer): what you played on your TV, another phone or before you had Siansa counts here too. (#1913)
- **Lyrics of downloaded songs work without a connection.** (#1911)
- **A page for Siansa's database**, under Settings › Storage › Database: what it takes, make it smaller, clear the play history, or build it anew from your server. (#1914)
- **Sign in to Jellyfin with Quick Connect.** No password needed. (#1817)
- **Bring a Siansa Beats backup back right at setup**, on a new phone. (#1927)
- **Remove any server, the one in use too.** (#1818)
- **Your own picture**: a photo, or letters on a colour, for each login. (#1820)
- **Suggest a feature or send feedback from the app**: Settings › Help › Report or suggest. (#1895)
- **Opacity for the Classic bar**, under Settings › Navigation. (#1921)

### Changed
- **The same buttons on every artist, album, playlist, mix, radio and genre page**: a slim bar with Play in the middle, + on the left and Shuffle on the right. **+** opens Pin to Home, Download, Add to queue and Add to playlist everywhere. (#1857, #1865; #1856)
- **Now playing has a second page**: drag left on the song's name for the artist and the song. Swipe up anywhere for the queue, and hold the cover for the song's menu. (#1826, #1829)
- **Lyrics take the cover's place** on now playing, in one smooth fade. (#1850, #1854)
- **Now playing always takes the cover's colour**, and its earlier look is gone. (#1826)
- **Every look setting lives in the Design lab.** Settings › Look has Design lab, Home, Player and Navigation. (#1847, #1922)
- **The glass look reaches every page**, and the font you pick is used everywhere. (#1827, #1828, #1838, #1847, #1849)
- **Every card on Home has the same fade and strength**, and colours come from the cover in one way on every page. (#1898)
- **Every row's cog in Arrange Home is the same**, and On this day, Your listening, Where you're heading and Your sound map can be any card type. (#1900)
- **One Play button on every card.** (#1924)
- **Siansa Beats' daily mixes moved from Home to the Portal**, and Time Machine moved there from Your Library. Pin Daily mixes on the Portal to have the row back on Home. (#1871)
- **A longer fade on every page with a cover**, a solid title bar as you scroll, and the head centred over the Play bar. (#1833, #1863, #1864, #1874)
- **An artist's page is there when it opens, also without a connection**: biography, similar artists and popular songs are kept on your phone. Go to artist no longer waits for your server. (#1901, #1910)
- **Liked songs opens straight away**, newest liked first, also without a connection. (#1908)
- **Search is several times faster in a large library.** (#1912)
- **Siansa keeps every play on this phone**, not just the last 3,000, and restoring an older backup no longer takes away what you played since. (#1913)
- **The first setup shows only the setup**, and servers show their logos. "Files on this phone" is gone from it: Siansa plays from your own music server. (#1819, #1926, #1927)
- **A DJ mix on a TV or speaker says that it plays without blends there.** (#1918)
- **Fades and slides share three speeds**, pills and choice bars are the same everywhere, and press and hold always answers with a short buzz. (#1834, #1855, #1893)
- **Round boxes to type in**, the search box first. (#1923)
- **Tap Your Library or Portal again to go back to the top**, as on Home. (#1855)
- **Portal has a new icon.** (#1877)
- **A new install starts with black pages in dark mode** and the glass look with smaller corners. A phone that has Siansa already keeps its colours. (#1917)
- **The F-Droid repository shows each version's What's new**, and the TV app's version ends in -tv. (#1812, #1811)
- **The first library sync after this update reads all your songs once more**, in the background.

## 1.11.0 — 2026-12-18

### Fixed
- **The accent colour is now used everywhere something is on or tapped.** The search bar's line, text boxes, switches, sliders, tick boxes, loading rings and text buttons took the theme's colour instead of your accent, so a page could show two "on" colours. On the phone and the TV they all follow the accent from Settings › Theme now; the theme only tints pages and boxes.
- **Sliders and progress bars show how far they are.** The part still to go is grey, on every page.
- **Words on a Pink or Red accent are easier to read.** They are near black now instead of white.
- **The accent is easier to read on light pages.** Headings and buttons in the accent are a deeper shade there.
- **A backup file no longer carries Audiobookshelf's sealed token and password.** They couldn't be read on another phone; a restore now leaves the ones on the phone as they are, like every other password.
- **Adding the phone to Siansa Beats needs no Save first.** Once its address is in the box, Add can be tapped right away: it keeps the address itself.
- **Google Play flagged the app's code as poorly optimised.** The app's code is now packed the way Google Play asks,
  so Siansa keeps its place there.
- Go to artist in a song's card opens the artist again. Before, it only closed the card.
- Your listening no longer goes empty after you hide your own music in Home's Sources. It still counts your own plays, and it updates as soon as you change whose music is shown.

### Added
- **An Icon colour, under Settings › Theme › Icons.** Plain icons (search, back, the three dots) are one colour everywhere: soft grey to start, or the text's colour, or your accent.
- **Notice colours, under Settings › Theme › Notices.** What Siansa says about itself comes in four kinds, and you choose the colour of each: Tip (blue), Done (green), Warning (orange) and Problem (red). They colour a notice's icon on Home, a service's dot and the lines that say something worked or went wrong, on the phone and the TV.
- **A colour for each notice's icon.** Under each kind of notice in Settings › Home there's a row of colours: Auto (a heart red, a star gold, the rest your accent), your accent, the Icon colour, or one of nine. A notice of your own has the same row beside its icon. The phone and the TV show the same.
- **Back up to Siansa Beats, with your passwords and keys.** Under Settings › Backup, set a backup password and turn it on: once a day Siansa sends a backup to Siansa Beats (0.102 or newer), which keeps the last 7 of this phone. It's locked on the phone with your backup password, so it can hold your server passwords, tokens and API keys too, and Siansa Beats can't read it. Restore brings one back on this phone or another: a tap and a confirm where the phone knows the password. A forgotten backup password can't be reset.
- **Choose when the backup to Siansa Beats runs.** Under Settings › Backup › Siansa Beats: every day, every 3 days or every week, around night, morning, afternoon or evening, and **Only while charging**. Offline, it waits for a network instead of failing.
- **A restore shows that it's working.** A box says where it is, then that it's done, before Siansa starts again; once it's back, Siansa says which backup was restored.
- **Press and hold Home's menu button to sync everything.** It does the same as Sync all in Sources, without opening the menu; a tap still opens it straight away. While music syncs, the button's ring spins, and Sources shows the sync's progress when you open it. If a sync you started this way fails, the ring turns red until the next one.
- **Play on headphones or in the car starts Siansa again.** Even when Android has closed Siansa in the background,
  pressing play (or putting headphones back on, if they start music by themselves) carries on with the last song
  where you left it. Siansa also shows up in Android's resume card after the phone restarts.

### Changed
- **Radio on an artist's page plays their most played songs.** It starts with the 15 songs of theirs you've played
  most, the most played first (when fewer were played, the rest of their songs follow at random; offline, or when the
  server is slow to answer, their songs at random). After those,
  Playback › When the queue ends decides what comes next: Steady or DJ carry on, Off stops. Artist radios on Home
  are as before.
- **A new Radio icon on an artist's page.** The artist with radio waves either side, in place of the boxed radio, so
  it reads as their radio.
- **A tidier Backup page.** The notes under Backup file and Siansa Beats are behind an **i** beside each title.
  While Android's battery saving is on for Siansa, a small note says backups may not run on time and links to
  dontkillmyapp.com, which shows how to let Siansa run on your phone.
- **A song on a genre's page plays the list in order.** Tapping a song plays the page's songs in their order from
  that one (up to 200), then Playback › When the queue ends carries on. Before, it started the genre's radio at random.
  The radio button still starts the radio.
- **Corners, icons and text now match on every page.** Corners come in four sizes, icons in three and text in seven
  styles, on the phone and the TV, so pages no longer look slightly different from one another.
- **Hearts are red, stars are gold.** A liked song's heart is red in now playing, the mini player, the menu, Home's notices and on the TV, as it was on album and artist pages. A rating's stars are gold.
- **The downloaded mark is green, and the AI sparkle is Siansa's orange,** whatever your accent.
- **Home's notices have fitting icon colours:** Liked songs' heart red, a star gold, "Library sync failed" orange. On the TV a notice of your own shows the icon you chose.
- **"A newer Siansa is out" on Home has a blue icon,** the Tip colour, instead of the accent.
- **Settings › Theme › Notices is now "Status colours".** It sets the four colours Siansa uses for a tip, something done, a warning and a problem; Home's notices are coloured under Settings › Home.
- **Liked songs' picture is red.** A deep red to coral gradient behind its white heart, on its page, in Your Library, on Home and in Downloads.
- **The automatic backup to a folder is gone.** Backups to Siansa Beats take its place; Save a backup and Restore a backup to a file stay. The backups already in the folder stay there.
- **Play and pause from headphones and cars are in the log**, with what sent them, so a report shows what happened.
- **Settings › Home is easier to read.** Each kind of notice now has one Icon colour line with an eyedropper; tap it to choose the colour, instead of a row of twelve circles under every notice.
- **A song's options open in a card.** Hold a song in any list, or tap its ⋮: a card comes up from the bottom, like an album's ⊕, with your rating right in it and one line for each thing to do.
- **One scroll bar on every list of music.** Any list of songs, albums, artists, books or stations that's longer than the screen has it: an artist's page, search results, the queue, Downloads, Your listening, Time Machine, Discover, Song path, podcasts and more. Drag up or down near the right edge, anywhere on the page, even on a cover or a song's ⋮: the list follows smoothly, and wherever you start, the bottom of the screen is the end of the list and the top its start. The ⋮ fade away while you drag. It shows only while you drag by the edge.
- On albums, playlists and artist pages, the scroll bar no longer shows over the cover and Play button. It appears once you're among the songs, and dragging by the right edge still works from the top.
- **Holding a song gives a short buzz** before its card opens, in every list and in Home's cards.
- **Picking Your colour shows it on the picker's buttons.** Use this colour, Cancel, the colour code box and the opacity slider change to the colour as you pick it, as the app will have it.
- **The song playing in a list has moving bars.** In every list of songs (albums, playlists, genres, Your listening, Time Machine, search and the queue), the song playing now shows bars that rise and fall over its cover, or in place of its number where the list has no covers, in your accent like its title, in the queue too, and over a cover (lightened there if needed so it stands out on the dimmed picture). Paused, they settle into dots; a tap still pauses and plays. The coloured band behind the row is gone.
- **Toggles and choice bars move.** A toggle's knob stretches as it slides across, then lands round. In a row of
  choices, such as Levelling's Off, Smart, Track and Album, the chosen pill glides to the new choice, front edge
  first, with the back catching up. With Android's animations off, both just jump.

## 1.10.0 — 2026-12-12

### Fixed
- **TV:** Home shows each row as soon as it's ready, no longer closes with Shortcuts, and stays still while you move
  along a row. A DJ mix with Untouched playback starts.
- Pages run to the bottom of the screen behind the mini player, and Play buttons no longer flash grey before taking
  the cover's colour.
- DJ mixes no longer play a song twice when another release names who's featured.

### Added
- **This release is mostly about the TV app.** Siansa TV now does nearly everything the phone does, and sets itself
  up from your phone in one step.
- **TV: set up from your phone with one QR code.** Scan the code on the TV and pick the servers, users, libraries and
  services to bring over, with their logins. The phone adds the TV to Siansa Beats by itself (needs Siansa Beats
  0.98). Works on your home network only, locked with the TV's code.
- **TV: Siansa Beats with a key of its own**, with a switch for each part: scrobbling, loudness, DJ blends, genres,
  similar music and mixes.
- **TV: Home like the phone's**: Siansa Beats' mixes with their own covers, Your listening, On this day, your cards,
  and Your books and podcasts (Audiobookshelf, with a book player).
- **TV: Arrange Home, Cover size and Sources.** Rows and their looks, one size for every cover, and each user's music
  shown or hidden from Home's Sources pill.
- **TV: playlists.** Make, rename and remove them, and take songs out.
- **Discover** on the phone's Search: artists like the ones you play, new releases, missing albums and 30-second
  previews, worked out each night by Siansa Beats.
- **Siansa Beats' own mix covers**, as a Pictures look, with the mix's page in its cover's colour.
- **Other users' Siansa Beats mixes on Home** when their music is shown next to yours ("Made for Kids").
- **Add the phone to Siansa Beats with one button**, with a key of its own.

### Changed
- **TV: lighter and simpler.** Only Siansa Beats' mixes (no Flow, Today's mix, vibes, Discover or downloads), Settings
  with the phone's names, and rows of choices and sliders that answer the remote straight away.

## 1.9.1 — 2026-12-06

### Fixed
- The mini player no longer turns nearly black when the song's cover is dark.

### Added
- **Floating bar**: under Settings › Navigation, pick **Floating** for a rounded bar over the page with the mini player
  floating just above it, and the page running on behind and below both. The bar can hide its tabs as you scroll down
  (back as you scroll up), with the mini player staying just as it is, and show icons only. Swipe the mini player sideways for songs, and hold it for
  **Up next**. Books and podcasts get the floating mini player too.
- With the floating bar: **Opacity** for the bar and **Mini player opacity** let the page show through, blurred like
  frosted glass on Android 12 and newer. **Mini player size** goes from slim to as tall as the classic mini player.
- **The theme is now one scheme in parts, and you can set each.** Under Settings › Theme: the **Background**, the
  **Boxes** (cards, sheets, menus and bars: their colour, how far they stand out, and a thin outline on the settings
  pages), the **Accent** and the **Text** (soft, normal or strong, and the colour of what's set now). With **Pure
  black**, raise the boxes' brightness or switch on the outline to bring them back into view. A colour scheme still
  sets everything at once.

### Changed
- **A beat-matched blend checks its drums as it plays.** If the two songs' kicks land more than 30 ms apart (one song's beat grid is wrong), the blend is handed over in a few beats in place of playing on with the drums out of step.
- **Opening and closing now playing is one smooth motion.** The player comes up from the bottom of the screen with its
  top edge under your finger, turning from see-through to solid while the page behind dims, and goes back down the
  same way. Closing takes less: a small pull down or a light flick is enough. The same for books and podcasts.
- **DJ blends are laid where the two songs sound most alike.** With Siansa Beats 0.78 or newer, the moments of one song's end and the next song's start that sound most alike now play together, each on its phrase, rather than the next song always coming in on its first phrase. When the blend is short, the next song may come in a phrase or two into its intro.
- **Crossfade & DJ blends can be set with Untouched playback on.** A DJ mix pauses Untouched playback and blends with these settings, so they're no longer locked. The page now says when they're used.
- DJ mixes no longer play a song twice, not even as a remix ("Free (Hoax Remix)" after "Free").
- DJ mixes move their tempo in little steps that keep going one way, instead of jumping back and forth, so beat-matching doesn't bend the pitch as much.
- DJ blends: a song whose beat grid is heard off during blends is fixed by Siansa Beats once (moved, or analysed again). If it's still off after that, it gets a short blend without beat-matching. Needs Siansa Beats 0.80.
- DJ mixes take at most one track from a mixed DJ album in five songs, so fewer changes are rushed.
- **Settings are reorganised, and every kind of choice looks the same everywhere.** Each page is in named groups, a
  heading in the accent colour over one card, and nothing folds any more. A switch is on or off, a slider is an
  amount, a bar or a list picks one, chips pick several, a button does something now, an arrow opens a page. What's
  set shows at the right in its own colour.
- **Settings moved to where you'd look for them.** Music is now **Audio**. **Load songs ahead**, **When the queue
  ends** and the **Bad blend button** are under Playback; **Your cards** is under Mixes; the mini player's buttons
  are under Navigation, with its size, opacity and swipes. The page they were on ends with **Related**, a link
  straight to them, and Find a setting knows the new places.

## 1.9.0 — 2026-12-04

### Fixed
- A mix card made of several covers no longer shows the same album's cover twice. (#1510)
- Cards of several covers no longer show one album's cover twice when the album is in more than one library or split
  into discs. (#1514)
- Sticker, Taped, Cut-outs and Poster pictures no longer show one cover twice: a mix of three albums shows three
  covers. (#1518)
- The app no longer closes when you move to near the end of a song while a sped-up or slowed-down DJ blend is lined up.
- Your sound's page no longer says what it is twice.

### Added
- Let AI pick close blends: when Smart blends find two or more ways to mix songs that fit about as well, the AI set up
  on Siansa Beats can pick the one that sounds most natural. Off by default, under Crossfade and DJ blends. Only
  numbers about the songs are sent, never their names.

### Changed
- Keep playing no longer adds other songs from the album the last song is on: it carries on with music like it from
  elsewhere in your library. (#1508)
- A song radio no longer adds other songs from the album it starts from: it carries on with music like the song from
  elsewhere in your library. (#1512)
- Mixes and Keep playing leave out other versions of a song already played or queued: no "Aozora (Live)" or
  "Aozora (Remastered)" after "Aozora". A remix still counts as its own song. Works best with Siansa Beats 0.73.0. (#1516)
- DJ mixes match the end of one song with the start of the next: tempo, key, sound and loudness where the two songs meet,
  not the whole songs. A song with a slow intro or a calm outro now lands next to songs that fit it, and the weakest
  changes in a mix are mended by moving a song or two.
- DJ mixes pick the next song by how its start sounds against the end of the one before, from Siansa Beats' new
  fingerprints of each song's ends (Siansa Beats 0.78 or newer).

## 1.8.11 — 2026-12-02

### Fixed
- AI models that think before they answer (such as GLM or Qwen) gave no titles: all of the answer went on thinking.
  Services set up as **Other** (such as Hetzner's, at `https://inference.hetzner.com/v1`) are now asked not to think,
  and thinking in an answer is left out. A model name Hetzner doesn't know is said plainly.

### Changed
- Siansa no longer looks up every artist on your server each time it starts (and once a day): on a big library that
  was tens of thousands of requests. Covers and artist photos are kept as you see them, and new albums get their
  covers and their artists' photos when Siansa finds them. **Download all covers** (Settings › Storage) still fetches
  every one, when you press it. The "Download all covers" switch is gone; its two Wi-Fi switches stay.

## 1.8.10 — 2026-12-02

### Fixed
- The lock screen and the notification show what's playing. After a podcast or audiobook, they could show it again
  (paused) while a song was playing.

## 1.8.9 — 2026-12-01

### Fixed
- A card of your own set to a smaller look left a big gap under it on Home for a few seconds. It's that size at once.

### Changed
- **A card of your own has the same cog as any row** in Arrange Home: card type and its layout, sizes, pictures, names, colour and title, plus its own part, **Card**, with its name and its contents. On Home it's drawn as any row of that card type. Cards you have keep their look.
- A row with only one thing in it (a card with one mix, one album) is one big card with Play, in place of a single tile or a carousel of one.

## 1.8.8 — 2026-12-01

### Fixed
- A card with no title over it on Home (Your listening, a banner, a play button, Today's mix, a row with its title hidden) sat closer to the row above than a row with a title. Its gap is now measured the same way: to where a title's letters start.
- Some mixes in Your Library had no cover when their first song had none: a mix now shows the first cover of its songs, and with none of them on the phone yet, its first song's cover from your server.
- Your sound said it was found by AudioMuse-AI when Siansa Beats found it.
- A Siansa Beats mix in Your Library was called a Vibe.

### Changed
- **Your cards are each a row of their own** in Arrange Home, by their names: move one anywhere on Home, hide it with its eye, and its cog opens the card. There's no **Your cards** row any more: your cards are where it was, shown, even if it was hidden.
- A card you make goes first on Home, so you see it at once.
- **Your Library's Mixes are Home's.** While Siansa Beats makes Home's mixes, Mixes lists Siansa Beats' mixes as it has them now (On repeat, Rediscover, New for you and the rest), opened or not, under For now, Made for you and More of you, with today's Today's mix. The phone's own earlier mixes aren't listed then; they're back when you choose This phone.
- With Siansa Beats 0.68, More of you has a **Your sound** mix, and a Siansa Beats card can have it.
- Mix settings lists Your sound, Deep cuts and Forgotten artists under Your sound, as Siansa Beats' own page does.

## 1.8.7 — 2026-12-01

### Fixed
- Pinned shortcuts were gone after the app was closed and opened again, until another was pinned. They're read as Home opens.
- A mix in Shortcuts (pinned, or filled in with Mixes) shows its covers.

### Added
- **Create a card** in Arrange Home: make a card of your own (songs or albums, or Siansa Beats' mixes) without going to Settings.
- **Last month** on Home's On this day: a card of what you played most in the month just gone, beside A year ago today, this month last year and last year.
- On this day's cog has **Cards**: switch each of its four cards on or off.
- **Pin your own shortcuts.** The pin at the top of an album, playlist, mix, radio, book or your own card, and beside the heart on an artist's page, puts it in Shortcuts on Home, first. A mix is pinned by its kind: pin Rediscover, New for you or On repeat and its shortcut always opens the newest one.
- Shortcuts' cog in Arrange Home lists what you pinned, to move up or down or remove, and has **Fill the rest with**: what you played last (as before), your mixes, your playlists, or nothing.

### Changed
- Arrange Home's card colours are one line, **Colour**, until you tap it: the swatches no longer fill the top of the page.
- A row's cog in Arrange Home has a **Card type** instead of a Look with "As it is". Every row comes as one of the card types: Shortcuts as the Shortcut grid; Today's mix, For now, Your books and Your podcasts as **Big cards** (new in the list, for those rows); Siansa Beats' rows as the Carousel; every other row as Tiles. Your rows look as they did, and a row that came as tiles now also has Tiles' Size and Names.
- Holding an album or a playlist on Home plays it in every card type that can be held, as its tiles always did.
- A row's **Colour** in Arrange Home is the same list whatever its card type: As Home, Vivid, Teal, Plum, Ink, Ember, Moss, From its cover, By mood, Siansa and Mono. Before, a carousel offered four and tiles nine. Every card type now takes every colour: a plain card (a radio, a genre, Today's mix) can be By mood, Siansa or Mono, and painted pictures follow a card colour like Ember, so with Home's Colour set to one, they are painted in it too (pick **From its cover** for a row to keep its covers' colours).
- **By mood** on a radio or a genre, which has no songs to read: the mood nearest its own colour.

## 1.8.6 — 2026-11-30

### Fixed
- Cover rows with more than one page: the dots under them have the same room below as above again. In 1.8.5 they sat right against the row that followed.

## 1.8.5 — 2026-11-30

### Fixed
- **Shuffle on a long list froze the phone.** Shuffling a big list, such as your liked songs, could freeze the whole phone. It now shuffles at once.
- A row's title on Home now opens a list of everything in it. Rows without a page of their own (Shortcuts, For now, Siansa Beats' rows) used to open their first item, and a row set to Carousel did nothing. Your books, Your podcasts and For now open their list in their own look too.

### Added
- On this day's cog in Arrange Home has a **Title** switch, like every other row: off hides the "On this day" heading and keeps the gap above the row.

### Changed
- A row's cog in Arrange Home shows only the choices that do something for that row and look. A Play button no longer offers Title, Descriptions, Pictures or Colour; an album row has no picture styles it can't show; Names and Colour appear only where they change the row.
- Home's rows sit evenly whatever their look. A List and Cover rows start as far under their title as tiles do and add no room beneath; every grid has the same gap between its tiles; and album, playlist, artist, radio and genre tiles are one width.
- Arrange Home's Spacing now moves every row: Shortcuts and Today's mix had a gap of their own.
- One corner for Home's big cards and one for its covers and tiles: banners, On this day's cards, shortcut tiles and carousel sleeves no longer each have their own.
- The List look has no arrow beside its title, like Home's other rows.

## 1.8.4 — 2026-11-30

### Changed
- Home opens complete: each row shows what it showed last, also after the app was closed, and the new list takes its place when it's fetched. Rows no longer start empty and fill in.
- Your listening updates through the day: its card is made again every two hours, not once a day, so what you just played is counted.
- Home's random albums stay the same picks for half an hour; they used to change each time you came back to Home.

## 1.8.3 — 2026-11-30

### Fixed
- Going back to Home lands where you left it on every card: a row keeps its height while its list loads or is fetched again, so the page no longer slips to the next card.

## 1.8.2 — 2026-11-30

### Fixed
- The cover download no longer asks your server on every run for the pictures it has none of: those are asked for again after a week, or at once with Download covers now.

### Changed
- Debug logs are much smaller: one short line for each request, and covers are counted instead of listed. A new switch under it, Full requests, writes every request in full when a network problem needs it.

## 1.8.1 — 2026-11-29

### Fixed
- Going back to Home now lands on the exact spot you left, even while its rows are still loading.
- A long name in a row you swipe sideways (Artist radios, say) no longer pushes the cards below it down and back up: a row keeps one height.

## 1.8.0 — 2026-11-29

### Fixed
- Going back to Home lands where you were.
- Home's moving pictures no longer use battery in the background.
- Your listening's Look back no longer stays empty after Siansa Beats was off for a while.

### Added
- **Siansa Beats on Home.** With Siansa Beats running next to your server, Home now has its mixes: For now, Made for you, On repeat, Rediscover, New for you and **Deep cuts**. Its **Forgotten artists** join Artist radios, saying how long since you last played them. Make **Siansa Beats cards** of your own with just the mixes you want, as many as you like. Siansa Beats also keeps your play history, which Your listening and On this day look back on. Siansa Beats is never needed: without it, the phone makes your mixes as before.
- **On this day**: a new row of memories from a year ago today, this month last year and your last year. Three styles (Stories, Spotlight, Wide), as a photo fading into the card or a collage, of your albums or your artists, or as colour alone, and coloured by mood if you like. On this day needs Siansa Beats (or Koito) for your play history: without it, the row stays hidden.
- **Play on tap** (Settings › Home): a tap on a card plays it, and holding it opens it.
- **The album's ⊕**: rate an album, play it next, add it to the queue or a playlist, or download it.
- **Smart levelling**, now the default: a DJ mix or live album keeps one volume all the way through.
- **Duplicate** a custom card in Settings › Home › Your cards.

### Changed
- Last.fm is for scrobbling only. The Time machine and Your listening no longer read your history back from it: they come from Siansa Beats or Koito, else the phone's own history. Listens and hearts are still sent to Last.fm, and your mixes still learn from this month's top artists there.
- **Card colours** are round swatches, with **Vivid** as it comes, and each row has one Colour.
- **Arrange Home** puts hidden rows under a Hidden heading, and dragging a row is smooth again.
- **DJ blends** keep the song's pitch steady after a blend, with a new **Keep the key** switch.

## 1.7.1 — 2026-11-25

### Fixed
- **Skipping a song** no longer plays a moment of the old song in front of the next one, and a pause no longer leaves
  a blip that's heard when the music carries on.
- **Shuffle really shuffles the queue**: the song playing stays first, the rest follows in a random order, and turning
  it off puts the list back.
- **Android Auto**: tapping an artist opens it (Play all, Shuffle and its albums) instead of playing everything.
The full list of what came in 1.7.0 is in its section below.

### Added
- **Fades** (Settings › Playback): a short fade in when you press play and after you seek or skip, and a fade out when
  you pause or stop and before you seek or skip. A slider for each, from Off to 600 ms; 250 ms in and 150 ms out
  unless you change them. Only for what you start and stop yourself: gapless albums, crossfades and DJ blends play as
  before. With Untouched playback too: the song itself stays as it is, only the volume moves for that moment.
- **Your listening, a new card on Home.** Your top five songs, artists and genres of the last 7 days, 30 days, year or
  all time, and Look back: this time last year, this day last year, last month and last year. Tap a list to open its
  songs. Pick its colour under its cog in Arrange Home.
- **New looks for Home's rows**, under each row's cog in Arrange Home: a hero card with 3 or 4 cards at its foot, a
  cover grid of any size (or one featured, big), a carousel in three sizes, new shortcut shapes and 1 to 4 rows of
  shortcuts.
- **Pictures and colours for every row's cards**: moving Aura, Frost, Poster and Glow pictures and three kinds of
  stickers, coloured from the covers, by the mood of the songs, or from a set.
- **Untouched playback** (Settings › Playback): each song at its own sample rate and bit depth, straight to your
  phone's sound output. Crossfades and the equaliser are off while it's on; it pauses itself for a DJ mix and comes
  back on afterwards.
- **Smarter DJ blends**: a three-band EQ, ridden a little differently each time. *With Siansa Beats 0.60 or newer and
  Find vocals on, two voices are never heard at once.*
- **Pull Home down to load it again**, with the Siansa logo turning above it. A quick flick down does it too.
- **What's new after an update**: the first time you open Siansa after an update, Home shows the biggest changes.
- **New with Siansa Beats:**
  - **Siansa Beats learns from the songs you skip**: they count for less in your mixes. *Needs Siansa Beats 0.64.*
  - **Mixes named after the weather** ("Rainy Folk"), from one word, never your location. *Needs Siansa Beats 0.61.*
  - **Make the mixes again**, a button in Mix settings after you change one. *Needs Siansa Beats 0.60.4.*
  - **All mixes in one row on Home**, and how many cards, in Mix settings. *Needs Siansa Beats 0.62.*
  - **Siansa Beats is free, and keeps your listening too.** Its Listening page has your stats and charts: this month,
    your profile, and a time machine through your years and months. From 1 December, Last.fm asks for a paid Pro
    subscription for an API key; scrobbling to Siansa Beats stays free: Settings › Scrobbling › Scrobble to Siansa
    Beats.

### Changed
- **Arrange Home**: rows show just their names, and each row's cog opens a tidier sheet (Show, Look, Cards) with the
  same choices for every row, and Reset this row.
- **Mix settings** are a page of their own, in three parts of one line each.
- **Home's mix rows** are the same three whoever makes the mixes, this phone or Siansa Beats: For now, Made for you
  and More of you.
- **Settings**: every page has a one-word name, and Streaming quality moved from Storage to Playback.

## 1.7.0 — 2026-11-24

### Fixed
- **Shuffle really shuffles the queue**: the song playing stays first, the rest follows in a random order, and turning
  it off puts the list back.
- **Android Auto**: tapping an artist opens it (Play all, Shuffle and its albums) instead of playing everything.
- Names on cards no longer break in the middle of a word.
- A hero card follows its row's Card colour and Colours.
- A notice faded out beside Home's menu button no longer opens when you tap there: the tap brings it into view.
- DJ blends out of a track cut from a mixed CD no longer lay a long blend over the CD's own.
- A shortcut to an album whose picture was replaced on the server no longer shows the old one.

### Added
- **Your listening, a new card on Home.** Your top five songs, artists and genres of the last 7 days, 30 days, year or
  all time, and Look back: this time last year, this day last year, last month and last year. Tap a list to open its
  songs. Pick its colour under its cog in Arrange Home.
- **New looks for Home's rows**, under each row's cog in Arrange Home: a hero card with 3 or 4 cards at its foot, a
  cover grid of any size (or one featured, big), a carousel in three sizes, new shortcut shapes and 1 to 4 rows of
  shortcuts.
- **Pictures and colours for every row's cards**: moving Aura, Frost, Poster and Glow pictures and three kinds of
  stickers, coloured from the covers, by the mood of the songs, or from a set.
- **Untouched playback** (Settings › Playback): each song at its own sample rate and bit depth, straight to your
  phone's sound output. Crossfades and the equaliser are off while it's on; it pauses itself for a DJ mix and comes
  back on afterwards.
- **Smarter DJ blends**: a three-band EQ, ridden a little differently each time. *With Siansa Beats 0.60 or newer and
  Find vocals on, two voices are never heard at once.*
- **Pull Home down to load it again**, with the Siansa logo turning above it. A quick flick down does it too.
- **What's new after an update**: the first time you open Siansa after an update, Home shows the biggest changes.
- Album page: hold the cover for **Clear all images**, to get the album's pictures again from the server.
- **New with Siansa Beats:**
  - **Siansa Beats learns from the songs you skip**: they count for less in your mixes. *Needs Siansa Beats 0.64.*
  - **Mixes named after the weather** ("Rainy Folk"), from one word, never your location. *Needs Siansa Beats 0.61.*
  - **Make the mixes again**, a button in Mix settings after you change one. *Needs Siansa Beats 0.60.4.*
  - **All mixes in one row on Home**, and how many cards, in Mix settings. *Needs Siansa Beats 0.62.*
  - **Siansa Beats is free, and keeps your listening too.** Its Listening page has your stats and charts: this month,
    your profile, and a time machine through your years and months. It takes your scrobbles from Siansa and can pass
    them on. From 1 December, Last.fm asks for a paid Pro subscription for an API key; Siansa uses a key of your own for
    Last.fm, so scrobbling there stops then unless you subscribe. Scrobbling to Siansa Beats stays free: Settings ›
    Scrobbling › Scrobble to Siansa Beats.

### Changed
- **Arrange Home**: rows show just their names, and each row's cog opens a tidier sheet (Show, Look, Cards) with the
  same choices for every row, and Reset this row.
- **Mix settings** are a page of their own, in three parts of one line each.
- **Home's mix rows** are the same three whoever makes the mixes, this phone or Siansa Beats: For now, Made for you
  and More of you.
- **Settings**: every page has a one-word name, and Streaming quality moved from Storage to Playback.
- Starting an album or playlist from one of its songs queues the whole list.
- About this song's Playing box says what the phone really does with the sound.
- Artist pictures are always round.
- *Siansa Beats 0.61 or newer:* finding vocals is optional and off until you switch on Find vocals under its Setup, as
  it makes the analysis much slower.

## 1.6.0 — 2026-11-18

### Fixed
- **Artist page: the releases and songs line stays with the name.** It stayed on the picture and went behind the page as you scrolled; now it moves up with the name and fades out with it.
- Smart crossfade: a song Siansa Beats hasn't analysed, or couldn't be asked about, no longer blends blind for 20
  seconds (two beats clashed, as in a Flow mix of drum and bass): it blends quickly. After Siansa Beats couldn't be
  reached, it's asked again after half a minute, not five minutes.
- With shuffle on, moving to another spot in a song converted to Opus sometimes started the song again from its beginning. It now plays from the spot you picked, and the shuffled order stays as it was.
- Moving to another spot in a song that is an Opus file, with Opus chosen as the quality, started the song again from its beginning. Opus files now play as they are. The same on a TV or speaker with an MP3 file.
- Lyrics: a hard swipe down on the lyrics now closes only the lyrics. It used to close the whole player with them.
- After two songs played straight on from each other, the first one's sound stream stayed open in the background, so
  the sound output never rested.
- Playing a mix (from Siansa Beats or made on the phone) shows "Playing from mix" and its name at the top of now
  playing, not the song's album. Playlists, radios and artists are named the same way; tap the name to open its page.
- Tapping a service on Settings (Siansa Beats, Audiobookshelf, AudioMuse-AI, AI) now opens right at that service's settings: no scrolling down to find it.
- **TV: going right along Today's mixes on Home jumped to the top of the page.** Left and right now stay in the row you're on and bring in the cards that are off the screen.
- **TV: the buttons on Show the log couldn't be pressed with the remote, and the page froze at each press.** The log has the TV's own page now: Clear the log, Everything or Problems, and Refresh, with the log below in blocks the remote steps through. The copy buttons are gone from the TV: its log goes with a report.
- **TV: moving along a row could throw the focus back to the first button at the top of the page.** Where the remote starts on a page is now set once, when the page opens.

### Added
- **Mixes made from your listening, on Home.** With Siansa Beats 0.53 or newer, Home has **For now** (this part of the
  day, and whether it's dark outside), **Made for you** and **More of you**, each a row to move or hide in Arrange Home,
  as a Carousel or as Tiles of four covers, with a few words on what's in each mix. They're kept on the phone, so
  they're there at once after a restart, and a mix you play stays in your shortcuts for as long as Siansa Beats keeps
  its mixes (7 days unless you change it there).
- **Mix settings** (Settings › Mixes & radios, under Home's mixes): which mixes are made and how many, how long they
  are, how many songs you know, genres and artists to leave out, whether the time of day and the dark count, and more.
  Needs Siansa Beats 0.56.
- **Vocals, a woman's or a man's voice, and how songs feel, in your vibes.** With Siansa Beats 0.51 or newer, Flow's **Add a sound, genre or mood** has a third list, **Moods**: vocals or instrumental, female or male vocals, happy, sad, relaxed, party and more. Typed words ask for them too: "sad female vocals" finds sad songs sung by women first.
- **Carousel**, a new look for any row of Home (Arrange Home, the row's cog): big covers to flick through, the one in
  the middle in focus with one on each side, gently blurred, and its name underneath.
- **Notices of your own** at the top of Home: in Settings › Home page › Top of Home, Add a notice, pick songs or albums
  and rules on their details (genre, artist, record label, year, when it was added…). It shows how many it finds, like
  "12 new releases", with an icon you choose (or only its words), and a tap opens them.
- Flow's Moods has AudioMuse-AI's mood words too: Beautiful, Chill, Mellow, Easy listening, Catchy and Sexy. With
  AudioMuse-AI and no Siansa Beats, Flow now has a Moods list of its own (Happy, Sad, Party and these).
- All genres: a box at the top finds a genre as you type, and A to Z down the right edge jumps to a letter.
- About this song, in the lower part of now playing, now shows how the song is playing: the file beside what really plays (the original, converted to Opus with its bit rate, downloaded, or from the song cache). What plays is written in the accent colour when the song is converted. Switch it off in Settings › Now playing › About this song.
- Star ratings: rate songs from one to five stars, kept on your server (Navidrome and other Subsonic servers). Turn them on in Settings › Now playing › Star ratings and pick where they show: in About this song, under the title, or both. A song's menu has Rate too.
- Emby and Jellyfin can now convert songs to Opus, as Navidrome does: the streaming quality for Wi-Fi and mobile data applies there too, downloads can be saved as Opus, and files the phone can't open are played as Opus.
- Playing from Emby or Jellyfin on a TV or speaker (Chromecast, DLNA) now sends a real Opus, MP3 or FLAC stream that the device can play, and moving to another spot works there.
- Adding songs to a playlist shows a red number beside each playlist that has them already: for one song, how many
  times it's there. Picking such a playlist asks first: add them again, or only the new ones.

### Changed
- With Siansa Beats 0.57 or newer and an AI set up on its page, Siansa Beats names Today's mix, your vibes, Flow's
  words and the mood radios too. The phone's own AI then switches off by itself and isn't listed under Settings ›
  Services; it comes back if Siansa Beats is switched off or has no AI. With AudioMuse-AI and no Siansa Beats, the
  phone's AI works as before.
- With Siansa Beats 0.51 or newer, a song's happy, sad, relaxed, party, aggressive and danceable come from models trained for each, which hear them more reliably. DJ mixes and your listening profile use them.
- Your colour can be white or black (two new quick picks, or any grey by its code): the buttons take it, as near to it
  as can still be seen on each page, so they never disappear into the background.
- DJ mixes: during each beat-matched blend, the app now listens for both songs' kick drums and notes in the log (and in "Mark the last blend") when a song's beats land off its beat grid, so a song that Siansa Beats analysed wrong can be found and analysed again.
- DJ mixes: moving in a song no longer forces a short 4-bar swap into the next one. The blend picked (a long blend, a drop swap…) is kept whenever it still fits before the end; only a move too close to the end gets the quick swap.
- DJ mixes: a track from a mixed CD can now blend over up to 16 bars, not 8, when there's room inside its own beat.
- DJ mixes: moving in a song close to its end now always gives a short blend into the next song, even when the planned blend was laid on the beat. Only a song that ends cold still changes straight over.
- **Flow is new.** Drag one dot on the mood pad for calmer or livelier, slower or faster, and the page takes the mood's
  colour and name. Add sounds, genres (as Siansa Beats hears them, or your songs' genre tags) and moods with + (more of
  it, less of it, or off again), choose favourites or artists new to you, and press play: it starts straight away, and
  you stay on Flow.
- **Steer a Flow mix while it plays**: move the dot or change a pick, and the songs that come next change. Now playing
  and the queue show its name, and + saves the whole mix as a playlist.
- **A new title bar on every page with a cover or a picture**: albums, playlists, mixes, radios, genres, liked songs, artists, books and podcasts. Nothing slides into it any more. As the page's title scrolls under the bar, the bar comes in in one step: a wash of the cover's colour, strongest at the top and running out below the bar with no edge, that the songs dissolve into, with the title small in the middle.
- **Play and the heart stay on the page**: they no longer appear in the title bar once you scroll.
- **Swiping the mini player keeps its cover in place.** Only the title and artist slide with your finger, and the cover changes when the song does. The whole line slid away before and the bar looked empty.
- Settings are grouped by what they do, and each setting is in one place. Playing: Sound & playback, Mixes & radios,
  Discovery (new) and Listening; On your phone: Storage & downloads and Backup & restore; Look: Home page, Theme, Now
  playing and Bottom bar; Help: Help & feedback and About.
- Services is one list, and each service opens its own page: switch it on or off, connect it, and see what it's used
  for, each opening the page where that's set. AudioMuse-AI isn't listed while Siansa Beats is on.
- Mixes & radios says who makes Home's mixes, Siansa Beats or this phone. While Siansa Beats makes them, the phone
  makes none of its own (no hourly Today's mix, no mixes in the background).
- Sound & playback has DJ blends and the book skips; Home page has Arrange Home as a page of its own; Help & feedback
  has Debug logs once, under Debugging.

## 1.5.6 — 2026-11-15

### Fixed
- **Download all covers gave up on artist photos too soon.** A server that fetches photos a few at a time (Navidrome,
  from Apple Music or Deezer) is now asked again every half minute while photos keep coming, for up to ten minutes.
  The result says how many artists your server has no photo for yet, apart from covers it has no picture for.

## 1.5.5 — 2026-11-15

### Fixed
- **Artists kept the star though the server had their photo.** Under Fans also like and on an artist's own page, a
  photo Navidrome was still fetching was asked for again only two minutes later. It's now asked for again after a
  few seconds, so it shows while you're still on the page.
- **Download all covers missed many artist photos.** Artists with no album of their own (on a compilation, or
  featured on a song) were left out, and a photo your server was still fetching was counted as "no picture". Every
  artist credited on a song is now included, and photos still being fetched are asked for again before the run ends.
- **A service on Settings opened the whole list.** Tapping Siansa Beats, Audiobookshelf, AI or another service now
  goes straight to that service's own settings. Manage still opens the list.

## 1.5.4 — 2026-11-15

### Fixed
- **Download all covers left big animated covers out.** Only a still of an animated album cover over 8 MB was kept,
  and its animation came once you opened the album, so it wasn't there offline. Albums' animations are now
  downloaded whole too, while Animated covers is on.

## 1.5.3 — 2026-11-15

### Fixed
- **Siansa could close on an artist's page.** After switching the releases between list and grid, scrolling back up the page could close the app. It now scrolls as it should.
- Settings › Sound: **Test** says the Siansa Analysis plugin works when it does. It said to install Siansa Beats (dev) from the dev catalog, though songs were levelled by the plugin.

### Highlights
- **We focus on Siansa Beats going forward.** Siansa Beats is Siansa's own companion for your server ([siansa.app/beats](https://siansa.app/beats)). It measures every song's loudness, beats, bars and phrases, and with that Siansa levels songs, blends them like a DJ, sorts genres by how songs sound, and finds similar songs, albums and artists. It also keeps your listening history, with your top songs and artists, and can send it on to Last.fm.
- **New in 1.5, in short:** Siansa Beats; DJ mixes on measured beats for any album, playlist or list; genres by how your songs sound; Settings regrouped, with a search box; Like, Shuffle and Repeat in Android Auto; and a new Home and DJ mixes on the TV.

## 1.5.2 — 2026-11-14

### Changed
- **An artist's picture is a little taller**, so less of it is cut off.

## 1.5.1 — 2026-11-14

### Fixed
- **A long album title ran under Play in the title bar.** It fades out before the bar's buttons now, as a long artist name does. The same on playlists, mixes and radios.

### Changed
- **An album's heart is beside Download**, no longer at the top right. Once you scroll, it's in the title bar before Play, on the same side as on an artist's page.

### Highlights
- **New in 1.5, in short:** Siansa Beats, Siansa's own companion ([siansa.app/beats](https://siansa.app/beats)); DJ mixes on measured beats for any album, playlist or list, and a bar to shape a running mix; genres by how your songs sound; Settings regrouped, with a search box; Like, Shuffle and Repeat in Android Auto; a new Home and DJ mixes on the TV; and many fixes. The full list is under 1.5.0.

## 1.5.0 — 2026-11-14

### Fixed
- **Music stopping on its own with the screen off** after a long pause.
- **Repeat or shuffle coming on by itself** with a car or headset on Bluetooth.
- **Covers and artist photos**: Navidrome's blue disc or a grey star stayed in lists while now playing had the real
  picture, and a cover replaced on Emby or Jellyfin kept showing the old one.
- **Two users of one server**: similar albums, artists and songs now come from the right user's library.
- **Android Auto**: every album and artist of a large library can be reached, and songs streamed in a lower quality
  show their progress bar.
- **ListenBrainz / Koito couldn't be removed**, and Last.fm now gets the album for compilations and songs with
  several artists.
- **Search lists the best answers first**: the exact name, then names that start with what you typed.
- **Play no longer changes colour while a page opens**, and the album page's background fades without stripes.
- **The mini player went empty** after swiping the only song.
- **A long artist name** ran under the heart and Play at the top of the artist page; it fades out before them now.
- **TV:** Home kept saying "Syncing your library" after the sync had finished, some buttons couldn't be reached
  with the remote, and Liked songs on Home started playing instead of opening the list.
- **An album by several artists offers each of them.** Tapping the artist on an album such as "9 months & 50 hours"
  (Fred again.. • LATIN MAFIA) opened only the first; it now lets you pick either, as a song's artists already did.
- **Pages open in their colours, and keep them.** A page's Play button and its top take their colour from the same
  reading of the cover, worked out once and kept on the phone: a page seen before, or whose cover showed in a list,
  opens in its colours. An artist's page no longer starts with an amber Play that turns into the photo's colour, and a
  grey photo with a hint of blue gives a silver Play, not a steel blue one. Download all covers works out every page's
  colours too.
- **Download all covers now keeps each song's big cover too.** It kept only the small one songs use in lists, so now
  playing fetched the big cover from the server for every song, and showed none offline. The next run downloads them;
  give the image cache room (Settings › Streaming & storage), or choose no limit. Covers the server has no picture for
  are now counted as such, not as "already here".

### Added
- **A much better TV app.** Many things added and fixed on Android TV and Google TV: a new Home, DJ mixes, genres,
  Similar albums and today's mixes as on the phone, and a lot of small fixes for the remote. The TV lines below say more.
- **Siansa Beats.** Siansa's own companion service for your server: it listens to every song once and tells the app
  its beats, loudness, key, genres and what it sounds like. Connect it on first setup or under Settings › Connections.
  It reads Navidrome, Emby and Jellyfin. AudioMuse-AI still works. More at siansa.app/beats.
- **DJ mixes on measured beats.** With Siansa Beats, every beat and bar of a song is known, so DJ mixes blend phrase
  on phrase. A DJ mix is offered only when it can work, and songs longer than 15 minutes are left out.
- **A DJ mix of any list of songs.** On a playlist, a radio, a mix, a card or Liked songs, slide Shuffle onto Play, as
  on an album.
- **The DJ mix bar.** While a DJ mix plays, slide up from the play button to shape it (Steady vibes, Steady build,
  Euphoric, Wind down) or stop it.
- **Genres by how songs sound.** With Siansa Beats, Search › Genres, each genre's page (with a short description) and
  genre radios go by what your songs sound like.
- **Scrobble to Siansa Beats.** Your listening history can live on your own server; Time machine reads it from there.
- **Settings › Services and Find a setting.** One page shows every service with a green or red dot and a switch, and
  Settings has a search box.
- **Dynamic colours on pages.** Artist, album and playlist pages take a calm colour from the cover, with one switch.
- **More ways to arrange Home.** Choose how cards are painted (Vivid, Soft, Plain or From the artwork), show any row
  or card as a shortcut grid, and keep favourite radios.
- **Play in the title bar** once a page's own buttons have scrolled away.
- **Android Auto: Like, Shuffle and Repeat** in the car's player, on the lock screen and in the notification.
- **A Bad blend button** (Settings › Help & feedback) to mark a blend that sounded wrong, for a report.
- **Artists with no releases of their own** show the songs they're on, and Play and Shuffle play them.
- **TV: a Sync pill on Home**, whose arrows turn while it syncs and go red if it failed; **Similar albums** with Siansa
  Beats too; and **Today's mixes** as a row of cards, one for each mix of the day.
- **Update ready.** When a newer Siansa is out, a notice at the top of Home says so; a tap opens Google Play or
  F-Droid, wherever you installed it from. Siansa looks once a day, on siansa.app, and sends nothing about you. Turn it
  off in Settings › Home page › Top of Home.

### Changed
- **Smarter blends.** Smart crossfade picks how to blend each pair of songs: a song that winds down fades into the
  next over its quiet end, a hard ending runs straight into a hard start, and long DJ blends of 32 bars are made.
- **Steady mixes stay steady.** They keep to the kind of music they started with, and go by how energetic a song
  feels, not how loud it is.
- **Shape your sound has a sound pad**: one dot for energy and speed, with dials that suit the mix.
- **Artist, album and playlist pages.** The title glides into the top bar, and the heart and Radio sit with the other
  buttons. Artist pages are more compact, with their release types in a bar of pills like Your Library's.
- **Your listening, Time machine and Sonic fingerprint share one look**, and Time machine picks a year from a list.
- **Settings, regrouped**: you and your services first, with shorter explanations and switches that work the same
  everywhere.
- **Home's menu has a new look.**
- **Song path no longer has "Follow the lyrics".**
- **TV:** genres, DJ mixes and artist photos as on the phone; Home is there at once when you come back to it; Siansa
  keeps far less on the TV's storage; Similar songs is a plain list; the lyrics have the screen to themselves; menus are
  pills; covers no longer move; and while a DJ mix plays, the logo in Now playing turns like a record.

## 1.1.0 — 2026-11-07

### Added
- Siansa for Android TV and Google TV: install Siansa from the F-Droid repo on your TV (or from Google Play once it's
  there) and you get the TV app, made for the remote. Your phone keeps getting the phone app.

## 1.0.0 — 2026-11-07

### Fixed
- **Play on showed what the TV was doing instead of its name** ("Casting: Run Away", "SHIELD Android TV"). Each
  Chromecast now shows its own name with "Chromecast" under it, or "Chromecast · speaker" and "· speaker group".
- **Siansa's TV screen took a while to appear after picking a TV with nothing playing.** It now shows as soon as the
  TV opens it and says "Connected. Pick a song on your phone." A song without a cover shows Siansa's icon on the TV
  instead of an empty square.
- **Ending a cast from the phone was logged as a Cast error ("status code 2161").** It now says the cast was ended from
  the phone.
- **Casting an Apple Lossless (ALAC) album ended the cast.** Songs in formats Chromecast and Google TV can't play,
  such as ALAC and other .m4a files, now go to the TV as MP3 320; FLAC, MP3, Ogg, WAV and AAC still go as they are.
- **After one failed start, the TV kept Google's plain screen until Siansa was restarted.** Only that one retry uses
  it now; the next time you cast, Siansa's own TV screen is tried again.
- **Songs in the queue showed blank while casting a long queue, and could stop the music.** Songs the TV doesn't
  describe are filled in from your queue on the phone, and a song nobody can name is left out instead of being
  played as an empty song.
- **A short network drop moved the music to the phone and straight back to the TV, losing most of the queue.** The
  music now stays on the TV while Cast reconnects, and only comes back to the phone if the TV doesn't return.
- **Casting was unsteady: songs from an old queue played, "Now playing" went blank, the player vanished from the
  phone while the TV played, and a long queue never reached the TV.** The queue now stays on the phone, and the TV
  gets the song playing with a few around it, kept topped up as it plays. A new list replaces what the TV plays in
  one go, the phone always shows its own queue, and the music comes back to the phone as it was.
- **Apple Lossless albums still went to the TV as MP3 in "Lossless".** Songs played from your library now get their
  file type from your server before they go to the TV, so ALAC is sent as FLAC and FLAC as it is.
- **The player vanished from the phone while the TV kept playing**, after starting new music during a cast. The phone
  now asks the TV for its queue again when it loses sight of it.
- **Closing Siansa on the TV with its Back button brought an empty queue back to the phone.** The queue comes back as
  the phone last saw it on the TV.
- **Some songs' artists stayed joined in one name** ("ID, Camo & Krooked") when Navidrome had given the joined name the MusicBrainz ID of one of the artists in it. Such a name is now split into its artists like other joined names.
- **Artists joined in one name were only split when they were album artists.** A name like "ID, Camo & Krooked" that's only ever a song's artist now offers its artists too. A part your library doesn't list is found on your server (Navidrome, Emby or Jellyfin), so "ID" on DJ mixes goes to the server's ID artist with its other songs; "ID" or "Unknown" with no artist anywhere isn't offered.
- **DJ blends no longer start half a minute early on a song that's still going.** A song without a steady beat but loud to its end, or two such songs one after the other, now get a short blend instead of the whole crossfade length, so the song isn't cut short and the next song's beat doesn't play over it. A quiet, beatless intro still slides in under the old song for the whole length.
- On Emby, albums whose cover is a cover.jpg or folder.jpg in their folder (and not inside the song files) now show it,
  on the album page, in lists and in the player. Emby keeps that picture on the folder, not on the album.
- On Emby, synced lyrics from .lrc files next to your songs now show. Emby sends them back empty when asked for
  them as they are, so Siansa now asks for them in a form Emby does send, with the same lines and times.
- **The app could crash in the background while playing.** When Android had taken playback out of the foreground (after a pause or a Bluetooth disconnect) and the notification then changed in the background, Siansa crashed. It now plays on, and the notification catches up on the next change.
- **DJ blends came in at the wrong time when the plugin couldn't hear a song's bars.** A song made on a grid (a whole number of BPM, steady) now has its downbeats and 8-bar phrases counted from its first beat, so the blend starts on a phrase and the next song comes in on the one.
- **Adding a music server stopped the music and left an empty server behind**, even when you never saved it. Now it's filled in on the Servers and services page and only added when you tap Save, without restarting Siansa; switch to it from its card when you want to use it.
- **Siansa said it was offline after Android restarted it in the background**, until you force-stopped it. It now looks again as soon as you open it, or as soon as Android lets it use the network.
- Text on the TV that was too dark to read, and buttons cut off at the bottom of album pages: an album's songs now
  come straight after its buttons.
- The TV's Home and Library jumping and losing the remote's place while the library synced.
- 5.1 and 7.1 songs (Dolby or DTS decoded on the device, or multichannel FLAC) played without their centre and
  surround channels, often missing the vocals. They're now folded into stereo, on the phone too.
- Gaps between Dolby Atmos songs sent to the receiver (a DJ mix, a live album): the output now stays open from one
  song to the next.
- Dolby Atmos songs in `.m4a` or `.mp4` files on the TV: they now always stream as the original file while passthrough
  is on, and a song the receiver can't take after all plays decoded on the TV instead of failing.
- Dolby Atmos songs one after another on the TV (a DJ mix) now keep the output to the receiver open from one to the
  next, so there's no gap while the receiver finds the signal again, and a song that stalls there is started again
  instead of switching to a converted stream without Atmos.
- Songs whose file says it's far longer than it is (some Dolby Atmos DJ mixes in `.m4a`) stopped at their end and
  didn't load the next song in time, so a gapless mix had gaps, and the end of a song could switch to a converted
  stream without Dolby Atmos. Siansa now goes by the song's length from your server, on the phone too.
- The TV's Now playing: the cover is blurred much more, on TVs without Android 12 too (an NVIDIA SHIELD showed it
  sharp), the page is calmer, with the other buttons round under the controls and their names shown as the remote
  reaches them, and it runs more smoothly.
- Buttons on the TV that looked joined to the one beside them when the remote was on them.
- The TV's tabs along the top go back to that tab's own page: Library from an album opened in it shows the Library
  again, not the album.
- The TV's Library and Home rows show six covers across instead of four or five, and the lyrics in Now playing can be
  scrolled with the remote.
- Pausing for most of a second when making a mix (Today's mix, a daily mix), on the phone too; and the TV uses less memory for covers,
  giving them back when the TV runs low (an NVIDIA SHIELD kept warning of low memory). The sleep timer is gone from
  the TV app.
- Liked songs on the TV showing nothing: they now come from your server, as on the phone.
- Typing on the TV: text fields open Android's own text box with the keyboard up (Search as soon as you reach it), and
  take what's typed or pasted on a phone with the Google TV app.
- Siansa's settings showing the Siansa plugin as 0.3.3 whatever version was installed (update the plugin to 0.5.6).
- On the TV (and phones low on memory), covers no longer all load again every minute or so, which made the app lag
  and fetch the same covers over and over. While Siansa is on screen it keeps half of them when memory runs low.
- While casting, skipping a song no longer jumps back to the song before for a moment (and no longer tells
  ListenBrainz or Last.fm about both songs).
- While casting in Opus or MP3, moving the seek bar now plays from that point instead of starting the song over:
  the server starts the converted song where you moved to.
- On Emby and Jellyfin, downloaded songs now play from the phone. Before, they still streamed from the server, so
  with no connection a downloaded album skipped from song to song without playing.
- Home's new albums notice took a while to appear after opening the app, and only showed after going to another page
  and back. It now shows as soon as your library has loaded.
- TV app: Dolby Atmos songs sent to the receiver now run into each other without a gap. Most Atmos files start with a
  short priming frame, and the output to the receiver closed and reopened before each of those songs.
- TV app: buttons on the settings pages (Test, Save, Remove, Show the log and others) now get the accent ring when the
  remote is on them. Before, they worked but nothing showed you were on them.
- The Library (on the TV especially) no longer stalls on albums with big animated covers. Lists used to download each
  animation whole, some of them 20 to 60 MB, just to show its first picture; now they read only the start of the file,
  and the animation downloads when you open the album or play it.
- TV app: Dolby Atmos songs that follow straight on from the one before no longer stop for a moment about 3 seconds
  in. Siansa took the silence in its own mix (the song goes to the receiver instead) for lost sound and started the
  song's stream again.
- TV app: songs no longer drop out for a moment in the middle (FLAC and other songs Siansa mixes) when the TV is busy
  or low on memory. The TV now keeps half a second of sound ready instead of an eighth of a second.
- TV: the remote moves through a login's boxes like through buttons, and down from the last one (such as the
  AudioMuse password) reaches the Test button under it and stays there. Press OK on a box to type in it; up or down
  while typing goes on to the next control.
- TV app: the remote now moves down from a text box to the button under it, so Test under the AudioMuse login (and
  the other Test and Save buttons under a login) can be pressed.
- TV app: API keys, tokens and passwords show as dots while you type them, not as plain text. Last.fm's API key is
  hidden too, on the phone and the TV.
- TV: Similar albums on an album's page found nothing ("AudioMuse doesn't know this song"). It now asks AudioMuse
  about one of the album's songs, as the phone does.
- Casting to a Chromecast or Google TV: the phone no longer sends the TV songs it already has at every song change,
  which made the TV's list longer and longer. If the TV's Siansa screen closes by itself, the phone joins the TV
  again and the music carries on there, instead of coming back to the phone paused.
- TV: the remote no longer skips the Test buttons under the AudioMuse and Koito logins: down from the last box goes to Test.
- **Smart crossfade: a loud outro without a beat no longer plays half a minute under the next song.** Only an outro that winds down gets the long blend after its last beat; one that stays loud is blended over its last few seconds, so two songs don't play loud together.
- On Emby and Jellyfin, renaming a playlist right after adding or removing songs no longer goes back to the old name
  a moment later.
- **TV: Dolby Atmos songs that run into each other no longer stall at the start of the next one.** A file that says it's longer than it is now plays to its real last frame, so the next song starts in step.
- **TV: no more freeze as a song starts.** Small things Siansa saves while music plays (covers compared, a mix's place, notices tapped) no longer hold up the screen.
- **TV: typing and pasting from your phone.** Text fields are the TV's own, in the page: OK brings up just the keyboard, with no box popping up, and the Google TV app's keyboard and pasting work as in other apps.
- **TV: Up next marks the songs Siansa added on its own** with a star, as on the phone.
- **TV: Now playing's buttons line up.** The round buttons under the controls (Like, Lyrics, Up next, Song radio, Song path) each sit right under a control.

### Added
- **Smart crossfades blend after the last beat.** When a song ends in a beatless outro, the next song now comes in right after the last beat, and the outro plays out underneath it with its own fade, the way a DJ would mix it. There's no beat to clash with, so it works whatever the two tempos are. Needs version 0.5.0 of the Siansa plugin for AudioMuse-AI. It doesn't measure your library again: songs are checked as they come up in what you play.
- **Sound quality for Chromecast.** Tap the cog beside a Chromecast in **Play on** to choose **Lossless** (the
  default) or **MP3 320**. In Lossless, Apple Lossless (ALAC) and other lossless files Chromecast can't play are now
  turned into FLAC by your server instead of going as MP3. Navidrome needs its "flac" transcoding for this; recent
  versions have it, and the docs say how to add it.
- **Play on a TV or speaker from Home**, with **Play on…** in the menu at the top of Home.
- **Put Home's menu in your order** in **Settings › Style › Home Menu**.
- **A Siansa screen on the TV when casting.** A Chromecast or Google TV now shows Siansa while it connects, then the
  song's cover, title, artist and album with a progress bar, instead of Google's black "Default Media Receiver"
  screen. The TV remote's play/pause, next and previous buttons work, and TVs that can play your original files (FLAC
  and so on) get them instead of MP3. Every Chromecast and Google TV is listed in **Play on**: one that can't show the Siansa
  screen gets Google's plain screen instead, and if the Siansa screen fails to start, the cast tries again with
  Google's by itself.
- **Your Stations: internet radio and podcasts.** A new Stations chip in Your Library. It shows your server's radio stations (Navidrome keeps a list), and you can add your own with + › Add station: a stream link or a .m3u or .pls playlist. Podcasts you add by their RSS feed (+ › Add podcast) are under the Podcasts chip. Stations play live, with what's on when the station says; podcasts open their episodes. What you add stays on this phone.
- **Sign in with an API key.** On an OpenSubsonic server that gives you an API key (such as newer Navidrome), enter it instead of your username and password under Settings › Servers and services. Siansa uses it once your server says it takes API keys, and Test and Save tell you plainly when it doesn't.
- **Android Auto.** Siansa now shows up on the car's screen: browse Home (your mixes, mood radios and recently
  played), Playlists, Albums and Artists, search by typing or by voice, and play. Picking a song plays its whole list
  from there. Installed from F-Droid, GitHub or Siansa Dev? Turn on "Unknown sources" in Android Auto's developer
  settings once, as the Playback page of the docs shows.
- **More of Siansa on the TV.** The TV app's Home now has Today's mix, your mixes, radios, Rediscover, Jump back in and
  the other rows of your phone's Home, in the same order. The Library has liked songs and genres. Songs have Play next,
  Add to queue, Like and song radio. Now playing has Like and Up next.
- **Favourites on the TV**: favourite albums and artists in the Library, and a heart on album and artist pages.
- **Artist pages on the TV**: top songs, albums and similar artists, with Play, Shuffle and Artist radio; artists,
  genres and albums on other pages open them.
- **Several servers and users on the TV**: switch between them, add one, and pick whose music and which libraries
  show, under Settings.
- **Lyrics and song radio in Now playing on the TV**, over the cover blurred as on the phone, and today's daily mixes
  on Home.
- **AudioMuse's song path and song alchemy on the TV**.
- **Animated covers on the TV**, in Now playing and on album pages, and playlists' own covers from the server.
- **The TV opens Now playing when a song starts** (it can be switched off under Settings).
- **Settings on the TV**: servers, library sync, playback, streaming quality, mixes, scrobbling, colours and help,
  the same pages as on the phone.
- **AudioMuse on the TV**: Your sound and Discover for you among your mixes, sound radios, similar songs, and songs
  that sound like a few words you type or say in Search.
- **Skipping within a song on the TV**: rewind and fast forward on the remote work anywhere, and the progress bar in
  Now playing takes left and right for remotes without them.
- **Report a problem from the TV.** Debug logs are on in the TV app from the start, and a report sends the log the
  way the phone does.
- **Set up the TV with your phone's services too.** When you sign in the TV with its QR code, a tick box on the phone
  also sends AudioMuse, the AI service, Audiobookshelf, Last.fm and ListenBrainz (whichever are set up), so the TV
  has them without typing.
- **Siansa for Android TV and Google TV.** A TV app of its own that plays from your server without a phone casting
  to it, built for the remote: Home rows, your Library, Search (by voice too) and a big now playing. It installs next
  to the phone app and never replaces it.
- **Sign in the TV from your phone.** Scan the code on the TV, tap Open in Siansa, and your phone sends the TV your
  server and login over your home network. Typing it in on the TV still works.
- **Audio passthrough on the TV.** Dolby Atmos and other Dolby and DTS music can go unchanged to your AV receiver or
  soundbar: Settings › Audio passthrough on the TV.
- **Add to playlist, Song details and Stop the mix on the TV**, in Now playing (under More) and in a song's actions, as
  on the phone. A new playlist's name is typed in Android's own text box, so a phone's keyboard works there too.
- **Slide from the play button** in now playing to start something from the song playing: up for a DJ mix, down for a
  Steady radio, left for a song path and right for songs that sound like it. Only the way you slide shows its choice,
  and a tap and a press-and-hold do what they did. Change what each way does, or switch the slides off, under
  Settings › Style › Now playing.
- While a DJ mix plays, the play button has record grooves in its own colour.
- TV app: Dolby Atmos and Dolby Digital Plus songs sent to your receiver can play louder, so they match your other
  music at the same volume. Pick 3 to 12 dB under Settings › Playback › Dolby songs on your receiver. The sound itself
  isn't changed: the receiver just turns them down less.
- Liked songs can be a notice at the top of Home, a tap away. It's off to begin with: turn it on under Settings ›
  Notices and Cards › Notices, as Automatic or Pinned.
- Hide the title of any section of Home: in Arrange Home, tap a section's cog and turn off Show its title. The section
  keeps its place and spacing, just without the heading above it.
- Slide right from an album's Shuffle all the way onto Play for a DJ mix of the album: all its songs, in an order that
  blends well, with DJ blends. It doesn't always start from the same song. Play turns into a record while the mix
  plays. Needs AudioMuse-AI.
- Settings › Style › Now playing › Dynamic colours: the seek bar, the Play button and where it plays take the colour
  of the cover of what's playing, fading from song to song. They're always easy to see, whether the cover is dark or
  light; a black and white cover keeps your theme's colour. Off at first.
- TV: hold left or right on the remote in Now playing to wind back or forward through the song, faster the longer you hold. A press still skips.
- TV: Search shows your recent searches, radios and your genres before you type, as on the phone.
- **TV: notices on Home**, as on the phone.

### Changed
- **Artist radios use AudioMuse-AI.** With AudioMuse-AI set up, an artist radio (from Home or an artist's page) plays songs that sound like the artist, with one of their own every fourth song. Before, it only used your music server's similar songs, and played just the artist's own songs when the server had none. Without AudioMuse-AI it still uses the server's similar songs. In the queue, the songs AudioMuse-AI picked carry its mark, as a song radio's do.
- **More DJ blends are beat-matched.** House, techno and drum and bass made on a fixed tempo were often judged "not steady enough" and got only a short join. With the new audio engine they're now beat-matched over your blend length.
- **Opus for Chromecast and DLNA.** Songs converted for a Chromecast now go as Opus 320 instead of MP3 320: better
  sound for the same Wi-Fi. **Sound quality** (the cog beside a Chromecast in **Play on**) now has **Lossless** (the
  default), **Opus** and **MP3 320** (for older TVs and speakers that can't play Opus). A TV that can't play Opus
  switches to MP3 320 by itself. DLNA TVs and speakers that list Ogg among their formats get Opus too, and MP3 320 if
  they don't start an Opus song.
- **Smart crossfade: cold ends.** When a song ends loud and the next one starts loud, they no longer overlap for a moment (which sounded like a mistake). The first song plays to its last sound, then a short pause, then the next song from its start, as a radio DJ would. When both songs keep a beat (dance music), there's no pause: the next one starts right as the first ends. Only when both are hard: every other blend is as before.
- **The crossfade length says what it does with Smart on.** A line under the slider explains that it's the longest a fade can be: most fades are shorter, because the songs decide, and the full length is only used for songs not measured yet and for quiet intros without a beat in DJ blends.
- **A new song radio starts as Steady vibes with no surprises.** The shape and surprises you pick still apply while it plays, but each new radio starts calm and close to the song again. No surprises is also the default now.
- **A fresh install uses Siansa's own colours**, with grey pages and cards and the accent matching the theme (Siansa's amber). A theme you already picked stays.
- **DJ blends with a beatless intro or outro run your whole crossfade length.** When one of the two songs has no beat at all, there's nothing to clash with, so the next song now comes in under the old one over the full length you set, instead of a join of a few seconds.
- **Echo at the end and Keep the key are off for now** and no longer in Settings › Playback. DJ blends play plain, and the next song's pitch follows its speed, by at most a fraction of a semitone.
- **One menu at the top of Home.** The button beside the dice now opens a short column of round buttons under it: **Play on…**, **Sources** and **Arrange Home**, each with its name beside it. Each opens its usual menu. Press the button and slide down to one to open it in one go. While something plays on a TV or speaker, Play on… is amber and the button shows a small dot.
- **The dice rolls.** Tap it and it tumbles, keeps turning while it finds a song, and lands on a new face when the song starts.
- **A cleaner top of Home.** The greeting is gone: the notices are now the top of Home, with the menu as a round button at the end of their row, the chips' height and in line with them. Its lines are always amber, and it has a thin amber ring while the source filter hides something. The menu now opens a little further from the screen's edge.
- **The dice is in Home's menu.** **Roll the dice** is the first option under the round button; the dice tumbles in the button while it finds a song.
- The notices are no longer in Arrange Home, since they're always at the top.
- In the queue, swipe a song to the left to take it out (it was to the right), and to the right to play it next. The
  icon on the strip moves a little once it's done, and so does the queue icon when you swipe a song into the queue
  from any list.
- Starting a song radio, Steady and DJ each have an icon (a wave and a turntable) and no longer a description under
  them, so the choice is clearer.
- Settings › Playback › Crossfade and levelling has a link to the docs on how mixing works.
- **Start song radio** is now called **Start a mix**, and Stop song radio **Stop the mix**.
- The new albums notice counts the albums added in the last 30 days (it was the last three).
- Sliding from the play button now shows the choice's name in the middle of the cover, which blurs behind it, so your
  thumb no longer hides it. It's faint with "Slide a little further" until you're far enough, then lights up with
  "Let go to start". The icon beside the play button stays.
- Home's shortcuts are now just what you played last, newest first: Liked songs is no longer pinned first (it shows
  when you've played it). Choose how many shortcuts Home shows, from 2 to 8, under Settings › Style › Home.
- TV app: an artist's page shows their top three songs, with Show all for the rest, so their albums are only a few
  presses down.
- TV app: animated covers are off from the start, which makes the TV quicker. Turn them on under Settings › Animated
  covers.
- TV app: pages switch at once, without fading, so moving around feels quicker.
- TV app: Time machine is no longer in the Library for now. It took the TV several seconds to show and could make the
  music drop out. It's still on the phone.
- TV app: covers take half the memory, load a few at a time and appear without fading in, so pages fill and move more
  smoothly.
- TV app: Home and the Library stay still while your library syncs, and are read again once it's done. Rows that
  didn't change aren't drawn again, and Random picks keep their albums until you open Home again.
- Home's menu is easier to read: while it's open, the page behind it blurs a little and darkens, so the names of
  Play on…, Sources, Arrange Home and Roll the dice stand out. Phones before Android 12 darken it a bit more instead.
- Sliding from the play button now dims the seek bar and the bottom row (lyrics, Play on and the queue) too, and
  sliding down hides Play on completely so it doesn't peek out behind the choice. Sliding up puts the choice right on
  the seek bar.
- An album's buttons: add to a playlist and Download on the left, Similar albums, Shuffle and Play on the right, with the
  first song close under them. The add to queue button is gone from the album's page, and so is the separate "Continue
  from" button: Play itself carries on where you stopped, with a ring for how far you got, and the details line says
  "Continue from 8". Hold Play to start from the first song.
- TV: Now playing is as simple as the Chromecast screen: the cover, the song, its artist and album, and a thin line for
  the time, with Siansa's logo in the corner. OK plays and pauses, left and right skip, and down opens a menu with
  everything else (like, shuffle, repeat, lyrics, up next, start a mix, going to the artist or album, and more).
- TV: the Now playing chip at the top of the pages has a wave that moves while the music plays.
- TV: Similar albums and the other pages with many albums show six covers across, as the Library does.
- TV: an artist's page shows their albums, EPs, singles and DJ-mixes each in their own row, as the phone does.
- **A new audio engine.** Every song now plays through one output that Siansa mixes itself, so crossfades and DJ blends stay exactly in step, beat-matched blends hold their beat, and cold ends and blends after the last beat sound the way a DJ would mix them.
- Dynamic colours on now playing look more like the cover: the colour is the one that fills most of it, so a sepia cover with a red light in it gets tan instead of red and muted colours stay muted, and a black and white or grey cover gets silver instead of your theme's colour.
- TV: rows with only a few covers fill the screen as wide cards, Home's Today's mix, Shuffle, Liked songs and notices are one bar of pills (the Library's shelves too), and an album's artists, genre and label are plain words, with Play and the other buttons in line under them.
- With Dynamic colours on, the filled heart of a liked song in now playing takes the colour of the cover too, like the seek bar and the Play button.
- **Your Library remembers list or grid for each view.** Playlists, Albums, Artists and the rest each keep the look you picked, until you change it, also after Siansa restarts.
- **The log notes how songs blend.** It now says what the crossfade, blend length, beat-matching and bass swap are set to when Siansa starts, and each time you change one, so a report shows which settings a blend was made with.
- **The mini player starts with Play or pause, Next song and Add to playlist.** Cast moved to Home. A layout you already set up stays as it is.
- **Settings, tidied for v1.0.** **Servers and services** is now **Connections**. **Playback** now has the streaming quality and the book player's skip buttons; the separate Audiobooks and podcasts page is gone (your Audiobookshelf server is under Connections). **Streaming and data** is now **Data** and has everything that was under Downloads: your downloads, how they download, the storage limit, and the covers kept on the phone. The **Home** group's pages are now **Notices and Cards** and **Auto Generated Mixes**.
- **Beat-matched blends** are no longer marked experimental.
- **Radio stations show their logo.** Siansa looks up each station's picture once (on Radio Browser, a free list of radio stations, or on the station's own website) and keeps it, so stations no longer all show the same radio icon. It shows in Your Library, in the player, in the notification and on the lock screen.
- **Stations can be edited.** Tap ⋮ › Edit next to a station to change its name or link, or to give it a picture link of your own. For your server's stations you can set the picture.
- **Stations and podcasts sit right in Your Library.** The Stations chip lists your radio stations straight away, without a separate Your Stations card, and podcasts you add by their RSS link are under the Podcasts chip with your other podcasts. Add them with + › Add station or Add podcast at the top of Your Library.
- **Siansa 1.0.** Out of beta, with a new audio engine that mixes every song itself, so crossfades and DJ blends stay exactly in step; slides from the play button for a DJ mix, a radio, a song path or songs that sound like the one playing; a DJ mix of any album; Android Auto; Siansa's own screen on a Chromecast or Google TV; internet radio and podcasts in Your Stations; and Siansa for Android TV and Google TV, in beta.

## 0.51.1beta — 2026-11-02

### Fixed
- **Stopping during a crossfade left the old song playing**, with nothing on screen to stop it. A fade now ends with the player, when the queue is cleared or another song is chosen.

### Changed
- **Beat-matched blends are off by default.** On many phones they still drift out of step; turn them on in Settings › Crossfade and levelling › Beat-matched blends. If you already chose DJ radio or Everywhere, that stays.

## 0.51.0beta — 2026-11-02

### Fixed
- **DJ blends stuttered or came in late.** The next song is now loaded a minute ahead, so it no longer starts a blend cold (it began up to 400 ms late and off the beat). A song sped up or slowed down for a blend is resampled, like a DJ's pitch fader, instead of stretched in time, which could stutter on drums.

### Added
- **Keep the key** (Settings › Crossfade and levelling › Beat-matched blends, off): keeps the next song's key through a blend by stretching the sound instead.

## 0.50.1beta — 2026-11-02

### Fixed
- **Swipe to remove from the queue goes the other way now.** Swipe a queued song to the right to take it out: the
  reverse of the swipe that adds a song. The red strip shows behind the song as it slides, like the amber one when
  adding, instead of filling the whole row.
- **Emby and Jellyfin: album pictures were missing from lists.** An album whose art is in its song files rather
  than in the album folder showed its picture on its page and in the player, but not in Home, Your Library, search
  or an artist's albums. Those lists now show the first song's picture too.
- **Beat-matched blends still began a touch out of step.** The phone reports a wrong position for a few seconds
  after a jump; the silent copy of the song going out, and the next song after it comes in, are now judged only
  once the position is real. The copy starts 14 seconds ahead instead of 8 and is nudged into step in one measured
  move rather than chased.
- **The log said a song started playing minutes after it was chosen** when it had run straight on from the last
  one; it no longer counts from the wrong moment.

## 0.50.0beta — 2026-11-02

### Fixed
- **Beat-matched blends often came in with a hitch and stayed a touch out of step.** The silent copy of the song
  going out that takes over at the blend used to chase the one you hear and overshoot, and the next song was judged
  (and jumped) on a position that wasn't real yet, so many blends began off and were heard as two kick drums. It
  now gets in step with one or two measured jumps and a slight nudge over a longer run-up, the next song is jumped
  into step once at most (after a stall once more), and a blend may start a bar late rather than out of step.
- **Drum and bass and other tracks read at half the tempo got blends twice as long as set.** Tempos are now
  counted the way a DJ counts, so 16 bars are 16 bars.
- **Tracks of a continuous mix ("(Mixed)", "DJ Mix", "Mixed by") were beat-matched over the mix already in them.**
  They're no longer beat-matched; into and out of one the blend is short, and within the mix the tracks run on.
- **A big change of tempo (more than 4 %) was heard for half a minute.** Such blends are kept to 8 bars.

### Added
- **Bass swap** in Settings › Playback › Crossfade and levelling › Beat-matched blends (on by default): over the
  first half of a blend the old song's bass is taken away as the new song's comes in, as a DJ does with the EQ.
- **Take songs out of the queue.** Swipe a song in the queue to the left (the swipe that adds a song, in
  reverse, behind a red strip) or pick **Remove from queue** from its ⋮ menu. **Remove songs up to here** in that
  menu clears everything before that song, so it comes next.

## 0.49.0beta — 2026-11-01

### Fixed
- When the Siansa Analysis plugin isn't installed on AudioMuse, Similar albums now says so, instead of "AudioMuse
  doesn't know this song". Home no longer asks that server for similar artists on every visit while it's missing.
- On Emby and Jellyfin, an album with no cover of its own now shows its first song's cover on its page, as the
  player already did, instead of an empty square.
- **Beats clashed in some DJ blends.** A song queued while another played (a radio just started, a reshaped mix)
  had no measured start yet when its blend was planned, so it got a long fixed blend that ignored its beat; its
  measurements are now fetched as soon as it's queued. A song that ends on a beat no longer blends at length into a
  song that hasn't been measured, nor into one that starts on a beat it can't be matched to (often drum and bass,
  whose breaks rarely read as steady): the blend is short. A beat-matched blend into a short song is laid over
  fewer bars instead of being blended out of step.
- **A flutter after a DJ blend.** As the next song eased back to its own speed it changed speed every 200 ms, and
  each change can be heard. It now eases back in about 20 steps.
- **Cover rows: no arrow beside the card's title**, as on Home's other titles; tapping the title still opens it.
- **Cover rows: the dots under the card follow your swipe.** They stayed on the first column.
- **Drum and bass was never beat-matched in DJ blends.** The Siansa plugin read its tempo at two thirds (113 BPM for
  170), with the beats off the music. Plugin 0.4.2 reads it right and measures every song's beats again in the
  background; update it in AudioMuse-AI.

### Added
- **Cover rows for Home's own sections.** The look picker in Arrange Home (the cog on a section) now offers Cover rows,
  the look custom cards got in 0.48: covers with their details beside them, three to a column. Albums show their song
  count and year, and their cover plays them; books and podcasts show how far you are; a radio or genre shows its colours.

### Changed
- **Home's notice chips look like Your Library's chips**: the same round pills, without an ×. A notice kind you set to
  **Pinned** in Settings › Home › Notices now always shows and is never pushed out by other notices; the automatic
  ones come and go as needed and fill the places left.
- **Changing a DJ mix's shape moves the very next song.** A build or a wind down now takes about eight songs and a
  euphoric climb three, however many songs the radio has queued. Spread over all of them (up to 30), the next song
  hardly changed and the shape took hours.
- **Settings › Home has just Notices and Cards.** The source filter and Arrange Home are on the button at the top of
  Home.

## 0.48.0beta — 2026-11-01

### Fixed
- The Shuffle row in now playing's menu no longer shows a stray purple "MENUSHUFFLE" label.
- With large text, a menu item whose name wraps to two lines is no longer cut off.
- **Shaping a DJ mix now changes the very next song.** Picking a shape or surprise looks again at the radio's songs
  and a fresh lot like the one playing, so the next song follows the new shape (calmer for a wind down, brighter for
  euphoric), with songs that don't fit taken out and new ones put in. Before, it only reordered the songs already
  queued, so the next one often stayed the same.

### Added
- **Cover rows, a new look for your own cards.** Each row is a cover with who it's by, what it is and how long it is
  beside it, three to a column; swipe sideways for more. Tap the cover to play or carry on, tap the row to open it,
  and ⋮ (or press and hold) for more.
- **Cards of audiobooks and podcast episodes.** A custom card can now hold Audiobooks, Podcast episodes (the newest
  of your podcasts) or Keep listening (books and episodes you're partway through) from Audiobookshelf. They show as
  Cover rows, with how far you've got along the bottom of each cover.
- **Notices on Home.** A row of chips at the top of Home when there's something to say: the library sync failed, a
  book or episode to carry on with, new albums in your library, last month's report in the first week of a month,
  and new artists for you. Tap one to open it, or its × to hide it. They're ordered for you by default; in
  Settings › Home › Notices you can hide the row, or pin, keep automatic or turn off each kind.

### Changed
- **Settings are grouped and reordered**, so each setting is where you'd look for it. The start page has six groups:
  Sources, Listening, Home and mixes, Look, Your listening and App.
  - **Streaming and data** (new) has the streaming quality and loading songs ahead, both moved from Playback, and the
    song cache.
  - **Audiobooks and podcasts** (new) has the book player's skip buttons.
  - **Home** (new) opens the source filter, Arrange Home and Cards.
  - The image cache moved to Downloads, next to Download all covers. Animated covers moved to Style. Storage is gone.
  - What's new is in About. The Time Machine's "songs not in your library" switch is also in Scrobbling and history.
  - Connections is now **Servers and services**, Daily Vibe settings **Mixes and vibes**, Scrobbling **Scrobbling
    and history**, and Backup **Backup and restore**.
- **Settings sections start open.** Tap a heading to fold it; it stays folded the next time you come back.

## 0.47.0beta — 2026-10-31

### Fixed
- **DJ blends no longer cut or flutter at the start.** The next song is sent ahead by what this phone really needs
  (about 60 ms, not 150), a near miss is corrected by speed instead of a jump, and the speed is only nudged by up to
  1 % and only when it matters, so the beats come together without a pitch wobble.

### Added
- **Today's mix has its own settings**, at the top of Settings › Daily Vibe settings. **Auto update** on keeps it
  following the time of day; off keeps the mix you last made with ↻ until you press it again. **Songs**, **Surprise**,
  **Leave out most played** and **Days before a repeat** can be set for Today's mix on their own, or left to the vibe
  that makes it.

### Changed
- **Repeat and Add to playlist in now playing give a short buzz** when pressed, like swiping the mini player. It
  follows your phone's touch vibration setting.
- **Settings pages are in sections that fold.** Each shows its heading and what's set, and opens with the arrow on the
  right, as Connections does: Playback, Crossfade and levelling, Scrobbling and Storage.

## 0.46.0beta — 2026-10-31

### Fixed
- A DJ blend no longer gives up when the end of the old song is still loading at the moment it should start: it waits a moment for it, so the next song blends in instead of coming in with a cut.

### Added
- **Choose the colour behind everything.** Settings › Style › Themes › Pages and cards: Grey, Warm grey, Blue grey,
  or Match theme for the colour scheme's own tinted backgrounds (Siansa's purple among them).

### Changed
- **Pages, cards, menus and sheets are grey now**, like Spotify, instead of tinted purple. That's the now playing ⋮
  menu, Home's tiles and cards, and the Your listening pages too.
- **Swiping the mini player to change the song gives a short buzz**, so you feel the song change. It follows your
  phone's touch vibration setting.

## 0.45.0beta — 2026-10-31

### Added
- **DJ radio mixes phrase on phrase, like a DJ.** With the Siansa plugin 0.4.0, which finds the phrases a song is built from (its 4 or 8 bars), a beat-matched blend starts where a phrase of the song going out starts, the next song comes in on its first phrase, it lasts whole phrases, and the song going out is let go at the end of a phrase instead of wherever it happens to stop. Songs the plugin hasn't measured again yet blend bar on bar as before.
- **Echo at the end of a DJ blend.** Over the last bar the old song rings out in a hall, as a DJ echoes a track out, so the join is softer. On by default under Beat-matched blends; off if you'd rather not.
- **Blend length for DJ blends**: 4, 8 or 16 bars (8 by default), apart from the crossfade length, so ordinary fades can stay short while DJ blends run long.

### Changed
- **Smoother beat-matched blends.** The next song is no longer jumped into step once it can be heard (a jump is a cut in the sound); its speed brings it in step instead, and one odd position reading no longer sets it off. The old song is handed to the fade only when its two copies are in step, so the handover doesn't swish.
- **Crossfades up to 30 s** (was 12), for long, slow fades.
- A DJ blend now starts on the bar before its length rather than after, so it doesn't lose a bar when a song's end isn't on a bar.
- A quiet build-up that keeps a steady beat is laid on the old song's beats too, so when its drums come in they're in step.

## 0.44.2beta — 2026-10-31

### Fixed
- **DJ blends no longer stop a moment after they start.** When the next song came in a little off the beat, Siansa
  nudged it into step, then took that for you skipping and ended the blend at once.
- **The next song comes in on the beat.** Siansa now learns how long your phone takes to start it at a point, and
  starts it that much earlier.
- **Crossfades no longer stumble as they begin.** The fading song is now exactly in step when the fade takes over,
  instead of repeating a sliver of it.

## 0.44.1beta — 2026-10-31

### Fixed
- Similar songs, similar albums and radios now work for the songs of another user shown with yours (for example your kids' library): their songs go to AudioMuse under that user's own "Server name in AudioMuse".
- **"Your Library" was cut off in the tabs with a larger font.** The tab names now get a little smaller to fit.
- **Short albums left an empty gap at the top when scrolled.** A single's page now scrolls its cover away like a long
  album's: the title comes up under the title bar, and the spare room is below the songs.
- **A big animated cover could stay still for good.** When your server took too long to make its small version the
  first time, Siansa showed the cover still and kept it that way. It now asks again the next time it starts.
- **Home's source filter:** after a sync, the libraries sit just under the sync line, with no extra gap.
- **Custom card rules:** the ways of comparing (contains, is…) sit evenly between the rule's name and its value.

### Changed
- **Now playing scrolls as one page.** The small bar that appeared at the top when you scrolled down is gone: it
  showed the heart and pause button twice and half-covered the song's title. Scroll back up for the controls.
  About the artist and About this song now take a deep shade of the cover's colour instead of the same purple for
  every song.
- **"Speaker plays the queue" is gone.** On the JBL Bar it still paused a few seconds between songs, the same as
  without it, so it brought nothing. TVs and speakers that take the next song ahead still play without gaps.
- **A new app icon.** Siansa's sound bars in frost and amber, with a reflection under them, between its double half
  circles, on black.
- **Siansa starts in Mono with an amber accent,** to match the new black icon. If you picked a theme yourself in
  Settings › Style › Themes, it stays as it is.
- **Play button cards on Home only play from their ▶.** Tapping anywhere else on the card opens it, so it no longer
  starts playing by accident, and the arrow at the end is gone.

## 0.44.0beta — 2026-10-31

### Fixed
- Shape the mix: "Surprises" no longer breaks over two lines next to its slider.
- Albums, playlists and mixes with only a few songs: the cover now fades away fully and the title bar turns solid when you scroll to the end.
- Now playing: when you scroll down, the page now fades in under the small header, instead of a cut-off line of text showing below it.
- Arrange Home: the spacing step's name ("Compact") no longer breaks over two lines.
- Tiles, banners and cards no longer break a long word in two ("Melanchol / y"): the title gets a little smaller instead.
- Light mode: the tabs at the bottom are easy to see again; the bar behind them is now light too.
- Rearranging the nav bar and mini player buttons no longer gets stuck after the first move: rows make room every time.
- Arrange Home: holding a row near the top or bottom scrolls the list, so a row can be moved anywhere.

### Added
- Custom cards: song cards can now use **Play count**, and song and album cards get **Played** (when it was last played, for example "not in the last 90 days") and, for songs, **Times skipped**. Most played puts a song's own plays first.
- Settings › Style › Phone's top bar: keep it see-through, make it black, or hide it for full screen (swipe down from the top to see it for a moment).
- Play on a speaker: LinkPlay speakers (JBL Bar, WiiM, Arylic and others) can play the next few songs by themselves, so songs follow without the usual few-second gap. Experimental: turn it on with the cog beside the speaker.
- Jellyfin (10.9 or later) as a music server, alongside Navidrome and Emby: browsing, playback, playlists, favourites, play history, "now playing" on Jellyfin and lyrics.

### Changed
- Settings › Connections: every server's card now shows its address and login, so you can change a server that isn't in use without switching to it first.
- Chromecast: the TV or speaker now loads the next song before the current one ends, so songs follow each other with little or no gap.
- Home › Source filter: a **Sync all** button, Audiobookshelf listed with your music servers, and each sync shown on one small line under the server, with a single tick when it's done.

## 0.43.0beta — 2026-10-30

### Fixed
- Time Machine finds more of your songs in your library: a remastered, mono, single or "feat." version of a song, a title with or without its apostrophe, and "Beatles" for "The Beatles" now count as the same song, on any album, instead of "Not in your library".
- Search finds names with an apostrophe when you type them without one: "Im looking" finds "I'm Looking Through You", "dont" finds "Don't".

### Added
- Shape the mix: while a DJ song radio plays, the queue has a choice of Steady vibes, Steady build, Euphoric or Wind down for what the energy does over the next songs, and a Surprises slider for how far the mix may stray. Each change reorders the songs not yet played. The same shape applies to Keep playing in DJ mode.
- Change the look of any section on Home: in Arrange Home, the cog on a section offers the custom cards' looks (Tiles, Banner, List or Play button) as well as its own. A banner or play button plays the section where it can, such as today's mix or a row of albums. Your cards keep their own looks; their cog opens Settings › Cards.
- Custom cards can now be built from rules that keep or leave things out: each rule compares a song title, album, artist, genre, record label, release type, year, length, plays, date added, favourite or compilation ("contains", "doesn't contain", "is", "isn't", "at least", "between"…), and a card keeps what matches every rule or any of them. Cards can now list whole albums too, for example every 2024 album on one record label, and be sorted (random each day, newest, recently added, most played, A to Z) with a limit on how many. Cards are made and changed on a page of their own in Settings › Cards; cards made before keep their rules.
- Mix titles and sound searches can now be written by OpenAI, Anthropic, Google Gemini, Mistral, Groq, Ollama on your own network, or another service with an OpenAI-style API, as well as OpenRouter. Pick one in Settings › Connections › AI.

### Changed
- Settings › Users and Settings › Connections are now one page, Settings › Connections. Under Servers, each music server login has its own card with its address, login, the name shown in Siansa, its name in AudioMuse-AI and its library sync, followed by Audiobookshelf and Add a music server. Under Services are AudioMuse-AI and AI. Each card folds open with its arrow and starts folded.
- The loudness target (−18 or −14 LUFS) now also applies when songs are levelled by their ReplayGain tags alone, not only with the Siansa plugin. At −14, tagged songs play 4 dB louder than their tags say, but never louder than the file itself or past their peak. The choice now shows whenever levelling is on.

## 0.40.0beta — 2026-10-29

### Added
- Beat-matched blends in DJ radio (experimental). When two songs both keep a beat, the next one now starts on its first downbeat, on a bar of the song going out, and plays a touch faster or slower so the beats keep time through the blend, like a DJ mix; afterwards it eases back to its own speed. Two beats that can't be matched get a short blend instead of a long clashing one. Needs the Siansa plugin 0.3.0, which measures each song's beats; Settings › Playback › Crossfade and levelling › Beat-matched blends turns it off or on everywhere.

## 0.39.1beta — 2026-10-29

### Fixed
- **A cover replaced on your server now shows in the mini player, now playing, the lock screen and the notification too**, after the next sync. Before, those kept the old picture while the album page showed the new one.
- Play buttons on album, playlist, artist, custom card, Time Machine, report and fingerprint pages now turn into Pause while their songs play, and pause them instead of starting over.

## 0.39.0beta — 2026-10-28

### Fixed
- **Music on a DLNA speaker or TV now comes back to the phone, paused, as soon as you leave its Wi-Fi.** Before, Siansa could keep showing the speaker for a minute or more after it was out of reach. A speaker that stops answering is also let go after about 15 seconds, and a short note says so.
- **A podcast's progress bar now shows the episode you're on and moves as it plays.** It showed full with "0 min", or "47 min of 0 min".
- **Episodes without a season or number no longer show "S E".**
- **Smart crossfades no longer play the silence or the long fade-out at the end of a song.** The next song comes in where the song really ends: dead air is left out, and a long fade-out is cut once it's quiet, so the next song blends in while it's still fading. A silence mid-song, a quiet passage or a soft ending that stays at one level is never cut.

### Added
- **The song cache can be switched off.** Settings › Storage › Song cache › Off: no song is kept on the phone once it has played, and the songs already cached are removed. Loading songs ahead still works, for 1, 2 or 3 songs (Settings › Playback); each is removed once it has played.
- **Custom cards on Home.** Settings › Cards › Custom cards: make cards of your own and pin them to Home's new Your cards section. Give each a name, pick its look (song tiles, an album row, a banner, a song list or a play button) and where its songs come from: your library, by genre, years, artist, album, words in the title or favourites, or a sound described to AudioMuse-AI. Change a card any time, or take it off Home with its switch.
- **Podcast episodes show what they're about.** On a podcast's page, the arrow beside an episode unfolds its own description from Audiobookshelf: the guests and a short summary.

### Changed
- **Settings › Made for you cards is now Settings › Cards**, with Made for you and Custom cards on one page.
- **Book and podcast pages look like album pages.** The cover sits in the middle with its colours behind the page, the title and author read the same way, Audiobookshelf's description is at the top (tap it for the rest), and the buttons are the album page's: download, a ✓ to mark it finished (✕ to take that back) and the big round Play, which pauses while it plays.

## 0.38.5beta — 2026-10-28

### Fixed
- **Moving a section to the top in Arrange Home made it vanish.** It now stays in view at the top while you drag it.

### Changed
- **The F-Droid repository is now called Siansa and shows the Siansa icon** on the Repositories page of the F-Droid app, instead of "Siansa beta" with a QR code. Siansa's page in F-Droid now shows its open-source licence (GPL 3) and links to the source code, issues and changelog on GitHub.

## 0.38.4beta — 2026-10-28

### Fixed
- **Music no longer ends with a crash when the connection gets slow in the background.** The song now waits for data and carries on when the network is back.

### Changed
- **Problems you report from the app now open on Siansa's GitHub page.** The docs and the full list of changes are there too, and the links in About and What's new go there.

## 0.38.3beta — 2026-10-28

### Fixed
- **Only one mini player at a time.** The bar shows whatever you started last, music or a book or podcast.
  Pausing keeps it there; stopping it leaves no mini player, instead of the other one appearing from behind.

### Changed
- **Now playing and the book player open and close more smoothly.** The mini player fades and recedes as the
  player rises over it, and comes back the same way as the player goes. Swipe up on the mini player to open it,
  and both follow your finger: a hard swipe is quick, a gentle one settles.

## 0.38.2beta — 2026-10-27

### Changed
- **Siansa is open source**, under the GNU GPL version 3 or later. The code is at github.com/echovaultstudio/Siansa.
  Releases now come from Google Play's beta and the F-Droid repository, not as a download from GitHub.

## 0.38.1beta — 2026-10-27

### Fixed
- **Podcasts wouldn't play from Home or their page.** The ▶ said the podcast had no audio files; it now plays the episode you were in the middle of, or the newest one.
- **A book's mini player came back over the music's.** When a book or podcast couldn't start, its mini player stayed and popped up in front of the music's whenever a song paused. It's gone now, and starting music pauses a book, like a book starting pauses music.
- **Siansa could close when Audiobookshelf was removed.** A book shown on Home or its page now shows a plain cover
  instead.

### Changed
- **The time machine and Your listening open much faster.** A finished month or year is kept on the phone and
  shows at once; the current one shows what it had and then updates with the latest plays. The listening clock now
  counts every play of a year, not just the last 5,000.

## 0.38.0beta — 2026-10-27

### Added
- **About in Settings.** It shows the version and links to the open-source licences of the libraries Siansa is
  built on, the docs and the privacy policy. The licences also have their own page on siansa.app.

### Changed
- **The time machine shows the whole picture of a month or year**, as Your month does: minutes, plays, artists and
  songs at the top, your top artists with their plays, your top songs (with Play, Create memory and the songs not in
  your library, as before), top albums, your listening clock and how your taste moved compared with the period before.
- **Audiobookshelf moved to Settings › Users**, next to your music logins, with a new **Scan for new books** that
  asks the server to look for new and changed books, as its own Scan button does. An admin login is needed for the
  scan; the login itself can be any user.

## 0.37.0beta — 2026-10-27

### Fixed
- **A book's mini player shows while the book plays**, also when a song was paused to start it. Before, the song's
  mini player stayed on top and the book's was hidden behind it. Now the mini player is whatever is playing, or
  what played last.
- **Playing from a book's page no longer opens the player.** Tap the mini player to open it, as with music.
- **The book's cover in the player is the size of an album's** in Now Playing, not larger.
- **Books start sooner**: they begin once a second is loaded instead of two and a half.
- **Home's rows are spaced alike.** Album rows (Rediscover, Recently played, Random picks…) had extra room around
  each cover, so they sat further in, further apart and lower than the genre and radio rows. Every row now starts
  at the page's edge with the same gaps, and the mix and book carousels no longer leave extra room under their dots.
- **Play buttons on Home's mix cards show when that mix is playing.** Today's mix and the mixes and vibes in the
  carousel show ⏸ while their songs play, and a tap pauses them or plays on, as the book cards already do.
- **Home no longer jumps at the books carousel.** It used to load again every time it scrolled into view, appearing
  a moment later and pushing the page down. It now keeps its books and shows straight away, and asks Audiobookshelf
  again at most once a minute. Without podcast libraries, nothing is asked for podcasts at all.

### Added
- **Genre and record label pages.** At the foot of an album's page, its genres and record labels are tags: tap one
  to see every album in your library with that genre or label. Labels are read during the library sync, so a
  label's page fills after the first sync on this version.

### Changed
- **A cleaner album header.** Under the artist, an album now shows just its type and year. Its version, number of
  songs, length, genres and labels are at the foot of the page.
- **"Users and library sync" in Settings is now just "Users"**, the same as its page.
- **Help in Settings.** Report a problem and Logs are now one entry, **Help**, at the bottom of Settings. It has the
  **Debug logs** switch, the log itself, and Report a problem, with the steps to a useful report.
- **A report always carries the log.** It can only be sent with debug logs on and something recorded, after you
  confirm you made the problem happen a few times, so we can see it more than once.

## 0.36.0beta — 2026-10-27

### Fixed
- **Press and hold play to stop a book.** As with music, holding the play button in the book player or its mini
  player stops the book and clears the mini player. Before, holding it did nothing.
- **The last book you played is in Home's shortcuts.** Playing a book or a podcast adds it to the shortcuts at the
  top of Home, like an album, playlist or mix; the shortcut opens the book's page.
- **▶ on a book card pauses the book that's playing** instead of starting it again from the server. Tapping it twice
  used to open a new session on Audiobookshelf each time and leave the old ones open. The card and the book's page
  show ⏸ while that book plays.

### Added
- **A spacing slider in Arrange Home.** One slider, from Tight to Airy, sets the gap between every section on Home.
  Home starts out a step tighter than before.

### Changed
- **Search finds books and podcasts too.** With an Audiobookshelf server set up, a search shows **Books** and
  **Podcasts** rows under the music matches, by title, author or narrator; a tile opens the book's page.
- **The book player looks like Now Playing.** It slides up over the page like the music player, with the cover's
  colours behind it, the chapter at the top, the chapter's bar, chapter and skip buttons around play, and the speed,
  where you are in the whole book and the sleep timer underneath. Bookmark is next to the title; everything else is
  in the ⋮ menu. Drag it down to close.
- **Home's books and podcasts carousels show five cards**, not eight: what you're in the middle of, then up next
  and new. The rest are under Books and Podcasts in Your Library.
- **A book's page looks like an album's.** The cover's colour fades down from the top behind the cover and title,
  and the title bar turns solid in that colour as you scroll. The cover now lines up with the title instead of
  sitting low under a long list of narrators.

## 0.35.1beta — 2026-10-26

### Fixed
- **The Audiobookshelf login wasn't kept.** Test worked, but Save cleared the address, token, username and
  password again. They're saved now.

## 0.35.0beta — 2026-10-26

### Fixed
- **Vibes on Emby when AudioMuse reads another server.** When only part of AudioMuse's music is on your Emby server,
  vibes and mood playlists are now picked from the songs that are, instead of coming out with 1 or 2 songs. If the
  library on your phone isn't synced yet, Siansa looks the songs up on your server by title and artist. A vibe that
  still finds nothing says so, instead of being saved with no songs.
- **Repeat looked on by default.** A repeat set on an earlier list stayed on in the player for hours after, so
  the button showed orange for a new list. Repeat now turns off whenever a new list starts playing, like shuffle.
- Artists found through a song's credits (featured on a song, or on a compilation) showed no picture in search.

### Added
- **Audiobooks and podcasts from your Audiobookshelf server.** Set it up in Settings › Connections. Home gets
  **Your books** and **Your podcasts** carousels, Your Library gets **Books** and **Podcasts** chips, each book
  has its own page with chapters, and books play in their own player with skip back and forward, chapters, speed
  and a sleep timer to the end of the chapter. Where you are is kept on the server, so Audiobookshelf's own apps
  show the same place.

### Changed
- Crashes in the audio decoder can now be read on Google Play: the app bundle carries the decoder's symbol names.
  Nothing changes in the app itself.
- **Your Library's chips are back at full size.** When more chips are hidden to the right, the last one in view
  blends out and a **›** button sits after it to scroll on, instead of the chips shrinking to fit.

## 0.34.1beta — 2026-10-26

### Changed
- Each release now also comes as an Android App Bundle (`.aab`) next to the APK, ready for Google Play. The APK for
  F-Droid and direct installs stays the same.

## 0.34.0beta — 2026-10-26

### Fixed
- **Siansa said "Navidrome" to people using Emby.** Playlists, settings, sync, downloads and favourites now say
  "your server", and playlists without an owner show "Emby" or "Navidrome" as fits. On Emby, Settings › Playback and
  Downloads now say that Emby sends the original file, so the quality choices don't change anything there.
- **Vibes and AudioMuse mixes came out empty when AudioMuse knows your music from another server** (for example
  AudioMuse reads Navidrome and Siansa plays from Emby). Siansa now finds those songs in your library by title and
  artist, for vibes, mood playlists, the sound and discover mixes, song radio, Keep playing and Similar songs.
- **The AudioMuse test in Settings now says whether its songs are in your library**, instead of only that it
  answers. If they aren't, it says what to change.
- **Search finds every artist, not only album artists.** Artists who are only featured on a song, or only on
  a compilation, now show up, and the closest name comes first.
- **An artist's releases are their own albums.** Albums they only take part in (a feature, a mixtape by someone
  else) are under "Appears on" instead.
- The next sync after updating fetches every song again, once, to learn who is credited on each.
- **Siansa couldn't be updated on Google Play.** Play only takes updates for apps made for Android 16 now; Siansa is
  made for Android 16 again. Nothing changes on F-Droid.
- **Time machine: the chosen month was out of sight.** The month row now scrolls so the month you're looking at is
  in view, for example October when the page opens in October.
- Albums by "Various Artists" count as compilations, also on Emby.
- Songs whose artists Navidrome joins with " • " are split into each artist again (for "Appears on" and the
  artists under a track).

### Added
- **Every song in Your Library.** Albums, artists and the new **Songs** now sit under one **Music** chip; tap a song
  to play it and the songs after it.
- **Song details shows what the song's tags say:** all its artists, album artist, composer, lyricist and other
  roles, genres, moods, release date, BPM, ISRC, explicit or clean, comment and MusicBrainz ID, as far as your
  server passes them on.
- **An album's page shows its version** (for example "Deluxe edition"), the year it first came out when this is
  a later release, all its genres and its label.
- **Home carousels for certain days.** In **Home carousel**, pick the days a carousel is for, or **All week**.
  Two carousels can't have the same hours on the same day: Siansa says which one already has them. Vibes get the
  **All week** chip too.

### Changed
- **Today's mix stays until you tap refresh.** It's made once a day; when the hour's vibe moves on, the mix you
  have stays, and refresh makes one for the vibe of the hour. Your mixes carousel still changes with the part of
  the day, as set in Vibes.
- **On repeat is the songs you played most in the last 30 days.** It asks your server how often you played the songs
  of the albums you played lately (also played on other apps), adds what you played on this phone and on Koito,
  ListenBrainz or Last.fm, and checks again whenever you open it, like a playlist. Until there's enough to go on,
  its tile isn't shown on Home.
- **Your Library's chips fit better.** They shrink to fit your screen, so all of them show on smaller phones too.
  They come in the order you last opened them, and if some still don't fit, the row fades with a **›** that
  scrolls on.
- **Each chip keeps its own sort** until you change it, also after a restart: sorting Music by name no longer sorts
  your playlists the same way.

## 0.33.1beta — 2026-10-26

### Fixed
- **Search › show all albums or artists started under the title bar**, cutting the top row off. The page now starts
  below it, and uses the same grid of three (or list, and the quick-scroll handle) as other album and artist pages.
- **Hold to stop while casting kept the TV or speaker connected**, so the next song you picked played there again.
  Pressing and holding play/pause now also ends casting: the queue is cleared and the next song plays on the phone.

### Changed
- **Daily mixes stay as they are when you change the source filter.** Showing or hiding a user's music no longer
  makes every mix again. They're made once a day, when a new vibe starts, or when you tap refresh.
- **Without AudioMuse-AI, the AI mixes are hidden.** A user without AudioMuse-AI set up no longer sees today's mix,
  the carousel, the vibe tiles, Your sound or Discover for you. On repeat, made from your plays, stays.

## 0.33.0beta — 2026-10-25

### Fixed
- **Songs on a DLNA TV or speaker had a gap between them.** Siansa now hands the device the next song ahead, so
  devices that support it play one after the other without a gap. Devices that don't still get the next song
  sooner than before.
- **Naming a server renamed it for every user on it.** The name you give a server in **Settings › Users** is now
  each user's own, so two logins on one server can be told apart ("max on Home", "kids on Kids"). Names you
  already gave stay as they are.

### Added
- **Original files on DLNA TVs and speakers.** Tap the cog beside one in **Play on** and turn on **Send the
  original file**: it then gets your music as it is (for example FLAC) instead of MP3 320, whenever it says it
  plays that format. Better sound, and no tiny gap between songs.
- **Scroll quickly through long lists.** Liked songs, playlists, albums, favourite albums and artists, and Home's
  full lists now have the handle on the right that Your Library has. Drag it to move through the whole list; a
  label shows where you are (a letter, a month, or the place in the list).
- **Daily mixes without AudioMuse.** On a server without AudioMuse-AI, or when only music it hasn't analysed is
  shown (a kids' library on its own), today's mix and your carousel mixes are now picked from the music shown, by
  the genres that fit the vibe. Showing or hiding music in the source filter makes them again.

### Today
Everything else that changed today, in 0.30.1beta to 0.32.0beta:
- **Emby:** songs you play reach Emby's play history and show under its now playing; your Emby login key no
  longer shows in the log; AudioMuse song radio, sound search, similar albums and vibes work with Emby.
- **Several users and servers:** showing users together is for users on the same server; a user on your server
  at another address is recognised by its songs; artists and albums open on the song's own server;
  "Server name in AudioMuse" is kept per user.
- **Name your servers** in Settings › Users, to tell logins apart.
- **The source filter is followed everywhere:** Roll the dice, recently played, Home's shortcuts, playlists and
  today's mixes only show what you chose to show.
- **Save a mix as a playlist**, from any mix, radio or card, or from the queue.
- **Playlists check your server for changes when you open them**, with a turning cog.
- **Search shows the top 5 of each kind**; tap a section to see every match.
- **Add to playlist** only offers playlists that can hold the songs.
- **Fixes:** Siansa closing at start in 0.30.4beta; .m4a Dolby songs showing a wrong length; Navidrome's log filling
  with "missing parameter" warnings; Play and Shuffle for "Sounds like" at the top; even rows at first setup.

## 0.32.0beta — 2026-10-25

### Added
- **Name your servers.** In Settings › Users, tap the pencil next to a user to give their server a name, like
  "Home Navidrome". Every user on that server then shows it instead of the address, here and in the source filter.

## 0.31.0beta — 2026-10-25

### Fixed
- **A user on your own server, reached at another address, couldn't be shown with you.** For example kids on music.example.com and you on 192.168.1.10, both on one Navidrome. Siansa now recognises your server by its songs, whatever address it's reached by. Emby users in the list also say "(Emby)", so two users on one address are told apart.

### Added
- **Save a mix as a playlist.** Today's mix, your carousel mixes, Made for you, radios and your cards have a new button next to "Add all to queue" (a filled circle with a plus) that saves the songs as a playlist on your server or on this phone, named like the mix to start with. The queue can be saved the same way, from the button next to "Up next".

## 0.30.6beta — 2026-10-25

### Fixed
- **Play and Shuffle for "Sounds like" sat halfway down the search results.** They're now at the top of the "Sounds like" page.
- **Today's mix kept the music you'd hidden.** When you change what the source filter shows (your own music, other users, libraries), today's mixes are made again for what's shown, or hidden if AudioMuse isn't set up.
- **Navidrome's log filled with "missing parameter: 'u'" warnings.** Siansa checks whether your server can be reached without signing in, and that check asked Navidrome's API. It now just knocks on the server's front page, which Navidrome answers without a warning.

### Changed
- **Playlists check for changes when you open them.** A playlist on your server opens straight away from the copy on your phone, while a turning cog at the top shows Siansa asking your server whether it changed. If it did (for example a playlist your server rewrites every hour), the new songs show at once, with no library sync needed.
- **Search shows the top 5 of each kind.** Artists, albums, songs and "Sounds like" each show their best five; tap a section's title to see every match on a page of its own, with Play and Shuffle at the top for songs.
- **Playlists follow the source filter.** With your own music hidden, your own playlists are hidden too, so you only see the playlists of the users shown.
- **Add to playlist** only lets you pick playlists that can hold the songs: a server playlist takes its own user's songs, a playlist on this phone takes anyone's. The others are greyed out ("Only for songs from kids"), and shown users' own playlists are listed for their songs.
- **Showing users together is now for users on the same server.** You can still add users on other servers (Navidrome or Emby) and switch between them in Settings › Users. In the source filter, only users on the same server as you can be shown next to your music, so everything plays, opens and finds similar music from one server. The AudioMuse server name is set once per user again.

## 0.30.5beta — 2026-10-25

### Fixed
- **Siansa closed straight away after updating to 0.30.4beta.** The change that made Dolby (E-AC3) songs gapless stopped the player from starting, so it's taken out again until it's fixed properly.

## 0.30.4beta — 2026-10-25

### Fixed
- **Similar albums, vibes and text search with Emby.** Similar albums now names the song's server to AudioMuse, and searches that aren't about one song (vibes, Flow, sound search, similar artists) use the server whose music you show. Before, with your own music hidden in the source filter, they asked your own server and every song they found was left out.
- **Home showed recently played albums from music you'd hidden**, and opening one said "Not found". Recently played, the shortcuts at the top and recent artists now only show what the source filter shows.
- **Songs played didn't reach Emby's play history.** Emby didn't accept the date Siansa sent with each play; it now gets the date in the form it reads, so your plays and play counts show up in Emby.
- **Dolby (E-AC3) songs weren't gapless.** Their files claim to be far longer than they are, so the next song wasn't loaded ahead and started after a short silence. Siansa now loads ahead by size for these songs, so the next one follows straight on.
- **The music sources at first setup were uneven**: rows with a longer description were taller. Every source now has the same height.

## 0.30.3beta — 2026-10-25

### Fixed
- **AudioMuse with more than one music server.** Song radio, mood radio, paths and song details now name the right server to AudioMuse; before, only searches did. Each server's songs use their own "Server name in AudioMuse", also when you show another user's music next to yours, and Settings › Connections lets you fill in the names of your other users' servers on the same page.
- **Opening an artist from another user's song showed "Not found".** With two users' music shown (for example Emby and Navidrome), a song's artist and album now open on the song's own server.

## 0.30.2beta — 2026-10-25

### Fixed
- **Emby didn't show what Siansa was playing.** Siansa now tells Emby which file and play it is, so the song appears under Emby's now playing and your progress is kept.
- **The log showed your Emby login key.** It's now hidden like every other password and key. If you've shared a log made with an Emby user, remove Siansa under Devices in Emby's dashboard and sign in again, so the old key stops working.

## 0.30.1beta — 2026-10-25

### Fixed
- **Roll the dice played songs from libraries you'd hidden.** It now only picks from what's shown: the libraries you chose, the users shown, and only downloads when that's on. Popular songs, radios and other lists from the server also leave out your own music while it's hidden.
- **Some .m4a songs with Dolby (E-AC3) sound showed a length of over 30 minutes**, so the seek bar didn't work. When a file's own length is far from what your server says, the server's length is used.
- **AudioMuse with Emby: song radio and sound search didn't work.** "Server name in AudioMuse" (Settings › Connections) is kept for each user again, so your Emby user can name its Emby server in AudioMuse while your Navidrome user keeps its own. Sound search, mood radios and alchemy also find their songs in your library by title and artist when AudioMuse knows them under another server, and a song AudioMuse can't find now says how to fix it.

## 0.30.0beta — 2026-10-24

### Fixed
- **Report a problem: the keyboard covered the text boxes.** The page now ends above the keyboard, so what you type stays in view.
- **Artist radios on Home showed a grey picture** although the artist's page had a photo. Home now gets each artist's photo the way their page does.
- **A stopped song came back in the mini player.** An artist radio's later songs (they arrive a few seconds after it starts) were added even after you stopped the music or started something else. Now they're only added while that radio is still playing.
- **Rearranging the nav bar (and the mini player's buttons) got stuck half-way.** A row now follows your finger past the others, and the rows it passes glide out of the way.

### Added
- **Show an Emby user's music next to your Navidrome music (and the other way round).** In Home's filter, switch on another user of any server type: their albums, artists and playlists join yours, and their songs play, download, show covers and lyrics, and count as played on their own server, with their login.
- **Hide the user in use's music without a restart.** In Home's filter, tap the eye on the user in use while another user's music shows: their music hides at once, and their settings, history and playlists stay as they are.

### Changed
- **Beta reports you sent are closed when they're fixed**, with a note saying which version has the fix and how to update.
- **No lyrics card under now playing when the lyrics button is on.** The button already opens the lyrics, so the cards below start with the artist. With the button off (Settings › Style › Now Playing), the lyrics card stays.
- **What's new shows what's new in your version.** Every version's changes are a tap away, in the beta testers repository on GitHub.

## 0.29.1beta — 2026-10-24

### Fixed
- **An Emby user shown next to another said Navidrome couldn't sync.** Their card now says plainly that Emby users can't be shown next to another user yet, and how to play their music instead.

### Changed
- **No "2 users" chip on Home.** When several users' music is shown, the filter button stays lit instead.
- **The Siansa Analysis plugin has its own public catalog.** Add its address in AudioMuse-AI (see the beta testers page) and install Siansa Analysis.
- **Report a problem says where your log goes.** It is kept privately on the Siansa server and in a private GitHub repository, and may be read with AI tools to find the problem.

## 0.29.0beta — 2026-10-24

### Fixed
- **Mixes on Emby said "Navidrome didn't recognise AudioMuse's tracks".** When AudioMuse knows your music under another server's ids, Siansa now finds each track in your library by its title and artist.

### Added
- **Report a problem from the app.** Under Settings › Report a problem, say what happened and what you expected, and send it with your log to the Siansa beta team. The log stays private; a short note with your words is posted in the beta testers repo.

### Changed
- **Logs always record everything.** The "Detail for" choices are gone: when "Keep a log" is on, all detail is kept. Passwords, tokens and API keys are still removed.
- **AudioMuse and OpenRouter are set up once.** They're the same for every account and every music server, so changing server or account no longer asks for them again.

## 0.28.1beta — 2026-10-24

### Added
- **Welcome to the Siansa beta.** A music player for your own Navidrome or Emby server, with mixes made for the moment. The smart parts (mixes made for you, Vibes, sounds-like, Song path, Your sound) come from AudioMuse-AI with the **Siansa Analysis** plugin installed.
