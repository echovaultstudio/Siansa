#!/usr/bin/env python3
"""Siansa Beats for the showcase (the README's and website's screenshots): the real service, from a checkout of
echovaultstudio/siansa-beats, reading the showcase's Navidrome, with a stand-in for the beat model (PyTorch and the
model files would take the run's time and disk). The stand-in gives every song a steady grid, four beats a bar, at
one of a few close tempos, so DJ mixes can be started and blended. Loudness, fades and keys are measured for real.
The sound models are stood in for too (Hearer): songs of a genre sound alike. Genres come from the songs' tags.

    python3 beats_service.py <siansa-beats checkout>/beats <port> <Navidrome address> <data folder>

Then it switches every library on and waits until all songs are analysed.
"""
import json
import os
import subprocess
import sys
import threading
import time
import urllib.request

TEMPOS = [120.0, 122.0, 124.0, 126.0]
# How lively the library's genres are (catalog.py's), from 0 to 1.
ENERGY = {"Ambient": 0.1, "Modern Classical": 0.15, "Lo-Fi": 0.25, "Indie Folk": 0.3, "Singer-Songwriter": 0.3,
          "Dream Pop": 0.35, "Jazz": 0.4, "Downtempo": 0.4, "Chillwave": 0.4, "Post-Rock": 0.45, "Soul": 0.5,
          "Neo-Soul": 0.5, "Synthwave": 0.7, "Indie Pop": 0.7, "Indie Rock": 0.75, "Afrobeat": 0.8,
          "Electropop": 0.8, "House": 0.85, "Techno": 0.9}


def genre_of(path):
    """The genre in the tag of the song at [path]."""
    found = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format_tags=genre", "-of", "default=nk=1:nw=1", path],
                           capture_output=True, text=True, check=True)
    return found.stdout.strip()


class Tracker:
    loaded, load_seconds, device, device_name, device_note = True, 0.0, "cpu", "a stand-in", None

    def __call__(self, samples):
        seconds = len(samples) / 22_050
        period = 60.0 / TEMPOS[len(samples) % len(TEMPOS)]
        beats = [round(i * period, 3) for i in range(int((seconds - 0.5) / period))]
        return beats, beats[::4]


class Hearer:
    """A stand-in for the models that hear a song's sound (MusiCNN and CLAP, hundreds of megabytes): each song gets
    its genre's vectors with some of its own, from its file, and its genre's energy. So the songs of a genre sound
    alike, as DJ mixes, the mixes from the listening and Your Sound need."""

    available, loaded, load_seconds = True, True, 0.0

    def __call__(self, path):
        import hashlib

        import numpy as np

        def drawn(data):
            return np.random.default_rng(int.from_bytes(hashlib.sha256(data).digest()[:8], "little"))

        genre = genre_of(path)
        with open(path, "rb") as f:
            own, shared = drawn(f.read()), drawn(genre.encode())
        clap = (shared.normal(size=512) + 0.5 * own.normal(size=512)).astype(np.float32)
        clap /= np.linalg.norm(clap)
        musicnn = (shared.normal(size=200) + 0.5 * own.normal(size=200)).astype(np.float32)
        energy = min(0.95, max(0.05, ENERGY.get(genre, 0.5) + float(own.uniform(-0.08, 0.08))))
        return {"musicnn": musicnn.tobytes(), "clap": clap.tobytes(),
                "moods": "electronic:0.500,chillout:0.400", "other": "danceable:0.50,happy:0.50,relaxed:0.50",
                "energy": energy}

    def unload(self):
        return False

    def feelings(self):
        return None


def call(base, path, body=None):
    request = urllib.request.Request(base + path, data=None if body is None else json.dumps(body).encode(),
                                     headers={"Content-Type": "application/json"}, method="GET" if body is None else "POST")
    with urllib.request.urlopen(request, timeout=30) as answer:
        return json.loads(answer.read() or b"null")


def score(store):
    """Each song's energy and mood on Essentia's scale (about 1 to 9), from the energy its genre gave it: a stand-in for
    its emoMusic model. The mixes are named by them."""
    with store._write():
        store.db.execute("INSERT OR REPLACE INTO arousal (song_id, value, valence, sound_at) "
                         "SELECT song_id, 1 + 8 * energy, 3 + 4 * energy, at FROM sound WHERE energy IS NOT NULL")
    store.energy_changes += 1


def main(code, port, navidrome, data):
    sys.path.insert(0, code)
    from beats import log
    from beats.server import App, Config, make_server

    os.makedirs(data, exist_ok=True)
    log.setup("info")
    app = App(Config({"NAVIDROME_URL": navidrome, "NAVIDROME_USER": os.environ.get("ND_USER", "admin"), "NAVIDROME_PASSWORD": os.environ.get("ND_PASSWORD", "admin"),
                      "DATA_DIR": data, "PORT": str(port),
                      # Where it looks for its sound models: the website's Beats pictures (siansa-dev's beats-shots.py)
                      # start it again with a folder of empty files named as them, so its page shows the seeded data.
                      "MODELS_DIR": os.environ.get("MODELS_DIR", "/models")}), tracker=Tracker(), hearer=Hearer())
    app.worker.start()
    threading.Thread(target=lambda: make_server(app, host="0.0.0.0", port=port).serve_forever(), daemon=True).start()

    base = f"http://127.0.0.1:{port}"
    for _ in range(60):
        try:
            call(base, "/api/health")
            break
        except OSError:
            time.sleep(0.5)
    libraries = call(base, "/api/libraries")
    found = libraries.get("libraries", libraries) if isinstance(libraries, dict) else libraries
    ids = [str(l["id"]) for l in found]
    chosen = call(base, "/api/libraries", {"ids": ids})
    print("Libraries:", ids, chosen, flush=True)
    wanted = int(chosen.get("songs") or chosen.get("queued") or 0)
    end = time.time() + 900
    while time.time() < end:
        caps = call(base, "/api/v1/capabilities")["features"]
        grids, loud = caps["beat_grids"]["songs"], caps["loudness"]["songs"]
        heard = call(base, "/api/status")["sound"]["sound"]
        print(f"Siansa Beats: {grids} grids, {loud} loudness, {heard} heard", flush=True)
        # Every song with its grid and loudness (a song or two the stand-in can't read doesn't hold it up).
        if wanted and min(grids, loud, heard) >= wanted - 2:
            break
        time.sleep(5)
    score(app.store)
    print("Siansa Beats ready", flush=True)
    while True:
        time.sleep(3600)


if __name__ == "__main__":
    main(sys.argv[1], int(sys.argv[2]), sys.argv[3], sys.argv[4])
