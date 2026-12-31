# Install Siansa and report a problem

Siansa is a music player for your own Navidrome, Emby or Jellyfin server, with mixes made for the moment. Found a
problem? Please report it from the app (Settings › Help › Report or suggest). Thank you!
Problems and ideas go in the [Siansa repository on GitHub](https://github.com/echovaultstudio/Siansa/issues), where the code is too.

Website: <https://siansa.app>

How to use Siansa, every setting, and how it all works: [the docs](README.md)

What changed in each version: [CHANGELOG.md](../CHANGELOG.md)

## What you need

- A phone with **Android 8.0 or newer**.
- Your own **Navidrome** (or another OpenSubsonic server), **Emby** or **Jellyfin** (10.9 or later) server that your phone can reach (at home on Wi-Fi is fine; away from home
  use a VPN such as WireGuard or Tailscale, or your own secure address).
- Recommended: **[Siansa Beats](siansa-beats.md)** next to your music server. It makes the mixes, DJ mixes, similar
  music, search by sound, even volume and smart crossfades. Siansa plays without it.

Already use AudioMuse-AI? It works too: see [AudioMuse-AI and the Siansa plugin](audiomuse.md).

## Install and set up Siansa

Google Play, F-Droid, a TV, and the first setup: [Getting started](getting-started.md#install).

**Had Siansa from the earlier private F-Droid address?** Remove that repository, add
`https://siansa.app/fdroid/repo`, then uninstall Siansa once and install it again: the app has a new signing key since
the project went public, and F-Droid can't update across a key change. You'll need to enter your servers again.

## Report a problem

The quickest way is in the app: **Settings › Help › Report or suggest** with **Bug** picked sends the log along. Or on GitHub:

1. [Open a bug report](https://github.com/echovaultstudio/Siansa/issues/new?template=bug_report.yml) and fill in the short form.
2. Look at the [open issues](https://github.com/echovaultstudio/Siansa/issues) first. Someone may have reported it already: add a 👍 or a comment instead.

The most useful reports say what you did, what you expected and what happened. A log helps a lot:
in Siansa, go to **Settings › Help › Show the log**, then **Share**, and attach the file, or paste the part around the problem.

**Before you post anything**
- Never paste passwords, tokens or API keys. Siansa's log never has them, but check anyway.
- The log can contain your server's address. This page is public: replace it with `my-server` first.
- Don't post personal information about other people.

## Suggest an idea

In the app, **Settings › Help › Report or suggest** with **Feature request** or **Feedback** picked: just write, no log is sent. It's posted on
the [Siansa forum](https://forum.siansa.app), and with your email address you hear of each answer.
Or on GitHub, [open a feature request](https://github.com/echovaultstudio/Siansa/issues/new?template=feature_request.yml). Please keep it to one idea per issue.

## Questions or something private

Email <help@siansa.app>. For privacy questions: <privacy@siansa.app>.

## What happens next

We read every issue. Bugs that we can reproduce are fixed in the next version, and the issue is closed
with the version number. Some ideas will wait or won't fit; we'll say so.

## Be kind

Testers give their time for free, and so do we. Be polite and stay on topic. Spam and abuse are removed.
