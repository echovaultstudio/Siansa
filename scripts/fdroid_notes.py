#!/usr/bin/env python3
"""A version's "What's new" for the F-Droid repo: the same text Google Play gets (issue #1811).

  python3 scripts/fdroid_notes.py 1.11.0 > fdroid-notes.txt

The short note written for Play (play-notes/<version>.md) when there is one, else the release's own notes
(notes/<version>.md), as plain text of at most 500 characters (play_upload.plain_notes). The release sends it to the
F-Droid repo for the phone and the TV build, which keeps it as that version's What's new.
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import play_upload  # noqa: E402


def notes_file(version, root="."):
    """The note Play gets for [version]: play-notes/<version>.md, else notes/<version>.md."""
    play = os.path.join(root, "play-notes", f"{version}.md")
    return play if os.path.isfile(play) else os.path.join(root, "notes", f"{version}.md")


def notes(version, root="."):
    """That note as plain text, or "" when there is none."""
    path = notes_file(version, root)
    if not os.path.isfile(path):
        return ""
    with open(path, encoding="utf-8") as f:
        return play_upload.plain_notes(f.read())


if __name__ == "__main__":
    text = notes(sys.argv[1])
    if text:
        print(text)
