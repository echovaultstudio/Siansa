### Fixed
- **Sorting by Date added or Last played works right after a start, and without a connection.** Siansa used to forget those dates each time it closed, so songs it hadn't read again yet were sorted as if they had none.
- **Your stars show on every song from the start.** They used to come one song at a time, once each was played or opened.
- **Cards with your own rules know every song's plays.** Play count and Played counted only what this phone had seen; they now go by your server's count for all your songs. The cards are also made without reading your whole library.

- **Emby: play counts and when you last played a song are read again.** Emby 4.8 and newer only say so when asked by name, so Siansa saw every song as never played.

### Changed
- **Liked songs opens straight away, newest liked first, also without a connection.** It used to wait for your server each time. Your server is still asked right after, for what you liked elsewhere.
- **Casting no longer asks your server for each song's file type first.** It's kept with your library now.
- **The first library sync after this update reads all your songs once more,** in the background, to fill all this in.
