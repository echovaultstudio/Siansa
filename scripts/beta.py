#!/usr/bin/env python3
"""The betas' numbers. Each build of the beta branch is a beta of the release it leads to: 2.2.0-beta1, 2.2.0-beta2, …

  python3 scripts/beta.py ahead 2.1.1   "yes" when there is a beta of a higher version than this release, so the people
                                        who try betas must not be sent back to it; else "no"

A published beta has a tag of its own name ("2.2.0-beta1"). It has no "v" in front, as only releases have, so nothing
that looks for the last release finds a beta. They're read from GitHub, as a build's checkout has no tags.
"""
import re
import subprocess
import sys

BETA = re.compile(r"^(\d+\.\d+\.\d+)-beta(\d+)$")


def numbers(version):
    return tuple(int(n) for n in version.split("."))


def published(run=subprocess.run):
    """The published betas: [("2.2.0", 1), …]."""
    done = run(["git", "ls-remote", "--tags", "--refs", "origin", "*-beta*"], capture_output=True, text=True, check=True)
    names = [line.split("refs/tags/", 1)[1] for line in done.stdout.splitlines() if "refs/tags/" in line]
    return [(m[1], int(m[2])) for m in map(BETA.match, names) if m]


def next_name(version, betas):
    """The next beta of [version]: one more than the highest there is."""
    return f"{version}-beta{max([n for v, n in betas if v == version], default=0) + 1}"


def ahead(version, betas):
    return any(numbers(v) > numbers(version) for v, _ in betas)


if __name__ == "__main__":
    if len(sys.argv) != 3 or sys.argv[1] != "ahead":
        sys.exit(__doc__)
    print("yes" if ahead(sys.argv[2], published()) else "no")
