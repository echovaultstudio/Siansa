# Maintaining the docs

These pages are the user documentation for Siansa. They follow the newest version.

## The rule

**Every change a user would notice updates these pages in the same release.** A new feature, a new or renamed
setting, a changed default, a new requirement, a new service Siansa talks to: each one goes into the page it
belongs to, and into [API](api.md) or [Privacy](privacy-and-logs.md) when it changes what Siansa sends or keeps.

**A new call to Siansa Beats goes into [API › Siansa Beats](api.md#siansa-beats)** in the same pull request, and one
that's no longer made comes out: `BeatsApiListTest` fails until it does.

A pull request that adds a `### Added` or `### Changed` changelog note also updates these pages, in the same pull
request, and says which page in its description.

After a release that changes how the app looks or works, a screens update brings the pictures, these pages and the
website up to date with it: it's asked for and started in the private siansa-dev repository, and comes back here as
one pull request against `main` (pictures and docs only, so it makes no release), which the owner reviews.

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

- Plain, short English, for the app's users. Name screens and settings exactly as the app shows them, with `›`
  between steps: **Settings › Playback › When the queue ends**.
- Say what something does and when it's useful, then the details.
- No passwords, tokens, private addresses or log excerpts with personal data.

## The forum

The guides are read at [siansa.app/docs](https://siansa.app/docs), which leads to the Siansa Docs and Siansa Beats Docs
categories on forum.siansa.app. The forum copies them from `main` by itself, within the hour after a release. The copy
goes one way: an edit made on the forum is overwritten, so change the file here.

[`forum.json`](forum.json) lists the pages the forum shows, in the order of its menu. A page has:

- `id`: its address, siansa.app/docs/`id`. The app, the website and other people link to it, so it never changes.
- `file`: the file here.
- `title`: the topic's title, and `short`: its name in the menu.

A new guide gets a line there; a page for developers goes under `not_published`. `scripts/test_forum_docs.py` checks
that every page is in one of the two, that links between pages lead somewhere, and that no page is longer than a forum
post can be (32,000 characters): split a page before it gets there.
