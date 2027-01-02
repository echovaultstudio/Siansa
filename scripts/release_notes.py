#!/usr/bin/env python3
"""Changelog notes per change, combined into a release.

Every pull request adds one small file to changelog.d/ (e.g. changelog.d/issue-42.md) with its
"### Fixed" / "### Added" / "### Changed" notes, and leaves CHANGELOG.md and version.txt alone. That way
pull requests never conflict with each other over the changelog or the version number.

  prepare  Used by CI on every build. If changelog.d/ has notes, the next version is version.txt's
           raised by the size of the change (see level_of: fixes 0.1.3 → 0.1.4, new features 0.1.3 →
           0.2.0, 1.0 only when a note asks for it); version.txt and CHANGELOG.md are updated in the working copy
           (so the APK carries the new version), notes/<version>.md is written for the release, and
           notes/fragments.txt lists the files used. Prints "version=..." for $GITHUB_OUTPUT.
           Without notes, version.txt's version is used with its existing CHANGELOG.md section.
           With --beta (the beta branch) the version is the next beta of it, 2.2.0-beta1 (scripts/beta.py); without
           notes there is nothing to try, and it stays version.txt's.
  apply    Used by the release job: applies the same update to a fresh checkout for the files listed
           in notes/fragments.txt and deletes them, ready to commit.
  dev      Used by the Siansa Dev and Siansa TV Dev builds: prints their release notes' changelog. Every build
           lists every change since the last release, the note of each change waiting in changelog.d/ that main
           hasn't released, in the order they were added, oldest first, grouped by day. With --since <commit> (the
           previous build), the notes added after it are marked "New". A release takes its notes out of
           changelog.d/ on main, so the first build after a release starts again from it. With --dev <dev's branch>
           (a build from another branch), what that branch adds itself comes first, apart from what it has from dev.
           Needs the history of these branches (fetch-depth: 0).
"""
import datetime
import glob
import os
import re
import subprocess
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import beta as betas  # noqa: E402

ORDER = ["Fixed", "Added", "Changed"]
# Before them, in a release that has them: a few lines picked out of everything below.
FIRST = ["Highlights"]
FRAGMENTS = "changelog.d"


def fragments():
    return sorted(
        f for f in glob.glob(os.path.join(FRAGMENTS, "*.md"))
        if os.path.basename(f).lower() != "readme.md"
    )


LEVELS = ["patch", "minor", "major"]


def bump(version, level="patch"):
    """0.1.3 → 0.1.4 (patch: fixes and small changes), 0.2.0 (minor: new features), 1.0.0 (major).
    Anything after the numbers (e.g. "beta") is kept."""
    m = re.match(r"^(\d+)\.(\d+)\.(\d+)(.*)$", version)
    if not m:
        sys.exit(f"version.txt holds '{version}', expected something like 0.1.0beta")
    major, minor, patch, rest = int(m[1]), int(m[2]), int(m[3]), m[4]
    if level == "major":
        return f"{major + 1}.0.0{rest}"
    if level == "minor":
        return f"{major}.{minor + 1}.0{rest}"
    return f"{major}.{minor}.{patch + 1}{rest}"


RELEASE_MARK = re.compile(r"^\s*<!--\s*release:\s*(patch|minor|major|\d+\.\d+\.\d+)\s*-->\s*$", re.I)


def level_of(files):
    """How big the release is: major only when a note asks for it (<!-- release: major -->), minor when
    any note adds something (### Added) or asks for minor, otherwise patch."""
    level = "patch"
    for f in files:
        text = open(f, encoding="utf-8").read()
        asked = [RELEASE_MARK.match(l)[1].lower() for l in text.splitlines() if RELEASE_MARK.match(l)]
        asked = [a for a in asked if a in LEVELS]  # a note that names the version itself: see named()
        found = asked + (["minor"] if re.search(r"^#{2,4}\s+Added\b", text, re.M | re.I) else [])
        for l in found:
            if LEVELS.index(l) > LEVELS.index(level):
                level = l
    return level


def named(files, current):
    """The version a note names itself (<!-- release: 1.5.0 -->, the owner's choice of number), when it's above
    [current]; the highest when several do. None when no note names one."""
    def parts(v):
        m = re.match(r"^(\d+)\.(\d+)\.(\d+)", v)
        return tuple(int(x) for x in m.groups()) if m else None
    found = []
    for f in files:
        for line in open(f, encoding="utf-8").read().splitlines():
            m = RELEASE_MARK.match(line)
            if m and parts(m[1]) and parts(current) and parts(m[1]) > parts(current):
                found.append(m[1])
    return max(found, key=parts) if found else None


def combine(files):
    """One section from several notes files, grouped under Fixed / Added / Changed."""
    groups = {}
    for f in files:
        current = "Changed"
        for line in open(f, encoding="utf-8").read().splitlines():
            if RELEASE_MARK.match(line):
                continue
            heading = re.match(r"^#{2,4}\s+(\w+)", line)
            if heading:
                current = heading[1].capitalize()
                continue
            if line.strip():
                groups.setdefault(current, []).append(line.rstrip())
    # A release's own words first: what stands under "### Intro" opens the section with no heading of its own, then
    # its Highlights; the rest follows as always.
    out = [*groups.pop("Intro", []), ""] if groups.get("Intro") else []
    for name in FIRST + ORDER + sorted(k for k in groups if k not in FIRST + ORDER):
        if groups.get(name):
            out += [f"### {name}", *groups[name], ""]
    return "\n".join(out).strip() + "\n"


def write_changelog(version, body):
    text = open("CHANGELOG.md", encoding="utf-8").read()
    section = f"## {version} — {datetime.date.today().isoformat()}\n\n{body}\n"
    first = text.find("\n## ")
    if first < 0:
        text = text.rstrip() + "\n\n" + section
    else:
        text = text[: first + 1] + section + text[first + 1 :]
    open("CHANGELOG.md", "w", encoding="utf-8").write(text)


def existing_section(version):
    text = open("CHANGELOG.md", encoding="utf-8").read()
    m = re.search(rf"^## {re.escape(version)}\b[^\n]*\n(.*?)(?=^## |\Z)", text, re.S | re.M)
    return m[1].strip() + "\n" if m else None


def prepare(beta=False):
    os.makedirs("notes", exist_ok=True)
    current = open("version.txt").read().strip()
    files = fragments()
    if files:
        version = named(files, current) or bump(current, level_of(files))
        if beta:
            version = betas.next_name(version, betas.published())
        body = combine(files)
        open("version.txt", "w").write(version + "\n")
        write_changelog(version, body)
    else:
        version = current
        body = existing_section(version) or ""
    open(f"notes/{version}.md", "w", encoding="utf-8").write(body)
    open("notes/fragments.txt", "w").write("\n".join(files) + ("\n" if files else ""))
    open("notes/version.txt", "w").write(version + "\n")
    print(f"version={version}")
    print(f"notes={'true' if body.strip() else 'false'}")


def apply(listing):
    files = [l.strip() for l in open(listing) if l.strip()]
    files = [f for f in files if os.path.exists(f)]
    if not files:
        print("No changelog notes to record.")
        return
    # The version the APK was built with, so the changelog and the release always match.
    version = open("notes/version.txt").read().strip()
    write_changelog(version, combine(files))
    open("version.txt", "w").write(version + "\n")
    for f in files:
        os.remove(f)
    print(f"version={version}")


def git(*args):
    """git's answer, or None when it fails (an unknown commit, no history)."""
    done = subprocess.run(["git", *args], capture_output=True, text=True)
    return done.stdout.strip() if done.returncode == 0 else None


def blob(ref, path):
    """What [path] holds at [ref] (its git id), or None when it isn't there."""
    return git("rev-parse", "-q", "--verify", f"{ref}:{path}") if ref else None


def added_by(path):
    """The commit that added a note and when (a Unix time), from the history of what's checked out."""
    line = git("log", "--diff-filter=A", "--format=%H %ct", "-1", "--", path)
    if not line:
        return None, 0
    sha, when = line.split()
    return sha, int(when)


def held(path, *span):
    """Whether the commits of [span] (as git log takes them) ever had [path] as it is here. The full history, as a
    change can come in a merge, which git's short history passes over."""
    here = blob("HEAD", path)
    commits = (git("log", "--full-history", "--format=%H", *span, "--", path) or "").split()
    return here is not None and any(blob(commit, path) == here for commit in commits)


def released_on(path, main):
    """Whether [main] has released a note: a commit of its history took it out of changelog.d/ with these very words. By
    its words, as a later change can use the name of a released note again, here or on [main], or add to one."""
    here = blob("HEAD", path)
    if here is None or blob(main, path) == here:
        return False
    # What came before each commit without the file: all of a merge's parents too (-m), as a merge can take it out itself.
    before = (git("log", "--full-history", "-m", "--diff-filter=D", "--format=%P", main, "--", path) or "").split()
    return any(blob(commit, path) == here for commit in before)


def note_lines(path):
    """A note's lines, each marked with its kind: "- **Fixed** · …"."""
    out, kind = [], "Changed"
    for line in open(path, encoding="utf-8").read().splitlines():
        if RELEASE_MARK.match(line) or not line.strip():
            continue
        heading = re.match(r"^#{2,4}\s+(\w+)", line)
        if heading:
            kind = heading[1].capitalize()
            continue
        bullet = re.match(r"^(\s*)[-*]\s+(.*)$", line)
        if bullet and not bullet[1]:
            out.append(f"- {kind} · {bullet[2]}")
        else:
            out.append(line.rstrip())
    return out


def in_dev(path, base, dev):
    """Whether what [path] holds here is no change of this branch's: as it was at [base], where the branch left dev, or
    as dev has had it since (a pull request merged as one commit, its note perhaps reworded there after)."""
    return blob("HEAD", path) in (blob(base, path), blob(dev, path)) or held(path, f"{base}..{dev}")


def by_day(notes):
    """The lines of [notes] (when added, file, new or not), under the day each was added; "New" on the new ones."""
    out, day = [], None
    for when, path, new in notes:
        on = datetime.datetime.fromtimestamp(when, datetime.timezone.utc).strftime("%-d %b %Y") if when != float("inf") else "Not yet committed"
        if on != day:
            out += ["", f"### {on}", ""]
            day = on
        lines = note_lines(path)
        if new:
            lines = [("- New · " + line[2:]) if line.startswith("- ") else line for line in lines]
        out += lines
    return out


# An experiment without notes lists its commits instead, the newest of them when there are more.
MAX_COMMITS = 20


def experiment_notes(notes, main, dev, after):
    """The changelog of a build from a branch other than dev: what the branch adds or rewords itself first, then what
    it has from [dev]. A branch without a note of its own lists its commits, so the build never looks empty."""
    base = git("merge-base", dev, "HEAD")
    if base is None:
        sys.exit(f"No common history with {dev}.")
    own = [n for n in notes if not in_dev(n[1], base, dev)]
    shared = [n for n in notes if n not in own]
    out = ["## Only in this experiment"]
    changed = (git("diff", "--name-only", "--no-renames", "-z", base, "HEAD") or "").split("\0")
    commits = []
    if not all(in_dev(path, base, dev) for path in changed if path):
        commits = (git("log", "--no-merges", "--format=%s", "HEAD", f"^{dev}", f"^{main}") or "").splitlines()
    if any(n[2] for n in notes):
        out += ["", "What came since the build before is marked New."]
    if own:
        out += by_day(own)
    elif commits:
        out += ["", "No notes of its own yet. Its commits, newest first:", ""]
        out += [f"- {subject}" for subject in commits[:MAX_COMMITS]]
        if len(commits) > MAX_COMMITS:
            out.append(f"- … and {len(commits) - MAX_COMMITS} more")
    else:
        out += ["", "Nothing: all of it is on the dev branch already."]
    if shared:
        out += ["", f"## Also in it, from the dev branch{after}", *by_day(shared)]
    return "\n".join(out).strip() + "\n"


def dev_notes(main="origin/main", since=None, released=None, dev=None):
    """The changelog of a dev build: every note changelog.d/ holds that [main] hasn't released, in the order they were
    added (oldest first), grouped by the day each was added. With [since] (the build before it), the notes added after
    that build are marked "New". [released] is main's last version, for the heading. With [dev], the build is of another
    branch: see experiment_notes."""
    notes = []
    for path in fragments():
        if released_on(path, main):
            continue  # released on main already, and still here until main is merged into dev
        sha, when = added_by(path)
        new = since is not None and (sha is None or git("merge-base", "--is-ancestor", sha, since) is None)
        notes.append((when or float("inf"), path, new))
    notes.sort(key=lambda n: (n[0], n[1]))
    after = f" since Siansa {released}" if released else " since the last release"
    if dev:
        return experiment_notes(notes, main, dev, after)
    if not notes:
        return f"## Everything{after}\n\nNothing yet that you'd notice.\n"
    fresh = sum(1 for n in notes if n[2])
    count = f"{len(notes)} change{'s' if len(notes) != 1 else ''}"
    summary = f"{count}, in the order they were added."
    if since is not None:
        summary += f" {fresh} {'is' if fresh == 1 else 'are'} new in this build, marked New." if fresh else " Nothing new since the last build."
    out = [f"## Everything{after}", "", summary, *by_day(notes)]
    return "\n".join(out).strip() + "\n"


if __name__ == "__main__":
    if len(sys.argv) >= 2 and sys.argv[1] == "prepare":
        prepare(beta="--beta" in sys.argv[2:])
    elif len(sys.argv) >= 3 and sys.argv[1] == "apply":
        apply(sys.argv[2])
    elif len(sys.argv) >= 2 and sys.argv[1] == "dev":
        args = dict(zip(sys.argv[2::2], sys.argv[3::2]))
        main = args.get("--main", "origin/main")
        since = args.get("--since") or None
        released = (git("show", f"{main}:version.txt") or "").strip() or None
        sys.stdout.write(dev_notes(main, since, released, args.get("--dev") or None))
    else:
        sys.exit(__doc__)
