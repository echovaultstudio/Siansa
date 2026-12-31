# Privacy, logs and reporting problems

## Privacy in short

Siansa has no account with us, no ads, no analytics and no tracking. We don't run a server that receives your
data, except the [reports](#report-a-problem) you choose to send us, and [crashes](#crashes) if you switch that on. Everything else Siansa sends goes to services **you** set up or switch on: your music server, Siansa Beats or
AudioMuse-AI, and optionally Audiobookshelf, the AI service you pick (OpenRouter, OpenAI, Anthropic, Google Gemini, Mistral, Groq, or Ollama
or another on your own network), Last.fm, ListenBrainz or Koito, Open-Meteo (weather), Deezer (Discover's pictures and 30-second previews; Siansa Beats asks Deezer for the rest), and the radio
stations and podcast feeds you add in [Your Stations](stations.md). For a radio station's logo, Siansa asks
[Radio Browser](https://www.radio-browser.info) (a free, open list of radio stations) with only the station's address
or name, and reads the station's own website for its logo. What each one gets is in
[API › Other services](api.md#other-services).

Your settings, passwords (encrypted with Android's keystore), history, downloads and caches stay on your phone.
Uninstalling Siansa removes them.

When you cast to a Chromecast or Google TV, the TV loads Siansa's TV screen from siansa.app (a page, nothing sent
back) and Google's Cast library, then plays straight from your music server as the phone would.

Signing in [Siansa on your TV](tv.md) from your phone sends the TV your server address and login over your home
network, sealed with a key that's only in the QR code on the TV's screen. Nothing goes anywhere else.

The full privacy policy: <https://siansa.app/privacy.html>

## The log

**Settings › Help › Debug logs**, on from the start on a new install. The log helps find problems. While it's on, it writes
what Siansa does, with one short line for each request to your servers (the server and what was asked; covers are
counted, not listed). **Full requests**, a second switch under it, writes every request in full: whole addresses,
server IPs, headers and how it answered. It's off unless you turn it on, as the log fills up fast with it.

- It **never** holds passwords, tokens or API keys, nor your location. They're replaced with `•••`.
- It **does** hold your servers' addresses and what you played.
- It stays on the phone unless you send a report. **Show the log** (in Help) has **Save logs**, which writes a text file you can upload anywhere; **Share** and **Copy** do what
  they say; **Problems** shows only errors and warnings.

## Report a problem

**Settings › Help › Report or suggest** is the quickest way to tell us something's wrong:

1. Pick **Bug**.
2. Turn on **Debug logs** (in Help, or on the report page).
3. **Make the problem happen a few times**, so the log shows it more than once.
4. Say **what happened** and **what you expected**, turn on **I made the problem happen a few times**, and **Send report**.

The log always goes with a bug report: it can't be sent while debug logs are off or the log is empty.

What happens next:

- Your words, the app version, your phone model, Android version and the kind of music server you use are posted as an issue in the public
  [Siansa repository](https://github.com/echovaultstudio/Siansa/issues) and on the [Siansa forum](https://forum.siansa.app), with a
  report id. **The name and email address you type, and the log, are never posted there.** When a lot comes in at once, it waits until we've read it.
- **Your email address** isn't needed. Give one if we may ask you about it: you get an email when someone answers on the
  forum, with a link to stop them. The forum doesn't get your address. Without one we can't reach you.
- **Use a forum account** is there once you've typed an address, and off unless you turn it on. We then email you a link to make an account on the
  forum, or to connect the one you have. After that, what you send with that address is posted under your name there, and Siansa doesn't ask again.
  To send something without your name, leave the address empty.
- The log is kept privately, on our server and in a private repository only the Siansa team can open. It may be
  read with the help of AI tools to find the problem, is used only to fix it, and is deleted afterwards.
- **Add the log to our error tracker** is off with each report unless you turn it on. Your phone then makes a cleaned copy of the
  last day's log, and our server passes only that copy on to errors.siansa.app. The copy keeps just the words Siansa itself writes and plain
  numbers. Everything else, such as server addresses, user names, songs, artists, playlists and what you searched for,
  becomes a number in brackets, like `[3]`. It has the report's id, the app and Android version, your phone model and the kind of music
  server you use, but not your name, email address or random ID. It's deleted after 30 days. This has nothing to do with **Send crashes**.
- When it's fixed, [Your reports](#your-reports) and a notice on Home say in which version.

Before you send, try to make the problem happen once more with the log on, so the log shows it.

## Suggest something

The same page takes a **Feature request** (what you'd like, and why it would help) and **Feedback** (anything you want to
tell us). Neither needs debug logs, and **no log is sent**: only your words, the app version, your device's model and
Android version, the kind of music server you use, and your name and email address if you typed them. They're posted on the [Siansa forum](https://forum.siansa.app), under
**Feature requests** or **Feedback**, and not on GitHub. The name and email address you type aren't shown. With a connected [forum account](#report-a-problem) it's posted under your name there.

## Crashes

**Settings › Help › Send crashes** is off unless you turn it on, there or when the setup asks. While it's off, nothing about a crash leaves your phone, and
switching it off forgets one that's still waiting to be sent.

While it's on, Siansa tells our own error tracker, errors.siansa.app, when:

- it crashes or freezes, the next time it opens (freezes and crashes in the audio decoder on Android 11 and newer)
- a song doesn't play, or a library sync or a download fails, but not when your server just can't be reached; each kind of
  failure once until Siansa is closed

It sends:

- what kind of error it was and where in Siansa's code it happened, with the error's message only when Android
  wrote it (such as "index out of bounds"), never your server's words
- the app version, whether it's the phone or the TV app, your Android version, your device's make and model, and the
  kind of music server you use (OpenSubsonic, Jellyfin or Emby)
- the same random ID as [your reports](#your-reports), so we can tell one phone crashing ten times from ten phones

It **never** sends your name, your music, your server's address, your passwords or the log, and the tracker doesn't keep your
internet address. Crashes are deleted after 90 days. **Delete my reports** makes a new random ID, so older crashes aren't tied
to your phone any more.

## Your reports

**Settings › Help › Your reports** lists what you sent from this phone and what became of it: received, taken up, fixed or
done (and in which version), or not planned, with a link to it on the forum. When something is fixed or decided, a notice on Home says so once.

Siansa itself has no accounts, so your phone makes a random ID with your first report (or crash, if you send those), which ties your reports together. It says
nothing about you or your phone, and isn't in backups. Once you've sent something, Siansa asks siansa.app now and then
(at most every six hours, and when you open **Report or suggest**) for news about it; before that it asks nothing.

**Delete my reports** deletes everything you sent from our server, with its logs, and the ID. A cleaned log in our error tracker isn't reached by it, and is deleted after 30 days. What was already posted on
the forum or on GitHub stays there, and so does your forum account, if you made one: Siansa is no longer connected to it. Write to help@siansa.app to have them removed. Finished reports are deleted after a year anyway.
If you uninstall Siansa, the ID is gone, and the reports can't be found from the app any more.

## Backups

A backup file (**Settings › Backup**) is yours to save and keep. It never holds passwords, tokens or API keys, so after
restoring on a new phone you sign in to your servers again. Restoring one with another server address than your phone has
means signing in there again too: your password is never sent to an address that came from a file.

A backup to Siansa Beats, if you turn it on, holds those too. It is locked on the phone with your backup password before
it goes to your own server, so Siansa Beats can't read it. See [Settings › Backup](settings.md#backup).
