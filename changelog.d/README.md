# Changelog notes

Each pull request adds one file here, for example `changelog.d/issue-42.md`, instead of editing
`CHANGELOG.md` or `version.txt`:

```markdown
### Fixed
- **Covers flashed a placeholder in lists.** They now show straight away.
```

Use `### Fixed`, `### Added` or `### Changed`, written for the app's user in plain words. When the change is
merged to main, CI raises the version by the size of the change:

- **Fixes and small changes** raise the last number: 0.1.3 → 0.1.4.
- **New features** (any note with `### Added`) raise the middle number: 0.1.3 → 0.2.0. A note can also ask for
  this with a line `<!-- release: minor -->`, for a big rework that adds nothing new.
- **1.0** and later major versions only come when a note says `<!-- release: major -->`.
- **A number of the owner's choice**: a note with `<!-- release: 1.5.0 -->` makes the release that version, when it's
  above the current one.

It then adds a new section to the top of `CHANGELOG.md` from every
note waiting here, publishes the release with it, and removes the notes. Pull requests never conflict
over the changelog or the version this way.

## The finished result, not the steps

The changelog lists what a release brings, not how it got there. Something no release has yet has one note, the
file its first pull request added:

- A later pull request that reshapes it (a height, a name, a place, one more choice) edits that note.
- A fix to it adds no note: nobody ever had the fault.
- Taking it out again deletes its note.

So a card that was added, resized twice and renamed before the release is one line under Added, and a card that was
added and removed again is no line at all. A change nobody would notice gets no note.

A big release can open with words of its own: in one note, lines under `### Intro` come first in the release's
section, with no heading, and `### Highlights` follows them, before Fixed, Added and Changed.
