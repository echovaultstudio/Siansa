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
| Home, mixes, vibes, radios | [Home and your mixes](home-and-mixes.md) |
| Song radio, similar, Song path, Portal (Your Sound, Create a Vibe), dice | [Discovery](discovery.md) |
| Playing, quality, cache, downloads, fades, EQ, lyrics, casting | [Playback](playback.md) |
| Reports, Time Machine, scrobbling | [Your listening](your-listening.md) |
| AI, the moment | [AI features](ai.md) |
| Audiobooks, podcasts, Audiobookshelf | [Audiobooks and podcasts](books.md) |
| Internet radio, podcast feeds, Your Stations | [Your Stations](stations.md) |
| The TV app, audio passthrough | [Siansa on your TV](tv.md) |
| Any settings page | [Settings](settings.md) |
| How something is worked out | [How it works](how-it-works.md) |
| Something users run into | [Troubleshooting](troubleshooting.md) |

## Writing

- Plain, short English, for the app's users. Name screens and settings exactly as the app shows them, with `›`
  between steps: **Settings › Playback › When the queue ends**.
- Say what something does and when it's useful, then the details.
- No passwords, tokens, private addresses or log excerpts with personal data.

## docs.siansa.app

These Markdown files are written so they can be published as a site later (for example with MkDocs or GitHub
Pages) at docs.siansa.app, without rewriting them.
