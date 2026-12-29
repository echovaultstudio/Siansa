#!/usr/bin/env python3
"""The README's and docs' pictures from the showcase screenshots (issue #741): each screen in a phone, the TV app's
in a TV's frame, and the three-phone picture at the top.

    python3 docs/screenshots/compose.py SHOTS_FOLDER docs/screenshots

SHOTS_FOLDER holds the full-size screenshots the showcase workflow takes (the showcase-shots branch). Needs Pillow.
"""
import os
import sys

from PIL import Image, ImageDraw, ImageFilter

# The README's grid, three to a row, in order: (screenshot, file name).
SINGLES = [
    ("home", "home"),
    ("flow-shape", "flow"),
    ("vibe", "vibe"),
    ("now-playing", "now-playing"),
    ("lyrics", "lyrics"),
    ("album", "album"),
    ("listening", "listening"),
    ("listening-clock", "listening-clock"),
    ("library-grid", "library"),
    ("search", "search"),
    ("arrange", "arrange"),
    ("home-more-2", "home-more"),
    ("slide-dj", "dj-start"),
    ("dj-bar", "dj-bar"),
    ("services", "services"),
    # The two bottom bars: the Floating one is in every picture above, as on a new install; these are Classic, the
    # Floating one made small by scrolling, and its settings.
    ("home-classic", "classic-bar"),
    ("home-floating-scrolled", "floating-scrolled"),
    ("navigation-floating", "navigation"),
    # Discover (1.10), with made-up artists and albums.
    ("discover", "discover"),
    ("discover-releases", "discover-releases"),
    # Set up your TV (1.10): what a TV's QR code opens on the phone.
    ("tv-setup", "tv-setup"),
]
# The TV app's pictures (the showcase's tv-NAME.jpg, 1920 x 1080), each shown 400 px wide or more: (screenshot, file).
TVS = [
    ("tv-home", "tv-home"),
    ("tv-lyrics", "tv-now-playing"),
    ("tv-signin", "tv-signin"),
    ("tv-library", "tv-library"),
]
TV_WIDTH = 1280
# Each in the grid is shown 240 px wide: 540 px stays sharp on high-density screens.
SINGLE_WIDTH = 540
HERO = ["listening", "home", "now-playing"]  # left, middle (in front), right
# The theme colours the showcase shows Home in (ShowcaseTest's themeColourNames, theme-NAME.jpg), in order, each with a
# colour for its dot if it can't be read from the pictures: Siansa's amber and the seed colours of ui/Theme.kt.
THEMES = [
    ("siansa", (255, 181, 71)),
    ("ocean", (31, 111, 209)),
    ("forest", (46, 125, 79)),
    ("rose", (194, 65, 110)),
    ("sunset", (232, 105, 42)),
]
THEME_FADE_FRAMES = 7


def rounded_mask(size, radius):
    big = Image.new("L", (size[0] * 4, size[1] * 4), 0)
    ImageDraw.Draw(big).rounded_rectangle([0, 0, big.width - 1, big.height - 1], radius=radius * 4, fill=255)
    return big.resize(size, Image.LANCZOS)


def phone(shot, width):
    """[shot] in a slim black phone with rounded corners and a hairline edge, [width] px wide, on transparent."""
    bezel = round(width * 0.028)
    screen_w = width - 2 * bezel
    screen_h = round(shot.height * screen_w / shot.width)
    height = screen_h + 2 * bezel
    radius = round(width * 0.11)
    body = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    edge = Image.new("RGBA", (width, height), (52, 58, 66, 255))
    body.paste(edge, (0, 0), rounded_mask((width, height), radius))
    inner = Image.new("RGBA", (width - 2, height - 2), (8, 9, 11, 255))
    body.paste(inner, (1, 1), rounded_mask(inner.size, radius - 1))
    screen = shot.convert("RGB").resize((screen_w, screen_h), Image.LANCZOS)
    body.paste(screen, (bezel, bezel), rounded_mask((screen_w, screen_h), radius - bezel))
    return body


def tv(shot, width):
    """[shot] as a TV shows it: a thin dark frame with slightly rounded corners, [width] px wide, on transparent."""
    bezel = round(width * 0.008)
    screen_w = width - 2 * bezel
    screen_h = round(shot.height * screen_w / shot.width)
    height = screen_h + 2 * bezel
    radius = round(width * 0.014)
    body = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    body.paste(Image.new("RGBA", (width, height), (52, 58, 66, 255)), (0, 0), rounded_mask((width, height), radius))
    inner = Image.new("RGBA", (width - 2, height - 2), (8, 9, 11, 255))
    body.paste(inner, (1, 1), rounded_mask(inner.size, radius - 1))
    screen = shot.convert("RGB").resize((screen_w, screen_h), Image.LANCZOS)
    body.paste(screen, (bezel, bezel), rounded_mask((screen_w, screen_h), max(1, radius - bezel)))
    return body


def shadowed(img, blur, offset, alpha=150):
    pad = blur * 3
    canvas = Image.new("RGBA", (img.width + 2 * pad, img.height + 2 * pad), (0, 0, 0, 0))
    shadow = Image.new("RGBA", img.size, (0, 0, 0, alpha))
    canvas.paste(shadow, (pad, pad + offset), img.split()[3])
    canvas = canvas.filter(ImageFilter.GaussianBlur(blur))
    canvas.alpha_composite(img, (pad, pad))
    return canvas, pad


def hero(shots, out):
    w, h = 2400, 1240
    bg = Image.new("RGB", (w, h))
    px = bg.load()
    # Dark slate, lighter behind the middle phone, with a breath of amber low down: the brand's colours.
    for y in range(h):
        for x in range(0, w, 1):
            dx, dy = (x - w / 2) / (w * 0.55), (y - h * 0.42) / (h * 0.9)
            d = min(1.0, (dx * dx + dy * dy) ** 0.5)
            amber = max(0.0, 1 - (((x - w / 2) / (w * 0.35)) ** 2 + ((y - h * 1.05) / (h * 0.45)) ** 2) ** 0.5) * 0.35
            base = (27 * (1 - d) + 2 * d, 36 * (1 - d) + 3 * d, 48 * (1 - d) + 5 * d)
            px[x, y] = tuple(int(c + (a - c) * amber) for c, a in zip(base, (232, 165, 90)))
    canvas = bg.convert("RGBA")
    sides = [phone(shots[HERO[0]], 560), phone(shots[HERO[2]], 560)]
    middle = phone(shots[HERO[1]], 640)
    for img, x, y in ((sides[0], 300, 170), (sides[1], 2400 - 300 - 560, 170)):
        s, pad = shadowed(img, 28, 20)
        canvas.alpha_composite(s, (x - pad, y - pad))
    s, pad = shadowed(middle, 36, 26, 190)
    canvas.alpha_composite(s, ((w - middle.width) // 2 - pad, 90 - pad))
    # Rounded corners, so it sits well on GitHub's light and dark pages.
    mask = rounded_mask((w, h), 48)
    final = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    final.paste(canvas, (0, 0), mask)
    final.save(os.path.join(out, "hero.png"), optimize=True)


# How much the theme pictures must differ, summed over red, green and blue, for a place in them to count as the accent.
# Pictures that hardly differ (a showcase run that didn't switch the theme) leave nothing above it.
ACCENT_SPREAD = 8.0


def dot_colours(small, seeds):
    """Each theme dot's colour, as the app really shows it: where the pictures (a stack of them, one per theme) differ
    most from one another is the accent (the Home tab, the play button), so each picture's mean colour there. Where
    they don't differ enough to tell, each theme's seed colour from [seeds]."""
    import numpy as np

    spread = small.std(axis=0).sum(axis=-1)
    accent = spread >= max(np.percentile(spread, 99.5), ACCENT_SPREAD)
    if not accent.any():
        return list(seeds)
    return [tuple(int(c) for c in small[i][accent].mean(axis=0)) for i in range(len(seeds))]


def themes(shots, out):
    """themes.webp, the README's picture at the top: Home in each theme colour (the showcase's theme-NAME.jpg), in a
    phone that fades from one to the next, and the colours as dots beside it with a
    ring that moves to the one shown. Returns False when the showcase has none of them."""
    import numpy as np

    found = [(name, rgb) for name, rgb in THEMES if f"theme-{name}" in shots]
    if len(found) < 2:
        return False
    small = np.stack([np.asarray(shots[f"theme-{name}"].convert("RGB").resize((270, 600)), np.float32) for name, _ in found])
    found = [(name, rgb) for (name, _), rgb in zip(found, dot_colours(small, [rgb for _, rgb in found]))]
    w, h = 1200, 860
    phones = [phone(shots[f"theme-{name}"], 360) for name, _ in found]
    pw, ph = phones[0].size
    # The dots: one per colour, in a column to the right of the phone; the two together in the middle.
    dot, gap, apart = 64, 40, 190
    px, py = (w - pw - apart - dot) // 2, (h - ph) // 2
    dx = px + pw + apart
    shadow, pad = shadowed(phones[0], 30, 22, 170)
    tops = [(h - len(found) * dot - (len(found) - 1) * gap) // 2 + i * (dot + gap) for i in range(len(found))]

    # Dark slate, a little lighter behind the phone: the same in every frame, so it stays clean.
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    light = np.clip(1 - np.hypot((xx - (px + pw / 2)) / (w * 0.5), (yy - h * 0.45) / (h * 0.8)), 0, 1)
    bg = np.stack([c0 + (c1 - c0) * light for c0, c1 in ((8, 26), (10, 33), (14, 44))], -1)
    background = Image.fromarray(bg.clip(0, 255).astype(np.uint8)).convert("RGBA")
    background.alpha_composite(shadow, (px - pad, py - pad))

    def frame(a, b, t):
        """Home in colour [a] fading into [b], [t] of the way (0 to 1)."""
        canvas = background.copy()
        canvas.alpha_composite(Image.blend(phones[a], phones[b], t) if t else phones[a], (px, py))
        draw = ImageDraw.Draw(canvas)
        for i, (_, rgb) in enumerate(found):
            draw.ellipse([dx, tops[i], dx + dot, tops[i] + dot], fill=rgb + (255,))
        # The ring around the colour shown, moving to the next one.
        ring_top = tops[a] + (tops[b] - tops[a]) * (t * t * (3 - 2 * t))
        draw.ellipse([dx - 12, ring_top - 12, dx + dot + 12, ring_top + dot + 12], outline=(235, 238, 242, 255), width=4)
        final = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        final.paste(canvas, (0, 0), rounded_mask((w, h), 40))
        return final

    shown, ms = [], []
    for i in range(len(found)):
        nxt = (i + 1) % len(found)
        shown.append(frame(i, i, 0))
        ms.append(1700)
        for k in range(1, THEME_FADE_FRAMES + 1):
            shown.append(frame(i, nxt, k / (THEME_FADE_FRAMES + 1)))
            ms.append(55)
    path = os.path.join(out, "themes.webp")
    shown[0].save(path, "WEBP", save_all=True, append_images=shown[1:], duration=ms, loop=0,
                  quality=84, method=4)
    print(f"themes.webp: {os.path.getsize(path) // 1024} KB, {len(shown)} frames")
    return True


def main(src, out):
    os.makedirs(out, exist_ok=True)
    shots = {os.path.splitext(f)[0]: Image.open(os.path.join(src, f)) for f in os.listdir(src) if f.endswith((".jpg", ".png"))}
    missing = [n for n, _ in SINGLES + TVS if n not in shots] + [n for n in HERO if n not in shots]
    if missing:
        print("Missing screenshots:", ", ".join(sorted(set(missing))))
    for name, file in SINGLES:
        if name in shots:
            phone(shots[name], SINGLE_WIDTH).save(os.path.join(out, f"{file}.png"), optimize=True)
    for name, file in TVS:
        if name in shots:
            tv(shots[name], TV_WIDTH).save(os.path.join(out, f"{file}.png"), optimize=True)
    if all(n in shots for n in HERO):
        hero(shots, out)
    if not themes(shots, out):
        print("No theme colour screenshots (theme-NAME): themes.webp stays as it is")
    print("Written to", out)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
