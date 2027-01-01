# AudioMuse-AI and the Siansa plugin

> New to Siansa? Use [Siansa Beats](siansa-beats.md) instead. It does everything on this page and more, by itself. This page
> is for those who already use AudioMuse-AI.

[AudioMuse-AI](https://github.com/NeptuneHub/AudioMuse-AI) runs on your own server and analyses how your songs sound. Siansa
can ask it for mixes and similar music.

## What you get

| | Needs |
|---|---|
| Mixes by sound, vibes, mood radios, Wind down, search by sound, Create a Vibe | AudioMuse-AI with its text search on |
| Song radio, similar songs, song path, Your Sound | AudioMuse-AI |
| Similar albums and artists, even volume without tags, smart crossfades | The Siansa Analysis plugin too |

DJ mixes, genres by sound, Siansa Beats' mixes and Discover need Siansa Beats.

## Set up AudioMuse-AI in Siansa

You need AudioMuse-AI 3.6.4 or later. Go to **Settings › Services › AudioMuse-AI**, which shows while Siansa Beats is off:

1. Enter its address, for example `http://192.168.1.10:8000`.
2. If it has a login, enter an **API token**, or your user name and password.
3. Tap **Test**, then **Save**.

## Install the Siansa Analysis plugin

The plugin still works, but it's no longer worked on.

1. In AudioMuse-AI, open **Plugins › Repositories** and add:
   ```
   https://raw.githubusercontent.com/echovaultstudio/siansa-beats/main/manifest.json
   ```
2. In the **Catalog** tab, install **Siansa Analysis** and apply the restart.

New songs are measured when AudioMuse-AI analyses them. Older ones follow a few at a time. To do them all at once, use
**Measure all songs** on the plugin's settings page. A large library takes hours or days, and AudioMuse-AI's own jobs wait
meanwhile. **Stop now** ends it and keeps what's done.

## Several music servers in one AudioMuse-AI

If your AudioMuse-AI serves more than one music server, Siansa has to say which one it means. Go to **Settings › Your
server**, open the card of your music server, and enter its name under **Server name in AudioMuse-AI**, as AudioMuse-AI
shows it. Leave it empty for its default server. Each login has its own.

AudioMuse-AI also has to know the songs on each server. Analyse them, or run **Align** in its setup. If Siansa says
"AudioMuse doesn't know this song", see [Troubleshooting](troubleshooting.md#audiomuse-doesnt-know-this-song).
