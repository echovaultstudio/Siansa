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

# A player that can be told what it's doing and a screen that can be read, for the tests that play.
PLAYING = r"""
const on = {}, parts = {}, timers = [], loads = [];
let clock = 1e9, now = { state: 'IDLE', at: 0, long: NaN, media: null, items: [], index: 0 };
const Date = { now: () => clock };
const setTimeout = f => timers.push(f), clearTimeout = n => { if (n) timers[n - 1] = null; };
const wait = ms => { for (const end = clock + ms; clock < end; clock += 250) timers.splice(0).forEach(f => f && f()); };
document.getElementById = id => parts[id] = parts[id] || Object.assign(any(), { dataset: {}, style: {}, names: new Set(),
  classList: { toggle(c, yes) { yes ? parts[id].names.add(c) : parts[id].names.delete(c); }, add(c) { parts[id].names.add(c); },
    remove(c) { parts[id].names.delete(c); }, contains: c => parts[id].names.has(c) } });
Object.assign(player, {
  addEventListener: (type, f) => (on[type] = on[type] || []).push(f), getMediaInformation: () => now.media, getPlayerState: () => now.state,
  getCurrentTimeSec: () => now.at, getDurationSec: () => now.long, load: req => { loads.push(req); return new Promise(done => { req.done = done; }); },
  getQueueManager: () => ({ getItems: () => now.items, getCurrentItemIndex: () => now.index }),
});
messages.PlayerState = types;
messages.LoadRequestData = messages.QueueData = messages.QueueItem = class {};
const play = (index, at) => { now = { ...now, state: 'PLAYING', index, at, media: now.items[index].media }; render(); tick(); };
const fire = type => on[type].forEach(f => f({ detailedErrorCode: 104 }));
const shows = () => parts.now.classList.contains('hidden') ? 'splash' : 'song';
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


    def scene(self, steps, **given):
        """Runs [steps] inside the page, with [given] as values, and returns what they return."""
        with open(PAGE, encoding="utf-8") as f:
            page = re.search(r"<script>\n(.*?)</script>", f.read(), re.S).group(1)
        script = STAND_INS + PLAYING + "{\n" + page + "\nconst given = " + json.dumps(given) + ";\n(async () => {" + steps + "})().then(seen => console.log(JSON.stringify(seen)));\n}"
        ran = subprocess.run(["node", "-e", script], capture_output=True, text=True, timeout=30)
        self.assertEqual(0, ran.returncode, ran.stderr)
        return json.loads(ran.stdout)

    def test_the_time_counts_from_the_songs_start_after_a_seek_in_a_converted_song(self):
        for start in ("&timeOffset=56", "&StartTimeTicks=560000000"):
            shown = self.scene("""
              interceptors.LOAD(given.load);
              now = { ...now, state: 'PLAYING', at: 2, media: given.load.queueData.items[0].media };
              delete now.media.duration;
              tick();
              return [parts.pos.textContent, parts.dur.textContent];
            """, load={"type": "LOAD", "queueData": {"items": [{"media": {**media(SUBSONIC + start), "duration": 193, "customData": {
                "siansaSongId": "tr-1", "opusUrl": SUBSONIC + start, "mp3Url": SUBSONIC + start}}}]}})
            self.assertEqual(["0:58", "4:09"], shown)

    # The phone's queue of three songs, the second playing, with a seek to 56 s that fails: the TV goes to the third.
    CUT_OFF = """
      const load = given.load;
      load.queueData.items.forEach((item, i) => { item.media.customData.siansaEntry = i + 1; });
      interceptors.LOAD(load);
      now.items = load.queueData.items;
      const cut = () => {
        play(1, 14);
        interceptors.SEEK({ type: 'SEEK', senderId: 'phone', currentTime: 56 });
        tick();  // the player's time lags behind the seek
        return stop(56);
      };
      // The song stops: the TV goes to the third by itself, then says what failed. What the page loads for it.
      const stop = at => {
        interceptors.LOAD({ type: 'LOAD', media: now.items[2].media });
        now = { ...now, index: 2, media: now.items[2].media, at };
        fire('ERROR');
        return loaded();
      };
      const loaded = () => { const l = loads[loads.length - 1]; return [l.queueData.startIndex, l.currentTime, l.media.contentType]; };
      wait(2000);
    """

    def three_songs(self):
        return {"type": "LOAD", "senderId": "phone", "queueData": {"items": [
            {"media": {**media(API_KEY + "&n=%d" % n), "duration": 249}} for n in range(3)]}}

    def test_a_song_cut_off_by_a_seek_plays_again_from_there(self):
        shown = self.scene(self.CUT_OFF + "const one = cut(); retrying = null; return [one, cut()];", load=self.three_songs())
        # As it was the first time, as Opus when it fails again; never the next song.
        self.assertEqual([1, 56, "audio/flac"], shown[0])
        self.assertEqual([1, 56, "audio/ogg"], shown[1])

    def test_a_song_cut_off_with_no_other_to_go_to_plays_again_from_there(self):
        # One on repeat stays the song playing; after the last one the player has no song and no queue left.
        for ended in ("now = { ...now, at: 0 };", "now = { ...now, state: 'IDLE', at: 0, media: null, items: [] };"):
            shown = self.scene(self.CUT_OFF + """
          play(1, 14);
          interceptors.SEEK({ type: 'SEEK', senderId: 'phone', currentTime: 56 });
        """ + ended + " fire('ERROR'); return loaded();", load=self.three_songs())
            self.assertEqual([1, 56, "audio/flac"], shown)

    def test_a_song_the_phone_loads_anew_and_cant_play_starts_as_the_next_kind(self):
        shown = self.scene(self.CUT_OFF + """
          play(1, 14);
          interceptors.LOAD(given.load);
          now = { ...now, state: 'BUFFERING', at: 0 };
          tick();
          wait(2000);
          tick();
          fire('ERROR');
          return loaded();
        """, load=self.three_songs())
        self.assertEqual([1, 0, "audio/ogg"], shown)

    def test_a_next_song_that_cant_play_is_the_one_loaded_again(self):
        for at, to in ((248, 0), (14, 248)):
            shown = self.scene(self.CUT_OFF + """
          play(1, given.at);
          if (given.to) interceptors.SEEK({ type: 'SEEK', senderId: 'phone', currentTime: given.to });
          return stop(0);
        """, load=self.three_songs(), at=at, to=to)
            self.assertEqual([2, 0, "audio/ogg"], shown)

    def test_a_song_that_fails_while_it_loads_again_goes_on_to_the_next_kind(self):
        shown = self.scene(self.CUT_OFF + """
          const seen = [cut()];
          for (let i = 0; i < 3; i++) { if (i === 2) now.state = 'IDLE'; fire('ERROR'); fire('ERROR'); wait(500); seen.push(loaded()); }
          return [seen, loads.length, shows(), parts['splash-note'].textContent];
        """, load=self.three_songs())
        # The same song from the same place each time; after MP3 there's nothing left to try.
        self.assertEqual([[[1, 56, "audio/flac"], [1, 56, "audio/ogg"], [1, 56, "audio/mpeg"], [1, 56, "audio/mpeg"]], 3, "splash"], shown[:3])
        self.assertIn("couldn\u2019t play", shown[3])

    def test_a_load_that_says_it_worked_after_its_error_still_goes_on_to_the_next_kind(self):
        shown = self.scene(self.CUT_OFF + """
          cut();
          fire('ERROR');
          loads[0].done();
          await new Promise(setImmediate);
          wait(500);
          return loaded();
        """, load=self.three_songs())
        self.assertEqual([1, 56, "audio/ogg"], shown)

    def test_a_seek_while_a_song_loads_again_counts_when_that_load_fails(self):
        shown = self.scene(self.CUT_OFF + """
          cut();
          fire('ERROR');
          interceptors.SEEK({ type: 'SEEK', senderId: 'phone', currentTime: 80 });
          wait(500);
          return loaded();
        """, load=self.three_songs())
        self.assertEqual([1, 80, "audio/ogg"], shown)

    def test_what_was_asked_while_a_song_loads_again_holds_when_that_load_fails(self):
        shown = self.scene(self.CUT_OFF + """
          cut();
          interceptors.PAUSE({ type: 'PAUSE', senderId: 'phone' });
          interceptors.QUEUE_UPDATE({ type: 'QUEUE_UPDATE', senderId: 'phone', repeatMode: 'REPEAT_SINGLE' });
          now.items = now.items.slice(1);  // the phone takes out the first song, so the others move up
          fire('ERROR');
          wait(500);
          return [loads[0].autoplay, loads[1].autoplay, loads[1].queueData.repeatMode, loads[1].queueData.items.length, loaded()];
        """, load=self.three_songs())
        self.assertEqual([True, False, "REPEAT_SINGLE", 2, [0, 56, "audio/ogg"]], shown)

    def test_a_song_taken_out_of_the_queue_during_a_seek_stays_out(self):
        shown = self.scene(self.CUT_OFF + """
          play(1, 14);
          interceptors.SEEK({ type: 'SEEK', senderId: 'phone', currentTime: 56 });
          now.items = now.items.slice(0, 2);
          tick();
          now = { ...now, state: 'IDLE', at: 0, media: null, items: [] };
          fire('ERROR');
          return [loads[0].queueData.items.length, loaded()];
        """, load=self.three_songs())
        self.assertEqual([2, [1, 56, "audio/flac"]], shown)

    def test_another_song_chosen_ends_loading_again(self):
        shown = self.scene(self.CUT_OFF + """
          cut();
          fire('ERROR');
          interceptors.QUEUE_UPDATE({ type: 'QUEUE_UPDATE', senderId: 'phone', jump: 1 });
          wait(500);
          return loads.length;
        """, load=self.three_songs())
        self.assertEqual(1, shown)

    def test_another_repeat_choice_keeps_loading_again(self):
        shown = self.scene(self.CUT_OFF + """
          cut();
          fire('ERROR');
          interceptors.QUEUE_UPDATE({ type: 'QUEUE_UPDATE', senderId: 'phone', repeatMode: 'REPEAT_ALL' });
          wait(500);
          return loaded();
        """, load=self.three_songs())
        self.assertEqual([1, 56, "audio/ogg"], shown)

    def test_the_song_stays_on_screen_between_songs(self):
        shown = self.scene(self.CUT_OFF + """
          const seen = [];
          play(1, 14);
          const none = () => { now = { ...now, state: 'IDLE', media: null }; render({}); };
          interceptors.LOAD({ type: 'LOAD', media: now.items[2].media });
          none(); wait(5000); seen.push(shows());
          play(2, 0); seen.push(shows());
          none(); seen.push(shows()); wait(1000); seen.push(shows()); wait(1000); seen.push(shows());
          return seen;
        """, load=self.three_songs())
        self.assertEqual(["song", "song", "song", "song", "splash"], shown)


if __name__ == "__main__":
    unittest.main()
