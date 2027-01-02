# Privacy, logs and reporting problems

## Privacy in short

Siansa has no accounts, no ads, no analytics and no tracking. Your settings, history and downloads stay on your phone, and
your passwords are encrypted there. Uninstalling Siansa removes them.

We only get something from you when you send a [report](#report-a-problem), or if you switch on
[Send crashes](#crashes).

Everything else goes to services you set up or use yourself:

- your music server, Siansa Beats or AudioMuse-AI, and Audiobookshelf
- the AI service you pick, if any
- Last.fm, ListenBrainz or Koito, if you connect them
- Open-Meteo, if your mixes may go by the weather: your location, rounded to about 10 km
- Deezer, for the pictures and 30-second previews on [Discover](discovery.md#discover)
- the radio stations and podcasts you play in [Your Stations](stations.md), and
  [Radio Browser](https://www.radio-browser.info) and the station's website for its logo
- Google's Cast library and Siansa's TV screen on siansa.app, when you cast to a Chromecast. The TV loads them, and nothing
  is sent back

[API › Other services](api.md#other-services) lists exactly what each one gets.

When you [set up a TV](tv.md#signing-in) from your phone, your logins go straight to it over your home network, encrypted
with a key that's only in the code on the TV.

The full privacy policy: <https://siansa.app/privacy>

## The log

The log helps us find problems. **Settings › Help › Debug logs** turns it on or off. It's on when you first install Siansa.

- It **never** holds passwords, tokens, API keys or your location.
- It **does** hold your servers' addresses and what you played.
- It stays on your phone unless you send or share it.

**Full requests** writes every request in full, for hard network problems. Leave it off unless we ask, as the log fills up
fast.

**Show the log** lets you read, save, share, copy or clear it.

## Report a problem

Go to **Settings › Help › Report or suggest**:

1. Pick **Bug**.
2. Turn on **Debug logs**, if they're off.
3. **Make the problem happen a few times**, so it's in the log.
4. Say what happened and what you expected, tick that you made it happen, and tap **Send report**.

A bug is always sent with its log.

**Who sees what:**

| | Public | Only the Siansa team |
|---|---|---|
| Your words | On [GitHub](https://github.com/echovaultstudio/Siansa/issues) and the [forum](https://forum.siansa.app) | |
| App and Android version, phone model, kind of music server, report id | On GitHub | On the forum |
| Your name and email address | | Yes |
| The log | | Yes, on our server and in a private repository. It may be read with AI tools, only to fix the problem, and is deleted afterwards |

**Your email address** is optional. With it, you get an email when someone answers, with a link to stop them. Without it, we
can't reach you.

**Use a forum account**, once you've typed an address, emails you a link to make or connect one. What you send with that
address is then posted under your name there. It's off unless you turn it on. Leave the address empty to send something
without your name.

## Suggest something

The same page takes a **Feature request** or **Feedback**. No log is sent. Your words are posted on the
[forum](https://forum.siansa.app), not on GitHub. The app and Android version, your device's model and the kind of server go
along, for the Siansa team only. With a connected forum account, it's posted under your name there.

## Crashes

**Settings › Help › Send crashes** is off unless you turn it on. While it's off, nothing about a crash leaves your phone.

While it's on, Siansa tells our own error tracker (errors.siansa.app) when it crashes or freezes, or when a song, a library
sync or a download fails. A server that just can't be reached isn't reported.

- **Sent:** what kind of error it was and where in the code, for a song also its kind of file (such as FLAC) and what Siansa
  tried to get it playing, the app and Android version, your device's make and model, the
  kind of music server, and a random ID, the same as for [your reports](#your-reports).
- **Never sent:** your name, your music, your server's address, your passwords or the log. Your internet address isn't
  kept.

Crashes are deleted after 90 days.

## Your reports

**Settings › Help › Your reports** lists what you sent from this phone and what became of it. When something is fixed or
decided, Home tells you once.

As Siansa has no accounts, your phone makes a random ID with your first report or crash. It says nothing about you, and isn't
in backups. Once you've sent something, Siansa asks siansa.app now and then for news about it.

**Delete my reports** deletes what you sent from our server, logs included, and your phone gets a new ID. What was posted on
the forum or GitHub stays, and so does your forum account: write to help@siansa.app to have them removed. Finished reports
are deleted after a year anyway.

If you uninstall Siansa, the ID is gone, so your reports can't be found from the app any more.

## Backups

A **backup file** never holds passwords, tokens or API keys. If it has another server address than your phone, you sign in
again there, so a file from someone else can't send your password anywhere.

A **backup to Siansa Beats** does hold them. It's locked on your phone with your backup password before it's sent, so Siansa
Beats can't read it. See [Settings › Backup](settings-look.md#backup).
