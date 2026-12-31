# Maintaining the docs

These pages are the guides for Siansa's users.

## The rule

**A change a user would notice updates these pages in the same pull request**: a new feature, a new or renamed setting,
a changed default, a new requirement, a new service. Say in the pull request which pages you changed.

- When it changes what Siansa sends or keeps, update [API](api.md) or [Privacy](privacy-and-logs.md) too.
- A new or dropped call to Siansa Beats goes into [API › Siansa Beats](api.md#siansa-beats). `BeatsApiListTest` fails until
  it does.

After a release that changes how the app looks, a screens update brings the pictures up to date. It's started in the
private siansa-dev repository and comes back here as one pull request against `main`.

## Where things go

| Change | Page |
|---|---|
| Setup, requirements, installing | [Getting started](getting-started.md) |
| Servers, users, libraries, source filter | [Servers, users and libraries](servers-and-users.md) |
| Siansa Beats | [Siansa Beats](siansa-beats.md), [API](api.md) |
| AudioMuse-AI or the plugin | [AudioMuse-AI](audiomuse.md), [API](api.md) |
| Home, playlist and album pages, long lists | [Home and your library](home-and-mixes.md) |
| Arrange Home, card types and colours, pinning | [Arrange Home](arrange-home.md) |
| Mixes, vibes, radios, your own cards | [Mixes, cards and radios](mixes.md) |
| Song radio, similar, Song path, Portal (Your Sound, Create a Vibe), dice | [Discovery](discovery.md) |
| Quality, cache, downloads, levelling, fades, EQ, sleep timer, Android Auto | [Playback](playback.md) |
| Crossfades, DJ blends | [Crossfade and DJ blends](crossfade.md) |
| Now playing, lyrics, star ratings, casting | [Now playing and casting](now-playing.md) |
| Reports, Time Machine, scrobbling | [Your listening](your-listening.md) |
| AI, the moment | [AI features](ai.md) |
| Audiobooks, podcasts, Audiobookshelf | [Audiobooks and podcasts](books.md) |
| Internet radio, podcast feeds, Your Stations | [Your Stations](stations.md) |
| The TV app, audio passthrough | [Siansa on your TV](tv.md) |
| Any settings page | [Settings](settings.md); Home, Design Lab, Player, Navigation, Backup, Help and About: [Settings: look, backup and help](settings-look.md) |
| How something is worked out | [How it works](how-it-works.md) |
| Something users run into | [Troubleshooting](troubleshooting.md) |

## Writing

- Write for someone who has never seen the app: short sentences, everyday words.
- Say what something does and when it's useful. Leave out how it came to be.
- Say how things are now. No version numbers, no "new", no "used to". The changelog has the history.
- Name screens and settings exactly as the app shows them, with `›` between steps: **Settings › Playback › When the queue
  ends**.
- Explain a thing on one page and link to it from the others.
- Never include passwords, tokens, private addresses or logs with personal data.
- Other pages, the app and the website link to headings. Before you rename one, search for its link.

## The forum

People read the guides at [siansa.app/docs](https://siansa.app/docs), in the Docs category of the forum. The forum copies
them from `main` within the hour after a release. An edit made on the forum is overwritten, so change the file here.

[`forum.json`](forum.json) lists the pages the forum shows, in the order of its menu. A page has:

- `id`: its address, siansa.app/docs/`id`. Other places link to it, so it never changes.
- `file`: the file here.
- `title`: the topic's title, and `short`: its name in the menu.

A new guide gets a line there. A page for developers goes under `not_published`. `scripts/test_forum_docs.py` checks the
list, the links between pages, and that no page is longer than a forum post can be (32,000 characters).
