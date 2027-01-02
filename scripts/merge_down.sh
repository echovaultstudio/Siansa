#!/usr/bin/env bash
# Merges one branch into the one below it and pushes that (.github/workflows/main-into-dev.yml).
#   merge_down.sh main beta
# Says what came of it in $GITHUB_OUTPUT: state=none (one of the branches doesn't exist), same, merged or conflict, and
# with a conflict files=…, the files both changed. Nothing is pushed then. Leaves the merged branch checked out.
set -euo pipefail
from="$1"
to="$2"
say() { echo "$1" >> "$GITHUB_OUTPUT"; }

git fetch -q --prune origin "+refs/heads/*:refs/remotes/origin/*"
for branch in "$from" "$to"; do
  if ! git rev-parse -q --verify "refs/remotes/origin/$branch" > /dev/null; then
    echo "::notice::There is no branch $branch, so nothing to merge."
    say "state=none"
    exit 0
  fi
done
git checkout -q -B "$to" "origin/$to"
if git merge-base --is-ancestor "origin/$from" HEAD; then
  echo "::notice::$to already has everything on $from."
  say "state=same"
  exit 0
fi
base=$(git merge-base HEAD "origin/$from")
what=$(git log --format=%s --no-merges "$base..origin/$from" | grep -v "\[skip ci\]" | head -1 || true)
# beta moves up to main when it has nothing of its own (after each release), with no merge to build again.
how=--no-ff
[ "$to" = beta ] && how=--ff
if ! git merge -q "$how" -m "$from into $to: ${what:-what $from has}" "origin/$from"; then
  say "files<<EOF"
  say "$(git diff --name-only --diff-filter=U)"
  say "EOF"
  git merge --abort
  say "state=conflict"
  exit 0
fi
# A note written on both branches for the same change, already released on main: Git keeps this one's copy (it was
# added on both sides), and the next release would announce it again. It goes when it's the very note that was
# released (the same path and content).
gone=0
# The full history: what main deleted may have come through beta, and the short one passes over that.
for commit in $(git log --full-history --format=%H --diff-filter=D "$base..origin/$from" -- changelog.d); do
  for path in $(git diff-tree --no-commit-id --name-only -r --diff-filter=D "$commit" -- changelog.d); do
    [ -f "$path" ] || continue
    if [ "$(git rev-parse "$commit^:$path")" = "$(git rev-parse "HEAD:$path")" ]; then
      git rm -q "$path"
      gone=$((gone + 1))
    fi
  done
done
if [ "$gone" -gt 0 ]; then
  git commit -q --amend --no-edit
  echo "::notice::$gone note(s) already released left out of $to."
fi
pushed=""
for _ in 1 2 3; do git push -q origin "HEAD:$to" && pushed=1 && break; sleep 5; done
[ -n "$pushed" ] || { echo "::error::$to couldn't be pushed (does its ruleset let deploy keys through?)"; exit 1; }
echo "::notice::$from merged into $to: $(git log --format=%s -1)"
say "state=merged"
