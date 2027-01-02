# Siansa's TV screen (Cast receiver)

`index.html` is the page a Chromecast or Google TV shows while Siansa casts to it: a Siansa splash, then the song's cover,
title, artist, album and progress. It uses Google's Cast receiver library (CAF v3) and nothing else from outside. Covers and
songs come from the music server.

## Changing it

The TV loads the page from **https://siansa.app/cast.html**, which is a copy. After a change here, copy `index.html` to
`deploy/site/cast.html` in the private siansa-dev repository, then cast again: the TV loads the page fresh each time.
`scripts/test_cast_receiver.py` checks the page.

## The app id

The page is registered in the [Google Cast SDK Developer Console](https://cast.google.com/publish), which gave it an app id.
Builds take the id from `siansa.castReceiverId` in `gradle.properties`, or from `CAST_RECEIVER_ID` when that's set (CI fills it
from the repository variable of that name). Without a valid id, Siansa casts to Google's standard TV screen.

To use a page of your own, host it over HTTPS, add it in the console as a **Custom Receiver**, and build the app with your
id. Until you publish it there, only TVs you add as test devices can load it.

## TVs that can't show it

Siansa lists every Cast device and picks the screen for each when you cast (`CastScreens` in
`app/src/main/java/app/siansa/playback/Casting.kt`):

- **The TV is offered Siansa's screen**: it gets it.
- **It isn't offered**: it gets Google's standard screen.
- **Siansa's screen doesn't start**: Siansa tries again with Google's, and keeps to that for this TV until the app restarts.

The log says which screen each TV got, and why (tag `Cast`).

## Remote control

The screen has no buttons: the cover, the song, a thin line for where it is, and Siansa in the corner. On the
remote, a press of **left** is the previous song and **right** the next; **holding** either winds back or forward
through the song (5 s steps, 10 s after two seconds held, 20 s after five). **OK** plays or pauses, and the media
keys do what they say. A press acts when the key is let go (or 600 ms after it, on TVs that don't say). A sign over the cover shows what a press did, and pause stays on the cover while paused. Previous goes back to
the start of the song after its first 5 seconds, else to the song before.

Google TV also turns left and right into "seek a few seconds" commands of its own. The page takes a relative seek
the same way (one on its own is a press, several in a row a hold), and drops any seek that comes with a left or
right key, so a press never jumps around in the
song. Seeks from the phone (always to a point in the song) work as before.

## Original quality

The app sends each song as MP3 320 plus the original file's address. The page plays the original (FLAC and so on)
and, if the TV can't, reloads the queue as MP3 and keeps to MP3 for the rest of the session.

A song that stops part-way, such as after a seek that failed, plays again from there: once as it was, then as the next
kind. Cast itself would go on with the next song.

## Time and the splash

A seek in a song the server converts loads it again from that point (`TvPlayer`), and the player then counts from there. The
screen adds where the song was started, from its address. Between two songs the screen keeps the last one; the splash comes
once nothing has loaded for a moment.

## Song addresses

The page keeps the songs' and covers' addresses to itself (`sent` in the page) and hands the player one when it plays
(`setMediaUrlResolver`). The song in the player's queue has a short address: which song, how the server sends it and from
where, as the phone goes by those when it seeks (`TvSeek`). `scripts/test_cast_receiver.py` checks it.
