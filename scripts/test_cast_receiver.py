"""Siansa's TV screen (cast-receiver/index.html) keeps the songs' addresses to itself and hands the player the right one."""
import json
import os
import re
import shutil
import subprocess
import unittest

PAGE = os.path.join(os.path.dirname(__file__), "..", "cast-receiver", "index.html")

# The page's own code, run in Node with stand-ins for the browser and Google's Cast library, which keep the
# interceptors and the address resolver the page sets. Reads a list of messages from the phone and answers, for each, the
# message as the player gets it and the address each song is played from.
STAND_INS = r"""
const any = () => new Proxy(function () {}, {
  get: (t, k) => k === Symbol.toPrimitive ? () => '' : k in t ? t[k] : (t[k] = any()), apply: () => any(), construct: () => any(),
});
const interceptors = {};
let resolver = null;
// The first song of all is the one playing, the second waits in the queue.
const inUse = [];
const player = new Proxy({ getMediaInformation: () => inUse[0], getQueueManager: () => ({ getItems: () => inUse.slice(1).map(media => ({ media })) }), setMessageInterceptor: (type, f) => { interceptors[type] = f; }, setMediaUrlResolver: f => { resolver = f; } }, { get: (t, k) => t[k] || (() => {}) });
const types = new Proxy({}, { get: (t, k) => k });
const messages = new Proxy({ MessageType: types }, { get: (t, k) => t[k] || any() });
const cast = { framework: {
  messages, events: { EventType: types }, system: { EventType: types, MessageType: types }, CastReceiverOptions: class {},
  CastReceiverContext: { getInstance: () => ({ getPlayerManager: () => player, addEventListener() {}, sendCustomMessage() {}, start() {} }) },
} };
const document = any();
const window = { addEventListener() {} };
const setInterval = () => 0;
"""
ASK = r"""
const asked = JSON.parse(require('fs').readFileSync(0, 'utf8'));
console.log(JSON.stringify(asked.map(message => {
  const got = interceptors[message.type](message);
  const items = got.items || got.queueData.items;
  if (inUse.length < 2) inUse.push(items[0].media);
  return { got, inUse: inUse.map(media => resolver({ media })), plays: items.map(i => resolver({ media: i.media })) };
})));
"""

SUBSONIC = "https://music.example/navidrome/rest/stream?u=max&t=0a1b2c&s=salty&v=1.16.1&c=siansa&f=json&id=tr-1&format=opus&maxBitRate=320"
PASSWORD = "https://music.example/rest/stream?u=max&p=enc:736573616d65&id=tr-1&format=raw"
API_KEY = "https://music.example/rest/stream?apiKey=sesame&id=tr-1&format=flac"
EMBY = "http://192.168.1.10:8096/emby/Audio/7/stream.ogg?Static=false&AudioCodec=opus&api_key=sesame&PlaySessionId=9"
JELLYFIN = "http://192.168.1.10:8096/Audio/7/stream?Static=true&ApiKey=sesame"
PROXY = "https://door:sesame@music.example/rest/getCoverArt?id=al-1&size=800&u=max&t=0a1b2c&s=salty#x"
SECRETS = ["sesame", "736573616d65", "0a1b2c", "salty", "u=max", "door"]


def media(url):
    return {
        "contentId": "tr-1", "contentUrl": url, "contentType": "audio/ogg", "duration": 200,
        "metadata": {"title": "What? A song: http", "artist": "Artist", "images": [{"url": PROXY}]},
        "customData": {
            "siansaSongId": "tr-1", "siansaEntry": 12, "originalUrl": url, "originalType": "audio/flac", "converted": True,
            "opusUrl": url, "mp3Url": url, "baseUrl": url, "baseType": "audio/ogg",
        },
    }


def load(url):
    return {"type": "LOAD", "media": media(url), "queueData": {"items": [{"media": media(url), "customData": {"siansaEntry": 12}}]}}


def insert(url):
    return {"type": "QUEUE_INSERT", "items": [{"media": media(url), "customData": {"siansaEntry": 12}}]}


@unittest.skipUnless(shutil.which("node"), "needs Node")
class CastReceiverAddresses(unittest.TestCase):
    def ask(self, *asked):
        with open(PAGE, encoding="utf-8") as f:
            page = re.search(r"<script>\n(.*?)</script>", f.read(), re.S).group(1)
        ran = subprocess.run(["node", "-e", STAND_INS + "{\n" + page + "\n}\n" + ASK], input=json.dumps(asked), capture_output=True, text=True, timeout=30)
        self.assertEqual(0, ran.returncode, ran.stderr)
        return json.loads(ran.stdout)

    def test_the_queue_has_short_addresses_and_plays_from_the_whole_ones(self):
        for url in (SUBSONIC, PASSWORD, API_KEY, EMBY, JELLYFIN, PROXY):
            for answer in self.ask(load(url), insert(url)):
                text = json.dumps(answer["got"])
                for secret in SECRETS:
                    self.assertNotIn(secret, text, url)
                self.assertEqual([url], answer["plays"])

    def test_the_best_address_is_the_one_played(self):
        original, opus, mp3 = (SUBSONIC.replace("format=opus", "format=" + f) for f in ("raw", "opus", "mp3"))
        every = insert(opus)
        every["items"][0]["media"]["customData"].update(originalUrl=original, opusUrl=opus, mp3Url=mp3, converted=False)
        lossy = insert(opus)
        lossy["items"][0]["media"]["customData"] = {"opusUrl": opus, "mp3Url": mp3}
        older = insert(mp3)
        older["items"][0]["media"]["customData"] = {"siansaSongId": "tr-1"}
        answers = self.ask(every, lossy, older)
        self.assertEqual([[original], [opus], [mp3]], [a["plays"] for a in answers])
        self.assertEqual(["audio/flac", "audio/ogg", "audio/mpeg"], [a["got"]["items"][0]["media"]["contentType"] for a in answers])

    def test_a_song_with_nothing_but_an_address(self):
        bare = {"type": "QUEUE_INSERT", "items": [{"media": {"contentId": SUBSONIC, "contentType": "audio/mp4"}}]}
        answer = self.ask(bare)[0]
        self.assertNotIn("salty", json.dumps(answer["got"]))
        self.assertEqual([SUBSONIC], answer["plays"])
        self.assertEqual("audio/mp4", answer["got"]["items"][0]["media"]["contentType"])

    def test_two_starts_of_one_song_stay_apart(self):
        for url, start in ((SUBSONIC, "timeOffset=30"), (EMBY, "StartTimeTicks=300000000")):
            whole, later = [a["got"]["items"][0]["media"]["contentUrl"] for a in self.ask(insert(url), insert(url + "&" + start))]
            self.assertNotEqual(whole, later)
            self.assertIn(start, later)

    def test_the_song_playing_and_the_queue_are_never_forgotten(self):
        later = [insert(API_KEY + "&n=%d" % n) for n in range(2500)]
        answers = self.ask(insert(SUBSONIC), insert(PASSWORD), *later)
        self.assertEqual({(SUBSONIC, PASSWORD)}, {tuple(a["inUse"]) for a in answers[1:]})
        self.assertEqual([API_KEY + "&n=2499"], answers[-1]["plays"])

    def test_the_phone_still_reads_what_it_needs(self):
        songs = [a["got"]["items"][0]["media"] for a in self.ask(insert(SUBSONIC), insert(EMBY), insert(JELLYFIN))]
        self.assertEqual("https://music.example/navidrome/rest/stream?id=tr-1&format=opus", songs[0]["contentUrl"])
        self.assertEqual("http://192.168.1.10:8096/emby/Audio/7/stream.ogg?Static=false&AudioCodec=opus", songs[1]["contentUrl"])
        self.assertEqual("http://192.168.1.10:8096/Audio/7/stream?Static=true", songs[2]["contentUrl"])
        self.assertEqual("https://music.example/rest/getCoverArt?id=al-1&size=800", songs[0]["metadata"]["images"][0]["url"])
        self.assertEqual("What? A song: http", songs[0]["metadata"]["title"])
        self.assertEqual("tr-1", songs[0]["contentId"])
        marks = {k: v for k, v in songs[0]["customData"].items() if k != "tvSong"}
        self.assertEqual({"siansaSongId": "tr-1", "siansaEntry": 12, "originalType": "audio/flac", "converted": True}, marks)


if __name__ == "__main__":
    unittest.main()
