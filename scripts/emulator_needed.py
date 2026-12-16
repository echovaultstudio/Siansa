"""Whether changed files (one path per line on stdin) need the emulator tests (issue #241).

The emulator runs the app: its code, screens, resources, build and the Navidrome test server. Screen-only
changes need it too, because the spacing checks and the tour run there. Changelog notes, docs, the AudioMuse
plugin and other workflows don't. Exit code 0: run them; 1: skip.

With --ui: whether a pull request changes what the user sees or how it responds (the screens, their resources, the
emulator tests themselves), so the emulator tests run on it before it's merged, label or no label (ui-tests.yml).
"""

import re
import sys

NEEDED = re.compile(
    r"^(app/|gradle/|scripts/test-server|cast-receiver/)"
    r"|\.gradle\.kts$|^gradle\.properties$|^\.github/workflows/ci\.yml$"
)


UI = re.compile(
    r"^app/src/(main|dev)/java/app/siansa/ui/|^app/src/(main|dev)/res/|^app/src/androidTest/"
    r"|^\.github/workflows/(ui-tests|device-tests)\.yml$"
)


def needed(paths):
    return any(NEEDED.search(p.strip()) for p in paths if p.strip())


def ui_needed(paths):
    """True when a pull request changes the screens, their resources or the emulator tests."""
    return any(UI.search(p.strip()) for p in paths if p.strip())


if __name__ == "__main__":
    check = ui_needed if "--ui" in sys.argv[1:] else needed
    sys.exit(0 if check(sys.stdin.read().splitlines()) else 1)
